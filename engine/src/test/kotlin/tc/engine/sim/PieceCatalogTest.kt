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
            assertEquals(turns.size, turns.map { t -> e.piece(s.key, t)!!.let { p -> p.cells to (if (p.front) p.turn else 0) } }.toSet().size, "${e.id} ${s.key}: its turns differ")
            for (t in turns) {
                val p = e.piece(s.key, t)!!; val name = "${e.id} ${s.key} turned $t"
                assertEquals(PieceRef(e.id, s.key, t), p.ref, name)
                // duckboards lie over a trench
                var l = PlayerMaps.unmirrored
                if (e.id == "duckboards" || e.id == "barge") {
                    l = PlayerMaps.done(MapEdit.place(l, if (e.id == "barge") PlayerMaps.piece("canal", "12x3", t + 1) else PlayerMaps.piece("trench", "12x3", t + 1), 12, 12)).layout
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

    /** SCENARIOS-33: a building saved before the places had a look has no dress; it is still known, and the table is drawn. */
    @Test fun aBuildingSavedWithoutADressIsKnownAndDrawn() {
        for (l in Maps.places) {
            val file = MapIo.toFile(l)
            val bare = MapIo.fromFile(file.copy(placements = file.placements.map { p -> if (p.piece.kind == FeatureKind.RUINED_BUILDING.name) p.copy(piece = p.piece.copy(ref = null, dress = null)) else p }))
            for (pl in bare.placements) assertNotNull(PieceCatalog.identify(pl.piece), "${l.id}: ${pl.piece.name} ${pl.piece.w}x${pl.piece.h}")
            val back = MapIo.fromJson(MapIo.toJson(bare)); assertEquals(l.placements.size, back.placements.size, l.id)
            assertTrue(tc.engine.play.TableMeshes.build(Maps.board(back)).positions.isNotEmpty(), l.id)
        }
    }

    private val fronts = listOf("wrecked-tank", "wrecked-transport", "wrecked-gun", "wrecked-cart", "statue-saint", "statue-angel", "statue-horseman", "gun-deck", "wagon-on-side", "boiler")

    /** APP-201: a piece with a front is another piece at each of its four turns, though its cells may be the same at two or all of them. */
    @Test fun aPieceWithAFrontHasFourTurns() {
        for (id in fronts) {
            val e = PieceCatalog.entry(id)!!; val p = e.piece()!!
            assertTrue(p.front, id); assertEquals(listOf(0, 1, 2, 3), e.turns(e.first.key), id)
            assertEquals(listOf(0, 1, 2, 3), (0..3).map { e.piece(turn = it)!!.turn }, id)
            assertEquals(0, p.turned(4 - 1).rotated90().turn); assertEquals(2, p.rotated180().turn)
            for (t in 0..3) assertEquals(t, PieceCatalog.identify(e.piece(turn = t)!!)!!.turn, "$id turned $t is known again")
        }
        for (id in listOf("pillar", "hedge", "crates", "shrine")) assertTrue(!PieceCatalog.entry(id)!!.piece()!!.front, id)
        // a made piece, as the tables have them, that is told apart by its turn alone
        assertEquals(PieceRef("wrecked-tank", "1", 2), PieceCatalog.known(TerrainPieces.wreckedTank().rotated180()).ref)
    }

    /** APP-201: the piece and its half-turn twin look opposite ways, and the feature on the table says so. */
    @Test fun aTwinFacesTheOtherWay() {
        for (id in fronts) for (t in 0..3) {
            val l = PlayerMaps.done(MapEdit.place(PlayerMaps.empty, PlayerMaps.piece(id, turn = t), 12, 8)).layout
            assertEquals(listOf(t, (t + 2) % 4), Maps.board(l).features.filter { it.pairId == l.placements.single().id }.sortedBy { it.id }.map { it.turn }, "$id turned $t")
        }
    }
}
