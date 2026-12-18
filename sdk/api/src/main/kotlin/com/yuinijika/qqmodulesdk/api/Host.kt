package com.yuinijika.qqmodulesdk.api

/** Host application family that the SDK is running inside. */
public enum class HostType {
    QQ,
    TIM,
    QQ_LITE,
    QQ_INTL,
    UNKNOWN,
}

/** Process role of the current host process. */
public enum class ProcessRole {
    MAIN,
    MSF,
    TOOL,
    OPENSDK,
    QZONE,
    QQFAV,
    OTHER,
}

/**
 * Installation phase of a startup action.
 *
 * `CRITICAL` runs synchronously before the host `Application.onCreate` returns;
 * `EARLY` runs synchronously right after it returns; `DEFERRED` waits for the first
 * frame in the main process and runs immediately in background processes; `BACKGROUND`
 * runs after all deferred actions in batches.
 */
public enum class StartupPhase {
    CRITICAL,
    EARLY,
    DEFERRED,
    BACKGROUND,
}

/** Host features that may or may not be available on a given host version. */
public enum class HostCapability {
    NT,
    KERNEL_MSG_SERVICE,
    KERNEL_GROUP_SERVICE,
    KERNEL_FRIEND_SERVICE,
    QROUTE,
    SERVLET_CONTAINER,
    RESOURCE_INJECTION,
    DYNAMIC_ACTIVITY_PROXY,
}

/** Normalized identifier of the hook framework backing the SDK. */
public enum class HookFrameworkKind {
    LEGACY_XPOSED,
    LIBXPOSED,
    ZYGISK,
    OTHER,
}

/** Numeric host version together with the strings carried by the host package. */
public data class HostVersion(
    public val versionCode: Long,
    public val versionName: String = "",
    public val buildNum: String = "",
    public val qua: String = "",
) : Comparable<HostVersion> {
    public fun atLeast(minVersionCode: Long): Boolean = versionCode >= minVersionCode

    override fun compareTo(other: HostVersion): Int = versionCode.compareTo(other.versionCode)

    public companion object {
        public val UNKNOWN: HostVersion = HostVersion(0L)
    }
}

/** Immutable description of the host application and the capabilities it exposes. */
public data class HostProfile(
    public val hostType: HostType,
    public val version: HostVersion = HostVersion.UNKNOWN,
    public val androidApiLevel: Int = 0,
    public val capabilities: Set<HostCapability> = emptySet(),
) {
    public val isQq: Boolean get() = hostType == HostType.QQ
    public val isTim: Boolean get() = hostType == HostType.TIM
    public val isNt: Boolean get() = HostCapability.NT in capabilities

    public fun supports(capability: HostCapability): Boolean = capability in capabilities
}

/** Read-only view of the environment the SDK runs in. */
public interface HostEnv {
    public val hostProfile: HostProfile
    public val packageName: String
    public val processName: String
    public val processRole: ProcessRole
    public val hostClassLoader: ClassLoader
    public val moduleId: String
    public val moduleDataPath: String
    public val accountUin: String?
    public val isMainProcess: Boolean get() = processRole == ProcessRole.MAIN
}

/**
 * Declarative, side-effect free condition deciding whether an action is available
 * on the current host.
 */
public data class HostCondition(
    public val minQqVersionCode: Long = 0L,
    public val minTimVersionCode: Long = 0L,
    public val host: HostRestriction = HostRestriction.ANY,
    public val ntOnly: Boolean = false,
    public val nonZygiskOnly: Boolean = false,
    public val requiredCapabilities: Set<HostCapability> = emptySet(),
    public val extra: (() -> Boolean)? = null,
) {
    public enum class HostRestriction {
        ANY,
        QQ_ONLY,
        TIM_ONLY,
    }

    public fun evaluate(env: HostEnv, framework: HookFrameworkKind = HookFrameworkKind.OTHER): Boolean {
        val profile = env.hostProfile
        if (ntOnly && !profile.isNt) return false
        if (nonZygiskOnly && framework == HookFrameworkKind.ZYGISK) return false
        when (host) {
            HostRestriction.QQ_ONLY -> if (!profile.isQq) return false
            HostRestriction.TIM_ONLY -> if (!profile.isTim) return false
            HostRestriction.ANY -> Unit
        }
        if (minQqVersionCode > 0L && (!profile.isQq || profile.version.versionCode < minQqVersionCode)) return false
        if (minTimVersionCode > 0L && (!profile.isTim || profile.version.versionCode < minTimVersionCode)) return false
        if (!profile.capabilities.containsAll(requiredCapabilities)) return false
        val predicate = extra
        if (predicate != null && !predicate.invoke()) return false
        return true
    }

    public companion object {
        public val None: HostCondition = HostCondition()
    }
}
