package com.yuinijika.qqmodulesdk.core

import java.lang.reflect.InvocationHandler
import java.lang.reflect.Method
import java.lang.reflect.Proxy

/** Reflection toolbox shared by host adapters (property/method/constructor lookup with callback proxies). */
public object HostReflection {
    public fun loadClass(loader: ClassLoader, name: String): Class<*>? =
        runCatching { Class.forName(name, false, loader) }.getOrNull()

    /** Reads a Kotlin/Java property via `getX` / `isX` / `x`, then falls back to a field. */
    public fun readPropertyOrNull(target: Any?, name: String): Any? {
        target ?: return null
        val clazz = target.javaClass
        val capitalized = name.replaceFirstChar { it.uppercaseChar() }
        for (candidate in listOf("get$capitalized", "is$capitalized", name)) {
            val method = findMethod(clazz, candidate, emptyList()) ?: continue
            val value = runCatching {
                method.isAccessible = true
                method.invoke(target)
            }.getOrNull()
            return value
        }
        return readFieldOrNull(clazz, target, name)
    }

    private fun readFieldOrNull(start: Class<*>, target: Any, name: String): Any? {
        var current: Class<*>? = start
        while (current != null) {
            val field = current.declaredFields.firstOrNull { it.name == name }
            if (field != null) {
                return runCatching {
                    field.isAccessible = true
                    field.get(target)
                }.getOrNull()
            }
            current = current.superclass
        }
        return null
    }

    public fun findMethod(start: Class<*>, name: String, args: List<Any?>): Method? {
        for (method in allMethods(start)) {
            if (method.name != name) continue
            if (method.parameterCount != args.size) continue
            if (method.parameterTypes.indices.all { index -> compatible(method.parameterTypes[index], args[index]) }) {
                return method
            }
        }
        return null
    }

    public fun allMethods(start: Class<*>): List<Method> {
        val result = ArrayList<Method>()
        val seen = HashSet<String>()
        fun visit(type: Class<*>?) {
            if (type == null || type == Any::class.java) return
            for (method in type.declaredMethods) {
                if (method.isSynthetic) continue
                val key = method.name + method.parameterTypes.joinToString(",") { it.name }
                if (seen.add(key)) result += method
            }
            visit(type.superclass)
            type.interfaces.forEach(::visit)
        }
        visit(start)
        return result
    }

    public fun invokeMethod(target: Any, name: String, vararg args: Any?): Any? {
        val method = findMethod(target.javaClass, name, args.toList())
            ?: throw NoSuchMethodException("$name(${args.size} args) not found on ${target.javaClass.name}")
        method.isAccessible = true
        return method.invoke(target, *args)
    }

    /**
     * Invokes [name] with [fixedArgs], optionally supplying a no-op proxy for a
     * trailing callback interface parameter (for host APIs such as `IOperateCallback`).
     */
    public fun invokeMethodAllowingCallback(target: Any, name: String, vararg fixedArgs: Any?): Any? {
        val exact = findMethod(target.javaClass, name, fixedArgs.toList())
        if (exact != null) {
            exact.isAccessible = true
            return exact.invoke(target, *fixedArgs)
        }
        val args = fixedArgs.toList()
        val method = allMethods(target.javaClass).firstOrNull { candidate ->
            candidate.name == name &&
                candidate.parameterCount == args.size + 1 &&
                args.indices.all { index -> compatible(candidate.parameterTypes[index], args[index]) } &&
                candidate.parameterTypes.last().isInterface
        } ?: throw NoSuchMethodException("$name with optional callback not found on ${target.javaClass.name}")
        val callbackType = method.parameterTypes.last()
        val callback = Proxy.newProxyInstance(
            callbackType.classLoader,
            arrayOf<Class<*>>(callbackType),
            InvocationHandler { _, callbackMethod, _ -> defaultReturnValue(callbackMethod.returnType) },
        )
        method.isAccessible = true
        return method.invoke(target, *fixedArgs, callback)
    }

    /** Writes a property through its setter (`setX`) or falls back to walking fields. */
    public fun writePropertyOrNull(target: Any?, name: String, value: Any?): Boolean {
        target ?: return false
        val clazz = target.javaClass
        val capitalized = name.replaceFirstChar { it.uppercaseChar() }
        val setter = findMethod(clazz, "set$capitalized", listOf(value))
        if (setter != null) {
            setter.isAccessible = true
            return runCatching {
                setter.invoke(target, value)
                true
            }.getOrDefault(false)
        }
        var current: Class<*>? = clazz
        while (current != null) {
            val field = current.declaredFields.firstOrNull { it.name == name }
            if (field != null) {
                return runCatching {
                    field.isAccessible = true
                    field.set(target, value)
                    true
                }.getOrDefault(false)
            }
            current = current.superclass
        }
        return false
    }

    /** Resolves an enum constant by name from a host class loader. */
    public fun enumConstant(loader: ClassLoader, className: String, name: String): Any? {
        val clazz = loadClass(loader, className) ?: return null
        val constants = runCatching { clazz.enumConstants }.getOrNull() ?: return null
        return constants.firstOrNull { (it as? Enum<*>)?.name == name }
    }

    /** Creates a dynamic proxy for a host callback interface, delegating to [handler]. */
    public fun proxy(
        loader: ClassLoader,
        interfaceName: String,
        handler: (Method, Array<out Any?>?) -> Any?,
    ): Any? {
        val iface = loadClass(loader, interfaceName) ?: return null
        return Proxy.newProxyInstance(
            iface.classLoader ?: loader,
            arrayOf<Class<*>>(iface),
            InvocationHandler { _, method, args -> handler(method, args) },
        )
    }

    public fun invokeStatic(loader: ClassLoader, className: String, name: String, vararg args: Any?): Any? {
        val clazz = loadClass(loader, className) ?: throw ClassNotFoundException(className)
        val method = findMethod(clazz, name, args.toList())
            ?: throw NoSuchMethodException("$className.$name(${args.size} args) not found")
        method.isAccessible = true
        return method.invoke(null, *args)
    }

    /** Tries [classNames] in order and constructs the first class with a compatible constructor. */
    public fun newInstance(loader: ClassLoader, classNames: List<String>, vararg args: Any?): Any? {
        for (name in classNames) {
            val clazz = loadClass(loader, name) ?: continue
            val constructor = clazz.declaredConstructors.firstOrNull { candidate ->
                candidate.parameterCount == args.size &&
                    candidate.parameterTypes.indices.all { index -> compatible(candidate.parameterTypes[index], args[index]) }
            } ?: continue
            constructor.isAccessible = true
            return constructor.newInstance(*args)
        }
        return null
    }

    private fun compatible(param: Class<*>, arg: Any?): Boolean {
        if (arg == null) return !param.isPrimitive
        return boxed(param).isInstance(arg)
    }

    private fun defaultReturnValue(type: Class<*>): Any? = when (type) {
        Void.TYPE -> null
        java.lang.Boolean.TYPE -> false
        java.lang.Byte.TYPE -> 0.toByte()
        java.lang.Short.TYPE -> 0.toShort()
        java.lang.Integer.TYPE -> 0
        java.lang.Long.TYPE -> 0L
        java.lang.Float.TYPE -> 0f
        java.lang.Double.TYPE -> 0.0
        java.lang.Character.TYPE -> '\u0000'
        else -> null
    }

    private fun boxed(type: Class<*>): Class<*> = BOXED[type] ?: type

    private val BOXED: Map<Class<*>, Class<*>> = mapOf(
        java.lang.Boolean.TYPE to java.lang.Boolean::class.java,
        java.lang.Byte.TYPE to java.lang.Byte::class.java,
        java.lang.Short.TYPE to java.lang.Short::class.java,
        java.lang.Integer.TYPE to java.lang.Integer::class.java,
        java.lang.Long.TYPE to java.lang.Long::class.java,
        java.lang.Float.TYPE to java.lang.Float::class.java,
        java.lang.Double.TYPE to java.lang.Double::class.java,
        java.lang.Character.TYPE to java.lang.Character::class.java,
    )
}
