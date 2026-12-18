package com.yuinijika.qqmodulesdk.core

import com.yuinijika.qqmodulesdk.api.ErrorCode
import com.yuinijika.qqmodulesdk.api.SdkResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SymbolResolverTest {
    @Suppress("unused")
    private open class ParentHost {
        @JvmField
        val baseToken: String = "base"

        fun inherited(arg: String): Int = arg.length
    }

    @Suppress("unused")
    private class HostImpl : ParentHost() {
        fun overload(value: Int): String = "int"

        fun overload(value: String): String = "string"

        fun withArray(bytes: ByteArray): String = "array"

        companion object {
            @JvmField
            val staticToken: String = "static"
        }
    }

    private val resolver = SymbolResolver(SymbolResolverTest::class.java.classLoader)
    private val className = HostImpl::class.java.name
    private val parentName = ParentHost::class.java.name

    @Test
    fun resolvesOverloadsByParameterTypesAndFallsBackAcrossCandidates() {
        val spec = SymbolSpec(
            id = "overload",
            candidates = listOf(
                SymbolCandidate.Method(
                    className = "com.example.Missing",
                    methodName = "overload",
                    parameterTypes = listOf("java.lang.String"),
                ),
                SymbolCandidate.Method(
                    className = className,
                    methodName = "overload",
                    parameterTypes = listOf("int"),
                    returnType = "java.lang.String",
                ),
            ),
        )
        val result = resolver.resolve(spec)
        assertTrue(result is SdkResult.Success)
        val symbol = (result as SdkResult.Success).value as ResolvedSymbol.Method
        assertEquals("overload", symbol.method.name)
        assertEquals(Int::class.javaPrimitiveType!!, symbol.method.parameterTypes.single())
        assertEquals(1, symbol.candidateIndex)
    }

    @Test
    fun resolvesIntoSingleOverloadWithJavaTypeName() {
        val spec = SymbolSpec(
            id = "stringOverload",
            candidates = listOf(
                SymbolCandidate.Method(
                    className = className,
                    methodName = "overload",
                    parameterTypes = listOf("java.lang.String"),
                ),
            ),
        )
        val symbol = (resolver.resolve(spec) as SdkResult.Success).value as ResolvedSymbol.Method
        assertEquals(java.lang.String::class.java, symbol.method.parameterTypes.single())
    }

    @Test
    fun resolvesInheritedMethodAndArrayParameter() {
        val inherited = SymbolSpec(
            id = "inherited",
            candidates = listOf(
                SymbolCandidate.Method(
                    className = className,
                    methodName = "inherited",
                    parameterTypes = listOf("java.lang.String"),
                ),
            ),
        )
        val method = (resolver.resolve(inherited) as SdkResult.Success).value as ResolvedSymbol.Method
        assertEquals("inherited", method.method.name)

        val array = SymbolSpec(
            id = "array",
            candidates = listOf(
                SymbolCandidate.Method(
                    className = className,
                    methodName = "withArray",
                    parameterTypes = listOf("byte[]"),
                ),
            ),
        )
        assertTrue(resolver.resolve(array) is SdkResult.Success)
    }

    @Test
    fun resolvesFieldsIncludingInheritedAndStatic() {
        val staticField = SymbolSpec(
            id = "staticToken",
            candidates = listOf(
                SymbolCandidate.Field(className = className, fieldName = "staticToken", isStatic = true),
            ),
        )
        val field = (resolver.resolve(staticField) as SdkResult.Success).value as ResolvedSymbol.Field
        assertEquals("staticToken", field.field.name)

        val inherited = SymbolSpec(
            id = "baseToken",
            candidates = listOf(
                SymbolCandidate.Field(className = className, fieldName = "baseToken", isStatic = false),
            ),
        )
        assertTrue(resolver.resolve(inherited) is SdkResult.Success)
        // wrong static flag must not match
        val wrongStatic = SymbolSpec(
            id = "wrongStatic",
            candidates = listOf(
                SymbolCandidate.Field(className = className, fieldName = "staticToken", isStatic = false),
            ),
        )
        assertTrue(resolver.resolve(wrongStatic) is SdkResult.Failure)
    }

    @Test
    fun resolvesClassAndReportsAllAttemptsOnFailure() {
        val clazz = resolver.resolve(
            SymbolSpec("klass", listOf(SymbolCandidate.Clazz(parentName)), "parent"),
        )
        assertNotNull(clazz.getOrNull())
        assertTrue((clazz.getOrNull() as ResolvedSymbol.Clazz).clazz == ParentHost::class.java)

        val missing = resolver.resolve(
            SymbolSpec(
                id = "missing",
                candidates = listOf(
                    SymbolCandidate.Method(className = "com.example.Missing", methodName = "x"),
                    SymbolCandidate.Method(className = className, methodName = "noSuchMethod"),
                    SymbolCandidate.Field(className = className, fieldName = "noSuchField"),
                ),
            ),
        )
        val failure = missing as SdkResult.Failure
        assertEquals(ErrorCode.SYMBOL_NOT_FOUND, failure.code)
        val detail = failure.detail.orEmpty()
        assertTrue(detail.contains("candidate[0]"))
        assertTrue(detail.contains("candidate[1]"))
        assertTrue(detail.contains("candidate[2]"))
        assertTrue(detail.contains("com.example.Missing"))
    }

    @Test
    fun cachesResolvedSymbolsUntilCleared() {
        val spec = SymbolSpec("cached", listOf(SymbolCandidate.Clazz(parentName)))
        resolver.clearCache()
        assertEquals(0, resolver.cachedCount())
        resolver.resolve(spec)
        resolver.resolve(spec)
        assertEquals(1, resolver.cachedCount())
        resolver.clearCache()
        assertEquals(0, resolver.cachedCount())
    }
}
