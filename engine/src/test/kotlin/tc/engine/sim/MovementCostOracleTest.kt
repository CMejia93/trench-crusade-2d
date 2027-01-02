package tc.engine.sim

import tc.engine.data.GameData
import tc.engine.dice.SeededRng
import java.util.PriorityQueue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Movement costs checked against a second, deliberately simple implementation written from the rules text, on every map: Difficult ground costs
 * double (so does swamp water, which is Dangerous as well; a river is only Dangerous), a step up of more than 1" costs its height (a trench wall too, though it takes no roll), NEGATE DIFFICULT TERRAIN pays 1".
 * Costs are hundredths of an inch: a step across a cell side is 1", across a corner 1.41" (Rulebook p.17, moves are measured in inches). Over plain level
 * ground the engine measures straight runs (any angle), so its costs lie between a tape measure from the start and the oracle's grid cost.
 * The oracle shares nothing with GameState.stepCost / Board.isDifficult: it reads the terrain and the feature kind itself. Only where a base can pass
 * (half of it through a gap, p.19) and stop (all of it, p.15), and the height a 60mm base stands at (MOVE-6), comes from the engine's clearance map,
 * which GeometryTest and LargeBaseLevelTest check on their own. It knows one level, so it plays the tables without their decks (MOVE-17): DeckMoveTest and
 * PlacesTest check moving on, under and onto those.
 */
class MovementCostOracleTest {
    private val data = TestShared.data

    /** The table of [l] without its decks (MOVE-17); a marker on one is left out with it. */
    private fun flatBoard(l: MapLayout): Board = Maps.board(MapLayout(l.id, l.name, l.w, l.h, l.placements.mapNotNull { p ->
        val cells = p.piece.cells.filterKeys { it.up == 0 }
        if (cells.size == p.piece.cells.size) p else if (cells.isEmpty()) null else p.piece.let { q ->
            Placement(Piece(q.name, q.w, q.h, cells, q.about, q.sectionRow, q.kind, q.sectionCol), p.x, p.y, p.central, p.id, p.objective?.takeIf { it.up == 0 }, p.single, p.onTopOf)
        }
    }, zone = l.zone, digs = l.digs))

    private fun costOf(b: Board, from: Pos, to: Pos, negate: Boolean, mm: Int = 25): Int {
        val t = b.at(to)
        val water = t == Terrain.DANGEROUS && b.featureAt(to)?.kind == FeatureKind.SWAMP
        val base = (if ((t == Terrain.DIFFICULT || water) && !negate) 2 else 1) * (if (from.x != to.x && from.y != to.y) 141 else 100)
        val up = rise(b, from, to, mm)
        // MOVE-5: a ladder is Open terrain but as tall as the face, so a step on it, up or down, costs its height like a climb (the oracle reads the board's ladders itself)
        // MOVE-23: whatever is more than 1" up costs its height, a climb or a trench wall alike; a way down costs it only on a ladder or an embankment's side (SCENARIOS-25)
        return if (b.ladderBetween(from, to) || openSide(b, from, to, mm) || up > 1) maxOf(base, Math.abs(up) * 100) else base
    }

    /** MOVE-29: how far up a step goes (p.19, p.30): out of a cell with an obstacle nobody stands on, from the ground that obstacle stands on. */
    private fun rise(b: Board, from: Pos, to: Pos, mm: Int): Int {
        val up = b.standHeight(to, mm) - b.standHeight(from, mm)
        val onIt = b.standHeight(from, mm) == b.groundAt(from) + b.obstacleAt(from)
        return if (up > 0 && onIt && !b.lookAt(from).standable && b.obstacleAt(from) > 0) up + b.obstacleAt(from) else up
    }

    /** MOVE-29: no gap for a diagonal step (p.19): both cells beside it are walls, or a Climb from the higher of its ends whatever ladders they have. */
    private fun shut(b: Board, from: Pos, to: Pos, mm: Int): Boolean {
        if (from.x == to.x || from.y == to.y) return false
        val high = if (b.standHeight(from, mm) > b.standHeight(to, mm)) from else to
        return listOf(Pos(from.x, to.y), Pos(to.x, from.y)).all { !b.passable(it) || (rise(b, high, it, mm) > 1 && !trenchSide(b, high, it, mm)) }
    }

    /** A step up of more than 1" that is a sheer surface to Climb: trench walls up to 3" are Open terrain (Rulebook p.19), the outer sides of a trench's bank too (MOVE-21), and so is a face with a ladder (MOVE-5). */
    private fun climbsUp(b: Board, from: Pos, to: Pos, mm: Int = 25): Boolean {
        val up = rise(b, from, to, mm)
        val ladder = b.ladderBetween(from, to) || from in b.ladders || to in b.ladders
        return up > 1 && !(up <= 3 && trenchSide(b, from, to, mm)) && !ladder && !openSide(b, from, to, mm)
    }

    /** A step up or down of up to 3" that is a trench wall or the outer side of a trench's bank (p.19, MOVE-21). */
    private fun trenchSide(b: Board, from: Pos, to: Pos, mm: Int): Boolean {
        val up = b.standHeight(to, mm) - b.standHeight(from, mm)
        // MOVE-21: a side of a trench's bank (a zone parapet or a trench piece) of up to 3" is a trench wall, unless the higher cell has a wall or blocker on it; any
        // other side of raised ground of more than 1" is a Climb (Christian, stricter than p.30)
        val top = if (up >= 0) to else from
        val bank = b.featureAt(top)?.let { it.id.startsWith("zone-parapet-") || it.kind == FeatureKind.TRENCH_CORRIDOR } == true
        val bankSide = Math.abs(up) <= 3 && bank && b.obstacleAt(top) == 0
        // MOVE-23: beside a trench's floor only the trench itself (its floor, its bank) and the table around a dug one are its wall, never what stands there
        val beside = b.at(to) == Terrain.TRENCH || b.at(from) == Terrain.TRENCH
        val trenchWall = beside && Math.abs(up) <= 3 && b.heightAt(top) == b.groundAt(top) && (b.at(top) == Terrain.TRENCH || bank || b.groundAt(top) <= 0)
        return trenchWall || bankSide
    }

    /**
     * MOVE-30: a Jump Down of 3" or more (Rulebook p.20), counted to the first surface a model can occupy: the ground under an obstacle nobody stands on. Not down a trench wall of
     * up to 3" (p.19), a ladder or the side of an embankment. [tops]: the rule before, which stopped at the top of the obstacle.
     */
    private fun fallsDown(b: Board, from: Pos, to: Pos, mm: Int, tops: Boolean = false): Boolean {
        val lands = if (!tops && b.obstacleAt(to) > 0 && !b.lookAt(to).standable && b.standHeight(to, mm) == b.heightAt(to) && b.heightAt(to) < b.standHeight(from, mm)) b.groundAt(to) else b.standHeight(to, mm)
        val down = b.standHeight(from, mm) - lands
        return down >= 3 && !(down == 3 && trenchSide(b, from, to, mm)) && !b.ladderBetween(from, to) && !openSide(b, from, to, mm)
    }

    @Test fun everyStepDownOnEveryMapFallsAsTheBookSays() {
        val changed = LinkedHashMap<String, Int>(); var fallen = 0
        for (l in Maps.all) {
            val b = flatBoard(l); val g = game(b, "janissary", Pos(1, 1), Pos(b.width - 1, b.height - 1)); val m = g.models[0]; val mm = g.baseMm(m)
            for (i in 0 until b.width * b.height) for (to in b.neighbors(Pos(i % b.width, i / b.width))) {
                val from = Pos(i % b.width, i / b.width)
                if (!b.passable(from) || !b.passable(to)) continue
                val want = fallsDown(b, from, to, mm)
                assertEquals(want, g.falls(from, to, m), "${l.id} $from -> $to")
                if (want) fallen++
                if (want != fallsDown(b, from, to, mm, tops = true)) changed.merge(l.id, 1, Int::plus)
            }
        }
        println("MOVE-30 steps that are a Fall now, by map: $changed")
        assertTrue(fallen > 1000, "$fallen falls")
    }

    /** SCENARIOS-25: a side of an embankment is Open terrain (Rulebook p.84): like a ladder, no Climb, and its height up or down. */
    private fun openSide(b: Board, from: Pos, to: Pos, mm: Int): Boolean {
        val up = b.standHeight(to, mm) - b.standHeight(from, mm)
        return Math.abs(up) > 1 && b.featureAt(if (up > 0) to else from)?.dress == Dress.EMBANKMENT
    }

    /** Straight-line distance between two cell centres in hundredths: no route can be shorter. */
    private fun tape(a: Pos, b: Pos): Int = Math.round(Math.hypot((a.x - b.x).toDouble(), (a.y - b.y).toDouble()) * 100).toInt() - cheb(a, b)   // less a hundredth a step: a diagonal counts 1.41" (each straight run is rounded once, so runs may also exceed the grid sum by as much)

    /** Cheapest cost to every cell, by plain Dijkstra over the 8 neighbours, never entering a wall. */
    private fun oracle(b: Board, start: Pos, budget: Int, negate: Boolean, mm: Int, passes: (Pos, Pos) -> Boolean = { _, _ -> true }): Map<Pos, Int> {
        val best = HashMap<Pos, Int>(); best[start] = 0
        val q = PriorityQueue<Pair<Pos, Int>>(compareBy { it.second }); q.add(start to 0)
        while (q.isNotEmpty()) {
            val (p, c) = q.poll()
            if (c > best.getValue(p)) continue
            for (dx in -1..1) for (dy in -1..1) {
                if (dx == 0 && dy == 0) continue
                val n = Pos(p.x + dx, p.y + dy)
                if (!b.inBounds(n) || b.at(n) == Terrain.WALL || !passes(p, n)) continue
                val nc = c + costOf(b, p, n, negate, mm)
                if (nc <= budget && nc < (best[n] ?: Int.MAX_VALUE)) { best[n] = nc; q.add(n to nc) }
            }
        }
        return best
    }

    private fun game(b: Board, id: String, at: Pos, enemyAt: Pos): GameState {
        val models = listOf(ModelState(0, 0, 0, data.model(id), at), ModelState(1, 1, 1, data.model("azeb-skirmisher"), enemyAt))
        val g = GameState(data, b, models, 5, OddsCache(data), scenario = Scenario.SKIRMISH)
        g.startTurn(SeededRng(1)); g.beginActivation(models[0])
        return g
    }

    @org.junit.jupiter.api.Tag("slow")
    @Test fun everyMoveRouteAndReachOnEveryMapMatchesTheOracle() {
        var checked = 0; var viaRough = 0; var jumped = 0
        for (l in Maps.all) {
            val b = flatBoard(l)
            val enemyAt = Pos(b.width - 1, b.height - 1)
            for ((id, negate) in listOf("janissary" to false, "desecrated-saint" to true)) {
                for (x in 2 until b.width - 2 step 5) for (y in 1 until b.height - 1 step 4) {
                    val s = Pos(x, y)
                    if (b.at(s) == Terrain.WALL || cheb(s, enemyAt) < 8) continue
                    val g = game(b, id, s, enemyAt)
                    val m = g.models[0]; val mm = g.baseMm(m)
                    val allowance = g.moveAllowanceH(m) / 100
                    // a step keeps half the base clear the whole way (p.19), not only at the cell it ends in: a diagonal between two wall corners is no gap.
                    // MOVE-13: a climb ends with more than half the base on the surface (p.15) and may not stop partway up (p.19), so the oracle climbs only
                    // onto a cell the base fits on (the engine Climbs Over thinner pieces in one step, which the route check below treats like a jump)
                    // MOVE-26: nobody goes up or down by more than 1" through the stone over a door or a window (p.19)
                    fun stone(f: Pos, t: Pos): Boolean { val x = b.standHeight(f, mm); val y = b.standHeight(t, mm); return Math.abs(x - y) > 1 && b.underLintel(if (x < y) f else t) }
                    val want = oracle(b, s, allowance * 100, negate, mm) { f, t -> g.squeezes(f, t, m) && !stone(f, t) && !shut(b, f, t, mm) && (!climbsUp(b, f, t, mm) || g.fits(t, m)) }
                    val got = g.moveCells(m, allowance)
                    // same set of cells: the engine may only differ by cells it refuses for a reason the oracle does not model (an enemy's reach, a model in the way)
                    // MOVE-14 M0: a cell at the very edge of the Move from the centre may be just out of reach from the base's own point
                    // (and that first stretch counts double when the first step is onto Difficult ground: the engine scales the step's cost to its length)
                    val firstRate = if (!negate && (-1..1).any { dx -> (-1..1).any { dy -> Pos(s.x + dx, s.y + dy).let { n -> b.inBounds(n) && costOf(b, s, n, false) == 2 * costOf(b, s, n, true) } } }) 2 else 1
                    val missing = want.keys.filter { g.fits(it, m) && want.getValue(it) + firstRate * Math.round(m.at.distTo(Pt.centreOf(s)) * 100) <= allowance * 100 }.toSet() - got - s
                    // any angle reaches a little further than the grid oracle, but never past what a tape measure allows, unless it jumps a gap
                    // (p.20: placing the model on the far side is free)
                    // MOVE-14 M0: measured from where the base stands (its cell's best spot, not always the centre)
                    fun tapeFrom(c: Pos) = Math.round(m.at.distTo(Pt.centreOf(c)) * 100).toInt() - cheb(s, c)
                    val offCentre = Math.round(m.at.distTo(Pt.centreOf(s)) * 100 * 2).toInt()
                    val extra = (got - want.keys).filter { tapeFrom(it) > allowance * 100 && g.movePlan(m, it)!!.let { p -> (listOf(s) + p.cells).zipWithNext().none { (a, c) -> cheb(a, c) > 1 } } }
                    assertTrue(extra.isEmpty(), "${l.id} $id from $s: reaches ${extra.take(4)} beyond its move in a straight line")
                    assertTrue(missing.isEmpty(), "${l.id} $id from $s: cannot reach ${missing.take(4)} that the oracle says cost ${missing.take(4).map { want[it] }} of $allowance")
                    // and the route and cost to every one of them is the cheapest one
                    for (to in got) {
                        val plan = g.movePlan(m, to)!!
                        // MOVE-29: no straight run, sampled every 1/50", goes over a cell that is a climb from the cell of the route beside it (p.30)
                        for ((p, q) in plan.pts.zipWithNext()) {
                            if (cheb(p.cell, q.cell) < 2 || (listOf(s) + plan.cells).zipWithNext().any { (f, t) -> cheb(f, t) > 1 }) continue
                            var at = p.cell; val n = Math.ceil(Math.hypot((q.x - p.x).toDouble(), (q.y - p.y).toDouble()) / 2).toInt()
                            for (i in 1..n) {
                                val px = p.x + (q.x - p.x) * i / n.toDouble(); val py = p.y + (q.y - p.y) * i / n.toDouble()
                                if (i < n && (minOf(px.mod(100.0), 100 - px.mod(100.0)) < 1.5 || minOf(py.mod(100.0), 100 - py.mod(100.0)) < 1.5)) continue   // on the edge between two cells
                                val c = Pos(Math.floor(px / 100).toInt(), Math.floor(py / 100).toInt())
                                if (c != at) { assertTrue(!climbsUp(b, at, c, mm), "${l.id} $id $s -> $to: the run $p to $q goes up onto $c"); if (c in plan.cells) at = c }
                            }
                        }
                        val jumps = (listOf(s) + plan.cells).zipWithNext().filter { (a, c) -> cheb(a, c) > 1 }
                        if (jumps.isNotEmpty()) {
                            // p.20: each jump crosses cells at least 1" lower than both sides, no wider than half the Movement (a climb over a thin piece also
                            // moves more than one cell in a step)
                            for ((a, c) in jumps) {
                                val gap = b.line(a, c).filter { it != a && it != c }
                                if (gap.isNotEmpty() && climbsUp(b, a, gap.first(), mm)) {
                                    // MOVE-13 (p.19): Climbing Over a piece the base cannot stand on, one or two cells thick, in one straight step to where it fits
                                    // (up to two more cells beyond it); the cost is the height up and the length across, never less than the climb alone
                                    val dx = Integer.signum(c.x - a.x); val dy = Integer.signum(c.y - a.y)
                                    assertTrue(c == Pos(a.x + dx * (gap.size + 1), a.y + dy * (gap.size + 1)) && gap.size <= 4, "${l.id} $id climb over $a -> $c is not one straight step")
                                    assertTrue(!g.fits(gap.first(), m) && g.fits(c, m), "${l.id} $id climb over $a -> $c onto a piece the base fits on, or to no room")
                                    val i = plan.cells.indexOf(c)
                                    assertTrue(plan.cum[i] - (if (i == 0) 0 else plan.cum[i - 1]) >= (b.heightAt(gap.first()) - b.standHeight(a, mm)) * 100, "${l.id} $id climb over $a -> $c costs less than its height")
                                    continue
                                }
                                assertTrue(gap.all { b.standHeight(it, mm) <= minOf(b.standHeight(a, mm), b.standHeight(c, mm)) - 1 }, "${l.id} $id jump $a -> $c over $gap")
                                assertTrue(gap.size * (if (a.x != c.x && a.y != c.y) 141 else 100) <= m.def.move * 50, "${l.id} $id jump $a -> $c too wide")
                            }
                            assertTrue(plan.cum.zipWithNext().all { (x, y) -> x <= y } && plan.len <= allowance * 100, "${l.id} $id $s -> $to: ${plan.cum}")
                            jumped++; checked++; continue
                        }
                        assertTrue(plan.len >= tapeFrom(to) && (to !in want || plan.len <= want.getValue(to) + plan.cells.size + offCentre), "${l.id} $id $s -> $to: ${plan.len} vs ${want[to]}")
                        var from = s; var sum = 0
                        for ((i, c) in plan.cells.withIndex()) {
                            assertEquals(1, cheb(from, c), "${l.id} route steps are one cell")
                            sum += costOf(b, from, c, negate, mm)
                            assertTrue(plan.cum[i] in tapeFrom(c)..sum + i + 1 + offCentre, "${l.id} $id $s -> $to cumulative cost at $c: ${plan.cum[i]} not in ${tapeFrom(c)}..$sum")
                            from = c
                        }
                        if (plan.cells.any { b.isDifficult(it) } && !negate) viaRough++
                        checked++
                    }
                }
            }
        }
        assertTrue(checked > 10_000 && viaRough > 500, "checked $checked routes, $viaRough through rough ground, $jumped jumping a gap")
    }

    @Test fun aChargeRouteIsPricedByTheSameTerrainCosts() {
        var charges = 0; var viaRough = 0
        for (l in Maps.all) {
            val b = flatBoard(l)
            for (x in 3 until b.width - 9 step 4) for (y in 1 until b.height - 1 step 3) {
                val s = Pos(x, y); val e = Pos(x + 6, y)
                if (b.at(s) == Terrain.WALL || b.at(e) == Terrain.WALL || b.heightAt(s) != b.heightAt(e)) continue
                val g = game(b, "janissary", s, e)
                val plan = g.chargePlan(g.models[0], g.models[1]) ?: continue
                var from = s; var sum = 0
                for ((i, c) in plan.cells.withIndex()) {
                    assertEquals(1, cheb(from, c), "${l.id} route steps are one cell")
                    sum += costOf(b, from, c, false)
                    // any angle: never more than the same cells along the grid, never less than a tape measure from the start
                    assertTrue(plan.cum[i] in tape(s, c)..sum + i + 1, "${l.id} charge $s -> $e at $c: ${plan.cum[i]} not in ${tape(s, c)}..$sum")
                    from = c
                }
                assertTrue(plan.len <= 1200, "${l.id} a charge route costs at most 12\"")
                if (plan.cells.any { b.isDifficult(it) }) viaRough++
                charges++
            }
        }
        assertTrue(charges > 100, "only $charges charges checked")
        assertTrue(viaRough > 5, "only $viaRough charges crossed rough ground")
    }
}
