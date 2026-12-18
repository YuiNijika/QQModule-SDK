package com.yuinijika.qqmodulesdk.qq

import com.yuinijika.qqmodulesdk.core.HostReflection

import com.yuinijika.qqmodulesdk.api.qq.ChatType
import com.yuinijika.qqmodulesdk.api.qq.ContactRef
import com.yuinijika.qqmodulesdk.api.qq.Message
import com.yuinijika.qqmodulesdk.api.qq.MessageElement

/** Maps host `MsgRecord`-shaped objects to normalized [Message] models via reflection. */
public object QqMessageMapper {
    public fun fromHostRecord(raw: Any?): Message? {
        raw ?: return null
        val id = (HostReflection.readPropertyOrNull(raw, "msgId") as? Number)?.toLong() ?: 0L
        val chatType = ChatType.fromValue((HostReflection.readPropertyOrNull(raw, "chatType") as? Number)?.toInt() ?: 0)
        val contact = ContactRef(
            chatType = chatType,
            peerUin = HostReflection.readPropertyOrNull(raw, "peerUin")?.toString().orEmpty(),
            peerUid = HostReflection.readPropertyOrNull(raw, "peerUid")?.toString().orEmpty(),
            guildId = HostReflection.readPropertyOrNull(raw, "guildId")?.toString().orEmpty(),
        )
        val senderUin = HostReflection.readPropertyOrNull(raw, "senderUin")?.toString().orEmpty()
        val senderUid = HostReflection.readPropertyOrNull(raw, "senderUid")?.toString().orEmpty()
        val timestamp = (HostReflection.readPropertyOrNull(raw, "msgTime") as? Number)?.toLong() ?: 0L
        val rawElements = HostReflection.readPropertyOrNull(raw, "elements") as? List<*>
        val elements = rawElements?.mapNotNull { mapElement(it) } ?: emptyList()
        return Message(
            id = id,
            contact = contact,
            senderUin = senderUin,
            senderUid = senderUid,
            timestampSec = timestamp,
            elements = elements,
            raw = raw,
        )
    }

    private fun mapElement(element: Any?): MessageElement? {
        element ?: return null
        val type = (HostReflection.readPropertyOrNull(element, "elementType") as? Number)?.toInt() ?: -1
        return when (type) {
            TYPE_TEXT -> {
                val text = HostReflection.readPropertyOrNull(element, "textElement")
                MessageElement.Text(HostReflection.readPropertyOrNull(text, "content")?.toString().orEmpty())
            }
            TYPE_PIC -> {
                val pic = HostReflection.readPropertyOrNull(element, "picElement")
                MessageElement.Image(
                    url = HostReflection.readPropertyOrNull(pic, "originImageUrl")?.toString(),
                    path = HostReflection.readPropertyOrNull(pic, "sourcePath")?.toString(),
                )
            }
            TYPE_FILE -> {
                val file = HostReflection.readPropertyOrNull(element, "fileElement")
                MessageElement.File(
                    path = HostReflection.readPropertyOrNull(file, "filePath")?.toString().orEmpty(),
                    fileName = HostReflection.readPropertyOrNull(file, "fileName")?.toString().orEmpty(),
                )
            }
            TYPE_VIDEO -> {
                val video = HostReflection.readPropertyOrNull(element, "videoElement")
                MessageElement.Video(HostReflection.readPropertyOrNull(video, "filePath")?.toString().orEmpty())
            }
            TYPE_ARK -> {
                val ark = HostReflection.readPropertyOrNull(element, "arkElement")
                MessageElement.Card(HostReflection.readPropertyOrNull(ark, "bytesData")?.toString().orEmpty())
            }
            else -> MessageElement.Other(type, element)
        }
    }

    private const val TYPE_TEXT = 1
    private const val TYPE_PIC = 2
    private const val TYPE_FILE = 3
    private const val TYPE_VIDEO = 5
    private const val TYPE_ARK = 10
}
