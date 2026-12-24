package com.aide.claudecast.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.security.MessageDigest

/**
 * Keeps the last good episode list of each subscribed show on the device, so the show
 * opens at once and still opens when its feed can't be reached.
 * Live shows are left out: a saved "on the air" would be wrong by the time it is read.
 */
class FeedStore(private val dir: File) {
    @Serializable
    private data class SavedFeed(val podcast: Podcast, val episodes: List<Episode>)

    private val json = Json { ignoreUnknownKeys = true }

    fun save(feed: ParsedFeed) {
        runCatching {
            dir.mkdirs()
            // Write beside the old copy, then swap, so a crash never leaves half a list.
            val target = file(feed.podcast.feedUrl)
            val temp = File(dir, target.name + ".tmp")
            temp.writeText(json.encodeToString(SavedFeed(feed.podcast, feed.episodes)))
            if (!temp.renameTo(target)) temp.delete()
        }
    }

    fun load(feedUrl: String): ParsedFeed? = runCatching {
        val f = file(feedUrl)
        if (!f.exists()) return null
        val saved = json.decodeFromString<SavedFeed>(f.readText())
        ParsedFeed(saved.podcast, saved.episodes)
    }.getOrNull()

    fun delete(feedUrl: String) {
        runCatching { file(feedUrl).delete() }
    }

    private fun file(feedUrl: String): File {
        val hash = MessageDigest.getInstance("SHA-256").digest(feedUrl.toByteArray())
        return File(dir, hash.joinToString("") { "%02x".format(it) } + ".json")
    }
}
