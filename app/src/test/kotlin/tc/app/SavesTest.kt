package tc.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import tc.engine.i18n.Lang
import tc.engine.i18n.Tr
import tc.engine.play.InteractiveSession
import tc.engine.play.Prompt
import tc.engine.play.net.MatchTitle
import tc.engine.play.net.SavedMatch
import tc.engine.sim.Scenario
import tc.engine.sim.Warband

/** APP-211: matches are kept in the device's saved values, listed newest first, and go on from the list where they were. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w800dp-h360dp-land")
class SavesTest {
    @get:Rule val rule = createComposeRule()
    private val device = AndroidDevice(ApplicationProvider.getApplicationContext())
    private val title = MatchTitle("700", "Scenario I", "The Pilgrims of Antioch", "Iron Wall")
    private fun entry(id: String, at: Long) = SavedMatch(id, "1", at, title, 3, 5, listOf(4, 2))

    @Before fun settings() { Settings.load(ApplicationProvider.getApplicationContext()); Settings.setHudLayout(true) }
    @After fun clean() { Holder.session?.stop(); Holder.session = null; device.prefs("matches").clear() }

    @Test fun theListIsNewestFirstAndHoldsTen() {
        for (i in 1..10) assertEquals(SaveResult.SAVED, MatchStore.save(device, entry("m$i", i.toLong()), "r$i"))
        assertEquals((10 downTo 1).map { "m$it" }, MatchStore.all(device).map { it.id })
        assertEquals(SaveResult.LIST_FULL, MatchStore.save(device, entry("m11", 11), "r")); assertNull(MatchStore.record(device, "m11"))
        assertEquals("the same match again", SaveResult.SAVED, MatchStore.save(device, entry("m1", 20), "new"))
        assertEquals("m1", MatchStore.all(device).first().id); assertEquals("new", MatchStore.record(device, "m1")); assertEquals(10, MatchStore.all(device).size)
        MatchStore.refuse(device, entry("m2", 2)); assertTrue(MatchStore.all(device).single { it.id == "m2" }.refused)
        MatchStore.delete(device, "m1"); assertNull(MatchStore.record(device, "m1")); assertEquals(9, MatchStore.all(device).size)
        MatchStore.play(device, title); assertEquals(title, MatchStore.playing(device)); assertEquals("the title is no match", 9, MatchStore.all(device).size)
    }

    @Test fun aDeviceWithNoRoomKeepsWhatItHad() {
        val full = object : Device by device {
            override fun prefs(name: String): Prefs = device.prefs(name).let { p -> object : Prefs by p {
                override fun put(values: Map<String, Any?>) { for ((k, v) in values) { if ((v as? String).orEmpty().length > 5000) error("full"); p.put(mapOf(k to v)) } }
                override fun put(key: String, value: Any?) = put(mapOf(key to value))
            } }
        }
        assertEquals(SaveResult.SAVED, MatchStore.save(full, entry("a", 1), "small"))
        assertEquals(SaveResult.NO_ROOM, MatchStore.save(full, entry("a", 2), "x".repeat(6000)))
        assertEquals("small", MatchStore.record(full, "a")); assertEquals(1L, MatchStore.all(full).single().at)
        assertEquals(SaveResult.NO_ROOM, MatchStore.save(full, entry("b", 3), "x".repeat(6000)))
        assertEquals(listOf("a"), MatchStore.all(full).map { it.id })
    }

    private fun checkList(lang: Lang) = Tr.with(lang) {
        for (i in 1..10) MatchStore.save(device, entry("m$i", i.toLong()), "r")
        MatchStore.refuse(device, entry("m10", 10))
        var asked: SavedMatch? = null
        rule.setContent { TcTheme { SavesScreen(0, {}) { asked = it } } }
        rule.waitForIdle()
        rule.assertNoScrollExcept("saves.list"); rule.assertAllInside()
        rule.onNodeWithText(Tr.t("ui.saves.refused")).assertIsDisplayed()
        rule.onAllNodesWithTag("saves.card")[1].performClick()
        assertEquals("m9", asked!!.id)
        rule.onAllNodesWithTag("saves.delete", useUnmergedTree = true)[1].performClick(); rule.waitForIdle()
        assertEquals("asks first", 10, MatchStore.all(device).size)
        rule.onNodeWithTag("saves.confirm").performClick(); rule.waitForIdle()
        assertTrue(MatchStore.all(device).none { it.id == "m9" })
    }
    @Test fun theListFitsLandscape() = checkList(Lang.EN)
    @Test @Config(qualifiers = "w360dp-h800dp-port") fun theListFitsPortrait() = checkList(Lang.ES)

    private fun wait(what: String, ok: () -> Boolean) {
        val end = System.currentTimeMillis() + 60_000
        while (!ok() && System.currentTimeMillis() < end) { rule.mainClock.advanceTimeBy(100); rule.waitForIdle(); Thread.sleep(10) }
        assertTrue(what, ok())
    }
    private fun there(tag: String) = rule.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty()
    private fun tap(tag: String) { rule.onNodeWithTag(tag).performClick(); rule.waitForIdle() }

    /** Saved in the middle of an Activation, left, and loaded from the menu: the same table, the same choice. */
    private fun saveLeaveAndLoad(seats: Set<Int>) = Tr.with(Lang.EN) {
        val s = InteractiveSession(Holder.data, Warband("You", listOf("lieutenant", "yeoman", "yeoman", "yeoman")), Warband("AI", listOf("yuzbasi", "janissary")), Scenario.I, 18L, 0, manualDeploy = false, seats = seats)
        s.pace = 0.0; s.endPauseMs = 0; s.start()
        wait("the first pick") { s.prompt is Prompt.PickModel }
        Holder.session = s; MatchStore.play(device, title.copy(two = seats.size > 1))
        rule.setContent { TcTheme { AppRoot(start = { _, _ -> }) { _, _ -> } } }
        rule.waitForIdle()
        if (there("curtain.ready")) tap("curtain.ready")
        val seat = s.promptSeat!!
        s.answer((s.prompt as Prompt.PickModel).candidates.first(), seat)
        wait("the Activation") { s.prompt is Prompt.PickAction }
        if (there("curtain.ready")) tap("curtain.ready")
        val table = s.view.copy(rollsSettled = 0)
        rule.onNodeWithText("☰").performClick(); rule.waitForIdle()
        tap("pause.save")
        assertEquals(1, MatchStore.all(device).size)
        rule.onNodeWithText(Tr.t("ui.hud.pause.end").uppercase()).performClick(); rule.waitForIdle()
        tap("pause.confirm")
        assertNull(Holder.session)
        tap("menu.saves"); tap("saves.card")
        wait("the match is loaded") { Holder.session != null && !there("saves.loading") }
        val again = Holder.session as InteractiveSession
        assertNotSame(s, again); assertEquals(table, again.view.copy(rollsSettled = 0)); assertTrue(again.prompt is Prompt.PickAction); assertEquals(seat, again.promptSeat); assertEquals(seats, again.seats)
        assertEquals("loading keeps the entry", 1, MatchStore.all(device).size)
        // the end of the match takes its save away
        again.concede(seat)
        wait("its save is gone at Game Over") { again.prompt is Prompt.GameOver && MatchStore.all(device).isEmpty() }
    }
    @Test fun aMatchAgainstTheAiGoesOnFromTheMenu() = saveLeaveAndLoad(setOf(0))
    @Test fun aMatchOfTwoPeopleGoesOnFromTheMenu() = saveLeaveAndLoad(setOf(0, 1))

    @Test fun aMatchOfAnotherVersionStaysInTheListMarked() = Tr.with(Lang.EN) {
        MatchStore.save(device, entry("a", 1), "{}")
        rule.setContent { TcTheme { AppRoot(start = { _, _ -> }) { _, _ -> } } }
        rule.waitForIdle(); tap("menu.saves"); tap("saves.card")
        wait("it is marked") { MatchStore.all(device).single().refused && !there("saves.loading") }
        rule.waitForIdle()
        rule.onNodeWithText(Tr.t("ui.saves.refused")).assertIsDisplayed(); assertNull(Holder.session)
    }
}
