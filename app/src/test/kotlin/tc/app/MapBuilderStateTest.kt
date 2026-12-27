package tc.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import tc.engine.i18n.Lang
import tc.engine.i18n.Tr
import tc.engine.sim.EditRefusal
import tc.engine.sim.MapEdit
import tc.engine.sim.MapIo
import tc.engine.sim.MapLayout
import tc.engine.sim.Maps
import tc.engine.sim.Piece
import tc.engine.sim.PieceCatalog
import tc.engine.sim.Pos
import tc.engine.sim.Setting

/** APP-199: the map builder's editor without its screen. */
class MapBuilderStateTest {
    private val saved = ArrayList<MapLayout>()
    private fun editor(l: MapLayout = MapEdit.empty("own-t", "T")) = MapBuilderState(l) { saved += it }
    private fun piece(id: String, size: String? = null): Piece = PieceCatalog.entry(id)!!.let { if (size == null) it.piece()!! else it.piece(size)!! }
    private fun MapBuilderState.put(p: Piece, x: Int, y: Int): Boolean { hold(p); return placeAt(x + p.w / 2f, y + p.h / 2f) }

    @Test fun aPieceIsPlacedWithItsTwinSelectedAndSaved() {
        val st = editor(); val p = piece("scaffold-tower")
        st.hold(p)
        st.hover(10f to 10f)
        assertTrue(st.ghost!!.fits)
        assertTrue(st.placeAt(10f, 10f))
        val s = st.stand!!
        assertEquals(Pos(8, 8), Pos(s.x, s.y))
        assertFalse(s.twin)
        assertNull(st.held)
        assertEquals(2, st.stands.size)
        val twin = st.stands.first { it.twin }
        assertEquals(Pos(36 - 8 - p.w, 36 - 8 - p.h), Pos(twin.x, twin.y))
        assertSame(st.layout, saved.last())
        Maps.board(st.layout)
    }

    @Test fun aRefusedPieceStaysInHandAndSaysWhy() {
        val st = editor(); val p = piece("scaffold-tower")
        assertTrue(st.put(p, 8, 8))
        val before = st.layout
        assertFalse(st.put(p, 9, 9))
        assertEquals("half on a deck", EditRefusal.NOT_ON_PIECE, st.refusal)
        assertEquals(EditRefusal.NOT_ON_PIECE, st.ghost!!.reason)
        assertNotNull(st.held)
        assertSame(before, st.layout)
        assertEquals(1, saved.size)
        // at the table's edge a piece is moved in, not refused
        assertTrue(st.placeAt(20f, 0f))
        assertEquals(0, st.stand!!.y)
        st.put(piece("pillar"), 12, 25)
        assertFalse(st.put(piece("pillar"), 12, 25))
        assertEquals(EditRefusal.OVERLAP, st.refusal)
    }

    @Test fun aPieceIsDraggedFromWhereItIsHeldAndGoesBackWhenItDoesNotFit() {
        val st = editor(); val p = piece("scaffold-tower")
        st.put(p, 8, 2); st.put(p, 8, 10)
        val before = st.layout
        st.startMove(8.5f, 10.5f)          // held by its corner
        st.moveTo(8.5f, 3.5f)
        assertFalse(st.ghost!!.fits)
        st.drop()
        assertSame(before, st.layout)
        assertEquals(EditRefusal.NOT_ON_PIECE, st.refusal)
        st.startMove(8.5f, 10.5f); st.moveTo(9.5f, 15.5f); st.drop()
        assertEquals(Pos(9, 15), st.stand!!.let { Pos(it.x, it.y) })
        assertNull(st.refusal)
        // by its twin: the twin is where the finger left it
        val twin = st.stands.first { it.id == st.selected!!.id && it.twin }
        st.select(Picked(twin.id, true))
        st.startMove(twin.x + 0.5f, twin.y + 0.5f); st.moveTo(twin.x + 0.5f, twin.y + 3.5f); st.drop()
        assertTrue(st.stand!!.twin)
        assertEquals(twin.y + 3, st.stand!!.y)
        // let go where it was: nothing to undo
        val n = saved.size
        st.startMove(st.stand!!.x + 1f, st.stand!!.y + 1f); st.drop()
        assertEquals(n, saved.size)
    }

    @Test fun turnSizeCopyAndDelete() {
        val st = editor()
        st.put(piece("hedge", "4"), 10, 10)
        val before = st.stand!!.piece
        st.turn()
        assertEquals(before.w to before.h, st.stand!!.piece.h to st.stand!!.piece.w)
        st.resize("8")
        assertEquals("8", st.size)
        assertEquals(listOf("4", "6", "8"), st.sizes.map { it.ref!!.size })
        st.copy()
        assertEquals(4, st.stands.size)
        assertEquals("8" to 8, st.size to maxOf(st.stand!!.piece.w, st.stand!!.piece.h))
        st.remove()
        assertNull(st.selected)
        assertEquals(2, st.stands.size)
        st.put(piece("pillar"), 20, 20)
        st.turn()
        assertEquals(EditRefusal.SAME_TURNED, st.refusal)
    }

    @Test fun anObjectiveStandsOnlyWhereItCan() {
        val st = editor()
        st.put(piece("hedge"), 10, 2)
        assertFalse(st.canMark)
        st.put(piece("redoubt"), 9, 8)
        assertTrue(st.canMark)
        st.mark(true)
        assertTrue(st.isMarked)
        assertEquals(2, st.board.objectiveFeatures.size)
        st.mark(false)
        assertEquals(0, st.board.objectiveFeatures.size)
    }

    @Test fun mirrorOffAndOnAgain() {
        val st = editor(); val p = piece("scaffold-tower")
        st.put(p, 8, 8)
        st.setMirror(false)
        assertFalse(st.layout.mirror)
        assertEquals(2, st.layout.placements.size)
        st.put(p, 25, 2)
        assertEquals("alone", 3, st.stands.size)
        st.setMirror(true)
        assertEquals("the right half is replaced", 2, st.stands.size)
        assertEquals(0, st.dropped)
        st.undo()
        assertEquals(3, st.stands.size)
        assertFalse(st.layout.mirror)
    }

    @Test fun undoAndRedoGoFiftyStepsAndSaveEach() {
        val st = editor(); val p = piece("pillar")
        st.put(p, 10, 0)
        for (y in 1..55) { st.startMove(10.5f, y - 0.5f); st.moveTo(10.5f, y.coerceAtMost(30) + (if (y > 30) (y % 2) else 0) + 0.5f); st.drop(); st.select(st.stands.first { !it.twin }.let { Picked(it.id) }) ; if (y > 30) st.turn() }
        var steps = 0
        while (st.canUndo) { st.undo(); steps++ }
        assertTrue("$steps", steps in 30..MapBuilderState.STEPS)
        val n = saved.size
        st.redo()
        assertEquals(n + 1, saved.size)
        assertSame(st.layout, saved.last())
        assertTrue(st.canRedo && st.canUndo)
        st.put(p, 20, 30)
        assertFalse("a new change ends the redo", st.canRedo)

        val many = editor()
        many.put(p, 10, 10)
        repeat(60) { many.setMirror(it % 2 == 1) }
        steps = 0
        while (many.canUndo) { many.undo(); steps++ }
        assertEquals(MapBuilderState.STEPS, steps)
    }

    @Test fun aTapTakesTheUpperPieceThenTheOneUnderIt() {
        val st = editor(TableLike.docks())
        val boards = st.stands.first { it.id == "gates-1" && !it.twin }
        val x = boards.x + 0.5f; val y = boards.y + 0.5f
        st.pickAt(x, y)
        assertEquals("gates-1", st.selected!!.id)
        st.pickAt(x, y)
        assertTrue(st.selected!!.id.startsWith("canal"))
        st.pickAt(x, y)
        assertEquals("gates-1", st.selected!!.id)
        val e = editor(); e.put(piece("pillar"), 20, 5); e.select(null)
        e.pickAt(21.8f, 5.5f)
        assertNull("beside it", e.selected)
        e.pickAt(21.8f, 5.5f, reach = 1f)
        assertNotNull("within a finger's width", e.selected)
    }

    private fun checkedOf(l: MapLayout) = Checked(l, tc.engine.sim.TableCheck.of(l))
    private object TableLike { fun docks() = tc.engine.sim.Places.canalDocks.with(id = "own-docks") }

    @Test fun everyBuiltInTableOpensUnchangedAndIsChecked() {
        for (l in Maps.all) {
            val st = editor(l)
            assertTrue(l.id, st.layout.placements.all { it.id != null })
            assertEquals(l.id, l.mirror, st.layout.mirror)
            assertEquals(l.id, Maps.board(l).features.size, st.board.features.size)
            assertEquals(MapIo.toJson(l).length > 0, true)
        }
        val c = checkedOf(tc.engine.sim.Places.crossroads)
        assertNull(c.lines.firstOrNull { it.blocks })
        assertTrue(c.fits.any { it.id == "I" })
        val none = checkedOf(MapEdit.empty("own-e", "E"))
        assertEquals(MapState.WARNINGS, none.state)
    }

    @Test fun aScenarioThatNeedsMoreObjectivesSaysSo() {
        val st = editor()
        st.put(piece("redoubt"), 9, 8); st.mark(true)
        val c = checkedOf(st.layout)
        val m = c.misfits.single { it.scenario.id == "I" }
        assertEquals(5 to 2, m.need to m.have)
        assertTrue(c.lines.any { it.key == "objective-count" && it.cells.isNotEmpty() })
    }

    @Test fun everyRandomTableCanBeEdited() {
        for (seed in 1L..4L) { val st = editor(TableLikeRandom.of(seed)); assertTrue(st.stands.size > 10) }
    }
    private object TableLikeRandom { fun of(seed: Long) = tc.engine.sim.randomTable(seed, checked = false) }

    /** Every name, size, reason and check has its text in both languages, and no two sizes of a piece read the same. */
    @Test fun everythingHasItsText() {
        for (lang in Lang.entries) Tr.with(lang) {
            val keys = PieceCatalog.entries.map { it.nameKey } + EditRefusal.entries.map { "ui.maps.no.${it.name.lowercase()}" } + PieceCatalog.palette.keys.map { "ui.maps.group.${it.name.lowercase()}" } +
                MapState.entries.map { "ui.maps.state.${it.name.lowercase()}" } +
                Setting.entries.map { "ui.maps.ground.${it.name.lowercase()}" } + listOf("ui.maps.ground", "ui.maps.ground.note")
            assertEquals(emptyList<String>(), keys.filter { it !in Tr.catalog(lang) })
            assertEquals(PieceCatalog.entries.size, PieceCatalog.entries.map { Tr.t(it.nameKey) }.toSet().size)
            assertEquals(Setting.entries.size, Setting.entries.map { Tr.t("ui.maps.ground.${it.name.lowercase()}") }.toSet().size)
            for (e in PieceCatalog.entries) { val s = e.offered.map { sizeText(e.piece(it.key)!!) }; assertEquals("${e.id} $s", s.size, s.toSet().size) }
        }
        val source = java.io.File("../engine/src/main/kotlin/tc/engine/sim/MapValidator.kt").readText()
        val ids = Regex("(?:check|MapCheck)\\(\"([a-z0-9-]+)\"").findAll(source).map { it.groupValues[1] }.toSet() + Regex("(?:check|MapCheck)\\(\"([a-z-]+)-\\$").findAll(source).map { it.groupValues[1] } + setOf("table-size", "feature-ids")
        assertTrue(ids.size > 20)
        assertEquals(emptyList<String>(), (ids - "objectives-placed-first").filter { "ui.maps.check.$it" !in Tr.catalog(Lang.EN) })
    }

    @Test fun everyPieceOfThePaletteHasAPicture() {
        for (e in PieceCatalog.palette.values.flatten()) for (s in e.offered) { val p = e.piece(s.key)!!; assertEquals("${e.id} ${s.key}", p.w to p.h, pieceBoard(p).let { it.width to it.height }) }
    }

    /** The board has rims and parapets the layout has not: every cell of the layout is found again from the board's middle of it. */
    @Test fun theBoardsPlacesAreTheLayouts() {
        val l = tc.engine.sim.Places.crossroads
        for (x in 0 until l.w) assertEquals(x + 0.5f, layoutX(l, Maps.toBoard(l, Pos(x, 0)).x + 0.5f), 0.001f)
        assertEquals(6f, layoutX(l, 9f), 0f)
        assertEquals(30f, layoutX(l, 35f), 0f)
    }

    /** SCENARIOS-35: a ground is one step of undo, saved once, and leaves the selection alone. */
    @Test fun theGroundIsChosenUndoneAndSaved() {
        val st = editor()
        assertTrue(st.put(piece("pillar"), 12, 25))
        val picked = st.selected; val before = saved.size
        st.setGround(Setting.FOREST)
        assertEquals(Setting.FOREST, st.layout.setting)
        assertEquals(before + 1, saved.size)
        assertEquals(picked, st.selected)
        st.setGround(Setting.FOREST)
        assertEquals("the same one again", before + 1, saved.size)
        st.undo()
        assertEquals(Setting.PLAIN, st.layout.setting)
        assertEquals(1, st.layout.placements.size)
        st.redo()
        assertEquals(Setting.FOREST, st.layout.setting)
    }
}
