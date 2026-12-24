package tc.app


import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import tc.engine.sim.Board
import tc.engine.sim.Look
import tc.engine.sim.Terrain

/**
 * Draws single terrain tiles into a bitmap and compares pixels: with `props` off every tile that is only a property of the ground (Difficult, Dangerous,
 * cover tint, sight-blocker outline) must look exactly like open ground, while the table itself (walls, trench boards, barrels, the tint of a height) stays; with
 * `props` on they must differ. The marks themselves are tested without a screen in the engine module (`TileLookTest`).
 *
 * Run with `./gradlew :app:testAndroidHostTest` (needs the Android SDK; the first run downloads Robolectric's Android framework jars, about 350 MB).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class TileDrawTest {
    private val px = 48
    private val paint = TextPen(bold = false, centred = false)

    private fun render(
        t: Terrain, props: Boolean, icons: Boolean = true, h: Int = 0, ob: Int = 0, look: Look = Look.NONE,
        rough: Boolean = t == Terrain.DIFFICULT, checker: Boolean = false, upright: Boolean = false,
    ): IntArray {
        val bmp = ImageBitmap(px, px)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(bmp), Size(px.toFloat(), px.toFloat())) {
            drawTile(t, h, 0f, 0f, px.toFloat(), checker, paint, icons, ob, look, props, rough, upright)
        }
        val out = IntArray(px * px)
        bmp.readPixels(out)
        return out
    }

    private fun differing(a: IntArray, b: IntArray) = a.indices.count { a[it] != b[it] }

    private val open = render(Terrain.OPEN, props = true)

    @Test fun openGroundIsTheSameWithOrWithoutProps() {
        assertArrayEquals(render(Terrain.OPEN, props = true), render(Terrain.OPEN, props = false))
    }

    @Test fun withoutPropsDifficultAndDangerousGroundLookLikeOpenGround() {
        for (t in listOf(Terrain.DIFFICULT, Terrain.DANGEROUS)) for (icons in listOf(true, false)) {
            assertArrayEquals("$t icons=$icons", open, render(t, props = false, icons = icons))
        }
        assertArrayEquals("swamp water", open, render(Terrain.DANGEROUS, props = false, rough = true))
    }

    private fun light(px: IntArray) = px.sumOf { ((it shr 16) and 255) + ((it shr 8) and 255) + (it and 255) }

    /** APP-205: lighter with every inch up, darker with every inch down, whatever is being done. */
    @Test fun heightsAreTintedWithOrWithoutProps() {
        for (h in listOf(-3, 3, 6)) for (icons in listOf(true, false)) assertArrayEquals("h=$h icons=$icons", render(Terrain.OPEN, props = true, icons = icons, h = h), render(Terrain.OPEN, props = false, icons = icons, h = h))
        val light = listOf(-6, -3, 0, 3, 6).map { light(render(Terrain.OPEN, props = false, h = it)) }
        assertTrue("$light", light.zipWithNext().all { (a, b) -> a < b })
    }

    /** APP-229: the bright line along the high side of a sheer edge is always there, in Deployment too. */
    @Test fun aBankHasItsEdgeLineWithOrWithoutProps() {
        val bank = Board(6, 4, List(24) { Terrain.OPEN }, List(24) { if (it % 6 >= 3) 3 else 0 })
        for (props in listOf(true, false)) {
            val pic = boardPicture(bank, px.toFloat(), Density(1f), props)
            val all = IntArray(pic.width * pic.height); pic.readPixels(all)
            // 2 pixels into the high side, down the middle of each row of cells
            for (y in 0 until 4) assertEquals("props=$props row $y", 0xFFFFD27A.toInt(), all[(y * px + px / 2) * pic.width + 3 * px + 2])
        }
    }

    @Test fun withPropsDifficultAndDangerousGroundStandOutAtBothZoomLevels() {
        for (t in listOf(Terrain.DIFFICULT, Terrain.DANGEROUS)) for (icons in listOf(true, false)) {
            assertTrue("$t icons=$icons", differing(open, render(t, props = true, icons = icons)) > px * px / 2)
        }
        assertTrue(differing(open, render(Terrain.OPEN, props = true, h = 6)) > 100)
    }

    @Test fun difficultAndDangerousGroundDifferFromEachOtherSoTheyCanBeToldApart() {
        for (icons in listOf(true, false)) assertTrue(differing(render(Terrain.DIFFICULT, true, icons), render(Terrain.DANGEROUS, true, icons)) > 100)
    }

    @Test fun waterThatIsBothDangerousAndDifficultLooksDifferentFromWireWhenShown() {
        for (icons in listOf(true, false)) {
            assertTrue(differing(render(Terrain.DANGEROUS, true, icons, rough = true), render(Terrain.DANGEROUS, true, icons, rough = false)) > 20)
            assertArrayEquals(render(Terrain.DANGEROUS, false, icons, rough = true), render(Terrain.DANGEROUS, false, icons, rough = false))
        }
    }

    @Test fun theTableItselfIsDrawnWhateverProps() {
        for (t in listOf(Terrain.WALL, Terrain.TRENCH)) assertArrayEquals("$t", render(t, props = true), render(t, props = false))
        assertTrue("a wall is not open ground", differing(open, render(Terrain.WALL, props = false)) > px * px / 2)
        assertTrue("trench boards stay", differing(open, render(Terrain.TRENCH, props = false)) > 100)
    }

    @Test fun aBarrelStaysOnTheTableAndOnlyItsHeightLabelGoesWithTheProps() {
        val hidden = render(Terrain.COVER, props = false, ob = 2, look = Look.BARREL)
        val shown = render(Terrain.COVER, props = true, ob = 2, look = Look.BARREL)
        assertTrue("the barrel is drawn without props", differing(open, hidden) > 100)
        assertTrue("props add the 2\" label", differing(hidden, shown) > 100)
    }

    @Test fun linesOfSandbagsHedgesAndWallsTurnWithTheirLine() {
        for (look in listOf(Look.SANDBAGS, Look.HEDGE, Look.STONE_WALL, Look.PLANKS, Look.FENCE, Look.LEDGE, Look.MASONRY)) {
            val t = if (look == Look.STONE_WALL || look == Look.LEDGE || look == Look.MASONRY) Terrain.BLOCKER else Terrain.COVER
            val ob = when (look) { Look.STONE_WALL -> 3; Look.MASONRY -> 4; else -> 1 }
            val ew = render(t, props = false, ob = ob, look = look)
            val ns = render(t, props = false, ob = ob, look = look, upright = true)
            assertTrue("$look is drawn turned a quarter when its line runs north-south", differing(ew, ns) > 100)
        }
        // a barrel is round: nothing to turn
        assertArrayEquals(render(Terrain.COVER, props = false, ob = 2, look = Look.BARREL), render(Terrain.COVER, props = false, ob = 2, look = Look.BARREL, upright = true))
    }

    @Test fun aSightBlockerKeepsItsShapeButLosesItsHeavyOutlineWithoutProps() {
        val hidden = render(Terrain.BLOCKER, props = false, ob = 3, look = Look.PILLAR)
        val shown = render(Terrain.BLOCKER, props = true, ob = 3, look = Look.PILLAR)
        assertTrue(differing(open, hidden) > 100)
        assertTrue(differing(hidden, shown) > 100)
        // the outline sits on the tile's edge: its corner pixel is the dark outline with props and plain ground without
        assertTrue(hidden[0] != shown[0])
    }

    @Test fun theCheckerboardOfOpenGroundSurvivesHidingTheProps() {
        assertArrayEquals(render(Terrain.OPEN, props = true, checker = true), render(Terrain.DIFFICULT, props = false, checker = true))
        assertTrue(differing(render(Terrain.OPEN, props = true, checker = true), open) > 0)
    }
}
