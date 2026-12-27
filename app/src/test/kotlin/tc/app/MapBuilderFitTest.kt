package tc.app

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import tc.engine.i18n.Lang
import tc.engine.i18n.Tr
import tc.engine.sim.Setting
import tc.engine.sim.Maps

/**
 * APP-199: "Your maps" and the editor at four screen sizes: all inside the screen, only the lists scroll, the table keeps most of it.
 * `MAPS_PNG=<folder>` keeps pictures of what each test saw.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class MapBuilderFitTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private val device = AndroidDevice(ctx)
    private fun wipe() { ctx.getSharedPreferences("tables", Context.MODE_PRIVATE).edit().clear().commit() }

    @Before fun mine() {
        wipe()
        TableStore.save(device, TableStore.copyOf(device, tc.engine.sim.Places.crossroads, "The long way round the old gallows"), MapState.READY)
        TableStore.save(device, TableStore.copyOf(device, tc.engine.sim.Places.canalDocks, "Saps"), MapState.WARNINGS)
    }
    @After fun after() = wipe()

    private fun box(tag: String) = rule.onNodeWithTag(tag).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
    private fun picture(name: String) {
        val dir = System.getenv("MAPS_PNG") ?: return
        // the terrain and the pieces are painted in the background
        repeat(6) { rule.waitForIdle(); Thread.sleep(150) }
        rule.runOnUiThread {
            val v = rule.activity.window.decorView
            val bmp = android.graphics.Bitmap.createBitmap(v.width, v.height, android.graphics.Bitmap.Config.ARGB_8888)
            v.draw(android.graphics.Canvas(bmp))
            java.io.FileOutputStream("$dir/$name-${ctx.resources.configuration.screenWidthDp}x${ctx.resources.configuration.screenHeightDp}.png").use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    private fun home(lang: Lang) = Tr.with(lang) {
        rule.setContent { TcTheme { Box(Modifier.background(P.bg)) { MapBuilderScreen {} } } }
        rule.waitForIdle()
        rule.assertNoScrollExcept("maps.list")
        rule.assertAllInside()
        box("maps.new")
        assertEquals(2, rule.onAllNodesWithTag("maps.card").fetchSemanticsNodes().size)
        picture("home-$lang")
    }

    private fun editor(lang: Lang) = Tr.with(lang) {
        rule.setContent { TcTheme { Box(Modifier.background(P.bg)) { MapBuilderScreen {} } } }
        rule.onNodeWithText("Saps").performClick()
        rule.waitForIdle()
        fun fits() { rule.waitForIdle(); rule.assertNoScrollExcept("maps.groups", "maps.pieces", "maps.selected", "maps.checks"); rule.assertAllInside() }
        fits()
        val root = box("maps.editor"); val table = box("maps.table")
        assertTrue("table $table of $root", table.width * table.height >= 0.4f * root.width * root.height)
        for (t in listOf("ui.maps.undo", "ui.maps.redo", "maps.mirror", "maps.check")) box(t)
        picture("editor-$lang")
        // the middle of the table is a cell of the layout: the duckboards over the trench or the trench itself
        rule.onNodeWithTag("maps.table").performTouchInput { click(center) }
        rule.waitForIdle()
        if (rule.onAllNodesWithTag("maps.selected").fetchSemanticsNodes().isNotEmpty()) { fits(); picture("selected-$lang"); rule.onNodeWithTag("maps.close").performClick() }
        rule.onNodeWithTag("maps.check").performClick()
        rule.waitUntil(20_000) { rule.onAllNodesWithTag("maps.checks").fetchSemanticsNodes().isNotEmpty() }
        fits(); box("maps.checks"); picture("checks-$lang")
    }

    @Test @Config(qualifiers = "w360dp-h640dp") fun homeSmallPortrait() = home(Lang.ES)
    @Test @Config(qualifiers = "w640dp-h360dp-land") fun homeSmallLandscape() = home(Lang.ES)
    @Test @Config(qualifiers = "w411dp-h891dp") fun homePortrait() = home(Lang.EN)
    @Test @Config(qualifiers = "w800dp-h360dp-land") fun homeLandscape() = home(Lang.EN)
    @Test @Config(qualifiers = "w360dp-h640dp") fun editorSmallPortrait() = editor(Lang.ES)
    @Test @Config(qualifiers = "w640dp-h360dp-land") fun editorSmallLandscape() = editor(Lang.ES)
    @Test @Config(qualifiers = "w411dp-h891dp") fun editorPortrait() = editor(Lang.EN)
    @Test @Config(qualifiers = "w800dp-h360dp-land") fun editorLandscape() = editor(Lang.EN)
    @Test @Config(qualifiers = "w1280dp-h800dp-land") fun editorTablet() = editor(Lang.EN)
    @Test @Config(qualifiers = "w1280dp-h800dp-land") fun homeTablet() = home(Lang.EN)
    @Test @Config(qualifiers = "w891dp-h411dp-land") fun editorPhoneLandscape() = editor(Lang.EN)
    @Test @Config(qualifiers = "w891dp-h411dp-land") fun homePhoneLandscape() = home(Lang.EN)

    /** SCENARIOS-35: the Ground tab fits; a tap on a ground changes the saved map and Undo takes it back. */
    private fun ground(lang: Lang) = Tr.with(lang) {
        rule.setContent { TcTheme { Box(Modifier.background(P.bg)) { MapBuilderScreen {} } } }
        rule.onNodeWithText("Saps").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("maps.group.ground").performClick()
        rule.waitForIdle()
        rule.assertNoScrollExcept("maps.groups", "maps.pieces")
        rule.assertAllInside()
        fun saved() = TableStore.all(device).single { it.name == "Saps" }.layout!!.setting
        val before = saved()
        val other = if (before == Setting.PLAIN) Setting.FOREST else Setting.PLAIN
        rule.onNodeWithTag("maps.ground.${other.name.lowercase()}").performClick()
        rule.waitForIdle()
        assertEquals(other, saved())
        picture("ground-$lang")
        rule.onNodeWithTag("ui.maps.undo").performClick()
        rule.waitForIdle()
        assertEquals(before, saved())
    }
    @Test @Config(qualifiers = "w360dp-h640dp") fun groundSmallPortrait() = ground(Lang.ES)
    @Test @Config(qualifiers = "w360dp-h640dp") fun groundSmallPortraitEnglish() = ground(Lang.EN)
    @Test @Config(qualifiers = "w640dp-h360dp-land") fun groundSmallLandscape() = ground(Lang.ES)
    @Test @Config(qualifiers = "w640dp-h360dp-land") fun groundSmallLandscapeEnglish() = ground(Lang.EN)
    @Test @Config(qualifiers = "w411dp-h891dp") fun groundPortrait() = ground(Lang.ES)
    @Test @Config(qualifiers = "w800dp-h360dp-land") fun groundLandscape() = ground(Lang.EN)
    @Test @Config(qualifiers = "w891dp-h411dp-land") fun groundPhoneLandscape() = ground(Lang.ES)
    @Test @Config(qualifiers = "w1280dp-h800dp-land") fun groundTablet() = ground(Lang.EN)

    /** A new empty table, a piece dragged onto it from the palette, saved at once; undone; put there by two taps; the map is still there at home. */
    private fun build(along: Boolean) = Tr.with(Lang.EN) {
        wipe()
        rule.setContent { TcTheme { Box(Modifier.background(P.bg)) { MapBuilderScreen {} } } }
        rule.onNodeWithTag("maps.new").performClick()
        rule.onNodeWithText(Tr.t("ui.maps.new.empty")).performClick()
        rule.waitForIdle()
        fun pieces() = TableStore.all(device).single().layout!!.placements.size
        assertEquals(0, pieces())
        val table = box("maps.table")
        val tile = rule.onAllNodesWithTag("maps.pieces")[0].fetchSemanticsNode().children.first().boundsInRoot
        val to = Offset(table.left + table.width * 0.3f, table.center.y + 60f) - tile.topLeft
        rule.onAllNodesWithTag("maps.pieces")[0].performTouchInput {

            val origin = Offset(tile.width / 2, tile.height / 2)
            down(origin)
            // first towards the table (sideways beside it, upwards under it), so that it is no scroll
            for (i in 1..12) moveTo(origin + (to - origin) * (i / 12f), 16)
            up()
        }
        rule.waitForIdle()
        assertEquals("dragged", 1, pieces())
        box("maps.selected")
        picture("dragged")
        rule.onNodeWithTag("ui.maps.undo").performClick()
        rule.waitForIdle()
        assertEquals("undone", 0, pieces())
        rule.onAllNodesWithTag("maps.pieces")[0].performTouchInput { click(Offset(tile.width / 2, tile.height / 2)) }
        rule.waitForIdle()
        rule.onNodeWithTag("maps.table").performTouchInput { click(Offset(width * 0.35f, height * 0.5f)) }
        rule.waitForIdle()
        assertEquals("by two taps", 1, pieces())
        rule.onNodeWithTag("maps.turn").performClick()
        rule.onNodeWithTag("maps.delete").performClick()
        rule.waitForIdle()
        assertEquals(0, pieces())
        assertTrue(rule.onAllNodesWithTag("maps.selected").fetchSemanticsNodes().isEmpty())
    }
    @Test @Config(qualifiers = "w411dp-h891dp") fun aMapIsBuiltInPortrait() = build(false)
    @Test @Config(qualifiers = "w891dp-h411dp-land") fun aMapIsBuiltInLandscape() = build(true)

    @Test @Config(qualifiers = "w891dp-h411dp-land") fun pinchZooms() = Tr.with(Lang.EN) {
        rule.setContent { TcTheme { Box(Modifier.background(P.bg)) { MapBuilderScreen {} } } }
        rule.onNodeWithText("Saps").performClick()
        rule.waitForIdle()
        val before = TableStore.all(device).associate { it.id to it.layout!!.placements.size }
        rule.onNodeWithTag("maps.table").performTouchInput {
            down(0, center - Offset(40f, 0f)); down(1, center + Offset(40f, 0f))
            for (i in 1..8) { updatePointerTo(0, center - Offset(40f + 10 * i, 0f)); updatePointerTo(1, center + Offset(40f + 10 * i, 0f)); move() }
            up(0); up(1)
        }
        rule.waitForIdle()
        picture("zoomed")
        assertEquals("two fingers move no piece", before, TableStore.all(device).associate { it.id to it.layout!!.placements.size })
    }
}
