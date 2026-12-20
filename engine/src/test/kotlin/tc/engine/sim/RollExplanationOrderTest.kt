package tc.engine.sim

import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import tc.engine.rules.SectionKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** APP-163: a roll's explanation follows the table (to hit, its dice, the Injury calculation, its own dice, the odds before rolling) and each roll shows its own faces. */
class RollExplanationOrderTest {
    private val data = TestShared.data
    private val cache = TestShared.cache
    private fun p(x: Int, y: Int) = Pos(x, y)

    private fun fight(attacker: String, weapon: String, script: List<Int>): RollEvent {
        val b = Board(30, 5, List(150) { Terrain.OPEN })
        val ms = listOf(Triple(0, attacker, p(5, 2)), Triple(1, "wretched", p(6, 2)))
        val g = GameState(data, b, ms.mapIndexed { i, (s, id, pos) -> ModelState(i, s, i, data.model(id), pos) }, 5, cache, ArrayList())
        g.startTurn(SeededRng(1)); g.beginActivation(g.models[0])
        val ev = ArrayList<RollEvent>(); g.rollListener = { ev += it }
        g.apply(Action.Fight(1, weapon), ScriptedRng(script + List(30) { 1 }))
        return ev.single()
    }

    @Test fun `sections follow the table and each roll shows its own dice`() {
        val ev = fight("hell-knight", "hellblade", listOf(4, 4, 6, 3, 2)); val e = ev.explain!!
        val kinds = e.sections.map { it.kind to it.rolled.isNotEmpty() }
        val iHit = kinds.indexOf(SectionKind.HIT to false); val iHitRoll = kinds.indexOf(SectionKind.HIT to true)
        val iInj = kinds.indexOf(SectionKind.INJURY to false); val iArm = kinds.indexOf(SectionKind.ARMOUR to false)
        val iInjRoll = kinds.indexOf(SectionKind.INJURY to true); val iRes = kinds.indexOf(SectionKind.RESULT to false)
        assertTrue(iHit >= 0 && iHit < iHitRoll && iHitRoll < iInj && iInj < iArm && iArm < iInjRoll && iInjRoll < iRes, "order: $kinds")
        assertEquals(e.sections.size - 1, iRes, "the odds before rolling come last")
        val hit = e.sections[iHitRoll]; val inj = e.sections[iInjRoll]
        assertEquals(ev.steps.first().dice, hit.rolled); assertEquals(ev.steps.last().dice, inj.rolled)
        assertTrue(inj.injury && !hit.injury)
        assertNotEquals(hit.rolled, inj.rolled, "the Injury Roll does not copy the to-hit dice")
        assertEquals(ev.steps.last().netDice + 2, inj.rolled.size, "the dice of the Injury step, not of the hit")
        assertTrue(e.sections.none { it.title.startsWith(e.title) }, "no title prefix on the merged sections")
    }

    @Test fun `a DEADLY injury roll shows three base dice`() {
        val e = fight("hell-knight+malebranche-sword", "malebranche-sword", listOf(4, 4, 6, 3, 2, 5)).explain!!
        val inj = e.sections.first { it.kind == SectionKind.INJURY && it.rolled.isNotEmpty() }
        assertTrue(inj.rolled.size >= 3 && inj.pool!!.base == 3, "base ${inj.pool?.base} with ${inj.rolled.size} dice")
    }
}
