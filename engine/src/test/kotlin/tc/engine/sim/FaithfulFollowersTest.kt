package tc.engine.sim

import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** SIM-3 batch 4: Faithful Followers (Mendelist Ammo Monk, Mercenaries compendium V1.1 p.7): two models Activated together. */
class FaithfulFollowersTest {
    private val data = TestShared.data
    private fun game(vararg ms: Triple<Int, String, Pos>): GameState {
        val b = Board(30, 8, List(240) { Terrain.OPEN }, null)
        val models = ms.mapIndexed { i, (side, key, pos) -> ModelState(i, side, i, data.model(key), pos) }
        val g = GameState(data, b, models, 5, TestShared.cache, ArrayList())
        g.choosers[0] = NoChoice; g.choosers[1] = NoChoice
        g.startTurn(SeededRng(1))
        return g
    }
    private fun t(side: Int, key: String, x: Int, y: Int = 3) = Triple(side, key, Pos(x, y))

    @Test fun `a model within 1 inch of an un-Activated Monk activates it too, and the two switch freely`() {
        val g = game(t(0, "trench-pilgrim", 3), t(0, "ammo-monk-pilgrims", 4), t(1, "azeb-skirmisher", 25))
        val pilgrim = g.models[0]; val monk = g.models[1]
        assertSame(monk, g.followerFor(pilgrim))
        assertNull(g.followerFor(monk), "the trigger is Activating the other model")
        g.beginActivation(pilgrim); g.beginPair(pilgrim, monk, null)
        assertSame(monk, g.active, "the Monk acts first")
        assertTrue(monk.activated && pilgrim.activated, "two Activations are used")
        val sw = g.legalActions().filterIsInstance<Action.Cast>().single { it.spell == FAITHFUL_SWITCH }
        g.apply(sw, SeededRng(1))
        assertSame(pilgrim, g.active)
        assertEquals(0, g.act.taken, "switching is no ACTION")
        g.apply(g.legalActions().filterIsInstance<Action.Move>().first(), SeededRng(1))
        g.apply(g.legalActions().filterIsInstance<Action.Cast>().single { it.spell == FAITHFUL_SWITCH }, SeededRng(1))
        assertSame(monk, g.active)
        assertFalse(g.act.movedOrCharged, "each model keeps its own flags")
    }

    @Test fun `when one half ends early the other carries on`() {
        val g = game(t(0, "trench-pilgrim", 3), t(0, "ammo-monk-pilgrims", 4), t(1, "azeb-skirmisher", 25))
        g.beginActivation(g.models[0]); g.beginPair(g.models[0], g.models[1], null)
        g.endAct(EndReason.RISKY_FAILED, "test")
        assertEquals(listOf<Action>(Action.End), g.legalActions())
        g.endActivation()
        assertTrue(g.resumePair())
        assertSame(g.models[0], g.active)
        assertFalse(g.act.ended)
        g.endActivation()
        assertFalse(g.resumePair(), "both halves are over")
    }

    @Test fun `a Sacrament given to the waiting partner lasts through this Activation`() {
        val g = game(t(0, "trench-pilgrim", 3), t(0, "ammo-monk-pilgrims", 4), t(1, "azeb-skirmisher", 25))
        g.beginActivation(g.models[0]); g.beginPair(g.models[0], g.models[1], null)
        val sac = g.legalActions().filterIsInstance<Action.Cast>().first { it.spell == "ammunition-sacrament" && it.targetId == 0 }
        g.apply(sac, ScriptedRng(List(6) { 6 }))
        assertTrue(g.models[0].sacrament != null && g.models[0].sacramentLive)
    }

    @Test fun `whole games with paired Activations finish`() {
        val tp = Warband("TP", listOf("ammo-monk-pilgrims", "trench-pilgrim", "trench-pilgrim", "ammo-monk-pilgrims", "trench-pilgrim"))
        val hl = Warband("B", listOf("azeb-skirmisher", "azeb-skirmisher", "azeb-skirmisher", "azeb-skirmisher"))
        repeat(4) { seed ->
            val log = ArrayList<String>()
            val g = Simulator.newGame(data, TestShared.cache, tp, hl, seed % 2 == 0, SeededRng(seed.toLong()), log = log)
            Game(g, arrayOf(HeuristicAi(Personality.BALANCED), HeuristicAi(Personality.BALANCED))).play(SeededRng(seed.toLong() + 7))
            assertTrue(g.over)
            assertNull(g.pairWaiting)
            assertTrue(g.invariantViolations().isEmpty(), g.invariantViolations().toString())
        }
    }
}
