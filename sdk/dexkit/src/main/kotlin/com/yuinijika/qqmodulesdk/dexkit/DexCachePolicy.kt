package com.yuinijika.qqmodulesdk.dexkit

/** Identity of the host code a DexKit cache was produced for. */
public data class DexCacheKey(
    public val moduleVersion: String,
    public val hostVersionCode: Long,
    public val hostVersionName: String,
    public val isHotPatched: Boolean = false,
    public val dexFingerprint: String? = null,
) {
    /** Hot-patched hosts must provide a fingerprint before their cache can be reused. */
    public val identityKnown: Boolean get() = !isHotPatched || !dexFingerprint.isNullOrBlank()
}

/**
 * Decides whether a persisted DexKit cache may be reused. Normal hosts match on
 * module version and host version; hot-patched hosts additionally require the
 * same non-empty DEX fingerprint, otherwise a conservative rescan is required.
 */
public object DexCachePolicy {
    public fun canReuse(cached: DexCacheKey, current: DexCacheKey): Boolean {
        if (cached.hostVersionCode != current.hostVersionCode) return false
        if (cached.hostVersionName != current.hostVersionName) return false
        if (cached.isHotPatched != current.isHotPatched) return false
        if (current.isHotPatched) {
            val fingerprint = current.dexFingerprint
            if (fingerprint.isNullOrBlank()) return false
            if (fingerprint != cached.dexFingerprint) return false
            return current.moduleVersion == cached.moduleVersion
        }
        // Non hot-patched hosts: module version changes invalidate cached descriptors only
        // when the module declares it; keep strict equality for predictability.
        return current.moduleVersion == cached.moduleVersion
    }
}
