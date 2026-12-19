package com.yuinijika.qqmodulesdk.demo

import com.yuinijika.qqmodulesdk.api.ErrorCode
import com.yuinijika.qqmodulesdk.api.SdkCallback
import com.yuinijika.qqmodulesdk.api.SdkResult
import com.yuinijika.qqmodulesdk.api.qq.AccountInfo
import com.yuinijika.qqmodulesdk.api.qq.ContactRef
import com.yuinijika.qqmodulesdk.api.qq.FriendInfo
import com.yuinijika.qqmodulesdk.api.qq.GroupInfo
import com.yuinijika.qqmodulesdk.api.qq.GroupMemberInfo
import com.yuinijika.qqmodulesdk.api.qq.MessageElement
import com.yuinijika.qqmodulesdk.qq.QqHostGateway

/**
 * In-memory gateway used by the debug panel to exercise service-layer
 * convenience methods without touching the real host conversation.
 */
internal class DemoDryRunGateway : QqHostGateway {
    data class Sent(val contact: ContactRef, val elements: List<MessageElement>)

    val sent = mutableListOf<Sent>()
    val calls = mutableListOf<String>()

    private fun unsupported(): SdkResult.Failure =
        SdkResult.Failure(ErrorCode.UNSUPPORTED, "dry-run gateway")

    private fun record(operation: String): SdkResult<Unit> {
        calls += operation
        return SdkResult.ok(Unit)
    }

    override fun send(contact: ContactRef, elements: List<MessageElement>): SdkResult<Unit> {
        sent += Sent(contact, elements)
        return SdkResult.ok(Unit)
    }

    override fun currentAccount(): SdkResult<AccountInfo> = unsupported()

    override fun isFriend(uin: String): SdkResult<Boolean> = unsupported()

    override fun friends(): SdkResult<List<FriendInfo>> = unsupported()

    override fun uidFromUin(uin: String): SdkResult<String> = unsupported()

    override fun uinFromUid(uid: String): SdkResult<String> = unsupported()

    override fun groups(): SdkResult<List<GroupInfo>> = unsupported()

    override fun recall(contact: ContactRef, messageId: Long): SdkResult<Unit> = record("recall:$messageId")

    override fun setGroupShutUpAll(groupUin: String, enable: Boolean): SdkResult<Unit> =
        record("setGroupShutUpAll:$groupUin:$enable")

    override fun setMemberShutUp(groupUin: String, uin: String, seconds: Int): SdkResult<Unit> =
        record("setMemberShutUp:$groupUin:$uin:$seconds")

    override fun kickMember(groupUin: String, uin: String, block: Boolean): SdkResult<Unit> =
        record("kickMember:$groupUin:$uin:$block")

    override fun setMemberAdmin(groupUin: String, uin: String, admin: Boolean): SdkResult<Unit> =
        record("setMemberAdmin:$groupUin:$uin:$admin")

    override fun setMemberCard(groupUin: String, uin: String, card: String): SdkResult<Unit> =
        record("setMemberCard:$groupUin:$uin:$card")

    override fun sendGrayTip(contact: ContactRef, json: String, businessId: Long): SdkResult<Unit> =
        record("sendGrayTip:$businessId")

    override fun fetchGroupMembers(groupUin: String, callback: SdkCallback<List<GroupMemberInfo>>) {
        callback.onResult(SdkResult.Failure(ErrorCode.UNSUPPORTED, "dry-run gateway"))
    }

    override fun poke(contact: ContactRef, targetUin: String): SdkResult<Unit> =
        record("poke:${contact.peerUin}:$targetUin")

    override fun like(uin: String, count: Int): SdkResult<Unit> = record("like:$uin:$count")
}
