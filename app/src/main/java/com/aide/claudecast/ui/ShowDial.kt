package com.aide.claudecast.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.aide.claudecast.data.Podcast
import kotlin.math.roundToInt

private val GLASS = 66.dp
private val SLOT = 150.dp
private val INSET = 24.dp
/** How big the other tiles are next to the one the dial is tuned to. */
private const val RESTING = 0.707f

/**
 * The subscribed shows standing on a tuner dial, for a TV remote: left and right turn the dial,
 * the needle glides to the show and its cover rises. OK opens the show.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun ShowDial(
    shows: List<Podcast>,
    tuned: Int,
    glow: Color,
    tile: Dp,
    typing: TvTyping,
    onTune: (Int) -> Unit,
    onOpen: (Int) -> Unit
) {
    val list = rememberLazyListState(initialFirstVisibleItemIndex = (tuned - 1).coerceAtLeast(0))
    val onTuned = remember { FocusRequester() }
    val now by rememberUpdatedState(tuned)

    // Start the remote on the dial, but never pull it out of the search box.
    LaunchedEffect(Unit) {
        repeat(10) {
            withFrameNanos { }
            if (typing.onBox || typing.editing) return@LaunchedEffect
            if (runCatching { onTuned.requestFocus() }.isSuccess) return@LaunchedEffect
        }
    }

    // Counted in shows, not in pixels: it belongs to the scale, so it stays put while that scrolls.
    val needle = animateFloatAsState(tuned.toFloat(), spring(dampingRatio = 0.8f, stiffness = 300f), label = "needle")

    Box(Modifier.fillMaxWidth().height(tile + GLASS)) {
        Canvas(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(GLASS)) {
            drawDialGlass()
            // The scale is printed on the dial, so it moves along with the shows.
            val gap = SLOT.toPx() / 10
            var x = turned(list) % gap - gap
            var n = ((x - turned(list)) / gap).roundToInt()
            while (x <= size.width) {
                drawTick(x, n % 5 == 0)
                x += gap
                n++
            }
        }
        LazyRow(
            state = list,
            contentPadding = PaddingValues(horizontal = INSET),
            verticalAlignment = Alignment.Bottom,
            modifier = Modifier.fillMaxSize()
                // Coming back from the nav bar or the buttons above lands on the tuned show again.
                .focusProperties {
                    enter = {
                        if (list.layoutInfo.visibleItemsInfo.any { it.index == now }) onTuned else FocusRequester.Default
                    }
                }
                .focusGroup()
        ) {
            itemsIndexed(shows, key = { _, it -> it.feedUrl }) { i, show ->
                ShowTile(
                    show = show,
                    lit = i == tuned,
                    glow = glow,
                    tile = tile,
                    modifier = if (i == tuned) Modifier.focusRequester(onTuned) else Modifier,
                    onTune = { onTune(i) },
                    onOpen = { onOpen(i) }
                )
            }
        }
        Canvas(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(GLASS)) {
            drawNeedle(turned(list) + (needle.value + 0.5f) * SLOT.toPx(), 22.dp)
        }
    }
}

/** Where the left edge of the first show is, in pixels. Off the screen once the dial has turned. */
private fun DrawScope.turned(list: LazyListState): Float =
    INSET.toPx() - list.firstVisibleItemIndex * SLOT.toPx() - list.firstVisibleItemScrollOffset

@Composable
private fun ShowTile(
    show: Podcast,
    lit: Boolean,
    glow: Color,
    tile: Dp,
    modifier: Modifier,
    onTune: () -> Unit,
    onOpen: () -> Unit
) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val raised = animateFloatAsState(if (lit) 1f else 0f, tween(220), label = "tile")
    val edge = if (focused) MaterialTheme.colorScheme.onBackground else Color.Transparent

    Column(
        // Behind its neighbours, so the glow falls behind their covers instead of over them.
        Modifier.zIndex(if (lit) -1f else 0f).width(SLOT)
            .then(modifier)
            .onFocusChanged { if (it.isFocused) onTune() }
            .clickable(interactionSource = source, indication = null, onClick = onOpen),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.fillMaxWidth().height(tile), contentAlignment = Alignment.BottomCenter) {
            Artwork(
                show.artworkUrl,
                modifier = Modifier.requiredSize(tile)
                    .graphicsLayer {
                        val scale = RESTING + (1f - RESTING) * raised.value
                        scaleX = scale
                        scaleY = scale
                        alpha = 0.78f + 0.22f * raised.value
                        transformOrigin = TransformOrigin(0.5f, 1f)
                    }
                    .drawBehind {
                        if (raised.value == 0f) return@drawBehind
                        val spread = size.width * 0.3f
                        drawRect(
                            Brush.radialGradient(
                                0.5f to glow.copy(alpha = 0.6f * raised.value), 1f to glow.copy(alpha = 0f),
                                center = Offset(size.width / 2, size.height / 2), radius = size.width / 2 + spread
                            ),
                            topLeft = Offset(-spread, -spread),
                            size = Size(size.width + spread * 2, size.height + spread)
                        )
                    }
                    .border(3.dp, edge, RoundedCornerShape(6.dp)),
                corner = 6
            )
        }
        Box(Modifier.height(GLASS).padding(top = 20.dp, start = 4.dp, end = 4.dp), contentAlignment = Alignment.Center) {
            Text(
                dialName(show.title),
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = if (lit) 21.sp else 17.sp, lineHeight = if (lit) 21.sp else 18.sp
                ),
                color = if (lit) DialInk else DialInk.copy(alpha = 0.75f),
                textAlign = TextAlign.Center,
                maxLines = 2, overflow = TextOverflow.Ellipsis
            )
        }
    }
}
