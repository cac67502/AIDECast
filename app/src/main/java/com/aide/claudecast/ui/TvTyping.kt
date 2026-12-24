package com.aide.claudecast.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreInterceptKeyBeforeSoftKeyboard
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.SoftwareKeyboardController
import com.aide.claudecast.TvMode
import kotlinx.coroutines.delay

/**
 * Search boxes on a TV, where everything is done with the remote:
 * - landing on the box doesn't open the keyboard, only OK does, so Up and Down can pass it;
 * - after a search the remote moves to the first result (see [TvJumpToResults]);
 * - Back while typing closes the keyboard and leaves the box, but stays on the page.
 *
 * On a phone [readOnly] is always false and nothing changes.
 */
class TvTyping(
    val isTv: Boolean,
    private val keyboard: SoftwareKeyboardController?,
    private val focus: FocusManager
) {
    var editing by mutableStateOf(!isTv)
        internal set
    val readOnly: Boolean get() = isTv && !editing

    /** Goes up by one each time a search is submitted on a TV. */
    internal var submitted by mutableIntStateOf(0)
        private set
    /** The remote is on the box itself, not on a button inside it. */
    internal var onBox = false
    /** OK went down on the box, so letting go of it should open the keyboard. */
    internal var okDown = false
    /** The keyboard has been opened since the page came up. */
    internal var used = false
    internal val firstResult = FocusRequester()

    /** Call when a search is submitted: closes the keyboard and frees the remote again. */
    fun finish() {
        if (!isTv) return
        stopEditing()
        submitted++
    }

    /** Back was pressed while typing. */
    internal fun leave() {
        stopEditing()
        moveOn()
    }

    /** Goes to whatever is below the box. */
    internal fun moveOn(): Boolean = focus.moveFocus(FocusDirection.Down)

    internal fun moveBack(): Boolean = focus.moveFocus(FocusDirection.Up)

    private fun stopEditing() {
        editing = false
        keyboard?.hide()
    }
}

@Composable
fun rememberTvTyping(): TvTyping {
    val isTv = TvMode.isTv(LocalContext.current)
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    return remember(isTv, keyboard, focus) { TvTyping(isTv, keyboard, focus) }
}

/** Put this on the text field. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun Modifier.tvTyping(t: TvTyping): Modifier {
    if (!t.isTv) return this
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(t.editing) { if (t.editing) keyboard?.show() }
    return this
        .onFocusChanged {
            t.onBox = it.isFocused
            if (!it.isFocused) {
                t.editing = false
                t.okDown = false
            }
        }
        // Before the keyboard sees it: otherwise the first Back only closes the keyboard
        // and the second one leaves the page.
        .onPreInterceptKeyBeforeSoftKeyboard { ev ->
            if (t.editing && ev.key == Key.Back) {
                if (ev.type == KeyEventType.KeyUp) t.leave()
                true
            } else false
        }
        .onPreviewKeyEvent { ev ->
            val down = ev.type == KeyEventType.KeyDown
            when {
                !t.onBox -> false
                // The text field moves on by itself only for arrows that come straight from the
                // remote. Arrows passed on by the on-screen keyboard would be swallowed.
                ev.key == Key.DirectionDown -> down && t.moveOn()
                ev.key == Key.DirectionUp -> down && t.moveBack()
                t.editing -> false
                ev.key == Key.DirectionCenter || ev.key == Key.Enter || ev.key == Key.NumPadEnter -> {
                    // Only a whole press counts. The key that submits a search on the keyboard can be
                    // let go after the keyboard has closed, and must not open it again.
                    if (!down && t.okDown) {
                        t.editing = true
                        t.used = true
                    }
                    t.okDown = down
                    true
                }
                else -> false
            }
        }
}

/** Put this on the first result, before its clickable. */
fun Modifier.tvFirstResult(t: TvTyping): Modifier =
    if (t.isTv) this.focusRequester(t.firstResult) else this

/**
 * After a search on a TV, waits for [awaitResults] and moves the remote to the first result.
 * [awaitResults] returns false when nothing was found; the remote then goes just below the box.
 * If the remote was moved away in the meantime, it is left alone.
 */
@Composable
fun TvJumpToResults(t: TvTyping, awaitResults: suspend () -> Boolean) {
    LaunchedEffect(t.submitted) {
        if (t.submitted == 0) return@LaunchedEffect
        // Let go of the key first, or its release would land on the result and play it.
        delay(300)
        val found = awaitResults()
        if (found) {
            // The new rows need a frame or two to appear before they can be selected.
            repeat(2) { withFrameNanos { } }
            repeat(20) {
                if (!t.onBox) return@LaunchedEffect
                runCatching { t.firstResult.requestFocus() }
                withFrameNanos { }
            }
        }
        if (t.onBox) t.moveOn()
    }
}
