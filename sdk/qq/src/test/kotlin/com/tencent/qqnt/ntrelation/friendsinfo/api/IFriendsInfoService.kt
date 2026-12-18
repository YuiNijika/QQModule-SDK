package com.tencent.qqnt.ntrelation.friendsinfo.api

interface IFriendsInfoService {
    fun isFriend(uid: String, caller: String): Boolean
}
