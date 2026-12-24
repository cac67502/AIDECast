package com.aide.claudecast.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Forward30
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aide.claudecast.ServiceLocator
import com.aide.claudecast.data.Chapter
import com.aide.claudecast.data.Episode
import com.aide.claudecast.data.TranscriptCue
import com.aide.claudecast.playback.PlayerUiState
import com.aide.claudecast.ui.theme.LocalIsTv
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class PlayerViewModel : ViewModel() {
    private val repo = ServiceLocator.repo
    val player = ServiceLocator.player

    private val _chapters = MutableStateFlow<List<Chapter>>(emptyList())
    val chapters: StateFlow<List<Chapter>> = _chapters

    private val _transcript = MutableStateFlow<List<TranscriptCue>>(emptyList())
    val transcript: StateFlow<List<TranscriptCue>> = _transcript

    private val _loadingTranscript = MutableStateFlow(false)
    val loadingTranscript: StateFlow<Boolean> = _loadingTranscript

    private var loadedForEpisode = ""

    fun ensureLoaded(ep: Episode) {
        if (ep.id == loadedForEpisode) return
        loadedForEpisode = ep.id
        _chapters.value = emptyList()
        _transcript.value = emptyList()
        ep.chaptersUrl?.let { url ->
            viewModelScope.launch { _chapters.value = repo.chapters(url) }
        }
        ep.transcripts.firstOrNull()?.let { ref ->
            viewModelScope.launch {
                _loadingTranscript.value = true
                _transcript.value = repo.transcript(ref)
                _loadingTranscript.value = false
            }
        }
    }
}

private val speedSteps = listOf(0.8f, 1.0f, 1.2f, 1.5f, 1.8f, 2.0f)

private enum class Panel { Chapters, Transcript, Details }

@Composable
fun PlayerScreen(
    onBack: () -> Unit,
    vm: PlayerViewModel = viewModel()
) {
    val state by vm.player.state.collectAsStateWithLifecycle()
    val episode by vm.player.currentEpisode.collectAsStateWithLifecycle()
    val chapters by vm.chapters.collectAsStateWithLifecycle()
    val transcript by vm.transcript.collectAsStateWithLifecycle()
    val loadingTranscript by vm.loadingTranscript.collectAsStateWithLifecycle()

    LaunchedEffect(episode?.id) { episode?.let { vm.ensureLoaded(it) } }

    val artwork = state.artworkUrl ?: episode?.artworkUrl
    val colors = rememberShowColors(artwork)
    PageTint(colors.page)

    var panel by rememberSaveable { mutableStateOf<Panel?>(null) }
    BackHandler(enabled = panel != null) { panel = null }

    when (panel) {
        null -> NowPlaying(vm, state, episode, artwork, colors.accent, onBack) { panel = it }
        Panel.Chapters -> PanelPage("Chapters", { panel = null }) {
            ChaptersTab(chapters, state.positionMs) { vm.player.seekTo((it * 1000).toLong()) }
        }
        Panel.Transcript -> PanelPage("Transcript", { panel = null }) {
            TranscriptTab(transcript, loadingTranscript, state.positionMs) {
                vm.player.seekTo((it * 1000).toLong())
            }
        }
        Panel.Details -> PanelPage("Details", { panel = null }) { DetailsTab(episode) }
    }
}

/** Chapters, transcript or details, filling the screen until Back is pressed. */
@Composable
private fun PanelPage(title: String, onClose: () -> Unit, content: @Composable () -> Unit) {
    val isTv = LocalIsTv.current
    val group = remember { FocusRequester() }
    if (isTv) LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { group.requestFocus() }
    }
    Column(Modifier.fillMaxSize().focusRequester(group).focusGroup()) {
        SubHeader(title, onClose)
        Box(Modifier.weight(1f)) { content() }
    }
}

@Composable
private fun NowPlaying(
    vm: PlayerViewModel,
    state: PlayerUiState,
    episode: Episode?,
    artwork: String?,
    accent: Color,
    onBack: () -> Unit,
    onPanel: (Panel) -> Unit
) {
    val margin = pageMargin()
    val title = state.title.ifBlank { episode?.title.orEmpty() }
    val show = state.podcastTitle.ifBlank { episode?.podcastTitle.orEmpty() }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth > maxHeight
        if (wide) ArtBackdrop(
            artwork,
            Modifier.align(Alignment.TopEnd).fillMaxHeight(0.86f).aspectRatio(1f),
            top = 0.15f, bottom = 0.4f, fadeStart = true
        )
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (!wide) ArtBackdrop(artwork, Modifier.fillMaxSize(), top = 0.2f, bottom = 0.5f)
                SubHeader("", onBack) { SleepButton(); CastButton() }
                Column(
                    Modifier.align(Alignment.BottomStart)
                        .fillMaxWidth(if (wide) 0.6f else 1f)
                        .padding(start = margin, end = margin, bottom = if (wide) 22.dp else 16.dp)
                ) {
                    Text(
                        show, style = MaterialTheme.typography.bodyLarge, color = accent,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        title,
                        style = if (wide) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = if (wide) 2 else 3, overflow = TextOverflow.Ellipsis
                    )
                }
            }

            SeekDial(state.positionMs, state.durationMs, { vm.player.seekTo(it) })
            if (state.durationMs > 0) Row(
                Modifier.fillMaxWidth().padding(horizontal = margin).padding(top = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val soft = MaterialTheme.colorScheme.onSurfaceVariant
                Text("-" + Format.clock((state.durationMs - state.positionMs).coerceAtLeast(0L)),
                    style = MaterialTheme.typography.labelMedium, color = soft)
                Text(Format.clock(state.durationMs), style = MaterialTheme.typography.labelMedium, color = soft)
            }

            if (wide) Row(
                Modifier.fillMaxWidth().padding(horizontal = margin, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PlayControls(vm, state)
                Spacer(Modifier.weight(1f))
                MoreControls(vm, state, onPanel)
            } else {
                Row(
                    Modifier.fillMaxWidth().padding(top = 10.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) { PlayControls(vm, state) }
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = margin - 10.dp).padding(top = 8.dp, bottom = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) { MoreControls(vm, state, onPanel) }
            }
        }
    }
}

@Composable
private fun PlayControls(vm: PlayerViewModel, state: PlayerUiState) {
    // The remote starts on Play.
    val play = remember { FocusRequester() }
    if (LocalIsTv.current) LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { play.requestFocus() }
    }
    IconTap(Icons.Rounded.Replay10, "Back 10 seconds", { vm.player.seekBy(-10_000) }, size = 60.dp, iconSize = 40.dp)
    Spacer(Modifier.width(20.dp))
    RoundPlayButton(
        state.isPlaying, state.isBuffering, { vm.player.togglePlayPause() },
        modifier = Modifier.focusRequester(play)
    )
    Spacer(Modifier.width(20.dp))
    IconTap(Icons.Rounded.Forward30, "Forward 30 seconds", { vm.player.seekBy(30_000) }, size = 60.dp, iconSize = 40.dp)
}

@Composable
private fun MoreControls(vm: PlayerViewModel, state: PlayerUiState, onPanel: (Panel) -> Unit) {
    val speed = state.speed
    TextTap("${"%.1f".format(speed)}x", {
        val idx = speedSteps.indexOfFirst { kotlin.math.abs(it - speed) < 0.01f }
        vm.player.setSpeed(speedSteps[(idx + 1) % speedSteps.size])
    }, color = MaterialTheme.colorScheme.primary)
    Panel.entries.forEach { p -> TextTap(p.name, { onPanel(p) }) }
}

@Composable
private fun ChaptersTab(chapters: List<Chapter>, positionMs: Long, onSeek: (Double) -> Unit) {
    if (chapters.isEmpty()) {
        EmptyState(title = "No chapters", subtitle = "This episode has no Podcasting 2.0 chapters.")
        return
    }
    val posSec = positionMs / 1000.0
    val currentIdx = chapters.indexOfLast { it.startSec <= posSec }
    LazyColumn(Modifier.fillMaxSize()) {
        items(chapters) { ch ->
            val isCurrent = chapters.indexOf(ch) == currentIdx
            Row(
                Modifier.fillMaxWidth().clickable { onSeek(ch.startSec) }
                    .background(
                        if (isCurrent) MaterialTheme.colorScheme.surfaceVariant
                        else Color.Transparent
                    )
                    .padding(horizontal = pageMargin(), vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    Format.clockSec(ch.startSec),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.width(64.dp)
                )
                Text(
                    ch.title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal
                )
            }
        }
    }
}

@Composable
private fun TranscriptTab(
    cues: List<TranscriptCue>,
    loading: Boolean,
    positionMs: Long,
    onSeek: (Double) -> Unit
) {
    when {
        loading -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
        cues.isEmpty() -> EmptyState(title = "No transcript", subtitle = "This episode has no transcript.")
        else -> {
            val posSec = positionMs / 1000.0
            val hasTimes = cues.any { it.endSec > 0.0 }
            LazyColumn(Modifier.fillMaxSize().padding(horizontal = pageMargin())) {
                items(cues) { cue ->
                    val isCurrent = hasTimes && posSec >= cue.startSec &&
                        (cue.endSec <= 0.0 || posSec < cue.endSec)
                    Column(
                        Modifier.fillMaxWidth()
                            .clickable(enabled = hasTimes) { onSeek(cue.startSec) }
                            .padding(vertical = 6.dp)
                    ) {
                        if (cue.speaker != null) {
                            Text(
                                cue.speaker,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Text(
                            cue.text,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.alpha(if (!hasTimes || isCurrent) 1f else 0.55f)
                        )
                    }
                }
                item { Spacer(Modifier.height(24.dp)) }
            }
        }
    }
}

@Composable
private fun DetailsTab(episode: Episode?) {
    if (episode == null) {
        EmptyState(title = "Nothing playing", subtitle = "Start an episode to see details.")
        return
    }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = pageMargin())) {
        if (episode.persons.isNotEmpty()) {
            item {
                Text("People", style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
            }
            items(episode.persons) { person ->
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Artwork(person.img, modifier = Modifier.size(40.dp), corner = 20)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(person.name, style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onBackground)
                        val role = listOf(person.role, person.group)
                            .filter { it.isNotBlank() }.joinToString(" • ")
                        if (role.isNotBlank()) Text(
                            role, style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }

        episode.value?.let { v ->
            item {
                Text("Value 4 Value", style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Lightning recipients & splits. Sending sats (boosts) needs a connected wallet — display-only in v1.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
            }
            items(v.recipients) { r ->
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(r.name, style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f))
                    Text("${r.split}%", style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary)
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }

        item {
            Text("About", style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(4.dp))
            Text(
                stripTags(episode.description),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}

private fun stripTags(s: String): String =
    s.replace(Regex("<[^>]*>"), "")
        .replace("&nbsp;", " ").replace("&amp;", "&")
        .replace("&lt;", "<").replace("&gt;", ">")
        .replace("&#39;", "'").replace("&quot;", "\"").trim()
