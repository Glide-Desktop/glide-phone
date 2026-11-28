package org.mindenit.glidephone

import org.junit.Assert.*
import org.junit.Test

class DefaultNetworkTrackerTest {
    @Test
    fun onlyTheCurrentNetworkCausesAConnectionReset() {
        val tracker = DefaultNetworkTracker<String>()
        assertFalse(tracker.available("home"))
        assertFalse(tracker.available("home"))
        assertTrue(tracker.available("office"))
        assertFalse(tracker.lost("home"))
        assertTrue(tracker.lost("office"))
        assertFalse(tracker.lost("office"))
        assertFalse(tracker.available("home"))
    }
}
