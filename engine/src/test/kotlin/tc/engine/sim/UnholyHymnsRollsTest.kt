package tc.engine.sim

import tc.engine.data.ModelDef
import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** RULES-29: Unholy Hymns (Heretic Legions p.9) is -1 DICE on every Success Roll of an enemy within 8" of a Chorister, not only on attacks. */
class UnholyHymnsRollsTest {
    private val data = TestShared.data
    private fun p(x: Int) = Pos(x, 3)
    private fun m(id: String, vararg ability: String): ModelDef = data.model(id).let { it.copy(abilities = it.abilities + ability) }
    private fun game(vararg ms: Triple<Int, ModelDef, Pos>): GameState {
        val models = ms.mapIndexed { i, (side, d, pos) -> ModelState(i, side, i, d, pos) }
        val g = GameState(data, Board(40, 8, List(320) { Terrain.OPEN }), models, 5, TestShared.cache, ArrayList())
        g.choosers[0] = NoChoice; g.choosers[1] = NoChoice
        g.startTurn(SeededRng(1)); g.beginActivation(models[0])
        return g
    }
    private fun GameState.hymns() = fixedTestParts(models[0]).sumOf { it.second }
    private fun GameState.lines() = log!!.count { "Unholy Hymns" in it }

    @Test fun `a Dash, a climb and an ACTION roll one DICE fewer within 8 inches, shown and rolled alike (p9)`() {
        for ((x, pen) in listOf(5 to -1, 25 to 0)) {
            for ((what, dice) in listOf("RISKY DASH" to 0, "RISKY CLIMB" to 0, "LAYING ON OF HANDS" to 0)) {
                val g = game(Triple(0, m("trench-pilgrim"), p(2)), Triple(1, m("chorister"), p(x)))
                assertEquals(pen, g.hymns(), "$what at $x")
                assertEquals(dice + pen, g.testDice(g.models[0], dice, true, what), "$what at $x")
                assertEquals(-pen, g.lines(), "$what at $x")
            }
        }
    }

    @Test fun `the Necrotic Gaze takes the die once`() {
        val g = game(Triple(0, m("goetic-warlock"), p(2)), Triple(1, m("heretic-trooper"), p(8)), Triple(1, m("chorister"), p(6)))
        val gaze = g.legalActions().filterIsInstance<Action.Cast>().first { it.spell == "necrotic-gaze" && it.targetId == 1 }
        val shown = g.explainAction(g.models[0], gaze, g.actionRoll(g.models[0], gaze)!!)
        assertEquals(1, shown.toString().split("Unholy Hymns").size - 1, shown.toString())
        g.apply(gaze, ScriptedRng(List(40) { 6 }))
        assertEquals(1, g.lines(), g.log.toString())
    }

    @Test fun `an attack still has one DICE fewer, and two Choristers only one`() {
        val g = game(Triple(0, m("trench-pilgrim+pistol"), p(5)), Triple(1, m("chorister"), p(9)), Triple(1, m("chorister"), p(8)), Triple(1, m("heretic-trooper"), p(12)))
        assertEquals(-1, g.hymns())
        assertEquals(listOf(-1), g.attackContext(g.models[0], data.weapon("pistol"), g.models[3]).hitParts.filter { "Unholy Hymns" in it.first }.map { it.second })
    }

    @Test fun `Mounting Madness reaches 4 inches further for every roll (Naval Raiders p36)`() {
        val alone = game(Triple(0, m("trench-pilgrim"), p(2)), Triple(1, m("drowned-chorister", "mounting-madness"), p(14)))
        assertEquals(0, alone.hymns())
        val pair = game(Triple(0, m("trench-pilgrim"), p(2)), Triple(1, m("drowned-chorister", "mounting-madness"), p(14)), Triple(1, m("drowned-chorister"), p(19)))
        assertEquals(-1, pair.hymns())
        assertTrue(pair.testDice(pair.models[0], 0, true, "RISKY DASH") == -1)
    }
}
