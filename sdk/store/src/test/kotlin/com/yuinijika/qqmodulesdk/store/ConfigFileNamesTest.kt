package com.yuinijika.qqmodulesdk.store

import com.yuinijika.qqmodulesdk.api.ConfigScope
import org.junit.Assert.assertEquals
import org.junit.Test

class ConfigFileNamesTest {
    @Test
    fun buildsScopedNames() {
        assertEquals("qqmodulesdk_demo-module_global", ConfigFileNames.fileName("demo-module", ConfigScope.GLOBAL))
        assertEquals("qqmodulesdk_demo-module_module", ConfigFileNames.fileName("demo-module", ConfigScope.MODULE))
        assertEquals(
            "qqmodulesdk_demo-module_account_10001",
            ConfigFileNames.fileName("demo-module", ConfigScope.ACCOUNT, "10001"),
        )
    }

    @Test
    fun sanitizesUnsafeCharacters() {
        assertEquals("my_module", ConfigFileNames.fileName("my/module", ConfigScope.GLOBAL).removePrefix("qqmodulesdk_").removeSuffix("_global"))
        assertEquals("module", ConfigFileNames.sanitize("///"))
        assertEquals("a-b_c.d", ConfigFileNames.sanitize("a-b_c.d"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun accountScopeRequiresAccount() {
        ConfigFileNames.fileName("demo", ConfigScope.ACCOUNT, null)
    }

    @Test(expected = IllegalArgumentException::class)
    fun accountScopeRejectsBlankAccount() {
        ConfigFileNames.fileName("demo", ConfigScope.ACCOUNT, "   ")
    }
}
