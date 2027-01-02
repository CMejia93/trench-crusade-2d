package tc.app

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import tc.engine.play.Fx
import tc.engine.play.HeightCut
import tc.engine.play.ModelView
import tc.engine.play.SpriteAtlas
import tc.engine.play.TableCamera
import tc.engine.play.TableSprites
import tc.engine.play.V3
import tc.engine.play.ViewState
import tc.engine.sim.AttackFx
import tc.engine.sim.BlastAt
import tc.engine.sim.BlastShape
import tc.engine.sim.Board
import tc.engine.sim.Deck
import tc.engine.sim.Motion
import tc.engine.sim.Pos
import tc.engine.sim.Pt
import tc.engine.sim.Status
import tc.engine.sim.StrikeFx
import tc.engine.sim.Terrain

/** APP-120: the 3D table's renderer, shared by Android and the web, on a graphics card that only keeps count ([FakeGpu]). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class TableRendererTest {
    private fun board(fires: Set<Pos> = setOf(Pos(3, 3))) = Board(20, 12, List(240) { if (it == 70) Terrain.WALL else Terrain.OPEN }, List(240) { 0 }, fire = fires)
    private fun mv(id: Int, x: Int, y: Int, modelId: String = "") = ModelView(id, 'a', "m$id", id % 2 == 0, Pos(x, y), Status.ACTIVE, 0, 6, false, 30, modelId = modelId)
    private val two = listOf(mv(0, 2, 5), mv(1, 14, 5))
    private fun view(models: List<ModelView> = two) = ViewState.EMPTY.copy(models = models)

    private class Sheets : SheetSource {
        val here = HashMap<String, String>()
        override val names = setOf("praetor")
        override var arrived = 0
        override fun key(sheet: String, weaponIds: Collection<String>) = here[sheet]
        override fun cut(sheet: String, weaponIds: Collection<String>) = SheetCut(here.getValue(sheet), atlas, ImageBitmap(96, 96))
        private val atlas = SpriteAtlas.parse("""{"model":"praetor","image":"praetor.png","frameWidth":96,"frameHeight":96,"anchor":{"x":48,"y":80},"figurePx":60,"animations":{"idle":{"row":0,"frames":1,"fps":4,"loop":true}},"attacks":{}}""")
    }

    private fun ring(red: Float, held: Boolean = true) = TableRenderer.ObjectiveRing(setOf(Pos(8, 8), Pos(9, 8), Pos(9, 9)), red, 0f, 1f, held)
    private val balls = HashMap<Board, BlastShape>()

    /** Everything a match can put on the table. */
    private fun fill(r: TableRenderer, b: Board, models: List<ModelView> = two) {
        r.setBoard(b); r.setCamera(TableCamera(b.width, b.height)); r.setModels(models, 0, b)
        r.setHighlights(1, listOf(TableRenderer.Mark(Pos(5, 5), 1f, 0f, 0f, 0.3f, strike = true)), b)
        r.setObjectives(1, listOf(ring(0f), ring(1f, held = false)), b)
        r.setBaseDiscs(listOf(TableRenderer.BaseDisc(Pos(2, 5), 2.5, 5.5, 0.5, 0f, 0f, 1f, 0.4f)), b)
        r.setRanges(1, listOf(TableRenderer.Range(listOf(listOf(Pt(200, 200), Pt(600, 200), Pt(600, 600), Pt(200, 600))), 0f, 0f, 1f, 0.2f, true)), b)
        r.setBlast(balls.getOrPut(b) { BlastShape.of(b, BlastAt(10.0, 0.5, 6.0, 3.0, 1.0)) }, floatArrayOf(1f, 0f, 0f), b)
        r.setGhosts(0, listOf(TableSprites.standee(-1, b, Pos(4, 5), 25), TableSprites.standee(-2, b, Pos(6, 5), 25)), 1)
    }

    @Test fun everythingMadeIsGivenBack() {
        val g = FakeGpu(); val r = TableRenderer(g, Sheets()); g.open()
        val b = board(); fill(r, b); g.refresh(5)
        // a new board, as when a fire is lit
        val lit = board(setOf(Pos(3, 3), Pos(9, 9))); fill(r, lit); g.refresh(5)
        // a shot that hits, a grenade that misses, a walk, and a followed shot
        val v = view()
        for ((i, m) in listOf(
            Motion.Strike(0, 1, "w", true, "DOWN", Status.ACTIVE, StrikeFx(AttackFx.RIFLE)),
            Motion.Strike(0, 1, "w", true, "MISS", Status.ACTIVE, StrikeFx(AttackFx.GRENADE, blast = 3), landedAt = Pos(12, 5)),
            Motion.Strike(0, 1, "w", true, "OUT OF ACTION", Status.ACTIVE, StrikeFx(AttackFx.FLAME, fire = true)),
            Motion.Travel(0, listOf(Pos(2, 5), Pos(3, 5), Pos(4, 5)), "move"),
        ).withIndex()) {
            val fx = Fx(i + 1, m, 1000, false, "")
            for (ms in 0..1000 step 100) { r.setMotion(fx, uptimeMillis() - ms, v, lit); g.refresh() }
        }
        r.setMotion(null, null, v, lit)
        r.followShot(listOf(V3(2.0, 1.0, 5.0), V3(8.0, 2.0, 5.0), V3(14.0, 1.0, 5.0)), 5000, lit); g.refresh(3)
        r.turnFollow(2.0, 0.5); r.zoomFollow(1.5); g.refresh(3); r.stopFollow()
        r.setModels(listOf(two[1]), null, lit); g.refresh(3)
        r.setHighlights(2, emptyList(), lit); r.setBlast(null, floatArrayOf(1f, 0f, 0f), lit)
        assertTrue(g.alive.isNotEmpty())
        r.destroy()
        assertEquals("left on the graphics card", emptyList<GpuHandle>(), g.alive.toList())
        assertTrue(g.closed)
    }

    @Test fun openingAndClosingTheTableAgainAndAgainLeavesNothing() {
        repeat(3) { val g = FakeGpu(); val r = TableRenderer(g, Sheets()); g.open(); fill(r, board()); g.refresh(2); r.destroy(); assertEquals(0, g.alive.size) }
    }

    @Test fun nothingIsMadeAgainWhenNothingChanged() {
        val g = FakeGpu(); val r = TableRenderer(g, Sheets()); g.open()
        val b = board(); fill(r, b); g.refresh(10)
        val made = g.made
        repeat(5) { fill(r, b); g.refresh() }
        assertEquals(made, g.made)
        assertEquals("a table at rest draws no frame", 0, g.refresh(30))
        r.destroy()
    }

    /** APP-242: the border of an objective is made again when its owner or a colour changes, and not otherwise. */
    @Test fun anObjectivesBorderFollowsItsOwnerAndTheColours() {
        val g = FakeGpu(); val r = TableRenderer(g, Sheets()); g.open(); val b = board(); r.setBoard(b)
        fun corners() = g.nodes.filter { it.inst.material == GpuMaterial.HIGHLIGHT }.map { (it.v as FakeGpu.Vertices).count }
        r.setObjectives(listOf(0, "blue"), listOf(ring(0f)), b)
        val solid = corners().single(); val made = g.made; val node = g.nodes.last()
        r.setObjectives(listOf(0, "blue"), listOf(ring(0f)), b); assertEquals("the same key", made, g.made)
        r.setObjectives(listOf(0, "pink"), listOf(ring(1f)), b); assertTrue("another colour", node !in g.alive); assertEquals(solid, corners().single())
        r.setObjectives(listOf(-1, "pink"), listOf(ring(1f, held = false)), b); assertTrue("nobody's is dashed", corners().single() > solid)
        val again = board(setOf(Pos(9, 9))); val was = g.nodes.last { it.inst.material == GpuMaterial.HIGHLIGHT }
        r.setObjectives(listOf(-1, "pink"), listOf(ring(1f, held = false)), again); assertTrue("another board", was !in g.alive)
        r.setObjectives(emptyList<Int>(), emptyList(), again); assertEquals(emptyList<Int>(), corners())
        r.destroy(); assertEquals(0, g.alive.size)
    }

    @Test fun aRefusedFrameIsAskedForAgain() {
        val g = FakeGpu(); val r = TableRenderer(g, Sheets()); g.open()
        val b = board(); fill(r, b); g.takes = false
        assertEquals("asked at every refresh", 20, g.refresh(20))
        g.takes = true
        assertEquals("then the frames a change needs", 4, g.refresh(20))
        r.destroy()
    }

    @Test fun nothingIsDrawnWithoutASurfaceOrOffTheScreen() {
        val g = FakeGpu(); val r = TableRenderer(g, Sheets())
        fill(r, board()); assertEquals(0, g.refresh(5))
        g.open(); assertTrue(g.refresh(5) > 0)
        r.setShown(false); r.setCamera(TableCamera(20, 12, zoom = 2.0)); g.refresh()
        assertEquals(0, g.refresh(5))
        r.setShown(true); assertTrue(g.refresh(5) > 0)
        r.destroy()
    }

    /** APP-204: the Eye view's table is built beside the old one, which shows until then; one asked for before the last is dropped. */
    @Test fun aTableForTheEyeViewReplacesTheOldOneWhenItIsReady() {
        val g = FakeGpu(); val r = TableRenderer(g, Sheets()); g.open()
        val b = board(); r.setBoard(b)
        fun tables() = g.nodes.filter { it.inst.material == GpuMaterial.TERRAIN }
        val first = tables().single()
        r.setBoard(b, over = setOf(Pos(10, 3))); r.setBoard(b)
        assertEquals(listOf(first), tables())
        g.finishWork()
        val last = tables().single(); assertTrue(last !== first)
        r.setBoard(b, over = setOf(Pos(10, 3))); r.destroy(); g.finishWork()
        assertEquals(0, g.alive.size)
    }

    /** APP-257: scatter in the way of the aimed target goes once its table is built, comes back with the target gone, and another target it does not hide builds nothing; in one go and in the web's steps. */
    @Test fun whatHidesTheAimedTargetIsBuiltAwayAndComesBack() {
        val b = tc.engine.sim.Maps.board(tc.engine.sim.Maps.all.first()); val m = tc.engine.play.TableMeshes.build(b, decks = false)
        fun lines(n: tc.engine.play.Named, way: V3): tc.engine.play.EyeLines {
            val at = (3 * n.from until 3 * n.to).map { m.indices[it] }.map { V3(m.positions[3 * it].toDouble(), m.positions[3 * it + 1].toDouble(), m.positions[3 * it + 2].toDouble()) }
            val mid = V3((at.minOf { it.x } + at.maxOf { it.x }) / 2 + 0.01, (at.minOf { it.y } + at.maxOf { it.y }) / 2, (at.minOf { it.z } + at.maxOf { it.z }) / 2 + 0.01)
            return tc.engine.play.EyeLines(mid - way, listOf(mid + way), setOf(0))
        }
        val behind = m.named.asSequence().flatMap { n -> listOf(V3(0.0, 0.0, 1.0), V3(1.0, 0.0, 0.0)).map { n.trim to lines(n, it) } }.first { (trim, l) -> l.aside(listOf(m.faces)) == setOf(trim) }.second
        val clear = tc.engine.play.EyeLines(V3(5.0, 40.0, 5.0), listOf(V3(6.0, 40.0, 5.0)), setOf(0))
        for (steps in listOf(false, true)) {
            val g = FakeGpu(steps); val r = TableRenderer(g, Sheets()); g.open(); r.setBoard(b); g.finishWork()
            fun ground() = g.nodes.filter { it.inst.material == GpuMaterial.TERRAIN }
            val first = ground()
            r.setBoard(b, lines = clear); g.finishWork(); assertEquals("nothing in the way", first, ground())
            r.setBoard(b, lines = behind); assertEquals("the old one shows meanwhile", first, ground()); g.finishWork()
            val less = ground(); assertTrue("the scatter is gone", less.none { it in first })
            r.setBoard(b, lines = behind.copy()); g.finishWork(); assertEquals("the same target", less, ground())
            r.setBoard(b); g.finishWork(); assertTrue("it is back", ground().none { it in less })
            r.destroy(); g.finishWork(); assertEquals(0, g.alive.size)
        }
    }

    private fun FakeGpu.table() = nodes.filter { it.inst.material == GpuMaterial.TERRAIN }
    private fun FakeGpu.ceiling() = listOf("ceilLow", "ceilHigh", "ceilFade").map { sets.getValue("${GpuMaterial.TERRAIN.file}.$it").single() }

    /** APP-246: what goes dissolves first, and then the slices show; what comes back takes their place at once and fills in. */
    @Test fun theTerrainAboveTheCeilingGoesAndComesBack() {
        val g = FakeGpu(); val r = TableRenderer(g, Sheets()); g.open()
        val b = Board(20, 12, List(240) { if (it == 70) Terrain.WALL else Terrain.OPEN }, List(240) { 0 }, decks = mapOf(Pos(12, 5, 1) to Deck(3), Pos(13, 5, 1) to Deck(3)))
        fill(r, b); g.refresh(5)
        val (ground, deck) = g.table()
        val open = g.ceiling(); assertEquals(1f, open[2])
        r.setCut(HeightCut(1)); g.refresh(3); assertEquals("nothing before the slices are there", open, g.ceiling())
        g.finishWork(); g.refresh(4)
        g.ceiling().let { (low, high, fade) -> assertTrue("$low $high $fade", low < 0.03f && high == open[1] && fade > 0f && fade < 1f) }
        assertEquals("the deck goes with the rest", listOf(ground, deck), g.table())
        g.refresh(20)
        g.ceiling().let { (low, high) -> assertEquals(low, high) }
        assertTrue(ground in g.table() && deck !in g.table()); assertEquals("the ground and the slice", 2, g.table().size)
        assertEquals("at rest again", 0, g.refresh(30))
        r.setCut(HeightCut.NONE); g.finishWork(); g.refresh(2)
        assertEquals("the slice has gone and the deck is back", 2, g.table().size); assertTrue(g.ceiling()[2] < 0.5f)
        // another choice on the way: it goes on from there
        r.setCut(HeightCut(1)); r.setCut(HeightCut(2)); g.finishWork(); g.refresh(30)
        assertEquals((2.02 * TableRenderer.INCH).toFloat(), g.ceiling()[0], 1e-6f)
        // APP-280: no ceiling and a deck left out: that deck goes, and nothing is sliced
        r.setCut(HeightCut.NONE); g.finishWork(); g.refresh(30); assertEquals(2, g.table().size)
        r.setCut(HeightCut(null, b.decks.keys)); g.finishWork(); g.refresh(30)
        assertEquals("the ground alone", 1, g.table().size); assertEquals(open[0], g.ceiling()[0])
        r.setCut(HeightCut(2)); g.finishWork(); g.refresh(30)
        // a table that is new while it is cut comes cut
        fill(r, Board(20, 12, List(240) { if (it == 70) Terrain.WALL else Terrain.OPEN }, List(240) { if (it == 100) 4 else 0 })); g.refresh(); assertEquals(2, g.table().size)
        r.setCut(HeightCut(1)); r.destroy(); g.finishWork()
        assertEquals(0, g.alive.size)
    }

    /** On the web a sheet comes after its figure is on the table. */
    @Test fun aSheetThatComesLateTakesTheFiguresPlaceOnce() {
        val g = FakeGpu(); val s = Sheets(); val r = TableRenderer(g, s); g.open()
        val b = board(); val models = listOf(mv(0, 2, 5, "praetor"), mv(1, 14, 5)); fill(r, b, models)
        fun figures() = g.nodes.filter { it.inst.material == GpuMaterial.GHOST }.map { it.inst.textures["tex"]!!.image!!.width }
        assertEquals("the stand-in figures", listOf(128, 128), figures())
        s.here["praetor"] = "praetor|"; s.arrived++
        fill(r, b, models); assertEquals(listOf(96, 128), figures().sorted())
        val made = g.made; fill(r, b, models); g.refresh(); assertEquals(made, g.made)
        r.destroy(); assertEquals(0, g.alive.size)
    }

    // APP-252: the ghost of a model while a place is chosen for it

    /** The standing pictures but the fires: each one's width and where it stands. */
    private fun FakeGpu.stood() = nodes.filter { it.inst.material == GpuMaterial.SPRITE && it.shown && it.at != null && it.inst.textures["tex"]?.image?.width in listOf(96, 128) }
        .map { it.inst.textures["tex"]!!.image!!.width to (inches(it.at!![12]) to inches(it.at!![14])) }.toSet()
    private fun inches(metres: Float) = Math.round(metres / 0.0254f * 100) / 100f
    private fun TableRenderer.place(b: Board, m: ModelView, x: Double, z: Double, lost: Boolean = false) {
        setModels(two, null, b); setGhosts(m.id, listOf(TableSprites.standee(PathDraw.GHOST_ID, b, x, z, m.baseMm)), if (lost) 0 else Int.MAX_VALUE, m)
    }

    @Test fun aModelBeingPlacedShowsItsOwnGhost() {
        val g = FakeGpu(); val s = Sheets().also { it.here["praetor"] = "praetor|" }; val r = TableRenderer(g, s); g.open()
        val b = board(); r.setBoard(b); r.setCamera(TableCamera(b.width, b.height)); r.setModels(two, null, b); g.refresh(3)
        val table = g.stood(); assertEquals(2, table.size)
        val m = mv(7, -1, -1, "praetor"); val tint = "${GpuMaterial.SPRITE.file}.tint"
        r.place(b, m, 3.0, 4.0); g.refresh()
        assertEquals("its own sheet, at the place", setOf(96 to (3f to 4f)), g.stood() - table)
        assertEquals(listOf(1f, 1f, 1f, 1f), g.sets[tint]); assertEquals(listOf(0.3f), g.sets["${GpuMaterial.SPRITE.file}.fade"])
        val alive = g.alive.size
        r.place(b, m, 5.25, 4.0); g.refresh()
        assertEquals("it moves along", setOf(96 to (5.25f to 4f)), g.stood() - table); assertEquals(alive, g.alive.size)
        val made = g.made; r.place(b, m, 5.25, 4.0); g.refresh(); assertEquals("nothing is made again", made, g.made)
        r.place(b, m, 9.0, 4.0, lost = true); g.refresh()
        assertTrue("red where it cannot stand", g.sets.getValue(tint).let { it[0] > 1f && it[1] < 0.5f && it[2] < 0.5f })
        // ✕
        r.setGhosts(null, emptyList(), Int.MAX_VALUE); g.refresh(); assertEquals("gone, the table as before", table, g.stood())
        // ✔: the model itself stands there in the same update
        r.place(b, m, 3.5, 4.5); r.setModels(two + m.copy(pos = Pos(3, 4), atX = 3.5f, atY = 4.5f), null, b); r.setGhosts(null, emptyList(), Int.MAX_VALUE); g.refresh()
        assertEquals(table + (96 to (3.5f to 4.5f)), g.stood())
        r.destroy(); assertEquals(0, g.alive.size)
    }

    @Test fun theGhostOfAModelWithoutArtIsTheStandInUntilItComes() {
        for (pieces in listOf(false, true)) {
            val g = FakeGpu(pieces); val s = Sheets(); val r = TableRenderer(g, s); g.open()
            val b = board(); val m = mv(7, -1, -1, "praetor"); r.setBoard(b); r.setCamera(TableCamera(b.width, b.height)); r.setModels(two, null, b); g.finishWork(); g.refresh(3)
            val table = g.stood()
            r.place(b, m, 3.0, 4.0); g.finishWork(); g.refresh(2)
            assertEquals("the stand-in, pieces $pieces", setOf(128 to (3f to 4f)), g.stood() - table)
            s.here["praetor"] = "praetor|"; s.arrived++
            r.place(b, m, 3.0, 4.0); g.finishWork(); g.refresh(2)
            assertEquals("its art, pieces $pieces", setOf(96 to (3f to 4f)), g.stood() - table)
            r.destroy(); assertEquals(0, g.alive.size)
        }
    }

    // APP-240: on the web the table is put up a job a frame, under the 2D map

    private fun FakeGpu.picture() = nodes.map { n -> listOf(n.inst.material, n.priority, n.shown, n.v.let { (it as FakeGpu.Vertices).count }, n.inst.textures["tex"]?.image?.width, n.at?.toList()) }.sortedBy { "$it" }

    @Test fun thePiecesMakeTheSamePicture() {
        val art = Sheets().also { it.here["praetor"] = "praetor|" }; val models = listOf(mv(0, 2, 5, "praetor"), mv(1, 14, 5)); val b = board()
        val whole = FakeGpu(); val r0 = TableRenderer(whole, art); whole.open(); fill(r0, b, models); whole.refresh(5)
        val g = FakeGpu(pieces = true); val r = TableRenderer(g, art); g.open(); fill(r, b, models)
        while (g.waiting.isNotEmpty()) g.turn()
        g.refresh(5)
        assertEquals(whole.picture(), g.picture())
        val made = g.made; fill(r, b, models); g.refresh(); assertEquals("nothing is made again", made, g.made)
        r0.destroy(); r.destroy(); assertEquals(0, g.alive.size)
    }

    @Test fun thePiecesComeOneAFrameAndTheTableShowsOnceAllAreThere() {
        val g = FakeGpu(pieces = true); val s = Sheets().also { it.here["praetor"] = "praetor|" }; val r = TableRenderer(g, s); g.open()
        var shown = 0; r.onOpen = { shown++ }
        fun tables() = g.nodes.count { it.inst.material == GpuMaterial.TERRAIN }
        fun widths() = g.nodes.filter { it.inst.material == GpuMaterial.GHOST }.map { it.inst.textures["tex"]!!.image!!.width }.sorted()
        fill(r, board(), listOf(mv(0, 2, 5, "praetor"), mv(1, 14, 5)))
        assertEquals("the mesh in 2 steps, its sending and the figure's art", 4, g.waiting.size)
        repeat(2) { g.turn(); assertEquals(0, tables()) }
        g.turn(); assertEquals(1, tables()); assertEquals("no figure without a picture", 0, widths().size)
        g.turn(); assertEquals("the art", listOf(96), widths()); g.refresh(); assertEquals("not before every figure is there", 0, shown)
        g.turn(); assertEquals("the stand-in of the one without art", listOf(96, 128), widths()); assertEquals(0, g.waiting.size)
        g.refresh(3); assertEquals(1, shown); assertEquals(1, g.openings)
        r.destroy()
    }

    /** A figure stands on its idle row; the cut of its kit is made once the table shows, in its place. */
    @Test fun theCutsOfTheKitsComeAfterTheTable() {
        val g = FakeGpu(pieces = true); val s = Sheets().also { it.here["praetor"] = "praetor|idle" }; val r = TableRenderer(g, s); g.open()
        val b = board(); val models = listOf(mv(0, 2, 5, "praetor")); fill(r, b, models); g.finishWork()
        s.here["praetor"] = "praetor|gun"; s.arrived++; fill(r, b, models)
        assertEquals("not yet", 0, g.waiting.size)
        g.refresh(); assertEquals(1, g.openings); assertEquals(1, g.waiting.size)
        val sheets = { g.alive.filterIsInstance<FakeGpu.Tex>().count { it.image?.width == 96 } }
        assertEquals(1, sheets()); g.finishWork(); assertEquals(2, sheets())
        assertEquals("the ghosts of its path are still there", 1 + 2, g.nodes.count { it.inst.material == GpuMaterial.SPRITE && it.v.let { v -> (v as FakeGpu.Vertices).count } == 4 && it.inst.textures["tex"]?.image?.width == 96 })
        r.destroy(); assertEquals(0, g.alive.size)
    }

    /** The shaders are still being compiled: the frame is refused, and the 2D map stays. */
    @Test fun theTableDoesNotShowBeforeAWholeFrame() {
        val g = FakeGpu(pieces = true); val r = TableRenderer(g, Sheets()); g.open(); var shown = 0; r.onOpen = { shown++ }
        fill(r, board()); g.takes = false; g.finishWork(); g.refresh(10); assertEquals(0, shown)
        g.takes = true; g.refresh(); assertEquals(1, shown)
        r.destroy()
    }

    /** APP-262: on Android a frame handed over is not a picture yet; the table is drawn on until it is, and opens once. */
    @Test fun theTableOpensOnceItsPictureIsDone() {
        val g = FakeGpu(); val r = TableRenderer(g, Sheets()); g.done = false; g.open(); var shown = 0; var lost = 0; r.onOpen = { shown++ }; r.onLost = { lost++ }
        fill(r, board()); g.refresh(10); assertEquals(0, shown)
        assertEquals("it goes on drawing", 20, g.refresh(20))
        g.done = true; g.refresh(3); assertEquals(1, shown)
        g.refresh(50); assertEquals(1, shown); assertEquals(0, lost)
        r.destroy()
    }

    @Test fun aPictureThatIsNeverDoneOpensAfterTheLimit() {
        val g = FakeGpu(); val r = TableRenderer(g, Sheets()); g.done = false; g.open(); var shown = 0; r.onOpen = { shown++ }
        fill(r, board()); g.refresh(890); assertEquals(0, shown)
        g.refresh(20); assertEquals(1, shown)
        r.destroy()
    }

    /** Back from another app: lost when it leaves, open again with the first picture on the new surface. The web's canvas keeps its picture. */
    @Test fun theTableOpensAgainOnANewSurface() {
        for (web in listOf(false, true)) {
            val g = FakeGpu(pieces = web); val r = TableRenderer(g, Sheets()); g.open(); var shown = 0; var lost = 0; r.onOpen = { shown++ }; r.onLost = { lost++ }
            fill(r, board()); g.finishWork(); g.refresh(3); assertEquals(1, shown)
            r.setShown(false); g.loseSurface(); g.refresh(3); assertEquals(if (web) 0 else 1, lost)
            g.done = false; r.setShown(true); g.open(); g.refresh(5); assertEquals(1, shown)
            g.done = true; g.refresh(3); assertEquals(if (web) 1 else 2, shown); assertEquals(if (web) 0 else 1, lost)
            r.destroy()
        }
    }

    @Test fun aTableChangedWhileItIsBuiltShowsTheLastOne() {
        val g = FakeGpu(pieces = true); val r = TableRenderer(g, Sheets()); g.open()
        val b = board(emptySet()); val lit = board(setOf(Pos(3, 3), Pos(9, 9)))
        fill(r, b); g.turn(); fill(r, lit); g.finishWork()
        assertEquals(1, g.nodes.count { it.inst.material == GpuMaterial.TERRAIN })
        val whole = FakeGpu(); val r0 = TableRenderer(whole, Sheets()); whole.open(); fill(r0, lit)
        assertEquals(whole.nodes.size, g.nodes.size); assertEquals(whole.alive.filterIsInstance<FakeGpu.Light>().size, g.alive.filterIsInstance<FakeGpu.Light>().size)
        r0.destroy(); r.destroy(); assertEquals(0, g.alive.size)
    }

    @Test fun closingWithPiecesWaitingLeavesNothing() {
        for (turns in 0..6) {
            val g = FakeGpu(pieces = true); val s = Sheets().also { it.here["praetor"] = "praetor|" }; val r = TableRenderer(g, s); g.open()
            fill(r, board(), listOf(mv(0, 2, 5, "praetor"))); val late = g.waiting.toList()
            repeat(turns) { g.turn() }
            r.destroy(); assertEquals(0, g.waiting.size); assertEquals("after $turns turns", 0, g.alive.size); assertTrue(late.isNotEmpty())
        }
    }

    @Test fun aCutHasTheRowsTheKitNeeds() {
        fun row(n: Int) = "{\"row\":$n,\"frames\":2,\"fps\":4,\"loop\":true}"
        val a = SpriteAtlas.parse("{\"model\":\"x\",\"image\":\"x.png\",\"frameWidth\":96,\"frameHeight\":96,\"anchor\":{\"x\":48,\"y\":80}," +
            "\"animations\":{\"idle\":${row(0)},\"melee:sword\":${row(1)},\"death\":${row(3)},\"shoot:gun\":${row(2)}},\"attacks\":{\"sword\":[\"melee:sword\"],\"gun\":[\"shoot:gun\"]}}")
        val (from, cut) = SheetCut.rows(a, listOf("gun"))
        assertEquals("rows of the sheet", listOf(0, 2, 3), from.map { it.row })
        assertEquals(mapOf("idle" to 0, "shoot:gun" to 1, "death" to 2), cut.animations.mapValues { it.value.row })
        assertEquals(mapOf("gun" to listOf("shoot:gun")), cut.attacks)
        assertEquals(SheetCut.key("x", listOf("a", "b")), SheetCut.key("x", listOf("b", "a")))
    }

    @Test fun theStandInFigureIsDrawn() {
        val g = FakeGpu(); val r = TableRenderer(g, Sheets()); val b = board(); r.setModels(two, null, b)
        val img = g.nodes.first { it.inst.material == GpuMaterial.GHOST }.inst.textures["tex"]!!.image!!
        assertEquals(128 to 205, img.width to img.height)
        val px = img.toPixelMap()
        assertEquals("clear beside the head", 0f, px[2, 2].alpha, 0f)
        assertEquals("the cloak", 1f, px[64, 180].alpha, 0f)
        r.destroy()
    }

    @Test fun fourPointsGoWhereTheyBelong() {
        val src = floatArrayOf(-320f, -320f, 320f, -320f, 320f, 320f, -320f, 320f)
        val dst = floatArrayOf(410f, 220f, 700f, 260f, 820f, 590f, 150f, 470f)
        val m = fourPoints(src, dst); assertNotNull(m)
        for (i in 0..3) {
            val p = m!!.map(androidx.compose.ui.geometry.Offset(src[2 * i], src[2 * i + 1]))
            assertEquals(dst[2 * i], p.x, 0.01f); assertEquals(dst[2 * i + 1], p.y, 0.01f)
        }
        // the middle of the square lies where the lines between the corners cross
        val o = m!!.map(androidx.compose.ui.geometry.Offset.Zero)
        fun off(a: Int, b: Int) = (dst[2 * b] - dst[2 * a]) * (o.y - dst[2 * a + 1]) - (dst[2 * b + 1] - dst[2 * a + 1]) * (o.x - dst[2 * a])
        assertEquals(0f, off(0, 2) / 500f, 0.01f); assertEquals(0f, off(1, 3) / 500f, 0.01f)
        assertNull("three in a line", fourPoints(src, floatArrayOf(0f, 0f, 1f, 1f, 2f, 2f, 5f, 0f)))
    }
}
