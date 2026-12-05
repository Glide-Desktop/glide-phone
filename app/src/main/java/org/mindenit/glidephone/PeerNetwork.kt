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
