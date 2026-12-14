package tc.engine.sim

import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * BUILDER-16 template report: the AI's Injury estimate crashed a game when a target held many Blood Markers. Spending k markers asks for
 * k extra dice, and the exact pool stops at 14 dice ("pool size out of range: 15"); before that, a 12-die pool overflowed `Frac.plus`.
 * The estimate now caps the extra dice at 10 (base up to 4 + 10 = 14). Not a rule change: the AI only weighs the odds.
 */
class AiInjuryOddsTest {
    private val data = TestShared.data

    @Test fun `the injury estimate takes any number of extra dice`() {
        val w = Warband("A", listOf("wretched"))
        val g = Simulator.newGameUndeployed(data, TestShared.cache, w, w, true)
        val ai = HeuristicAi(Personality.BALANCED)
        val t = g.models[1]
        val ten = ai.injuryValue(g, t, 10, 0, bloodbath = true, tough = false, deadly = true)
        for (extra in listOf(12, 13, 20, 30)) {
            val v = ai.injuryValue(g, t, extra, 0, bloodbath = true, tough = false, deadly = true)
            assertTrue(v.isFinite() && v >= ten - 1e-9, "extra $extra: $v vs $ten")
        }
        assertTrue(ai.injuryValue(g, t, -20, 0, bloodbath = false, tough = false).isFinite())
    }
}
