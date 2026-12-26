@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class)
package tc.app

import androidx.compose.runtime.Composable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.suspendCancellableCoroutine
import tc.engine.campaign.Campaign
import tc.engine.campaign.CampaignAi
import tc.engine.campaign.CampaignPhase
import tc.engine.campaign.Campaigns
import tc.engine.data.GameData
import tc.engine.i18n.Tr
import tc.engine.play.net.DiceCheck
import tc.engine.play.net.PageJob
import tc.engine.play.net.RemoteSession
import tc.engine.play.net.WebBatch
import tc.engine.play.net.WebDesk
import tc.engine.play.net.checkInWorker
import tc.engine.play.net.readText
import tc.engine.roster.Rosters
import tc.engine.sim.BatchJob
import tc.engine.sim.BatchResult
import tc.engine.sim.MapIo
import tc.engine.sim.MapLayout
import tc.engine.sim.TableCheck
import tc.engine.sim.randomTable
import kotlin.coroutines.resume
import kotlin.random.Random

// APP-118: the web page's side of Device.kt.

private fun toClipboard(text: String) { js("""{
    if (navigator.clipboard) navigator.clipboard.writeText(text).catch(e => console.warn('not copied: ' + e));
}""") }

/** A message over the page's canvas, taken away after [ms]. Not in `body`: Compose puts a shadow root there, which hides what is added to it. */
private fun showToast(text: String, ms: Int) { js("""{
    const d = document.createElement('div');
    d.textContent = text; d.setAttribute('role', 'status');
    d.style.cssText = 'position:fixed;left:50%;bottom:48px;transform:translateX(-50%);max-width:80%;padding:10px 16px;border-radius:8px;background:#2b2b2b;color:#f0e8d8;font:14px sans-serif;z-index:1000;pointer-events:none';
    document.documentElement.appendChild(d); setTimeout(() => d.remove(), ms);
}""") }

private fun saveFile(name: String, text: String, mime: String) { js("""{
    const url = URL.createObjectURL(new Blob([text], { type: mime }));
    const a = document.createElement('a'); a.href = url; a.download = name; document.body.appendChild(a); a.click(); a.remove();
    setTimeout(() => URL.revokeObjectURL(url), 10000);
}""") }

/** The browser's own share sheet on a phone or tablet; elsewhere, or where it has none, [copy]. */
private fun sendText(title: String, text: String, copy: () -> Unit) { js("""{
    if (navigator.share && matchMedia('(pointer: coarse)').matches) navigator.share({ title, text }).catch(e => { if (e.name !== 'AbortError') copy(); });
    else copy();
}""") }

private fun pickFile(onText: (String) -> Unit) { js("""{
    const i = document.createElement('input'); i.type = 'file'; i.accept = '.json,.txt,application/json,text/plain';
    i.onchange = () => { const f = i.files[0]; if (f) f.text().then(t => onText(t)); };
    i.click();
}""") }

/** A file name made of [name]: what no system takes in one is left out. */
internal fun fileNameOf(name: String): String = name.filter { it >= ' ' && it !in "\\/:*?\"<>|" }.trim().trimEnd('.').ifEmpty { "warband" }.take(80)

internal object SiteDevice : Device {
    private val crashes = LocalPrefs("crash")
    override fun prefs(name: String): Prefs = LocalPrefs(name)
    /** Written with the site ([webSite] in `app/build.gradle.kts`). */
    override val version: String by lazy { runCatching { readText("version.txt") }.getOrNull()?.trim()?.ifEmpty { null } ?: Tr.t("ui.options.unknownVersion") }
    override val update: AppUpdate? get() = null   // the site is always its newest version
    override val phone get() = false
    override val passAndPlay get() = false
    private val desk = WebDesk(WORKER, RESOURCES)
    /** The Worker's answer to [job], or null when it has none; a job nobody waits for any more is dropped. */
    private suspend fun ask(job: PageJob): String? = suspendCancellableCoroutine { c -> val drop = desk.ask(job) { c.resume(it) }; c.invokeOnCancellation { drop() } }
    override suspend fun checkMap(l: MapLayout) = ask(PageJob(PageJob.Kind.MAP_CHECK, MapIo.toJson(l)))?.let { TableCheck.decode(it) } ?: TableCheck.of(l)
    override suspend fun randomMap(): MapLayout {
        val seed = Random.nextLong()
        return ask(PageJob(PageJob.Kind.MAP_RANDOM, "$seed"))?.let { MapIo.fromJson(it) } ?: randomTable(seed, checked = false)
    }
    override suspend fun armsOf(id: String) = ask(PageJob(PageJob.Kind.BOUGHT, id))?.let { t -> t.split('\n').filter { it.isNotEmpty() } } ?: Rosters.arms(Holder.data, id)
    override suspend fun playPhase(c: Campaign) = ask(PageJob(PageJob.Kind.PHASE, Campaigns.toJson(c)))?.let { Campaigns.fromJson(it) }?.let { CampaignPhase.view(Holder.data, it) } ?: CampaignAi.play(Holder.data, c)
    override fun holdWorker() = desk.hold()
    /** APP-109: the relay's address, written with the site; without one Play online is not shown. */
    override val relay: Relay? by lazy { runCatching { readText("relay.txt") }.getOrNull()?.trim()?.ifEmpty { null }?.let { WebRelay(it) } }
    override fun hostTable(scope: CoroutineScope, events: HostTable.Events): HostTable = WorkerTable(events)
    override fun checkDice(s: RemoteSession, done: (DiceCheck?) -> Unit) = s.checkDice({ r, tell -> checkInWorker(WORKER, RESOURCES, r, tell) }, done)
    override val hidden = setOf("library")   // it stays on Android (its PDF reader)
    fun saveCrash(thread: String, stack: String) = crashes.put("last", "Version: $version\nThread: $thread\n\n" + stack.trimEnd() + "\n")
    override fun crash(): String? = crashes.string("last")
    override fun clearCrash() = crashes.clear()
    override fun copy(text: String) = toClipboard(text)
    override fun toast(text: String, long: Boolean) = showToast(text, if (long) 3500 else 2000)
    override fun share(s: Shared) = saveFile(fileNameOf(s.fileName) + ".json", s.fileText, "application/json")
    override fun shareText(title: String, text: String) = sendText(title, text) { copy(text); toast(Tr.t("ui.online.copied")) }
    override val openTextFile: (((String) -> Unit) -> Unit) = { onText -> pickFile(onText) }
}

internal actual fun playBatch(data: GameData, job: BatchJob, progress: (Int) -> Unit, failed: (String) -> Unit, done: (BatchResult) -> Unit): () -> Unit =
    WebBatch(WORKER, RESOURCES, job, progress, failed) { done(job.result(data, it)) }::close

internal actual fun playRivals(data: GameData, game: tc.engine.campaign.RivalGame, failed: (String) -> Unit, done: (List<tc.engine.campaign.MatchReport>) -> Unit) { tc.engine.play.net.WebRivals(WORKER, RESOURCES, game, failed, done) }

@Composable
internal actual fun rememberDevice(): Device = SiteDevice
