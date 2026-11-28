package org.mindenit.glidephone

internal class DefaultNetworkTracker<T> {
    private var current: T? = null

    @Synchronized
    fun available(network: T): Boolean {
        val changed = current != null && current != network
        current = network
        return changed
    }

    @Synchronized
    fun lost(network: T): Boolean {
        if (current != network) return false
        current = null
        return true
    }

    @Synchronized
    fun clear() { current = null }
}
