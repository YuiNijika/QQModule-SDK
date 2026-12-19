package com.yuinijika.qqmodulesdk.api.qq

import com.yuinijika.qqmodulesdk.api.SdkCallback
import com.yuinijika.qqmodulesdk.api.SdkResult

/** Read-only view of the signed-in account. */
public interface AccountService {
    public fun current(): SdkResult<AccountInfo>
    public fun isLoggedIn(): Boolean

    public fun currentUin(): String? = current().getOrNull()?.uin
}

/** Contact related queries. Host-specific lookups stay behind the adapter. */
public interface ContactService {
    public fun isFriend(uin: String): SdkResult<Boolean>
    public fun friends(): SdkResult<List<FriendInfo>>
    public fun uidFromUin(uin: String): SdkResult<String>
    public fun uinFromUid(uid: String): SdkResult<String>
}

/** Group queries and moderation primitives. */
public interface GroupService {
    public fun groups(): SdkResult<List<GroupInfo>>
    public fun setShutUpAll(groupUin: String, enable: Boolean): SdkResult<Unit>
    public fun setMemberShutUp(groupUin: String, uin: String, seconds: Int): SdkResult<Unit>
    public fun kickMember(groupUin: String, uin: String, block: Boolean = false): SdkResult<Unit>
    public fun setMemberAdmin(groupUin: String, uin: String, admin: Boolean): SdkResult<Unit>
    public fun setMemberCard(groupUin: String, uin: String, card: String): SdkResult<Unit>

    /** Fetches the member list asynchronously through the host kernel service. */
    public fun members(groupUin: String, callback: SdkCallback<List<GroupMemberInfo>>)

    /** Fetches members whose mute is still active (derived from [members]). */
    public fun mutedMembers(groupUin: String, callback: SdkCallback<List<GroupMemberInfo>>)

    /** Lifts a member's mute (shorthand for `setMemberShutUp(..., 0)`). */
    public fun unmuteMember(groupUin: String, uin: String): SdkResult<Unit> = setMemberShutUp(groupUin, uin, 0)
}

/** Sending and recalling messages. */
public interface MessageService {
    public fun sendText(contact: ContactRef, text: String): SdkResult<Unit>
    public fun send(contact: ContactRef, elements: List<MessageElement>): SdkResult<Unit>
    public fun recall(contact: ContactRef, messageId: Long): SdkResult<Unit>

    public fun sendImage(contact: ContactRef, path: String, summary: String = ""): SdkResult<Unit> =
        send(contact, listOf(MessageElement.Image(path = path, summary = summary)))

    public fun sendVoice(contact: ContactRef, path: String, durationMs: Int? = null): SdkResult<Unit> =
        send(contact, listOf(MessageElement.Voice(path = path, durationMs = durationMs)))

    public fun sendVideo(contact: ContactRef, path: String): SdkResult<Unit> =
        send(contact, listOf(MessageElement.Video(path)))

    public fun sendFile(contact: ContactRef, path: String, fileName: String = ""): SdkResult<Unit> =
        send(contact, listOf(MessageElement.File(path, fileName)))

    public fun sendCard(contact: ContactRef, json: String): SdkResult<Unit> =
        send(contact, listOf(MessageElement.Card(json)))

    public fun sendReplyText(contact: ContactRef, replyMessageId: Long, text: String): SdkResult<Unit> =
        send(contact, listOf(MessageElement.Reply(replyMessageId), MessageElement.Text(text)))

    public fun sendAt(contact: ContactRef, targetUin: String, text: String = "", targetUid: String = ""): SdkResult<Unit> {
        val at = MessageElement.At(
            targetUin = targetUin,
            targetUid = targetUid,
            display = if (targetUin.isBlank() && targetUid.isBlank()) "@全体成员" else "@$targetUin",
            isAll = targetUin.isBlank() && targetUid.isBlank(),
        )
        val elements = if (text.isEmpty()) listOf(at) else listOf(at, MessageElement.Text(" $text"))
        return send(contact, elements)
    }
}

/** Social interactions such as pokes and profile likes. */
public interface InteractionService {
    /** Pokes [targetUin] inside [contact] (friend or group conversation). */
    public fun poke(contact: ContactRef, targetUin: String): SdkResult<Unit>

    /** Likes a friend's profile [count] times. */
    public fun like(uin: String, count: Int = 1): SdkResult<Unit>
}

/** Chat surface helpers such as local gray tips. */
public interface ChatUiService {
    public fun sendGrayTip(contact: ContactRef, json: String, businessId: Long): SdkResult<Unit>
}

/** Entry point for QQ/TIM host services exposed to modules. */
public interface QqServices {
    public val account: AccountService
    public val contacts: ContactService
    public val groups: GroupService
    public val messages: MessageService
    public val chatUi: ChatUiService
    public val interaction: InteractionService
}
