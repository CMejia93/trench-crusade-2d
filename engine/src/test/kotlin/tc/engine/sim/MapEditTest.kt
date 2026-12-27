package tc.engine.sim

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import tc.engine.dice.SeededRng

/** SCENARIOS-16 part 4: the map builder's edits. Each gives a table that can be built, or a reason. */
class MapEditTest {
    private fun ok(r: EditResult) = PlayerMaps.done(r)
    private fun no(r: EditResult): EditRefusal = (r as? EditResult.Refused ?: throw AssertionError("not refused")).reason
    private fun p(id: String, size: String? = null, turn: Int = 0) = PlayerMaps.piece(id, size, turn)
    private val empty = PlayerMaps.empty; private val alone = PlayerMaps.unmirrored
    private fun ids(l: MapLayout) = Maps.stands(l).map { it.id }

    @Test fun aPieceBringsItsTwinTurnedHalfWayRound() {
        val l = ok(MapEdit.place(empty, p("l-wall"), 8, 5))
        assertEquals(listOf("p1-a", "p1-b"), ids(l.layout)); assertEquals("p1", l.id)
        val b = Maps.board(l.layout).layoutView()
        for (y in 0 until 36) for (x in 0 until 36) assertEquals(b.at(Pos(x, y)), b.at(Pos(35 - x, 35 - y)))
        val moved = ok(MapEdit.move(l.layout, "p1", 30, 2, twin = true)).layout          // drag the twin: the piece mirrors it
        val (a, t) = Maps.stands(moved)
        assertEquals(30 to 2, t.x to t.y); assertEquals(36 - a.piece.w - 30 to 36 - a.piece.h - 2, a.x to a.y)
        assertEquals(listOf("p1"), ids(ok(MapEdit.place(alone, p("l-wall"), 8, 5)).layout), "one piece with the mirror off")
    }

    @Test fun aPieceOverTheMiddleIsCentralOrRefused() {
        val l = ok(MapEdit.place(empty, p("redoubt", "8"), 15, 13)).layout
        assertTrue(l.placements.single().central); assertEquals(14 to 14, l.placements.single().let { it.x to it.y })
        assertEquals(EditRefusal.NO_ROOM_FOR_TWIN, no(MapEdit.place(empty, p("corner-ruin-floor"), 15, 15)), "it is not the same turned half way round")
        assertEquals(EditRefusal.NO_ROOM_FOR_TWIN, no(MapEdit.place(empty, p("redoubt", "7"), 15, 15)), "an odd piece has no middle on an even table")
        ok(MapEdit.place(alone, p("corner-ruin-floor"), 15, 15))
    }

    @Test fun whatDoesNotFitIsRefusedWithItsCells() {
        val l = ok(MapEdit.place(empty, p("wrecked-tank"), 10, 10)).layout
        val out = MapEdit.place(l, p("hedge", "6"), 5, 33) as EditResult.Refused
        assertEquals(EditRefusal.OFF_TABLE, out.reason); assertEquals((36..38).map { Pos(5, it) }.toSet(), out.cells)
        assertEquals(EditRefusal.OVERLAP, no(MapEdit.place(l, p("craters"), 10, 10)))
        val walk = ok(MapEdit.place(alone, p("catwalk", "6x1x3"), 10, 10)).layout
        assertEquals(EditRefusal.DECK_OVER_DECK, no(MapEdit.place(walk, p("catwalk", "6x1x3", 1), 10, 10)))
        assertEquals(EditRefusal.NO_SUCH_PIECE, no(MapEdit.move(l, "nobody", 1, 1)))
        assertEquals(EditRefusal.NO_MARKER, no(MapEdit.setMarker(l, "p1", true)))
        assertEquals(EditRefusal.DECK_TOO_LOW, no(MapEdit.place(alone, p("duckboards"), 10, 10)), "duckboards lie over a trench")
    }

    @Test fun turningGoesThroughTheTurnsOfThePieceAndComesBack() {
        for ((id, n) in listOf("l-wall" to 4, "hedge" to 2, "wrecked-tank" to 4, "statue-saint" to 4)) {
            val first = ok(MapEdit.place(alone, p(id), 12, 12)).layout
            val turns = PieceCatalog.entry(id)!!.turns(PieceCatalog.entry(id)!!.first.key).size
            assertEquals(n, turns, "$id has $turns turns")
            var l = first; val faced = ArrayList<Int>(); repeat(turns) { l = ok(MapEdit.turn(l, "p1")).layout; faced += l.placements.single().piece.turn }
            assertEquals((1..turns).map { if (n == 4) it % 4 else faced[it - 1] }, faced, "$id goes through its turns")
            assertEquals(first.placements.single().let { Triple(it.x, it.y, it.piece.cells) }, l.placements.single().let { Triple(it.x, it.y, it.piece.cells) }, id)
        }
        assertEquals(EditRefusal.SAME_TURNED, no(MapEdit.turn(ok(MapEdit.place(alone, p("pillar"), 5, 5)).layout, "p1")))
        val edge = ok(MapEdit.turn(ok(MapEdit.place(alone, p("hedge", "8"), 0, 10)).layout, "p1")).layout.placements.single()
        assertEquals(0 to 8, edge.x to edge.piece.w, "moved in from the edge")
    }

    /** Rulebook p.30: small terrain can stand on Raised Ground. It goes with it, and is taken off with it. */
    @Test fun aSmallPieceStandsOnRaisedGroundAndGoesWithIt() {
        val hill = ok(MapEdit.place(empty, p("rock-shelf", "6x4x3"), 6, 6)).layout
        val top = hill.placements.single().piece.cells.filter { it.value.h == 3 && it.value.t == Terrain.OPEN }.keys
        val at = top.first { c -> (0..1).all { dx -> Pos(c.x + dx, c.y) in top } }
        val l = ok(MapEdit.place(hill, p("crates", "2"), 6 + at.x, 6 + at.y)).layout
        assertEquals("p1", l.placements.last().onTopOf); assertEquals(listOf("p1-a", "p1-b"), Maps.stands(l).takeLast(2).map { it.onTopOf })
        val moved = ok(MapEdit.move(l, "p1", 8, 7)).layout
        assertEquals(8 + at.x to 7 + at.y, moved.placements.first { it.id == "p2" }.let { it.x to it.y })
        ok(MapEdit.turn(moved, "p1")).layout.placements.let { assertEquals("p1", it.first { q -> q.id == "p2" }.onTopOf) }
        val gone = ok(MapEdit.remove(moved, "p1"))
        assertEquals(emptyList(), gone.layout.placements); assertEquals(listOf("p2"), gone.dropped)
        val edge = top.minWith(compareBy({ it.x }, { it.y }))
        assertEquals(EditRefusal.NOT_ON_PIECE, no(MapEdit.place(hill, p("crates", "2"), 6 + edge.x - 1, 6 + edge.y)), "half on, half off")
    }

    @Test fun aNewSizeKeepsTheCornerAndTheMarker() {
        val a = ok(MapEdit.place(alone, p("hall-end-doors", "6x6"), 10, 10)).layout
        val b = ok(MapEdit.setMarker(a, "p1", true)).layout
        assertEquals(Pos(13, 13), b.placements.single().objective)
        val c = ok(MapEdit.resize(b, "p1", "10x8")).layout.placements.single()
        assertEquals(listOf(10, 10, 10, 8), listOf(c.x, c.y, c.piece.w, c.piece.h)); assertEquals(Pos(15, 14), c.objective)
        assertEquals(EditRefusal.NO_SUCH_SIZE, no(MapEdit.resize(b, "p1", "99")))
        assertNull(ok(MapEdit.setMarker(b, "p1", false)).layout.placements.single().objective)
    }

    @Test fun aMarkerIsPutOnBothTwins() {
        val l = ok(MapEdit.setMarker(ok(MapEdit.place(empty, p("hall-end-doors", "6x6"), 8, 4)).layout, "p1", true)).layout
        val marks = Maps.stands(l).map { it.marker!! }
        assertEquals(Pos(35 - marks[0].x, 35 - marks[0].y), marks[1])
    }

    @Test fun theMirrorOffLeavesEveryPieceAndOnCopiesTheLeftHalf() {
        for (t in Maps.all) {
            val off = ok(MapEdit.setMirror(t, false)).layout
            assertTrue(off.placements.all { it.single } && !off.mirror)
            assertEquals(Maps.board(t).features.map { it.id to it.cells }, Maps.board(off).features.map { it.id to it.cells }, t.id)
            if (!t.mirror) continue                                    // SCENARIOS-21: a place has no twins to give back
            val on = ok(MapEdit.setMirror(off, true))
            assertTrue(on.layout.mirror && on.dropped.isEmpty(), "${t.id} dropped ${on.dropped}")
            assertEquals(Maps.board(t).features.map { it.cells }.toSet(), Maps.board(on.layout).features.map { it.cells }.toSet(), "${t.id}: off and on again gives the table back")
        }
        var l = ok(MapEdit.place(alone, p("shrine"), 8, 8)).layout; l = ok(MapEdit.place(l, p("rocks"), 27, 3)).layout
        val on = ok(MapEdit.setMirror(l, true)).layout
        assertEquals("shrine", on.placements.single().piece.ref?.id, "the right half is given up")
    }

    @Test fun aBuiltInTableCanBeCopiedAndEdited() {
        for (t in Maps.all) {
            var l = t.with(id = "copy", name = "Copy")
            for ((k, q) in t.placements.withIndex()) l = ok(MapEdit.move(l, q.id ?: "f${k + 1}", q.x, q.y)).layout          // put down where it was: nothing refuses it
            assertEquals(Maps.board(t).features.associate { it.id to it.cells }, Maps.board(l).features.associate { it.id to it.cells }, t.id)
        }
    }

    /** 2,000 edits at random from seeds: none throws, and [Maps.board] builds every table an edit gives, with every hard rule of the board kept. */
    @Test fun twoThousandRandomEditsGiveTablesThatCanBeBuilt() {
        var done = 0; var refused = 0; val why = HashMap<EditRefusal, Int>()
        for (seed in 1L..20L) {
            val rng = SeededRng(seed); var l = empty.with(id = "r$seed")
            repeat(100) { n ->
                when (val r = PlayerMaps.randomEdit(l, rng)) {
                    is EditResult.Refused -> { refused++; why[r.reason] = (why[r.reason] ?: 0) + 1 }
                    is EditResult.Done -> {
                        done++; l = r.layout
                        assertNull(MapEdit.problem(l), "seed $seed edit $n")
                        val b = try { Maps.board(l) } catch (e: Exception) { throw AssertionError("seed $seed edit $n: ${e.message}") }
                        assertEquals(b.features.size, b.features.map { it.id }.toSet().size)
                        val flat = b.layoutView()
                        if (l.mirror) for (y in 0 until l.h) for (x in 0 until l.w) { val v = flat.at(Pos(x, y)); if (v != flat.at(Pos(l.w - 1 - x, l.h - 1 - y))) throw AssertionError("seed $seed edit $n: not mirrored at $x,$y") }
                        if (n % 25 == 0) assertEquals(MapIo.toJson(l), MapIo.toJson(MapIo.fromJson(MapIo.toJson(l))))
                    }
                }
            }
        }
        println("random edits: $done done, $refused refused $why")
        assertTrue(done > 500 && refused > 200); for (r in listOf(EditRefusal.OFF_TABLE, EditRefusal.OVERLAP, EditRefusal.NO_ROOM_FOR_TWIN)) assertNotNull(why[r])
    }

    /** APP-201: turning one of a pair keeps them half a turn apart. */
    @Test fun aTurnedPairStaysAPair() {
        var l = ok(MapEdit.place(PlayerMaps.empty, p("wrecked-tank"), 12, 8)).layout
        for (t in listOf(1, 2, 3, 0)) {
            l = ok(MapEdit.turn(l, "p1")).layout
            assertEquals(listOf(t, (t + 2) % 4), Maps.board(l).features.filter { it.pairId == "p1" }.sortedBy { it.id }.map { it.turn })
        }
    }

    /** SCENARIOS-35: the ground is looks only (Rulebook p.79: a table's terrain is its pieces). */
    @Test fun theGroundChangesNothingOnTheBoard() {
        val l = ok(MapEdit.place(ok(MapEdit.place(empty, p("l-wall"), 8, 5)).layout, p("redoubt", "8"), 14, 14)).layout
        fun all(of: MapLayout): List<Any?> = Maps.board(of).let { b ->
            (0 until b.width).flatMap { x -> (0 until b.height).map { y -> Pos(x, y).let { listOf(b.at(it), b.heightAt(it), b.obstacleAt(it), b.lookAt(it)) } } } +
                b.features.map { listOf(it.id, it.cells, it.objectiveMarker) } + b.decks.keys
        }
        for (s in Setting.entries) {
            val on = ok(MapEdit.setGround(l, s)).layout
            assertEquals(s, on.setting); assertEquals(all(l), all(on), "$s")
            var next = ok(MapEdit.place(on, p("craters"), 2, 20)).layout
            next = ok(MapEdit.move(next, "p1", 4, 5)).layout
            next = ok(MapEdit.turn(next, "p1")).layout
            next = ok(MapEdit.setMirror(next, false)).layout
            next = ok(MapEdit.setMirror(next, true)).layout
            assertEquals(s, next.setting)
        }
    }
}
