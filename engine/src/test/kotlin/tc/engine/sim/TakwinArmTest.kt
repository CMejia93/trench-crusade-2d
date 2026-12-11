package tc.engine.sim

import tc.engine.data.GameData
import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Human Hands with an Additional Arm (House of Wisdom, Sultanate p.25): the Takwin Homunculus makes 1 Melee Attack with each Melee Weapon it has, even a CLEAVE
 * one, the Off-Hand modifier applying to the last; its Shoot ACTION makes 1 Ranged Attack with each of up to two Ranged Weapons, even an AUTOMATIC one.
 */
class TakwinArmTest {
    private val data = GameData.loadBundled()
    private val cache = OddsCache(data)
    private val arm = "takwin-homunculus+formula-additional-arm+formula-human-hands"

    private fun game(key: String, enemyAt: Pos): GameState {
        val b = Board(30, 5, MutableList(150) { Terrain.OPEN })
        val models = listOf(ModelState(0, 0, 0, data.model(key), Pos(3, 2)), ModelState(1, 1, 0, data.model("brazen-bull"), enemyAt))
        val g = GameState(data, b, models, 5, cache)
        g.startTurn(SeededRng(1)); g.beginActivation(models[0])
        return g
    }

    @Test fun `three Melee Weapons - one attack each, only the last is Off-Hand`() {
        val g = game("$arm+sword-axe+trench-club+trench-knife", Pos(4, 2))
        val me = g.models[0]
        val fights = g.legalActions().filterIsInstance<Action.Fight>()
        assertEquals(setOf("sword-axe", "trench-club", "trench-knife"), fights.map { it.weaponId }.toSet())
        assertFalse(g.fightOffHand(me, data.weapon("sword-axe")))
        g.apply(Action.Fight(1, "sword-axe"), ScriptedRng(List(40) { 1 }))
        // the second of three is not the Off-Hand attack
        assertFalse(g.fightOffHand(me, data.weapon("trench-club")))
        g.apply(Action.Fight(1, "trench-club"), ScriptedRng(List(40) { 1 }))
        assertTrue(g.fightOffHand(me, data.weapon("trench-knife")))
        g.apply(Action.Fight(1, "trench-knife"), ScriptedRng(List(40) { 1 }))
        assertTrue(g.legalActions().none { it is Action.Fight }, "all three weapons used: the Fight ACTION is complete")
    }

    @Test fun `without the Additional Arm the second weapon is the Off-Hand attack and ends the Fight`() {
        val g = game("takwin-homunculus+formula-human-hands+sword-axe+trench-club", Pos(4, 2))
        g.apply(Action.Fight(1, "sword-axe"), ScriptedRng(List(40) { 1 }))
        assertTrue(g.fightOffHand(g.models[0], data.weapon("trench-club")))
    }

    @Test fun `two Ranged Weapons - a second Shoot with the other weapon right after the first`() {
        val g = game("$arm+pistol+automatic-pistol+sword-axe", Pos(10, 2))
        assertTrue(g.legalActions().any { it is Action.Shoot && it.weaponId == "automatic-pistol" })
        g.apply(Action.Shoot(1, "automatic-pistol"), ScriptedRng(List(40) { 1 }))
        val next = g.legalActions().filterIsInstance<Action.Shoot>()
        assertEquals(listOf("pistol"), next.map { it.weaponId }.distinct(), "only the other weapon")
        g.apply(Action.Shoot(1, "pistol"), ScriptedRng(List(40) { 1 }))
        assertTrue(g.legalActions().none { it is Action.Shoot }, "up to two Ranged Weapons")
    }

    @Test fun `a plain Homunculus cannot fire a second weapon`() {
        val g = game("takwin-homunculus+formula-human-hands+pistol+sword-axe", Pos(10, 2))
        g.apply(Action.Shoot(1, "pistol"), ScriptedRng(List(40) { 1 }))
        assertTrue(g.legalActions().none { it is Action.Shoot })
    }
}
