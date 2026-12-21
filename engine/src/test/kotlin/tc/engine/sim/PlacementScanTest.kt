package tc.engine.sim

import org.junit.jupiter.api.Tag
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * MOVE-4 and MOVE-5 (docs/plans/2026-12-13-movement-and-screen-fixes.md): scans of every table of the game. Rulebook p.15, Model Placement: a model may stand
 * where "more than half of the model's base is on the battlefield or in terrain" (a 60mm base also where its centre is over a lower cell, MOVE-6); p.19: ladders, ramps and stairs are Open terrain.
 */
class PlacementScanTest {
    /** A level whose own cells hold more than half of the base, with nothing under the base more than 1" above it and nothing Impassable; null when there is none. */
    private fun ruleLevel(b: Board, c: Pt, r: Double): Int? {
        val cov = Geometry.coverage(c, r)
        if (cov.keys.any { !b.inBounds(it) || !b.passable(it) }) return null
        val total = cov.values.sum()
        return cov.keys.map { b.heightAt(it) }.distinct().firstOrNull { h ->
            cov.keys.none { b.heightAt(it) > h + 1 } && cov.entries.sumOf { (p, a) -> if (b.heightAt(p) == h) a else 0.0 } / total > 0.5 + 1e-3 }
    }

    @Tag("slow") @Test fun `p15 - a base with more than half on a level is refused only on obstacles, on every table`() {
        val bases = listOf(25, 32, 40, 50, 60)
        val count = sortedMapOf<String, Int>(); val bad = ArrayList<String>()
        for (l in Maps.all) {
            val b = Maps.board(l)
            for (mm in bases) {
                val r = Geometry.radius(mm); val step = Geometry.LATTICE
                for (j in 0..b.height * Geometry.UNIT / step) for (i in 0..b.width * Geometry.UNIT / step) {
                    val c = Pt(i * step, j * step)
                    val pl = Geometry.place(b, c, r)
                    if (pl.ok || !b.inBounds(c.cell)) continue
                    val h = ruleLevel(b, c, r) ?: continue
                    // centred in the notch of a ledge it counts as on the lower cell (a model stands at the height of its cell): the ledge's own cell takes it there
                    val near = (-1..1).any { dy -> (-1..1).any { dx -> Pos(c.cell.x + dx, c.cell.y + dy).let { n -> b.inBounds(n) && b.standHeight(n, mm) == h && b.clearanceFor(mm).stopsIn(n) } } }
                    val look = Geometry.overlapped(c, r).filter { b.inBounds(it) && !b.standableAt(it) }.map { b.lookAt(it) }.distinct().joinToString("+")
                    val key = "${pl.reason} ${look.ifEmpty { "-" }}"
                    count.merge(key, 1, Int::plus)
                    if (look.isEmpty() && !near && pl.reason != "off the table edge") bad += "${l.id} ${mm}mm at ${c.x / 100.0},${c.y / 100.0}: level $h, ${pl.reason}"
                }
            }
        }
        assertTrue(bad.isEmpty(), "${bad.size} spots the rule allows and the game refuses: ${bad.take(8)} (all refusals: $count)")
    }

    @Test fun `p19 - every raised level of every table has a way up with no Climb`() {
        val bad = ArrayList<String>()
        for (l in Maps.all) {
            val b = Maps.board(l)
            val g = GameState(TestShared.data, b, listOf(ModelState(0, 0, 0, TestShared.data.model("yeoman"), Pos(0, 0)), ModelState(1, 1, 0, TestShared.data.model("yeoman"), Pos(b.width - 1, 0))), 5, TestShared.cache, null)
            val cells = (0 until b.height).flatMap { y -> (0 until b.width).map { x -> Pos(x, y) } }.filter { b.passable(it) }
            val reached = cells.filter { b.heightAt(it) == 0 }.toHashSet(); val todo = ArrayDeque(reached)
            while (todo.isNotEmpty()) { val p = todo.removeFirst(); for (n in b.neighbors(p)) if (b.passable(n) && n !in reached && !g.climbs(p, n)) { reached += n; todo += n } }
            // SCENARIOS-7: a rock stack is only climbed (Christian, 2026-12-20): a block of raised ground with sheer sides all round and no ladder
            fun climbedOnly(f: TerrainFeature?) = f != null && f.kind == FeatureKind.RAISED_GROUND && f.cells.all { b.groundAt(it) >= 3 && it !in b.ladders }
            val left = cells.filter { it !in reached && b.groundAt(it) >= 2 && b.obstacleAt(it) == 0 && !climbedOnly(b.featureAt(it)) }.toHashSet()
            while (left.isNotEmpty()) {
                val start = left.first(); val level = HashSet<Pos>(); val q = ArrayDeque(listOf(start)); left -= start
                while (q.isNotEmpty()) { val p = q.removeFirst(); level += p; for (n in b.neighbors(p)) if (n in left && b.groundAt(n) == b.groundAt(p)) { left -= n; q += n } }
                if (level.any { b.clearanceFor(25).stopsIn(it) }) bad += "${l.id}: ${b.groundAt(start)}\" at ${start.x},${start.y} (${level.size} cells, ${b.featureAt(start)?.name})"
            }
        }
        assertTrue(bad.isEmpty(), "${bad.size} levels without a safe way up:\n" + bad.joinToString("\n"))
    }
}
