package com.yuinijika.qqmodulesdk.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.ConcurrentHashMap

class ServletRegistrarTest {
    private class FakeContainer {
        val managedServlet: ConcurrentHashMap<String, Any> = ConcurrentHashMap()
    }

    private class FakeRuntime {
        val container = FakeContainer()
        fun getServletContainer(): FakeContainer = container
    }

    class FakeServlet {
        var initialized: Pair<Any, Any>? = null
        var created = false

        fun init(runtime: Any, container: Any) {
            initialized = runtime to container
        }

        fun onCreate() {
            created = true
        }
    }

    @Test
    fun injectsServletIntoHostContainer() {
        val runtime = FakeRuntime()
        val result = ServletRegistrar().register(runtime, FakeServlet::class.java)
        assertTrue(result.isSuccess)
        val servlet = result.getOrNull() as FakeServlet
        assertNotNull(runtime.container.managedServlet[FakeServlet::class.java.name])
        assertEquals(runtime, servlet.initialized?.first)
        assertEquals(runtime.container, servlet.initialized?.second)
        assertTrue(servlet.created)
    }
}
