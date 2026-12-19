package com.yuinijika.qqmodulesdk.demo

import com.yuinijika.qqmodulesdk.api.ConfigScope
import com.yuinijika.qqmodulesdk.api.HookFrameworkKind
import com.yuinijika.qqmodulesdk.api.LogLevel
import com.yuinijika.qqmodulesdk.api.SdkResult
import com.yuinijika.qqmodulesdk.event.EventBus
import com.yuinijika.qqmodulesdk.feature.FeatureLifecycle
import com.yuinijika.qqmodulesdk.feature.FeatureRegistry
import com.yuinijika.qqmodulesdk.generated.GeneratedFeatureList
import com.yuinijika.qqmodulesdk.hook.HookScope
import com.yuinijika.qqmodulesdk.hook.legacy.LegacyHookEngine
import com.yuinijika.qqmodulesdk.qq.QqServiceLocator
import com.yuinijika.qqmodulesdk.qq.ReflectiveQqHostGateway
import com.yuinijika.qqmodulesdk.qq.ui.QqSettingsEntryInjector
import com.yuinijika.qqmodulesdk.qq.ui.SettingsEntrySpec
import com.yuinijika.qqmodulesdk.runtime.AndroidActivityTracker
import com.yuinijika.qqmodulesdk.runtime.AndroidBootstrap
import com.yuinijika.qqmodulesdk.runtime.AndroidFirstFrameAwaiter
import com.yuinijika.qqmodulesdk.runtime.AndroidSdkLog
import com.yuinijika.qqmodulesdk.runtime.BootstrapSpec
import com.yuinijika.qqmodulesdk.runtime.HostDetector
import com.yuinijika.qqmodulesdk.store.android.ScopedConfigStores
import com.yuinijika.qqmodulesdk.task.TaskScheduler
import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.callbacks.XC_LoadPackage

/**
 * Minimal legacy Xposed entry point: wires the SDK bootstrap, generated feature
 * list, feature registry and the QQ settings debug entry.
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
            DemoModuleRuntime.engine = engine
            DemoModuleRuntime.env = env
            DemoModuleRuntime.qq = QqServiceLocator(ReflectiveQqHostGateway(env.hostClassLoader))
            DemoModuleRuntime.eventBus = EventBus { _, error ->
                log.log(LogLevel.ERROR, TAG, "Event listener failed", error)
            }
            DemoModuleRuntime.scheduler = TaskScheduler(errorHandler = { name, error ->
                log.log(LogLevel.ERROR, TAG, "Scheduled task '$name' failed", error)
            })
            val store = ScopedConfigStores(app, MODULE_ID).forScope(ConfigScope.GLOBAL)
            DemoModuleRuntime.store = store
            val registry = FeatureRegistry(
                configStore = store,
                env = env,
                framework = HookFrameworkKind.LEGACY_XPOSED,
                log = log,
            )
            DemoModuleRuntime.featureRegistry = registry
            registry.register(GeneratedFeatureList.FEATURES)
            val lifecycle = FeatureLifecycle(registry, log)
            DemoModuleRuntime.featureLifecycle = lifecycle
            for (report in lifecycle.runSyncPhases()) {
                if (report.hasFailures) {
                    val message = "Phase ${report.phase} failures: ${report.failures.joinToString { it.featureKey }}"
                    log.log(LogLevel.ERROR, TAG, message)
                    engine.log(LogLevel.ERROR, TAG, message)
                }
            }
            val tracker = AndroidActivityTracker(app)
            tracker.install()
            DemoModuleRuntime.activityTracker = tracker
            tracker.awaitFirstResumed { activity ->
                AndroidFirstFrameAwaiter(activity, onComplete = { completion ->
                    log.log(LogLevel.INFO, TAG, "First frame: ${completion.reason}")
                    for (report in lifecycle.runPostFramePhases()) {
                        if (report.hasFailures) {
                            val message = "Phase ${report.phase} failures: ${report.failures.joinToString { it.featureKey }}"
                            log.log(LogLevel.ERROR, TAG, message)
                            engine.log(LogLevel.ERROR, TAG, message)
                        }
                    }
                }).start()
            }
            log.log(
                LogLevel.INFO,
                TAG,
                "SDK demo ready: host=${env.hostProfile.hostType} ${env.hostProfile.version.versionName}, " +
                    "process=${env.processRole}, features=${lifecycle.plan.size}",
            )
            installSettingsEntry(engine, env, log)
        }
        if (result is SdkResult.Failure) {
            log.log(LogLevel.ERROR, TAG, "Bootstrap failed: ${result.message}", result.cause)
            engine.log(LogLevel.ERROR, TAG, "Bootstrap failed: ${result.message} ${result.detail.orEmpty()}", result.cause)
        }
    }

    private fun installSettingsEntry(
        engine: LegacyHookEngine,
        env: com.yuinijika.qqmodulesdk.api.HostEnv,
        log: AndroidSdkLog,
    ) {
        val injector = QqSettingsEntryInjector(env.hostClassLoader, HookScope(engine, MODULE_ID), log)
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
            engine.log(LogLevel.ERROR, TAG, message, result.cause)
        } else {
            log.log(LogLevel.INFO, TAG, "Settings entry hooked providers=${result.getOrNull()}")
        }
    }

    private companion object {
        const val TAG: String = "QQModuleSdkDemo"
        const val MODULE_ID: String = "demo-module"
    }
}
