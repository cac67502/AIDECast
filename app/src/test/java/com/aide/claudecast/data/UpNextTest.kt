package com.aide.claudecast.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpNextTest {
    private val hour = 3_600_000L
    private fun ep(id: String) = Episode(id = id, feedUrl = "f", title = id, durationSec = 3600)
    private val list = listOf(ep("new"), ep("mid"), ep("old"))
    private fun at(vararg p: Pair<String, Long>): (String) -> Long = { id -> mapOf(*p)[id] ?: 0L }

    @Test
    fun offersTheEpisodeLastPlayed() {
        val up = pickUpNext(LastPlayed(ep("old"), 2 * hour), list, at("old" to hour, "mid" to 40_000L))!!
        assertEquals("old", up.episode.id)
        assertEquals(hour, up.leftMs)
        assertTrue(up.started)
    }

    @Test
    fun movesOnWhenTheLastOneWasHeardToTheEnd() {
        val up = pickUpNext(LastPlayed(ep("new"), hour), list, at("new" to hour - 5_000))!!
        assertEquals("mid", up.episode.id)
        assertFalse(up.started)
    }

    @Test
    fun keepsAnEpisodeTheFeedNoLongerLists() {
        assertEquals("gone", pickUpNext(LastPlayed(ep("gone")), list, at("gone" to 90_000L))!!.episode.id)
    }

    @Test
    fun usesSavedPositionsWhenNothingWasNoted() {
        assertEquals("mid", pickUpNext(null, list, at("mid" to 90_000L, "old" to 90_000L))!!.episode.id)
        assertEquals("new", pickUpNext(null, list, at())!!.episode.id)
    }

    @Test
    fun startsOverWhenEverythingWasHeard() {
        val up = pickUpNext(null, listOf(ep("new")), at("new" to hour))!!
        assertEquals(0L, up.positionMs)
        assertNull(pickUpNext(null, emptyList(), at()))
    }
}
