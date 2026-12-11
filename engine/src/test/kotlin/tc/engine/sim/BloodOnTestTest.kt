package tc.engine.sim

import tc.engine.data.GameData
import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Comprehensive Rules, Spending Blood Markers: every time you take a Success Roll for a model with Blood Markers, your opponent can spend them for -1 DICE each. */
class BloodOnTestTest {
    private val data = GameData.loadBundled()
    private val cache = OddsCache(data)
    private fun p(x: Int, y: Int) = Pos(x, y)

    /** Side 0 (the one that gets the window) and side 1 whose Janissary dashes with `blood` Blood Markers. */
    private fun game(blood: Int, log: MutableList<String> = ArrayList()): GameState {
        val b = Board(30, 6, List(180) { Terrain.OPEN })
        val ms = listOf(Triple(0, "janissary", p(20, 3)), Triple(1, "janissary", p(2, 3)))
        val g = GameState(data, b, ms.mapIndexed { i, (s, id, pos) -> ModelState(i, s, i, data.model(id), pos) }, 5, cache, log)
        g.startTurn(SeededRng(1)); g.beginActivation(g.models[1])
        g.models[1].blood = blood
        return g
    }

    private class Spender(val n: Int) : BloodChooser {
        val asked = ArrayList<Pair<String, Int>>()
        override fun spendOnAttackRoll(g: GameState, attacker: ModelState, weapon: tc.engine.data.WeaponDef, target: ModelState, resolved: tc.engine.rules.ResolvedAttack) = 0
        override fun spendOnInjury(g: GameState, attacker: ModelState, weapon: tc.engine.data.WeaponDef, target: ModelState, resolved: tc.engine.rules.ResolvedAttack, critical: Boolean) = InjurySpend.NONE
        override fun spendOnTest(g: GameState, m: ModelState, dice: Int, what: String): Int { asked += what to dice; return n }
    }

    @Test fun theOpponentCanSpendTheRollingModelsBloodMarkersOnItsDash() {
        val log = ArrayList<String>(); val g = game(3, log)
        val events = ArrayList<RollEvent>(); g.rollListener = { events += it }
        val sp = Spender(2); g.choosers[0] = sp
        g.apply(Action.Dash(p(5, 3)), SeededRng(3))
        assertEquals(1, g.models[1].blood, "two of the three markers were spent")
        assertEquals("RISKY DASH", sp.asked.single().first)
        assertTrue(log.any { "spends 2 of" in it && "-2 DICE" in it }, "$log")
        val ev = events.first { "RISKY DASH" in it.title }
        assertTrue(ev.explain!!.sections.any { sec -> sec.lines.any { it.label.contains("spent by the opponent") && it.amount == -2 } })
        assertEquals(sp.asked.single().second - 2, ev.steps.single().netDice, "the roll was made with two dice fewer")
    }

    @Test fun nothingIsAskedWhenTheModelHasNoBloodMarkers() {
        val g = game(0); val sp = Spender(2); g.choosers[0] = sp
        g.apply(Action.Dash(p(5, 3)), SeededRng(3))
        assertTrue(sp.asked.isEmpty())
    }

    @Test fun theAnswerIsCappedAtTheMarkersHeld() {
        val g = game(1); g.choosers[0] = Spender(5)
        g.apply(Action.Dash(p(5, 3)), SeededRng(3))
        assertEquals(0, g.models[1].blood)
    }

    @Test fun theModelsOwnSideIsNeverAsked() {
        val g = game(2); val own = Spender(2); g.choosers[1] = own
        g.apply(Action.Dash(p(5, 3)), SeededRng(3))
        assertTrue(own.asked.isEmpty())
        assertEquals(2, g.models[1].blood)
    }
}
