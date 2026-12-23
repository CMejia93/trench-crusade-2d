package tc.engine.sim

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals

/** APP-177: a table with an Altar set up on it reads most of its [ClearanceMap] from the table before; it must say what one worked out from nothing says. */
class ClearanceCopyTest {
    @Test fun `the map of a table with pieces set up is the one worked out afresh`() {
        val rng = Random(177)
        for (sc in listOf(Scenario.SKIRMISH, Scenario.I, Scenario.XII)) {
            val table = sc.board()
            // two pieces one after the other, as Altars are set up; one of them on a deck's edge when there is a deck
            fun block(p: Pos) = setOf(p, p.step(1, 0), p.step(0, 1), p.step(1, 1)).map { it.flat }.filter { table.passable(it) }.toSet()
            val first = block(table.decks.keys.firstOrNull() ?: Pos(10, 10))
            val second = block(Pos(table.fieldLeft + 9 + rng.nextInt(18), 4 + rng.nextInt(28)))
            val quick = table.withPieces(first).withPieces(second)
            val afresh = table.withPieces(first).withPieces(second).also { it.before = null }
            for ((mm, tall) in listOf(25 to 0, 40 to 45, 60 to 0)) {
                val q = quick.clearanceFor(mm, tall); val a = afresh.clearanceFor(mm, tall); val what = "${sc.id} ${mm}mm"
                val levels = if (table.decks.isEmpty()) 0..0 else 0..1
                for (up in levels) for (x in 0..table.width * 4) for (y in 0..table.height * 4) {
                    val p = Pt(x * Geometry.LATTICE, y * Geometry.LATTICE, up)
                    assertEquals(a.canStop(p), q.canStop(p), "$what stop $p"); assertEquals(a.canPass(p), q.canPass(p), "$what pass $p")
                }
                val cells = levels.flatMap { up -> (0 until table.width).flatMap { x -> (0 until table.height).map { y -> Pos(x, y, up) } } }.filter { table.inBounds(it) }
                for (c in cells) {
                    assertEquals(a.stopsIn(c), q.stopsIn(c), "$what $c"); assertEquals(a.passesIn(c), q.passesIn(c), "$what $c")
                    assertEquals(a.height(c), q.height(c), "$what $c"); assertEquals(a.spot(c), q.spot(c), "$what $c")
                    for (n in table.neighbors(c)) assertEquals(a.passesBetween(c, n), q.passesBetween(c, n), "$what $c-$n")
                }
                repeat(2000) { val s = Pt.centreOf(cells.random(rng)); val e = Pt.centreOf(cells.random(rng)); assertEquals(a.lineClear(s, e), q.lineClear(s, e), "$what $s-$e") }
            }
        }
    }
}
