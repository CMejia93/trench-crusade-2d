package tc.engine.campaign

import tc.engine.roster.Templates
import tc.engine.sim.Scenario
import tc.engine.sim.TestShared
import kotlin.test.*

/** BUILD-1 C6: the rounds of a campaign (Rulebook pp.50-52), without playing a game. */
class RoundsTest {
    private val data = TestShared.data
    private fun new(seed: Long = 5, length: Int = 12, human: Boolean = true) = Rounds.create(data, "c", seed, Templates.all(data).first { it.category == 700 && it.faction == "New Antioch" }.roster(), "warrior-saint", length, human = human)

    @Test fun `three rivals of other factions with a Patron each`() {
        for (seed in 1L..20L) {
            val c = new(seed); assertEquals(4, c.players.size); assertEquals(4, c.players.map { it.warband.faction }.distinct().size); assertEquals(4, c.players.map { it.name }.distinct().size)
            assertTrue(c.players.all { it.warband.patron != null }); assertEquals(listOf(true, false, false, false), c.players.map { it.human })
            assertEquals(c, new(seed)); assertEquals(c, Campaigns.fromJson(Campaigns.toJson(c)))
        }
    }

    @Test fun `everybody meets everybody`() {
        for (r in 1..12) assertEquals((0..3).toSet(), Rounds.pairs(4, r).flatten().toSet())
        assertEquals(6, (1..3).flatMap { Rounds.pairs(4, it) }.map { it.toSet() }.distinct().size)
    }

    @Test fun `the scenario comes from the table of the game - Rulebook p51`() {
        assertEquals(listOf("I", "II", "XI", "III", "VII"), Rounds.table(3, 12)); assertEquals("V", Rounds.table(4, 12)[1]); assertEquals("X", Rounds.table(11, 12).last())
        assertEquals(listOf("XII"), Rounds.table(12, 12)); assertEquals(listOf("XII"), Rounds.table(6, 6))
        val seen = HashSet<String>(); var asked = 0
        for (seed in 1L..60L) {
            val c = new(seed)
            for (f in c.fixtures) {
                if (f.scenario == null) { asked++; assertEquals(0, f.chooser); assertEquals(Rounds.available(1, 12), f.choices); assertEquals(Stage.CHOOSE_SCENARIO, Rounds.stage(c).first)
                    val i = c.fixtures.indexOf(f); assertEquals("II", Rounds.choose(c, i, "II").fixtures[i].scenario); assertFailsWith<IllegalArgumentException> { Rounds.choose(c, i, "XII") } }
                else { seen += f.scenario!!; assertNotNull(Scenario.byId(f.scenario!!)) }
            }
        }
        assertEquals(Rounds.available(1, 12).toSet(), seen); assertTrue(asked in 1..25, "$asked")
    }

    @Test fun `a game leads to its after battle steps and the round goes on`() {
        var c = new(3); if (Rounds.stage(c).first == Stage.CHOOSE_SCENARIO) c = Rounds.choose(c, Rounds.stage(c).second, "I")
        val (s, i) = Rounds.stage(c); assertEquals(Stage.PLAY, s)
        val f = c.fixtures[i]; val forces = f.pair.map { Rounds.force(data, c, i, it).auto() }
        assertNull(Rounds.forfeit(c, i, forces))
        val reports = f.pair.indices.map { MatchReport(if (it == 0) Outcome.WIN else Outcome.LOSS, c.players[f.pair[1 - it]].name, forces[it], standing = forces[it]) }
        c = Rounds.played(c, i, reports); assertEquals(Stage.AFTER_BATTLE, Rounds.stage(c).first)
        // the person answers with the first option; the rival by itself
        var v = CampaignAi.play(data, c)
        while (v.prompt != null) { assertTrue(v.now.players[v.prompt!!.player].human); v = CampaignPhase.answer(data, v.campaign, CampaignAi.answer(data, v)); v = CampaignAi.play(data, v.campaign) }
        c = Rounds.afterPhase(v.campaign)
        assertEquals(1, c.round); assertEquals(Stage.RIVALS, Rounds.stage(c).first); assertEquals(listOf(1, 1), f.pair.map { c.players[it].played }); assertEquals(15, c.players[f.pair[0]].cvp)
        assertEquals(f.pair[0], Rounds.standings(c)[0])
        val forfeited = Rounds.forfeit(c, 0, listOf(listOf(1), emptyList()))!!; assertEquals(listOf(Outcome.WIN, Outcome.LOSS), forfeited.map { it.outcome })
    }
}
