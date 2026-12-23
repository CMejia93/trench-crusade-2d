package tc.engine.sim

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** SCENARIOS-16 parts 2 and 3: quarter turns, and the catalogue of terrain pieces a player builds a table from (Rulebook p.28-32). */
class PieceCatalogTest {
    private fun same(a: Piece, b: Piece) = a.cells == b.cells && a.w == b.w && a.h == b.h && a.sectionRow == b.sectionRow && a.sectionCol == b.sectionCol && a.name == b.name && a.featureKind == b.featureKind

    @Test fun fourQuarterTurnsGiveThePieceBack() {
        for (p in TerrainPieces.all + PieceCatalog.entries.flatMap { e -> e.sizes.map { it.piece } }) {
            assertTrue(same(p, p.turned(4 - 1).rotated90()), p.name)
            assertTrue(same(p.rotated180(), p.turned(2)), "${p.name}: two quarters are a half turn")
            val q = p.rotated90()
            assertEquals(p.h to p.w, q.w to q.h); assertEquals(p.cells.size, q.cells.size)
            for ((at, c) in p.cells) assertEquals(c, q.cells[Pos(p.h - 1 - at.y, at.x, at.up)], "${p.name} $at")
        }
    }

    @Test fun aTurnedTrenchKeepsItsSection() {
        val ns = TerrainPieces.dugTrenchV(8); val ew = ns.rotated90()
        assertNotNull(ns.sectionCol); assertEquals(ns.sectionCol, ew.sectionRow); assertNull(ew.sectionCol)
        val b = Maps.board(MapLayout("t", "T", 20, 20, listOf(Placement(ew, 5, 5, single = true)), zone = 3)).layoutView()
        assertEquals(listOf((0 until ew.w).map { Pos(5 + it, 5 + ew.sectionRow!!) }), b.trenchSections)
        assertEquals(ns.sectionCol, ew.turned(3).sectionCol)
    }

    @Test fun idsAndSizesAreUniqueAndEveryGroupHasPieces() {
        val es = PieceCatalog.entries
        assertEquals(es.size, es.map { it.id }.toSet().size)
        for (e in es) { assertEquals(e.sizes.size, e.sizes.map { it.key }.toSet().size, e.id); assertEquals("piece.${e.id}", e.nameKey) }
        assertEquals(PieceGroup.entries.toList(), PieceCatalog.palette.keys.toList())
        assertTrue(PieceCatalog.palette.values.flatten().count { it.holdsObjective } >= 5)
    }

    /** Every offered size, at every turn, stands on a table, and a marker stands on bare floor where the entry says. */
    @Test fun everyOfferedPieceStandsOnATableAtEveryTurn() {
        for (e in PieceCatalog.palette.values.flatten()) for (s in e.offered) {
            val turns = e.turns(s.key)
            assertEquals(turns.size, turns.map { e.piece(s.key, it)!!.cells }.toSet().size, "${e.id} ${s.key}: its turns differ")
            for (t in turns) {
                val p = e.piece(s.key, t)!!; val name = "${e.id} ${s.key} turned $t"
                assertEquals(PieceRef(e.id, s.key, t), p.ref, name)
                // duckboards lie over a trench
                var l = PlayerMaps.unmirrored
                if (e.id == "duckboards") {
                    l = PlayerMaps.done(MapEdit.place(l, PlayerMaps.piece("trench", "12x3", t + 1), 12, 12)).layout
                    l = (12..26).firstNotNullOfOrNull { x -> (12..26).firstNotNullOfOrNull { y -> (MapEdit.place(l, p, x, y) as? EditResult.Done)?.layout } } ?: throw AssertionError("$name: no room over a trench")
                }
                else { val r = PlayerMaps.done(MapEdit.place(l, p, 12, 12)); l = if (e.holdsObjective) PlayerMaps.done(MapEdit.setMarker(r.layout, r.id!!, true)).layout else r.layout }
                val b = Maps.board(l)
                if (e.holdsObjective) { val m = b.objectiveFeatures.single().objectiveMarker!!; assertTrue(b.standableAt(m) && b.at(m) == Terrain.OPEN && b.obstacleAt(m) == 0, "$name: marker at $m") }
            }
        }
    }

    @Test fun thePiecesOfTheLibraryAndOfEveryTableAreKnown() {
        val unknown = (TerrainPieces.all + Maps.all.flatMap { l -> l.placements.map { it.piece } }).filter { PieceCatalog.identify(it) == null }.map { "${it.name} ${it.w}x${it.h}" }.toSet()
        assertEquals(emptySet(), unknown)
        for (l in Maps.all) for (pl in l.placements) { val r = PieceCatalog.identify(pl.piece)!!; assertEquals(pl.piece.cells, PieceCatalog.entry(r.id)!!.piece(r.size, r.turn)!!.cells, "${l.id} ${pl.piece.name}") }
    }
}
