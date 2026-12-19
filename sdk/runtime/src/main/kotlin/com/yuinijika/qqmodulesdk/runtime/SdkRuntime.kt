package com.yuinijika.qqmodulesdk.runtime

import android.app.Application
import com.yuinijika.qqmodulesdk.api.ConfigStore
import com.yuinijika.qqmodulesdk.api.HostEnv
import com.yuinijika.qqmodulesdk.api.LogLevel
import com.yuinijika.qqmodulesdk.api.ProcessRole
import com.yuinijika.qqmodulesdk.api.SdkLog
import com.yuinijika.qqmodulesdk.api.SdkResult
import com.yuinijika.qqmodulesdk.api.StartupPhase
import com.yuinijika.qqmodulesdk.event.EventBus
import com.yuinijika.qqmodulesdk.feature.Feature
import com.yuinijika.qqmodulesdk.feature.FeatureLifecycle
import com.yuinijika.qqmodulesdk.feature.FeatureRegistry
import com.yuinijika.qqmodulesdk.feature.PhaseReport
import com.yuinijika.qqmodulesdk.hook.HookEngine
import com.yuinijika.qqmodulesdk.hook.HookScope
import com.yuinijika.qqmodulesdk.task.TaskScheduler

/**
 * Managed-mode facade that assembles the standard SDK runtime inside a host process.
 *
 * One [install] call performs the wiring every module used to repeat: bootstrap
 * and class loader capture, scoped config store, event bus, task scheduler,
 * feature registry, synchronous startup phases, activity tracking, first-frame
 * gated post-frame phases and the coroutine [ModuleScope].
 */
public class SdkRuntime private constructor(
    public val application: Application,
    public val moduleId: String,
    public val engine: HookEngine,
    public val env: HostEnv,
    public val store: ConfigStore,
    public val eventBus: EventBus,
    public val taskScheduler: TaskScheduler,
    public val featureRegistry: FeatureRegistry,
    public val featureLifecycle: FeatureLifecycle,
    public val activityTracker: AndroidActivityTracker,
    public val moduleScope: ModuleScope,
    public val hookScope: HookScope,
    public val log: SdkLog,
) : AutoCloseable {
    public val features: List<Feature> get() = featureLifecycle.plan.all()

    public fun isPostFrameComplete(): Boolean = featureLifecycle.isCompleted(StartupPhase.DEFERRED)

    override fun close() {
        moduleScope.close()
        taskScheduler.close()
    }

    public companion object {
        private const val TAG: String = "SdkRuntime"

        public fun install(
            hostClassLoader: ClassLoader,
            spec: BootstrapSpec,
            engine: HookEngine,
            features: List<Feature>,
            storeFactory: (Application, HostEnv) -> ConfigStore,
            log: SdkLog = AndroidSdkLog(),
            moduleScope: ModuleScope? = null,
            onReady: (SdkRuntime) -> Unit = {},
            onFailure: (SdkResult.Failure) -> Unit = {},
        ): SdkResult<Unit> {
            val bootstrap = AndroidBootstrap(engine = engine, log = log)
            val result = bootstrap.initialize(hostClassLoader, spec) { app, env ->
                assemble(app, env, spec, engine, features, storeFactory, log, moduleScope, onReady, onFailure)
            }
            if (result is SdkResult.Failure) {
                runCatching { onFailure(result) }
            }
            return result
        }

        private fun assemble(
            app: Application,
            env: HostEnv,
            spec: BootstrapSpec,
            engine: HookEngine,
            features: List<Feature>,
            storeFactory: (Application, HostEnv) -> ConfigStore,
            log: SdkLog,
            moduleScope: ModuleScope?,
            onReady: (SdkRuntime) -> Unit,
            onFailure: (SdkResult.Failure) -> Unit,
        ) {
            try {
                val store = storeFactory(app, env)
                val scope = moduleScope ?: ModuleScope(errorHandler = { name, error ->
                    log.log(LogLevel.ERROR, TAG, "ModuleScope task '$name' failed", error)
                })
                val eventBus = EventBus { event, error ->
                    log.log(LogLevel.ERROR, TAG, "Event listener failed for ${event::class.simpleName}", error)
                }
                val scheduler = TaskScheduler(errorHandler = { name, error ->
                    log.log(LogLevel.ERROR, TAG, "Scheduled task '$name' failed", error)
                })
                val registry = FeatureRegistry(
                    configStore = store,
                    env = env,
                    framework = engine.info.kind,
                    log = log,
                )
                registry.register(features)
                val lifecycle = FeatureLifecycle(registry, log)
                report(lifecycle.runSyncPhases(), log)
                val tracker = AndroidActivityTracker(app)
                tracker.install()
                val hookScope = HookScope(engine, spec.moduleId) { failure ->
                    log.log(
                        LogLevel.ERROR,
                        TAG,
                        "Hook callback failed: ${failure.stage} ${failure.method.name}",
                        failure.error,
                    )
                }
                val runtime = SdkRuntime(
                    application = app,
                    moduleId = spec.moduleId,
                    engine = engine,
                    env = env,
                    store = store,
                    eventBus = eventBus,
                    taskScheduler = scheduler,
                    featureRegistry = registry,
                    featureLifecycle = lifecycle,
                    activityTracker = tracker,
                    moduleScope = scope,
                    hookScope = hookScope,
                    log = log,
                )
                if (env.processRole == ProcessRole.MAIN) {
                    tracker.awaitFirstResumed { activity ->
                        AndroidFirstFrameAwaiter(activity) { completion ->
                            log.log(LogLevel.INFO, TAG, "First frame: ${completion.reason}")
                            report(lifecycle.runPostFramePhases(), log)
                        }.start()
                    }
                } else {
                    report(lifecycle.runPostFramePhases(), log)
                }
                log.log(
                    LogLevel.INFO,
                    TAG,
                    "SDK ready: host=${env.hostProfile.hostType} ${env.hostProfile.version.versionName}, " +
                        "process=${env.processRole}, features=${runtime.features.size}",
                )
                runCatching { onReady(runtime) }.onFailure { error ->
                    log.log(LogLevel.ERROR, TAG, "onReady callback failed", error)
                }
            } catch (t: Throwable) {
                log.log(LogLevel.ERROR, TAG, "SDK runtime assembly failed", t)
                val failure = SdkResult.Failure(
                    com.yuinijika.qqmodulesdk.api.ErrorCode.INTERNAL,
                    "SDK runtime assembly failed: ${t.message}",
                    t,
                )
                runCatching { onFailure(failure) }
            }
        }

        private fun report(reports: List<PhaseReport>, log: SdkLog) {
            for (phaseReport in reports) {
                for (failure in phaseReport.failures) {
                    log.log(
                        LogLevel.ERROR,
                        TAG,
                        "Phase ${phaseReport.phase} failed: ${failure.featureKey} (${failure.error.message})",
                        failure.error,
                    )
                }
            }
        }
    }
}
