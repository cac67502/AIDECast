package com.aide.claudecast.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aide.claudecast.ServiceLocator
import com.aide.claudecast.data.LastPlayed
import com.aide.claudecast.data.Podcast
import com.aide.claudecast.data.UpNext
import com.aide.claudecast.playback.MediaKind
import com.aide.claudecast.playback.PlayerUiState
import com.aide.claudecast.ui.theme.LocalIsTv
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class LibraryViewModel : ViewModel() {
    private val repo = ServiceLocator.repo
    private val player = ServiceLocator.player
    val subscriptions: StateFlow<List<Podcast>> = repo.subscriptions
    val recent: StateFlow<List<LastPlayed>> = repo.recent
    val playing: StateFlow<PlayerUiState> = player.state

    private val _suggestions = MutableStateFlow<List<Podcast>>(emptyList())
    val suggestions: StateFlow<List<Podcast>> = _suggestions

    /** What to offer to play, by feed. */
    private val _upNext = MutableStateFlow<Map<String, UpNext>>(emptyMap())
    val upNext: StateFlow<Map<String, UpNext>> = _upNext

    private var lookJob: Job? = null
    private val checkedAt = mutableMapOf<String, Long>()

    fun loadSuggestions() {
        if (_suggestions.value.isNotEmpty()) return
        viewModelScope.launch {
            runCatching { repo.popular() }.onSuccess { _suggestions.value = it }
        }
    }

    /**
     * Finds the episode to offer for a show: from the device at once, then, if the page stays on
     * the show, from its feed, which may have a newer one.
     */
    fun look(feedUrl: String) {
        lookJob?.cancel()
        lookJob = viewModelScope.launch {
            offer(feedUrl)
            val checked = checkedAt[feedUrl]
            if (checked != null && System.currentTimeMillis() - checked < CHECK_EVERY_MS) return@launch
            delay(1_000)
            try {
                repo.refreshFeed(feedUrl)
                checkedAt[feedUrl] = System.currentTimeMillis()
                offer(feedUrl)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // The saved list will do; the show's own page says what is wrong.
            }
        }
    }

    private suspend fun offer(feedUrl: String) {
        repo.upNext(feedUrl)?.let { _upNext.value += feedUrl to it }
    }

    /** Plays (or carries on with) an offered episode, followed by the ones after it in the list. */
    fun play(up: UpNext, then: () -> Unit) {
        viewModelScope.launch {
            val now = player.state.value
            if (now.isOn(up)) {
                if (!now.isPlaying) player.togglePlayPause()
            } else {
                val list = repo.cachedFeed(up.episode.feedUrl)?.episodes.orEmpty()
                val i = list.indexOfFirst { it.id == up.episode.id }
                if (i >= 0) player.playQueue(list, i) else player.play(up.episode)
            }
            then()
        }
    }

    private companion object {
        const val CHECK_EVERY_MS = 30 * 60_000L
    }
}

/** The player has this episode loaded. */
private fun PlayerUiState.isOn(up: UpNext) =
    kind == MediaKind.Podcast && hasMedia && episodeId == up.episode.id

@Composable
fun LibraryScreen(
    onOpenPodcast: (String) -> Unit,
    onOpenPlayer: () -> Unit,
    vm: LibraryViewModel = viewModel(),
    searchVm: SearchViewModel = viewModel()
) {
    val subs by vm.subscriptions.collectAsStateWithLifecycle()
    val suggestions by vm.suggestions.collectAsStateWithLifecycle()
    val searchState by searchVm.state.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var showResults by rememberSaveable { mutableStateOf(false) }
    val isTv = LocalIsTv.current

    LaunchedEffect(subs.isEmpty()) { if (subs.isEmpty()) vm.loadSuggestions() }
    // Search as you type, after a short pause.
    LaunchedEffect(query) {
        if (query.trim().length >= 3) {
            delay(600)
            showResults = true
            searchVm.search(query.trim())
        }
    }

    val typing = rememberTvTyping()
    TvJumpToResults(typing) {
        val result = searchVm.state.first { !it.loading }
        query.isNotBlank() && result.results.isNotEmpty()
    }
    val searchBox: @Composable (Modifier) -> Unit = { modifier ->
        SearchBox(
            value = query,
            onValueChange = {
                query = it
                if (it.isBlank()) showResults = false
            },
            placeholder = "Search podcasts",
            typing = typing,
            modifier = modifier
        ) {
            if (query.isNotBlank()) { showResults = true; searchVm.search(query.trim()) }
            typing.finish()
        }
    }
    val searching = showResults && query.isNotBlank()

    // On a TV the shows stand on a dial, which starts on the one that was played last.
    val recent by vm.recent.collectAsStateWithLifecycle()
    var tuned by rememberSaveable { mutableStateOf<String?>(null) }
    val onDial = isTv && subs.isNotEmpty() && !searching
    val index = if (!onDial) 0
    else subs.indexOfFirst { it.feedUrl == (tuned ?: lastPlayedShow(subs, recent).feedUrl) }.coerceAtLeast(0)
    val show = if (onDial) restingShow(subs, index) else null
    val colors = rememberShowColors(show?.artworkUrl)
    if (isTv || searching || subs.isEmpty()) PageTint(colors.page)

    // The header must stay in one place in here whatever is below it: if the search box were
    // set up anew when results come in, the keyboard would close in the middle of a word.
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Less room when something is playing: its bar sits above the nav bar.
        val tight = maxHeight < 450.dp
        if (show != null) ArtBackdrop(
            show.artworkUrl,
            Modifier.align(Alignment.TopEnd).offset(y = (-20).dp).size(460.dp),
            top = 0.3f, bottom = 0.35f, fadeStart = true
        )
        Column(Modifier.fillMaxSize()) {
            PodcastsHeader(isTv, searchBox)
            when {
                searching -> SearchResults(searchState, onOpenPodcast, typing)
                show != null -> {
                    TvOffer(show, vm, tight, onOpenPlayer, Modifier.weight(1f))
                    ShowDial(
                        shows = subs,
                        tuned = index,
                        glow = colors.accent,
                        tile = if (tight) 124.dp else 164.dp,
                        typing = typing,
                        onTune = { tuned = subs[it].feedUrl },
                        onOpen = { onOpenPodcast(subs[it].feedUrl) }
                    )
                    Spacer(Modifier.height(if (tight) 0.dp else 12.dp))
                }
                subs.isNotEmpty() -> PhoneShows(subs, vm, onOpenPodcast, onOpenPlayer)
                suggestions.isEmpty() -> EmptyState(
                    title = "Your library is empty",
                    subtitle = "Search above to find and subscribe to any podcast. No account needed."
                )
                else -> {
                    ListHeading("Popular now")
                    ShowGrid(suggestions, onOpenPodcast, top = null)
                }
            }
        }
    }
}

/** Title and search box: side by side on a TV, one above the other on a phone. */
@Composable
private fun PodcastsHeader(isTv: Boolean, searchBox: @Composable (Modifier) -> Unit) {
    PageHeader("Podcasts") {
        if (isTv) searchBox(Modifier.padding(start = 24.dp).width(280.dp))
    }
    if (!isTv) searchBox(Modifier.fillMaxWidth().padding(horizontal = pageMargin(), vertical = 6.dp))
}

/* ======================= TV: the shows on the dial ======================= */

/** Follows the dial once the remote rests on a show, so running along the shows stays smooth. */
@Composable
private fun restingShow(subs: List<Podcast>, index: Int): Podcast {
    val target = subs[index]
    val show by produceState(target, target) {
        if (value.feedUrl != target.feedUrl) delay(220)
        value = target
    }
    return show
}

/** The episode to play from the show the dial is tuned to. */
@Composable
private fun TvOffer(
    show: Podcast,
    vm: LibraryViewModel,
    tight: Boolean,
    onOpenPlayer: () -> Unit,
    modifier: Modifier
) {
    val upNext by vm.upNext.collectAsStateWithLifecycle()
    val playing by vm.playing.collectAsStateWithLifecycle()
    LaunchedEffect(show.feedUrl) { vm.look(show.feedUrl) }

    Column(modifier.padding(start = pageMargin(), top = if (tight) 0.dp else 6.dp).width(520.dp)) {
        val up = upNext[show.feedUrl]
        Text(
            up?.episode?.title ?: show.title,
            style = if (tight) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 2, overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(if (tight) 8.dp else 14.dp))
        if (up != null) Row(verticalAlignment = Alignment.CenterVertically) {
            PlayOffer(up, playing) { vm.play(up, onOpenPlayer) }
            Spacer(Modifier.width(16.dp))
            Text(
                offerNote(up, playing),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        } else Text(
            show.author,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1, overflow = TextOverflow.Ellipsis
        )
    }
}

/** The subscribed show that was played last, or else the first one. */
private fun lastPlayedShow(subs: List<Podcast>, recent: List<LastPlayed>): Podcast =
    recent.firstNotNullOfOrNull { r -> subs.firstOrNull { it.feedUrl == r.episode.feedUrl } } ?: subs.first()

@Composable
private fun PlayOffer(up: UpNext, playing: PlayerUiState, onClick: () -> Unit) {
    val on = playing.isOn(up)
    AmberButton(
        label = when {
            on && playing.isPlaying -> "Now playing"
            on || up.started -> "Resume"
            else -> "Play"
        },
        icon = if (on && playing.isPlaying) Icons.Rounded.GraphicEq else Icons.Rounded.PlayArrow,
        onClick = onClick
    )
}

/** Where the offered episode is right now, which is newer than what was saved while it plays. */
private fun place(up: UpNext, playing: PlayerUiState): UpNext =
    if (playing.isOn(up) && playing.durationMs > 0)
        up.copy(positionMs = playing.positionMs, durationMs = playing.durationMs)
    else up

/** "Episode 294, 39 min left", or the date and length of one that hasn't been started. */
private fun offerNote(up: UpNext, playing: PlayerUiState): String {
    val at = place(up, playing)
    val number = up.episode.episodeNumber?.let { "Episode $it" }
    val length = when {
        !at.started -> Format.duration(at.durationMs / 1000)
        at.durationMs > 0 -> Format.duration((at.leftMs / 1000).coerceAtLeast(1)) + " left"
        else -> Format.clock(at.positionMs) + " in"
    }
    return listOfNotNull(number, if (at.started) null else Format.date(up.episode.datePublished), length)
        .filter { it.isNotBlank() }.joinToString(", ")
}

/* ======================= Phone: the last show on top ======================= */

@Composable
private fun PhoneShows(
    subs: List<Podcast>,
    vm: LibraryViewModel,
    onOpenPodcast: (String) -> Unit,
    onOpenPlayer: () -> Unit
) {
    val recent by vm.recent.collectAsStateWithLifecycle()
    val upNext by vm.upNext.collectAsStateWithLifecycle()
    val playing by vm.playing.collectAsStateWithLifecycle()
    val show = lastPlayedShow(subs, recent)
    val latest = recent.firstOrNull { it.episode.feedUrl == show.feedUrl }?.episode?.id
    LaunchedEffect(show.feedUrl, latest) { vm.look(show.feedUrl) }
    val colors = rememberShowColors(show.artworkUrl)
    PageTint(colors.page)

    val margin = pageMargin()
    ShowGrid(subs, onOpenPodcast) {
        upNext[show.feedUrl]?.let { up ->
            val at = place(up, playing)
            Column(Modifier.fullWidth(margin)) {
                Box(Modifier.fillMaxWidth().height(300.dp).clickable { onOpenPodcast(show.feedUrl) }) {
                    ArtBackdrop(show.artworkUrl, Modifier.fillMaxSize(), top = 0.12f, bottom = 0.55f)
                    Row(
                        Modifier.align(Alignment.BottomStart).fillMaxWidth()
                            .padding(start = margin, end = margin, bottom = 18.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                show.title, style = MaterialTheme.typography.bodyMedium, color = colors.accent,
                                maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                up.episode.title, style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 2, overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(14.dp))
                        PlayOffer(up, playing) { vm.play(up, onOpenPlayer) }
                    }
                }
                if (at.durationMs > 0) ProgressDial(at.positionMs, at.durationMs)
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

/** Lets one item of a padded list reach the sides of the screen again. */
private fun Modifier.fullWidth(margin: Dp) = layout { measurable, constraints ->
    val side = margin.roundToPx()
    val width = constraints.maxWidth + side * 2
    val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
    layout(constraints.maxWidth, placeable.height) { placeable.place(-side, 0) }
}

/** Shows as big tiles, two across on a phone, under [top]. */
@Composable
private fun ShowGrid(shows: List<Podcast>, onOpen: (String) -> Unit, top: (@Composable () -> Unit)?) {
    val margin = pageMargin()
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = if (LocalIsTv.current) 130.dp else 150.dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = margin, end = margin, bottom = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (top != null) item(key = "top", span = { GridItemSpan(maxLineSpan) }) { top() }
        items(shows, key = { it.feedUrl }) { p ->
            Column(Modifier.clip(RoundedCornerShape(8.dp)).clickable { onOpen(p.feedUrl) }) {
                Artwork(p.artworkUrl, modifier = Modifier.fillMaxWidth().aspectRatio(1f), corner = 8)
                Text(
                    p.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(vertical = 5.dp)
                )
            }
        }
    }
}
