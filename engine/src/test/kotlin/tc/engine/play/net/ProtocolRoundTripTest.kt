package tc.engine.play.net

import kotlinx.serialization.KSerializer
import tc.engine.play.AutoSin
import tc.engine.play.InteractiveSession
import tc.engine.play.NO_FAVOUR
import tc.engine.play.NoWrap
import tc.engine.play.Prompt
import tc.engine.play.Query
import tc.engine.play.Reply
import tc.engine.sim.Action
import tc.engine.sim.DeployChoice
import tc.engine.sim.Maps
import tc.engine.sim.ModelState
import tc.engine.sim.Motion
import tc.engine.sim.Pos
import tc.engine.sim.Pt
import tc.engine.sim.Scenario
import tc.engine.sim.TestShared
import tc.engine.sim.Warband
import java.lang.reflect.Modifier
import java.lang.reflect.ParameterizedType
import java.lang.reflect.Type
import java.lang.reflect.WildcardType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** APP-106: every message of the protocol, and everything one can hold, comes out of the wire as it went in. */
class ProtocolRoundTripTest {
    private val data = TestShared.data
    private val s = InteractiveSession(data, Warband("a", listOf("yuzbasi", "janissary")), Warband("b", listOf("brazen-bull", "azeb-skirmisher")), Scenario.I, 3)
    private val model: ModelState = s.state.models[1]
    private val wire = Wire { id -> s.state.models.firstOrNull { it.id == id } }
    private var n = 0

    /** A value of [t] with every field filled: a list holds one element, a nullable field a value, and numbers and texts are all different. */
    private fun sample(t: Type): Any {
        if (t is WildcardType) return sample(t.upperBounds[0])
        if (t is ParameterizedType) {
            val a = t.actualTypeArguments
            return when (val raw = t.rawType as Class<*>) {
                List::class.java -> listOf(sample(a[0]))
                Set::class.java -> setOf(sample(a[0]))
                Map::class.java -> mapOf(sample(a[0]) to sample(a[1]))
                Pair::class.java -> sample(a[0]) to sample(a[1])
                else -> error("no sample of $raw")
            }
        }
        val c = t as Class<*>
        return when {
            c == Int::class.java || c == Integer::class.java -> ++n
            c == Long::class.java || c == java.lang.Long::class.java -> (++n).toLong()
            c == Double::class.java || c == java.lang.Double::class.java -> ++n + 0.1
            c == Float::class.java || c == java.lang.Float::class.java -> ++n + 0.5f
            c == Boolean::class.java || c == java.lang.Boolean::class.java -> true
            c == Char::class.java -> 'Q'
            c == String::class.java -> "text ${++n} ñ \"quoted\""
            c == ModelState::class.java -> model
            c == Pos::class.java -> Pos(++n, ++n, 1)   // MOVE-17: a cell has two levels
            c == Pt::class.java -> Pt(++n, ++n, 1)
            c.isEnum -> c.enumConstants.last()
            c.isInterface -> kinds(c).first { it.fields.none { f -> f.name == "INSTANCE" } }.let(::sample)
            else -> {
                c.fields.firstOrNull { it.name == "INSTANCE" }?.let { return it.get(null) }
                val make = c.declaredConstructors.filter { k -> !k.isSynthetic && k.parameterTypes.none { it.simpleName in setOf("DefaultConstructorMarker", "SerializationConstructorMarker") } }.maxBy { it.parameterCount }
                make.isAccessible = true
                make.newInstance(*make.genericParameterTypes.map(::sample).toTypedArray())
            }
        }
    }
    /** Every class nested in the sealed [c] that is one of its kinds. */
    private fun kinds(c: Class<*>): List<Class<*>> = c.declaredClasses.filter { it != c && c.isAssignableFrom(it) && !Modifier.isAbstract(it.modifiers) }

    private fun <T : Any> check(root: Class<T>, ser: KSerializer<T>, least: Int) {
        val all = kinds(root)
        assertTrue(all.size >= least, "${root.simpleName}: only ${all.size} kinds found")
        for (k in all) {
            @Suppress("UNCHECKED_CAST") val v = sample(k) as T
            val text = wire.json.encodeToString(ser, v)
            val back = wire.json.decodeFromString(ser, text)
            assertEquals(k, back.javaClass); assertEquals(text, wire.json.encodeToString(ser, back), k.name)
            // a class that compares by content comes back equal; WrapOption alone does not
            if ("WrapOption" !in v.toString()) assertEquals(v, back, k.name)
        }
    }

    @Test fun `every prompt kind crosses the wire`() = check(Prompt::class.java, Prompt.serializer(), 45)
    @Test fun `every answer, query and reply crosses the wire`() {
        check(AnswerDto::class.java, AnswerDto.serializer(), 17); check(Query::class.java, Query.serializer(), 9); check(Reply::class.java, Reply.serializer(), 7)
    }
    @Test fun `every frame, action and motion crosses the wire`() {
        check(HostFrame::class.java, HostFrame.serializer(), 13); check(ClientFrame::class.java, ClientFrame.serializer(), 13)
        check(Action::class.java, Action.serializer(), 8); check(Motion::class.java, Motion.serializer(), 4)
    }

    @Test fun `every answer a session takes comes back as the session takes it`() {
        val at = Pos(3, 4); val pt = Pt(310, 420)
        val given = listOf(model, DeployChoice.Place(model, at, pt), DeployChoice.PlaceBattery(at), DeployChoice.Auto, Action.Move(at, pt, listOf(Pt(1, 2))), Action.End, 2, true, at, listOf(1, 2),
            listOf(tc.engine.sim.MarkerTake(1, tc.engine.sim.MarkerKind.SIN, 2)), emptyList<Any>(), 2 to 1, tc.engine.play.SinPayment(mapOf(1 to 2)), AutoSin, tc.engine.play.WrapChoice(at), NoWrap,
            tc.engine.sim.InjurySpend(2, true), NO_FAVOUR)
        for (a in given) assertEquals(a, s.fromStep(AnswerDto.of(a).toStep()), "$a")
    }

    @Test fun `a table comes back as it was, and as the match left it`() {
        for (l in Maps.all) {
            val b = Maps.board(l); val changed = b.withFire(setOf(Pos(5, 5))).withPieces(setOf(Pos(1, 1), Pos(2, 1)), gun = true).withElement(setOf(Pos(7, 7)), "GAS").without(setOf(Pos(9, 9)))
            for (x in listOf(b, changed)) {
                val dto = BoardDto.of(x); val text = wire.json.encodeToString(BoardDto.serializer(), dto)
                val back = wire.json.decodeFromString(BoardDto.serializer(), text).board()
                assertEquals(dto, BoardDto.of(back), l.id)
                for (y in 0 until x.height) for (cx in 0 until x.width) Pos(cx, y).let { c ->
                    assertTrue(x.isDifficult(c) == back.isDifficult(c) && x.dangerous(c) == back.dangerous(c) && x.passable(c) == back.passable(c) && x.heightAt(c) == back.heightAt(c), "${l.id} $c")
                }
            }
        }
    }

    @Test fun `a trench dug below the table crosses the wire with its negative ground`() {
        // SCENARIOS-10: BoardDto sends ground as plain integers, so a floor 3" down comes back as it was
        val l = tc.engine.sim.MapLayout("dug", "Dug", 36, 36, listOf(tc.engine.sim.Placement(tc.engine.sim.TerrainPieces.dugTrench(10, 2), 13, 10, id = "t")))
        val b = Maps.board(l)
        val back = wire.json.decodeFromString(BoardDto.serializer(), wire.json.encodeToString(BoardDto.serializer(), BoardDto.of(b))).board()
        assertEquals(-3, back.groundAt(Pos(19, 10)))
        assertEquals(BoardDto.of(b), BoardDto.of(back))
    }

    @Test fun `what is no message is refused`() {
        for (t in listOf("", "x", "{}", "{\"#\":\"nothing\"}", "[1,2]", "{\"seq\":1}")) { assertNull(wire.client(t.encodeToByteArray()), t); assertNull(wire.host(t.encodeToByteArray()), t) }
        val answer = wire.encode(ClientFrame.Answer(1, AnswerDto.Cell(Pos(1, 2)))).decodeToString()
        assertNull(wire.client(answer.replace("1,2", "1;2").encodeToByteArray()))
    }
}
