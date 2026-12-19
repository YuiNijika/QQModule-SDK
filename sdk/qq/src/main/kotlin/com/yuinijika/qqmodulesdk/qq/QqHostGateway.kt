package com.yuinijika.qqmodulesdk.qq

import com.yuinijika.qqmodulesdk.api.SdkResult
import com.yuinijika.qqmodulesdk.api.qq.AccountInfo
import com.yuinijika.qqmodulesdk.api.qq.ContactRef
import com.yuinijika.qqmodulesdk.api.qq.GroupInfo
import com.yuinijika.qqmodulesdk.api.qq.MessageElement

/**
 * Thin host-facing boundary used by [QqServiceLocator]. Implementations talk to
 * QQ/TIM internals; services above it only validate arguments and normalize
 * results. Tests and future host layouts can substitute their own gateway.
 */
public interface QqHostGateway {
    public fun currentAccount(): SdkResult<AccountInfo>
    public fun isFriend(uin: String): SdkResult<Boolean>
    public fun uidFromUin(uin: String): SdkResult<String>
    public fun uinFromUid(uid: String): SdkResult<String>
    public fun groups(): SdkResult<List<GroupInfo>>
    public fun send(contact: ContactRef, elements: List<MessageElement>): SdkResult<Unit>
    public fun recall(contact: ContactRef, messageId: Long): SdkResult<Unit>
    public fun setGroupShutUpAll(groupUin: String, enable: Boolean): SdkResult<Unit>

    /** Inserts a local JSON gray tip into a conversation. */
    public fun sendGrayTip(contact: ContactRef, json: String, businessId: Long): SdkResult<Unit> =
        SdkResult.Failure(com.yuinijika.qqmodulesdk.api.ErrorCode.UNSUPPORTED, "sendGrayTip is not supported by this gateway")
}
