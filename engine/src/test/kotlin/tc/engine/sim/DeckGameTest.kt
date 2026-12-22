package tc.engine.sim

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.jupiter.api.Tag
import tc.engine.dice.SeededRng

/** MOVE-17 P5: the AI, deployment and objectives on a table with decks (Rulebook p.29 two levels, p.77 deployment). */
class DeckGameTest {
    private val data = TestShared.data
    /** A 36" table: a catwalk in each zone, a wide one, a gantry and a hall with an upper floor in the middle, each with its twin. */
    private val layout = MapLayout("deck-game", "Deck game", 36, 36, listOf(
        Placement(TerrainPieces.catwalk(5, 1, 3), 1, 8, id = "zone"),
        Placement(TerrainPieces.catwalk(8, 2, 4), 9, 14, id = "wide"),
        Placement(TerrainPieces.gantry(6), 12, 5, id = "gantry"),
        Placement(TerrainPieces.barracks(deck = true), 8, 24, id = "hall"),
        Placement(TerrainPieces.catwalk(4, 2, 3), 16, 17, single = true, id = "mid"),
    ), zone = 6)
    private val board = Maps.board(layout)
    private fun scenario(b: Board = board) = Scenario("decks", "Decks", 4, true, vpPerTenDucatsTaken = true, boardFactory = { b }, zoneDepth = 6)
    private val a = Warband("a", listOf("yuzbasi", "janissary", "azeb-skirmisher", "brazen-bull")); private val b = Warband("b", listOf("yeoman", "yeoman", "lieutenant", "sniper-priest").filter { it in data.models })

    @Test fun deploymentUsesTheDecksOfTheZone() {
        val g = Simulator.newGameUndeployed(data, TestShared.cache, a, b, true, scenario())
        val m = g.models[1]; val cells = Deployment.allowedCells(g, m)
        val on = cells.filter { it.up == 1 }
        assertTrue(on.isNotEmpty() && on.all { Deployment.inZone(g, 0, it) }); assertTrue(on.any { it.flat in cells }, "and the ground under them")
        assertTrue(on.all { Deployment.pointOk(g, m, Pt.centreOf(it)) })
        m.pos = on.first(); g.deployedModels += m
        assertTrue(g.models[2].let { o -> on.first().flat in Deployment.allowedCells(g, o) }, "a model on the deck leaves the ground under it free")
        assertTrue(Deployment.allowedCells(g, g.models[3]).none { it.up == 0 && board.deckOver(it) != null }, "a Brazen Bull does not fit under it")
    }

    @Test fun anObjectiveCountsOnBothLevels() {
        val o = Pos(board.width / 2 - 1, 18); val area = board.objectiveArea(o)
        assertTrue(o in area && o.copy(up = 1) in area)
        val g = GameState(data, board, listOf(ModelState(0, 0, 0, data.model("yeoman"), o.copy(up = 1)), ModelState(1, 1, 0, data.model("yeoman"), Pos(1, 1))), 5, TestShared.cache, ArrayList())
        assertEquals(0, g.objectiveController(o)); g.models[1].pos = o
        assertEquals(-1, g.objectiveController(o), "one on each level: contested")
    }

    /** Whole games between AIs: every state legal, models use both levels, and each game ends. */
    @Tag("slow")
    @Test fun gamesOnDecksStayLegalAndEnd() {
        var onDeck = 0; var under = 0; val bad = LinkedHashSet<String>()
        for (seed in 1L..12L) {
            val r = Simulator.playOne(data, TestShared.cache, a, b, seed, scenario = scenario(), afterAction = { g ->
                bad += g.invariantViolations().map { "seed $seed: $it" }
                for (m in g.models) if (m.onTable) { if (m.level == 1) onDeck++ else if (g.board.deckOver(m.pos) != null) under++ }
            })
            assertTrue(r.turns in 1..4)
        }
        println("on decks $onDeck, under $under")
        assertEquals(emptyList(), bad.take(5).toList()); assertTrue(onDeck > 0 && under > 0, "on decks $onDeck, under $under")
        assertFalse(bad.isNotEmpty())
    }
}
