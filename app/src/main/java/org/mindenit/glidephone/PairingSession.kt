package org.mindenit.glidephone

import android.os.SystemClock
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.IOException
import java.net.SocketTimeoutException

/** Common hook so the UI can confirm/reject a pairing by device id. */
internal interface PairingDecider {
    fun decide(accept: Boolean)
}

/**
 * Pairing over an encrypted but not yet trusted link. The link stays open (so the
 * peer remains "available") until either side asks to pair: call [initiate] to send
 * our own request, or the peer's request is picked up automatically. Either way the
 * same v8 verification code is shown and must be confirmed locally via [decide].
 * A rejected or expired attempt returns the session to idle instead of dropping the
 * link. Runs on an IO thread; returns only once the peer certificate is pinned.
 */
internal class PairingSession(
    private val pending: IncomingHandshake.Pending,
    private val identity: LocalIdentity.Identity,
    private val trustedPeers: TrustedPeerStore
) : PairingDecider {
    @Volatile private var decision: Boolean? = null
    @Volatile private var initiateRequested = false

    /** True while a verification code is on screen (a request is pending either way). */
    @Volatile var isPairing = false
        private set

    fun initiate() { initiateRequested = true }

    @Volatile private var probeRequested = false

    /** Find out whether the computer still knows this link; writing to a dead one ends it. */
    fun probe() { probeRequested = true }

    override fun decide(accept: Boolean) { decision = accept }

    @Throws(IOException::class)
    fun run(showCode: (String) -> Unit, onAttemptEnded: (cancelledLocally: Boolean) -> Unit): IncomingHandshake.Pending {
        val socket = pending.socket
        val line = ByteArrayOutputStream()
        var state: PairingState? = null
        var pairId: Long? = null
        var weInitiated = false
        var localProcessed = false
        var cancelledLocally = false
        var success = false
        var refused = false
        var timeout = 0
        socket.keepAlive = true
        try {
            while (true) {
                val now = SystemClock.elapsedRealtime()
                val current = state
                isPairing = current != null
                // The read timeout is how fast a decision, or an own request, is noticed.
                val wanted = if (current == null) IDLE_TIMEOUT_MS else PAIRING_TIMEOUT_MS
                if (wanted != timeout) { timeout = wanted; socket.soTimeout = wanted }
                if (current == null) {
                    decision = null
                    if (probeRequested) { probeRequested = false; write(ProtocolPackets.heartbeat()) }
                    if (initiateRequested) {
                        initiateRequested = false
                        val timestamp = System.currentTimeMillis() / 1000
                        pairId = if (explicitConfirmation) java.security.SecureRandom().nextLong().ushr(1) else null
                        write(PairingPacket.request(timestamp, pairId = pairId))
                        state = newState(timestamp, now)
                        android.util.Log.i("GlidePairing", "Pairing requested for ${pending.peer.id}")
                        weInitiated = true
                        localProcessed = false
                        showCode(state.verificationCode)
                        continue
                    }
                } else {
                    current.expire(now)
                    val selected = decision
                    if (!localProcessed && selected != null && current.status == PairingState.Status.WAITING) {
                        localProcessed = true
                        if (selected) {
                            current.confirmLocally(now)
                            if (explicitConfirmation) write(PairingPacket.response(true, pairId = pairId))
                        } else { cancelledLocally = true; current.reject() }
                    }
                    when (current.status) {
                        PairingState.Status.CONFIRMED -> break
                        PairingState.Status.REJECTED, PairingState.Status.EXPIRED -> {
                            android.util.Log.i("GlidePairing", "Pairing ${current.status} for ${pending.peer.id}")
                            // Tell the peer only about our own refusal or a timeout: echoing its
                            // refusal back could cancel the new request it may already have sent.
                            if (cancelledLocally || current.status == PairingState.Status.EXPIRED) {
                                runCatching { write(PairingPacket.response(false, pairId = pairId)) }
                            }
                            state = null
                            pairId = null
                            weInitiated = false
                            initiateRequested = false
                            onAttemptEnded(cancelledLocally)
                            cancelledLocally = false
                            continue
                        }
                        PairingState.Status.WAITING -> Unit
                    }
                }

                val next = try { socket.inputStream.read() } catch (_: SocketTimeoutException) { continue }
                if (next < 0) throw EOFException("Peer disconnected")
                if (next != '\n'.code) {
                    if (line.size() >= IdentityPacket.MAX_BYTES) throw IOException("Packet too large")
                    line.write(next)
                    continue
                }
                val message = PairingPacket.parse(line.toString(Charsets.UTF_8.name()))
                line.reset()
                if (message == null) { // ignore non-pair traffic while untrusted
                    // Only a computer that still thinks we are paired sends any: tell it once.
                    if (state == null && !refused) { refused = true; write(PairingPacket.response(false)) }
                    continue
                }
                val active = state
                val at = SystemClock.elapsedRealtime()
                if (active == null) {
                    // v7 peers send no timestamp (their code ignores it); v8 peers must.
                    val timestamp = message.timestampSeconds ?: if (legacy) 0L else null
                    val nowSeconds = System.currentTimeMillis() / 1000
                    if (message.accepted && timestamp != null && !legacy &&
                        kotlin.math.abs(nowSeconds - timestamp) > MAX_CLOCK_SKEW_SECONDS) {
                        // Same guard as KDE Connect: a stale or future timestamp is refused.
                        runCatching { write(PairingPacket.response(false, pairId = message.pairId)) }
                        onAttemptEnded(false)
                    } else if (message.accepted && timestamp != null && (!explicitConfirmation || message.pairId != null)) {
                        pairId = message.pairId
                        state = newState(timestamp, at).also {
                            if (!explicitConfirmation) it.onPeerResponse(true, at)
                        }
                        android.util.Log.i("GlidePairing", "Pairing request received from ${pending.peer.id}")
                        weInitiated = false
                        localProcessed = false
                        decision = null
                        showCode(state.verificationCode)
                    }
                } else if (explicitConfirmation && message.pairId != pairId) {
                    android.util.Log.w("GlidePairing", "Ignored response for a different pairing attempt")
                } else if (!explicitConfirmation || message.timestampSeconds == null || !message.accepted) {
                    active.onPeerResponse(message.accepted, at)
                } else {
                    android.util.Log.w("GlidePairing", "Ignored conflicting pairing request from ${pending.peer.id}")
                }
            }
            val confirmed = state ?: throw IOException("Pairing state lost")
            if (!weInitiated && !explicitConfirmation) write(PairingPacket.response(true))
            trustedPeers.pin(pending.peer.id, identity, pending.certificate, confirmed)
            android.util.Log.i("GlidePairing", "Pairing confirmed for ${pending.peer.id}")
            success = true
            return pending
        } catch (error: Exception) {
            if (state?.status == PairingState.Status.CONFIRMED) {
                android.util.Log.e("GlidePairing", "Failed to save pairing for ${pending.peer.id}", error)
                runCatching { write(PairingPacket.response(false, pairId = pairId)) }
            }
            if (error is IOException) throw error
            throw IOException("Pairing failed", error)
        } finally {
            if (!success) runCatching { socket.close() }
        }
    }

    private val legacy = pending.peer.version < 8
    private val explicitConfirmation = (pending.peer.glideProtocol ?: 0) >= 2

    private fun newState(timestamp: Long, now: Long) = PairingState(
        timestamp, now, identity.certificate.publicKey.encoded, pending.certificate.publicKey.encoded, legacy
    )

    private fun write(packet: String) {
        pending.socket.outputStream.write(packet.toByteArray(Charsets.UTF_8))
        pending.socket.outputStream.flush()
    }

    private companion object {
        const val MAX_CLOCK_SKEW_SECONDS = 1_800L
        const val IDLE_TIMEOUT_MS = 1_000
        const val PAIRING_TIMEOUT_MS = 250
    }
}
