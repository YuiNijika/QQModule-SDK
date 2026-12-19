package com.yuinijika.qqmodulesdk.qq.ui

import com.yuinijika.qqmodulesdk.api.ErrorCode
import com.yuinijika.qqmodulesdk.api.LogLevel
import com.yuinijika.qqmodulesdk.api.NoOpLog
import com.yuinijika.qqmodulesdk.api.SdkLog
import com.yuinijika.qqmodulesdk.api.SdkResult
import com.yuinijika.qqmodulesdk.core.HostReflection
import com.yuinijika.qqmodulesdk.hook.HookScope
import com.yuinijika.qqmodulesdk.hook.Unhook
import com.yuinijika.qqmodulesdk.qq.QqMessageMapper
import java.lang.reflect.Modifier
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Prepends a generated item to the QQ AIO message menu by hooking the abstract
 * menu-list getter of message content components.
 */
public class QqMenuInjector(
    private val hostClassLoader: ClassLoader,
    private val scope: HookScope,
    private val log: SdkLog = NoOpLog,
    private val itemProvider: QqMenuItemProvider? = null,
    private val menuClassNames: List<String> = DEFAULT_MENU_CLASS_NAMES,
    private val componentClassNames: List<String> = DEFAULT_COMPONENT_CLASS_NAMES,
) {
    private val hooks = CopyOnWriteArrayList<Unhook>()

    public fun install(spec: QqMenuItemSpec): SdkResult<Int> {
        val provider = itemProvider ?: createDexProvider()
        if (provider == null) {
            return SdkResult.Failure(
                ErrorCode.HOST_UNSUPPORTED,
                "Cannot generate host menu item; tried $menuClassNames",
            )
        }
        val msgClass = loadClass(AIO_MSG_CLASS)
        val baseComponent = loadClass(BASE_COMPONENT_CLASS)
        if (msgClass == null || baseComponent == null) {
            return SdkResult.Failure(ErrorCode.HOST_UNSUPPORTED, "AIOMsgItem or BaseContentComponent not found")
        }
        val getMsgMethod = HostReflection.allMethods(baseComponent).firstOrNull { method ->
            method.parameterCount == 0 && method.returnType == msgClass
        }
        val listMethodName = baseComponent.declaredMethods.firstOrNull { method ->
            Modifier.isAbstract(method.modifiers) &&
                method.parameterCount == 0 &&
                method.returnType == MutableList::class.java
        }?.name
        if (getMsgMethod == null || listMethodName == null) {
            return SdkResult.Failure(
                ErrorCode.HOST_UNSUPPORTED,
                "Menu methods not found on ${baseComponent.name}",
            )
        }
        getMsgMethod.isAccessible = true
        val errors = ArrayList<String>()
        var hooked = 0
        for (name in componentClassNames) {
            val componentClass = loadClass(name) ?: continue
            val listMethod = HostReflection.allMethods(componentClass).firstOrNull { method ->
                method.name == listMethodName && method.parameterCount == 0
            } ?: continue
            try {
                hooks += with(scope) {
                    listMethod.after { param ->
                        insertItem(param.thisObject, param.result, getMsgMethod, provider, spec, componentClass.name)
                    }
                }
                hooked++
            } catch (t: Throwable) {
                errors += "$name: ${t.message}"
                log.log(LogLevel.ERROR, TAG, "Failed to hook menu on $name", t)
            }
        }
        return if (hooked > 0) {
            log.log(LogLevel.INFO, TAG, "Menu item hook installed on $hooked components")
            SdkResult.ok(hooked)
        } else {
            SdkResult.Failure(
                ErrorCode.HOST_UNSUPPORTED,
                "No message component hooked",
                detail = errors.joinToString("\n"),
            )
        }
    }

    private fun insertItem(
        thisObject: Any?,
        result: Any?,
        getMsgMethod: java.lang.reflect.Method,
        provider: QqMenuItemProvider,
        spec: QqMenuItemSpec,
        componentName: String,
    ) {
        runCatching {
            val list = result as? MutableList<*> ?: return@runCatching
            val rawMessage = getMsgMethod.invoke(thisObject) ?: return@runCatching
            val record = HostReflection.readPropertyOrNull(rawMessage, "msgRecord") ?: rawMessage
            val message = QqMessageMapper.fromHostRecord(record)
            val context = QqMenuClickContext(rawMessage, message)
            val item = provider.create(rawMessage, spec) {
                try {
                    spec.onClick(context)
                } catch (t: Throwable) {
                    log.log(LogLevel.ERROR, TAG, "Menu item click failed", t)
                }
            } ?: return@runCatching
            @Suppress("UNCHECKED_CAST")
            (list as MutableList<Any?>).add(0, item)
        }.onFailure { error ->
            log.log(LogLevel.ERROR, TAG, "Menu item insertion failed on $componentName", error)
        }
    }

    /** Removes every hook installed by this injector. */
    public fun uninstall() {
        for (hook in hooks.toList()) {
            runCatching { hook.unhook() }
        }
        hooks.clear()
    }

    private fun createDexProvider(): QqMenuItemProvider? {
        for (name in menuClassNames) {
            val clazz = loadClass(name) ?: continue
            val provider = DexQqMenuItemProvider.create(hostClassLoader, clazz.name)
            if (provider != null) {
                log.log(LogLevel.INFO, TAG, "Generated menu item subclass for ${clazz.name}")
                return provider
            }
        }
        return null
    }

    private fun loadClass(name: String): Class<*>? =
        runCatching { Class.forName(name, false, hostClassLoader) }.getOrNull()

    private companion object {
        const val TAG = "QqMenuInjector"
        const val AIO_MSG_CLASS = "com.tencent.mobileqq.aio.msg.AIOMsgItem"
        const val BASE_COMPONENT_CLASS =
            "com.tencent.mobileqq.aio.msglist.holder.component.BaseContentComponent"
        val DEFAULT_MENU_CLASS_NAMES = listOf(
            "com.tencent.qqnt.aio.menu.ui.e",
            "com.tencent.qqnt.aio.menu.ui.f",
            "com.tencent.qqnt.aio.menu.ui.d",
        )
        val DEFAULT_COMPONENT_CLASS_NAMES = listOf(
            "com.tencent.mobileqq.aio.msglist.holder.component.text.AIOTextContentComponent",
            "com.tencent.mobileqq.aio.msglist.holder.component.text.AIOUnsuportContentComponent",
            "com.tencent.mobileqq.aio.msglist.holder.component.pic.AIOPicContentComponent",
            "com.tencent.mobileqq.aio.msglist.holder.component.ptt.AIOPttContentComponent",
            "com.tencent.mobileqq.aio.msglist.holder.component.video.AIOVideoContentComponent",
            "com.tencent.mobileqq.aio.msglist.holder.component.file.AIOFileContentComponent",
            "com.tencent.mobileqq.aio.msglist.holder.component.ark.AIOArkContentComponent",
            "com.tencent.mobileqq.aio.msglist.holder.component.reply.AIOReplyComponent",
            "com.tencent.mobileqq.aio.msglist.holder.component.mix.AIOMixContentComponent",
            "com.tencent.mobileqq.aio.msglist.holder.component.marketface.AIOMarketFaceComponent",
            "com.tencent.mobileqq.aio.msglist.holder.component.sysface.AIOSingleSysFaceContentComponent",
            "com.tencent.mobileqq.aio.msglist.holder.component.multifoward.AIOMultifowardContentComponent",
            "com.tencent.mobileqq.aio.msglist.holder.component.longmsg.AIOLongMsgContentComponent",
            "com.tencent.mobileqq.aio.msglist.holder.component.markdown.AIORichContentComponent",
            "com.tencent.mobileqq.aio.msglist.holder.component.template.AIOTemplateMsgComponent",
            "com.tencent.mobileqq.aio.msglist.holder.component.flashpic.AIOFlashPicContentComponent",
        )
    }
}
