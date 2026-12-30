package tc.app

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import tc.engine.play.HeightCut
import tc.engine.play.ModelView
import tc.engine.sim.Board
import tc.engine.sim.Deck
import tc.engine.sim.Look
import tc.engine.sim.Pos
import tc.engine.sim.Pt
import tc.engine.sim.Status
import tc.engine.sim.Terrain

/** MOVE-17: the decks on the 2D map: planks the ground shows through while they show, only a dashed outline while the ground does. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class DeckDrawTest {
    private val c = 48f
    private val board = Board(9, 5, List(45) { if (it == 21) Terrain.DIFFICULT else Terrain.OPEN }, List(45) { 0 },
        decks = (1..6).flatMap { x -> (1..2).map { y -> Pos(x, y, 1) to if (x == 6) Deck(3, Terrain.COVER, 1, Look.SANDBAGS, true) else Deck(3, post = x == 1 || x == 4) } }.toMap(), ladders = setOf(Pos(1, 1, 1)))
    private fun mv(id: Int, p: Pos) = ModelView(id, 'Y', "m$id", true, p, Status.ACTIVE, 0, 6, false, 30, atX = p.x + 0.5f, atY = p.y + 0.5f)

    private fun render(level: Int, marks: Boolean = true): android.graphics.Bitmap {
        val bmp = ImageBitmap((9 * c).toInt(), (5 * c).toInt()); val pen = TextPen(bold = false, centred = true)
        CanvasDrawScope().draw(Density(1.5f), LayoutDirection.Ltr, Canvas(bmp), Size(9 * c, 5 * c)) {
            val cut = if (level == 1) HeightCut.NONE else HeightCut(2)
            for (y in 0 until 5) for (x in 0 until 9) drawTile(board.at(Pos(x, y)), 0, x * c, y * c, c, (x + y) % 2 == 0, pen, true)
            drawDecks(board, emptyMap(), c, pen, true, true, cut, 0 until 9, 0 until 5)
            if (marks) {
                fun loop(x0: Int, y0: Int, x1: Int, y1: Int, up: Int) = listOf(listOf(Pt(x0, y0, up), Pt(x1, y0, up), Pt(x1, y1, up), Pt(x0, y1, up)))
                val g = loop(20, 120, 500, 480, 0); val d = loop(100, 100, 400, 300, 1)
                drawRangeOnLevels(RangeArea(Overlay.MOVE, g + d), rangePath(g, c), rangePath(d, c), deckShape(board, c, cut), null, c)
                for (m in listOf(mv(1, Pos(3, 2)), mv(2, Pos(5, 1, 1)))) if (otherLevel(board, m, cut)) otherLevelMark(m, c)
            }
        }
        return bmp.asAndroidBitmap()
    }

    @Test fun theDeckCoversTheGroundOnlyWhileItShows() {
        val up = render(1, marks = false); val low = render(0, marks = false)
        System.getenv("DECK_PNG")?.let { dir -> for (l in 0..1) java.io.FileOutputStream("$dir/deck-2d-$l.png").use { render(l).compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) } }
        // a plank cell away from its edges, posts and lines
        val x = (2 * c + c * 0.16f).toInt(); val y = (2 * c + c * 0.5f).toInt()
        assertNotEquals("planks", low.getPixel(x, y), up.getPixel(x, y))
        val a = (3 * c + c * 0.16f).toInt()   // cell (3, 2) is Difficult ground: it shows through
        assertNotEquals("the ground shows through the planks", up.getPixel(x, y), up.getPixel(a, y))
        assertEquals("beside the deck nothing changes", low.getPixel((8 * c + 20).toInt(), (4 * c + 20).toInt()), up.getPixel((8 * c + 20).toInt(), (4 * c + 20).toInt()))
    }

    /** APP-280: a unit under a catwalk in the open: the deck is left out and nothing is veiled. */
    @Test fun aDeckLeftOutWithNoCeilingIsNotDrawnAndNothingIsVeiled() {
        val cut = HeightCut(null, board.decks.keys)
        org.junit.Assert.assertNull(deckShape(board, c, cut)); org.junit.Assert.assertNull(CutShape(board, cut, c).ground)
    }

    /** APP-246: ground above the ceiling is darker, and the edge of a range is dashed on it. */
    @Test fun whatIsAboveTheCeilingIsVeiled() {
        val b = Board(9, 5, List(45) { Terrain.OPEN }, List(45) { if (it % 9 >= 5) 3 else 0 })
        fun render(cut: HeightCut, range: Boolean): android.graphics.Bitmap {
            val bmp = ImageBitmap((9 * c).toInt(), (5 * c).toInt()); val shape = CutShape(b, cut, c)
            CanvasDrawScope().draw(Density(1.5f), LayoutDirection.Ltr, Canvas(bmp), Size(9 * c, 5 * c)) {
                drawRect(androidx.compose.ui.graphics.Color.White)
                shape.ground?.let { drawVeil(it, 9 * c, 5 * c, c) }
                val g = listOf(listOf(Pt(100, 100), Pt(800, 100), Pt(800, 400), Pt(100, 400)))
                if (range) drawRangeOnLevels(RangeArea(Overlay.MOVE, g), rangePath(g, c), null, null, shape.ground, c)
            }
            return bmp.asAndroidBitmap()
        }
        fun light(p: Int) = android.graphics.Color.luminance(p)
        val open = render(HeightCut.NONE, false); val low = render(HeightCut(2), false)
        System.getenv("DECK_PNG")?.let { dir -> java.io.FileOutputStream("$dir/veil.png").use { render(HeightCut(2), true).compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) } }
        val y = (2.5f * c).toInt()
        assertEquals("the ground below it is as it was", open.getPixel((3 * c).toInt(), y), low.getPixel((3 * c).toInt(), y))
        assertTrue("the ground above it is dark", (0 until c.toInt()).all { light(low.getPixel((6 * c).toInt() + it, y)) < 0.4f })
        /** Where the blue line of the range is along its upper edge, between two columns. */
        fun line(from: Int, to: Int) = render(HeightCut(2), true).let { r -> ((from * c).toInt() until (to * c).toInt()).map { x -> r.getPixel(x, c.toInt()).let { android.graphics.Color.blue(it) - android.graphics.Color.red(it) > 70 } } }
        assertTrue("one line on open ground", line(2, 4).all { it })
        assertTrue("dashes on cut ground", line(5, 7).let { l -> l.count { it } > 20 && l.count { !it } > 20 })
    }
}
