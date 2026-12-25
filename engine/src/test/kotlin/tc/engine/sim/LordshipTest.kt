package tc.engine.sim

import tc.engine.dice.SeededRng
import tc.engine.play.net.BoardDto
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** RULES-34: Mark of the Pit (Lordship of This World, Rulebook p.72). */
class LordshipTest {
    private val data = TestShared.data
    private val w = 48; private val h = 24

    /** A bare table with the piece "a", 3" by 2" of ground 2" high, its corner at 20,10, and "b", 2" by 2", at 30,10. */
    private fun board(extra: Map<Pos, Terrain> = emptyMap(), objective: Pos? = null): Board {
        val a = (20..22).flatMap { x -> (10..11).map { Pos(x, it) } }.toSet(); val b = (30..31).flatMap { x -> (10..11).map { Pos(x, it) } }.toSet()
        fun p(i: Int) = Pos(i % w, i / w)
        return Board(w, h, List(w * h) { if (p(it) in b) Terrain.COVER else extra[p(it)] ?: Terrain.OPEN }, heights = List(w * h) { if (p(it) in a) 2 else 0 }, obstacles = List(w * h) { if (p(it) in b) 2 else 0 },
            looks = List(w * h) { if (p(it) in a) Look.SANDBAGS else Look.NONE },
            features = listOf(TerrainFeature("a", FeatureKind.RAISED_GROUND, "Mound", a, objectiveMarker = objective), TerrainFeature("b", FeatureKind.COVER_CLUSTER, "Rocks", b)))
    }
    private fun game(b: Board, vararg ms: Triple<Int, String, Pos>) =
        GameState(data, b, ms.mapIndexed { i, (side, id, pos) -> ModelState(i, side, i, data.model(id), pos) }, 5, TestShared.cache, ArrayList()).also { g -> g.deployedModels += g.models }
    private val bearer = Triple(0, "praetor+lordship-of-this-world", Pos(2, 2))

    @Test fun `a piece moves up to 6 inches, whole, and leaves open ground behind (Rulebook p72)`() {
        val g = game(board(), bearer, Triple(1, "yeoman", Pos(45, 20)))
        val a = g.board.feature("a")!!
        assertEquals(listOf("a", "b"), g.lordshipPieces(0).map { it.id })
        assertNull(g.pieceMove(0, a, 5, 5), "7 inches"); assertNull(g.pieceMove(0, a, 0, 0)); assertNotNull(g.pieceMove(0, a, 0, -6))
        assertNull(g.pieceMove(0, a, 0, -6)!!.board.featureAt(Pos(20, 10)))
        val b = g.pieceMove(0, a, 0, 6)!!.board
        assertEquals(a.cells.map { Pos(it.x, it.y + 6) }.toSet(), b.feature("a")!!.cells)
        for (c in a.cells) { assertEquals(Terrain.OPEN, b.at(c)); assertEquals(0, b.heightAt(c)); val d = Pos(c.x, c.y + 6); assertEquals(2, b.heightAt(d)); assertEquals(Look.SANDBAGS, b.lookAt(d)) }
        assertEquals(g.board.feature("b"), b.feature("b"))
        assertEquals(b.feature("a"), BoardDto.of(b).board().feature("a"), "an opponent online gets the changed table")
        // an overlapping step keeps the piece whole
        assertEquals(6, g.pieceMove(0, a, 1, 0)!!.board.let { t -> (0 until w * h).count { t.heightAt(Pos(it % w, it / w)) == 2 && it % w < 28 } })
    }

    @Test fun `it ends on the battlefield, not on a piece, an objective or a friend, and a piece with a friend on it stays (Rulebook p72)`() {
        val g = game(board(), bearer, Triple(0, "wretched", Pos(17, 10)), Triple(1, "yeoman", Pos(45, 20)))
        val (a, b) = g.board.features
        assertNull(g.pieceMove(0, a, 6, 0).let { g.board.moved(a, 8, 0) }, "on another piece")
        assertNull(g.pieceMove(0, a, -4, 0), "on a friend"); assertNotNull(g.pieceMove(1, a, -4, 0), "the other side may land there")
        val near = game(board(), bearer, Triple(0, "wretched", Pos(21, 10)))
        assertEquals(listOf("b"), near.lordshipPieces(0).map { it.id }); assertEquals(2, near.lordshipPieces(1).size)
        assertEquals(listOf("b"), game(board(objective = Pos(21, 10)), bearer).lordshipPieces(0).map { it.id }, "an objective stays")
        assertNull(game(board(mapOf(Pos(21, 14) to Terrain.DIFFICULT)), bearer).let { it.pieceMove(0, it.board.feature("a")!!, 0, 4) }, "rough ground is terrain")
        val edge = game(board(), bearer).let { it.board = it.pieceMove(0, it.board.feature("a")!!, 0, -6)!!.board; it }
        assertNull(edge.pieceMove(0, edge.board.feature("a")!!, 0, -5), "off the table")
    }

    private class Picks(val piece: Pos, val to: Pos, val ok: List<Int> = listOf(0), val again: Pos? = null) : AltarHooks {
        val cards = ArrayList<String>(); private var n = 0
        override fun torture(carrier: ModelState) = false
        override fun place(carrier: ModelState, anchors: Set<Pos>): Pos? = null
        override fun chooseCell(card: CellCard): Pos { cards += card.text; return if (piece in card.options && "Pick" in card.text) piece else if (to in card.options) to else card.options.first() }
        override fun choose(card: ChoiceCard): Int = ok[n++]
    }

    @Test fun `enemies on the piece go with it and enemies under it are deployed again by their player (Rulebook p72)`() {
        val g = game(board(), bearer, Triple(1, "yeoman", Pos(21, 10)), Triple(1, "yeoman", Pos(22, 16)), Triple(1, "yeoman", Pos(28, 20)))
        val mine = Picks(Pos(20, 10), Pos(21, 16)); val theirs = Picks(Pos(-1, -1), Pos(-1, -1))
        val before = g.models[1].at
        val log = g.lordship(SeededRng(1)) { if (it == 0) mine else theirs }
        assertEquals(before.x to before.y + 600, g.models[1].at.x to g.models[1].at.y, "carried along")
        assertTrue(Deployment.inZone(g, 1, g.models[2].pos), "${g.models[2].pos}"); assertEquals(1, theirs.cards.size); assertTrue(g.models[2] in g.deployedModels)
        assertEquals(Pos(28, 20), g.models[3].pos)
        assertEquals(Terrain.OPEN, g.board.at(Pos(20, 10))); assertTrue(log.first().contains("Mark of the Pit"))
    }

    @Test fun `the player sees the table changed and may take the move back (Rulebook p72)`() {
        val g = game(board(), bearer, Triple(1, "yeoman", Pos(21, 10)))
        val was = g.board; val at = g.models[1].at
        val picks = Picks(Pos(20, 10), Pos(21, 16), ok = listOf(1, 2))
        assertTrue(g.lordship(SeededRng(1)) { if (it == 0) picks else null }.isEmpty())
        assertTrue(g.board === was); assertEquals(at, g.models[1].at); assertEquals(4, picks.cards.size)
        val gone = game(board(), bearer, Triple(1, "yeoman", Pos(40, 10))); gone.models[0].status = Status.OUT
        assertTrue(gone.lordship(SeededRng(1)) { error("no bearer on the battlefield") }.isEmpty())
    }

    @Test fun `whole games with the AI moving a piece keep the rules on every table`() {
        val a = Warband("a", listOf("praetor+lordship-of-this-world", "hell-knight", "yoke-fiend", "wretched", "wretched"))
        val b = Warband("b", listOf("lieutenant", "yeoman", "yeoman", "yeoman", "yeoman+sniper-rifle"))
        var moved = 0; var tables = 0; val pieces = ArrayList<String>()
        for (s in Scenario.all) for (seed in 1L..3L) {
            val g = Simulator.newGameUndeployed(data, TestShared.cache, a, b, seed % 2 == 0L, s, ArrayList())
            val start = g.board
            val order = Deployment.run(g, SeededRng(seed), humanSide = null) { error("no human") }
            tables++; if (order.any { "Mark of the Pit" in it }) { moved++; assertFalse(g.board === start) }
            pieces += "${s.name}: ${g.lordshipPieces(0).size} of ${start.features.size}"
            assertEquals(emptyList(), g.invariantViolations(), "${s.name} $seed: $order")
        }
        println(pieces.distinct()); println("RULES-34 Lordship: moved a piece in $moved of $tables deployments")
        assertTrue(moved * 4 >= tables, "$moved of $tables $pieces")
    }
}
