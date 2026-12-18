package com.yuinijika.qqmodulesdk.store.android

import android.content.Context
import com.yuinijika.qqmodulesdk.api.ConfigScope
import com.yuinijika.qqmodulesdk.api.ConfigStore
import com.yuinijika.qqmodulesdk.store.ConfigFileNames
import java.util.concurrent.ConcurrentHashMap

/**
 * Lazily creates one [ConfigStore] per [ConfigScope] for a module. File names
 * include the sanitized module id and, for account scope, the account uin.
 */
public class ScopedConfigStores(
    context: Context,
    private val moduleId: String,
    private val accountUin: String? = null,
) {
    private val appContext: Context = context.applicationContext ?: context
    private val cache = ConcurrentHashMap<String, ConfigStore>()

    public fun forScope(scope: ConfigScope): ConfigStore {
        val name = ConfigFileNames.fileName(moduleId, scope, accountUin)
        return cache.computeIfAbsent(name) { fileName ->
            SharedPreferencesConfigStore(appContext.getSharedPreferences(fileName, Context.MODE_PRIVATE))
        }
    }
}
