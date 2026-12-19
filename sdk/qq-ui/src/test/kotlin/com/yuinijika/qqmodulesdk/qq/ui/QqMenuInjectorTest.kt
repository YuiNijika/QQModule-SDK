package com.yuinijika.qqmodulesdk.qq.ui

import com.tencent.mobileqq.aio.msg.AIOMsgItem
import com.tencent.mobileqq.aio.msglist.holder.component.text.AIOTextContentComponent
import com.yuinijika.qqmodulesdk.api.ErrorCode
import com.yuinijika.qqmodulesdk.api.qq.MessageElement
import com.yuinijika.qqmodulesdk.hook.HookScope
import com.yuinijika.qqmodulesdk.test.FakeHookEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QqMenuInjectorTest {
    private class HostRecord(
        val msgId: Long,
        val chatType: Int,
        val peerUin: String,
        val senderUin: String,
        val elements: List<Any>,
    )

    private class FakeElement(val elementType: Int, val textElement: FakeText)
    private class FakeText(val content: String)

    private class FakeProvider : QqMenuItemProvider {
        var click: (() -> Unit)? = null
        var createdFor: Any? = null

        override fun create(message: Any, spec: QqMenuItemSpec, click: () -> Unit): Any? {
            createdFor = message
            this.click = click
            return "sdk:${spec.text}:${spec.itemId}"
        }
    }

    @Test
    fun prependsMenuItemAndMapsMessageOnClick() {
        val engine = FakeHookEngine()
        val provider = FakeProvider()
        var clicked: QqMenuClickContext? = null
        val spec = QqMenuItemSpec(text = "SDK 调试", iconResId = 7, itemId = 99) { context -> clicked = context }
        val record = HostRecord(5L, 1, "10002", "10002", listOf(FakeElement(1, FakeText("hi"))))
        val msg = AIOMsgItem(record)
        val component = AIOTextContentComponent(msg)
        val method = AIOTextContentComponent::class.java.getDeclaredMethod("getMenuList")
        val injector = QqMenuInjector(
            hostClassLoader = QqMenuInjectorTest::class.java.classLoader,
            scope = HookScope(engine, "menu-test"),
            itemProvider = provider,
            componentClassNames = listOf(AIOTextContentComponent::class.java.name),
        )
        assertEquals(1, injector.install(spec).getOrNull())
        val items = engine.dispatch(method, component, arrayOf<Any?>()) { component.getMenuList() }
        assertEquals(listOf<Any>("sdk:SDK 调试:99", "host-item"), items)
        assertTrue(provider.createdFor === msg)
        assertNotNull(provider.click)
        provider.click!!.invoke()
        val context = clicked
        assertNotNull(context)
        assertEquals(5L, context?.message?.id)
        assertEquals("10002", context?.message?.contact?.peerUin)
        assertEquals("hi", context?.message?.text)
        assertEquals("hi", (context?.message?.elements?.first() as? MessageElement.Text)?.content)
    }

    @Test
    fun reportsFailureWhenNothingCanBeHooked() {
        val engine = FakeHookEngine()
        val injector = QqMenuInjector(
            hostClassLoader = QqMenuInjectorTest::class.java.classLoader,
            scope = HookScope(engine, "menu-test"),
            itemProvider = FakeProvider(),
            componentClassNames = listOf("com.example.MissingComponent"),
        )
        val result = injector.install(QqMenuItemSpec("x", 0, 1) {})
        assertEquals(ErrorCode.HOST_UNSUPPORTED, result.errorOrNull()?.code)
    }
}
