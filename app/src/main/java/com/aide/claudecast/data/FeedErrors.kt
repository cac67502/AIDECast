package com.aide.claudecast.data

import kotlinx.coroutines.delay
import org.xmlpull.v1.XmlPullParserException
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

/** The feed's server answered, but with an error code. */
class FeedHttpException(val code: Int) : Exception("HTTP $code")

/** Something came back, but it isn't a podcast feed (a sign-in page, for example). */
class NotAFeedException : Exception("Not a podcast feed")

/** Problems that often pass by themselves: dropped connections, slow or overloaded servers. */
internal fun isTransient(e: Exception): Boolean = when (e) {
    is FeedHttpException -> e.code >= 500 || e.code == 408 || e.code == 429
    is IOException -> true
    else -> false
}

/** Runs [block], trying again after each wait when the problem looks temporary. */
internal suspend fun <T> withRetries(
    waitsMs: List<Long> = listOf(1_000, 3_000),
    block: suspend () -> T
): T {
    for (wait in waitsMs) {
        try {
            return block()
        } catch (e: Exception) {
            if (!isTransient(e)) throw e
        }
        delay(wait)
    }
    return block()
}

/** What went wrong with a feed, in words that say what to do about it. */
fun feedErrorText(e: Throwable): String = when (e) {
    is UnknownHostException -> "Can't reach the show's server. Check the internet connection."
    is SocketTimeoutException -> "The show's server took too long to answer."
    is SSLException -> "Couldn't make a secure connection to the show's server."
    is FeedHttpException -> when (e.code) {
        404, 410 -> "This show's feed has moved or been taken down (error ${e.code})."
        else -> "The show's server had a problem (error ${e.code})."
    }
    is NotAFeedException, is XmlPullParserException ->
        "The show's server sent something that isn't an episode list."
    is IOException -> "Lost the connection to the show's server."
    else -> "Something went wrong opening this show."
}
