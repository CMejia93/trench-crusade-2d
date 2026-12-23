package tc.app

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import tc.engine.play.Fx
import tc.engine.play.ModelView
import tc.engine.play.ViewState
import tc.engine.sim.Board
import tc.engine.sim.Motion
import tc.engine.sim.Pos
import tc.engine.sim.Status
import tc.engine.sim.Terrain

/** APP-194: the 2D map's camera goes along with a unit that moves, until the player's hand takes it. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-port")
class CameraFollowTest {
    @get:Rule val rule = createComposeRule()
    private val cam = CameraCtl()
    private val focus = FocusCtl()
    private var playing by mutableStateOf<Pair<Fx, Long>?>(null)

    @Before fun settings() { Settings.load(ApplicationProvider.getApplicationContext()) }

    /** The table zoomed in on its middle, (15, 15), in a square pane. */
    private fun start() {
        val board = Board(30, 30, List(900) { Terrain.OPEN })
        val view = ViewState(1, 4, "I", listOf(ModelView(1, 'A', "m1", true, Pos(20, 15), Status.ACTIVE, 0, 6, false, 10, atX = 20.5f, atY = 15.5f)), 0, 0, emptyList(), emptyList(), null)
        rule.mainClock.autoAdvance = false
        rule.setContent {
            BoardPane(board, view, emptyMap(), emptySet(), null, false, cam, Modifier.size(300.dp).testTag("map"), { _, _, _ -> },
                fx = playing?.first, fxStart = playing?.second, focus = focus)
        }
        run(100)
        repeat(4) { rule.runOnUiThread { cam.send("in") }; run(300) }
        assertEquals(15f, centre().x, 0.01f)
    }
    private fun run(ms: Long) { rule.mainClock.advanceTimeBy(ms); rule.waitForIdle() }
    private fun centre(): Offset = rule.runOnUiThread { focus.centre!!() }
    private fun play(id: Int, from: Int, to: Int, kind: String = "move", part: Boolean = false) {
        rule.runOnUiThread { playing = Fx(id, Motion.Travel(1, listOf(Pos(from, 15), Pos(to, 15)), kind, part = part), 2000, false, "") to uptimeMillis() }
        run(50)
    }
    private fun drag() = rule.onNodeWithTag("map").performTouchInput { down(center); moveBy(Offset(60f, 0f)); moveBy(Offset(40f, 0f)); up() }

    @Test fun theCameraGoesWithAMovingUnitAndStaysOnItAfterwards() {
        start()
        play(1, 10, 20)
        run(450)
        val early = centre()
        assertTrue("on the unit a quarter of the time in: $early", early.x in 11.5f..14f)
        assertEquals(15.5f, early.y, 0.1f)
        run(500)
        assertEquals("half way", 15.5f, centre().x, 0.6f)
        run(1200)
        assertEquals(20.5f, centre().x, 0.05f)
        rule.runOnUiThread { playing = null }
        run(300)
        assertEquals("the action is over", 20.5f, centre().x, 0.05f)
    }

    @Test fun aDragDuringAMoveKeepsTheCameraWhereItWasPut() {
        start()
        play(1, 10, 15, part = true)
        run(450)
        drag()
        run(50)
        val put = centre()
        run(1800)
        assertEquals("the hand has it", put, centre())
        // the next part of the same move leaves it there too; another move is followed again
        play(2, 15, 20)
        run(2200)
        assertEquals("still the same move", put, centre())
        play(3, 20, 12, "dash")
        run(2200)
        assertEquals("a new action", 12.5f, centre().x, 0.05f)
    }

    @Test fun nothingIsFollowedWithTheOptionOff() {
        start()
        val was = Settings.cameraFollow
        Settings.setCameraFollow(false)
        try {
            play(1, 10, 20)
            run(1000)
            assertEquals(15f, centre().x, 0.01f)
        } finally { Settings.setCameraFollow(was) }
    }
}
