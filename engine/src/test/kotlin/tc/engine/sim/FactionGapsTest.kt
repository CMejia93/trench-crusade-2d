package tc.engine.sim

import tc.engine.data.GameData
import tc.engine.data.WeaponKind
import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** SIM-12: not-simulated rules of the audited factions that no other item names (docs/plans/2026-12-13-sim-6-general-gaps.md, section 4). */
class FactionGapsTest {
    private val data = GameData.loadBundled()
    private val cache = OddsCache(data)
    private fun p(x: Int, y: Int) = Pos(x, y)
    private val w = 20; private val h = 11

    /** Rubble (standable Cover) down column 10. */
    private fun rubble(): Board {
        val at = { i: Int -> i % w == 10 }
        return Board(w, h, List(w * h) { if (at(it)) Terrain.COVER else Terrain.OPEN }, obstacles = List(w * h) { if (at(it)) 1 else 0 },
            looks = List(w * h) { if (at(it)) Look.DEBRIS else Look.NONE })
    }

    @Test fun `Rampant Charge - IGNORE DEFENDED OBSTACLE, the defender behind an obstacle gets no cover in melee (Alba)`() {
        val trooper = data.model("yeoman")
        val alba = trooper.copy(abilities = trooper.abilities + "rampant-charge")
        for ((attacker, covered) in listOf(trooper to true, alba to false)) {
            val models = listOf(ModelState(0, 0, 0, attacker, p(9, 5)), ModelState(1, 1, 1, data.model("yeoman"), p(10, 5)))
            val g = GameState(data, rubble(), models, 5, cache, ArrayList())
            g.startTurn(SeededRng(1)); g.beginActivation(models[0])
            val melee = data.weaponsOf(attacker).firstOrNull { it.kind == WeaponKind.MELEE } ?: data.weapons.getValue("bayonet")
            val c = g.attackContext(models[0], melee, models[1])
            if (covered) assertTrue(c.targetInCover, "a plain trooper: Defended Obstacle") else assertFalse(c.targetInCover, "Rampant Charge ignores it")
        }
    }
}
