package com.yuinijika.qqmodulesdk.qq.ui

import android.content.Context
import android.content.ContextWrapper
import com.tencent.mobileqq.setting.main.NewSettingConfigProvider
import com.tencent.mobileqq.setting.processor.SimpleItemProcessor
import com.yuinijika.qqmodulesdk.hook.HookScope
import com.yuinijika.qqmodulesdk.test.FakeHookEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QqSettingsEntryInjectorTest {
    @Test
    fun injectsEntryIntoNewSettingProviderAndBindsClick() {
        val engine = FakeHookEngine()
        val provider = NewSettingConfigProvider()
        val buildMethod = NewSettingConfigProvider::class.java.getDeclaredMethod("build", Context::class.java)
        val context: Context = object : ContextWrapper(null) {}
        var clicked = false

        val injector = QqSettingsEntryInjector(QqSettingsEntryInjectorTest::class.java.classLoader, HookScope(engine, "settings-test"))
        val result = injector.install(
            SettingsEntrySpec(title = "QQ Module SDK", subtitle = "调试与功能设置", iconResId = 42, groupTitle = "SDK 调试"),
        ) { clicked = true }
        assertEquals(1, result.getOrNull())

        val original = provider.build(context)
        engine.dispatch(buildMethod, provider, arrayOf<Any?>(context)) { original }

        assertEquals(3, original.size)
        val inserted = original[1] as com.tencent.mobileqq.setting.main.SettingGroup
        assertEquals("SDK 调试", inserted.title)
        val item = inserted.items.single() as SimpleItemProcessor
        assertEquals("QQ Module SDK", item.title.toString())
        assertEquals("调试与功能设置", item.subtitle)
        assertEquals(42, item.iconRes)
        assertNotNull(item.clickListener)
        item.clickListener!!.invoke()
        assertTrue(clicked)
    }
}
