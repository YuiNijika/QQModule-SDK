package com.tencent.mobileqq.app

class CardHandler {
    val zanCalls = mutableListOf<List<Any?>>()

    fun sendZan(selfUin: Long, targetUin: Long, payload: ByteArray, relation: Int, count: Int, source: Int) {
        zanCalls += listOf(selfUin, targetUin, payload, relation, count, source)
    }
}
