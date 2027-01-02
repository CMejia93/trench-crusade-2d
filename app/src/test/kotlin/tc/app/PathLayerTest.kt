package tc.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import tc.engine.play.Ask
import tc.engine.play.GameDriver
import tc.engine.play.GhostPath
import tc.engine.play.PathView
import tc.engine.play.Query
import tc.engine.play.Reply
import tc.engine.sim.Action
import tc.engine.sim.Pt
import java.lang.reflect.Proxy

/** APP-118 part 3: laying a path in a game that answers later (a Web Worker): each step waits for its answers and the steps keep their order. */
class PathLayerTest {
    private val waiting = ArrayDeque<() -> Unit>()
    private var asked = 0
    /** An open table without limits, whose answers wait in [waiting]. */
    private val game = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(GameDriver::class.java)) { _, m, a ->
        if (m.name == "query") {
            @Suppress("UNCHECKED_CAST") val done = a[1] as (Any?) -> Unit
            asked++
            waiting.addLast { done(reply((a[0] as Ask<*>).query as Query.Path)) }
        }
        null
    } as GameDriver
    private fun reply(q: Query.Path): Reply {
        val p = q.points
        return Reply.Path(PathView(p, p.map { false }, p, p.map { 100 }, p.size * 100, 600, emptyList(), emptyList(), q.dash, Action.Move(p.last().cell, p.last(), p.dropLast(1)), true), if (q.remaining) listOf(p) else emptyList())
    }
    private fun answerAll() { while (waiting.isNotEmpty()) waiting.removeFirst()() }

    private val layer = PathLayer(game)
    private var path: GhostPath? = null

    @Test fun quickTapsLayOneGhostEach() {
        for (x in listOf(100, 200, 300)) layer.lay({ tap(path, Pt(x, 100), false) }) { path = it }
        assertTrue(layer.busy); assertEquals(null, path)
        answerAll()
        assertFalse(layer.busy)
        assertEquals(listOf(Pt(100, 100), Pt(200, 100), Pt(300, 100)), path!!.ghosts)
        assertTrue(path!!.ring.isNotEmpty())
    }

    @Test fun aDragKeepsOnlyItsLastPointAndSettlesAfterIt() {
        for (x in 1..50) layer.lay({ dragModel(Pt(x * 10, 100), false) }, drag = true) { path = it }
        layer.lay({ path?.let { settle(it) } }) { path = it }
        answerAll()
        assertEquals(listOf(Pt(500, 100)), path!!.ghosts); assertEquals(null, path!!.held)
        assertTrue("$asked questions", asked <= 6)
    }

    /** APP-292: the marks are those of the ghost under the finger, else of the last one; none when it is lost. */
    @Test fun contactsAreThoseOfTheHeldGhostElseTheLast() {
        val board = tc.engine.sim.Board(12, 12, List(144) { if (it % 12 == 7) tc.engine.sim.Terrain.WALL else tc.engine.sim.Terrain.OPEN })
        val me = tc.engine.play.ModelView(0, 'A', "me", true, tc.engine.sim.Pos(2, 5), tc.engine.sim.Status.ACTIVE, 0, 6, false, 10)
        val wall = Pt(631, 550); val open = Pt(300, 300)
        // as a Dash every ghost after the first is out of reach
        val ghosts = tc.engine.play.GhostPaths({ p, dash -> (reply(Query.Path(p, dash, false)) as Reply.Path).path!!.copy(far = p.indices.map { dash && it > 0 }) }, { _, _ -> emptyList() })
        fun of(path: GhostPath) = PathDraw(me, path, board).contacts
        val one = ghosts.tap(null, wall, false)!!
        assertEquals(listOf(Pt(680, 550)), of(one))
        assertEquals("the last ghost", emptyList<Pt>(), of(ghosts.tap(one, open, false)!!))
        val two = ghosts.tap(ghosts.tap(null, open, false), wall, false)!!
        assertEquals(listOf(Pt(680, 550)), of(two))
        assertEquals("lost", emptyList<Pt>(), of(ghosts.switchTo(two, true)!!))
        assertEquals("held", listOf(Pt(680, 550)), of(ghosts.drag(two, 0, wall)))
    }

    /** APP-295: raised ground 4" high ([far]" on the far side) with a gap down to the table over the columns 4 and 5, and the path of [line] over it. */
    private fun over(far: Int, hops: List<tc.engine.play.Hop>, line: List<Pt> = listOf(Pt(150, 250), Pt(350, 250), Pt(750, 250))): PathDraw {
        val board = tc.engine.sim.Board(12, 5, List(60) { tc.engine.sim.Terrain.OPEN }, List(60) { if (it % 12 < 4) 4 else if (it % 12 < 6) 0 else far })
        val me = tc.engine.play.ModelView(0, 'A', "me", true, tc.engine.sim.Pos(1, 2), tc.engine.sim.Status.ACTIVE, 0, 6, false, 10)
        val paths = tc.engine.play.GhostPaths({ p, dash -> (reply(Query.Path(p, dash, false)) as Reply.Path).path!!.copy(line = line, hops = hops) }, { _, _ -> emptyList() })
        return PathDraw(me, paths.tap(null, line.last(), false)!!, board)
    }
    private fun hop(jump: Boolean) = listOf(tc.engine.play.Hop(tc.engine.sim.Pos(3, 2), tc.engine.sim.Pos(6, 2), jump))

    @Test fun theLineOfAJumpArcsOverTheGap() {
        for (far in listOf(4, 5, 1)) {
            val g = over(far, hop(true)).ground; val gap = g.filter { it.x > 4.001 && it.x < 5.999 }
            assertTrue("$far: ${gap.size} points", gap.size >= 10)
            assertTrue("$far: never under the lower edge", gap.all { it.y >= minOf(4, far) }); assertTrue("$far: over the higher one", gap.maxOf { it.y } in maxOf(4, far) + 0.6..maxOf(4, far) + 0.751)
            assertTrue("$far: along the line", g.zipWithNext().all { (a, b) -> b.x >= a.x - 1e-4 })
            assertEquals("$far: it ends on the landing", far.toDouble(), g.last().y, 1e-6)
        }
        val down = over(1, hop(true)).ground
        assertTrue("no upright piece at the landing", down.zipWithNext().none { (a, b) -> b.x > 4.5 && b.x - a.x < 1e-3 && Math.abs(b.y - a.y) > 0.01 })
    }

    @Test fun aGapSteppedAcrossIsAStraightLineAndOneWalkedThroughStaysOnTheGround() {
        assertTrue(over(4, hop(false)).ground.all { it.y == 4.0 })
        assertEquals(0.0, over(4, emptyList()).ground.minOf { it.y }, 1e-6)
    }

    @Test fun onTheMapAJumpBendsToOneSideAndTheRestIsTheLine() {
        val f = over(4, hop(true)).flat
        assertEquals("a fifth of its 2 inches", 0.4f, f.maxOf { Math.abs(it.y - 2.5f) }, 1e-3f)
        assertTrue(f.filter { it.x <= 4f || it.x >= 6f }.all { Math.abs(it.y - 2.5f) < 1e-3f })
        assertEquals(androidx.compose.ui.geometry.Offset(7.5f, 2.5f), f.last())
        for (h in listOf(emptyList(), hop(false))) assertEquals(listOf(1.5f, 3.5f, 7.5f), over(4, h).flat.map { it.x })
    }

    @Test fun anotherPromptDropsWhatIsBeingLaid() {
        layer.lay({ tap(null, Pt(100, 100), false) }) { path = it }
        layer.reset()
        answerAll()
        assertEquals(null, path); assertFalse(layer.busy)
    }
}
