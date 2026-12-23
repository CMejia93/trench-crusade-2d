package tc.app

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/** The relay in this process, with one room (relay/README.md): two seats kept by their tokens, frames thrown away while the other player is away. */
internal class FakeRelay : Relay {
    val code = "ABC234"
    private inner class Seat(val token: String) { var line: Line? = null }
    private val seats = ArrayList<Seat>()
    /** No line opens while true. */
    @Volatile var down = false
    @Volatile var opened = 0

    private inner class Line(val events: SocketEvents) : Socket {
        var seat: Seat? = null
        private val todo = LinkedBlockingQueue<() -> Unit>()
        private val thread = Thread { while (true) try { todo.take()() } catch (_: InterruptedException) { break } }.apply { isDaemon = true; start() }
        fun later(what: () -> Unit) { todo += what }
        override fun send(frame: ByteArray) { synchronized(seats) { if (seat?.line === this) seats.firstOrNull { it !== seat }?.line?.let { to -> to.later { to.events.bytes(frame) } } } }
        override fun close() = end()
        fun end() { synchronized(seats) { if (seat?.line === this) { seat!!.line = null; tellOthers(seat!!, false) } }; later { events.closed(); thread.interrupt() } }
    }
    private fun tellOthers(seat: Seat, here: Boolean) { for (s in seats) if (s !== seat) s.line?.let { l -> l.later { l.events.text("""{"type":"peer","here":$here}""") } } }

    override fun newRoom(done: (String?) -> Unit) = done(if (down) null else code)
    override fun open(path: String, events: SocketEvents): Socket {
        val line = Line(events)
        opened++
        val token = path.substringAfter("?token=", "")
        synchronized(seats) {
            if (down) { line.end(); return line }
            line.later { events.opened(line) }
            val seat = if (token.isEmpty()) (if (seats.size < 2) Seat("t${seats.size}").also { seats += it } else null) else seats.firstOrNull { it.token == token }
            val no = if (code !in path) "no_room" else if (seat == null) (if (token.isEmpty()) "full" else "bad_token") else null
            if (no != null) { line.later { events.text("""{"type":"refused","reason":"$no"}""") }; line.end(); return line }
            seat!!.line?.end()
            seat.line = line; line.seat = seat
            line.later { events.text("""{"type":"seat","seat":"x","code":"$code","token":"${seat.token}"}""") }
            val here = seats.any { it !== seat && it.line != null }
            line.later { events.text("""{"type":"peer","here":$here}""") }
            tellOthers(seat, true)
        }
        return line
    }
    /** Breaks the line of the player who took a seat [n]th. */
    fun cut(n: Int) = synchronized(seats) { seats[n].line }!!.end()
}

/** APP-108: a player's seat in a room of the relay: the line that comes back by itself, and what the relay says. */
class OnlineLineTest {
    private val relay = FakeRelay()
    private val scope = CoroutineScope(Dispatchers.Default)
    @After fun stop() = scope.cancel()

    private inner class Player : RelayLink.Events {
        val news = LinkedBlockingQueue<String>(); val got = LinkedBlockingQueue<String>()
        @Volatile var line: RelayLine? = null
        override fun line(line: RelayLine, peer: Boolean) { this.line = line; line.onMessage = { got += it.decodeToString() }; news += "line $peer" }
        override fun peer(line: RelayLine, here: Boolean) { news += "peer $here" }
        override fun down() { news += "down" }
        override fun refused(reason: String) { news += "refused $reason" }
        fun next(): String? = news.poll(10, TimeUnit.SECONDS)
        fun link(code: String = relay.code, token: String? = null) = RelayLink(relay, code, token, scope, this, listOf(20L)).also { it.start() }
    }

    @Test fun twoPlayersMeetAndTheLineComesBack() {
        val a = Player(); val b = Player()
        val linkA = a.link(); assertEquals("line false", a.next())
        val linkB = b.link(); assertEquals("line true", b.next()); assertEquals("peer true", a.next())
        a.line!!.send("hello".encodeToByteArray()); assertEquals("hello", b.got.poll(10, TimeUnit.SECONDS))

        // the relay is out of reach for a while; the seat is taken back with its token
        relay.down = true; relay.cut(0); assertEquals("down", a.next()); assertEquals("peer false", b.next())
        val tries = relay.opened
        while (relay.opened < tries + 3) Thread.sleep(5)
        relay.down = false
        var n = a.next(); while (n == "down") n = a.next()
        assertEquals("line true", n); assertEquals("peer true", b.next())
        b.line!!.send("again".encodeToByteArray()); assertEquals("again", a.got.poll(10, TimeUnit.SECONDS))

        val c = Player(); c.link(); assertEquals("refused full", c.next())
        val d = Player(); d.link(code = "ZZZZZZ"); assertEquals("refused no_room", d.next())
        linkA.close(); assertEquals("peer false", b.next()); linkB.close()
        assertNull("a player who has left is told nothing", a.news.poll(200, TimeUnit.MILLISECONDS))
    }

    @Test fun whatArrivesBeforeAnyoneListensIsKeptInOrder() {
        val line = RelayLine(); val got = ArrayList<Int>()
        for (i in 0..4) line.take(byteArrayOf(i.toByte()))
        // the first listener hands over to the next, as joining does when the match starts
        line.onMessage = { m -> got += m[0].toInt(); line.onMessage = { got += 10 + it[0] } }
        line.take(byteArrayOf(5))
        assertEquals(listOf(0, 11, 12, 13, 14, 15), got)
    }

    @Test fun aRoomCodeIsReadFromWhatIsTypedOrPasted() {
        assertEquals("ABC234", RoomCode.of("abc234"))
        assertEquals("ABC", RoomCode.of(" ab-c01"))
        assertEquals("N8748M", RoomCode.of("Play Trench Crusade 2D with me: Play online, Join, room code N8748M"))
        assertTrue(RoomCode.of("ABC234567").length == RoomCode.LENGTH)
    }
}
