package tc.app

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onFirst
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
import tc.engine.play.InteractiveSession
import tc.engine.play.Prompt
import tc.engine.sim.Scenario
import tc.engine.sim.Warband

/**
 * APP-139 (docs/plans/2026-12-18-app-130-dice-colours-and-hud-panels.md): the tactical HUD has no game panel. Every prompt has a route
 * (the action bar, the board, the prompt sheet, the target row, or nothing to answer), Act opens the target row at the bottom (APP-182), and Black Heart (♥) and the
 * Blessing Markers set aside (✦ +n) are buttons of the action bar.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HudRouteTest {
    @get:Rule val rule = createComposeRule()
    private var session: InteractiveSession? = null

    @Before fun settings() { Settings.load(ApplicationProvider.getApplicationContext()) }
    @After fun stop() { session?.stop() }

    /** One instance of every kind of prompt: the objects as they are, the classes allocated empty (the route only looks at the kind). */
    private fun everyPrompt(): List<Prompt> {
        val unsafe = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)
        val allocate = unsafe.javaClass.getMethod("allocateInstance", Class::class.java)
        return Prompt::class.java.classes.filter { Prompt::class.java.isAssignableFrom(it) && !it.isInterface }.map { c ->
            (c.declaredFields.firstOrNull { it.name == "INSTANCE" }?.get(null) ?: allocate.invoke(unsafe, c)) as Prompt
        }
    }

    @Test fun everyPromptHasARouteAndNoneNeedsTheGamePanel() {
        val all = everyPrompt()
        assertTrue("every kind of prompt found: ${all.size}", all.size >= 45)
        val routes = all.associate { it.javaClass.simpleName to hudRoute(it) }
        assertEquals(HudRoute.BAR, routes["PickAction"])
        assertEquals(HudRoute.BOARD, routes["PickModel"])
        assertEquals(HudRoute.NONE, routes["Starting"]); assertEquals(HudRoute.NONE, routes["Watching"])
        // the game panel alone answered these before APP-139: the prompt sheet does now
        assertEquals(HudRoute.SHEET, routes["GameOver"]); assertEquals(HudRoute.SHEET, routes["Failed"])
        assertEquals(HudRoute.ROW, routes["Deploy"])   // APP-96: the deployment row
        val answered = setOf("PickAction", "PickModel", "Starting", "Watching", "Deploy", "StrayShot", "AutomaticTarget")
        assertEquals(listOf(HudRoute.TARGETS, HudRoute.TARGETS), listOf(routes["StrayShot"], routes["AutomaticTarget"]))   // APP-182: they ask only for a target
        assertTrue("every other prompt opens in the prompt sheet: $routes", routes.filterKeys { it !in answered }.values.all { it == HudRoute.SHEET })
        assertTrue(all.all { it.inSheet() == (hudRoute(it) == HudRoute.SHEET) })
    }

    @Test fun blessingStepsUpAndWrapsToNone() {
        assertEquals(listOf(1, 2, 0), generateSequence(0) { nextBless(it, 2) }.drop(1).take(3).toList())
        assertEquals(0, nextBless(0, 0))
        // at most 6 set aside, as the game panel's row offered
        assertEquals(0, nextBless(BLESS_STEP_MAX, 9))
        assertEquals(BLESS_STEP_MAX, nextBless(BLESS_STEP_MAX - 1, 9))
    }

    /**
     * [seed]: on the 36" table (SCENARIOS-5) the AI can shoot before your first pick; seed 2 leaves both of your models up and you
     * choosing first (seed 7 has the AI take a Yeoman out, so the PickModel prompt is skipped).
     */
    private fun start(you: List<String>, seed: Long = 7L): Prompt.PickAction {
        Settings.setHudLayout(true)
        val s = InteractiveSession(Holder.data, Warband("You", you), Warband("AI", listOf("yuzbasi", "janissary")), Scenario.I, seed, 0, manualDeploy = false)
        s.pace = 0.0; s.endPauseMs = 0
        session = s
        s.start()
        val end = System.currentTimeMillis() + 10_000
        while (s.prompt !is Prompt.PickModel && System.currentTimeMillis() < end) Thread.sleep(20)
        s.chooseModel((s.prompt as Prompt.PickModel).candidates.first())
        while (s.prompt !is Prompt.PickAction && System.currentTimeMillis() < end) Thread.sleep(20)
        val pa = s.prompt as Prompt.PickAction
        rule.setContent { TcTheme { GameScreen(s, onExit = {}) } }
        rule.waitUntil(30_000) { rule.onAllNodesWithTag("hud-actionbar", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        rule.waitForIdle()
        return pa
    }

    private fun shown(tag: String) = rule.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    @Test @Config(qualifiers = "w360dp-h800dp-port") fun actOpensTheTargetRowAndCancelClosesIt() {
        // on the Crossroads (SCENARIOS-21) the zone parapet keeps the AI from shooting first, so no friend bleeds and the War Prophet's
        // Laying on of Hands has no target; the Trench Cleric's God is With Us always has one (itself)
        val pa = start(listOf("trench-cleric", "yeoman"), seed = 2L)
        assertTrue("the Trench Cleric has an ACTION to take: ${pa.casts}", pa.casts.isNotEmpty())
        rule.onAllNodesWithText(Tr.t("ui.hud.act"), useUnmergedTree = true).onFirst().performClick()
        rule.waitForIdle()
        assertTrue("the target row is open", shown("hud-targets"))
        assertFalse("in the bar's place", shown("hud-actionbar"))
        rule.onAllNodesWithTag("target.cancel", useUnmergedTree = true).onFirst().performClick()
        rule.waitForIdle()
        assertFalse("closed", shown("hud-targets"))
        assertTrue("and the bar is back", shown("hud-actionbar"))
    }

    @Test fun blackHeartIsABarButtonForAModelThatCanCastIt() {
        val pa = start(listOf("praetor+black-heart", "hell-knight", "yoke-fiend"))
        val s = session!!
        assertTrue("the Praetor can cast Black Heart: ${pa.blackHeartSin}", pa.blackHeartSin > 0)
        val ids = barButtons(pa, MoveCtl.OFF, false, true, null, boosts = RollBoosts(pa.blackHeartSin, false, 0, 0)).map { it.id }
        assertTrue("♥ on the bar, and no ✦ with no markers: $ids", "heart" in ids && "bless" !in ids)
        assertFalse(s.blackHeartNext)
        // the armed Black Heart's icon on the model keeps animating, so the clock is stepped by hand from here (the screen is never idle)
        rule.mainClock.autoAdvance = false
        rule.onAllNodesWithText(Tr.t("ui.hud.heart"), useUnmergedTree = true).onFirst().performClick()
        rule.mainClock.advanceTimeBy(500)
        assertTrue("♥ arms Black Heart for the next Success Roll", s.blackHeartNext)
        rule.onAllNodesWithText(Tr.t("ui.hud.heart"), useUnmergedTree = true).onFirst().performClick()
        rule.mainClock.advanceTimeBy(500)
        assertFalse("and a second tap takes it back", s.blackHeartNext)
    }

    @Test fun blessingIsABarButtonOnlyWithMarkers() {
        val pa = start(listOf("lieutenant", "yeoman"), seed = 1L)   // SCENARIOS-12: on the 40" table seed 2 has the AI take a model out before your first pick
        assertTrue("no ♥ without Black Heart", barButtons(pa, MoveCtl.OFF, false, true, null).none { it.id == "heart" || it.id == "bless" })
        val with = barButtons(pa, MoveCtl.OFF, false, true, null, boosts = RollBoosts(blessMax = 2, blessNext = 1))
        val b = with.single { it.id == "bless" }
        assertEquals("+1", b.label); assertTrue(b.selected); assertTrue(b.desc!!.isNotEmpty())
        assertEquals("before the switch and End", listOf("bless", "end"), with.map { it.id }.takeLast(2))
    }
}
