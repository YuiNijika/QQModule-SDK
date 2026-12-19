package com.yuinijika.qqmodulesdk.qq.ui

import com.yuinijika.qqmodulesdk.api.qq.Message

/** Context passed to a menu item click handler. */
public data class QqMenuClickContext(
    public val rawMessage: Any?,
    public val message: Message?,
)

/** Description of one item to prepend to the host message menu. */
public data class QqMenuItemSpec(
    public val text: String,
    public val iconResId: Int,
    public val itemId: Int,
    public val onClick: (QqMenuClickContext) -> Unit,
)

/** Creates host menu item instances; defaults to DexMaker-generated subclasses. */
public fun interface QqMenuItemProvider {
    public fun create(message: Any, spec: QqMenuItemSpec, click: () -> Unit): Any?
}
