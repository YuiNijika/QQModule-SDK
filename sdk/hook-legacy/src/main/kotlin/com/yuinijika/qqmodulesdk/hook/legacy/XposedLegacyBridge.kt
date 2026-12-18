package com.yuinijika.qqmodulesdk.hook.legacy

import com.yuinijika.qqmodulesdk.hook.Chain
import com.yuinijika.qqmodulesdk.hook.HookParam
import com.yuinijika.qqmodulesdk.hook.Unhook
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XC_MethodReplacement
import de.robv.android.xposed.XposedBridge
import java.lang.reflect.Member

/** Default [LegacyBridge] backed by the real legacy Xposed API. */
internal class XposedLegacyBridge : LegacyBridge {
    override val versionCode: Int get() = XposedBridge.getXposedVersion()

    override fun hookBefore(method: Member, priority: Int, callback: (HookParam) -> Unit): Unhook {
        val handle = XposedBridge.hookMethod(method, object : XC_MethodHook(priority) {
            override fun beforeHookedMethod(param: MethodHookParam) {
                callback(XposedHookParam(param))
            }
        })
        return Unhook { handle.unhook() }
    }

    override fun hookAfter(method: Member, priority: Int, callback: (HookParam) -> Unit): Unhook {
        val handle = XposedBridge.hookMethod(method, object : XC_MethodHook(priority) {
            override fun afterHookedMethod(param: MethodHookParam) {
                callback(XposedHookParam(param))
            }
        })
        return Unhook { handle.unhook() }
    }

    override fun hookReplace(method: Member, priority: Int, callback: (Chain) -> Any?): Unhook {
        val handle = XposedBridge.hookMethod(method, object : XC_MethodReplacement(priority) {
            override fun replaceHookedMethod(param: MethodHookParam): Any? = callback(XposedChain(param))
        })
        return Unhook { handle.unhook() }
    }

    override fun invokeOriginal(method: Member, thisObject: Any?, args: Array<Any?>): Any? =
        XposedBridge.invokeOriginalMethod(method, thisObject, args)

    override fun log(message: String) {
        XposedBridge.log(message)
    }

    override fun log(error: Throwable) {
        XposedBridge.log(error)
    }
}

private class XposedHookParam(
    private val raw: XC_MethodHook.MethodHookParam,
) : HookParam {
    override val method: Member get() = raw.method
    override val thisObject: Any? get() = raw.thisObject

    override var args: Array<Any?>
        get() = raw.args ?: emptyArray()
        set(value) {
            raw.args = value
        }

    override var result: Any?
        get() = raw.result
        set(value) {
            raw.result = value
        }

    override var throwable: Throwable?
        get() = raw.throwable
        set(value) {
            raw.throwable = value
        }
}

private class XposedChain(
    private val raw: XC_MethodHook.MethodHookParam,
) : Chain {
    override val method: Member get() = raw.method
    override val thisObject: Any? get() = raw.thisObject

    override var args: Array<Any?>
        get() = raw.args ?: emptyArray()
        set(value) {
            raw.args = value
        }

    override var result: Any?
        get() = raw.result
        set(value) {
            raw.result = value
        }

    override var throwable: Throwable?
        get() = raw.throwable
        set(value) {
            raw.throwable = value
        }

    override fun proceed(args: Array<Any?>): Any? {
        this.args = args
        val value = XposedBridge.invokeOriginalMethod(raw.method, raw.thisObject, args)
        this.result = value
        return value
    }
}
