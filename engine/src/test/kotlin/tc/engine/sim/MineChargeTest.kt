package tc.engine.sim

import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * SIM-42: a charge is a move (Rulebook V1.1 p.18, "a special type of move, called a charge"), so it sets off the mines it moves into contact with
 * (MINED, p.26): an Injury Roll with SHRAPNEL, and a model that "wasn't taken Down or Out of Action" goes on with its move. FLYING models only set off a mine
 * they finish the move in contact with, NEGATE MINED ones none, and Defuse Mine (New Antioch p.12, Sultanate p.14, Prussia p.29) is offered on the way.
 */
class MineChargeTest {
    private val data = TestShared.data
    private val log = ArrayList<String>()

    private class Asker(val yes: Boolean) : BloodChooser by NoChoice {
        var asked = 0
        override fun defuseMine(g: GameState, m: ModelState, mineCells: Set<Pos>, ownMine: Boolean, left: Int): Boolean { asked++; return yes }
        override fun expectsDefuse(g: GameState, m: ModelState, mineCells: Set<Pos>, ownMine: Boolean, left: Int) = yes
    }

    /** Open ground: the charger (model 0) at 3,5 and its target at 12,5. A mine at 8,6 is touched from 7,5 to 9,5. */
    private fun game(charger: String = "yeoman", mine: Pos? = Pos(8, 6), chooser: BloodChooser = NoChoice, more: List<ModelState> = emptyList()): GameState {
        log.clear()
        val ms = listOf(ModelState(0, 0, 0, data.model(charger), Pos(3, 5)), ModelState(1, 1, 0, data.model("yeoman"), Pos(12, 5))) + more
        val g = GameState(data, Board(40, 11, List(40 * 11) { Terrain.OPEN }), ms, 5, TestShared.cache, log)
        g.choosers[0] = chooser; g.choosers[1] = NoChoice
        g.startTurn(SeededRng(1)); g.beginActivation(g.models[0])
        mine?.let { g.mines += GameState.Mine(setOf(it), 1) }
        return g
    }
    private fun GameState.charge(vararg dice: Int) { apply(Action.Charge(1), ScriptedRng(dice.toList())) }
    private fun GameState.canFight() = !act.ended && legalActions().any { it is Action.Fight }

    @Test fun `a charge sets off a mine on its way and a model still standing goes on into contact (Rulebook p26)`() {
        val g = game(); val travels = ArrayList<Motion.Travel>(); g.motion = { if (it is Motion.Travel) travels += it }
        g.charge(6, 1, 1)                                                  // Charge Bonus, then the Injury Roll: a Minor Hit
        val m = g.models[0]
        assertEquals(0, g.mines.size, log.toString()); assertEquals(2, m.blood, "Minor Hit and SHRAPNEL")
        assertTrue(g.contact(m.pos, m, g.models[1]), "it went on to contact: ${m.pos}")
        assertTrue(g.canFight(), log.toString())
        assertEquals(m.pos, travels.single().path.last()); assertEquals("charge", travels.single().kind)
    }

    @Test fun `taken Down by the mine the charge stops there and fails (Rulebook p26)`() {
        val g = game(); val travels = ArrayList<Motion.Travel>(); g.motion = { if (it is Motion.Travel) travels += it }
        g.charge(6, 4, 4)
        assertEquals(Pos(7, 5), g.models[0].pos, log.toString()); assertEquals(Status.DOWN, g.models[0].status)
        assertTrue(g.act.ended); assertEquals(EndReason.TAKEN_DOWN, g.act.endReason)
        assertEquals(Pos(7, 5), travels.single().path.last(), "drawn only as far as it went")
    }

    @Test fun `a charge that falls short of the mine does not touch it (Rulebook p26)`() {
        val g = game(mine = Pos(12, 6))                                    // touched from 11,5 on; this charge has 7 inches: it stops on 10,5
        g.charge(1)
        assertEquals(Pos(10, 5), g.models[0].pos, log.toString()); assertEquals(1, g.mines.size)
    }

    @Test fun `a FLYING charge passes over a mine and sets off one it lands in contact with (Rulebook p26)`() {
        val over = game(FLYER); over.charge(6)
        assertEquals(1, over.mines.size, log.toString()); assertEquals(0, over.models[0].blood)
        val end = over.models[0].pos
        val lands = game(FLYER, mine = Pos(end.x, end.y + 1)); lands.charge(6, 1, 1)
        assertEquals(end, lands.models[0].pos); assertEquals(0, lands.mines.size, log.toString())
    }

    @Test fun `NEGATE MINED charges past a mine and may decline to defuse it (Rulebook p26, New Antioch p12)`() {
        val ask = Asker(false); val g = game("combat-engineer", chooser = ask)
        g.charge(6)
        assertEquals(1, ask.asked); assertEquals(1, g.mines.size, log.toString()); assertEquals(0, g.models[0].blood)
        assertTrue(g.canFight())
    }

    @Test fun `halting to defuse a mine ends the charge short of the target (New Antioch p12, Sultanate p14, Prussia p29)`() {
        val g = game("combat-engineer", chooser = Asker(true))
        g.charge(6, 6, 6)
        assertEquals(Pos(7, 5), g.models[0].pos, log.toString()); assertEquals(0, g.mines.size)
        assertFalse(g.act.ended, "a Success does not end the Activation"); assertFalse(g.canFight(), "the charge failed")
        val failed = game("combat-engineer", chooser = Asker(true)); failed.charge(6, 1, 1)
        assertEquals(Pos(7, 5), failed.models[0].pos); assertEquals(1, failed.mines.size); assertTrue(failed.act.ended)
    }

    @Test fun `halting within 1 inch of the target completes the charge (Rulebook p18)`() {
        val g = game("combat-engineer", mine = Pos(12, 6), chooser = Asker(true))
        g.charge(6, 6, 6)
        assertEquals(Pos(11, 5), g.models[0].pos, log.toString()); assertEquals(0, g.mines.size)
        assertTrue(g.canFight(), log.toString())
    }

    @Test fun `the way round the target goes through the same walk (Rulebook p18, p26)`() {
        val round = object : BloodChooser by NoChoice {
            override fun chargeWrap(g: GameState, m: ModelState, target: ModelState, from: Pos, options: List<WrapOption>, spare: Int) = options.first()
        }
        val foe = ModelState(2, 1, 1, data.model("yeoman"), Pos(12, 7))
        val plain = game(mine = null, chooser = round, more = listOf(foe)); val contact = plain.chargePlan(plain.models[0], plain.models[1])!!.cells.last()
        plain.charge(6); val end = plain.models[0].pos
        assertTrue(end != contact, "it carried on round the target: $end")
        val g = game(mine = Pos(end.x - 1, end.y + 1), chooser = round, more = listOf(ModelState(2, 1, 1, data.model("yeoman"), Pos(12, 7))))
        g.charge(6, 1, 1)
        assertEquals(0, g.mines.size, log.toString()); assertEquals(end, g.models[0].pos)
    }

    @Test fun `a route lists the mines it would set off, a Move and a charge alike (Rulebook p26)`() {
        val g = game(); val m = g.models[0]
        assertEquals(listOf(Pos(7, 5)), g.minesOnRoute(m, g.chargePlan(m, g.models[1])!!.cells))
        assertEquals(listOf(Pos(6, 5) to Pos(7, 5)), g.planHazards(m, g.movePlan(m, Pos(9, 5))!!))
        assertEquals(emptyList(), game(mine = null).let { it.planHazards(it.models[0], it.movePlan(it.models[0], Pos(9, 5))!!) })
        val eng = game("combat-engineer"); assertEquals(emptyList(), eng.minesOnRoute(eng.models[0], eng.chargePlan(eng.models[0], eng.models[1])!!.cells))
        val fly = game(FLYER); assertEquals(emptyList(), fly.minesOnRoute(fly.models[0], fly.chargePlan(fly.models[0], fly.models[1])!!.cells))
        assertTrue("mine at 7,5" in g.explainCharge(m, g.chargePlan(m, g.models[1])!!, g.models[1]).toString())
        assertEquals(1, g.mines.size, "a preview sets nothing off")
    }

    @Test fun `the charge preview lists the Defuse Mine roll only where the model will halt (New Antioch p12)`() {
        fun tests(yes: Boolean): List<String> { val g = game("combat-engineer", chooser = Asker(yes)); return g.chargeTests(g.models[0], g.models[1], false).map { it.first } }
        assertEquals(listOf("DEFUSE MINE"), tests(true)); assertEquals(emptyList(), tests(false))
    }

    @Test fun `the AI charges on open ground but not through mines or to a halt short of its target (Rulebook p26)`() {
        fun picks(charger: String, mines: List<Pos>, friend: Boolean = false): Boolean {
            val g = game(charger, mine = null, more = if (friend) listOf(ModelState(2, 0, 1, data.model("yeoman"), Pos(8, 9))) else emptyList())
            mines.forEach { g.mines += GameState.Mine(setOf(it), 1) }
            val charges = g.legalActions().filter { it is Action.Charge || it is Action.End }
            return HeuristicAi(Personality.BALANCED).pickAction(g, charges, SeededRng(3)) is Action.Charge
        }
        assertTrue(picks("combat-engineer", emptyList())); assertTrue(picks("yeoman", emptyList()))
        assertFalse(picks("combat-engineer", listOf(Pos(8, 6)), friend = true), "it would halt to defuse the mine near its friend")
        assertFalse(picks("yeoman", listOf(Pos(5, 6), Pos(5, 4), Pos(8, 6), Pos(8, 4))))
    }

    private companion object { const val FLYER = "herald-of-beelzebub" }
}
