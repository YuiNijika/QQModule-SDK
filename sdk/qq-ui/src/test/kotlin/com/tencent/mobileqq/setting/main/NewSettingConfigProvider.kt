package com.tencent.mobileqq.setting.main

import android.content.Context
import com.tencent.mobileqq.setting.processor.SimpleItemProcessor

class SettingGroup(
    val items: List<Any>,
    val title: CharSequence?,
    val bottom: CharSequence?,
    val type: Int,
    val marker: Any?,
)

class NewSettingConfigProvider {
    fun build(context: Context): MutableList<Any> = mutableListOf(
        SettingGroup(
            listOf(SimpleItemProcessor(context, 1, "账号与安全", 10, "sub")),
            "账号与安全",
            null,
            4,
            null,
        ),
        SettingGroup(
            listOf(SimpleItemProcessor(context, 2, "通用", 11, "sub")),
            "通用",
            null,
            4,
            null,
        ),
    )
}
