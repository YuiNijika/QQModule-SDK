package com.yuinijika.qqmodulesdk.qq

import com.yuinijika.qqmodulesdk.api.NoOpLog
import com.yuinijika.qqmodulesdk.api.SdkLog
import com.yuinijika.qqmodulesdk.api.qq.MessageReceivedEvent
import com.yuinijika.qqmodulesdk.api.qq.MessageSentEvent
import com.yuinijika.qqmodulesdk.event.EventBus
import com.yuinijika.qqmodulesdk.hook.HookEngine
import com.yuinijika.qqmodulesdk.hook.HookScope
import com.yuinijika.qqmodulesdk.hook.Unhook
import java.lang.reflect.Member

/**
 * Installs single-point message hooks and forwards normalized events to an
 * [EventBus]. Modules subscribe to events instead of hooking the same host
 * methods independently.
 */
public class QqMessageEventBridge(
    private val scope: HookScope,
    private val bus: EventBus,
    private val log: SdkLog = NoOpLog,
) {
    /** Hooks `onRecvMsg`-shaped methods: first argument is a record or a list of records. */
    public fun installReceive(method: Member, priority: Int = HookEngine.DEFAULT_PRIORITY): Unhook = with(scope) {
        method.after(priority) { param ->
            forEachRecord(param.args.firstOrNull()) { raw ->
                val message = QqMessageMapper.fromHostRecord(raw)
                if (message == null) {
                    log.log(com.yuinijika.qqmodulesdk.api.LogLevel.WARN, "QqMessageEventBridge", "Unrecognized record: ${raw.javaClass.name}")
                } else {
                    bus.dispatch(MessageReceivedEvent(message))
                }
            }
        }
    }

    /** Hooks `onAddSendMsg`-shaped methods: first argument is a record or a list of records. */
    public fun installSend(method: Member, priority: Int = HookEngine.DEFAULT_PRIORITY): Unhook = with(scope) {
        method.after(priority) { param ->
            forEachRecord(param.args.firstOrNull()) { raw ->
                val message = QqMessageMapper.fromHostRecord(raw)
                if (message != null) bus.dispatch(MessageSentEvent(message))
            }
        }
    }

    private inline fun forEachRecord(value: Any?, block: (Any) -> Unit) {
        when (value) {
            null -> Unit
            is List<*> -> value.forEach { item -> if (item != null) block(item) }
            is Array<*> -> value.forEach { item -> if (item != null) block(item) }
            else -> block(value)
        }
    }
}
