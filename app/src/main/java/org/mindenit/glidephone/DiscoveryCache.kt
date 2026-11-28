package org.mindenit.glidephone

import java.util.concurrent.ConcurrentHashMap

internal class DiscoveryCache<T>(private val lifetimeMillis: Long) {
    private data class Entry<T>(val value: T, val seenAt: Long)
    private val entries = ConcurrentHashMap<String, Entry<T>>()

    fun put(id: String, value: T, now: Long): Boolean =
        entries.put(id, Entry(value, now))?.value != value

    fun get(id: String): T? = entries[id]?.value

    fun contains(id: String): Boolean = entries.containsKey(id)

    fun values(): Map<String, T> = entries.mapValues { it.value.value }

    fun clear() = entries.clear()

    fun expire(now: Long): Boolean {
        var changed = false
        entries.forEach { (id, entry) ->
            if (now - entry.seenAt >= lifetimeMillis && entries.remove(id, entry)) changed = true
        }
        return changed
    }
}
