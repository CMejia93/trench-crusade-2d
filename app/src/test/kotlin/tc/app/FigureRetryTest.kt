package tc.app

import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import tc.engine.play.SpriteAnim

/** APP-248: a figure's picture that did not load is asked for again. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FigureRetryTest {
    private val waits = mutableListOf<Long>()
    private var tries = 0

    private fun ask(load: () -> String): String? = runBlocking { askAgain("test", { waits += it }) { tries++; load() } }

    @Test fun aLoadThatFailsOnceComesTheSecondTime() {
        assertEquals("here", ask { if (tries == 1) error("offline") else "here" })
        assertEquals(listOf(500L), waits)
    }

    @Test fun aLoadThatAlwaysFailsIsGivenUpAfterThreeTries() {
        assertNull(ask { error("offline") })
        assertEquals(3, tries)
        assertEquals(listOf(500L, 2000L), waits)
    }

    @Test fun whatDoesNotExistIsNotAskedAgain() {
        assertNull(ask { throw NotThere() })
        assertEquals(1, tries)
        assertEquals(emptyList<Long>(), waits)
    }

    @Test fun aFailedIdleRowIsNotRemembered() {
        var asked = 0
        val source = object : FigureSource {
            override suspend fun folders() = mapOf("app248-test" to "none")
            override fun foldersNow() = mapOf("app248-test" to "none")
            override suspend fun idleRow(sheet: String): Figures.Idle? =
                if (++asked == 1) error("offline") else Figures.Idle(ImageBitmap(1, 1), SpriteAnim(0, 1, 1), 1)
        }
        runBlocking {
            assertNull(Figures.idleSheet(source, "app248-test"))
            val came = Figures.idleSheet(source, "app248-test")
            assertNotNull(came)
            assertSame(came, Figures.idleSheet(source, "app248-test"))
        }
        assertEquals(2, asked)
    }
}
