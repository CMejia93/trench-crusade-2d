package tc.engine.sim

import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** RULES-18, Court p.12: Blood Magic is cast before the attack's first Injury Roll and adds +1 INJURY DICE to all of the attack's Injury Rolls; Court p.6: once per Activation. */
class BloodMagicTest {
    private val data = TestShared.data
    private val cache = TestShared.cache
    private fun p(x: Int, y: Int) = Pos(x, y)

    private fun game(vararg ms: Triple<Int, String, Pos>): GameState {
        val b = Board(30, 5, List(150) { Terrain.OPEN })
        val models = ms.mapIndexed { i, (side, id, pos) -> ModelState(i, side, i, data.model(id), pos) }
        val g = GameState(data, b, models, 5, cache, ArrayList())
        g.startTurn(SeededRng(1)); g.beginActivation(models[0])
        return g
    }

    private class Asker(val yes: Boolean) : BloodChooser {
        var asked = 0
        override fun spendOnAttackRoll(g: GameState, attacker: ModelState, weapon: tc.engine.data.WeaponDef, target: ModelState, resolved: tc.engine.rules.ResolvedAttack) = 0
        override fun spendOnInjury(g: GameState, attacker: ModelState, weapon: tc.engine.data.WeaponDef, target: ModelState, resolved: tc.engine.rules.ResolvedAttack, critical: Boolean) = InjurySpend.NONE
        override fun castBloodMagic(g: GameState, caster: ModelState, target: ModelState, dice: Int, injMod: Int): Boolean { asked++; return yes }
    }

    private fun fightDice(yes: Boolean?): Triple<Int, Int, Asker?> {
        val g = game(Triple(0, "hell-knight", p(5, 2)), Triple(1, "wretched", p(6, 2)))
        g.models[0].sin = 1
        val asker = yes?.let { Asker(it) }; if (asker != null) g.choosers[0] = asker
        val ev = ArrayList<RollEvent>(); g.rollListener = { ev += it }
        g.apply(Action.Fight(1, "hellblade"), ScriptedRng(listOf(4, 4) + List(30) { 1 }))
        return Triple(ev.single().steps.last().netDice, g.models[0].sin, asker)
    }

    @Test fun `a human who says no rolls the base dice and keeps the Sin Marker`() {
        val (dice, sin, asker) = fightDice(false)
        assertEquals(1, dice, "Hellblade +1 only"); assertEquals(1, asker!!.asked)
        assertEquals(fightDice(true).second + 1, sin, "the declined run keeps the Sin Marker the accepted one pays")
    }

    @Test fun `a human who says yes adds one injury die and pays one Sin Marker`() {
        val (dice, sin, asker) = fightDice(true)
        assertEquals(2, dice); assertEquals(1, asker!!.asked)
    }

    @Test fun `with no chooser the spell is cast when a Sin Marker is there`() {
        val (dice, sin, _) = fightDice(null)
        assertEquals(2, dice); assertEquals(fightDice(true).second, sin)
    }

    @Test fun `a blast gets the die on every roll for a single cast`() {
        fun run(sin: Int): Triple<List<Int>, Int, Int> {
            val log = ArrayList<String>()
            val b = Board(30, 5, List(150) { Terrain.OPEN })
            val ms = listOf(Triple(0, "hell-knight+frag-grenade", p(5, 2)), Triple(1, "yeoman", p(10, 2)), Triple(1, "yeoman", p(11, 2)), Triple(1, "yeoman", p(12, 2)))
            val g = GameState(data, b, ms.mapIndexed { i, (s, id, pos) -> ModelState(i, s, i, data.model(id), pos) }, 5, cache, log)
            g.startTurn(SeededRng(1)); g.beginActivation(g.models[0])
            g.models[0].sin = sin
            val asker = Asker(true); g.choosers[0] = asker
            val ev = ArrayList<RollEvent>(); g.rollListener = { ev += it }
            g.apply(Action.Shoot(1, "frag-grenade"), ScriptedRng(listOf(4, 4) + List(60) { 1 }))
            return Triple(ev.map { it.steps.last().netDice }, asker.asked, log.count { "casts Blood Magic" in it })
        }
        val (base, asked0, _) = run(0)
        val (cast, asked1, casts) = run(1)
        assertEquals(3, cast.size, "three models caught in the blast")
        assertEquals(0, asked0, "no Sin Marker at the first roll: no question, and none later in the same attack")
        assertEquals(base.map { it + 1 }, cast, "+1 INJURY DICE on all three rolls (Court p.12)")
        assertEquals(1, asked1, "asked once for the whole attack"); assertEquals(1, casts, "cast once")
    }

    @Test fun `it cannot be cast twice in one Activation`() {
        val g = game(Triple(0, "hell-knight", p(5, 2)), Triple(1, "wretched", p(6, 2)))
        g.models[0].sin = 3
        val ev = ArrayList<RollEvent>(); g.rollListener = { ev += it }
        g.apply(Action.Fight(1, "hellblade"), ScriptedRng(listOf(4, 4) + List(30) { 1 }))
        assertEquals(2, ev.last().steps.last().netDice, "the first attack casts it")
        val sinAfter = g.models[0].sin
        g.resolveAttack(g.models[0], data.weapon("hellblade"), g.models[1], ScriptedRng(listOf(4, 4) + List(30) { 1 }))
        assertEquals(1, ev.last().steps.last().netDice, "the second attack of the Activation has no Blood Magic (Court p.6)")
        assertTrue(g.models[0].sin >= sinAfter, "no Sin Marker was paid for it")
    }

    @Test fun `no Sin Marker means no question`() {
        val g = game(Triple(0, "hell-knight", p(5, 2)), Triple(1, "wretched", p(6, 2)))
        val asker = Asker(true); g.choosers[0] = asker
        g.apply(Action.Fight(1, "hellblade"), ScriptedRng(listOf(4, 4) + List(30) { 1 }))
        assertTrue(asker.asked == 0)
    }
}
