package tc.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tc.engine.rules.DicePool
import tc.engine.rules.ExplainBar
import tc.engine.rules.Tone

/** Colours of the calculation graphics: green helps the roll, red hurts it. */
internal object CalcColors {
    val up = Color(0xFF7FC77F)
    val down = Color(0xFFE0645C)
    val die = Color(0xFFEAE0CC)
    val pip = Color(0xFF1B1917)
    fun tone(t: Tone): Color = when (t) {
        Tone.GOOD -> Color(0xFF7FC77F)
        Tone.STRONG -> Color(0xFFD4A037)
        Tone.WARN -> Color(0xFFD97724)
        Tone.BAD -> Color(0xFFD9534F)
        Tone.MISS -> Color(0xFF5A544C)
    }
}

/** Pip positions of a die face on a 3x3 grid (column, row), 0..2. */
private fun pips(face: Int): List<Pair<Int, Int>> = when (face) {
    1 -> listOf(1 to 1)
    2 -> listOf(0 to 0, 2 to 2)
    3 -> listOf(0 to 0, 1 to 1, 2 to 2)
    4 -> listOf(0 to 0, 2 to 0, 0 to 2, 2 to 2)
    5 -> listOf(0 to 0, 2 to 0, 1 to 1, 0 to 2, 2 to 2)
    else -> listOf(0 to 0, 2 to 0, 0 to 1, 2 to 1, 0 to 2, 2 to 2)
}

/** A six-sided die drawn with pips. `fill` is the colour of its body; `faded` dims it (a die that is rolled but not kept). */
@Composable
internal fun DieIcon(face: Int, size: Dp = 22.dp, fill: Color = CalcColors.die, ring: Color? = null, struck: Boolean = false, faded: Boolean = false) {
    Canvas(Modifier.size(size)) {
        val s = this.size.minDimension
        val a = if (faded) 0.45f else 1f
        drawRoundRect(fill.copy(alpha = a), Offset.Zero, Size(s, s), CornerRadius(s * 0.22f))
        if (ring != null) drawRoundRect(ring, Offset.Zero, Size(s, s), CornerRadius(s * 0.22f), style = Stroke(width = s * 0.1f))
        val pad = s * 0.22f; val step = (s - 2 * pad) / 2f; val r = s * 0.075f + (if (face == 1) s * 0.04f else 0f)
        pips(face).forEach { (c, row) -> drawCircle(CalcColors.pip.copy(alpha = a), r * 1.15f, Offset(pad + c * step, pad + row * step)) }
        if (struck) drawLine(CalcColors.down, Offset(s * 0.1f, s * 0.9f), Offset(s * 0.9f, s * 0.1f), strokeWidth = s * 0.12f)
    }
}

/** The dice of a roll: the base dice, then the extra (green) or removed (red) ones, with what is kept. */
@Composable
internal fun DicePoolRow(pool: DicePool, modifier: Modifier = Modifier) {
    val n = kotlin.math.abs(pool.net)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            val faces = listOf(5, 3, 6, 2, 4, 1, 5, 3)
            repeat(pool.base) { DieIcon(faces[it % faces.size]) }
            if (n > 0) {
                Text(if (pool.net > 0) "+" else "−", color = if (pool.net > 0) CalcColors.up else CalcColors.down, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                repeat(n) { DieIcon(faces[(it + pool.base) % faces.size], fill = if (pool.net > 0) CalcColors.up else CalcColors.down, ring = null) }
            }
            Text("  ${pool.rolled}D6", color = P.bone, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }
        Text(
            when {
                pool.net > 0 -> "Roll ${pool.rolled} dice, keep the ${pool.base} highest"
                pool.net < 0 -> "Roll ${pool.rolled} dice, keep the ${pool.base} lowest"
                else -> "Roll ${pool.base} dice, keep both"
            }.let { if (pool.base != 2 && pool.net == 0) "Roll ${pool.base} dice, keep all" else it },
            color = P.ash, fontSize = 10.sp,
        )
    }
}

/** Outcomes that add up to 100% become one stacked bar with a legend; independent chances become one bar each. */
@Composable
internal fun OutcomeBars(bars: List<ExplainBar>, modifier: Modifier = Modifier) {
    if (bars.isEmpty()) return
    val stacked = kotlin.math.abs(bars.sumOf { it.p } - 1.0) < 0.001 && bars.size >= 2
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (stacked) {
            Row(Modifier.fillMaxWidth().height(14.dp).clip(RoundedCornerShape(3.dp)).background(P.hair)) {
                bars.filter { it.p > 0.0005 }.forEach { b -> Box(Modifier.weight(b.p.toFloat()).fillMaxHeight().background(CalcColors.tone(b.tone))) }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                bars.forEach { b ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(Modifier.size(8.dp).clip(RoundedCornerShape(2.dp)).background(CalcColors.tone(b.tone)))
                        Text("${b.label} ${tc.engine.rules.Explain.pct(b.p)}", color = P.bone, fontSize = 10.sp)
                    }
                }
            }
        } else bars.forEach { b ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(b.label, color = P.ash, fontSize = 10.sp, modifier = Modifier.width(86.dp))
                Box(Modifier.weight(1f).height(10.dp).clip(RoundedCornerShape(3.dp)).background(P.hair)) {
                    if (b.p > 0.0005) Box(Modifier.fillMaxWidth(b.p.toFloat().coerceIn(0f, 1f)).fillMaxHeight().background(CalcColors.tone(b.tone)))
                }
                Text(tc.engine.rules.Explain.pct(b.p), color = CalcColors.tone(b.tone), fontWeight = FontWeight.Bold, fontSize = 11.sp, modifier = Modifier.width(44.dp))
            }
        }
    }
}

/** What the Injury Roll total means, as coloured bands. */
@Composable
internal fun InjuryScale(modifier: Modifier = Modifier) {
    val bands = listOf(Triple("1 or less", "No effect", Tone.MISS), Triple("2–6", "Minor Hit", Tone.WARN), Triple("7–8", "Down", Tone.BAD), Triple("9+", "Out of Action", Tone.STRONG))
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(3.dp)), horizontalArrangement = Arrangement.spacedBy(1.dp)) {
        bands.forEach { (range, name, t) ->
            Column(Modifier.weight(1f).background(CalcColors.tone(t).copy(alpha = 0.85f)).padding(vertical = 3.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(range, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                Text(name, color = Color.White, fontSize = 8.sp)
            }
        }
    }
}

/**
 * APP-49 (docs/plans/2026-12-13-app-49-roll-strip.md): the newest roll as a compact strip over the map, about 90 dp tall for a hit and an injury
 * roll instead of the full card's 150-210: one header line (actor → target, title, outcome) and one 22 dp line per dice step (short label,
 * 14 dp dice, the total, the verdict), at most [STRIP_STEPS] lines. A tap on it shows the full [RollCard].
 */
@Composable
internal fun RollStrip(e: tc.engine.sim.RollEvent, view: tc.engine.play.ViewState, modifier: Modifier = Modifier) {
    val color = toneColor(e.tone)
    val shape = RoundedCornerShape(4.dp)
    Column(
        modifier.clip(shape).background(P.slate, shape).border(1.dp, color, shape).padding(horizontal = 6.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(Modifier.height(20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            fun badge(id: Int?) = id?.let { i -> view.models.firstOrNull { it.id == i } }
            badge(e.actorId)?.let { TokenBadge(it.glyph.toString(), it.mine, 16.dp) }
            badge(e.targetId)?.takeIf { e.targetId != e.actorId }?.let {
                Text("→", color = P.ash, fontSize = 10.sp)
                TokenBadge(it.glyph.toString(), it.mine, 16.dp)
            }
            Text(e.title, color = P.bone, fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Pill(e.outcome, color, filled = true)
        }
        for (st in e.steps.take(STRIP_STEPS)) {
            Row(Modifier.height(STRIP_LINE), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(st.label, color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 64.dp))
                st.dice.take(STRIP_DICE).forEachIndexed { i, d -> DieIcon(d, 14.dp, faded = !st.kept.getOrElse(i) { true }) }
                if (st.dice.size > STRIP_DICE) Text("…", color = P.ash, fontSize = 10.sp)
                Text("= ${st.total}", color = P.bone, fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 1)
                Text(st.verdict, color = toneColor(st.tone), fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.weight(1f))
            }
        }
        if (e.steps.size > STRIP_STEPS) Text("+${e.steps.size - STRIP_STEPS} more", color = P.muted, fontSize = 9.sp)
    }
}

/** Step lines the strip shows before "+N more", and dice per line before "…". */
internal const val STRIP_STEPS = 3
internal const val STRIP_DICE = 6
internal val STRIP_LINE = 22.dp

/** The strip's height in dp for [e], before it is measured (header, step lines, "+N more", padding). */
internal fun rollStripHeight(e: tc.engine.sim.RollEvent): Double =
    8.0 + 20.0 + minOf(e.steps.size, STRIP_STEPS) * (STRIP_LINE.value + 2.0) + (if (e.steps.size > STRIP_STEPS) 14.0 else 0.0) + 2.0
