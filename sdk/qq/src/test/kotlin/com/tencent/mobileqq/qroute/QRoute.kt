package com.tencent.mobileqq.qroute

object QRoute {
    private val registry = HashMap<Class<*>, Any>()

    @JvmStatic
    fun api(clazz: Class<*>): Any? = registry[clazz]

    @JvmStatic
    fun register(clazz: Class<*>, impl: Any) {
        registry[clazz] = impl
    }

    @JvmStatic
    fun clear() {
        registry.clear()
    }
}
