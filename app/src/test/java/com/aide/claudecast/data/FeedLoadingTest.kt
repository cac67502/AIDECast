package com.aide.claudecast.data

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.io.Reader
import java.net.UnknownHostException

class FeedLoadingTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val url = "https://example.com/feed.xml"
    private val noWaits = listOf(0L, 0L)

    private fun feedXml(items: Int) = buildString {
        append("<rss version=\"2.0\"><channel><title>The Show</title>")
        for (i in 1..items) {
            append("<item><title>Episode $i</title><guid>ep$i</guid>")
            append("<enclosure url=\"https://example.com/$i.mp3\" type=\"audio/mpeg\"/></item>")
        }
    }

    /** Hands out [text], then fails the way a dropped connection does. */
    private class DroppingReader(private val text: String) : Reader() {
        private var pos = 0
        override fun read(buf: CharArray, off: Int, len: Int): Int {
            if (pos >= text.length) throw IOException("connection dropped")
            val n = minOf(len, text.length - pos)
            text.toCharArray(pos, pos + n).copyInto(buf, off)
            pos += n
            return n
        }
        override fun close() {}
    }

    @Test
    fun stopsReadingOnceItHasEnoughEpisodes() {
        // The rest of the feed never arrives; it must not be needed.
        val feed = FeedParser().parseXml(DroppingReader(feedXml(400)), url, maxItems = 5)
        assertEquals("The Show", feed.podcast.title)
        assertEquals(listOf("ep1", "ep2", "ep3", "ep4", "ep5"), feed.episodes.map { it.id })
    }

    @Test
    fun aDroppedConnectionIsAnErrorNotAShortList() {
        val cutInsideATitle = feedXml(3) + "<item><title>Epis"
        assertThrows(IOException::class.java) {
            FeedParser().parseXml(DroppingReader(cutInsideATitle), url, maxItems = 150)
        }
    }

    @Test
    fun savesAndReloadsTheEpisodeList() {
        val store = FeedStore(File(folder.root, "feeds"))
        assertNull(store.load(url))

        val feed = FeedParser().parseXml(feedXml(3) + "</channel></rss>", url)
        store.save(feed)
        val back = store.load(url)!!
        assertEquals(feed.podcast, back.podcast)
        assertEquals(feed.episodes, back.episodes)

        // A newer list replaces the old one.
        store.save(FeedParser().parseXml(feedXml(4) + "</channel></rss>", url))
        assertEquals(4, store.load(url)!!.episodes.size)

        store.delete(url)
        assertNull(store.load(url))
    }

    @Test
    fun aDamagedSavedListIsIgnored() {
        val dir = File(folder.root, "feeds")
        val store = FeedStore(dir)
        store.save(FeedParser().parseXml(feedXml(1) + "</channel></rss>", url))
        dir.listFiles()!!.single().writeText("{ not json")
        assertNull(store.load(url))
    }

    @Test
    fun retriesNetworkTroubleButNotAMissingFeed() = runBlocking {
        var calls = 0
        val got = withRetries(noWaits) { if (++calls < 3) throw IOException("blip") else "ok" }
        assertEquals("ok", got)
        assertEquals(3, calls)

        calls = 0
        val gone = runCatching { withRetries<Unit>(noWaits) { calls++; throw FeedHttpException(404) } }
        assertTrue(gone.exceptionOrNull() is FeedHttpException)
        assertEquals(1, calls)

        calls = 0
        val offline = runCatching { withRetries<Unit>(noWaits) { calls++; throw UnknownHostException("x") } }
        assertTrue(offline.exceptionOrNull() is UnknownHostException)
        assertEquals(3, calls)
    }

    @Test
    fun errorsAreInPlainWords() {
        assertTrue("404" in feedErrorText(FeedHttpException(404)))
        assertTrue("internet" in feedErrorText(UnknownHostException("feeds.example.com")))
        assertTrue("example.com" !in feedErrorText(UnknownHostException("feeds.example.com")))
    }

    @Test
    fun usStationsComeFirstWithoutRepeats() {
        fun st(id: String, country: String) = Station(uuid = id, name = id, url = "u", country = country)
        val us = listOf(st("a", "US"), st("b", "US"))
        val all = listOf(st("x", "GB"), st("a", "US"), st("c", "US"), st("y", "DE"))
        assertEquals(listOf("a", "b", "c", "x", "y"), usFirst(us, all).map { it.uuid })
    }
}
