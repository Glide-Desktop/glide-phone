package org.mindenit.glidephone

import org.json.JSONObject

internal object PairingPacket {
    private const val TYPE = "kdeconnect.pair"

    fun request(timestampSeconds: Long, packetId: Long = System.currentTimeMillis(), pairId: Long? = null): String {
        require(timestampSeconds >= 0)
        return encode(JSONObject().put("pair", true).put("timestamp", timestampSeconds).apply {
            pairId?.let { put("glidePairId", it) }
        }, packetId)
    }

    fun response(accepted: Boolean, packetId: Long = System.currentTimeMillis(), pairId: Long? = null): String =
        encode(JSONObject().put("pair", accepted).apply { pairId?.let { put("glidePairId", it) } }, packetId)

    fun parse(line: String): Message? {
        if (line.toByteArray(Charsets.UTF_8).size > IdentityPacket.MAX_BYTES || !JsonGuard.shallow(line)) return null
        return try {
            val packet = JSONObject(line)
            if (packet.optString("type") != TYPE) return null
            val body = packet.optJSONObject("body") ?: return null
            val accepted = body.opt("pair") as? Boolean ?: return null
            val timestamp = when (val value = body.opt("timestamp")) {
                null -> null
                is Int -> value.toLong()
                is Long -> value
                else -> return null
            }
            if (timestamp != null && timestamp < 0) return null
            val pairId = when (val value = body.opt("glidePairId")) {
                null -> null
                is Int -> value.toLong()
                is Long -> value
                else -> return null
            }
            if (pairId != null && pairId < 0) return null
            Message(accepted, timestamp, pairId)
        } catch (_: Exception) {
            null
        }
    }

    data class Message(val accepted: Boolean, val timestampSeconds: Long?, val pairId: Long? = null)

    private fun encode(body: JSONObject, id: Long): String =
        JSONObject().put("id", id).put("type", TYPE).put("body", body).toString() + "\n"
}
