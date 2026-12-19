package com.tencent.mobileqq.aio.msglist.holder.component

import com.tencent.mobileqq.aio.msg.AIOMsgItem

abstract class BaseContentComponent(protected val message: AIOMsgItem) {
    fun getMsg(): AIOMsgItem = message
    abstract fun getMenuList(): MutableList<Any>
}
