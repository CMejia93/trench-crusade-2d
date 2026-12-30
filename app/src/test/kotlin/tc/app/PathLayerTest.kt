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

    @Test fun anotherPromptDropsWhatIsBeingLaid() {
        layer.lay({ tap(null, Pt(100, 100), false) }) { path = it }
        layer.reset()
        answerAll()
        assertEquals(null, path); assertFalse(layer.busy)
    }
}
