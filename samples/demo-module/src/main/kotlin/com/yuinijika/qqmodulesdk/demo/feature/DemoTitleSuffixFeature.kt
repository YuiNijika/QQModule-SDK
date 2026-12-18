package com.yuinijika.qqmodulesdk.demo.feature

import android.app.Activity
import com.yuinijika.qqmodulesdk.annotations.Register
import com.yuinijika.qqmodulesdk.demo.DemoModuleRuntime
import com.yuinijika.qqmodulesdk.feature.Feature

/** Appends the configured suffix to every Activity title. */
@Register
public object DemoTitleSuffixFeature : Feature(
    key = "demo_title_suffix",
    name = "示例：窗口标题后缀",
    description = "在 Activity 标题后追加自定义后缀。",
    defaultEnabled = true,
) {
    private var suffix by stringOption(settingKey = "suffix", name = "后缀", defaultValue = "SDK")

    override fun install() {
        val scope = DemoModuleRuntime.requireHookScope()
        val setTitle = Activity::class.java.getDeclaredMethod("setTitle", CharSequence::class.java)
        with(scope) {
            setTitle.before { param ->
                val title = param.args.firstOrNull() as? CharSequence ?: return@before
                val ending = suffix
                if (ending.isNotBlank()) param.args[0] = "$title · $ending"
            }
        }
    }
}
