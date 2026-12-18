package com.yuinijika.qqmodulesdk.demo.feature

import com.yuinijika.qqmodulesdk.annotations.Register
import com.yuinijika.qqmodulesdk.feature.Feature

/** Demonstrates that `@Register(enabled = false)` keeps a feature out of the generated list. */
@Register(enabled = false)
public object DemoDisabledFeature : Feature(
    key = "demo_disabled",
    name = "示例：未启用功能",
    description = "不会进入 GeneratedFeatureList。",
) {
    override fun install() {
        error("Disabled feature must never be installed")
    }
}
