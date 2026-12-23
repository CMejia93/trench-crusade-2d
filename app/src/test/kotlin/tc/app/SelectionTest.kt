package tc.app

import androidx.compose.ui.unit.dp
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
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
import tc.engine.play.GameDriver
import tc.engine.play.InteractiveSession
import tc.engine.play.Prompt
import tc.engine.sim.Action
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
        // "Full status" opens the full sheet in its place; closing that brings the panel back
        press("stats.full")
        until("the sheet instead of the panel") { settle(); shown("hud-sheet") && !shown("hud-stats") }
        press("sheet.close")
        until("the panel and the bar are back") { settle(); shown("hud-stats") && shown("hud-actionbar") && !shown("hud-sheet") }
        // in portrait the sheet covers the bar, and a tap on the table only closes it (APP-191)
        val root = box("game.root")!!
        if (root.height > root.width) {
            press("stats.full")
            until("the sheet") { settle(); shown("hud-sheet") && !shown("hud-stats") }
            val sheet = box("hud-sheet")!!
            assertFalse("the sheet stands in the bar's place", shown("hud-actionbar"))
            rule.onNodeWithTag("game.root").performTouchInput { click(Offset(root.width / 4, sheet.top - 20 * rule.density.density)) }
            settle()
            assertTrue("the tap only closed the sheet", shown("hud-stats") && shown("hud-actionbar") && !shown("hud-sheet") && s.prompt === p)
        }
        // "Close" closes it, the model stays selected
        press("stats.close"); settle()
        assertTrue("closed, still selected", !shown("hud-stats") && shown("hud-actionbar"))
        // your next turn starts on a model again; the 2D map's ring round the active model pulses without end, so the clock is moved by hand
        rule.mainClock.autoAdvance = false
        // ▶ Activate; while dice of the opponent's turn still roll a press only lands them
        until("activated") { settle(); if (s.prompt === p && shown("pick.activate")) rule.onNodeWithTag("pick.activate", useUnmergedTree = true).performClick(); settle(); s.prompt is Prompt.PickAction }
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

    /** APP-214: no orange cells; › goes round every model and back, ‹ undoes it, and ▶ Activate starts the one previewed. */
    private fun checkPickMarks() {
        val s = start(false)
        val p = s.prompt as Prompt.PickModel
        val ids = p.candidates.map { it.id }
        // the model the marks stand round (names can be alike, so by id)
        fun marked() = ids.single { rule.onAllNodesWithTag("pick.unit.$it", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        fun marks() = until("the marks") { settle(); shown("pick.next") && shown("hud-stats") }
        fun step(tag: String): Int { marks(); press(tag); settle(); marks(); return marked() }
        marks()
        assertEquals("the bar has no ▶ while the model shows", 1, rule.onAllNodesWithTag("hud-barbtn", useUnmergedTree = true).fetchSemanticsNodes().size)
        val first = marked()
        val round = ids.indices.map { step("pick.next") }
        assertEquals("every model once", ids.toSet(), round.toSet())
        assertEquals("and back to the first", first, round.last())
        val on = step("pick.next")
        assertEquals("‹ undoes ›", first, step("pick.prev"))
        assertEquals(on, step("pick.next"))
        marks()
        rule.mainClock.autoAdvance = false   // the ring round the active model pulses without end
        // while dice of the opponent's turn still roll a press only lands them
        until("activated") { settle(); if (s.prompt === p && shown("pick.activate")) press("pick.activate"); s.prompt is Prompt.PickAction }
        assertEquals("the one previewed", on, (s.prompt as Prompt.PickAction).active.id)
        assertFalse("no marks once activated", shown("pick.activate"))
    }
    @Test fun theArrowsChooseTheUnitInPortrait() = checkPickMarks()
    @Test @Config(qualifiers = "w800dp-h360dp-land") fun theArrowsChooseTheUnitInLandscape() = checkPickMarks()

    /** APP-214: the marks over a table whose projection is faked (the 3D table has no picture here); off the screen there are none. */
    @Test fun theMarksFollowTheProjectionOfTheTable() {
        var at by androidx.compose.runtime.mutableStateOf(200f to 300f)
        val focus = FocusCtl().apply { project = { _ -> val d = rule.density.density; listOf(at.first * d to at.second * d, at.first * d to (at.second - 30f) * d) } }
        var off = false; val steps = ArrayList<Int>(); var activated = 0
        rule.setContent { TcTheme {
            PickMarks(focus, 1, arrows = true, dragging = false, panels = { _, _ -> emptyList() }, onOff = { off = it }, onStep = { steps += it },
                onActivate = { activated++ }, modifier = androidx.compose.ui.Modifier.size(411.dp, 700.dp))
        } }
        until("the marks") { settle(); shown("pick.activate") }
        val d = rule.density.density
        val prev = box("pick.prev")!!; val next = box("pick.next")!!; val go = box("pick.activate")!!
        assertTrue("at the two sides: $prev $next", prev.right <= 200 * d && next.left >= 200 * d)
        assertTrue("under it: $go", go.top >= 300 * d)
        press("pick.next"); press("pick.prev"); press("pick.activate")
        assertEquals(listOf(1, -1), steps); assertEquals(1, activated)
        rule.runOnIdle { at = 900f to 300f }
        until("off the screen") { settle(); off && !shown("pick.activate") && !shown("pick.next") }
    }

    /** The session with [prompt] in place of its own, keeping what the screen sends instead of playing it. */
    private class Asking(private val s: InteractiveSession, override val prompt: Prompt) : GameDriver by s {
        val sent = java.util.Collections.synchronizedList(ArrayList<Any>())
        override fun answer(a: Any, seat: Int) { sent += a }
        override fun act(a: Action, seat: Int) { sent += a }
        override fun endActivation(seat: Int) { sent += Action.End }
        override fun chooseModel(m: tc.engine.sim.ModelState, seat: Int) { sent += m }
    }

    /** APP-197: the 2D map at the prompt [at] gives, its clock moved by hand (the ring round the active model pulses without end). */
    private fun asking(at: (InteractiveSession) -> Prompt): Pair<Asking, ScreenKeep> {
        val s = InteractiveSession(Holder.data, Warband("You", listOf("lieutenant", "yeoman", "yeoman")), Warband("AI", listOf("yuzbasi", "janissary")), Scenario.I, 18L, 0, manualDeploy = false)
        s.pace = 0.0; s.endPauseMs = 0
        session = s
        s.start()
        until("your choice") { s.prompt is Prompt.PickModel }
        val d = Asking(s, at(s)); val keep = ScreenKeep().apply { hd = false }
        rule.mainClock.autoAdvance = false
        rule.setContent { TcTheme { GameScreen(d, onExit = {}, keep = keep) } }
        until("the map") { settle(); keep.focus?.project != null }
        settle()
        return d to keep
    }

    /**
     * Taps unit [id] where it stands, with the whole field on the screen, until the small panel changes: while dice still roll a tap only lands them,
     * and they run on the real clock.
     */
    private fun ScreenKeep.tap(d: Asking, id: Int) {
        val was = d.panel(); val end = System.currentTimeMillis() + 20_000
        var at = Offset.Zero
        do {
            rule.onAllNodesWithText("⤢", useUnmergedTree = true)[0].performClick(); settle(); settle()
            at = focus!!.project!!(listOf(id)).single().let { (x, y) -> Offset(x, y) }
            rule.onNodeWithTag("game.root").performTouchInput { click(at) }
            settle(); settle()
        } while (d.panel() == was && System.currentTimeMillis() < end)
        assertTrue("a tap at $at of ${box("game.root")} on ${d.view.model(id)?.name} leaves the panel at $was; pausing ${d.pausing}, sent ${d.sent}", d.panel() != was)
    }

    /** The name in the small panel, null when it is closed. */
    private fun Asking.panel(): String? = if (!shown("hud-stats")) null else view.models.map { it.name }.distinct()
        .single { n -> rule.onAllNodes(hasText(n) and hasAnyAncestor(hasTestTag("hud-stats")), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }

    /** The panel is clear of the unit it shows and of every piece of the HUD; both buttons are there. */
    private fun ScreenKeep.clear(id: Int) {
        val panel = box("hud-stats")!!
        val (x, y) = focus!!.project!!(listOf(id)).single()
        assertFalse("the panel $panel covers the unit at $x, $y", panel.contains(Offset(x, y)))
        for (t in listOf("hud-top", "hud-camera", "hud-score", "hud-turn", "hud-actionbar", "hud-note")) box(t)?.let { assertFalse("the panel $panel meets $t $it", panel.overlaps(it)) }
        assertTrue("both buttons", shown("stats.close") && shown("stats.full"))
    }

    /** APP-197: while you pick a unit a tap reads an enemy, with yours still selected; the same tap again closes it, and one on yours comes back to it. */
    private fun checkWhilePicking() {
        val (d, keep) = asking { it.prompt }
        val foe = d.view.models.first { !it.mine }
        until("the selected one's panel") { settle(); shown("hud-stats") }
        val mine = d.panel()
        keep.tap(d, foe.id)
        assertEquals(foe.name, d.panel()); keep.clear(foe.id)
        assertTrue("yours is still selected", shown("hud-actionbar"))
        press("stats.full")
        until("the main panel in its place") { settle(); shown("hud-sheet") && !shown("hud-stats") }
        press("sheet.close")
        until("the panel again") { settle(); shown("hud-stats") && !shown("hud-sheet") }
        assertEquals("and back", foe.name, d.panel())
        keep.tap(d, foe.id)
        assertNull("the same unit again closes it", d.panel())
        keep.tap(d, foe.id); press("stats.close"); settle()
        assertNull("Close", d.panel())
        // APP-214: a model under one of the selected one's marks cannot be tapped, the arrows reach it
        rule.onAllNodesWithText("⤢", useUnmergedTree = true)[0].performClick(); settle(); settle()
        val marks = listOfNotNull(box("pick.prev"), box("pick.next"), box("pick.activate"))
        (d.prompt as Prompt.PickModel).candidates.lastOrNull { c ->
            d.view.model(c.id)!!.name != mine && keep.focus!!.project!!(listOf(c.id)).single().let { (x, y) -> marks.none { it.contains(Offset(x, y)) } }
        }?.let { other ->
            keep.tap(d, other.id)
            assertEquals("one that can activate is selected", d.view.model(other.id)!!.name, d.panel())
        }
        assertTrue("$mine", mine != null && shown("hud-actionbar"))
        assertEquals("nothing reached the game", emptyList<Any>(), d.sent)
    }

    @Test fun aTapReadsAnyUnitWhilePicking() = checkWhilePicking()
    @Test @Config(qualifiers = "w800dp-h360dp-land") fun aTapReadsAnyUnitWhilePickingInLandscape() = checkWhilePicking()

    /** APP-197: during your Activation a friend, or an enemy that nothing can reach, is read; the active unit is lifted instead, and closes the panel. */
    private fun checkWhileActing() {
        val (d, keep) = asking { s ->
            s.chooseModel((s.prompt as Prompt.PickModel).candidates.first())
            until("an Activation") { s.prompt is Prompt.PickAction }
            (s.prompt as Prompt.PickAction).copy(shoots = emptyList(), fights = emptyList(), charges = emptyList(), casts = emptyList())
        }
        until("the bar") { settle(); shown("hud-actionbar") }
        val me = (d.prompt as Prompt.PickAction).active.id
        assertNull("nothing shows before a tap", d.panel())
        for (m in listOf(d.view.models.first { it.mine && it.id != me }, d.view.models.first { !it.mine })) {
            keep.tap(d, m.id)
            assertEquals(m.name, d.panel()); keep.clear(m.id)
        }
        // on a small screen in landscape the panel of a unit at the other side may stand over the active one; Close comes first there
        if (box("game.root")!!.let { it.height > it.width }) { keep.tap(d, me); assertNull("the active unit is lifted", d.panel()) }
        else { press("stats.close"); settle(); assertNull("Close", d.panel()) }
        assertEquals("a tap that only opens the panel sends nothing", emptyList<Any>(), d.sent)
    }

    @Test fun aTapReadsAUnitItDoesNotTarget() = checkWhileActing()
    @Test @Config(qualifiers = "w640dp-h360dp-land") fun aTapReadsAUnitItDoesNotTargetInLandscape() = checkWhileActing()

    @Test fun aTapReadsAnyUnitInTheOpponentsTurn() {
        val (d, keep) = asking { Prompt.Watching }
        for (m in listOf(d.view.models.first { it.mine }, d.view.models.first { !it.mine })) {
            keep.tap(d, m.id)
            assertEquals(m.name, d.panel()); keep.clear(m.id)
        }
        assertEquals(emptyList<Any>(), d.sent)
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
