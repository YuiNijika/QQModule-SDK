package com.yuinijika.qqmodulesdk.demo.feature

import com.yuinijika.qqmodulesdk.annotations.Register
import com.yuinijika.qqmodulesdk.api.StartupPhase
import com.yuinijika.qqmodulesdk.demo.DemoModuleRuntime
import com.yuinijika.qqmodulesdk.feature.Feature

/** Installed after deferred work; records itself for the debug panel. */
@Register
public object DemoBackgroundFeature : Feature(
    key = "demo_background",
    name = "示例：后台安装",
    description = "BACKGROUND 阶段演示，在 DEFERRED 之后安装。",
    defaultEnabled = true,
    phase = StartupPhase.BACKGROUND,
) {
    override fun install() {
        DemoModuleRuntime.postFrameTasks += key
    }
}
