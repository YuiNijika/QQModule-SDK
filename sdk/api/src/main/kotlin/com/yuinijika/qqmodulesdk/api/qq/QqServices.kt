package com.yuinijika.qqmodulesdk.api.qq

import com.yuinijika.qqmodulesdk.api.SdkCallback
import com.yuinijika.qqmodulesdk.api.SdkResult

/** Read-only view of the signed-in account. */
public interface AccountService {
    public fun current(): SdkResult<AccountInfo>
    public fun isLoggedIn(): Boolean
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
}

/** Sending and recalling messages. */
public interface MessageService {
    public fun sendText(contact: ContactRef, text: String): SdkResult<Unit>
    public fun send(contact: ContactRef, elements: List<MessageElement>): SdkResult<Unit>
    public fun recall(contact: ContactRef, messageId: Long): SdkResult<Unit>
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
}
