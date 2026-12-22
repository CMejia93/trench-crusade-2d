package tc.app

import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import tc.engine.play.InteractiveSession
import tc.engine.play.Prompt
import tc.engine.sim.Scenario
import tc.engine.sim.Warband

/** Temporary: pictures of the panels for a look; not merged. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class ShotProbe {
    @get:Rule val rule = createComposeRule()
    private lateinit var view: android.view.View
    private fun shot(name: String) {
        repeat(3) { rule.mainClock.advanceTimeBy(500); org.robolectric.shadows.ShadowLooper.idleMainLooper() }
        val b = android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888)
        rule.runOnUiThread { view.draw(android.graphics.Canvas(b)) }
        val dir = java.io.File("../build/shots").apply { mkdirs() }
        java.io.File(dir, "$name.png").outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun run(size: String) {
        Settings.load(ApplicationProvider.getApplicationContext()); Settings.setHudLayout(true)
        val s = InteractiveSession(Holder.data, Warband("You", listOf("trench-cleric", "lieutenant", "yeoman", "yeoman", "yeoman")), Warband("AI", listOf("yuzbasi", "janissary")), Scenario.I, 18L, 0, manualDeploy = true)
        s.pace = 0.0; s.endPauseMs = 0; s.start()
        fun await(f: () -> Boolean) { val e = System.currentTimeMillis() + 15_000; while (!f() && System.currentTimeMillis() < e) Thread.sleep(20) }
        await { s.prompt is Prompt.Deploy }
        rule.mainClock.autoAdvance = false
        rule.setContent { view = LocalView.current; TcTheme { GameScreen(s, onExit = {}, keep = androidx.compose.runtime.remember { ScreenKeep().also { it.hd = false } }) } }
        shot("$size-1-deploy")
        s.deployRest(); await { s.prompt is Prompt.PickModel }
        s.chooseModel((s.prompt as? Prompt.PickModel ?: return).candidates.first()); await { s.prompt is Prompt.PickAction }
        repeat(20) { rule.mainClock.advanceTimeBy(500); org.robolectric.shadows.ShadowLooper.idleMainLooper(500, java.util.concurrent.TimeUnit.MILLISECONDS) }
        val end = tc.engine.sim.ActivationEnd(s.view.models.first { !it.mine }.id, 1, 1, tc.engine.sim.EndReason.TAKEN_DOWN)
        s.endListener!!.invoke(tc.engine.play.EndNote(1, end, "Yuzbasi", false, end.message("Yuzbasi", false), 0), s.prompt, s.view)
        shot("$size-2-note")
        rule.onAllNodesWithTag("hud-barbtn", useUnmergedTree = true)[0].performClick()
        shot("$size-3-sheet")
        s.stop()
    }
    @Test @Config(qualifiers = "w640dp-h360dp-land-xhdpi") fun a640() = run("640x360")
    @Test @Config(qualifiers = "w800dp-h360dp-land-xhdpi") fun a800() = run("800x360")
    @Test @Config(qualifiers = "w360dp-h640dp-port-xhdpi") fun a360() = run("360x640")
}
