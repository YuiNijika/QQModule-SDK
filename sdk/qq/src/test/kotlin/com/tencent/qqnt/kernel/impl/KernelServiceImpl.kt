package com.tencent.qqnt.kernel.impl

import com.tencent.qqnt.kernel.api.IKernelService
import com.tencent.qqnt.kernel.nativeinterface.GroupMemberListResult
import com.tencent.qqnt.kernel.nativeinterface.IOperateCallback
import com.tencent.qqnt.kernel.nativeinterface.IGroupMemberListCallback

class MsgServiceHolder(val service: MsgService)

class GroupServiceHolder(val service: GroupService)

class MsgService {
    data class SendCall(
        val msgId: Long,
        val contact: Any?,
        val elements: List<Any>,
        val attributes: Map<*, *>,
        val callback: Any?,
    )

    data class GrayTipCall(
        val contact: Any?,
        val element: Any?,
        val push: Boolean,
        val add: Boolean,
        val callback: Any?,
    )

    val recallCalls = mutableListOf<Triple<Any?, List<Long>, Any?>>()
    val sendCalls = mutableListOf<SendCall>()
    val grayTipCalls = mutableListOf<GrayTipCall>()

    fun generateMsgUniqueId(chatType: Int, time: Long): Long = 9001L

    fun sendMsg(
        msgId: Long,
        contact: Any?,
        elements: ArrayList<Any>,
        attributes: HashMap<Int, Any>,
        callback: IOperateCallback?,
    ) {
        sendCalls += SendCall(msgId, contact, elements, attributes, callback)
    }

    fun recallMsg(contact: Any?, msgIds: ArrayList<Long>, callback: IOperateCallback?) {
        recallCalls += Triple(contact, msgIds, callback)
    }

    fun addLocalJsonGrayTipMsg(
        contact: Any?,
        element: Any?,
        push: Boolean,
        add: Boolean,
        callback: IOperateCallback?,
    ) {
        grayTipCalls += GrayTipCall(contact, element, push, add, callback)
    }
}

class GroupService {
    data class KickCall(val groupUin: Long, val uids: List<String>, val block: Boolean, val reason: String, val callback: Any?)
    data class RoleCall(val groupUin: Long, val uid: String, val role: Any, val callback: Any?)

    val shutUpCalls = mutableListOf<Triple<Long, Boolean, Any?>>()
    val memberShutUpCalls = mutableListOf<Triple<Long, List<Any>, Any?>>()
    val kickCalls = mutableListOf<KickCall>()
    val roleCalls = mutableListOf<RoleCall>()
    val cardCalls = mutableListOf<Triple<Long, String, String>>()
    var memberListProvider: (Long) -> GroupMemberListResult? = { null }

    fun getAllMemberList(groupUin: Long, fromCache: Boolean, callback: IGroupMemberListCallback?) {
        callback?.onResult(0, "", memberListProvider(groupUin))
    }

    fun setGroupShutUp(groupUin: Long, enable: Boolean, callback: IOperateCallback?) {
        shutUpCalls += Triple(groupUin, enable, callback)
    }

    fun setMemberShutUp(groupUin: Long, infos: ArrayList<Any>, callback: IOperateCallback?) {
        memberShutUpCalls += Triple(groupUin, infos, callback)
    }

    fun kickMember(groupUin: Long, uids: ArrayList<String>, block: Boolean, reason: String, callback: IOperateCallback?) {
        kickCalls += KickCall(groupUin, uids, block, reason, callback)
    }

    fun modifyMemberRole(groupUin: Long, uid: String, role: Any, callback: IOperateCallback?) {
        roleCalls += RoleCall(groupUin, uid, role, callback)
    }

    fun modifyMemberCardName(groupUin: Long, uid: String, name: String, callback: IOperateCallback?) {
        cardCalls += Triple(groupUin, uid, name)
    }
}

class KernelServiceImpl : IKernelService {
    val msgService = MsgServiceHolder(MsgService())
    val groupService = GroupServiceHolder(GroupService())
}
