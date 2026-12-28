package tc.engine.sim

import kotlinx.serialization.Serializable
import tc.engine.i18n.Tr
import tc.engine.i18n.Names
import tc.engine.data.GameData
import tc.engine.dice.Rng
import tc.engine.dice.SeededRng
import tc.engine.platform.HashSet
import tc.engine.platform.mapIndices

/**
 * A warband for a game: its models and, when known, what each cost in it with the variant's prices (BUILDER-9, `Rosters.warband`). [batteries]: the Grand Cannon
 * gun batteries in its Armoury (SIM-25, Sultanate p.21). [faction] and [variant] (its id) are what the warband was built as (APP-255), null for one made up or saved before.
 */
@Serializable data class Warband(val name: String, val modelIds: List<String>, val costs: List<Int>? = null, val names: List<String>? = null, val glory: List<Int>? = null, val batteries: Int = 0,
    val faction: String? = null, val variant: String? = null) {
    /** The model in [slot], under the name its warband's book prints (BUILDER-8: a Prussian Lieutenant is the Hauptmann). */
    fun def(data: GameData, slot: Int): tc.engine.data.ModelDef = data.model(modelIds[slot]).let { d -> names?.getOrNull(slot)?.takeIf { it != d.name }?.let { d.copy(name = it) } ?: d }
}

/** Anything that can decide for one side: the AI, a terminal player, a future touch UI. */
interface Player : BloodChooser {
    fun pickModel(g: GameState, cands: List<ModelState>, rng: Rng): ModelState
    fun pickAction(g: GameState, legal: List<Action>, rng: Rng): Action
}

/** APP-223: an action settled before anybody was asked. [chosen]: other ACTIONS were legal, so an End was the player's own wish. */
class KnownAction(val action: Action, val chosen: Boolean)

/** APP-223: sees every pick of a [Game] and may know it beforehand, when the game is played again. `think` asks the player as usual. */
interface PickMemory {
    fun model(side: Int, cands: List<ModelState>, think: () -> ModelState): ModelState
    /** The next action when it is known: no legal actions are worked out for it, nor is it checked against them. */
    fun known(side: Int): KnownAction?
    fun action(side: Int, legal: List<Action>, think: () -> Action): Action
}

class Game(val state: GameState, private val ais: Array<out Player>, private val memory: PickMemory? = null) {
    init { for (i in 0..1) state.choosers[i] = ais[i] }

    fun play(rng: Rng, afterAction: ((GameState) -> Unit)? = null) {
        while (!state.over) {
            state.startTurn(rng)
            while (!state.over) {
                var ended = 0
                val side = state.sideToAct() ?: break
                val ai = ais[side]
                val cands = state.candidates(side)
                val m = if (memory == null) ai.pickModel(state, cands, rng) else memory.model(side, cands) { ai.pickModel(state, cands, rng) }
                state.beginActivation(m, rng)
                // Faithful Followers: the Ammo Monk next to it may be Activated with it (two Activations taken together, each ending on its own)
                state.followerFor(m)?.let { monk -> if (state.choosers[side]?.faithfulFollowers(state, m, monk) ?: ("faithful-followers" in monk.def.abilities || state.autoTeam(m, monk))) state.beginPair(m, monk, rng) }
                do {
                    var guard = 0
                    while (!state.over && state.active != null && guard++ < ActivationEnd.ACTION_LIMIT) {
                        val known = memory?.known(side)
                        val pick = known ?: state.legalActions().let { legal ->
                            KnownAction(if (memory == null) ai.pickAction(state, legal, rng) else memory.action(side, legal) { ai.pickAction(state, legal, rng) }, legal.size > 1)
                        }
                        // the player chose to end it while other ACTIONS were legal (with only End left, the engine settles "no ACTIONS left")
                        if (pick.action is Action.End) { if (pick.chosen) state.act.endChosen = true; break }
                        state.apply(pick.action, rng, checked = known == null)
                        afterAction?.invoke(state)
                    }
                    if (guard > ActivationEnd.ACTION_LIMIT) state.act.hitLimit = true
                    state.endActivation(rng)
                    ended++
                } while (state.resumePair())
                repeat(ended) { state.dragonRoll(side, rng) }   // VI (Rulebook p.86)
                state.dragonRollOfTheOther(side, rng)
            }
            state.dragonLeftOver(rng)
            if (!state.over) state.endTurn(rng)
        }
    }
}

/** Result of one game, from the point of view of warbands A (index 0) and B (index 1). */
@Serializable class GameResult(
    val winner: Int, val turns: Int, val reason: String,
    val ducatsTaken: IntArray, val survivors: IntArray, val vp: IntArray,
    /** per warband, per roster slot */
    val outOfAction: Array<BooleanArray>, val kills: Array<IntArray>, val valueTaken: Array<IntArray>,
    /** BUILDER-16: per warband, Sin Markers gained and lost by its models (and spent from its Altars of Torment) and Goetic Spells cast over the game (TemplateSynergyTest). */
    val sinGained: IntArray = IntArray(2), val sinLost: IntArray = IntArray(2), val spellsCast: IntArray = IntArray(2),
    /** The side that fled (0 or 1), or -1. */
    val fledSide: Int = -1,
)

object Simulator {
    private val ALL = listOf(0, 1)

    fun newGame(
        data: GameData, cache: OddsCache, a: Warband, b: Warband, aOnLeft: Boolean, rng: Rng,
        maxTurns: Int? = null, board: Board? = null, log: MutableList<String>? = null, scenario: Scenario = Scenario.SKIRMISH,
    ): GameState {
        @Suppress("NAME_SHADOWING") val a = a.withCompanion(data); @Suppress("NAME_SHADOWING") val b = b.withCompanion(data)
        val board = board ?: scenario.board()
        if (scenario.rules.setsUpFirst) {   // SCENARIOS-24: what comes before the models (a halved Force, a minefield) needs the whole deployment, the AI's on both sides
            val g = undeployed(data, cache, a, b, board, maxTurns ?: scenario.turns, aOnLeft, scenario, log)
            Deployment.run(g, rng, emptySet(), { null }, emptySet()) { _, _ -> DeployChoice.Auto }
            return g
        }
        val models = ArrayList<ModelState>()
        val taken = HashSet<Pos>()
        fun deploy(side: Int, wb: Warband, left: Boolean) {
            wb.modelIds.forEachIndexed { slot, id ->
                val mm = data.model(id).baseMm
                val map = board.clearanceFor(mm, data.model(id).heightMm); val r = Geometry.radius(mm)
                // Rulebook p.15, Model Placement: the base fits the terrain and the table, and overlaps no base already set up (MOVE-8)
                fun free(c: Pos): Boolean = board.passable(c) && c !in taken && Pt.centreOf(c).let { at ->
                    map.canStop(at) && models.none { o -> Geometry.gap(at, r, o.at, Geometry.radius(o.def.baseMm)) < -Geometry.EPS }
                }
                fun cell(col: Int, row: Int) = Pos(if (left) board.fieldLeft + col else board.fieldRight - col, row)   // SCENARIOS-11: inside the rim
                var p: Pos
                var tries = 0
                do { p = cell(rng.nextInt(board.zoneOn(left)), rng.nextInt(board.height)); tries++ } while (!free(p) && tries < 200)
                if (!free(p)) p = (0 until board.zoneOn(left)).firstNotNullOfOrNull { col -> (0 until board.height).map { cell(col, it) }.firstOrNull { free(it) } }
                    ?: error("no room in the Deployment Zone for $id: the warband is too big for this table")
                taken += p
                models += ModelState(models.size, side, slot, wb.def(data, slot), p)
            }
        }
        deploy(0, a, aOnLeft)
        deploy(1, b, !aOnLeft)
        scenario.dragonOf(data, models.size)?.let { models += it }
        return GameState(data, board, models, maxTurns ?: scenario.turns, cache, log, scenario, if (aOnLeft) 0 else 1).also { it.warbandCosts = costsOf(a, b); it.warbandGlory = gloryOf(a, b); it.autoScene(rng); it.autoAltars(); it.autoSanctums(); it.addBatteries(a, b); it.autoBatteries(); it.useSmokescreens(); it.secretPicks { null } }
    }

    /** A game with every model created but not yet on the table (positions are -1,-1); [Deployment] then places them. */
    fun newGameUndeployed(
        data: GameData, cache: OddsCache, a: Warband, b: Warband, aOnLeft: Boolean,
        scenario: Scenario = Scenario.SKIRMISH, log: MutableList<String>? = null,
    ): GameState {
        @Suppress("NAME_SHADOWING") val a = a.withCompanion(data); @Suppress("NAME_SHADOWING") val b = b.withCompanion(data)
        return undeployed(data, cache, a, b, scenario.board(), scenario.turns, aOnLeft, scenario, log)
    }

    private fun undeployed(data: GameData, cache: OddsCache, a: Warband, b: Warband, board: Board, turns: Int, aOnLeft: Boolean, scenario: Scenario, log: MutableList<String>?): GameState {
        val models = ArrayList<ModelState>()
        a.modelIds.indices.forEach { slot -> models += ModelState(models.size, 0, slot, a.def(data, slot), Pos(-1, -1)) }
        b.modelIds.indices.forEach { slot -> models += ModelState(models.size, 1, slot, b.def(data, slot), Pos(-1, -1)) }
        scenario.dragonOf(data, models.size)?.let { models += it }
        return GameState(data, board, models, turns, cache, log, scenario, if (aOnLeft) 0 else 1).also { it.warbandCosts = costsOf(a, b); it.warbandGlory = gloryOf(a, b); it.addBatteries(a, b) }
    }

    /** SIM-25: the gun batteries of both Armouries, not on the table yet. */
    private fun GameState.addBatteries(a: Warband, b: Warband) { repeat(a.batteries) { batteries += GameState.Battery(0) }; repeat(b.batteries) { batteries += GameState.Battery(1) } }

    /** BUILDER-9: each side's model costs, when a warband carries one per model. */
    private fun costsOf(a: Warband, b: Warband): Array<List<Int>?> = arrayOf(a.costs?.takeIf { it.size == a.modelIds.size }, b.costs?.takeIf { it.size == b.modelIds.size })

    /** SIM-30: each side's Glory Points per model, when a warband carries them. */
    private fun gloryOf(a: Warband, b: Warband): Array<List<Int>?> = arrayOf(a.glory?.takeIf { it.size == a.modelIds.size }, b.glory?.takeIf { it.size == b.modelIds.size })

    fun playOne(
        data: GameData, cache: OddsCache, a: Warband, b: Warband, seed: Long, index: Int = 0,
        pa: Personality = Personality.BALANCED, pb: Personality = Personality.BALANCED,
        maxTurns: Int? = null, log: MutableList<String>? = null, afterAction: ((GameState) -> Unit)? = null,
        scenario: Scenario = Scenario.SKIRMISH,
    ): GameResult {
        val rng = SeededRng(seed * 1_000_003L + index)
        val state = newGame(data, cache, a, b, aOnLeft = index % 2 == 0, rng = rng, maxTurns = maxTurns, log = log, scenario = scenario)
        Game(state, arrayOf(HeuristicAi(pa), HeuristicAi(pb))).play(rng, afterAction)
        val sizes = IntArray(2) { s -> state.models.count { it.side == s } }   // a Trench Companion is a model more
        val ooa = Array(2) { BooleanArray(sizes[it]) }
        val kills = Array(2) { IntArray(sizes[it]) }
        val vt = Array(2) { IntArray(sizes[it]) }
        state.models.forEach { if (it.side == NEUTRAL) return@forEach; ooa[it.side][it.slot] = !it.alive && !it.benched; kills[it.side][it.slot] = it.kills; vt[it.side][it.slot] = it.valueTaken }
        return GameResult(
            state.winner, state.turn, state.endReason,
            IntArray(2) { state.score(it) }, IntArray(2) { state.livingCount(it) }, state.vp.copyOf(), ooa, kills, vt,
            IntArray(2) { s -> state.models.filter { it.side == s }.sumOf { it.sinGained } }, IntArray(2) { s -> state.models.filter { it.side == s }.sumOf { it.sinLost } + state.altars.filter { it.owner == s }.sumOf { it.spent } },
            IntArray(2) { s -> state.models.filter { it.side == s }.sumOf { it.casts } }, state.fledSide,
        )
    }

    fun runBatch(
        data: GameData, a: Warband, b: Warband, games: Int, seed: Long = 1,
        pa: Personality = Personality.BALANCED, pb: Personality = Personality.BALANCED, maxTurns: Int? = null,
        cache: OddsCache = OddsCache(data), parallel: Boolean = true, scenario: Scenario = Scenario.SKIRMISH,
    ): BatchResult {
        val results = mapIndices(games, parallel) { playOne(data, cache, a, b, seed, it, pa, pb, maxTurns, scenario = scenario) }
        return BatchResult.of(data, a, b, pa, pb, results, scenario)
    }
}

class BatchResult(
    val a: Warband, val b: Warband, val pa: Personality, val pb: Personality, val games: Int,
    val wins: IntArray, val draws: Int, val avgTurns: Double, val fled: IntArray,
    val avgDucatsTaken: DoubleArray, val avgSurvivors: DoubleArray, val avgVp: DoubleArray, val scenario: Scenario,
    val slotOoaRate: Array<DoubleArray>, val slotKills: Array<DoubleArray>, val slotValue: Array<DoubleArray>,
    private val names: Array<List<String>>,
) {
    fun winRate(side: Int) = wins[side].toDouble() / games

    /** The report of the Simulate screen, in the player's language. */
    fun format(): String = buildString {
        fun num(x: Double, d: Int) = Tr.num(x, d)
        fun both(key: String, v: DoubleArray, d: Int) = appendLine(Tr.t(key, "a" to num(v[0], d), "b" to num(v[1], d)))
        appendLine(Tr.t("sim.report.games", "games" to games))
        appendLine(Tr.t("sim.report.scenario", "scenario" to scenario.name))
        appendLine(Tr.t("sim.report.sides", "a" to a.name, "pa" to pa.name, "b" to b.name, "pb" to pb.name))
        appendLine(Tr.t("sim.report.win_rate", "a" to Tr.pct(wins[0].toDouble() / games), "b" to Tr.pct(wins[1].toDouble() / games), "draws" to Tr.pct(draws.toDouble() / games)))
        appendLine(Tr.t("sim.report.turns", "turns" to num(avgTurns, 2), "a" to fled[0], "b" to fled[1]))
        both("sim.report.ducats", avgDucatsTaken, 0)
        both(if (scenario.valueWins) "sim.report.value" else "sim.report.vp", avgVp, 2)
        both("sim.report.survivors", avgSurvivors, 2)
        for (s in 0..1) {
            appendLine(Tr.t("sim.report.warband", "side" to ('A' + s)))
            names[s].forEachIndexed { i, n ->
                appendLine("  " + Names.shown(n).padEnd(22) + " " + Tr.t("sim.report.slot", "out" to Tr.pct(slotOoaRate[s][i]).padStart(6), "kills" to num(slotKills[s][i], 2), "ducats" to num(slotValue[s][i], 0)))
            }
        }
    }

    companion object {
        fun of(data: GameData, a: Warband, b: Warband, pa: Personality, pb: Personality, rs: List<GameResult>, scenario: Scenario = Scenario.SKIRMISH): BatchResult {
            val n = rs.size
            val wins = IntArray(2); var draws = 0; val fled = IntArray(2)
            for (r in rs) {
                if (r.winner < 0) draws++ else wins[r.winner]++
                if (r.fledSide >= 0) fled[r.fledSide]++
            }
            val wbs = listOf(a.withCompanion(data), b.withCompanion(data))
            fun avg(f: (GameResult, Int) -> Double) = DoubleArray(2) { s -> rs.sumOf { f(it, s) } / n }
            return BatchResult(
                a, b, pa, pb, n, wins, draws, rs.sumOf { it.turns.toDouble() } / n, fled,
                avg { r, s -> r.ducatsTaken[s].toDouble() }, avg { r, s -> r.survivors[s].toDouble() }, avg { r, s -> r.vp[s].toDouble() }, scenario,
                Array(2) { s -> DoubleArray(wbs[s].modelIds.size) { i -> rs.count { it.outOfAction[s][i] }.toDouble() / n } },
                Array(2) { s -> DoubleArray(wbs[s].modelIds.size) { i -> rs.sumOf { it.kills[s][i] }.toDouble() / n } },
                Array(2) { s -> DoubleArray(wbs[s].modelIds.size) { i -> rs.sumOf { it.valueTaken[s][i] }.toDouble() / n } },
                Array(2) { s -> wbs[s].modelIds.map { data.model(it).name } },
            )
        }
    }
}
