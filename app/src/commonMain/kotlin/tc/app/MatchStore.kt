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
import kotlin.coroutines.resume

/** APP-211: what came of saving a match. */
internal enum class SaveResult { SAVED, LIST_FULL, NO_ROOM }

/**
 * APP-211: the saved matches, in the device's saved values "matches": for each its entry in the list ([SavedMatch]) under its id, and the match itself
 * ([MatchRecord]) under "<id>.match". What the match being played is called is there too ([play]), so it outlives the app being closed.
 */
internal object MatchStore {
    const val MAX = 10
    private const val MATCH = ".match"
    private const val NOW = "now.title"
    private fun prefs(d: Device) = d.prefs("matches")

    /** Newest first. */
    fun all(d: Device): List<SavedMatch> =
        prefs(d).all().filterKeys { !it.endsWith(MATCH) && it != NOW }.mapNotNull { (_, v) -> (v as? String)?.let(SavedMatch::decode) }.sortedByDescending { it.at }

    /** Keeps [m] with its match, in place of an earlier save of it; what was kept before stays when there is no room. */
    fun save(d: Device, m: SavedMatch, record: String): SaveResult {
        val there = all(d).map { it.id }
        val again = m.id in there
        if (!again && there.size >= MAX) return SaveResult.LIST_FULL
        // the match first: it is the one a small browser storage may refuse
        if (runCatching { prefs(d).put(mapOf(m.id + MATCH to record, m.id to m.encode())) }.isSuccess) return SaveResult.SAVED
        if (!again) delete(d, m.id)
        return SaveResult.NO_ROOM
    }

    fun record(d: Device, id: String): String? = prefs(d).string(id + MATCH)
    fun delete(d: Device, id: String) = prefs(d).put(mapOf(id to null, id + MATCH to null))
    /** [m] did not come back the same: it stays in the list, marked. */
    fun refuse(d: Device, m: SavedMatch) { runCatching { prefs(d).put(m.id, m.copy(refused = true).encode()) } }

    /** The match played now is [title]. */
    fun play(d: Device, title: MatchTitle) { runCatching { prefs(d).put(NOW, title.encode()) } }
    fun playing(d: Device): MatchTitle? = prefs(d).string(NOW)?.let(MatchTitle::decode)
}

/** APP-211: a match as far as its last answer, and what takes its seat again where a Worker plays it. */
internal class Kept(val record: MatchRecord, val ticket: SeatTicket? = null)

/** APP-211: saves and loads a match where this platform plays it: here ([DeviceKeeper]), or on the web in a Worker. */
internal interface MatchKeeper {
    /** [s] as far as its last answer; null while there is nothing to save yet, or an Undo is being played again. */
    fun record(s: GameDriver): Kept?
    /** Plays [record] again and gives the game at its next choice; null when it does not come back the same. An [IllegalStateException] says what else went wrong. */
    suspend fun load(record: String, ticket: SeatTicket?): GameDriver?
}

internal object DeviceKeeper : MatchKeeper {
    override fun record(s: GameDriver): Kept? = (s as? InteractiveSession)?.takeIf { !it.catchingUp && it.mark != null }?.let { Kept(MatchRecord(it, MatchPapers.of(it))) }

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

/** APP-211: saves the match [s] for the pause screen, and forgets its save when it is over. */
internal class MatchSaver(private val device: Device, private val s: GameDriver, private val keeper: MatchKeeper) {
    @OptIn(kotlin.time.ExperimentalTime::class)
    fun save() {
        val kept = keeper.record(s) ?: return device.toast(Tr.t("ui.saves.wait"))
        val r = kept.record; val v = s.view
        val title = MatchStore.playing(device) ?: MatchTitle("", r.scenario.name, r.warbands[r.humanSide].name, r.warbands[1 - r.humanSide].name, r.people.size > 1)
        val m = SavedMatch(SavedMatch.idOf(r), device.version, kotlin.time.Clock.System.now().toEpochMilliseconds(), title, v.turn, v.maxTurns, listOf(v.vpMine, v.vpTheirs), kept.ticket)
        when (MatchStore.save(device, m, r.encode())) {
            SaveResult.SAVED -> device.toast(Tr.t("ui.saves.saved"))
            SaveResult.LIST_FULL -> device.toast(Tr.t("ui.saves.listFull", "n" to MatchStore.MAX), long = true)
            SaveResult.NO_ROOM -> device.toast(Tr.t("ui.saves.noRoom"), long = true)
        }
    }

    /** BUILD-1: a campaign game goes on again after its end, by an Undo. */
    fun live() { Holder.campaignGame?.let { CampaignStore.match(device, s, it, over = false) } }

    fun over() { Holder.campaignGame?.let { CampaignStore.match(device, s, it, over = true) }; if (MatchStore.all(device).isNotEmpty()) keeper.record(s)?.let { MatchStore.delete(device, SavedMatch.idOf(it.record)) } }
}

/** Null where a match cannot be saved: the pause screen then has no button for it. */
internal val LocalMatchSaver = staticCompositionLocalOf<MatchSaver?> { null }
