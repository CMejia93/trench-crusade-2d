package tc.app

import android.os.Bundle
import android.webkit.WebView
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import tc.engine.i18n.Tr

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CrashLog.install(this)   // APP-121: an uncaught error is written to files/last-crash.txt before the app closes
        Settings.load(this)
        if (!Holder.defaultsApplied) { Settings.applyDefaultsToSetup(); Holder.defaultsApplied = true }
        setContent {
            val platform = remember { AndroidPlatform(this@MainActivity) }
            CompositionLocalProvider(LocalLang provides Settings.lang, LocalPlatform provides platform) {
                TcTheme {
                    var readerBook by remember { mutableStateOf<Book?>(null) }     // the Library book being read (APP-55)
                    AppRoot(start = { m, begin -> begin(m.session(Holder.data)) }) { shown, go ->
                        val book = readerBook
                        when {
                            shown == "sim" -> SimScreen { go("menu") }
                            shown == "calc" -> CalculatorScreen { go("menu") }
                            shown == "reader" && book != null -> PdfReaderScreen(book) { go("library") }
                            else -> LibraryScreen(onBack = { go("menu") }, onOpen = { readerBook = it; go("reader") })
                        }
                    }
                }
            }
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
