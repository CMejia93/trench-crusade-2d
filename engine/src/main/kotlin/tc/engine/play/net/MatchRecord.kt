package tc.engine.play.net

import kotlinx.serialization.Serializable
import tc.engine.data.GameData
import tc.engine.i18n.Lang
import tc.engine.platform.Latch
import tc.engine.play.Concession
import tc.engine.play.GameDriver
import tc.engine.play.InteractiveSession
import tc.engine.play.Prompt
import tc.engine.play.Step
import tc.engine.sim.Personality
import tc.engine.sim.Warband

/**
 * APP-107: what the host knows of a match beside the game itself, made once when everybody has joined: its [secret] half of the seed, the other halves and
 * the keys of the seats on other devices by side, and the players' names by side.
 */
@Serializable data class MatchPapers(val matchId: String, val secret: String, val nonces: Map<Int, String>, val keys: Map<Int, String>, val names: List<String>) {
    /** The seed the session must be made with. */
    val seed: Long get() = FairDice.seed(secret, nonces)

    /** APP-108: the papers of the same players' next match, with what it was agreed on: [secret] and the other halves. */
    fun next(secret: String, nonces: Map<Int, String>) = MatchPapers(FairDice.secret(), secret, nonces, keys.mapValues { FairDice.secret() }, names)

    companion object {
        /** [secret]: the one whose commitment the [JoinDesk] offered; [joins]: who joined, by side; [hostName]: the player on this device, if there is one. */
        fun of(matchId: String, secret: String, joins: Map<Int, ClientFrame.Join>, hostName: String = "") =
            MatchPapers(matchId, secret, joins.mapValues { it.value.nonce }, joins.mapValues { FairDice.secret() }, (0..1).map { joins[it]?.name?.take(40) ?: hostName })
    }
}

/** A [Step] on the wire or in a file. */
@Serializable data class StepDto(val answer: AnswerDto, val undoPoint: Boolean = false, val options: Map<Int, OptionsDto> = emptyMap()) {
    constructor(s: Step) : this(AnswerDto.of(s.answer), s.undoPoint, s.options)
    fun step() = Step(answer.toStep(), undoPoint, options)
}

/** Everything the players decided: with the seed, the lists and the table, the whole match. [options]: those the game started with, by side; [ai]: how the AI plays, when it has a side. */
@Serializable data class Played(val manualDeploy: Boolean, val prompts: Boolean, val options: List<OptionsDto>, val steps: List<StepDto>, val conceded: Concession? = null, val ai: String = Personality.BALANCED.name) {
    constructor(s: InteractiveSession) : this(s.manualDeploy, s.blessingPrompts, s.startOptions, s.answered.map { StepDto(it) }, s.conceded, s.aiStyle.name)
}

/**
 * APP-107: a match as far as it has come. The host writes [encode] to a file after each answer ([InteractiveSession.onAnswered]); after its
 * app was closed, [session] plays the match again up to there, and each [HostSeat] made without a join waits for its player to come back.
 */
@Serializable data class MatchRecord(
    val protocol: Int, val rules: String, val papers: MatchPapers, val humanSide: Int, val people: Set<Int>, val warbands: List<Warband>, val scenario: ScenarioDto,
    val board: BoardDto, val played: Played,
    /** APP-172: what the players on other devices read, by side: the match is told to them in it from its start, before they are back. */
    val langs: Map<Int, Lang> = emptyMap(),
) {
    constructor(s: InteractiveSession, papers: MatchPapers) :
        this(PROTOCOL, s.data.rulesVersion, papers, s.humanSide, s.seats, s.warbands, ScenarioDto(s.scenario), BoardDto.of(s.startBoard), Played(s),
            (s.seats - s.humanSide).mapNotNull { side -> s.options(side).lang?.let { side to it } }.toMap())

    fun encode(): String = json.encodeToString(serializer(), this)

    /** APP-109: the same two players' next match, not begun, under its own [papers]. */
    fun again(papers: MatchPapers) = copy(papers = papers, played = played.copy(steps = emptyList(), conceded = null))

    /** The match, ready to start, at the point of the record: it plays the answers again without showing them. [seat]: whose screen this device is. */
    fun session(data: GameData, seat: Int = humanSide): InteractiveSession {
        val b = board.board()
        val s = InteractiveSession(data, warbands[seat], warbands[1 - seat], scenario.scenario(b), papers.seed, seat, Personality.byName(played.ai), manualDeploy = played.manualDeploy, blessingPrompts = played.prompts,
            replay = played.steps.map { it.step() }, seats = people, firstOptions = played.options.takeIf { played.steps.isNotEmpty() }, givenUp = played.conceded)
        for (side in people) (played.steps.mapNotNull { it.options[side] }.lastOrNull() ?: played.options[side]).applyTo(s.options(side))
        for ((side, l) in langs) s.options(side).lang = l
        return s
    }

    /**
     * APP-109: plays the match again, with nothing shown, and says how it came out: every dice and the last table, as one text; null when it does not come to an
     * end. It takes some seconds and holds its thread: not on a screen's.
     */
    fun outcome(data: GameData): String? {
        val s = session(data, humanSide)
        val stopped = Latch()
        s.listener = { stopped.open() }   // at the end, or where the record no longer fits the game
        s.start()
        val over = stopped.await(300_000) && s.prompt is Prompt.GameOver
        return (if (over) outcomeOf(s) else null).also { s.stop() }
    }

    companion object {
        /** What [d]'s screen has seen of its match, as [outcome] tells it. */
        fun outcomeOf(d: GameDriver): String {
            val v = d.view
            val table = listOf<Any?>(v.turn, v.vpMine, v.vpTheirs) + v.models.map { listOf<Any?>(it.id, it.pos, it.atX, it.atY, it.status, it.blood, it.infection, it.sin, it.blessing, it.toughUsed) }
            return "$table\n" + d.rollHistory().map { e -> listOf<Any?>(e.id, e.turn, e.actorId, e.targetId, e.steps.map { it.dice }) }
        }
        /** The versions of the messages ([PROTOCOL]) whose records this build reads: 8 only lacks the turn of the terrain pieces (APP-201). */
        private val READS = setOf(8, PROTOCOL)
        private val json = Wire { null }.json
        /** Null for a text that is no record, or one of another version of the app or the rules: such a match cannot go on. */
        fun decode(text: String, data: GameData): MatchRecord? =
            try { json.decodeFromString(serializer(), text) } catch (_: IllegalArgumentException) { null }?.takeIf { it.protocol in READS && it.rules == data.rulesVersion }
    }
}
