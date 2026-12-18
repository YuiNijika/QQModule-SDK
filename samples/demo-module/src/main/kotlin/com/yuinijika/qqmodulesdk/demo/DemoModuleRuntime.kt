package com.yuinijika.qqmodulesdk.demo

import com.yuinijika.qqmodulesdk.api.ConfigStore
import com.yuinijika.qqmodulesdk.api.HostEnv
import com.yuinijika.qqmodulesdk.api.qq.QqServices
import com.yuinijika.qqmodulesdk.feature.FeatureRegistry
import com.yuinijika.qqmodulesdk.hook.HookEngine
import com.yuinijika.qqmodulesdk.hook.HookScope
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

    val installedInfraTasks: MutableSet<String> = ConcurrentHashMap.newKeySet()

    fun requireHookScope(): HookScope =
        hookScope ?: error("Demo hook scope is not ready; features must be installed after bootstrap")
}
