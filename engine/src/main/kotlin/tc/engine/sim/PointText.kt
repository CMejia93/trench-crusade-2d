package tc.engine.sim

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

private fun point(s: String): List<Int> = Pos.numbers(s) ?: throw SerializationException("not a point: ${s.take(20)}")

/** APP-106: a cell as the text "x,y" ("x,y,1" on a deck, MOVE-17): short, and it can be the key of a map. */
internal object PosText : KSerializer<Pos> {
    override val descriptor = PrimitiveSerialDescriptor("tc.Pos", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: Pos) = encoder.encodeString(value.text)
    override fun deserialize(decoder: Decoder): Pos = point(decoder.decodeString()).let { Pos(it[0], it[1], it.getOrElse(2) { 0 }) }
}

/** APP-106: a point (hundredths of an inch) as the text "x,y" ("x,y,1" on a deck, MOVE-17). */
internal object PtText : KSerializer<Pt> {
    override val descriptor = PrimitiveSerialDescriptor("tc.Pt", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: Pt) = encoder.encodeString(value.text)
    override fun deserialize(decoder: Decoder): Pt = point(decoder.decodeString()).let { Pt(it[0], it[1], it.getOrElse(2) { 0 }) }
}
