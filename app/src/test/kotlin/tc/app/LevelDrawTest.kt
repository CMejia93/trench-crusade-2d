package tc.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import tc.engine.play.BaseSpot
import tc.engine.play.LevelLabels
import tc.engine.sim.Board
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
}
