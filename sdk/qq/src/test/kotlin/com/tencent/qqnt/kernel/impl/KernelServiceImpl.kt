package com.tencent.qqnt.kernel.impl

import com.tencent.qqnt.kernel.api.IKernelService
import com.tencent.qqnt.kernel.nativeinterface.IOperateCallback

class MsgServiceHolder(val service: MsgService)

class GroupServiceHolder(val service: GroupService)

class MsgService {
    val recallCalls = mutableListOf<Triple<Any?, List<Long>, Any?>>()

    fun recallMsg(contact: Any?, msgIds: ArrayList<Long>, callback: IOperateCallback?) {
        recallCalls += Triple(contact, msgIds, callback)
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
