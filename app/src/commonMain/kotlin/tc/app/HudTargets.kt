package tc.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tc.engine.i18n.Tr
import tc.engine.play.BodyPart
import tc.engine.play.EyeCamera
import tc.engine.play.EyeLines
import tc.engine.play.ModelView
import tc.engine.play.Prompt
import tc.engine.play.Reading
import tc.engine.play.SeenParts
import tc.engine.play.FigureAt
import tc.engine.play.FigurePart
import tc.engine.play.TargetEntry
import tc.engine.play.TargetKind
import tc.engine.play.TargetStage
import tc.engine.play.TargetWay
import tc.engine.play.Targeting
import tc.engine.play.V3
import tc.engine.play.ViewState
import tc.engine.sim.Action
import tc.engine.sim.Sight
import tc.engine.sim.Board
import tc.engine.sim.GameState
import tc.engine.sim.ModelState
import tc.engine.sim.Pos
import tc.engine.sim.partsHide
import tc.engine.sim.smokeHides

/*
 * APP-182 (docs/plans/2026-12-22-app-182-targeting-flow.md): the tactical HUD's one way to choose a target. While a [Targeting] is under way, one row
 * stands in the action bar's place: an icon per target, then a chip per way to take it, then the choice with its chances and ✔. The table shows
 * who the active model sees and hides what is on the enemies ([TargetMarks]).
 */

/**
 * What the table draws while a target is being chosen. [sees]: the enemies marked, true when they can be taken now (the target icon over them, in Line of
 * Sight or not: some ACTIONs need none), false when they are only in the active model's Line of Sight (a 👁). [hide]: the models whose status (effect icons, marker pips, Down and acted badges) is not drawn.
 * [frame]: the models to show with the active one, all the targets until one is picked; then only the active one when that is what was picked (APP-268), else null: nothing to frame. [point]: the point aimed at, marked the same way. [own]: the active model's own entry is picked: the camera goes back to it, even when it was the only one framed (APP-268).
 */
internal data class TargetMarks(val sees: Map<Int, Boolean>, val hide: Set<Int>, val frame: List<Int>?, val point: Pair<Pos, Boolean>? = null, val own: Boolean = false)

/** The [TargetMarks] of [t]: every enemy's status is hidden until a target is picked, then only the picked one's shows; the marks stay until the action is taken. [refused]: the point last tapped that is seen but cannot be taken. */
internal fun targetMarks(t: Targeting, view: ViewState, refused: Pos? = null): TargetMarks {
    val can = t.entries.filter { e -> e.ways.any { it.open } }.mapTo(HashSet()) { it.id }
    val picked = t.entry?.id
    val foes = view.models.filter { !it.mine && it.alive }
    return TargetMarks(foes.filter { it.id in can || view.coverMarks[it.id]?.sees == true }.associate { it.id to (it.id in can) }, foes.filter { it.id != picked }.mapTo(HashSet()) { it.id },
        when (picked) {
            null, TargetEntry.POINT -> t.entries.filter { !it.isPoint }.map { it.id }
            view.activeId -> listOf(picked)
            else -> null
        }, t.point?.let { it to true } ?: refused?.let { it to false }, own = picked != null && picked == view.activeId)
}

/** What hides a model that would be seen without it: smoke (APP-228), or solid parts of terrain such as a lintel, a chimney or a deck's posts (SIM-70). */
internal enum class InTheWay { SMOKE, PARTS }
/** What hides model [id] from the active one, when it is only that. */
internal fun inTheWay(g: GameState, id: Int): InTheWay? = runCatching {
    val a = g.active; val foe = g.models.firstOrNull { it.id == id }
    if (a == null || foe == null) null else if (g.smokeHides(a, foe)) InTheWay.SMOKE else if (g.partsHide(a, foe)) InTheWay.PARTS else null
}.getOrNull()

/** APP-286: why no Charge can be taken: the reason of the nearest enemy that cannot be charged; null when there is none in sight within 12". */
internal fun whyNoCharge(p: Prompt.PickAction, view: ViewState, board: Board): String? = nearestReason(p.blockedCharges, p, view, board)

/** APP-287: the same for Attacks with nothing to shoot after a Fight or a Charge. */
internal fun whyNoShot(p: Prompt.PickAction, view: ViewState, board: Board): String? = nearestReason(p.blockedShots, p, view, board)

private fun nearestReason(blocked: Map<Int, String>, p: Prompt.PickAction, view: ViewState, board: Board): String? {
    val me = view.model(p.active.id)
    return blocked.minByOrNull { (id, _) -> view.model(id)?.let { m -> me?.let { Targeting.gap(it, m, board) } } ?: Double.MAX_VALUE }?.value
}

/** How far a Charge can be declared (Rulebook p.18), inches. */
private const val CHARGE_RANGE = 12

/** Why the enemy [m], tapped while choosing a target of [t], cannot be taken: out of sight ([way]: only because of that), out of every ranged weapon's range (or of a Charge's 12"), a Charge blocked ([blocked], APP-286), or no attack at it. */
internal fun whyNotTarget(t: Targeting, m: ModelView, view: ViewState, board: Board, way: InTheWay? = null, blocked: Map<Int, String> = emptyMap(),
    noShot: Map<Int, String> = emptyMap()): String {
    if (view.coverMarks[m.id]?.sees != true) return Tr.t(when (way) { InTheWay.SMOKE -> "ui.target.smoke"; InTheWay.PARTS -> "ui.target.parts"; null -> "ui.target.noSight" })
    val me = view.activeId?.let { view.model(it) }
    if (t.kind == TargetKind.CHARGE) blocked[m.id]?.let { return it }
    if (t.kind == TargetKind.ATTACKS) noShot[m.id]?.let { return it }
    val range = if (t.kind == TargetKind.CHARGE) CHARGE_RANGE else me?.weaponInfo?.mapNotNull { it.second }?.maxOrNull()
    if (t.kind != TargetKind.ATTACKS && t.kind != TargetKind.CHARGE || me == null || range == null) return Tr.t("ui.map.note.noAttack")
    val gap = Targeting.gap(me, m, board)
    return if (gap > range) Tr.t("ui.target.outOfRange", "d" to Tr.num(kotlin.math.round(gap * 10) / 10), "range" to range) else Tr.t("ui.map.note.noAttack")
}

/** The mark over an enemy, or on a point, while a target is chosen: the target icon when it can be taken ([open]), a 👁 ringed in grey when it is only in Line of Sight. */
internal fun DrawScope.sightBadge(open: Boolean, at: Offset, size: Float) {
    drawCircle(Color(0xFF1A1109).copy(alpha = 0.93f), size, at)
    if (open) { targetIcon(at, size); return }
    drawCircle(P.ash, size, at, style = Stroke(1.5f.dp.toPx()))
    drawPen(TextPen(bold = false).also { it.textSize = size * 1.15f; it.color = Color.White.toArgb() }, "👁", at.x, at.y + size * 0.42f)
}

/** APP-203: a gold target, drawn so it is the same on every phone: a ring, a dot in the middle and four ticks across the ring. */
private fun DrawScope.targetIcon(at: Offset, size: Float) {
    val w = maxOf(1.5f.dp.toPx(), size * 0.15f)
    drawCircle(P.gold, size * 0.58f, at, style = Stroke(w))
    drawCircle(P.gold, size * 0.17f, at)
    for ((dx, dy) in TICKS) drawLine(P.gold, Offset(at.x + dx * size * 0.38f, at.y + dy * size * 0.38f), Offset(at.x + dx * size, at.y + dy * size), w)
}

private val TICKS = listOf(0f to -1f, 1f to 0f, 0f to 1f, -1f to 0f)

/** APP-203: the red of the 2D map's reticle. */
private val SEEN_RED = Color(0xFFFF6B5E)

/**
 * APP-203: the Eye view's crosshair at [c], by what is under it: white on nothing in Line of Sight, red on what is seen and in the weapon's range, and an
 * amber X on what is seen but too far away ([outOfRange] tells how far). The coloured ones are outlined in black, to read on brick and on red figures.
 */
internal fun DrawScope.drawCrosshair(aim: EyeCamera.Aim?, c: Offset) {
    val r = 14.dp.toPx(); val w = 1.5.dp.toPx()
    val passes = when {
        aim?.seen != true -> listOf(Color.White.copy(alpha = 0.8f) to w)
        else -> listOf(Color.Black to w + 2.dp.toPx(), (if (aim.beyond) P.amber else SEEN_RED) to w)
    }
    for ((color, width) in passes) {
        if (aim?.beyond == true) {
            // the outline shows at the ends too
            for (k in listOf(-1f, 1f)) drawLine(color, Offset(c.x - r, c.y - k * r), Offset(c.x + r, c.y + k * r), width + 1.dp.toPx(), if (color == Color.Black) StrokeCap.Square else StrokeCap.Butt)
            continue
        }
        drawCircle(color, r, c, style = Stroke(width))
        for ((dx, dy) in TICKS) drawLine(color, Offset(c.x + dx * r / 2, c.y + dy * r / 2), Offset(c.x + dx * 2 * r, c.y + dy * 2 * r), width)
    }
}

/** One line of the [drawAimAt] plate. APP-272: with [strong], only that stretch of it is bold, and in gold. */
internal data class PlateLine(val text: String, val ink: Color = Color(0xE8, 0xDF, 0xC8), val strong: IntRange? = null)

/**
 * APP-271: what the plate under the Eye view's crosshair says of [r], which is called [name]: what it is and how far, or how far beyond the weapon's range when that is what
 * the crosshair is on ([under], [outOfRange]); of a model also how much of it is seen, and which parts (Rulebook p.15). [line]: the attack aimed at it, whose range follows (APP-167).
 * APP-272: of a model whose picture has its parts marked, [seen] are those and [on] is what the crosshair is on.
 */
internal fun plateLines(r: Reading, name: String, under: EyeCamera.Aim? = null, line: AimLine? = null, seen: SeenParts? = null, on: FigureAt.Under? = null): List<PlateLine> {
    val far = outOfRange(under?.takeIf { it.model == (r as? Reading.Model)?.id })
    val first = if (far != null) PlateLine(far, P.amber) else if (line != null) PlateLine("$name · ${line.label}", if (line.long) P.amber else PlateLine("").ink)
        else PlateLine(r.inches?.let { "$name · ${Tr.num(it)}\"" } ?: name)
    if (r !is Reading.Model) return listOf(first)
    val sight = Tr.t(when (r.view) { Sight.View.FULL -> "ui.look.sight.full"; Sight.View.PARTIAL -> "ui.look.sight.partial"; Sight.View.NONE -> "ui.look.sight.none" })
    return listOf(first, PlateLine(if (r.cover && r.view != Sight.View.NONE) "$sight · ${Tr.t("ui.look.cover")}" else sight),
        partsLine(r, seen, on))
}

/** APP-272: the parts of a model and which are seen: head, torso and legs as the rules say, wings and a tail as the picture shows; or that what the crosshair is on does not count. */
private fun partsLine(r: Reading.Model, seen: SeenParts?, on: FigureAt.Under?): PlateLine {
    if (seen != null && on != null && on.part == null) return PlateLine(Tr.t("ui.look.notCounted"), P.amber)
    var text = ""; var strong: IntRange? = null
    for (p in FigurePart.entries) if (if (seen == null) p.body != null else p in seen.at.map.parts) {
        if (text != "") text += " · "
        val from = text.length
        text += partName(p) + if (p.body?.let { it in r.parts } ?: (p in seen!!.parts)) " ✔" else " ✖"
        if (seen != null && on?.part == p) strong = from until text.length
    }
    return PlateLine(text, strong = strong)
}

private fun partName(p: FigurePart) = Tr.t(when (p) { FigurePart.HEAD -> "ui.look.head"; FigurePart.TORSO -> "ui.look.torso"; FigurePart.LEGS -> "ui.look.legs"; FigurePart.WINGS -> "ui.look.wings"; FigurePart.TAIL -> "ui.look.tail" })

/** What [r] is called. */
internal fun readingName(r: Reading, view: ViewState): String = when (r) {
    is Reading.Model -> view.model(r.id)?.name.orEmpty()
    is Reading.Ground -> Tr.t(r.name)
    is Reading.Terrain -> Tr.t(r.name)
    is Reading.Smoke -> Tr.t("terrain.smoke")
    Reading.Sky -> Tr.t("terrain.sky")
}

/** APP-271: the points of a body that Line of Sight looks at ([lines]) as [at] puts them on the screen: green where seen, grey where hidden. */
internal fun DrawScope.drawBodyPoints(lines: EyeLines, at: (V3) -> Offset?) {
    lines.points.forEachIndexed { i, p ->
        val o = at(p) ?: return@forEachIndexed
        drawCircle(Color.Black, 3.5f.dp.toPx(), o); drawCircle(if (i in lines.seen) SEEN_GREEN else P.ash, 2.5f.dp.toPx(), o)
    }
}

private val SEEN_GREEN = Color(0xFF6FDC6F)

/** APP-278: the outline of [part], the one the crosshair is on, as far as it is [seen]; nothing for no part or one not seen. [at] puts a pixel of the frame on the screen. */
internal fun DrawScope.drawSeenParts(seen: SeenParts, part: FigurePart?, at: (Int, Int) -> Offset?) {
    val on = part ?: return
    val rings = seen.outlines[on] ?: return
    val path = Path()
    for (q in rings) {
        for (i in q.indices step 2) { val o = at(q[i], q[i + 1]) ?: return; if (i == 0) path.moveTo(o.x, o.y) else path.lineTo(o.x, o.y) }
        path.close()
    }
    drawPath(path, Color.Black, style = Stroke(3.2f.dp.toPx())); drawPath(path, partInk(on), style = Stroke(1.6f.dp.toPx()))
}

/** The outline of each part. */
private fun partInk(p: FigurePart): Color = when (p) {
    FigurePart.HEAD -> P.gold; FigurePart.TORSO -> Color(0xFFB8F5B0); FigurePart.LEGS -> Color(0xFF7FB4FF); FigurePart.WINGS -> Color(0xFFD79BFF); FigurePart.TAIL -> Color(0xFFFFA066)
}

/** APP-203: the crosshair at [c], coloured by what is [under] it, and APP-271 the [plate] under it, or over it when it would reach below [floor] (pixels from the top). */
internal fun DrawScope.drawAimAt(under: EyeCamera.Aim?, plate: List<PlateLine>, c: Offset, floor: Float = size.height) {
    drawCrosshair(under, c)
    if (plate.isEmpty()) return
    val most = size.width - 28.dp.toPx(); val step = 17.dp.toPx(); val clear = 35.dp.toPx()
    val pens = plate.map { l -> TextPen(bold = false).also { p -> p.textSize = 13.sp.toPx(); p.fakeBold = l.strong == null; p.color = l.ink.toArgb(); val w = p.measureText(l.text); if (w > most) p.textSize *= most / w } }
    fun pieces(i: Int): List<Pair<String, TextPen>> { val l = plate[i]; val s = l.strong ?: return emptyList(); val pen = pens[i]
        fun like(bold: Boolean) = TextPen(bold = false, centred = false).also { it.textSize = pen.textSize; it.fakeBold = bold; it.color = if (bold) P.gold.toArgb() else pen.color }
        return listOf(l.text.substring(0, s.first) to like(false), l.text.substring(s) to like(true), l.text.substring(s.last + 1) to like(false)) }
    fun wide(i: Int) = if (plate[i].strong == null) pens[i].measureText(plate[i].text) else pieces(i).sumOf { (t, p) -> p.measureText(t).toDouble() }.toFloat()
    val w = plate.indices.maxOf { wide(it) } + 14.dp.toPx(); val h = step * plate.size + 5.dp.toPx()
    val top = if (c.y + clear + h <= floor) c.y + clear else c.y - clear - h
    drawRoundRect(Color(0x1C, 0x1A, 0x17, 220), Offset(c.x - w / 2, top), Size(w, h), CornerRadius(4.dp.toPx()))
    plate.forEachIndexed { i, l ->
        val y = top + step * i + 15.dp.toPx()
        if (l.strong == null) drawPen(pens[i], l.text, c.x, y)
        else { var x = c.x - wide(i) / 2; for ((t, p) in pieces(i)) { drawPen(p, t, x, y); x += p.measureText(t) } }
    }
}

/** APP-203: what the crosshair says about something seen beyond the weapon's range; null for anything else. The distance is rounded up, so it never reads as the range itself. */
internal fun outOfRange(aim: EyeCamera.Aim?): String? =
    aim?.takeIf { it.beyond }?.let { Tr.t("ui.target.outOfRange", "d" to Tr.num(kotlin.math.ceil(it.inches * 10 - 1e-6) / 10), "range" to it.range!!) }

// ---------------------------------------------------------------- 🎯 Fire (APP-216)

/** What lies under the Eye view's crosshair while a point ACTION of [entry] is aimed: the enemy [model], else the ground on [cell]; neither: a wall, smoke or the sky. */
internal data class CrossSpot(val entry: TargetEntry, val model: Int?, val cell: Pos?)

/** What the game answers about a [CrossSpot]: the [ways] to shoot it now, or with none the [reason]. */
internal data class CrossShots(val ways: List<TargetWay>, val reason: String? = null)

/** What a way fires, as [tc.engine.play.PointAction.id] names it, and the Sin Markers it costs. */
private fun wayId(w: TargetWay): String? = w.point?.id ?: when (val a = w.action) { is Action.Shoot -> a.weaponId; is Action.Cast -> a.spell; else -> null }
internal fun waySin(w: TargetWay): Int = w.point?.sin ?: w.cast?.cost ?: 0

/** The ways to take the enemy [id] as the target of [points] (Rulebook p.24: a BLAST is aimed at a model or at a point); Rend the World is a line and takes none. */
internal fun enemyWays(id: Int, points: List<tc.engine.play.PointAction>, p: Prompt.PickAction): List<TargetWay> {
    val ids = points.filter { !it.rend }.mapTo(HashSet()) { it.id }
    return p.shoots.filter { o -> (o.action as? Action.Shoot)?.let { it.targetId == id && it.weaponId in ids && it.mode == "" } == true }.map { TargetWay(option = it) } +
        p.casts.filter { it.action.targetId == id && it.action.spell in ids }.map { TargetWay(cast = it) }.filter { it.open }
}

/** Of [ways], the one Fire takes: the one [chosen] in the row, else the cheapest (of the weapon chosen, when it is among them). */
internal fun fireWay(ways: List<TargetWay>, chosen: TargetWay? = null): TargetWay? {
    val same = chosen?.let { c -> ways.filter { wayId(it) == wayId(c) } }.orEmpty()
    return same.firstOrNull { waySin(it) == chosen?.let(::waySin) } ?: same.ifEmpty { ways }.minByOrNull { waySin(it) }
}

internal fun fireText(sin: Int): String = "🎯 " + ActCat.Shoot.verb + if (sin > 0) " · ☠$sin" else ""

/** APP-216: how large 🎯 Fire is. */
internal val FIRE_SIZE = 64.dp

/** The Eye view's round Fire button: lit ([way]) when what is under the crosshair can be shot, else grey; the caller says why on a tap. */
@Composable
internal fun FireButton(way: TargetWay?, onTap: () -> Unit, modifier: Modifier = Modifier) {
    val sin = way?.let { waySin(it) } ?: 0
    Column(modifier.testTag(if (way != null) "fire.eye.on" else "fire.eye.off").size(FIRE_SIZE).alpha(if (way != null) 1f else 0.55f).clip(CircleShape).background(P.iron.copy(alpha = 0.94f))
        .border(2.dp, if (way != null) P.gold else P.hair, CircleShape).hand().clickable(onClick = onTap).semantics(mergeDescendants = true) { contentDescription = fireText(sin) },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text("🎯", fontSize = 20.sp, lineHeight = 24.sp)
        Text(if (sin > 0) "☠$sin" else ActCat.Shoot.verb, color = if (way != null) P.gold else P.ash, fontSize = 11.sp, lineHeight = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

// ---------------------------------------------------------------- what a way is called

/** What a way does, in the words of its button: Fire, Strike, Charge or Cast. */
internal fun wayVerb(w: TargetWay): String = when (w.action) {
    is Action.Shoot -> ActCat.Shoot.verb
    is Action.Fight -> ActCat.Fight.verb
    is Action.Charge -> ActCat.Charge.verb
    else -> if (w.answer != null) "✔" else ActCat.Cast.verb
}

private fun optionIcon(a: Action): String = when (a) { is Action.Shoot -> ActCat.Shoot.icon; is Action.Fight -> ActCat.Fight.icon; else -> ActCat.Charge.icon }

/** APP-270: the spells that order another model about: the name alone would not say what is ordered, also when it is the only way. */
private val ORDERS = setOf("slavemaster", "hegemons-will")

private fun wayName(w: TargetWay, caster: ModelState?): String {
    w.option?.let { o -> return "${optionIcon(o.action)} ${o.weapon ?: if (o.action is Action.Charge) ActCat.Charge.title else o.label}" + if (o.diving) " · ${Tr.t("ui.game.dive")}" else if ((o.action as? Action.Charge)?.rough == true) " · ${Tr.t("ui.game.overObstacles")}" else "" }
    w.cast?.let { c -> return if (c.notSimulated != null) "✕ ${c.label}" else "${ActCat.Cast.icon} ${if (c.action.spell in ORDERS) c.label else spellName(c.action.spell)}" + cost(c.cost, caster) }
    w.point?.let { p -> return "◎ ${p.name}" + cost(p.sin, caster) }
    return "✔"
}

private fun cost(n: Int, caster: ModelState?) = if (n > 0) " · ${spellMarkers(n, caster)}" else ""

/** The ways' chips, in order: the weapon, or the spell and what it costs; two that would read the same show their whole label instead. [caster] pays the spells ([spellMarkers]). */
internal fun wayLabels(ways: List<TargetWay>, caster: ModelState? = null): List<String> {
    val short = ways.map { wayName(it, caster) }
    return ways.mapIndexed { i, w -> if (short.count { it == short[i] } < 2) short[i] else w.option?.let { "${optionIcon(it.action)} ${it.label}" } ?: w.cast?.let { "${ActCat.Cast.icon} ${it.label}${cost(it.cost, caster)}" } ?: short[i] }
}

/** The chances of a way in one line: a charge's reach, the attack's hit, Down and Out, or the Success Roll it asks for. */
internal fun wayOdds(w: TargetWay): String {
    fun pct(d: Double) = Tr.pct(d, 0)
    val o = w.option; val st = o?.stats ?: w.cast?.stats
    val reach = o?.chance
    val main = when {
        reach != null && st != null -> Tr.t("ui.hud.oddsCharge", "reach" to pct(reach), "hit" to pct(st.hit), "down" to pct(st.down), "out" to pct(st.out))
        st != null -> Tr.t("ui.hud.odds", "hit" to pct(st.hit), "down" to pct(st.down), "out" to pct(st.out))
        reach != null -> Tr.t("ui.hud.reach", "reach" to pct(reach))
        else -> o?.odds
    }
    val pv = w.point?.preview
    return listOfNotNull(main, w.cast?.test?.let { "🎲 ${pct(it.chance)}" }, pv?.hit?.let { Tr.t("ui.map.aim.hit", "chance" to pct(it)) }, if (pv?.longRange == true) Tr.t("ui.map.aim.long") else null,
        (w.cast?.area ?: pv?.area)?.let { Tr.n("ui.game.affected", it.rows.size) }).joinToString(" · ")
}

/** The line over the row at [t]'s step: what to tap, or the question ([of]) that asks for the target. Nothing once an action is chosen: the row tells it. */
internal fun targetTitle(t: Targeting, of: Prompt): String = when {
    of is Prompt.StrayShot -> Tr.t("ui.foot.stray")
    of is Prompt.AutomaticTarget -> Tr.t("ui.foot.auto") + " · " + Tr.t("ui.game.auto.head", "shot" to of.shot, "shots" to of.shots)
    t.entries.isEmpty() -> Tr.t("ui.target.none")   // APP-189: only the rings to look at
    t.stage == TargetStage.AIM -> if (t.entry?.points.orEmpty().all { it.rend }) Tr.t("ui.map.aim.tap") else Tr.t("ui.map.aim.orEnemy")
    else -> ""
}

// ---------------------------------------------------------------- the row

/**
 * The menus' panel while a target is chosen ([t]), in the place of the bar. TARGET: a card per entry; ACTION: a chip per way; AIM: what to tap; CONFIRM: the choice, its chances, ♥ Black Heart and
 * ✦ Blessing Markers when they apply ([boosts]; the bar that holds them is hidden) and ✔. ‹ takes one step back, ✕ leaves ([onCancel] null: the rules make
 * you answer, neither shows at the first step). [onEye]: 👁 looks from the model's eyes (null: not offered). What to tap, or why the last tap did nothing, is in the top
 * row. Every step has one size, so the camera's framing holds from step to step.
 */
@Composable
internal fun HudTargetRow(
    grid: HudGrid, t: Targeting, view: ViewState, onPick: (Int) -> Unit, onChoose: (TargetWay) -> Unit, onBack: () -> Unit, onCancel: (() -> Unit)?, onGo: () -> Unit,
    modifier: Modifier = Modifier, onEye: (() -> Unit)? = null, eyeOn: Boolean = false, onInfo: ((Int) -> Unit)? = null, onRefused: (String) -> Unit = {},
    boosts: RollBoosts = RollBoosts(), onHeart: () -> Unit = {}, onBless: () -> Unit = {}, onSilver: () -> Unit = {}, caster: ModelState? = null,
) = Box(modifier.testTag("target.row")) {
    val last = t.stage == TargetStage.CONFIRM
    val steps: @Composable RowScope.(Modifier) -> Unit = { at ->
        if (onCancel != null || t.stage != TargetStage.TARGET) RowButton("target.back", "‹", Tr.t("ui.target.back"), at, onBack)
        if (onEye != null) RowButton("target.eye", if (eyeOn) "⤢" else "👁", Tr.t(if (eyeOn) "ui.target.table" else "ui.target.eye"), at, onEye, P.gold)
        if (onCancel != null) RowButton("target.cancel", "✕", Tr.t("ui.target.cancel"), at, onCancel, P.crimson)
    }
    val boost: @Composable RowScope.(Modifier) -> Unit = { at ->
        if (last && t.kind != TargetKind.ANSWER) {
            if (boosts.heartSin > 0) RowButton("target.heart", "♥", Tr.t(if (boosts.heartArmed) "ui.game.heart.armed" else "ui.game.heart.arm", "sin" to boosts.heartSin), at, onHeart, if (boosts.heartArmed) P.gold else P.bone)
            if (boosts.blessMax > 0) RowButton("target.bless", "✦${boosts.blessNext}", Tr.t("ui.hud.bless.desc", "n" to boosts.blessNext, "max" to boosts.blessMax.coerceAtMost(BLESS_STEP_MAX)), at, onBless, if (boosts.blessNext > 0) P.gold else P.bone)
            if (boosts.silver > 0) RowButton("target.silver", "⚅${boosts.silver}", Tr.t(if (boosts.silverArmed) "ui.game.silver.armed" else "ui.game.silver.arm", "n" to boosts.silver), at, onSilver, if (boosts.silverArmed) P.gold else P.bone)
        }
    }
    val aim = "◎ " + t.entry?.points.orEmpty().joinToString(" · ") { p -> p.name + (p.range?.let { " ≤ $it\"" } ?: "") }
    val foot = Modifier.fillMaxWidth()
    when {
        t.stage == TargetStage.TARGET -> HudCards(grid, t.entries.map { e -> Card(e.id) { at, figure -> TargetIcon(e, t.kind, view, at, figure) { onPick(e.id) } } }, -1) { at ->
            if (grid.wide) Row(at, horizontalArrangement = Arrangement.spacedBy(4.dp)) { steps(Modifier.weight(1f).fillMaxHeight()) }
            else Row(at, horizontalArrangement = Arrangement.spacedBy(4.dp)) { steps(Modifier.width(36.dp).fillMaxHeight()) }
        }
        grid.wide -> Column(Modifier.size(grid.side, grid.panelH).hudFrame(P.gold).keepTaps().padding(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(5.dp)) { when (t.stage) {
                TargetStage.AIM -> Text(aim, color = P.gold, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold)
                TargetStage.ACTION -> {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Picked(t, view, onInfo)
                        Text(t.entry?.let { view.model(it.id) }?.name.orEmpty(), color = P.bone, fontSize = 12.sp, lineHeight = 14.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    Ways(t, foot, caster, onChoose, onRefused)
                }
                else -> t.choice?.let { Confirmation(t, it, view, onInfo, caster, true) }
            } }
            if (last) Row(foot, horizontalArrangement = Arrangement.spacedBy(4.dp)) { boost(Modifier.weight(1f).height(40.dp)) }
            Row(foot, horizontalArrangement = Arrangement.spacedBy(4.dp)) { steps(Modifier.weight(1f).height(40.dp)) }
            if (last) RowButton("target.ok", "✔", t.choice?.let { wayVerb(it) }.orEmpty(), foot.height(46.dp), onGo, P.moss)
        }
        last -> HudConfirm(grid, buttons = { at -> steps(at); boost(at); RowButton("target.ok", "✔", t.choice?.let { wayVerb(it) }.orEmpty(), at.weight(1f), onGo, P.moss) }) {
            t.choice?.let { Confirmation(t, it, view, onInfo, caster, false) }
        }
        else -> Row(Modifier.size(grid.side, HudGrid.CARDS_H).hudFrame(P.gold).keepTaps().padding(3.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.weight(1f).let { if (t.stage == TargetStage.ACTION) it.scrollAcross() else it }, horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                if (t.stage == TargetStage.ACTION) { Picked(t, view, onInfo); Ways(t, Modifier.widthIn(min = 56.dp, max = 170.dp).heightIn(min = 48.dp), caster, onChoose, onRefused) }
                else Text(aim, color = P.gold, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            steps(Modifier.width(36.dp).fillMaxHeight())
        }
    }
}

@Composable
private fun RowButton(tag: String, icon: String, says: String, modifier: Modifier, onClick: () -> Unit, color: Color = P.bone) =
    SmallButton(icon, tag, modifier, says, ink = color, size = 17.sp, up = 8.dp, down = 4.dp, side = 2.dp, onClick = onClick)

/** One target: its figure over its token, its name, and how far it is with 🛡 when it is in cover; the table itself for a point. */
@Composable
private fun TargetIcon(e: TargetEntry, kind: TargetKind, view: ViewState, place: Modifier, figure: Dp, onTap: () -> Unit) {
    val m = view.model(e.id)
    val shape = RoundedCornerShape(4.dp)
    val cover = kind == TargetKind.ATTACKS && e.options.any { it.cover }
    CardFace(m?.name ?: Tr.t("ui.target.point"), if (m == null || m.id == view.activeId) "" else "${Tr.num(kotlin.math.round(e.gap * 10) / 10)}\"" + if (cover) " 🛡" else "", true,
        place.testTag("target.entry").clip(shape).background(P.slate, shape).border(1.dp, if (m == null) P.gold else SideColors.side(m.mine), shape).choice(onClick = onTap)) {
        // the distance's line comes out of the picture
        Box(Modifier.size(figure - 9.dp), contentAlignment = Alignment.Center) {
            if (m == null) Text("◎", color = P.gold, fontSize = 20.sp, lineHeight = 22.sp)
            else { TokenBadge(m.glyph.toString(), m.mine, 22.dp); UnitFigure(m.modelId, figure - 9.dp, look = m.look) }
        }
    }
}

/** The picked target; a tap opens its sheet. */
@Composable
private fun Picked(t: Targeting, view: ViewState, onInfo: ((Int) -> Unit)?, size: Dp = 28.dp) {
    val m = t.entry?.let { view.model(it.id) }
    if (m == null) { Text("◎", color = P.gold, fontSize = if (size < 28.dp) 14.sp else 20.sp); return }
    Box(Modifier.testTag("target.info").clip(RoundedCornerShape(4.dp)).let { b -> if (onInfo != null) b.hand().clickable { onInfo(m.id) } else b }) { TokenBadge(m.glyph.toString(), m.mine, size, dim = m.down) }
}

/** A chip for each way to take the target; one the simulator does not play, or a spell that cannot be cast now (APP-215), is dim, and a tap on it says why ([onRefused]). */
@Composable
private fun Ways(t: Targeting, place: Modifier, caster: ModelState?, onChoose: (TargetWay) -> Unit, onRefused: (String) -> Unit) {
    val labels = wayLabels(t.ways, caster)
    val shape = RoundedCornerShape(4.dp)
    t.ways.forEachIndexed { i, w ->
        Column(Modifier.testTag("target.way").alpha(if (w.open) 1f else 0.5f).then(place).clip(shape).background(P.slate, shape).border(1.dp, if (w.open) P.gold else P.hair, shape)
            .let { if (w.open) it.choice(onClick = { onChoose(w) }) else it.clickable(onClick = { onRefused(w.cast?.blocked ?: Tr.t("ui.game.cast.notSim")) }) }.padding(horizontal = 8.dp, vertical = 6.dp), verticalArrangement = Arrangement.Center) {
            Text(labels[i], color = P.bone, fontSize = 12.sp, lineHeight = 14.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val odds = if (w.open) wayOdds(w) else w.cast?.blocked ?: Tr.t("ui.game.cast.notSim")
            if (odds.isNotEmpty()) Text(odds, color = P.ash, fontSize = 9.sp, lineHeight = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** The last step: the target, what is done to it and the chances; in portrait ([tall] off) on two lines. */
@Composable
private fun Confirmation(t: Targeting, w: TargetWay, view: ViewState, onInfo: ((Int) -> Unit)?, caster: ModelState?, tall: Boolean) {
    val m = t.entry?.let { view.model(it.id) }
    val name = (m?.name ?: Tr.t("ui.target.point")) + if (w.option?.cover == true) " 🛡" else ""
    val way = if (w.answer == null) wayLabels(t.ways, caster).getOrNull(t.ways.indexOf(w)).orEmpty() else ""
    val odds = wayOdds(w)
    val tough = if (w.option?.targetTough == true) Tr.t("ui.game.toughNote") else ""
    if (tall) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Picked(t, view, onInfo)
            Text(name, color = P.bone, fontSize = 13.sp, lineHeight = 15.sp, fontWeight = FontWeight.Bold, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        if (way.isNotEmpty()) Text(way, color = P.ash, fontSize = 11.sp, lineHeight = 13.sp)
        if (odds.isNotEmpty()) Text(odds, color = P.gold, fontSize = 11.sp, lineHeight = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.testTag("target.odds"))
        if (tough.isNotEmpty()) Text(tough, color = P.amber, fontSize = 10.sp, lineHeight = 12.sp)
    } else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Picked(t, view, onInfo, 22.dp)
        Column {
            Text(listOf(name, way).filter { it.isNotEmpty() }.joinToString(" · "), color = P.bone, fontSize = 11.sp, lineHeight = 12.sp, style = TIGHT, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val second = listOf(odds, tough).filter { it.isNotEmpty() }.joinToString(" · ")
            if (second.isNotEmpty()) FitText(second, Modifier.testTag("target.odds"), maxSp = 11.sp, minSp = 9.sp, color = P.gold, fontWeight = FontWeight.Bold, style = TIGHT, ellipsis = true)
        }
    }
}
