@file:UseContextualSerialization(ModelState::class)   // a model crosses the wire as its id

package tc.engine.play.net

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.UseContextualSerialization
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json
import kotlinx.serialization.modules.SerializersModule
import tc.engine.i18n.Lang
import tc.engine.play.AutoSin
import tc.engine.play.EndNote
import tc.engine.play.Fx
import tc.engine.play.HistoryEntry
import tc.engine.play.NO_FAVOUR
import tc.engine.play.NoWrap
import tc.engine.play.PickedModel
import tc.engine.play.PlacedModel
import tc.engine.play.RollLook
import tc.engine.play.Prompt
import tc.engine.play.Query
import tc.engine.play.Reply
import tc.engine.play.SeatOptions
import tc.engine.play.SinPayment
import tc.engine.play.SufferingMode
import tc.engine.play.ViewState
import tc.engine.play.WrapChoice
import tc.engine.play.WrapMode
import tc.engine.roster.Roster
import tc.engine.sim.Action
import tc.engine.sim.Board
import tc.engine.sim.DeployChoice
import tc.engine.sim.InjurySpend
import tc.engine.sim.Look
import tc.engine.sim.MarkerTake
import tc.engine.sim.ModelState
import tc.engine.sim.Paved
import tc.engine.sim.Pavement
import tc.engine.sim.Pos
import tc.engine.sim.Pt
import tc.engine.sim.RollEvent
import tc.engine.sim.Scenario
import tc.engine.sim.Terrain
import tc.engine.sim.TerrainFeature
import tc.engine.sim.Warband

/**
 * APP-106: the messages between the device that plays a match (the host) and a seat on another device (docs/plans/2026-12-18-app-105-hosted-network-match.md).
 * Raise it when a message, or any class one holds (prompts, views, actions), changes shape: both sides must have the same.
 * 4 (MOVE-17 P7): tables have decks; an app from before them would read such a table without its bridges.
 * 5 (APP-183): a move may come in parts ([tc.engine.sim.Motion.Travel.part]).
 * 6 (APP-210): [ClientFrame.Concede], and a [tc.engine.play.Concession] tells a player who conceded from one who left.
 * 7 (APP-108): [HostFrame.Lobby], and another match between the same two ([HostFrame.Rematch], [ClientFrame.Rematch]).
 * 8 (RULES-22): [ViewState.smoke], and a Smokescreen asks for its quarter after deployment.
 * 9 (APP-201): [TerrainFeature.turn]. A match saved with 8 still opens ([MatchRecord.READS]): its pieces face the way they were made.
 * 10 (APP-209): [News.open], the roll of an attack being made; an app from before it would lose the whole message. A match saved with 9 still opens.
 * 11 (SCENARIOS-19): [ScenarioDto.valueWins] and [ViewState.valueWins]; an app from before it would score Elimination by VP. A match saved with 10 still
 * opens and ends by the scoring it began with.
 * 12 (RULES-34): [ViewState.silver], [HostFrame.Asked.silverNext] and [OptionsDto.silverNext], the Piece of Silver. A match saved with 11 still opens.
 * 13 (SCENARIOS-20): [BoardDto.paving], [TerrainFeature.floor] and [TerrainFeature.dress], the roads, floors and new pieces of a table. A match saved with 12 still opens, with none.
 * 14 (SCENARIOS-22): [ScenarioDto.rules], [ViewState.picks] and [ViewState.picksTheirs]. A match saved with 13 still opens.
 * 15 (SCENARIOS-23): the scene's markers, roles and reinforcements in [ViewState], and [Prompt.Deploy.places] and [Prompt.Deploy.arriving]. A match saved with 14 still opens.
 * 16 (SIM-63): [tc.engine.play.MarkerView.height]. A match saved with 15 still opens.
 * 17 (SCENARIOS-29): new kinds of [tc.engine.sim.Look], [Pavement] and [tc.engine.sim.Dress], a battlefield's pieces. A match saved with 16 still opens.
 * 18 (SCENARIOS-24): [Prompt.PickForce], Mine Markers in [ViewState.markers], [ViewState.leftSide] and [ViewState.leftOut]. A match saved with 17 still opens.
 * 19 (APP-242): [ViewState.sectionOwners]. A match saved with 18 still opens.
 * 20 (SCENARIOS-26): [tc.engine.play.ModelView.neutral] and [tc.engine.play.ModelView.lift], and a Dragon's rules in [ScenarioDto.rules]. A match saved with 19 still opens.
 * 21 (SCENARIOS-25): [tc.engine.sim.Deck.solid] and [tc.engine.sim.Dress.EMBANKMENT], the wagon on a bridge and the embankments of V. A match saved with 20 still opens.
 * 22 (SCENARIOS-29): [BoardDto.setting] and new kinds of [tc.engine.sim.Dress], how a place looks. A match saved with 21 still opens.
 * 23 (SCENARIOS-25): a train's rules in [ScenarioDto.rules], its doors, crates and gun in [tc.engine.play.MarkerView]. A match saved with 22 still opens.
 * 24 (APP-253): [Fx.leadMs], [HostFrame.LookEvent] and [ClientFrame.Pace.leadMs], the camera before the dice. A match saved with 23 still opens.
 * 25 (APP-255): [Warband.faction] and [Warband.variant]. A match saved with 24 still opens, with none.
 * 26 (SCENARIOS-27): the pits in [ScenarioDto.rules], [tc.engine.play.MarkerView.count], [tc.engine.sim.ForceCard.side] and [tc.engine.sim.Dress.ICHOR_PIT]. A match saved with 25 still opens.
 * 27 (SCENARIOS-28): [ScenarioDto.zoneRight] and [BoardDto.zoneRight], the gas mines and the Bunkers in [ScenarioDto.rules], [tc.engine.sim.SceneMarkerKind.CLOUD] and the kinds after it. A match saved with 26 still opens.
 * 28 (SCENARIOS-33): more kinds of [tc.engine.sim.Setting] and of [tc.engine.sim.Dress]: the six real places in their own look. A match saved with 27 still opens.
 * 29 (SCENARIOS-31): a new kind of [tc.engine.sim.Dress], graves. A match saved with 28 still opens.
 * 30 (SIM-68): a model sees over and past a landmark and lava ([tc.engine.sim.LandmarkShape]): both players' apps must judge sight alike. A match saved with 29 still opens when
 * it comes back the same, like one from before any other change of the rules ([tc.engine.play.InteractiveSession.agrees]).
 * 31 (SIM-70): the solid parts of terrain block sight ([tc.engine.sim.SolidParts]): both players' apps must judge sight alike. A match saved with 30 still opens when it comes back the same.
 * 32 (APP-269): a Command (Slavemaster, Hegemon's Will) is answered as the ACTION it is: [tc.engine.play.Prompt.PickAction.command]. A match saved with 31 still opens when it comes
 * back the same; one with a commanded Move or attack may not.
 * 33 (SIM-71): Cover only from a piece that hides part of the body: both players' apps must judge Cover alike. A match saved with 32 still opens when it comes back the same.
 * 34 (SIM-69): low cover, walls and wrecks block Line of Sight and give Cover as they are drawn: both players' apps must see alike. A match saved with 33 still opens when it comes back the same.
 * 35 (APP-273): the D6 of Shooting into Melee is a roll of its own and the target card warns of it (new fields on the wire). A match saved with 34 still opens when it comes back the same.
 * 36 (APP-281): [OptionsDto.autoSuccess], [OptionsDto.pickDice] and [Prompt.PickDice], a developer's dice, never in a match over a network. A match saved with 35 still opens.
 * 37 (APP-285): [ClientFrame.FxHold], for the screen whose camera follows a shot slowed ([Fx.slowMs]). A match saved with 36 still opens.
 * 38 (APP-286): [tc.engine.play.Prompt.PickAction.blockedCharges], and a Charge with no Melee Weapon names its target. A match saved with 37 still opens.
 * 39 (MOVE-28): [tc.engine.sim.Action.Charge.rough], a Charge over obstacles. A match saved with 38 still opens when it comes back the same.
 * 40 (APP-287): [tc.engine.play.Prompt.PickAction.blockedShots]. A match saved with 39 still opens.
 * 41 (MOVE-29): every way over more than 1" is a Climb: both players' apps must find the same routes. A match saved with 40 still opens when it comes back the same; one with a
 * move that went over a tall piece with no roll may not.
 * 42 (APP-288): [tc.engine.sim.Motion.Travel.target], and [HostFrame.LookEvent] before every roll with no animation. A match saved with 41 still opens; one with a Wrack with Pain,
 * whose roll now names the model it is made for, may not.
 * 43 (APP-292): [tc.engine.play.Option.endsAt], where a Charge would end. A match saved with 42 still opens.
 * 44 (MOVE-30): stepping 3" down over a low piece is a Fall: both players' apps must find the same routes. A match saved with 43 still opens when it comes back the same.
 * 45 (APP-295): [tc.engine.play.PathView.hops], the gaps a path goes over. A match saved with 44 still opens.
 * 46 (RULES-42): allOrNone in [tc.engine.play.Prompt.SpendOnAttack], SpendOnTest and SpendOnInjury: Overindulgence is asked about. A match saved with 45 still opens; one with a
 * Gluttony warband that spent Blood Markers may not.
 * 47 (APP-270): [tc.engine.sim.Command.CHARGE]; Hegemon's Will is ordered with a bare word and asks whose Infection Marker comes off. A match saved with 46 still opens; one with a
 * commanded Move may not.
 * 48 (APP-290): [tc.engine.sim.Motion.Special.failed]. A match saved with 47 still opens.
 * 49 (APP-299): the wrecks and guns have another shape, which is what blocks sight, a gun deck is laid out another way, and there are more kinds of [tc.engine.sim.Dress]: both players' apps must see alike. A match saved with 48 still opens; one with a shot past such a piece may not.
 * 50 (APP-299): the same again for crates, ammunition boxes, shells and the landship, with more kinds of [tc.engine.sim.Dress]. A match saved with 49 still opens; one with a shot past such a piece may not.
 */
const val PROTOCOL = 50
/** APP-285: the most a seat's screen can make the game wait on top of an animation's own time ([ClientFrame.FxHold]). */
const val HOLD_MAX_MS = 5_000

/** APP-107: a side that has sent nothing for this long sends a Ping, so the other knows the line is alive. */
const val PING_MS = 15_000L
/** APP-107: a line on which nothing has come for this long (two Pings and some) is taken as gone. */
const val SILENT_MS = 40_000L
/** APP-107: how long a player may be away before the other may claim the win (they may as well wait). */
const val CLAIM_MS = 120_000L

/** Host to client. [seq] counts them from 1. */
@Serializable class HostMessage(val seq: Int, val frame: HostFrame)

@Serializable sealed interface HostFrame {
    /** APP-107: the answer to [ClientFrame.Hi]: the host's secret half of the seed, sealed ([FairDice.commitment]) before the client sends its own half. */
    @Serializable data class Offer(val version: Int, val rules: String, val commitment: String) : HostFrame
    /** APP-108: the client's [ClientFrame.Join] is taken: whom it will play and what, to show until the host starts. [scenario]: its id; [table], [format]: as the host's screen names them. */
    @Serializable data class Lobby(val name: String, val roster: Roster, val scenario: String, val table: String, val format: String) : HostFrame
    /** APP-108: after the end, the host offers the same match again, or takes the client's offer: its new secret, sealed. The client agrees with a [ClientFrame.Rematch] that has a nonce, and a new [Hello] follows. */
    @Serializable data class Rematch(val commitment: String) : HostFrame
    /**
     * The match, once the client has joined: which [seat] it has, the sides people play, both open lists by side, the scenario and the table at the start.
     * [key] is this seat's own: with it the client takes the seat back ([ClientFrame.Resume]).
     */
    @Serializable data class Hello(
        val version: Int, val rules: String, val matchId: String, val seat: Int, val people: Set<Int>, val warbands: List<Warband>, val scenario: ScenarioDto,
        val board: BoardDto, val leftSide: Int, val key: String,
    ) : HostFrame
    /** APP-107: the host is on this line and has lost sight of the client, or has just resumed the match itself: the client answers with [ClientFrame.Resume]. */
    @Serializable data class Back(val matchId: String) : HostFrame
    /** APP-107: part of what the client missed, when it is much; the rest comes with the next view. */
    @Serializable data class Past(val news: News) : HostFrame
    /** APP-107: sent before the end of the match: the host's secret, every player's half of the seed by side, and the answers, to play the match again with. */
    @Serializable data class Proof(val secret: String, val nonces: Map<Int, String>, val played: Played) : HostFrame
    @Serializable data object Ping : HostFrame
    /** The table now, as this seat may see it ([News] fills in the long lists of [view]); [board] only when it has changed; [deeds] by side. */
    @Serializable data class View(val view: ViewState, val news: News, val deeds: List<Map<String, Int>>, val board: BoardDto? = null) : HostFrame
    /** What the seat sees now and, when it is the one asked, must answer, naming [promptId]. [blessNext], [blackHeartNext], [silverNext]: what is still set aside for its next roll.
     * [canUndo] (APP-117): the host would take an [ClientFrame.Undo] now. */
    @Serializable data class Asked(val promptId: Int, val prompt: Prompt, val blessNext: Int = 0, val blackHeartNext: Boolean = false, val silverNext: Boolean = false, val canUndo: Boolean = false, val autoSuccess: Boolean = false, val pickDice: Boolean = false) : HostFrame
    /** An animation to play, with the view sent just before it; [watching]: the seat's prompt has closed. */
    @Serializable data class FxEvent(val fx: Fx, val watching: Boolean) : HostFrame
    @Serializable data class EndNoteEvent(val note: EndNote, val watching: Boolean) : HostFrame
    /** The dice of the view sent just before it land on their own (APP-73). */
    @Serializable data object DiceEvent : HostFrame
    /** APP-253: the camera goes to the models of the dice that come next; answered as [DiceEvent] is, with [ClientFrame.DiceDone]. */
    @Serializable data class LookEvent(val look: RollLook) : HostFrame
    /** The answer to [ClientFrame.Ask]; null when it was not this seat's to ask now. */
    @Serializable data class QueryReply(val id: Int, val reply: Reply?) : HostFrame
    /** Something went wrong, in words; [fatal]: the match does not go on. */
    @Serializable data class Error(val message: String, val fatal: Boolean) : HostFrame
}

@Serializable sealed interface ClientFrame {
    /** APP-107: the first message: a player who wants to join; the host answers with an [HostFrame.Offer]. */
    @Serializable data class Hi(val version: Int, val rules: String, val lang: Lang = Lang.EN) : ClientFrame
    /** Who joins, with which warband, reading which language. [nonce]: the client's half of the seed, made up after the host's offer. */
    @Serializable data class Join(val version: Int, val rules: String, val name: String, val roster: Roster, val lang: Lang = Lang.EN, val nonce: String = "") : ClientFrame
    /**
     * APP-107: the player of the seat [key] opens is on this line again and has read every message up to [seq]. [have]: what it holds of the long lists;
     * null when it has nothing at all (its app was closed) and needs the [HostFrame.Hello] too. The host answers with the table and the open prompt as they are now.
     */
    @Serializable data class Resume(val version: Int, val rules: String, val matchId: String, val key: String, val seq: Int, val have: Have?, val options: OptionsDto?, val lang: Lang = Lang.EN) : ClientFrame
    @Serializable data object Ping : ClientFrame
    @Serializable data class Answer(val promptId: Int, val answer: AnswerDto) : ClientFrame
    @Serializable data class Options(val options: OptionsDto) : ClientFrame
    @Serializable data class Ask(val id: Int, val query: Query) : ClientFrame
    /** The seat's screen has played the animation, read the note, or shown the dice. */
    @Serializable data class FxDone(val fxId: Int) : ClientFrame
    /** APP-285: the seat's screen plays the animation [ms] longer than its own time. */
    @Serializable data class FxHold(val fxId: Int, val ms: Int) : ClientFrame
    @Serializable data class NoteDone(val noteId: Int) : ClientFrame
    @Serializable data object DiceDone : ClientFrame
    /** The pause screen; only a match against the AI stops for it. */
    @Serializable data class Pause(val on: Boolean) : ClientFrame
    /**
     * APP-117: takes the player's last model action back, or starts the match anew with other dice. The host answers with a new [HostFrame.Hello] and the
     * table as it is then. Like [Pace], only for a match against the AI whose host offers it ([SoloHost]); ignored in any other.
     */
    @Serializable data object Undo : ClientFrame
    @Serializable data object Restart : ClientFrame
    /** APP-117: how long the host's animations and pauses last ([tc.engine.play.InteractiveSession.pace], `endPauseMs`, `diceAnimation`, `leadMs`), also from the host's own seat (APP-109: [RoomHost]). */
    @Serializable data class Pace(val pace: Double, val endPauseMs: Int, val diceAnimation: Boolean, val leadMs: Int = 0) : ClientFrame
    /** Every message up to [seq] has arrived. */
    @Serializable data class Ack(val seq: Int) : ClientFrame
    /** APP-210: the player gives the match up and stays for its end. */
    @Serializable data object Concede : ClientFrame
    /** APP-108: the player wants the same match again. [nonce]: its half of the new seed, once the host's [HostFrame.Rematch] has come; empty before that. */
    @Serializable data class Rematch(val nonce: String = "") : ClientFrame
    /** The player leaves the match, and so gives it up. */
    @Serializable data object Leave : ClientFrame
}

/**
 * The lines of [ViewState.log] and [ViewState.history] and the rolls made since the last view sent: those lists only ever grow, so each entry goes once.
 * [logTo], [historyTo]: how many entries the whole log and history have with these, so what comes twice after a lost line is added once (APP-107);
 * [restart]: these lists start again, forget the old ones.
 */
@Serializable data class News(val log: List<String> = emptyList(), val history: List<HistoryEntry> = emptyList(), val rolls: List<RollEvent> = emptyList(), val logTo: Int = 0, val historyTo: Int = 0, val restart: Boolean = false,
    /** APP-209: what has been shown of the attack being made; the next News replaces it. */
    val open: List<RollEvent> = emptyList())

/** APP-107: what a client holds of the lists [News] adds to: lines of the log, entries of the history, and the id of its last roll. */
@Serializable data class Have(val log: Int, val history: Int, val roll: Int)

/** [SeatOptions] as the client sets them. */
@Serializable data class OptionsDto(
    val chargeWrapMode: WrapMode, val askBloodOnTests: Boolean, val askEvade: Boolean, val askBloodFrenzy: Boolean, val sufferingMode: SufferingMode,
    val perversionMode: SufferingMode, val askBlessing: Boolean, val blessNext: Int, val blackHeartNext: Boolean, val silverNext: Boolean = false,
    val autoSuccess: Boolean = false, val pickDice: Boolean = false,
) {
    constructor(o: SeatOptions) : this(o.chargeWrapMode, o.askBloodOnTests, o.askEvade, o.askBloodFrenzy, o.sufferingMode, o.perversionMode, o.askBlessing, o.blessNext, o.blackHeartNext, o.silverNext, o.autoSuccess, o.pickDice)
    fun applyTo(o: SeatOptions) {
        o.chargeWrapMode = chargeWrapMode; o.askBloodOnTests = askBloodOnTests; o.askEvade = askEvade; o.askBloodFrenzy = askBloodFrenzy; o.sufferingMode = sufferingMode
        o.perversionMode = perversionMode; o.askBlessing = askBlessing; o.blessNext = blessNext.coerceIn(0, 6); o.blackHeartNext = blackHeartNext; o.silverNext = silverNext
        o.autoSuccess = autoSuccess; o.pickDice = pickDice
    }
}

/** Every kind of answer a prompt takes ([tc.engine.play.GameDriver.answer]), with models by id. The host still checks each against the open prompt. */
@Serializable sealed interface AnswerDto {
    @Serializable data class Model(val id: Int) : AnswerDto
    @Serializable data class Place(val id: Int, val at: Pos, val pt: Pt? = null) : AnswerDto
    @Serializable data class PlaceBattery(val at: Pos) : AnswerDto
    @Serializable data object DeployRest : AnswerDto
    @Serializable data class Act(val action: Action) : AnswerDto
    @Serializable data class Number(val n: Int) : AnswerDto
    @Serializable data class YesNo(val yes: Boolean) : AnswerDto
    @Serializable data class Cell(val at: Pos) : AnswerDto
    @Serializable data class Ids(val ids: List<Int>) : AnswerDto
    @Serializable data class Takes(val takes: List<MarkerTake>) : AnswerDto
    @Serializable data class Wrack(val dice: Int, val blood: Int) : AnswerDto
    @Serializable data class Sin(val take: Map<Int, Int>) : AnswerDto
    @Serializable data object SinAuto : AnswerDto
    @Serializable data class Wrap(val to: Pos) : AnswerDto
    @Serializable data object StayPut : AnswerDto
    @Serializable data class Injury(val spend: InjurySpend) : AnswerDto
    @Serializable data object NoFavour : AnswerDto

    /** The answer as a [tc.engine.play.Step] keeps it: models by id ([PickedModel], [PlacedModel]), everything else as the session takes it. */
    fun toStep(): Any = when (this) {
        is Model -> PickedModel(id)
        is Place -> PlacedModel(id, at, pt)
        is PlaceBattery -> DeployChoice.PlaceBattery(at)
        DeployRest -> DeployChoice.Auto
        is Act -> action
        is Number -> n
        is YesNo -> yes
        is Cell -> at
        is Ids -> ids
        is Takes -> takes
        is Wrack -> dice to blood
        is Sin -> SinPayment(take)
        SinAuto -> AutoSin
        is Wrap -> WrapChoice(to)
        StayPut -> NoWrap
        is Injury -> spend
        NoFavour -> NO_FAVOUR
    }

    companion object {
        /** [a], an answer as the functions of [tc.engine.play.GameDriver] give it, or as a [tc.engine.play.Step] keeps it. */
        fun of(a: Any): AnswerDto = when (a) {
            is ModelState -> Model(a.id)
            is PickedModel -> Model(a.id)
            is DeployChoice.Place -> Place(a.model.id, a.at, a.pt)
            is PlacedModel -> Place(a.id, a.at, a.pt)
            is DeployChoice.PlaceBattery -> PlaceBattery(a.at)
            is DeployChoice.Auto -> DeployRest
            is Action -> Act(a)
            is Int -> Number(a)
            is Boolean -> YesNo(a)
            is Pos -> Cell(a)
            is List<*> -> if (a.isNotEmpty() && a.all { it is Int }) Ids(a.map { it as Int }) else Takes(a.map { it as MarkerTake })
            is Pair<*, *> -> Wrack(a.first as Int, a.second as Int)
            is SinPayment -> Sin(a.take)
            AutoSin -> SinAuto
            is WrapChoice -> Wrap(a.to)
            NoWrap -> StayPut
            is InjurySpend -> Injury(a)
            NO_FAVOUR -> NoFavour
            else -> throw IllegalArgumentException("no wire form for the answer ${a::class.simpleName}")
        }
    }
}

/** A [Scenario] without its table, which goes as a [BoardDto]. */
@Serializable data class ScenarioDto(
    val id: String, val name: String, val turns: Int, val morale: Boolean, val objectives: List<Pos>, val vpPerObjectiveEachTurn: Int, val deedVp: Map<String, Int>,
    val vpPerTenDucatsTaken: Boolean, val mapId: String?, val pointObjectives: List<Pos>, val unscoredDeeds: List<String>,
    val zoneDepth: Int = tc.engine.sim.Maps.ZONE, val infiltratorsNormal: Boolean = false, val valueWins: Boolean = false,
    val rules: tc.engine.sim.ScenarioRules = tc.engine.sim.ScenarioRules(),
    /** SCENARIOS-28: [Scenario.zoneRight]. */
    val zoneRight: Int = zoneDepth,
) {
    constructor(s: Scenario) : this(s.id, s.name, s.turns, s.morale, s.objectives, s.vpPerObjectiveEachTurn, s.deedVp, s.vpPerTenDucatsTaken, s.mapId, s.pointObjectives, s.unscoredDeeds, s.zoneDepth, s.infiltratorsNormal, s.valueWins, s.rules, s.zoneRight)
    fun scenario(board: Board) = Scenario(id, name, turns, morale, objectives, vpPerObjectiveEachTurn, deedVp, vpPerTenDucatsTaken, valueWins, { board }, mapId, pointObjectives, unscoredDeeds, zoneDepth, infiltratorsNormal, rules, zoneRight)
}

/**
 * A [Board] as it stands: the map, and what the match has put on it, burned or blown up (a [tc.engine.sim.MapDto] holds only the map it started from).
 * [terrain] and [looks] hold one letter for each cell, row by row.
 */
@Serializable data class BoardDto(
    val width: Int, val height: Int, val terrain: String, val ground: List<Int>, val obstacles: List<Int>, val looks: String, val trenches: List<List<Pos>> = emptyList(),
    val features: List<TerrainFeature> = emptyList(), val smoke: Set<Pos> = emptySet(), val pieces: Set<Pos> = emptySet(), val fire: Set<Pos> = emptySet(),
    val ladders: Set<Pos> = emptySet(), val elements: Map<Pos, String> = emptyMap(), val guns: Set<Pos> = emptySet(),
    val zoneDepth: Int = tc.engine.sim.Deployment.ZONE_DEPTH,
    /** SCENARIOS-11: the columns beyond the battlefield on each side ([Board.rim]). */
    val rim: Int = 0,
    /** SCENARIOS-12: the parapet columns between each zone and No Man's Land ([Board.parapet]). */
    val parapet: Int = 0,
    /** MOVE-17: the decks ([Board.decks]). */
    val decks: Map<Pos, tc.engine.sim.Deck> = emptyMap(),
    /** SCENARIOS-20: the paving ([Board.paving]), one letter for each cell, a space where there is none; empty for a table without any. */
    val paving: String = "",
    /** SCENARIOS-29: the kind of place it is ([Board.setting]), drawing only. */
    val setting: tc.engine.sim.Setting = tc.engine.sim.Setting.PLAIN,
    /** SCENARIOS-28: [Board.zoneRight]. */
    val zoneRight: Int = zoneDepth,
) {
    fun board(): Board {
        fun <T> read(s: String, all: List<T>) = s.map { c -> all.getOrNull(c - 'a') ?: throw SerializationException("no cell of kind $c") }
        return Board(width, height, read(terrain, Terrain.entries), ground, trenches, obstacles, read(looks, Look.entries), features, smoke, pieces, fire, ladders, elements, guns, zoneDepth, rim, parapet, decks, roads(), setting, zoneRight)
    }
    private fun roads(): Map<Pos, Paved> = paving.withIndex().filter { it.value != ' ' }.associate { (i, c) ->
        Pos(i % width, i / width) to Paved(Pavement.entries.getOrNull((c - 'a') / 2) ?: throw SerializationException("no paving of kind $c"), (c - 'a') % 2 == 1)
    }
    companion object {
        fun of(b: Board): BoardDto {
            val cells = (0 until b.width * b.height).map { Pos(it % b.width, it / b.width) }
            fun text(i: (Pos) -> Int) = cells.joinToString("") { ('a' + i(it)).toString() }
            return BoardDto(b.width, b.height, text { b.at(it).ordinal }, cells.map { b.groundAt(it) }, cells.map { b.obstacleAt(it) }, text { b.lookAt(it).ordinal }, b.trenchSections,
                b.features, cells.filter { b.isSmoke(it) }.toSet(), b.pieces, b.fire, b.ladders, b.elements, b.guns, b.zoneDepth, b.rim, b.parapet, b.decks,
                if (b.paving.isEmpty()) "" else cells.joinToString("") { p -> b.paving[p]?.let { ('a' + (it.surface.ordinal * 2 + if (it.turned) 1 else 0)).toString() } ?: " " }, b.setting, b.zoneRight)
        }
    }
}

/**
 * Messages as bytes: JSON, so they can be read while debugging. [model] finds a model by its id: the one of the host's game, or of the client's copy of the
 * table (null: there is none yet, or no such model, and the message is refused).
 */
class Wire(model: (Int) -> ModelState?) {
    private class Ref(val find: (Int) -> ModelState?) : KSerializer<ModelState> {
        override val descriptor = PrimitiveSerialDescriptor("tc.ModelRef", PrimitiveKind.INT)
        override fun serialize(encoder: Encoder, value: ModelState) = encoder.encodeInt(value.id)
        override fun deserialize(decoder: Decoder): ModelState = decoder.decodeInt().let { find(it) ?: throw SerializationException("no model $it") }
    }
    val json = Json {
        serializersModule = SerializersModule { contextual(ModelState::class, Ref(model)) }
        classDiscriminator = "#"; allowStructuredMapKeys = true; allowSpecialFloatingPointValues = true
    }
    fun encode(m: HostMessage): ByteArray = json.encodeToString(HostMessage.serializer(), m).encodeToByteArray()
    fun encode(f: ClientFrame): ByteArray = json.encodeToString(ClientFrame.serializer(), f).encodeToByteArray()
    /** Null for bytes that are no message of this protocol. */
    fun host(b: ByteArray): HostMessage? = read(HostMessage.serializer(), b)
    fun client(b: ByteArray): ClientFrame? = read(ClientFrame.serializer(), b)
    private fun <T> read(s: KSerializer<T>, b: ByteArray): T? = try { json.decodeFromString(s, b.decodeToString()) } catch (_: IllegalArgumentException) { null }
}
