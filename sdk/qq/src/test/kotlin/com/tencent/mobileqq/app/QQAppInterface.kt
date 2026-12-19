package com.tencent.mobileqq.app

class QQAppInterface(
    private val uin: String,
    private val nickname: String?,
    val services: MutableMap<Class<*>, Any> = HashMap(),
    val handlers: MutableMap<String, Any> = HashMap(),
) {
    fun getCurrentUin(): String = uin

    fun getCurrentNickname(): String? = nickname

    fun getRuntimeService(clazz: Class<*>, name: String): Any? = services[clazz]

    fun getBusinessHandler(className: String): Any? = handlers[className]
}
