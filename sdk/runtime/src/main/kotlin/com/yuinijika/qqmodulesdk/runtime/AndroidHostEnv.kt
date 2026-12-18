package com.yuinijika.qqmodulesdk.runtime

import android.app.Application
import android.os.Build
import com.yuinijika.qqmodulesdk.api.HostCapability
import com.yuinijika.qqmodulesdk.api.HostEnv
import com.yuinijika.qqmodulesdk.api.HostProfile
import com.yuinijika.qqmodulesdk.api.HostType
import com.yuinijika.qqmodulesdk.api.HostVersion
import com.yuinijika.qqmodulesdk.api.ProcessRole
import com.yuinijika.qqmodulesdk.core.ProcessRoleResolver

/**
 * Android-backed [HostEnv]. Host profile values are read lazily from the host
 * package so construction stays cheap during process startup.
 */
public class AndroidHostEnv(
    public val application: Application,
    override val hostClassLoader: ClassLoader,
    override val moduleId: String,
    override val moduleDataPath: String,
    override val processName: String = ProcessIdentity.current { application.packageName },
    override val accountUin: String? = null,
    private val hostTypeOverride: HostType? = null,
    private val versionOverride: HostVersion? = null,
    private val capabilitiesOverride: Set<HostCapability>? = null,
) : HostEnv {
    override val packageName: String get() = application.packageName

    override val processRole: ProcessRole
        get() = ProcessRoleResolver.resolve(packageName, processName)

    override val hostProfile: HostProfile by lazy { readProfile() }

    private fun readProfile(): HostProfile {
        val hostType = hostTypeOverride ?: HostDetector.detectHostType(packageName)
        val version = versionOverride ?: readVersion()
        val capabilities = capabilitiesOverride ?: HostDetector.detectCapabilities(hostType, version.versionCode)
        return HostProfile(hostType, version, Build.VERSION.SDK_INT, capabilities)
    }

    private fun readVersion(): HostVersion = runCatching {
        val info = application.packageManager.getPackageInfo(packageName, 0)
        @Suppress("DEPRECATION")
        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode else info.versionCode.toLong()
        HostVersion(versionCode = code, versionName = info.versionName.orEmpty())
    }.getOrDefault(HostVersion.UNKNOWN)
}
