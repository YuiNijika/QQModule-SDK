package com.yuinijika.qqmodulesdk.test

import com.yuinijika.qqmodulesdk.api.HostCapability
import com.yuinijika.qqmodulesdk.api.HostEnv
import com.yuinijika.qqmodulesdk.api.HostProfile
import com.yuinijika.qqmodulesdk.api.HostType
import com.yuinijika.qqmodulesdk.api.HostVersion
import com.yuinijika.qqmodulesdk.api.ProcessRole

/** Configurable [HostEnv] for JVM tests. */
public class TestHostEnv(
    override val hostProfile: HostProfile,
    override val processRole: ProcessRole = ProcessRole.MAIN,
    override val packageName: String = packageNameFor(hostProfile.hostType),
    override val processName: String = packageName,
    override val hostClassLoader: ClassLoader = TestHostEnv::class.java.classLoader,
    override val moduleId: String = "test-module",
    override val moduleDataPath: String = "/tmp/$moduleId",
    override val accountUin: String? = "10001",
) : HostEnv

public fun packageNameFor(hostType: HostType): String = when (hostType) {
    HostType.QQ -> "com.tencent.mobileqq"
    HostType.TIM -> "com.tencent.tim"
    HostType.QQ_LITE -> "com.tencent.qqlite"
    HostType.QQ_INTL -> "com.tencent.mobileqqi"
    HostType.UNKNOWN -> "com.example.host"
}

public fun testQqEnv(
    versionCode: Long = 4000L,
    role: ProcessRole = ProcessRole.MAIN,
    capabilities: Set<HostCapability> = setOf(HostCapability.NT),
    androidApiLevel: Int = 34,
): TestHostEnv = TestHostEnv(
    hostProfile = HostProfile(
        hostType = HostType.QQ,
        version = HostVersion(versionCode = versionCode, versionName = "9.0.0", buildNum = "10000"),
        androidApiLevel = androidApiLevel,
        capabilities = capabilities,
    ),
    processRole = role,
)

public fun testTimEnv(
    versionCode: Long = 4000L,
    role: ProcessRole = ProcessRole.MAIN,
    capabilities: Set<HostCapability> = setOf(HostCapability.NT),
    androidApiLevel: Int = 34,
): TestHostEnv = TestHostEnv(
    hostProfile = HostProfile(
        hostType = HostType.TIM,
        version = HostVersion(versionCode = versionCode, versionName = "4.0.0", buildNum = "10000"),
        androidApiLevel = androidApiLevel,
        capabilities = capabilities,
    ),
    processRole = role,
)
