package com.aide.claudecast.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.aide.claudecast.data.Podcast

private val NAMES = 54.dp
private val SLOT = 150.dp
/** Lines the first cover up with the title above it: a raised cover is a little wider than its slot. */
private val INSET = 43.dp
/** How far the glow reaches. A row cuts off anything more than 30 dp above it. */
private val GLOW = 28.dp
private const val GLOW_RINGS = 28
/** How big the other covers are next to the chosen one. */
private const val RESTING = 0.707f

/**
 * The subscribed shows in a row, for a TV remote: left and right go through them, and the cover
 * of the chosen one rises. OK opens the show.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun ShowRow(
    shows: List<Podcast>,
    chosen: Int,
    glow: Color,
    tile: Dp,
    typing: TvTyping,
    onChoose: (Int) -> Unit,
    onOpen: (Int) -> Unit
) {
    val list = rememberLazyListState(initialFirstVisibleItemIndex = (chosen - 1).coerceAtLeast(0))
    val onChosen = remember { FocusRequester() }
    val now by rememberUpdatedState(chosen)

    // Start the remote on the chosen show. The box at the top gets it first when the page opens,
    // but once someone has typed there the remote is left alone.
    val inside = remember { booleanArrayOf(false) }
    LaunchedEffect(Unit) {
        repeat(20) {
            withFrameNanos { }
            if (inside[0] || typing.editing || (typing.onBox && typing.used)) return@LaunchedEffect
            runCatching { onChosen.requestFocus() }
        }
    }

    LazyRow(
        state = list,
        contentPadding = PaddingValues(horizontal = INSET),
        verticalAlignment = Alignment.Bottom,
        modifier = Modifier.fillMaxWidth().height(tile + NAMES)
            .onFocusChanged { inside[0] = it.hasFocus }
            // Coming back from the nav bar or the buttons above lands on the chosen show again.
            .focusProperties {
                enter = {
                    if (list.layoutInfo.visibleItemsInfo.any { it.index == now }) onChosen else FocusRequester.Default
                }
            }
            .focusGroup()
    ) {
        itemsIndexed(shows, key = { _, it -> it.feedUrl }) { i, show ->
            ShowTile(
                show = show,
                lit = i == chosen,
                glow = glow,
                tile = tile,
                modifier = if (i == chosen) Modifier.focusRequester(onChosen) else Modifier,
                onChoose = { onChoose(i) },
                onOpen = { onOpen(i) }
            )
        }
    }
}

@Composable
private fun ShowTile(
    show: Podcast,
    lit: Boolean,
    glow: Color,
    tile: Dp,
    modifier: Modifier,
    onChoose: () -> Unit,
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
            .onFocusChanged { if (it.isFocused) onChoose() }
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
                        // Rounded shapes, each a bit bigger than the last, add up to a soft edge.
                        for (ring in 1..GLOW_RINGS) {
                            val out = GLOW.toPx() * ring / GLOW_RINGS
                            drawRoundRect(
                                glow.copy(alpha = 0.028f * raised.value),
                                topLeft = Offset(-out, -out),
                                size = Size(size.width + out * 2, size.height + out * 2),
                                cornerRadius = CornerRadius(6.dp.toPx() + out)
                            )
                        }
                    }
                    .border(3.dp, edge, RoundedCornerShape(6.dp)),
                corner = 6
            )
        }
        Box(Modifier.height(NAMES).padding(top = 8.dp, start = 4.dp, end = 4.dp), contentAlignment = Alignment.TopCenter) {
            Text(
                Format.showName(show.title),
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = if (lit) 21.sp else 17.sp, lineHeight = if (lit) 21.sp else 18.sp
                ),
                color = if (lit) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 2, overflow = TextOverflow.Ellipsis
            )
        }
    }
}
