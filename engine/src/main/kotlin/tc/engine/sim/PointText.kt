package tc.engine.sim

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

private fun twoNumbers(s: String): Pair<Int, Int> {
    val i = s.indexOf(',')
    val x = if (i < 0) null else s.substring(0, i).toIntOrNull(); val y = if (i < 0) null else s.substring(i + 1).toIntOrNull()
    if (x == null || y == null) throw SerializationException("not a point: ${s.take(20)}")
    return x to y
}

/** APP-106: a cell as the text "x,y": short, and it can be the key of a map. */
internal object PosText : KSerializer<Pos> {
    override val descriptor = PrimitiveSerialDescriptor("tc.Pos", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: Pos) = encoder.encodeString("${value.x},${value.y}")
    override fun deserialize(decoder: Decoder): Pos = twoNumbers(decoder.decodeString()).let { (x, y) -> Pos(x, y) }
}

/** APP-106: a point (hundredths of an inch) as the text "x,y". */
internal object PtText : KSerializer<Pt> {
    override val descriptor = PrimitiveSerialDescriptor("tc.Pt", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: Pt) = encoder.encodeString("${value.x},${value.y}")
    override fun deserialize(decoder: Decoder): Pt = twoNumbers(decoder.decodeString()).let { (x, y) -> Pt(x, y) }
}
