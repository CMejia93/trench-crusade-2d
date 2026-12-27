package tc.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import tc.engine.campaign.Campaign
import tc.engine.campaign.CampaignAi
import tc.engine.campaign.PhaseView
import tc.engine.data.GameData
import tc.engine.play.InteractiveSession
import tc.engine.play.net.DiceCheck
import tc.engine.play.net.RemoteSession
import tc.engine.play.net.MatchTitle
import tc.engine.roster.Roster
import tc.engine.roster.Rosters
import tc.engine.roster.Templates
import tc.engine.sim.BatchJob
import tc.engine.sim.BatchResult
import tc.engine.sim.MapLayout
import tc.engine.sim.Personality
import tc.engine.sim.Scenario
import tc.engine.sim.TableCheck
import tc.engine.sim.Warband
import tc.engine.sim.randomTable
import kotlin.random.Random

/*
 * APP-118 part 2: what the setup and menu screens need of the device they run on (Android, or a web page): saved values, the clipboard, sharing, short
 * messages. The match screen's own needs are in Platform.kt.
 */

/** A warband to give to another app or person: [text] as an Android share sends it ([mime], [subject]); [fileText] as the file [fileName] the web saves. */
internal class Shared(val title: String, val text: String, val mime: String, val subject: String?, val fileName: String, val fileText: String)

/** A newer version of the app than the one in use: "0.2.150" and the pages to get it from; the first one that opens is used. */
internal class AppUpdate(val version: String, val urls: List<String>)

internal interface Device {
    /** The saved values kept under [name]: "options", "rosters", "tables", "matches".... */
    fun prefs(name: String): Prefs
    /** "0.2.136 (136)": the version name and code (BUILD-3a; the code is the commit count). */
    val version: String
    /** The newer version to offer in the menu, or null (BUILD-3c); a screen that reads it is redrawn when it changes. */
    val update: AppUpdate?
    /** A phone or tablet, with the display options (orientation, full screen, screen kept on). */
    val phone: Boolean
    /** The menu's screens this device does not have ([MenuModel.Tile.screen]). */
    val hidden: Set<String>
    /** APP-161: a match can be played by two people here (not on the web page, whose game runs in a Worker for one seat). */
    val passAndPlay: Boolean get() = true
    /*
     * APP-241: long work beside the screen: on Android another thread, on the web page, which has one, the engine's Worker (or the page itself, held for that
     * long, where the Worker cannot start).
     */
    suspend fun checkMap(l: MapLayout): TableCheck = withContext(Dispatchers.Default) { TableCheck.of(l) }
    /** A table made at random ([randomTable]), wherever it can be one the generator accepts. */
    suspend fun randomMap(): MapLayout = withContext(Dispatchers.Default) { randomTable(Random.nextLong(), checked = true) }
    /** The weapons a model can buy ([Rosters.arms]). */
    suspend fun armsOf(id: String): List<String> = withContext(Dispatchers.Default) { Rosters.arms(Holder.data, id) }
    /** The Campaign Phase of [c] played on by the rivals ([CampaignAi.play]). */
    suspend fun playPhase(c: Campaign): PhaseView = withContext(Dispatchers.Default) { CampaignAi.play(Holder.data, c) }
    /** More of this work is to come: what does it stays ready until what this returns is called. */
    fun holdWorker(): () -> Unit = {}
    /** APP-108: the way to a player on another device; null: Play online is not offered. */
    val relay: Relay? get() = null
    /** APP-109: what plays the matches this device hosts for a player on another. */
    fun hostTable(scope: CoroutineScope, events: HostTable.Events): HostTable = HereTable(scope, events)
    /** APP-109: whether the dice of [s], a match that is over, were the ones agreed on ([RemoteSession.checkDice]); called away from the UI thread, as [done] is. */
    fun checkDice(s: RemoteSession, done: (DiceCheck?) -> Unit) = done(s.checkDice())
    /** APP-121: the last crash or stopped game, or null. */
    fun crash(): String?
    fun clearCrash()
    /** Puts [text] on the clipboard. */
    fun copy(text: String)
    /** A short message that goes by itself. */
    fun toast(text: String, long: Boolean = false)
    /** Offers [s] to other apps (Android), or saves it as a file (web). */
    fun share(s: Shared)
    /** APP-109: gives a short [text] to another person: an Android share, or on the web the browser's own, else the clipboard. */
    fun shareText(title: String, text: String) = share(Shared(title, text, "text/plain", null, "$title.txt", text))
    /** Lets the player pick a text file and gives its text; null where a warband comes as pasted text only. */
    val openTextFile: (((String) -> Unit) -> Unit)?
}

/** BUILD-1: plays a game of two rivals of a campaign away from the UI thread; [done] or [failed] is called on it. */
internal expect fun playRivals(data: GameData, game: tc.engine.campaign.RivalGame, failed: (String) -> Unit, done: (List<tc.engine.campaign.MatchReport>) -> Unit)

/** APP-241: [Device.holdWorker] for as long as the screen that calls this is open. */
@Composable
internal fun HoldWorker(device: Device) = DisposableEffect(Unit) { val end = device.holdWorker(); onDispose { end() } }

/** This platform's [Device]. */
@Composable
internal expect fun rememberDevice(): Device

/**
 * Plays the games of Warband vs warband away from the UI thread (on Android several threads, on the web several Workers); [done] or [failed] (with the reason)
 * is called on the UI thread, and [progress] with the number of games played so far where it is known (the web). What it returns ends the games early, where that can be done.
 */
internal expect fun playBatch(data: GameData, job: BatchJob, progress: (Int) -> Unit, failed: (String) -> Unit, done: (BatchResult) -> Unit): () -> Unit

/** A match against the AI, or with both sides in [seats] of two people on this device (APP-161), as a menu screen set it up, everything random in it already drawn. Android plays it here ([session]), the web page in its Worker. */
class NewMatch(val mine: Roster, val theirs: Roster, val scenario: Scenario, val seed: Long, val humanSide: Int, val style: Personality, val manualDeploy: Boolean, val seats: Set<Int> = setOf(humanSide), val format: String = "",
    /** BUILD-1: the warbands of a campaign game by side, which no [Roster] can hold ([mine] and [theirs] only name them), and the game it is. */
    val bands: List<Warband>? = null, val campaign: String? = null) {
    /** APP-211: what a list of matches calls it. */
    val title: MatchTitle get() = MatchTitle(format, scenario.name, mine.name.removePrefix(Templates.PREFIX), theirs.name.removePrefix(Templates.PREFIX), seats.size > 1, campaign)
    /** The sides' names in the match: You and AI, or each warband's own, told apart when they are the same. */
    val names: Pair<String, String> get() {
        if (seats.size == 1) return "You" to "AI"
        val a = mine.name.removePrefix(Templates.PREFIX); val b = theirs.name.removePrefix(Templates.PREFIX)
        return if (a != b) a to b else "$a (1)" to "$b (2)"
    }
    fun session(data: GameData): InteractiveSession = Settings.applyTo(
        InteractiveSession(data, bands?.get(humanSide)?.copy(name = names.first) ?: Rosters.warband(data, mine, names.first), bands?.get(1 - humanSide)?.copy(name = names.second) ?: Rosters.warband(data, theirs, names.second), scenario, seed, humanSide, style, manualDeploy, blessingPrompts = true, seats = seats),
    )
}
