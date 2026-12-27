package tc.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import tc.engine.data.GameData
import tc.engine.i18n.Tr
import tc.engine.roster.Roster
import tc.engine.sim.BatchJob
import tc.engine.sim.BatchResult
import tc.engine.sim.Personality
import tc.engine.sim.Scenario
import tc.engine.sim.Simulator

// APP-118: the Android side of Device.kt.

/** "0.2.136 (136)": the installed version name and code (BUILD-3a; the code is the commit count). */
fun appVersion(ctx: Context): String = runCatching {
    val p = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
    val code = if (android.os.Build.VERSION.SDK_INT >= 28) p.longVersionCode else @Suppress("DEPRECATION") p.versionCode.toLong()
    "${p.versionName} ($code)"
}.getOrDefault(Tr.t("ui.options.unknownVersion"))

/** The phone, through [ctx] (the activity's, so a share opens over it). */
internal class AndroidDevice(private val ctx: Context) : Device {
    override fun prefs(name: String): Prefs = SharedPrefs(ctx, name)
    override val version: String get() = appVersion(ctx)
    override val update: AppUpdate? get() = UpdateCheck.available?.let { AppUpdate(it.name, UpdateCheck.pages(it, UpdateCheck.installer(ctx))) }
    override val phone get() = true
    override val hidden: Set<String> get() = emptySet()
    override val relay: Relay? get() = if (RELAY_URL.isEmpty()) null else OkRelay
    override fun crash(): String? = CrashLog.read(ctx)
    override fun clearCrash() = CrashLog.clear(ctx)
    override fun copy(text: String) {
        (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Trench Crusade", text))
    }
    override fun toast(text: String, long: Boolean) { Toast.makeText(ctx, text, if (long) Toast.LENGTH_LONG else Toast.LENGTH_SHORT).show() }
    override fun share(s: Shared) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = s.mime; putExtra(Intent.EXTRA_TEXT, s.text)
            if (s.subject != null) putExtra(Intent.EXTRA_SUBJECT, s.subject)
        }
        ctx.startActivity(Intent.createChooser(send, s.title))
    }
    override val openTextFile: (((String) -> Unit) -> Unit)? get() = null
}

internal actual fun playBatch(data: GameData, job: BatchJob, progress: (Int) -> Unit, failed: (String) -> Unit, done: (BatchResult) -> Unit): () -> Unit {
    Thread {
        val r = runCatching {
            Simulator.runBatch(data, job.a, job.b, job.games, job.seed, Personality.byName(job.pa), Personality.byName(job.pb), scenario = Scenario.byId(job.scenario))
        }
        postToUi { r.fold(done) { failed(it.message ?: "$it") } }
    }.start()
    return {}
}

internal actual fun playRivals(data: GameData, game: tc.engine.campaign.RivalGame, failed: (String) -> Unit, done: (List<tc.engine.campaign.MatchReport>) -> Unit) {
    Thread { val r = runCatching { game.play(data) }; postToUi { r.fold(done) { failed(it.message ?: "$it") } } }.start()
}

@Composable
internal actual fun rememberDevice(): Device { val ctx = LocalContext.current; return remember(ctx) { AndroidDevice(ctx) } }

internal fun RosterStore.pool(ctx: Context): List<Roster> = pool(AndroidDevice(ctx))
