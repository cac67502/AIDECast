package com.aide.claudecast.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aide.claudecast.ServiceLocator
import com.aide.claudecast.data.Episode
import com.aide.claudecast.data.LiveItem
import com.aide.claudecast.data.Podcast
import com.aide.claudecast.data.feedErrorText
import com.aide.claudecast.ui.theme.LocalIsTv
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

data class DetailUiState(
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val podcast: Podcast? = null,
    val episodes: List<Episode> = emptyList(),
    val liveItems: List<LiveItem> = emptyList(),
    val subscribed: Boolean = false,
    val error: String? = null
)

class PodcastDetailViewModel : ViewModel() {
    private val repo = ServiceLocator.repo
    private val _state = MutableStateFlow(DetailUiState())
    val state: StateFlow<DetailUiState> = _state

    private var loadJob: Job? = null

    /** Shows the saved list at once (if there is one), then checks the feed for new episodes. */
    fun load(feedUrl: String) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            if (_state.value.podcast?.feedUrl != feedUrl) {
                val saved = repo.cachedFeed(feedUrl)
                _state.value = if (saved == null) DetailUiState(loading = true) else DetailUiState(
                    loading = false,
                    podcast = repo.header(saved),
                    episodes = saved.episodes,
                    subscribed = repo.isSubscribed(feedUrl)
                )
            }
            _state.value = _state.value.copy(refreshing = true, error = null)
            try {
                // Always re-read the feed on open: live status changes by the minute.
                val feed = repo.refreshFeed(feedUrl)
                _state.value = DetailUiState(
                    loading = false,
                    podcast = repo.header(feed),
                    episodes = feed.episodes,
                    liveItems = feed.liveItems,
                    subscribed = repo.isSubscribed(feedUrl)
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = _state.value.copy(loading = false, refreshing = false, error = feedErrorText(e))
            }
        }
    }

    fun toggleSubscribe() {
        val pod = _state.value.podcast ?: return
        viewModelScope.launch {
            if (_state.value.subscribed) repo.unsubscribe(pod.feedUrl)
            else repo.subscribe(pod)
            _state.value = _state.value.copy(subscribed = repo.isSubscribed(pod.feedUrl))
        }
    }

    // By episode rather than position: the list can gain new episodes while it is on screen.
    fun play(ep: Episode) {
        val episodes = _state.value.episodes
        val index = episodes.indexOfFirst { it.id == ep.id }
        if (index >= 0) ServiceLocator.player.playQueue(episodes, index)
    }

    /** Watch an episode as video (only offered when the feed has a video version). */
    fun watchVideo(ep: Episode) {
        if (ep.videoUrl == null) return
        ServiceLocator.player.playQueue(listOf(ep), 0, video = true)
    }

    fun playLive(item: LiveItem) {
        val pod = _state.value.podcast
        ServiceLocator.player.play(
            item.toEpisode(pod?.feedUrl.orEmpty(), pod?.title.orEmpty(), pod?.artworkUrl)
        )
    }
}

@Composable
fun PodcastDetailScreen(
    feedUrl: String,
    onBack: () -> Unit,
    onOpenPlayer: () -> Unit,
    vm: PodcastDetailViewModel = viewModel()
) {
    LaunchedEffect(feedUrl) { vm.load(feedUrl) }
    val state by vm.state.collectAsStateWithLifecycle()
    val colors = rememberShowColors(state.podcast?.artworkUrl)
    PageTint(colors.page)

    Column(Modifier.fillMaxSize()) {
        SubHeader("", onBack)

        // Always there, so the list doesn't jump when the check for new episodes ends.
        Box(Modifier.fillMaxWidth().height(2.dp)) {
            if (state.refreshing && !state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        }

        when {
            state.loading -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
            state.podcast == null -> EmptyState(
                title = "Couldn't open this show", subtitle = state.error.orEmpty(),
                actionLabel = "Try again", onAction = { vm.load(feedUrl) }
            )
            else -> LazyColumn(Modifier.fillMaxSize()) {
                item {
                    ShowBanner(state.podcast, colors.accent, state.subscribed) { vm.toggleSubscribe() }
                }
                if (state.error != null) item {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = pageMargin()),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Showing the saved list. " + state.error!!,
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton(onClick = { vm.load(feedUrl) }) { Text("Try again") }
                    }
                }
                val nowSec = System.currentTimeMillis() / 1000
                items(state.liveItems.filter { it.isLive(nowSec) || it.isUpcoming(nowSec) }, key = { it.id }) { li ->
                    LiveBanner(li, nowSec, onPlay = { vm.playLive(li); onOpenPlayer() })
                }
                items(state.episodes, key = { it.id }) { ep ->
                    EpisodeRow(
                        ep = ep,
                        onPlay = { vm.play(ep); onOpenPlayer() },
                        onWatch = { vm.watchVideo(ep); onOpenPlayer() }
                    )
                }
                item { Spacer(Modifier.height(24.dp)) }
            }
        }
    }
}

/** The show's artwork melting into the page, with its name and the Subscribe button on it. */
@Composable
private fun ShowBanner(show: Podcast?, accent: Color, subscribed: Boolean, onSubscribe: () -> Unit) {
    val wide = LocalConfiguration.current.screenWidthDp >= 600
    Box(Modifier.fillMaxWidth().height(if (wide) 230.dp else 330.dp)) {
        ArtBackdrop(
            show?.artworkUrl,
            if (wide) Modifier.align(Alignment.CenterEnd).width(460.dp).fillMaxHeight() else Modifier.fillMaxSize(),
            top = 0.15f, bottom = if (wide) 0.3f else 0.6f, fadeStart = wide
        )
        Column(
            Modifier.align(Alignment.BottomStart).fillMaxWidth(if (wide) 0.6f else 1f)
                .padding(start = pageMargin(), end = pageMargin(), bottom = 14.dp)
        ) {
            Text(
                show?.author.orEmpty(), style = MaterialTheme.typography.bodyMedium, color = accent,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Text(
                show?.title.orEmpty(),
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 2, overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(12.dp))
            if (subscribed) QuietButton("Subscribed", Icons.Rounded.Check, onSubscribe)
            else AmberButton("Subscribe", null, onSubscribe)
        }
    }
}

/** A live show: red LIVE badge + Listen live when on the air, or its start time when scheduled. */
@Composable
private fun LiveBanner(item: LiveItem, nowSec: Long, onPlay: () -> Unit) {
    val onAir = item.isLive(nowSec)
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = pageMargin(), vertical = 6.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.1f))
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                val label = if (onAir) "● LIVE NOW" else "Live show, starts " +
                    java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT)
                        .format(java.util.Date(item.startSec * 1000))
                Text(
                    label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (onAir) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    item.title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2, overflow = TextOverflow.Ellipsis
                )
            }
            if (onAir) {
                Spacer(Modifier.width(12.dp))
                Button(onClick = onPlay) { Text("Listen live") }
            }
        }
    }
}

@Composable
private fun EpisodeRow(ep: Episode, onPlay: () -> Unit, onWatch: () -> Unit) {
    // On a TV the row itself isn't selectable; the remote moves between its buttons
    // (camera, play) instead, so each choice can be reached with left and right.
    val isTv = LocalIsTv.current
    Row(
        modifier = Modifier.fillMaxWidth()
            .then(if (isTv) Modifier else Modifier.clickable(onClick = onPlay))
            .padding(start = pageMargin(), end = pageMargin() - 10.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.Top
    ) {
        Column(Modifier.weight(1f)) {
            val meta = buildString {
                append(Format.date(ep.datePublished))
                if (ep.durationSec > 0) append("  •  ${Format.duration(ep.durationSec)}")
            }
            Text(
                meta, style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                ep.title, style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 2, overflow = TextOverflow.Ellipsis
            )
            Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (ep.chaptersUrl != null) Pc20Tag("Chapters")
                if (ep.transcripts.isNotEmpty()) Pc20Tag("Transcript")
                if (ep.value != null) Pc20Tag("V4V")
                if (ep.videoUrl != null) Pc20Tag("Video")
            }
        }
        val amber = MaterialTheme.colorScheme.primary
        if (ep.videoUrl != null) IconTap(Icons.Rounded.Videocam, "Watch video", onWatch, iconSize = 32.dp, tint = amber)
        IconTap(Icons.Rounded.PlayCircle, "Play", onPlay, iconSize = 38.dp, tint = amber)
    }
}

@Composable
private fun Pc20Tag(label: String) {
    Text(
        label,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 2.dp)
    )
}
