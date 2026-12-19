package com.yuinijika.qqmodulesdk.api.qq

/** Chat kind for a QQ conversation. Values match the host `chatType` constants. */
public enum class ChatType(public val value: Int) {
    FRIEND(1),
    GROUP(2),
    STRANGER(100),
    UNKNOWN(0);

    public companion object {
        public fun fromValue(value: Int): ChatType = entries.firstOrNull { it.value == value } ?: UNKNOWN
    }
}

/** Identifies the peer of a conversation independently of host `Contact` classes. */
public data class ContactRef(
    public val chatType: ChatType,
    public val peerUin: String,
    public val peerUid: String = "",
    public val guildId: String = "",
) {
    public val isValid: Boolean
        get() = chatType != ChatType.UNKNOWN && (peerUin.isNotBlank() || peerUid.isNotBlank())
}

/** Snapshot of the signed-in account. */
public data class AccountInfo(
    public val uin: String,
    public val uid: String? = null,
    public val nickname: String? = null,
) {
    public val isLoggedIn: Boolean get() = uin.isNotBlank()
}

/** Group member role as reported by the host. */
public enum class MemberRole {
    OWNER,
    ADMIN,
    MEMBER,
    UNKNOWN,
}

/** Basic friend descriptor. */
public data class FriendInfo(
    public val uin: String,
    public val uid: String? = null,
    public val nickname: String? = null,
    public val remark: String? = null,
)

/** Basic group descriptor. */
public data class GroupInfo(
    public val groupUin: String,
    public val name: String,
    public val ownerUin: String? = null,
)

/** Group member descriptor, including its mute expiry when known. */
public data class GroupMemberInfo(
    public val uin: String,
    public val uid: String? = null,
    public val nickname: String? = null,
    public val card: String? = null,
    public val role: MemberRole = MemberRole.UNKNOWN,
    /** Epoch seconds when the member's mute ends; `0` when not muted. */
    public val shutUpEndTimeSec: Long = 0L,
)

/** Normalized message element; host objects stay only in unknown-element `raw`. */
public sealed class MessageElement {
    public data class Text(public val content: String) : MessageElement()
    public data class At(
        public val targetUin: String = "",
        public val targetUid: String = "",
        public val display: String = "",
        public val isAll: Boolean = false,
    ) : MessageElement()

    public data class Image(
        public val url: String? = null,
        public val path: String? = null,
        public val summary: String = "",
    ) : MessageElement()

    public data class Voice(public val path: String, public val durationMs: Int? = null) : MessageElement()
    public data class Video(public val path: String) : MessageElement()
    public data class File(public val path: String, public val fileName: String = "") : MessageElement()
    public data class Card(public val json: String) : MessageElement()
    public data class Reply(public val referencedMessageId: Long) : MessageElement()
    public data class Other(public val type: Int, public val raw: Any? = null) : MessageElement()
}

/** Normalized message carrying an optional raw host record escape hatch. */
public data class Message(
    public val id: Long,
    public val contact: ContactRef,
    public val senderUin: String = "",
    public val senderUid: String = "",
    public val timestampSec: Long = 0L,
    public val elements: List<MessageElement> = emptyList(),
    public val raw: Any? = null,
) {
    /** Concatenated plain text of all [MessageElement.Text] elements. */
    public val text: String
        get() = buildString {
            for (element in elements) {
                when (element) {
                    is MessageElement.Text -> append(element.content)
                    is MessageElement.At -> append(element.display)
                    else -> Unit
                }
            }
        }
}


/** True when this conversation is a group chat. */
public val ContactRef.isGroup: Boolean get() = chatType == ChatType.GROUP

/** True when this conversation is a friend chat. */
public val ContactRef.isFriend: Boolean get() = chatType == ChatType.FRIEND

/** True when the message belongs to a group chat. */
public val Message.isGroup: Boolean get() = contact.isGroup

/** All image elements of this message. */
public val Message.images: List<MessageElement.Image> get() = elements.filterIsInstance<MessageElement.Image>()

/** All @-mention elements of this message. */
public val Message.ats: List<MessageElement.At> get() = elements.filterIsInstance<MessageElement.At>()
