package tc.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import tc.engine.play.CameraFocus
import tc.engine.play.CoverMark
import tc.engine.play.InteractiveSession
import tc.engine.play.Prompt
import tc.engine.sim.Board
import tc.engine.sim.Pos
import tc.engine.sim.Scenario
import tc.engine.sim.Terrain
import tc.engine.sim.Warband

/**
 * APP-186, APP-187, APP-188 (docs/plans/2026-12-22-app-186-188-selection-and-deployment.md): the stat panel of the selected model, your turn starting
 * with the nearest model selected, and placements that wait for ✔. On the 2D map, where a tap's cell needs no 3D picture.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-port")
class SelectionTest {
    @get:Rule val rule = createComposeRule()
    private var session: InteractiveSession? = null

    @Before fun settings() { Settings.load(ApplicationProvider.getApplicationContext()); Settings.setHudLayout(true) }
    @After fun stop() { session?.stop() }

    private fun until(what: String, ok: () -> Boolean) {
        val end = System.currentTimeMillis() + 20_000
        while (!ok() && System.currentTimeMillis() < end) Thread.sleep(20)
        assertTrue("$what: ${session?.prompt?.javaClass?.simpleName}", ok())
    }

    private fun start(deploying: Boolean, mine: Warband = Warband("You", listOf("lieutenant", "yeoman", "yeoman", "yeoman")), before: (InteractiveSession) -> Unit = {}): InteractiveSession {
        val s = InteractiveSession(Holder.data, mine, Warband("AI", listOf("yuzbasi", "janissary")), Scenario.I, 18L, 0, manualDeploy = deploying)
        s.pace = 0.0; s.endPauseMs = 0
        session = s
        s.start()
        // an Altar's carrier is asked about the Pain Engine before anything is placed
        until("a first question") { s.prompt is Prompt.PainEngine || s.prompt is Prompt.Deploy || s.prompt is Prompt.PickModel }
        if (s.prompt is Prompt.PainEngine) s.painEngine(false)
        until("the first choice") { if (deploying) s.prompt is Prompt.Deploy else s.prompt is Prompt.PickModel }
        before(s)
        rule.setContent { TcTheme { GameScreen(s, onExit = {}, keep = ScreenKeep().apply { hd = false }) } }
        rule.waitForIdle()
        return s
    }

    private fun box(tag: String): Rect? = rule.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()?.boundsInRoot?.takeIf { it.width > 0f && it.height > 0f }
    private fun shown(tag: String) = box(tag) != null
    private fun press(tag: String) { rule.onNodeWithTag(tag, useUnmergedTree = true).performClick(); rule.waitForIdle() }
    private fun settle() { rule.mainClock.advanceTimeBy(600); rule.waitForIdle() }

    private fun checkSelection() {
        val s = start(false)
        rule.waitUntil(30_000) { shown("hud-stats") }
        settle()
        val p = s.prompt as Prompt.PickModel
        val near = CameraFocus.focusOf(p, s.view, s.state.board.width / 2.0, s.state.board.height / 2.0)!!
        val name = s.view.model(near)!!.name
        assertTrue("the nearest one's stats: $name", rule.onAllNodesWithText(name, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
        assertTrue("▶ is offered, and nothing is activated", shown("hud-actionbar") && s.prompt === p)
        val panel = box("hud-stats")!!
        for (t in listOf("hud-top", "hud-camera", "hud-score", "hud-turn", "hud-actionbar", "hud-note")) box(t)?.let { assertFalse("the panel $panel meets $t $it", panel.overlaps(it)) }
        // ⓘ opens the full sheet in its place; closing that brings the panel back
        press("stats.info"); settle()
        assertTrue("the sheet instead of the panel", shown("hud-sheet") && !shown("hud-stats"))
        press("sheet.close"); settle()
        assertTrue("the panel and the bar are back", shown("hud-stats") && shown("hud-actionbar") && !shown("hud-sheet"))
        // in portrait the sheet covers the bar, and a tap on the table only closes it (APP-191)
        val root = box("game.root")!!
        if (root.height > root.width) {
            press("stats.info"); settle()
            val sheet = box("hud-sheet")!!
            assertFalse("the sheet stands in the bar's place", shown("hud-actionbar"))
            rule.onNodeWithTag("game.root").performTouchInput { click(Offset(root.width / 4, sheet.top - 20 * rule.density.density)) }
            settle()
            assertTrue("the tap only closed the sheet", shown("hud-stats") && shown("hud-actionbar") && !shown("hud-sheet") && s.prompt === p)
        }
        // ✕ closes it, the model stays selected
        press("stats.close"); settle()
        assertTrue("closed, still selected", !shown("hud-stats") && shown("hud-actionbar"))
        // your next turn starts on a model again; the 2D map's ring round the active model pulses without end, so the clock is moved by hand
        rule.mainClock.autoAdvance = false
        // ▶ Activate; while dice of the opponent's turn still roll a press only lands them
        until("activated") { if (s.prompt === p) rule.onAllNodesWithTag("hud-barbtn", useUnmergedTree = true)[1].performClick(); settle(); s.prompt is Prompt.PickAction }
        assertEquals("the selected model", near, (s.prompt as Prompt.PickAction).active.id)
        settle()
        assertFalse("no panel once activated", shown("hud-stats"))
        s.endActivation()
        until("the next model") { s.prompt is Prompt.PickModel && s.prompt !== p }
        until("the panel of the next model") { settle(); shown("hud-stats") }
        assertTrue("selected, not activated", s.prompt is Prompt.PickModel && shown("hud-actionbar"))
    }

    @Test fun yourTurnStartsOnTheNearestModelInPortrait() = checkSelection()
    @Test @Config(qualifiers = "w360dp-h640dp-port") fun yourTurnStartsOnTheNearestModelOnASmallPhone() = checkSelection()
    @Test @Config(qualifiers = "w640dp-h360dp-land") fun yourTurnStartsOnTheNearestModelInLandscape() = checkSelection()

    /** APP-187: the note of the opponent's last Activation keeps the bar's place for a moment when your turn starts, or until a tap, which only ends it. */
    @Test fun theNoteOfTheLastActivationComesBeforeTheBar() {
        val s = start(false)
        rule.waitUntil(30_000) { shown("hud-stats") }
        val p = s.prompt as Prompt.PickModel
        rule.mainClock.autoAdvance = false
        val foe = s.view.models.first { !it.mine }.id
        val end = tc.engine.sim.ActivationEnd(foe, 1, 1, tc.engine.sim.EndReason.NO_ACTIONS_LEFT)
        val note = tc.engine.play.EndNote(1, end, "Yuzbasi", false, end.message("Yuzbasi", false), 0)
        /** The opponent's Activation ends, then the choice is yours. */
        fun yourTurn(n: Int) {
            s.endListener!!.invoke(note, Prompt.Watching, s.view)
            until("the note") { settle(); shown("hud-note") && !shown("hud-actionbar") }
            s.endListener!!.invoke(note, p, s.view.copy(activationNo = s.view.activationNo + n))
            repeat(3) { rule.mainClock.advanceTimeBy(100); rule.waitForIdle() }   // well inside the note's time
            assertTrue("the note first, with no bar", shown("hud-note") && !shown("hud-actionbar") && !shown("hud-stats"))
        }
        yourTurn(1)
        rule.mainClock.advanceTimeBy(NOTE_HOLD_MS)
        until("then the bar, with no note") { settle(); shown("hud-actionbar") && shown("hud-stats") && !shown("hud-note") }
        yourTurn(2)
        val root = box("game.root")!!
        rule.onNodeWithTag("game.root").performTouchInput { click(Offset(root.width / 4, root.height / 2)) }
        // the map waits for a second tap first (300 ms), then the note slides out
        rule.mainClock.advanceTimeBy(900); rule.waitForIdle()
        assertFalse("a tap ends the note at once", shown("hud-note"))
        until("and the bar comes in, the model still selected") { settle(); shown("hud-actionbar") && shown("hud-stats") }
        assertSame("nothing else", p, s.prompt)
    }

    /** Taps along the zones at both edges of the map until a placement waits; the row and the bar at the bottom are left alone. */
    private fun tapAPlace(skip: Rect? = null) {
        val root = box("game.root")!!; val dp = rule.density.density
        for (y in 300..600 step 14) for (x in (5..60 step 9) + (351..406 step 9)) {
            val o = Offset(x * dp, y * dp)
            if (o.y > root.bottom || skip?.contains(o) == true) continue
            rule.onNodeWithTag("game.root").performTouchInput { click(o) }
            settle()
            if (shown("hud-place")) return
        }
        throw AssertionError("no spot found; now ${session!!.prompt.javaClass.simpleName}")
    }

    @Test fun aModelIsPlacedOnlyWithTheTick() {
        val s = start(true)
        val p = s.prompt as Prompt.Deploy
        tapAPlace()
        assertSame("the game has heard nothing", p, s.prompt)
        assertFalse("the bar takes the row's place, with nothing to deploy the rest", shown("hud-deploy") || shown("hud-deploy-rest"))
        press("place.info"); settle()
        assertTrue("ⓘ opens the model's panel", shown("hud-sheet"))
        press("sheet.close"); settle()
        press("place.cancel"); settle()
        assertTrue("✕ returns the token to the row", shown("hud-deploy") && !shown("hud-place"))
        assertSame("still nothing", p, s.prompt)
        assertEquals(p.remaining.size, rule.onAllNodesWithTag("hud-deploy-token", useUnmergedTree = true).fetchSemanticsNodes().size)
        tapAPlace()
        press("place.ok")
        until("✔ places it") { (s.prompt as? Prompt.Deploy)?.remaining?.size == p.remaining.size - 1 || s.prompt !is Prompt.Deploy }
        rule.waitForIdle(); settle()
        assertFalse("nothing waits any more", shown("hud-place"))
    }

    @Test fun aGunBatteryIsPlacedOnlyWithTheTick() {
        val s = start(true, Warband("You", listOf("silahdar"), batteries = 1))
        val p = s.prompt as Prompt.Deploy
        assertEquals("a battery to place", 1, p.batteries)
        press("hud-deploy-gun")
        tapAPlace()
        assertSame("the game has heard nothing", p, s.prompt)
        press("place.ok")
        until("✔ places it") { (s.prompt as? Prompt.Deploy)?.batteries != 1 }
    }

    @Test fun theAltarIsPlacedOnlyWithTheTick() {
        val s = start(true, Warband("You", listOf("yoke-fiend+altar-of-torment", "wretched", "wretched"))) { s ->
            // asked right after its carrier is placed by hand
            val d = s.prompt as Prompt.Deploy
            val carrier = d.remaining.first { it.def.key.startsWith("yoke-fiend") }
            s.deploy(carrier, d.zones.getValue(carrier.id).first())
            until("the Altar's place") { s.prompt is Prompt.DeployAltar }
        }
        val p = s.prompt
        tapAPlace(box("hud-prompt"))
        assertSame("the game has heard nothing", p, s.prompt)
        assertFalse("the bar takes the sheet's place", shown("hud-prompt"))
        press("place.cancel"); settle()
        assertTrue("✕ goes back to the choice", shown("hud-prompt") && s.prompt === p)
        tapAPlace(box("hud-prompt"))
        press("place.ok")
        until("✔ places it") { s.prompt !is Prompt.DeployAltar }
    }

    @Test fun theBarSaysWhatTheSpotIs() = tc.engine.i18n.Tr.with(tc.engine.i18n.Lang.EN) {
        val b = Board(48, 8, List(48 * 8) { if (it % 48 == 2) Terrain.TRENCH else Terrain.OPEN }, List(48 * 8) { if (it % 48 == 2) -3 else 0 }, zoneDepth = 6)
        fun snap(x: Int) = tc.engine.play.DragSnap(Pos(x, 3), x + 0.5f, 3.5f, 0f, 0f, 0.5f)
        assertEquals("Trench floor · height -3\" · 3.0\" to the zone's front", placeText(b, true, snap(2), emptyList()))
        assertTrue("on the table", placeText(b, true, snap(3), emptyList()).startsWith("height 0\" · "))
        assertEquals("the base touches the front", 0.0, zoneFront(b, true, snap(5))!!, 1e-6)
        assertNull("past the front", zoneFront(b, true, snap(9)))
        assertEquals("the right edge's zone", 1.0, zoneFront(b, false, snap(43))!!, 1e-6)
        val marks = listOf(CoverMark(1, true, true, false), CoverMark(2, true, false, false), CoverMark(3, false, false, false))
        assertTrue(placeText(b, true, snap(3), marks).endsWith("In cover from 1 of 2 enemies that see it"))
        assertEquals("the Altar goes to the nearest place it may take", Pos(4, 2), altarSnap(setOf(Pos(1, 1), Pos(4, 2)), 4.6f, 3.2f)!!.to)
        assertNull(altarSnap(emptySet(), 1f, 1f))
    }
}
