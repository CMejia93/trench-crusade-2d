package tc.engine.roster

import tc.engine.data.GameData
import kotlin.test.Test
import kotlin.test.assertTrue

class SamplesTest {
    private val data = GameData.loadBundled()
    // keep in sync with SAMPLE_WARBANDS in the app's Setup.kt
    private val samples = listOf(
        mapOf("yuzbasi+janissary-veteran" to 1, "brazen-bull" to 1, "janissary+combat-helmet" to 1, "jabirean-alchemist" to 1, "sultanate-sapper" to 1),
        mapOf("yuzbasi" to 1, "lion-of-jabir" to 1, "azeb-skirmisher+light-skirmishers" to 6, "azeb-skirmisher+~jezzail+~trench-club+shotgun+trench-knife+standard-armour+gas-mask" to 1, "azeb-skirmisher+~jezzail+~trench-club+flamethrower+trench-knife" to 3),
        mapOf("praetor" to 1, "desecrated-saint" to 1, "hell-knight+fear-upgrade+heavy-flamethrower" to 1, "sorcerer" to 1, "pit-locust" to 1),
        mapOf("praetor" to 1, "yoke-fiend" to 5, "yoke-fiend+~trench-club+restraining-muzzle+shotgun" to 3, "wretched" to 4, "wretched+~trench-club+arquebus" to 3),
        mapOf("lieutenant+combat-helmet" to 1, "sniper-priest" to 2, "trench-cleric+dup:pistol" to 1, "mech-infantry" to 3, "combat-medic" to 1),
        mapOf("lieutenant+combat-helmet" to 1, "yeoman" to 4, "yeoman+mountaineer-kit" to 3, "shock-trooper" to 3, "combat-engineer" to 1, "combat-medic" to 1),
    )
    @Test fun samplesAreLegalAt700() {
        for (m in samples) {
            val probs = Rosters.validate(data, Roster("s", m, 700)).filter { it.severity == Severity.ERROR }
            println("SAMPLE $m cost=${Rosters.cost(data, m)} -> ${probs.map { it.text }}")
            assertTrue(probs.isEmpty(), probs.toString())
            assertTrue(Rosters.cost(data, m) in 690..700, "cost ${Rosters.cost(data, m)}")
        }
    }
}

class GlyphTest {
    @Test fun tenthUnitIsNotAColon() {
        val data = GameData.loadBundled()
        val g = tc.engine.sim.Render.glyph(tc.engine.sim.ModelState(0, 0, 9, data.model("wretched"), tc.engine.sim.Pos(0, 0)), 0)
        kotlin.test.assertEquals('⑩', g)
    }
}
