package com.aide.claudecast.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LookTest {
    private fun picture(vararg parts: Pair<Long, Int>) =
        parts.flatMap { (argb, n) -> List(n) { argb.toInt() } }.toIntArray()

    @Test
    fun findsTheMainColour() {
        val pink = mainTone(picture(0xFF101010 to 500, 0xFFE0359A to 300, 0xFF30C040 to 100))!!
        assertTrue("hue was ${pink.hue}", pink.hue in 315f..335f)
        val red = mainTone(picture(0xFFFFFFFF to 200, 0xFFC02010 to 200))!!
        assertTrue("hue was ${red.hue}", red.hue in 0f..15f)
    }

    @Test
    fun blackAndWhiteHasNoColour() {
        assertNull(mainTone(picture(0xFF000000 to 300, 0xFFFFFFFF to 300, 0xFF808080 to 50)))
        assertNull(mainTone(picture(0x00FF0000L to 100)))
        assertNull(mainTone(IntArray(0)))
    }

    @Test
    fun spotsOnTheSeekBar() {
        // A bar 1000 wide that starts and stops 100 from the sides.
        val end = 3_600_000L
        assertEquals(listOf(0L, end / 2, end), listOf(100f, 500f, 900f).map { seekSpot(it, 1000f, 100f, end) })
        assertEquals(listOf(0L, end), listOf(-5f, 990f).map { seekSpot(it, 1000f, 100f, end) })
        assertEquals(listOf(10_000L, 30_000L, 60_000L), listOf(0, 6, 20).map(::seekNudgeMs))
    }

    @Test
    fun shortensShowNames() {
        assertEquals("Tin Foil Hat", Format.showName("Tin Foil Hat With Sam Tripoli"))
        assertEquals("Joe Rogan Experience", Format.showName("The Joe Rogan Experience"))
        assertEquals("Hardcore History", Format.showName("Hardcore History: Addendum"))
        assertEquals("The", Format.showName("The"))
    }
}
