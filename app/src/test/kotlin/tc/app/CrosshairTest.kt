package tc.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import tc.engine.i18n.Tr
import tc.engine.play.BodyPart
import tc.engine.play.EyeCamera
import tc.engine.play.EyeLines
import tc.engine.play.FigureAt
import tc.engine.play.FigureMap
import tc.engine.play.FigurePart
import tc.engine.play.PartShapes
import tc.engine.play.SeenParts
import tc.engine.play.Reading
import tc.engine.play.V3
import tc.engine.sim.Pos
import tc.engine.sim.Sight
import kotlin.math.abs

/** APP-203: the Eye view's crosshair says what is under it: white on nothing seen, red on what the weapon reaches, an amber X and the distances on what it does not. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CrosshairTest {
    private val ground = Color(0xFF30261E)
    private val d = 2f
    private fun aim(inches: Double) = EyeCamera.Aim(1, Pos(20, 12), true, inches, 24)

    private fun image(w: Int, h: Int, draw: DrawScope.() -> Unit): ImageBitmap = ImageBitmap(w, h).also { bmp ->
        CanvasDrawScope().draw(Density(d), LayoutDirection.Ltr, Canvas(bmp), Size(w.toFloat(), h.toFloat())) { drawRect(ground); draw() }
    }

    @Test fun theDistanceBeyondTheRangeNeverReadsAsTheRange() {
        assertNull(outOfRange(null)); assertNull(outOfRange(aim(24.0))); assertNull(outOfRange(aim(30.0).copy(seen = false)))
        assertEquals(Tr.t("ui.target.outOfRange", "d" to Tr.num(26.3), "range" to 24), outOfRange(aim(26.3)))
        assertEquals("rounded up", Tr.t("ui.target.outOfRange", "d" to Tr.num(24.1), "range" to 24), outOfRange(aim(24.02)))
    }

    @Test fun theCrosshairTellsSightAndRange() {
        for ((w, h) in listOf(411 to 891, 891 to 411)) {
            /** The colour of the upper arm, of the ring's diagonal inside it (where the X runs), and whether a message stands below. */
            fun look(under: EyeCamera.Aim?, plate: List<PlateLine> = emptyList()): Triple<Color, Color, Boolean> {
                val px = image((w * d).toInt(), (h * d).toInt()) { drawAimAt(under, plate, center) }.toPixelMap()
                val cx = px.width / 2; val cy = px.height / 2
                return Triple(px[cx, cy - (20 * d).toInt()], px[cx + (6 * d).toInt(), cy + (6 * d).toInt()], written(px, cx, cy))
            }
            look(null).let { (arm, diagonal, text) -> assertTrue("white: $arm", arm.red > 0.7f && arm.blue > 0.7f); assertTrue(near(diagonal, ground) && !text) }
            look(aim(12.0).copy(seen = false)).let { (arm, _, text) -> assertTrue("not seen, white: $arm", arm.blue > 0.7f && !text) }
            fun plate(under: EyeCamera.Aim) = plateLines(model(under.inches), "Trench Pilgrim", under)
            look(aim(12.0)).let { (arm, diagonal, text) -> assertTrue("red: $arm", near(arm, Color(0xFFFF6B5E))); assertTrue(near(diagonal, ground) && !text) }
            look(aim(26.3), plate(aim(26.3))).let { (arm, diagonal, text) -> assertTrue("no cross: $arm", near(arm, ground)); assertTrue("an amber X: $diagonal", near(diagonal, P.amber)); assertTrue("with the distances", text) }
            assertTrue("in range, the distance tag stays", look(aim(12.0), plate(aim(12.0))).third)
        }
    }

    private fun model(inches: Double, view: Sight.View = Sight.View.PARTIAL, cover: Boolean = true, parts: Set<BodyPart> = setOf(BodyPart.HEAD, BodyPart.TORSO)) =
        Reading.Model(1, inches, view, cover, parts, EyeLines(V3(0.0, 0.0, 0.0), emptyList(), emptySet()))

    /** APP-271: what the crosshair is on, how far, and which parts of a model are seen (Rulebook p.15). */
    @Test fun thePlateSaysWhatItIsHowFarAndWhichPartsShow() {
        fun texts(l: List<PlateLine>) = l.map { it.text }
        assertEquals(listOf("Trench Pilgrim · 11.4\"", "Line of Sight: partial · In Cover", "Head ✔ · Torso ✔ · Legs ✖"), texts(plateLines(model(11.4), "Trench Pilgrim")))
        assertEquals("out of sight there is no Cover to speak of", listOf("A · 8.0\"", "Line of Sight: none", "Head ✖ · Torso ✖ · Legs ✖"), texts(plateLines(model(8.0, Sight.View.NONE, parts = emptySet()), "A")))
        assertEquals("Line of Sight: full", plateLines(model(8.0, Sight.View.FULL, cover = false), "A")[1].text)
        assertEquals(listOf("Sandbags · 6.2\""), texts(plateLines(Reading.Terrain(Pos(1, 1), "piece.sandbags", 6.2), "Sandbags")))
        assertEquals(listOf("Open sky"), texts(plateLines(Reading.Sky, "Open sky")))
        // while aiming: out of range in the first line, in amber, but only of the model the crosshair's own colour is about; the attack's range after the distance
        assertEquals(PlateLine(outOfRange(aim(26.3))!!, P.amber), plateLines(model(26.3), "A", aim(26.3))[0])
        assertEquals("A · 26.3\"", plateLines(model(26.3), "A", aim(26.3).copy(model = 2))[0].text)
        assertEquals(PlateLine("A · 14\" / 24\"", P.amber), plateLines(model(14.0), "A", aim(14.0), AimLine(0.0, 0.0, 1.0, 1.0, null, "14\" / 24\"", true, 24))[0])
    }

    /** APP-271: the plate goes over the crosshair where the row below leaves it no room. */
    @Test fun thePlateKeepsOffWhatStandsBelow() {
        fun rows(floor: Float) = image(900, 900) { drawAimAt(null, plateLines(model(5.0), "A"), center, floor) }.toPixelMap()
            .let { px -> (0 until 900).filter { y -> kotlin.math.abs(y - 450) > 30 * d && !near(px[400, y], ground) } }
        assertTrue("below", rows(900f).let { r -> r.isNotEmpty() && r.all { it > 450 } }); assertTrue("above", rows(550f).let { r -> r.isNotEmpty() && r.all { it < 450 } })
    }

    /** Something other than the ground stands where the message goes. */
    private fun written(px: PixelMap, cx: Int, cy: Int): Boolean =
        ((36 * d).toInt()..(48 * d).toInt()).any { y -> (-20 * d.toInt()..20 * d.toInt()).any { x -> !near(px[cx + x, cy + y], ground) } }

    private fun near(a: Color, b: Color) = abs(a.red - b.red) < 0.12f && abs(a.green - b.green) < 0.12f && abs(a.blue - b.blue) < 0.12f

    @Test fun aTargetHasADrawnGoldIconAndASeenOneNone() {
        fun gold(open: Boolean): Int = image(60, 60) { sightBadge(open, center, 11 * d) }.toPixelMap().let { px -> (0 until 60).sumOf { x -> (0 until 60).count { y -> near(px[x, y], P.gold) } } }
        assertTrue("ring, dot and ticks", gold(true) > 60); assertTrue("grey ring", gold(false) < gold(true) / 4)
        assertTrue("its middle", near(image(60, 60) { sightBadge(true, Offset(30f, 30f), 11 * d) }.toPixelMap()[30, 30], P.gold))
    }

    /** APP-272: 40 x 40 pixels: a head, a torso, legs and a tail of 8 x 8 each, one under the other, and a sword beside them; 0.05 inches a pixel, 10 inches away. */
    private fun figure(): FigureAt {
        fun square(x: Int, y: Int) = listOf(intArrayOf(x, y, x + 8, y, x + 8, y + 8, x, y + 8))
        val shapes = PartShapes(mapOf(FigurePart.HEAD to square(16, 4), FigurePart.TORSO to square(16, 12), FigurePart.LEGS to square(16, 20), FigurePart.TAIL to square(8, 20)))
        return FigureAt(FigureMap(40, 40, 20, 36, shapes) { x, y -> x in 16..23 && y in 4..27 || x in 8..15 && y in 20..27 || x in 24..31 && y in 12..19 }, 0.05, V3(0.0, 0.0, 10.0), false)
    }

    @Test fun thePlateNamesThePartsOfTheFigureAndWhatDoesNotCount() {
        val f = figure(); val upper = SeenParts(f, f.map.cells.indices.filterTo(HashSet()) { i -> f.map.cells[i]?.let { it.y < 20 } == true })
        fun third(on: FigureAt.Under?) = plateLines(model(8.0), "A", seen = upper, on = on)[2]
        assertEquals("Head ✔ · Torso ✔ · Legs ✖ · Tail ✖", third(null).text); assertNull(third(null).strong)
        third(FigureAt.Under(FigurePart.TORSO)).let { assertEquals("Torso ✔", it.text.substring(it.strong!!)) }
        val sword = V3(-0.4, 1.0, 10.0)   // the camera looks along +z, so its right is -x
        val eye = EyeCamera(V3(0.0, 1.0, 0.0), kotlin.math.atan2(sword.x, sword.z), 0.0)
        assertEquals(FigureAt.Under(null), f.under(eye)); assertEquals("Does not count: carried, hand, foot or base", third(f.under(eye)).text)
        assertEquals(FigureAt.Under(FigurePart.TORSO), f.under(eye.copy(yaw = 0.0)))
        assertTrue("a line with a bold stretch is written", image(900, 400) { drawAimAt(null, plateLines(model(8.0), "A", seen = upper, on = FigureAt.Under(FigurePart.HEAD)), center) }.toPixelMap().let { px -> (0 until px.width).any { x -> (200 until px.height).any { y -> near(px[x, y], P.gold) } } })
    }

    @Test fun onlyThePartUnderTheCrosshairIsOutlined() {
        val f = figure(); val upper = SeenParts(f, f.map.cells.indices.filterTo(HashSet()) { i -> f.map.cells[i]?.let { it.y < 20 } == true })
        fun drawn(part: FigurePart?) = image(400, 400) { drawSeenParts(upper, part) { x, y -> Offset(x * 10f, y * 10f) } }.toPixelMap()
        val head = drawn(FigurePart.HEAD)
        fun touched(px: PixelMap, x: Int, y: Int) = (-3..3).any { dx -> (-3..3).any { dy -> !near(px[x + dx, y + dy], ground) } }
        assertTrue("the head's top", touched(head, 200, 40)); assertTrue("its side", touched(head, 160, 80))
        assertTrue("its middle", !touched(head, 200, 80)); assertTrue("not the torso", !touched(head, 200, 200) && !touched(head, 160, 160))
        for (part in listOf(FigurePart.LEGS, null)) drawn(part).let { px -> assertTrue("$part", (0 until 400 step 2).all { x -> (0 until 400 step 2).all { y -> near(px[x, y], ground) } }) }
    }
}
