package com.tencent.qqnt.kernel.impl

import com.tencent.qqnt.kernel.api.IKernelService
import com.tencent.qqnt.kernel.nativeinterface.IOperateCallback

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
    val shutUpCalls = mutableListOf<Triple<Long, Boolean, Any?>>()

    fun setGroupShutUp(groupUin: Long, enable: Boolean, callback: IOperateCallback?) {
        shutUpCalls += Triple(groupUin, enable, callback)
    }
}

class KernelServiceImpl : IKernelService {
    val msgService = MsgServiceHolder(MsgService())
    val groupService = GroupServiceHolder(GroupService())
}
