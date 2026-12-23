package tc.engine.sim

import tc.engine.data.ModelDef
import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** SIM-52: the AI weighs a Charge with the game's own odds: the Movement as it stands and the Charge Bonus its model rolls (Rulebook p.18). */
class AiChargeOddsTest {
    private val data = TestShared.data
    private val ai = HeuristicAi(Personality.BALANCED)
    private fun p(x: Int, y: Int) = Pos(x, y)
    private fun game(charger: ModelDef, gap: Int, width: Int = 40, setUp: (GameState) -> Unit = {}): GameState {
        val ms = listOf(ModelState(0, 0, 0, charger, p(2, 3)), ModelState(1, 1, 0, data.model("yeoman"), p(2 + gap, 3)))
        val g = GameState(data, Board(width, 7, List(width * 7) { Terrain.OPEN }), ms, 5, TestShared.cache, ArrayList())
        for (s in 0..1) g.choosers[s] = ai
        g.startTurn(SeededRng(1)); setUp(g); g.beginActivation(ms[0])
        return g
    }
    private fun with(id: String, vararg ability: String): ModelDef = data.model(id).let { it.copy(abilities = it.abilities + ability) }

    /** The AI's odds of every distance equal the game's, and some distance has other odds than those of the printed Movement and one D6. */
    private fun same(d: ModelDef, differs: Boolean = true, setUp: (GameState) -> Unit = {}) {
        var other = false
        for (gap in 4..12) {
            val g = game(d, gap); setUp(g); val m = g.models[0]; val t = g.models[1]
            val charge = g.legalActions().filterIsInstance<Action.Charge>().firstOrNull { it.targetId == 1 && !it.dive } ?: continue
            val plan = g.chargePlan(m, t, charge.dive)!!
            val odds = g.chargeOdds(m, t, plan)
            assertEquals(odds, ai.reachProb(g, m, plan.need, g.act.standingUp), 1e-9, "${d.key} at $gap\"")
            if (Math.abs(odds - (1..6).count { minOf(12, d.move + it) >= plan.need } / 6.0) > 1e-9) other = true
        }
        assertEquals(differs, other, d.key)
    }

    @Test fun `a plain model (Rulebook p18)`() = same(data.model("yeoman"), differs = false)
    @Test fun `Thunderbolt of Alamut, 2 inches more Movement`() = same(with("sultanate-assassin", "thunderbolt-of-alamut"))
    @Test fun `a freed Blessed Millstone gives its Movement back (Trench Pilgrims)`() = same(data.model("yeoman")) { it.models[0].usedUp += "millstone-freed" }
    @Test fun `the Sandstorm takes 1 inch (Sultanate)`() = same(data.model("yeoman")) { it.models[0].sandstorm = true }
    @Test fun `the Wind Amulet gives 3 inches (Sultanate p10)`() = same(data.model("yeoman")) { it.models[0].windActive = true }
    @Test fun `Shock Charge keeps the higher of two D6 (New Antioch)`() = same(data.model("shock-trooper"))
    @Test fun `Machine Armour halves the Charge Bonus (New Antioch)`() = same(data.model("mech-infantry+machine-armour+~reinforced-armour"))
    @Test fun `Charge of Hatred is a flat 12 inches (Court p37)`() = same(with("hell-knight", "charge-of-hatred"))
    @Test fun `a model that stands up covers half (Rulebook p11)`() = same(data.model("yeoman")) { it.act.standingUp = true }
    @Test fun `a Desecrated Saint that stands up covers it all (Relentless, Court p15)`() = same(data.model("desecrated-saint"), differs = false) { it.act.standingUp = true }

    @Test fun `Starving Masses, an ELITE model rolls a D3 (Court p33)`() {
        val d = with("praetor", "starving-masses")
        val g = game(d, 8)
        assertTrue(g.indolent(g.models[0]))
        same(d)
    }

    @Test fun `an enemy that only the 2 inches of Thunderbolt of Alamut reach is charged`() {
        fun first(d: ModelDef) = game(d, 12).let { g -> assertTrue(g.legalActions().any { it is Action.Charge }); ai.pickAction(g, g.legalActions(), SeededRng(3)) }
        assertTrue(first(with("sultanate-assassin", "thunderbolt-of-alamut")) is Action.Charge)
        assertFalse(first(data.model("sultanate-assassin")) is Action.Charge)
    }

    @Test fun `a Dash sets up no Charge that a model standing up cannot finish (Rulebook p11, halved for the rest of the Activation)`() {
        fun setups(standing: Boolean): Map<Pos, Double> {
            val g = game(data.model("janissary+great-sword-axe"), 20) { if (standing) it.models[0].status = Status.DOWN }
            assertEquals(standing, g.act.standingUp)
            // cells 8" and more from the enemy: past the 6" that half of 12" covers
            return ai.dashChargeSetups(g, g.models[0], (3..13).map { p(it, 3) })
        }
        assertTrue(setups(false).isNotEmpty())
        assertTrue(setups(true).isEmpty())
    }
}
