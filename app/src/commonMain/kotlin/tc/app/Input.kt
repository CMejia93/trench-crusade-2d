package tc.app

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.isTertiaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChangeIgnoreConsumed
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import kotlinx.coroutines.delay

/*
 * APP-119: mouse and keyboard (docs/plans/2026-12-18-app-116-web-port.md, decision 6), in shared code so an Android tablet with a mouse or a
 * keyboard gets them too: the action bar's keys, 1 to 9 for the choices of a prompt, right click or Esc to cancel, the wheel to zoom, a right or
 * middle drag to pan, hover to preview, and a rule's or item's card after the pointer rests on it.
 */

/** What a key asks for on the match screen. [CHOICE] carries its number (1 to 9) in [KeyCommand.n]. */
internal enum class Cmd { MOVE, DASH, RETREAT, SHOOT, FIGHT, CHARGE, ACT, INFO, END, NEXT, CHOICE, SKIP, UNDO, CANCEL, CONFIRM, HIGHER, LOWER, LOOK }

internal data class KeyCommand(val cmd: Cmd, val n: Int = 0)

private val DIGITS = listOf(Key.One, Key.Two, Key.Three, Key.Four, Key.Five, Key.Six, Key.Seven, Key.Eight, Key.Nine)
private val PAD = listOf(Key.NumPad1, Key.NumPad2, Key.NumPad3, Key.NumPad4, Key.NumPad5, Key.NumPad6, Key.NumPad7, Key.NumPad8, Key.NumPad9)

internal fun keyCommand(key: Key): KeyCommand? = when (key) {
    Key.M -> KeyCommand(Cmd.MOVE)
    Key.D -> KeyCommand(Cmd.DASH)
    Key.R -> KeyCommand(Cmd.RETREAT)
    Key.S -> KeyCommand(Cmd.SHOOT)
    Key.F -> KeyCommand(Cmd.FIGHT)
    Key.C -> KeyCommand(Cmd.CHARGE)
    Key.A -> KeyCommand(Cmd.ACT)
    Key.I -> KeyCommand(Cmd.INFO)
    Key.E -> KeyCommand(Cmd.END)
    Key.V -> KeyCommand(Cmd.LOOK)
    Key.Tab -> KeyCommand(Cmd.NEXT)
    Key.Spacebar -> KeyCommand(Cmd.SKIP)
    Key.Z -> KeyCommand(Cmd.UNDO)
    Key.Escape -> KeyCommand(Cmd.CANCEL)
    Key.PageUp -> KeyCommand(Cmd.HIGHER)
    Key.PageDown -> KeyCommand(Cmd.LOWER)
    Key.Enter, Key.NumPadEnter -> KeyCommand(Cmd.CONFIRM)
    else -> (DIGITS.indexOf(key).takeIf { it >= 0 } ?: PAD.indexOf(key).takeIf { it >= 0 })?.let { KeyCommand(Cmd.CHOICE, it + 1) }
}

/** The letter shown on the action bar's button [id] ([BarButton.id]), or null. */
internal fun barKey(id: String): String? = when (id) {
    "info" -> "I"; "move" -> "M"; "charge" -> "C"; "retreat" -> "R"; "cast" -> "A"; "attacks" -> "S F"; "end" -> "E"; "activate" -> "↵"
    else -> null
}

/** True where the key letters and choice numbers are drawn (the wide PC layout with a keyboard). */
internal val LocalKeyHints = compositionLocalOf { false }

/** The choices of the prompt sheet now on screen, numbered top to bottom and then left to right, for the keys 1 to 9. */
internal class ChoiceKeys {
    class Entry {
        var enabled = true
        var at = Offset.Zero
        var run: () -> Unit = {}
    }

    private val entries = ArrayList<Entry>()
    var tick by mutableIntStateOf(0)
    fun add(e: Entry) { entries.add(e); tick++ }
    fun remove(e: Entry) { entries.remove(e); tick++ }
    private fun ordered() = entries.filter { it.enabled }.sortedWith(compareBy<Entry> { it.at.y }.thenBy { it.at.x })
    fun numberOf(e: Entry): Int = ordered().indexOf(e) + 1
    fun invoke(n: Int): Boolean = ordered().getOrNull(n - 1)?.let { it.run(); true } ?: false
}

/** Set round the prompt and spell sheets; elsewhere [choice] is a plain [clickable]. */
internal val LocalChoiceKeys = compositionLocalOf<ChoiceKeys?> { null }

/** [clickable] that is also one of the numbered choices while it is in a prompt sheet. */
internal fun Modifier.choice(enabled: Boolean = true, onClick: () -> Unit): Modifier = composed {
    val keys = LocalChoiceKeys.current
    if (keys == null) return@composed Modifier.clickable(enabled = enabled, onClick = onClick)
    val latest by rememberUpdatedState(onClick)
    val entry = remember { ChoiceKeys.Entry() }
    entry.enabled = enabled
    entry.run = { latest() }
    DisposableEffect(keys) { keys.add(entry); onDispose { keys.remove(entry) } }
    val hints = LocalKeyHints.current
    val pen = remember { TextPen(centred = false) }
    Modifier.onGloballyPositioned { val at = it.positionInRoot(); if (at != entry.at) { entry.at = at; keys.tick++ } }
        .clickable(enabled = enabled, onClick = onClick)
        .drawWithContent {
            drawContent()
            keys.tick
            val n = if (hints && entry.enabled) keys.numberOf(entry) else 0
            if (n in 1..9) {
                pen.textSize = 11.dp.toPx(); pen.color = 0xFFC9A227.toInt()
                drawPen(pen, "$n", size.width - 12.dp.toPx(), 13.dp.toPx())
            }
        }
}

/**
 * A right click (no drag) anywhere calls [onCancel]. Seen before the buttons and the map, and taken from them, so a right button never presses
 * anything; the map still reads it to pan ([mouseCamera]).
 */
internal fun Modifier.secondaryCancel(onCancel: () -> Unit): Modifier = composed {
    val latest by rememberUpdatedState(onCancel)
    Modifier.pointerInput(Unit) {
        awaitEachGesture {
            val first = awaitPointerEvent(PointerEventPass.Initial)
            val secondary = first.buttons.isSecondaryPressed
            if (first.type != PointerEventType.Press || !(secondary || first.buttons.isTertiaryPressed)) return@awaitEachGesture
            var moved = Offset.Zero
            first.changes.forEach { it.consume() }
            do {
                val e = awaitPointerEvent(PointerEventPass.Initial)
                e.changes.forEach { moved += it.positionChangeIgnoreConsumed(); it.consume() }
            } while (e.changes.any { it.pressed })
            if (secondary && moved.getDistance() <= viewConfiguration.touchSlop) latest()
        }
    }
}

/**
 * The mouse on a table: the wheel zooms round the pointer ([onZoom] with the factor), a right or middle drag pans ([onPan], in pixels), and
 * [onHover] gets the pointer's place while no button is down, then null when it leaves. Touch is left alone.
 */
internal fun Modifier.mouseCamera(key: Any?, onZoom: (Float, Offset) -> Unit, onPan: (Offset) -> Unit, onHover: (Offset?) -> Unit): Modifier = composed {
    val zoom by rememberUpdatedState(onZoom)
    val pan by rememberUpdatedState(onPan)
    val hover by rememberUpdatedState(onHover)
    Modifier.pointerInput(key) {
        awaitPointerEventScope {
            while (true) {
                val e = awaitPointerEvent(PointerEventPass.Initial)
                val c = e.changes.firstOrNull() ?: continue
                when {
                    e.type == PointerEventType.Scroll -> {
                        val dy = c.scrollDelta.y
                        if (dy != 0f) zoom(if (dy < 0) WHEEL_STEP else 1f / WHEEL_STEP, c.position)
                        e.changes.forEach { it.consume() }
                    }
                    e.type == PointerEventType.Exit -> hover(null)
                    e.buttons.isSecondaryPressed || e.buttons.isTertiaryPressed -> {
                        if (e.type == PointerEventType.Move) pan(c.positionChangeIgnoreConsumed())
                    }
                    c.type == PointerType.Mouse && !c.pressed && (e.type == PointerEventType.Move || e.type == PointerEventType.Enter) -> hover(c.position)
                }
            }
        }
    }
}

private const val WHEEL_STEP = 1.15f

/** APP-274: a one-line field: Enter confirms it, the first Esc only leaves it. [auto]: it takes the focus as it opens (a dialog on a PC). */
@Composable
internal fun Modifier.field(auto: Boolean = false, onEnter: () -> Unit): Modifier {
    val focus = LocalFocusManager.current
    val asked = remember { FocusRequester() }
    if (auto && hasKeyboard()) LaunchedEffect(Unit) { runCatching { asked.requestFocus() } }
    return onPreviewKeyEvent { e ->
        val enter = e.key == Key.Enter || e.key == Key.NumPadEnter
        if (!enter && e.key != Key.Escape) return@onPreviewKeyEvent false
        if (e.type == KeyEventType.KeyDown) { if (enter) onEnter() else focus.clearFocus() }
        true
    }.focusRequester(asked)
}

/** APP-274: a plain wheel scrolls a sideways row while it can still move that way; after that it goes on to what is behind. */
internal fun Modifier.wheelAcross(state: ScrollableState): Modifier = pointerInput(state) {
    awaitPointerEventScope {
        while (true) {
            val e = awaitPointerEvent()
            if (e.type != PointerEventType.Scroll) continue
            val c = e.changes.firstOrNull() ?: continue
            val dy = c.scrollDelta.y
            if (c.isConsumed || dy == 0f || !(if (dy > 0) state.canScrollForward else state.canScrollBackward)) continue
            state.dispatchRawDelta(dy.coerceIn(-1f, 1f) * WHEEL_ROW.toPx())
            c.consume()
        }
    }
}

private val WHEEL_ROW = 64.dp

/** A row that scrolls sideways, by a finger and by the wheel. */
internal fun Modifier.scrollAcross(): Modifier = composed { val s = rememberScrollState(); wheelAcross(s).horizontalScroll(s) }

/** How long the pointer rests on a rule or an item before its card shows. */
internal const val HOVER_CARD_MS = 400L

/** [content] with [card] shown under it once the mouse has rested on it for [HOVER_CARD_MS]; touch never shows it. */
@Composable
internal fun HoverCard(card: @Composable () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    var over by remember { mutableStateOf(false) }
    var shown by remember { mutableStateOf(false) }
    var height by remember { mutableIntStateOf(0) }
    LaunchedEffect(over) { if (over) { delay(HOVER_CARD_MS); shown = true } else shown = false }
    Box(modifier.onSizeChanged { height = it.height }.pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val e = awaitPointerEvent()
                if (e.changes.firstOrNull()?.type != PointerType.Mouse) continue
                if (e.type == PointerEventType.Enter) over = true else if (e.type == PointerEventType.Exit || e.type == PointerEventType.Press) over = false
            }
        }
    }) {
        content()
        if (shown) Popup(offset = IntOffset(0, height), properties = PopupProperties(focusable = false)) {
            val shape = RoundedCornerShape(6.dp)
            Column(Modifier.widthIn(max = 320.dp).background(P.iron, shape).border(1.dp, P.gold, shape).padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { card() }
        }
    }
}

/** A keyboard is there to use (the web; an Android device with a hardware keyboard): the menu offers the Keys sheet. */
@Composable
internal expect fun hasKeyboard(): Boolean
