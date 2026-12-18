package com.yuinijika.qqmodulesdk.core

import com.yuinijika.qqmodulesdk.api.ErrorCode
import com.yuinijika.qqmodulesdk.api.SdkResult
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.util.concurrent.ConcurrentHashMap

/** One way to locate a host symbol. Candidates are tried in declaration order. */
public sealed class SymbolCandidate {
    public data class Clazz(val className: String) : SymbolCandidate()

    public data class Method(
        val className: String,
        val methodName: String,
        val parameterTypes: List<String>? = null,
        val returnType: String? = null,
        val isStatic: Boolean? = null,
    ) : SymbolCandidate()

    public data class Field(
        val className: String,
        val fieldName: String,
        val isStatic: Boolean? = null,
    ) : SymbolCandidate()
}

/** Named symbol with an ordered list of fallback candidates. */
public data class SymbolSpec(
    public val id: String,
    public val candidates: List<SymbolCandidate>,
    public val description: String = "",
)

/** Result of a successful symbol lookup. */
public sealed class ResolvedSymbol {
    public data class Clazz(val clazz: Class<*>, val candidateIndex: Int) : ResolvedSymbol()
    public data class Method(val method: java.lang.reflect.Method, val candidateIndex: Int) : ResolvedSymbol()
    public data class Field(val field: java.lang.reflect.Field, val candidateIndex: Int) : ResolvedSymbol()
}

/**
 * Resolves [SymbolSpec]s against a host class loader with caching.
 *
 * Failures return [ErrorCode.SYMBOL_NOT_FOUND] with every attempted candidate and
 * its reason in `detail`, so diagnostics can show why a symbol is missing on a
 * specific host version. A resolved symbol is cached by spec id until
 * [clearCache] is called (for example after a hot-patch class loader swap).
 */
public class SymbolResolver(private val classLoader: ClassLoader) {
    private val cache = ConcurrentHashMap<String, ResolvedSymbol>()

    public fun resolve(spec: SymbolSpec): SdkResult<ResolvedSymbol> {
        cache[spec.id]?.let { return SdkResult.ok(it) }
        val attempts = ArrayList<String>()
        if (spec.candidates.isEmpty()) attempts += "no candidates declared"
        for ((index, candidate) in spec.candidates.withIndex()) {
            when (val result = tryResolve(candidate, index)) {
                is Attempt.Hit -> {
                    cache[spec.id] = result.symbol
                    return SdkResult.ok(result.symbol)
                }
                is Attempt.Miss -> attempts += "candidate[$index] $candidate -> ${result.reason}"
            }
        }
        return SdkResult.Failure(
            code = ErrorCode.SYMBOL_NOT_FOUND,
            message = "Cannot resolve symbol '${spec.id}'",
            detail = attempts.joinToString("\n"),
        )
    }

    public fun cachedCount(): Int = cache.size

    public fun clearCache() {
        cache.clear()
    }

    private sealed class Attempt {
        data class Hit(val symbol: ResolvedSymbol) : Attempt()
        data class Miss(val reason: String) : Attempt()
    }

    private fun tryResolve(candidate: SymbolCandidate, index: Int): Attempt = when (candidate) {
        is SymbolCandidate.Clazz -> loadClass(candidate.className)
            ?.let { Attempt.Hit(ResolvedSymbol.Clazz(it, index)) }
            ?: Attempt.Miss("class not found")
        is SymbolCandidate.Method -> resolveMethod(candidate, index)
        is SymbolCandidate.Field -> resolveField(candidate, index)
    }

    private fun resolveMethod(candidate: SymbolCandidate.Method, index: Int): Attempt {
        val owner = loadClass(candidate.className) ?: return Attempt.Miss("class not found")
        val hierarchy = hierarchyOf(owner)
        val expectedParams = candidate.parameterTypes?.map { spec ->
            loadType(spec) ?: return Attempt.Miss("parameter type not found: $spec")
        }
        val expectedReturn = candidate.returnType?.let { spec ->
            loadType(spec) ?: return Attempt.Miss("return type not found: $spec")
        }
        for (type in hierarchy) {
            for (method in type.declaredMethods) {
                if (method.name != candidate.methodName) continue
                if (candidate.isStatic != null && Modifier.isStatic(method.modifiers) != candidate.isStatic) continue
                if (expectedParams != null) {
                    if (method.parameterCount != expectedParams.size) continue
                    var paramsMatch = true
                    for (i in expectedParams.indices) {
                        if (!sameType(method.parameterTypes[i], expectedParams[i])) {
                            paramsMatch = false
                            break
                        }
                    }
                    if (!paramsMatch) continue
                }
                if (expectedReturn != null && !sameType(method.returnType, expectedReturn)) continue
                return Attempt.Hit(ResolvedSymbol.Method(method, index))
            }
        }
        return Attempt.Miss("no matching method on ${candidate.className} (searched ${hierarchy.size} types)")
    }

    private fun resolveField(candidate: SymbolCandidate.Field, index: Int): Attempt {
        val owner = loadClass(candidate.className) ?: return Attempt.Miss("class not found")
        val hierarchy = hierarchyOf(owner)
        for (type in hierarchy) {
            for (field in type.declaredFields) {
                if (field.name != candidate.fieldName) continue
                if (candidate.isStatic != null && Modifier.isStatic(field.modifiers) != candidate.isStatic) continue
                return Attempt.Hit(ResolvedSymbol.Field(field, index))
            }
        }
        return Attempt.Miss("no matching field on ${candidate.className} (searched ${hierarchy.size} types)")
    }

    private fun hierarchyOf(start: Class<*>): List<Class<*>> {
        val result = ArrayList<Class<*>>()
        val seen = HashSet<Class<*>>()
        val queue = ArrayDeque<Class<*>>()
        queue.add(start)
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            if (!seen.add(current)) continue
            result += current
            current.superclass?.let(queue::addLast)
            current.interfaces.forEach(queue::addLast)
        }
        return result
    }

    private fun loadClass(name: String): Class<*>? =
        runCatching { Class.forName(name, false, classLoader) }.getOrNull()

    private fun loadType(name: String): Class<*>? {
        PRIMITIVES[name]?.let { return it }
        if (name.endsWith("[]")) {
            val component = loadType(name.dropLast(2)) ?: return null
            return java.lang.reflect.Array.newInstance(component, 0).javaClass
        }
        if (name.startsWith("[")) {
            return runCatching { Class.forName(name, false, classLoader) }.getOrNull()
        }
        return loadClass(name)
    }

    private fun sameType(actual: Class<*>, expected: Class<*>): Boolean =
        actual == expected || boxed(actual) == boxed(expected)

    private fun boxed(type: Class<*>): Class<*> = BOXED[type] ?: type

    private companion object {
        val PRIMITIVES: Map<String, Class<*>> = mapOf(
            "void" to Void.TYPE,
            "boolean" to Boolean::class.javaPrimitiveType!!,
            "byte" to Byte::class.javaPrimitiveType!!,
            "short" to Short::class.javaPrimitiveType!!,
            "int" to Int::class.javaPrimitiveType!!,
            "long" to Long::class.javaPrimitiveType!!,
            "float" to Float::class.javaPrimitiveType!!,
            "double" to Double::class.javaPrimitiveType!!,
            "char" to Char::class.javaPrimitiveType!!,
        )

        val BOXED: Map<Class<*>, Class<*>> = mapOf(
            Boolean::class.javaPrimitiveType!! to java.lang.Boolean::class.java,
            Byte::class.javaPrimitiveType!! to java.lang.Byte::class.java,
            Short::class.javaPrimitiveType!! to java.lang.Short::class.java,
            Int::class.javaPrimitiveType!! to java.lang.Integer::class.java,
            Long::class.javaPrimitiveType!! to java.lang.Long::class.java,
            Float::class.javaPrimitiveType!! to java.lang.Float::class.java,
            Double::class.javaPrimitiveType!! to java.lang.Double::class.java,
            Char::class.javaPrimitiveType!! to java.lang.Character::class.java,
        )
    }
}
