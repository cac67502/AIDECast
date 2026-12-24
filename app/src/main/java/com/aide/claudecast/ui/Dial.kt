package com.aide.claudecast.ui

import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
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
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aide.claudecast.data.RadioFreq
import com.aide.claudecast.ui.theme.BarlowCondensed
import com.aide.claudecast.ui.theme.LocalIsTv
import com.aide.claudecast.ui.theme.WarmText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

/* The tuner dial: lit amber glass with a printed scale and a red needle. It carries the shows on
   the TV's Podcasts page, the place in an episode or song, and the frequency of a radio station. */

val DialInk = Color(0xFF3A1A08)
val DialGlass = Color(0xFFFFB873)
private val DialRed = Color(0xFFB3150A)
private val DialShade = Color(0xFF501A00)

/* ======================= Drawing ======================= */

fun DrawScope.drawDialGlass() {
    drawRect(Brush.verticalGradient(0f to Color(0xFFFFCF96), 0.55f to Color(0xFFF7A35A), 1f to Color(0xFFE07D3C)))
    // Darker towards the rims, as if lit from behind.
    val rim = DialShade.copy(alpha = 0.35f)
    val clear = DialShade.copy(alpha = 0f)
    drawRect(Brush.verticalGradient(0f to rim, 0.12f to clear, 0.85f to clear, 1f to rim))
    drawRect(Brush.horizontalGradient(0f to rim, 0.03f to clear, 0.97f to clear, 1f to rim))
}

/** The red needle at [x], from a little above the glass down to [bottom]. */
fun DrawScope.drawNeedle(x: Float, bottom: Dp) {
    val top = -8.dp.toPx()
    val height = bottom.toPx() - top
    val glow = 11.dp.toPx()
    val light = Color(0xFFFF3B1F)
    drawRect(
        Brush.horizontalGradient(
            0f to light.copy(alpha = 0f), 0.5f to light.copy(alpha = 0.5f), 1f to light.copy(alpha = 0f),
            startX = x - glow, endX = x + glow
        ),
        topLeft = Offset(x - glow, top), size = Size(glow * 2, height)
    )
    drawRect(Color(0xFFC3180C), topLeft = Offset(x - 1.5.dp.toPx(), top), size = Size(3.dp.toPx(), height))
}

fun DrawScope.drawTick(x: Float, long: Boolean) {
    val w = if (long) 2.dp.toPx() else 1.3.dp.toPx()
    drawRect(DialInk, topLeft = Offset(x - w / 2, 0f), size = Size(w, (if (long) 18.dp else 10.dp).toPx()))
}

/** Lettering printed on the glass, centred on [x] and [y]. Sized in dp: it is part of the picture. */
private fun DrawScope.printed(
    measurer: TextMeasurer, text: String, x: Float, y: Float, size: Dp,
    color: Color = DialInk, keepInside: Boolean = false
) {
    val laid = measurer.measure(
        text,
        TextStyle(fontFamily = BarlowCondensed, fontWeight = FontWeight.Bold, fontSize = size.toSp())
    )
    var left = x - laid.size.width / 2f
    if (keepInside) {
        val edge = 10.dp.toPx()
        left = left.coerceIn(edge, maxOf(edge, this.size.width - edge - laid.size.width))
    }
    drawText(laid, color = color, topLeft = Offset(left, y - laid.size.height / 2f))
}

/* ======================= Place in an episode or song ======================= */

/**
 * The spot being looked for on a [SeekDial], while it is being turned and until the player has
 * caught up with it. Null means the dial simply follows the player.
 */
private class SeekHold(private val scope: CoroutineScope, private val seek: (Long) -> Unit) {
    var ms by mutableStateOf<Long?>(null)
        private set
    private var job: Job? = null

    fun grab(from: Long) {
        job?.cancel()
        ms = ms ?: from
    }

    fun move(byMs: Long, from: Long, end: Long) {
        ms = ((ms ?: from) + byMs).coerceIn(0L, end)
    }

    /** Lets the dial run on a little after a quick flick, then plays from where it stops. */
    fun release(msPerSec: Float, end: Long) {
        val from = ms ?: return
        val to = (from + (msPerSec * 0.25f).toLong()).coerceIn(0L, end)
        job?.cancel()
        job = scope.launch {
            if (abs(to - from) > 2_000L) {
                animate(from.toFloat(), to.toFloat(), animationSpec = tween(350, easing = LinearOutSlowInEasing)) { v, _ ->
                    ms = v.toLong()
                }
            }
            play()
        }
    }

    fun playAfter(waitMs: Long) {
        job?.cancel()
        job = scope.launch {
            delay(waitMs)
            play()
        }
    }

    private suspend fun play() {
        ms?.let(seek)
        delay(900)   // the player reports its place twice a second
        ms = null
    }
}

/**
 * The place in what's playing. The needle stands still and the scale runs under it. Drag it, tap
 * a spot, or use left and right on a remote. With an unknown length (a live show) it only shows
 * the time played.
 */
@Composable
fun SeekDial(positionMs: Long, durationMs: Long, onSeek: (Long) -> Unit, modifier: Modifier = Modifier) {
    val isTv = LocalIsTv.current
    val measurer = rememberTextMeasurer(cacheSize = 32)
    val scope = rememberCoroutineScope()
    val seek by rememberUpdatedState(onSeek)
    val position by rememberUpdatedState(positionMs)
    val hold = remember(scope) { SeekHold(scope) { seek(it) } }
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()

    val canSeek = durationMs > 0
    val end by rememberUpdatedState((durationMs - 1_000L).coerceAtLeast(0L))
    val stepMs = dialStepMin(durationMs) * 60_000L
    val pxPerMs = with(LocalDensity.current) { 86.dp.toPx() } / stepMs
    val shown = hold.ms ?: positionMs

    Canvas(
        modifier.fillMaxWidth().height(86.dp)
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
                        hold.move(way * dialNudgeMs(ev.nativeKeyEvent.repeatCount), position, end)
                        hold.playAfter(500)
                    }
                    true
                }
            }
            .focusable(enabled = isTv && canSeek, interactionSource = source)
            .pointerInput(canSeek, pxPerMs) {
                if (canSeek) detectTapGestures { spot ->
                    hold.move(((spot.x - size.width / 2f) / pxPerMs).toLong(), position, end)
                    hold.playAfter(0)
                }
            }
            .draggable(
                rememberDraggableState { dx -> hold.move((-dx / pxPerMs).toLong(), position, end) },
                Orientation.Horizontal,
                enabled = canSeek,
                onDragStarted = { hold.grab(position) },
                onDragStopped = { velocity -> hold.release(-velocity / pxPerMs, end) }
            )
    ) {
        drawDialGlass()
        val mid = size.width / 2f
        val y = 54.dp.toPx()
        if (canSeek) {
            val minor = stepMs / 5
            val reach = (mid / pxPerMs).toLong() + stepMs
            var t = ((shown - reach).coerceAtLeast(0L) / minor) * minor
            val stop = (shown + reach).coerceAtMost(durationMs)
            while (t <= stop) {
                val x = mid + (t - shown) * pxPerMs
                val numbered = t % stepMs == 0L
                drawTick(x, numbered)
                // Numbers make way for the time in the middle.
                val fade = ((abs(x - mid) - 58.dp.toPx()) / 20.dp.toPx()).coerceIn(0f, 1f)
                if (numbered && fade > 0f) printed(
                    measurer, dialLabel((t / 60_000L).toInt()), x, y, 23.dp, DialInk.copy(alpha = fade)
                )
                t += minor
            }
        }
        printed(measurer, Format.clock(shown), mid, y, 34.dp, DialRed)
        drawNeedle(mid, 28.dp)
        if (isTv && focused) {
            val w = 3.dp.toPx()
            drawRect(WarmText, topLeft = Offset(w / 2, w / 2), size = Size(size.width - w, size.height - w), style = Stroke(w))
        }
    }
}

/** How far along an episode is, from start to end. Only shows it; it can't be turned. */
@Composable
fun ProgressDial(positionMs: Long, durationMs: Long, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer(cacheSize = 8)
    Canvas(modifier.fillMaxWidth().height(56.dp)) {
        drawDialGlass()
        val pad = 12.dp.toPx()
        val span = size.width - pad * 2
        for (i in 0..40) drawTick(pad + span * i / 40f, i % 5 == 0)
        for (i in 0..4) printed(
            measurer, dialLabel((durationMs * i / 4 / 60_000L).toInt()),
            pad + span * i / 4f, 38.dp.toPx(), 20.dp, keepInside = true
        )
        drawNeedle(pad + span * (positionMs.toFloat() / durationMs.coerceAtLeast(1L)).coerceIn(0f, 1f), 24.dp)
    }
}

/* ======================= Radio ======================= */

private const val FM_FROM = 87f
private const val FM_TO = 109f
private const val AM_FROM = 500f
private const val AM_TO = 1740f

/**
 * A radio dial tuned to a station, with its frequency and name on the glass. A station that is
 * only on the internet has no frequency; its dial has no numbers and the needle rests in the middle.
 */
@Composable
fun StationDial(
    name: String,
    detail: String,
    freq: RadioFreq?,
    modifier: Modifier = Modifier,
    trailing: @Composable () -> Unit = {}
) {
    val measurer = rememberTextMeasurer(cacheSize = 12)
    val margin = pageMargin()
    val spot = when {
        freq == null -> 0.5f
        freq.fm -> (freq.value - FM_FROM) / (FM_TO - FM_FROM)
        else -> (freq.value - AM_FROM) / (AM_TO - AM_FROM)
    }
    val needle = animateFloatAsState(spot, spring(dampingRatio = 0.7f, stiffness = 90f), label = "needle")

    Column(
        modifier.fillMaxWidth().drawBehind {
            drawDialGlass()
            val y = 36.dp.toPx()
            if (freq?.fm == false) {
                for (khz in 540..1700 step 40) {
                    val x = size.width * (khz - AM_FROM) / (AM_TO - AM_FROM)
                    val numbered = (khz - 540) % 200 == 0
                    drawTick(x, numbered)
                    if (numbered) printed(measurer, "$khz", x, y, 19.dp)
                }
            } else {
                for (half in 175..216) {   // every half MHz, 87.5 to 108
                    val x = size.width * (half / 2f - FM_FROM) / (FM_TO - FM_FROM)
                    val numbered = half % 8 == 0
                    drawTick(x, numbered)
                    if (numbered && freq != null) printed(measurer, "${half / 2}", x, y, 19.dp)
                }
            }
            drawNeedle(size.width * needle.value, 26.dp)
        }
    ) {
        Spacer(Modifier.height(50.dp))
        Row(
            Modifier.fillMaxWidth().padding(start = margin, end = margin, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (freq != null) {
                Text(freq.text, style = MaterialTheme.typography.displayLarge, color = DialInk, maxLines = 1)
                Spacer(Modifier.width(14.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    name,
                    style = if (freq != null) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineMedium,
                    color = DialInk, maxLines = 2, overflow = TextOverflow.Ellipsis
                )
                if (detail.isNotBlank()) Text(
                    detail, style = MaterialTheme.typography.bodySmall,
                    color = DialInk, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
            trailing()
        }
    }
}
