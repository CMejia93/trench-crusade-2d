package tc.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import tc.engine.play.BaseSpot
import tc.engine.play.LevelLabels
import tc.engine.play.LevelTag
import tc.engine.play.GhostPaths
import tc.engine.play.ModelView
import tc.engine.play.PathView
import tc.engine.sim.Action
import tc.engine.sim.Board
import tc.engine.sim.Pos
import tc.engine.sim.Pt
import tc.engine.sim.Status
import tc.engine.sim.Terrain

/** APP-205: the numbers of the levels on the 2D map: one size on screen whatever the zoom, and clear of the bases. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class LevelDrawTest {
    /** A 3" platform three cells wide in the middle of a 9 x 9 table. */
    private val board = Board(9, 9, List(81) { Terrain.OPEN }, List(81) { if (it % 9 in 3..5 && it / 9 in 3..5) 3 else 0 })

    /** The pixels drawn, with cells of [c] pixels. */
    private fun drawn(c: Float, bases: List<BaseSpot> = emptyList()): List<Offset> {
        val n = (9 * c).toInt(); val bmp = ImageBitmap(n, n)
        CanvasDrawScope().draw(Density(2f), LayoutDirection.Ltr, Canvas(bmp), Size(n.toFloat(), n.toFloat())) { LevelTags(LevelLabels.levels(board, 1)).draw(this, Offset.Zero, c, bases) }
        val px = IntArray(n * n); bmp.readPixels(px)
        return px.indices.filter { px[it] != 0 }.map { Offset((it % n).toFloat(), (it / n).toFloat()) }
    }
    private fun size(p: List<Offset>) = (p.maxOf { it.x } - p.minOf { it.x }) to (p.maxOf { it.y } - p.minOf { it.y })
    private fun middle(p: List<Offset>, c: Float) = Offset((p.maxOf { it.x } + p.minOf { it.x }) / 2 / c, (p.maxOf { it.y } + p.minOf { it.y }) / 2 / c)

    @Test fun theNumberHasOneSizeAtEveryZoom() {
        val far = drawn(20f); val near = drawn(80f)
        val (fw, fh) = size(far); val (nw, nh) = size(near)
        assertEquals(fw, nw, 1f); assertEquals(fh, nh, 1f)
        assertTrue("11 sp and its tag: $fh", fh in 22f..36f)
        for ((p, c) in listOf(far to 20f, near to 80f)) assertEquals("in the middle of the platform", 0f, (middle(p, c) - Offset(4.5f, 4.5f)).getDistance(), 0.1f)
    }

    @Test fun aBaseOnItsPlaceMovesItInsideTheLevel() {
        val at = middle(drawn(80f, listOf(BaseSpot(4.5f, 4.5f, 0.5f))), 80f)
        assertTrue("$at", (at - Offset(4.5f, 4.5f)).getDistance() > 0.9f && at.x in 3f..6f && at.y in 3f..6f)
    }

    // ---------- APP-231: a path being laid ----------
    private val model = ModelView(0, 'x', "a", true, Pos(1, 7), Status.ACTIVE, 0, 6, false, 0, baseMm = 25, atX = 1.5f, atY = 7.5f)
    private val paths = GhostPaths({ p, dash -> PathView(p, p.map { false }, listOf(Pt(150, 750)) + p, p.map { 100 }, 460, 800, emptyList(), emptyList(), dash, Action.Move(p.last().cell, p.last(), p.dropLast(1)), true) }, { _, _ -> emptyList() })
    private fun DrawScope.spots(t: LevelTags, path: PathDraw?, carried: Boolean = false, c: Float = 80f): List<LevelTag> { t.draw(this, Offset.Zero, c, emptyList(), path, carried); return t.shown }
    private fun <T> onMap(f: DrawScope.() -> T): T {
        var out: T? = null
        CanvasDrawScope().draw(Density(2f), LayoutDirection.Ltr, Canvas(ImageBitmap(720, 720)), Size(720f, 720f)) { out = f() }
        return out!!
    }

    @Test fun aGhostAndItsRulerPushTheNumberAsideOnceItIsPutDown() = onMap {
        val tags = LevelTags(LevelLabels.levels(board, 1))
        val free = spots(tags, null)
        assertEquals(listOf(4.5f to 4.5f), free.map { it.x to it.y })
        // the ghost is carried over the number, which stays, and then put down on it
        val down = paths.tap(null, Pt(450, 450), false)!!
        val held = paths.drag(down, 0, Pt(450, 450))
        assertEquals("held by the finger", free, spots(tags, PathDraw(model, held, board), carried = true))
        val laid = PathDraw(model, down, board)
        val t = spots(tags, laid).single()
        val r = model.baseMm / 50.8f; val w = pen11().measureText("3\"") + 6.dp.toPx(); val h = pen11().textSize + 3.dp.toPx()
        fun clearOf(t: LevelTag, x: Float, y: Float) {
            val dx = (kotlin.math.abs(t.x - x) * 80f - w / 2).coerceAtLeast(0f); val dy = (kotlin.math.abs(t.y - y) * 80f - h / 2).coerceAtLeast(0f)
            assertTrue("under the ghost: $t", dx * dx + dy * dy >= (r * 80f).let { it * it })
            val ruler = rulerBox(laid.ruler, Offset(x * 80f, (y - r) * 80f), bold = true)
            assertTrue("under the ruler: $t", !ruler.overlaps(Rect(t.x * 80f - w / 2, t.y * 80f - h / 2, t.x * 80f + w / 2, t.y * 80f + h / 2)))
        }
        assertTrue("$t", t.x in 3f..6f && t.y in 3f..6f)
        clearOf(t, 4.5f, 4.5f)
        // carried on to the number's new place: it stays until the ghost is put down there
        val on = Pt((t.x * 100).toInt(), (t.y * 100).toInt())
        assertEquals("as before it was picked up", listOf(t), spots(tags, PathDraw(model, paths.drag(down, 0, on), board), carried = true))
        val now = spots(tags, PathDraw(model, paths.tap(null, on, false)!!, board)).single()
        assertTrue("$t to $now", now != t)
        clearOf(now, t.x, t.y)
    }

    private fun DrawScope.pen11() = TextPen().apply { textSize = 11.sp.toPx(); fakeBold = true }
}
