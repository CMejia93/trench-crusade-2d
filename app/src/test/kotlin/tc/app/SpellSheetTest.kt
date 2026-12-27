package tc.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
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
import tc.engine.i18n.Tr
import tc.engine.play.CastView
import tc.engine.play.InteractiveSession
import tc.engine.play.Prompt
import tc.engine.sim.Action
import tc.engine.sim.Pos
import tc.engine.sim.Scenario
import tc.engine.sim.Warband

/**
 * APP-152 (docs/plans/2026-12-18-app-152-spell-sheet-crash.md): after a cast the next prompt is drawn once with the old choice still held (the screen
 * clears it only after that composition). The Classic layout's list; the tactical HUD's row belongs to its prompt (APP-182). A cast at a place (Undo Creation, Left-Hand Path) that the new prompt no longer offers closed the app.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-port")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SpellSheetTest {
    @get:Rule val rule = createComposeRule()
    private var session: InteractiveSession? = null

    @Before fun settings() { Settings.load(ApplicationProvider.getApplicationContext()) }
    @After fun stop() { session?.stop() }

    private fun until(what: String, ok: () -> Boolean) {
        val end = System.currentTimeMillis() + 20_000
        while (!ok() && System.currentTimeMillis() < end) Thread.sleep(20)
        assertTrue("$what: ${session?.prompt?.javaClass?.simpleName}", ok())
    }

    /** A Wrath Praetor with Undo Creation and 3 Sin Markers, activated. */
    private fun praetor(): Pair<InteractiveSession, Prompt.PickAction> {
        Settings.setHudLayout(true)
        val you = listOf("praetor+heavy-flamethrower+ruinous-pernach+undo-creation+~pistol+~reinforced-armour+~sword-axe", "hell-knight")
        // seed 9: from where the Praetor is set up on the Crossroads (SCENARIOS-21) it sees terrain to burn within 12"
        val s = InteractiveSession(Holder.data, Warband("You", you), Warband("AI", listOf("yuzbasi", "janissary")), Scenario.I, 9L, 0, manualDeploy = false)
        s.pace = 0.0; s.endPauseMs = 0
        session = s
        s.start()
        until("the first choice") { s.prompt is Prompt.PickModel }
        val m = (s.prompt as Prompt.PickModel).candidates.first { it.def.key.startsWith("praetor") }
        m.sin = 3
        s.chooseModel(m)
        until("the Praetor's actions") { s.prompt is Prompt.PickAction }
        return s to s.prompt as Prompt.PickAction
    }

    private fun staleChoice(spell: String, armedToo: Boolean) {
        val (s, pa) = praetor()
        val gone = CastView(Action.Cast(spell, -1, 3, "4,5"), "$spell: at 4,5", 3)
        var p by mutableStateOf(pa.copy(casts = listOf(gone)))
        rule.setContent { TcTheme {
            androidx.compose.foundation.layout.Column { CastFlow(p, s.view, if (armedToo) gone.action else null, {}, spell, {}, -1 to "4,5", {}, { false }, s) }
        } }
        rule.waitForIdle()
        assertTrue(rule.onAllNodesWithText(gone.label).fetchSemanticsNodes().isNotEmpty())
        rule.runOnIdle { p = pa.copy(casts = emptyList()) }   // the next prompt, with the old choice still held
        rule.waitForIdle()
        assertTrue("the old choice is not shown", rule.onAllNodesWithText(gone.label).fetchSemanticsNodes().isEmpty())
    }

    @Test fun anArmedUndoCreationTheNextPromptDoesNotOffer() = staleChoice("undo-creation", armedToo = true)

    @Test fun aPickedPlaceTheNextPromptDoesNotOffer() = staleChoice("left-hand-path", armedToo = false)

    @Test fun castingUndoCreationFromTheScreenGoesOn() {
        val (s, pa) = praetor()
        fun sin() = s.state.models.filter { it.side == 0 }.sumOf { it.sin }
        val sinBefore = sin()
        val casts = pa.casts.filter { it.action.spell == "undo-creation" }
        assertTrue("a terrain piece to burn: ${pa.casts.map { it.label }}", casts.isNotEmpty())
        rule.setContent { TcTheme { GameScreen(s, onExit = {}) } }
        fun tap(text: String) { rule.onAllNodesWithText(text, useUnmergedTree = true).onFirst().let { n -> runCatching { n.performScrollTo() }; n.performClick() }; rule.waitForIdle() }
        fun shown(tag: String) = rule.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        rule.waitUntil(30_000) { shown("hud-actionbar") }
        tap(Tr.t("ui.hud.act"))
        // the screen hears of a prompt just after the session has it, on the game's thread: wait for that, not for the session (it failed in CI)
        val heard = java.util.concurrent.atomic.AtomicReference<Prompt?>()
        val toScreen = s.listener!!
        s.listener = { p -> toScreen(p); heard.set(p) }
        // APP-182: the Praetor's own entry is the last (a point can follow it), then the piece to burn; with one ACTION the row is at ✔ at once
        val t = tc.engine.play.Targeting(tc.engine.play.TargetKind.CASTS, tc.engine.play.Targeting.entries(tc.engine.play.TargetKind.CASTS, pa, emptyList(), s.view, s.state.board))
        fun tapNth(tag: String, i: Int) { rule.onAllNodesWithTag(tag, useUnmergedTree = true)[i].let { n -> runCatching { n.performScrollTo() }; n.performClick() }; rule.waitForIdle() }
        tapNth("target.entry", t.entries.indexOfFirst { it.id == pa.active.id })
        val ways = t.pick(pa.active.id).ways
        val at = ways.indexOfFirst { it.cast?.action?.spell == "undo-creation" }
        if (ways.size > 1) tapNth("target.way", at)
        // the "-3 Sin Markers" pop ends by the system clock, which stands still here: step the frames by hand until that clock is past it
        rule.mainClock.autoAdvance = false
        rule.onAllNodesWithTag("target.ok", useUnmergedTree = true).onFirst().performClick()
        until("the next choice") { heard.get().let { it !== pa && it is Prompt.PickAction } }
        // draws the new prompt (the pop starts), then moves the system clock past it; more than the two steps that takes, as a pop that started late never ended (CI, 2026-12-27)
        repeat(6) {
            rule.mainClock.advanceTimeBy(500)
            org.robolectric.shadows.ShadowLooper.idleMainLooper(5, java.util.concurrent.TimeUnit.SECONDS)
        }
        rule.mainClock.advanceTimeBy(500)
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()   // and nothing else keeps the screen busy
        assertFalse("the target row is closed", shown("hud-targets"))
        assertTrue("the bar is back", shown("hud-actionbar"))
        val (x, y) = ways[at].cast!!.action.cmd.split(',').map { it.toInt() }
        assertTrue("the piece burns", s.state.board.ablaze(Pos(x, y)))
        assertEquals("3 Sin Markers paid", sinBefore - 3, sin())
    }
}
