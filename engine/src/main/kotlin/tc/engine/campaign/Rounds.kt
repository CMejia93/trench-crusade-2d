package tc.engine.campaign

import kotlinx.serialization.Serializable
import tc.engine.data.GameData
import tc.engine.dice.Rng
import tc.engine.dice.SeededRng
import tc.engine.roster.ForcePick
import tc.engine.roster.Roster
import tc.engine.roster.Templates
import tc.engine.sim.OddsCache
import tc.engine.sim.Scenario

/** One game of the round. [scenario] null: a 6 was rolled and player [chooser] picks one of [choices] (Rulebook p.51). [attacker]: which of [pair] attacks, where a scenario has roles. */
@Serializable
data class Fixture(val pair: List<Int>, val scenario: String? = null, val chooser: Int? = null, val choices: List<String> = emptyList(), val attacker: Int = 0)

/** A game of the campaign that is over. */
@Serializable
data class PlayedGame(val round: Int, val pair: List<Int>, val scenario: String, val outcomes: List<Outcome>)

/** What the campaign waits for ([Rounds.stage]). */
enum class Stage { CHOOSE_SCENARIO, PLAY, RIVALS, AFTER_BATTLE, OVER }

/** The rounds of a campaign (Rulebook pp.50-52): who meets whom, in which scenario, with what Force, and the end. */
object Rounds {
    /** The Campaign Scenario tables (Rulebook p.51): the results 1 to 5 of the D6; on a 6 a player chooses. */
    private val EARLY = listOf("I", "II", "XI", "III", "VII")
    private val MID = listOf("II", "V", "IV", "I", "VI")
    private val END = listOf("IV", "VI", "VIII", "IX", "X")
    const val LAST = "XII"
    /** The app has the scenarios a campaign needs from its first game on (BUILD-1): until then the menu does not show it. */
    val ready: Boolean by lazy { (EARLY + LAST).all { id -> Scenario.all.any { it.id == id } } }
    fun table(round: Int, length: Int): List<String> = when { round >= length -> listOf(LAST); round <= 3 -> EARLY; round <= 8 -> MID; else -> END }
    /** Those the app has: another roll is made for one it lacks (our reading). */
    fun available(round: Int, length: Int): List<String> = table(round, length).filter { id -> Scenario.all.any { it.id == id } }

    /**
     * A campaign of the warband [r], played by a person, against [rivals] AI warbands: 700-ducat templates, each of another faction while there are any, with a Patron
     * of their own.
     */
    fun create(data: GameData, id: String, seed: Long, r: Roster, patron: String?, length: Int = 12, rivals: Int = 3, human: Boolean = true): Campaign {
        val rng = SeededRng(seed)
        val mine = campaignWarband(data, r, patron)
        val pool = Templates.all(data).filter { it.category == Campaigns.START && it.faction != mine.faction }.toMutableList()
        val players = arrayListOf(CampaignPlayer(mine.name, human, mine))
        while (players.size <= rivals) {
            val fresh = pool.filter { t -> players.none { it.warband.faction == t.faction } }.ifEmpty { pool }
            val t = fresh[rng.nextInt(fresh.size)]; pool.remove(t)
            val w = campaignWarband(data, t.roster()).copy(name = t.name.let { n -> if (players.any { it.name == n }) "$n ${players.size}" else n })
            val patrons = patronsFor(data, w.models.map { it.def(data, w.variant) }, w.variant)
            players += CampaignPlayer(w.name, false, w.copy(patron = patrons.getOrNull(rng.nextInt(maxOf(1, patrons.size)))?.id))
        }
        return prepare(Campaign(id, seed, rng.drawn, length, players = players))
    }

    /** The games of [round] among [n] players (even): each meets every other in turn. */
    fun pairs(n: Int, round: Int): List<List<Int>> {
        require(n >= 2 && n % 2 == 0) { "$n players" }
        val turning = (1 until n).toList(); val k = (round - 1) % (n - 1)
        val ring = listOf(0) + turning.drop(k) + turning.take(k)
        return (0 until n / 2).map { listOf(ring[it], ring[n - 1 - it]) }
    }

    /** The fixtures of the round, their scenarios rolled. */
    internal fun prepare(c: Campaign): Campaign {
        val rng = Campaigns.rng(c)
        val table = table(c.round, c.length); val has = available(c.round, c.length)
        val games = pairs(c.players.size, c.round).map { pair ->
            val attacker = pair[rng.nextInt(2)]
            if (table.size == 1) return@map Fixture(pair, table[0], attacker = attacker)
            var d: Int
            do d = rng.d6() while (d < 6 && table[d - 1] !in has)
            if (d < 6) return@map Fixture(pair, table[d - 1], attacker = attacker)
            // "The player who has played fewer games chooses. If tied, roll-off and the winner chooses."
            val a = c.players[pair[0]].played; val b = c.players[pair[1]].played
            val who = if (a != b) pair[if (a < b) 0 else 1] else pair[rollOff(rng)]
            if (c.players[who].human && has.size > 1) Fixture(pair, null, who, has, attacker) else Fixture(pair, has[rng.nextInt(has.size)], attacker = attacker)
        }
        return c.copy(fixtures = games, rolls = rng.drawn)
    }
    private fun rollOff(rng: Rng): Int { while (true) { val a = rng.d6(); val b = rng.d6(); if (a != b) return if (a > b) 0 else 1 } }

    /** What comes next, and the fixture it is about. People's games come first, so the rivals' can be played while they wait or after. */
    fun stage(c: Campaign): Pair<Stage, Int> {
        if (c.phase != null) return Stage.AFTER_BATTLE to -1
        fun mine(f: Fixture) = f.pair.any { c.players[it].human }
        c.fixtures.indexOfFirst { it.scenario == null }.let { if (it >= 0) return Stage.CHOOSE_SCENARIO to it }
        c.fixtures.indexOfFirst(::mine).let { if (it >= 0) return Stage.PLAY to it }
        return if (c.fixtures.isEmpty()) Stage.OVER to -1 else Stage.RIVALS to 0
    }

    fun choose(c: Campaign, game: Int, scenario: String): Campaign {
        require(c.fixtures[game].let { it.scenario == null && scenario in it.choices }) { "no choice of $scenario" }
        return c.copy(fixtures = c.fixtures.mapIndexed { i, f -> if (i == game) f.copy(scenario = scenario) else f })
    }

    /** What player [who] may field in game [game]. */
    fun force(data: GameData, c: Campaign, game: Int, who: Int, halveModels: Boolean = false): ForcePick {
        val f = c.fixtures[game]
        return c.players[who].warband.forcePick(data, c.round, Scenario.byId(f.scenario!!), attacker = f.attacker == who, halveModels = halveModels)
    }

    /** Game [game] is over with [reports], in the order of its pair: the Campaign Phase of the two begins, or, after the last game, the points are counted. */
    fun played(c: Campaign, game: Int, reports: List<MatchReport>): Campaign {
        val f = c.fixtures[game]
        val paid = c.copy(fixtures = c.fixtures.filterIndexed { i, _ -> i != game }, results = c.results + PlayedGame(c.round, f.pair, f.scenario!!, reports.map { it.outcome }),
            // Expensive Treatment (p.54) is paid for those who played
            players = c.players.mapIndexed { i, p -> val k = f.pair.indexOf(i); if (k < 0) p else p.copy(warband = p.warband.copy(strongbox = maxOf(0, p.warband.strongbox - p.warband.treatment(reports[k].force)))) })
        if (c.round < c.length) return CampaignPhase.begin(paid, f.pair, reports)
        return paid.copy(players = paid.players.mapIndexed { i, p -> val k = f.pair.indexOf(i); if (k < 0) p else p.copy(cvp = p.cvp + reports[k].outcome.cvp, played = p.played + 1) })
    }

    /** The Campaign Phase is over: back to the round, or on to the next. */
    fun afterPhase(c: Campaign): Campaign {
        val e = CampaignPhase.end(c)
        return if (e.fixtures.isNotEmpty()) e else prepare(e.copy(round = e.round + 1))
    }

    /** A warband with nobody to send misses the game (Regrouping, p.50): a loss for it and a win for the other, and nobody is hurt. */
    fun forfeit(c: Campaign, game: Int, forces: List<List<Int>>): List<MatchReport>? {
        if (forces.all { it.isNotEmpty() }) return null
        val names = c.fixtures[game].pair.map { c.players[it].warband.name }
        return forces.indices.map { i ->
            MatchReport(if (forces[i].isEmpty()) Outcome.LOSS else Outcome.WIN, names[1 - i], forces[i], standing = forces[i])
        }
    }

    /** Plays the game [game] of two AI warbands and begins their Campaign Phase. */
    fun playRivals(data: GameData, cache: OddsCache, c: Campaign, game: Int, log: MutableList<String>? = null): Campaign {
        val (drawn, g) = RivalGame.of(data, c, game)
        return if (g != null) played(drawn, game, g.play(data, cache, log)) else played(c, game, forfeit(c, game, c.fixtures[game].pair.map { force(data, c, game, it).auto() })!!)
    }

    /** The players from first to last: Campaign Victory Points, then games won, then ☼ left (the book names no tie-break; ours). */
    fun standings(c: Campaign): List<Int> {
        fun wins(i: Int) = c.results.count { r -> r.pair.indexOf(i).let { it >= 0 && r.outcomes[it] == Outcome.WIN } }
        return c.players.indices.sortedWith(compareBy({ -c.players[it].cvp }, { -wins(it) }, { -c.players[it].warband.glory }))
    }
}
