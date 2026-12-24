package com.aide.claudecast.ui

import android.util.Base64
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LibraryBooks
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.aide.claudecast.ServiceLocator
import com.aide.claudecast.playback.MediaKind

sealed class Dest(val route: String, val label: String, val icon: ImageVector) {
    data object Library : Dest("library", "Podcasts", Icons.Rounded.LibraryBooks)
    data object Music : Dest("music", "Music", Icons.Rounded.MusicNote)
    data object Tv : Dest("tv", "TV", Icons.Rounded.LiveTv)
    data object Settings : Dest("settings", "Settings", Icons.Rounded.Settings)
}

// Search lives inside the Podcasts screen now, so it isn't a tab of its own.
private val bottomDests = listOf(Dest.Library, Dest.Music, Dest.Tv, Dest.Settings)

private fun encodeArg(s: String): String =
    Base64.encodeToString(s.toByteArray(), Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)

private fun decodeArg(s: String): String =
    runCatching { String(Base64.decode(s, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)) }
        .getOrDefault("")

@Composable
fun ClaudeCastRoot() {
    val nav = rememberNavController()
    val player = ServiceLocator.player
    val playerState by player.state.collectAsStateWithLifecycle()
    val videoMode by player.videoMode.collectAsStateWithLifecycle()
    val isVideo = playerState.kind == MediaKind.Tv || playerState.kind == MediaKind.Movie ||
        (playerState.kind == MediaKind.Podcast && videoMode)

    val backStack by nav.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    val showBars = currentRoute in setOf(Dest.Library.route, Dest.Music.route, Dest.Tv.route, Dest.Settings.route)

    // On a TV, anything playing (radio and podcasts too) must keep the screen on:
    // if the stick sleeps, the TV loses the picture and shows a "check device power" error.
    val rootView = androidx.compose.ui.platform.LocalView.current
    val keepAwake = com.aide.claudecast.TvMode.isTv(rootView.context) && playerState.isPlaying
    androidx.compose.runtime.DisposableEffect(rootView, keepAwake) {
        rootView.keepScreenOn = keepAwake
        onDispose { rootView.keepScreenOn = false }
    }

    // Picture-in-picture: show only the video.
    if (PipState.active && isVideo) {
        TvVideo(Modifier.fillMaxSize(), showControls = false)
        return
    }

    val openPodcast: (String) -> Unit = { feedUrl -> nav.navigate("podcast/${encodeArg(feedUrl)}") }

    val pageColors = remember { PageColors() }
    val shade = animateColorAsState(
        pageColors.current ?: MaterialTheme.colorScheme.background, tween(450), label = "page"
    )
    CompositionLocalProvider(LocalPageColors provides pageColors, LocalPageShade provides shade) {
    Scaffold(
        // The page's colour is drawn here, so gliding to another one doesn't redo the page.
        modifier = Modifier.drawBehind { drawRect(shade.value) },
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        bottomBar = {
            if (showBars) {
                Column {
                    if (playerState.hasMedia) {
                        val progress = if (playerState.durationMs > 0)
                            playerState.positionMs.toFloat() / playerState.durationMs else 0f
                        MiniPlayer(
                            title = playerState.title,
                            podcast = playerState.podcastTitle,
                            artworkUrl = playerState.artworkUrl,
                            isPlaying = playerState.isPlaying,
                            progress = progress,
                            onToggle = { player.togglePlayPause() },
                            onClick = { nav.navigate("player") }
                        )
                    }
                    NavBar(
                        items = bottomDests,
                        isOpen = { dest -> backStack?.destination?.hierarchy?.any { it.route == dest.route } == true },
                        onOpen = { dest ->
                            nav.navigate(dest.route) {
                                popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                    )
                }
            }
        }
    ) { padding ->
        NavHost(
            navController = nav,
            startDestination = Dest.Library.route,
            modifier = Modifier.fillMaxSize().padding(padding)
        ) {
            composable(Dest.Library.route) {
                LibraryScreen(
                    onOpenPodcast = openPodcast,
                    onOpenPlayer = { nav.navigate("player") { launchSingleTop = true } }
                )
            }
            composable(Dest.Music.route) {
                MusicScreen(onOpenPlayer = { nav.navigate("player") })
            }
            composable(Dest.Tv.route) {
                TvScreen(onOpenPlayer = { nav.navigate("player") })
            }
            composable(Dest.Settings.route) { SettingsScreen() }
            composable("podcast/{feedArg}") { entry ->
                val feedUrl = decodeArg(entry.arguments?.getString("feedArg").orEmpty())
                PodcastDetailScreen(
                    feedUrl = feedUrl,
                    onBack = { nav.popBackStack() },
                    onOpenPlayer = { nav.navigate("player") }
                )
            }
            composable("player") {
                if (isVideo)
                    TvPlayerScreen(onBack = { nav.popBackStack() })
                else if (playerState.kind == MediaKind.Music || playerState.kind == MediaKind.Radio)
                    MusicPlayerScreen(onBack = { nav.popBackStack() })
                else
                    PlayerScreen(onBack = { nav.popBackStack() })
            }
        }
    }
    }
}

/** True while the app is shrunk to a picture-in-picture window. */
object PipState {
    var active by androidx.compose.runtime.mutableStateOf(false)
}
