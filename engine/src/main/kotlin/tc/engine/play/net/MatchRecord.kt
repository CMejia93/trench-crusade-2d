package tc.engine.play.net

import kotlinx.serialization.Serializable
import tc.engine.data.GameData
import tc.engine.i18n.Lang
import tc.engine.platform.Latch
import tc.engine.play.Concession
import tc.engine.play.GameDriver
import tc.engine.play.InteractiveSession
import tc.engine.play.Pick
import tc.engine.play.Prompt
import tc.engine.play.Step
import tc.engine.sim.Personality
import tc.engine.sim.Warband

/**
 * APP-107: what the host knows of a match beside the game itself, made once when everybody has joined: its [secret] half of the seed, the other halves and
 * the keys of the seats on other devices by side, and the players' names by side.
 */
@Serializable data class MatchPapers(
    val matchId: String, val secret: String, val nonces: Map<Int, String>, val keys: Map<Int, String>, val names: List<String>,
    /** APP-211: the seed of a match on one device, which nobody has to agree on. */
    val ownSeed: Long? = null,
) {
    /** The seed the session must be made with. */
    val seed: Long get() = ownSeed ?: FairDice.seed(secret, nonces)

    /** APP-108: the papers of the same players' next match, with what it was agreed on: [secret] and the other halves. */
    fun next(secret: String, nonces: Map<Int, String>) = MatchPapers(FairDice.secret(), secret, nonces, keys.mapValues { FairDice.secret() }, names)

    companion object {
        /** APP-211: for a match on this device alone. */
        fun of(s: InteractiveSession) = MatchPapers("", "", emptyMap(), emptyMap(), s.warbands.map { it.name }, s.seed)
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

/** APP-223: a [Pick] in a file. */
@Serializable data class PickDto(val at: Int, val answer: AnswerDto, val draws: Long = 0, val chosen: Boolean = false) {
    constructor(p: Pick) : this(p.at, AnswerDto.of(p.answer), p.draws, p.chosen)
    fun pick() = Pick(at, answer.toStep(), draws, chosen)
}

/**
 * Everything the players decided: with the seed, the lists and the table, the whole match. [options]: those the game started with, by side; [ai]: how the AI plays, when it has a side.
 * [picks]: what nobody was asked for, so that a load need not work it out (APP-223); null in a match over a network, whose players check each other.
 */
@Serializable data class Played(val manualDeploy: Boolean, val prompts: Boolean, val options: List<OptionsDto>, val steps: List<StepDto>, val conceded: Concession? = null, val ai: String = Personality.BALANCED.name, val picks: List<PickDto>? = null) {
    constructor(s: InteractiveSession) : this(s.manualDeploy, s.blessingPrompts, s.startOptions, s.answered.map { StepDto(it) }, s.conceded, s.aiStyle.name)
}

/**
 * APP-107: a match as far as it has come. The host writes [encode] to a file after each answer ([InteractiveSession.onAnswered]); after its
 * app was closed, [session] plays the match again up to there, and each [HostSeat] made without a join waits for its player to come back.
 */
@Serializable data class MatchRecord(
    val protocol: Int, val rules: String, val papers: MatchPapers, val humanSide: Int, val people: Set<Int>, val warbands: List<Warband>, val scenario: ScenarioDto,
    val board: BoardDto, val played: Played,
    /** APP-211: the table at the last choice a player had, to see that the match comes back the same ([InteractiveSession.agrees]). */
    val mark: MatchMark? = null,
    /** APP-172: what the players on other devices read, by side: the match is told to them in it from its start, before they are back. */
    val langs: Map<Int, Lang> = emptyMap(),
) {
    // the mark is read before the answers: with one more answer it is still a table on the way
    constructor(s: InteractiveSession, papers: MatchPapers) : this(
        mark = s.mark, protocol = PROTOCOL, rules = s.data.rulesVersion, papers = papers, humanSide = s.humanSide, people = s.seats, warbands = s.warbands,
        scenario = ScenarioDto(s.scenario), board = BoardDto.of(s.startBoard),
        played = Played(s).let { p -> if (s.seats.size == 1 || papers.ownSeed != null) p.copy(picks = s.picksUpTo(p.steps.size).map { PickDto(it) }) else p },
        langs = (s.seats - s.humanSide).mapNotNull { side -> s.options(side).lang?.let { side to it } }.toMap(),
    )

    fun encode(): String = json.encodeToString(serializer(), this)

    /** BUILD-1: a match not begun ([session] never started), and what takes the seat of its player: a campaign's warbands are no lists that a [JoinDesk] would take. */
    class Fresh(session: InteractiveSession) {
        private val key = FairDice.secret()
        private val papers = MatchPapers(FairDice.secret(), "", emptyMap(), mapOf(session.humanSide to key), session.warbands.map { it.name }, session.seed)
        val record = MatchRecord(session, papers).let { it.copy(played = it.played.copy(options = List(2) { OptionsDto(tc.engine.play.SeatOptions()) })) }
        val ticket = SeatTicket(papers.matchId, key, session.warbands[session.humanSide].name, tc.engine.roster.Roster("", emptyMap()), "", "")
    }

    /** APP-109: the same two players' next match, not begun, under its own [papers]. */
    fun again(papers: MatchPapers) = copy(papers = papers, played = played.copy(steps = emptyList(), conceded = null, picks = null), mark = null)

    /** The match, ready to start, at the point of the record: it plays the answers again without showing them. [seat]: whose screen this device is. */
    fun session(data: GameData, seat: Int = humanSide): InteractiveSession {
        val b = board.board()
        val s = InteractiveSession(data, warbands[seat], warbands[1 - seat], scenario.scenario(b), papers.seed, seat, Personality.byName(played.ai), manualDeploy = played.manualDeploy, blessingPrompts = played.prompts,
            replay = played.steps.map { it.step() }, seats = people, firstOptions = played.options.takeIf { played.steps.isNotEmpty() }, givenUp = played.conceded, expected = mark, known = played.picks?.map { it.pick() })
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
        /** The versions of the messages ([PROTOCOL]) whose records this build reads: 8 only lacks the turn of the terrain pieces (APP-201), 9 the roll of an attack being made, which no record holds (APP-209), 10 how Elimination is won, which its [ScenarioDto] keeps as it was (SCENARIOS-19), 11 the Piece of Silver (RULES-34), 12 the roads and floors (SCENARIOS-20), 13 the rules only some scenarios have (SCENARIOS-22). */
        private val READS = setOf(8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21, 22, 23, 24, 25, 26, 27, 28, 29, 30, 31, 32, 33, 34, 35, 36, 37, 38, 39, 40, 41, 42, 43, 44, 45, 46, PROTOCOL, 47)
        private val json = Wire { null }.json
        /** Null for a text that is no record, or one of another version of the app or the rules: such a match cannot go on. */
        fun decode(text: String, data: GameData): MatchRecord? =
            try { json.decodeFromString(serializer(), text) } catch (_: IllegalArgumentException) { null }?.takeIf { it.protocol in READS && it.rules == data.rulesVersion }
    }
}
