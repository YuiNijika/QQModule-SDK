package com.yuinijika.qqmodulesdk.protocol

import com.yuinijika.qqmodulesdk.api.ErrorCode
import com.yuinijika.qqmodulesdk.api.SdkResult
import com.yuinijika.qqmodulesdk.core.HostReflection
import com.yuinijika.qqmodulesdk.hook.HookEngine
import com.yuinijika.qqmodulesdk.hook.HookScope
import com.yuinijika.qqmodulesdk.hook.Unhook
import java.lang.reflect.Member

/** Hooks request/response SSO message methods and forwards the first argument. */
public class ServiceMsgInterceptor(private val scope: HookScope) {
    public fun installRequest(
        method: Member,
        priority: Int = HookEngine.DEFAULT_PRIORITY,
        onMessage: (Any) -> Unit,
    ): Unhook = intercept(method, priority, onMessage)

    public fun installResponse(
        method: Member,
        priority: Int = HookEngine.DEFAULT_PRIORITY,
        onMessage: (Any) -> Unit,
    ): Unhook = intercept(method, priority, onMessage)

    private fun intercept(method: Member, priority: Int, onMessage: (Any) -> Unit): Unhook = with(scope) {
        method.after(priority) { param ->
            val message = param.args.firstOrNull() ?: return@after
            onMessage(message)
        }
    }
}

/** Injects a servlet instance into the host `ServletContainer.managedServlet` map. */
public class ServletRegistrar {
    public fun register(runtime: Any, servletClass: Class<*>): SdkResult<Any> = try {
        val container = HostReflection.invokeMethod(runtime, "getServletContainer")
            ?: return SdkResult.Failure(ErrorCode.NOT_READY, "Host runtime returned no ServletContainer")
        val managed = HostReflection.readPropertyOrNull(container, "managedServlet") as? MutableMap<*, *>
            ?: return SdkResult.Failure(ErrorCode.CAPABILITY_MISSING, "ServletContainer.managedServlet not found")
        val servlet = servletClass.getDeclaredConstructor().apply { isAccessible = true }.newInstance()
        if (HostReflection.findMethod(servletClass, "init", listOf(runtime, container)) != null) {
            HostReflection.invokeMethod(servlet, "init", runtime, container)
        }
        runCatching { HostReflection.invokeMethod(servlet, "onCreate") }
        @Suppress("UNCHECKED_CAST")
        (managed as MutableMap<String, Any>)[servletClass.name] = servlet
        SdkResult.ok(servlet)
    } catch (t: Throwable) {
        SdkResult.Failure(ErrorCode.INTERNAL, "Failed to register servlet ${servletClass.name}: ${t.message}", t)
    }
}
