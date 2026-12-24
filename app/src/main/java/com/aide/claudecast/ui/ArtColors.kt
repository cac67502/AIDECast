package com.aide.claudecast.ui

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.drawable.toBitmap
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/* ======================= Colours from the artwork ======================= */

/** The colours a page takes on for a show: [page] behind everything, [accent] for small lettering. */
@Immutable
data class ShowColors(val page: Color, val accent: Color)

/** Remembers the main colour of each artwork, so it is only worked out once. */
private object ArtTones {
    private const val SIDE = 48
    private val none = ArtTone(-1f, 0f)
    private val known = ConcurrentHashMap<String, ArtTone>()

    fun known(url: String?): ArtTone? = url?.let { known[it] }?.takeIf { it !== none }

    suspend fun load(context: Context, url: String): ArtTone? {
        known[url]?.let { return it.takeIf { tone -> tone !== none } }
        val request = ImageRequest.Builder(context).data(url).size(SIDE).allowHardware(false).build()
        val picture = (context.imageLoader.execute(request) as? SuccessResult)?.drawable ?: return null
        val tone = withContext(Dispatchers.Default) {
            runCatching {
                val pixels = IntArray(SIDE * SIDE)
                picture.toBitmap(SIDE, SIDE, Bitmap.Config.ARGB_8888)
                    .getPixels(pixels, 0, SIDE, 0, 0, SIDE, SIDE)
                mainTone(pixels)
            }.getOrNull()
        }
        known[url] = tone ?: none
        return tone
    }
}

@Composable
fun isDarkLook(): Boolean = MaterialTheme.colorScheme.background.luminance() < 0.5f

/** Colours that go with [artworkUrl]; the app's own until they are known, or if it has none. */
@Composable
fun rememberShowColors(artworkUrl: String?): ShowColors {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val dark = isDarkLook()
    val found by produceState(ArtTones.known(artworkUrl), artworkUrl) {
        value = if (artworkUrl.isNullOrBlank()) null else ArtTones.load(context, artworkUrl)
    }
    val tone = found ?: return ShowColors(scheme.background, scheme.primary)
    val s = tone.saturation
    return remember(tone, dark) {
        if (dark) ShowColors(
            page = Color.hsl(tone.hue, s.coerceIn(0.35f, 0.7f), 0.11f),
            accent = Color.hsl(tone.hue, s.coerceIn(0.5f, 0.9f), 0.74f)
        ) else ShowColors(
            page = Color.hsl(tone.hue, s.coerceIn(0.3f, 0.6f), 0.92f),
            accent = Color.hsl(tone.hue, s.coerceIn(0.4f, 0.7f), 0.32f)
        )
    }
}

/* ======================= The page's colour ======================= */

/** Which colour the pages on screen ask for. The one that opened last wins. */
class PageColors {
    private val wanted = mutableStateListOf<Pair<Any, Color>>()
    val current: Color? get() = wanted.lastOrNull()?.second

    fun want(owner: Any, color: Color) {
        val i = wanted.indexOfFirst { it.first === owner }
        if (i < 0) wanted.add(owner to color) else wanted[i] = owner to color
    }

    fun release(owner: Any) {
        wanted.removeAll { it.first === owner }
    }
}

val LocalPageColors = staticCompositionLocalOf { PageColors() }

/** The colour behind the page right now, gliding from one show's to the next. Read it while drawing. */
val LocalPageShade = staticCompositionLocalOf<State<Color>> { mutableStateOf(Color.Black) }

/** Colours the whole screen, status bar included, while this page is showing. */
@Composable
fun PageTint(color: Color) {
    val colors = LocalPageColors.current
    val owner = remember { Any() }
    LaunchedEffect(color) { colors.want(owner, color) }
    DisposableEffect(Unit) { onDispose { colors.release(owner) } }
}

/**
 * Big artwork that melts into the page: at the [top] and [bottom] (how much of the height
 * each fade takes) and, when [fadeStart] is set, at the left where lettering goes.
 */
@Composable
fun ArtBackdrop(
    url: String?,
    modifier: Modifier = Modifier,
    top: Float = 0.18f,
    bottom: Float = 0.45f,
    fadeStart: Boolean = false
) {
    val shade = LocalPageShade.current
    Crossfade(
        targetState = url,
        animationSpec = tween(350),
        label = "backdrop",
        modifier = modifier.drawWithContent {
            drawContent()
            val page = shade.value
            val clear = page.copy(alpha = 0f)
            drawRect(Brush.verticalGradient(0f to page, top to clear, (1f - bottom) to clear, 1f to page))
            if (fadeStart) drawRect(Brush.horizontalGradient(0f to page, 0.6f to clear))
        }
    ) { art ->
        if (!art.isNullOrBlank()) AsyncImage(
            model = art,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
    }
}
