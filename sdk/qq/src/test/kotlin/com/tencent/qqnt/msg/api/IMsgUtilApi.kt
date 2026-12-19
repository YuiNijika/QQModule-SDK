package com.tencent.qqnt.msg.api

interface IMsgUtilApi {
    fun createTextElement(text: String): Any
    fun createAtTextElement(text: String, uid: String, atType: Int): Any
    fun createPicElement(path: String, isOriginal: Boolean, picType: Int): Any
    fun createPttElement(path: String, durationMs: Int, waveAmplitudes: ArrayList<Byte>): Any
    fun createVideoElement(path: String): Any
    fun createFileElement(path: String): Any
    fun createReplyElement(msgId: Long): Any
    fun createArkElement(data: Any): Any
}
