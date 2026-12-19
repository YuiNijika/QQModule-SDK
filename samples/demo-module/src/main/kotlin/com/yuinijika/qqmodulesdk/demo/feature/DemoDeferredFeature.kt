package com.yuinijika.qqmodulesdk.demo.feature

import com.yuinijika.qqmodulesdk.annotations.Register
import com.yuinijika.qqmodulesdk.api.StartupPhase
import com.yuinijika.qqmodulesdk.demo.DemoModuleRuntime
import com.yuinijika.qqmodulesdk.feature.Feature

/** Installed after the first host frame; records itself for the debug panel. */
@Register
public object DemoDeferredFeature : Feature(
    key = "demo_deferred",
    name = "示例：首帧后安装",
    description = "DEFERRED 阶段演示，首帧完成后安装。",
    defaultEnabled = true,
    phase = StartupPhase.DEFERRED,
) {
    override fun install() {
        DemoModuleRuntime.postFrameTasks += key
    }
}
