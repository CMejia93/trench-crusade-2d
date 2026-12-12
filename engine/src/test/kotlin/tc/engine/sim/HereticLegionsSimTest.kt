package tc.engine.sim

import kotlin.test.Test
import kotlin.test.assertEquals

/** Heretic Legions (pp.9, 13): Stealth Generator, Unholy Hymns (attacks) and Loping Dash. */
class HereticLegionsSimTest {
    private val data = TestShared.data
    private fun game(vararg ms: Triple<Int, String, Pos>): GameState {
        val b = Board(30, 8, MutableList(240) { Terrain.OPEN })
        val models = ms.mapIndexed { i, (side, id, pos) -> ModelState(i, side, i, data.model(id), pos) }
        return GameState(data, b, models, 5, TestShared.cache, ArrayList()).also { it.choosers[0] = NoChoice; it.choosers[1] = NoChoice }
    }
    private fun GameState.part(a: Int, t: Int, w: String, label: String) = attackContext(models[a], data.weapon(w), models[t]).hitParts.filter { label in it.first }.sumOf { it.second }

    @Test fun `Stealth Generator - -1 DICE to Ranged Attacks against a Death Commando (p9)`() {
        val g = game(Triple(0, "trench-pilgrim+pistol+sword-axe", Pos(5, 3)), Triple(1, "death-commando", Pos(8, 3)), Triple(1, "heretic-trooper", Pos(8, 5)))
        assertEquals(-1, g.part(0, 1, "pistol", "Stealth Generator"))
        assertEquals(0, g.part(0, 2, "pistol", "Stealth Generator"))
        assertEquals(0, g.part(0, 1, "sword-axe", "Stealth Generator"))
    }

    @Test fun `Unholy Hymns - -1 DICE to attacks by enemies within 8 inches of a Chorister (p9)`() {
        val g = game(Triple(0, "trench-pilgrim+pistol", Pos(5, 3)), Triple(1, "chorister", Pos(9, 3)), Triple(1, "heretic-trooper", Pos(6, 3)), Triple(0, "trench-pilgrim+pistol", Pos(20, 3)))
        assertEquals(-1, g.part(0, 2, "pistol", "Unholy Hymns"))
        assertEquals(0, g.part(3, 2, "pistol", "Unholy Hymns"))
        assertEquals(0, g.part(2, 0, "pistol", "Unholy Hymns"))
    }

    @Test fun `Loping Dash - +1 DICE on the War Wolf's Dash only (p13)`() {
        val g = game(Triple(1, "war-wolf", Pos(5, 3)), Triple(0, "heretic-trooper", Pos(20, 3)))
        assertEquals(1, g.lopingDash(g.models[0])); assertEquals(0, g.agile(g.models[0])); assertEquals(0, g.lopingDash(g.models[1]))
    }
}
