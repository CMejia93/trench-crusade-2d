package tc.app

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.isTertiaryPressed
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
    val startOk: ((Offset) -> Boolean)? = null, val onCancel: () -> Unit = onEnd,
    /** MOVE-14: the ghost whose base is under a table point (its index and its own point), and what the drag that now starts carries: that ghost, or null for the model. */
    val ghostAt: (Offset) -> Pair<Int, Offset>? = { null }, val onGrab: (Int?) -> Unit = {},
    /** APP-190: the measuring tape is on: a drag that starts anywhere lays it, and carries nothing. */
    val tape: TapeDrag? = null)

/** APP-190: where a drag of the tape starts and where it is now: a table point in inches and the model whose standing picture is there (3D). */
internal class TapeDrag(val onStart: (Offset, Int?) -> Unit, val onMove: (Offset, Int?) -> Unit)

/**
 * A drag that starts on the base of the model `ctl().from` (anywhere, while it is held) moves a ghost base; any other touch is left alone, so panning,
 * pinching and tapping work as before. A tap is never consumed here: picking the model up and putting it down by taps is the screen's tap handler.
 * While the model is held or being deployed, a second finger before the drag starts leaves the touch to the pinch.
 * `figureAt` (3D): the ghost whose standing picture is under a screen point; `modelAt` (3D): the model whose is (APP-190). `toTable` turns a screen point into a table point in inches (null off the table); `baseAt` says whether a table point lies on that base.
 * Place this pointer input after the pan and zoom one in the modifier chain: it then sees each move first and consumes it, which stops the pan.
 */
internal suspend fun PointerInputScope.dragGhost(ctl: () -> DragCtl?, toTable: (Offset) -> Offset?, figureAt: (Offset) -> Pair<Int, Offset>? = { null }, modelAt: (Offset) -> Int? = { null }, baseAt: (Int, Offset) -> Boolean) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        if (currentEvent.buttons.isSecondaryPressed || currentEvent.buttons.isTertiaryPressed) return@awaitEachGesture   // APP-119: those pan
        val c = ctl() ?: return@awaitEachGesture
        val tape = c.tape
        if (tape != null) {
            val from = toTable(down.position) ?: return@awaitEachGesture; val model = modelAt(down.position)
            // a second finger before the drag starts leaves the touch to the pinch
            val first = awaitTouchSlopOrCancellation(down.id) { change, _ -> if (currentEvent.changes.count { it.pressed } == 1) change.consume() } ?: return@awaitEachGesture
            tape.onStart(from, model)
            toTable(first.position)?.let { tape.onMove(it, modelAt(first.position)) }
            drag(first.id) { change -> toTable(change.position)?.let { tape.onMove(it, modelAt(change.position)) }; change.consume() }
            return@awaitEachGesture
        }
        val id = c.from ?: return@awaitEachGesture
        val start = toTable(down.position) ?: return@awaitEachGesture
        // MOVE-14: a ghost is carried by the point it was taken at, so it does not jump to the finger
        val taken = c.ghostAt(start) ?: figureAt(down.position)
        val off = taken?.let { it.second - start } ?: Offset.Zero
        if (taken == null && !c.held && !(c.startOk?.invoke(start) ?: baseAt(id, start))) return@awaitEachGesture
        val moved = awaitTouchSlopOrCancellation(down.id) { change, _ ->
            if (taken != null || (!c.held && c.startOk == null) || currentEvent.changes.count { it.pressed } == 1) change.consume()
        } ?: return@awaitEachGesture
        c.onGrab(taken?.first)
        toTable(moved.position)?.let { c.onMove(it.x + off.x, it.y + off.y) }
        val lifted = drag(moved.id) { change ->
            toTable(change.position)?.let { ctl()?.onMove(it.x + off.x, it.y + off.y) }
            change.consume()
        }
        ctl()?.let { if (lifted) it.onEnd() else it.onCancel() }
    }
}
