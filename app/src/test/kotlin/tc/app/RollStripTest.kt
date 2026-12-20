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
import androidx.compose.ui.unit.dp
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

    /** APP-131: the strip is always at the top centre: level with the ☰ row when it fits between it and the camera bar, else under both. */
    @Test fun theStripIsAtTheTopCentre() {
        val w = HudLayout.STRIP_WIDTH
        assertEquals("landscape: beside the rows", 4f, HudLayout.rollTop(800.dp, w, 120.dp, 40.dp, 700.dp, 44.dp).value, 0.01f)
        val under = HudLayout.rollTop(360.dp, w, 120.dp, 40.dp, 300.dp, 44.dp)
        assertTrue("portrait: under the ☰ row and the camera bar: $under", under >= 44.dp + 4.dp)
        assertEquals("unmeasured pieces count as their own sizes", HudLayout.rollTop(360.dp, w, null, null, null, null), HudLayout.rollTop(360.dp, w, (-1).dp, (-1).dp, (-1).dp, (-1).dp))
    }

    /** APP-164: in portrait the strip is never beside the ☰ row and the camera bar, whatever fits between them: always under them and the counter, the screen's width. */
    @Test fun inPortraitTheStripIsAlwaysUnderTheTopButtonsAndFullWidth() {
        for (screenW in listOf(360.dp, 411.dp, 480.dp)) {
            // a ☰ row so short and a camera bar so far right that APP-131's rule would put the strip beside them
            val beside = HudLayout.rollTop(screenW, HudLayout.STRIP_WIDTH, 40.dp, 36.dp, screenW - 40.dp, 44.dp)
            val portrait = HudLayout.rollTop(screenW, HudLayout.rollWidth(screenW, true, false), 40.dp, 36.dp, screenW - 40.dp, 44.dp, portrait = true)
            assertEquals("landscape rule unchanged", 4f, beside.value, 0.01f)
            assertEquals("portrait: under both", 44f + 4f, portrait.value, 0.01f)
            assertEquals("the screen's width less 6 dp a side", (screenW - 12.dp).value, HudLayout.rollWidth(screenW, true, false).value, 0.01f)
            assertEquals("the pinned card too", HudLayout.rollWidth(screenW, true, false), HudLayout.rollWidth(screenW, true, true))
        }
        // a counter under the buttons pushes the strip under it
        assertEquals(90f + 4f, HudLayout.rollTop(411.dp, 399.dp, 40.dp, 36.dp, 360.dp, 44.dp, portrait = true, counterBottom = 90.dp).value, 0.01f)
        // unmeasured pieces count as their own sizes, as before
        assertEquals(HudLayout.rollTop(411.dp, 399.dp, null, null, null, null, portrait = true), HudLayout.rollTop(411.dp, 399.dp, (-1).dp, (-1).dp, (-1).dp, (-1).dp, portrait = true))
        assertEquals("landscape widths are as drawn", HudLayout.STRIP_WIDTH, HudLayout.rollWidth(800.dp, false, false))
        assertEquals(HudLayout.CARD_WIDTH, HudLayout.rollWidth(800.dp, false, true))
    }

    /** APP-131: the frame and dice take the roller's colour from the first frame (never the outcome's), an Injury step's dice are red. */
    @Test fun theRollersColourFramesTheStripAndInjuryDiceAreRed() {
        fun m(id: Int, mine: Boolean) = tc.engine.play.ModelView(id, 'x', "m", mine, tc.engine.sim.Pos(0, 0), tc.engine.sim.Status.ACTIVE, 0, 6, false, 0)
        val view = ViewState.EMPTY.copy(models = listOf(m(1, true), m(2, false)))
        val bad = roll(2)
        val mine = bad.copy(actorId = 1, targetId = 2); val theirs = bad.copy(actorId = 2, targetId = 1); val nobody = bad
        assertEquals(true, rollSide(mine, view)); assertEquals(false, rollSide(theirs, view)); assertEquals(null, rollSide(nobody, view))
        assertEquals("the target when nobody acts", false, rollSide(bad.copy(targetId = 2), view))
        assertEquals(SideColors.mine, rollFrame(rollSide(mine, view))); assertEquals(SideColors.theirs, rollFrame(rollSide(theirs, view))); assertEquals(P.hair, rollFrame(null))
        assertTrue("a BAD outcome does not colour the frame", rollFrame(true) != toneColor(Tone.BAD))
        assertEquals(SideColors.theirs, diceFill(false, false))
        assertEquals(P.injury, diceFill(false, true)); assertEquals(P.injury, diceFill(true, true)); assertEquals(P.injury, diceFill(null, true))
        assertEquals(CalcColors.die, diceFill(null, false))
        assertTrue("dark pips on a light body, bone pips on the rest", pipOn(androidx.compose.ui.graphics.Color(0xFFD9D2C3)) == P.bg && pipOn(SideColors.mine) == P.bone)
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
