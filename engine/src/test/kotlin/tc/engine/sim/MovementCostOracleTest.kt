package tc.engine.sim

import tc.engine.data.GameData
import tc.engine.dice.SeededRng
import java.util.PriorityQueue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Movement costs checked against a second, deliberately simple implementation written from the rules text, on every map: Difficult ground costs
 * double (so does swamp water, which is Dangerous as well; a river is only Dangerous), a climb of more than 1" costs its height (a trench wall of 3" or less is Open), NEGATE DIFFICULT TERRAIN pays 1".
 * The oracle shares nothing with GameState.stepCost / Board.isDifficult: it reads the terrain and the feature kind itself.
 */
class MovementCostOracleTest {
    private val data = TestShared.data

    private fun costOf(b: Board, from: Pos, to: Pos, negate: Boolean): Int {
        val t = b.at(to)
        val water = t == Terrain.DANGEROUS && b.featureAt(to)?.kind == FeatureKind.SWAMP
        val base = if ((t == Terrain.DIFFICULT || water) && !negate) 2 else 1
        val up = b.heightAt(to) - b.heightAt(from)
        val trenchWall = (t == Terrain.TRENCH || b.at(from) == Terrain.TRENCH) && Math.abs(up) <= 3      // trench walls up to 3" are Open terrain (rulebook p.19)
        return if (up > 1 && !trenchWall) maxOf(base, up) else base
    }

    /** Cheapest cost to every cell, by plain Dijkstra over the 8 neighbours, never entering a wall. */
    private fun oracle(b: Board, start: Pos, budget: Int, negate: Boolean): Map<Pos, Int> {
        val best = HashMap<Pos, Int>(); best[start] = 0
        val q = PriorityQueue<Pair<Pos, Int>>(compareBy { it.second }); q.add(start to 0)
        while (q.isNotEmpty()) {
            val (p, c) = q.poll()
            if (c > best.getValue(p)) continue
            for (dx in -1..1) for (dy in -1..1) {
                if (dx == 0 && dy == 0) continue
                val n = Pos(p.x + dx, p.y + dy)
                if (!b.inBounds(n) || b.at(n) == Terrain.WALL) continue
                val nc = c + costOf(b, p, n, negate)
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
        var checked = 0; var viaRough = 0
        for (l in Maps.all) {
            val b = Maps.board(l)
            val enemyAt = Pos(b.width - 1, b.height - 1)
            for ((id, negate) in listOf("janissary" to false, "desecrated-saint" to true)) {
                for (x in 2 until b.width - 2 step 5) for (y in 1 until b.height - 1 step 4) {
                    val s = Pos(x, y)
                    if (b.at(s) == Terrain.WALL || cheb(s, enemyAt) < 8) continue
                    val g = game(b, id, s, enemyAt)
                    val m = g.models[0]
                    val allowance = g.moveAllowance(m)
                    val want = oracle(b, s, allowance, negate)
                    val got = g.moveCells(m, allowance)
                    // same set of cells: the engine may only differ by cells it refuses for a reason the oracle does not model (an enemy's reach, a model in the way)
                    val missing = want.keys - got - s
                    val extra = got - want.keys
                    assertTrue(extra.isEmpty(), "${l.id} $id from $s: reaches ${extra.take(4)} that the oracle says cost too much")
                    assertTrue(missing.isEmpty(), "${l.id} $id from $s: cannot reach ${missing.take(4)} that the oracle says cost ${missing.take(4).map { want[it] }} of $allowance")
                    // and the route and cost to every one of them is the cheapest one
                    for (to in got) {
                        val plan = g.movePlan(m, to)!!
                        assertEquals(want.getValue(to), plan.cost, "${l.id} $id $s -> $to")
                        var from = s; var sum = 0
                        for ((i, c) in plan.cells.withIndex()) {
                            assertEquals(1, cheb(from, c), "${l.id} route steps are one cell")
                            sum += costOf(b, from, c, negate)
                            assertEquals(sum, plan.cum[i], "${l.id} $id $s -> $to cumulative cost at $c")
                            from = c
                        }
                        if (plan.cells.any { b.isDifficult(it) } && !negate) viaRough++
                        checked++
                    }
                }
            }
        }
        assertTrue(checked > 10_000 && viaRough > 500, "checked $checked routes, $viaRough through rough ground")
    }

    @Test fun aChargeRouteIsPricedByTheSameTerrainCosts() {
        var charges = 0; var viaRough = 0
        for (l in Maps.all) {
            val b = Maps.board(l)
            for (x in 3 until b.width - 9 step 4) for (y in 1 until b.height - 1 step 3) {
                val s = Pos(x, y); val e = Pos(x + 6, y)
                if (b.at(s) == Terrain.WALL || b.at(e) == Terrain.WALL || b.heightAt(s) != b.heightAt(e)) continue
                val g = game(b, "janissary", s, e)
                val plan = g.chargePlan(g.models[0], g.models[1]) ?: continue
                var from = s; var sum = 0
                for ((i, c) in plan.cells.withIndex()) {
                    sum += costOf(b, from, c, false)
                    assertEquals(sum, plan.cum[i], "${l.id} charge $s -> $e at $c")
                    from = c
                }
                assertTrue(plan.cost <= 12, "${l.id} a charge route costs at most 12\"")
                if (plan.cells.any { b.isDifficult(it) }) viaRough++
                charges++
            }
        }
        assertTrue(charges > 100, "only $charges charges checked")
        assertTrue(viaRough > 5, "only $viaRough charges crossed rough ground")
    }
}
