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
 */
internal class DragCtl(val from: Int?, val ghost: DragSnap?, val onMove: (Float, Float) -> Unit, val onEnd: () -> Unit)

/**
 * A drag that starts on the base of the model `ctl().from` moves a ghost base; any other touch is left alone, so panning, pinching and tapping work as
 * before. `toTable` turns a screen point into a table point in inches (null off the table); `baseAt` says whether a table point lies on that base.
 * Place this pointer input after the pan and zoom one in the modifier chain: it then sees each move first and consumes it, which stops the pan.
 */
internal suspend fun PointerInputScope.dragGhost(ctl: () -> DragCtl?, toTable: (Offset) -> Offset?, baseAt: (Int, Offset) -> Boolean) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val c = ctl() ?: return@awaitEachGesture
        val id = c.from ?: return@awaitEachGesture
        val start = toTable(down.position) ?: return@awaitEachGesture
        if (!baseAt(id, start)) return@awaitEachGesture
        val moved = awaitTouchSlopOrCancellation(down.id) { change, _ -> change.consume() } ?: return@awaitEachGesture
        toTable(moved.position)?.let { c.onMove(it.x, it.y) }
        drag(moved.id) { change ->
            toTable(change.position)?.let { ctl()?.onMove(it.x, it.y) }
            change.consume()
        }
        ctl()?.onEnd()
    }
}
