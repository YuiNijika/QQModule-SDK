package com.yuinijika.qqmodulesdk.demo

import com.yuinijika.qqmodulesdk.api.ConfigScope
import com.yuinijika.qqmodulesdk.api.HookFrameworkKind
import com.yuinijika.qqmodulesdk.api.LogLevel
import com.yuinijika.qqmodulesdk.api.SdkResult
import com.yuinijika.qqmodulesdk.feature.FeatureRegistry
import com.yuinijika.qqmodulesdk.generated.GeneratedFeatureList
import com.yuinijika.qqmodulesdk.hook.HookScope
import com.yuinijika.qqmodulesdk.hook.legacy.LegacyHookEngine
import com.yuinijika.qqmodulesdk.runtime.AndroidBootstrap
import com.yuinijika.qqmodulesdk.runtime.AndroidSdkLog
import com.yuinijika.qqmodulesdk.runtime.BootstrapSpec
import com.yuinijika.qqmodulesdk.runtime.HostDetector
import com.yuinijika.qqmodulesdk.qq.QqServiceLocator
import com.yuinijika.qqmodulesdk.qq.ReflectiveQqHostGateway
import com.yuinijika.qqmodulesdk.store.android.ScopedConfigStores
import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.callbacks.XC_LoadPackage

/**
 * Minimal legacy Xposed entry point: wires the SDK bootstrap, generated feature
 * list and feature registry for QQ / TIM host processes.
 */
public class DemoModuleEntry : IXposedHookLoadPackage {
    override fun handleLoadPackage(lpparam: XC_LoadPackage.LoadPackageParam) {
        val packageName = lpparam.packageName
        if (packageName != HostDetector.PACKAGE_QQ && packageName != HostDetector.PACKAGE_TIM) return

        val log = AndroidSdkLog(TAG)
        val engine = LegacyHookEngine()
        val bootstrap = AndroidBootstrap(engine = engine, log = log)
        val result = bootstrap.initialize(
            hostClassLoader = lpparam.classLoader,
            spec = BootstrapSpec(moduleId = MODULE_ID),
        ) { app, env ->
            DemoModuleRuntime.hookScope = HookScope(engine, MODULE_ID)
            DemoModuleRuntime.qq = QqServiceLocator(ReflectiveQqHostGateway(env.hostClassLoader))
            val store = ScopedConfigStores(app, MODULE_ID).forScope(ConfigScope.GLOBAL)
            val registry = FeatureRegistry(
                configStore = store,
                env = env,
                framework = HookFrameworkKind.LEGACY_XPOSED,
                log = log,
            )
            registry.register(GeneratedFeatureList.FEATURES)
            val plan = registry.plan()
            for (report in registry.installAll(plan)) {
                if (report.hasFailures) {
                    log.log(
                        LogLevel.ERROR,
                        TAG,
                        "Phase ${report.phase} failures: ${report.failures.joinToString { it.featureKey }}",
                    )
                }
            }
            log.log(
                LogLevel.INFO,
                TAG,
                "SDK demo ready: host=${env.hostProfile.hostType} ${env.hostProfile.version.versionName}, " +
                    "process=${env.processRole}, features=${plan.size}",
            )
        }
        if (result is SdkResult.Failure) {
            log.log(LogLevel.ERROR, TAG, "Bootstrap failed: ${result.message}", result.cause)
        }
    }

    private companion object {
        const val TAG: String = "QQModuleSdkDemo"
        const val MODULE_ID: String = "demo-module"
    }
}
