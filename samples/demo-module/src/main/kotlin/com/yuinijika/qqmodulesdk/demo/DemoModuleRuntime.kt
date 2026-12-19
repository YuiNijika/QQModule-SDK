package com.yuinijika.qqmodulesdk.demo

import com.yuinijika.qqmodulesdk.api.ConfigStore
import com.yuinijika.qqmodulesdk.api.HostEnv
import com.yuinijika.qqmodulesdk.api.qq.QqServices
import com.yuinijika.qqmodulesdk.event.EventBus
import com.yuinijika.qqmodulesdk.feature.FeatureLifecycle
import com.yuinijika.qqmodulesdk.feature.FeatureRegistry
import com.yuinijika.qqmodulesdk.hook.HookEngine
import com.yuinijika.qqmodulesdk.hook.HookScope
import com.yuinijika.qqmodulesdk.runtime.AndroidActivityTracker
import com.yuinijika.qqmodulesdk.runtime.ModuleScope
import com.yuinijika.qqmodulesdk.runtime.SdkRuntime
import com.yuinijika.qqmodulesdk.task.TaskScheduler
import java.util.concurrent.ConcurrentHashMap

/** Process-local state shared by the demo entry point, features and debug UI. */
internal object DemoModuleRuntime {
    @Volatile
    var hookScope: HookScope? = null

    @Volatile
    var engine: HookEngine? = null

    @Volatile
    var env: HostEnv? = null

    @Volatile
    var featureRegistry: FeatureRegistry? = null

    @Volatile
    var store: ConfigStore? = null

    @Volatile
    var qq: QqServices? = null

    @Volatile
    var eventBus: EventBus? = null

    @Volatile
    var scheduler: TaskScheduler? = null

    @Volatile
    var featureLifecycle: FeatureLifecycle? = null

    @Volatile
    var activityTracker: AndroidActivityTracker? = null

    @Volatile
    var moduleScope: ModuleScope? = null

    @Volatile
    var menuStatus: String = ""

    val installedInfraTasks: MutableSet<String> = ConcurrentHashMap.newKeySet()

    val postFrameTasks: MutableSet<String> = ConcurrentHashMap.newKeySet()

    fun attach(runtime: SdkRuntime) {
        hookScope = runtime.hookScope
        engine = runtime.engine
        env = runtime.env
        store = runtime.store
        eventBus = runtime.eventBus
        scheduler = runtime.taskScheduler
        featureRegistry = runtime.featureRegistry
        featureLifecycle = runtime.featureLifecycle
        activityTracker = runtime.activityTracker
        moduleScope = runtime.moduleScope
    }

    fun requireHookScope(): HookScope =
        hookScope ?: error("Demo hook scope is not ready; features must be installed after bootstrap")
}
