package tc.engine.sim

import tc.engine.data.BATTERY_SHOT
import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** APP-189: the ranged weapons the active model could Shoot with now, with a target or without one (Rulebook p.16: distances may be measured at any time; p.20, p.21). */
class GunsReadyTest {
    private val data = TestShared.data
    private fun game(key: String, foe: Pos = Pos(60, 8), battery: Boolean = false): GameState {
        val b = Board(64, 16, List(64 * 16) { Terrain.OPEN })
        val g = GameState(data, b, listOf(ModelState(0, 0, 0, data.model(key), Pos(9, 5)), ModelState(1, 1, 0, data.model("yeoman"), foe)), 5, TestShared.cache, ArrayList())
        g.choosers[0] = NoChoice; g.choosers[1] = NoChoice
        if (battery) { g.batteries += GameState.Battery(0); g.placeBattery(g.batteries[0], Pos(10, 5)) }
        g.startTurn(SeededRng(1)); g.beginActivation(g.models[0])
        return g
    }
    private fun GameState.ready() = gunsReady().map { (w, r) -> w.id to r }

    @Test fun aRifleAndAGrenadeAreBothReadyWithNoOneInReach() {
        val g = game("yeoman+frag-grenade")
        assertTrue(g.legalActions().none { it is Action.Shoot }, "the enemy is about 50\" away")
        assertEquals(setOf("bolt-action-rifle-yeoman" to 24, "frag-grenade" to 8), g.ready().toSet())
    }

    @Test fun everyShotOffComesFromAReadyGun() {
        val g = game("yeoman+frag-grenade", Pos(15, 5))
        assertEquals(g.ready().map { it.first }.toSet(), g.legalActions().filterIsInstance<Action.Shoot>().map { it.weaponId }.toSet())
    }

    @Test fun aModelWithNoRangedWeaponHasNone() = assertEquals(emptyList(), game("wretched").ready())

    @Test fun nothingIsReadyAfterTheShotNorOnceReloadEndsTheActivation() {
        val g = game("yeoman")
        g.act.shot = true
        assertEquals(emptyList(), g.ready(), "one Shoot ACTION (Rulebook p.11)")
        val reload = game("yeoman")
        reload.endAct(EndReason.RELOAD, "Machine Gun")
        assertEquals(emptyList(), reload.ready(), "RELOAD ends the Activation (Rulebook p.27)")
    }

    @Test fun aSpentConsumableAndAnEnemyWithinOneInchTakeThemAway() {
        val g = game("yeoman+frag-grenade")
        g.models[0].usedUp += "frag-grenade"
        assertEquals(listOf("bolt-action-rifle-yeoman" to 24), g.ready())
        assertEquals(emptyList(), game("yeoman", Pos(10, 5)).ready(), "engaged")
    }

    @Test fun aGunBatteryTheModelCanFireIsReadyToo() {
        // Sultanate p.21: 48", measured from the Grand Cannon
        assertTrue((BATTERY_SHOT + 0) to 48 in game("azeb-skirmisher", battery = true).ready())
    }

    @Test fun aSpellTellsHowFarItReaches() {
        assertEquals(36, castReach("burning-inferno")); assertEquals(data.weapon(INFERNO_ATTACK).range, castReach("burning-inferno"))   // Court p.11
        assertEquals(12, castReach("rend-the-world"))   // Court p.38
        assertNull(castReach("aim"))
    }
}
