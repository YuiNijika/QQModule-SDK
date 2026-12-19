package com.yuinijika.qqmodulesdk.qq.ui

import android.content.ContextWrapper
import com.tencent.util.QQToastUtil
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QqToastTest {
    @Test
    fun usesHostToastUtilWhenPresent() {
        QQToastUtil.calls.clear()
        val context = object : ContextWrapper(null) {}
        val shown = QqToast.show(QqToastTest::class.java.classLoader, context, "hello sdk", 2)
        assertTrue(shown)
        assertEquals(listOf(2 to "hello sdk"), QQToastUtil.calls)
    }
}
