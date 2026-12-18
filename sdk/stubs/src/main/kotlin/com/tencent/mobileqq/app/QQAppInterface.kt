package com.tencent.mobileqq.app

/** Compile-only stub of the legacy application runtime interface. */
public open class QQAppInterface {
    public open fun getCurrentUin(): String = ""

    public open fun getCurrentNickname(): String? = null

    public open fun getRuntimeService(clazz: Class<*>, name: String): Any? = null
}
