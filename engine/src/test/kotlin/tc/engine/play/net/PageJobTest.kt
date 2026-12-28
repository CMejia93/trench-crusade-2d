package tc.engine.play.net

import tc.engine.campaign.CampaignAi
import tc.engine.campaign.CampaignPhase
import tc.engine.campaign.Campaigns
import tc.engine.campaign.Rounds
import tc.engine.campaign.Stage
import tc.engine.i18n.Lang
import tc.engine.i18n.Tr
import tc.engine.sim.Cell
import tc.engine.sim.FeatureKind
import tc.engine.sim.MapIo
import tc.engine.sim.MapLayout
import tc.engine.sim.Maps
import tc.engine.sim.Piece
import tc.engine.sim.Placement
import tc.engine.sim.PlayerMaps
import tc.engine.sim.Pos
import tc.engine.sim.TableCheck
import tc.engine.sim.Terrain
import tc.engine.sim.TestShared
import tc.engine.sim.Setting
import tc.engine.sim.randomTable
import tc.engine.roster.Rosters
import tc.engine.roster.Templates
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** APP-241: what the web page's Worker works out, sent as text both ways, is what the page would have worked out itself. */
class PageJobTest {
    private fun done(kind: PageJob.Kind, arg: String) = PageJob.decode(PageJob(kind, arg).encode()).run(TestShared.data)

    private val broken: List<MapLayout> = run {
        val rocks = PlayerMaps.piece("rocks")
        val wall = Piece("Wall", 1, 36, (0..35).associate { Pos(0, it) to Cell(Terrain.WALL) }, kind = FeatureKind.SIGHT_BLOCKER)
        listOf(
            MapLayout("small", "S", 24, 24, emptyList(), zone = 3),
            MapLayout("twice", "T", 36, 36, listOf(Placement(rocks, 9, 9, single = true, id = "a"), Placement(rocks, 19, 9, single = true, id = "a"))),
            MapLayout("cut", "C", 36, 36, listOf(Placement(wall, 17, 0, single = true))),
        )
    }

    @Test fun aMapIsCheckedTheSameThroughTheWorkersText() {
        for (lang in Lang.entries) Tr.with(lang) {
            for (l in Maps.all + broken) assertEquals(TableCheck.of(l), TableCheck.decode(done(PageJob.Kind.MAP_CHECK, MapIo.toJson(l))), "$lang ${l.id}")
        }
        for (l in broken) assertTrue(TableCheck.of(l).lines.any { it.blocks }, l.id)
    }

    /** Why a scenario does not suit a map is a text, so the job names the language it is read in. */
    @Test fun aJobCarriesItsLanguage() {
        for (lang in Lang.entries) Tr.with(lang) { assertEquals(lang, PageJob.decode(PageJob(PageJob.Kind.MAP_CHECK, "").encode()).lang) }
    }

    @Test fun aRandomTableComesBackAsItWasMade() {
        for (seed in listOf(3L, -8_000_000_000_000_000_001L)) {
            val here = randomTable(seed, checked = true); val back = MapIo.fromJson(done(PageJob.Kind.MAP_RANDOM, "$seed"))
            assertEquals(MapIo.toJson(here), MapIo.toJson(back)); assertEquals(here.setting to here.digs, back.setting to back.digs)
            assertNotEquals(Setting.PLAIN, back.setting)          // SCENARIOS-34
        }
    }

    @Test fun theRivalsPlayTheSamePhase() {
        val data = TestShared.data
        val c = Rounds.create(data, "job", 7L, Templates.all(data).first { it.category == 700 }.roster(), null, length = 6, human = false)
        val after = Rounds.playRivals(data, TestShared.cache, c, 0)
        assertEquals(Stage.AFTER_BATTLE, Rounds.stage(after).first)
        val here = CampaignAi.play(data, after); val there = Campaigns.fromJson(done(PageJob.Kind.PHASE, Campaigns.toJson(after)))!!
        assertEquals(here.campaign, there)
        val shown = CampaignPhase.view(data, there)
        assertEquals(listOf(here.now, here.prompt, here.notes), listOf(shown.now, shown.prompt, shown.notes), "what the page shows")
    }

    @Test fun whatAModelBuysIsWhatTheBuilderOffers() {
        val ids = done(PageJob.Kind.BOUGHT, "trench-pilgrim").split('\n')
        assertEquals(Rosters.arms(TestShared.data, "trench-pilgrim"), ids)
        assertTrue(ids.size > 3 && ids.all { it.substringBefore('@') in TestShared.data.weapons }, "$ids")
    }
}
