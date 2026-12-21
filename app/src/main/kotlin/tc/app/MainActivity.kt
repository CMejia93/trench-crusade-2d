package tc.app

import android.app.Activity
import android.content.pm.ActivityInfo
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Bundle
import android.webkit.WebView
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.em
import tc.engine.data.GameData
import tc.engine.data.ModelDef
import tc.engine.i18n.Tr
import tc.engine.play.InteractiveSession
import tc.engine.play.Option
import tc.engine.play.Prompt
import tc.engine.play.ViewState
import tc.engine.sim.Action
import tc.engine.sim.Board
import tc.engine.sim.InjurySpend
import tc.engine.sim.ModelState
import tc.engine.sim.Personality
import tc.engine.sim.Pos
import tc.engine.sim.Scenario
import tc.engine.sim.Simulator
import tc.engine.sim.Status
import tc.engine.sim.Terrain
import tc.engine.sim.Warband
import tc.engine.roster.Roster
import tc.engine.roster.Rosters
import tc.engine.roster.Severity

/** Screens that open or close without a fade: the match and the PDF reader are heavy (APP-110). */
private val NO_FADE_SCREENS = setOf("play", "reader")

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CrashLog.install(this)   // APP-121: an uncaught error is written to files/last-crash.txt before the app closes
        Settings.load(this)
        if (!Holder.defaultsApplied) { Settings.applyDefaultsToSetup(); Holder.defaultsApplied = true }
        setContent {
            val platform = remember { AndroidPlatform(this@MainActivity) }
            CompositionLocalProvider(LocalLang provides Settings.lang, LocalPlatform provides platform) { TcTheme {
                Surface(Modifier.fillMaxSize(), color = P.bg) {
                    var screen by remember { mutableStateOf(if (Holder.session != null) "play" else "menu") }
                    var session by remember { mutableStateOf(Holder.session) }
                    var builderReturn by remember { mutableStateOf<String?>(null) }   // "play" or "quick" when the builder was opened from a lobby
                    var confirmLeave by remember { mutableStateOf(false) }
                    var readerBook by remember { mutableStateOf<Book?>(null) }     // the Library book being read (APP-55)
                    fun leaveGame() { Holder.session?.stop(); Holder.session = null; session = null; screen = "menu" }
                    BackHandler(enabled = screen == "play" || screen == "reader") {   // menu screens take their own Back from ScreenFrame (APP-110)
                        val live = session?.let { it.prompt !is Prompt.GameOver && it.prompt !is Prompt.Failed } == true
                        if (screen == "play" && live && Settings.confirmLeave) confirmLeave = true
                        else if (screen == "play") leaveGame() else screen = if (screen == "reader") "library" else "menu"
                    }
                    if (confirmLeave) AlertDialog(
                        onDismissRequest = { confirmLeave = false },
                        title = { Text(Tr.t("ui.leave.title")) },
                        text = { Text(Tr.t("ui.leave.text")) },
                        confirmButton = { TextButton(onClick = { confirmLeave = false; leaveGame() }) { Text(Tr.t("ui.builder.leave.do")) } },
                        dismissButton = { TextButton(onClick = { confirmLeave = false }) { Text(Tr.t("ui.game.leave.stay")) } },
                    )
                    val s = session
                    // APP-110: a 150 ms crossfade between menu screens; none into or out of a match or a PDF (heavy)
                    AnimatedContent(
                        targetState = screen, label = "screen",
                        transitionSpec = { if (targetState in NO_FADE_SCREENS || initialState in NO_FADE_SCREENS) EnterTransition.None togetherWith ExitTransition.None else fadeIn(tween(150)) togetherWith fadeOut(tween(150)) },
                    ) { shown ->
                    when {
                        shown == "menu" -> MenuScreen(onStart = { Holder.lastWasQuick = false; Holder.session = it; session = it; screen = "play" }) { screen = it }
                        shown == "sim" -> SimScreen { screen = "menu" }
                        // APP-121: once the match starts this outgoing screen stays empty, so it is never a second match screen for the session
                        shown == "quick" -> if (s == null) QuickMatchScreen(
                            onBack = { screen = "menu" }, onOpenBuilder = { builderReturn = "quick"; screen = "builder" }, onCustomise = { screen = "play" },
                        ) { Holder.session = it; session = it; screen = "play" } else Unit
                        shown == "calc" -> CalculatorScreen { screen = "menu" }
                        shown == "options" -> OptionsScreen { screen = "menu" }
                        shown == "library" || (shown == "reader" && readerBook == null) -> LibraryScreen(onBack = { screen = "menu" }, onOpen = { readerBook = it; screen = "reader" })
                        shown == "reader" -> PdfReaderScreen(readerBook!!) { screen = "library" }
                        shown == "guide" -> GuideScreen { screen = "menu" }
                        shown == "builder" -> BuilderScreen(
                            returnLabel = when (builderReturn) { "play" -> Tr.t("ui.menu.backToSetup"); "quick" -> Tr.t("ui.menu.quick"); else -> null },
                            onBack = { screen = builderReturn ?: "menu"; builderReturn = null },
                            onSavedReturn = { screen = builderReturn ?: "play"; builderReturn = null },
                        )
                        s == null -> SetupScreen(onBack = { screen = "menu" }, onOpenBuilder = { builderReturn = "play"; screen = "builder" }) { Holder.lastWasQuick = false; Holder.session = it; session = it }
                        // after a quick match's Game Over, "Quick match again" rolls another at the same size
                        else -> GameScreen(s, {
                            val again = Holder.lastWasQuick && s.prompt is Prompt.GameOver
                            leaveGame()
                            if (again) screen = "quick"
                        }) { n -> Holder.session = n; session = n }
                    }
                    }
                }
            } }
        }
    }

    /** BUILD-3c: the update check runs each time the app comes to the screen (every open and every return), not only when the activity is created. */
    override fun onStart() {
        super.onStart()
        UpdateCheck.start(this)
    }

    override fun onDestroy() {
        if (isFinishing) Holder.session?.stop()
        super.onDestroy()
    }
}

// ---------------------------------------------------------------- calculator (the main menu is in Menu.kt, APP-111; Warband vs warband in Versus.kt, APP-125)

@Composable
fun CalculatorScreen(onBack: () -> Unit) {
    ScreenFrame(Tr.t("ui.menu.calc"), onBack) {
        AndroidView(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    loadUrl("file:///android_asset/calculator.html")
                }
            },
        )
    }
}


// ---------------------------------------------------------------- setup

