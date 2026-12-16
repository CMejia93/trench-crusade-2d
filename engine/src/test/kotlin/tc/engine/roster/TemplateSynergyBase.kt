package tc.engine.roster

import tc.engine.sim.Simulator
import tc.engine.sim.TestShared
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * BUILDER-16 T3 (docs/plans/2026-12-12-warband-templates-and-faction-names.md, sections B5 and E; synergy rows in docs/template-synergy-v1.1.md):
 * a Court template is built around its Sin Markers, so in play it must make them and spend them. Each Court template plays [GAMES] seeded games against
 * the New Antioch horde template of its own category; across them the warband must gain Sin Markers, cast Goetic Spells in most games and lose (spend)
 * some of what it gained. Sin Markers come from the warband's own rule (Mortal Suffering, Court p.6, or the Sin's replacement), spells are cast by
 * paying Sin Markers (Court p.6). A warband gains far more than it can spend (one cast of a spell per Activation, at most 6 markers on a model), so the
 * share spent is low by nature (3% to 90% measured on 2026-12-13); the bar only catches a list with nothing to spend them on. The two hand-made Court
 * samples (BUILDER-16 T1) predate the synergy sheet and are not held to it.
 *
 * TEST-11: [GAMES] is 8 (was 20). On 2026-12-16 every template gave the same verdict on games 0 to 7 as on 0 to 19 and stayed clear of the bars
 * (at least 1.25 Sin Markers a game, spells in 60% of games, 4% of the Sin spent).
 *
 * BUILD-16: the templates are split over [PARTS] subclasses (TemplateSynergyTest, TemplateSynergyBTest, TemplateSynergyCTest, TemplateSynergyDTest; template number mod [PARTS]) so the Slow tests
 * shards can run the halves apart; together they play the same games as one class would.
 */
abstract class TemplateSynergyBase(private val part: Int) {
    private val data = TestShared.data
    private val all = Templates.all(data)

    private fun reference(category: Int): Template =
        all.first { it.faction == "New Antioch" && it.variant == null && it.category == category && it.style == "horde" }

    @Test fun `every Court template makes Sin Markers and spends them on spells`() {
        val report = StringBuilder()
        val failures = ArrayList<String>()
        for ((n, t) in all.filter { it.faction == "Court" && it.id !in HAND_MADE }.withIndex()) {
            if (n % PARTS != part) continue
            val mine = Rosters.warband(data, t.roster(), "A")
            val ref = reference(t.category)
            val theirs = Rosters.warband(data, ref.roster(), "B")
            val start = System.nanoTime()
            val games = (0 until GAMES).toList().parallelStream().map { i -> Simulator.playOne(data, TestShared.cache, mine, theirs, 7L, i) }.toList()
            val gained = games.sumOf { it.sinGained[0] }
            val lost = games.sumOf { it.sinLost[0] }
            val castGames = games.count { it.spellsCast[0] > 0 }
            val wins = games.count { it.winner == 0 }
            report.append("${t.id}: Sin gained $gained, lost $lost, spells in $castGames/$GAMES games, won $wins/$GAMES, ${(System.nanoTime() - start) / 1_000_000} ms, turns ${games.sumOf { it.turns }.toDouble() / GAMES}, per game ${games.joinToString(" ") { "${it.sinGained[0]},${it.sinLost[0]},${it.spellsCast[0]}" }}\n")
            if (gained < GAMES) failures += "${t.id}: only $gained Sin Markers in $GAMES games"
            if (castGames * 100 < GAMES * MIN_CAST_PERCENT) failures += "${t.id}: spells cast in only $castGames of $GAMES games"
            // BUILDER-19: Sin spent from an Altar of Torment counts (the two Greed 800 lists pay from theirs first), so no list is exempt.
            if (lost * 100 < gained * MIN_SPENT_PERCENT) failures += "${t.id}: spent $lost of $gained Sin Markers"
        }
        println(report)
        assertTrue(failures.isEmpty(), failures.joinToString("\n") + "\n" + report)
    }

    companion object {
        const val PARTS = 4
        const val GAMES = 8
        const val MIN_CAST_PERCENT = 50
        const val MIN_SPENT_PERCENT = 3
        val HAND_MADE = setOf("court-700-elite-infernal", "court-700-horde-rabble")
    }
}
