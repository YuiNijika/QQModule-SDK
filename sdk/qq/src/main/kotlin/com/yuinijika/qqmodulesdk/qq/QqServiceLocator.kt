package com.yuinijika.qqmodulesdk.qq

import com.yuinijika.qqmodulesdk.api.ErrorCode
import com.yuinijika.qqmodulesdk.api.SdkCallback
import com.yuinijika.qqmodulesdk.api.SdkResult
import com.yuinijika.qqmodulesdk.api.qq.AccountInfo
import com.yuinijika.qqmodulesdk.api.qq.AccountService
import com.yuinijika.qqmodulesdk.api.qq.ChatUiService
import com.yuinijika.qqmodulesdk.api.qq.ContactRef
import com.yuinijika.qqmodulesdk.api.qq.ContactService
import com.yuinijika.qqmodulesdk.api.qq.FriendInfo
import com.yuinijika.qqmodulesdk.api.qq.GroupInfo
import com.yuinijika.qqmodulesdk.api.qq.GroupMemberInfo
import com.yuinijika.qqmodulesdk.api.qq.GroupService
import com.yuinijika.qqmodulesdk.api.qq.InteractionService
import com.yuinijika.qqmodulesdk.api.qq.MessageElement
import com.yuinijika.qqmodulesdk.api.qq.MessageService
import com.yuinijika.qqmodulesdk.api.qq.QqServices

/**
 * Default [QqServices] implementation over a [QqHostGateway]. Argument validation
 * and exception-to-[SdkResult.Failure] translation happen here so every gateway
 * (reflective or custom) shares the same public behavior.
 */
public class QqServiceLocator(
    private val gateway: QqHostGateway,
) : QqServices {
    override val account: AccountService = GatewayAccountService(gateway)
    override val contacts: ContactService = GatewayContactService(gateway)
    override val groups: GroupService = GatewayGroupService(gateway)
    override val messages: MessageService = GatewayMessageService(gateway)
    override val chatUi: ChatUiService = GatewayChatUiService(gateway)
    override val interaction: InteractionService = GatewayInteractionService(gateway)
}

private fun invalid(message: String): SdkResult.Failure =
    SdkResult.Failure(ErrorCode.INVALID_ARGUMENT, message)

private inline fun <T> guarded(operation: String, block: () -> SdkResult<T>): SdkResult<T> = try {
    block()
} catch (t: Throwable) {
    SdkResult.Failure(ErrorCode.INTERNAL, "$operation failed: ${t.message}", t)
}

private class GatewayAccountService(private val gateway: QqHostGateway) : AccountService {
    override fun current(): SdkResult<AccountInfo> = guarded("account.current") { gateway.currentAccount() }

    override fun isLoggedIn(): Boolean = current().getOrNull()?.isLoggedIn == true
}

private class GatewayContactService(private val gateway: QqHostGateway) : ContactService {
    override fun isFriend(uin: String): SdkResult<Boolean> = guarded("contacts.isFriend") {
        if (uin.isBlank()) return@guarded invalid("uin must not be blank")
        gateway.isFriend(uin.trim())
    }

    override fun friends(): SdkResult<List<FriendInfo>> = guarded("contacts.friends") { gateway.friends() }

    override fun uidFromUin(uin: String): SdkResult<String> = guarded("contacts.uidFromUin") {
        if (uin.isBlank()) return@guarded invalid("uin must not be blank")
        gateway.uidFromUin(uin.trim())
    }

    override fun uinFromUid(uid: String): SdkResult<String> = guarded("contacts.uinFromUid") {
        if (uid.isBlank()) return@guarded invalid("uid must not be blank")
        gateway.uinFromUid(uid.trim())
    }
}

private class GatewayGroupService(private val gateway: QqHostGateway) : GroupService {
    override fun groups(): SdkResult<List<GroupInfo>> = guarded("groups.groups") { gateway.groups() }

    override fun setShutUpAll(groupUin: String, enable: Boolean): SdkResult<Unit> =
        guarded("groups.setShutUpAll") {
            if (groupUin.isBlank()) return@guarded invalid("groupUin must not be blank")
            gateway.setGroupShutUpAll(groupUin.trim(), enable)
        }

    override fun setMemberShutUp(groupUin: String, uin: String, seconds: Int): SdkResult<Unit> =
        guarded("groups.setMemberShutUp") {
            if (groupUin.isBlank()) return@guarded invalid("groupUin must not be blank")
            if (uin.isBlank()) return@guarded invalid("uin must not be blank")
            if (seconds < 0) return@guarded invalid("seconds must not be negative")
            gateway.setMemberShutUp(groupUin.trim(), uin.trim(), seconds)
        }

    override fun kickMember(groupUin: String, uin: String, block: Boolean): SdkResult<Unit> =
        guarded("groups.kickMember") {
            if (groupUin.isBlank()) return@guarded invalid("groupUin must not be blank")
            if (uin.isBlank()) return@guarded invalid("uin must not be blank")
            gateway.kickMember(groupUin.trim(), uin.trim(), block)
        }

    override fun setMemberAdmin(groupUin: String, uin: String, admin: Boolean): SdkResult<Unit> =
        guarded("groups.setMemberAdmin") {
            if (groupUin.isBlank()) return@guarded invalid("groupUin must not be blank")
            if (uin.isBlank()) return@guarded invalid("uin must not be blank")
            gateway.setMemberAdmin(groupUin.trim(), uin.trim(), admin)
        }

    override fun setMemberCard(groupUin: String, uin: String, card: String): SdkResult<Unit> =
        guarded("groups.setMemberCard") {
            if (groupUin.isBlank()) return@guarded invalid("groupUin must not be blank")
            if (uin.isBlank()) return@guarded invalid("uin must not be blank")
            gateway.setMemberCard(groupUin.trim(), uin.trim(), card)
        }

    override fun members(groupUin: String, callback: SdkCallback<List<GroupMemberInfo>>) {
        if (groupUin.isBlank()) {
            callback.onResult(invalid("groupUin must not be blank"))
            return
        }
        try {
            gateway.fetchGroupMembers(groupUin.trim(), callback)
        } catch (t: Throwable) {
            callback.onResult(SdkResult.Failure(ErrorCode.INTERNAL, "groups.members failed: ${t.message}", t))
        }
    }

    override fun mutedMembers(groupUin: String, callback: SdkCallback<List<GroupMemberInfo>>) {
        members(groupUin) { result ->
            when (result) {
                is SdkResult.Success -> {
                    val nowSec = System.currentTimeMillis() / 1000L
                    callback.onResult(SdkResult.ok(result.value.filter { it.shutUpEndTimeSec > nowSec }))
                }
                is SdkResult.Failure -> callback.onResult(result)
            }
        }
    }
}

private class GatewayMessageService(private val gateway: QqHostGateway) : MessageService {
    override fun sendText(contact: ContactRef, text: String): SdkResult<Unit> =
        send(contact, listOf(MessageElement.Text(text)))

    override fun send(contact: ContactRef, elements: List<MessageElement>): SdkResult<Unit> =
        guarded("messages.send") {
            if (!contact.isValid) return@guarded invalid("contact is invalid")
            if (elements.isEmpty()) return@guarded invalid("elements must not be empty")
            gateway.send(contact, elements)
        }

    override fun recall(contact: ContactRef, messageId: Long): SdkResult<Unit> =
        guarded("messages.recall") {
            if (!contact.isValid) return@guarded invalid("contact is invalid")
            if (messageId < 0L) return@guarded invalid("messageId must not be negative")
            gateway.recall(contact, messageId)
        }
}

private class GatewayChatUiService(private val gateway: QqHostGateway) : ChatUiService {
    override fun sendGrayTip(contact: ContactRef, json: String, businessId: Long): SdkResult<Unit> =
        guarded("chatUi.sendGrayTip") {
            if (!contact.isValid) return@guarded invalid("contact is invalid")
            if (json.isBlank()) return@guarded invalid("json must not be blank")
            if (businessId < 0L) return@guarded invalid("businessId must not be negative")
            gateway.sendGrayTip(contact, json, businessId)
        }
}

private class GatewayInteractionService(private val gateway: QqHostGateway) : InteractionService {
    override fun poke(contact: ContactRef, targetUin: String): SdkResult<Unit> = guarded("interaction.poke") {
        if (!contact.isValid) return@guarded invalid("contact is invalid")
        if (targetUin.isBlank()) return@guarded invalid("targetUin must not be blank")
        gateway.poke(contact, targetUin.trim())
    }

    override fun like(uin: String, count: Int): SdkResult<Unit> = guarded("interaction.like") {
        if (uin.isBlank()) return@guarded invalid("uin must not be blank")
        if (count <= 0) return@guarded invalid("count must be positive")
        gateway.like(uin.trim(), count)
    }
}
