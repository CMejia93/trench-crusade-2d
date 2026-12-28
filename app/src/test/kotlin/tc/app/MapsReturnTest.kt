package tc.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import tc.engine.i18n.Lang
import tc.engine.i18n.Tr
import tc.engine.sim.Maps

/** APP-233: the map builder goes back to the screen it was opened from, the main menu or Skirmish, and the map last edited is the one picked in Skirmish. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w891dp-h411dp-land")
class MapsReturnTest {
    @get:Rule val rule = createComposeRule()
    private val device = AndroidDevice(ApplicationProvider.getApplicationContext())
    private val pickedBefore = Holder.setupMapId

    @Before fun aMap() { device.prefs("tables").clear(); TableStore.save(device, TableStore.copyOf(device, tc.engine.sim.Places.canalDocks, "Saps"), MapState.READY) }
    @After fun after() { device.prefs("tables").clear(); Holder.setupMapId = pickedBefore }

    private fun tap(tag: String) { rule.onNodeWithTag(tag).performClick(); rule.waitForIdle() }
    private fun back() { rule.onNodeWithContentDescription(Tr.t("ui.back.desc")).performClick(); rule.waitForIdle() }

    /** APP-265: ← from each of Single player's screens comes back to it, and from there to the menu. */
    @Test fun backFromTheSinglePlayerScreens(): Unit = Tr.with(Lang.EN) {
        rule.setContent { TcTheme { AppRoot(start = { _, _ -> }) { _, _ -> } } }
        rule.waitForIdle()
        for (screen in listOf("play", "quick", "calc")) {
            tap("menu.solo"); tap("menu.$screen"); back()
            rule.onNodeWithTag("menu.calc").assertIsDisplayed()
            back()
            rule.onNodeWithTag("menu.solo").assertIsDisplayed()
        }
    }

    @Test fun theMapBuilderGoesBackWhereItCameFrom(): Unit = Tr.with(Lang.EN) {
        rule.setContent { TcTheme { AppRoot(start = { _, _ -> }) { _, _ -> } } }
        rule.waitForIdle()
        tap("menu.maps")
        rule.onNodeWithText("Saps").performClick(); rule.waitForIdle()
        back(); back()
        rule.onNodeWithTag("menu.maps").assertIsDisplayed()
        assertEquals("the map last edited is picked", TableStore.all(device).single().id, Holder.setupMapId)
        tap("menu.solo"); tap("menu.play"); tap("setup.maps"); back()
        rule.onNodeWithTag("setup.maps").assertIsDisplayed()
        // and from the menu again, after Skirmish
        back(); back(); tap("menu.maps"); back()
        rule.onNodeWithTag("menu.maps").assertIsDisplayed()
    }
}
