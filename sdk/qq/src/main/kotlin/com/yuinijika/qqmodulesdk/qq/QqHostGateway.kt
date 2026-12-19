package com.yuinijika.qqmodulesdk.qq

import com.yuinijika.qqmodulesdk.api.ErrorCode
import com.yuinijika.qqmodulesdk.api.SdkCallback
import com.yuinijika.qqmodulesdk.api.SdkResult
import com.yuinijika.qqmodulesdk.api.qq.AccountInfo
import com.yuinijika.qqmodulesdk.api.qq.ContactRef
import com.yuinijika.qqmodulesdk.api.qq.FriendInfo
import com.yuinijika.qqmodulesdk.api.qq.GroupInfo
import com.yuinijika.qqmodulesdk.api.qq.GroupMemberInfo
import com.yuinijika.qqmodulesdk.api.qq.MessageElement

/**
 * Thin host-facing boundary used by [QqServiceLocator]. Implementations talk to
 * QQ/TIM internals; services above it only validate arguments and normalize
 * results. Operations without a default implementation return `UNSUPPORTED` so
 * custom gateways can adopt them incrementally.
 */
public interface QqHostGateway {
    public fun currentAccount(): SdkResult<AccountInfo>
    public fun isFriend(uin: String): SdkResult<Boolean>
    public fun friends(): SdkResult<List<FriendInfo>> =
        SdkResult.Failure(ErrorCode.UNSUPPORTED, "friends is not supported by this gateway")

    public fun uidFromUin(uin: String): SdkResult<String>
    public fun uinFromUid(uid: String): SdkResult<String>
    public fun groups(): SdkResult<List<GroupInfo>>
    public fun send(contact: ContactRef, elements: List<MessageElement>): SdkResult<Unit>
    public fun recall(contact: ContactRef, messageId: Long): SdkResult<Unit>
    public fun setGroupShutUpAll(groupUin: String, enable: Boolean): SdkResult<Unit>
    public fun setMemberShutUp(groupUin: String, uin: String, seconds: Int): SdkResult<Unit> =
        SdkResult.Failure(ErrorCode.UNSUPPORTED, "setMemberShutUp is not supported by this gateway")

    public fun kickMember(groupUin: String, uin: String, block: Boolean): SdkResult<Unit> =
        SdkResult.Failure(ErrorCode.UNSUPPORTED, "kickMember is not supported by this gateway")

    public fun setMemberAdmin(groupUin: String, uin: String, admin: Boolean): SdkResult<Unit> =
        SdkResult.Failure(ErrorCode.UNSUPPORTED, "setMemberAdmin is not supported by this gateway")

    public fun setMemberCard(groupUin: String, uin: String, card: String): SdkResult<Unit> =
        SdkResult.Failure(ErrorCode.UNSUPPORTED, "setMemberCard is not supported by this gateway")

    public fun sendGrayTip(contact: ContactRef, json: String, businessId: Long): SdkResult<Unit> =
        SdkResult.Failure(ErrorCode.UNSUPPORTED, "sendGrayTip is not supported by this gateway")

    /** Asynchronously fetches group members; the callback may be invoked on a host thread. */
    public fun fetchGroupMembers(groupUin: String, callback: SdkCallback<List<GroupMemberInfo>>) {
        callback.onResult(SdkResult.Failure(ErrorCode.UNSUPPORTED, "fetchGroupMembers is not supported by this gateway"))
    }

    public fun poke(contact: ContactRef, targetUin: String): SdkResult<Unit> =
        SdkResult.Failure(ErrorCode.UNSUPPORTED, "poke is not supported by this gateway")

    public fun like(uin: String, count: Int): SdkResult<Unit> =
        SdkResult.Failure(ErrorCode.UNSUPPORTED, "like is not supported by this gateway")
}
