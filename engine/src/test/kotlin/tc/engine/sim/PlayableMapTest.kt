package tc.engine.sim

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import tc.engine.dice.SeededRng

/** SCENARIOS-16 part 5 (Christian, 2026-12-22: "Warn, block only broken maps"): what stops a player's own table from being played, and what only warns. */
class PlayableMapTest {
    private fun ok(r: EditResult) = PlayerMaps.done(r)
    private fun p(id: String, size: String? = null, turn: Int = 0) = PlayerMaps.piece(id, size, turn)
    private val alone = PlayerMaps.unmirrored
    private fun ids(r: List<MapCheck>) = r.map { it.id }.toSet()
    private fun walls(cells: List<Pos>, w: Int, h: Int, more: Map<Pos, Cell> = emptyMap()) = Piece("Wall", w, h, cells.associateWith { Cell(Terrain.WALL) } + more, kind = FeatureKind.SIGHT_BLOCKER)

    @Test fun everyBuiltInTableAndThePlayersOnesCanBePlayed() {
        for (l in Maps.all + listOf(PlayerMaps.empty, PlayerMaps.crowded, PlayerMaps.fiveObjectives)) assertEquals(emptyList(), MapValidator.playable(l).blocking.map { it.id to it.message }, l.id)
        assertTrue(PlayerMaps.crowded.placements.size >= 15, "crowded: ${PlayerMaps.crowded.placements.size} pieces")
        // SCENARIOS-20: a table built with the mirror off has no twins to miss
        assertFalse("half-turn-symmetry" in ids(MapValidator.playable(PlayerMaps.crowded).warnings))
    }

    /** The book's layout rules (two levels, spacing) are advice: an empty table only warns (Rulebook p.28-32). */
    @Test fun anEmptyTableOnlyWarns() {
        val r = MapValidator.playable(PlayerMaps.empty)
        assertTrue(r.playable); assertTrue("two-levels" in ids(r.warnings), "${ids(r.warnings)}"); assertFalse("half-turn-symmetry" in ids(r.warnings))
    }

    @Test fun aBrokenTableIsBlockedAndSaysWhere() {
        val small = MapValidator.playable(MapLayout("s", "S", 24, 24, emptyList(), zone = 3)); assertEquals(setOf("table-size"), ids(small.blocking))
        fun of(vararg pl: Placement) = MapLayout("x", "X", 36, 36, pl.toList())
        val rocks = p("rocks")
        assertEquals(setOf("no-overlap"), ids(MapValidator.playable(of(Placement(rocks, 9, 9, single = true), Placement(rocks, 9, 9, single = true))).blocking))
        assertEquals(setOf("feature-ids"), ids(MapValidator.playable(of(Placement(rocks, 9, 9, single = true, id = "a"), Placement(rocks, 19, 9, single = true, id = "a"))).blocking))
        assertEquals(setOf("feature-boundaries"), ids(MapValidator.playable(of(Placement(rocks, 35, 35, single = true))).blocking))
        val far = MapValidator.playable(of(Placement(walls((0..35).map { Pos(0, it) }, 1, 36), 17, 0, single = true)))
        assertTrue("zones-connected" in ids(far.blocking), "${ids(far.blocking)}")
    }

    @Test fun anObjectiveNobodyCanReachBlocksTheTable() {
        val ring = (0..4).flatMap { x -> (0..4).map { Pos(x, it) } }.filter { it.x == 0 || it.y == 0 || it.x == 4 || it.y == 4 }
        val inner = (1..3).flatMap { x -> (1..3).map { Pos(x, it) } }.associateWith { Cell(Terrain.OPEN) }
        val l = MapLayout("x", "X", 36, 36, listOf(Placement(walls(ring, 5, 5, inner), 15, 15, single = true, id = "vault", objective = Pos(17, 17))))
        val bad = MapValidator.playable(l).blocking.single { it.id == "objectives-reachable" }
        assertEquals(setOf(Maps.toBoard(l, Pos(17, 17))), bad.cells)
    }

    @Test fun theMarkedCellsAreCellsOfTheBoard() {
        val l = ok(MapEdit.place(alone, p("l-wall"), 9, 9)).layout; val b = Maps.board(l)
        val uneven = MapValidator.playable(MapLayout("x", "X", 36, 36, l.placements, mirror = true)).warnings.single { it.id == "half-turn-symmetry" }
        assertEquals(2 * b.features.single { it.id == "p1" }.cells.size, uneven.cells.size, "the piece and the bare ground across the table")
        assertTrue(uneven.cells.containsAll(b.features.single { it.id == "p1" }.cells))
        var many = l; for (x in listOf(9, 20)) { val r = ok(MapEdit.place(many, p("sandbag-ring", "5-gaps2"), x, 20)); many = ok(MapEdit.setMarker(r.layout, r.id!!, true)).layout }
        val count = MapValidator.playable(many); assertTrue(count.playable); assertEquals(2, count.warnings.single { it.id == "objective-count" }.cells.size)
    }

    /** Whatever the random edits make, the check gives an answer; its time is printed for the plan's Outcome. */
    @Test fun theCheckNeverThrows() {
        val times = ArrayList<Long>(); var blocked = 0
        for (seed in 101L..112L) {
            val rng = SeededRng(seed); var l = PlayerMaps.empty.with(id = "r$seed")
            repeat(60) { (PlayerMaps.randomEdit(l, rng) as? EditResult.Done)?.let { l = it.layout } }
            val t0 = System.nanoTime(); if (!MapValidator.playable(l).playable) blocked++; times += (System.nanoTime() - t0) / 1_000_000
        }
        println("playable: ms ${times.sorted()}, $blocked of ${times.size} blocked")
    }
}
