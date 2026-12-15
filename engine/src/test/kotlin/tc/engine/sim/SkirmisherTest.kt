package tc.engine.sim

import org.junit.jupiter.api.Tag
import tc.engine.data.WeaponDef
import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import tc.engine.rules.ResolvedAttack
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Rulebook V1.1, SKIRMISHER: when an enemy selects the model as the target of a charge it can evade before the charge move, as long as it is not
 * within 1" of an enemy: roll a D3 and move that many inches, finishing more than 1" from all enemies. If that leaves a model interposed, the charger
 * must charge the interposing model instead. A Down model "cannot be moved for any reason", so it cannot evade.
 */
class SkirmisherTest {
    private val data = TestShared.data
    private val cache = TestShared.cache
    private val skirmisher = "azeb-skirmisher+light-skirmishers"

    private fun game(vararg all: Triple<Int, String, Pos>, w: Int = 24, h: Int = 24, log: MutableList<String>? = null) =
        GameState(data, Board(w, h, List(w * h) { Terrain.OPEN }), all.mapIndexed { i, (s, id, p) -> ModelState(i, s, i, data.model(id), p) }, 4, cache, log)

    /** A janissary at (2,10) and a skirmisher 8" away: the charge needs 7", sure to succeed if nobody moves. */
    private fun duel(log: MutableList<String>? = null) = game(Triple(0, "janissary", Pos(2, 10)), Triple(1, skirmisher, Pos(10, 10)), log = log)

    private fun GameState.activate(i: Int, seed: Long = 1): GameState { val r = SeededRng(seed); startTurn(r); beginActivation(models[i], r); return this }

    private class Evader(val yes: Boolean, val pick: (List<Pos>) -> Pos = { it.maxBy { p -> p.x * 100 - Math.abs(p.y - 10) } }) : BloodChooser {
        var asked = 0
        var offered: List<Pos> = emptyList()
        override fun spendOnAttackRoll(g: GameState, attacker: ModelState, weapon: WeaponDef, target: ModelState, resolved: ResolvedAttack) = 0
        override fun spendOnInjury(g: GameState, attacker: ModelState, weapon: WeaponDef, target: ModelState, resolved: ResolvedAttack, critical: Boolean) = InjurySpend.NONE
        override fun evade(g: GameState, target: ModelState, charger: ModelState): Boolean { asked++; return yes }
        override fun evadeTo(g: GameState, target: ModelState, charger: ModelState, options: List<Pos>): Pos { offered = options; return pick(options) }
    }

    @Test fun `only a standing SKIRMISHER clear of enemies can evade`() {
        val g = game(Triple(0, "janissary", Pos(2, 10)), Triple(1, skirmisher, Pos(10, 10)), Triple(1, "azeb-skirmisher", Pos(10, 14)),
            Triple(1, skirmisher, Pos(15, 15)), Triple(0, "janissary", Pos(16, 15)))
        assertTrue(g.canEvade(g.models[1]))
        assertFalse(g.canEvade(g.models[2]), "no SKIRMISHER Keyword")
        assertFalse(g.canEvade(g.models[3]), "within 1\" of an enemy")
        g.models[1].status = Status.DOWN
        assertFalse(g.canEvade(g.models[1]), "a Down model cannot be moved")
    }

    @Test fun `the evade is a D3 move and the charger then falls short`() {
        val log = ArrayList<String>()
        val g = duel(log).activate(0); val e = Evader(true); g.choosers[1] = e
        g.apply(Action.Charge(1), ScriptedRng(listOf(5, 1)))      // D3: a 5 is 3". Charge Bonus 1: 7" of movement
        assertEquals(Pos(13, 10), g.models[1].pos)
        assertEquals(Pos(9, 10), g.models[0].pos)
        assertFalse(g.near(g.models[0], g.models[1]))
        assertTrue(log.any { "evades" in it }, "$log")
        assertTrue(log.any { "falls short" in it }, "$log")
    }

    @Test fun `a D6 of 1 or 2 gives one inch only`() {
        val g = duel().activate(0); val e = Evader(true); g.choosers[1] = e
        g.apply(Action.Charge(1), ScriptedRng(listOf(2, 6)))
        assertTrue(e.offered.isNotEmpty() && e.offered.all { cheb(it, Pos(10, 10)) <= 1 }, "${e.offered}")
        assertTrue(g.near(g.models[0], g.models[1]), "the longer charge still arrives")
    }

    @Test fun `declining rolls no D3`() {
        val g = duel().activate(0); val e = Evader(false); g.choosers[1] = e
        g.apply(Action.Charge(1), ScriptedRng(listOf(1)))
        assertEquals(1, e.asked)
        assertEquals(Pos(10, 10), g.models[1].pos)
        assertTrue(g.near(g.models[0], g.models[1]))
    }

    @Test fun `no evade move ends within 1 inch of an enemy`() {
        val g = game(Triple(0, "janissary", Pos(2, 10)), Triple(1, skirmisher, Pos(10, 10)), Triple(0, "janissary", Pos(13, 10))).activate(0)
        val e = Evader(true) { it.first() }; g.choosers[1] = e
        g.apply(Action.Charge(1), ScriptedRng(listOf(6, 6)))
        assertTrue(e.offered.size > 1 && e.offered.none { cheb(it, Pos(13, 10)) <= 1 || cheb(it, Pos(2, 10)) <= 1 }, "${e.offered}")
    }

    @Test fun `a model left interposed becomes the target of the charge`() {
        val log = ArrayList<String>()
        // A corridor four cells wide: the skirmisher steps back past its friend, which now stands in the way (the charger's 32mm base could pass it
        // only within 1"; in a 2" corridor it could not pass at all, Rulebook p.15).
        val g = game(Triple(0, "janissary", Pos(2, 0)), Triple(1, skirmisher, Pos(9, 0)), Triple(1, "azeb-skirmisher", Pos(10, 1)), h = 4, log = log).activate(0)
        g.choosers[1] = Evader(true) { o -> o.first { it == Pos(12, 0) } }
        g.apply(Action.Charge(1), ScriptedRng(listOf(5, 6)))
        assertTrue(g.near(g.models[0], g.models[2]), "charger at ${g.models[0].pos}")
        assertFalse(g.near(g.models[0], g.models[1]))
        assertTrue(log.any { "in the way" in it }, "$log")
    }

    @Test fun `by default a weaker skirmisher evades and an equal one stands`() {
        val g = duel().activate(0)
        assertTrue(g.willEvade(g.models[0], g.models[1]))
        val even = game(Triple(0, skirmisher, Pos(2, 10)), Triple(1, skirmisher, Pos(9, 10))).activate(0)
        assertFalse(even.willEvade(even.models[0], even.models[1]))
    }

    @Test fun `the charge odds shown to players and AI are exact`() {
        val g = duel().activate(0)
        val plan = g.chargePlan(g.models[0], g.models[1])!!
        assertEquals(1.0, g.chargeChance(g.models[0], plan), 1e-9)
        // 7", 8" or 9" needed after a D3 of 1, 2 or 3 (base to base, and a charge succeeds once within 1", p.18): 6/6, 5/6 and 4/6 of the Charge Bonus rolls
        val odds = g.chargeOdds(g.models[0], g.models[1], plan)
        assertEquals(5.0 / 6.0, odds, 1e-9)
        assertEquals(Pos(10, 10), g.models[1].pos, "working out the odds moves nobody")
    }

    /** The 250-seed sampling loop (TEST-4: slow); the exact checks above stay quick. */
    @Tag("slow")
    @Test fun `the charge odds shown to players and AI match what happens`() {
        val g = duel().activate(0)
        val plan = g.chargePlan(g.models[0], g.models[1])!!
        val odds = g.chargeOdds(g.models[0], g.models[1], plan)
        // TEST-7: n = 250 and a tolerance of 4 standard errors, 4 * sqrt(p(1-p)/n) = 4 * sqrt(5/36 / 250) = 0.094 at p = 5/6.
        // A real bug moves the odds by a whole D6 face (1/6 = 0.167), so it still fails; the exact-odds test above is unchanged.
        val n = 250
        var reached = 0
        for (seed in 1..n) {
            val s = duel().activate(0)
            s.apply(Action.Charge(1), SeededRng(seed.toLong()))
            if (s.near(s.models[0], s.models[1])) reached++
            assertTrue(s.invariantViolations().isEmpty(), "seed $seed: ${s.invariantViolations()}")
        }
        assertEquals(odds, reached.toDouble() / n, 0.095)
    }
}
