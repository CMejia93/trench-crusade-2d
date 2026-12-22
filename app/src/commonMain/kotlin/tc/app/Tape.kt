package tc.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tc.engine.i18n.Tr
import tc.engine.play.ModelView
import tc.engine.play.TapeEnd
import tc.engine.play.TapeReading
import tc.engine.play.ViewState
import tc.engine.play.measure
import tc.engine.sim.Board
import tc.engine.sim.Geometry
import tc.engine.sim.Pos

/*
 * APP-190 (docs/plans/2026-12-22-app-189-190-ranges-and-tape.md): the measuring tape. While it is on, a drag on the table lays it from a model or a point to
 * another; it only reads the table and sends nothing to the game.
 */

/** Where one end was put: the point ([x], [y]) in inches, on [cell], or the model [modelId], whose base it stays on when the model moves. */
internal data class TapeSpot(val x: Float, val y: Float, val cell: Pos, val modelId: Int?) {
    fun end(view: ViewState, board: Board): TapeEnd =
        view.models.firstOrNull { it.id == modelId && it.alive && it.pos.x >= 0 }?.let { TapeEnd.of(it, board) } ?: TapeEnd.of(x.toDouble(), y.toDouble(), cell, board)
}

/** The tape as both tables draw it, from the edge of a base (or the point) to the other. */
internal data class TapeDraw(val a: TapeEnd, val b: TapeEnd) {
    val reading: TapeReading = measure(a, b)
    val label: String = tapeText(reading)
    /** The two points it is drawn between, in inches: the nearest points of the bases; the centres when they meet. */
    val from: Offset; val to: Offset
    init {
        val dx = b.x - a.x; val dy = b.y - a.y; val len = kotlin.math.hypot(dx, dy)
        val apart = len > a.radius + b.radius
        val ka = if (apart) a.radius / len else 0.0; val kb = if (apart) b.radius / len else 0.0
        from = Offset((a.x + dx * ka).toFloat(), (a.y + dy * ka).toFloat()); to = Offset((b.x - dx * kb).toFloat(), (b.y - dy * kb).toFloat())
    }
}

private fun inches(d: Double): String = (JMath.round(d * 10) / 10.0).let { if (it == kotlin.math.floor(it)) it.toLong().toString() else Tr.num(it) }

/** "12.3"", with the difference in height beside it: "12.3" (+3" up)". */
internal fun tapeText(r: TapeReading): String = "${inches(r.inches)}\"" + when {
    r.up >= 0.05 -> " (" + Tr.t("ui.tape.up", "d" to inches(r.up)) + ")"
    r.up <= -0.05 -> " (" + Tr.t("ui.tape.down", "d" to inches(-r.up)) + ")"
    else -> ""
}

/** With an end on the active model [me]: the weapons it would be at Long Range with (beyond half their range, Rulebook p.21), and those that do not reach. */
internal fun tapeWeapons(t: TapeDraw, me: ModelView?): String {
    if (me == null || (t.a.modelId != me.id && t.b.modelId != me.id)) return ""
    val d = t.reading.inches
    val guns = me.weaponInfo.mapNotNull { (name, range) -> range?.let { name to it } }.distinct()
    val (reach, short) = guns.partition { d <= it.second + Geometry.EPS }
    fun line(key: String, l: List<Pair<String, Int>>) = if (l.isEmpty()) null else Tr.t(key, "weapons" to l.joinToString(", ") { it.first })
    return listOfNotNull(line("ui.tape.long", reach.filter { d * 2 > it.second }), line("ui.tape.out", short)).joinToString(" · ")
}

/** The tape in screen pixels, from [a] to [b], with a dot at each end; its label is drawn after everything else ([drawTapeLabel]). */
internal fun DrawScope.drawTape(a: Offset, b: Offset) {
    drawLine(P.iron.copy(alpha = 0.8f), a, b, 5.dp.toPx())
    drawLine(P.bone, a, b, 2.dp.toPx())
    for (q in listOf(a, b)) { drawCircle(P.iron, 4.5f.dp.toPx(), q); drawCircle(P.bone, 3.dp.toPx(), q) }
}

internal fun DrawScope.drawTapeLabel(t: TapeDraw, a: Offset, b: Offset, paint: TextPen) = rulerLabel(t.label, (a + b) / 2f, paint)

/** The line at the top while the tape is on: what to do, then what it reads; ✕ puts it away. */
@Composable
internal fun TapeBar(t: TapeDraw?, me: ModelView?, onClose: () -> Unit) {
    Row(Modifier.testTag("tape.bar").panel(true).padding(start = 10.dp, end = 4.dp, top = 2.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val more = t?.let { tapeWeapons(it, me) }.orEmpty()
        Text("📏 " + if (t == null) Tr.t("ui.tape.hint") else t.label + if (more.isEmpty()) "" else " · $more", color = P.bone, fontSize = 12.sp, lineHeight = 14.sp, fontWeight = FontWeight.Bold,
            maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false).testTag("tape.text"))
        IconBtn("✕", onClose, color = P.crimson, size = 32)
    }
}

/** 📏 in the ☰ row. */
@Composable
internal fun TapeButton(on: Boolean, onClick: () -> Unit) {
    val says = Tr.t("ui.tape.button")
    androidx.compose.foundation.layout.Box(Modifier.testTag("hud-tape").semantics { contentDescription = says }) { MapButton("📏", active = on, onClick = onClick) }
}
