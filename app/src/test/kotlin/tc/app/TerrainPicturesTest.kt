package tc.app

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import tc.engine.sim.Maps
import tc.engine.sim.PieceCatalog
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** APP-239: the pictures of the ground on the 2D map: painted in slices where there is one thread, and kept. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class TerrainPicturesTest {
    private val strip = android.graphics.BitmapFactory.decodeFile("src/main/assets/terrain/terrain.png", android.graphics.BitmapFactory.Options().apply { inScaled = false })!!
    private val board = Maps.board(Maps.all[0])
    private val one = Density(1f)

    @Before fun load() { TerrainTiles.now = TerrainTiles(strip.asImageBitmap()) }
    @After fun forget() { TerrainTiles.now = null }

    private fun key(props: Boolean = true, icons: Boolean = true) = TerrainKey(board, props, icons, TerrainTiles.now)
    private fun picture(k: TerrainKey) = TerrainPictures.Picture(k, 1f, ImageBitmap(1, 1))

    @Test fun paintedATileAtATimeItIsTheSamePictureAsInOneGo() {
        val c = 20f; val w = (board.width * c).toInt(); val h = (board.height * c).toInt()
        for (props in listOf(true, false)) {
            val whole = ImageBitmap(w, h)
            CanvasDrawScope().draw(one, LayoutDirection.Ltr, Canvas(whole), Size(w.toFloat(), h.toFloat())) { drawGround(board, c, TextPen(), props, props, 0 until board.width, 0 until board.height) }
            var stops = 0
            val sliced = runBlocking { paintSliced(key(props, props), c, one, Duration.ZERO) { stops++ } }
            assertTrue("$stops stops", stops >= board.width * board.height - 1)
            assertTrue("the same picture, props $props", whole.asAndroidBitmap().sameAs(sliced.asAndroidBitmap()))
        }
    }

    // APP-243
    @Test fun aPieceOfThePaletteInSlicesIsTheSamePictureAsInOneGo() {
        val pieces = PieceCatalog.palette.values.flatten().mapNotNull { it.piece() }
        val decked = pieces.first { p -> pieceBoard(p).decks.isNotEmpty() }
        val trench = pieces.first { p -> p.cells.values.any { it.h < 0 } }
        val flat = pieces.first { p -> p.cells.values.all { it.h == 0 } }
        for (p in listOf(flat, decked, trench)) {
            val b = pieceBoard(p); var stops = 0
            val sliced = runBlocking { pieceSliced(b, 24f, one, Duration.ZERO) { stops++ } }
            assertTrue("${p.ref}: $stops stops", stops >= b.width * b.height)
            assertTrue("${p.ref}: the same picture", boardPicture(b, 24f, one).asAndroidBitmap().sameAs(sliced.asAndroidBitmap()))
        }
    }

    @Test fun surfacesCutOneAtATimeAreTheSame() {
        val whole = boardPicture(board, 20f, one)
        var stops = 0
        TerrainTiles.now = runBlocking { TerrainTiles.cut(strip.asImageBitmap()) { stops++ } }
        assertTrue("$stops stops", stops > 1)
        assertTrue(whole.asAndroidBitmap().sameAs(boardPicture(board, 20f, one).asAndroidBitmap()))
    }

    @Test fun aLongSliceStopsNowhere() = runBlocking {
        paintSliced(key(), 4f, one, 60.seconds) { error("stopped") }
        Unit
    }

    @Test fun eachPictureIsPaintedOnceAndKept() = runBlocking {
        val p = TerrainPictures(3); val wanted = listOf(key(), key(props = false), key(props = false, icons = false))
        p.paint(wanted, 4f, one)
        val first = wanted.map { p.of(it)!!.bitmap }
        p.paint(wanted.reversed(), 4f, one)
        for ((k, b) in wanted.zip(first)) assertSame(b, p.of(k)!!.bitmap)
        p.paint(wanted.take(1), 5f, one)
        assertEquals("another size takes the old one's place", 3, p.all.size)
        assertEquals(5f, p.of(wanted[0])!!.cell)
    }

    @Test fun aFullShelfKeepsWhatIsWanted() {
        val p = TerrainPictures(2); val shown = key(); val bare = key(props = false, icons = false); val rest = key(props = false)
        p.add(picture(rest), listOf(rest)); p.add(picture(bare), listOf(rest, bare))
        p.add(picture(shown), listOf(shown, bare))
        assertEquals(setOf(shown, bare), p.all.mapTo(HashSet()) { it.key })
    }

    @Test fun theOldPictureStandsInUntilTheNewOneIsThere() {
        val p = TerrainPictures(3); val old = key(); p.add(picture(old), listOf(old))
        val burning = old.copy(board = board.withPieces(setOf(tc.engine.sim.Pos(20, 20))))
        assertSame("the same table with a piece on it", p.all[0], p.nearest(burning))
        assertNull("another table", p.nearest(old.copy(board = Maps.board(Maps.all[1]))))
        p.add(picture(burning), listOf(burning))
        assertEquals(listOf(burning), p.all.map { it.key })
    }
}
