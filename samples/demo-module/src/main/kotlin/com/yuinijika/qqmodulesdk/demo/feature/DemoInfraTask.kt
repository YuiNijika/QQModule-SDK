package com.yuinijika.qqmodulesdk.demo.feature

import com.yuinijika.qqmodulesdk.annotations.Register
import com.yuinijika.qqmodulesdk.demo.DemoModuleRuntime
import com.yuinijika.qqmodulesdk.feature.InfraTask

/** Infrastructure task: always installed, never shown as a user switch. */
@Register
public object DemoInfraTask : InfraTask(
    key = "demo_infra",
    name = "示例基础设施任务",
) {
    override fun install() {
        DemoModuleRuntime.installedInfraTasks += key
    }
}
