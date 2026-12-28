package tc.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
import tc.engine.play.net.MatchRecord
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
    @After fun clean() { Holder.session?.stop(); Holder.session = null; Holder.title = null; Holder.saver = null; device.prefs("matches").clear(); device.prefs("autosaves").clear() }

    @Test fun theListIsNewestFirstAndHoldsTen() {
        for (i in 1..10) assertEquals(SaveResult.SAVED, MatchStore.save(device, entry("m$i", i.toLong()), "r$i"))
        assertEquals((10 downTo 1).map { "m$it" }, MatchStore.all(device).map { it.id })
        assertEquals(SaveResult.LIST_FULL, MatchStore.save(device, entry("m11", 11), "r")); assertNull(MatchStore.record(device, "m11"))
        assertEquals("the same match again", SaveResult.SAVED, MatchStore.save(device, entry("m1", 20), "new"))
        assertEquals("m1", MatchStore.all(device).first().id); assertEquals("new", MatchStore.record(device, "m1")); assertEquals(10, MatchStore.all(device).size)
        MatchStore.refuse(device, entry("m2", 2)); assertTrue(MatchStore.all(device).single { it.id == "m2" }.refused)
        MatchStore.delete(device, "m1"); assertNull(MatchStore.record(device, "m1")); assertEquals(9, MatchStore.all(device).size)
        // the title an app before APP-249 kept there
        device.prefs("matches").put("now.title", title.encode()); assertEquals("the title is no match", 9, MatchStore.all(device).size)
        assertEquals(title, MatchStore.oldTitle(device)); assertNull(MatchStore.oldTitle(device))
    }

    private fun autos() = MatchStore.all(device, SaveSet.AUTO)
    private fun auto(id: String, at: Long, replaces: String? = null, campaign: String? = null) =
        assertTrue(MatchStore.autosave(device, entry(id, at).copy(title = title.copy(campaign = campaign)), "r$at", replaces))

    /** APP-249 */
    @Test fun threeAutosavesAreKeptApartFromTheSaves() {
        for (i in 1..10) MatchStore.save(device, entry("m$i", i.toLong()), "saved")
        for (i in 1..3) auto("m$i", 10L + i)
        assertEquals(13, MatchStore.listed(device).size); assertEquals(SaveSet.AUTO, MatchStore.listed(device).first().set)
        assertEquals("the save of the same match stays as it was", "saved", MatchStore.record(device, "m3")); assertEquals("r13", MatchStore.record(device, "m3", SaveSet.AUTO))
        auto("m1", 20); assertEquals("the same match again", listOf("m1", "m3", "m2"), autos().map { it.id })
        auto("m4", 21); assertEquals("the one played longest ago goes", listOf("m4", "m1", "m3"), autos().map { it.id }); assertNull(MatchStore.record(device, "m2", SaveSet.AUTO))
        MatchStore.refuse(device, autos().first { it.id == "m1" }, SaveSet.AUTO)
        auto("m5", 22); assertEquals("a refused one goes first", listOf("m5", "m4", "m3"), autos().map { it.id })
        auto("m6", 23, replaces = "m5"); assertEquals("started again", listOf("m6", "m4", "m3"), autos().map { it.id })
        MatchStore.delete(device, "m4", SaveSet.AUTO); assertEquals(listOf("m6", "m3"), autos().map { it.id })
        assertEquals("no save went", (10 downTo 1).map { "m$it" }, MatchStore.all(device).map { it.id })
    }
    @Test fun aCampaignGameStartedAgainTakesItsAutosavesPlace() {
        auto("a", 1, campaign = "c1/7"); auto("b", 2, campaign = "c1/8"); auto("c", 3, campaign = "c1/7")
        assertEquals(listOf("c", "b"), autos().map { it.id })
    }

    private fun fullDevice(): Device = object : Device by device {
            override fun prefs(name: String): Prefs = device.prefs(name).let { p -> object : Prefs by p {
                override fun put(values: Map<String, Any?>) { for ((k, v) in values) { if ((v as? String).orEmpty().length > 5000) error("full"); p.put(mapOf(k to v)) } }
                override fun put(key: String, value: Any?) = put(mapOf(key to value))
            } }
        }
    @Test fun aDeviceWithNoRoomKeepsWhatItHad() {
        val full = fullDevice()
        assertEquals(SaveResult.SAVED, MatchStore.save(full, entry("a", 1), "small"))
        assertEquals(SaveResult.NO_ROOM, MatchStore.save(full, entry("a", 2), "x".repeat(6000)))
        assertEquals("small", MatchStore.record(full, "a")); assertEquals(1L, MatchStore.all(full).single().at)
        assertEquals(SaveResult.NO_ROOM, MatchStore.save(full, entry("b", 3), "x".repeat(6000)))
        assertEquals(listOf("a"), MatchStore.all(full).map { it.id })
        // APP-249: also the autosave that would have made way
        for (i in 1..3) assertTrue(MatchStore.autosave(full, entry("m$i", i.toLong()), "r$i"))
        assertFalse(MatchStore.autosave(full, entry("m4", 4), "x".repeat(6000))); assertFalse(MatchStore.autosave(full, entry("m3", 5), "x".repeat(6000)))
        assertEquals(listOf(3L, 2L, 1L), MatchStore.all(full, SaveSet.AUTO).map { it.at })
        assertEquals(listOf("r1", "r2", "r3"), (1..3).map { MatchStore.record(full, "m$it", SaveSet.AUTO) }); assertNull(MatchStore.record(full, "m4", SaveSet.AUTO))
    }

    private fun checkList(lang: Lang) = Tr.with(lang) {
        for (i in 1..10) MatchStore.save(device, entry("m$i", i.toLong()), "r")
        MatchStore.refuse(device, entry("m10", 10))
        for (i in 1..3) auto("m$i", -i.toLong())   // the same matches as three of the saves, older
        var asked: Listed? = null
        rule.setContent { TcTheme { SavesScreen(0, {}) { asked = it } } }
        rule.waitForIdle()
        rule.assertNoScrollExcept("saves.list"); rule.assertAllInside()
        rule.onNodeWithText(Tr.t("ui.saves.refused")).assertIsDisplayed()
        rule.onAllNodesWithTag("saves.card")[1].performClick()
        assertEquals("m9", asked!!.m.id)
        rule.onAllNodesWithTag("saves.delete", useUnmergedTree = true)[1].performClick(); rule.waitForIdle()
        assertEquals("asks first", 10, MatchStore.all(device).size)
        rule.onNodeWithTag("saves.confirm").performClick(); rule.waitForIdle()
        assertTrue(MatchStore.all(device).none { it.id == "m9" })
        rule.onNodeWithTag("saves.list").performScrollToIndex(11); rule.waitForIdle()
        rule.onAllNodesWithText(Tr.t("ui.saves.auto"), substring = true).onLast().assertIsDisplayed()
        rule.onAllNodesWithTag("saves.card").onLast().performClick(); assertEquals("m3 AUTO", "${asked!!.m.id} ${asked!!.set}")
    }
    @Test fun theListFitsLandscape() = checkList(Lang.EN)
    @Test @Config(qualifiers = "w360dp-h800dp-port") fun theListFitsPortrait() = checkList(Lang.ES)

    private fun wait(what: String, ok: () -> Boolean) = rule.until(what, ok = ok)
    /** TEST-25: with a match shown the clock is moved by hand: the ring round the active model pulses without end when it runs by itself. */
    private fun settle() { rule.waitForIdle(); if (!rule.mainClock.autoAdvance) rule.mainClock.advanceTimeBy(600); rule.waitForIdle() }
    private fun there(tag: String) = rule.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty()
    private fun tap(tag: String) { if (!rule.mainClock.autoAdvance) wait(tag) { there(tag) }; rule.onAllNodesWithTag(tag).onFirst().performClick(); settle() }

    /** A match in the middle of its first Activation, on the screen. */
    private fun play(seats: Set<Int>): InteractiveSession {
        val s = InteractiveSession(Holder.data, Warband("You", listOf("lieutenant", "yeoman", "yeoman", "yeoman")), Warband("AI", listOf("yuzbasi", "janissary")), Scenario.I, 18L, 0, manualDeploy = false, seats = seats)
        s.pace = 0.0; s.endPauseMs = 0; s.start()
        wait("the first pick") { s.prompt is Prompt.PickModel }
        Holder.session = s; Holder.title = title.copy(two = seats.size > 1)
        rule.mainClock.autoAdvance = false
        rule.setContent { TcTheme { AppRoot(start = { _, _ -> }) { _, _ -> } } }
        settle()
        if (there("curtain.ready")) tap("curtain.ready")
        val seat = s.promptSeat!!
        s.answer((s.prompt as Prompt.PickModel).candidates.first(), seat)
        wait("the Activation") { s.prompt is Prompt.PickAction }
        if (there("curtain.ready")) tap("curtain.ready")
        return s
    }
    private fun press(text: String) { wait(text) { rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }; rule.onNodeWithText(text).performClick(); settle() }
    private fun pause(button: String) { press("☰"); press(Tr.t(button).uppercase()) }

    /** Left in the middle of an Activation, after [save] or, APP-249, without, and loaded from the menu: the same table, the same choice. */
    private fun leaveAndLoad(seats: Set<Int>, save: Boolean) = Tr.with(Lang.EN) {
        val s = play(seats); val seat = s.promptSeat!!
        val table = s.view.copy(rollsSettled = 0)
        press("☰")
        if (save) { tap("pause.save"); assertEquals(1, MatchStore.all(device).size) }
        press(Tr.t("ui.hud.pause.end").uppercase()); tap("pause.confirm")
        assertNull(Holder.session); assertEquals(1, autos().size)
        val kept = if (save) 1 else 0; assertEquals(kept, MatchStore.all(device).size)
        tap("menu.saves"); wait("the saves") { rule.onAllNodesWithTag("saves.card").fetchSemanticsNodes().size == kept + 1 }
        assertEquals("the save is the newer", save, MatchStore.listed(device).first().set == SaveSet.SAVED)
        tap("saves.card")
        wait("the match is loaded") { Holder.session != null && !there("saves.loading") }
        val again = Holder.session as InteractiveSession
        assertNotSame(s, again); assertEquals(table, again.view.copy(rollsSettled = 0)); assertTrue(again.prompt is Prompt.PickAction); assertEquals(seat, again.promptSeat); assertEquals(seats, again.seats)
        assertEquals("loading keeps the entry", kept, MatchStore.all(device).size); assertEquals(1, autos().size)
        // the end of the match takes its save and its autosave away
        again.concede(seat)
        wait("its save is gone at Game Over") { again.prompt is Prompt.GameOver && MatchStore.listed(device).isEmpty() }
        // the app going to the back does not bring it back
        Holder.saver!!.auto(); assertTrue(MatchStore.listed(device).isEmpty())
    }
    @Test fun aMatchAgainstTheAiGoesOnFromTheMenu() = leaveAndLoad(setOf(0), save = true)
    @Test fun aMatchOfTwoPeopleGoesOnFromTheMenu() = leaveAndLoad(setOf(0, 1), save = true)
    @Test fun aMatchNobodySavedGoesOnFromItsAutosave() = leaveAndLoad(setOf(0), save = false)
    @Test fun aMatchOfTwoPeopleNobodySavedGoesOnFromItsAutosave() = leaveAndLoad(setOf(0, 1), save = false)

    /** APP-249: one autosave for a match, whatever is taken back; another start is another match, in its place. */
    @Test fun undoAndRestartLeaveOneAutosave() = Tr.with(Lang.EN) {
        val s = play(setOf(0))
        wait("both choices are saved") { autos().size == 1 && MatchStore.record(device, autos().single().id, SaveSet.AUTO)!!.let { MatchRecord.decode(it, Holder.data)!!.played.steps.size } == 1 }
        val first = autos().single()
        assertEquals(SavedMatch.idOf(s.seed), first.id)
        press("↶")
        wait("the match taken back is saved") { MatchRecord.decode(MatchStore.record(device, first.id, SaveSet.AUTO)!!, Holder.data)!!.played.steps.isEmpty() }
        assertEquals(listOf(first.id), autos().map { it.id })
        pause("ui.hud.pause.restart"); tap("pause.confirm")
        wait("the new match is saved") { autos().none { it.id == first.id } && autos().isNotEmpty() }
        assertEquals(listOf(SavedMatch.idOf((Holder.session as InteractiveSession).seed)), autos().map { it.id })
    }

    @Test fun aMatchOfAnotherVersionStaysInTheListMarked() = Tr.with(Lang.EN) {
        MatchStore.save(device, entry("a", 1), "{}")
        rule.setContent { TcTheme { AppRoot(start = { _, _ -> }) { _, _ -> } } }
        rule.waitForIdle(); tap("menu.saves"); tap("saves.card")
        wait("it is marked") { MatchStore.all(device).single().refused && !there("saves.loading") }
        rule.waitForIdle()
        rule.onNodeWithText(Tr.t("ui.saves.refused")).assertIsDisplayed(); assertNull(Holder.session)
    }
}
