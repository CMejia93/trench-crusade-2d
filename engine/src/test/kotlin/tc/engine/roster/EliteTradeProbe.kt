package tc.engine.roster

import org.junit.jupiter.api.Assumptions.assumeTrue
import tc.engine.dice.Rng
import tc.engine.dice.SeededRng
import tc.engine.sim.Action
import tc.engine.sim.Game
import tc.engine.sim.GameState
import tc.engine.sim.HeuristicAi
import tc.engine.sim.Player
import tc.engine.sim.movePlan
import tc.engine.sim.planHazards
import tc.engine.sim.Pos
import tc.engine.sim.ModelState
import tc.engine.sim.Personality
import tc.engine.sim.Simulator
import tc.engine.sim.Status
import tc.engine.sim.TestShared
import tc.engine.sim.aiWorth
import java.io.File
import kotlin.test.Test

/**
 * SIM-24 (docs/plans/2026-12-15-sim-24-elite-lists-at-the-turn-limit.md): how a template trades ducats over its games. Never part of a suite: it runs only with
 * -PtemplateReport=N (games) and -PtradeOnly=id,id. Each template plays the New Antioch horde of its category as TemplateWorkbench.report does (seed 11,
 * sides and table edges alternating). Writes engine/build/trade-probe.md: the results, the ducats each side has lost by the end of each Turn, when and how its
 * models fell, and the Glory left in `aiWorth`. `moves` (trade-moves.md) and `hiding` (trade-hiding.md) look at where its moves end.
 */
class EliteTradeProbe {
    private val data = TestShared.data

    /** One model taken Out: the Turn, its ducats, whose Activation it was, the enemies near it, and what it had taken before. */
    private class Loss(val mine: Boolean, val turn: Int, val cost: Int, val ownAct: Boolean, val melee: Boolean, val within1: Int, val within12: Int, val taken: Int, val name: String, val wasDown: Boolean)
    private class Played(val result: Int, val reason: String, val turn: Int, val lost: IntArray, val lostBy: List<IntArray>, val losses: List<Loss>, val worth: IntArray, val glory: IntArray,
                         val acts: IntArray, val attacks: IntArray, val byTurn: List<IntArray>, val dashes: Int, val charges: Int)

    private fun play(t: Template, ref: Template, i: Int, p: Personality): Played {
        val a = Rosters.warband(data, t.roster(), "A"); val b = Rosters.warband(data, ref.roster(), "B")
        val asB = i / 2 % 2 == 1; val me = if (asB) 1 else 0
        val out = HashSet<Int>(); val down = HashMap<Int, Boolean>(); val losses = ArrayList<Loss>()
        val by = List(8) { IntArray(2) }
        val acts = IntArray(2); val attacks = IntArray(2); val byTurn = List(8) { IntArray(2) }; var dashes = 0; var charges = 0
        var last: GameState? = null; var actor = -1; var actorTurn = -1; var struck = false; var dashed = false; var charged = false
        fun flush() { if (actor >= 0) { val s = if (last!!.model(actor).side == me) 0 else 1; acts[s]++; if (struck) { attacks[s]++; if (s == 0) byTurn[minOf(7, actorTurn)][0]++ }; if (s == 0) { byTurn[minOf(7, actorTurn)][1]++; if (dashed) dashes++; if (charged) charges++ } } }
        val r = Simulator.playOne(data, TestShared.cache, if (asB) b else a, if (asB) a else b, 11L, i, if (asB) Personality.BALANCED else p, if (asB) p else Personality.BALANCED, afterAction = { g ->
            last = g
            val m = g.active
            if (m != null && (m.id != actor || g.turn != actorTurn)) { flush(); actor = m.id; actorTurn = g.turn; struck = false; dashed = false; charged = false }
            if (g.act.shot || g.act.fought) struck = true
            if (g.act.dashed) dashed = true
            if (g.act.charged) charged = true
            for (v in g.models) {
                if (!v.alive && out.add(v.id)) {
                    val s = if (v.side == me) 0 else 1
                    val foes = g.models.filter { it.side != v.side && it.alive && it.onTable }
                    val near = foes.count { near(g, it, v, 1) }
                    losses += Loss(s == 0, g.turn, g.cost(v), m?.side == v.side, m != null && m.side != v.side && near(g, m, v, 1), near, foes.count { near(g, it, v, 12) }, v.valueTaken, v.def.name, down[v.id] == true)
                    if (g.turn in 1..7) by[g.turn][s] += g.cost(v)
                }
                down[v.id] = v.status == Status.DOWN
            }
        })
        flush()
        val g = last!!
        // models that left at the end of a Turn (fled, bled) are counted from the final state
        for (v in g.models) if (!v.alive && out.add(v.id)) by[minOf(7, g.turn)][if (v.side == me) 0 else 1] += g.cost(v)
        fun sum(side: Int, f: (ModelState) -> Int) = g.models.filter { it.side == side }.sumOf(f)
        return Played(if (r.winner < 0) 0 else if (r.winner == me) 1 else -1, r.reason.substringBefore(", VP"), r.turns, intArrayOf(r.ducatsTaken[1 - me], r.ducatsTaken[me]), by, losses,
            intArrayOf(sum(me) { g.aiWorth(it) }, sum(1 - me) { g.aiWorth(it) }), intArrayOf(sum(me) { g.aiWorth(it) - g.cost(it) }, sum(1 - me) { g.aiWorth(it) - g.cost(it) }), acts, attacks, byTurn, dashes, charges)
    }
    private fun near(g: GameState, a: ModelState, b: ModelState, n: Int) = runCatching { g.within(a, b, n) }.getOrDefault(false)

    @Test fun probe() {
        val games = System.getProperty("tc.templateReport")?.toIntOrNull(); val only = System.getProperty("tc.tradeOnly")
        assumeTrue(games != null && only != null, "run with -PtemplateReport=N -PtradeOnly=ids")
        val every = Templates.all(data); val sb = StringBuilder()
        for (id in only!!.split(',')) {
            val t = every.first { it.id == id.trim() }
            val ref = every.first { it.faction == "New Antioch" && it.variant == null && it.category == t.category && it.style == "horde" }
            for (p in listOf(Personality.BALANCED, Personality.DEFENSIVE, Personality.AGGRESSIVE)) {
            val ps = (0 until games!!).toList().parallelStream().map { play(t, ref, it, p) }.toList()
            val n = ps.size.toDouble(); fun f(x: Double) = "%.1f".format(java.util.Locale.ROOT, x)
            if (p != Personality.BALANCED) {
                sb.append("with the ${p.name} AI: W-D-L ${ps.count { it.result == 1 }}-${ps.count { it.result == 0 }}-${ps.count { it.result == -1 }}, lost ${f(ps.sumOf { it.lost[0] } / n)}, taken ${f(ps.sumOf { it.lost[1] } / n)}, attacks ${f(ps.sumOf { it.attacks[0] } / n)}\n")
                continue
            }
            sb.append("## $id (${t.roster().size} models) vs ${ref.id} (${ref.roster().size})\n")
            sb.append("W-D-L ${ps.count { it.result == 1 }}-${ps.count { it.result == 0 }}-${ps.count { it.result == -1 }}; ends: ${ps.groupingBy { it.reason }.eachCount()}; last Turn ${ps.groupingBy { it.turn }.eachCount()}\n")
            sb.append("ducats lost ${f(ps.sumOf { it.lost[0] } / n)}, taken ${f(ps.sumOf { it.lost[1] } / n)}; worth ${f(ps.sumOf { it.worth[0] } / n)} (Glory ${f(ps.sumOf { it.glory[0] } / n)}) vs ${f(ps.sumOf { it.worth[1] } / n)} (Glory ${f(ps.sumOf { it.glory[1] } / n)})\n")
            sb.append("lost/taken by Turn: " + (1..6).joinToString(" | ") { k -> "T$k ${f(ps.sumOf { it.lostBy[k][0] } / n)}/${f(ps.sumOf { it.lostBy[k][1] } / n)}" } + "\n")
            sb.append("Activations a game ${f(ps.sumOf { it.acts[0] } / n)} (with an attack ${f(ps.sumOf { it.attacks[0] } / n)}) vs ${f(ps.sumOf { it.acts[1] } / n)} (${f(ps.sumOf { it.attacks[1] } / n)})\n")
            sb.append("own Activations with an attack by Turn: " + (1..5).joinToString(" | ") { k -> "T$k ${f(ps.sumOf { it.byTurn[k][0] } / n)} of ${f(ps.sumOf { it.byTurn[k][1] } / n)}" } + "; with a Dash ${f(ps.sumOf { it.dashes } / n)}, with a Charge ${f(ps.sumOf { it.charges } / n)}\n")
            for (mine in listOf(true, false)) {
                val l = ps.flatMap { it.losses }.filter { it.mine == mine }; if (l.isEmpty()) continue
                val c = l.size.toDouble()
                sb.append("${if (mine) "own" else "enemy"} models Out ${f(c / n)} a game, ${f(l.sumOf { it.cost } / c)} ducats each: in melee ${f(100 * l.count { it.melee } / c)}%, at range ${f(100 * l.count { !it.melee && !it.ownAct } / c)}%, in own side's Activation ${f(100 * l.count { it.ownAct } / c)}%; " +
                    "already Down ${f(100 * l.count { it.wasDown } / c)}%; enemies within 1\" ${f(l.sumOf { it.within1 } / c)}, two or more ${f(100 * l.count { it.within1 >= 2 } / c)}%; within 12\" ${f(l.sumOf { it.within12 } / c)}; had taken ${f(l.sumOf { it.taken } / c)}, nothing ${f(100 * l.count { it.taken == 0 } / c)}%\n")
            }
            // the score before the last Turn against the result: does a lead hold?
            val before = ps.map { p -> (1 until p.turn).sumOf { k -> if (k <= 7) p.lostBy[k][1] - p.lostBy[k][0] else 0 } }
            sb.append("before the last Turn: ahead in ${before.count { it > 0 }} (won ${before.indices.count { before[it] > 0 && ps[it].result == 1 }}), behind in ${before.count { it < 0 }} (won ${before.indices.count { before[it] < 0 && ps[it].result == 1 }}), level ${before.count { it == 0 }}\n")
            val names = ps.flatMap { it.losses }.filter { it.mine }.groupBy { "${it.name} (${it.cost})" }
            sb.append(names.entries.sortedByDescending { it.value.size }.joinToString("; ") { (k, v) -> "$k Out ${f(v.size / n)}, Turn ${f(v.sumOf { it.turn } / v.size.toDouble())}, had taken ${f(v.sumOf { it.taken } / v.size.toDouble())}" } + "\n")
            }
            sb.append("\n")
        }
        File("build/trade-probe.md").writeText(sb.toString())
    }

    /** What one side's Activations did: `key` to a count, summed over the games. */
    private class Spy(val ai: HeuristicAi, val count: java.util.concurrent.ConcurrentHashMap<String, Int>) : Player by ai {
        private var who = -1; private var turn = -1; private var couldShoot = false; private var attacked = false
        /** What the last Move or Dash of the Activation did: counted at its end, so a Move that a Dash follows does not count. */
        private val end = ArrayList<Pair<String, Int>>()
        private fun add(k: String, n: Int = 1) { count.merge(k, n, Int::plus) }
        private fun last(k: String, n: Int = 1) { end += k to n }
        /** The enemies that could shoot [m] standing on [p] without moving. */
        private fun guns(g: GameState, m: ModelState, p: Pos) = g.enemiesOf(m).count { e -> e.onTable && g.rangedWeapons(e).any { w -> w.range != null && g.withinAt(e, e.pos, m, p, w.range!!) } && g.seesAt(e, e.pos, m, p) }
        private fun far(g: GameState, m: ModelState, p: Pos) = g.enemiesOf(m).filter { it.onTable }.minOfOrNull { g.gapIn(m, p, it, it.pos) } ?: 0.0
        fun flush() { if (who >= 0) { add("activations"); if (attacked) add("attacked") else if (couldShoot) add("had a shot, took none") else add("no shot, no attack"); for ((k, n) in end) add(k, n); end.clear() } }
        override fun pickAction(g: GameState, legal: List<Action>, rng: Rng): Action {
            val m = g.active!!
            if (m.id != who || g.turn != turn) { flush(); who = m.id; turn = g.turn; couldShoot = legal.any { it is Action.Shoot }; attacked = false }
            val a = ai.pickAction(g, legal, rng)
            if (a is Action.Shoot || a is Action.Fight || a is Action.Charge) attacked = true
            val to = when (a) { is Action.Move -> a.to; is Action.Dash -> a.to; else -> null }
            if (to != null) {
                end.clear(); last("moved"); val seen = guns(g, m, to); val d = far(g, m, to); last("guns on the end cell", seen)
                if (d > far(g, m, m.pos) + 0.5) last("moves away")
                if (seen > 0) {
                    last("ends in sight of a gun")
                    val others = legal.mapNotNull { x -> if (a is Action.Move) (x as? Action.Move)?.to else (x as? Action.Dash)?.to }.filter { far(g, m, it) <= d + 1.0 }
                    val best = others.minOfOrNull { guns(g, m, it) } ?: seen
                    if (best == 0) last("... though as near a cell was hidden from all") else if (best < seen) last("... though as near a cell had fewer guns on it")
                    if (g.rangedWeapons(m).any { w -> w.range != null && g.enemiesOf(m).any { e -> e.onTable && g.withinAt(m, to, e, e.pos, w.range!!) && g.seesAt(m, to, e, e.pos) } }) last("... with a target for its own gun there")
                }
            }
            return a
        }
    }

    @Test fun moves() {
        val games = System.getProperty("tc.templateReport")?.toIntOrNull(); val only = System.getProperty("tc.tradeOnly")
        assumeTrue(games != null && only != null, "run with -PtemplateReport=N -PtradeOnly=ids")
        val every = Templates.all(data); val sb = StringBuilder()
        for (id in only!!.split(',')) {
            val t = every.first { it.id == id.trim() }
            val ref = every.first { it.faction == "New Antioch" && it.variant == null && it.category == t.category && it.style == "horde" }
            val mine = java.util.concurrent.ConcurrentHashMap<String, Int>(); val theirs = java.util.concurrent.ConcurrentHashMap<String, Int>()
            (0 until games!!).toList().parallelStream().forEach { i ->
                val a = Rosters.warband(data, t.roster(), "A"); val b = Rosters.warband(data, ref.roster(), "B"); val asB = i / 2 % 2 == 1
                val rng = SeededRng(11L * 1_000_003L + i)
                val st = Simulator.newGame(data, TestShared.cache, if (asB) b else a, if (asB) a else b, aOnLeft = i % 2 == 0, rng = rng)
                val me = Spy(HeuristicAi(Personality.BALANCED), mine); val foe = Spy(HeuristicAi(Personality.BALANCED), theirs)
                Game(st, if (asB) arrayOf(foe, me) else arrayOf(me, foe)).play(rng); me.flush(); foe.flush()
            }
            for ((n, c) in listOf(id to mine, ref.id to theirs)) sb.append("## $n\n" + c.toSortedMap().entries.joinToString("\n") { "${it.key}: ${"%.1f".format(java.util.Locale.ROOT, it.value.toDouble() / games)}" } + "\n\n")
        }
        File("build/trade-moves.md").writeText(sb.toString())
    }

    /**
     * The AI with a change SIM-24 tried and rejected (it gains nothing), made from outside: a Move or Dash that ends in sight of an enemy gun, with no attack of its own to make from
     * there, goes instead to the cell hidden from all guns that is nearest an enemy, when that gives up at most 1" of the approach.
     */
    private class Hiding(val ai: HeuristicAi) : Player by ai {
        private fun guns(g: GameState, m: ModelState, p: Pos) = g.enemiesOf(m).count { e -> e.onTable && g.rangedWeapons(e).any { w -> w.range != null && g.withinAt(e, e.pos, m, p, w.range!!) } && g.seesAt(e, e.pos, m, p) }
        private fun far(g: GameState, m: ModelState, p: Pos) = g.enemiesOf(m).filter { it.onTable }.minOfOrNull { g.gapIn(m, p, it, it.pos) } ?: 0.0
        override fun pickAction(g: GameState, legal: List<Action>, rng: Rng): Action {
            val a = ai.pickAction(g, legal, rng); val m = g.active!!
            val to = when (a) { is Action.Move -> a.to; is Action.Dash -> a.to; else -> null } ?: return a
            if (guns(g, m, to) == 0) return a
            if (!g.act.shot && g.rangedWeapons(m).any { w -> w.range != null && !g.isHeavy(m, w) && g.enemiesOf(m).any { e -> e.onTable && g.withinAt(m, to, e, e.pos, w.range!!) && g.seesAt(m, to, e, e.pos) } }) return a
            val d = far(g, m, to); if (d <= 1.0 + 1e-6) return a
            fun cell(x: Action) = if (a is Action.Move) (x as? Action.Move)?.to else (x as? Action.Dash)?.to
            val plain = g.planHazards(m, g.movePlan(m, to) ?: return a).size
            return legal.filter { x -> cell(x)?.let { far(g, m, it) <= d + 1.0 && guns(g, m, it) == 0 && (g.movePlan(m, it)?.let { pl -> g.planHazards(m, pl).size <= plain } ?: false) } == true }
                .minByOrNull { far(g, m, cell(it)!!) } ?: a
        }
    }

    @Test fun hiding() {
        val games = System.getProperty("tc.templateReport")?.toIntOrNull(); val only = System.getProperty("tc.tradeOnly")
        assumeTrue(games != null && only != null, "run with -PtemplateReport=N -PtradeOnly=ids")
        val every = Templates.all(data); val sb = StringBuilder()
        for (id in only!!.split(',')) {
            val t = every.first { it.id == id.trim() }
            val ref = every.first { it.faction == "New Antioch" && it.variant == null && it.category == t.category && it.style == "horde" }
            for ((label, mine, theirs) in listOf(Triple("only this list hides", true, false), Triple("both sides hide", true, true))) {
                val rs = (0 until games!!).toList().parallelStream().map { i ->
                    val a = Rosters.warband(data, t.roster(), "A"); val b = Rosters.warband(data, ref.roster(), "B"); val me = if (i / 2 % 2 == 1) 1 else 0
                    val rng = SeededRng(11L * 1_000_003L + i)
                    val st = Simulator.newGame(data, TestShared.cache, if (me == 1) b else a, if (me == 1) a else b, aOnLeft = i % 2 == 0, rng = rng)
                    val ais = Array<Player>(2) { s -> HeuristicAi(Personality.BALANCED).let { ai -> if (if (s == me) mine else theirs) Hiding(ai) else ai } }
                    Game(st, ais).play(rng)
                    Triple(if (st.winner < 0) 0 else if (st.winner == me) 1 else -1, st.score(1 - me), st.score(me))
                }.toList()
                val line = "$id, $label: ${rs.count { it.first == 1 }}-${rs.count { it.first == 0 }}-${rs.count { it.first == -1 }}, lost ${rs.sumOf { it.second } / rs.size}, taken ${rs.sumOf { it.third } / rs.size}"
                sb.append(line + "\n"); File("build/trade-hiding.md").writeText(sb.toString())
            }
        }
    }
}
