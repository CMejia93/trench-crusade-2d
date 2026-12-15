package tc.engine.sim

import org.junit.jupiter.api.Tag
import tc.engine.data.GameData
import tc.engine.data.WeaponDef
import tc.engine.dice.Rng
import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import tc.engine.rules.ResolvedAttack
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private class FixedChooser(val atkSpend: Int = 0, val inj: InjurySpend = InjurySpend.NONE) : BloodChooser {
    override fun spendOnAttackRoll(g: GameState, attacker: ModelState, weapon: WeaponDef, target: ModelState, resolved: ResolvedAttack) = atkSpend
    override fun spendOnInjury(g: GameState, attacker: ModelState, weapon: WeaponDef, target: ModelState, resolved: ResolvedAttack, critical: Boolean) = inj
}

class BloodTest {
    private val data = GameData.loadBundled()
    private val cache = OddsCache(data)

    private fun duel(sc: Scenario = Scenario.SKIRMISH): GameState {
        val ms = listOf(ModelState(0, 0, 0, data.model("janissary"), Pos(5, 5)), ModelState(1, 1, 0, data.model("azeb-skirmisher"), Pos(6, 5)))
        return GameState(data, Board.open(20, 12), ms, sc.turns, cache, scenario = sc)
    }

    /** Starts side A's activation and returns the melee weapon and its resolved attack. */
    private fun GameState.begin(): Pair<WeaponDef, ResolvedAttack> {
        startTurn(SeededRng(1)); beginActivation(models[0])
        val w = meleeWeapons(models[0]).first()
        return w to cache.get(attackContext(models[0], w, models[1])).first
    }

    /** A script that hits without a critical (kept dice 4+4), then rolls all sixes for the injury. */
    private fun script(h: Int, injDiceCount: Int, extraBloodHit: Int = 0): List<Int> {
        val net = h - extraBloodHit
        val hit = listOf(4, 4) + List(abs(net)) { if (net > 0) 1 else 6 }
        return hit + List(injDiceCount) { 6 }
    }

    private fun fight(g: GameState, w: WeaponDef, rng: Rng) = g.apply(Action.Fight(1, w.id), rng)

    @Test
    fun `spending target blood adds injury dice and removes the markers`() {
        val g = duel(); g.models[1].blood = 3
        g.choosers[0] = FixedChooser(inj = InjurySpend(2))
        val (w, r) = g.begin()
        val dice = 2 + abs(r.spec.injDice + 2)
        val rng = CountingRng(ScriptedRng(script(r.spec.hitNet, dice)))
        fight(g, w, rng)
        assertEquals(1, g.models[1].blood)
        assertEquals(2 + abs(r.spec.hitNet) + dice, rng.n)
    }

    @Test
    fun `bloodbath costs 6 markers and rolls 3 dice`() {
        val g = duel(); g.models[1].blood = 6
        g.choosers[0] = FixedChooser(inj = InjurySpend(0, true))
        val (w, r) = g.begin()
        val dice = 3 + abs(r.spec.injDice)
        val rng = CountingRng(ScriptedRng(script(r.spec.hitNet, dice)))
        fight(g, w, rng)
        assertEquals(0, g.models[1].blood)
        assertEquals(2 + abs(r.spec.hitNet) + dice, rng.n)
    }

    @Test
    fun `bloodbath against a Down target costs only 3 markers`() {
        val g = duel(); g.models[1].blood = 3; g.models[1].status = Status.DOWN
        g.choosers[0] = FixedChooser(inj = InjurySpend(0, true))
        val (w, r) = g.begin()
        val dice = 3 + abs(r.spec.injDice)
        fight(g, w, ScriptedRng(script(r.spec.hitNet, dice)))
        assertEquals(0, g.models[1].blood)
    }

    @Test
    fun `a bloodbath without enough markers is ignored`() {
        val g = duel(); g.models[1].blood = 5
        g.choosers[0] = FixedChooser(inj = InjurySpend(0, true))
        val (w, r) = g.begin()
        val dice = 2 + abs(r.spec.injDice)
        val rng = CountingRng(ScriptedRng(script(r.spec.hitNet, dice)))
        fight(g, w, rng)
        assertEquals(5, g.models[1].blood)
        assertEquals(2 + abs(r.spec.hitNet) + dice, rng.n)
    }

    @Test
    fun `cannot spend more markers than the target has`() {
        val g = duel(); g.models[1].blood = 1
        g.choosers[0] = FixedChooser(inj = InjurySpend(3))
        val (w, r) = g.begin()
        fight(g, w, ScriptedRng(script(r.spec.hitNet, 2 + abs(r.spec.injDice))))
        assertEquals(1, g.models[1].blood)
    }

    @Test
    fun `defender spends attacker markers for minus dice on the to-hit roll`() {
        val g = duel(); g.models[0].blood = 2
        g.choosers[1] = FixedChooser(atkSpend = 2)
        val (w, r) = g.begin()
        val rng = CountingRng(ScriptedRng(script(r.spec.hitNet, 2 + abs(r.spec.injDice), extraBloodHit = 2)))
        fight(g, w, rng)
        assertEquals(0, g.models[0].blood)
        assertEquals(2 + abs(r.spec.hitNet - 2) + 2 + abs(r.spec.injDice), rng.n)
    }

    @Test
    fun `without a chooser nobody spends markers`() {
        val g = duel(); g.models[1].blood = 4; g.models[0].blood = 4
        val (w, r) = g.begin()
        fight(g, w, ScriptedRng(script(r.spec.hitNet, 2 + abs(r.spec.injDice))))
        assertEquals(4, g.models[0].blood); assertEquals(4, g.models[1].blood)
    }

    @Test
    fun `shaken no longer makes attack rolls risky in v1_1`() {
        val g = duel(); g.shaken[0] = true
        val (w, r) = g.begin()
        val miss = listOf(1, 1) + List(abs(r.spec.hitNet)) { if (r.spec.hitNet > 0) 1 else 6 }
        fight(g, w, ScriptedRng(miss))
        assertFalse(g.act.ended)
        assertEquals(0, g.models[0].riskySuccesses)
    }

    @Test
    fun `personal revenge needs a bloodbath that takes out a model that had killed a friend`() {
        val g = duel(Scenario.IX); g.models[1].blood = 6; g.models[1].enemyKills = 1
        g.choosers[0] = FixedChooser(inj = InjurySpend(0, true))
        val (w, r) = g.begin()
        fight(g, w, ScriptedRng(script(r.spec.hitNet, 3 + abs(r.spec.injDice))))
        assertFalse(g.models[1].alive)
        assertTrue("Personal Revenge" in g.deeds[0])
    }

    @Test
    fun `no personal revenge for an ordinary roll`() {
        val g = duel(Scenario.IX); g.models[1].enemyKills = 1
        val (w, r) = g.begin()
        fight(g, w, ScriptedRng(script(r.spec.hitNet, 2 + abs(r.spec.injDice))))
        assertFalse("Personal Revenge" in g.deeds[0])
    }

    private fun spendingGames(n: Int): Int {
        val a = Warband("a", listOf("yuzbasi", "janissary", "janissary"))
        val b = Warband("b", listOf("brazen-bull", "azeb-skirmisher", "azeb-flamer"))
        var bloodbaths = 0
        repeat(n) { i ->
            val log = ArrayList<String>()
            val rng = SeededRng(5L * 1_000_003 + i)
            val g = Simulator.newGame(data, cache, a, b, i % 2 == 0, rng, scenario = Scenario.IX, log = log)
            Game(g, arrayOf(HeuristicAi(Personality.BALANCED), HeuristicAi(Personality.BALANCED))).play(rng) { s ->
                assertEquals(emptyList(), s.invariantViolations())
            }
            bloodbaths += log.count { it.contains("Bloodbath") }
        }
        return bloodbaths
    }

    /** TEST-6: quick sample of 20 games; the "AI used a Bloodbath Roll" check lives only in the slow test (20 games need not give one). */
    @Test
    fun `games with spending keep marker counts legal quick sample`() {
        spendingGames(20)
    }

    @Test
    @Tag("slow")
    fun `games with spending keep marker counts legal and sometimes use bloodbath`() {
        assertTrue(spendingGames(120) > 0, "AI never made a Bloodbath Roll in 120 games")
    }
}
