package tc.app

import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import tc.engine.i18n.Tr
import tc.engine.play.GameDriver
import tc.engine.play.InteractiveSession
import tc.engine.play.Prompt
import tc.engine.play.net.MatchPapers
import tc.engine.play.net.MatchRecord
import tc.engine.play.net.MatchTitle
import tc.engine.play.net.SavedMatch
import tc.engine.play.net.SeatTicket
import tc.engine.platform.synchronized
import kotlin.concurrent.Volatile
import kotlin.coroutines.resume

/** APP-211: what came of saving a match. */
internal enum class SaveResult { SAVED, LIST_FULL, NO_ROOM }

/** APP-249: the two sets of matches a device keeps, each in its own saved values: those the player saved, and one autosave for each unfinished match. */
internal enum class SaveSet(val prefs: String) { SAVED("matches"), AUTO("autosaves") }

/** A saved match as the list has it, and the set it is in: the same match can be in both. */
internal class Listed(val m: SavedMatch, val set: SaveSet)

/**
 * APP-211: the saved matches, in the device's saved values ([SaveSet]): for each its entry in the list ([SavedMatch]) under its id, and the match itself
 * ([MatchRecord]) under "<id>.match".
 */
internal object MatchStore {
    const val MAX = 10
    /** APP-249: the autosaves kept. */
    const val MAX_AUTO = 3
    private const val MATCH = ".match"
    /** Until APP-249: the title of the match being played. */
    private const val NOW = "now.title"
    private fun prefs(d: Device, set: SaveSet) = d.prefs(set.prefs)

    /** Newest first. */
    fun all(d: Device, set: SaveSet = SaveSet.SAVED): List<SavedMatch> =
        prefs(d, set).all().filterKeys { !it.endsWith(MATCH) && it != NOW }.mapNotNull { (_, v) -> (v as? String)?.let(SavedMatch::decode) }.sortedByDescending { it.at }
    /** APP-249: both sets, newest first. */
    fun listed(d: Device): List<Listed> = SaveSet.entries.flatMap { set -> all(d, set).map { Listed(it, set) } }.sortedByDescending { it.m.at }

    /** Keeps [m] with its match, in place of an earlier save of it; what was kept before stays when there is no room. */
    fun save(d: Device, m: SavedMatch, record: String): SaveResult {
        val there = all(d).map { it.id }
        val again = m.id in there
        if (!again && there.size >= MAX) return SaveResult.LIST_FULL
        // the match first: it is the one a small browser storage may refuse
        if (runCatching { prefs(d, SaveSet.SAVED).put(mapOf(m.id + MATCH to record, m.id to m.encode())) }.isSuccess) return SaveResult.SAVED
        if (!again) delete(d, m.id)
        return SaveResult.NO_ROOM
    }

    /**
     * APP-249: keeps [m] as the autosave of its match. The first time it takes the place of the match it was started again from ([replaces]) and of an earlier
     * start of the same campaign game; past [MAX_AUTO], the one played longest ago goes, a refused one first. False when the device has no room: what was kept before stays.
     */
    fun autosave(d: Device, m: SavedMatch, record: String, replaces: String? = null): Boolean {
        val p = prefs(d, SaveSet.AUTO)
        val others = all(d, SaveSet.AUTO).filter { it.id != m.id }
        val (gone, kept) = others.partition { it.id == replaces || (m.title.campaign != null && it.title.campaign == m.title.campaign) }
        val out = gone + kept.sortedWith(compareBy({ !it.refused }, { it.at })).take((kept.size - (MAX_AUTO - 1)).coerceAtLeast(0))
        val keys = out.flatMap { listOf(it.id, it.id + MATCH) }
        val before = (keys + m.id + (m.id + MATCH)).associateWith { p.string(it) }
        if (runCatching { p.put(keys.associateWith { null } + mapOf(m.id + MATCH to record, m.id to m.encode())) }.isSuccess) return true
        // what is taken away goes first, so that everything fits again
        runCatching { p.put(before.filterValues { it == null }); p.put(before) }
        return false
    }

    fun record(d: Device, id: String, set: SaveSet = SaveSet.SAVED): String? = prefs(d, set).string(id + MATCH)
    fun delete(d: Device, id: String, set: SaveSet = SaveSet.SAVED) = prefs(d, set).put(mapOf(id to null, id + MATCH to null))
    /** [m] did not come back the same: it stays in the list, marked. */
    fun refuse(d: Device, m: SavedMatch, set: SaveSet = SaveSet.SAVED) { runCatching { prefs(d, set).put(m.id, m.copy(refused = true).encode()) } }

    /** The title an app before APP-249 kept for the match it played, taken out. */
    fun oldTitle(d: Device): MatchTitle? = prefs(d, SaveSet.SAVED).let { p -> p.string(NOW)?.let(MatchTitle::decode).also { p.put(NOW, null) } }
}

/** APP-211: a match as far as its last answer, and what takes its seat again where a Worker plays it. */
internal class Kept(val record: MatchRecord, val ticket: SeatTicket? = null)

/** APP-249: a match to autosave: its [id] in the lists, [at] (equal: nothing has come since), and the record as text, written when it is asked for. */
internal class AutoText(val id: String, val at: Any, val ticket: SeatTicket? = null, val text: () -> String)

/** APP-211: saves and loads a match where this platform plays it: here ([DeviceKeeper]), or on the web in a Worker. */
internal interface MatchKeeper {
    /** [s] as far as its last answer; null while there is nothing to save yet, or an Undo is being played again. */
    fun record(s: GameDriver): Kept?
    /** Plays [record] again and gives the game at its next choice; null when it does not come back the same. An [IllegalStateException] says what else went wrong. */
    suspend fun load(record: String, ticket: SeatTicket?): GameDriver?
    /** The id of [s] in the lists; null when it is not known yet. */
    fun id(s: GameDriver): String?
    /** APP-249: calls [news] whenever [s] has come further and can be autosaved, on whatever thread it is; null: no more. */
    fun follow(s: GameDriver, news: (() -> Unit)?)
    /** APP-249: [s] as far as it has come; null when there is nothing to autosave (yet, or any more). */
    fun auto(s: GameDriver): AutoText?
}

internal object DeviceKeeper : MatchKeeper {
    private fun ready(s: GameDriver) = (s as? InteractiveSession)?.takeIf { !it.catchingUp && it.mark != null }
    override fun record(s: GameDriver): Kept? = ready(s)?.let { Kept(MatchRecord(it, MatchPapers.of(it))) }
    override fun id(s: GameDriver): String? = (s as? InteractiveSession)?.let { SavedMatch.idOf(it.seed) }
    override fun follow(s: GameDriver, news: (() -> Unit)?) { (s as? InteractiveSession)?.onAsked = news }
    override fun auto(s: GameDriver): AutoText? = ready(s)?.takeIf { it.conceded == null && it.prompt !is Prompt.GameOver && it.prompt !is Prompt.Failed }
        ?.let { AutoText(SavedMatch.idOf(it.seed), it.answered.size to it.mark) { MatchRecord(it, MatchPapers.of(it)).encode() } }

    override suspend fun load(record: String, ticket: SeatTicket?): GameDriver? {
        val data = Holder.data
        val s = withContext(Dispatchers.Default) { runCatching { MatchRecord.decode(record, data)?.session(data) }.getOrNull() }
        s?.let { Settings.applyTo(it) }
        return suspendCancellableCoroutine { c ->
            // the answer always comes on the screen's thread, where the caller shows it
            if (s == null) { postToUi { if (c.isActive) c.resume(null) }; return@suspendCancellableCoroutine }
            c.invokeOnCancellation { s.stop() }
            s.listener = { p ->
                s.listener = null
                postToUi { if (c.isActive) { if (s.agrees && p !is Prompt.Failed) c.resume(s) else { s.stop(); c.resume(null) } } }
            }
            s.start()
        }
    }
}

/**
 * APP-211: saves the match [s] for the pause screen, and forgets its save when it is over. APP-249: also keeps its autosave up to date, from the start until
 * [leave]. [before]: the saver of the match [s] was swapped in for (an Undo, a Restart), or of the same match on a screen made again.
 */
internal class MatchSaver(private val device: Device, private val s: GameDriver, private val keeper: MatchKeeper, before: MatchSaver? = null) {
    // the game's thread and the screen's both save: one at a time, so the newest is written last
    private val writing: Any = before?.writing ?: Any()
    /** The match's autosave as it was last written; after a Restart, still the one of the match it replaces. */
    private var id: String? = before?.id
    /** How far the match was then. After an Undo or a Restart the keeper may still have the match as it was before it: that is not saved again. */
    private var at: Any? = before?.let { if (it.s === s) it.at else keeper.auto(s)?.at }
    private var told: Boolean = before?.told ?: false
    @Volatile private var over: Boolean = before?.takeIf { it.s === s }?.over ?: false

    init { before?.let { if (it.s !== s) keeper.follow(it.s, null) }; keeper.follow(s) { auto() } }

    @OptIn(kotlin.time.ExperimentalTime::class)
    private fun entry(id: String, title: MatchTitle, ticket: SeatTicket?): SavedMatch {
        val v = s.view
        return SavedMatch(id, device.version, kotlin.time.Clock.System.now().toEpochMilliseconds(), title, v.turn, v.maxTurns, listOf(v.vpMine, v.vpTheirs), ticket)
    }

    fun save() {
        val kept = keeper.record(s) ?: return device.toast(Tr.t("ui.saves.wait"))
        val r = kept.record
        val title = Holder.title ?: titleOf(r)
        when (MatchStore.save(device, entry(SavedMatch.idOf(r), title, kept.ticket), r.encode())) {
            SaveResult.SAVED -> device.toast(Tr.t("ui.saves.saved"))
            SaveResult.LIST_FULL -> device.toast(Tr.t("ui.saves.listFull", "n" to MatchStore.MAX), long = true)
            SaveResult.NO_ROOM -> device.toast(Tr.t("ui.saves.noRoom"), long = true)
        }
    }

    /** APP-249: writes the match's autosave, when it has come further since the last one; from any thread. */
    fun auto(): Unit = synchronized(writing) {
        if (over) return@synchronized
        val title = Holder.title ?: return@synchronized
        val a = keeper.auto(s)?.takeIf { it.at != at } ?: return@synchronized
        if (MatchStore.autosave(device, entry(a.id, title, a.ticket), a.text(), replaces = id)) { id = a.id; at = a.at }
        else if (!told) { told = true; postToUi { device.toast(Tr.t("ui.saves.noRoom"), long = true) } }
    }

    /** APP-249: the player goes back to the menu: the match stays as an autosave, with their last answer. */
    fun leave() { auto(); keeper.follow(s, null) }

    /** BUILD-1: a campaign game goes on again after its end, by an Undo. */
    fun live() { Holder.campaignGame?.let { CampaignStore.match(device, s, it, over = false) } }

    fun over() {
        Holder.campaignGame?.let { CampaignStore.match(device, s, it, over = true) }
        synchronized(writing) {
            over = true
            val ids = setOfNotNull(id, keeper.id(s))
            for (set in SaveSet.entries) for (m in MatchStore.all(device, set)) if (m.id in ids) MatchStore.delete(device, m.id, set)
        }
    }
}

/** What a match is called when nobody kept its title. */
internal fun titleOf(r: MatchRecord) = MatchTitle("", r.scenario.name, r.warbands[r.humanSide].name, r.warbands[1 - r.humanSide].name, r.people.size > 1)

/** Null where a match cannot be saved: the pause screen then has no button for it. */
internal val LocalMatchSaver = staticCompositionLocalOf<MatchSaver?> { null }
