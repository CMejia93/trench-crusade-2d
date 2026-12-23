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
import androidx.compose.foundation.shape.CircleShape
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
import tc.engine.i18n.Tr
import tc.engine.play.ScreenRect

/** APP-214: the room round a model's middle on the screen that the marks leave free. */
private const val PICK_CLEAR = 20.0
/** APP-214: how long the map has to rest before the marks come back. */
private const val PICK_SETTLE_MS = 150L

/** APP-214: true in [onDrag] while a finger (or the mouse button) drags over this piece. It takes nothing from the pieces inside. */
internal fun Modifier.watchDrag(onDrag: (Boolean) -> Unit): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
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

private data class PickLook(val moving: Boolean, val off: Boolean, val at: PickMarksAt?)

/**
 * APP-214: ‹ and › at the two sides of the model about to be activated and ▶ Activate under it, over the table. They follow the model
 * ([FocusCtl.project]) and are gone while a finger [dragging] the map or the camera moves. [panels]: what they keep off, in dp of this box.
 * [onOff] is told whether the model is off the screen (the bar then offers ▶ Activate).
 */
@Composable
internal fun PickMarks(focus: FocusCtl, id: Int, arrows: Boolean, dragging: Boolean, panels: (Dp, Dp) -> List<ScreenRect>,
    onOff: (Boolean) -> Unit, onStep: (Int) -> Unit, onActivate: () -> Unit, modifier: Modifier = Modifier) = BoxWithConstraints(modifier) {
    val w = maxWidth; val h = maxHeight
    val density = LocalDensity.current
    val latestPanels by rememberUpdatedState(panels)
    val told by rememberUpdatedState(onOff)
    var shown by remember(id) { mutableStateOf<PickMarksAt?>(null) }
    LaunchedEffect(focus, id, arrows, w, h) {
        snapshotFlow {
            focus.laid   // read: the board has been laid out again
            val points = focus.project?.invoke(listOf(id))
            val unit = points?.let { list -> ScreenRect.around(list.map { with(density) { it.first.toDp().value.toDouble() to it.second.toDp().value.toDouble() } }, PICK_CLEAR) }
            val at = unit?.let { HudLayout.pickMarks(it, w, h, latestPanels(w, h), arrows) }
            PickLook(focus.moving?.invoke() == true, points != null && at == null, at)
        }.collectLatest { look ->
            if (look.moving) { shown = null; return@collectLatest }
            if (shown != look.at) shown = null
            delay(PICK_SETTLE_MS)
            shown = look.at; told(look.off)
        }
    }
    val at = shown.takeIf { !dragging } ?: return@BoxWithConstraints
    fun Modifier.at(r: ScreenRect) = offset(r.left.dp, r.top.dp).size(r.width.dp, r.height.dp)
    @Composable fun arrow(r: ScreenRect, tag: String, sign: String, step: Int) =
        Box(Modifier.at(r).testTag(tag).clickable { onStep(step) }, contentAlignment = Alignment.Center) {
            Box(Modifier.size(34.dp).clip(CircleShape).background(P.iron.copy(alpha = 0.9f)).border(1.dp, P.brass, CircleShape), contentAlignment = Alignment.Center) {
                Text(sign, color = P.bone, fontSize = 22.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold)
            }
        }
    at.prev?.let { arrow(it, "pick.prev", "‹", -1) }
    at.next?.let { arrow(it, "pick.next", "›", 1) }
    Box(Modifier.at(at.activate).testTag("pick.activate").clickable { onActivate() }, contentAlignment = Alignment.Center) {
        val shape = RoundedCornerShape(17.dp)
        Box(Modifier.testTag("pick.unit.$id").width((at.activate.width - 6).dp).height(34.dp).clip(shape).background(P.iron.copy(alpha = 0.94f)).border(1.dp, P.moss, shape).padding(horizontal = 6.dp), contentAlignment = Alignment.Center) {
            Text(Tr.t("ui.hud.activate"), color = P.bone, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}
