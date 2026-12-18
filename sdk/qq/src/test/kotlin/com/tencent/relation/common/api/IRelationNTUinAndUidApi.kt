package com.tencent.relation.common.api

interface IRelationNTUinAndUidApi {
    fun getUidFromUin(uin: String): String
    fun getUinFromUid(uid: String): String
}
