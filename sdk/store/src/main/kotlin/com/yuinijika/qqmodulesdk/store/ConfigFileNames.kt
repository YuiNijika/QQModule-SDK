package com.yuinijika.qqmodulesdk.store

import com.yuinijika.qqmodulesdk.api.ConfigScope

/** Derives stable SharedPreferences file names for scoped module configuration. */
public object ConfigFileNames {
    public fun fileName(moduleId: String, scope: ConfigScope, accountUin: String? = null): String {
        val module = sanitize(moduleId)
        val suffix = when (scope) {
            ConfigScope.GLOBAL -> "global"
            ConfigScope.MODULE -> "module"
            ConfigScope.ACCOUNT -> {
                val account = accountUin?.trim().orEmpty()
                require(account.isNotEmpty()) { "accountUin is required for ACCOUNT scope" }
                "account_${sanitize(account)}"
            }
        }
        return "qqmodulesdk_${module}_$suffix"
    }

    public fun sanitize(value: String): String {
        val cleaned = value.trim().replace(Regex("[^A-Za-z0-9_.-]"), "_").trim('_', '.')
        return cleaned.ifEmpty { "module" }
    }
}
