package tc.engine.sim

import tc.engine.play.WholePiece
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** SCENARIOS-20 P3: the pieces of stations, factories, docks and villas (Rulebook p.28-32, p.84), and tables set piece by piece, with no twin sides. */
class PlacePiecesTest {
    private val raised = listOf(TerrainPieces.railwayWagon() to 3, TerrainPieces.stationPlatform(8) to 3, TerrainPieces.stationPlatform(12) to 3, TerrainPieces.waterTower() to 5, TerrainPieces.quayCrane() to 5,
        TerrainPieces.terrace() to 3, TerrainPieces.terrace(12) to 3, TerrainPieces.windmillStump() to 5)
    private fun alone(p: Piece) = Maps.board(MapLayout("p", "P", p.w + 8, p.h + 8, listOf(Placement(p, 4, 4, single = true)), zone = 0, mirror = false))
    private fun set(id: String, vararg pl: Placement, mirror: Boolean = false) = MapLayout(id, id, 48, 36, pl.toList(), mirror = mirror)

    /** Rulebook p.15 (Model Placement): the biggest bases find room on every roof, platform and tower. */
    @Test fun aSixtyMillimetreBaseStandsOnTopOfEach() {
        for ((flat, top) in raised) for (t in 0..3) {
            val b = alone(flat.turned(t)); val map = b.clearanceFor(60)
            val tops = (0 until b.width).flatMap { x -> (0 until b.height).map { Pos(x, it) } }.filter { b.groundAt(it) == top && b.obstacleAt(it) == 0 }
            assertTrue(tops.any { map.stopsIn(it) && map.height(it).toDouble() == top.toDouble() }, "${flat.name} ${flat.w}x${flat.h} turned $t")
        }
    }

    /** Rulebook p.29: flat ground stands at 3" or more; what is lower is a step of a ramp or a stair, each 1" over the last. */
    @Test fun nothingFlatLiesBetweenTheTableAndThreeInches() {
        for ((p, top) in raised) for ((at, c) in p.cells) if (c.h in 1 until top) {
            val round = listOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1).map { (dx, dy) -> p.cells[Pos(at.x + dx, at.y + dy)]?.h ?: 0 }
            assertTrue(round.any { it == c.h + 1 } && round.any { it == c.h - 1 }, "${p.name} $at")
        }
    }

    /** Rulebook p.84: the wagons are 8" x 4", their flat tops Open Ground, reached by a ladder on both sides. */
    @Test fun aWagonHasALadderOnEachLongSide() {
        val p = TerrainPieces.railwayWagon()
        assertEquals(8 to 4, p.w to p.h); assertTrue(p.cells.values.all { it.t == Terrain.OPEN && it.h == 3 })
        assertEquals(setOf(0, 3), alone(p).ladders.map { it.y - 4 }.toSet())
    }

    @Test fun aCanalPlaysAsATrenchAndABargeCrossesIt() {
        assertEquals(TerrainPieces.dugTrenchV(12, 3).cells, TerrainPieces.canal(12, 3).cells)
        val l = PlayerMaps.done(MapEdit.place(PlayerMaps.unmirrored, PlayerMaps.piece("canal", "12x3", 1), 12, 12)).layout
        assertTrue(MapEdit.place(PlayerMaps.unmirrored, PlayerMaps.piece("barge"), 12, 12) is EditResult.Refused, "a barge lies over a canal")
        val on = (10..20).firstNotNullOfOrNull { x -> (10..20).firstNotNullOfOrNull { y -> (MapEdit.place(l, PlayerMaps.piece("barge"), x, y) as? EditResult.Done)?.layout } }
        val b = Maps.board(assertNotNull(on))
        assertEquals(24, b.decks.size); assertTrue(b.decks.keys.all { b.at(it.flat) == Terrain.TRENCH && b.heightAt(it) == 0 })
    }

    /** What a piece is drawn as goes with it: turned, saved in a file, on the board; and it tells two pieces of the same cells apart. */
    @Test fun aPieceKeepsWhatItIsDrawnAs() {
        for (p in TerrainPieces.scenarios20 + TerrainPieces.barge()) {
            for (t in 0..3) assertEquals(p.dress, p.turned(t).dress, p.name)
            // a barge lies over a canal
            val barge = p.dress == Dress.BARGE; val canal = TerrainPieces.canal(12, 3).turned(1); val deep = canal.cells.filterValues { it.h == -3 }.keys
            val l = if (barge) set("d", Placement(canal, 12, 12, single = true, id = "c"), Placement(p, 12 + deep.minOf { it.x }, 12 + deep.minOf { it.y }, single = true, id = "d")) else set("d", Placement(p, 12, 12, single = true, id = "d"))
            assertEquals(p.dress, MapIo.fromJson(MapIo.toJson(l)).placements.last().piece.dress, p.name)
            val b = Maps.board(l); assertEquals(p.dress, b.features.single { it.id == "d" }.dress, p.name)
            if (p.dress != null && p.dress != Dress.STONEWORK && p.dress != Dress.CANAL) assertTrue(WholePiece.of(b).isNotEmpty(), "${p.name} has parts of its own")
        }
        assertEquals("canal", PieceCatalog.identify(TerrainPieces.canal(8, 2).with(name = "The cut"))!!.id)
        assertEquals("trench", PieceCatalog.identify(TerrainPieces.dugTrenchV(8, 2).with(name = "The cut"))!!.id)
        assertEquals("scaffold-tower", PieceCatalog.identify(TerrainPieces.scaffoldTower(4, 5).with(name = "Tower"))!!.id)
    }

    @Test fun aTableOfSinglePiecesNeedsNoTwins() {
        val pieces = arrayOf(Placement(TerrainPieces.railwayWagon(), 12, 4, single = true), Placement(TerrainPieces.boiler(), 30, 20, single = true), Placement(TerrainPieces.terrace(), 20, 26, single = true))
        fun check(l: MapLayout) = MapValidator.validate(l).checks.filter { it.id == "half-turn-symmetry" }
        assertEquals(emptyList(), check(set("alone", *pieces)))
        assertTrue(MapValidator.validate(set("alone", *pieces)).hardFailures.none { it.id in MapValidator.BLOCKING })
        // a table of twins with one piece out of its place still fails
        assertFalse(check(set("twins", *pieces, mirror = true)).single().passed)
        assertTrue(check(set("pairs", Placement(TerrainPieces.railwayWagon(), 12, 4), mirror = true)).single().passed)
    }

    /** A piece in one zone alone: both zones keep the same trenches, clear of it, and models leave both. */
    @Test fun aPieceInOneZoneLeavesBothTheirTrenches() {
        val l = MapLayout("z", "z", 48, 36, listOf(Placement(TerrainPieces.boiler(), 2, 14, single = true, id = "z")), mirror = false)
        val b = Maps.board(l)
        fun rows(left: Boolean) = b.features.filter { Maps.isZoneTrench(it) }.flatMap { it.cells }.filter { (it.x < b.width / 2) == left }.map { it.y }.toSet()
        assertTrue(rows(true).isNotEmpty()); assertEquals(rows(true), rows(false).map { b.height - 1 - it }.toSet())
        assertTrue(MapValidator.validate(l).hardFailures.none { it.id == "zone-exit" || it.id == "zones-connected" || it.id == "no-overlap" }, MapValidator.validate(l).summary())
    }
}
