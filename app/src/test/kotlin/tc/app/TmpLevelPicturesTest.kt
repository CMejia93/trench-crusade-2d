package tc.app

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import tc.engine.play.GhostPaths
import tc.engine.play.ModelView
import tc.engine.play.PathView
import tc.engine.play.ViewState
import tc.engine.sim.Action
import tc.engine.sim.Maps
import tc.engine.sim.Pos
import tc.engine.sim.Pt
import tc.engine.sim.Status

/** TEMPORARY, not to be merged: pictures of the 2D map for the review of APP-205, kept with the CI logs. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TmpLevelPicturesTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private data class Shot(val map: String, val path: Boolean, val zoom: Int)

    private fun shoot(way: String) {
        Settings.load(ApplicationProvider.getApplicationContext())
        TerrainTiles.now = TerrainTiles(android.graphics.BitmapFactory.decodeFile("src/main/assets/terrain/terrain.png", android.graphics.BitmapFactory.Options().apply { inScaled = false })!!.asImageBitmap())
        val shots = listOf(Shot("gallows-redoubt", false, 0), Shot("forward-saps", false, 0), Shot("gallows-redoubt", true, 0), Shot("forward-saps", false, 3))
        var shot by mutableStateOf(shots[0])
        val cam = CameraCtl()
        rule.setContent {
            key(shot) {
                val b = Maps.board(Maps.all.first { it.id == shot.map })
                val spots = (0 until b.height).flatMap { y -> listOf(b.fieldLeft + 2, b.fieldRight - 2).map { Pos(it, y) } }.filter { it.y % 6 == 3 && b.passable(it) && b.standableAt(it) }
                val models = spots.mapIndexed { i, p -> ModelView(i, 'A' + i % 26, "m$i", p.x < b.width / 2, p, Status.ACTIVE, 0, 6, false, 30, baseMm = 32, atX = p.x + 0.5f, atY = p.y + 0.5f) }
                val view = ViewState(1, 4, "I", models, 0, 0, emptyList(), b.objectiveFeatures.mapNotNull { it.objectiveMarker }, null)
                val path = if (!shot.path) null else {
                    val m = models.first(); val top = (0 until b.width * b.height).map { Pos(it % b.width, it / b.width) }.filter { b.passable(it) && b.standableAt(it) && b.heightAt(it) >= 3 }.minBy { (it.x - m.pos.x) * (it.x - m.pos.x) + (it.y - m.pos.y) * (it.y - m.pos.y) }
                    val from = Pt.centreOf(m.pos); val paths = GhostPaths({ p, d -> PathView(p, p.map { false }, listOf(from) + p, p.map { 560 }, 560, 800, emptyList(), emptyList(), d, Action.Move(p.last().cell, p.last(), p.dropLast(1)), true) }, { _, _ -> emptyList() })
                    PathDraw(m, paths.tap(null, Pt.centreOf(top), false)!!, b)
                }
                BoardPane(b, view, emptyMap(), emptySet(), null, false, cam, Modifier.fillMaxSize(), { _, _, _ -> }, props = false, path = path)
            }
        }
        for (s in shots) {
            rule.runOnUiThread { shot = s }
            rule.waitForIdle()
            repeat(s.zoom) { rule.runOnUiThread { cam.send("in") }; rule.waitForIdle() }
            repeat(10) { Thread.sleep(200); rule.waitForIdle() }
            rule.runOnUiThread {
                val v = rule.activity.window.decorView
                val bmp = android.graphics.Bitmap.createBitmap(v.width, v.height, android.graphics.Bitmap.Config.ARGB_8888)
                v.draw(android.graphics.Canvas(bmp))
                val dir = java.io.File("../build/ci-logs/pictures").apply { mkdirs() }
                java.io.File(dir, "${s.map}-$way${if (s.path) "-path" else ""}${if (s.zoom > 0) "-zoomed" else ""}.png").outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
            }
        }
        TerrainTiles.now = null
    }

    @Test @Config(sdk = [34], qualifiers = "w411dp-h891dp-port-420dpi") fun portrait() = shoot("portrait")
    @Test @Config(sdk = [34], qualifiers = "w891dp-h411dp-land-420dpi") fun landscape() = shoot("landscape")
}
