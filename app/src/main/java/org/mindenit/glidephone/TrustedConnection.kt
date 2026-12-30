package org.mindenit.glidephone

import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.IOException
import java.net.SocketTimeoutException

/** Runs only after pairing and certificate pinning. Caller closes the socket. */
internal class TrustedConnection(
    val pending: IncomingHandshake.Pending,
    private val identity: LocalIdentity.Identity,
    private val trusted: TrustedPeerStore,
    private val onPacketReceived: (type: String, body: JSONObject) -> Unit = { _, _ -> }
) {
    private val writeLock = Any()

    /** The packet types the peer last heard this phone takes (the handshake lists them all). */
    @Volatile var announcedIncoming: List<String> = IdentityPacket.INCOMING

    /** Sends [packetJson], which is a packet of [type]. */
    fun send(packetJson: String, type: String): Boolean = synchronized(writeLock) {
        try {
            val socket = pending.socket
            if (type !in pending.peer.incomingCapabilities) return@synchronized false
            if (!socket.isClosed && socket.isConnected) {
                val bytes = packetJson.toByteArray(Charsets.UTF_8)
                socket.outputStream.write(bytes)
                if (!packetJson.endsWith("\n")) {
                    socket.outputStream.write('\n'.code)
                }
                socket.outputStream.flush()
                true
            } else false
        } catch (_: Exception) {
            false
        }
    }

    /** Sends a protocol-level packet (e.g. unpair) without the capability gate. */
    fun sendRaw(packetJson: String): Boolean = synchronized(writeLock) {
        try {
            val out = pending.socket.outputStream
            out.write(packetJson.toByteArray(Charsets.UTF_8))
            if (!packetJson.endsWith("\n")) out.write('\n'.code)
            out.flush()
            true
        } catch (_: Exception) {
            false
        }
    }

    /** Reads until the link ends; closing the socket from another thread ends it too. */
    fun run(keepRunning: () -> Boolean) {
        val socket = pending.socket
        socket.soTimeout = silenceLimitMs(pending.peer.glideProtocol)
        socket.keepAlive = true
        val input = socket.inputStream.buffered()
        val line = ByteArrayOutputStream()

        while (keepRunning()) {
            val byte = try { input.read() } catch (_: SocketTimeoutException) { throw IOException("Peer went silent") }
            if (byte < 0) throw EOFException("Peer disconnected")
            if (byte == '\n'.code) {
                val lineStr = line.toString(Charsets.UTF_8.name())
                line.reset()
                handleIncomingLine(lineStr)
            } else {
                if (line.size() >= IdentityPacket.MAX_BYTES) throw IOException("Packet too large")
                line.write(byte)
            }
        }
    }

    private fun handleIncomingLine(lineStr: String) {
        // Too deeply nested to parse safely: drop it (see JsonGuard).
        if (!JsonGuard.shallow(lineStr)) return
        try {
            val packet = JSONObject(lineStr)
            val type = packet.optString("type")
            val body = packet.optJSONObject("body") ?: JSONObject()
            // Payload metadata lives at the top level of a KDE Connect packet.
            if (packet.has("payloadSize")) body.put(ProtocolPackets.KEY_PAYLOAD_SIZE, packet.optLong("payloadSize", -1))
            packet.optJSONObject("payloadTransferInfo")?.optInt("port", -1)?.takeIf { it > 0 }
                ?.let { body.put(ProtocolPackets.KEY_PAYLOAD_PORT, it) }

            if (type == ProtocolPackets.TYPE_HEARTBEAT && (pending.peer.glideProtocol ?: 0) >= 2) {
                sendRaw(ProtocolPackets.heartbeat())
                return
            }

            if (type == ProtocolPackets.TYPE_PAIR) {
                val pair = body.opt("pair") as? Boolean ?: true
                trusted.remove(pending.peer.id, identity.id, pending.certificate)
                // pair=false is an unpair. pair=true from a device we already trust means it
                // lost our pairing: KDE Connect unpairs too, so the peer can pair afresh
                // over a new, untrusted link.
                throw IOException(if (pair) "Peer requested pairing again" else "Peer unpaired")
            }

            onPacketReceived(type, body)
        } catch (e: Exception) {
            if (e is IOException) throw e
        }
    }

    internal companion object {
        /**
         * How long a computer may be silent before its link counts as dead, though TCP may take
         * many minutes to notice (it went to sleep or left the network). Glide desktops send a
         * heartbeat: every 10 s with protocol 2, every 60 s with protocol 3. 0 is no limit.
         */
        fun silenceLimitMs(glideProtocol: Int?): Int = when {
            glideProtocol == null || glideProtocol < 2 -> 0
            glideProtocol == 2 -> 30_000
            else -> 150_000
        }
    }
}
