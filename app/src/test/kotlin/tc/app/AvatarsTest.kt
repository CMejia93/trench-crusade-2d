package tc.app

import android.content.Context
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import tc.engine.play.ModelView
import tc.engine.play.ViewState
import tc.engine.sim.Pos
import tc.engine.sim.Status

/** APP-135: the figures that can be an avatar, a missing key falling back to the faction badge, and the leader picked as the default. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class AvatarsTest {
    @get:Rule val rule = createComposeRule()
    private val ctx: Context = ApplicationProvider.getApplicationContext()

    @Test fun everyFactionFolderHasAnAvatarAndEachKeyRoundTrips() {
        // read from the assets folder itself: Robolectric cannot list asset folders
        val root = java.io.File("src/main/assets/sprites")
        val folders = root.listFiles { f -> f.isDirectory }.orEmpty().filter { d -> d.list().orEmpty().any { it.endsWith(".json") } }.map { it.name }
        assertTrue("sprite folders exist: ${root.absolutePath}", folders.size >= 5)
        val all = folders.flatMap { f -> java.io.File(root, f).list().orEmpty().filter { it.endsWith(".json") }.map { Avatar(f, it.removeSuffix(".json")) } }
        assertEquals(folders.sorted(), Avatars.factions(all).sorted())
        for (a in all) { assertEquals(a.sheet, Avatars.sheetOf(a.key)); assertTrue(a.key.startsWith(a.folder + "/")) }
        assertEquals("Black Grail", Avatars.folderName("black-grail"))
        assertNull(Avatars.sheetOf(null)); assertNull(Avatars.sheetOf("nofolder"))
    }

    @Test fun aMissingKeyDrawsTheFactionBadge() {
        rule.setContent { TcTheme { AvatarImage("court/no-such-figure", null, 0, "Court", true, androidx.compose.ui.unit.Dp(24f), SideColors.mine) } }
        rule.waitForIdle()
        rule.onNodeWithText(factionInitials("Court")).assertExists()
    }

    private fun m(id: Int, mine: Boolean, kw: List<String> = emptyList()) = ModelView(id, 'x', "m$id", mine, Pos(0, 0), Status.ACTIVE, 0, 6, false, 0, keywords = kw, modelId = "model$id")

    @Test fun theLeaderIsTheDefaultAvatar() {
        val v = ViewState.EMPTY.copy(models = listOf(m(1, true), m(2, true, listOf("ELITE", "LEADER")), m(3, false), m(4, false)))
        assertEquals(2, Avatars.leaderOf(v, true)?.id)
        assertEquals(3, Avatars.leaderOf(v, false)?.id)
        assertNull(Avatars.leaderOf(ViewState.EMPTY, true))
        val rows = scoreRows(v, "Court", "Sultanate", avatar = null)
        assertEquals(listOf("model2", "model3"), rows.map { it.modelId })
        assertEquals(listOf(null, null), rows.map { it.avatarKey })
        assertEquals("court/figure", scoreRows(v, "Court", "Sultanate", avatar = "court/figure")[0].avatarKey)
    }

    /** The crop is the top 60% of the figure's own height, at least as wide as the figure there, so a short figure is not cut at the chest. */
    @Test fun theHeadBoxFollowsTheFigure() {
        val frame = 96
        val bmp = android.graphics.Bitmap.createBitmap(frame * 2, frame, android.graphics.Bitmap.Config.ARGB_8888)
        for (x in 40..49) for (y in 20..49) bmp.setPixel(x, y, 0xFFFFFFFF.toInt())   // a 10 x 30 figure
        val b = Avatars.headBox(bmp, frame)
        assertEquals(20, b[1]); assertEquals(18, b[2]); assertEquals(35, b[0])
        val empty = Avatars.headBox(android.graphics.Bitmap.createBitmap(frame, frame, android.graphics.Bitmap.Config.ARGB_8888), frame)
        assertEquals(frame * 3 / 4, empty[2])
    }
}
