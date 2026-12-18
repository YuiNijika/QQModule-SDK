package com.yuinijika.qqmodulesdk.feature

import com.yuinijika.qqmodulesdk.api.ActionMeta
import com.yuinijika.qqmodulesdk.api.ConfigStore
import com.yuinijika.qqmodulesdk.api.ErrorCode
import com.yuinijika.qqmodulesdk.api.HookFrameworkKind
import com.yuinijika.qqmodulesdk.api.HostCondition
import com.yuinijika.qqmodulesdk.api.HostEnv
import com.yuinijika.qqmodulesdk.api.LogLevel
import com.yuinijika.qqmodulesdk.api.NoOpLog
import com.yuinijika.qqmodulesdk.api.ProcessRole
import com.yuinijika.qqmodulesdk.api.SdkLog
import com.yuinijika.qqmodulesdk.api.SdkResult
import com.yuinijika.qqmodulesdk.api.StartupPhase
import com.yuinijika.qqmodulesdk.core.ErrorPhase
import com.yuinijika.qqmodulesdk.core.ErrorStore
import com.yuinijika.qqmodulesdk.core.StartupPlan
import com.yuinijika.qqmodulesdk.core.StartupPlanner
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

/**
 * A user-facing SDK feature: metadata, a persisted on/off switch, typed options
 * and an [install] block. Instances are bound to a [ConfigStore] by
 * [FeatureRegistry] before any option is read or written.
 */
public abstract class Feature(
    final override val key: String,
    public val name: String,
    public val description: String = "",
    public val defaultEnabled: Boolean = false,
    final override val roles: Set<ProcessRole> = setOf(ProcessRole.MAIN),
    final override val phase: StartupPhase = StartupPhase.EARLY,
    final override val condition: HostCondition = HostCondition.None,
    public val uiOrder: Int = 1000,
) : ActionMeta {
    private val optionDescriptors = ArrayList<OptionDescriptor>()
    private val optionKeys = HashSet<String>()

    @Volatile
    private var boundStore: ConfigStore? = null

    /** Declared options in declaration order. */
    public val options: List<OptionDescriptor> get() = optionDescriptors.toList()

    /** Whether the feature is an infrastructure task hidden from settings UIs. */
    public open val hidden: Boolean get() = false

    /**
     * Decides whether the feature should install, given the persisted switch value.
     * Normal features honour the switch; [InfraTask] always returns `true`.
     */
    public open fun allows(userEnabled: Boolean): Boolean = userEnabled

    /** Installs hooks/services for this feature. Must not perform blocking I/O. */
    protected abstract fun install()

    internal fun attachStore(store: ConfigStore) {
        boundStore = store
    }

    internal val store: ConfigStore
        get() = boundStore ?: error("Feature '$key' is not bound to a ConfigStore; register it with FeatureRegistry first")

    internal fun performInstall() {
        install()
    }

    private fun registerOption(descriptor: OptionDescriptor): OptionDescriptor {
        require(descriptor.settingKey.isNotBlank()) { "Option settingKey must not be blank in feature '$key'" }
        require(optionKeys.add(descriptor.settingKey)) {
            "Duplicate option '${descriptor.settingKey}' in feature '$key'"
        }
        optionDescriptors += descriptor
        return descriptor
    }

    protected fun booleanOption(
        settingKey: String,
        name: String = "",
        defaultValue: Boolean = false,
        description: String = "",
        hidden: Boolean = false,
    ): ReadWriteProperty<Feature, Boolean> {
        val descriptor = registerOption(
            OptionDescriptor(
                featureKey = key,
                settingKey = settingKey,
                name = name,
                description = description,
                kind = OptionKind.BOOLEAN,
                defaultValue = defaultValue,
                hidden = hidden,
            ),
        )
        return object : ReadWriteProperty<Feature, Boolean> {
            override fun getValue(thisRef: Feature, property: KProperty<*>): Boolean =
                thisRef.store.getBoolean(descriptor.fullKey, defaultValue)

            override fun setValue(thisRef: Feature, property: KProperty<*>, value: Boolean) {
                thisRef.store.putBoolean(descriptor.fullKey, value)
            }
        }
    }

    protected fun intOption(
        settingKey: String,
        name: String = "",
        defaultValue: Int = 0,
        choices: List<String> = emptyList(),
        description: String = "",
        hidden: Boolean = false,
    ): ReadWriteProperty<Feature, Int> {
        if (choices.isNotEmpty()) {
            require(defaultValue in choices.indices) {
                "Default value $defaultValue is out of range for option '$settingKey' in feature '$key'"
            }
        }
        val descriptor = registerOption(
            OptionDescriptor(
                featureKey = key,
                settingKey = settingKey,
                name = name,
                description = description,
                kind = if (choices.isEmpty()) OptionKind.INT else OptionKind.INT_CHOICE,
                defaultValue = defaultValue,
                choices = choices,
                hidden = hidden,
            ),
        )
        return object : ReadWriteProperty<Feature, Int> {
            override fun getValue(thisRef: Feature, property: KProperty<*>): Int =
                thisRef.store.getInt(descriptor.fullKey, defaultValue)

            override fun setValue(thisRef: Feature, property: KProperty<*>, value: Int) {
                thisRef.store.putInt(descriptor.fullKey, value)
            }
        }
    }

    protected fun stringOption(
        settingKey: String,
        name: String = "",
        defaultValue: String = "",
        description: String = "",
        hidden: Boolean = false,
    ): ReadWriteProperty<Feature, String> {
        val descriptor = registerOption(
            OptionDescriptor(
                featureKey = key,
                settingKey = settingKey,
                name = name,
                description = description,
                kind = OptionKind.STRING,
                defaultValue = defaultValue,
                hidden = hidden,
            ),
        )
        return object : ReadWriteProperty<Feature, String> {
            override fun getValue(thisRef: Feature, property: KProperty<*>): String =
                thisRef.store.getString(descriptor.fullKey, defaultValue) ?: defaultValue

            override fun setValue(thisRef: Feature, property: KProperty<*>, value: String) {
                thisRef.store.putString(descriptor.fullKey, value)
            }
        }
    }
}

/**
 * Infrastructure task: always enabled, never shown in settings. Used for SDK
 * skeleton tasks such as menu builders or event bridges.
 */
public abstract class InfraTask(
    key: String,
    name: String = "",
    description: String = "",
    roles: Set<ProcessRole> = setOf(ProcessRole.MAIN),
    phase: StartupPhase = StartupPhase.EARLY,
    condition: HostCondition = HostCondition.None,
) : Feature(
    key = key,
    name = name,
    description = description,
    defaultEnabled = false,
    roles = roles,
    phase = phase,
    condition = condition,
) {
    final override val hidden: Boolean get() = true

    final override fun allows(userEnabled: Boolean): Boolean = true
}

/** Install failure captured while running a phase. */
public data class FeatureFailure(
    public val featureKey: String,
    public val error: Throwable,
)

/** Outcome of installing one startup phase. */
public data class PhaseReport(
    public val phase: StartupPhase,
    public val installed: List<String>,
    public val failures: List<FeatureFailure>,
) {
    public val hasFailures: Boolean get() = failures.isNotEmpty()
}

/**
 * Owns the registered feature set for one module process: binds configuration,
 * builds the startup plan and installs phases with per-feature error isolation.
 */
public class FeatureRegistry(
    private val configStore: ConfigStore,
    private val env: HostEnv,
    private val framework: HookFrameworkKind = HookFrameworkKind.OTHER,
    private val errors: ErrorStore = ErrorStore(),
    private val log: SdkLog = NoOpLog,
) {
    private val features = LinkedHashMap<String, Feature>()
    private val planner = StartupPlanner()

    public fun register(vararg items: Feature): FeatureRegistry = register(items.toList())

    public fun register(items: Iterable<Feature>): FeatureRegistry {
        for (item in items) {
            require(item.key.isNotBlank()) { "Feature key must not be blank" }
            require(features.putIfAbsent(item.key, item) == null) {
                "Duplicate feature key '${item.key}'"
            }
            item.attachStore(configStore)
        }
        return this
    }

    public fun feature(key: String): Feature? = features[key]

    public val all: List<Feature> get() = features.values.toList()

    /** Whether [feature] is enabled by the user's persisted switch and its own policy. */
    public fun isEnabled(feature: Feature): Boolean {
        val userEnabled = if (feature.hidden) true else configStore.getBoolean(feature.key, feature.defaultEnabled)
        return feature.allows(userEnabled)
    }

    /** Builds the plan for the current process, role and host conditions. */
    public fun plan(): StartupPlan<Feature> =
        planner.plan(features.values.toList(), env, framework) { isEnabled(it) }

    /** Runs one feature's `install()` block, isolating and attributing any failure. */
    public fun install(feature: Feature): SdkResult<Unit> = try {
        feature.performInstall()
        SdkResult.ok(Unit)
    } catch (t: Throwable) {
        errors.report(feature.key, ErrorPhase.FEATURE_INSTALL, "Feature install failed: ${feature.name}", t)
        log.log(LogLevel.ERROR, "FeatureRegistry", "Feature '${feature.key}' failed to install", t)
        SdkResult.Failure(ErrorCode.INTERNAL, "Feature '${feature.key}' failed to install", t)
    }

    public fun runPhase(plan: StartupPlan<Feature>, phase: StartupPhase): PhaseReport {
        val installed = ArrayList<String>()
        val failures = ArrayList<FeatureFailure>()
        for (feature in plan.of(phase)) {
            when (val result = install(feature)) {
                is SdkResult.Success -> installed += feature.key
                is SdkResult.Failure -> failures += FeatureFailure(
                    feature.key,
                    result.cause ?: IllegalStateException(result.message),
                )
            }
        }
        return PhaseReport(phase, installed, failures)
    }

    public fun installAll(plan: StartupPlan<Feature>): List<PhaseReport> =
        StartupPhase.entries.map { runPhase(plan, it) }

    public fun errors(): ErrorStore = errors
}
