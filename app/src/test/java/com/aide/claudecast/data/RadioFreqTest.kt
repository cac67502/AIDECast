package com.aide.claudecast.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RadioFreqTest {
    @Test
    fun readsFmFromTheName() {
        assertEquals("103.7", radioFreq("KEYN 103.7 Classic Hits")?.text)
        assertEquals("95.5", radioFreq("Q95.5")?.text)
        assertEquals("98.5", radioFreq("98.5 KBGO")?.text)
        assertEquals("98.5", radioFreq("Radio 98,5 FM")?.text)
        assertEquals("97.0", radioFreq("The Rock 97 FM")?.text)
        assertEquals("101.0", radioFreq("FM 101")?.text)
    }

    @Test
    fun readsAmFromTheName() {
        assertEquals(RadioFreq(false, 1070f), radioFreq("KFTI 1070 AM"))
        assertEquals(RadioFreq(false, 640f), radioFreq("KFI AM 640"))
        assertEquals("1330", radioFreq("KNSS 1330 kHz")?.text)
    }

    @Test
    fun leavesOtherNumbersAlone() {
        assertNull(radioFreq("Classic Rock 128.5 kbps"))
        assertNull(radioFreq("Hits 96.0 kbps"))
        assertNull(radioFreq("181.fm The Eagle"))
        assertNull(radioFreq("80s 80s Radio"))
        assertNull(radioFreq("Radio Paradise 320k"))
        assertNull(radioFreq("Dance 108.9"))
    }
}
