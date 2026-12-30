package tc.app

import androidx.compose.ui.unit.dp
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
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
import tc.engine.play.HeightCut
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
    private val keep = ScreenKeep().apply { hd = false }

    @Before fun settings() { Settings.load(ApplicationProvider.getApplicationContext()) }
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
        rule.setContent { TcTheme { GameScreen(s, onExit = {}, keep = keep) } }
        rule.waitForIdle()
        return s
    }

    private fun box(tag: String): Rect? = rule.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()?.boundsInRoot?.takeIf { it.width > 0f && it.height > 0f }
    private fun shown(tag: String) = box(tag) != null
    private fun press(tag: String) { rule.onNodeWithTag(tag, useUnmergedTree = true).performClick(); rule.waitForIdle() }
    private fun settle() { rule.mainClock.advanceTimeBy(600); rule.waitForIdle() }

    /** APP-236: while you pick, the row of models and its Activate show. */
    private fun picked(what: String) = until(what) { settle(); shown("pick.activate") }

    private fun checkSelection() {
        val s = start(false)
        rule.waitUntil(30_000) { shown("hud-stats") }
        settle()
        val p = s.prompt as Prompt.PickModel
        val near = CameraFocus.focusOf(p, s.view, s.state.board.width / 2.0, s.state.board.height / 2.0)!!
        val name = s.view.model(near)!!.name
        assertTrue("the nearest one's stats: $name", rule.onAllNodesWithText(name, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
        picked("▶ is offered")
        assertTrue("and nothing is activated", s.prompt === p)
        val panel = box("hud-stats")!!
        for (t in listOf("hud-menu", "hud-camera", "hud-line", "hud-score", "hud-turn", "hud-actionbar", "hud-note", "hud-deploy")) box(t)?.let { assertFalse("the panel $panel meets $t $it", panel.overlaps(it)) }
        // "Full status" opens the full sheet in its place; closing that brings the panel back
        press("stats.full")
        until("the sheet instead of the panel") { settle(); shown("hud-sheet") && !shown("hud-stats") }
        press("full.close")
        until("the panel and ▶ are back") { settle(); shown("hud-stats") && shown("pick.activate") && !shown("hud-sheet") }
        assertFalse("no action bar while picking", shown("hud-actionbar"))
        // a tap outside the sheet only closes it (APP-191, APP-255)
        val root = box("game.root")!!
        run {
            press("stats.full")
            until("the sheet") { settle(); shown("hud-sheet") && !shown("hud-stats") }
            val sheet = box("hud-sheet")!!
            rule.onNodeWithTag("game.root").performTouchInput { click(Offset(root.width / 2, sheet.top / 2)) }
            settle()
            picked("the tap closed the sheet")
            assertTrue("and did nothing else", shown("hud-stats") && !shown("hud-sheet") && s.prompt === p)
        }
        // "Close" closes it, the model stays selected
        press("stats.close"); settle()
        picked("still selected")
        assertFalse("closed", shown("hud-stats"))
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
        picked("selected")
        assertTrue("not activated", s.prompt is Prompt.PickModel && !shown("hud-actionbar"))
    }

    /** APP-246, APP-280: all of the terrain shows for a unit in the open; ▲ ▼ and the keys move the ceiling until another unit is picked. */
    @Test fun theCeilingFollowsTheUnitUntilItIsMovedByHand() {
        val s = start(false) { s -> onTable(s, Pos(1, 1)) }; val board = s.state.board
        picked("a unit is picked")
        fun now() = level()
        val all = tc.engine.i18n.Tr.t("ui.map.level.all"); val steps = HeightCut.steps(board)
        assertEquals("in the open", all, now())
        press("level.down"); assertEquals("${steps[steps.size - 2]}\"", now())
        press("level.up"); assertEquals(all, now()); press("level.down")
        // another unit: automatic again
        rule.onAllNodes(androidx.compose.ui.test.SemanticsMatcher("another unit") { n -> n.config.getOrElse(androidx.compose.ui.semantics.SemanticsProperties.TestTag) { "" }.startsWith("pick.other.") }, useUnmergedTree = true)[0].performClick()
        until("all of it for the next unit") { settle(); now() == all }
    }

    private fun level() = rule.onNodeWithTag("level.now", useUnmergedTree = true).fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.Text].single().text

    /** A table with one house, its walls at x 4 to 9, y 4 to 8, a door in the west one at (4, 6); the unit picked first stands at [at], everyone else far off. */
    private fun onTable(s: InteractiveSession, at: Pos) {
        val house = tc.engine.sim.TerrainPieces.building("House", listOf("444444", "4....4", ".....4", "4....4", "444.44"))
        val b = tc.engine.sim.Maps.board(tc.engine.sim.MapLayout("t", "t", s.state.board.width, s.state.board.height,
            listOf(tc.engine.sim.Placement(house, 4, 4, single = true, id = "h")), zone = 0, mirror = false))
        tc.engine.sim.GameState::class.java.getDeclaredField("board").apply { isAccessible = true }.set(s.state, b)
        val p = s.prompt as Prompt.PickModel
        val first = CameraFocus.focusOf(p, s.view, b.width / 2.0, b.height / 2.0)!!
        var far = 0
        for (m in s.state.models) m.pos = if (m.id == first) at else Pos(b.width - 2 - far % 8 * 2, b.height - 2 - far++ / 8 * 2)
    }

    /** APP-280: a tap on the wall of a house in reach opens it and lays nothing; the next tap, inside, lays the way, and it stays sliced. */
    @Test fun aTapOnAWallOpensTheBuildingAndTheNextOneLaysTheWayIn() {
        val s = start(false) { s -> onTable(s, Pos(2, 6)) }
        picked("a unit is picked")
        val all = tc.engine.i18n.Tr.t("ui.map.level.all")
        rule.mainClock.autoAdvance = false   // the 2D ring round the active model pulses without end
        until("activated") { settle(); if (shown("pick.activate")) rule.onNodeWithTag("pick.activate", useUnmergedTree = true).performClick(); settle(); s.prompt is Prompt.PickAction }
        repeat(4) { settle() }
        rule.onNodeWithText("👣", substring = true, useUnmergedTree = true).performClick(); settle()
        fun tap(p: Pos) { val at = rule.runOnUiThread { keep.focus!!.spot!!(p)!!.let { Offset(it.first, it.second) } }; rule.onNodeWithTag("game.root").performTouchInput { click(at) }; settle() }
        assertEquals(all, level())
        tap(Pos(4, 5))
        assertEquals("2\"", level()); assertFalse("no route", shown("move.cancel"))
        tap(Pos(5, 6))
        until("the way in") { settle(); shown("move.cancel") }
        assertEquals("2\"", level())
        press("move.cancel"); s.endActivation()
        until("the next unit") { settle(); s.prompt is Prompt.PickModel && level() == all }
    }

    @Test fun withTheOptionOffAllOfTheTerrainShows() {
        Settings.setTerrainByHeight(false)
        try {
            start(false); picked("a unit is picked")
            fun now() = rule.onNodeWithTag("level.now", useUnmergedTree = true).fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.Text].single().text
            val all = tc.engine.i18n.Tr.t("ui.map.level.all")
            assertEquals(all, now()); press("level.down"); assertTrue(now() != all)
        } finally { Settings.setTerrainByHeight(true) }
    }

    /** APP-279: on the screen the camera goes once to the unit you select, and is free while you pick it and once it is active. */
    @Test fun theCameraGoesToTheUnitYouPickOnceAndIsThenFree() {
        val s = start(false)
        picked("a unit is selected")
        val p = s.prompt as Prompt.PickModel
        val focus = keep.focus!!
        val table = box("game.root")!!
        fun at(id: Int): Offset = rule.runOnUiThread { focus.project!!(listOf(id)).first().let { Offset(it.first, it.second) } }
        // TEST-27: a drag sent while the camera still moves, or the Activation still starts, is lost to that
        fun still() = until("the camera is still") { settle(); !rule.runOnUiThread { focus.moving!!() } }
        fun drags(what: String, id: Int) {
            still(); val was = at(id)
            // the 2D map stops at the table's edges, so the finger goes towards the side the unit is nearer to
            val dx = if (s.view.model(id)!!.atX < s.state.board.width / 2) -30f else 30f
            rule.onNodeWithTag("game.root").performTouchInput { down(Offset(table.width * 0.5f, table.height * 0.45f)); repeat(4) { moveBy(Offset(dx, 20f)) }; up() }; settle()
            val now = at(id)
            assertTrue("$what, a drag pans: $was, $now", (now - was).getDistance() > 40f)
            settle(); assertTrue("$what, and it stays there: $now, ${at(id)}", (at(id) - now).getDistance() < 2f)
        }
        // in the middle across, or as near as the 2D map goes: with the table's edge at the side of the screen
        fun middle(what: String, id: Int) {
            still()
            val x = at(id).x
            val (left, next, right) = rule.runOnUiThread { listOf(0, 1, s.state.board.width - 1).map { focus.spot!!(Pos(it, 0))!!.first } }
            val half = (next - left) / 2
            assertTrue("$what: $x, the table from ${left - half} to ${right + half}", kotlin.math.abs(x - table.width / 2) < 2f ||
                x < table.width / 2 && kotlin.math.abs(left - half) < 2f || x > table.width / 2 && kotlin.math.abs(right + half - table.width) < 2f)
        }
        val first = CameraFocus.focusOf(p, s.view, s.state.board.width / 2.0, s.state.board.height / 2.0)!!
        middle("your turn starts on it", first)
        drags("while you pick", first)
        val other = p.candidates.map { it.id }.first { it != first }
        rule.onNodeWithTag("pick.other.$other", useUnmergedTree = true).performClick()
        middle("a card of the row brings the other one", other)
        drags("while you pick", other)
        rule.mainClock.autoAdvance = false
        until("activated") { settle(); if (s.prompt === p && shown("pick.activate")) rule.onNodeWithTag("pick.activate", useUnmergedTree = true).performClick(); settle(); s.prompt is Prompt.PickAction }
        val active = (s.prompt as Prompt.PickAction).active.id
        repeat(4) { settle() }
        middle("back to the active unit", active)
        drags("while you choose the route", active)
    }

    /** APP-237: the model the camera stays on, for each prompt and choice. */
    @Test fun theCameraIsLockedWhileYouPickAndWhileAUnitWalks() {
        val s = start(false)
        val pick = s.prompt as Prompt.PickModel
        val id = pick.candidates.first().id
        assertNull("free while you pick", lockOn(null, pick, was = null))
        assertNull("also from the unit it stood on", lockOn(null, pick, was = id))
        fun fx(m: tc.engine.sim.Motion) = tc.engine.play.Fx(1, m, 1000, true, "")
        val walk = listOf(Pos(1, 1), Pos(5, 1))
        for (kind in listOf("move", "dash", "retreat", "evade")) assertEquals("a $kind, the opponent's too", 7, lockOn(fx(tc.engine.sim.Motion.Travel(7, walk, kind)), Prompt.Watching, was = null))
        assertEquals("a unit is activated", 7, lockOn(fx(tc.engine.sim.Motion.Activate(7)), Prompt.Watching, was = null))
        assertNull("a Charge frames both", lockOn(fx(tc.engine.sim.Motion.Travel(7, walk, "charge")), Prompt.Watching, was = 7))
        assertEquals("between two actions it stays", 7, lockOn(null, Prompt.Watching, was = 7))
        rule.runOnUiThread { s.chooseModel(pick.candidates.first()) }
        until("activated") { s.prompt is Prompt.PickAction }
        val act = s.prompt as Prompt.PickAction
        assertNull("free while you choose the route", lockOn(null, act, was = id))
        assertNull(lockOn(null, Prompt.Starting, was = id))
    }

    @Test fun yourTurnStartsOnTheNearestModelInPortrait() = checkSelection()
    @Test @Config(qualifiers = "w360dp-h640dp-port") fun yourTurnStartsOnTheNearestModelOnASmallPhone() = checkSelection()
    @Test @Config(qualifiers = "w640dp-h360dp-land") fun yourTurnStartsOnTheNearestModelInLandscape() = checkSelection()

    /** APP-187, APP-283: the note of the opponent's last Activation shows with the row of units when your turn starts, for a moment or until a tap, which acts too. */
    @Test fun theNoteOfTheLastActivationShowsWithTheRow() {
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
            until("the note") { settle(); shown("hud-note") && !shown("pick.activate") }
            s.endListener!!.invoke(note, p, s.view.copy(activationNo = s.view.activationNo + n))
            repeat(8) { rule.mainClock.advanceTimeBy(100); rule.waitForIdle() }   // well inside the note's time
            assertTrue("the note with the row of units and the summary", shown("hud-note") && shown("pick.activate") && shown("hud-stats"))
        }
        yourTurn(1)
        rule.mainClock.advanceTimeBy(NOTE_MS)
        until("then without it") { settle(); shown("pick.activate") && shown("hud-stats") && !shown("hud-note") }
        assertFalse("no action bar while picking", shown("hud-actionbar"))
        yourTurn(2)
        val at = box("game.root")!!.center
        rule.onNodeWithTag("game.root").performTouchInput { click(at) }
        // the map waits for a second tap first (300 ms), then the note slides out
        rule.mainClock.advanceTimeBy(900); rule.waitForIdle()
        assertFalse("a tap ends the note at once", shown("hud-note"))
        until("the row stays") { settle(); shown("pick.activate") }
        assertSame("nothing else", p, s.prompt)
    }

    /** APP-236: the row lists the models that can activate, a tap previews one and Activate starts it; no arrows, no bar. */
    private fun checkPickRow() {
        val s = start(false)
        val p = s.prompt as Prompt.PickModel
        val ids = p.candidates.map { it.id }
        fun token(id: Int) = rule.onAllNodes(hasTestTag("pick.unit.$id") or hasTestTag("pick.other.$id"), useUnmergedTree = true).fetchSemanticsNodes()
        // the one previewed (names can be alike, so by id)
        fun previewed() = ids.single { rule.onAllNodesWithTag("pick.unit.$it", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        picked("the row")
        assertTrue("every candidate has a token: ${ids.filter { token(it).isEmpty() }}", ids.all { token(it).isNotEmpty() })
        assertEquals("and nothing else", ids.size, rule.onAllNodesWithTag("hud-deploy-token", useUnmergedTree = true).fetchSemanticsNodes().size)
        assertTrue("no bar, no arrows, no Deploy rest", !shown("hud-actionbar") && !shown("pick.next") && !shown("hud-deploy-rest"))
        val on = ids.first { it != previewed() }
        rule.onNode(hasTestTag("pick.other.$on"), useUnmergedTree = true).performScrollTo()
        // the tap is on the picture
        rule.onNode(hasTestTag("pick.other.$on"), useUnmergedTree = true).performTouchInput { click(Offset(width / 2f, height / 3f)) }
        settle(); picked("the row")
        assertEquals("a tap previews it", on, previewed())
        assertSame("nothing is activated", p, s.prompt)
        rule.mainClock.autoAdvance = false   // the ring round the active model pulses without end
        // while dice of the opponent's turn still roll a press only lands them
        until("activated") { settle(); if (s.prompt === p && shown("pick.activate")) press("pick.activate"); s.prompt is Prompt.PickAction }
        assertEquals("the one previewed", on, (s.prompt as Prompt.PickAction).active.id)
        settle()
        assertFalse("no row once activated", shown("pick.activate"))
    }
    /** APP-281: the two dice tools are under the ☰ row with the option on; with "Pick" lit a roll opens the sheet, and what is chosen there is rolled. */
    private fun checkDiceTools(shots: String) {
        Settings.setDiceTools(true)
        try {
            val s = start(false)
            rule.waitUntil(30_000) { shown("hud-dev") }
            press("dev.auto"); assertTrue(s.autoSuccess)
            press("dev.auto"); assertFalse(s.autoSuccess)
            press("dev.pick"); assertTrue(s.pickDice)
            settle(); shot("$shots-row")
            rule.mainClock.autoAdvance = false
            val pick = s.prompt as Prompt.PickModel
            s.chooseModel(pick.candidates.first())
            until("its actions") { settle(); s.prompt is Prompt.PickAction }
            s.act(Action.Dash((s.prompt as Prompt.PickAction).dashCells.first()))
            until("the sheet of its dice") { settle(); s.prompt is Prompt.PickDice && rule.onAllNodesWithTag("dice.ok", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
            rule.onNodeWithTag("dice.critical").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); settle(); shot("$shots-sheet")
            rule.onNodeWithTag("dice.ok").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
            until("the roll is made") { settle(); s.prompt !is Prompt.PickDice }
            assertEquals(listOf(6, 6), s.rollHistory().last().steps.single().dice)
        } finally { Settings.setDiceTools(false) }
    }
    private fun shot(name: String) {
        val image = rule.onNodeWithTag("game.root").captureToImage().asAndroidBitmap()
        java.io.File("build/dev-dice").mkdirs()
        java.io.File("build/dev-dice/$name.png").outputStream().use { image.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }
    @Test fun theDiceToolsInPortrait() = checkDiceTools("portrait")
    @Test @Config(qualifiers = "w800dp-h360dp-land") fun theDiceToolsInLandscape() = checkDiceTools("landscape")
    @Test fun noDiceToolsWithTheOptionOff() { start(false); settle(); assertFalse(shown("hud-dev")) }

    @Test fun theRowChoosesTheUnitInPortrait() = checkPickRow()
    @Test @Config(qualifiers = "w800dp-h360dp-land") fun theRowChoosesTheUnitInLandscape() = checkPickRow()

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
            whole(); settle(); settle()
            at = focus!!.project!!(listOf(id)).single().let { (x, y) -> Offset(x, y) }
            // APP-254: a tap on the roll strip, under the panel in landscape, would open the roll
            if (box("hud-roll")?.contains(at) == true) { Thread.sleep(100); continue }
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
        for (t in listOf("hud-menu", "hud-camera", "hud-line", "hud-score", "hud-turn", "hud-actionbar", "hud-note", "hud-deploy")) box(t)?.let { assertFalse("the panel $panel meets $t $it", panel.overlaps(it)) }
        assertTrue("both buttons", shown("stats.close") && shown("stats.full"))
    }

    /** APP-197: while you pick a unit a tap reads an enemy, with yours still selected; the same tap again closes it, and one on yours comes back to it. */
    private fun checkWhilePicking() {
        val (d, keep) = asking { it.prompt }
        until("the selected one's panel") { settle(); shown("hud-stats") }
        // one that no button of that panel lies over
        keep.whole(); settle(); settle()
        val buttons = listOf("stats.eye", "stats.full", "stats.close").mapNotNull { box(it) }
        val foe = d.view.models.first { m -> !m.mine && keep.focus!!.project!!(listOf(m.id)).single().let { (x, y) -> buttons.none { it.contains(Offset(x, y)) } } }
        val mine = d.panel()
        keep.tap(d, foe.id)
        assertEquals(foe.name, d.panel()); keep.clear(foe.id)
        picked("yours is still selected")
        press("stats.full")
        until("the main panel in its place") { settle(); shown("hud-sheet") && !shown("hud-stats") }
        press("full.close")
        until("the panel again") { settle(); shown("hud-stats") && !shown("hud-sheet") }
        assertEquals("and back", foe.name, d.panel())
        rule.onNodeWithTag("game.root").performTouchInput { click(keep.focus!!.project!!(listOf(foe.id)).single().let { (x, y) -> Offset(x, y) }) }
        settle(); settle()
        assertEquals("the same unit again keeps it", foe.name, d.panel())
        press("stats.close"); settle()
        assertNull("Close", d.panel())
        // APP-276: a tap on the selected unit never activates it, it only brings its panel back
        val selected = CameraFocus.focusOf(d.prompt, d.view, 0.0, 0.0)!!
        keep.tap(d, selected)
        assertEquals("its panel is back", mine, d.panel())
        val at = keep.focus!!.project!!(listOf(selected)).single().let { (x, y) -> Offset(x, y) }
        rule.onNodeWithTag("game.root").performTouchInput { click(at) }
        settle(); settle()
        assertEquals("nothing reached the game", emptyList<Any>(), d.sent)
        assertEquals("still the same panel", mine, d.panel())
        assertTrue("▶ still offered", shown("pick.activate"))
        press("stats.close"); settle()
        // APP-236: a model under the row cannot be tapped on the table, its token reaches it
        keep.whole(); settle(); settle()
        val marks = listOfNotNull(box("hud-deploy"))
        (d.prompt as Prompt.PickModel).candidates.lastOrNull { c ->
            d.view.model(c.id)!!.name != mine && keep.focus!!.project!!(listOf(c.id)).single().let { (x, y) -> marks.none { it.contains(Offset(x, y)) } }
        }?.let { other ->
            keep.tap(d, other.id)
            assertEquals("one that can activate is selected", d.view.model(other.id)!!.name, d.panel())
        }
        picked("one of yours is selected")
        assertTrue("$mine", mine != null && !shown("hud-actionbar"))
        assertEquals("nothing reached the game", emptyList<Any>(), d.sent)
    }

    @Test fun aTapReadsAnyUnitWhilePicking() = checkWhilePicking()
    @Test @Config(qualifiers = "w800dp-h360dp-land") fun aTapReadsAnyUnitWhilePickingInLandscape() = checkWhilePicking()

    /** APP-197, APP-282: during your Activation a friend, an enemy and the active unit are read. */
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
            // in landscape the panel at the left may stand over the next one while the whole field shows
            if (m.mine && box("game.root")!!.let { it.width > it.height }) { press("stats.close"); settle() }
        }
        // on a small screen in landscape the panel may stand over the active one; Close comes first there
        if (box("game.root")!!.let { it.height > it.width }) { keep.tap(d, me); assertEquals("the active unit is read too", d.view.model(me)!!.name, d.panel()) }
        else { press("stats.close"); settle(); assertNull("Close", d.panel()) }
        assertEquals("a tap that only opens the panel sends nothing", emptyList<Any>(), d.sent)
    }

    @Test fun aTapReadsAUnitItDoesNotTarget() = checkWhileActing()
    @Test @Config(qualifiers = "w640dp-h360dp-land") fun aTapReadsAUnitItDoesNotTargetInLandscape() = checkWhileActing()

    /** APP-282: an enemy that can be attacked is only read with no action pressed; the bar's button closes its summary and opens the targets. */
    @Test fun aTapOnAnEnemyNeverOpensTheTargetRow() {
        val (d, keep) = asking { s ->
            s.chooseModel((s.prompt as Prompt.PickModel).candidates.first())
            until("an Activation") { s.prompt is Prompt.PickAction }
            val p = s.prompt as Prompt.PickAction
            val foe = s.view.models.first { !it.mine }.id
            p.copy(shoots = listOf(tc.engine.play.Option(Action.Shoot(foe, "bolt-action-rifle"), "Rifle", null, foe)), charges = emptyList(), casts = emptyList())
        }
        until("the bar") { settle(); shown("hud-actionbar") }
        val foe = d.view.models.first { !it.mine }
        keep.tap(d, foe.id)
        assertEquals(foe.name, d.panel()); assertFalse("no target row", shown("hud-targets")); assertTrue(shown("hud-actionbar"))
        assertEquals(emptyList<Any>(), d.sent)
    }

    /** APP-282: a unit already on the table is read while you deploy, not told its cell is occupied. */
    @Test fun aTapWhileDeployingReadsAUnit() {
        // one of yours is put down before the screen shows
        val s = start(true) { s ->
            val p = s.prompt as Prompt.Deploy
            val m = p.remaining.first()
            s.deploy(m, p.zoneOf(m).first())
            until("the next placement") { s.prompt.let { it is Prompt.Deploy && it !== p } }
        }
        until("the map") { settle(); keep.focus?.project != null }
        val foe = s.view.models.first { it.alive && it.pos.x >= 0 }
        keep.whole(); settle(); settle()
        val at = keep.focus!!.project!!(listOf(foe.id)).single().let { (x, y) -> Offset(x, y) }
        rule.onNodeWithTag("game.root").performTouchInput { click(at) }; settle(); settle()
        assertTrue("its summary", shown("hud-stats"))
        assertTrue(rule.onAllNodes(hasText(foe.name) and hasAnyAncestor(hasTestTag("hud-stats")), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
    }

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
        press("full.close"); settle()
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

    /** APP-254, APP-284: the menus lie over the map's lower edge in portrait and its right one in landscape; the table is dragged until the place of the zone nearest that edge is clear of them, and it is chosen. */
    private fun checkLastPlace() {
        val s = start(true); val p = s.prompt as Prompt.Deploy
        val root = box("game.root")!!; val row = box("hud-deploy")!!; val wide = root.width > root.height
        val zone = p.zones.getValue(p.remaining.first().id)
        val cell = if (wide) zone.maxByOrNull { it.x * 100 - kotlin.math.abs(it.y - s.state.board.height / 2) }!! else zone.filter { it.x in 3..4 }.maxByOrNull { it.y }!!
        fun at() = keep.focus!!.spot!!(cell)!!.let { (x, y) -> Offset(x, y) }
        fun under() = if (wide) at().x >= row.left - 8 * rule.density.density else at().y >= row.top - 8 * rule.density.density
        repeat(6) { if (under()) {
            rule.onNodeWithTag("game.root").performTouchInput { down(root.center); for (i in 1..10) moveBy(if (wide) Offset(-root.width * 0.02f, 0f) else Offset(0f, -root.height * 0.02f)); up() }
            settle()
        } }
        assertFalse("$cell at ${at()} is clear of $row", under())
        rule.onNodeWithTag("game.root").performTouchInput { click(at()) }; settle()
        assertTrue("it waits for the tick", shown("hud-place")); assertSame(p, s.prompt)
    }
    @Test @Config(qualifiers = "w360dp-h640dp-port") fun theLowestPlaceIsClearOfTheMenusAt360x640() = checkLastPlace()
    @Test @Config(qualifiers = "w640dp-h360dp-land") fun theRightmostPlaceIsClearOfTheMenusAt640x360() = checkLastPlace()
    @Test @Config(qualifiers = "w800dp-h360dp-land") fun theRightmostPlaceIsClearOfTheMenusAt800x360() = checkLastPlace()

    /** APP-252: over a place it cannot take the ghost is red, and lifting the finger there places nothing; over a green cell it waits for ✔. */
    @Test fun aModelCarriedToAPlaceItCannotTakeIsNotPlaced() {
        val s = start(true); val p = s.prompt as Prompt.Deploy
        val root = box("game.root")!!; val dp = rule.density.density
        fun carry(to: Offset) {
            val token = rule.onAllNodesWithTag("hud-deploy-token", useUnmergedTree = true).onFirst().fetchSemanticsNode().boundsInRoot.center
            rule.onNodeWithTag("game.root").performTouchInput { down(token); advanceEventTime(800); for (i in 1..12) moveTo(token + (to - token) * (i / 12f)) }
            settle()
            rule.onNodeWithTag("game.root").performTouchInput { up() }; settle()
        }
        carry(Offset(root.center.x, root.height * 0.45f))
        assertFalse("nothing waits for ✔", shown("hud-place"))
        assertTrue("it is back in the row", shown("hud-deploy")); assertSame("the game has heard nothing", p, s.prompt)
        assertTrue("a green cell takes it", (300..600 step 14).any { y -> (5..60 step 18).any { x -> carry(Offset(x * dp, y * dp)); shown("hud-place") } })
        assertSame("until ✔", p, s.prompt)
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
