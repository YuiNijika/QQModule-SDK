package com.yuinijika.qqmodulesdk.runtime

import android.app.Application
import android.content.Context
import com.yuinijika.qqmodulesdk.api.ErrorCode
import com.yuinijika.qqmodulesdk.api.HostEnv
import com.yuinijika.qqmodulesdk.api.HostType
import com.yuinijika.qqmodulesdk.api.LogLevel
import com.yuinijika.qqmodulesdk.api.SdkLog
import com.yuinijika.qqmodulesdk.api.SdkResult
import com.yuinijika.qqmodulesdk.core.ErrorPhase
import com.yuinijika.qqmodulesdk.core.ErrorStore
import com.yuinijika.qqmodulesdk.hook.HookEngine
import com.yuinijika.qqmodulesdk.hook.Unhook
import dalvik.system.BaseDexClassLoader
import java.util.concurrent.atomic.AtomicBoolean

/** Static configuration of one SDK bootstrap inside a host process. */
public data class BootstrapSpec(
    public val moduleId: String,
    /** Optional explicit data directory; defaults to [ModulePaths.dataDir] under host files. */
    public val moduleDataPath: String? = null,
    public val hostType: HostType? = null,
    public val accountUin: String? = null,
) {
    public companion object {
        public fun default(application: Application, moduleId: String): BootstrapSpec = BootstrapSpec(
            moduleId = moduleId,
            moduleDataPath = ModulePaths.dataDir(application.filesDir, moduleId).absolutePath,
        )
    }
}

/**
 * Host startup bootstrap shared by all hook engines.
 *
 * Order of operations (mirrors the proven Xposed module bootstrap):
 * 1. If the host loads classes through a QFix/Tinker wrapper, hook its
 *    `attachBaseContext(Context)` and watch newly created [BaseDexClassLoader]s
 *    to capture the real runtime class loader after hot patches are applied.
 * 2. Otherwise use the class loader passed in by the framework entry point.
 * 3. Hook `BaseApplicationImpl.onCreate()` and, once it has returned, build the
 *    [HostEnv] and hand it to [onReady]. `onReady` is called at most once.
 *
 * The bootstrap only collects environment; action planning and installation are
 * done by higher layers in [onReady].
 */
public class AndroidBootstrap(
    private val engine: HookEngine,
    private val log: SdkLog = AndroidSdkLog(),
    private val errors: ErrorStore = ErrorStore(),
) {
    private val prepareStarted = AtomicBoolean(false)
    private val classLoaderCaptured = AtomicBoolean(false)
    private val readyDelivered = AtomicBoolean(false)

    public fun initialize(
        hostClassLoader: ClassLoader,
        spec: BootstrapSpec,
        onReady: (Application, HostEnv) -> Unit,
    ): SdkResult<Unit> {
        val qfixClass = findQfixApplicationClass(hostClassLoader)
        if (qfixClass == null) {
            return prepare(hostClassLoader, spec, onReady)
        }
        return try {
            installAttachHooks(qfixClass, spec, onReady)
            SdkResult.ok(Unit)
        } catch (t: Throwable) {
            report(spec, "QFix attach hooks failed, falling back to entry class loader", t)
            prepare(hostClassLoader, spec, onReady)
        }
    }

    private fun installAttachHooks(
        qfixClass: Class<*>,
        spec: BootstrapSpec,
        onReady: (Application, HostEnv) -> Unit,
    ) {
        val attach = qfixClass.getDeclaredMethod("attachBaseContext", Context::class.java)
        val constructorUnhooks = ArrayList<Unhook>()

        engine.hookBefore(attach) {
            for (constructor in BaseDexClassLoader::class.java.declaredConstructors) {
                constructorUnhooks += engine.hookAfter(constructor) { param ->
                    val loader = param.thisObject as? ClassLoader ?: return@hookAfter
                    if (isHostRuntimeLoader(loader) && classLoaderCaptured.compareAndSet(false, true)) {
                        prepare(loader, spec, onReady)
                    }
                }
            }
        }
        engine.hookAfter(attach) { param ->
            constructorUnhooks.forEach { runCatching { it.unhook() } }
            constructorUnhooks.clear()
            if (classLoaderCaptured.compareAndSet(false, true)) {
                val context = param.args.firstOrNull() as? Context
                val loader = context?.classLoader
                if (loader == null) {
                    report(spec, "attachBaseContext produced no class loader", null)
                } else {
                    prepare(loader, spec, onReady)
                }
            }
        }
    }

    private fun prepare(
        loader: ClassLoader,
        spec: BootstrapSpec,
        onReady: (Application, HostEnv) -> Unit,
    ): SdkResult<Unit> {
        if (!prepareStarted.compareAndSet(false, true)) return SdkResult.ok(Unit)
        return try {
            val applicationClass = loader.loadClass(BASE_APPLICATION_CLASS)
            val onCreate = applicationClass.getDeclaredMethod("onCreate")
            engine.hookAfter(onCreate) { param ->
                val application = param.thisObject as? Application ?: return@hookAfter
                if (!readyDelivered.compareAndSet(false, true)) return@hookAfter
                runCatching { engine.onApplicationCreate() }
                    .onFailure { report(spec, "engine.onApplicationCreate failed", it) }
                val env = AndroidHostEnv(
                    application = application,
                    hostClassLoader = loader,
                    moduleId = spec.moduleId,
                    moduleDataPath = spec.moduleDataPath
                        ?: ModulePaths.dataDir(application.filesDir, spec.moduleId).absolutePath,
                    accountUin = spec.accountUin,
                    hostTypeOverride = spec.hostType,
                )
                try {
                    onReady(application, env)
                } catch (t: Throwable) {
                    report(spec, "onReady callback failed", t)
                }
            }
            SdkResult.ok(Unit)
        } catch (t: Throwable) {
            prepareStarted.set(false)
            report(spec, "failed to hook $BASE_APPLICATION_CLASS.onCreate", t)
            SdkResult.Failure(ErrorCode.INTERNAL, "Bootstrap failed: ${t.message}", t)
        }
    }

    private fun findQfixApplicationClass(hostClassLoader: ClassLoader): Class<*>? {
        for (name in QFIX_CLASSES) {
            val clazz = runCatching { hostClassLoader.loadClass(name) }.getOrNull() ?: continue
            val hasAttach = runCatching {
                clazz.getDeclaredMethod("attachBaseContext", Context::class.java)
            }.isSuccess
            if (hasAttach) return clazz
        }
        return null
    }

    private fun isHostRuntimeLoader(loader: ClassLoader): Boolean {
        if (loader === AndroidBootstrap::class.java.classLoader) return false
        val name = loader.javaClass.name
        if (name.contains("TinkerClassLoader") || name.contains("DelegateLastClassLoader")) return true
        return loader.toString().contains("com.tencent.")
    }

    private fun report(spec: BootstrapSpec, message: String, error: Throwable?) {
        errors.report(spec.moduleId, ErrorPhase.OTHER, message, error)
        log.log(LogLevel.ERROR, TAG, message, error)
    }

    private companion object {
        const val TAG: String = "QQModuleSdk"
        const val BASE_APPLICATION_CLASS: String = "com.tencent.common.app.BaseApplicationImpl"
        val QFIX_CLASSES: List<String> = listOf(
            "com.tencent.common.app.QFixApplicationImplProxy",
            "com.tencent.common.app.QFixApplicationImpl",
        )
    }
}
