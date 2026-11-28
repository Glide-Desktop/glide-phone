package org.mindenit.glidephone

import org.junit.Assert.*
import org.junit.Test

class DiscoveryCacheTest {
    @Test
    fun repeatedAnnouncementsRefreshExpiryWithoutChangingTheCandidate() {
        val cache = DiscoveryCache<String>(60)
        assertTrue(cache.put("phone", "first", 0))
        assertFalse(cache.put("phone", "first", 40))
        assertFalse(cache.expire(60))
        assertEquals("first", cache.get("phone"))
        assertTrue(cache.expire(100))
        assertNull(cache.get("phone"))
        assertFalse(cache.expire(101))
    }
}
