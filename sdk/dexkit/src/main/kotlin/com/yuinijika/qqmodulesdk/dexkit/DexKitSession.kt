package com.yuinijika.qqmodulesdk.dexkit

import com.yuinijika.qqmodulesdk.api.ErrorCode
import com.yuinijika.qqmodulesdk.api.SdkResult
import com.yuinijika.qqmodulesdk.core.HostReflection
import org.luckypray.dexkit.DexKitBridge
import org.luckypray.dexkit.query.FindClass
import java.io.File
import java.util.Properties

/**
 * Declarative class lookup executed through DexKit. Queries stay confined to this
 * module so the rest of the SDK never depends on DexKit types.
 */
public data class DexTargetSpec(
    public val id: String,
    public val description: String = "",
    public val searchPackages: List<String> = emptyList(),
    public val excludePackages: List<String> = emptyList(),
    public val usingStrings: List<String> = emptyList(),
    public val methodNames: List<String> = emptyList(),
)

/**
 * Wraps a [DexKitBridge] with identity-checked descriptor caching.
 *
 * [cacheFile] persists resolved class names together with the [DexCacheKey] that
 * produced them; the cache is only loaded when [DexCachePolicy.canReuse] agrees
 * with the current key. All failures are returned as [SdkResult.Failure].
 */
public class DexKitSession(
    private val cacheFile: File? = null,
    private val openBridge: (String) -> DexKitBridge = { apkPath -> DexKitBridge.create(apkPath) },
) : AutoCloseable {
    private var bridge: DexKitBridge? = null
    private var hostClassLoader: ClassLoader? = null
    private var cacheKey: DexCacheKey? = null
    private var cacheReused: Boolean = false
    private val targets = LinkedHashMap<String, String>()

    public val isOpen: Boolean
        get() = bridge?.let { runCatching { it.isValid }.getOrDefault(false) } == true

    public val dexCount: Int
        get() = bridge?.let { runCatching { it.getDexNum() }.getOrDefault(0) } ?: 0

    public val isCacheReused: Boolean get() = cacheReused

    public fun open(apkPath: String, hostClassLoader: ClassLoader, cacheKey: DexCacheKey): SdkResult<Unit> {
        close()
        this.hostClassLoader = hostClassLoader
        this.cacheKey = cacheKey
        loadPersistedCache(cacheKey)
        return try {
            bridge = openBridge(apkPath)
            SdkResult.ok(Unit)
        } catch (t: Throwable) {
            bridge = null
            SdkResult.Failure(ErrorCode.INTERNAL, "Failed to open DexKit bridge: ${t.message}", t)
        }
    }

    public fun findClass(spec: DexTargetSpec): SdkResult<Class<*>> {
        val loader = hostClassLoader ?: return SdkResult.Failure(ErrorCode.NOT_READY, "DexKitSession is not open")
        targets[spec.id]?.let { name ->
            HostReflection.loadClass(loader, name)?.let { return SdkResult.ok(it) }
        }
        val currentBridge = bridge ?: return SdkResult.Failure(ErrorCode.NOT_READY, "DexKit bridge is not open")
        val found = try {
            queryClassName(currentBridge, spec)
        } catch (t: Throwable) {
            return SdkResult.Failure(ErrorCode.INTERNAL, "DexKit query failed for '${spec.id}': ${t.message}", t)
        } ?: return SdkResult.Failure(ErrorCode.SYMBOL_NOT_FOUND, "DexKit found no class for '${spec.id}'")
        targets[spec.id] = found
        persistCache()
        val clazz = HostReflection.loadClass(loader, found)
            ?: return SdkResult.Failure(ErrorCode.SYMBOL_NOT_FOUND, "DexKit found '$found' but it cannot be loaded")
        return SdkResult.ok(clazz)
    }

    private fun queryClassName(dexKit: DexKitBridge, spec: DexTargetSpec): String? {
        val query = FindClass().apply {
            if (spec.searchPackages.isNotEmpty()) searchPackages(spec.searchPackages)
            if (spec.excludePackages.isNotEmpty()) excludePackages(spec.excludePackages)
            matcher {
                if (spec.usingStrings.isNotEmpty()) usingStrings(spec.usingStrings)
                if (spec.methodNames.isNotEmpty()) {
                    methods {
                        for (methodName in spec.methodNames) {
                            add { name(methodName) }
                        }
                    }
                }
            }
        }
        return dexKit.findClass(query).firstOrNull()?.name
    }

    private fun loadPersistedCache(currentKey: DexCacheKey) {
        targets.clear()
        cacheReused = false
        val file = cacheFile ?: return
        if (!file.isFile) return
        val properties = runCatching {
            Properties().apply { file.inputStream().use(::load) }
        }.getOrNull() ?: return
        val cachedKey = DexCacheKey(
            moduleVersion = properties.getProperty(KEY_MODULE_VERSION) ?: return,
            hostVersionCode = properties.getProperty(KEY_HOST_VERSION_CODE)?.toLongOrNull() ?: return,
            hostVersionName = properties.getProperty(KEY_HOST_VERSION_NAME) ?: return,
            isHotPatched = properties.getProperty(KEY_HOT_PATCHED)?.toBooleanStrictOrNull() ?: return,
            dexFingerprint = properties.getProperty(KEY_FINGERPRINT)?.takeIf { it.isNotEmpty() },
        )
        if (!DexCachePolicy.canReuse(cachedKey, currentKey)) return
        for ((name, value) in properties) {
            val key = name as? String ?: continue
            if (key.startsWith(TARGET_PREFIX)) {
                targets[key.removePrefix(TARGET_PREFIX)] = value as? String ?: continue
            }
        }
        cacheReused = true
    }

    private fun persistCache() {
        val file = cacheFile ?: return
        val key = cacheKey ?: return
        runCatching {
            file.parentFile?.mkdirs()
            val properties = Properties()
            properties.setProperty(KEY_MODULE_VERSION, key.moduleVersion)
            properties.setProperty(KEY_HOST_VERSION_CODE, key.hostVersionCode.toString())
            properties.setProperty(KEY_HOST_VERSION_NAME, key.hostVersionName)
            properties.setProperty(KEY_HOT_PATCHED, key.isHotPatched.toString())
            properties.setProperty(KEY_FINGERPRINT, key.dexFingerprint.orEmpty())
            for ((id, className) in targets) properties.setProperty(TARGET_PREFIX + id, className)
            file.outputStream().use { properties.store(it, "qq-module-sdk dexkit cache") }
        }
    }

    override fun close() {
        runCatching { bridge?.close() }
        bridge = null
    }

    private companion object {
        const val KEY_MODULE_VERSION = "cache.moduleVersion"
        const val KEY_HOST_VERSION_CODE = "cache.hostVersionCode"
        const val KEY_HOST_VERSION_NAME = "cache.hostVersionName"
        const val KEY_HOT_PATCHED = "cache.isHotPatched"
        const val KEY_FINGERPRINT = "cache.dexFingerprint"
        const val TARGET_PREFIX = "target."
    }
}
