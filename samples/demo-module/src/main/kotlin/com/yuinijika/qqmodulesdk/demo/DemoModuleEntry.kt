package com.yuinijika.qqmodulesdk.demo

import com.yuinijika.qqmodulesdk.api.ConfigScope
import com.yuinijika.qqmodulesdk.api.LogLevel
import com.yuinijika.qqmodulesdk.api.SdkResult
import com.yuinijika.qqmodulesdk.generated.GeneratedFeatureList
import com.yuinijika.qqmodulesdk.hook.legacy.LegacyHookEngine
import com.yuinijika.qqmodulesdk.qq.QqServiceLocator
import com.yuinijika.qqmodulesdk.qq.ReflectiveQqHostGateway
import com.yuinijika.qqmodulesdk.qq.ui.QqMenuInjector
import com.yuinijika.qqmodulesdk.qq.ui.QqMenuItemSpec
import com.yuinijika.qqmodulesdk.qq.ui.QqSettingsEntryInjector
import com.yuinijika.qqmodulesdk.qq.ui.QqToast
import com.yuinijika.qqmodulesdk.qq.ui.SettingsEntrySpec
import com.yuinijika.qqmodulesdk.runtime.AndroidSdkLog
import com.yuinijika.qqmodulesdk.runtime.SdkRuntime
import com.yuinijika.qqmodulesdk.runtime.BootstrapSpec
import com.yuinijika.qqmodulesdk.runtime.HostDetector
import com.yuinijika.qqmodulesdk.store.android.ScopedConfigStores
import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.callbacks.XC_LoadPackage

/**
 * Module entry: one [SdkRuntime.install] call wires bootstrap, store, event bus,
 * scheduler, feature lifecycle and first-frame phases. This class only attaches
 * QQ host services, the settings debug entry and a message menu item.
 */
public class DemoModuleEntry : IXposedHookLoadPackage {
    override fun handleLoadPackage(lpparam: XC_LoadPackage.LoadPackageParam) {
        val packageName = lpparam.packageName
        if (packageName != HostDetector.PACKAGE_QQ && packageName != HostDetector.PACKAGE_TIM) return
        val log = AndroidSdkLog(TAG)
        val engine = LegacyHookEngine()
        val result = SdkRuntime.install(
            hostClassLoader = lpparam.classLoader,
            spec = BootstrapSpec(moduleId = MODULE_ID),
            engine = engine,
            features = GeneratedFeatureList.FEATURES,
            storeFactory = { app, _ -> ScopedConfigStores(app, MODULE_ID).forScope(ConfigScope.GLOBAL) },
            log = log,
            onReady = { runtime ->
                DemoModuleRuntime.attach(runtime)
                DemoModuleRuntime.qq = QqServiceLocator(ReflectiveQqHostGateway(runtime.env.hostClassLoader))
                installSettingsEntry(runtime, log)
                installMenuEntry(runtime, log)
            },
            onFailure = { failure ->
                val message = "SDK install failed: ${failure.message}"
                log.log(LogLevel.ERROR, TAG, message, failure.cause)
                engine.log(LogLevel.ERROR, TAG, message, failure.cause)
            },
        )
        if (result is SdkResult.Failure) {
            log.log(LogLevel.ERROR, TAG, "Bootstrap failed: ${result.message}", result.cause)
        }
    }

    private fun installSettingsEntry(runtime: SdkRuntime, log: AndroidSdkLog) {
        val injector = QqSettingsEntryInjector(runtime.env.hostClassLoader, runtime.hookScope, log)
        val result = injector.install(
            SettingsEntrySpec(
                title = "QQ Module SDK",
                subtitle = "调试与功能设置",
                groupTitle = "SDK 调试",
                iconName = "qui_setting",
            ),
        ) { context -> DemoSettingsDialog.show(context) }
        if (result is SdkResult.Failure) {
            val message = "Settings entry failed: ${result.message} | ${result.detail.orEmpty()}"
            log.log(LogLevel.ERROR, TAG, message, result.cause)
        } else {
            log.log(LogLevel.INFO, TAG, "Settings entry hooked providers=${result.getOrNull()}")
        }
    }

    private fun installMenuEntry(runtime: SdkRuntime, log: AndroidSdkLog) {
        val injector = QqMenuInjector(runtime.env.hostClassLoader, runtime.hookScope, log)
        val spec = QqMenuItemSpec(
            text = "SDK 调试",
            iconResId = android.R.drawable.ic_menu_info_details,
            itemId = 0x51D00010,
        ) { context ->
            val activity = DemoModuleRuntime.activityTracker?.topActivity()
            if (activity != null) {
                val summary = context.message?.text?.take(40)?.ifEmpty { null } ?: "未知消息"
                QqToast.show(runtime.env.hostClassLoader, activity, "SDK 菜单点击: $summary")
            }
        }
        val result = injector.install(spec)
        DemoModuleRuntime.menuStatus = if (result.isSuccess) {
            "已注入 ${result.getOrNull()} 个组件"
        } else {
            "失败: ${result.errorOrNull()?.message}"
        }
        log.log(
            if (result.isSuccess) LogLevel.INFO else LogLevel.WARN,
            TAG,
            "Menu entry: ${DemoModuleRuntime.menuStatus}",
        )
    }

    private companion object {
        const val TAG: String = "QQModuleSdkDemo"
        const val MODULE_ID: String = "demo-module"
    }
}
