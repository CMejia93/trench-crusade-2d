package tc.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import tc.engine.data.GameData
import tc.engine.play.GameDriver
import tc.engine.play.net.MatchTitle
import tc.engine.sim.Personality
import tc.engine.sim.Scenario

/** Survives rotation and activity recreation; the game itself lives on its own thread. */
object Holder {
    var session: GameDriver? = null
    /** APP-249: what the lists call [session], when it is a match on this device; and what saves it. */
    var title: MatchTitle? = null
    internal var saver: MatchSaver? = null
    /** APP-206: the phone got very hot in this match, so its battery saver stays on (HeatGuard); an Undo, which makes a new [session], keeps it. */
    var hotMatch by mutableStateOf(false)
    /** APP-120: what the 3D table has given up in this match because the graphics card is slow ([SpeedGuard]). */
    var slowMatch by mutableStateOf(0)
    // Match setup choices, kept while the player visits the warband builder and comes back, and across restarts (APP-113, SetupPick).
    var setupScenario: Scenario = Scenario.I
    /** The map picked in the match setup; null = the scenario's own. */
    var setupMapId: String? = null
    var setupDucats: Int = tc.engine.roster.Rosters.MIN_BUDGET
    var setupStyle: Personality = Personality.BALANCED
    var setupManual: Boolean = true
    /** APP-161: the other side is played by a second person on this device, not by the AI. */
    var setupTwo: Boolean = false
    /** The edge you deploy on (APP-113: left, right or rolled at Start). */
    internal var setupEdge: Edge = Edge.LEFT
    var setupMine: String? = null
    /** The opponent's warband, or [RANDOM] to draw one at Start (APP-113). */
    var setupTheirs: String? = null
    /** With [setupTheirs] = [RANDOM]: the faction it is drawn from; null = any. */
    var setupTheirFaction: String? = null
    /** BUILD-1: the campaign on the screen, and the game of a campaign being played ([tc.engine.campaign.LiveGames.tag]). */
    var campaign: String? = null
    var campaignGame: String? = null
    /** The match being played came from Quick match: Game Over offers another at the same size (APP-14). */
    var lastWasQuick = false
    /** The saved options' defaults (AI style, ducats, base sizes) have been put into the match setup once for this process. */
    var defaultsApplied = false
    val data: GameData by lazy { GameData.loadBundled() }
}

/** Every scenario, in the book's order after the app's own (SCENARIOS-22). */
internal val SCENARIOS = Scenario.all
internal val STYLES = listOf(Personality.BALANCED, Personality.AGGRESSIVE, Personality.DEFENSIVE)
