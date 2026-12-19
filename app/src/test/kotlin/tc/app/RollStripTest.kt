package tc.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import tc.engine.play.HudPlacement
import tc.engine.play.ScreenRect
import tc.engine.play.ViewState
import tc.engine.sim.DiceStep
import tc.engine.sim.RollEvent
import tc.engine.sim.Tone

/** APP-94: the roll strip is drawn 20% larger, and the HUD places it by the size it is drawn at. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class RollStripTest {
    @get:Rule val rule = createComposeRule()

    private fun step(label: String) = DiceStep(label, listOf(3, 5, 2), listOf(true, true, false), 1, 0, 8, "HIT", Tone.GOOD)
    private fun roll(steps: Int) = RollEvent(1, 1, "Azeb shoots the Janissary", null, null, (0 until steps).map { step(if (it == 0) "HIT" else "INJURY") }, "DOWN", Tone.BAD)

    @Test @Config(qualifiers = "w800dp-h360dp-land") fun theStripIsDrawnAtTheSizeTheHudPlaces() {
        val e = roll(2)
        rule.setContent { TcTheme { Box(Modifier.width(HudLayout.STRIP_WIDTH).testTag("strip")) { RollStrip(e, ViewState.EMPTY) } } }
        val b = rule.onNodeWithTag("strip").getBoundsInRoot()
        assertEquals("220 dp and a fifth more", 264f, b.width.value, 1f)
        assertEquals("the height the HUD counts on", rollStripHeight(e).toFloat(), b.height.value, 4f)
        assertTrue("a fifth taller than the old 78 dp: ${b.height}", b.height.value > 78f * 1.15f)
    }

    @Test fun aLandscapePhoneStillHasRoomClearOfTheFightAndTheHud() {
        // 800 x 360 dp: the ☰ row, the camera bar and the action bar, and a fight in the middle of the free part
        val reserved = listOf(ScreenRect(6.0, 6.0, 300.0, 40.0), ScreenRect(620.0, 40.0, 794.0, 102.0), ScreenRect(6.0, 300.0, 600.0, 354.0))
        val fight = ScreenRect(340.0, 130.0, 460.0, 200.0)
        val a = HudPlacement.rollAnchor(800.0, 360.0, HudLayout.STRIP_WIDTH.value.toDouble(), rollStripHeight(roll(2)), fight, reserved, topY = 46.0, bottomY = 294.0)
        for (r in reserved + fight) assertFalse("${a.rect} over $r", a.rect.overlaps(r))
    }

    /** APP-130: "Tap to show the result" shows under the dice while they roll, and its line stays (blank) once they have landed. */
    @Test @Config(qualifiers = "w800dp-h360dp-land") fun theHintShowsWhileTheDiceRollOnly() {
        val e = roll(1)
        val rolling = DiceClock(android.os.SystemClock.uptimeMillis(), tc.engine.play.FxTiming.sequence(listOf(tc.engine.play.RollSpan(1, List(10) { 12 })), 1.0).single())
        var clock by androidx.compose.runtime.mutableStateOf<DiceClock?>(rolling)
        tc.engine.i18n.Tr.with(tc.engine.i18n.Lang.EN) {
            rule.mainClock.autoAdvance = false   // the dice's clock follows the frame clock: hold it at the start
            rule.setContent { TcTheme { Box(Modifier.width(HudLayout.STRIP_WIDTH)) { RollStrip(e, ViewState.EMPTY, clock = clock) } } }
            rule.mainClock.advanceTimeByFrame()
            assertEquals(1, rule.onAllNodesWithText(tc.engine.i18n.Tr.t("ui.dice.tapToSkip")).fetchSemanticsNodes().size)
            val h = rule.onNodeWithTag("dice.hint").getBoundsInRoot().height.value
            clock = DiceClock(0, tc.engine.play.RollBeat(1, emptyList(), 0))
            rule.mainClock.advanceTimeByFrame(); rule.mainClock.advanceTimeByFrame()
            assertEquals(0, rule.onAllNodesWithText(tc.engine.i18n.Tr.t("ui.dice.tapToSkip")).fetchSemanticsNodes().size)
            assertEquals("its line is kept so the strip does not jump", h, rule.onNodeWithTag("dice.hint").getBoundsInRoot().height.value, 0.5f)
        }
    }
}
