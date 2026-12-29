package tc.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import tc.engine.play.ScreenRect
import tc.engine.sim.Pos

/** APP-214: the room round a model's middle on the screen that the marks leave free. */
private const val PICK_CLEAR = 20.0
/** APP-214: how long the map has to rest before the marks come back. */
private const val PICK_SETTLE_MS = 150L

/** APP-214: true in [onDrag] while a finger (or the mouse button) drags over this piece. It takes nothing from the pieces inside. */
internal fun Modifier.watchDrag(onDrag: (Boolean) -> Unit): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        var first = awaitPointerEvent(PointerEventPass.Initial)
        while (first.changes.none { it.pressed }) first = awaitPointerEvent(PointerEventPass.Initial)   // any button of a mouse (APP-275)
        val down = first.changes.first { it.pressed }
        try {
            do {
                val e = awaitPointerEvent(PointerEventPass.Initial)
                if (e.changes.any { (it.position - down.position).getDistance() > viewConfiguration.touchSlop }) onDrag(true)
            } while (e.changes.any { it.pressed })
        } finally { onDrag(false) }
    }
}

/** APP-214: the model after [current] in [order] ([step] 1) or before it (-1), round and round; with none chosen the first or the last. */
internal fun pickStep(order: List<Int>, current: Int?, step: Int): Int? {
    if (order.isEmpty()) return null
    val i = order.indexOf(current)
    return if (i < 0) (if (step > 0) order.first() else order.last()) else order[(i + step).mod(order.size)]
}

private data class PickLook(val moving: Boolean, val at: ScreenRect?)

/**
 * APP-214: where the mark under [what] stands once the map is still ([HudLayout.underMark]), null while the camera moves or it is off the map.
 * [points]: its place in the board's pixels, null before the board is laid out.
 */
@Composable
private fun restingMark(focus: FocusCtl, what: Any, w: Dp, h: Dp, panels: (Dp, Dp) -> List<ScreenRect>, points: () -> List<Pair<Float, Float>>?): ScreenRect? {
    val density = LocalDensity.current
    val latestPanels by rememberUpdatedState(panels)
    val latestPoints by rememberUpdatedState(points)
    var shown by remember(what) { mutableStateOf<ScreenRect?>(null) }
    LaunchedEffect(focus, what, w, h) {
        snapshotFlow {
            focus.laid   // read: the board has been laid out again
            val places = latestPoints()
            val unit = places?.let { list -> ScreenRect.around(list.map { with(density) { it.first.toDp().value.toDouble() to it.second.toDp().value.toDouble() } }, PICK_CLEAR) }
            val at = unit?.let { HudLayout.underMark(it, w, h, latestPanels(w, h)) }
            PickLook(focus.moving?.invoke() == true, at)
        }.collectLatest { look ->
            if (look.moving) { shown = null; return@collectLatest }
            if (shown != look.at) shown = null
            delay(PICK_SETTLE_MS)
            shown = look.at
        }
    }
    return shown
}

private fun Modifier.at(r: ScreenRect) = offset(r.left.dp, r.top.dp).size(r.width.dp, r.height.dp)

/** The button under what it acts on, inside its touch box [r]. */
@Composable
private fun UnderMark(r: ScreenRect, tag: String, text: String, edge: Color, onTap: () -> Unit) =
    Box(Modifier.at(r).testTag(tag).clickable { onTap() }, contentAlignment = Alignment.Center) {
        val shape = RoundedCornerShape(17.dp)
        Box(Modifier.width((r.width - 6).dp).height(34.dp).clip(shape).background(P.iron.copy(alpha = 0.94f)).border(1.dp, edge, shape).padding(horizontal = 6.dp), contentAlignment = Alignment.Center) {
            Text(text, color = P.bone, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }

/** APP-216: 🎯 Fire under the point [spot] aimed at on the table; [sin]: the Sin Markers it costs, 0 for none. */
@Composable
internal fun FireMark(focus: FocusCtl, spot: Pos, sin: Int, dragging: Boolean, panels: (Dp, Dp) -> List<ScreenRect>, onFire: () -> Unit, modifier: Modifier = Modifier) = BoxWithConstraints(modifier) {
    val at = restingMark(focus, spot, maxWidth, maxHeight, panels) { focus.spot?.let { f -> listOfNotNull(f(spot)) } }.takeIf { !dragging } ?: return@BoxWithConstraints
    UnderMark(at, "fire.table", fireText(sin), P.gold, onTap = onFire)
}
