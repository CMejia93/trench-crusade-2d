package tc.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.graphicsLayer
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
import tc.engine.i18n.Tr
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
                pool.net > 0 -> Tr.t("ui.dice.keepHigh", "n" to pool.rolled, "keep" to pool.base)
                pool.net < 0 -> Tr.t("ui.dice.keepLow", "n" to pool.rolled, "keep" to pool.base)
                else -> Tr.t("ui.dice.keepBoth", "n" to pool.base)
            }.let { if (pool.base != 2 && pool.net == 0) Tr.t("ui.dice.keepAll", "n" to pool.base) else it },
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
    val bands = listOf(Triple(Tr.t("ui.dice.oneOrLess"), Tr.t("ui.dice.noEffect"), Tone.MISS), Triple("2–6", Tr.t("ui.dice.minor"), Tone.WARN), Triple("7–8", Tr.t("ui.dice.down"), Tone.BAD), Triple("9+", Tr.t("ui.dice.out"), Tone.STRONG))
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
internal fun RollStrip(e: tc.engine.sim.RollEvent, view: tc.engine.play.ViewState, modifier: Modifier = Modifier, clock: DiceClock? = null) {
    val color = toneColor(e.tone)
    val shape = RoundedCornerShape(4.dp)
    // APP-51: while the dice roll the strip redraws each frame from the clock; the state lives here, nowhere else
    val now = diceNow(clock)
    val n = e.steps.size
    fun settled(i: Int) = clock == null || clock.settled(i, n, now)
    val allSettled = clock == null || clock.settled(n - 1, n, now)
    // the outcome pill pops (1.2 to 1) as the last dice land
    val pop = if (clock == null || clock.revealed || clock.diceMs <= 0) 1f
        else 1f + 0.2f * (1f - ((now - clock.end()).toFloat() / POP_MS).coerceIn(0f, 1f))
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
            if (allSettled) Box(Modifier.graphicsLayer { scaleX = pop; scaleY = pop }) { Pill(e.outcome, color, filled = true) }
            else Text("🎲", fontSize = 12.sp)
        }
        e.steps.take(STRIP_STEPS).forEachIndexed { si, st ->
            val landed = settled(si)
            Row(Modifier.height(STRIP_LINE), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(st.label, color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 64.dp))
                st.dice.take(STRIP_DICE).forEachIndexed { i, d ->
                    if (landed) DieIcon(d, 14.dp, faded = !st.kept.getOrElse(i) { true })
                    else {
                        // a tumbling die: a new random face every TUMBLE_MS, turning and hopping a little
                        val tick = (now / TUMBLE_MS).toInt()
                        val face = 1 + Math.floorMod((tick * 7919 + i * 104729 + si * 31 + e.id * 13) xor (tick ushr 3), 6)
                        val k = (now % TUMBLE_MS).toFloat() / TUMBLE_MS
                        Box(Modifier.graphicsLayer {
                            rotationZ = (if ((i + si) % 2 == 0) 1f else -1f) * (k * 90f - 45f)
                            translationY = -kotlin.math.sin(k * Math.PI).toFloat() * 2.dp.toPx()
                        }) { DieIcon(face, 14.dp) }
                    }
                }
                if (st.dice.size > STRIP_DICE) Text("…", color = P.ash, fontSize = 10.sp)
                Text(if (landed) "= ${st.total}" else "= ?", color = P.bone, fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 1)
                Text(if (landed) st.verdict else "", color = toneColor(st.tone), fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.weight(1f))
            }
        }
        if (e.steps.size > STRIP_STEPS) Text(Tr.t("ui.dice.more", "n" to (e.steps.size - STRIP_STEPS)), color = P.muted, fontSize = 9.sp)
    }
}

/** APP-51: a rolling die shows a new face this often (ms), and the outcome pill pops for [POP_MS] once the dice have landed. */
internal const val TUMBLE_MS = 70L
internal const val POP_MS = 220f

/**
 * APP-51 (docs/plans/2026-12-13-app-51-dice-animation.md): when one roll's dice roll on screen: from [start] (uptime ms) for [diceMs], step `i`
 * of `n` landing at [tc.engine.play.FxTiming.settleAt]. A tap ([revealed]) lands them all at once. [diceMs] 0: shown settled.
 */
@Stable
internal class DiceClock(val start: Long, val diceMs: Int, private val onLand: () -> Unit = {}) {
    var revealed by mutableStateOf(false)
    /** A tap on the rolling dice: they land at once, and what waits for them starts (APP-73). */
    fun land() { revealed = true; onLand() }
    fun end(): Long = start + diceMs
    fun settled(step: Int, steps: Int, now: Long): Boolean =
        revealed || diceMs <= 0 || steps <= 0 || now >= start + (tc.engine.play.FxTiming.settleAt(step, steps) * diceMs).toLong()
    fun rolling(now: Long): Boolean = !revealed && diceMs > 0 && now < end()
    /** How long until the last dice land (0 when they have). */
    fun left(now: Long): Long = if (revealed) 0 else (end() - now).coerceAtLeast(0)
}

/**
 * APP-51: the clocks of one match's rolls, by roll id, fixed the first time a roll is seen: a roll that goes with the animation playing
 * ([tc.engine.play.Fx.rollIds]) rolls with it from its start; any other new roll (a test at a prompt, a Blood Marker roll) rolls for
 * [tc.engine.play.FxTiming.LOOSE_ROLL_MS], or [tc.engine.play.FxTiming.SUCCESS_DICE_MS] for the Success Roll of an ACTION (APP-75); rolls made during an undo's replay ([tc.engine.play.ViewState.rollsSettled]) and with the dice
 * animation off show settled.
 */
internal class DiceClocks {
    private val clocks = HashMap<Int, DiceClock>()
    /** APP-73: told the roll whose dice a tap landed. */
    var onLand: (tc.engine.sim.RollEvent) -> Unit = {}
    fun see(view: tc.engine.play.ViewState, fx: tc.engine.play.Fx?, fxStart: Long?) { view.rolls.forEach { of(it, view, fx, fxStart) } }
    fun of(e: tc.engine.sim.RollEvent, view: tc.engine.play.ViewState, fx: tc.engine.play.Fx?, fxStart: Long?): DiceClock = clocks.getOrPut(e.id) {
        val now = android.os.SystemClock.uptimeMillis()
        when {
            fx != null && fxStart != null && e.id in fx.rollIds -> DiceClock(fxStart, fx.diceMs) { onLand(e) }
            !Settings.diceAnimation || e.id <= view.rollsSettled || e.steps.isEmpty() -> DiceClock(now, 0)
            e.success -> DiceClock(now, tc.engine.play.FxTiming.successDiceMs(Settings.pace)) { onLand(e) }
            else -> DiceClock(now, (tc.engine.play.FxTiming.LOOSE_ROLL_MS * Settings.pace).toInt()) { onLand(e) }
        }
    }
    /** The clock already fixed for [e], if any. */
    operator fun get(e: tc.engine.sim.RollEvent): DiceClock? = clocks[e.id]
}

/** The time the strip draws at: the frame clock while [clock]'s dice roll or its pill pops, then fixed. */
@Composable
internal fun diceNow(clock: DiceClock?): Long {
    if (clock == null || clock.diceMs <= 0) return Long.MAX_VALUE / 2
    val t = remember(clock) { mutableStateOf(android.os.SystemClock.uptimeMillis()) }
    LaunchedEffect(clock, clock.revealed) {
        // advanced by the frame clock, not read from the system clock each frame, so it always ends (a test's paused clock included)
        val from = android.os.SystemClock.uptimeMillis()
        val frame0 = androidx.compose.runtime.withFrameMillis { it }
        while (!clock.revealed && t.value < clock.end() + POP_MS.toLong()) {
            val f = androidx.compose.runtime.withFrameMillis { it }
            t.value = from + (f - frame0)
        }
        t.value = maxOf(t.value, clock.end() + POP_MS.toLong())
    }
    return t.value
}

/** Step lines the strip shows before "+N more", and dice per line before "…". */
internal const val STRIP_STEPS = 3
internal const val STRIP_DICE = 6
internal val STRIP_LINE = 22.dp

/** The strip's height in dp for [e], before it is measured (header, step lines, "+N more", padding). */
internal fun rollStripHeight(e: tc.engine.sim.RollEvent): Double =
    8.0 + 20.0 + minOf(e.steps.size, STRIP_STEPS) * (STRIP_LINE.value + 2.0) + (if (e.steps.size > STRIP_STEPS) 14.0 else 0.0) + 2.0
