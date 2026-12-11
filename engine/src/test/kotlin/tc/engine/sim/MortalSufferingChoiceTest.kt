package tc.engine.sim

import tc.engine.data.GameData
import tc.engine.data.WeaponDef
import tc.engine.dice.SeededRng
import tc.engine.rules.ResolvedAttack
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Mortal Suffering says a Court model CAN take a Sin Marker instead of placing a Blood Marker: the player decides, it is not forced. */
class MortalSufferingChoiceTest {
    private val data = GameData.loadBundled()
    private val cache = OddsCache(data)

    private class Picks(val sin: Boolean) : BloodChooser {
        override fun spendOnAttackRoll(g: GameState, attacker: ModelState, weapon: WeaponDef, target: ModelState, resolved: ResolvedAttack): Int = 0
        override fun spendOnInjury(g: GameState, attacker: ModelState, weapon: WeaponDef, target: ModelState, resolved: ResolvedAttack, critical: Boolean): InjurySpend = InjurySpend.NONE
        var asked = 0; val rules = ArrayList<String>()
        override fun mortalSuffering(g: GameState, by: ModelState, target: ModelState, rule: String): Boolean { asked++; rules += rule; return sin }
    }

    /** A Sorcerer casts Burning Inferno (cost `cost`) at a Lieutenant; returns the game once a run in which the direct hit was only a Minor Hit is found. */
    private fun inferno(chooser: Picks?, cost: Int = 1, seeds: LongRange = 1L..200L, accept: (GameState) -> Boolean): GameState {
        for (seed in seeds) {
            val b = Board(30, 5, List(150) { Terrain.OPEN })
            val ms = listOf(ModelState(0, 0, 0, data.model("sorcerer"), Pos(2, 2)), ModelState(1, 1, 1, data.model("lieutenant"), Pos(10, 2)))
            val g = GameState(data, b, ms, 5, cache, ArrayList())
            if (chooser != null) g.choosers[0] = chooser
            g.startTurn(SeededRng(1)); g.beginActivation(ms[0]); ms[0].sin = 3
            g.apply(g.legalActions().filterIsInstance<Action.Cast>().first { it.spell == "burning-inferno" && it.cost == cost && it.targetId == 1 }, SeededRng(seed))
            if (accept(g)) return g
        }
        error("no run matched in $seeds")
    }

    @Test fun `the reported case - a minor hit from Burning Inferno on a Lieutenant - leaves no Blood Marker when the Sin Marker is taken and does when it is declined`() {
        // taken (the default): the Sorcerer gains the Sin Marker, the Lieutenant none
        val taken = inferno(null) { g -> g.models[1].alive && g.log!!.any { "minor hit" in it } }
        assertEquals(0, taken.models[1].blood)
        assertTrue(taken.log!!.any { "Mortal Suffering" in it && "instead of placing a Blood Marker on" in it })
        // declined: the same kind of hit leaves Blood Markers on the Lieutenant (the Minor Hit's, plus FIRE's)
        val declined = Picks(false)
        val g = inferno(declined) { g -> g.models[1].alive && g.log!!.any { "minor hit" in it } }
        assertTrue(declined.asked >= 2, "asked for the injury's marker and for FIRE's")
        assertEquals(2, g.models[1].blood, "a Minor Hit marker and the FIRE marker")
        assertEquals(setOf("Mortal Suffering"), declined.rules.toSet())
        assertEquals(2, g.models[0].sin, "the Sorcerer paid 1 of its 3 Sin Markers and gained none")
    }

    @Test fun `taking the Sin Marker leaves the Blood Markers where they were`() {
        val yes = Picks(true)
        val g = inferno(yes) { g -> g.models[1].alive && g.log!!.any { "minor hit" in it } }
        assertEquals(0, g.models[1].blood)
        assertTrue(yes.asked >= 2)
        assertEquals(2 + yes.asked, g.models[0].sin, "paid 1 of 3, then one Sin Marker per placement")
    }
}
