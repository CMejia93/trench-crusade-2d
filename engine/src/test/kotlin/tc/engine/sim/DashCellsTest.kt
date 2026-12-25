package tc.engine.sim

import tc.engine.dice.SeededRng
import tc.engine.roster.Rosters
import tc.engine.roster.Templates
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * MOVE-9. Rulebook p.17: a Dash moves "a number of inches up to its Movement Characteristic in any direction", carried out as a Move is, so the Dash area
 * is the area a fresh Move would have, unless a rule of the model narrows it; then [dashLimit] says which.
 */
class DashCellsTest {
    private val data = TestShared.data
    private val open = Board(48, 48, List(48 * 48) { Terrain.OPEN })
    private val village = Maps.board(Maps.barracksRow)   // SCENARIOS-7 P3: the Ruined Village is gone; Barracks Row is the ruined town now

    private fun game(b: Board, vararg ms: Triple<Int, tc.engine.data.ModelDef, Pos>): GameState {
        val models = ms.mapIndexed { i, (side, def, pos) -> ModelState(i, side, i, def, pos) }
        val g = GameState(data, b, models, 5, TestShared.cache, ArrayList(), Scenario.SKIRMISH)
        g.choosers[0] = NoChoice; g.choosers[1] = NoChoice
        g.startTurn(SeededRng(1)); g.multiStepSide = 0; g.beginActivation(models[0])
        return g
    }
    private fun GameState.dashes() = legalActions().filterIsInstance<Action.Dash>().map { it.to }.toSet()

    @Test fun `p17 - the Dash area is the whole Move area for every faction's models before and after a Move, or a rule is named`() {
        val free = HashSet<String>(); val named = HashSet<String>(); var afterMove = 0
        for (t in Templates.all(data).distinctBy { it.faction to it.variant }) {
            val wb = Rosters.warband(data, t.roster(), "A")
            for (slot in wb.modelIds.indices.distinctBy { wb.modelIds[it] }) for (b in listOf(open, village)) {
                val def = wb.def(data, slot)
                val at = (16 until b.height).flatMap { y -> (8..14).map { x -> Pos(x, y) } }.first { b.passable(it) && b.at(it) == Terrain.OPEN }
                val g = game(b, Triple(0, def, at), Triple(1, data.model("azeb-skirmisher"), Pos(32, 20)), Triple(1, data.model("azeb-skirmisher"), Pos(30, 34)))
                val m = g.models[0]; val where = "${t.id} ${def.id} on ${if (b === open) "open ground" else "Barracks Row"}"
                if (g.noDash(m) || g.dashBudgetH() == 0) { assertTrue(g.dashes().isEmpty(), where); continue }
                fun check(step: String) {
                    val full = g.moveCellsH(m, g.moveAllowanceH(m))
                    val dash = g.dashes(); val why = g.dashLimit(m)
                    assertTrue(full.containsAll(dash), "$where $step")
                    if (why == null) { assertEquals(full, dash, "$where $step"); free += t.faction }
                    else { assertTrue(dash.isNotEmpty() && dash.size < full.size, "$where $step: $why"); named += why }
                }
                check("before a Move")
                val step = g.legalActions().filterIsInstance<Action.Move>().firstOrNull { cheb(it.to, m.pos) == 2 } ?: continue
                g.apply(step, SeededRng(3))
                if (g.active === m && m.status == Status.ACTIVE) { check("after a Move"); afterMove++ }
            }
        }
        assertEquals(Templates.all(data).map { it.faction }.toSet() - setOf("Trench Pilgrims", "Procession"), free - setOf("Trench Pilgrims", "Procession"))
        assertTrue(named.any { "PILGRIM" in it } && named.any { "Slow and Creeping" in it }, "$named")
        assertTrue(afterMove > 50, "$afterMove")
    }

    @Test fun `Slow (Mercenaries p11) and Slow and Creeping (Heretic Legions p14) - a Dash counts as Movement 3 and the reason says so`() {
        for (id in listOf("scripture-guardian", "heretic-trooper+slow-and-creeping")) {
            val g = game(open, Triple(0, data.model(id), Pos(10, 20)), Triple(1, data.model("azeb-skirmisher"), Pos(32, 20)))
            assertEquals(g.moveCells(g.models[0], 3), g.dashes(), id)
            assertTrue("Movement 3\"" in assertNotNull(g.dashLimit(g.models[0]), id), id)
            assertNull(g.dashLimit(g.models[0], standing = true), "$id: standing up, its Move is 3\" too")
        }
    }

    @Test fun `PILGRIM (Rulebook p26) and Envious (Court p28) - the reason is named only while an enemy is visible`() {
        val fiend = data.model("yoke-fiend").let { it.copy(abilities = it.abilities + "envious") }
        for ((def, rule) in listOf(data.model("stigmatic-nun") to "PILGRIM", fiend to "Envious")) {
            val g = game(open, Triple(0, def, Pos(10, 20)), Triple(1, data.model("azeb-skirmisher"), Pos(32, 20)))
            assertTrue(rule in assertNotNull(g.dashLimit(g.models[0])), rule)
            val wall = Board(48, 48, List(48 * 48) { if (it % 48 == 20) Terrain.WALL else Terrain.OPEN })
            val hidden = game(wall, Triple(0, def, Pos(10, 20)), Triple(1, data.model("azeb-skirmisher"), Pos(32, 20)))
            assertNull(hidden.dashLimit(hidden.models[0]), "$rule: no visible enemy, the Dash is free")
            assertEquals(hidden.moveCellsH(hidden.models[0], hidden.moveAllowanceH(hidden.models[0])), hidden.dashes())
        }
    }

    @Test fun `p17 - Dash and Retreat never offer the same cell, so neither area hides the other`() {
        for (x in 11..14) {
            val g = game(open, Triple(0, data.model("janissary"), Pos(10, 20)), Triple(1, data.model("azeb-skirmisher"), Pos(x, 20)))
            val acts = g.legalActions()
            // RULES-32: a Dash or a Move beside an enemy stays within 1" of it, a Retreat ends further away
            val out = acts.filterIsInstance<Action.Retreat>().map { it.to }.toSet()
            assertTrue(acts.none { (it is Action.Dash && it.to in out) || (it is Action.Move && it.to in out) }, "enemy ${x - 10}\" away")
            assertTrue(acts.any { it is Action.Dash } || acts.any { it is Action.Retreat }, "enemy ${x - 10}\" away")
        }
    }
}
