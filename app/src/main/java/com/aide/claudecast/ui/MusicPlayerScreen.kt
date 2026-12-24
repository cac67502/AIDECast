package com.aide.claudecast.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import com.aide.claudecast.ServiceLocator
import com.aide.claudecast.data.HeardSong
import com.aide.claudecast.data.radioFreq
import com.aide.claudecast.data.splitStreamTitle
import com.aide.claudecast.playback.MediaKind
import com.aide.claudecast.ui.theme.LocalIsTv

/** Now-playing screen for songs and radio (podcasts keep their own player). */
@Composable
fun MusicPlayerScreen(onBack: () -> Unit) {
    val state by ServiceLocator.player.state.collectAsStateWithLifecycle()
    val isRadio = state.kind == MediaKind.Radio

    Column(Modifier.fillMaxSize()) {
        // The sleep timer sits up here so the controls below still fit on a TV screen.
        SubHeader(if (isRadio) "Radio" else "Now playing", onBack) { SleepButton(); CastButton() }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (isRadio) RadioPlayer() else SongPlayer()
        }
    }
}

/** Puts the TV remote on this button when the page opens. */
@Composable
private fun Modifier.remoteStartsHere(): Modifier {
    if (!LocalIsTv.current) return this
    val here = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { here.requestFocus() }
    }
    return focusRequester(here)
}

@Composable
private fun SongPlayer() {
    val player = ServiceLocator.player
    val state by player.state.collectAsStateWithLifecycle()
    val margin = pageMargin()

    // Capped so the art stays a sensible size on a wide TV screen. widthIn must come
    // first, or the fixed fillMaxWidth size wins and the cap does nothing.
    val artCap = if (LocalIsTv.current) 130.dp else 320.dp
    Spacer(Modifier.height(8.dp))
    SongArt(Modifier.widthIn(max = artCap).fillMaxWidth(0.76f).aspectRatio(1f), corner = 10)
    Spacer(Modifier.height(16.dp))
    Text(
        state.title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center,
        maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = margin)
    )
    Text(
        state.podcastTitle, style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = margin)
    )
    Spacer(Modifier.height(18.dp))
    SeekDial(state.positionMs, state.durationMs, { player.seekTo(it) })
    Row(Modifier.fillMaxWidth().padding(horizontal = margin).padding(top = 6.dp)) {
        val soft = MaterialTheme.colorScheme.onSurfaceVariant
        Text("-" + Format.clock((state.durationMs - state.positionMs).coerceAtLeast(0L)), style = MaterialTheme.typography.labelMedium, color = soft)
        Spacer(Modifier.weight(1f))
        Text(Format.clock(state.durationMs), style = MaterialTheme.typography.labelMedium, color = soft)
    }
    Spacer(Modifier.height(8.dp))
    Row(
        Modifier.widthIn(max = 480.dp).fillMaxWidth().padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        val on = MaterialTheme.colorScheme.primary
        val off = MaterialTheme.colorScheme.onSurfaceVariant
        IconTap(Icons.Rounded.Shuffle, "Shuffle", { player.toggleShuffle() }, tint = if (state.shuffle) on else off)
        IconTap(Icons.Rounded.SkipPrevious, "Previous", { player.previous() }, size = 56.dp, iconSize = 38.dp)
        RoundPlayButton(
            state.isPlaying, state.isBuffering, { player.togglePlayPause() }, Modifier.remoteStartsHere()
        )
        IconTap(
            Icons.Rounded.SkipNext, "Next", { player.next() }, size = 56.dp, iconSize = 38.dp, enabled = state.hasNext
        )
        IconTap(
            if (state.repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
            "Repeat", { player.cycleRepeat() },
            tint = if (state.repeatMode == Player.REPEAT_MODE_OFF) off else on
        )
    }
    Spacer(Modifier.height(16.dp))
}

@Composable
private fun RadioPlayer() {
    val player = ServiceLocator.player
    val music = ServiceLocator.music
    val state by player.state.collectAsStateWithLifecycle()
    val station by player.currentStation.collectAsStateWithLifecycle()
    val rec by ServiceLocator.recorder.state.collectAsStateWithLifecycle()
    val capture by music.captureEnabled.collectAsStateWithLifecycle()
    val favorites by music.favorites.collectAsStateWithLifecycle()
    val heard by music.heard.collectAsStateWithLifecycle()
    val margin = pageMargin()

    val st = station ?: return
    // What's on right now: the recorder's song info, else the player's.
    val nowPlaying = rec.currentTitle.ifBlank { if (state.title != st.name) state.title else "" }
    val (artist, title) = splitStreamTitle(nowPlaying)
    val alreadyHearted = nowPlaying.isNotBlank() &&
        heard.any { it.title.equals(title, true) && it.artist.equals(artist, true) }

    Spacer(Modifier.height(12.dp))
    StationDial(st.name, stationDetail(st), remember(st.name) { radioFreq(st.name) })

    Row(
        Modifier.fillMaxWidth().padding(horizontal = margin, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        StationArt(st.favicon, Modifier.size(if (LocalIsTv.current) 92.dp else 120.dp), corner = 8)
        Spacer(Modifier.width(18.dp))
        Column(Modifier.weight(1f)) {
            Surface(color = MaterialTheme.colorScheme.error, shape = RoundedCornerShape(4.dp)) {
                Text("LIVE", Modifier.padding(horizontal = 8.dp, vertical = 1.dp),
                    color = Color.White, style = MaterialTheme.typography.labelMedium)
            }
            Spacer(Modifier.height(6.dp))
            Text(
                title.ifBlank { nowPlaying.ifBlank { st.name } },
                style = MaterialTheme.typography.headlineSmall, maxLines = 2, overflow = TextOverflow.Ellipsis
            )
            if (artist.isNotBlank()) Text(
                artist, style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
    }

    Row(
        Modifier.widthIn(max = 420.dp).fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        val isFav = favorites.any { it.uuid == st.uuid }
        val on = MaterialTheme.colorScheme.primary
        val off = MaterialTheme.colorScheme.onSurfaceVariant
        IconTap(
            if (isFav) Icons.Rounded.Star else Icons.Rounded.StarBorder, "Favorite station",
            { music.toggleFavorite(st) }, size = 56.dp, iconSize = 30.dp, tint = if (isFav) on else off
        )
        RoundPlayButton(
            state.isPlaying, state.isBuffering, { player.togglePlayPause() }, Modifier.remoteStartsHere()
        )
        IconTap(
            if (alreadyHearted) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, "Save to Heard list",
            { music.addHeard(HeardSong(artist, title, st.name, System.currentTimeMillis())) },
            size = 56.dp, iconSize = 30.dp, tint = if (alreadyHearted) on else off,
            enabled = nowPlaying.isNotBlank() && !alreadyHearted
        )
    }

    Spacer(Modifier.height(16.dp))

    // Record
    if (capture) {
        if (rec.armed) {
            Button(
                onClick = { ServiceLocator.recorder.toggleArm() },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.fillMaxWidth().padding(horizontal = margin)
            ) {
                Icon(Icons.Rounded.FiberManualRecord, null)
                Spacer(Modifier.width(8.dp))
                Text("Recording. Saves when the song ends. Tap to cancel")
            }
        } else {
            OutlinedButton(
                onClick = { ServiceLocator.recorder.toggleArm() },
                enabled = rec.canRecord,
                modifier = Modifier.fillMaxWidth().padding(horizontal = margin)
            ) {
                Icon(Icons.Rounded.FiberManualRecord, null, tint = MaterialTheme.colorScheme.error)
                Spacer(Modifier.width(8.dp))
                Text("Record this song")
            }
        }
        if (rec.message.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(rec.message, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
    }

    Spacer(Modifier.height(16.dp))
    Row(
        Modifier.fillMaxWidth().padding(horizontal = margin),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text("Song recording", style = MaterialTheme.typography.bodyMedium)
            Text("Listens to the stream a second time so a song can be saved. Uses about 1 MB per minute of extra data.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(8.dp))
        Switch(checked = capture, onCheckedChange = { music.setCaptureEnabled(it) })
    }
    Spacer(Modifier.height(12.dp))
}
