package com.tencent.util

object QQToastUtil {
    val calls = mutableListOf<Pair<Int, String>>()

    @JvmStatic
    fun showQQToastInUiThread(type: Int, message: String) {
        calls += type to message
    }
}
