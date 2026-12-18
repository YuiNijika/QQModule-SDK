package com.yuinijika.qqmodulesdk.annotations

/**
 * Marks a [com.yuinijika.qqmodulesdk.feature.Feature] (or `InfraTask`) for
 * registration into the KSP-generated feature list.
 *
 * Process roles, startup phase and availability conditions are declared once in
 * the feature constructor; this annotation only controls registration, so there
 * is no duplicate metadata to keep in sync.
 */
@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.SOURCE)
public annotation class Register(
    /** When `false` the processor omits the class from the generated list. */
    public val enabled: Boolean = true,
)
