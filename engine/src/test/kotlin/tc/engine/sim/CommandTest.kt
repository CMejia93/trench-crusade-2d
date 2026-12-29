package tc.engine.sim

import tc.engine.data.ModelDef
import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * APP-269: a Slavemaster's Command (Court Compendium p.9): the Yoke Fiend "carries out" a Fight ACTION, a Move ACTION (no Charge, no Retreat) or a Shoot ACTION.
 * It is the whole ACTION, and the Fiend is not Activated by it.
 */
class CommandTest {
    private val data = TestShared.data
    private fun p(x: Int, y: Int) = Pos(x, y)
    private fun fiend(kit: String = "", vararg more: String): ModelDef = data.model("yoke-fiend$kit").let { it.copy(abilities = it.abilities + more) }

    /** The caster (3 Sin Markers) at (3, 5) and Active, then the Fiend at (10, 5), then its enemies. */
    private fun game(f: ModelDef, vararg foes: Pos, human: Boolean = true): GameState {
        val ms = listOf(ModelState(0, 0, 0, data.model("praetor+slavemaster"), p(3, 5)), ModelState(1, 0, 1, f, p(10, 5))) + foes.mapIndexed { i, at -> ModelState(2 + i, 1, i, data.model("lieutenant"), at) }
        val g = GameState(data, Board(40, 12, List(480) { Terrain.OPEN }), ms, 5, TestShared.cache, ArrayList())
        for (s in 0..1) g.choosers[s] = NoChoice
        g.startTurn(SeededRng(1)); g.beginActivation(ms[0]); ms.forEach { it.sin = 0 }; ms[0].sin = 3
        if (human) g.multiStepSide = 0
        return g
    }
    private fun ways(g: GameState) = g.legalActions().filterIsInstance<Action.Cast>().filter { it.spell == "slavemaster" }.map { it.cmd }

    /** Orders [cmd]; [pick] answers for the Fiend each time. Returns what was legal each time. */
    private fun order(g: GameState, cmd: String, seed: Long = 1, pick: (List<Action>) -> Action): List<List<Action>> {
        val seen = ArrayList<List<Action>>()
        g.choosers[0] = object : BloodChooser by NoChoice {
            override fun commandAction(g: GameState, by: ModelState, f: ModelState, command: Command, legal: List<Action>): Action {
                assertEquals(1, f.id); assertEquals(f, g.active); assertEquals(0, by.id); seen += legal; return pick(legal)
            }
        }
        g.apply(g.legalActions().single { it is Action.Cast && it.spell == "slavemaster" && it.cmd == cmd }, SeededRng(seed))
        return seen
    }
    private fun goesOn(g: GameState) { assertEquals(g.models[0], g.active); assertFalse(g.act.ended); assertFalse(g.models[1].activated); assertEquals(null, g.act.command) }

    @Test fun `the human seat gets the bare ways of the spell and the computer a target with each attack (p9)`() {
        assertEquals(listOf("sacrifice", "move", "fight"), ways(game(fiend("+pistol"), p(11, 5))))
        assertEquals(listOf("sacrifice", "move", "shoot"), ways(game(fiend("+pistol"), p(16, 5))))
        assertEquals(listOf("sacrifice", "move"), ways(game(fiend(), p(30, 5))))
        assertTrue("shoot:2:pistol" in ways(game(fiend("+pistol"), p(16, 5), human = false)))
        assertTrue(ways(game(fiend("+pistol"), p(11, 5), human = false)).any { it.startsWith("fight:2:") })
    }

    @Test fun `a commanded Move offers no Charge, Retreat, Dash or spell, and can be spent in steps (p9)`() {
        val g = game(fiend("+pistol"), p(20, 5)); var n = 0
        val seen = order(g, "move") { legal -> n++; if (n == 1) Action.Move(p(12, 5)) else if (n == 2) Action.Move(p(12, 6)) else Action.End }
        assertTrue(seen.all { l -> l.all { it is Action.Move || it is Action.End } }, "$seen")
        assertEquals(3, seen.size); assertTrue(seen[1].size < seen[0].size, "what is left of the Move")
        assertEquals(p(12, 6), g.models[1].pos); assertEquals(2, g.models[0].sin); goesOn(g)
    }

    @Test fun `done with nothing done still spends the Sin Marker`() {
        val g = game(fiend(), p(20, 5)); order(g, "move") { Action.End }
        assertEquals(p(10, 5), g.models[1].pos); assertEquals(2, g.models[0].sin); goesOn(g)
    }

    @Test fun `Wrathful binds the first ACTION of an Activation, not a Command (p36, p9)`() {
        val g = game(fiend("", "wrathful"), p(18, 5))
        assertTrue("move" in ways(g), "${ways(g)}")
        order(g, "move") { l -> l.first { it is Action.Move } }; goesOn(g)
    }

    @Test fun `Call of the Flesh waits for the Activation of the Fiend itself`() {
        val g = game(fiend(), p(20, 5)); g.models[1].lured = g.models[2]
        val seen = order(g, "move") { l -> l.filterIsInstance<Action.Move>().first { it.to.x < 10 } }
        assertTrue(seen[0].size > 20, "anywhere: ${seen[0].size}"); assertEquals(g.models[2], g.models[1].lured); assertEquals(-1, g.models[1].avoidId)
    }

    @Test fun `a commanded Fight is the whole ACTION with the Off-Hand attack (p9)`() {
        val two = fiend("+trench-knife")
        for (human in listOf(true, false)) {
            val g = game(two, p(11, 5), human = human)
            assertTrue(g.fightWeapons(g.models[1]).size >= 2, "${g.fightWeapons(g.models[1]).map { it.id }}")
            // a seed whose first attack leaves the target standing beside it
            val seen = ArrayList<Action>()
            if (human) order(g, "fight", MISS) { l -> l.first { it is Action.Fight }.also { seen += it } }
            else g.apply(g.legalActions().filterIsInstance<Action.Cast>().first { it.cmd.startsWith("fight:2:") }, SeededRng(MISS))
            assertEquals(2, g.log!!.count { "Yoke Fiend" in it && "fights" in it }, "${g.log}")
            if (human) { assertEquals(2, seen.size); assertTrue(seen[0] != seen[1]) }
            goesOn(g)
        }
    }

    @Test fun `a one-shot weapon already used is not offered`() {
        val g = game(fiend("+frag-grenade"), p(15, 5)); assertTrue("shoot" in ways(g))
        g.models[1].usedUp += "frag-grenade"; assertFalse("shoot" in ways(g))
    }

    @Test fun `a commanded Shoot offers only shots, and a RELOAD weapon does not end the Activation of the caster (p9)`() {
        val g = game(fiend("+musket"), p(18, 5))
        val seen = order(g, "shoot") { l -> l.first { it is Action.Shoot } }
        assertTrue(seen.single().all { it is Action.Shoot || it is Action.End }); goesOn(g)
        assertTrue("shoot" !in ways(g), "the spell is cast once")
    }

    private companion object { const val MISS = 4L }
}
