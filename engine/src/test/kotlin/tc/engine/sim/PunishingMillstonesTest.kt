package tc.engine.sim

import kotlin.test.Test
import kotlin.test.assertEquals

/** Punishing Millstones (Procession of the Sacred Affliction p.11) and the Blessed Millstone's Weighted with Sin (p.16). */
class PunishingMillstonesTest {
    private val data = TestShared.data
    private fun game(attacker: String): GameState {
        val b = Board(30, 8, MutableList(240) { Terrain.OPEN })
        val models = listOf(ModelState(0, 0, 0, data.model(attacker), Pos(5, 3)), ModelState(1, 1, 1, data.model("trench-pilgrim"), Pos(6, 3)))
        return GameState(data, b, models, 5, TestShared.cache, ArrayList()).also { it.choosers[0] = NoChoice; it.choosers[1] = NoChoice }
    }
    private fun inj(attacker: String, down: Boolean): Int {
        val g = game(attacker); val a = g.models[0]; val t = g.models[1]
        if (down) t.status = Status.DOWN
        return g.attackContext(a, g.meleeWeapons(a).first(), t).injParts.filter { it.first.startsWith("Punishing Millstones") }.sumOf { it.second }
    }

    @Test fun `+1 INJURY DICE in melee against a Down target (p11)`() {
        assertEquals(1, inj("leper-pilgrim+sword-axe", true))
        assertEquals(0, inj("leper-pilgrim+sword-axe", false))
        assertEquals(0, inj("trench-pilgrim+sword-axe", true))
    }

    @Test fun `+2 with a Blessed Millstone (p16)`() {
        assertEquals(2, inj("leper-pilgrim+blessed-millstone+sword-axe", true))
    }
}
