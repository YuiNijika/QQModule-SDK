package com.yuinijika.qqmodulesdk.qq

import com.yuinijika.qqmodulesdk.api.qq.ChatType
import com.yuinijika.qqmodulesdk.api.qq.ContactRef
import com.yuinijika.qqmodulesdk.api.qq.Message
import com.yuinijika.qqmodulesdk.api.qq.MessageElement

/** Maps host `MsgRecord`-shaped objects to normalized [Message] models via reflection. */
public object QqMessageMapper {
    public fun fromHostRecord(raw: Any?): Message? {
        raw ?: return null
        val id = (QqReflection.readPropertyOrNull(raw, "msgId") as? Number)?.toLong() ?: 0L
        val chatType = ChatType.fromValue((QqReflection.readPropertyOrNull(raw, "chatType") as? Number)?.toInt() ?: 0)
        val contact = ContactRef(
            chatType = chatType,
            peerUin = QqReflection.readPropertyOrNull(raw, "peerUin")?.toString().orEmpty(),
            peerUid = QqReflection.readPropertyOrNull(raw, "peerUid")?.toString().orEmpty(),
            guildId = QqReflection.readPropertyOrNull(raw, "guildId")?.toString().orEmpty(),
        )
        val senderUin = QqReflection.readPropertyOrNull(raw, "senderUin")?.toString().orEmpty()
        val senderUid = QqReflection.readPropertyOrNull(raw, "senderUid")?.toString().orEmpty()
        val timestamp = (QqReflection.readPropertyOrNull(raw, "msgTime") as? Number)?.toLong() ?: 0L
        val rawElements = QqReflection.readPropertyOrNull(raw, "elements") as? List<*>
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
        val type = (QqReflection.readPropertyOrNull(element, "elementType") as? Number)?.toInt() ?: -1
        return when (type) {
            TYPE_TEXT -> {
                val text = QqReflection.readPropertyOrNull(element, "textElement")
                MessageElement.Text(QqReflection.readPropertyOrNull(text, "content")?.toString().orEmpty())
            }
            TYPE_PIC -> {
                val pic = QqReflection.readPropertyOrNull(element, "picElement")
                MessageElement.Image(
                    url = QqReflection.readPropertyOrNull(pic, "originImageUrl")?.toString(),
                    path = QqReflection.readPropertyOrNull(pic, "sourcePath")?.toString(),
                )
            }
            TYPE_FILE -> {
                val file = QqReflection.readPropertyOrNull(element, "fileElement")
                MessageElement.File(
                    path = QqReflection.readPropertyOrNull(file, "filePath")?.toString().orEmpty(),
                    fileName = QqReflection.readPropertyOrNull(file, "fileName")?.toString().orEmpty(),
                )
            }
            TYPE_VIDEO -> {
                val video = QqReflection.readPropertyOrNull(element, "videoElement")
                MessageElement.Video(QqReflection.readPropertyOrNull(video, "filePath")?.toString().orEmpty())
            }
            TYPE_ARK -> {
                val ark = QqReflection.readPropertyOrNull(element, "arkElement")
                MessageElement.Card(QqReflection.readPropertyOrNull(ark, "bytesData")?.toString().orEmpty())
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
