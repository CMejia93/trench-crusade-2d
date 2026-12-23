package tc.engine.sim

import tc.engine.data.ModelDef
import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import tc.engine.i18n.Tr
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** SIM-52: a Charge and a commanded or forced move use the Movement Characteristic as it stands now, with its bonuses, not the printed one. */
class ChargeMovementTest {
    private val data = TestShared.data
    private fun p(x: Int, y: Int) = Pos(x, y)
    private fun game(vararg ms: Triple<Int, ModelDef, Pos>, setUp: (GameState) -> Unit = {}): GameState {
        val g = GameState(data, Board(40, 7, List(40 * 7) { Terrain.OPEN }), ms.mapIndexed { i, (s, d, at) -> ModelState(i, s, i, d, at) }, 5, TestShared.cache, ArrayList())
        g.startTurn(SeededRng(1)); setUp(g); g.beginActivation(g.models[0])
        return g
    }
    private fun with(id: String, vararg ability: String): ModelDef = data.model(id).let { it.copy(abilities = it.abilities + ability) }

    @Test fun `Lotus Eater moves the target by its Movement as it stands, Thunderbolt of Alamut included (Court p42, Sultanate Assassin)`() {
        val eater = data.model("hell-knight").let { it.copy(gear = it.gear + "flower-of-lytos") }
        fun drawn(target: ModelDef): Int {
            val g = game(Triple(0, eater, p(3, 3)), Triple(1, target, p(15, 3)))
            g.apply(g.legalActions().filterIsInstance<Action.Cast>().single { it.spell == "lotus-eater" }, ScriptedRng(List(12) { 1 }))
            return 15 - g.models[1].pos.x
        }
        val plain = drawn(data.model("janissary"))
        assertEquals(data.model("janissary").move + 1, plain)
        assertEquals(plain + 2, drawn(with("janissary", "thunderbolt-of-alamut")))
    }

    @Test fun `the Move Command of Slavemaster is a Move ACTION with the Movement as it stands (Court p9)`() {
        fun reach(d: ModelDef): Int { val g = game(Triple(0, data.model("sorcerer"), p(2, 3)), Triple(0, d, p(10, 3)), Triple(1, data.model("janissary"), p(38, 3))); return g.allMovePlansFor(g.models[1]).keys.maxOf { it.x } - 10 }
        val plain = reach(data.model("yoke-fiend"))
        assertEquals(data.model("yoke-fiend").move, plain)
        assertEquals(plain + 2, reach(with("yoke-fiend", "thunderbolt-of-alamut")))
    }

    @Test fun `the route picture gives the Movement as it stands before the Charge Bonus starts (Rulebook p18), 12 inches with Charge of Hatred (Court p37)`() {
        fun split(d: ModelDef): Int { val g = game(Triple(0, d, p(2, 3)), Triple(1, data.model("janissary"), p(14, 3))); val m = g.models[0]; return g.chargeSplit(m, g.chargePlan(m, g.models[1])!!) }
        val move = data.model("hell-knight").move
        assertEquals(move, split(data.model("hell-knight")))
        assertEquals(move + 2, split(with("hell-knight", "thunderbolt-of-alamut")))
        val g = game(Triple(0, with("hell-knight", "charge-of-hatred"), p(2, 3)), Triple(1, data.model("janissary"), p(14, 3)))
        val route = g.chargePlan(g.models[0], g.models[1])!!
        assertEquals(route.cells.size, g.chargeSplit(g.models[0], route), "the whole route is Movement")
    }

    @Test fun `the odds shown for a Desecrated Saint that stands up are not halved, as its Charge is not (Relentless, Court p15)`() {
        fun standing(d: ModelDef): Pair<Double, Int> {
            val g = game(Triple(0, d, p(2, 3)), Triple(1, data.model("janissary"), p(12, 3))) { it.models[0].status = Status.DOWN }
            assertTrue(g.act.standingUp)
            val m = g.models[0]; val t = g.models[1]; val plan = g.chargePlan(m, t)!!
            assertFalse(g.explainCharge(m, plan, t).toString().contains(Tr.t("explain.then_halved_because_the_model")) == ("relentless" in d.abilities), "the explanation says halved only when it is")
            val shown = g.chargeChance(m, plan)
            g.apply(g.legalActions().filterIsInstance<Action.Charge>().first { it.targetId == 1 }, ScriptedRng(List(20) { 6 }))
            return shown to m.pos.x - 2
        }
        val saint = standing(data.model("desecrated-saint"))
        assertTrue(saint.first > 0.0, "a 6 on the Charge Bonus reaches"); assertTrue(saint.second > 6, "and the Charge goes that far")
        val other = standing(data.model("yoke-fiend"))
        assertEquals(0.0, other.first); assertTrue(other.second <= 6)
    }
}
