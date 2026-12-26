package tc.engine.campaign

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import tc.engine.data.GameData
import tc.engine.dice.SeededRng
import tc.engine.i18n.Lang
import tc.engine.i18n.Tr
import tc.engine.play.Ask
import tc.engine.sim.Game
import tc.engine.sim.HeuristicAi
import tc.engine.sim.OddsCache
import tc.engine.sim.Personality
import tc.engine.sim.Scenario
import tc.engine.sim.Simulator
import tc.engine.sim.Warband

/**
 * A person's own game of the round, from the choice of its Force until its result is taken over ([LiveGames.finish]). [forces]: in the order of the fixture's pair.
 * [first]: the side of the table (0 or 1) that the first of the pair plays. [seed] is also what tells its match from another try at the same game.
 */
@Serializable
data class LiveGame(val game: Int, val forces: List<List<Int>>, val seed: Long, val first: Int, val reports: List<MatchReport>? = null)

/** The games a person plays in a campaign: from the camp to the table and back. */
object LiveGames {
    /** Player [who] sends [force] to game [game]; the rival sends its best. A game left before its end is begun again with this. */
    fun start(data: GameData, c: Campaign, game: Int, who: Int, force: List<Int>): Campaign {
        val f = c.fixtures[game]
        val rng = Campaigns.rng(c)
        val seed = rng.nextInt(Int.MAX_VALUE).toLong(); val first = rng.nextInt(2)
        return c.copy(rolls = rng.drawn, live = LiveGame(game, f.pair.map { if (it == who) force else Rounds.force(data, c, game, it).auto() }, seed, first))
    }

    /** The two warbands as the match plays them, by side of the table. */
    fun bands(data: GameData, c: Campaign): List<Warband> {
        val l = c.live!!; val w = c.fixtures[l.game].pair.map { c.players[it].warband }
        return bySide(l, listOf(w[0].toWarband(data, l.forces[0], w[1].name), w[1].toWarband(data, l.forces[1], w[0].name)))
    }
    /** The side of the table of player [who]. */
    fun side(c: Campaign, who: Int): Int = c.live!!.let { l -> if (c.fixtures[l.game].pair[0] == who) l.first else 1 - l.first }
    private fun <T> bySide(l: LiveGame, inPair: List<T>): List<T> = if (l.first == 0) inPair else inPair.reversed()

    /** SCENARIOS-24: the scenario of the live game with the attacker the campaign rolled; each side already plays with its Force ([Rounds.force]). */
    fun scenario(c: Campaign): Scenario = c.fixtures[c.live!!.game].let { f -> Scenario.byId(f.scenario!!).attackedBy(side(c, f.attacker)) }

    /** Names this very match: a match that says another tag is no game of the campaign any more. */
    fun tag(c: Campaign): String = "${c.id}/${c.live!!.seed}"
    /** The campaign a match with this tag belongs to. */
    fun campaignOf(tag: String): String = tag.substringBeforeLast('/')
    fun isLive(c: Campaign, tag: String) = c.live != null && tag(c) == tag

    /** What to ask the finished match, wherever it is played. */
    fun question(c: Campaign): Ask<List<MatchReport>> = c.live!!.let { l -> Ask.report(bySide(l, l.forces), bySide(l, c.fixtures[l.game].pair.map { c.players[it].warband.name })) }

    /** The match is over with [reports] (by side of the table), or, with null, not over after all (an Undo). */
    fun ended(c: Campaign, reports: List<MatchReport>?): Campaign = c.live!!.let { l -> c.copy(live = l.copy(reports = reports?.takeIf { it.size == 2 }?.let { bySide(l, it) })) }

    /** Takes over the result: the Campaign Phase begins, or the campaign has seen its last game of this player. */
    fun finish(c: Campaign): Campaign = c.live!!.let { l -> Rounds.played(c.copy(live = null), l.game, l.reports!!) }

    /** Player [who] misses the game (Regrouping, Rulebook p.50): a loss with nobody hurt, and a win for the other. */
    fun miss(data: GameData, c: Campaign, game: Int, who: Int): Campaign {
        val forces = c.fixtures[game].pair.map { if (it == who) emptyList() else Rounds.force(data, c, game, it).auto() }
        return Rounds.played(c.copy(live = null), game, Rounds.forfeit(c, game, forces)!!)
    }
}

/** A game between two rivals as text, so that a Web Worker can play it. [forces], [names]: by side. */
@Serializable
data class RivalGame(val bands: List<Warband>, val forces: List<List<Int>>, val names: List<String>, val scenario: String, val seed: Long, val lang: Lang = Lang.EN,
    /** SCENARIOS-24: the side that attacks, as the campaign rolled it (Rulebook p.51); -1 in a game saved before. */
    val attacker: Int = -1) {
    fun encode(): String = Json.encodeToString(serializer(), this)

    fun play(data: GameData, cache: OddsCache = OddsCache(data), log: MutableList<String>? = null): List<MatchReport> {
        val dice = SeededRng(seed)
        val g = Simulator.newGame(data, cache, bands[0], bands[1], aOnLeft = seed % 2 == 0L, rng = dice, log = log, scenario = Scenario.byId(scenario).attackedBy(attacker))
        Game(g, arrayOf(HeuristicAi(Personality.BALANCED), HeuristicAi(Personality.BALANCED))).play(dice)
        return (0..1).map { MatchReport.of(g, it, forces[it], names[1 - it]) }
    }

    companion object {
        fun decode(text: String): RivalGame = Json.decodeFromString(serializer(), text)

        /** Game [game] of two rivals and the campaign with its dice drawn; null when one of them has nobody to send ([Rounds.forfeit]). */
        fun of(data: GameData, c: Campaign, game: Int): Pair<Campaign, RivalGame?> {
            val f = c.fixtures[game]; val forces = f.pair.map { Rounds.force(data, c, game, it).auto() }
            if (forces.any { it.isEmpty() }) return c to null
            val w = f.pair.map { c.players[it].warband }
            val rng = Campaigns.rng(c); val seed = rng.nextInt(1 shl 30).toLong()
            return c.copy(rolls = rng.drawn) to RivalGame(listOf(w[0].toWarband(data, forces[0], w[1].name), w[1].toWarband(data, forces[1], w[0].name)), forces, w.map { it.name }, f.scenario!!, seed, Tr.lang, f.pair.indexOf(f.attacker))
        }

        fun encode(reports: List<MatchReport>): String = Json.encodeToString(kotlinx.serialization.builtins.ListSerializer(MatchReport.serializer()), reports)
        fun reports(text: String): List<MatchReport> = Json.decodeFromString(kotlinx.serialization.builtins.ListSerializer(MatchReport.serializer()), text)
    }
}
