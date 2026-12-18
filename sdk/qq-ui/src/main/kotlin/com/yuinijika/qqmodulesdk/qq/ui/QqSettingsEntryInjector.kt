package com.yuinijika.qqmodulesdk.qq.ui

import android.content.Context
import com.yuinijika.qqmodulesdk.api.ErrorCode
import com.yuinijika.qqmodulesdk.api.LogLevel
import com.yuinijika.qqmodulesdk.api.NoOpLog
import com.yuinijika.qqmodulesdk.api.SdkLog
import com.yuinijika.qqmodulesdk.api.SdkResult
import com.yuinijika.qqmodulesdk.core.HostReflection
import com.yuinijika.qqmodulesdk.hook.HookScope
import com.yuinijika.qqmodulesdk.hook.Unhook
import java.lang.reflect.Constructor
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.lang.reflect.Proxy
import java.util.Collections
import java.util.WeakHashMap

/** Appearance of an entry injected into the native QQ settings page. */
public data class SettingsEntrySpec(
    public val title: String,
    public val subtitle: String = "",
    public val itemId: Int = DEFAULT_ITEM_ID,
    public val iconResId: Int = 0,
    public val iconName: String = "qui_setting",
    public val groupTitle: String? = null,
    /** Overrides the insertion index; defaults to the top of the first group container. */
    public val insertIndex: Int? = null,
) {
    public companion object {
        public const val DEFAULT_ITEM_ID: Int = 0x51D00001
    }
}

/**
 * Injects one entry at the top of the QQ settings page by hooking the settings
 * config provider's `build(Context): List<...>` method and inserting a synthetic
 * group holding a host-processor item.
 *
 * Provider resolution order: known provider class names, then the provider type
 * inferred from `MainSettingFragment` fields. Every failure is reported through
 * [SdkLog] and returned as [SdkResult.Failure] with details.
 */
public class QqSettingsEntryInjector(
    private val hostClassLoader: ClassLoader,
    private val scope: HookScope,
    private val log: SdkLog = NoOpLog,
) {
    private val processedLists: MutableSet<MutableList<*>> =
        Collections.newSetFromMap(WeakHashMap())
    private val processorCache = HashMap<Class<*>, ProcessorInfo?>()

    public fun install(spec: SettingsEntrySpec, onClick: (Context) -> Unit): SdkResult<Int> {
        val targets = resolveProviderTargets()
        if (targets.isEmpty()) {
            val message = "No QQ settings provider found (tried $KNOWN_PROVIDERS)"
            log.log(LogLevel.ERROR, TAG, message)
            return SdkResult.Failure(ErrorCode.HOST_UNSUPPORTED, message)
        }
        val failures = ArrayList<String>()
        var hooked = 0
        for (target in targets) {
            try {
                hookProvider(target, spec, onClick)
                hooked++
                log.log(LogLevel.INFO, TAG, "Settings entry hook installed on ${target.provider.name}")
            } catch (t: Throwable) {
                failures += "${target.provider.name}: ${t.message}"
                log.log(LogLevel.ERROR, TAG, "Failed to hook ${target.provider.name}", t)
            }
        }
        return if (hooked > 0) {
            SdkResult.ok(hooked)
        } else {
            SdkResult.Failure(ErrorCode.INTERNAL, "Failed to hook QQ settings provider", detail = failures.joinToString("\n"))
        }
    }

    private fun resolveProviderTargets(): List<ProviderTarget> {
        val targets = ArrayList<ProviderTarget>()
        val seen = HashSet<Class<*>>()
        for (name in KNOWN_PROVIDERS) {
            val clazz = HostReflection.loadClass(hostClassLoader, name) ?: continue
            if (!seen.add(clazz)) continue
            val build = findBuildMethod(clazz) ?: continue
            targets += ProviderTarget(clazz, build, isNew = clazz.name != MAIN_PROVIDER)
        }
        if (targets.isNotEmpty()) return targets
        val fragment = HostReflection.loadClass(hostClassLoader, MAIN_SETTING_FRAGMENT) ?: return emptyList()
        for (field in fragment.declaredFields) {
            if (Modifier.isStatic(field.modifiers)) continue
            val type = field.type
            if (type == Boolean::class.javaPrimitiveType) continue
            if (!type.name.startsWith("com.tencent.mobileqq.setting")) continue
            if (!seen.add(type)) continue
            val build = findBuildMethod(type) ?: continue
            log.log(LogLevel.INFO, TAG, "Resolved settings provider from MainSettingFragment field: ${type.name}")
            targets += ProviderTarget(type, build, isNew = true)
            break
        }
        return targets
    }

    private fun findBuildMethod(clazz: Class<*>): Method? =
        HostReflection.allMethods(clazz).firstOrNull { method ->
            method.parameterCount == 1 &&
                method.parameterTypes[0] == Context::class.java &&
                List::class.java.isAssignableFrom(method.returnType)
        }

    private fun hookProvider(target: ProviderTarget, spec: SettingsEntrySpec, onClick: (Context) -> Unit): Unhook =
        with(scope) {
            target.buildMethod.after { param ->
                try {
                    val context = param.args.firstOrNull() as? Context ?: return@after
                    val result = param.result as? MutableList<*> ?: return@after
                    if (!processedLists.add(result)) return@after
                    insertEntry(result, target, spec, context, onClick)
                } catch (t: Throwable) {
                    log.log(LogLevel.ERROR, TAG, "Settings entry insertion failed", t)
                }
            }
        }

    private fun insertEntry(
        result: MutableList<*>,
        target: ProviderTarget,
        spec: SettingsEntrySpec,
        context: Context,
        onClick: (Context) -> Unit,
    ) {
        val info = findProcessorInfo(result)
        if (info == null) {
            log.log(
                LogLevel.ERROR,
                TAG,
                "No settings item processor detected in build() result (${result.map { it?.javaClass?.name }})",
            )
            return
        }
        val iconRes = spec.iconResId.takeIf { it != 0 }
            ?: context.resources.getIdentifier(spec.iconName, "drawable", context.packageName)
        val item = createItem(info, spec, context, iconRes)
        attachClick(info, item, onClick, context)
        val group = createGroup(result, listOf(item), spec.groupTitle ?: spec.title)
        if (group == null) {
            log.log(LogLevel.ERROR, TAG, "Failed to create settings group for ${result.firstOrNull()?.javaClass?.name}")
            return
        }
        val index = (spec.insertIndex ?: if (target.isNew) 1 else 0).coerceIn(0, result.size)
        @Suppress("UNCHECKED_CAST")
        (result as MutableList<Any?>).add(index, group)
        log.log(LogLevel.INFO, TAG, "Settings entry '${spec.title}' inserted at index $index")
    }

    private fun findProcessorInfo(result: List<*>): ProcessorInfo? {
        for (group in result) {
            group ?: continue
            for (field in group.javaClass.declaredFields) {
                field.isAccessible = true
                val value = runCatching { field.get(group) }.getOrNull() ?: continue
                val candidates: List<Any> = when (value) {
                    is Collection<*> -> value.filterNotNull()
                    is Array<*> -> value.filterNotNull()
                    else -> emptyList()
                }
                for (candidate in candidates) {
                    processorInfoFor(candidate.javaClass)?.let { return it }
                }
            }
        }
        return null
    }

    private fun processorInfoFor(clazz: Class<*>): ProcessorInfo? {
        if (processorCache.containsKey(clazz)) return processorCache[clazz]
        val constructor = clazz.constructors.firstOrNull { matchesProcessorSignature(it) } ?: return null.also {
            processorCache[clazz] = null
        }
        val clickMethod = HostReflection.allMethods(clazz).firstOrNull { method ->
            method.returnType == Void.TYPE &&
                method.parameterCount == 1 &&
                method.parameterTypes[0].name == "kotlin.jvm.functions.Function0"
        } ?: return null.also {
            processorCache[clazz] = null
        }
        return ProcessorInfo(clazz, constructor, clickMethod).also { processorCache[clazz] = it }
    }

    private fun matchesProcessorSignature(constructor: Constructor<*>): Boolean {
        val types = constructor.parameterTypes
        if (types.size !in 4..5) return false
        if (types[0] != Context::class.java) return false
        if (types[1] != Int::class.javaPrimitiveType) return false
        if (!CharSequence::class.java.isAssignableFrom(types[2]) && types[2] != String::class.java) return false
        if (types[3] != Int::class.javaPrimitiveType) return false
        if (types.size == 5 && !CharSequence::class.java.isAssignableFrom(types[4]) && types[4] != String::class.java) return false
        return true
    }

    private fun createItem(info: ProcessorInfo, spec: SettingsEntrySpec, context: Context, iconRes: Int): Any {
        val args: Array<Any?> = if (info.constructor.parameterCount == 4) {
            arrayOf(context, spec.itemId, spec.title, iconRes)
        } else {
            arrayOf(context, spec.itemId, spec.title, iconRes, spec.subtitle)
        }
        info.constructor.isAccessible = true
        return info.constructor.newInstance(*args)
    }

    private fun attachClick(info: ProcessorInfo, item: Any, onClick: (Context) -> Unit, context: Context) {
        val paramType = info.clickMethod.parameterTypes[0]
        val unit = HostReflection.loadClass(hostClassLoader, "kotlin.Unit")
            ?.let { clazz -> runCatching { clazz.getField("INSTANCE").get(null) }.getOrNull() }
        val proxy = Proxy.newProxyInstance(
            paramType.classLoader ?: hostClassLoader,
            arrayOf<Class<*>>(paramType),
            InvocationHandler { proxy, method, args ->
                when (method.name) {
                    "invoke" -> {
                        try {
                            onClick(context)
                        } catch (t: Throwable) {
                            log.log(LogLevel.ERROR, TAG, "Settings entry click failed", t)
                        }
                        if (method.parameterCount == 0) unit else null
                    }
                    "toString" -> "QqSettingsEntryClick"
                    "hashCode" -> System.identityHashCode(proxy)
                    "equals" -> args?.firstOrNull() === proxy
                    else -> null
                }
            },
        )
        info.clickMethod.isAccessible = true
        info.clickMethod.invoke(item, proxy)
    }

    private fun createGroup(result: List<*>, items: List<Any>, title: String?): Any? {
        val groupClass = result.firstOrNull()?.javaClass ?: return null
        val constructors = groupClass.constructors
        data class Attempt(val args: Array<Any?>)
        val attempts = listOf(
            Attempt(arrayOf<Any?>(items, title ?: "", null, 4, null)),
            Attempt(arrayOf<Any?>(items, title ?: "", "", 0, null)),
            Attempt(arrayOf<Any?>(items, title ?: "", null, 0, null)),
            Attempt(arrayOf<Any?>(items, title ?: "", 4, null)),
            Attempt(arrayOf<Any?>(items, title ?: "", null, 4)),
        )
        for (constructor in constructors) {
            for (attempt in attempts) {
                if (attempt.args.size != constructor.parameterCount) continue
                if (!accepts(constructor, attempt.args)) continue
                val created = runCatching {
                    constructor.isAccessible = true
                    constructor.newInstance(*attempt.args)
                }.getOrNull()
                if (created != null) return created
            }
        }
        return null
    }

    private fun accepts(constructor: Constructor<*>, args: Array<Any?>): Boolean {
        val types = constructor.parameterTypes
        for (index in args.indices) {
            val arg = args[index]
            val type = types[index]
            if (arg == null) {
                if (type.isPrimitive) return false
            } else if (!boxed(type).isInstance(arg)) {
                return false
            }
        }
        return true
    }

    private fun boxed(type: Class<*>): Class<*> = BOXED[type] ?: type

    private data class ProviderTarget(val provider: Class<*>, val buildMethod: Method, val isNew: Boolean)

    private data class ProcessorInfo(
        val clazz: Class<*>,
        val constructor: Constructor<*>,
        val clickMethod: Method,
    )

    private companion object {
        const val TAG = "QqSettingsEntry"
        const val MAIN_PROVIDER = "com.tencent.mobileqq.setting.main.MainSettingConfigProvider"
        const val NEW_PROVIDER = "com.tencent.mobileqq.setting.main.NewSettingConfigProvider"
        const val MAIN_SETTING_FRAGMENT = "com.tencent.mobileqq.setting.main.MainSettingFragment"
        val KNOWN_PROVIDERS = listOf(NEW_PROVIDER, MAIN_PROVIDER)
        val BOXED: Map<Class<*>, Class<*>> = mapOf(
            Integer.TYPE to java.lang.Integer::class.java,
            java.lang.Boolean.TYPE to java.lang.Boolean::class.java,
            java.lang.Long.TYPE to java.lang.Long::class.java,
        )
    }
}
