package tc.engine.sim

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng

/** MOVE-17 P3: moving on, under, onto and off a deck (Rulebook p.15 Model Placement, p.19 Climbing, p.20 Jumping Over Gaps, Jumping Down and Falling, p.24 BLAST, p.26 FLYING). */
class DeckMoveTest {
    /** A catwalk 8" long and 1" wide, 3" up, over x 6-13, y 5; posts at x 6, 9, 12, 13; a ladder at its west end when [ladder]. */
    private fun table(ladder: Boolean = false, top: Int = 3, extra: List<Placement> = emptyList()) =
        Maps.board(MapLayout("walk", "Walk", 24, 14, listOf(Placement(TerrainPieces.catwalk(8, 1, top, ladder), 6, 5, single = true, id = "walk")) + extra, zone = 3))
    private fun game(b: Board, id: String, at: Pos, vararg foes: Pair<String, Pos>): GameState {
        val ms = listOf(ModelState(0, 0, 0, TestShared.data.model(id), at)) + foes.mapIndexed { i, (f, p) -> ModelState(i + 1, 1, i, TestShared.data.model(f), p) } +
            (if (foes.isEmpty()) listOf(ModelState(1, 1, 0, TestShared.data.model("yeoman"), Pos(23, 13))) else emptyList())
        return GameState(TestShared.data, b, ms, 5, TestShared.cache, ArrayList())
    }
    private fun d(x: Int, y: Int = 5) = Pos(x, y, 1)

    @Test fun aModelWalksUnderTheDeck() {
        val g = game(table(), "yeoman", Pos(9, 3)); val m = g.models[0]
        val cells = g.moveCells(m, 6)
        assertTrue(Pos(9, 5) in cells, "it may stop under it"); assertTrue(Pos(9, 7) in cells)
        assertEquals(400, g.movePlanH(m, Pos(9, 7), budget = 600)!!.len, "straight through at no extra cost")
    }

    @Test fun aTallModelGoesRound() {
        val low = game(table(), "brazen-bull", Pos(9, 3)); val high = game(table(top = 4), "brazen-bull", Pos(9, 3))
        assertFalse(Pos(9, 5) in low.moveCells(low.models[0], 6), "a Brazen Bull does not fit under 2.75\"")
        assertTrue(Pos(9, 5) in high.moveCells(high.models[0], 6), "it does under 3.75\"")
    }

    /** p.19: a Climb needs a surface: at a post, never at an open edge; its cost is its height. */
    @Test fun itIsClimbedAtAPostOnly() {
        val b = table(); val g = game(b, "yeoman", Pos(9, 4)); val m = g.models[0]
        assertTrue(g.climbs(Pos(9, 4), d(9), m)); assertFalse(g.deckBars(Pos(9, 4), d(9), m)); assertTrue(g.deckBars(Pos(7, 4), d(7), m))
        assertEquals(300, g.movePlanH(m, d(9), budget = 600)!!.len)
        assertEquals(500, g.movePlanH(m, d(7), budget = 600)!!.len, "up the post, then along")
        m.pos = Pos(9, 5)
        assertTrue(g.deckBars(Pos(9, 5), d(8), m)); assertTrue(g.deckBars(Pos(8, 5), d(9), m), "not from under the deck: it steps out first")
        assertEquals(400, g.movePlanH(m, d(9), budget = 600)?.let { minOf(it.len, 400) })
        assertTrue(g.movePlanH(m, d(9), budget = 600)!!.cells.first().up == 0)
    }

    /** p.19: a deck's open edge bars a step up of more than 1". */
    @Test fun aDeckTwoInchesUpBarsTheStepAtItsOpenEdge() {
        fun edge(top: Int): GameState = game(Maps.board(MapLayout("span", "Span", 24, 14, listOf(Placement(TerrainPieces.bridge(top = top), 6, 5, single = true, id = "span")), zone = 3)),
            "yeoman", Pos(7, 4))
        val two = edge(2); val one = edge(1)
        assertTrue(two.deckBars(Pos(7, 4), d(7), two.models[0]), "2 inches up")
        assertFalse(one.deckBars(Pos(7, 4), d(7), one.models[0]), "1 inch up is a step")
    }

    @Test fun theLadderIsOpenTerrain() {
        val g = game(table(ladder = true), "yeoman", Pos(5, 5)); val m = g.models[0]
        assertFalse(g.climbs(Pos(5, 5), d(6), m)); assertFalse(g.falls(d(6), Pos(5, 5), m))
        assertEquals(300, g.movePlanH(m, d(6), budget = 600)!!.len)
        g.walk(m, listOf(d(6), d(7)), ScriptedRng(emptyList()))
        assertEquals(d(7), m.pos)
        g.walk(m, listOf(d(6), Pos(5, 5)), ScriptedRng(emptyList()))
        assertEquals(Pos(5, 5), m.pos)
    }

    /** p.20: Jumping Down 3" or more is a Fall with +1 INJURY DICE for every 3", onto the ground beside the deck, not through it. */
    @Test fun offTheEdgeIsAFall() {
        val g = game(table(), "yeoman", d(8)); val m = g.models[0]
        assertTrue(g.falls(d(8), Pos(8, 6), m)); assertTrue(g.deckBars(d(8), Pos(9, 5), m), "not through the planks")
        assertTrue(Pos(8, 6) in g.moveCells(m, 6))
        g.walk(m, listOf(Pos(8, 6)), SeededRng(4))
        assertEquals(Pos(8, 6), m.pos)
    }

    /** p.20: a gap in the deck is jumped; what counts is the depth to the ground below. */
    @Test fun aGapInTheDeckIsJumped() {
        val b = table(); val cut = Board(b.width, b.height, List(24 * 14) { Terrain.OPEN }, List(24 * 14) { 0 }, decks = b.decks - setOf(d(9), d(10)))
        val g = game(cut, "yeoman", d(8)); val m = g.models[0]
        val j = g.jumpsFrom(m, d(8), 0, 600) { _, _ -> true }.single { it.to == d(11) }
        assertEquals(200, j.gap); assertEquals(3, j.depth)
        assertTrue(d(12) in g.moveCells(m, 6))
        // whole planks are no gap
        assertTrue(game(b, "yeoman", d(8)).let { w -> w.jumpsFrom(w.models[0], d(8), 0, 600) { _, _ -> true } }.none { it.to.up == 1 })
    }

    @Test fun aBridgeJoinsTwoPlatforms() {
        val h = List(20 * 9) { if (it % 20 in 3..5 || it % 20 in 10..12) 3 else 0 }
        val b = Board(20, 9, List(20 * 9) { Terrain.OPEN }, h, decks = (6..9).associate { Pos(it, 4, 1) to Deck(3) })
        val g = game(b, "yeoman", Pos(5, 4)); val m = g.models[0]
        assertEquals(500, g.movePlanH(m, Pos(10, 4), budget = 600)!!.len, "level across the bridge")
        assertEquals(500, g.reachAt(m, Pt.centreOf(Pos(10, 4)), 600))
        m.pos = Pos(7, 1)
        assertTrue(Pos(7, 7) in g.moveCells(m, 6), "and under it")
    }

    @Test fun levelsDoNotCrowdEachOther() {
        val g = game(table(), "yeoman", d(8), "yeoman" to Pos(8, 5)); val (m, e) = g.models
        assertEquals(3.0, g.apart(m, e), 1e-9); assertFalse(g.near(m, e)); assertFalse(g.crowded(Pos(8, 5).copy(up = 1), m))
        assertTrue(g.canStandAt(m, Pt(850, 550, 1))); assertTrue(g.invariantViolations().none { "overlap" in it })
        assertTrue(d(10) in g.moveCells(m, 6), "it walks over the enemy below")
    }

    /** p.18, p.20: a Diving Charge from a deck like from any height; only a charge over obstacles climbs onto one. */
    @Test fun chargesAndDives() {
        val g = game(table(), "yeoman", d(8), "yeoman" to Pos(8, 7)); val (m, e) = g.models
        assertNull(g.chargePlan(m, e)); val dive = assertNotNull(g.chargePlan(m, e, dive = true))
        assertEquals(0, dive.cells.last().up)
        m.pos = Pos(9, 2); e.pos = d(9)
        assertNull(g.chargePlan(m, e), "no charge that avoids the climb"); assertEquals(1, assertNotNull(g.chargePlan(m, e, rough = true), "MOVE-28: one over obstacles climbs a post").cells.last().up)
        val l = game(table(ladder = true), "yeoman", Pos(3, 5), "yeoman" to d(8))
        assertEquals(1, assertNotNull(l.chargePlan(l.models[0], l.models[1])).cells.last().up, "it runs up the ladder")
    }

    /** A blow-back runs along the deck and off its edge, a Fall (p.20); a model under the deck stays under it. */
    @Test fun blownOffTheDeck() {
        val g = game(table(), "yeoman", d(9), "yeoman" to d(6)); val (t, e) = g.models   // more than 1" apart: no free strike
        g.blowBack(t, e, 1, ScriptedRng(emptyList())); assertEquals(d(10), t.pos)
        t.pos = d(8)
        g.blowBack(t, Pt(850, 450), 1, e.side, SeededRng(3)); assertEquals(Pos(8, 6), t.pos)
        val u = game(table(), "yeoman", Pos(9, 5), "yeoman" to Pos(6, 5)); u.blowBack(u.models[0], u.models[1], 2, ScriptedRng(emptyList()))
        assertEquals(Pos(11, 5), u.models[0].pos)
    }

    /** p.26: FLYING lands on either level but does not cross the slab. */
    @Test fun aFlierUsesBothLevels() {
        val id = TestShared.data.models.values.first { "FLYING" in it.keywords && Geometry.bodyHeight(it.baseMm, it.heightMm) <= 2.75 }.id
        val g = game(table(), id, Pos(9, 2)); val m = g.models[0]
        val c = g.moveCells(m, 6); assertTrue(d(9) in c); assertTrue(Pos(9, 5) in c)
        // MOVE-26: from the planks to the ground under them it flies out beside the deck and in again
        m.pos = d(8)
        assertEquals(241, g.movePlanH(m, Pos(9, 5), budget = 600)!!.len); assertEquals(300, g.movePlanH(m, Pos(8, 8), budget = 600)!!.len)
    }

    /** p.24: the reach of a blast is measured in three dimensions. */
    @Test fun aBlastIsMeasuredInThreeDimensions() {
        val g = game(table(), "yeoman", d(8), "yeoman" to Pos(8, 5)); val m = g.models[0]
        assertEquals(3.0, g.blastReach(Pos(8, 5), m), 1e-9); assertEquals(0.0, g.blastReach(d(8), m), 1e-9)
        assertTrue(g.toPoint(m, Pos(8, 5)) >= 3.0 - 1e-9)
    }

    @Test fun aMineLiesOnOneLevel() {
        val g = game(table(), "yeoman", d(8)); assertTrue(g.toCell(g.models[0], Pos(8, 5)) > 2.9)
    }

    @Test fun theRangeShowsBothLevels() {
        val g = game(table(ladder = true), "yeoman", Pos(5, 5)); val m = g.models[0]
        val f = g.reachField(m, m.at, 600, MoveMode.MOVE)
        assertEquals(500, f.costAt(Pt(850, 550, 1))); assertEquals(300, f.costAt(Pt(850, 550)))
        assertTrue(f.onDecks); assertTrue(f.outline(up = 1).isNotEmpty())
        assertEquals(Pt(850, 550, 1), f.nearest(Pt(850, 550, 1))); assertEquals(Pt(850, 550), f.nearest(Pt(850, 550)))
        assertEquals(0, f.nearest(Pt(850, 750, 1))!!.up, "no deck there")
    }

    /** A destroyed piece takes its deck with it, and a model on it Falls (p.20). */
    @Test fun aDestroyedDeckDropsItsModels() {
        val g = game(table(), "yeoman", d(8), "yeoman" to Pos(8, 7)); val m = g.models[0]
        g.destroyPieces(setOf(d(6)), SeededRng(5))
        assertTrue(g.board.decks.isEmpty()); assertEquals(Pos(8, 5), m.pos)
    }

    /** A model kept back (off the table) is on neither level: the AI weighs it from a deck without looking for the ground under it. */
    @Test fun aModelOffTheTableIsOnNoLevel() {
        val g = game(table(), "yeoman", d(8), "yeoman" to Pos(-1, -1)); val (m, away) = g.models
        assertFalse(g.apartByDeck(m.pos, m, away)); assertFalse(g.apartByDeck(Pos(-1, -1), away, m))
    }

    /** p.15: a base under a deck does not let it end on top of a model on that deck (it is not "already overlapping" it). */
    @Test fun theModelOverheadStillTakesItsRoom() {
        val g = game(table(), "yeoman", Pos(8, 5), "yeoman" to d(8)); val m = g.models[0]
        assertTrue(g.crowded(d(8), m)); assertNull(g.standAt(d(8), m)); assertFalse(g.crowded(Pos(8, 5), m))
    }

    /** p.15, p.20: a jump that ends in a Fall on a piece nobody stands on (crates) does not leave the model there. */
    @Test fun aFallOnCratesDoesNotLeaveTheModelOnThem() {
        val w = 14; val h = 5
        val crate = Pos(6, 2)
        val cells = List(w * h) { if (it == crate.y * w + crate.x) Terrain.COVER else Terrain.OPEN }
        val b = Board(w, h, cells, List(w * h) { if (it % w <= 3) 4 else 0 }, obstacles = List(w * h) { if (it == crate.y * w + crate.x) 1 else 0 },
            looks = List(w * h) { if (it == crate.y * w + crate.x) Look.CRATES else Look.NONE })
        val g = game(b, "yeoman", Pos(3, 2), "yeoman" to Pos(13, 4)); val m = g.models[0]
        g.walk(m, listOf(crate), ScriptedRng(listOf(6, 6, 4, 4, 3)))   // the Risky roll to jump, then the Injury Roll of the 3" Fall: Down
        assertEquals(Status.DOWN, m.status); assertEquals(emptyList(), g.invariantViolations())
    }
}
