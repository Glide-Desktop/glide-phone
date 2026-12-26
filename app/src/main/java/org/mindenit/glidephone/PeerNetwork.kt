package org.mindenit.glidephone

import java.net.InetAddress
import java.net.NetworkInterface

/** Whether a peer shares a local network with this phone, for the status lines. */
internal object PeerNetwork {
    /** "та сама мережа Wi-Fi" (or without "Wi-Fi" on other links) when [peer] is on one of our subnets. */
    fun describe(peer: InetAddress?): String? {
        peer ?: return null
        val nic = runCatching {
            NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
                .filter { it.isUp && !it.isLoopback }
                .firstOrNull { nic ->
                    nic.interfaceAddresses.any { inSubnet(peer.address, it.address.address, it.networkPrefixLength.toInt()) }
                }
        }.getOrNull() ?: return null
        return if (nic.name.startsWith("wlan")) "та сама мережа Wi-Fi" else "та сама мережа"
    }

    /** One address of this phone; [broadcast] is null on links without one, such as mobile data. */
    class Link(val address: ByteArray, val prefix: Int, val broadcast: InetAddress?)

    fun links(): List<Link> = runCatching {
        NetworkInterface.getNetworkInterfaces()?.toList().orEmpty().flatMap { nic ->
            // An interface may vanish while it is read.
            runCatching {
                if (!nic.isUp || nic.isLoopback) emptyList()
                else nic.interfaceAddresses.map { Link(it.address.address, it.networkPrefixLength.toInt(), it.broadcast) }
            }.getOrDefault(emptyList())
        }
    }.getOrDefault(emptyList())

    /**
     * Where to announce this phone: every local network if [broadcast], and the [last] addresses
     * of absent computers that are on one of them. Nothing goes out over mobile data.
     */
    fun announceTargets(links: List<Link>, broadcast: Boolean, last: List<InetAddress>): List<InetAddress> {
        val local = if (broadcast) links.mapNotNull { it.broadcast } else emptyList()
        val everyone = if (local.isEmpty()) emptyList() else listOf(InetAddress.getByName("255.255.255.255"))
        return (everyone + local + last.filter { peer -> links.any { inSubnet(peer.address, it.address, it.prefix) } }).distinct()
    }

    /** Pause after the [round]th announcement (from 0) while nothing changes: 15 s, doubling up to 5 min. */
    fun announceDelayMs(round: Int): Long = (ANNOUNCE_INTERVAL_MS shl round.coerceIn(0, 5)).coerceAtMost(MAX_ANNOUNCE_INTERVAL_MS)

    const val ANNOUNCE_INTERVAL_MS = 15_000L
    private const val MAX_ANNOUNCE_INTERVAL_MS = 5L * 60 * 1000

    /** True when the first [prefix] bits of [a] and [b] match (same address family only). */
    fun inSubnet(a: ByteArray, b: ByteArray, prefix: Int): Boolean {
        if (a.size != b.size || prefix <= 0 || prefix > a.size * 8) return false
        for (bit in 0 until prefix) {
            val mask = 0x80 ushr (bit % 8)
            if ((a[bit / 8].toInt() and mask) != (b[bit / 8].toInt() and mask)) return false
        }
        return true
    }
}
