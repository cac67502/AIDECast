package com.aide.claudecast.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext

class PodcastRepository(
    private val itunes: ItunesApi,
    private val feeds: FeedParser,
    private val store: LocalStore,
    private val pc20: Pc20Fetcher,
    private val saved: FeedStore
) {
    val subscriptions: StateFlow<List<Podcast>> get() = store.subscriptions
    /** The last episode played of each show, latest first. */
    val recent: StateFlow<List<LastPlayed>> get() = store.recent

    private val podcastCache = mutableMapOf<String, Podcast>()
    private val feedCache = mutableMapOf<String, ParsedFeed>()

    suspend fun loadLocal() = store.load()

    suspend fun search(term: String): List<Podcast> =
        itunes.search(term).also { list -> list.forEach { podcastCache[it.feedUrl] = it } }

    suspend fun popular(): List<Podcast> =
        itunes.popular().also { list -> list.forEach { podcastCache[it.feedUrl] = it } }

    /** The last episode list we got for this show, from memory or the device. No network. */
    suspend fun cachedFeed(feedUrl: String): ParsedFeed? =
        feedCache[feedUrl] ?: withContext(Dispatchers.IO) { saved.load(feedUrl) }
            ?.also { feedCache[feedUrl] = it }

    /** Fetches the feed again, retrying short network problems. Saves it for subscribed shows. */
    suspend fun refreshFeed(feedUrl: String): ParsedFeed {
        val feed = withRetries { feeds.parse(feedUrl) }
        feedCache[feedUrl] = feed
        if (isSubscribed(feedUrl)) withContext(Dispatchers.IO) { saved.save(feed) }
        return feed
    }

    /** Prefer the richer iTunes record for header art/title; fall back to the feed channel. */
    fun header(feed: ParsedFeed): Podcast {
        val fromFeed = feed.podcast
        val fromItunes = podcastCache[fromFeed.feedUrl] ?: return fromFeed
        return fromItunes.copy(
            description = fromItunes.description.ifBlank { fromFeed.description },
            fundingUrl = fromItunes.fundingUrl ?: fromFeed.fundingUrl,
            fundingMessage = fromItunes.fundingMessage ?: fromFeed.fundingMessage,
            artworkUrl = fromItunes.artworkUrl ?: fromFeed.artworkUrl
        )
    }

    fun isSubscribed(feedUrl: String): Boolean = store.isSubscribed(feedUrl)

    suspend fun subscribe(p: Podcast) {
        store.subscribe(p)
        feedCache[p.feedUrl]?.let { withContext(Dispatchers.IO) { saved.save(it) } }
    }

    suspend fun unsubscribe(feedUrl: String) {
        store.unsubscribe(feedUrl)
        withContext(Dispatchers.IO) { saved.delete(feedUrl) }
    }

    /** The episode to offer for a show and where it was left. No network; null if nothing is known yet. */
    suspend fun upNext(feedUrl: String): UpNext? = pickUpNext(
        store.recent.value.firstOrNull { it.episode.feedUrl == feedUrl },
        cachedFeed(feedUrl)?.episodes.orEmpty(),
        store::getPosition
    )

    fun getPosition(episodeId: String): Long = store.getPosition(episodeId)
    suspend fun savePosition(episodeId: String, ms: Long) = store.savePosition(episodeId, ms)

    suspend fun chapters(url: String): List<Chapter> = pc20.chapters(url)
    suspend fun transcript(ref: TranscriptRef): List<TranscriptCue> = pc20.transcript(ref)
}
