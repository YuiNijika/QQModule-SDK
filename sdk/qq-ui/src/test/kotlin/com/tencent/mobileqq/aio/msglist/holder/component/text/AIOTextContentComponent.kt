package com.tencent.mobileqq.aio.msglist.holder.component.text

import com.tencent.mobileqq.aio.msg.AIOMsgItem
import com.tencent.mobileqq.aio.msglist.holder.component.BaseContentComponent

class AIOTextContentComponent(message: AIOMsgItem) : BaseContentComponent(message) {
    override fun getMenuList(): MutableList<Any> = mutableListOf<Any>("host-item")
}
