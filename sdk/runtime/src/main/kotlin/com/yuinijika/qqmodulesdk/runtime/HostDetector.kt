package com.yuinijika.qqmodulesdk.runtime

import com.yuinijika.qqmodulesdk.api.HostCapability
import com.yuinijika.qqmodulesdk.api.HostType

/** Pure rules mapping host package names and versions to SDK host metadata. */
public object HostDetector {
    public const val PACKAGE_QQ: String = "com.tencent.mobileqq"
    public const val PACKAGE_TIM: String = "com.tencent.tim"
    public const val PACKAGE_QQ_LITE: String = "com.tencent.qqlite"
    public const val PACKAGE_QQ_INTL: String = "com.tencent.mobileqqi"

    /** First QQ version code built on the NT architecture (8.9.63 beta). */
    public const val FIRST_NT_QQ_VERSION_CODE: Long = 4176L

    public fun detectHostType(packageName: String): HostType = when (packageName) {
        PACKAGE_QQ -> HostType.QQ
        PACKAGE_TIM -> HostType.TIM
        PACKAGE_QQ_LITE -> HostType.QQ_LITE
        PACKAGE_QQ_INTL -> HostType.QQ_INTL
        else -> HostType.UNKNOWN
    }

    /**
     * Conservative NT detection. Only QQ has an established numeric threshold here;
     * other hosts stay non-NT until a host adapter explicitly enables the capability.
     */
    public fun isNt(hostType: HostType, versionCode: Long): Boolean = when (hostType) {
        HostType.QQ -> versionCode >= FIRST_NT_QQ_VERSION_CODE
        else -> false
    }

    public fun detectCapabilities(hostType: HostType, versionCode: Long): Set<HostCapability> {
        val result = linkedSetOf<HostCapability>()
        if (isNt(hostType, versionCode)) result += HostCapability.NT
        if (hostType == HostType.QQ || hostType == HostType.TIM) {
            result += HostCapability.RESOURCE_INJECTION
            result += HostCapability.DYNAMIC_ACTIVITY_PROXY
        }
        return result
    }
}
