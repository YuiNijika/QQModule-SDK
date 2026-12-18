package com.tencent.mobileqq.setting.processor

import android.content.Context

class SimpleItemProcessor(
    val context: Context,
    val id: Int,
    val title: CharSequence,
    val iconRes: Int,
    val subtitle: String? = null,
) {
    var clickListener: kotlin.jvm.functions.Function0<*>? = null

    fun setOnClickListener(listener: kotlin.jvm.functions.Function0<*>) {
        clickListener = listener
    }
}
