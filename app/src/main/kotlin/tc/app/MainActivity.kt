package tc.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CrashLog.install(this)   // APP-121: an uncaught error is written to files/last-crash.txt before the app closes
        Settings.load(this)
        AndroidSounds.start(this)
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
        AndroidSounds.shown(true)
        UpdateCheck.start(this)
    }

    override fun onStop() {
        AndroidSounds.shown(false)
        Holder.saver?.auto()   // APP-249: the system may end the app from here on
        super.onStop()
    }

    override fun onDestroy() {
        // APP-108: a match over the network can be resumed, so its player only goes away
        if (isFinishing) if (Online.now != null) { Online.suspend(); Holder.session = null } else if (Holder.session != null) {
            // APP-249: closed for good: the next open starts at the menu, where Load match has the match's autosave
            Holder.saver?.leave(); Holder.session?.stop()
            Holder.saver = null; Holder.title = null; Holder.campaignGame = null; Holder.session = null
        }
        super.onDestroy()
    }
}
