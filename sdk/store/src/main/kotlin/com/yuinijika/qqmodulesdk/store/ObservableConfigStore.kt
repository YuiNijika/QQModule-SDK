package com.yuinijika.qqmodulesdk.store

import com.yuinijika.qqmodulesdk.api.ConfigStore
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean

/** Notified after a key changes; [value] is null when the key was removed. */
public fun interface ConfigChangeListener {
    public fun onConfigChanged(key: String, value: Any?)
}

/** Wraps a [ConfigStore] and notifies listeners after every successful write or removal. */
public class ObservableConfigStore(
    private val delegate: ConfigStore,
    private val errorHandler: (key: String, error: Throwable) -> Unit = { _, _ -> },
) : ConfigStore {
    private val listeners = CopyOnWriteArrayList<ConfigChangeListener>()

    public fun addListener(listener: ConfigChangeListener): AutoCloseable {
        listeners += listener
        val removed = AtomicBoolean(false)
        return AutoCloseable {
            if (removed.compareAndSet(false, true)) listeners.remove(listener)
        }
    }

    public val listenerCount: Int get() = listeners.size

    private fun notifyChange(key: String, value: Any?) {
        for (listener in listeners) {
            try {
                listener.onConfigChanged(key, value)
            } catch (t: Throwable) {
                runCatching { errorHandler(key, t) }
            }
        }
    }
    override fun contains(key: String): Boolean = delegate.contains(key)

    override fun getBoolean(key: String, defaultValue: Boolean): Boolean = delegate.getBoolean(key, defaultValue)

    override fun getInt(key: String, defaultValue: Int): Int = delegate.getInt(key, defaultValue)

    override fun getLong(key: String, defaultValue: Long): Long = delegate.getLong(key, defaultValue)

    override fun getString(key: String, defaultValue: String?): String? = delegate.getString(key, defaultValue)

    override fun putBoolean(key: String, value: Boolean) {
        delegate.putBoolean(key, value)
        notifyChange(key, value)
    }

    override fun putInt(key: String, value: Int) {
        delegate.putInt(key, value)
        notifyChange(key, value)
    }

    override fun putLong(key: String, value: Long) {
        delegate.putLong(key, value)
        notifyChange(key, value)
    }

    override fun putString(key: String, value: String) {
        delegate.putString(key, value)
        notifyChange(key, value)
    }

    override fun remove(key: String) {
        delegate.remove(key)
        notifyChange(key, null)
    }

    override fun keys(): Set<String> = delegate.keys()

    override fun snapshot(): Map<String, Any> = delegate.snapshot()
}
