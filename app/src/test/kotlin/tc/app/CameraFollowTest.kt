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
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.MouseButton
import androidx.compose.ui.test.performMouseInput
import org.junit.Assert.assertFalse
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

/** APP-194, APP-237: the 2D map's camera stays on the model it is locked on, also while that walks, until ⤢ or ⟲ frees it. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-port")
@OptIn(ExperimentalTestApi::class)
class CameraFollowTest {
    @get:Rule val rule = createComposeRule()
    private val cam = CameraCtl()
    private val focus = FocusCtl()
    private var playing by mutableStateOf<Pair<Fx, Long>?>(null)
    private var lock by mutableStateOf<Int?>(null)
    /** Where the model stands on the table. */
    private var spot by mutableStateOf(Offset(20.5f, 15.5f))

    @Before fun settings() { Settings.load(ApplicationProvider.getApplicationContext()) }

    /** The table zoomed in on its middle, (15, 15), in a square pane. */
    private fun start() {
        val board = Board(30, 30, List(900) { Terrain.OPEN })
        rule.mainClock.autoAdvance = false
        rule.setContent {
            val view = ViewState(1, 4, "I", listOf(ModelView(1, 'A', "m1", true, Pos(spot.x.toInt(), spot.y.toInt()), Status.ACTIVE, 0, 6, false, 10, atX = spot.x, atY = spot.y)), 0, 0, emptyList(), emptyList(), null)
            cam.locked = lock != null
            BoardPane(board, view, emptyMap(), emptySet(), null, cam, Modifier.size(300.dp).testTag("map"), { _, _, _ -> },
                fx = playing?.first, fxStart = playing?.second, focus = focus, lock = lock.takeUnless { cam.freed })
        }
        run(100)
        repeat(4) { zoom("in") }
        assertEquals(15f, centre().x, 0.01f)
    }
    /** Idle first: under Robolectric a state written here reaches the composition only then, and with nothing else moving [ms] would pass before it. */
    private fun run(ms: Long) { rule.waitForIdle(); rule.mainClock.advanceTimeBy(ms); rule.waitForIdle() }
    private fun centre(): Offset = rule.runOnUiThread { focus.centre!!() }
    /** TEST-25: waits for the camera to be where the test expects it, then asserts exactly that. */
    private fun arrive(want: Offset, what: String = "the camera", off: Float = 0f) {
        rule.until(what, { centre() }) { (centre() - want).getDistance() <= off }
        assertTrue("$what: ${centre()}", (centre() - want).getDistance() <= off)
    }
    /** Sends [command] and waits for the zoom to change (else the next command could replace one not read yet). */
    private fun zoom(command: String) {
        val was = cell()
        rule.runOnUiThread { cam.send(command) }
        rule.until("zoom $command", { cell() }) { cell() != was }
        run(300)
    }
    private fun play(id: Int, from: Int, to: Int, kind: String = "move", part: Boolean = false) {
        rule.runOnUiThread { if (Settings.cameraFollow) lock = 1; playing = Fx(id, Motion.Travel(1, listOf(Pos(from, 15), Pos(to, 15)), kind, part = part), 2000, false, "") to uptimeMillis() }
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
        rule.until("at the end of the walk", { centre() }) { kotlin.math.abs(centre().x - 20.5f) <= 0.05f }
        assertEquals(20.5f, centre().x, 0.05f)
        rule.runOnUiThread { playing = null }
        run(300)
        assertEquals("the action is over", 20.5f, centre().x, 0.05f)
    }

    private fun lockOn(x: Float, y: Float) { rule.runOnUiThread { spot = Offset(x, y); lock = 1 }; arrive(Offset(x, y), "on the model") }
    private fun pinch() = rule.onNodeWithTag("map").performTouchInput {
        val c = center + Offset(30f, 30f)
        down(0, c - Offset(20f, 0f)); down(1, c + Offset(20f, 0f))
        for (d in listOf(30f, 40f, 50f)) { updatePointerTo(0, c - Offset(d, 0f)); updatePointerTo(1, c + Offset(d, 0f)); move() }
        up(0); up(1)
    }
    /** How wide a cell shows, in pixels. */
    private fun cell(): Float = rule.runOnUiThread { focus.spot!!(Pos(11, 11))!!.first - focus.spot!!(Pos(10, 11))!!.first }

    /** APP-279: a pick brings the camera to the unit once: closer from the whole field, at your zoom from closer; a drag afterwards stays. */
    @Test fun aPickBringsTheCameraToTheUnitOnce() {
        start()
        val m = ModelView(1, 'A', "m1", true, Pos(20, 15), Status.ACTIVE, 0, 6, false, 10, atX = 20.5f, atY = 15.5f)
        zoom("fit")
        val whole = cell()
        rule.runOnUiThread { cam.pick(m) }
        arrive(spot, "on the unit", 0.01f)
        run(400)
        assertTrue("closer: $whole, ${cell()}", cell() > whole * 1.5f)
        zoom("in")
        val close = cell()
        drag(); run(100)
        assertTrue("away: ${centre()}", (centre() - spot).getDistance() > 0.5f)
        rule.runOnUiThread { cam.pick(m) }
        arrive(spot, "back on the unit", 0.01f)
        run(400)
        assertEquals("your zoom", close, cell(), 0.5f)
        drag(); run(100)
        val left = centre()
        assertTrue("a drag pans: $left", (left - spot).getDistance() > 0.5f)
        run(600)
        assertEquals("and it stays", left, centre())
    }

    /** APP-237: a drag leaves the camera on the model, before its move, during it and after it. */
    @Test fun aDragDoesNotTakeTheCameraFromALockedModel() {
        start()
        lockOn(10.5f, 15.5f)
        drag(); run(300)
        assertEquals("a drag does not pan", Offset(10.5f, 15.5f), centre())
        rule.runOnUiThread { spot = Offset(20.5f, 15.5f) }
        play(1, 10, 20)
        run(400)
        assertTrue("it sets off with the unit: ${centre()}", centre().x in 11f..14f)
        drag()
        rule.until("and arrives with it", { centre() }) { kotlin.math.abs(centre().x - 20.5f) <= 0.05f }
        assertEquals("and arrives with it", 20.5f, centre().x, 0.05f)
        rule.runOnUiThread { playing = null }
        run(300)
        assertEquals(20.5f, centre().x, 0.05f)
    }

    /** APP-237: a pinch away from the middle, and + and −, zoom about the model; so does a framing that needs more room. */
    @Test fun aZoomKeepsTheLockedModelInTheMiddle() {
        start()
        zoom("out")
        lockOn(8.5f, 9.5f)
        val was = cell()
        pinch()
        rule.until("closer", { cell() }) { cell() > was * 1.2f }
        assertEquals(Offset(8.5f, 9.5f), centre())
        zoom("out")
        assertEquals(Offset(8.5f, 9.5f), centre())
        rule.runOnUiThread { cam.centre(20f, 20f) }; run(400)
        assertEquals("another model's tap leaves it", Offset(8.5f, 9.5f), centre())
    }

    /** APP-237: a model in the table's corner is in the middle too; when the lock ends the view goes back inside the table. */
    @Test fun aModelInACornerIsInTheMiddle() {
        start()
        lockOn(0.5f, 29.5f)
        rule.runOnUiThread { lock = null }
        rule.until("inside again", { centre() }) { centre().let { it.x > 3f && it.y < 27f } }
        val c = centre()
        assertTrue("inside again: $c", c.x > 3f && c.y < 27f)
    }

    /** APP-237: ⤢ shows the whole field and frees the camera; ⤢ again, or the next pick or step (which clears [CameraCtl.freed]), locks it. */
    @Test fun theWholeFieldFreesTheCamera() {
        start()
        lockOn(5.5f, 5.5f)
        rule.runOnUiThread { cam.send("fit") }
        arrive(Offset(15f, 15f), "the whole field")
        zoom("in")
        zoom("in")
        drag()
        rule.until("a drag pans", { centre() }) { centre().x < 14f }
        rule.runOnUiThread { cam.send("fit") }
        arrive(Offset(5.5f, 5.5f), "back on the model")
        rule.runOnUiThread { cam.send("reset") }
        arrive(Offset(15f, 15f), "reset")
        rule.runOnUiThread { cam.freed = false }
        arrive(Offset(5.5f, 5.5f), "the next step")
    }

    /** APP-237: from the whole field the camera also comes closer. */
    @Test fun aLockFromTheWholeFieldComesCloser() {
        start()
        rule.runOnUiThread { cam.send("fit") }
        arrive(Offset(15f, 15f), "the whole field")
        run(300)
        val was = cell()
        lockOn(5.5f, 5.5f)
        rule.until("closer: $was", { cell() }) { cell() > was * 1.5f }
        assertEquals(Offset(5.5f, 5.5f), centre())
    }

    /** APP-275: W A S D held go on until they are let go; on a locked unit they free the camera first, as a right drag does, and a left drag does not. */
    @Test fun heldKeysMoveTheViewAndFreeALock() {
        start()
        rule.runOnUiThread { cam.held.go(Key.D) }
        run(500)
        val on = centre().x
        assertTrue("to the right: $on", on > 16f)
        run(200); assertTrue("and on", centre().x > on)
        rule.runOnUiThread { cam.held.release(Key.D) }; run(50)
        val stopped = centre(); run(500)
        assertEquals("until it is let go", stopped, centre())
        lockOn(10.5f, 15.5f)
        drag(); run(300)
        assertFalse("a finger leaves the lock", cam.freed)
        rule.runOnUiThread { cam.held.go(Key.W) }
        rule.until("the key frees it and moves on", { centre() }) { cam.freed && centre().y < 14.5f }
        rule.runOnUiThread { cam.held.clear(); cam.freed = false }
        arrive(Offset(10.5f, 15.5f), "locked again")
        rule.onNodeWithTag("map").performMouseInput { moveTo(center); press(MouseButton.Secondary); moveBy(Offset(0f, 20f)); moveBy(Offset(0f, 40f)); moveBy(Offset(0f, 40f)); release(MouseButton.Secondary) }
        rule.until("and so does a right drag", { centre() }) { cam.freed }
    }

    /** APP-275: the time counts, not the frames: a second is half the pane at 30 and at 60 a second, and a gap is no jump. */
    @Test fun aHeldKeyGoesByTime() {
        fun second(fps: Int) = (1..fps).sumOf { heldShare(1_000_000_000L / fps).toDouble() }
        assertEquals(0.5, second(30), 1e-4); assertEquals(second(30), second(60), 1e-4)
        assertTrue(heldShare(5_000_000_000L) < 0.2f)
    }

    /** APP-275: ten small steps of a trackpad zoom as one notch; one event is never more than two. */
    @Test fun theWheelZoomsByHowFarItTurned() {
        assertEquals(wheelZoom(1f), (1..10).fold(1f) { z, _ -> z * wheelZoom(0.1f) }, 1e-4f)
        assertTrue(wheelZoom(1f) < 1f && wheelZoom(-1f) > 1f)
        assertEquals(wheelZoom(2f), wheelZoom(50f), 0f)
        assertEquals("a pinch's steps are smaller", wheelZoom(1f), wheelZoom(0.1f, pinch = true), 1e-4f)
    }

    /** APP-275: a tip stands under its button, or over it at the bottom edge, inside the window and never on the button. */
    @Test fun aTipNeverCoversItsButton() {
        val win = IntSize(400, 300); val tip = IntSize(120, 30)
        for (b in listOf(IntRect(10, 10, 50, 50), IntRect(360, 100, 395, 140), IntRect(350, 255, 390, 295))) {
            val at = BesideIt(4).calculatePosition(b, win, LayoutDirection.Ltr, tip)
            val r = IntRect(at, tip)
            assertFalse("$r on $b", r.overlaps(b)); assertTrue("$r", r.left >= 0 && r.right <= win.width && r.top >= 0 && r.bottom <= win.height)
        }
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
