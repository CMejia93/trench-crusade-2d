package tc.engine.sim

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import tc.engine.data.GameData
import tc.engine.i18n.Lang
import tc.engine.i18n.Tr

/**
 * APP-118 part 3: a batch of games between two AIs ([Simulator.runBatch]) as text, to share among several Web Workers. Worker [worker] of [workers] plays every
 * [workers]-th game from [worker] on; a game is the same whoever plays it, so the parts together ([result]) are what [Simulator.runBatch] gives.
 */
@Serializable data class BatchJob(
    val a: Warband, val b: Warband, val games: Int, val seed: Long, val pa: String, val pb: String, val scenario: String, val lang: Lang = Lang.EN, val worker: Int = 0, val workers: Int = 1,
) {
    constructor(a: Warband, b: Warband, games: Int, seed: Long, pa: Personality, pb: Personality, scenario: Scenario) : this(a, b, games, seed, pa.name, pb.name, scenario.id, Tr.lang)

    fun encode(): String = Json.encodeToString(serializer(), this)

    /** Plays this worker's games, giving each to [onGame] when it is over. */
    fun play(data: GameData, onGame: (BatchGame) -> Unit) {
        val cache = OddsCache(data); val sc = Scenario.byId(scenario).onOneTable()
        for (i in worker until games step workers) onGame(BatchGame(i, Simulator.playOne(data, cache, a, b, seed, i, Personality.byName(pa), Personality.byName(pb), scenario = sc)))
    }

    /** The whole batch from all its games, in any order. */
    fun result(data: GameData, played: List<BatchGame>): BatchResult =
        BatchResult.of(data, a, b, Personality.byName(pa), Personality.byName(pb), played.sortedBy { it.index }.map { it.result }, Scenario.byId(scenario))

    companion object { fun decode(text: String): BatchJob = Json.decodeFromString(serializer(), text) }
}

/** Game [index] of a [BatchJob]. */
@Serializable class BatchGame(val index: Int, val result: GameResult) {
    fun encode(): String = Json.encodeToString(serializer(), this)
    companion object { fun decode(text: String): BatchGame = Json.decodeFromString(serializer(), text) }
}
