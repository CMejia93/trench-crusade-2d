package tc.app

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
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
 * APP-48 (docs/plans/2026-12-13-app-48-hud-camera-controls.md): in the tactical HUD the camera controls sit together at the upper left, and
 * no two of the ☰ row, camera bar, calculation bars, roster rail, target card, action bar and roll card overlap, at 800 × 360 dp
 * (landscape phone) and 360 × 800 dp (portrait). The target card is only up while an attack is armed, so its room is checked on the numbers
 * the rail is sized from.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class HudLayoutTest {
    @get:Rule val rule = createComposeRule()
    private var session: InteractiveSession? = null

    @Before fun settings() { Settings.load(ApplicationProvider.getApplicationContext()) }
    @After fun stop() { session?.stop() }

    private val tags = listOf("hud-top", "hud-camera", "hud-calc", "hud-rail", "hud-card", "hud-actionbar", "hud-roll", "hud-prompt", "hud-activate")

    /** The HUD pieces on screen now, by tag, with their bounds in the root; empty boxes (a calculation column with no bars) are left out. */
    private fun boxes(): Map<String, Rect> = tags.mapNotNull { t ->
        rule.onAllNodesWithTag(t, useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()?.boundsInRoot
            ?.takeIf { it.width > 0f && it.height > 0f }?.let { t to it }
    }.toMap()

    private fun checkNoOverlap(deploying: Boolean = false) {
        Settings.setHudLayout(true)
        val s = InteractiveSession(Holder.data, Warband("You", listOf("lieutenant", "yeoman", "yeoman", "yeoman")), Warband("AI", listOf("yuzbasi", "janissary")),
            Scenario.I, 7L, 0, manualDeploy = deploying)
        s.pace = 0.0; s.endPauseMs = 0
        session = s
        s.start()
        if (deploying) { val end = System.currentTimeMillis() + 10_000; while (s.prompt !is tc.engine.play.Prompt.Deploy && System.currentTimeMillis() < end) Thread.sleep(20) }
        rule.setContent { TcTheme { GameScreen(s, onExit = {}) } }
        rule.waitForIdle()
        val b = boxes()
        assertTrue("the ☰ row and the camera bar are on screen: $b", "hud-top" in b && "hud-camera" in b)
        assertEquals("the prompt sheet shows for a choice (here: deployment) and only then", deploying, "hud-prompt" in b)
        val top = b.getValue("hud-top"); val camera = b.getValue("hud-camera")
        // the camera bar is at the upper left, right under the ☰ row
        assertTrue("camera bar under the ☰ row: $camera vs $top", camera.top >= top.bottom && camera.left < top.right)
        val keys = b.keys.toList()
        for (i in keys.indices) for (j in i + 1 until keys.size) {
            val r1 = b.getValue(keys[i]); val r2 = b.getValue(keys[j])
            assertTrue("${keys[i]} $r1 overlaps ${keys[j]} $r2", !r1.overlaps(r2))
        }
    }

    @Test @Config(qualifiers = "w800dp-h360dp-land") fun landscapePhoneHasNoOverlaps() = checkNoOverlap()

    @Test @Config(qualifiers = "w360dp-h800dp-port") fun portraitPhoneHasNoOverlaps() = checkNoOverlap()

    // APP-28 H4: the prompt sheet, with a full warband on the rail
    @Test @Config(qualifiers = "w800dp-h360dp-land") fun landscapePromptSheetHasNoOverlaps() = checkNoOverlap(deploying = true)

    @Test @Config(qualifiers = "w360dp-h800dp-port") fun portraitPromptSheetHasNoOverlaps() = checkNoOverlap(deploying = true)

    @Test fun everyChoiceOpensInThePromptSheetExceptTheBarTheRailAndTheEnd() {
        assertTrue(listOf(tc.engine.play.Prompt.Starting, tc.engine.play.Prompt.Watching, tc.engine.play.Prompt.GameOver("over"), tc.engine.play.Prompt.PickModel(emptyList())).none { it.inSheet() })
        assertTrue(listOf(tc.engine.play.Prompt.GoFirst(0, 1, 2, 3), tc.engine.play.Prompt.SoundRetreat(0), tc.engine.play.Prompt.RapidRedeploy(0), tc.engine.play.Prompt.Deploy(emptyList(), emptyMap())).all { it.inSheet() })
    }

    @Test fun railStopsAboveTheTargetCard() {
        // 360 dp high, a 130 dp card 52 dp up: the card's top is at 178; the rail runs from 46 to at most 172
        val rail = HudLayout.railMaxHeight(360.dp, 130.dp)
        assertEquals(126f, rail.value, 0.01f)
        assertTrue(HudLayout.RAIL_TOP + rail + 6.dp <= 360.dp - HudLayout.CARD_BOTTOM - 130.dp)
        // no card: the rail may run to 6 dp above the bottom edge
        assertEquals(308f, HudLayout.railMaxHeight(360.dp, null).value, 0.01f)
        // APP-28 H4: above the prompt sheet (42% of 360 = 151.2 dp, 6 dp up, 6 dp of air)
        assertEquals(150.8f, HudLayout.railMaxHeight(360.dp, null, HudLayout.promptHeight(true, 360.dp) + 12.dp).value, 0.01f)
        // a card taller than the screen leaves the rail one token high, never negative
        assertEquals(40f, HudLayout.railMaxHeight(360.dp, 400.dp).value, 0.01f)
    }

    @Test fun cameraBarMovesBesideOrUnderTheDrawer() {
        assertEquals(6.dp to HudLayout.CAMERA_TOP, HudLayout.cameraOffset(drawer = false, wide = true, screenHeight = 360.dp, drawerWidth = 224.dp))
        assertEquals(230.dp to HudLayout.CAMERA_TOP, HudLayout.cameraOffset(drawer = true, wide = true, screenHeight = 360.dp, drawerWidth = 224.dp))
        // portrait: the drawer takes 55% of the height under the top row (40 + 0.55 × 760 = 458), the bar starts 6 dp below it
        val (x, y) = HudLayout.cameraOffset(drawer = true, wide = false, screenHeight = 800.dp, drawerWidth = 224.dp)
        assertEquals(6f, x.value, 0.01f); assertEquals(464f, y.value, 0.01f)
    }
}
