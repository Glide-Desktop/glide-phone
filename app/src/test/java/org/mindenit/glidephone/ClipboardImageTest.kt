package org.mindenit.glidephone

import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ClipboardImageTest {
    @Test
    fun onlyTheFourImageTypesAreAllowed() {
        assertEquals("png", ClipboardImage.extension("image/png"))
        assertEquals("jpg", ClipboardImage.extension("image/jpeg"))
        assertEquals("webp", ClipboardImage.extension("IMAGE/WEBP"))
        assertEquals("gif", ClipboardImage.extension("image/gif"))
        assertNull(ClipboardImage.extension("image/svg+xml"))
        assertNull(ClipboardImage.extension("text/plain"))
        assertNull(ClipboardImage.extension(null))
    }

    @Test
    fun readCappedStopsPastTheLimit() {
        val data = ByteArray(100_000) { it.toByte() }
        assertArrayEquals(data, ClipboardImage.readCapped(data.inputStream(), max = data.size))
        assertNull(ClipboardImage.readCapped(data.inputStream(), max = data.size - 1))
    }

    @Test
    fun hashIsStableAndContentBased() {
        assertEquals(ClipboardImage.hash(byteArrayOf(1, 2)), ClipboardImage.hash(byteArrayOf(1, 2)))
        assertTrue(ClipboardImage.hash(byteArrayOf(1, 2)) != ClipboardImage.hash(byteArrayOf(2, 1)))
    }

    @Test
    fun packetCarriesMimeAndTimestamp() {
        val json = ProtocolPackets.clipboardImage("image/png", 1234L)
        assertTrue(json.endsWith("\n"))
        val packet = JSONObject(json)
        assertEquals("glide.clipboard.image", packet.getString("type"))
        assertEquals("image/png", packet.getJSONObject("body").getString("mime"))
        assertEquals(1234L, packet.getJSONObject("body").getLong("timestamp"))
    }
}
