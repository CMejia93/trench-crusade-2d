package tc.app

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerInputScope
import tc.engine.play.DragSnap

/**
 * Dragging a ghost base (docs/tabletop-movement-v1.1.md, decision 7): the active model `from` may be dragged; `ghost` is where its base would settle
 * (the engine's [tc.engine.play.InteractiveSession.dragTo]); `onMove` gets the finger's table point in inches, `onEnd` the lift.
 * `held`: the model was picked up with a tap (lift-to-move, MOVE-1), so a drag that starts anywhere on the table carries it, not only one on its base.
 * `startOk`: set while the model is being deployed (APP-57). It has no place on the table yet, so the drag starts where this says (a table point), not on
 * its base, and there is no tape or ruler. `onCancel` is called instead of `onEnd` when the system takes the touch away.
 */
internal class DragCtl(val from: Int?, val ghost: DragSnap?, val onMove: (Float, Float) -> Unit, val onEnd: () -> Unit, val held: Boolean = false,
    val startOk: ((Offset) -> Boolean)? = null, val onCancel: () -> Unit = onEnd)

/**
 * A drag that starts on the base of the model `ctl().from` (anywhere, while it is held) moves a ghost base; any other touch is left alone, so panning,
 * pinching and tapping work as before. A tap is never consumed here: picking the model up and putting it down by taps is the screen's tap handler.
 * While the model is held or being deployed, a second finger before the drag starts leaves the touch to the pinch.
 * `toTable` turns a screen point into a table point in inches (null off the table); `baseAt` says whether a table point lies on that base.
 * Place this pointer input after the pan and zoom one in the modifier chain: it then sees each move first and consumes it, which stops the pan.
 */
internal suspend fun PointerInputScope.dragGhost(ctl: () -> DragCtl?, toTable: (Offset) -> Offset?, baseAt: (Int, Offset) -> Boolean) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val c = ctl() ?: return@awaitEachGesture
        val id = c.from ?: return@awaitEachGesture
        val start = toTable(down.position) ?: return@awaitEachGesture
        if (!c.held && !(c.startOk?.invoke(start) ?: baseAt(id, start))) return@awaitEachGesture
        val moved = awaitTouchSlopOrCancellation(down.id) { change, _ ->
            if ((!c.held && c.startOk == null) || currentEvent.changes.count { it.pressed } == 1) change.consume()
        } ?: return@awaitEachGesture
        toTable(moved.position)?.let { c.onMove(it.x, it.y) }
        val lifted = drag(moved.id) { change ->
            toTable(change.position)?.let { ctl()?.onMove(it.x, it.y) }
            change.consume()
        }
        ctl()?.let { if (lifted) it.onEnd() else it.onCancel() }
    }
}
