package tc.app

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.test.core.app.ApplicationProvider
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import tc.engine.i18n.Lang
import tc.engine.i18n.Tr

/** APP-64: the language follows the phone unless Options says otherwise, and a change reaches every screen without losing its state. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LanguageTest {
    @get:Rule val rule = createComposeRule()

    @Before fun settings() { Settings.load(ApplicationProvider.getApplicationContext()); Settings.setLanguage("en") }
    @After fun english() { Settings.setLanguage("en") }

    @Test fun autoFollowsThePhone() {
        for (t in listOf("es-MX", "es-ES", "es-PE")) assertEquals(t, Lang.ES, Settings.langOf("auto", Locale.forLanguageTag(t)))
        for (t in listOf("en-US", "fr-FR", "pt-BR")) assertEquals(t, Lang.EN, Settings.langOf("auto", Locale.forLanguageTag(t)))
        assertEquals(Lang.EN, Settings.langOf("en", Locale.forLanguageTag("es-ES")))
        assertEquals(Lang.ES, Settings.langOf("es", Locale.forLanguageTag("en-US")))
    }

    @Test fun theChoiceIsKept() {
        Settings.setLanguage("es")
        Settings.load(ApplicationProvider.getApplicationContext())
        assertEquals("es", Settings.language); assertEquals(Lang.ES, Tr.lang)
    }

    /** Takes nothing that changes, so only the root's language can make it compose again. */
    @Composable private fun Screen() {
        val born = remember { mutableStateOf(Tr.lang) }
        Text("${Tr.lang}, opened in ${born.value}", Modifier.testTag("screen"))
    }

    @Test fun aChangeInOptionsRecomposesTheOtherScreensAndKeepsTheirState() {
        OptionGroups.reset()  // the Language group open (APP-125: the language is a drop-down)
        rule.setContent { CompositionLocalProvider(LocalLang provides Settings.lang) { TcTheme { Column { Screen(); OptionsScreen {} } } } }
        rule.onNodeWithTag("screen").assertTextEquals("EN, opened in EN")
        rule.onNodeWithTag("options.choice.language").performClick()
        rule.onNodeWithText("Español").performClick()
        rule.onNodeWithTag("screen").assertTextEquals("ES, opened in EN")
        rule.onNodeWithTag("options.choice.language").performClick()
        rule.onNodeWithText("English").performClick()
        rule.onNodeWithTag("screen").assertTextEquals("EN, opened in EN")
    }
}
