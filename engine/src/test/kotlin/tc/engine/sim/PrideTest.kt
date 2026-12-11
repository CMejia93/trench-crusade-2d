package tc.engine.sim

import tc.engine.data.GameData
import tc.engine.data.ModelDef
import tc.engine.dice.Injury
import tc.engine.dice.RollResult
import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import tc.engine.dice.SuccessRoll
import tc.engine.rules.Resolver
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The High Cathedra of Pride (Court compendium, pp.16-19): Proud Standard, Prideful, Wounded Pride, the Cloak and the Lightbringer Rifle. */
class PrideTest {
    private val data = GameData.loadBundled()
    private val cache = OddsCache(data)
    private fun p(x: Int, y: Int) = Pos(x, y)
    private fun with(id: String, vararg extra: String): ModelDef = data.model(id).let { it.copy(abilities = it.abilities + extra) }
    private val log = ArrayList<String>()

    private fun game(vararg ms: Triple<Int, ModelDef, Pos>, heights: List<Int>? = null): GameState {
        log.clear()
        val b = Board(30, 5, List(150) { Terrain.OPEN }, heights)
        val models = ms.mapIndexed { i, (side, def, pos) -> ModelState(i, side, i, def, pos) }
        val g = GameState(data, b, models, 5, cache, log)
        g.startTurn(SeededRng(1)); g.beginActivation(models[0])
        return g
    }
    /** A Critical hit roll (five dice of 6) followed by Injury dice of 1, so the target survives to be moved. */
    private fun sixes() = ScriptedRng(List(5) { 6 } + List(80) { 1 })

    // ---- Proud Standard (p.17): the Critical Success roll is 1 lower while a standing model holds the Troop Flag ----------------------------
    @Test fun `a roll of 11 is a Critical Success once the threshold drops by one`() {
        assertEquals(RollResult.SUCCESS, SuccessRoll.classify(11))
        assertEquals(RollResult.CRITICAL, SuccessRoll.classify(11, 11))
        assertEquals(RollResult.SUCCESS, SuccessRoll.classify(10, 11))
        assertEquals(RollResult.FAILURE, SuccessRoll.classify(6, 11))
        assertTrue(SuccessRoll.probabilities(0, 11).getValue(RollResult.CRITICAL).toDouble() > SuccessRoll.probabilities(0).getValue(RollResult.CRITICAL).toDouble(), "a lower threshold means more criticals")
    }

    @Test fun `the Troop Flag bearer standing lowers the Critical threshold for the whole warband and Down switches it off`() {
        val bearer = with("hell-knight+troop-flag-pride", "proud-standard")
        val g = game(Triple(0, with("yoke-fiend", "proud-standard"), p(2, 2)), Triple(1, data.model("lieutenant"), p(3, 2)), Triple(0, bearer, p(5, 2)))
        val a = g.models[0]; val t = g.models[1]
        val w = g.fightWeapons(a).first()
        assertTrue(g.proudStandard(0))
        assertEquals(listOf("Proud Standard" to 1), g.attackContext(a, w, t).critParts)
        assertEquals(11, Resolver.resolve(data, g.attackContext(a, w, t)).spec.critAt)
        g.models[2].status = Status.DOWN
        assertFalse(g.proudStandard(0), "a Down flag-bearer lowers nothing")
        assertEquals(12, Resolver.resolve(data, g.attackContext(a, w, t)).spec.critAt)
        g.models[2].status = Status.ACTIVE
        g.models[2].status = Status.OUT
        assertFalse(g.proudStandard(0), "nor does a dead one")
    }

    @Test fun `the enemy gets no Proud Standard from my flag`() {
        val g = game(Triple(0, with("yoke-fiend", "proud-standard"), p(2, 2)), Triple(1, data.model("lieutenant"), p(3, 2)), Triple(0, with("hell-knight+troop-flag-pride", "proud-standard"), p(5, 2)))
        val w = g.fightWeapons(g.models[1]).first()
        assertEquals(12, Resolver.resolve(data, g.attackContext(g.models[1], w, g.models[0])).spec.critAt)
    }

    // ---- Prideful (p.17) -----------------------------------------------------------------------------------------------------------------------
    @Test fun `an unmuzzled Yoke Fiend of Pride never chooses to retreat`() {
        val proud = game(Triple(0, with("yoke-fiend", "prideful"), p(2, 2)), Triple(1, data.model("lieutenant"), p(3, 2)))
        assertFalse(proud.legalActions().any { it is Action.Retreat }, "Prideful: no voluntary retreat")
        assertTrue(proud.legalActions().any { it is Action.Fight }, "but it can still fight")
        val plain = game(Triple(0, data.model("yoke-fiend"), p(2, 2)), Triple(1, data.model("lieutenant"), p(3, 2)))
        assertTrue(plain.legalActions().any { it is Action.Retreat }, "the ordinary Yoke Fiend may retreat")
    }

    // ---- Wounded Pride (p.19) ------------------------------------------------------------------------------------------------------------------
    @Test fun `Wounded Pride puts the same Blood Markers next to a non-ELITE attacker`() {
        val g = game(Triple(0, data.model("azeb-skirmisher"), p(2, 2)), Triple(1, with("hell-knight", "wounded-pride"), p(3, 2)))
        g.choosers[0] = NoChoice.declineSuffering(); g.choosers[1] = NoChoice.declineSuffering()   // Mortal Suffering would turn the markers into Sin Markers
        val a = g.models[0]; val t = g.models[1]
        g.apply(Action.Fight(1, "trench-club"), ScriptedRng(List(5) { 4 } + List(40) { 1 }))
        assertEquals(1, t.blood, "the minor hit placed a Blood Marker next to the Hell Knight")
        assertEquals(1, a.blood, "and Wounded Pride placed the same number next to the attacker")
        assertTrue(log.any { it.contains("Wounded Pride") })
    }

    @Test fun `Wounded Pride ignores an ELITE attacker`() {
        val g = game(Triple(0, data.model("hell-knight"), p(2, 2)), Triple(1, with("hell-knight", "wounded-pride"), p(3, 2)))
        g.choosers[0] = NoChoice.declineSuffering(); g.choosers[1] = NoChoice.declineSuffering()
        val a = g.models[0]
        g.apply(Action.Fight(1, g.fightWeapons(a).first().id), ScriptedRng(List(5) { 4 } + List(40) { 1 }))
        assertEquals(0, a.blood)
        assertFalse(log.any { it.contains("Wounded Pride") })
    }

    // ---- Cloak of the Morningstar (p.18): Defiant Rebellion -----------------------------------------------------------------------------------
    @Test fun `Defiant Rebellion refuses every forced move`() {
        val g = game(Triple(0, data.model("lieutenant"), p(2, 2)), Triple(1, data.model("hell-knight+cloak-of-the-morningstar"), p(4, 2)), Triple(1, data.model("hell-knight"), p(4, 3)))
        assertTrue(g.cannotBeMoved(g.models[1]))
        assertFalse(g.forcedStep(g.models[1], p(5, 2), SeededRng(1)))
        assertEquals(p(4, 2), g.models[1].pos)
        assertTrue(g.forcedStep(g.models[2], p(5, 3), SeededRng(1)), "an ordinary model can be moved")
        assertEquals(p(5, 3), g.models[2].pos)
    }

    // ---- Lightbringer Rifle (p.18): Pride Comes Before the Fall -------------------------------------------------------------------------------
    private fun cliff(): List<Int> = List(150) { i -> val x = i % 30; if (x in 6..8) 4 else 0 }   // a 4" high plateau between x=6 and x=8

    @Test fun `the Lightbringer gains 3 DICE against a target at least 2 inches higher`() {
        val g = game(Triple(0, data.model("hell-knight+lightbringer-rifle"), p(2, 2)), Triple(1, data.model("lieutenant"), p(7, 2)), heights = cliff())
        val w = data.weapon("lightbringer-rifle")
        val high = g.attackContext(g.models[0], w, g.models[1])
        assertTrue(high.hitParts.any { it.first.startsWith("Pride Comes Before the Fall") && it.second == 3 })
        g.models[1].pos = p(10, 2)
        val low = g.attackContext(g.models[0], w, g.models[1])
        assertFalse(low.hitParts.any { it.first.startsWith("Pride Comes Before the Fall") })
    }

    @Test fun `a Lightbringer hit sends a target within 2 inches of a ledge over it`() {
        val g = game(Triple(0, data.model("hell-knight+lightbringer-rifle"), p(2, 2)), Triple(1, data.model("hell-knight"), p(8, 2)), heights = cliff())
        g.apply(Action.Shoot(1, "lightbringer-rifle"), sixes())
        assertTrue(log.any { it.contains("Pride Comes Before the Fall") }, log.joinToString(" | "))
        assertTrue(log.any { it.contains("sent over the ledge") }, log.joinToString(" | "))
        assertTrue(g.models[1].pos.x >= 9)
    }

    @Test fun `a target nowhere near a ledge stays where it is`() {
        val g = game(Triple(0, data.model("hell-knight+lightbringer-rifle"), p(12, 2)), Triple(1, data.model("hell-knight"), p(22, 2)), heights = cliff())
        g.apply(Action.Shoot(1, "lightbringer-rifle"), sixes())
        assertFalse(log.any { it.contains("sent over the ledge") })
        assertEquals(22, g.models[1].pos.x)
    }

    @Test fun `the Cloak keeps its wearer on the ledge`() {
        val g = game(Triple(0, data.model("hell-knight+lightbringer-rifle"), p(2, 2)), Triple(1, data.model("hell-knight+cloak-of-the-morningstar"), p(8, 2)), heights = cliff())
        g.apply(Action.Shoot(1, "lightbringer-rifle"), sixes())
        assertFalse(log.any { it.contains("sent over the ledge") })
        assertTrue(log.any { it.contains("Defiant Rebellion") }, log.joinToString(" | "))
        assertEquals(8, g.models[1].pos.x)
    }
}
