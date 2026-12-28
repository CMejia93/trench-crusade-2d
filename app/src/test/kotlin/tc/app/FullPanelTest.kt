package tc.app

import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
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
import tc.engine.play.Prompt
import tc.engine.roster.Rosters
import tc.engine.roster.Templates
import tc.engine.roster.Variants
import tc.engine.sim.Scenario
import tc.engine.sim.Status
import tc.engine.sim.Warband

/** APP-255 (docs/plans/2026-12-27-app-254-255-landscape-and-full-screen-panels.md): a unit's full status, the roll history and the two warbands over most of the screen. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-port")
class FullPanelTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private var session: InteractiveSession? = null
    private val panels = listOf("hud-sheet", "hud-history", "hud-forces")

    @Before fun settings() { Settings.load(ApplicationProvider.getApplicationContext()); Settings.setHudLayout(true) }
    @After fun stop() { session?.stop(); Settings.setLanguage("auto") }

    private fun nodes(tag: String) = rule.onAllNodesWithTag(tag, useUnmergedTree = true)
    private fun box(tag: String): Rect? = nodes(tag).fetchSemanticsNodes().firstOrNull()?.boundsInRoot?.takeIf { it.width > 0f && it.height > 0f }
    private fun shown(tag: String) = box(tag) != null
    private fun settle() { rule.mainClock.advanceTimeBy(600); rule.waitForIdle() }
    private fun press(tag: String) { nodes(tag)[0].performClick(); settle() }

    private fun session(mine: Warband = Warband("You", listOf("lieutenant", "yeoman", "yeoman", "yeoman")), theirs: Warband = Warband("AI", listOf("yuzbasi", "janissary"))): InteractiveSession {
        val s = InteractiveSession(Holder.data, mine, theirs, Scenario.I, 18L, 0, manualDeploy = false)
        s.pace = 0.0; s.endPauseMs = 0; session = s
        s.start()
        val end = System.currentTimeMillis() + 20_000
        while (s.prompt !is Prompt.PickModel && System.currentTimeMillis() < end) Thread.sleep(20)
        assertTrue("your first choice: ${s.prompt.javaClass.simpleName}", s.prompt is Prompt.PickModel)
        return s
    }
    private fun show(s: InteractiveSession) {
        rule.setContent { TcTheme { GameScreen(s, onExit = {}, keep = ScreenKeep().apply { hd = false }) } }
        rule.waitUntil(30_000) { shown("hud-stats") }; settle()
    }

    private fun checkPanels() {
        show(session())
        val root = box("game.root")!!; val dp = rule.density.density
        assertEquals("no handle", 0, nodes("hud-handle").fetchSemanticsNodes().size)
        val top = box("hud-top")!!; val dice = box("hud-dice")!!
        assertTrue("🎲 is whole in the row: $dice in $top", dice.left >= top.left && dice.right <= top.right && dice.width >= 28 * dp)
        assertFalse("and clear of the camera's buttons", top.overlaps(box("hud-camera")!!))
        val open = mapOf("hud-sheet" to "stats.full", "hud-history" to "hud-dice", "hud-forces" to "score.mine")
        for ((panel, by) in open) {
            fun opened() {
                press(by)
                assertEquals("only $panel", listOf(panel), panels.filter { shown(it) })
                val at = box(panel)!!
                assertTrue("$panel covers most of the screen: $at of $root", at.width * at.height >= root.width * root.height * 0.8f)
                assertFalse("its ✕ is clear of it", at.overlaps(box("full.close")!!))
            }
            fun closed(how: String) { settle(); assertTrue("$how closes $panel", panels.none { shown(it) } && !shown("full.close")) }
            opened()
            assertTrue("✕ stands where ☰ is", box("full.close")!!.let { it.left == top.left && it.top == top.top })
            press("full.close"); closed("✕")
            opened(); val at = box(panel)!!
            rule.onNodeWithTag(panel, useUnmergedTree = true).performTouchInput { click(Offset(width / 2f, 3f)) }; settle()
            assertTrue("a tap inside leaves it", shown(panel))
            rule.onNodeWithTag("game.root").performTouchInput { click(if (root.height > root.width) Offset(root.width / 2, at.top / 2) else Offset(at.left / 2, root.height * 0.7f)) }
            closed("a tap outside")
            opened(); rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }; closed("Back")
        }
        // a kind's full status goes back to the warbands
        press("score.mine"); nodes("force.kind")[0].performScrollTo(); press("force.kind")
        assertEquals(listOf("hud-sheet"), panels.filter { shown(it) })
        press("full.close"); assertEquals(listOf("hud-forces"), panels.filter { shown(it) })
    }
    @Test fun panelsAt360x640() = checkPanels()
    @Test @Config(qualifiers = "w640dp-h360dp-land") fun panelsAt640x360() = checkPanels()

    /** On the wide PC window the lists stay: no 🎲, and a kind's status opens in the list at the left with the warbands still there. */
    @Test @Config(qualifiers = "w1280dp-h800dp-land") fun thePcWindowKeepsItsLists() {
        val s = session()
        rule.setContent { TcTheme { GameScreen(s, onExit = {}, keep = ScreenKeep().apply { hd = false }) } }
        rule.waitUntil(30_000) { shown("hud-score") }; settle()
        assertFalse(shown("hud-dice")); assertTrue(shown("pc.history"))
        press("score.mine"); press("force.kind")
        assertEquals(listOf("hud-forces"), panels.filter { shown(it) })
        press("full.close"); assertTrue(panels.none { shown(it) })
    }

    /** The counts are the state's, Down told apart from Out of Action, and a tap opens a model still in the game. */
    @Test fun theCountsAgreeWithTheState() {
        val s = session()
        val yeomen = s.state.models.filter { it.side == 0 && it.def.id == "yeoman" }
        yeomen[0].status = Status.OUT; yeomen[1].status = Status.DOWN
        val v = s.view.let { v -> v.copy(models = v.models.map { m -> m.copy(status = s.state.models.first { it.id == m.id }.status) }) }; val mine = forceKinds(v.models.filter { it.mine })
        assertEquals(listOf(1 to 1, 2 to 3), mine.map { it.left to it.total })
        assertEquals(listOf(0 to 0, 1 to 1), mine.map { it.down to it.out })
        assertEquals("one on its feet", yeomen[2].id, mine[1].opens.id)
        assertEquals("as the scoreboard counts them", forceCounts(v).first, mine.sumOf { it.left })
        // named by their player: the entry's name for the kind
        val named = v.models.filter { it.mine && it.modelId == "yeoman" }.mapIndexed { i, m -> m.copy(name = "N$i", entryName = "Yeoman") }
        assertEquals("Yeoman", forceKinds(named).single().name)
    }

    /** Both cards in Spanish, with the faction and variant of a ready-made warband: every text is inside its card and one under the other. */
    private fun checkSpanish() {
        Settings.setLanguage("es")
        val built = Templates.all(Holder.data).map { it.roster() }.filter { it.variant != null }.maxByOrNull { variantShort(Variants.byId(it.variant)!!).length }!!
        val s = session(theirs = Rosters.warband(Holder.data, built, built.name))
        show(s); press("score.mine")
        val what = nodes("force.what").fetchSemanticsNodes()
        val text = what.last().config[androidx.compose.ui.semantics.SemanticsProperties.Text].joinToString("") { it.text }
        assertTrue("the variant's name: $text", variantShort(Variants.byId(built.variant)!!) in text)
        for (side in listOf("force.mine", "force.theirs")) {
            val card = box(side) ?: rule.onNodeWithTag(side, useUnmergedTree = true).performScrollTo().let { settle(); box(side)!! }
            assertTrue("$card is in the panel", card.left >= box("hud-forces")!!.left && card.right <= box("hud-forces")!!.right)
        }
        for (n in nodes("force.totals").fetchSemanticsNodes()) for (c in n.children) assertTrue("${c.boundsInRoot} in ${n.boundsInRoot}", c.size.width <= n.size.width)
    }
    @Test fun spanishFitsAt360x640() = checkSpanish()
    @Test @Config(qualifiers = "w640dp-h360dp-land") fun spanishFitsAt640x360() = checkSpanish()
}
