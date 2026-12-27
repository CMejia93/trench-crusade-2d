package tc.app

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import tc.engine.play.Surface
import tc.engine.play.TrenchDecor
import tc.engine.sim.Board
import tc.engine.sim.Look
import tc.engine.sim.Maps
import tc.engine.sim.Pos
import tc.engine.sim.Terrain

/** APP-171: the 2D map drawn with the table's pixel-art surfaces. `TERRAIN_PNG=<folder>` keeps pictures of whole tables. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class TerrainTilesTest {
    private val strip = android.graphics.BitmapFactory.decodeFile("src/main/assets/terrain/terrain.png", android.graphics.BitmapFactory.Options().apply { inScaled = false })!!
    private val pen = TextPen(bold = false, centred = false)

    @Before fun load() { TerrainTiles.now = TerrainTiles(strip.asImageBitmap()) }
    @After fun forget() { TerrainTiles.now = null }

    private fun draw(w: Int, h: Int, block: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit): android.graphics.Bitmap {
        val bmp = ImageBitmap(w, h)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(bmp), Size(w.toFloat(), h.toFloat()), block)
        return bmp.asAndroidBitmap()
    }

    private fun table(board: Board, c: Float, props: Boolean, loose: Boolean = true) = draw((board.width * c).toInt(), (board.height * c).toInt()) {
        drawGround(board, c, pen, true, props, 0 until board.width, 0 until board.height, loose)
    }

    /** At one screen pixel to a texel, a run of cells shows the tile itself: every cell cut at its own place, so neighbours join. */
    @Test fun neighbouringCellsShowOneUnbrokenTexture() {
        val c = (strip.width / Surface.TILE_INCHES).toFloat(); val n = strip.width
        val bmp = draw(n * 2, n * 2) { for (y in 0..5) for (x in 0..5) TerrainTiles.now!!.fill(this, Surface.BRICK, x * c, y * c, c, c, c) }
        var same = 0
        for (y in 0 until 2 * n) for (x in 0 until 2 * n) if (bmp.getPixel(x, y) == strip.getPixel(x % n, Surface.BRICK.ordinal * n + y % n)) same++
        assertTrue("$same of ${4 * n * n} pixels are the tile's own", same > 4 * n * n * 0.98)
    }

    /** Drawn larger, a texel stays a hard square: no colour that is not in the tile. */
    @Test fun aTexelIsNeverSmoothed() {
        val n = strip.width; val own = HashSet<Int>()
        for (y in 0 until n) for (x in 0 until n) own += strip.getPixel(x, Surface.EARTH.ordinal * n + y)
        val bmp = draw(300, 300) { TerrainTiles.now!!.fill(this, Surface.EARTH, 0f, 0f, 300f, 300f, 150f) }
        for (y in 0 until 300 step 7) for (x in 0 until 300 step 7) assertTrue("a blended colour at $x, $y", bmp.getPixel(x, y) in own)
    }

    @Test fun boardsTurnWithTheTrench() {
        val a = draw(96, 96) { TerrainTiles.now!!.fill(this, Surface.DUCKBOARDS, 0f, 0f, 96f, 96f, 48f) }
        val b = draw(96, 96) { TerrainTiles.now!!.fill(this, Surface.DUCKBOARDS, 0f, 0f, 96f, 96f, 48f, turned = true) }
        assertTrue((0 until 96 * 96).count { a.getPixel(it % 96, it / 96) != b.getPixel(it % 96, it / 96) } > 96 * 48)
        assertTrue("all of it drawn", (0 until 96 * 96).all { b.getPixel(it % 96, it / 96) ushr 24 == 255 })
    }

    /** The ground's surface is on the table whatever is planned; what it does to a model (tints, badges) still shows only with the properties. */
    @Test fun propertiesAreStillMarkedOverTheTexture() {
        for (t in listOf(Terrain.DIFFICULT, Terrain.DANGEROUS)) {
            val off = draw(48, 48) { drawTile(t, 0, 0f, 0f, 48f, false, pen, props = false) }
            val on = draw(48, 48) { drawTile(t, 0, 0f, 0f, 48f, false, pen, props = true) }
            assertTrue("$t", (0 until 48 * 48).count { off.getPixel(it % 48, it / 48) != on.getPixel(it % 48, it / 48) } > 48 * 48 / 2)
        }
    }

    /** SCENARIOS-15: each thing in a trench is drawn on the corridor side of its wall, and the ground shows through round it. */
    @Test fun aTrenchThingLiesInsideTheCorridor() {
        val c = 48f
        for (kind in TrenchDecor.Kind.entries) for ((wx, wy) in listOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1)) {
            val item = TrenchDecor.Item(kind, 2.5 + wx * 0.5, 2.5 + wy * 0.5, wx, wy, Pos(2, 2), 0)
            val bmp = draw(240, 240) { TerrainTiles.now!!.decor(this, item, c) }
            val on = (0 until 240 * 240).filter { bmp.getPixel(it % 240, it / 240) ushr 24 > 0 }
            assertTrue("$kind is drawn", on.size > 60)
            for (i in on) {
                val out = -((i % 240 + 0.5) / c - item.x) * wx - ((i / 240 + 0.5) / c - item.y) * wy
                assertTrue("$kind at $wx, $wy reaches $out from the wall", out > 0 && out < 1.0)
            }
        }
    }

    @Test fun everyLookIsDrawnOverTheGround() {
        val bare = draw(48, 48) { drawTile(Terrain.OPEN, 0, 0f, 0f, 48f, false, pen) }
        for (look in Look.entries) {
            val on = draw(48, 48) { drawTile(Terrain.COVER, 0, 0f, 0f, 48f, false, pen, ob = 1, look = look, props = false) }
            assertTrue("$look", (0 until 48 * 48).count { bare.getPixel(it % 48, it / 48) != on.getPixel(it % 48, it / 48) } > 150)
        }
    }

    @Test fun wholeTablesDraw() {
        val dir = System.getenv("TERRAIN_PNG")
        for (m in Maps.all.take(if (dir == null) 1 else 40)) {
            val bmp = table(Maps.board(m), 24f, props = false)
            assertEquals(255, bmp.getPixel(5, 5) ushr 24)
            if (dir != null) java.io.FileOutputStream("$dir/2d-${m.id}.png").use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    /** SCENARIOS-29: a table's setting shows on the map: each its own ground. `TERRAIN_MAPS=<folder>` draws the map files there too. */
    @Test fun eachSettingLooksItsOwn() {
        val dir = System.getenv("TERRAIN_PNG"); val m = Maps.places.first(); val seen = HashSet<Int>()
        for (s in tc.engine.sim.Setting.entries) {
            val bmp = table(Maps.board(m.with(setting = s)), 24f, props = false)
            val all = IntArray(bmp.width * bmp.height); bmp.getPixels(all, 0, bmp.width, 0, 0, bmp.width, bmp.height)
            assertTrue("$s is drawn as another one is", seen.add(all.contentHashCode()))
        }
        System.getenv("TERRAIN_MAPS")?.let { from -> for (f in java.io.File(from).listFiles()!!) { val l = tc.engine.sim.MapIo.fromJson(f.readText())
            java.io.FileOutputStream("$dir/2d-${l.id}.png").use { table(Maps.board(l), 32f, props = false).compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) } } }
    }

    private fun piece(p: tc.engine.sim.Piece) = table(Maps.board(tc.engine.sim.MapLayout("p", "P", p.w + 2, p.h + 2, listOf(tc.engine.sim.Placement(p, 1, 1, single = true)), zone = 0)), 48f, props = false)
    private fun entry(id: String, t: Int) = piece(tc.engine.sim.PieceCatalog.entry(id)!!.piece(turn = t)!!)

    /** APP-201: a piece on several cells is drawn whole and turned round looks different, though its cells are the same. */
    @Test fun aPieceWithAFrontLooksDifferentTurnedRound() {
        for (id in listOf("wrecked-tank", "wrecked-transport", "wrecked-gun", "wrecked-cart", "statue-saint", "statue-angel", "statue-horseman", "gun-deck")) for (t in 0..1) {
            val a = entry(id, t); val b = entry(id, t + 2)
            assertEquals(a.width to a.height, b.width to b.height)
            val differ = (0 until a.width * a.height).count { a.getPixel(it % a.width, it / a.width) != b.getPixel(it % a.width, it / a.width) }
            assertTrue("$id turned $t and ${t + 2}: $differ pixels differ", differ > 150)
        }
    }

    /** A window that shows one cell of a tank shows the same there as the whole table does. */
    @Test fun aPieceIsDrawnWhenAnyOfItIsInTheWindow() {
        val p = tc.engine.sim.PieceCatalog.entry("wrecked-tank")!!.piece()!!; val c = 48f
        val board = Maps.board(tc.engine.sim.MapLayout("p", "P", p.w + 2, p.h + 2, listOf(tc.engine.sim.Placement(p, 1, 1, single = true)), zone = 0))
        val all = table(board, c, props = false)
        val some = draw(all.width, all.height) { drawGround(board, c, pen, true, false, 2..2, 2..2) }
        assertTrue((100 until 140).all { y -> (100 until 140).all { x -> all.getPixel(x, y) == some.getPixel(x, y) } })
    }

    @Test fun wireRunsAlongItsPiece() {
        val wide = piece(tc.engine.sim.TerrainPieces.wireField(7, 2)); val tall = piece(tc.engine.sim.TerrainPieces.wireField(7, 2).rotated90())
        // the middle of the first cell of each: the same wire, a quarter round
        assertTrue((0 until 44 * 44).count { wide.getPixel(50 + it % 44, 50 + it / 44) != tall.getPixel(50 + it % 44, 50 + it / 44) } > 300)
    }

    /** SCENARIOS-35: the map builder leaves the loose things out: the ground still shows, and a piece set down changes nothing far from it. */
    @Test fun withoutLooseThingsTheFarCornerStaysAsItWas() {
        val pillar = tc.engine.sim.PieceCatalog.entry("pillar")!!.piece()!!
        fun board(s: tc.engine.sim.Setting, placed: Boolean) = Maps.board(tc.engine.sim.MapLayout("p", "P", 36, 36,
            if (placed) listOf(tc.engine.sim.Placement(pillar, 1, 1, single = true)) else emptyList(), zone = 0, setting = s))
        fun far(s: tc.engine.sim.Setting, placed: Boolean, loose: Boolean): List<Int> {
            val bmp = table(board(s, placed), 8f, props = false, loose = loose)
            val all = IntArray(96 * 96); bmp.getPixels(all, 0, 96, bmp.width - 96, bmp.height - 96, 96, 96)
            return all.toList()
        }
        val plain = far(tc.engine.sim.Setting.PLAIN, false, false)
        for (s in tc.engine.sim.Setting.entries) {
            if (s != tc.engine.sim.Setting.PLAIN) assertTrue("$s shows", far(s, false, false) != plain)
            assertEquals("$s", far(s, false, false), far(s, true, false))
        }
    }
}
