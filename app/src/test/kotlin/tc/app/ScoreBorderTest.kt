package tc.app

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import tc.engine.sim.Maps
import tc.engine.sim.Pos
import tc.engine.sim.Scenario

/** APP-242: the border of an objective or a Trench section on the 2D map. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class ScoreBorderTest {
    private val c = 48f
    private val ground = Color(0xFF3A342B)

    /** The middle of the west side of an area of 3 x 3 cells, from its north end to its south end. */
    private fun westSide(owner: Int, area: Set<Pos> = (1..3).flatMap { x -> (1..3).map { Pos(x, it) } }.toSet()): List<Color> {
        val bmp = ImageBitmap((5 * c).toInt(), (5 * c).toInt())
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(bmp), Size(5 * c, 5 * c)) { drawRect(ground); scoreBorder(ScoreArea(area, owner), c) }
        val px = bmp.toPixelMap()
        assertEquals("nothing inside", ground, px[(2 * c + c / 2).toInt(), (2 * c).toInt()])
        return (c.toInt() + 2 until (4 * c).toInt() - 2).map { px[c.toInt(), it] }
    }

    @Test fun theBorderHasTheColourOfTheSideThatWouldScore() {
        assertTrue(westSide(0).all { it == SideColors.mine }); assertTrue(westSide(1).all { it == SideColors.theirs })
        val nobody = westSide(-1)
        assertTrue("dashed gold", P.gold in nobody && ground in nobody); assertTrue(SideColors.mine !in nobody && SideColors.theirs !in nobody)
    }

    @Test fun aDeckOverThePieceDrawsNoLineInsideIt() {
        val flat = (1..3).flatMap { x -> (1..3).map { Pos(x, it) } }.toSet()
        assertEquals(westSide(0), westSide(0, flat + Pos(2, 2, 1) + Pos(2, 1, 1)))
    }

    @Test fun theTrenchSectionsOfIVHaveABorderAndNoOtherTrenchHas() {
        val b = Scenario.IV.board()
        val areas = scoreAreas(b, emptyList(), emptyList(), listOf(0, 1, -1))
        assertEquals(listOf(0, 1, -1), areas.map { it.owner }); assertTrue(areas.all { it.area.size >= 6 })
        assertEquals("not in a scenario that does not score them", 0, scoreAreas(b, emptyList(), emptyList(), emptyList()).size)
        val i = Scenario.I; assertEquals(i.objectives.size, scoreAreas(Maps.board(Maps.defaultNoMansLand), i.objectives, listOf(1), emptyList()).size)
    }
}
