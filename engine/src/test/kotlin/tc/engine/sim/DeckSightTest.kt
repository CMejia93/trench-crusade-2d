package tc.engine.sim

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** MOVE-17 P4: sight and Cover through decks (Rulebook p.15 Line of Sight, p.19 Cover, p.24 BLAST). */
class DeckSightTest {
    private fun d(x: Int, y: Int) = Pos(x, y, 1)
    /** A deck 6" long and `wide`" wide over x 10-15, y 4.., its top at 3". */
    private fun table(wide: Int = 3, rail: Boolean = false) = Board(26, 11, List(26 * 11) { Terrain.OPEN }, List(26 * 11) { 0 },
        decks = (10..15).flatMap { x -> (4 until 4 + wide).map { y -> d(x, y) to if (rail && x == 10) Deck(3, Terrain.COVER, 1, Look.SANDBAGS) else Deck(3) } }.toMap())
    private fun game(b: Board, a: Pos, t: Pos) = GameState(TestShared.data, b, listOf(ModelState(0, 0, 0, TestShared.data.model("yeoman"), a), ModelState(1, 1, 0, TestShared.data.model("yeoman"), t)), 5, TestShared.cache, ArrayList())
    private fun GameState.v() = view(models[0], models[1])
    private fun GameState.c() = inCover(models[0], models[1])

    @Test fun sightPassesUnderADeck() {
        val g = game(table(), Pos(3, 5), Pos(22, 5)); assertEquals(Sight.View.FULL, g.v()); assertFalse(g.c())
        val u = game(table(), Pos(3, 5), Pos(13, 5)); assertEquals(Sight.View.FULL, u.v()); assertFalse(u.c(), "from the ground nothing hides a model under it")
    }

    @Test fun theSlabBlocksWhatCrossesIt() {
        assertEquals(Sight.View.NONE, game(table(), d(12, 5), Pos(12, 5)).v(), "straight down through the planks")
        assertEquals(Sight.View.NONE, game(table(), d(12, 5), Pos(14, 5)).v()); assertEquals(Sight.View.NONE, game(table(), Pos(14, 5), d(12, 5)).v())
        assertEquals(Sight.View.FULL, game(table(), d(11, 5), d(15, 5)).v(), "along the deck")
        assertEquals(Sight.View.FULL, game(table(), d(15, 5), Pos(24, 5)).v(), "off its edge")
    }

    /** p.19 as ruled for decks: a model more than half under it is in Cover when the deck partly hides it; a model on it is not in Cover from it. */
    @Test fun aDeckCoversTheModelUnderIt() {
        // a shooter on a 3" platform to the west looks down past the deck's edge
        val h = List(26 * 11) { if (it % 26 <= 5) 6 else 0 }
        val b = Board(26, 11, List(26 * 11) { Terrain.OPEN }, h, decks = table().decks)
        val found = (10..15).map { x -> game(b, Pos(5, 5), Pos(x, 5)).let { g -> g.v() to g.c() } }
        assertTrue(found.any { it.first == Sight.View.PARTIAL }, "$found")
        for ((v, c) in found) assertEquals(v == Sight.View.PARTIAL, c, "$found")
        val beside = game(b, Pos(5, 5), Pos(16, 5)); assertFalse(beside.c(), "beside the deck, not under it")
        assertFalse(game(b, Pos(5, 5), d(12, 5)).c())
    }

    @Test fun aRailCoversTheModelBehindIt() {
        // from a 3" platform level with the deck
        fun b(rail: Boolean) = Board(26, 11, List(26 * 11) { Terrain.OPEN }, List(26 * 11) { if (it % 26 <= 5) 3 else 0 }, decks = table(rail = rail).decks)
        assertTrue(game(b(true), Pos(5, 5), d(11, 5)).let { it.v() == Sight.View.PARTIAL && it.c() }, "sandbags at the edge")
        assertFalse(game(b(false), Pos(5, 5), d(11, 5)).c())
    }

    /** p.24: a blast on the deck does not reach through it: who does not see its centre is not hit. */
    @Test fun aBlastDoesNotPassTheSlab() {
        val g = game(table(), Pos(3, 5), Pos(12, 5)); val t = g.models[1]
        assertFalse(g.pointSees(d(12, 5), t)); assertFalse(g.pointSeesPoint(d(12, 5), Pos(12, 5)))
        assertTrue(g.blastHits(d(12, 5), 3, g.models[0]).none { it.first === t }); assertTrue(g.blastHits(Pos(13, 5), 3, g.models[0]).any { it.first === t })
    }

    /** The cache tells the two levels of one spot apart. */
    @Test fun theCacheKeepsLevelsApart() {
        val g = game(table(), Pos(3, 5), Pos(12, 5)); val (a, t) = g.models
        repeat(2) { t.pos = Pos(12, 5); val low = g.v(); t.pos = d(12, 5); val high = g.v(); a.pos = d(14, 5); val along = g.v(); a.pos = Pos(3, 5)
            assertEquals(Sight.View.FULL, low); assertEquals(Sight.View.FULL, along); assertTrue(high != Sight.View.NONE) }
    }
}
