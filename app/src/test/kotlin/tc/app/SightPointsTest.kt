package tc.app

import java.io.File
import javax.imageio.ImageIO
import kotlin.math.floor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import tc.engine.data.GameData
import tc.engine.play.SpriteAtlas
import tc.engine.sim.Geometry
import tc.engine.sim.Sight

/**
 * SIM-53: Line of Sight is to "any part of the target model" (Rulebook V1.1 p.15), so the points the engine looks at ([Sight.BODY]) must lie on the drawn
 * figures. Each is looked up in the first idle frame of every sheet, at the size the table draws it ([SheetCut.frameInches]).
 */
class SightPointsTest {
    private val root = listOf(File("src/main/assets/sprites"), File("app/src/main/assets/sprites")).first { it.isDirectory }

    @Test fun everyPointLookedAtIsOnMostFigures() {
        val data = GameData.loadBundled()
        val sheets = root.walkTopDown().filter { it.extension == "json" && it.parentFile != root }.toList()
        assertTrue("no sheets in $root", sheets.size >= 88)
        val on = DoubleArray(Sight.BODY.size)
        for (f in sheets) {
            val a = SpriteAtlas.parse(f.readText()); val def = data.model(a.modelId)
            val img = ImageIO.read(File(f.parentFile, a.image)); val top = a.animations.getValue("idle").row * a.frameHeight
            fun solid(x: Int, y: Int) = x in 0 until a.frameWidth && y in 0 until a.frameHeight && img.getRGB(x, top + y) ushr 24 > FIGURE_ALPHA_MIN
            val figure = if (a.figurePx > 0) a.figurePx else a.anchor.y - (0 until a.anchor.y).first { y -> (0 until a.frameWidth).any { solid(it, y) } }
            val radius = Geometry.radius(def.baseMm) * figure / Geometry.bodyHeight(def)   // in pixels
            Sight.BODY.forEachIndexed { i, p ->
                val y = floor(a.anchor.y - p.up * figure).toInt()
                // a model facing left is drawn mirrored about its anchor, so a point is on either side of the sheet's figure half of the time
                for (side in listOf(1, -1)) if (solid(floor(a.anchor.x + side * p.across * radius).toInt(), y)) on[i] += 0.5
            }
        }
        assertEquals(9, Sight.BODY.size)
        Sight.BODY.forEachIndexed { i, p ->
            assertTrue("${p.up} up, ${p.across} across: on ${(100 * on[i] / sheets.size).toInt()}% of the figures", on[i] / sheets.size >= 0.75)
        }
    }
}
