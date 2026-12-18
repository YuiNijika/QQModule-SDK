package com.yuinijika.qqmodulesdk.api.qq

import com.yuinijika.qqmodulesdk.api.Event

/** Dispatched after the SDK receives a message from the host (single hook, many subscribers). */
public data class MessageReceivedEvent(public val message: Message) : Event

/** Dispatched when a message sent by the current account is observed. */
public data class MessageSentEvent(public val message: Message) : Event

/** Dispatched when the signed-in account changes. */
public data class AccountChangedEvent(public val account: AccountInfo?) : Event
