package com.tencent.qqnt.kernel.nativeinterface

class GroupMemberFixture(
    val uin: Long,
    val uid: String,
    val cardName: String,
    val nick: String,
    val role: String,
    val shutUpTime: Long,
)

class GroupMemberListResult(val infos: Map<String, GroupMemberFixture>)

interface IGroupMemberListCallback {
    fun onResult(errCode: Int, errMsg: String?, result: GroupMemberListResult?)
}
