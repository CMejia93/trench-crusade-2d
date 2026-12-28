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

    private val tags = listOf("hud-top", "hud-camera", "hud-calc", "hud-score", "hud-turn", "hud-targets", "hud-actionbar", "hud-roll", "hud-prompt", "hud-activate", "hud-sheet", "hud-pause", "hud-note", "hud-deploy", "hud-stats", "hud-place")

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
        // its own ✕ sits in the top left corner, above the layer
        val x = rule.onAllNodesWithText("✕").fetchSemanticsNodes().map { it.boundsInRoot }
        assertTrue("a ✕ in the corner: $x", x.any { it.left < root.width * 0.25f && it.top < root.height * 0.25f })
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

    /** APP-85: the action bar in Christian's order. APP-128: centred on the screen, its buttons all one size, meeting nothing (the counter included). */
    @Test @Config(qualifiers = "w640dp-h360dp-land") fun actionBarIsCentredAndInOrder() = checkActionBar()
    @Test @Config(qualifiers = "w800dp-h360dp-land") fun actionBarIsCentredOnAWideScreen() = checkActionBar()
    @Test @Config(qualifiers = "w360dp-h800dp-port") fun actionBarIsCentredInPortrait() = checkActionBar()

    /** APP-64 L4: the same with the longer Spanish labels, on the narrowest phones. */
    @Test @Config(qualifiers = "w640dp-h360dp-land") fun actionBarIsCentredInSpanish() = tc.engine.i18n.Tr.with(tc.engine.i18n.Lang.ES) { checkActionBar() }
    @Test @Config(qualifiers = "w360dp-h800dp-port") fun actionBarIsCentredInSpanishPortrait() = tc.engine.i18n.Tr.with(tc.engine.i18n.Lang.ES) { checkActionBar() }

    /** APP-64 L4: no Spanish label of the bar is cut on the narrowest button. */
    @Test @Config(qualifiers = "w800dp-h360dp-land") fun spanishBarLabelsFitTheNarrowestButton() = tc.engine.i18n.Tr.with(tc.engine.i18n.Lang.ES) {
        val labels = listOf(ActCat.Charge.title) + listOf("ui.hud.retreat", "ui.hud.act", "ui.hud.attacks", "ui.hud.heart", "ui.hud.switch", "ui.hud.end", "ui.hud.activate").map { iconAndLabel(tc.engine.i18n.Tr.t(it)).second }
        val long = "Una etiqueta demasiado larga"
        rule.setContent { HudBar((labels + long).map { BarButton(it, "⚔", it) }, BarLayout(HudLayout.BAR_BTN_MIN, 1, labels.size + 1, counterAbove = false)) {} }
        rule.waitForIdle()
        fun cut(l: String): Boolean {
            val out = ArrayList<androidx.compose.ui.text.TextLayoutResult>()
            rule.onAllNodesWithText(l, useUnmergedTree = true).fetchSemanticsNodes().first().config[androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult].action!!(out)
            return out.single().isLineEllipsized(0)
        }
        assertTrue("the check sees a cut label", cut(long))
        assertEquals("cut on the narrowest button", emptyList<String>(), labels.filter { cut(it) })
    }

    /** SIM-58: a halved Movement keeps its half inch on the buttons (Rulebook p.15), in the player's number format, and fits the narrowest one. */
    @Test @Config(qualifiers = "w360dp-h800dp-port") fun halfAnInchFitsTheDashButton() {
        val es = tc.engine.i18n.Tr.with(tc.engine.i18n.Lang.ES) { budgetInches(250) }
        tc.engine.i18n.Tr.with(tc.engine.i18n.Lang.EN) {
            assertEquals(listOf("6", "2.5", "0", "1.6"), listOf(600, 250, 0, 159).map { budgetInches(it) }); assertEquals("2,5", es)
            val label = "🎲 ${budgetInches(250)}\""
            rule.setContent { HudBar(listOf(BarButton("dash", "⚡", label)), BarLayout(HudLayout.BAR_BTN_MIN, 1, 1, counterAbove = false)) {} }
            rule.waitForIdle()
            val out = ArrayList<androidx.compose.ui.text.TextLayoutResult>()
            rule.onAllNodesWithText(label, useUnmergedTree = true).fetchSemanticsNodes().single().config[androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult].action!!(out)
            assertTrue("\"$label\" is whole", !out.single().isLineEllipsized(0))
        }
    }

    private fun checkActionBar() {
        start(false)
        val s = session!!
        val pm = s.prompt as tc.engine.play.Prompt.PickModel
        s.chooseModel(pm.candidates.first())
        val end = System.currentTimeMillis() + 10_000
        while (s.prompt !is tc.engine.play.Prompt.PickAction && System.currentTimeMillis() < end) Thread.sleep(20)
        val pa = s.prompt as tc.engine.play.Prompt.PickAction
        val order = listOf("info", "dash", "charge", "retreat", "cast", "attacks", "heart", "bless", "switch", "end")
        val ids = barButtons(pa, false, false, true, null).map { it.id }
        assertEquals("in order: $ids", ids.sortedBy { order.indexOf(it) }, ids)
        assertEquals("info", ids.first()); assertEquals("end", ids.last())
        assertTrue("no Move button: $ids", "move" !in ids)
        // APP-182: a shot at a point counts with Attack, a spell at one with Act, so each button shows for it alone
        val none = pa.copy(shoots = emptyList(), fights = emptyList(), casts = emptyList(), ranges = emptyList())
        val points = listOf(tc.engine.play.PointAction("grenade-launcher", "Grenade Launcher", false, 24), tc.engine.play.PointAction("rend-the-world", "Rend the World", true, 12, 3))
        assertTrue(barButtons(none, false, false, true, null).none { it.id == "attacks" || it.id == "cast" })
        assertEquals(setOf("attacks", "cast"), barButtons(none, false, false, true, null, points).map { it.id }.filter { it == "attacks" || it == "cast" }.toSet())
        // APP-189: with a gun and no target Attack shows too, with a count of 0
        assertEquals(0, barButtons(none.copy(ranges = listOf(tc.engine.play.WeaponRange("rifle", "Rifle", 24))), false, false, true, null).single { it.id == "attacks" }.count)
        // RULES-32: next to an enemy a Move beside it and a Retreat are both open: the Retreat button lights only when it is chosen
        val both = none.copy(moveCells = setOf(tc.engine.sim.Pos(1, 1)), retreatCells = setOf(tc.engine.sim.Pos(4, 4)))
        fun lit(p: tc.engine.play.Prompt.PickAction, on: Boolean) = barButtons(p, false, false, true, null, retreating = on).single { it.id == "retreat" }.selected
        assertEquals(listOf(false, true, true), listOf(lit(both, false), lit(both, true), lit(both.copy(moveCells = emptySet()), false)))
        // APP-88: the bar waits until the Activation's own animation and dice are done
        rule.waitUntil(30_000) { rule.onAllNodesWithTag("hud-actionbar", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        rule.waitForIdle()
        val b = boxes()
        val bar = b["hud-actionbar"]; val count = b["hud-score"]
        assertTrue("the bar and the counter show: $b", bar != null && count != null)
        val width = rule.onRoot().fetchSemanticsNode().boundsInRoot.width
        val dp = rule.density.density
        // APP-128: the bar's centre is the screen's centre (within 1 dp)
        assertEquals("centred on the screen: $bar in $width", width / 2, bar!!.center.x, dp)
        val buttons = rule.onAllNodesWithTag("hud-barbtn", useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot }
        assertTrue("a button per choice: $buttons", buttons.size >= 2)
        assertTrue("every button the same size: $buttons", buttons.all { kotlin.math.abs(it.width - buttons[0].width) < 0.5f && kotlin.math.abs(it.height - buttons[0].height) < 0.5f })
        assertTrue("the counter clears the bar: $count vs $bar", !count!!.overlaps(bar))
        // the roll strip in portrait can fall back to its top spot under the camera row when the acting models cover the bottom (APP-145, finding):
        // checked here only against the bar and the counter
        val portrait = width < rule.onRoot().fetchSemanticsNode().boundsInRoot.height
        b["hud-roll"]?.takeIf { portrait }?.let { roll -> assertTrue("the roll strip clears the bar and the counter: $roll", !roll.overlaps(bar) && !roll.overlaps(count)) }
        noOverlaps(if (portrait) b - "hud-roll" else b)
    }

    /**
     * APP-128: the bar's buttons are one width, between the narrowest and widest size, and only narrower as more show; in landscape the
     * centred bar ends before the counter, or the counter goes above it; in portrait the buttons wrap to a second row.
     */
    @Test fun barLayoutSharesTheWidthOut() {
        for ((w, wide) in listOf(640.dp to true, 800.dp to true, 360.dp to false)) {
            var last = HudLayout.BAR_BTN_MAX
            for (n in 1..8) {
                val l = HudLayout.barLayout(w, n, wide)
                assertTrue("$w $n: $l", l.buttonW <= last && l.buttonW <= HudLayout.BAR_BTN_MAX && l.buttonW >= HudLayout.BAR_BTN_MIN)
                assertTrue("$w $n fits the screen: $l", l.width <= w - 11.5.dp)
                assertEquals("$w $n: every button has a place", true, l.rows * l.perRow >= n)
                if (wide && !l.counterAbove) assertTrue("$w $n: the centred bar ends before the counter: $l", (w + l.width) / 2 <= w - HudLayout.COUNTER_WIDTH - 6.dp)
                if (!wide) assertTrue("$w $n: nothing above the bar in portrait (APP-150)", !l.counterAbove)
                last = l.buttonW
            }
        }
        assertEquals(HudLayout.BAR_BTN_MAX, HudLayout.barLayout(640.dp, 2, true).buttonW)
        assertEquals(false, HudLayout.barLayout(640.dp, 4, true).counterAbove)
        assertEquals(true, HudLayout.barLayout(640.dp, 7, true).counterAbove)
        assertEquals(false, HudLayout.barLayout(800.dp, 7, true).counterAbove)
        assertEquals(1, HudLayout.barLayout(360.dp, 5, false).rows)
        val two = HudLayout.barLayout(360.dp, 7, false)
        assertEquals(2, two.rows); assertEquals(4, two.perRow)
        assertTrue("two rows fit the portrait room: ${two.height}", two.height + 6.dp <= HudLayout.INSET_BOTTOM_PORTRAIT.dp)
        assertTrue("one row fits the landscape room: ${HudLayout.barLayout(640.dp, 4, true).height}", HudLayout.barLayout(640.dp, 4, true).height + 6.dp <= HudLayout.INSET_BOTTOM.dp)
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
        Settings.setHudLayout(true)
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

    /** APP-246: ▲ and ▼ take 48 dp each, on the screen and clear of the other panels, while a model is picked and while deploying. */
    @Test @Config(qualifiers = "w360dp-h640dp-port") fun ceilingButtonsAt360x640() = checkCeilingButtons(false)
    @Test @Config(qualifiers = "w640dp-h360dp-land") fun ceilingButtonsAt640x360() = checkCeilingButtons(false)
    @Test @Config(qualifiers = "w360dp-h640dp-port") fun ceilingButtonsWhileDeployingAt360x640() = checkCeilingButtons(true)
    @Test @Config(qualifiers = "w640dp-h360dp-land") fun ceilingButtonsWhileDeployingAt640x360() = checkCeilingButtons(true)

    private fun checkCeilingButtons(deploying: Boolean) {
        start(deploying)
        val root = rule.onRoot().fetchSemanticsNode().boundsInRoot; val camera = boxes().getValue("hud-camera")
        for (tag in listOf("level.up", "level.down")) {
            val b = rule.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            assertEquals("$tag $b", 48f * rule.density.density, b.width, 1f); assertEquals("$tag $b", 48f * rule.density.density, b.height, 1f)
            assertTrue("$tag $b is on the screen", b.left >= root.left && b.right <= root.right)
            assertTrue("$tag $b is in the camera bar $camera, which meets nothing", b.top >= camera.top && b.bottom <= camera.bottom + 1f)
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
            for (tag in listOf("hud-top", "hud-camera", "hud-turn", "hud-score", "hud-actionbar"))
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
        Settings.setHudLayout(true)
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
        assertTrue("the ☰ row and the camera bar are on screen: $b", "hud-top" in b && "hud-camera" in b)
        // APP-96: deployment has its own row of models at the bottom instead of the prompt sheet; APP-236: so does picking the model to activate
        // (seed 7: the AI shoots first, and while its note shows neither the row nor the panel does)
        if (deploying) assertTrue("the row of models shows while deploying: $b", "hud-deploy" in b)
        assertTrue("no prompt sheet here: $b", "hud-prompt" !in b)
        val top = b.getValue("hud-top"); val camera = b.getValue("hud-camera")
        // APP-87: the camera row is in the upper right corner, one row high (in portrait under the height of the Menu row)
        val width = rule.onRoot().fetchSemanticsNode().boundsInRoot.width; val height = rule.onRoot().fetchSemanticsNode().boundsInRoot.height
        assertTrue("camera row at the upper right: $camera vs $top", width - camera.right < camera.left && camera.bottom < height / 3)
        // APP-138: in the corner beside the Menu row in both orientations, which ends before it
        assertTrue("camera row beside the Menu row, in the corner: $camera vs $top", camera.top < top.bottom && camera.top <= 8f * rule.density.density && top.right <= camera.left)
        // APP-80: no roster rail; the scoreboard is at the right in the lower half in landscape (above the prompt sheet when it shows); APP-159: in
        // portrait at the top centre, under the ☰ row and the camera bar. While a model is picked and while deploying
        val count = b["hud-score"]
        assertTrue("the force counter shows: $b", count != null)
        if (width > height) {
            assertTrue("counter at the bottom right: $count in $width x $height", width - count!!.right < count.left && count.bottom > height / 2)
            // APP-134: the Turn panel at the bottom left, level with the scoreboard
            val turn = b["hud-turn"]
            assertTrue("the Turn panel shows at the bottom left: $turn in $width x $height", turn != null && turn.left < width - turn.right && turn.bottom > height / 2)
            assertEquals("level with the scoreboard: $turn vs $count", count.bottom, turn!!.bottom, 1f)
        }
        else {
            assertEquals("counter centred: $count in $width", width / 2, count!!.center.x, rule.density.density)
            // APP-159: under the ☰ row and the camera bar, with the Turn in it
            assertTrue("scoreboard just under the top row: $count vs $camera, $top", count.top >= maxOf(camera.bottom, top.bottom) && count.top - maxOf(camera.bottom, top.bottom) < 8f * rule.density.density)
            assertTrue("no Turn panel of its own: $b", "hud-turn" !in b)
        }
        assertEquals("no roster rail", 0, rule.onAllNodesWithTag("hud-rail", useUnmergedTree = true).fetchSemanticsNodes().size)
        // APP-82: no separate Activate button. APP-236: no action bar while you pick a model; one is selected from the start of your turn (APP-187), with its panel
        assertTrue("no Activate button: $b", "hud-activate" !in b)
        assertTrue("no action bar while deploying or picking: $b", "hud-actionbar" !in b)
        if (deploying) assertTrue("nothing is selected while deploying: $b", "hud-stats" !in b)
        // APP-254: on a phone in landscape the panel gives way while a roll shows
        else assertEquals("the row and the stat panel show together: $b", "hud-deploy" in b && !(width > height && "hud-roll" in b), "hud-stats" in b)
        val keys = b.keys.toList()
        for (i in keys.indices) for (j in i + 1 until keys.size) {
            val r1 = b.getValue(keys[i]); val r2 = b.getValue(keys[j])
            assertTrue("${keys[i]} $r1 overlaps ${keys[j]} $r2", !r1.overlaps(r2))
        }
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

    /** APP-96: the row is as high as its pieces need. */
    @Test fun deployRowHasRoomForItsTokens() {
        assertTrue(HudLayout.DEPLOY_ROW_H >= HudLayout.DEPLOY_FIGURE + 70.dp)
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

    /** APP-80: in landscape the counter sits in the corner, above a bar that would reach it (APP-128). */
    @Test fun forceCounterClearsWhatSpansTheBottom() {
        assertEquals(6f, HudLayout.counterBottom(bar = null).value, 0.01f)
        assertEquals(76f, HudLayout.counterBottom(bar = 70.dp).value, 0.01f)
    }

    /**
     * APP-159 (docs/plans/2026-12-21-app-159-portrait-scoreboard.md): in portrait the scoreboard is always under the ☰ row and the camera bar (and
     * its ▲ and ▼, APP-246), with the bars' column and the roll strip under it; in landscape it has no top place.
     */
    @Test fun scoreboardGoesUnderTheTopRow() {
        val w = 360.dp
        for (camera in listOf(39.dp, 78.dp)) {
            val top = HudLayout.counterTop(false, topBottom = 34.dp, cameraBottom = camera)!!
            assertEquals("just under both", camera.value + 4f, top.value, 0.01f)
            val bottom = top + HudLayout.COUNTER_HEIGHT
            val calc = HudLayout.calcPlacement(w, 100.dp, 34.dp, camera, wide = false, counterBottom = bottom)
            assertTrue("the bars start under the scoreboard: $calc", calc.top > bottom)
            assertTrue("so does the roll strip", HudLayout.rollTop(w, HudLayout.rollWidth(w, true, false), 100.dp, 34.dp, 240.dp, camera, true, bottom) > bottom)
        }
        assertEquals("landscape keeps the bottom right", null, HudLayout.counterTop(true, 34.dp, 39.dp))
        assertTrue("the resting framing leaves it out", HudLayout.counterTop(false, 34.dp, 39.dp)!! + HudLayout.COUNTER_HEIGHT <= HudLayout.INSET_TOP_PORTRAIT.dp)
        // bad measurements count as unmeasured (APP-149)
        assertEquals(HudLayout.counterTop(false, null, null), HudLayout.counterTop(false, (-60).dp, androidx.compose.ui.unit.Dp(Float.NaN)))
    }

    /** APP-159: with an attack armed or a model picked in portrait, at both usual widths, the scoreboard with the Turn in it meets no other piece; landscape has no header. */
    @Test @Config(qualifiers = "w360dp-h800dp-port") fun portraitScoreboardClearsTheBars() = checkScoreboard()
    @Test @Config(qualifiers = "w411dp-h891dp-port") fun portraitScoreboardClearsTheBarsOnAWidePhone() = checkScoreboard()

    private fun checkScoreboard() {
        start(false)
        val s = session!!
        fun check(what: String) {
            rule.mainClock.advanceTimeBy((SLIDE_MS + 100).toLong()); rule.waitForIdle()
            val b = boxes(); val score = b.getValue("hud-score")
            for (tag in listOf("hud-top", "hud-camera", "hud-calc", "hud-roll", "hud-actionbar", "hud-targets", "hud-prompt"))
                b[tag]?.takeIf { !it.isEmpty }?.let { assertTrue("$what: the scoreboard $score meets $tag $it", !score.overlaps(it)) }
            assertTrue("$what: as high as the layout counts on: $score", score.height <= (HudLayout.COUNTER_HEIGHT + 2.dp).value * rule.density.density)
            assertEquals("$what: the Turn is in it", 1, rule.onAllNodesWithTag("score.turn", useUnmergedTree = true).fetchSemanticsNodes().size)
        }
        check("picking a model")
        s.chooseModel((s.prompt as tc.engine.play.Prompt.PickModel).candidates.first())
        val end = System.currentTimeMillis() + 10_000
        while (s.prompt !is tc.engine.play.Prompt.PickAction && System.currentTimeMillis() < end) Thread.sleep(20)
        check("choosing an action")
        rule.onNodeWithTag("score.mine", useUnmergedTree = true).performClick()
        rule.waitForIdle()
        assertTrue("a tap opens the deeds", rule.onAllNodesWithText(tc.engine.i18n.Tr.t("ui.deeds.title", "scenario" to shownName(Scenario.I.name))).fetchSemanticsNodes().isNotEmpty())
    }

    /** APP-150: in landscape the column takes the room between the ☰ row and the camera bar, up to CALC_MAX_WIDE, as one row when there is enough; portrait keeps CALC_MAX. */
    @Test fun calcColumnIsWiderInLandscape() {
        val mid = HudLayout.calcPlacement(800.dp, 170.dp, 34.dp, 39.dp, wide = true)
        assertTrue("wider than portrait's: $mid", mid.shape.max > HudLayout.CALC_MAX && mid.shape.fill && mid.shape.oneRow)
        assertEquals("the whole room", (800.dp - mid.start - mid.end).value, mid.shape.max.value, 0.01f)
        assertEquals("capped", HudLayout.CALC_MAX_WIDE, HudLayout.calcPlacement(1200.dp, 170.dp, 34.dp, 39.dp, wide = true).shape.max)
        assertFalse("two lines at 640 with a wide ☰ row", HudLayout.calcPlacement(640.dp, 200.dp, 34.dp, 39.dp, wide = true).shape.oneRow)
        assertEquals(CalcShape(), HudLayout.calcPlacement(360.dp, 100.dp, 34.dp, 39.dp).shape)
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

    /** APP-216: the Eye view's 🎯 Fire stands over the target row and its line, and in landscape over the scoreboard at the lower right too. */
    @Test fun fireStandsOverTheRowAndTheScoreboard() {
        assertEquals("over the row's place", HudLayout.TARGET_ROOM + 8.dp, HudLayout.fireBottom(891.dp, false, null, null))
        assertEquals("over the line on the row", 108.dp, HudLayout.fireBottom(891.dp, false, 791.dp, 60.dp))
        assertEquals("portrait's scoreboard is at the top", HudLayout.fireBottom(891.dp, false, 791.dp, null), HudLayout.fireBottom(891.dp, false, 791.dp, 60.dp))
        assertEquals("over the scoreboard", 138.dp, HudLayout.fireBottom(411.dp, true, 311.dp, 281.dp))
    }

    /** APP-83: the landscape model sheet takes about 30% of the width and keeps clear of the camera row, the pieces along the bottom and both edges, at 16:9 and 20:9. */
    @Test fun modelSheetKeepsItsGapsInLandscape() {
        for ((w, h) in listOf(640.dp to 360.dp, 800.dp to 360.dp)) {
            val bar = h - 70.dp; val caption = h - 60.dp; val counter = h - HudLayout.COUNTER_BOTTOM_ROOM
            val sb = HudLayout.sheetBounds(w, h, listOf(bar, caption, counter))
            assertEquals("about 30% wide at $w", maxOf(w.value * 0.30f, HudLayout.SHEET_MIN.value), sb.width.value, 0.5f)
            assertTrue("under the camera row with a gap: $sb", sb.top >= HudLayout.CAMERA_TOP + HudLayout.CAMERA_HEIGHT + 6.dp)
            assertTrue("never at the top or bottom edge: $sb", sb.top > 0.dp && sb.bottom > 0.dp && sb.top + sb.maxHeight + sb.bottom <= h + 0.5.dp)
            assertTrue("clear of the action bar with a gap: $sb", h - sb.bottom <= bar - 6.dp)
            // a taller piece: the sheet's bottom goes above it
            val note = h - 150.dp
            val sp = HudLayout.sheetBounds(w, h, listOf(note))
            assertTrue("above the note: $sp", h - sp.bottom <= note - 6.dp)
            // APP-246: ▲ and ▼ make the camera row's block taller
            assertTrue("under ▲ and ▼", HudLayout.sheetBounds(w, h, emptyList(), 76.dp).top >= 82.dp)
        }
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

    /** APP-138: the camera bar is in the top right corner (6 dp in, 6 dp down) at every screen size, and the ☰ row ends before it. */
    @Test fun cameraBarIsAlwaysInTheTopRightCorner() {
        assertEquals(6.dp to HudLayout.CAMERA_TOP, HudLayout.cameraOffset())
        for (w in listOf(360.dp, 411.dp, 640.dp, 800.dp)) {
            val max = HudLayout.menuRowMaxWidth(w)
            // the ☰ row (6 dp padding + at most max) ends at least 6 dp before the camera bar's left edge (screen width - CAMERA_WIDTH)
            assertTrue("the ☰ row ends before the camera bar at $w", 6.dp + max + 6.dp <= w - HudLayout.CAMERA_WIDTH)
        }
        assertTrue("compact at 360", HudLayout.menuRowCompact(360.dp))
        assertTrue("not compact at 800", !HudLayout.menuRowCompact(800.dp))
    }

    /** APP-133: the top-centre column has the same inset on both sides in landscape (centred on the screen), clear of the ☰ row and the camera bar, and moves under both on a narrow screen. */
    @Test fun calcColumnIsCentredAndClearOfTheTopRow() {
        for (w in listOf(640.dp, 800.dp)) {
            val at = HudLayout.calcPlacement(w, topRight = 170.dp, topBottom = 34.dp, cameraBottom = 39.dp)
            assertEquals("same inset both sides at $w", at.start.value, at.end.value, 0.01f)
            assertTrue("clear of the ☰ row: $at", at.start >= 170.dp && at.start >= HudLayout.CAMERA_WIDTH)
            assertEquals(4f, at.top.value, 0.01f)
            assertTrue("room for the bars at $w: ${w - at.start * 2}", w - at.start * 2 >= HudLayout.CALC_MIN)
        }
        val portrait = HudLayout.calcPlacement(360.dp, topRight = 170.dp, topBottom = 34.dp, cameraBottom = 39.dp)
        assertEquals(portrait.start.value, portrait.end.value, 0.01f)
        assertEquals(43f, portrait.top.value, 0.01f)
        assertTrue("under the ☰ row and the camera bar", portrait.top >= 39.dp)
        // before the first layout
        assertEquals(HudLayout.calcPlacement(800.dp, null, null, null).start, HudLayout.CAMERA_WIDTH + HudLayout.CALC_GAP)
    }

    /**
     * APP-149 (docs/plans/2026-12-18-app-149-quick-match-start-crash.md): a ☰ row or camera bar measured above the HUD box (a frame mid-rotation)
     * or not measured as a number counts as unmeasured, and the column never gets a negative inset ("Padding must be non-negative").
     */
    @Test fun calcPlacementIgnoresBadMeasurements() {
        for (w in listOf(360.dp, 800.dp)) {
            val unmeasured = HudLayout.calcPlacement(w, null, null, null)
            val negative = HudLayout.calcPlacement(w, topRight = 170.dp, topBottom = (-60).dp, cameraBottom = (-50).dp)
            val nan = HudLayout.calcPlacement(w, topRight = 170.dp, topBottom = androidx.compose.ui.unit.Dp(Float.NaN), cameraBottom = androidx.compose.ui.unit.Dp(Float.NaN))
            for (at in listOf(unmeasured, negative, nan)) assertTrue("no negative inset at $w: $at", at.top >= 0.dp && at.start >= 0.dp && at.end >= 0.dp)
            assertEquals("negative bottoms count as unmeasured at $w", unmeasured.top, negative.top)
            assertEquals("NaN bottoms count as unmeasured at $w", unmeasured.top, nan.top)
        }
        // every edge bad at once: the same as before the first layout
        assertEquals(HudLayout.calcPlacement(360.dp, null, null, null), HudLayout.calcPlacement(360.dp, (-10).dp, (-60).dp, androidx.compose.ui.unit.Dp(Float.NaN)))
    }

    /** APP-133: with an attack armed (a long weapon name) the odds bar is two lines, at most CALC_MAX wide, and the column is centred and clear of the ☰ row and the camera bar. */
    @Test @Config(qualifiers = "w800dp-h360dp-land") fun oddsBarIsTwoShortLinesAtTheTopCentre() {
        val st = tc.engine.play.OddsView(0.81, 0.79, 0.43, 0.17)
        val o = tc.engine.play.Option(tc.engine.sim.Action.End, "Bow", null, null, "Bow of Lethe (Fell Arrows: +2 INJURY DICE)", 16, stats = st)
        rule.setContent { TcTheme { androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.size(800.dp, 360.dp)) {
            androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.align(androidx.compose.ui.Alignment.TopCenter).testTag("bar")) { OddsBar(o, tc.engine.play.ViewState.EMPTY) }
        } } }
        rule.waitForIdle()
        val bar = rule.onAllNodesWithTag("bar", useUnmergedTree = true).fetchSemanticsNodes().single().boundsInRoot
        val density = rule.density.density
        assertTrue("at most CALC_MAX wide: ${bar.width / density} dp", bar.width / density <= HudLayout.CALC_MAX.value + 0.5f)
        assertTrue("two lines tall (about 44 dp): ${bar.height / density} dp", bar.height / density >= 40f)
    }

    /** APP-150: with the landscape room the odds bar fills it as one row, no taller than the two-line bar; a long weapon name included. */
    @Test @Config(qualifiers = "w900dp-h400dp-land") fun oddsBarIsOneWideRowInLandscape() {
        val st = tc.engine.play.OddsView(0.81, 0.79, 0.43, 0.17)
        val o = tc.engine.play.Option(tc.engine.sim.Action.End, "Bow", null, null, "Bow of Lethe (Fell Arrows: +2 INJURY DICE)", 16, stats = st)
        rule.setContent { TcTheme { androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.size(900.dp, 400.dp)) {
            for ((tag, shape) in listOf("two" to CalcShape(), "one" to CalcShape(HudLayout.CALC_MAX_WIDE, fill = true, oneRow = true)))
                androidx.compose.runtime.CompositionLocalProvider(LocalCalcShape provides shape) {
                    androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.testTag(tag)) { OddsBar(o, tc.engine.play.ViewState.EMPTY) }
                }
        } } }
        rule.waitForIdle()
        val density = rule.density.density
        val (two, one) = listOf("two", "one").map { rule.onAllNodesWithTag(it, useUnmergedTree = true).fetchSemanticsNodes().single().boundsInRoot }
        assertEquals("fills its room", HudLayout.CALC_MAX_WIDE.value, one.width / density, 1f)
        assertTrue("no taller than two lines: $one vs $two", one.height <= two.height + 0.5f)
        // the weapon is left of the chances
        val weapon = rule.onNodeWithText("Bow of Lethe (Fell Arrows: +2 INJURY DICE)", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val hit = rule.onAllNodesWithText(tc.engine.i18n.Tr.t("ui.odds.hit"), useUnmergedTree = true).fetchSemanticsNodes().last().boundsInRoot
        assertTrue("one row: $weapon then $hit", weapon.right <= hit.left && one.overlaps(hit))
    }

    /** APP-141: an action or an aim is framed in what the HUD pieces on screen leave free; a corner piece counts only when it reaches the middle. */
    @Test fun theInsetsOfTheMomentFollowThePiecesShown() {
        val acting = HudLayout.momentInsets(800.dp, 360.dp, listOf(34.dp, null, 80.dp), listOf(null, (-1).dp))
        assertEquals(80.0 / 360, acting.top, 1e-6); assertEquals(0.0, acting.bottom, 1e-6)
        val aiming = HudLayout.momentInsets(800.dp, 360.dp, listOf(34.dp, 60.dp), listOf(178.dp, 300.dp))
        assertEquals(60.0 / 360, aiming.top, 1e-6); assertEquals(182.0 / 360, aiming.bottom, 1e-6)
        val crowded = HudLayout.momentInsets(800.dp, 360.dp, listOf(150.dp), listOf(170.dp))
        assertTrue("there is always room: $crowded", crowded.top + crowded.bottom <= 0.81)
        assertTrue("the camera bar stands clear in landscape", !HudLayout.inMiddle(800.dp, 680.dp, 794.dp))
        assertTrue("and reaches the middle in portrait", HudLayout.inMiddle(360.dp, 234.dp, 354.dp))
    }

    /** APP-180: the landscape choice sheet is at the left, about clear of the centred roll strip, and the framing keeps out of it. */
    @Test fun theLandscapeChoiceSheetStandsAtTheLeft() {
        for (w in listOf(640, 800, 915)) {
            val side = HudLayout.promptSideWidth(w.dp)
            assertTrue("$w: $side", side >= HudLayout.PROMPT_SIDE_MIN && side <= w.dp * 0.45f)
        }
        assertTrue(HudLayout.promptSideWidth(915.dp) <= (915.dp - HudLayout.STRIP_WIDTH) / 2)
        val framed = HudLayout.momentInsets(800.dp, 360.dp, emptyList(), emptyList(), left = 268.dp)
        assertEquals(268.0 / 800, framed.left, 1e-6)
        // APP-184: and out of the panels at the right
        assertEquals(248.0 / 800, HudLayout.momentInsets(800.dp, 360.dp, emptyList(), emptyList(), right = 248.dp).right, 1e-6)
    }

    /** APP-184 (docs/plans/2026-12-22-app-184-185-hud-by-orientation.md): in portrait panels come from below or above, in landscape the big ones from the sides. */
    @Test fun everyPanelSlidesFromItsEdge() {
        val landscape = mapOf(HudPanel.PROMPT to SlideEdge.LEFT, HudPanel.DEPLOY to SlideEdge.BOTTOM, HudPanel.MODEL to SlideEdge.RIGHT, HudPanel.TARGETS to SlideEdge.BOTTOM, HudPanel.STATS to SlideEdge.TOP, HudPanel.PLACE to SlideEdge.BOTTOM,
            HudPanel.ROLLS to SlideEdge.TOP, HudPanel.BAR to SlideEdge.BOTTOM, HudPanel.MOVE to SlideEdge.BOTTOM, HudPanel.NOTE to SlideEdge.BOTTOM)
        for (p in HudPanel.values()) {
            assertEquals("$p in portrait", if (p == HudPanel.ROLLS) SlideEdge.TOP else SlideEdge.BOTTOM, HudLayout.edgeOf(p, wide = false))
            assertEquals("$p in landscape", landscape.getValue(p), HudLayout.edgeOf(p, wide = true))
        }
        // the model sheet takes their place in portrait only, the row of units' in both (APP-254)
        assertTrue(HudLayout.sheetCovers(HudPanel.DEPLOY, false) && HudLayout.sheetCovers(HudPanel.DEPLOY, true))
        for (p in listOf(HudPanel.PROMPT, HudPanel.TARGETS, HudPanel.BAR)) assertTrue("$p", HudLayout.sheetCovers(p, false) && !HudLayout.sheetCovers(p, true))
    }

    private val sizes = listOf(360 to 640, 411 to 891, 640 to 360, 800 to 360, 1280 to 800)

    /** APP-186: wherever the selected model stands on screen in portrait, the stat panel is not over it; it keeps its side while the model is clear of it. */
    @Test fun statPanelNeverCoversTheModel() {
        for ((w, h) in sizes.filter { it.first < it.second }) {
            val wide = false; val sw = w.dp; val sh = h.dp
            // the room at the top in portrait: the scoreboard and the history handle, and the roll strip too while it shows
            // APP-197: during your Activation it stands above a bar of two rows
            for ((top, bottom) in listOf(150.dp to HudLayout.statBottom(false), 232.dp to HudLayout.statBottom(false), 150.dp to HudLayout.statBottom(true))) {
                assertTrue("clear of the bar", bottom >= HudLayout.STAT_BOTTOM)
                val place = { side: SlideEdge -> HudLayout.statRect(side, sw, sh, top, bottom) }
                for (side in HudLayout.statSides(wide)) assertTrue("$w x $h $side: room for the panel: ${place(side)}", place(side).width >= 160 && place(side).height >= 120)
                for (x in listOf(30, w / 4, w / 2, w * 3 / 4, w - 30)) for (y in listOf(30, h / 4, h / 2, h * 3 / 4, h - 30)) for (now in listOf(null) + SlideEdge.values()) {
                    val unit = tc.engine.play.ScreenRect.around(listOf(x.toDouble() to y.toDouble(), x.toDouble() to y - 20.0), 28.0)!!
                    val side = HudLayout.panelSide(unit, wide, sw, sh, now, place)
                    assertTrue("$w x $h at $x, $y from $now: $side ${place(side)}", side in HudLayout.statSides(wide) && !place(side).overlaps(unit))
                    if (now != null && now in HudLayout.statSides(wide) && !place(now).overlaps(unit)) assertEquals("it stays", now, side)
                }
            }
        }
        assertEquals("no place known", SlideEdge.BOTTOM, HudLayout.panelSide(null, false, 360.dp, 800.dp, null) { HudLayout.statRect(it, 360.dp, 800.dp, 150.dp, 6.dp) })
    }

    /** APP-254: in landscape it is at the top centre wherever the model is, clear of the camera block, with table to be seen over the row of units; the dice go under it or, without room, in its place. */
    @Test fun statPanelIsAtTheTopCentreInLandscape() {
        for ((w, h) in sizes.filter { it.first > it.second }) {
            val sw = w.dp; val sh = h.dp; val top = HudLayout.statTopWide(34.dp, 4.dp)
            assertEquals("just under the buttons", (HudLayout.CAMERA_TOP + HudLayout.CAMERA_HEIGHT + HudLayout.SHEET_GAP).value, top.value, 0.01f)
            assertTrue("under the handle where that is under the buttons", HudLayout.statTopWide(34.dp, 43.dp) >= 43.dp + HistoryDrawer.HANDLE_HEIGHT)
            for (x in listOf(30.0, w / 2.0, w - 30.0)) for (now in listOf(null) + SlideEdge.values())
                assertEquals(SlideEdge.TOP, HudLayout.panelSide(tc.engine.play.ScreenRect(x, 60.0, x + 20, 80.0), true, sw, sh, now) { HudLayout.statRect(it, sw, sh, top, 6.dp) })
            val at = HudLayout.statRect(SlideEdge.TOP, sw, sh, top, 6.dp)
            assertEquals("centred", w / 2.0, (at.left + at.right) / 2, 0.01)
            assertTrue("$w x $h: clear of the camera block: $at", at.right <= w - HudLayout.CAMERA_WIDTH.value)
            assertTrue("$w x $h: wide and low: $at", at.width >= 2 * (at.bottom - at.top))
            val row = h - HudLayout.deployRoom().value
            assertTrue("$w x $h: table between it and the row: $at, $row", row - at.bottom >= 80)
            assertTrue("$w x $h: nothing to give way to", HudLayout.statLeavesRoom(at.bottom.dp, null, null, row.dp))
            assertEquals("$w x $h: the roll strip", h > 400, HudLayout.statLeavesRoom(at.bottom.dp, HudLayout.STRIP_GUESS, null, row.dp))
        }
    }

    /** APP-184: the panels at the left and the right leave each other, the top row and the action bar free. */
    @Test fun sidePanelsMeetNothing() {
        for ((w, h) in sizes.filter { it.first > it.second }) {
            val right = HudLayout.sheetBounds(w.dp, h.dp, emptyList())
            HudLayout.promptSideWidth(w.dp).let { lw ->
                val left = HudLayout.leftBounds(h.dp, lw, 34.dp)
                assertTrue("$w x $h: under the ☰ row: $left", left.top >= 34.dp && left.top + left.maxHeight + left.bottom <= h.dp + 0.5.dp)
                assertTrue("$w x $h: $lw and ${right.width} stand side by side", 6.dp + lw <= w.dp - HudLayout.SHEET_GAP - right.width)
            }
            assertTrue("$w x $h: above the bar: $right", right.bottom >= HudLayout.INSET_BOTTOM.dp && right.top >= HudLayout.CAMERA_TOP + HudLayout.CAMERA_HEIGHT)
        }
        assertEquals("an unmeasured ☰ row counts as its usual height", HudLayout.leftBounds(360.dp, 200.dp, null), HudLayout.leftBounds(360.dp, 200.dp, (-5).dp))
    }

    /** APP-184: the landscape bar's buttons are drawn half as high as portrait's, take touches over 40 dp, and drop a label they have no room for (TalkBack still reads it). */
    @Test @Config(qualifiers = "w640dp-h360dp-land") fun landscapeBarIsHalfAsHigh() {
        assertEquals(HudLayout.BAR_BTN_H.value / 2, HudLayout.BAR_BTN_H_WIDE.value, 0.01f)
        assertTrue("portrait keeps its buttons", !HudLayout.barLayout(360.dp, 4, false).slim)
        val pressed = mutableListOf<String>()
        val list = listOf(BarButton("attacks", "⚔", "Attacks", 3), BarButton("dash", "⚡", "🎲 6\""), BarButton("bless", "✦", "+1", desc = "Blessing"), BarButton("end", "✔", "End"))
        val roomy = BarLayout(HudLayout.BAR_BTN_MAX, 1, 4, counterAbove = false, slim = true)
        val narrow = BarLayout(HudLayout.BAR_BTN_MIN, 1, 4, counterAbove = true, slim = true)
        rule.setContent { TcTheme { androidx.compose.foundation.layout.Column {
            HudBar(list, roomy, androidx.compose.ui.Modifier.testTag("roomy")) { pressed += it.id }
            HudBar(list, narrow, androidx.compose.ui.Modifier.testTag("narrow")) { pressed += it.id }
        } } }
        rule.waitForIdle()
        val dp = rule.density.density
        val touch = rule.onAllNodesWithTag("hud-barbtn", useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot }
        val drawn = rule.onAllNodesWithTag("hud-barbtn-face", useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot }
        assertEquals(8, touch.size); assertEquals(8, drawn.size)
        for (r in touch) assertEquals("touch height", 40f, r.height / dp, 0.6f)
        for (r in drawn) assertEquals("drawn height", 24f, r.height / dp, 0.6f)
        fun texts(t: String) = rule.onAllNodesWithText(t, useUnmergedTree = true).fetchSemanticsNodes().size
        assertTrue("room for labels", HudLayout.barLayout(640.dp, 3, true).labels && roomy.labels && !narrow.labels)
        assertEquals("the label only where it has room", 1, texts("Attacks"))
        assertEquals("the count in both", 2, texts("3"))
        assertEquals("the ✦ button's number is its state: it stays", 2, texts("+1"))
        assertEquals("so does Dash's distance", listOf(1, 1), listOf(texts("🎲 6\""), texts("🎲6\"")))
        assertEquals("TalkBack still reads the label", 1, rule.onAllNodes(androidx.compose.ui.test.hasContentDescription("Attacks")).fetchSemanticsNodes().size)
        // a touch just inside the touch area, above the drawn button
        rule.onAllNodesWithTag("hud-barbtn", useUnmergedTree = true)[0].performTouchInput { click(androidx.compose.ui.geometry.Offset(width / 2f, 2f)) }
        rule.waitForIdle()
        assertEquals(listOf("attacks"), pressed)
    }

    /** APP-185: the note stands in the action bar's place at the bottom, one width, clear of the scoreboard, the Turn panel and the panels at the sides. */
    @Test fun noteStandsInTheBarsPlace() {
        for ((wi, hi) in sizes) {
            val w = wi.dp; val h = hi.dp; val wide = wi > hi
            val lefts = if (wide) listOf(0.dp, HudLayout.promptSideWidth(w) + 6.dp) else listOf(0.dp)
            val rights = if (wide) listOf(0.dp, HudLayout.sheetWidth(w) + HudLayout.SHEET_GAP) else listOf(0.dp)
            for (left in lefts) for (right in rights) {
                val what = "$wi x $hi left $left right $right"
                val at = HudLayout.notePlace(w, wide, left, right, emptyList())
                assertEquals("$what: one width", minOf(340.dp, w - 24.dp).value, at.width.value, 0.01f)
                val note = Rect(at.start.value, (h - at.room).value, at.end.value, (h - at.bottom).value)
                assertTrue("$what: on the screen, right of the left panel: $note", at.start >= left && at.end <= w && note.top > 80f)
                if (left == 0.dp && right == 0.dp) assertEquals("$what: at the bottom, where the bar goes", 6f, at.bottom.value, 0.01f)
                if (wide) {
                    val lift = HudLayout.counterBottom(null)
                    val score = Rect((w - 6.dp - HudLayout.COUNTER_WIDTH).value, (h - lift - 68.dp).value, (w - 6.dp).value, (h - lift).value)
                    val turn = Rect((left + 6.dp).value, (h - lift - 30.dp).value, (left + HudLayout.TURN_WIDTH).value, (h - lift).value)
                    assertTrue("$what: note $note, scoreboard $score, Turn $turn", !note.overlaps(score) && !note.overlaps(turn))
                    if (right > 0.dp && at.end > w - right) {
                        val sb = HudLayout.sheetBounds(w, h, listOf(h - at.room))
                        assertTrue("$what: the sheet ends above the note: $sb", h - sb.bottom <= h - at.room)
                    }
                }
            }
            val row = HudLayout.notePlace(w, wide, 0.dp, 0.dp, listOf(HudLayout.deployRoom()))
            assertTrue("$wi x $hi: above the row of units: $row", row.bottom >= HudLayout.deployRoom())
            if (!wide) {
                val at = HudLayout.notePlace(w, false, 0.dp, 0.dp, listOf(null, HudLayout.promptHeight(h) + 6.dp))
                assertTrue("$wi x $hi: above the prompt sheet: $at", at.bottom >= HudLayout.promptHeight(h) + 6.dp)
            }
        }
    }

    /** APP-185: the end of an Activation is told in the action bar's place while the opponent plays, and goes when the actions are yours: the bar comes back and never waits for it. */
    @Test @Config(qualifiers = "w360dp-h640dp-port") fun endNoteAndBarAt360x640() = checkEndNote()
    @Test @Config(qualifiers = "w411dp-h891dp-port") fun endNoteAndBarAt411x891() = checkEndNote()
    @Test @Config(qualifiers = "w640dp-h360dp-land") fun endNoteAndBarAt640x360() = checkEndNote()
    @Test @Config(qualifiers = "w800dp-h360dp-land") fun endNoteAndBarAt800x360() = checkEndNote()
    @Test @Config(qualifiers = "w1280dp-h800dp-land") fun endNoteAndBarAt1280x800() = checkEndNote()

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
        val bar = boxes().getValue("hud-actionbar")
        val yours = s.prompt
        val end = tc.engine.sim.ActivationEnd(s.view.models.first { !it.mine }.id, 1, 1, tc.engine.sim.EndReason.NO_ACTIONS_LEFT)
        val note = tc.engine.play.EndNote(1, end, "Yuzbasi", false, end.message("Yuzbasi", false), 0)
        s.endListener!!.invoke(note, tc.engine.play.Prompt.Watching, s.view)
        // the note reaches the screen through the main thread's queue
        rule.waitUntil(30_000) { boxes().let { "hud-note" in it && "hud-actionbar" !in it } }
        rule.waitForIdle()
        val b = boxes()
        assertEquals("an icon and a message", 1, rule.onAllNodesWithTag("note.icon", useUnmergedTree = true).fetchSemanticsNodes().size)
        rule.onNodeWithText("Turn 1 · Yuzbasi", substring = true, useUnmergedTree = true).assertExists()
        assertEquals("as high as the layout counts on", HudLayout.NOTE_H.value, b.getValue("hud-note").height / rule.density.density, 1f)
        assertTrue("in the bar's place: ${b["hud-note"]}, the bar was $bar", b.getValue("hud-note").overlaps(bar))
        noOverlaps(b - "hud-roll")
        rule.onNodeWithTag("hud-note").performClick()
        rule.waitUntil(30_000) { "hud-note" !in boxes() }
        s.endListener!!.invoke(note, tc.engine.play.Prompt.Watching, s.view)
        rule.waitUntil(30_000) { "hud-note" in boxes() }
        // the choice is yours again (its snapshot times the last dice again: Robolectric's system clock stands still, and the bar waits for them)
        s.endListener!!.invoke(note, yours, s.view)
        rule.waitUntil(30_000) { boxes().let { "hud-note" !in it && "hud-actionbar" in it } }
    }

    /** APP-184: in portrait the model sheet takes the bar's place at the bottom and gives it back; in landscape it stands at the right beside it. */
    @Test @Config(qualifiers = "w360dp-h640dp-port") fun modelSheetAndBarAt360x640() = checkSheetAndBar(wide = false)
    @Test @Config(qualifiers = "w411dp-h891dp-port") fun modelSheetAndBarAt411x891() = checkSheetAndBar(wide = false)
    @Test @Config(qualifiers = "w640dp-h360dp-land") fun modelSheetAndBarAt640x360() = checkSheetAndBar(wide = true)
    @Test @Config(qualifiers = "w800dp-h360dp-land") fun modelSheetAndBarAt800x360() = checkSheetAndBar(wide = true)

    private fun checkSheetAndBar(wide: Boolean) {
        startActing()
        rule.onAllNodesWithTag("hud-barbtn", useUnmergedTree = true)[0].performClick()   // ⓘ
        rule.waitForIdle()
        val b = boxes()
        assertTrue("the sheet is open: $b", "hud-sheet" in b)
        assertEquals("the bar beside it: $b", wide, "hud-actionbar" in b)
        noOverlaps(b - "hud-roll")
        rule.onNodeWithTag("sheet.close", useUnmergedTree = true).performClick()
        rule.waitForIdle()
        assertTrue("the bar is back: ${boxes()}", "hud-actionbar" in boxes() && "hud-sheet" !in boxes())
    }

    /** APP-254: the units to deploy, and those to choose from, stand in a row along the bottom in landscape too, with nothing at the left edge; the Turn panel and the scoreboard are over it and the unit's panel at the top centre. */
    @Test @Config(qualifiers = "w640dp-h360dp-land") fun deploymentIsARowAt640x360() = checkLandscapeRow(true)
    @Test @Config(qualifiers = "w800dp-h360dp-land") fun deploymentIsARowAt800x360() = checkLandscapeRow(true)
    @Test @Config(qualifiers = "w1280dp-h800dp-land") fun deploymentIsARowAt1280x800() = checkLandscapeRow(true)
    @Test @Config(qualifiers = "w640dp-h360dp-land") fun pickingIsARowAt640x360() = checkLandscapeRow(false)
    @Test @Config(qualifiers = "w800dp-h360dp-land") fun pickingIsARowAt800x360() = checkLandscapeRow(false)
    @Test @Config(qualifiers = "w1280dp-h800dp-land") fun pickingIsARowAt1280x800() = checkLandscapeRow(false)

    private fun checkLandscapeRow(deploying: Boolean) {
        start(deploying)
        rule.waitUntil(30_000) { "hud-deploy" in boxes() }
        rule.waitForIdle()
        val dp = rule.density.density
        // on a phone the unit's panel gives way to the opening rolls, which go by the real clock, and comes in after them
        if (!deploying && rule.onRoot().fetchSemanticsNode().boundsInRoot.width < PcLayout.MIN_WIDTH.value * dp) {
            boxes().let { if ("hud-roll" in it) assertTrue("the dice and the panel do not fit together: $it", "hud-stats" !in it) }
            rule.waitUntil(30_000) { rule.mainClock.advanceTimeBy(600); "hud-stats" in boxes() }
            rule.waitForIdle()
        }
        val b = boxes(); val row = b.getValue("hud-deploy")
        // the PC layout's lists stand beside the map: the row runs along the map's bottom
        val root = rule.onRoot().fetchSemanticsNode().boundsInRoot; val pc = root.width >= PcLayout.MIN_WIDTH.value * dp
        assertEquals("$row touches the bottom of $root", root.bottom - 6 * dp, row.bottom, 1f)
        assertEquals(HudLayout.DEPLOY_ROW_H.value * dp, row.height, 1f)
        if (!pc) { assertEquals(6 * dp, row.left, 1f); assertEquals(root.right - 6 * dp, row.right, 1f) }
        for (t in listOf("hud-turn", "hud-score")) assertTrue("$t is over the row: ${b[t]} and $row", b.getValue(t).bottom <= row.top)
        val last = rule.onNodeWithTag(if (deploying) "hud-deploy-rest" else "pick.activate", useUnmergedTree = true).fetchSemanticsNode()
        assertTrue("the row's end is whole: ${last.boundsInRoot} in $row", last.boundsInRoot.right <= row.right && row.right - last.boundsInRoot.right < 12 * dp)
        assertEquals(last.size.height.toFloat(), last.boundsInRoot.height, 1f)
        if (!deploying && !pc) {
            val stats = b.getValue("hud-stats")
            assertEquals("the unit's panel is centred", root.center.x, stats.center.x, dp)
            assertTrue("just under the buttons: $stats", stats.top >= maxOf(b.getValue("hud-top").bottom, 39 * dp) - 1 && stats.top <= 60 * dp)
            assertTrue("table is seen between: $stats and $row", row.top - stats.bottom >= 80 * dp)
            for (t in listOf("stats.full", "stats.close")) rule.onNodeWithTag(t, useUnmergedTree = true).fetchSemanticsNode().let { assertEquals("$t is whole", it.size.height.toFloat(), it.boundsInRoot.height, 1f) }
        }
        noOverlaps(b - "hud-roll")
    }

    @Test @Config(qualifiers = "w360dp-h640dp-port") fun deploymentIsARowInPortrait() {
        start(deploying = true)
        assertTrue("the row runs along the bottom: ${boxes()}", boxes().getValue("hud-deploy").let { it.width > it.height })
        noOverlaps(boxes())
    }

    private fun nodes(tag: String) = rule.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes()

    /**
     * APP-251 (docs/plans/2026-12-27-app-251-252-deployment-panel-and-ghost.md): with more units than fit, the "Auto" card stays on the screen
     * whole while they scroll, has their size and covers none; each unit's number is in its card's bottom left corner, under the picture.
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
            assertEquals("$at: of a unit's width", tokens.first().size.width, card.size.width)
            assertEquals("$at: and height", tokens.first().size.height, card.size.height)
            for (t in tokens) assertTrue("$at: no unit under it: ${t.boundsInRoot} and $box", !t.boundsInRoot.overlaps(box))
            // a card seen whole: its number
            val dp = rule.density.density
            val whole = tokens.first { it.boundsInRoot.height >= it.size.height - 1 && it.boundsInRoot.width >= it.size.width - 1 }.boundsInRoot
            val number = nodes("hud-deploy-number").map { it.boundsInRoot }.single { whole.contains(it.center) }
            assertTrue("$at: the number $number is in the bottom left corner of $whole", number.left - whole.left < 6 * dp && whole.bottom - number.bottom < 6 * dp &&
                number.left >= whole.left && number.bottom <= whole.bottom)
            assertTrue("$at: and under the picture", number.top >= whole.top + HudLayout.DEPLOY_FIGURE.value * dp)
        }
        check("at the start")
        // the PC layout's own lists scroll too
        rule.onNode(hasScrollToIndexAction() and androidx.compose.ui.test.hasAnyAncestor(androidx.compose.ui.test.hasTestTag("hud-deploy"))).performScrollToIndex(11)
        rule.waitForIdle()
        check("at the end")
    }

    /** APP-136: the handle shows once something was rolled and no other panel is open; the panel is about 70% of the screen and leaves the bottom row free. */
    @Test fun historyHandleAndPanelNumbers() {
        assertFalse(HistoryDrawer.handleShown(0, false))
        assertTrue(HistoryDrawer.handleShown(3, false))
        assertFalse("hidden while the menu, a sheet, the prompt sheet or the target card is open", HistoryDrawer.handleShown(3, true))
        for ((w, h) in listOf(640 to 360, 800 to 360, 360 to 800)) {
            val ph = HistoryDrawer.panelHeight(h.dp)
            assertTrue("$w x $h: panel $ph", ph <= h.dp * 0.7f && ph >= 120.dp)
            assertTrue("$w x $h: panel and handle stay above the bottom row", ph + HistoryDrawer.HANDLE_TOUCH <= h.dp - HistoryDrawer.BOTTOM_ROOM)
            assertEquals(minOf(w.dp - 12.dp, 520.dp), HistoryDrawer.panelWidth(w.dp))
        }
    }

    @Test @Config(qualifiers = "w640dp-h360dp-land") fun historyDrawerIsCentredAtLandscape() = checkHistoryDrawer(640, 360)
    @Test @Config(qualifiers = "w800dp-h360dp-land") fun historyDrawerIsCentredAtWideLandscape() = checkHistoryDrawer(800, 360)
    @Test @Config(qualifiers = "w360dp-h800dp-port") fun historyDrawerIsCentredInPortrait() = checkHistoryDrawer(360, 800)

    private fun checkHistoryDrawer(w: Int, h: Int) {
        val s = newSession(false)
        val open = androidx.compose.runtime.mutableStateOf(true)
        rule.setContent { TcTheme { androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.size(w.dp, h.dp)) {
            HudHistoryDrawer(s, s.view, null, open.value, false, 4.dp, w.dp, h.dp, { open.value = it })
        } } }
        rule.waitForIdle()
        rule.waitForIdle()
        val root = rule.onRoot().fetchSemanticsNode().boundsInRoot
        val handle = rule.onNodeWithTag("hud-handle").fetchSemanticsNode().boundsInRoot
        val panel = rule.onNodeWithTag("hud-history", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        assertEquals("the handle is centred", root.center.x, handle.center.x, 1f)
        assertEquals("the panel is centred", root.center.x, panel.center.x, 1f)
        assertTrue("the handle is at the panel's bottom edge: $handle $panel", handle.top >= panel.bottom - 1f)
        assertTrue("the open panel leaves the bottom row free: $handle of $root", handle.bottom <= root.bottom - HistoryDrawer.BOTTOM_ROOM.value * (root.height / h) + 1f)
        rule.onNodeWithTag("hud-handle").performClick()
        rule.waitForIdle()
        assertFalse("a tap on the handle closes it", open.value)
        assertEquals("closed, the panel is gone", 0, rule.onAllNodesWithTag("hud-history", useUnmergedTree = true).fetchSemanticsNodes().size)
    }
}
