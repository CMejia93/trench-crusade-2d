package tc.engine.play

import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import tc.engine.sim.Action
import tc.engine.sim.Board
import tc.engine.sim.InjurySpend
import tc.engine.sim.Pos
import tc.engine.sim.Scenario
import tc.engine.sim.Terrain
import tc.engine.sim.TestShared
import tc.engine.sim.Warband
import tc.engine.sim.beginActivation
import tc.engine.sim.startTurn
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** RULES-42, Overindulgence (Gluttony, Court p.33): the player is asked, and only none or the most allowed is an answer. */
class OverindulgencePromptTest {
    private val data = TestShared.data

    /** The Hell Knight of the player's Gluttony warband and a Yeoman fight; [answers] are given in order to the question about Blood Markers. */
    private fun fight(actor: Int, blood: Int, vararg answers: Any): Pair<List<Prompt>, InteractiveSession> {
        val s = InteractiveSession(data, Warband("a", listOf("hell-knight+overindulgence")), Warband("b", listOf("yeoman")), Scenario.I, 1L, 0, manualDeploy = false, blessingPrompts = true).noPause()
        s.askBlessing = false; s.diceAnimation = false
        val g = s.state
        g.board = Board(30, 9, List(270) { Terrain.OPEN })
        g.models[0].pos = Pos(5, 2); g.models[1].pos = Pos(6, 2)
        g.startTurn(SeededRng(1)); g.beginActivation(g.models[actor])
        for (i in 0..1) g.choosers[i] = s.players[i]
        for (m in g.models) { m.sin = 0; m.blood = 0 }
        g.models[1].blood = blood
        assertTrue(g.sideHas(0, "overindulgence"))
        val asked = ArrayList<Prompt>()
        s.listener = { p ->
            asked += p
            when (p) {
                is Prompt.SpendOnAttack, is Prompt.SpendOnInjury -> for (a in answers) s.answer(a)
                is Prompt.MortalSuffering -> s.mortalSuffering(false)
                else -> error("asked $p")
            }
        }
        val w = g.meleeWeapons(g.models[actor]).first().id
        g.apply(Action.Fight(1 - actor, w), ScriptedRng(listOf(4, 4) + List(40) { 1 }))
        return asked to s
    }

    @Test fun `the Injury Roll offers none, all as dice, or a Bloodbath Roll with the rest (Court p33, Rulebook p22)`() {
        // part of the markers, and a Bloodbath Roll that keeps some back, are refused; the last answer stands
        val (asked, s) = fight(0, 7, InjurySpend(3, false), InjurySpend(0, true), InjurySpend(1, true))
        val p = asked.filterIsInstance<Prompt.SpendOnInjury>().single()
        assertTrue(p.allOrNone); assertEquals(7, p.markers); assertEquals(6, p.bloodbathCost)
        assertTrue(s.state.log!!.any { "Bloodbath" in it && "+1 injury dice" in it }, s.state.log.toString())
    }

    @Test fun `an attack on the player's model offers none or all (Court p33)`() {
        val (asked, s) = fight(1, 3, 1, 2, 3)
        val p = asked.filterIsInstance<Prompt.SpendOnAttack>().single()
        assertTrue(p.allOrNone); assertEquals(3, p.maxMarkers); assertEquals(listOf(0, 3), p.incoming!!.rows.map { it.spent })
        assertEquals(0, s.state.models[1].blood)
    }

    @Test fun `and none is an answer`() {
        val (_, s) = fight(1, 3, 1, 0)
        assertEquals(3, s.state.models[1].blood)
    }
}
