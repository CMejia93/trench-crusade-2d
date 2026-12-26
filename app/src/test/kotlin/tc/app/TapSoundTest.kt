package tc.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import tc.engine.i18n.Tr

/** APP-244: a press on any button makes one sound, from the theme's own ripple. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TapSoundTest {
    @get:Rule val rule = createComposeRule()
    private val out = FakeSounds()
    @Before fun on() { Sounds.out = out; Sounds.fresh() }
    @After fun off() { Sounds.out = null }
    private fun tap(tag: String) { rule.onNodeWithTag(tag).performClick(); rule.waitForIdle() }

    @Test fun aClickableSounds() {
        rule.setContent { TcTheme { Box(Modifier.size(60.dp).testTag("b").clickable {}) } }
        tap("b")
        assertEquals(listOf("tap"), out.cues)
    }

    @Test fun aTapThatClosesItsScreenIsStillHeard() {
        var open by mutableStateOf(true)
        rule.setContent { TcTheme { if (open) Box(Modifier.size(60.dp).testTag("b").clickable { open = false }) } }
        tap("b")
        assertEquals(false, open)
        assertEquals(listOf("tap"), out.cues)
    }

    @Test fun aButtonWithItsOwnSoundHasNoTap() {
        rule.setContent { TcTheme { Column { IconBtn("✕", {}); Box(Modifier.size(60.dp).testTag("ok").clickable { Sounds.ui(UiSound.CONFIRM) }) } } }
        tap("ok")
        assertEquals(listOf("confirm"), out.cues)
    }

    @Test fun materialsOwnButtonsSound() {
        rule.setContent { TcTheme { TextButton({}, Modifier.testTag("b")) { Text("x") } } }
        tap("b")
        assertEquals(listOf("tap"), out.cues)
    }

    @Test fun aScrollIsSilent() {
        rule.setContent { TcTheme { Column(Modifier.size(200.dp).testTag("list").verticalScroll(rememberScrollState())) { repeat(20) { Box(Modifier.fillMaxWidth().height(60.dp).clickable {}) } } } }
        rule.onNodeWithTag("list").performTouchInput { swipeUp() }
        rule.waitForIdle()
        assertEquals(emptyList<String>(), out.cues)
    }

    @Test fun theEndOfAMatchIsToldByWhoWon() {
        assertEquals(UiSound.VICTORY, Sounds.ending(Tr.t("prompt.you_win") + " (x)")); assertEquals(UiSound.DEFEAT, Sounds.ending(Tr.t("prompt.the_ai_wins")))
        assertEquals(UiSound.DEFEAT, Sounds.ending(Tr.t("prompt.your_opponent_wins"))); assertEquals(null, Sounds.ending(Tr.t("prompt.draw") + " (x)"))
        assertEquals(UiSound.VICTORY, Sounds.ending(Tr.t("prompt.warband_wins", "warband" to "Iron Wall")))
    }
}
