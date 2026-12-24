package com.aide.claudecast.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aide.claudecast.data.Station
import com.aide.claudecast.ui.theme.Amber
import com.aide.claudecast.ui.theme.LocalIsTv
import com.aide.claudecast.ui.theme.WarmText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/* Lit glass, like the ball of the app's icon: the play button, the bar that shows the place in
   an episode or song, and the panel of a radio station. */

/** Lettering and signs on the glass. */
val GlassInk = Color(0xFFFFF3DF)
private val GlassInkSoft = Color(0xFFCDBBA3)
private val Glow = Color(0xFFFF7A2D)

/* ======================= Drawing ======================= */

/** The glass ball, with its light falling a little way around it. */
fun DrawScope.drawGlassBall(center: Offset, radius: Float) {
    val d = radius * 2
    val top = center.y - radius
    val reach = radius * 1.75f
    drawCircle(
        Brush.radialGradient(
            0.5f to Glow.copy(alpha = 0.4f), 0.72f to Glow.copy(alpha = 0.13f), 1f to Glow.copy(alpha = 0f),
            center = center, radius = reach
        ),
        radius = reach, center = center
    )
    // Lit from below, dark towards the top.
    drawCircle(
        Brush.radialGradient(
            0f to Color(0xFFFFB06A), 0.38f to Color(0xFFF07A2C), 0.74f to Color(0xFF8A3C14), 1f to Color(0xFF4C2110),
            center = Offset(center.x, top + d * 0.78f), radius = d * 0.93f
        ),
        radius = radius, center = center
    )
    // The shine on top, a flattened spot that fades out before the edge of the ball.
    val shine = Offset(center.x, top + d * 0.22f)
    val wide = d * 0.37f
    scale(1f, 0.52f, shine) {
        drawCircle(
            Brush.radialGradient(
                0f to Color(0xFFFFFAF0).copy(alpha = 0.78f), 0.5f to Color(0xFFFFF5E6).copy(alpha = 0.46f),
                1f to Color(0xFFFFF0DC).copy(alpha = 0f),
                center = shine, radius = wide
            ),
            radius = wide, center = shine
        )
    }
    val rim = d * 0.025f
    drawCircle(
        Brush.verticalGradient(
            0f to Color(0xFFFFC896).copy(alpha = 0.35f), 1f to Color(0xFFFFC896).copy(alpha = 0.85f),
            startY = top, endY = top + d
        ),
        radius = radius - rim / 2, center = center, style = Stroke(rim)
    )
}

/** Light around a rounded shape: a stack of shapes, each a bit bigger than the last. */
private fun DrawScope.drawGlow(topLeft: Offset, size: Size, corner: Float, reach: Dp, strength: Float) {
    // Any fainter than this and rounding turns the orange into red.
    val faint = 0.027f
    val rings = (strength / faint).roundToInt().coerceAtLeast(1)
    for (ring in 1..rings) {
        val out = reach.toPx() * ring / rings
        drawRoundRect(
            Glow.copy(alpha = faint),
            topLeft = Offset(topLeft.x - out, topLeft.y - out),
            size = Size(size.width + out * 2, size.height + out * 2),
            cornerRadius = CornerRadius(corner + out)
        )
    }
}

/** A glass tube from [left] to [right], lit up to [litTo]. */
private fun DrawScope.drawTube(left: Float, right: Float, middle: Float, thick: Dp, litTo: Float, dark: Boolean) {
    val h = thick.toPx()
    val y = middle - h / 2
    val round = CornerRadius(h / 2)
    val at = Offset(left, y)
    val whole = Size(right - left, h)
    val low = if (dark) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.08f)
    drawRoundRect(
        Brush.verticalGradient(
            0f to Color.Black.copy(alpha = if (dark) 0.5f else 0.26f), 1f to low, startY = y, endY = y + h
        ),
        at, whole, round
    )
    val line = 1.dp.toPx()
    drawRoundRect(
        if (dark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.12f),
        Offset(left + line / 2, y + line / 2), Size(whole.width - line, h - line), round, style = Stroke(line)
    )
    if (litTo <= left) return
    val lit = Size(litTo - left, h)
    drawGlow(at, lit, h / 2, reach = 12.dp, strength = 0.38f)
    drawRoundRect(
        Brush.verticalGradient(
            0f to Color(0xFFFFD9AD), 0.45f to Amber, 1f to Color(0xFFE06A22), startY = y, endY = y + h
        ),
        at, lit, round
    )
}

/* ======================= Place in an episode or song ======================= */

/** How far one press of left or right moves the ball. Holding the key goes faster and faster. */
fun seekNudgeMs(repeat: Int): Long = when {
    repeat < 6 -> 10_000L
    repeat < 20 -> 30_000L
    else -> 60_000L
}

/** The time at [x] on a bar [width] wide that stops [inset] short of both sides. */
fun seekSpot(x: Float, width: Float, inset: Float, end: Long): Long {
    val length = (width - inset * 2).coerceAtLeast(1f)
    return (((x - inset) / length).coerceIn(0f, 1f).toDouble() * end).toLong()
}

/**
 * The spot being looked for on a [SeekBar], while the ball is held and until the player has
 * caught up with it. Null means the ball simply follows the player.
 */
private class SeekHold(private val scope: CoroutineScope, private val seek: (Long) -> Unit) {
    var ms by mutableStateOf<Long?>(null)
        private set
    private var job: Job? = null

    fun put(at: Long) {
        job?.cancel()
        ms = at
    }

    fun playAfter(waitMs: Long) {
        job?.cancel()
        job = scope.launch {
            delay(waitMs)
            ms?.let(seek)
            delay(900)   // the player reports its place twice a second
            ms = null
        }
    }
}

/**
 * The place in what's playing: a glass tube, lit up to the ball, with the times below. Drag the
 * ball, tap a spot, or use left and right on a remote. With an unknown length (a live show) it
 * only shows the time played.
 */
@Composable
fun SeekBar(positionMs: Long, durationMs: Long, onSeek: (Long) -> Unit, modifier: Modifier = Modifier) {
    val isTv = LocalIsTv.current
    val scope = rememberCoroutineScope()
    val seek by rememberUpdatedState(onSeek)
    val position by rememberUpdatedState(positionMs)
    val hold = remember(scope) { SeekHold(scope) { seek(it) } }
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val margin = pageMargin()
    val inset = with(LocalDensity.current) { margin.toPx() }
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val ring = MaterialTheme.colorScheme.onBackground

    val canSeek = durationMs > 0
    val end by rememberUpdatedState((durationMs - 1_000L).coerceAtLeast(0L))
    val shown = hold.ms ?: positionMs

    Column(modifier.fillMaxWidth()) {
        Canvas(
            Modifier.fillMaxWidth().height(44.dp)
                .semantics {
                    contentDescription = "Place in the recording"
                    stateDescription = Format.clock(positionMs)
                    if (canSeek) {
                        progressBarRangeInfo = ProgressBarRangeInfo(
                            positionMs.toFloat().coerceIn(0f, durationMs.toFloat()), 0f..durationMs.toFloat()
                        )
                        setProgress { seek(it.toLong()); true }
                    }
                }
                .onKeyEvent { ev ->
                    val way = when (ev.key) {
                        Key.DirectionLeft -> -1
                        Key.DirectionRight -> 1
                        else -> 0
                    }
                    if (way == 0 || !canSeek) false
                    else {
                        if (ev.type == KeyEventType.KeyDown) {
                            val step = way * seekNudgeMs(ev.nativeKeyEvent.repeatCount)
                            hold.put(((hold.ms ?: position) + step).coerceIn(0L, end))
                            hold.playAfter(500)
                        }
                        true
                    }
                }
                .focusable(enabled = isTv && canSeek, interactionSource = source)
                // At the very start the ball is close to where a swipe means "back".
                .systemGestureExclusion()
                .pointerInput(canSeek, inset) {
                    if (canSeek) detectTapGestures { spot ->
                        hold.put(seekSpot(spot.x, size.width.toFloat(), inset, end))
                        hold.playAfter(0)
                    }
                }
                .pointerInput(canSeek, inset) {
                    if (canSeek) detectHorizontalDragGestures(
                        onDragStart = { spot -> hold.put(seekSpot(spot.x, size.width.toFloat(), inset, end)) },
                        onDragEnd = { hold.playAfter(0) },
                        onDragCancel = { hold.playAfter(0) }
                    ) { change, _ ->
                        change.consume()
                        hold.put(seekSpot(change.position.x, size.width.toFloat(), inset, end))
                    }
                }
        ) {
            val right = size.width - inset
            val middle = size.height / 2
            val part = if (canSeek) (shown.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
            val x = inset + (right - inset) * part
            drawTube(inset, right, middle, 13.dp, x, dark)
            if (canSeek) {
                val on = isTv && focused
                val r = (if (on) 18.dp else 14.5.dp).toPx()
                drawGlassBall(Offset(x, middle), r)
                if (on) {
                    val w = 3.dp.toPx()
                    drawCircle(ring, r + w / 2, Offset(x, middle), style = Stroke(w))
                }
            }
        }
        Times(shown, durationMs)
    }
}

/** Time played at the left, time to go at the right. */
@Composable
private fun Times(positionMs: Long, durationMs: Long) {
    val soft = MaterialTheme.colorScheme.onSurfaceVariant
    Row(Modifier.fillMaxWidth().padding(horizontal = pageMargin())) {
        Text(Format.clock(positionMs), style = MaterialTheme.typography.labelLarge, color = soft)
        Spacer(Modifier.weight(1f))
        if (durationMs > 0) Text(
            "-" + Format.clock((durationMs - positionMs).coerceAtLeast(0L)),
            style = MaterialTheme.typography.labelLarge, color = soft
        )
    }
}

/** How far along an episode is, from start to end. Only shows it, so there is no ball to grab. */
@Composable
fun GlassProgress(positionMs: Long, durationMs: Long, modifier: Modifier = Modifier) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val margin = pageMargin()
    Column(modifier.fillMaxWidth()) {
        Canvas(Modifier.fillMaxWidth().height(24.dp)) {
            val left = margin.toPx()
            val right = size.width - left
            val part = (positionMs.toFloat() / durationMs.coerceAtLeast(1L)).coerceIn(0f, 1f)
            drawTube(left, right, size.height / 2, 9.dp, left + (right - left) * part, dark)
        }
        Times(positionMs, durationMs)
    }
}

/* ======================= Radio ======================= */

/** A panel of dark glass with a station on it. [trailing] sits at the right, where the light is. */
@Composable
fun StationPanel(
    station: Station,
    detail: String,
    modifier: Modifier = Modifier,
    art: Dp = 70.dp,
    onClick: (() -> Unit)? = null,
    trailing: @Composable () -> Unit = {}
) {
    val corner = 18.dp
    val shape = RoundedCornerShape(corner)
    Row(
        modifier.fillMaxWidth().padding(horizontal = pageMargin())
            .drawBehind { drawGlow(Offset.Zero, size, corner.toPx(), reach = 14.dp, strength = 0.16f) }
            .clip(shape)
            .drawBehind {
                drawRect(Brush.verticalGradient(0f to Color(0xFF38261C), 0.45f to Color(0xFF231812), 1f to Color(0xFF1C130E)))
                val light = Offset(size.width * 0.94f, size.height * 0.7f)
                val across = size.width * 0.46f
                scale(1f, size.height * 1.9f / across, light) {
                    drawCircle(
                        Brush.radialGradient(
                            0f to Glow.copy(alpha = 0.42f), 1f to Glow.copy(alpha = 0f), center = light, radius = across
                        ),
                        radius = across, center = light
                    )
                }
            }
            .border(
                1.dp,
                Brush.verticalGradient(0f to Color(0xFFFFDCB4).copy(alpha = 0.32f), 1f to Color(0xFFFFBE8C).copy(alpha = 0.12f)),
                shape
            )
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(start = 16.dp, end = 20.dp, top = 16.dp, bottom = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        StationArt(station.favicon, Modifier.size(art), fill = Color(0xFF120C08), ink = Amber)
        Spacer(Modifier.width(18.dp))
        Column(Modifier.weight(1f)) {
            Text(
                station.name, style = MaterialTheme.typography.headlineMedium,
                color = WarmText, maxLines = 2, overflow = TextOverflow.Ellipsis
            )
            if (detail.isNotBlank()) Text(
                detail, style = MaterialTheme.typography.bodyMedium,
                color = GlassInkSoft, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
        trailing()
    }
}
