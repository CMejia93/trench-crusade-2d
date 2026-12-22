package tc.app

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import tc.engine.data.BookRef
import tc.engine.rules.Explain
import tc.engine.rules.AttackContext
import tc.engine.rules.Calculator
import java.io.File

/** APP-66 "View in book": the Source button of the item card, and the way to it from a roll's explanation. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp")
class SourceLinkTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val opened = ArrayList<BookRef>()
    private val platform = object : AppPlatform {
        override val bookPage: (@androidx.compose.runtime.Composable (BookRef, () -> Unit) -> Unit)? = { ref, _ -> androidx.compose.runtime.LaunchedEffect(ref) { opened += ref } }
    }
    @Before fun empty() { File(rule.activity.filesDir, "library").deleteRecursively() }
    private fun shows(text: String) = rule.onAllNodesWithText(text, substring = true, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    @Test fun theCardOpensTheBookAtItsPage() {
        rule.setContent { CompositionLocalProvider(LocalPlatform provides platform) { TcTheme { ItemInfoDialog(Holder.data, "torture-instrument") {} } } }
        assertTrue(shows("Court p.9"))
        rule.onNodeWithTag("source.link").performScrollTo().performClick()
        rule.waitForIdle()
        assertEquals(listOf(BookRef("court", 9)), opened)
    }

    @Test fun aLineOfAnExplanationOpensTheCardOfItsWeapon() {
        val calc = Calculator.duel(Holder.data, AttackContext("yuzbasi", "great-hammer-maul", "azeb-skirmisher", enforceLoadout = false))
        val e = Explain.attack("t", emptyList(), calc.resolved, calc.odds)
        rule.setContent { CompositionLocalProvider(LocalPlatform provides platform) { TcTheme { ExplainDialog(listOf(e)) {} } } }
        assertEquals(0, rule.onAllNodesWithTag("source.link").fetchSemanticsNodes().size)
        rule.onAllNodesWithTag("explain.ref").onFirst().performScrollTo().performClick()
        rule.waitForIdle()
        assertEquals(1, rule.onAllNodesWithTag("source.link").fetchSemanticsNodes().size)
    }

    @Test fun aBookThatIsNotHereIsAskedFor() {
        rule.setContent { TcTheme { BookPageDialog(BookRef("court", 9)) {} } }
        assertTrue(shows("is not in your Library"))
        assertTrue(shows("page 9"))
    }
}
