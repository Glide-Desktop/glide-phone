package org.mindenit.glidephone

import org.junit.Assert.assertEquals
import org.junit.Test
import java.net.InetAddress

class PeerNetworkTest {
    private fun ip(text: String): InetAddress = InetAddress.getByName(text)
    private val wifi = PeerNetwork.Link(ip("192.168.1.7").address, 24, ip("192.168.1.255"))
    private val mobile = PeerNetwork.Link(ip("10.20.30.40").address, 30, null)
    private val atHome = ip("192.168.1.20")
    private val everyone = ip("255.255.255.255")

    @Test
    fun anAbsentComputerIsAnnouncedToOnlyOnItsOwnNetwork() {
        assertEquals(listOf(everyone, ip("192.168.1.255"), atHome), PeerNetwork.announceTargets(listOf(mobile, wifi), true, listOf(atHome)))
        assertEquals(emptyList<InetAddress>(), PeerNetwork.announceTargets(listOf(mobile), true, listOf(atHome)))
        // An untrusted Wi-Fi: no broadcast, but paired computers on it still hear from the phone.
        assertEquals(listOf(atHome), PeerNetwork.announceTargets(listOf(mobile, wifi), false, listOf(atHome, ip("192.168.2.20"))))
    }

    @Test
    fun announcementsBecomeRarerUpToFiveMinutes() {
        assertEquals(listOf(15L, 30L, 60L, 120L, 240L, 300L, 300L),
            listOf(0, 1, 2, 3, 4, 5, 1000).map { PeerNetwork.announceDelayMs(it) / 1000 })
    }

    @Test
    fun theSilenceLimitFollowsTheHeartbeatOfEachProtocol() {
        assertEquals(listOf(0, 0, 30_000, 150_000), listOf(null, 1, 2, 3).map(TrustedConnection::silenceLimitMs))
    }

    @Test
    fun coversAreReducedButNeverBelowTheWantedSize() {
        assertEquals(listOf(1, 1, 2, 4, 1), listOf(300, 1000, 1200, 2048, -1).map { coverSample(it, 512) })
    }
}
