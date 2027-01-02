package tc.app

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import tc.engine.play.InteractiveSession
import tc.engine.sim.Scenario
import tc.engine.sim.Warband

/**
 * APP-48 (docs/plans/2026-12-13-app-48-hud-camera-controls.md): in the tactical HUD the camera controls sit together at the upper right (APP-77), the roster rail at the bottom right (APP-76), and
 * no two of the ☰ row, camera bar, calculation bars, roster rail, target row, action bar and roll card overlap, at 800 × 360 dp
 * (landscape phone) and 360 × 800 dp (portrait). The target row's own steps are in [TargetRowTest] (APP-182).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class HudLayoutTest {
    @get:Rule val rule = createComposeRule()
    private var session: InteractiveSession? = null

    @Before fun settings() { Settings.load(ApplicationProvider.getApplicationContext()) }
    @After fun stop() { session?.stop() }

    private val tags = listOf("hud-menu", "hud-camera", "hud-line", "hud-calc", "hud-score", "hud-turn", "hud-targets", "hud-actionbar", "hud-roll", "hud-prompt", "hud-activate", "hud-pause", "hud-note", "hud-deploy", "hud-stats", "hud-place")

    /** The HUD pieces on screen now, by tag, with their bounds in the root; empty boxes (a calculation column with no bars) are left out. */
    private fun boxes(): Map<String, Rect> = tags.mapNotNull { t ->
        rule.onAllNodesWithTag(t, useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()?.boundsInRoot
            ?.takeIf { it.width > 0f && it.height > 0f }?.let { t to it }
    }.toMap()

    /** APP-84: a panel shown through [HudSlide] slides in to its place in 200-250 ms, and is gone once it has slid out. */
    @Test fun panelsSlideInAndOut() {
        assertTrue(SLIDE_MS in 200..250)
        val open = androidx.compose.runtime.mutableStateOf(false)
        rule.setContent { androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.size(300.dp)) {
            HudSlide(open.value, SlideEdge.LEFT) { androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.size(100.dp).testTag("slid")) }
        } }
        rule.waitForIdle()
        assertEquals(0, rule.onAllNodesWithTag("slid").fetchSemanticsNodes().size)
        rule.runOnUiThread { open.value = true }
        rule.waitForIdle()
        assertEquals(0f, rule.onAllNodesWithTag("slid").fetchSemanticsNodes().single().boundsInRoot.left, 0.5f)
        rule.runOnUiThread { open.value = false }
        rule.waitForIdle()
        assertEquals(0, rule.onAllNodesWithTag("slid").fetchSemanticsNodes().size)
    }

    /** APP-140: Menu opens the pause screen over the whole match, with Resume, Options, Rules, Log, Restart and End match, and the game waits while it is open; Resume closes it. */
    @Test @Config(qualifiers = "w800dp-h360dp-land") fun menuOpensThePauseScreen() = checkPauseScreen()
    @Test @Config(qualifiers = "w360dp-h800dp-port") fun menuOpensThePauseScreenInPortrait() = checkPauseScreen()

    private fun checkPauseScreen() {
        start(false)
        val s = session!!
        assertFalse("not paused before", s.paused)
        rule.onNodeWithText("☰").performClick()
        rule.waitForIdle()
        val pause = boxes()["hud-pause"]
        assertTrue("the pause screen is open: ${boxes()}", pause != null)
        val root = rule.onRoot().fetchSemanticsNode().boundsInRoot
        assertTrue("it covers the whole screen: $pause of $root", pause!!.left <= root.left + 1f && pause.top <= root.top + 1f && pause.right >= root.right - 1f && pause.bottom >= root.bottom - 1f)
        assertTrue("the game is paused", s.paused)
        for (k in listOf("ui.hud.pause.resume", "ui.menu.options", "ui.hud.pause.rules", "ui.hud.menu.log", "ui.hud.pause.restart", "ui.hud.pause.concede", "ui.hud.pause.end"))
            rule.onNodeWithText(tc.engine.i18n.Tr.t(k).uppercase()).assertExists()
        // its own ✕ is in the top right corner, above the layer
        val x = nodes("pause.close").single().boundsInRoot
        assertTrue("a ✕ in the corner: $x", root.right - x.right < 12 * rule.density.density && x.top < 12 * rule.density.density)
        rule.onNodeWithText(tc.engine.i18n.Tr.t("ui.hud.pause.resume").uppercase()).performClick()
        rule.waitForIdle()
        assertFalse("Resume lets the game go on", s.paused)
        assertTrue("and the screen is gone", boxes()["hud-pause"] == null)
    }

    /** APP-210: every button of the pause screen is on the screen whole and one height, with a keyboard's Keys button and without; a low screen has two columns under Resume. */
    @Test @Config(qualifiers = "w800dp-h360dp-land-nokeys") fun pauseButtonsFitLandscape() = checkPauseButtons(2, false)
    @Test @Config(qualifiers = "w891dp-h411dp-land-nokeys") fun pauseButtonsFitALargerPhone() = checkPauseButtons(2, false)
    @Test @Config(qualifiers = "w360dp-h800dp-port-nokeys") fun pauseButtonsFitPortrait() = checkPauseButtons(1, false)
    @Test @Config(qualifiers = "w800dp-h360dp-land-qwerty") fun pauseButtonsFitLandscapeWithKeys() = checkPauseButtons(2, true)
    @Test @Config(qualifiers = "w891dp-h411dp-land-qwerty") fun pauseButtonsFitALargerPhoneWithKeys() = checkPauseButtons(2, true)
    @Test @Config(qualifiers = "w360dp-h800dp-port-qwerty") fun pauseButtonsFitPortraitWithKeys() = checkPauseButtons(1, true)

    private fun checkPauseButtons(columns: Int, keyboard: Boolean) {
        start(false)
        rule.onNodeWithText("☰").performClick()
        rule.waitForIdle()
        val root = rule.onRoot().fetchSemanticsNode().boundsInRoot
        val keys = listOfNotNull("ui.hud.pause.resume", "ui.menu.options", "ui.hud.pause.rules", "ui.hud.menu.log", "ui.deeds.menu", "ui.keys.title".takeIf { keyboard },
            "ui.hud.pause.save", "ui.hud.pause.restart", "ui.hud.pause.concede", "ui.hud.pause.end")
        assertEquals("the Keys button", keyboard, rule.onAllNodesWithTag("pause.keys").fetchSemanticsNodes().isNotEmpty())
        // the button is the merged, clickable node; positionInRoot and size are not clipped by the scrolling block, boundsInRoot is
        val nodes = keys.map { k -> rule.onNodeWithText(tc.engine.i18n.Tr.t(k).uppercase()).fetchSemanticsNode() }
        for ((k, n) in keys.zip(nodes)) {
            val b = n.boundsInRoot
            assertTrue("$k $b is inside $root", b.left >= root.left && b.top >= root.top && b.right <= root.right && b.bottom <= root.bottom)
            assertEquals("$k is not cut", n.size.height.toFloat(), b.height, 1f)
        }
        assertEquals("one height", 1, nodes.map { it.size.height }.toSet().size)
        assertTrue("one width under Resume", nodes.drop(1).map { it.size.width }.let { it.max() - it.min() <= 1 })
        assertEquals("columns", columns, nodes.drop(1).map { it.boundsInRoot.left }.distinct().size)
    }

    /** APP-210: Concede asks, then the match ends here with its Game Over, won by the AI. */
    @Test @Config(qualifiers = "w800dp-h360dp-land") fun concedeEndsTheMatchWithItsResult() = tc.engine.i18n.Tr.with(tc.engine.i18n.Lang.EN) {
        start(false)
        val s = session!!
        rule.onNodeWithText("☰").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("pause.concede").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Concede this match?").assertExists()
        assertTrue("nothing yet", s.conceded == null)
        rule.onNodeWithTag("pause.confirm").performClick()
        val end = System.currentTimeMillis() + 20_000
        fun told() = rule.onAllNodesWithText("You conceded.", substring = true).fetchSemanticsNodes().isNotEmpty()
        while (!(s.prompt is tc.engine.play.Prompt.GameOver && told()) && System.currentTimeMillis() < end) { rule.mainClock.advanceTimeBy(100); rule.waitForIdle(); Thread.sleep(10) }
        assertTrue("Game Over is on the screen: ${s.prompt}", s.prompt is tc.engine.play.Prompt.GameOver && told())
        assertEquals(1, s.state.winner)
        assertTrue("the pause screen is gone", boxes()["hud-pause"] == null)
    }

    /** APP-85: the action bar in Christian's order. APP-284: over the bottom row in portrait, against the right edge in landscape, its buttons all one size, meeting nothing. */
    @Test @Config(qualifiers = "w640dp-h360dp-land") fun actionBarIsInOrder() = checkActionBar()
    @Test @Config(qualifiers = "w800dp-h360dp-land") fun actionBarHasItsPlaceOnAWideScreen() = checkActionBar()
    @Test @Config(qualifiers = "w360dp-h800dp-port") fun actionBarHasItsPlaceInPortrait() = checkActionBar()

    /** APP-64 L4: the same with the longer Spanish labels, on the narrowest phones. */
    @Test @Config(qualifiers = "w640dp-h360dp-land") fun actionBarHasItsPlaceInSpanish() = tc.engine.i18n.Tr.with(tc.engine.i18n.Lang.ES) { checkActionBar() }
    @Test @Config(qualifiers = "w360dp-h800dp-port") fun actionBarHasItsPlaceInSpanishPortrait() = tc.engine.i18n.Tr.with(tc.engine.i18n.Lang.ES) { checkActionBar() }



    private fun checkActionBar() {
        start(false)
        val s = session!!
        val pm = s.prompt as tc.engine.play.Prompt.PickModel
        s.chooseModel(pm.candidates.first())
        val end = System.currentTimeMillis() + 10_000
        while (s.prompt !is tc.engine.play.Prompt.PickAction && System.currentTimeMillis() < end) Thread.sleep(20)
        val pa = s.prompt as tc.engine.play.Prompt.PickAction
        val order = listOf("eye", "move", "charge", "retreat", "cast", "attacks", "heart", "bless", "switch", "end")
        val ids = barButtons(pa, MoveCtl.OFF, false, true, null).map { it.id }
        assertEquals("in order: $ids", ids.sortedBy { order.indexOf(it) }, ids)
        assertEquals("eye", ids.first()); assertEquals("end", ids.last())
        assertTrue("no 👁 without 3D, and no ⓘ", barButtons(pa, MoveCtl.OFF, false, false, null).none { it.id == "eye" || it.id == "info" })
        assertTrue("one movement button: $ids", "move" in ids && "dash" !in ids)
        // APP-282: the movement button keeps both icons; the one of the mode on is lit
        fun move(mode: MoveCtl) = barButtons(pa, mode, false, true, null).single { it.id == "move" }
        for (m in listOf(MoveCtl.OFF, MoveCtl.MOVE, MoveCtl.DASH)) assertEquals("👣⚡", move(m).icon + move(m).icon2)
        assertEquals(listOf(null to false, 0 to true, 1 to true), listOf(MoveCtl.OFF, MoveCtl.MOVE, MoveCtl.DASH).map { move(it).let { b -> b.lit to b.selected } })
        // APP-182: a shot at a point counts with Attack, a spell at one with Act, so each button shows for it alone
        val none = pa.copy(shoots = emptyList(), fights = emptyList(), casts = emptyList(), ranges = emptyList())
        val points = listOf(tc.engine.play.PointAction("grenade-launcher", "Grenade Launcher", false, 24), tc.engine.play.PointAction("rend-the-world", "Rend the World", true, 12, 3))
        assertTrue(barButtons(none, MoveCtl.OFF, false, true, null).none { it.id == "attacks" || it.id == "cast" })
        assertEquals(setOf("attacks", "cast"), barButtons(none, MoveCtl.OFF, false, true, null, points).map { it.id }.filter { it == "attacks" || it == "cast" }.toSet())
        // APP-286: no Charge to take, but an enemy near that says why: the button stays, dimmed; with nothing near there is none
        val blocked = none.copy(charges = emptyList(), blockedCharges = mapOf(1 to "why"))
        assertTrue(barButtons(blocked, MoveCtl.OFF, false, true, null).single { it.id == "charge" }.let { it.dim && it.count == null && it.enabled })
        assertTrue(barButtons(none.copy(charges = emptyList(), blockedCharges = emptyMap()), MoveCtl.OFF, false, true, null).none { it.id == "charge" })
        // APP-287: nothing to shoot after a Fight, with an enemy that says why: Attacks stays, dimmed
        assertTrue(barButtons(none.copy(blockedShots = mapOf(1 to "why")), MoveCtl.OFF, false, true, null).single { it.id == "attacks" }.let { it.dim && it.count == null && it.enabled })
        // APP-189: with a gun and no target Attack shows too, with a count of 0
        assertEquals(0, barButtons(none.copy(ranges = listOf(tc.engine.play.WeaponRange("rifle", "Rifle", 24))), MoveCtl.OFF, false, true, null).single { it.id == "attacks" }.count)
        // RULES-32, APP-259: the Retreat button lights only when it is chosen, also with nothing else open, and with a Dash and no Move (Slashing Attack)
        val both = none.copy(moveCells = setOf(tc.engine.sim.Pos(1, 1)), retreatCells = setOf(tc.engine.sim.Pos(4, 4)))
        val slashing = both.copy(moveCells = emptySet(), dashCells = setOf(tc.engine.sim.Pos(1, 1)))
        fun lit(p: tc.engine.play.Prompt.PickAction, mode: MoveCtl) = barButtons(p, mode, false, true, null).filter { it.selected }.map { it.id }
        assertEquals(listOf(emptyList(), listOf("retreat"), emptyList(), listOf("retreat"), listOf("move")),
            listOf(lit(both, MoveCtl.OFF), lit(both, MoveCtl.RETREAT), lit(both.copy(moveCells = emptySet()), MoveCtl.OFF), lit(slashing, MoveCtl.RETREAT), lit(slashing, MoveCtl.DASH)))
        // APP-88: the bar waits until the Activation's own animation and dice are done
        rule.waitUntil(30_000) { rule.onAllNodesWithTag("hud-actionbar", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        rule.waitForIdle()
        val b = boxes()
        val bar = b["hud-actionbar"]; val count = b["hud-score"]
        assertTrue("the bar and the counter show: $b", bar != null && count != null)
        val root = rule.onRoot().fetchSemanticsNode().boundsInRoot
        val dp = rule.density.density
        val grid = HudGrid.of((root.width / dp).dp, (root.height / dp).dp)
        assertEquals("over the bottom row: $bar in $root", root.bottom - grid.panelBottom.value * dp, bar!!.bottom, dp)
        assertEquals("up to its edge", root.right - grid.edge.value * dp, bar.right, dp)
        if (grid.wide) assertEquals("from row to row", grid.panelTop.value * dp, bar.top, 2 * dp) else assertEquals("the screen's width", grid.edge.value * dp, bar.left, dp)
        val buttons = nodes("hud-barbtn").map { it.boundsInRoot }
        assertTrue("a button per choice: $buttons", buttons.size >= 2)
        assertTrue("every button the same size: $buttons", buttons.all { kotlin.math.abs(it.width - buttons[0].width) < 1.5f && kotlin.math.abs(it.height - buttons[0].height) < 1.5f })
        noOverlaps(b)
    }

    /** APP-128: a catalog text with its icon in front splits into icon and label; one without stays all label. */
    @Test fun barButtonTextSplitsIntoIconAndLabel() {
        assertEquals("✔" to "End", iconAndLabel("✔ End"))
        assertEquals("" to "End", iconAndLabel("End"))
        assertEquals("" to "Go now", iconAndLabel("Go now"))
    }

    private fun start(deploying: Boolean, mine: List<String> = listOf("lieutenant", "yeoman", "yeoman", "yeoman")) {
        val s = newSession(deploying, mine)
        // APP-211: with Save match in the pause screen, as in the app
        val saver = MatchSaver(AndroidDevice(ApplicationProvider.getApplicationContext()), s, DeviceKeeper)
        rule.setContent { TcTheme { androidx.compose.runtime.CompositionLocalProvider(LocalMatchSaver provides saver) { GameScreen(s, onExit = {}) } } }
        rule.waitForIdle()
    }

    private fun newSession(deploying: Boolean, mine: List<String> = listOf("lieutenant", "yeoman", "yeoman", "yeoman")): InteractiveSession {
        // SCENARIOS-5: seed 18, where the AI takes no shot before your first pick on the 36" table (seed 7 has it shoot first)
        val s = InteractiveSession(Holder.data, Warband("You", mine), Warband("AI", listOf("yuzbasi", "janissary")),
            Scenario.I, 18L, 0, manualDeploy = deploying)
        s.pace = 0.0; s.endPauseMs = 0
        session = s
        s.start()
        val end = System.currentTimeMillis() + 10_000
        fun ready() = if (deploying) s.prompt is tc.engine.play.Prompt.Deploy else s.prompt is tc.engine.play.Prompt.PickModel
        while (!ready() && System.currentTimeMillis() < end) Thread.sleep(20)
        assertTrue("the game reached the choice under test: ${s.prompt}", ready())
        return s
    }

    /** APP-246: ▲ and ▼ are on the screen and clear of the other panels, while a model is picked and while deploying. */
    @Test @Config(qualifiers = "w360dp-h640dp-port") fun ceilingButtonsAt360x640() = checkCeilingButtons(false)
    @Test @Config(qualifiers = "w640dp-h360dp-land") fun ceilingButtonsAt640x360() = checkCeilingButtons(false)
    @Test @Config(qualifiers = "w360dp-h640dp-port") fun ceilingButtonsWhileDeployingAt360x640() = checkCeilingButtons(true)
    @Test @Config(qualifiers = "w640dp-h360dp-land") fun ceilingButtonsWhileDeployingAt640x360() = checkCeilingButtons(true)

    private fun checkCeilingButtons(deploying: Boolean) {
        start(deploying)
        val root = rule.onRoot().fetchSemanticsNode().boundsInRoot; val camera = boxes().getValue("hud-camera")
        for (tag in listOf("level.up", "level.down")) {
            val b = rule.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            assertTrue("$tag $b is on the screen", b.left >= root.left && b.right <= root.right)
            assertTrue("$tag $b is in the camera's section $camera, which meets nothing", b.top >= camera.top && b.bottom <= camera.bottom + 1f)
        }
        noOverlaps(boxes())
    }

    /** APP-39: with Show timings on, the timings panel shows after an action, over the HUD and clear of its bars and corners. */
    @Test @Config(qualifiers = "w800dp-h360dp-land") fun timingsAreReadable() = checkTimings()
    @Test @Config(qualifiers = "w360dp-h800dp-port") fun timingsAreReadableInPortrait() = checkTimings()

    private fun checkTimings() {
        Settings.setShowTimings(true)
        try {
            start(false)
            val s = session!!
            fun await(what: () -> Boolean) { val end = System.currentTimeMillis() + 10_000; while (!what() && System.currentTimeMillis() < end) Thread.sleep(20) }
            s.chooseModel((s.prompt as tc.engine.play.Prompt.PickModel).candidates.first())
            await { s.prompt is tc.engine.play.Prompt.PickAction }
            val first = s.prompt as tc.engine.play.Prompt.PickAction
            s.act(tc.engine.sim.Action.Move(first.moveCells.first()))
            await { s.timings.isNotEmpty() }
            assertTrue("a timing was taken: ${s.prompt}", s.timings.isNotEmpty())
            rule.waitForIdle()
            val b = boxes()
            val panel = rule.onNodeWithTag("hud-timings").fetchSemanticsNode().boundsInRoot
            rule.onNodeWithText(s.timings.last().text()).assertExists()
            for (tag in listOf("hud-menu", "hud-camera", "hud-turn", "hud-score", "hud-actionbar"))
                b[tag]?.let { assertTrue("the timings $panel overlap $tag $it", !panel.overlaps(it)) }
        } finally { Settings.setShowTimings(false) }
    }

    private fun noOverlaps(b: Map<String, Rect>) {
        val keys = b.keys.toList()
        for (i in keys.indices) for (j in i + 1 until keys.size) {
            val r1 = b.getValue(keys[i]); val r2 = b.getValue(keys[j])
            assertTrue("${keys[i]} $r1 overlaps ${keys[j]} $r2", !r1.overlaps(r2))
        }
    }

    private fun checkNoOverlap(deploying: Boolean = false) {
        val s = InteractiveSession(Holder.data, Warband("You", listOf("lieutenant", "yeoman", "yeoman", "yeoman")), Warband("AI", listOf("yuzbasi", "janissary")),
            Scenario.I, 7L, 0, manualDeploy = deploying)
        s.pace = 0.0; s.endPauseMs = 0
        session = s
        s.start()
        val end = System.currentTimeMillis() + 10_000
        fun ready() = if (deploying) s.prompt is tc.engine.play.Prompt.Deploy else s.prompt is tc.engine.play.Prompt.PickModel
        while (!ready() && System.currentTimeMillis() < end) Thread.sleep(20)
        assertTrue("the game reached the choice under test: ${s.prompt}", ready())
        rule.setContent { TcTheme { GameScreen(s, onExit = {}) } }
        rule.waitForIdle()
        val b = boxes()
        assertTrue("both rows are on screen: $b", listOf("hud-score", "hud-camera", "hud-turn", "hud-menu").all { it in b })
        // APP-96: deployment has its own row of models at the bottom instead of the prompt sheet; APP-236: so does picking the model to activate
        // (seed 7: the AI shoots first, and while its note shows neither the row nor the panel does)
        if (deploying) assertTrue("the row of models shows while deploying: $b", "hud-deploy" in b)
        assertTrue("no prompt sheet here: $b", "hud-prompt" !in b)
        // APP-283: the score over the Turn, the camera over ☰ ↶, in two columns of one width against the sides
        val width = rule.onRoot().fetchSemanticsNode().boundsInRoot.width
        for ((above, below) in listOf("hud-score" to "hud-turn", "hud-camera" to "hud-menu").map { b.getValue(it.first) to b.getValue(it.second) }) {
            assertEquals("$above over $below", above.left, below.left, 1f); assertEquals("$above over $below", above.right, below.right, 1f)
        }
        assertEquals("one width, mirrored", b.getValue("hud-score").left, width - b.getValue("hud-camera").right, 1f)
        assertEquals("one width", b.getValue("hud-score").width, b.getValue("hud-camera").width, 1f)
        assertEquals("no roster rail", 0, rule.onAllNodesWithTag("hud-rail", useUnmergedTree = true).fetchSemanticsNodes().size)
        // APP-82: no separate Activate button. APP-236: no action bar while you pick a model; one is selected from the start of your turn (APP-187), with its panel
        assertTrue("no Activate button: $b", "hud-activate" !in b)
        assertTrue("no action bar while deploying or picking: $b", "hud-actionbar" !in b)
        if (deploying) assertTrue("nothing is selected while deploying: $b", "hud-stats" !in b)
        else assertEquals("the row and the stat panel show together: $b", "hud-deploy" in b, "hud-stats" in b)
        noOverlaps(b)
    }

    @Test @Config(qualifiers = "w800dp-h360dp-land") fun landscapePhoneHasNoOverlaps() = checkNoOverlap()

    @Test @Config(qualifiers = "w360dp-h800dp-port") fun portraitPhoneHasNoOverlaps() = checkNoOverlap()

    // APP-96: the deployment row (it replaced the prompt sheet there) never meets the force counter or the camera row
    @Test @Config(qualifiers = "w800dp-h360dp-land") fun landscapeDeployRowHasNoOverlaps() = checkNoOverlap(deploying = true)

    @Test @Config(qualifiers = "w360dp-h800dp-port") fun portraitDeployRowHasNoOverlaps() = checkNoOverlap(deploying = true)

    /**
     * APP-96 (docs/plans/2026-12-17-app-95-deployment-row.md): the row holds one token per model still to deploy; APP-251: none has an ⓘ, and the
     * "Auto" card at its end places them all, after which the row slides away.
     */
    @Test @Config(qualifiers = "w800dp-h360dp-land") fun deployRowHasATokenPerModelAndTheAutoCard() {
        start(deploying = true)
        val s = session!!
        val left = (s.prompt as tc.engine.play.Prompt.Deploy).remaining.size
        assertTrue("models to deploy: $left", left > 0)
        assertEquals(left, nodes("hud-deploy-token").size)
        assertEquals("no ⓘ", 0, nodes("hud-deploy-info").size)
        rule.onAllNodesWithTag("hud-deploy-rest", useUnmergedTree = true)[0].performClick()
        val end = System.currentTimeMillis() + 10_000
        while (s.prompt is tc.engine.play.Prompt.Deploy && System.currentTimeMillis() < end) Thread.sleep(20)
        // TEST-24: the screen hears of the new prompt a moment after the session has it (postToUi), so wait for the row itself
        rule.waitUntil(10_000) { "hud-deploy" !in boxes() }
        assertFalse("deployment is over: ${s.prompt}", s.prompt is tc.engine.play.Prompt.Deploy)
        assertTrue("the row is gone: ${boxes()}", "hud-deploy" !in boxes())
    }


    // APP-139: Game Over opens in the prompt sheet too (there is no game panel); every route is checked in HudRouteTest
    @Test fun everyChoiceOpensInThePromptSheetExceptTheBarAndTheBoard() {
        assertTrue(listOf(tc.engine.play.Prompt.Starting, tc.engine.play.Prompt.Watching, tc.engine.play.Prompt.PickModel(emptyList())).none { it.inSheet() })
        assertTrue(tc.engine.play.Prompt.GameOver("over").inSheet())
        assertTrue(listOf(tc.engine.play.Prompt.GoFirst(0, 1, 2, 3), tc.engine.play.Prompt.SoundRetreat(0), tc.engine.play.Prompt.RapidRedeploy(0)).all { it.inSheet() })
        // APP-96: deployment has its own row
        assertFalse(tc.engine.play.Prompt.Deploy(emptyList(), emptyMap()).inSheet())
        assertEquals(HudRoute.ROW, hudRoute(tc.engine.play.Prompt.Deploy(emptyList(), emptyMap())))
    }





    /** APP-216: 🎯 Fire under the point aimed at, on the map and off every panel, at each edge and corner in both orientations. */
    @Test fun fireMarkStaysOnTheScreenAndOffThePanels() {
        fun rect(l: Int, t: Int, r: Int, b: Int) = tc.engine.play.ScreenRect(l.toDouble(), t.toDouble(), r.toDouble(), b.toDouble())
        for ((w, h) in listOf(360 to 800, 800 to 360)) {
            fun mark(x: Int, y: Int, panels: List<tc.engine.play.ScreenRect> = emptyList()) = HudLayout.underMark(rect(x - 20, y - 20, x + 20, y + 20), w.dp, h.dp, panels)
            fun check(x: Int, y: Int, panels: List<tc.engine.play.ScreenRect> = emptyList()) {
                val r = mark(x, y, panels)!!
                assertTrue("$w x $h, point at $x,$y: $r off the screen", r.left >= 0 && r.top >= 0 && r.right <= w && r.bottom <= h)
                for (p in panels) assertFalse("$w x $h, point at $x,$y: $r on the panel $p", r.overlaps(p))
            }
            for (x in listOf(1, w / 2, w - 1)) for (y in listOf(1, h / 2, h - 1)) check(x, y)
            assertEquals(rect(w / 2 - 56, h / 2 + 24, w / 2 + 56, h / 2 + 72), mark(w / 2, h / 2))
            assertEquals("over the point at the bottom", (h - 30 - 24).toDouble(), mark(w / 2, h - 30)!!.bottom, 0.0)
            val panels = listOf(rect(0, 0, 170, 40), rect(w - 126, 0, w, 40), rect(w / 2 - 90, h - 60, w / 2 + 90, h), rect(0, 100, 90, 240), rect(w - 90, 100, w, 240))
            for (p in panels) for (x in listOf(p.left.toInt() + 5, ((p.left + p.right) / 2).toInt(), p.right.toInt() - 5)) check(x.coerceIn(1, w - 1), ((p.top + p.bottom) / 2).toInt().coerceIn(1, h - 1), panels)
            assertEquals("off the screen", null, mark(-5, h / 2))
            assertEquals("off the screen", null, mark(w / 2, h + 5))
        }
        assertEquals(listOf(2, 3, 1), listOf(pickStep(listOf(1, 2, 3), 1, 1), pickStep(listOf(1, 2, 3), 1, -1), pickStep(listOf(1, 2, 3), 3, 1)))
        assertEquals(1, pickStep(listOf(1, 2, 3), null, 1))
        assertEquals(null, pickStep(emptyList(), null, 1))
    }


    /** APP-134: the scoreboard's rows: yours first, VP when asked, the active side marked, a side with every model Out of Action shows 0; the Turn text. */
    @Test fun scoreRowsAndTurnText() {
        fun m(id: Int, mine: Boolean, st: tc.engine.sim.Status) = tc.engine.play.ModelView(id, 'x', "m", mine, tc.engine.sim.Pos(0, 0), st, 0, 6, false, 0)
        val models = listOf(m(1, true, tc.engine.sim.Status.ACTIVE), m(2, true, tc.engine.sim.Status.OUT), m(4, false, tc.engine.sim.Status.OUT))
        val v = tc.engine.play.ViewState.EMPTY.copy(models = models, vpMine = 3, vpTheirs = 1, turn = 2, maxTurns = 5, activeId = 1)
        val rows = scoreRows(v, "Court", "Sultanate")
        assertEquals(listOf(true, false), rows.map { it.mine })
        assertEquals(listOf("Court", "Sultanate"), rows.map { it.faction })
        assertEquals(listOf(1, 0), rows.map { it.left })
        assertEquals(listOf<Int?>(3, 1), rows.map { it.vp })
        assertEquals(listOf(true, false), rows.map { it.active })
        assertEquals(listOf<Int?>(null, null), scoreRows(v, null, null, showVp = false).map { it.vp })
        assertEquals(listOf(false, false), scoreRows(v.copy(activeId = null), null, null).map { it.active })
        assertEquals(listOf(false, true), scoreRows(v.copy(activeId = 4), null, null).map { it.active })
        assertEquals("Turn 2 / 5", turnText(v))
        assertEquals("Deployment", turnText(v.copy(turn = 0)))
    }

    /** SCENARIOS-23: the reinforcements to come and who attacks (VII, Rulebook p.89) are on the scoreboard, the places left over the row of models. */
    @Test fun reinforcementsAndRolesAreShown() {
        val v = tc.engine.play.ViewState.EMPTY.copy(waitingMine = 2, waitingTheirs = 1, attacking = true)
        assertEquals(listOf(2 to true, 1 to false), scoreRows(v, null, null).map { it.waiting to it.attacks })
        assertEquals(listOf<Boolean?>(null, null), scoreRows(v.copy(attacking = null), null, null).map { it.attacks })
        val p = tc.engine.play.Prompt.Deploy(emptyList(), emptyMap())
        assertEquals(null, deployLimit(p)); assertEquals("PLACES LEFT: 3", deployLimit(p.copy(places = 3))); assertEquals("REINFORCEMENTS: 2 THIS TURN", deployLimit(p.copy(arriving = 2)))
        assertEquals("Claim Reliquary ACTION", spellName(tc.engine.sim.CLAIM_RELIC))
    }

    /** APP-80: the counts leave out models Out of Action; the badge letters and the side's faction. */
    @Test fun forceCounterCountsAndBadges() {
        fun m(id: Int, mine: Boolean, st: tc.engine.sim.Status) = tc.engine.play.ModelView(id, 'x', "m", mine, tc.engine.sim.Pos(0, 0), st, 0, 6, false, 0)
        val v = tc.engine.play.ViewState.EMPTY.copy(models = listOf(m(1, true, tc.engine.sim.Status.ACTIVE), m(2, true, tc.engine.sim.Status.DOWN), m(3, true, tc.engine.sim.Status.OUT),
            m(4, false, tc.engine.sim.Status.ACTIVE), m(5, false, tc.engine.sim.Status.OUT)))
        assertEquals(2 to 1, forceCounts(v))
        assertEquals("NA", factionInitials("New Antioch"))
        assertEquals("HN", factionInitials("Heretic Naval Raiders"))
        assertEquals("CO", factionInitials("Court"))
        assertEquals("?", factionInitials(null))
        assertEquals("Sultanate", sideFaction(listOf("Sultanate", "New Antioch", "Sultanate")))
        assertEquals(null, sideFaction(emptyList()))
    }

    /** APP-256: a web match just started has no models in its view yet (RemoteSession); each side still gets its own faction. */
    @Test fun bothFactionsBeforeTheFirstView() {
        val s = InteractiveSession(Holder.data, Warband("You", listOf("lieutenant", "yeoman"), faction = "New Antioch"), Warband("AI", listOf("yuzbasi", "janissary"), faction = "Sultanate"), Scenario.I, 18L, 1, manualDeploy = false)
        session = s
        fun driver(named: Boolean) = object : tc.engine.play.GameDriver by s {
            override val view = tc.engine.play.ViewState.EMPTY
            override val warbands = if (named) s.warbands else s.warbands.map { it.copy(faction = null) }
        }
        val mine = s.warbands[1].faction!!; val theirs = s.warbands[0].faction!!
        assertEquals(mine to theirs, sideFactions(driver(true)))
        assertEquals(sideFaction(s.state.models.filter { it.side == 1 }.map { it.def.faction }) to sideFaction(s.state.models.filter { it.side == 0 }.map { it.def.faction }), sideFactions(driver(false)))
    }






    /** APP-141: an action or an aim is framed in what the HUD pieces on screen leave free. */
    @Test fun theInsetsOfTheMomentFollowThePiecesShown() {
        val acting = HudLayout.momentInsets(800.dp, 360.dp, listOf(34.dp, null, 80.dp), listOf(null, (-1).dp))
        assertEquals(80.0 / 360, acting.top, 1e-6); assertEquals(0.0, acting.bottom, 1e-6)
        val aiming = HudLayout.momentInsets(800.dp, 360.dp, listOf(34.dp, 60.dp), listOf(178.dp, 300.dp))
        assertEquals(60.0 / 360, aiming.top, 1e-6); assertEquals(182.0 / 360, aiming.bottom, 1e-6)
        val crowded = HudLayout.momentInsets(800.dp, 360.dp, listOf(150.dp), listOf(170.dp))
        assertTrue("there is always room: $crowded", crowded.top + crowded.bottom <= 0.81)
        // APP-284: and out of the panels at the sides
        val sides = HudLayout.momentInsets(800.dp, 360.dp, emptyList(), emptyList(), left = 180.dp, right = 90.dp)
        assertEquals(180.0 / 800, sides.left, 1e-6); assertEquals(90.0 / 800, sides.right, 1e-6)
    }








    /** APP-185: the end of an Activation is told in the bottom row while the opponent plays, and goes when the actions are yours: the bar comes back and never waits for it. */
    @Test @Config(qualifiers = "w360dp-h640dp-port") fun endNoteAndBarAt360x640() = checkEndNote()
    @Test @Config(qualifiers = "w411dp-h891dp-port") fun endNoteAndBarAt411x891() = checkEndNote()
    @Test @Config(qualifiers = "w640dp-h360dp-land") fun endNoteAndBarAt640x360() = checkEndNote()
    @Test @Config(qualifiers = "w800dp-h360dp-land") fun endNoteAndBarAt800x360() = checkEndNote()
    @Test @Config(qualifiers = "w1280dp-h800dp-land") fun endNoteAndBarAt1280x800() = checkEndNote()

    /** APP-293: in portrait the note stands where the action bar was. */
    @Test @Config(qualifiers = "w360dp-h800dp-port") fun endNoteAndBarAt360x800() = checkEndNote()

    /** APP-294: a question stands in the action bar's place; APP-293: a note then keeps to the bottom row, and takes the place while the question is folded. */
    @Test @Config(qualifiers = "w360dp-h640dp-port") fun aQuestionAt360x640() = checkQuestion(tc.engine.i18n.Lang.EN)
    @Test @Config(qualifiers = "w411dp-h891dp-port") fun aQuestionAt411x891() = checkQuestion(tc.engine.i18n.Lang.ES)
    @Test @Config(qualifiers = "w640dp-h360dp-land") fun aQuestionAt640x360() = checkQuestion(tc.engine.i18n.Lang.ES)
    @Test @Config(qualifiers = "w800dp-h360dp-land") fun aQuestionAt800x360() = checkQuestion(tc.engine.i18n.Lang.EN)
    @Test @Config(qualifiers = "w1280dp-h800dp-land") fun aQuestionAt1280x800() = checkQuestion(tc.engine.i18n.Lang.EN)

    private fun checkQuestion(lang: tc.engine.i18n.Lang) = tc.engine.i18n.Tr.with(lang) {
        val s = startActing()
        val bar = boxes().getValue("hud-actionbar")
        val mine = s.state.models.first { it.side == 0 }; val foe = s.state.models.first { it.side == 1 }
        val end = tc.engine.sim.ActivationEnd(foe.id, 1, 1, tc.engine.sim.EndReason.NO_ACTIONS_LEFT)
        val note = tc.engine.play.EndNote(1, end, "Yuzbasi", false, end.message("Yuzbasi", false), 0)
        s.endListener!!.invoke(note, tc.engine.play.Prompt.SpendOnInjury(mine, foe, false, 3, 3), s.view)
        rule.waitUntil(30_000) { boxes().let { "hud-prompt" in it && "hud-note" in it && "hud-actionbar" !in it } }
        rule.waitForIdle()
        val dp = rule.density.density
        val root = rule.onRoot().fetchSemanticsNode().boundsInRoot
        val wide = root.width > root.height
        fun check(): Map<String, Rect> {
            val b = boxes(); val q = b.getValue("hud-prompt"); val turn = b.getValue("hud-turn")
            if (wide) {
                assertTrue("at the right: $q of $root", q.right >= bar.right - 1 && q.left > root.width / 2)
                assertEquals("down to the bottom row: $b", turn.top - 4 * dp, q.bottom, 1f)
                assertEquals("from the top row: $b", b.getValue("hud-camera").bottom + 4 * dp, q.top, 1f)
            } else {
                assertEquals("over the bottom row: $b", bar.bottom, q.bottom, 1f)
                assertEquals("the whole width: $b", bar.width, q.width, 1f)
            }
            noOverlaps(b)
            val roll = rule.onNodeWithText(tc.engine.i18n.Tr.t("ui.game.injury.do"), ignoreCase = true).fetchSemanticsNode()
            assertEquals("Roll is whole: ${roll.boundsInRoot}", roll.size.height.toFloat(), roll.boundsInRoot.height, 1f)
            assertTrue("and on the screen", roll.boundsInRoot.bottom <= root.bottom)
            return b
        }
        // the note does not take the question's place: it keeps to the middle of the bottom row
        check().let { b -> assertTrue("the note in the bottom row: $b", b.getValue("hud-note").let { it.left >= b.getValue("hud-turn").right && it.right <= b.getValue("hud-menu").left }) }
        rule.mainClock.advanceTimeBy(GUARD_MS + SLIDE_MS)
        // in landscape "Your choice" shares the bottom row's centre with the note, so it waits for it
        fun endNote() { rule.onNodeWithTag("hud-note").performClick(); rule.waitUntil(30_000) { "hud-note" !in boxes() } }
        if (wide) endNote()
        rule.onNodeWithTag("prompt.fold").performClick()
        rule.waitUntil(30_000) { "hud-prompt" !in boxes() }
        rule.waitForIdle()
        val folded = boxes()
        if (!wide) assertEquals("folded, the note takes the place: $folded", bar.bottom, folded.getValue("hud-note").bottom, 1f)
        rule.onNodeWithTag("hud-choice").performClick()
        rule.waitUntil(30_000) { "hud-prompt" in boxes() }
        rule.waitForIdle()
        check()
        if (!wide) { endNote(); check() }
        Unit
    }

    /** RULES-42, Overindulgence (Court p.33): the sheet offers none, all as dice, or a Bloodbath with the rest, each with one tap. */
    @Test @Config(qualifiers = "w360dp-h640dp-port") fun noneOrAllOnAnInjuryRoll() = tc.engine.i18n.Tr.with(tc.engine.i18n.Lang.EN) {
        val s = startActing()
        val mine = s.state.models.first { it.side == 0 }; val foe = s.state.models.first { it.side == 1 }
        val end = tc.engine.sim.ActivationEnd(foe.id, 1, 1, tc.engine.sim.EndReason.NO_ACTIONS_LEFT)
        s.endListener!!.invoke(tc.engine.play.EndNote(1, end, "Yuzbasi", false, end.message("Yuzbasi", false), 0), tc.engine.play.Prompt.SpendOnInjury(mine, foe, false, 7, 6, allOrNone = true), s.view)
        rule.waitUntil(30_000) { "hud-prompt" in boxes() }
        rule.waitForIdle()
        for (answer in listOf("Don't spend", "+7 dice", "Bloodbath (cost 6) · +1 dice")) rule.onNodeWithText(answer).assertExists()
        rule.onNodeWithText(tc.engine.i18n.Tr.t("ui.game.injury.do"), ignoreCase = true).assertDoesNotExist()
        Unit
    }

    /** Starts a match and goes on to your first Activation's choices, with the action bar on screen. */
    private fun startActing(): InteractiveSession {
        start(false)
        val s = session!!
        s.chooseModel((s.prompt as tc.engine.play.Prompt.PickModel).candidates.first())
        val end = System.currentTimeMillis() + 10_000
        while (s.prompt !is tc.engine.play.Prompt.PickAction && System.currentTimeMillis() < end) Thread.sleep(20)
        rule.waitUntil(30_000) { rule.onAllNodesWithTag("hud-actionbar", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        rule.waitForIdle()
        return s
    }

    private fun checkEndNote() {
        val s = startActing()
        val yours = s.prompt
        val bar = boxes().getValue("hud-actionbar")
        val end = tc.engine.sim.ActivationEnd(s.view.models.first { !it.mine }.id, 1, 1, tc.engine.sim.EndReason.NO_ACTIONS_LEFT)
        val note = tc.engine.play.EndNote(1, end, "Yuzbasi", false, end.message("Yuzbasi", false), 0)
        s.endListener!!.invoke(note, tc.engine.play.Prompt.Watching, s.view)
        // the note reaches the screen through the main thread's queue
        rule.waitUntil(30_000) { boxes().let { "hud-note" in it && "hud-actionbar" !in it } }
        rule.waitForIdle()
        val b = boxes()
        assertEquals("an icon and a message", 1, rule.onAllNodesWithTag("note.icon", useUnmergedTree = true).fetchSemanticsNodes().size)
        rule.onNodeWithText("Turn 1 · Yuzbasi", substring = true, useUnmergedTree = true).assertExists()
        val turn = b.getValue("hud-turn"); val note1 = b.getValue("hud-note"); val menu = b.getValue("hud-menu")
        val root = rule.onRoot().fetchSemanticsNode().boundsInRoot
        if (root.width > root.height) {
            assertTrue("between the Turn and ☰: $b", note1.left >= turn.right && note1.right <= menu.left)
            assertEquals("on the bottom row: $b", turn.bottom, note1.bottom, 1f)
        } else {   // APP-293
            assertEquals("as wide as the bar was: $b", bar.width, note1.width, 1f)
            assertEquals("where it was: $b", bar.bottom, note1.bottom, 1f)
            assertTrue("over the Turn and ☰: $b", note1.bottom <= turn.top && note1.bottom <= menu.top)
        }
        noOverlaps(b)
        rule.onNodeWithTag("hud-note").performClick()
        rule.waitUntil(30_000) { "hud-note" !in boxes() }
        s.endListener!!.invoke(note, tc.engine.play.Prompt.Watching, s.view)
        rule.waitUntil(30_000) { "hud-note" in boxes() }
        // the choice is yours again (its snapshot times the last dice again: Robolectric's system clock stands still, and the bar waits for them)
        s.endListener!!.invoke(note, yours, s.view)
        rule.waitUntil(30_000) { boxes().let { "hud-note" !in it && "hud-actionbar" in it } }
    }

    /** APP-284: the units to deploy, and those to choose from, are down the right edge in landscape, from row to row, and along the bottom row in portrait; the unit's summary is on the information's side. */
    @Test @Config(qualifiers = "w640dp-h360dp-land") fun deploymentIsAtTheRightAt640x360() = checkCards(true)
    @Test @Config(qualifiers = "w800dp-h360dp-land") fun deploymentIsAtTheRightAt800x360() = checkCards(true)
    @Test @Config(qualifiers = "w1280dp-h800dp-land") fun deploymentIsAtTheRightAt1280x800() = checkCards(true)
    @Test @Config(qualifiers = "w360dp-h640dp-port") fun deploymentIsAtTheBottomAt360x640() = checkCards(true)
    @Test @Config(qualifiers = "w640dp-h360dp-land") fun pickingIsAtTheRightAt640x360() = checkCards(false)
    @Test @Config(qualifiers = "w800dp-h360dp-land") fun pickingIsAtTheRightAt800x360() = checkCards(false)
    @Test @Config(qualifiers = "w1280dp-h800dp-land") fun pickingIsAtTheRightAt1280x800() = checkCards(false)
    @Test @Config(qualifiers = "w360dp-h640dp-port") fun pickingIsAtTheBottomAt360x640() = checkCards(false)
    @Test @Config(qualifiers = "w411dp-h891dp-port") fun pickingIsAtTheBottomAt411x891() = checkCards(false)

    private fun checkCards(deploying: Boolean) {
        start(deploying)
        rule.waitUntil(30_000) { "hud-deploy" in boxes() }
        rule.waitForIdle()
        val dp = rule.density.density
        val root = rule.onRoot().fetchSemanticsNode().boundsInRoot; val pc = root.width >= PcLayout.MIN_WIDTH.value * dp
        if (!deploying && !pc) { rule.waitUntil(30_000) { rule.mainClock.advanceTimeBy(600); "hud-stats" in boxes() }; rule.waitForIdle() }
        val b = boxes(); val row = b.getValue("hud-deploy"); val menu = b.getValue("hud-menu"); val camera = b.getValue("hud-camera")
        // (the PC layout's lists stand beside the map: the edge is the map's)
        assertEquals("$row is up to the edge of $menu", menu.right, row.right, 1f)
        assertEquals("$row is on the bottom row $menu", menu.top - 4 * dp, row.bottom, 1f)
        if (root.width > root.height) assertEquals("$row is under the top row $camera", camera.bottom + 4 * dp, row.top, 1f)
        val last = nodes(if (deploying) "hud-deploy-rest" else "pick.activate").single()
        assertTrue("the last card is whole: ${last.boundsInRoot} in $row", last.boundsInRoot.right <= row.right + 1 && last.boundsInRoot.bottom <= row.bottom + 1)
        assertEquals(last.size.height.toFloat(), last.boundsInRoot.height, 1f)
        if (!deploying && !pc) for (t in listOf("stats.full", "stats.close")) nodes(t).single().let { assertEquals("$t is whole", it.size.height.toFloat(), it.boundsInRoot.height, 1f) }
        noOverlaps(b)
    }

    private fun nodes(tag: String) = rule.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes()

    /**
     * APP-251 (docs/plans/2026-12-27-app-251-252-deployment-panel-and-ghost.md): with more units than fit, the "Auto" card stays on the screen
     * whole while they scroll, is no narrower and covers none; each unit's number is on its card, at the left.
     */
    @Test @Config(qualifiers = "w360dp-h640dp-port") fun theAutoCardStaysAtTheEndInPortrait() = checkAutoCard()
    @Test @Config(qualifiers = "w640dp-h360dp-land") fun theAutoCardStaysAtTheEndInLandscape() = checkAutoCard()
    @Test @Config(qualifiers = "w800dp-h360dp-land") fun theAutoCardStaysAtTheEndOnAWiderPhone() = checkAutoCard()
    @Test @Config(qualifiers = "w1280dp-h800dp-land") fun theAutoCardStaysAtTheEndOnATablet() = checkAutoCard()

    private fun checkAutoCard() {
        start(deploying = true, mine = listOf("lieutenant") + List(11) { "yeoman" })
        assertEquals(12, (session!!.prompt as tc.engine.play.Prompt.Deploy).remaining.size)
        fun check(at: String) {
            val root = rule.onRoot().fetchSemanticsNode().boundsInRoot
            val card = nodes("hud-deploy-rest").single(); val box = card.boundsInRoot
            assertTrue("$at: the Auto card is on the screen: $box of $root", box.left >= root.left && box.top >= root.top && box.right <= root.right && box.bottom <= root.bottom)
            assertEquals("$at: and not cut", card.size.height.toFloat(), box.height, 1f)
            val tokens = nodes("hud-deploy-token")
            assertTrue("$at: no narrower than a unit", card.size.width >= tokens.first().size.width)
            for (t in tokens) assertTrue("$at: no unit under it: ${t.boundsInRoot} and $box", !t.boundsInRoot.overlaps(box))
            // a card seen whole: its number, on its picture at the left
            val dp = rule.density.density
            val whole = tokens.first { it.boundsInRoot.height >= it.size.height - 1 && it.boundsInRoot.width >= it.size.width - 1 }.boundsInRoot
            val number = nodes("hud-deploy-number").map { it.boundsInRoot }.single { whole.contains(it.center) }
            assertTrue("$at: the number $number is at the left of $whole", number.left - whole.left < 6 * dp && number.top >= whole.top && number.left >= whole.left && number.bottom <= whole.bottom)
        }
        check("at the start")
        // the PC layout's own lists scroll too
        rule.onNode(hasScrollToIndexAction() and androidx.compose.ui.test.hasAnyAncestor(androidx.compose.ui.test.hasTestTag("hud-deploy"))).performScrollToIndex(11)
        rule.waitForIdle()
        check("at the end")
    }
}
