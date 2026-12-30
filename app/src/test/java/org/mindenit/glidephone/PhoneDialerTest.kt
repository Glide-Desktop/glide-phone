package org.mindenit.glidephone

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneDialerTest {
    @Test
    fun onlyWhatReadsAsANumberIsTaken() {
        listOf("+380 00 123 45 67", "(044) 000-00-00", "044.000.00.00,,12", "*100#", "112", "0".repeat(64))
            .forEach { assertTrue(it, PhoneDialer.isNumber(it)) }
        listOf("", " ", "+", "*#", "tel:112", "112;ext=1", "112\n", "112\u00a0", "١١٢", "+380x", "Марта", "0".repeat(65))
            .forEach { assertFalse(it, PhoneDialer.isNumber(it)) }
    }

    @Test
    fun serviceCodesAreNeverCalled() {
        listOf("*100#", "*#06#", "#31#+380001234567", "112#", "+380001234567,,12#").forEach { assertTrue(it, PhoneDialer.isCode(it)) }
        assertFalse(PhoneDialer.isCode("+380 (00) 123-45.67,,12"))
    }

    @Test
    fun oneRequestInThreeSeconds() {
        assertFalse(PhoneDialer.isTooSoon(null, 0))
        assertTrue(PhoneDialer.isTooSoon(1_000, 3_999))
        assertFalse(PhoneDialer.isTooSoon(1_000, 4_000))
    }

    @Test
    fun theComputerHearsWhetherThePhoneCallsAndTexts() {
        val calls = ProtocolPackets.TYPE_GLIDE_DIAL
        val sms = ProtocolPackets.TYPE_SMS_REQUEST
        assertEquals(setOf(calls), DevicePlugin.TELEPHONY.incoming - ProtocolPackets.TYPE_TELEPHONY_REQUEST_MUTE)
        assertEquals(IdentityPacket.INCOMING, IdentityPacket.incoming(calls = true, sms = true))
        fun announced(incoming: List<String>): Set<String> {
            val wire = IdentityPacket.encode("a".repeat(36), "Телефон", incoming = incoming)
            assertEquals("kdeconnect.identity", JSONObject(wire).getString("type"))
            return IdentityPacket.decode(wire)!!.incomingCapabilities
        }
        val all = IdentityPacket.INCOMING.toSet()
        assertTrue(calls in all && sms in all)
        assertEquals(all - calls, announced(IdentityPacket.incoming(calls = false, sms = true)))
        assertEquals(all - sms, announced(IdentityPacket.incoming(calls = true, sms = false)))
    }
}
