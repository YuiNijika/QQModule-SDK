package com.yuinijika.qqmodulesdk.demo

import com.yuinijika.qqmodulesdk.api.qq.QqServices
import com.yuinijika.qqmodulesdk.hook.HookScope
import java.util.concurrent.ConcurrentHashMap

/** Process-local state shared by the demo entry point and its features. */
internal object DemoModuleRuntime {
    @Volatile
    var hookScope: HookScope? = null

    val installedInfraTasks: MutableSet<String> = ConcurrentHashMap.newKeySet()

    @Volatile
    var qq: QqServices? = null

    fun requireHookScope(): HookScope =
        hookScope ?: error("Demo hook scope is not ready; features must be installed after bootstrap")
}
