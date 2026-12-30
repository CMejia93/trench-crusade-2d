package tc.app

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import tc.engine.campaign.Campaign
import tc.engine.campaign.LiveGames
import tc.engine.campaign.MatchReport
import tc.engine.campaign.Outcome
import tc.engine.campaign.Rounds
import tc.engine.campaign.Stage
import tc.engine.i18n.Lang
import tc.engine.i18n.Tr
import tc.engine.play.InteractiveSession
import tc.engine.play.Prompt
import tc.engine.roster.Templates

/** BUILD-1 C7: the campaign's screens, the save and the way to the table and back. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w800dp-h360dp-land")
class CampaignUiTest {
    @get:Rule val rule = createComposeRule()
    private val device = AndroidDevice(ApplicationProvider.getApplicationContext())
    private val data get() = Holder.data

    @Before fun settings() { Settings.load(ApplicationProvider.getApplicationContext()); device.prefs("campaigns").clear(); warbandsGone() }
    private fun warbandsGone() { device.prefs("rosters").clear(); device.prefs("campaign-rosters").clear() }
    @After fun clean() { Holder.session?.stop(); Holder.session = null; Holder.campaign = null; Holder.campaignGame = null; Holder.title = null; Holder.saver = null; device.prefs("campaigns").clear(); device.prefs("matches").clear(); device.prefs("autosaves").clear(); warbandsGone() }

    private fun wait(what: String, ok: () -> Boolean) {
        val end = System.currentTimeMillis() + 60_000
        while (!ok() && System.currentTimeMillis() < end) { rule.mainClock.advanceTimeBy(100); rule.waitForIdle(); Thread.sleep(10) }
        assertTrue(what, ok())
    }
    private fun there(tag: String) = rule.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty()
    private fun tap(tag: String) { rule.onAllNodesWithTag(tag).onFirst().performClick(); settle() }
    /** Lets the screen settle; with the clock moved by hand (the 2D map's ring never ends), by a few frames. */
    private fun settle() { if (!rule.mainClock.autoAdvance) repeat(3) { rule.waitForIdle(); rule.mainClock.advanceTimeBy(150) }; rule.waitForIdle() }
    /** A campaign whose next step is the person's game of scenario I. */
    private fun campaign(id: String = "c1"): Campaign {
        val c = Rounds.create(data, id, 5L, Templates.all(data).first { it.category == 700 && it.faction == "New Antioch" }.roster(), "warrior-saint")
        return c.copy(fixtures = c.fixtures.map { if (0 in it.pair) it.copy(scenario = "I", chooser = null, choices = emptyList()) else it.copy(scenario = "I") })
    }
    private fun mine() = CampaignStore.get(device, "c1")!!

    @Test fun threeCampaignsAreKept() {
        for (n in 1..3) CampaignStore.save(device, campaign("c$n"))
        assertEquals(listOf("c1", "c2", "c3"), CampaignStore.all(device).map { it.id })
        CampaignStore.delete(device, "c2"); assertEquals(listOf("c1", "c3"), CampaignStore.all(device).map { it.id }); assertEquals(campaign(), mine())
    }

    private fun checkFits(lang: Lang) = Tr.with(lang) {
        CampaignStore.save(device, campaign())
        CampaignRosters.bring(device, warband(700))
        RosterStore.save(device, warband(700))
        rule.setContent { TcTheme { CampaignScreen({}, {}) } }
        rule.waitForIdle()
        rule.assertNoScrollExcept("campaign.list"); rule.assertAllInside()
        tap("campaign.warbands"); rule.assertNoScrollExcept("builder.list"); rule.assertAllInside()
        rule.onNodeWithText(Tr.t("ui.campaign.bring")).performClick(); rule.waitForIdle()
        rule.assertNoScrollExcept("bring.list"); rule.assertAllInside()
        rule.onNodeWithText("←").performClick(); rule.waitForIdle(); rule.onNodeWithText("←").performClick(); rule.waitForIdle()
        tap("campaign.new"); rule.assertNoScrollExcept("campaign.setup"); rule.assertAllInside(); rule.onNodeWithTag("campaign.begin").assertExists()
        rule.onNodeWithText("←").performClick(); rule.waitForIdle()
        tap("campaign.card"); rule.assertNoScrollExcept("camp.next", "camp.warband")
        tap("camp.force"); rule.assertNoScrollExcept("force.list"); assertTrue(there("force.play"))
    }
    @Test fun theScreensFitLandscape() = checkFits(Lang.ES)
    @Test @Config(qualifiers = "w360dp-h800dp-port") fun theScreensFitPortrait() = checkFits(Lang.EN)

    private fun warband(size: Int) = Templates.all(data).first { it.category == size && it.faction == "New Antioch" }.roster().copy(name = "Mine $size")

    /** BUILDER-34: a Builder warband of 700 is brought over and starts a campaign; one of 800 and an illegal one cannot come. */
    @Test @Config(qualifiers = "w360dp-h800dp-port") fun aBuilderWarbandIsBroughtAndStartsACampaign() = Tr.with(Lang.EN) {
        val good = warband(700)
        val over = good.copy(name = "Too many", models = good.models.mapValues { it.value * 3 })
        for (r in listOf(good, warband(800), over)) RosterStore.save(device, r)
        rule.setContent { TcTheme { CampaignScreen({}, {}) } }
        rule.waitForIdle(); tap("campaign.new")
        assertFalse(there("campaign.warband"))
        tap("campaign.build"); rule.onNodeWithText(Tr.t("ui.campaign.bring")).performClick(); settle()
        rule.onAllNodesWithTag("campaign.warband").assertCountEquals(3)
        for (i in 1..2) { rule.onAllNodesWithTag("campaign.warband")[i].performClick(); settle() }
        assertEquals(emptyList<Any>(), CampaignRosters.all(device))
        tap("campaign.warband"); tap("campaign.warband")   // once here, a second tap brings nothing
        assertEquals(listOf(good), CampaignRosters.all(device))
        rule.onNodeWithText("←").performClick(); settle(); rule.onNodeWithText("←").performClick(); settle()
        tap("campaign.patron"); tap("campaign.begin")
        val started = CampaignStore.all(device).single().mine
        assertEquals(good.name, started.name)
        RosterStore.delete(device, good.name)
        assertEquals(listOf(good), CampaignRosters.all(device))
        CampaignRosters.save(device, good.copy(models = good.models.entries.drop(1).associate { it.toPair() }))
        assertEquals(started, CampaignStore.all(device).single().mine)
    }

    /** To the table, given up, back in the camp, and through every step after the battle to the next game. */
    private fun aWholeRound() = Tr.with(Lang.EN) {
        CampaignStore.save(device, campaign()); Holder.campaign = "c1"
        rule.mainClock.autoAdvance = false
        rule.setContent { TcTheme { AppRoot(start = { m, begin -> begin(m.session(data).also { it.pace = 0.0; it.endPauseMs = 0 }) }) { _, _ -> } } }
        settle()
        tap("camp.force"); tap("force.play")
        wait("the match opens") { Holder.session?.prompt.let { it != null && it !is Prompt.Starting } }
        val s = Holder.session as InteractiveSession; val tag = Holder.campaignGame!!
        assertTrue(LiveGames.isLive(mine(), tag)); assertEquals(tag, Holder.title!!.campaign)
        s.concede()
        wait("the result is kept at once") { mine().live?.reports != null }
        repeat(10) { settle() }   // the end comes in
        val back = rule.onNodeWithText(Tr.t("ui.campaign.back").uppercase())
        back.performClick(); settle()
        assertNull(Holder.session); assertNull(Holder.campaignGame)
        wait("the steps after the battle") { mine().phase != null && (there("phase.option") || there("phase.end") || there("desk.done")) }
        val end = System.currentTimeMillis() + 90_000
        while (mine().phase != null && System.currentTimeMillis() < end) {
            when { there("phase.end") -> tap("phase.end"); there("desk.done") -> tap("desk.done"); there("phase.option") -> tap("phase.option") }
            rule.mainClock.advanceTimeBy(100); rule.waitForIdle(); Thread.sleep(10)
        }
        assertNull(mine().phase); assertEquals(1, mine().players[0].played); assertEquals(Outcome.LOSS.cvp, mine().players[0].cvp)
        assertEquals(Stage.RIVALS, Rounds.stage(mine()).first)
    }
    @Test fun aRoundInLandscape() = aWholeRound()
    @Test @Config(qualifiers = "w360dp-h800dp-port") fun aRoundInPortrait() = aWholeRound()

    /** APP-249: left without saving, it is an autosave, and still the campaign's game when it is loaded. */
    @Test fun aGameLeftGoesOnFromItsAutosave() = Tr.with(Lang.EN) {
        CampaignStore.save(device, campaign()); Holder.campaign = "c1"
        rule.mainClock.autoAdvance = false
        rule.setContent { TcTheme { AppRoot(start = { m, begin -> begin(m.session(data).also { it.pace = 0.0; it.endPauseMs = 0 }) }) { _, _ -> } } }
        settle()
        tap("camp.force"); tap("force.play")
        wait("the match saves itself") { MatchStore.all(device, SaveSet.AUTO).size == 1 }
        val tag = Holder.campaignGame!!
        assertEquals(tag, MatchStore.all(device, SaveSet.AUTO).single().title.campaign)
        rule.onNodeWithText("☰").performClick(); settle()
        rule.onNodeWithText(Tr.t("ui.hud.pause.end").uppercase()).performClick(); settle()
        tap("pause.confirm")
        assertNull(Holder.session); assertNull(Holder.campaignGame)
        for (i in 1..4) if (!there("menu.saves")) { rule.onNodeWithText("←").performClick(); repeat(3) { settle() } }
        tap("menu.saves"); repeat(3) { settle() }; tap("saves.card")
        wait("the game is back") { Holder.session != null && !there("saves.loading") }
        assertEquals(tag, Holder.campaignGame); assertTrue(LiveGames.isLive(mine(), tag))
        Holder.session!!.concede()
        wait("its result is the campaign's, and the autosave is gone") { mine().live?.reports != null && MatchStore.listed(device).isEmpty() }
    }

    @Test fun theQuartermasterTradesAndSays() = Tr.with(Lang.EN) {
        val c0 = campaign().let { c -> c.copy(players = c.players.map { p -> if (p.human) p.copy(warband = p.warband.copy(strongbox = 300)) else p }) }
        val game = Rounds.stage(c0).second; val pair = c0.fixtures[game].pair
        val phase = LiveGames.miss(data, c0, game, 0).let { c -> c.copy(phase = c.phase!!.let { p -> p.copy(at = tc.engine.campaign.CampaignPhase.steps(p).indexOf(tc.engine.campaign.Step.QUARTERMASTER to 0)) }) }
        assertEquals(2, pair.size)
        CampaignStore.save(device, phase); Holder.campaign = "c1"
        rule.setContent { TcTheme { CampaignScreen({}, {}) } }
        wait("the desk") { there("desk.done") }
        rule.assertNoScrollExcept("desk.list", "desk.warband")
        val before = mine().players[0].warband
        tap("desk.tab.buy"); tap("desk.buy")
        val bought = mine().players[0].warband; assertEquals(before.arsenal.size + 1, bought.arsenal.size); assertTrue(bought.strongbox < before.strongbox)
        tap("desk.tab.arsenal"); tap("desk.sell"); assertEquals(before.arsenal.size, mine().players[0].warband.arsenal.size)
        tap("desk.tab.hire"); wait("somebody to recruit") { there("desk.hire") }
        tap("camp.model"); wait("what the model may buy") { there("desk.buy") || there("desk.piece") }
        tap("desk.back"); assertTrue(there("desk.tab.hire"))
    }

    /** BUILDER-34: on a narrow screen the warband has its tab, and the Buy tab lists the stock under the Builder's headings. */
    @Test @Config(qualifiers = "w360dp-h800dp-port") fun theBuyTabShowsTheHeadings() = Tr.with(Lang.EN) {
        val c0 = campaign()
        val game = Rounds.stage(c0).second
        val phase = LiveGames.miss(data, c0, game, 0).let { c -> c.copy(phase = c.phase!!.let { p -> p.copy(at = tc.engine.campaign.CampaignPhase.steps(p).indexOf(tc.engine.campaign.Step.QUARTERMASTER to 0)) }) }
        CampaignStore.save(device, phase); Holder.campaign = "c1"
        rule.setContent { TcTheme { CampaignScreen({}, {}) } }
        wait("the desk") { there("desk.done") }
        assertTrue(there("desk.tab.people") && there("camp.model"))
        tap("desk.tab.buy")
        rule.onNodeWithText(Tr.t("ui.builder.kit.ranged").uppercase()).assertExists()
        rule.assertNoScrollExcept("desk.list"); rule.assertAllInside()
    }

    @Test fun aModelIsNamed() = Tr.with(Lang.EN) {
        CampaignStore.save(device, campaign()); Holder.campaign = "c1"
        rule.setContent { TcTheme { CampaignScreen({}, {}) } }
        rule.waitForIdle(); tap("camp.model")
        rule.assertNoScrollExcept("camp.sheet")
        rule.onNodeWithTag("camp.name").performTextReplacement("Brother Anselm"); settle(); tap("camp.sheet.ok"); assertTrue(there("camp.next"))
        assertEquals("Brother Anselm", mine().players[0].warband.models[0].name)
    }

    @Test fun anOldMatchChangesNothing() {
        val c = campaign(); val live = LiveGames.start(data, c, Rounds.stage(c).second, 0, listOf(c.players[0].warband.models[0].id)); CampaignStore.save(device, live)
        val s = InteractiveSession(data, LiveGames.bands(data, live)[0], LiveGames.bands(data, live)[1], tc.engine.sim.Scenario.I, 1L, 0)
        CampaignStore.match(device, s, "c1/999", over = true); rule.waitForIdle(); assertEquals(live, mine())
        val noted = LiveGames.ended(live, List(2) { MatchReport(Outcome.DRAW, "x", emptyList()) }); CampaignStore.save(device, noted); assertNotNull(mine().live!!.reports)
        CampaignStore.match(device, s, LiveGames.tag(live), over = false); assertNull(mine().live!!.reports)
    }

    /** Hidden until the scenarios of the first games and the last one are all in the app. */
    @Test fun theMenuShowsItWhenItsScenariosAreThere() = Tr.with(Lang.ES) {
        assertFalse(MenuModel.of(0, null).main.any { it.screen == "campaign" })
        val t = MenuModel.of(0, null, campaign = true).tile("campaign"); assertTrue(t.title.length <= 22 && t.note.length <= 44)
        assertEquals(Rounds.available(1, 12).size == 5, Rounds.ready)
    }
}
