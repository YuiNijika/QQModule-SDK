package com.tencent.mobileqq.paiyipai

class PaiYiPaiHandler {
    val calls = mutableListOf<List<Any?>>()

    fun sendPoke(toUin: String, peerUin: String, chatType: Int, action: Int) {
        calls += listOf(toUin, peerUin, chatType, action)
    }
}
