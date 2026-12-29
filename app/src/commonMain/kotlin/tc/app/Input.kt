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
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.pow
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
internal enum class Cmd {
    MOVE, RETREAT, FIGHT, CHARGE, ACT, INFO, END, NEXT, PREV, CHOICE, SKIP, UNDO, CANCEL, CONFIRM, HIGHER, LOWER, LOOK,
    // APP-275: the camera ([PAN]: W A S D, which go on while they are held) and the panels
    PAN, TURN_LEFT, TURN_RIGHT, ZOOM_IN, ZOOM_OUT, RESET, FIT, VIEW, TAPE, ROLLS, FORCES, PAUSE, KEYS,
}

/** APP-275: what goes on while its key is held down; every other key acts once a press. */
internal val REPEATS = setOf(Cmd.NEXT, Cmd.PREV, Cmd.HIGHER, Cmd.LOWER, Cmd.ZOOM_IN, Cmd.ZOOM_OUT)

internal data class KeyCommand(val cmd: Cmd, val n: Int = 0)

private val DIGITS = listOf(Key.One, Key.Two, Key.Three, Key.Four, Key.Five, Key.Six, Key.Seven, Key.Eight, Key.Nine)
private val PAD = listOf(Key.NumPad1, Key.NumPad2, Key.NumPad3, Key.NumPad4, Key.NumPad5, Key.NumPad6, Key.NumPad7, Key.NumPad8, Key.NumPad9)

internal fun keyCommand(e: KeyEvent): KeyCommand? = keyCommand(e.key, e.utf16CodePoint, e.isShiftPressed)

/** [typed]: the character the key gives (0: none): + - and 0 are elsewhere on other keyboards, so they go by it and not by the key's place. */
internal fun keyCommand(key: Key, typed: Int = 0, shift: Boolean = false): KeyCommand? = when (typed) {
    '+'.code -> KeyCommand(Cmd.ZOOM_IN)
    '-'.code -> KeyCommand(Cmd.ZOOM_OUT)
    '0'.code -> KeyCommand(Cmd.FIT)
    else -> placed(key, typed, shift)
}

private fun placed(key: Key, typed: Int, shift: Boolean): KeyCommand? = when (key) {
    Key.M -> KeyCommand(Cmd.MOVE)
    Key.R -> KeyCommand(Cmd.RETREAT)
    Key.F -> KeyCommand(Cmd.FIGHT)
    Key.C -> KeyCommand(Cmd.CHARGE)
    Key.G -> KeyCommand(Cmd.ACT)
    Key.I -> KeyCommand(Cmd.INFO)
    Key.Delete, Key.Backspace -> KeyCommand(Cmd.END)
    Key.W, Key.A, Key.S, Key.D -> KeyCommand(Cmd.PAN)
    Key.Q -> KeyCommand(Cmd.TURN_LEFT)
    Key.E -> KeyCommand(Cmd.TURN_RIGHT)
    Key.MoveHome -> KeyCommand(Cmd.RESET)
    Key.X -> KeyCommand(Cmd.VIEW)
    Key.T -> KeyCommand(Cmd.TAPE)
    Key.H -> KeyCommand(Cmd.ROLLS)
    Key.U -> KeyCommand(Cmd.FORCES)
    Key.P -> KeyCommand(Cmd.PAUSE)
    Key.K -> KeyCommand(Cmd.KEYS)
    Key.V -> KeyCommand(Cmd.LOOK)
    Key.Tab -> KeyCommand(if (shift) Cmd.PREV else Cmd.NEXT)
    Key.Spacebar -> KeyCommand(Cmd.SKIP)
    Key.Z -> KeyCommand(Cmd.UNDO)
    Key.Escape -> KeyCommand(Cmd.CANCEL)
    Key.PageUp -> KeyCommand(Cmd.HIGHER)
    Key.PageDown -> KeyCommand(Cmd.LOWER)
    Key.Enter, Key.NumPadEnter -> KeyCommand(Cmd.CONFIRM)
    // a key that tells no character
    Key.Plus, Key.NumPadAdd -> KeyCommand(Cmd.ZOOM_IN).takeIf { typed == 0 }
    Key.Minus, Key.NumPadSubtract -> KeyCommand(Cmd.ZOOM_OUT).takeIf { typed == 0 }
    Key.Zero, Key.NumPad0 -> KeyCommand(Cmd.FIT).takeIf { typed == 0 }
    else -> (DIGITS.indexOf(key).takeIf { it >= 0 } ?: PAD.indexOf(key).takeIf { it >= 0 })?.let { KeyCommand(Cmd.CHOICE, it + 1) }
}

/** The letter shown on the action bar's button [id] ([BarButton.id]), or null. */
internal fun barKey(id: String): String? = when (id) {
    "info" -> "I"; "move" -> "M"; "charge" -> "C"; "retreat" -> "R"; "cast" -> "G"; "attacks" -> "F"; "end" -> "Del"; "activate" -> "↵"
    else -> null
}

/**
 * APP-275: the keys held down now. [press] tells a new press from the repeats of a held key; W A S D (and Q and E in the Eye view) go on through [way] until
 * they are let go, or [clear] when the focus or the page is lost, since then nobody tells of it.
 */
internal class HeldKeys {
    private val down = HashSet<Key>()
    private val going = mutableStateListOf<Key>()
    fun press(key: Key): Boolean = down.add(key)
    fun go(key: Key) { if (key !in going) going.add(key) }
    fun release(key: Key) { down.remove(key); going.remove(key) }
    fun clear() { down.clear(); going.clear() }
    /** Which way they go: right and down the screen, -1 to 1 each. */
    fun way(): Offset {
        fun on(k: Key, or: Key = k) = if (k in going || or in going) 1f else 0f
        return Offset(on(Key.D, Key.E) - on(Key.A, Key.Q), on(Key.S) - on(Key.W))
    }
    /** Calls [step] at every frame while they are held, with how far to go: half the pane's width a second, so 1 is the whole width. */
    suspend fun eachFrame(step: suspend (Offset) -> Unit) = snapshotFlow { way() }.collectLatest { w ->
        if (w == Offset.Zero) return@collectLatest
        var last = withFrameNanos { it }
        while (true) { val now = withFrameNanos { it }; step(w * heldShare(now - last)); last = now }
    }
}

/** How much of the pane's width a key held for [nanos] moves the view; a long gap between two frames is no jump. */
internal fun heldShare(nanos: Long): Float = (nanos / 1e9f).coerceIn(0f, 0.25f) * HELD_WIDTHS
private const val HELD_WIDTHS = 0.5f

/** APP-275: how long after an animation, the dice or a wait Space accepts nothing: a press meant to skip must not confirm. */
internal const val ACCEPT_AFTER_MS = 300L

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
    if (keys == null) return@composed Modifier.hand(enabled).clickable(enabled = enabled, onClick = onClick)
    val latest by rememberUpdatedState(onClick)
    val entry = remember { ChoiceKeys.Entry() }
    entry.enabled = enabled
    entry.run = { latest() }
    DisposableEffect(keys) { keys.add(entry); onDispose { keys.remove(entry) } }
    val hints = LocalKeyHints.current
    val pen = remember { TextPen(centred = false) }
    Modifier.onGloballyPositioned { val at = it.positionInRoot(); if (at != entry.at) { entry.at = at; keys.tick++ } }
        .hand(enabled).clickable(enabled = enabled, onClick = onClick)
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
 * The mouse on a table: the wheel zooms round the pointer ([onZoom] with the factor, by how far it turned), a right or middle drag pans ([onPan], in pixels),
 * or the middle one turns where the table can be turned ([onTurn], one step to the right or the left each [TURN_DRAG]), and [onHover] gets the pointer's place while no button is down, then null when it leaves. Touch is left alone.
 */
internal fun Modifier.mouseCamera(key: Any?, onZoom: (Float, Offset) -> Unit, onPan: (Offset) -> Unit, onTurn: ((Int) -> Unit)? = null, onHover: (Offset?) -> Unit = {}): Modifier = composed {
    val zoom by rememberUpdatedState(onZoom)
    val pan by rememberUpdatedState(onPan)
    val turn by rememberUpdatedState(onTurn)
    val hover by rememberUpdatedState(onHover)
    Modifier.pointerInput(key) {
        awaitPointerEventScope {
            var turned = 0f
            while (true) {
                val e = awaitPointerEvent(PointerEventPass.Initial)
                val c = e.changes.firstOrNull() ?: continue
                when {
                    e.type == PointerEventType.Scroll -> {
                        val dy = c.scrollDelta.y
                        if (dy != 0f) zoom(wheelZoom(wheelNotches(dy), e.keyboardModifiers.isCtrlPressed), c.position)
                        e.changes.forEach { it.consume() }
                    }
                    e.type == PointerEventType.Exit -> hover(null)
                    e.buttons.isTertiaryPressed && !e.buttons.isSecondaryPressed && turn != null -> {
                        if (e.type == PointerEventType.Press) turned = 0f
                        turned += c.positionChangeIgnoreConsumed().x
                        val steps = (turned / TURN_DRAG.toPx()).toInt()
                        if (steps != 0) { turned -= steps * TURN_DRAG.toPx(); turn?.invoke(steps) }
                    }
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
private val TURN_DRAG = 80.dp

/**
 * APP-275: how much the wheel turned by [notches] (down is positive) zooms: many small steps of a trackpad come to the same as the notches they make up.
 * [pinch]: two fingers on a trackpad, which a browser tells as the wheel with Ctrl, in far smaller steps.
 */
internal fun wheelZoom(notches: Float, pinch: Boolean = false): Float = WHEEL_STEP.pow(-(if (pinch) notches * PINCH else notches).coerceIn(-2f, 2f))
private const val PINCH = 10f

/** The wheel's turn [dy], as this platform tells it, in notches. */
internal expect fun wheelNotches(dy: Float): Float

/** APP-275: the closed hand that holds what is dragged. */
internal expect val GRABBING: PointerIcon

/** APP-275: the mouse's hand on what can be clicked. */
internal fun Modifier.hand(enabled: Boolean = true): Modifier = if (enabled) pointerHoverIcon(PointerIcon.Hand) else this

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

/** [content] with [card] shown under it (over it where there is no room below) once the mouse has rested on it for [HOVER_CARD_MS]; touch never shows it. */
@Composable
internal fun HoverCard(card: @Composable () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    var over by remember { mutableStateOf(false) }
    var shown by remember { mutableStateOf(false) }
    val gap = with(LocalDensity.current) { 4.dp.roundToPx() }
    LaunchedEffect(over) { if (over) { delay(HOVER_CARD_MS); shown = true } else shown = false }
    Box(modifier.pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val e = awaitPointerEvent()
                if (e.changes.firstOrNull()?.type != PointerType.Mouse) continue
                if (e.type == PointerEventType.Enter) over = true else if (e.type == PointerEventType.Exit || e.type == PointerEventType.Press) over = false
            }
        }
    }) {
        content()
        if (shown) Popup(popupPositionProvider = remember(gap) { BesideIt(gap) }, properties = PopupProperties(focusable = false)) {
            val shape = RoundedCornerShape(6.dp)
            Column(Modifier.widthIn(max = 320.dp).background(P.iron, shape).border(1.dp, P.gold, shape).padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { card() }
        }
    }
}

/** APP-275: a card under what it is about, or over it where it does not fit below, and never on it. */
internal class BesideIt(private val gap: Int) : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
        val below = anchorBounds.bottom + gap
        return IntOffset(anchorBounds.left.coerceIn(0, maxOf(0, windowSize.width - popupContentSize.width)),
            if (below + popupContentSize.height <= windowSize.height) below else maxOf(0, anchorBounds.top - gap - popupContentSize.height))
    }
}

/** APP-275: the button [content] tells its [name] once the mouse rests on it, and its [key] where the keys are shown. */
@Composable
internal fun Tip(name: String, key: String? = null, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val shown = key?.takeIf { LocalKeyHints.current }
    HoverCard({
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(name, color = P.bone, fontSize = 12.sp)
            if (shown != null) Text(shown, color = P.gold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
    }, modifier, content)
}

/** A keyboard is there to use (the web; an Android device with a hardware keyboard): the menu offers the Keys sheet. */
@Composable
internal expect fun hasKeyboard(): Boolean
