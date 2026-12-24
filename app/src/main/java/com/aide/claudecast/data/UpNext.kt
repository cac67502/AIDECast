package com.aide.claudecast.data

import kotlinx.serialization.Serializable

/** The last episode played of a show, and how long it is (0 when that isn't known). */
@Serializable
data class LastPlayed(val episode: Episode, val durationMs: Long = 0L)

/** What the Podcasts page offers to play for a show, and where it would start. */
data class UpNext(val episode: Episode, val positionMs: Long, val durationMs: Long) {
    val started: Boolean get() = positionMs > STARTED_MS
    val leftMs: Long get() = (durationMs - positionMs).coerceAtLeast(0L)
}

private const val STARTED_MS = 30_000L
/** Episodes stopped this close to the end count as heard: only the goodbyes are left. */
private const val DONE_MS = 60_000L

/**
 * The episode to offer for a show: the one last played, unless it was heard to the end.
 * Then the newest episode that hasn't been started, or simply the newest.
 * [episodes] is newest first.
 */
fun pickUpNext(last: LastPlayed?, episodes: List<Episode>, position: (String) -> Long): UpNext? {
    fun at(ep: Episode, durationMs: Long = 0L) =
        UpNext(ep, position(ep.id), if (durationMs > 0) durationMs else ep.durationSec * 1000)

    fun UpNext.heard() = durationMs > 0 && positionMs >= durationMs - DONE_MS

    if (last != null) {
        // The feed's own copy, when it still lists the episode: it may have been corrected since.
        val ep = episodes.firstOrNull { it.id == last.episode.id } ?: last.episode
        val next = at(ep, last.durationMs)
        if (!next.heard()) return next
    } else {
        // Nothing noted yet (the note is newer than the saved positions): newest one under way.
        episodes.map { at(it) }.firstOrNull { it.started && !it.heard() }?.let { return it }
    }
    val fresh = episodes.firstOrNull { position(it.id) == 0L } ?: episodes.firstOrNull() ?: return null
    return at(fresh).let { if (it.heard()) it.copy(positionMs = 0L) else it }
}
