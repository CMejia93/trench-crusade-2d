package tc.app

import androidx.compose.runtime.Composable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import tc.engine.roster.Format
import tc.engine.sim.Scenario
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/**
 * The relay in this process, with one room (relay/README.md): two seats kept by their tokens, frames thrown away while the other player is away. APP-247: the host's
 * three messages, and the list, with this room in it while it is open and has a free seat, or [listing].
 */
internal class FakeRelay : Relay {
    val code = "ABC234"
    private inner class Seat(val token: String) { var line: Line? = null }
    private val seats = ArrayList<Seat>()
    private var seated = 0
    private var card: JsonObject? = null
    /** What the host has told the relay. */
    val said = LinkedBlockingQueue<String>()
    /** Shown in place of this room; no list can be had while [down]. */
    @Volatile var listing: List<OpenRoom>? = null
    @Volatile var asked = 0
    /** How many times faster than the clock [pause] goes. */
    @Volatile var speed = 1
    /** No line opens while true. */
    @Volatile var down = false
    @Volatile var opened = 0

    private inner class Line(val events: SocketEvents) : Socket {
        var seat: Seat? = null
        private val todo = LinkedBlockingQueue<() -> Unit>()
        private val thread = Thread { while (true) try { todo.take()() } catch (_: InterruptedException) { break } }.apply { isDaemon = true; start() }
        fun later(what: () -> Unit) { todo += what }
        override fun send(frame: ByteArray) { synchronized(seats) { if (seat?.line === this) seats.firstOrNull { it !== seat }?.line?.let { to -> to.later { to.events.bytes(frame) } } } }
        override fun say(words: String) = synchronized(seats) {
            check(seat === seats.firstOrNull()) { "only the host may talk to the relay" }
            said += words
            val o = Json.parseToJsonElement(words).jsonObject
            when (o["type"]!!.jsonPrimitive.content) {
                "open" -> { card = o["card"]!!.jsonObject; if (seats.size > 1 && seats[1].line == null) seats.removeAt(1) }
                "close" -> card = null
                "free" -> seats.removeAt(1).let { out ->
                    out.line?.let { l -> l.later { l.events.text("""{"type":"refused","reason":"removed"}""") }; out.line = null; l.end() }
                    tellOthers(out, false)
                }
            }
        }
        override fun close() = end()
        fun end() {
            synchronized(seats) { seat?.let { s -> if (s.line === this) { s.line = null; tellOthers(s, false); if (card != null && s !== seats[0]) seats.remove(s) } } }
            later { events.closed(); thread.interrupt() }
        }
    }
    private fun tellOthers(seat: Seat, here: Boolean) { for (s in seats) if (s !== seat) s.line?.let { l -> l.later { l.events.text("""{"type":"peer","here":$here}""") } } }

    override fun newRoom(done: (String?) -> Unit) = done(if (down) null else code)
    override fun openRooms(done: (List<OpenRoom>?) -> Unit) {
        asked++
        val c = synchronized(seats) { card.takeIf { seats.size == 1 && seats[0].line != null } }
        done(if (down) null else listing ?: OpenRoom.read(JsonObject(mapOf("rooms" to JsonArray(listOfNotNull(c?.let { JsonObject(it + ("code" to JsonPrimitive(code))) })))).toString()))
    }
    override suspend fun pause(ms: Long) = delay(ms / speed)
    @Composable override fun rememberScanner(onText: (String) -> Unit): (() -> Unit)? = {}
    override fun open(path: String, events: SocketEvents): Socket {
        val line = Line(events)
        opened++
        val token = path.substringAfter("?token=", "")
        synchronized(seats) {
            if (down) { line.end(); return line }
            line.later { events.opened(line) }
            val anew = token.isEmpty() || card != null
            val seat = seats.firstOrNull { it.token == token } ?: if (anew && seats.size < 2) Seat("t${seated++}").also { seats += it } else null
            val no = if (code !in path) "no_room" else if (seat == null) (if (anew) "full" else "bad_token") else null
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
    /** Forgets the room and its players, for another one. */
    fun empty() = synchronized(seats) { seats.clear(); card = null }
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

    /** APP-247: what the host tells the relay goes out in its place among the frames. */
    @Test fun wordsForTheRelayKeepTheirPlace() {
        val sent = ArrayList<String>()
        val line = RelayLine()
        line.say("lost")   // no socket yet
        line.socket = object : Socket {
            override fun send(frame: ByteArray) { sent += "frame " + frame.decodeToString() }
            override fun say(words: String) { sent += "words $words" }
            override fun close() {}
        }
        line.say("a"); line.send("b".encodeToByteArray()); line.say("c")
        assertEquals(listOf("words a", "frame b", "words c"), sent)
    }

    /** APP-247: the list is written by strangers. */
    @Test fun theListOfOpenRoomsIsReadWithCare() {
        fun room(code: String = "ABC234", name: String = "Ana", scenario: String = "I", format: String = "700", table: String = "Docks") =
            """{"code":"$code","name":"$name","scenario":"$scenario","table":"$table","format":$format,"protocol":3,"rules":"x"}"""
        fun read(vararg rooms: String) = OpenRoom.read("""{"rooms":[${rooms.joinToString(",")}]}""")!!
        val one = read(room()).single()
        assertEquals(listOf("ABC234", "Ana", Scenario.I, "Docks", Format.F700), listOf(one.code, one.name, one.scenario, one.table, one.format))
        assertTrue(!one.playable("x"))   // protocol 3 is long gone
        assertEquals("what this app cannot show is left out", listOf("ABC235"), read(room(scenario = "XCIX"), room(format = "750"), room(format = "\"\""), room(code = "ABC"), room(code = "ABC10O"), room(name = " "), "7", "{}", room(code = "ABC235")).map { it.code })
        val long = read(room(name = "A\\n\\u202E\\u0007" + "b".repeat(60), table = "t".repeat(90))).single()
        assertEquals("A" + "b".repeat(23), long.name); assertEquals(40, long.table.length)
        assertEquals("not through the middle of a character", "b".repeat(23), read(room(name = "b".repeat(23) + "\uD83D\uDC80")).single().name)
        assertEquals(emptyList<OpenRoom>(), read())
        for (bad in listOf(null, "", "{", "[]", "{}", """{"rooms":7}""")) assertNull(bad, OpenRoom.read(bad))
    }

    @Test fun aRoomCodeIsReadFromWhatIsTypedOrPasted() {
        assertEquals("ABC234", RoomCode.of("abc234"))
        assertEquals("ABC", RoomCode.of(" ab-c01"))
        assertEquals("N8748M", RoomCode.of("Play Trench Crusade 2D with me: Play online, Join, room code N8748M"))
        assertTrue(RoomCode.of("ABC234567").length == RoomCode.LENGTH)
    }
}
