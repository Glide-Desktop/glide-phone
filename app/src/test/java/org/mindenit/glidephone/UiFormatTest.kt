package org.mindenit.glidephone

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UiFormatTest {
    @Test
    fun progressUsesTheTotalsUnit() {
        assertEquals("3,1 з 4,8 МБ", UiFormat.progress(3_100_000, 4_800_000))
        assertEquals("0,5 з 2,0 КБ", UiFormat.progress(500, 2_000))
        assertEquals("12 з 900 Б", UiFormat.progress(12, 900))
        assertEquals("1,0 з 1,0 ГБ", UiFormat.progress(5_000_000_000, 1_000_000_000))
    }

    @Test
    fun breadcrumbsStartAtHome() {
        assertEquals(listOf("Домівка" to ""), UiFormat.breadcrumbs(""))
        assertEquals(
            listOf("Домівка" to "", "Документи" to "Документи", "Договори" to "Документи/Договори"),
            UiFormat.breadcrumbs("Документи/Договори")
        )
    }

    @Test
    fun subnetMatching() {
        val phone = byteArrayOf(192.toByte(), 168.toByte(), 1, 10)
        val laptop = byteArrayOf(192.toByte(), 168.toByte(), 1, 24)
        val other = byteArrayOf(192.toByte(), 168.toByte(), 2, 24)
        assertTrue(PeerNetwork.inSubnet(laptop, phone, 24))
        assertFalse(PeerNetwork.inSubnet(other, phone, 24))
        assertTrue(PeerNetwork.inSubnet(other, phone, 16))
        assertFalse(PeerNetwork.inSubnet(laptop, phone, 0))
        assertFalse(PeerNetwork.inSubnet(laptop, ByteArray(16), 24))
    }
}
