package com.yuinijika.qqmodulesdk.qq

import com.yuinijika.qqmodulesdk.api.qq.AccountChangedEvent
import com.yuinijika.qqmodulesdk.api.qq.AccountInfo
import com.yuinijika.qqmodulesdk.event.EventBus
import com.yuinijika.qqmodulesdk.hook.HookEngine
import com.yuinijika.qqmodulesdk.hook.HookScope
import com.yuinijika.qqmodulesdk.hook.Unhook
import java.lang.reflect.Member

/**
 * Installs a single hook on the host account-switch trigger and dispatches an
 * [AccountChangedEvent]. The account snapshot is read lazily by [accountProvider]
 * so a transient read failure still notifies subscribers (with `account = null`).
 */
public class QqAccountEventBridge(
    private val scope: HookScope,
    private val bus: EventBus,
    private val accountProvider: () -> AccountInfo? = { null },
) {
    public fun install(triggerMethod: Member, priority: Int = HookEngine.DEFAULT_PRIORITY): Unhook = with(scope) {
        triggerMethod.after(priority) {
            val account = runCatching { accountProvider() }.getOrNull()
            bus.dispatch(AccountChangedEvent(account))
        }
    }
}
