package tc.engine.sim

import tc.engine.data.GameData
import tc.engine.data.WeaponDef
import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import tc.engine.rules.ResolvedAttack
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * The Blood Marker prompt of the defending side (Spending Blood Markers, rulebook: -1 DICE per marker on the attacker's Success Roll to hit) gets what is
 * happening and the chances with 0, 1, 2... spent from the engine, the same numbers as the attacker's preview and the resolver.
 */
class IncomingAttackTest {
    private val data = GameData.loadBundled()
    private val cache = OddsCache(data)

    private fun duel(): GameState {
        val ms = listOf(ModelState(0, 0, 0, data.model("janissary"), Pos(5, 5)), ModelState(1, 1, 0, data.model("azeb-skirmisher"), Pos(6, 5)))
        return GameState(data, Board.open(20, 12), ms, Scenario.SKIRMISH.turns, cache, scenario = Scenario.SKIRMISH)
    }

    private class Recorder(val spend: Int) : BloodChooser {
        var seen: IncomingAttack? = null
        override fun spendOnAttackRoll(g: GameState, attacker: ModelState, weapon: WeaponDef, target: ModelState, resolved: ResolvedAttack): Int {
            seen = g.incomingAttack(attacker, weapon, target, resolved); return spend
        }
        override fun spendOnInjury(g: GameState, attacker: ModelState, weapon: WeaponDef, target: ModelState, resolved: ResolvedAttack, critical: Boolean) = InjurySpend.NONE
    }

    @Test
    fun `the prompt gets the attack and its chances for each marker spent from the resolver`() {
        val g = duel(); g.models[0].blood = 2
        val rec = Recorder(1); g.choosers[1] = rec
        g.startTurn(SeededRng(1)); g.beginActivation(g.models[0])
        val w = g.meleeWeapons(g.models[0]).first()
        val (r, preview) = cache.get(g.attackContext(g.models[0], w, g.models[1]))
        g.apply(Action.Fight(1, w.id), SeededRng(7))
        val inc = assertNotNull(rec.seen)
        assertEquals("Fight", inc.attack)
        assertEquals(w.name, inc.weapon)
        assertEquals(3, inc.rows.size, "0, 1 and 2 markers")
        // none spent: exactly the attacker's preview
        assertEquals(preview.pHit.toDouble(), inc.rows[0].pHit, 1e-12)
        assertEquals(preview.pDownOrWorse.toDouble(), inc.rows[0].pDown, 1e-12)
        for (row in inc.rows) {
            val o = cache.odds(r.spec.copy(hitNet = r.spec.hitNet - row.spent))
            assertEquals(r.spec.hitNet - row.spent, row.hitNet)
            assertEquals(o.pHit.toDouble(), row.pHit, 1e-12); assertEquals(o.pOutOfAction.toDouble(), row.pOut, 1e-12)
        }
        assertTrue(inc.rows[2].pHit < inc.rows[0].pHit)
        assertTrue(inc.explain.sections.any { it.title == "Blood Markers" })
        assertEquals(1, g.models[0].blood, "the one marker the defender chose was spent")
    }

    @Test
    fun `no prompt rows for a friendly target or an attacker without markers`() {
        val g = duel()
        g.startTurn(SeededRng(1)); g.beginActivation(g.models[0])
        val a = g.models[0]; val t = g.models[1]; val w = g.meleeWeapons(a).first()
        val r = cache.get(g.attackContext(a, w, t)).first
        assertEquals(0, g.bloodSpendCap(a, w, t, r.spec))
        a.blood = 9
        assertEquals(6, g.bloodSpendCap(a, w, t, r.spec), "at most 6, as the resolver caps it")
        assertEquals(0, g.bloodSpendCap(a, w, a, r.spec), "a friend is never the defending side")
    }

    @Test
    fun `the attacker's calculation counts the Blood Marker case and what the AI would spend`() {
        val g = duel(); g.models[0].blood = 3
        g.choosers[1] = HeuristicAi(Personality("test", 0.5, 0.5))
        g.startTurn(SeededRng(1)); g.beginActivation(g.models[0])
        val a = g.models[0]; val t = g.models[1]; val w = g.meleeWeapons(a).first()
        val (r, o) = cache.get(g.attackContext(a, w, t))
        val ex = tc.engine.rules.Explain.attack("x", emptyList(), r, o).withBlood(g, a, w, t, r)
        val sec = ex.sections.single { it.title == "Blood Markers" }
        assertEquals(1 + 4 + 1, sec.lines.size, "a header, one line per 0..3 spent, the AI note")
        assertTrue(sec.lines.last().label.startsWith("Your AI opponent would spend"))
        // and a resolve with the scripted dice still works with the shared cap
        g.apply(Action.Fight(1, w.id), ScriptedRng(List(40) { 4 }))
    }
}
