package com.aide.claudecast.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aide.claudecast.ServiceLocator
import com.aide.claudecast.TvMode
import com.aide.claudecast.playback.MediaKind
import com.aide.claudecast.playback.PlayerUiState

private class SleepChoice(val label: String, val pick: () -> Unit)

/** What the sleep timer can be set to for what's playing now. */
private fun sleepChoices(state: PlayerUiState, active: Boolean): List<SleepChoice> {
    val player = ServiceLocator.player
    // Radio, live TV and live shows have no end to wait for.
    val end = when (state.kind) {
        MediaKind.Podcast -> if (state.episodeId.startsWith("live:")) null else "End of episode"
        MediaKind.Music -> "End of song"
        MediaKind.Movie -> "End of movie"
        else -> null
    }
    return buildList {
        listOf(10, 15, 30, 45, 60).forEach { min ->
            add(SleepChoice("$min minutes") { player.startSleepTimer(min) })
        }
        if (end != null) add(SleepChoice(end) { player.sleepAtEndOfEpisode() })
        if (active) add(SleepChoice("Turn off") { player.cancelSleepTimer() })
    }
}

/** Sleep timer button with a menu. Shows the time left while the timer runs. */
@Composable
fun SleepButton() {
    val player = ServiceLocator.player
    val state by player.state.collectAsStateWithLifecycle()
    val remaining by player.sleepRemainingMs.collectAsStateWithLifecycle()
    val atEnd by player.sleepEndOfEpisode.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf(false) }

    val left = remaining
    val active = left != null || atEnd
    val color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Box {
        Row(
            Modifier.height(44.dp).clip(RoundedCornerShape(10.dp))
                .clickable(role = Role.Button) { open = true }
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.Bedtime, "Sleep timer", Modifier.size(20.dp), tint = color)
            Spacer(Modifier.width(6.dp))
            Text(
                when {
                    left != null -> Format.clock(left)
                    atEnd -> "End"
                    else -> "Sleep"
                },
                style = MaterialTheme.typography.titleSmall,
                color = color
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            sleepChoices(state, active).forEach { choice ->
                DropdownMenuItem(
                    text = { Text(choice.label) },
                    onClick = { choice.pick(); open = false }
                )
            }
        }
    }
}

/** The same choices as a dialog, for the moon button inside the video player. */
@Composable
fun SleepDialog(onDismiss: () -> Unit) {
    val player = ServiceLocator.player
    val state by player.state.collectAsStateWithLifecycle()
    val remaining by player.sleepRemainingMs.collectAsStateWithLifecycle()
    val atEnd by player.sleepEndOfEpisode.collectAsStateWithLifecycle()
    val left = remaining
    val isTv = TvMode.isTv(LocalContext.current)
    val first = remember { FocusRequester() }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Bedtime, null) },
        title = {
            Text(
                when {
                    left != null -> "Closing in ${Format.clock(left)}"
                    atEnd -> "Closing at the end"
                    else -> "Sleep timer"
                }
            )
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                sleepChoices(state, left != null || atEnd).forEachIndexed { i, choice ->
                    TextButton(
                        onClick = { choice.pick(); onDismiss() },
                        modifier = (if (i == 0) Modifier.focusRequester(first) else Modifier).fillMaxWidth()
                    ) { Text(choice.label) }
                }
            }
            // Start the remote on the first choice.
            if (isTv) LaunchedEffect(Unit) { runCatching { first.requestFocus() } }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}
