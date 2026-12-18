package com.yuinijika.qqmodulesdk.api

/**
 * Startup metadata shared by every installable SDK action. Implemented by
 * `Feature` / `InfraTask` (and by plain descriptors for bare-mode registrations).
 */
public interface ActionMeta {
    public val key: String
    public val roles: Set<ProcessRole>
    public val phase: StartupPhase
    public val condition: HostCondition
}
