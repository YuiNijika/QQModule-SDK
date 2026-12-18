package com.yuinijika.qqmodulesdk.feature

/** Storage type of a declared feature option. */
public enum class OptionKind {
    BOOLEAN,
    INT,
    INT_CHOICE,
    STRING,
}

/**
 * Immutable description of one option. Its persisted key is derived from
 * [featureKey] and [settingKey], so the declaration site and the read/write site
 * cannot drift apart. The derived key must not be renamed after release.
 */
public data class OptionDescriptor(
    public val featureKey: String,
    public val settingKey: String,
    public val name: String,
    public val description: String,
    public val kind: OptionKind,
    public val defaultValue: Any,
    public val choices: List<String> = emptyList(),
    public val hidden: Boolean = false,
) {
    public val fullKey: String get() = "${featureKey}_$settingKey"
}
