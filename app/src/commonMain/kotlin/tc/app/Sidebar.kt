package tc.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import tc.engine.i18n.Tr
import tc.engine.i18n.Names
import tc.engine.sim.RollText
import tc.engine.play.GameDriver
import tc.engine.play.InteractiveSession
import tc.engine.play.LogText
import tc.engine.play.ModelView
import tc.engine.play.Option
import tc.engine.play.OddsView
import tc.engine.play.Prompt
import tc.engine.play.ViewState
import tc.engine.sim.Action
import tc.engine.sim.MarkerTake
import tc.engine.sim.kindName
import tc.engine.sim.paysInBlood
import tc.engine.sim.DiceStep
import tc.engine.sim.RollEvent
import tc.engine.sim.Status
import tc.engine.sim.Tone

internal fun toneColor(t: Tone): Color = when (t) { Tone.GOOD -> P.moss; Tone.WARN -> P.amber; Tone.BAD -> P.crimson; Tone.NEUTRAL -> P.ash }
private fun pct(d: Double) = Tr.pct(d, 0)
internal fun ViewState.model(id: Int) = models.firstOrNull { it.id == id }

// ---------------------------------------------------------------- roll feedback toast

/** One rolled die: the ones that count for the result are bright and tinted by the outcome, the rest are dimmed. */
@Composable
private fun Die(value: Int, kept: Boolean, fill: Color) {
    val shape = RoundedCornerShape(3.dp)
    val c = fill
    Box(
        Modifier.size(18.dp).clip(shape)
            .background(if (kept) c.copy(alpha = 0.30f) else P.iron, shape)
            .border(if (kept) 1.5.dp else 1.dp, if (kept) c else P.hair, shape),
        contentAlignment = Alignment.Center,
    ) { Text("$value", color = if (kept) P.bone else P.muted, fontWeight = if (kept) FontWeight.Bold else FontWeight.Normal, fontSize = 11.sp, lineHeight = 11.sp, style = CenteredText) }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun DiceRow(st: DiceStep, side: Boolean?) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(st.labelText, color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.weight(1f, fill = false))
            if (st.netDice != 0) Pill((if (st.netDice > 0) "+" else "") + "${st.netDice}D", if (st.netDice > 0) P.moss else P.crimson)
            if (st.flatMod != 0) Pill((if (st.flatMod > 0) "+" else "") + "${st.flatMod}", P.ash)
            Text("= ${st.total}", color = P.bone, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            Spacer(Modifier.weight(1f))
            Text(st.verdictText, color = toneColor(st.tone), fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            st.dice.forEachIndexed { i, d -> Die(d, st.kept.getOrElse(i) { true }, diceFill(side, st.injury)) }
        }
    }
}

/** APP-150: a top-centre bar's width: the whole room in landscape, only as wide as its widest line in portrait. */
@Composable
private fun Modifier.calcWidth(): Modifier = LocalCalcShape.current.let { s -> widthIn(max = s.max).then(if (s.fill) Modifier.fillMaxWidth() else Modifier.width(IntrinsicSize.Max)) }

/**
 * APP-133: the frame of the top-centre bars, a rounded box [calcWidth] wide: [head] and [note] on the first line, the chances ([cells]) spread
 * evenly on the second. APP-150: with room for it in landscape ([CalcShape.oneRow]) one row: [head] over [note] on the left, [cells] on the right.
 */
@Composable
private fun CalcBarFrame(
    border: androidx.compose.ui.graphics.Color, modifier: Modifier, head: (@Composable RowScope.() -> Unit)? = null, note: (@Composable RowScope.() -> Unit)? = null,
    cells: (@Composable RowScope.() -> Unit)? = null,
) {
    val shape = RoundedCornerShape(4.dp)
    val line = Arrangement.spacedBy(6.dp)
    val box = modifier.calcWidth().clip(shape).background(P.iron.copy(alpha = 0.92f), shape).border(1.dp, border, shape).padding(horizontal = 10.dp, vertical = 4.dp)
    if (LocalCalcShape.current.oneRow) Row(box, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (head != null) Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = line) { head() }
            if (note != null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = line) { note() }
        }
        if (cells != null) Row(Modifier.weight(1.2f), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) { cells() }
    } else Column(box, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        if (head != null) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = line) { head(); note?.invoke(this) }
        if (cells != null) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) { cells() }
    }
}

/** APP-133: one chance or figure of a bar: a small label over a larger value (9 sp over 14 sp). */
@Composable
private fun CalcCell(label: String, value: String, color: androidx.compose.ui.graphics.Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = P.muted, fontSize = 9.sp, lineHeight = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Text(value, color = color, fontSize = 14.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

/** The charge being aimed: distance needed against the Movement, the extra the dice must supply, and the chance of getting it. */
@Composable
internal fun ChargeBar(o: Option, move: Int, modifier: Modifier = Modifier) {
    val need = o.need ?: return
    val extra = maxOf(0, need - move)
    val small = 12.sp
    CalcBarFrame(P.amber, modifier,
        head = {
            Text("ƒ", color = P.gold, fontSize = 11.sp, lineHeight = small, fontWeight = FontWeight.Bold)
            if (extra > 0) Text("+🎲 ≥$extra", color = P.crimson, fontSize = 10.sp, lineHeight = small, fontWeight = FontWeight.Bold, maxLines = 1)
            else Text(Tr.t("ui.game.noRoll"), color = P.moss, fontSize = 10.sp, lineHeight = small, maxLines = 1)
        },
        note = if (o.diving) ({ Text(Tr.t("ui.game.risky"), color = P.amber, fontSize = 10.sp, lineHeight = small, maxLines = 1) }) else null,
        cells = {
            CalcCell("🏃", "$need\"", P.bone)
            CalcCell("👣", "$move\"", P.gold)
            o.chance?.let { CalcCell("🎲", pct(it), if (it >= 0.5) P.moss else P.amber) }
        })
}

/** The success tests an ACTION asks for (risky dash, climb, wire, aim...) with their chances, shown along the top of the map (two lines, APP-133). */
@Composable
internal fun TestsBar(tests: List<tc.engine.play.TestView>, modifier: Modifier = Modifier) {
    if (tests.isEmpty()) return
    CalcBarFrame(P.amber, modifier, cells = {
        tests.forEach { tv ->
            CalcCell("🎲 " + tv.label.lowercase().replaceFirstChar { it.uppercase() }, pct(tv.chance), if (tv.chance >= 0.7) P.moss else if (tv.chance >= 0.4) P.amber else P.crimson)
        }
    })
}

/** Compact odds of the attack being aimed, shown at the top centre of the map: line 1 the target, weapon and range, line 2 the chances (APP-133); one row in landscape (APP-150). */
@Composable
internal fun OddsBar(o: Option, view: ViewState, modifier: Modifier = Modifier) {
    val t = o.targetId?.let { view.model(it) }
    val oneRow = LocalCalcShape.current.oneRow
    val range = o.range?.let { "$it\"" }
    val small = 12.sp
    CalcBarFrame(P.gold, modifier,
        head = {
            Text("ƒ", color = P.gold, fontSize = 11.sp, lineHeight = small, fontWeight = FontWeight.Bold)
            if (t != null) TokenBadge(t.glyph.toString(), t.mine, 16.dp)
            Text(listOfNotNull(o.weapon, range.takeIf { !oneRow }).joinToString(" "), color = P.ash, fontSize = 10.sp, lineHeight = small, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
        },
        note = if (o.targetTough || (oneRow && range != null)) ({
            if (oneRow && range != null) Text(range, color = P.ash, fontSize = 10.sp, lineHeight = small, maxLines = 1)
            if (o.targetTough) Text("✚", color = P.amber, fontSize = 11.sp, lineHeight = small)
        }) else null,
        cells = o.stats?.let { st -> {
            listOf(Tr.t("ui.odds.hit") to st.hit, Tr.t("ui.odds.wound") to st.wound, Tr.t("ui.odds.down") to st.down, Tr.t("ui.odds.out") to st.out).forEach { (l, v) ->
                CalcCell(l, pct(v), P.bone)
            }
        } })
}

/** Every model an armed attack or ACTION would affect, with its chances, along the top of the map (tap it for the full calculation); two to a line in landscape (APP-150). */
@Composable
internal fun AreaBar(a: tc.engine.play.AreaView, view: ViewState, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(4.dp)
    val friends = a.rows.count { it.mine }
    val calc = LocalCalcShape.current
    Column(
        modifier.widthIn(max = calc.max).then(if (calc.fill) Modifier.fillMaxWidth() else Modifier).clip(shape).background(P.iron.copy(alpha = 0.92f), shape).border(1.dp, if (friends > 0) P.crimson else P.amber, shape).padding(horizontal = 8.dp, vertical = 3.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text("◎ ${a.label} · " + Tr.n("ui.game.affected", a.rows.size) + (if (friends > 0) " · " + Tr.n("ui.game.yours", friends) else "") + (if (a.scatter) " · " + Tr.t("ui.game.missScatters") else ""),
            color = if (friends > 0) P.crimson else P.amber, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        if (calc.oneRow) a.rows.take(6).chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { r -> AreaRowLine(r, view, Modifier.weight(1f)) }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        } else a.rows.take(6).forEach { r -> AreaRowLine(r, view) }
        if (a.rows.size > 6) Text(Tr.t("ui.game.more", "n" to (a.rows.size - 6)), color = P.muted, fontSize = 9.sp)
        // APP-7 G1: where a miss can land, the opponent choosing
        a.scatterNote?.let { Text(it, color = P.ash, fontSize = 9.sp, maxLines = 3) }
    }
}

/** One model of an [AreaBar]: its badge, name and chances. */
@Composable
private fun AreaRowLine(r: tc.engine.play.AreaRow, view: ViewState, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        view.model(r.id)?.let { TokenBadge(it.glyph.toString(), it.mine, 14.dp) }
        Text(r.name, color = if (r.mine) P.crimson else P.bone, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false).widthIn(max = 120.dp))
        val odds = when {
            r.markersOnly || (r.hit >= 1.0 && r.down == 0.0 && r.out == 0.0) -> r.note
            r.out == 0.0 && r.down > 0.0 -> Tr.t("ui.odds.down") + " ${pct(r.down)}"
            else -> Tr.t("ui.odds.down") + " ${pct(r.down)} · " + Tr.t("ui.odds.out") + " ${pct(r.out)}"
        }
        Text(odds, color = P.ash, fontSize = 10.sp, maxLines = 1)
        if (r.tough) Text("✚", color = P.amber, fontSize = 10.sp)
    }
}

/** One dice result as a card (used by the permanent log). */
@Composable
internal fun RollCard(e: RollEvent, view: ViewState) {
    val color = toneColor(e.tone)
    val side = rollSide(e, view)   // APP-131: the frame and the dice take the roller's colour, Injury dice red; the outcome keeps its tone
    val shape = RoundedCornerShape(4.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(P.slate, shape).border(1.5.dp, rollFrame(side), shape).padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            e.actorId?.let { id -> view.model(id)?.let { TokenBadge(it.glyph.toString(), it.mine, 20.dp) } }
            Text(e.titleText.uppercase(), color = P.bone, fontWeight = FontWeight.Bold, fontSize = 11.sp, letterSpacing = 0.06.em, modifier = Modifier.weight(1f), maxLines = 2)
            e.targetId?.let { id -> view.model(id)?.let { TokenBadge(it.glyph.toString(), it.mine, 20.dp) } }
        }
        e.steps.forEach { DiceRow(it, side) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { Pill(e.outcomeText, color, filled = true) }
        e.explain?.let { ExplainToggle(listOf(it)) }
    }
}

/**
 * The right-hand panel: dice results only, newest first. The event log is a tab in the left panel. APP-51: while the newest roll's dice roll
 * ([clockOf]) it shows as the rolling [RollStrip] on top, then as its full card.
 */
@Composable
internal fun LogPanel(view: ViewState, previewId: Int?, preview: tc.engine.play.Preview?, modifier: Modifier, clockOf: ((RollEvent) -> DiceClock)? = null, onAllRolls: (() -> Unit)? = null) {
    Column(modifier.background(P.iron).border(1.dp, P.hair)) {
        Row(Modifier.fillMaxWidth().height(36.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (previewId != null) "\uD83D\uDC41" else "\uD83C\uDFB2", fontSize = 16.sp)
            Spacer(Modifier.weight(1f))
            ScenarioPill(view, Modifier)
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(P.hair))
        if (onAllRolls != null) Text(Tr.t("ui.game.allRolls"), color = P.brass, fontSize = 12.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.fillMaxWidth().heightIn(min = 36.dp).clickable(onClick = onAllRolls).padding(horizontal = 10.dp, vertical = 9.dp))
        val rolls = remember(view.rolls) { view.rolls.takeLast(6).reversed() }
        val sheet = previewId?.let { id -> view.model(id) }
        // A unit's sheet (previewed, activated, or the one the opponent is acting with) goes on top; its latest rolls follow underneath.
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (sheet != null) {
                UnitSheet(sheet, act = view.active.takeIf { sheet.id == view.activeId })
                ActionHistory(sheet.id, view)
                if (preview != null) PreviewTargets(preview, view)
            }
            if (preview == null) {
                if (sheet != null && rolls.isNotEmpty()) Text("🎲", color = P.ash, fontSize = 12.sp)
                if (rolls.isEmpty() && sheet == null) Text("—", color = P.muted, fontSize = 14.sp)
                rolls.take(if (sheet != null) 3 else 6).forEach { r ->
                    val clock = clockOf?.invoke(r)
                    val now = diceNow(clock)
                    // APP-93: a roll whose turn has not come yet is not shown
                    if (clock != null && clock.rolling(now)) { if (clock.begun(0, now)) RollStrip(r, view, Modifier.fillMaxWidth().clickable { clock.tap() }, clock) }
                    else RollCard(r, view)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- cards

@Composable
private fun UnitCard(m: ModelView, subtitle: String, selected: Boolean, trailing: String?, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().panel(selected).choice(onClick = onClick).padding(10.dp).heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        TokenBadge(m.glyph.toString(), m.mine, 32.dp, dim = m.down)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(m.name, color = P.bone, fontWeight = FontWeight.Bold, fontFamily = serifFont, maxLines = 1)
            Text(subtitle, color = P.ash, fontSize = 12.sp, maxLines = 1)
        }
        if (trailing != null) Pill(trailing, P.brass) else Text("›", color = P.brass, fontSize = 24.sp)
    }
}

@Composable
private fun Telemetry(s: OddsView) {
    val cols = listOf(P.gold, P.amber, Color(0xFFCC5A4A), P.crimson)
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)).background(P.iron)) {
        listOf(Tr.t("ui.odds.hit") to s.hit, Tr.t("ui.odds.wound") to s.wound, Tr.t("ui.odds.down") + "+" to s.down, Tr.t("ui.odds.out") to s.out).forEachIndexed { i, (label, v) ->
            Column(Modifier.weight(1f).padding(top = 5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(label, color = P.muted, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
                Text(pct(v), color = P.bone, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Box(Modifier.padding(top = 4.dp).fillMaxWidth().height(3.dp).background(P.hair)) {
                    Box(Modifier.fillMaxWidth(v.toFloat().coerceIn(0f, 1f)).fillMaxHeight().background(cols[i]))
                }
            }
        }
    }
}

// ---------------------------------------------------------------- sidebar

/** The ACTION families of an activation; picking one swaps the list for that family's targets. */
internal enum class ActCat(val icon: String, private val key: String) {
    Shoot("🏹", "shoot"), Fight("⚔", "fight"), Charge("🏃", "charge"), Cast("✦", "cast");
    val title get() = Tr.t("ui.act.$key")
    /** What the confirm button says. */
    val verb get() = Tr.t("ui.act.$key.do")
}

@Composable
internal fun Sidebar(
    s: tc.engine.play.GameDriver, prompt: Prompt, view: ViewState,
    selected: tc.engine.sim.ModelState?, select: (tc.engine.sim.ModelState) -> Unit,
    dashOn: Boolean, setDash: (Boolean) -> Unit,
    armed: Action?, setArmed: (Action?) -> Unit, castSpell: String?, setCastSpell: (String?) -> Unit, tapNote: String,
    tab: Int, setTab: (Int) -> Unit, onExit: () -> Unit, modifier: Modifier,
    previewId: Int? = null, setPreview: (Int?) -> Unit = {}, preview: tc.engine.play.Preview? = null,
    showLogTab: Boolean = true, tools: (@Composable () -> Unit)? = null,
    unitsSel: Int? = null, setUnitsSel: (Int?) -> Unit = {},
    onUndo: () -> Unit = {}, onRestart: () -> Unit = {},
    sinPick: Map<Int, Int> = emptyMap(), setSinPick: (Map<Int, Int>) -> Unit = {},
    /** Why the last Activation ended, while the game waits before the next one (null otherwise). */
    endText: String? = null,
    /** Called after Black Heart is armed or taken back, so a route waiting for OK can refresh its odds. */
    onBlackHeart: () -> Unit = {},
    /** Makes the armed attack or charge (APP-102: the screen notes whether it was aimed from the Eye view). */
    onAttack: (Action) -> Unit = { s.act(it) },
    /** SIM-25: a gun battery is the one to deploy next; [pickGun] picks it. */
    gunPicked: Boolean = false, pickGun: () -> Unit = {},
    /** APP-188: a placement waits for its ✔ on the map: "Deploy the rest" is not offered meanwhile. */
    placing: Boolean = false,
) {
    var confirmQuit by remember { mutableStateOf(false) }
    var showGuide by remember { mutableStateOf(false) }
    fun stale() = s.prompt !== prompt
    Column(modifier.background(P.iron).border(1.dp, P.hair)) {
        // ---- pinned header
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            listOf(0 to "⚔", 1 to "≡", 2 to "☗").filter { showLogTab || it.first != 1 }.forEach { (i, label) ->
                Box(Modifier.weight(1f).height(44.dp).clickable { setTab(i) }, contentAlignment = Alignment.Center) {
                    Text(label, color = if (tab == i) P.gold else P.ash, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    if (tab == i) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(2.dp).background(P.gold))
                }
            }
            // animation speed: normal -> fast -> off
            var paceLabel by remember { mutableStateOf(if (s.pace >= 1.0) "▶" else if (s.pace > 0.0) "▶▶" else "■") }
            Box(Modifier.width(40.dp).height(44.dp).clickable {
                s.pace = when { s.pace >= 1.0 -> 0.5; s.pace > 0.0 -> 0.0; else -> 1.0 }
                paceLabel = if (s.pace >= 1.0) "▶" else if (s.pace > 0.0) "▶▶" else "■"
            }, contentAlignment = Alignment.Center) {
                Text(paceLabel, color = P.brass, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1)
            }
            // take back the last model action (the game replays up to it and waits again)
            val canUndo = s.canUndo
            if (LocalOnline.current == null) Box(Modifier.width(40.dp).height(44.dp).clickable(enabled = canUndo) { onUndo() }, contentAlignment = Alignment.Center) {
                Text("↶", color = if (canUndo) P.brass else P.muted, fontWeight = FontWeight.Bold, fontSize = 20.sp)
            }
            Box(Modifier.width(40.dp).height(44.dp).clickable { showGuide = true }, contentAlignment = Alignment.Center) {
                Text("?", color = P.gold, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            }
            Box(Modifier.width(40.dp).height(44.dp).clickable { confirmQuit = true }, contentAlignment = Alignment.Center) {
                Text("✕", color = P.crimson, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(P.hair))
        if (tools != null) { Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) { tools() }; Box(Modifier.fillMaxWidth().height(1.dp).background(P.hair)) }
        ActiveBanner(view, prompt) { a -> if (s.prompt === prompt) s.act(a) }

        // ---- scrollable body
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (tab) {
                1 -> StructuredLog(s, view, Modifier.fillMaxSize())   // APP-92
                2 -> UnitsBody(view, unitsSel, setUnitsSel)
                else -> ActionBody(s, prompt, view, selected, select, dashOn, setDash, armed, setArmed, castSpell, setCastSpell, ::stale, previewId, setPreview, preview, sinPick, setSinPick, endText = endText, onBlackHeart = onBlackHeart, onAttack = onAttack, gunPicked = gunPicked, pickGun = pickGun)
            }
        }

        // ---- pinned footer
        Footer(s, prompt, view, dashOn, armed, setArmed, tapNote, onExit, ::stale, previewId, onRestart, placing)
    }
    if (showGuide) GuideDialog { showGuide = false }
    val online = LocalOnline.current
    if (confirmQuit) AlertDialog(
        onDismissRequest = { confirmQuit = false },
        title = { Text(Tr.t("ui.game.leave.title")) },
        text = { Text(Tr.t(if (online != null) "ui.online.leave.text" else "ui.game.leave.text"), color = P.ash) },
        confirmButton = {
            Row {
                if (online == null) TextButton(onClick = { confirmQuit = false; onRestart() }) { Text(Tr.t("ui.game.leave.restart"), color = P.gold) }
                TextButton(onClick = { confirmQuit = false; onExit() }) { Text(Tr.t("ui.game.leave.quit"), color = P.crimson) }
            }
        },
        dismissButton = { TextButton(onClick = { confirmQuit = false }) { Text(Tr.t("ui.game.leave.stay")) } },
        containerColor = P.slate,
    )
}

@Composable
private fun ActiveBanner(view: ViewState, prompt: Prompt, onSwitch: (Action) -> Unit) {
    val id = view.activeId ?: return
    val m = view.model(id) ?: return
    Row(
        Modifier.fillMaxWidth().background(P.slate).padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        TokenBadge(m.glyph.toString(), m.mine, 30.dp, dim = m.down)
        Text(m.name, color = P.bone, fontWeight = FontWeight.Bold, fontFamily = serifFont, maxLines = 1, modifier = Modifier.weight(1f, fill = false))
        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End)) {
            // APP-27: the unit's state and markers show on its sheet (right panel); here only what can still be done
            if (prompt is Prompt.PickAction && prompt.dashCells.isNotEmpty()) Pill(Tr.t("ui.game.canDash"), P.moss)
        }
    }
    // SIM-3, Faithful Followers: the other half of a paired Activation; a tap switches to it
    view.pairId?.let { view.model(it) }?.let { o ->
        val sw = (prompt as? Prompt.PickAction)?.switchTo
        Row(
            Modifier.fillMaxWidth().background(P.iron).clickable(enabled = sw != null) { sw?.let(onSwitch) }.heightIn(min = 44.dp).padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TokenBadge(o.glyph.toString(), o.mine, 24.dp, dim = true)
            Text(o.name, color = P.ash, fontFamily = serifFont, maxLines = 1, modifier = Modifier.weight(1f))
            if (sw != null) Text(Tr.t("ui.game.switch"), color = P.gold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(P.hair))
}

@Composable
internal fun ActionBody(
    s: tc.engine.play.GameDriver, p: Prompt, view: ViewState,
    selected: tc.engine.sim.ModelState?, select: (tc.engine.sim.ModelState) -> Unit,
    dashOn: Boolean, setDash: (Boolean) -> Unit, armed: Action?, setArmed: (Action?) -> Unit,
    castSpell: String?, setCastSpell: (String?) -> Unit, stale: () -> Boolean,
    previewId: Int? = null, setPreview: (Int?) -> Unit = {}, preview: tc.engine.play.Preview? = null,
    sinPick: Map<Int, Int> = emptyMap(), setSinPick: (Map<Int, Int>) -> Unit = {},
    /** Why the last Activation ended, while the game waits before the next one (null otherwise). */
    endText: String? = null,
    onBlackHeart: () -> Unit = {},
    /** Makes the armed attack or charge. */
    onAttack: (Action) -> Unit = { s.act(it) },
    /** SIM-25: a gun battery is the one to deploy next; [pickGun] picks it. */
    gunPicked: Boolean = false, pickGun: () -> Unit = {},
) {
    val listState = rememberLazyListState()
    when (p) {
        Prompt.Starting -> Text(Tr.t("ui.game.starting"), color = P.ash, modifier = Modifier.padding(14.dp))
        Prompt.Watching -> if (endText != null) Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(Tr.t("ui.game.actEnds"), color = P.brass, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
            Text(endText, color = P.bone, fontSize = 13.sp)
            Text(Tr.t("ui.game.actEnds.text"), color = P.ash, fontSize = 12.sp)
        } else Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(Tr.t("ui.game.oppTurn"), color = P.crimson, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
            Text(Tr.t("ui.game.oppTurn.text"), color = P.ash, fontSize = 12.sp)
        }
        is Prompt.Deploy -> {
            val cur = if (p.placesBattery(gunPicked)) null else selected ?: p.remaining.firstOrNull()
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item { Text(if (p.redeploy) Tr.t("ui.game.deploy.redeploy", "rule" to ruleName("Rapid Redeployment").uppercase()) else listOfNotNull(deployLimit(p), Tr.t("ui.game.deploy.select")).joinToString(" · "), color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em) }
                items(p.remaining, key = { it.id }) { m ->
                    view.model(m.id)?.let { mv ->
                        UnitCard(mv, Tr.t("ui.game.unitLine", "move" to mv.move, "weapons" to mv.weapons.joinToString(", ")), m === cur, if (m === cur) Tr.t("ui.game.placing") else null) { select(m) }
                    }
                }
                if (p.batteries > 0) item(key = "gun") {
                    Row(Modifier.fillMaxWidth().panel(cur == null).choice(onClick = pickGun).padding(10.dp).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("${p.batteries} × " + Tr.t("ui.builder.battery"), color = P.bone, fontWeight = FontWeight.Bold, fontFamily = serifFont, modifier = Modifier.weight(1f))
                        if (cur == null) Pill(Tr.t("ui.game.placing"), P.brass) else Text("›", color = P.brass, fontSize = 24.sp)
                    }
                }
            }
        }
        is Prompt.PickModel -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(p.candidates, key = { it.id }) { m ->
                view.model(m.id)?.let { mv ->
                    UnitCard(mv, Tr.t("ui.game.unitLine", "move" to mv.move, "weapons" to mv.weapons.joinToString(", ")), m.id == previewId, if (m.id == previewId) Tr.t("ui.game.activate") else Tr.t("ui.game.preview")) {
                        if (!stale()) { if (m.id == previewId) s.chooseModel(m) else setPreview(m.id) }
                    }
                }
            }
        }
        is Prompt.PickAction -> {
            var setAside by remember(p.hashCode(), view.activeId) { mutableStateOf(s.blessNext) }
            var armHeart by remember(p.hashCode(), view.activeId) { mutableStateOf(s.blackHeartNext) }
            var armSilver by remember(p.hashCode(), view.activeId) { mutableStateOf(s.silverNext) }
            var cat by remember(p) { mutableStateOf<ActCat?>(null) }
            var castTgt by remember(p) { mutableStateOf<Pair<Int, String>?>(null) }   // (target id, command) of the spell being cast
            // a target tapped on the map arms an option: show the family it belongs to
            val armedCat = when {
                armed == null -> null
                p.shoots.any { it.action == armed } -> ActCat.Shoot
                p.fights.any { it.action == armed } -> ActCat.Fight
                p.charges.any { it.action == armed } -> ActCat.Charge
                p.casts.any { it.action == armed } -> ActCat.Cast
                else -> null
            }
            val shown = armedCat ?: if (castSpell != null && cat == null) ActCat.Cast else cat
            val activeBless = view.activeId?.let { view.model(it) }?.blessing ?: 0
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ModePills(budgetInches(p.reach.moveBudget), budgetInches(p.reach.dashBudget), view.active?.dashed == true, p, dashOn, setDash)
                if (shown == null) {
                    if (p.blackHeartSin > 0) BlackHeartArm(p.blackHeartSin, armHeart) { if (!stale()) { s.blackHeartNext = !s.blackHeartNext; armHeart = s.blackHeartNext; onBlackHeart() } }
                    if (view.silver > 0) SilverArm(view.silver, armSilver) { if (!stale()) { s.silverNext = !s.silverNext; armSilver = s.silverNext; onBlackHeart() } }
                    if (activeBless > 0) BlessingSetAside(activeBless, setAside) { n -> if (!stale()) { s.blessNext = n; setAside = n } }
                    val counts = mapOf(ActCat.Shoot to p.shoots.size, ActCat.Fight to p.fights.size, ActCat.Charge to p.charges.size, ActCat.Cast to p.casts.map { it.action.spell }.distinct().size)
                    for (c in ActCat.values()) {
                        val n = counts.getValue(c)
                        if (n > 0) MenuRow(c.icon, c.title, null, false, { Pill("$n", P.ash); Text("›", color = P.brass, fontSize = 22.sp) }) { if (!stale()) cat = c }
                    }
                    if (counts.values.all { it == 0 }) Text(Tr.t("ui.game.noAttacks"), color = P.ash, fontSize = 12.sp)
                    MenuRow("✔", Tr.t("ui.game.endAct"), null, false, null, danger = true) { if (!stale()) s.endActivation() }
                } else {
                    Row(
                        Modifier.fillMaxWidth().clickable {
                            if (stale()) return@clickable
                            val armedCast = armed as? Action.Cast
                            if (shown == ActCat.Cast) {
                                // one step back: cost -> target -> spell -> action list
                                val targets = p.casts.filter { it.action.spell == (armedCast?.spell ?: castSpell) }.map { it.action.targetId to it.action.cmd }.distinct()
                                when {
                                    armedCast != null -> { setArmed(null); castTgt = null; if (targets.size <= 1) { setCastSpell(null); cat = null } }
                                    castTgt != null -> castTgt = null
                                    castSpell != null && targets.size > 1 -> setCastSpell(null)
                                    else -> { setCastSpell(null); cat = null }
                                }
                            } else { setArmed(null); cat = null }
                        }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text("‹", color = P.brass, fontSize = 24.sp)
                        Text(shown.icon + "  " + shown.title.uppercase(), color = P.ash, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
                    }
                    val opts = when (shown) { ActCat.Shoot -> p.shoots; ActCat.Fight -> p.fights; ActCat.Charge -> p.charges; ActCat.Cast -> emptyList() }
                    for (o in opts) {
                        val isArmed = armed == o.action
                        val icon = if (o.diving) "⤵" else shown.icon
                        val sub = listOfNotNull(o.weapon, o.range?.let { "$it\"" }, if (o.diving) Tr.t("ui.game.dive") else null, if (o.targetTough) "TOUGH" else null).joinToString(" • ")
                        MenuRow(icon, o.label, sub.ifEmpty { null }, isArmed, { o.targetId?.let { id -> view.model(id) }?.let { TokenBadge(it.glyph.toString(), it.mine, 24.dp, dim = it.down) } }) {
                            if (stale()) return@MenuRow
                            if (isArmed) onAttack(o.action) else setArmed(o.action)
                        }
                        if (isArmed) {
                            if (o.targetTough) Text(Tr.t("ui.game.toughNote"), color = P.amber, fontSize = 10.sp)
                            ExplainToggle(o.explain)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                TacticalButton(shown.verb, { if (!stale()) onAttack(o.action) }, Modifier.weight(1f))
                                TacticalButton("✕", { setArmed(null) }, Modifier.width(56.dp), color = P.crimson, filled = false)
                            }
                        }
                    }
                    if (shown == ActCat.Cast) CastFlow(p, view, armed, setArmed, castSpell, setCastSpell, castTgt, { castTgt = it }, stale, s)
                }
            }
        }
        is Prompt.SpendOnAttack, is Prompt.SpendOnTest, is Prompt.SpendBlessingOnRoll, is Prompt.CastBlackHeart, is Prompt.CastBloodMagic, is Prompt.MortalSuffering, is Prompt.Perversion,
        is Prompt.ScourgeChoice, is Prompt.TemptFate -> MarkerPrompts(s, p, view) { stale() }
        is Prompt.PainEngine, is Prompt.DeployAltar, is Prompt.WrackWithPain, is Prompt.RapidRedeploy, is Prompt.EvadeChoice, is Prompt.EvadeWhere, is Prompt.BloodFrenzy, is Prompt.FaithfulFollowers, is Prompt.PuppetMove, is Prompt.SarcophagusMine, is Prompt.SelfSacrifice, is Prompt.LeaveMine, is Prompt.DefuseMine, is Prompt.Choose, is Prompt.PickForce, is Prompt.ChooseCell,
        is Prompt.BreakOnWheel, is Prompt.RainingBloodTargets, is Prompt.RendDice, is Prompt.MarkerTakes -> AltarPrompts(s, p, view) { stale() }
        is Prompt.PettyNoble, is Prompt.MeatShield, is Prompt.MercurialBlade, is Prompt.BlessedIcon, is Prompt.FavourOfTheLord -> EnvyPrompts(s, p, view) { stale() }
        is Prompt.TaediumOperandi, is Prompt.MorpheanMind, is Prompt.Unsummon -> SlothPrompts(s, p, view) { stale() }
        is Prompt.FillPockets -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val t = view.model(p.target.id)
            Text(ruleName("Fool's Reward").uppercase(), color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (t != null) TokenBadge(t.glyph.toString(), t.mine, 28.dp)
                Text(t?.name ?: "", color = P.bone, fontWeight = FontWeight.Bold, fontFamily = serifFont, modifier = Modifier.weight(1f, fill = false))
            }
            Text(Tr.t("ui.game.fool.ask", "target" to (t?.name ?: Tr.t("ui.who.yourCap")), "gain" to p.gain), color = P.bone)
            Box(Modifier.fillMaxWidth().panel(false).choice { if (!stale()) s.fillPockets(false) }.padding(14.dp)) {
                Column {
                    Text(Tr.t("ui.game.refuse"), color = P.bone, fontWeight = FontWeight.Bold)
                    Text(Tr.t("ui.game.fool.noSub"), color = P.ash, fontSize = 12.sp)
                }
            }
            Box(Modifier.fillMaxWidth().panel(false).choice { if (!stale()) s.fillPockets(true) }.padding(14.dp)) {
                Column {
                    Text(Tr.t("ui.game.fool.yes", "gain" to p.gain), color = P.bone, fontWeight = FontWeight.Bold)
                    Text(Tr.t("ui.game.fool.yesSub"), color = P.ash, fontSize = 12.sp)
                }
            }
        }
        is Prompt.GoFirst -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(Tr.t("ui.game.first.head", "turn" to p.turn), color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
            Text(Tr.t("ui.game.first.text", "mine" to p.mine, "theirs" to p.theirs), color = P.bone)
            Box(Modifier.fillMaxWidth().panel(false).choice { if (!stale()) s.goFirst(true) }.padding(14.dp)) {
                Column {
                    Text(Tr.t("ui.game.first.me"), color = P.bone, fontWeight = FontWeight.Bold)
                    Text(Tr.t("ui.game.first.meSub"), color = P.ash, fontSize = 12.sp)
                }
            }
            Box(Modifier.fillMaxWidth().panel(false).choice { if (!stale()) s.goFirst(false) }.padding(14.dp)) {
                Column {
                    Text(Tr.t("ui.game.first.them"), color = P.bone, fontWeight = FontWeight.Bold)
                    Text(Tr.t("ui.game.first.themSub"), color = P.ash, fontSize = 12.sp)
                }
            }
        }
        is Prompt.StrayShot -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val m = view.model(p.shooter.id); val t = view.model(p.original.id)
            Text(Tr.t("ui.game.stray.head"), color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
            Text(Tr.t("ui.game.stray.text", "model" to (m?.name ?: Tr.t("ui.who.yourCap")), "target" to (t?.name ?: Tr.t("ui.who.enemy")), "shooter" to (m?.name ?: Tr.t("ui.who.shooter")), "weapon" to p.weapon.name), color = P.bone)
            for (o in p.options) {
                val ov = view.model(o.id)
                Box(Modifier.fillMaxWidth().panel(false).choice { if (!stale()) s.strayShot(o) }.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (ov != null) TokenBadge(ov.glyph.toString(), ov.mine, 28.dp)
                        Text(ov?.name ?: "", color = P.bone, fontWeight = FontWeight.Bold, fontFamily = serifFont)
                    }
                }
            }
        }
        is Prompt.AutomaticTarget -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(Tr.t("ui.game.auto.head", "shot" to p.shot, "shots" to p.shots), color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
            Text(Tr.t("ui.game.auto.text", "model" to (view.model(p.shooter.id)?.name ?: Tr.t("ui.who.yourCap")), "weapon" to p.weapon.name), color = P.bone)
            for (o in p.options.sortedByDescending { it === p.suggested }) {
                val ov = view.model(o.id)
                Box(Modifier.fillMaxWidth().panel(o === p.suggested).choice { if (!stale()) s.automaticTarget(o) }.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (ov != null) TokenBadge(ov.glyph.toString(), ov.mine, 28.dp, dim = ov.down)
                        Text(ov?.name ?: "", color = P.bone, fontWeight = FontWeight.Bold, fontFamily = serifFont)
                    }
                }
            }
        }
        is Prompt.SoundRetreat -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(Tr.t("ui.game.morale.head"), color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
            Text(Tr.t("ui.game.morale.text"), color = P.bone)
            Box(Modifier.fillMaxWidth().panel(false).choice { if (!stale()) s.soundRetreat(false) }.padding(14.dp)) {
                Column {
                    Text(Tr.t("ui.game.morale.fight"), color = P.bone, fontWeight = FontWeight.Bold)
                    Text(Tr.t("ui.game.morale.fightSub"), color = P.ash, fontSize = 12.sp)
                }
            }
            Box(Modifier.fillMaxWidth().panel(false).choice { if (!stale()) s.soundRetreat(true) }.padding(14.dp)) {
                Column {
                    Text(Tr.t("ui.game.morale.flee"), color = P.crimson, fontWeight = FontWeight.Bold)
                    Text(Tr.t("ui.game.morale.fleeSub"), color = P.ash, fontSize = 12.sp)
                }
            }
        }
        is Prompt.PaySin -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val total = sinPick.values.sum()
            val blood = paysInBlood(p.caster)   // a Warlock of the Heretic Legions pays with the Blood Markers of enemies and friendly Wretched
            val price = spellMarkers(p.cost, p.caster)
            Text(Tr.t(if (blood) "ui.game.pay.headBlood" else "ui.game.pay.head"), color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
            Text(Tr.t(if (blood) "ui.game.pay.textBlood" else "ui.game.pay.text", "what" to p.what, "cost" to price), color = P.bone, fontSize = 13.sp)
            Text(Tr.t("ui.game.pay.chosen", "total" to total, "cost" to p.cost), color = if (total == p.cost) P.moss else P.gold, fontWeight = FontWeight.Bold)
            for (h in p.holders) {
                val mv = view.model(h.id)
                val n = sinPick[h.id] ?: 0
                val have = if (blood) h.blood else if (h.inside) h.sin + h.blood else h.sin   // a devoured model pays with its Blood Markers too
                Row(Modifier.fillMaxWidth().panel(n > 0).padding(8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (mv != null) TokenBadge(mv.glyph.toString(), mv.mine, 28.dp)
                    Column(Modifier.weight(1f)) {
                        Text(mv?.name ?: "", color = P.bone, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text(if (blood) Tr.t("ui.game.pay.holds", "sin" to bloodMarkers(h.blood)) else if (h.inside) Tr.t("ui.game.pay.devoured", "sin" to sinMarkers(h.sin), "blood" to bloodMarkers(h.blood)) else Tr.t(if (h.id == p.caster.id) "ui.game.pay.caster" else "ui.game.pay.holds", "sin" to sinMarkers(h.sin)), color = P.ash, fontSize = 11.sp)
                    }
                    Chip("−", false, { if (n > 0) setSinPick(if (n == 1) sinPick - h.id else sinPick + (h.id to n - 1)) }, enabled = n > 0)
                    Text("$n", color = if (n > 0) P.gold else P.ash, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Chip("+", false, { if (n < have && total < p.cost) setSinPick(sinPick + (h.id to n + 1)) }, enabled = n < have && total < p.cost)
                }
            }
            TacticalButton(Tr.t("ui.game.pay.do", "cost" to price), { if (!stale() && total == p.cost) s.paySin(sinPick) }, Modifier.fillMaxWidth(), enabled = total == p.cost)
            TacticalButton(Tr.t("ui.game.pay.auto"), { if (!stale()) s.paySinAuto() }, Modifier.fillMaxWidth(), filled = false)
        }
        is Prompt.ChargeWrap -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val m = view.model(p.model.id); val t = view.model(p.target.id)
            Text(Tr.t("ui.game.wrap.head"), color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (m != null) TokenBadge(m.glyph.toString(), m.mine, 28.dp)
                Text(m?.name ?: "", color = P.bone, fontWeight = FontWeight.Bold, fontFamily = serifFont, modifier = Modifier.weight(1f, fill = false))
            }
            Text(Tr.t("ui.game.wrap.text", "model" to (m?.name ?: Tr.t("ui.who.modelCap")), "target" to (t?.name ?: Tr.t("ui.who.target")), "spare" to p.spare), color = P.bone, fontSize = 13.sp)
            for (o in p.options) {
                val names = o.touching.mapNotNull { id -> view.model(id)?.name }
                Box(Modifier.fillMaxWidth().panel(false).choice { if (!stale()) s.chargeWrap(o) }.padding(14.dp)) {
                    Column {
                        Text(Tr.t("ui.game.wrap.to", "x" to o.to.x, "y" to o.to.y, "cost" to o.cost), color = P.bone, fontWeight = FontWeight.Bold)
                        Text(Tr.t("ui.game.wrap.reach", "names" to names.joinToString().ifEmpty { Tr.n("ui.game.wrap.enemies", o.touching.size) }), color = P.ash, fontSize = 12.sp)
                    }
                }
            }
            Box(Modifier.fillMaxWidth().panel(false).choice { if (!stale()) s.stayPut() }.padding(14.dp)) {
                Column {
                    Text(Tr.t("ui.game.wrap.stay"), color = P.bone, fontWeight = FontWeight.Bold)
                    Text(Tr.t("ui.game.wrap.staySub"), color = P.ash, fontSize = 12.sp)
                }
            }
        }
        is Prompt.SpendBlessingOnInjury -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val t = view.model(p.target.id); val a = view.model(p.attacker.id)
            Text(Tr.t("ui.game.blessInj.head"), color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (a != null) TokenBadge(a.glyph.toString(), a.mine, 28.dp)
                Text("→", color = P.ash)
                if (t != null) TokenBadge(t.glyph.toString(), t.mine, 28.dp)
                Text(t?.name ?: "", color = P.bone, fontWeight = FontWeight.Bold, fontFamily = serifFont, modifier = Modifier.weight(1f, fill = false))
                Pill(Tr.t("ui.game.blessPill", "n" to p.markers), BLESSING_GOLD)
            }
            Text(Tr.t("ui.game.blessInj.text", "dice" to p.injuryDice), color = P.bone)
            for (n in 0..p.markers) {
                Box(Modifier.fillMaxWidth().panel(false).choice { if (!stale()) s.spendBlessing(n) }.padding(14.dp)) {
                    Text(if (n == 0) Tr.t("ui.game.dontSpend") else Tr.t("ui.game.blessInj.spend", "n" to n), color = P.bone, fontWeight = FontWeight.Bold)
                }
            }
        }
        is Prompt.SpendOnInjury -> {
            // state lives in Footer (the confirm button) through InjuryDraft
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val t = view.model(p.target.id)
                Text(Tr.t(if (p.critical) "ui.game.injury.headCrit" else "ui.game.injury.head"), color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (t != null) TokenBadge(t.glyph.toString(), t.mine, 28.dp)
                    Text(t?.name ?: "", color = P.bone, fontWeight = FontWeight.Bold, fontFamily = serifFont)
                    Pill(Tr.t("ui.game.bloodPill", "n" to p.markers), P.crimson)
                }
                Text(Tr.t("ui.game.injury.text", "cost" to p.bloodbathCost), color = P.ash, fontSize = 12.sp)
                if (p.bloodbathCost <= p.markers) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Switch(checked = InjuryDraft.bloodbath, onCheckedChange = {
                        InjuryDraft.bloodbath = it
                        InjuryDraft.extra = InjuryDraft.extra.coerceAtMost(p.markers - if (it) p.bloodbathCost else 0)
                    })
                    Text(Tr.t("ui.game.injury.bath", "cost" to p.bloodbathCost), color = P.bone)
                }
                val maxExtra = if (p.bathOnly) 0 else p.markers - if (InjuryDraft.bloodbath) p.bloodbathCost else 0
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    TacticalButton("-", { if (InjuryDraft.extra > 0) InjuryDraft.extra-- }, Modifier.width(56.dp), filled = false)
                    Text(Tr.t("ui.game.injury.extra", "n" to InjuryDraft.extra), color = P.bone, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    TacticalButton("+", { if (InjuryDraft.extra < maxExtra) InjuryDraft.extra++ }, Modifier.width(56.dp), filled = false)
                }
            }
        }
        is Prompt.GameOver -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp)) {
            Text(p.summary, color = P.bone, fontWeight = FontWeight.Bold, fontFamily = serifFont, fontSize = 16.sp)
        }
        is Prompt.Failed -> FailedBody(p)
    }
}

/** APP-121: the game stopped on an engine error: what happened, and the details to copy into a report (also kept as Options > About > Last crash). */
@Composable
private fun FailedBody(p: Prompt.Failed) {
    val platform = LocalPlatform.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(Tr.t("ui.game.failed.title"), color = P.crimson, fontWeight = FontWeight.Bold, fontFamily = serifFont, fontSize = 16.sp)
        Text(Tr.t("ui.game.failed.text"), color = P.bone, fontSize = 13.sp)
        Text(p.message, color = P.ash, fontSize = 12.sp)
        TacticalButton(Tr.t("ui.game.failed.copy"), { platform.copyCrash(p.details) }, Modifier.fillMaxWidth(), filled = false)
    }
}

/** The prompts that spend or place markers around a roll (kept apart: ActionBody is already at the size limit of a method). */
@Composable
private fun MarkerPrompts(s: GameDriver, p: Prompt, view: ViewState, stale: () -> Boolean) {
    when (p) {
        is Prompt.SpendOnAttack -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val a = view.model(p.attacker.id); val t = view.model(p.target.id)
            Text(Tr.t("ui.game.incoming"), color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (a != null) TokenBadge(a.glyph.toString(), a.mine, 28.dp)
                Text(a?.name ?: "", color = P.bone, fontWeight = FontWeight.Bold, fontFamily = serifFont, modifier = Modifier.weight(1f, fill = false))
                Text("→", color = P.ash)
                if (t != null) TokenBadge(t.glyph.toString(), t.mine, 28.dp)
            }
            val inc = p.incoming
            if (inc != null) {
                // Every number below comes from the engine (IncomingAttack): the same resolver and odds as the attacker's preview.
                val pct = { d: Double -> tc.engine.rules.Explain.pct(d) }
                Text(Tr.t("ui.game.incoming.with", Tr.t("ui.game.cast.attack") to inc.attack, "weapon" to inc.weapon), color = P.bone, fontWeight = FontWeight.Bold)
                if (inc.keywords.isNotEmpty()) KeywordChips(inc.keywords)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Pill(Tr.t("ui.game.bloodPill", "n" to (a?.blood ?: p.maxMarkers)), P.crimson)
                    Text(Tr.t("ui.game.incoming.roll", "roll" to (tc.engine.rules.Explain.rollText(inc.hitNet).replaceFirstChar { it.lowercase() }), "crit" to inc.critAt), color = P.ash, fontSize = 12.sp, modifier = Modifier.weight(1f))
                }
                Text(Tr.t("ui.game.incoming.each", "hit" to pct(inc.rows[0].pHit), "target" to (t?.name ?: Tr.t("ui.who.your")), "down" to pct(inc.rows[0].pDown)), color = P.bone)
                for (row in inc.rows) {
                    val n = row.spent
                    Box(Modifier.fillMaxWidth().panel(false).choice { if (!stale()) s.spendOnAttack(n) }.padding(horizontal = 14.dp, vertical = 10.dp)) {
                        Column {
                            Text(if (n == 0) Tr.t("ui.game.dontSpend") else Tr.t("ui.game.spendDice", "n" to n), color = P.bone, fontWeight = FontWeight.Bold)
                            Text(Tr.t("ui.game.incoming.row", "hit" to pct(row.pHit), "crit" to pct(row.pCrit), "down" to pct(row.pDown), "out" to pct(row.pOut)), color = P.ash, fontSize = 12.sp)
                        }
                    }
                }
                inc.notes.forEach { Text(Tr.t("ui.game.notCounted", "note" to it), color = P.ash, fontSize = 11.sp) }
                ExplainToggle(listOf(inc.explain))
            } else {
                Text(Tr.t("ui.game.incoming.spend", "n" to p.maxMarkers), color = P.bone)
                for (n in 0..p.maxMarkers) {
                    Box(Modifier.fillMaxWidth().panel(false).choice { if (!stale()) s.spendOnAttack(n) }.padding(14.dp)) {
                        Text(if (n == 0) Tr.t("ui.game.dontSpend") else Tr.n("ui.game.spendDie", n), color = P.bone, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        is Prompt.SpendOnTest -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val m = view.model(p.model.id)
            Text(Tr.t("ui.game.enemyRoll"), color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (m != null) TokenBadge(m.glyph.toString(), m.mine, 28.dp)
                Text(m?.name ?: "", color = P.bone, fontWeight = FontWeight.Bold, fontFamily = serifFont, modifier = Modifier.weight(1f, fill = false))
                Pill(Tr.t("ui.game.bloodPill", "n" to p.markers), P.crimson)
            }
            Text((if (p.dice != 0) Tr.t("ui.game.enemyRoll.net", "what" to RollText.title(p.what), "dice" to dice(p.dice)) else Tr.t("ui.game.enemyRoll.text", "what" to RollText.title(p.what))), color = P.bone)
            for (n in 0..p.markers) {
                val chance = p.chances.getOrNull(n)?.let { pct(it) }
                Box(Modifier.fillMaxWidth().panel(false).choice { if (!stale()) s.spendOnTest(n) }.padding(14.dp)) {
                    Column {
                        Text(if (n == 0) Tr.t("ui.game.dontSpend") else Tr.n("ui.game.spendDie", n), color = P.bone, fontWeight = FontWeight.Bold)
                        if (chance != null) Text(Tr.t("ui.game.enemyRoll.chance", "chance" to chance), color = P.ash, fontSize = 12.sp)
                    }
                }
            }
        }
        is Prompt.SpendBlessingOnRoll -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val m = view.model(p.model.id)
            Text(Tr.t("ui.game.bless.head"), color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (m != null) TokenBadge(m.glyph.toString(), m.mine, 28.dp)
                Text(m?.name ?: "", color = P.bone, fontWeight = FontWeight.Bold, fontFamily = serifFont, modifier = Modifier.weight(1f, fill = false))
                Pill(Tr.t("ui.game.blessPill", "n" to p.markers), BLESSING_GOLD)
            }
            Text(Tr.t("ui.game.bless.ask", "what" to RollText.title(p.what), "dice" to p.dice), color = P.bone)
            for (n in 0..p.markers) {
                val chance = p.chances.getOrNull(n)?.let { pct(it) }
                Box(Modifier.fillMaxWidth().panel(false).choice { if (!stale()) s.spendBlessing(n) }.padding(14.dp)) {
                    Column {
                        Text(if (n == 0) Tr.t("ui.game.dontSpend") else Tr.t("ui.game.bless.spend", "n" to n), color = P.bone, fontWeight = FontWeight.Bold)
                        if (chance != null) Text(Tr.t("ui.game.chance", "dice" to (p.dice + n), "chance" to chance), color = P.ash, fontSize = 12.sp)
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                var ask by remember { mutableStateOf(s.askBlessing) }
                Switch(checked = ask, onCheckedChange = { ask = it; s.askBlessing = it })
                Text(Tr.t("ui.game.bless.askEach"), color = P.bone, fontSize = 12.sp)
            }
        }
        is Prompt.CastBlackHeart -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val m = view.model(p.model.id)
            val serenade = p.serenade
            Text(if (serenade) ruleName("Black Serenade").uppercase() else ruleName("Black Heart").uppercase(), color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (m != null) TokenBadge(m.glyph.toString(), m.mine, 28.dp)
                Text(m?.name ?: "", color = P.bone, fontWeight = FontWeight.Bold, fontFamily = serifFont, modifier = Modifier.weight(1f, fill = false))
            }
            Text(Tr.t(if (serenade) "ui.game.serenade.ask" else "ui.game.heart.ask", "rule" to ruleName(if (serenade) "Horn of Luxuria" else "Black Heart"), "what" to RollText.title(p.what), "dice" to p.dice, "sin" to p.sin), color = P.bone)
            Box(Modifier.fillMaxWidth().panel(false).choice { if (!stale()) s.castBlackHeart(true) }.padding(14.dp)) {
                Column {
                    Text(if (serenade) Tr.t("ui.game.serenade.yes") else Tr.t("ui.game.heart.yes", "rule" to ruleName("Black Heart")), color = P.bone, fontWeight = FontWeight.Bold)
                    Text(Tr.t("ui.game.chance", "dice" to (p.dice + 1), "chance" to pct(p.chances[1])), color = P.ash, fontSize = 12.sp)
                }
            }
            Box(Modifier.fillMaxWidth().panel(false).choice { if (!stale()) s.castBlackHeart(false) }.padding(14.dp)) {
                Column {
                    Text(Tr.t("ui.game.heart.no"), color = P.bone, fontWeight = FontWeight.Bold)
                    Text(Tr.t("ui.game.chance", "dice" to p.dice, "chance" to pct(p.chances[0])), color = P.ash, fontSize = 12.sp)
                }
            }
        }
        is Prompt.CastBloodMagic -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val m = view.model(p.model.id); val t = view.model(p.target.id)
            Text(ruleName("Blood Magic").uppercase(), color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (m != null) TokenBadge(m.glyph.toString(), m.mine, 28.dp)
                Text(m?.name ?: "", color = P.bone, fontWeight = FontWeight.Bold, fontFamily = serifFont, modifier = Modifier.weight(1f, fill = false))
            }
            Text(Tr.t("ui.game.bloodmagic.ask", "target" to (t?.name ?: p.target.def.name), "rule" to ruleName("Blood Magic"), "sin" to p.sin), color = P.bone)
            Box(Modifier.fillMaxWidth().panel(false).choice { if (!stale()) s.castBloodMagic(true) }.padding(14.dp)) {
                Column {
                    Text(Tr.t("ui.game.bloodmagic.yes", "rule" to ruleName("Blood Magic")), color = P.bone, fontWeight = FontWeight.Bold)
                    Text(Tr.t("ui.game.bloodmagic.chance", "dice" to (p.dice + 1), "down" to pct(p.chances[2]), "out" to pct(p.chances[3])), color = P.ash, fontSize = 12.sp)
                }
            }
            Box(Modifier.fillMaxWidth().panel(false).choice { if (!stale()) s.castBloodMagic(false) }.padding(14.dp)) {
                Column {
                    Text(Tr.t("ui.game.bloodmagic.no"), color = P.bone, fontWeight = FontWeight.Bold)
                    Text(Tr.t("ui.game.bloodmagic.chance", "dice" to p.dice, "down" to pct(p.chances[0]), "out" to pct(p.chances[1])), color = P.ash, fontSize = 12.sp)
                }
            }
        }
        is Prompt.MortalSuffering -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val m = view.model(p.by.id); val t = view.model(p.target.id)
            Text(p.rule.uppercase(), color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (m != null) TokenBadge(m.glyph.toString(), m.mine, 28.dp)
                Text(m?.name ?: "", color = P.bone, fontWeight = FontWeight.Bold, fontFamily = serifFont, modifier = Modifier.weight(1f, fill = false))
            }
            Text(Tr.t("ui.game.suffering.ask", "model" to (m?.name ?: Tr.t("ui.who.yourCap")), "target" to (t?.name ?: Tr.t("ui.who.enemy")), "sin" to p.sin), color = P.bone)
            Box(Modifier.fillMaxWidth().panel(false).choice { if (!stale()) s.mortalSuffering(false) }.padding(14.dp)) {
                Column {
                    Text(Tr.t("ui.game.bloodOn", "target" to (t?.name ?: Tr.t("ui.who.enemy"))), color = P.bone, fontWeight = FontWeight.Bold)
                    Text(Tr.t("ui.game.suffering.bloodSub"), color = P.ash, fontSize = 12.sp)
                }
            }
            Box(Modifier.fillMaxWidth().panel(false).choice { if (!stale()) s.mortalSuffering(true) }.padding(14.dp)) {
                Column {
                    Text(Tr.t("ui.game.suffering.sin", "model" to (m?.name ?: Tr.t("ui.who.my"))), color = P.bone, fontWeight = FontWeight.Bold)
                    Text(Tr.t("ui.game.suffering.sinSub"), color = P.ash, fontSize = 12.sp)
                }
            }
            Text(Tr.t("ui.game.stopAskingSaved"), color = P.ash, fontSize = 12.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.panel(false).choice { if (!stale()) { s.sufferingMode = tc.engine.play.SufferingMode.BLOOD; s.mortalSuffering(false) } }.padding(horizontal = 12.dp, vertical = 8.dp)) { Text(Tr.t("ui.game.alwaysBlood"), color = P.bone, fontSize = 12.sp) }
                Box(Modifier.panel(false).choice { if (!stale()) { s.sufferingMode = tc.engine.play.SufferingMode.SIN; s.mortalSuffering(true) } }.padding(horizontal = 12.dp, vertical = 8.dp)) { Text(Tr.t("ui.game.alwaysSin"), color = P.bone, fontSize = 12.sp) }
            }
        }
        is Prompt.Perversion -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val t = view.model(p.target.id); val by = p.by?.let { view.model(it.id) }
            Text(ruleName("Perversion of God's Laws").uppercase(), color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (t != null) TokenBadge(t.glyph.toString(), t.mine, 28.dp)
                Text(t?.name ?: "", color = P.bone, fontWeight = FontWeight.Bold, fontFamily = serifFont, modifier = Modifier.weight(1f, fill = false))
            }
            Text(Tr.t(if (by != null) "ui.game.perversion.askBy" else "ui.game.perversion.ask", "target" to (t?.name ?: Tr.t("ui.who.enemy")), "by" to by?.name, "sin" to sinMarkers(p.sin), "blood" to bloodMarkers(p.blood)), color = P.bone)
            Box(Modifier.fillMaxWidth().panel(false).choice { if (!stale()) s.perversion(false) }.padding(14.dp)) {
                Column {
                    Text(Tr.t("ui.game.bloodOn", "target" to (t?.name ?: Tr.t("ui.who.enemy"))), color = P.bone, fontWeight = FontWeight.Bold)
                    Text(Tr.t("ui.game.perversion.bloodSub"), color = P.ash, fontSize = 12.sp)
                }
            }
            Box(Modifier.fillMaxWidth().panel(false).choice { if (!stale()) s.perversion(true) }.padding(14.dp)) {
                Column {
                    Text(Tr.t("ui.game.perversion.sin", "target" to (t?.name ?: Tr.t("ui.who.enemy"))), color = P.bone, fontWeight = FontWeight.Bold)
                    Text(Tr.t("ui.game.perversion.sinSub"), color = P.ash, fontSize = 12.sp)
                }
            }
            Text(Tr.t("ui.game.stopAsking"), color = P.ash, fontSize = 12.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.panel(false).choice { if (!stale()) { s.perversionMode = tc.engine.play.SufferingMode.BLOOD; s.perversion(false) } }.padding(horizontal = 12.dp, vertical = 8.dp)) { Text(Tr.t("ui.game.alwaysBlood"), color = P.bone, fontSize = 12.sp) }
                Box(Modifier.panel(false).choice { if (!stale()) { s.perversionMode = tc.engine.play.SufferingMode.SIN; s.perversion(true) } }.padding(horizontal = 12.dp, vertical = 8.dp)) { Text(Tr.t("ui.game.alwaysRemoveSin"), color = P.bone, fontSize = 12.sp) }
            }
        }
        is Prompt.ScourgeChoice -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val t = view.model(p.target.id); val a = view.model(p.attacker.id)
            Text(ruleName("Naamahrite Scourge").uppercase(), color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (t != null) TokenBadge(t.glyph.toString(), t.mine, 28.dp)
                Text(t?.name ?: "", color = P.bone, fontWeight = FontWeight.Bold, fontFamily = serifFont, modifier = Modifier.weight(1f, fill = false))
            }
            Text(Tr.t("ui.game.scourge.ask", "attacker" to (a?.name ?: Tr.t("ui.who.attackerCap")), "target" to (t?.name ?: Tr.t("ui.who.your")), "armour" to p.armour), color = P.bone)
            Box(Modifier.fillMaxWidth().panel(false).choice { if (!stale()) s.scourge(true) }.padding(14.dp)) {
                Column {
                    Text(Tr.t("ui.game.scourge.yes"), color = P.bone, fontWeight = FontWeight.Bold)
                    Text(Tr.t("ui.game.scourge.yesSub"), color = P.ash, fontSize = 12.sp)
                }
            }
            Box(Modifier.fillMaxWidth().panel(false).choice { if (!stale()) s.scourge(false) }.padding(14.dp)) {
                Column {
                    Text(Tr.t("ui.game.refuse"), color = P.bone, fontWeight = FontWeight.Bold)
                    Text(Tr.t("ui.game.scourge.noSub", "attacker" to (a?.name ?: Tr.t("ui.who.attacker"))), color = P.ash, fontSize = 12.sp)
                }
            }
        }
        is Prompt.TemptFate -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val t = view.model(p.target.id); val c = view.model(p.caster.id)
            Text(ruleName("Tempt Fate").uppercase(), color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (t != null) TokenBadge(t.glyph.toString(), t.mine, 28.dp)
                Text(t?.name ?: "", color = P.bone, fontWeight = FontWeight.Bold, fontFamily = serifFont, modifier = Modifier.weight(1f, fill = false))
            }
            Text(Tr.t("ui.game.fate.ask", "roller" to (c?.name ?: Tr.t("ui.who.enemyCap")), "target" to (t?.name ?: Tr.t("ui.who.your"))), color = P.bone)
            for ((bet, label, sub) in listOf(Triple(-1, Tr.t("ui.game.fate.less"), Tr.t("ui.game.fate.15")), Triple(1, Tr.t("ui.game.fate.more"), Tr.t("ui.game.fate.15")), Triple(0, Tr.t("ui.game.fate.exact"), Tr.t("ui.game.fate.6")))) {
                Box(Modifier.fillMaxWidth().panel(false).choice { if (!stale()) s.temptFate(bet) }.padding(14.dp)) {
                    Column {
                        Text(label, color = P.bone, fontWeight = FontWeight.Bold)
                        Text(sub, color = P.ash, fontSize = 12.sp)
                    }
                }
            }
        }
        else -> {}
    }
}

/** Tiny holders for state that the body and the footer share. */
internal object InjuryDraft { var extra by mutableStateOf(0); var bloodbath by mutableStateOf(false) }

@Composable
private fun ModePills(move: String, dashLeft: String, dashed: Boolean, p: Prompt.PickAction, dashOn: Boolean, setDash: (Boolean) -> Unit) {
    val canDash = p.dashCells.isNotEmpty()
    val canMove = p.moveCells.isNotEmpty()
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        @Composable
        fun chip(text: String, selected: Boolean, color: Color, enabled: Boolean, onClick: () -> Unit, modifier: Modifier) {
            val shape = RoundedCornerShape(4.dp)
            Box(
                modifier.heightIn(min = 40.dp).clip(shape).background(if (selected) color.copy(alpha = 0.22f) else P.slate, shape)
                    .border(1.dp, if (selected) color else P.hair, shape).clickable(enabled = enabled, onClick = onClick).padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center,
            ) { Text(text, color = if (!enabled) P.muted else if (selected) color else P.ash, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.04.em, maxLines = 1) }
        }
        chip("👣 $move\"", canMove && !dashOn, P.blue, canMove, { setDash(false) }, Modifier.weight(1f))
        chip(if (dashed) "⚡ $dashLeft\"" else "⚡ 🎲 $dashLeft\"", dashOn, P.amber, canDash, { setDash(true) }, Modifier.weight(1.2f))
    }
}

@Composable
internal fun Footer(
    s: tc.engine.play.GameDriver, prompt: Prompt, view: ViewState, dashOn: Boolean,
    armed: Action?, setArmed: (Action?) -> Unit, tapNote: String, onExit: () -> Unit, stale: () -> Boolean, previewId: Int? = null, onRestart: () -> Unit = {}, placing: Boolean = false,
) {
    Column(Modifier.fillMaxWidth().background(P.iron)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(P.hair))
        val (text, color) = when (prompt) {
            Prompt.Starting -> Tr.t("ui.foot.starting") to P.ash
            Prompt.Watching -> Tr.t("ui.foot.watching") to P.crimson
            is Prompt.Deploy -> Tr.t("ui.foot.deploy") to P.moss
            is Prompt.PickModel -> (if (previewId != null) "👁" else "") to P.ash
            is Prompt.PickAction -> "" to P.ash
            is Prompt.SpendOnAttack -> Tr.t("ui.foot.attack") to P.ash
            is Prompt.SpendOnTest -> Tr.t("ui.foot.test") to P.ash
            is Prompt.SpendOnInjury -> Tr.t("ui.foot.injury") to P.ash
            is Prompt.SpendBlessingOnRoll -> Tr.t("ui.foot.bless") to P.ash
            is Prompt.SpendBlessingOnInjury -> Tr.t("ui.foot.bless") to P.ash
            is Prompt.CastBlackHeart -> Tr.t("ui.foot.heart", "rule" to ruleName("Black Heart")) to P.ash
            is Prompt.CastBloodMagic -> Tr.t("ui.foot.bloodmagic", "rule" to ruleName("Blood Magic")) to P.ash
            is Prompt.MortalSuffering -> Tr.t("ui.foot.suffering") to P.ash
            is Prompt.Perversion -> Tr.t("ui.foot.perversion") to P.ash
            is Prompt.FillPockets -> Tr.t("ui.foot.pockets", "gain" to prompt.gain) to P.ash
            is Prompt.ScourgeChoice -> Tr.t("ui.foot.scourge") to P.ash
            is Prompt.TemptFate -> Tr.t("ui.foot.fate") to P.ash
            is Prompt.PettyNoble -> Tr.t("ui.foot.noble", "rule" to ruleName("Petty Noble"), "model" to modelName("Hell Knight")) to P.ash
            is Prompt.FavourOfTheLord -> Tr.t("ui.foot.favour", "rule" to ruleName("Favour of the Lord")) to P.ash
            is Prompt.MeatShield -> Tr.t("ui.foot.shield", "rule" to prompt.rule, "name" to prompt.wretched.def.name) to P.ash
            is Prompt.BlessedIcon -> Tr.t("ui.foot.icon", "rule" to ruleName(prompt.item)) to P.ash
            is Prompt.MercurialBlade -> Tr.t("ui.foot.mercurial", "rule" to ruleName("Mercurial Blade")) to P.ash
            is Prompt.TaediumOperandi -> Tr.t("ui.foot.taedium", "rule" to ruleName("Taedium Operandi")) to P.ash
            is Prompt.MorpheanMind -> Tr.t("ui.foot.morphean", "rule" to ruleName("Morphean Mind")) to P.ash
            is Prompt.Unsummon -> Tr.t("ui.foot.rope", "rule" to ruleName("Iscariot's Rope")) to P.ash
            is Prompt.BreakOnWheel -> Tr.t("ui.foot.wheel", "rule" to ruleName("Broken on the Wheel")) to P.ash
            is Prompt.PainEngine -> Tr.t("ui.foot.pain", "model" to modelName("Wretched")) to P.ash
            is Prompt.RapidRedeploy -> Tr.t("ui.foot.redeploy", "rule" to ruleName("Rapid Redeployment")) to P.ash
            is Prompt.EvadeChoice -> Tr.t("ui.foot.evade") to P.amber
            is Prompt.PuppetMove -> Tr.t("ui.foot.puppet") to P.moss
            is Prompt.SarcophagusMine -> Tr.t("ui.foot.mine", "what" to prompt.what) to P.amber
            is Prompt.SelfSacrifice -> Tr.t("ui.foot.sacrifice", "rule" to ruleName("Self Sacrifice")) to P.amber
            is Prompt.LeaveMine -> Tr.t("ui.foot.leaveMine", "rule" to ruleName("Infernal Mine")) to P.amber
            is Prompt.DefuseMine -> Tr.t("ui.foot.defuseMine", "rule" to ruleName("Defuse Mine")) to P.amber
            is Prompt.FaithfulFollowers -> (if ("faithful-followers" in prompt.monk.def.abilities) Tr.t("ui.foot.monk", "rule" to ruleName("Faithful Followers"), "model" to prompt.monk.def.name) else Tr.t("ui.foot.fireteam")) to P.ash
            is Prompt.Choose -> Tr.t("ui.foot.choose", "title" to prompt.card.title) to P.ash
            is Prompt.PickForce -> Tr.t("ui.foot.choose", "title" to Tr.t("ui.campaign.force")) to P.ash
            is Prompt.ChooseCell -> Tr.t("ui.foot.chooseCell", "title" to prompt.card.title) to (if (prompt.card.spellMove) P.grape else P.moss)
            is Prompt.BloodFrenzy -> Tr.t("ui.foot.frenzy", "rule" to ruleName("Blood Frenzy")) to P.ash
            is Prompt.RainingBloodTargets -> Tr.t("ui.foot.rain", "rule" to ruleName("Raining Blood")) to P.ash
            is Prompt.RendDice -> Tr.t("ui.foot.rend", "rule" to ruleName("Rend the World")) to P.ash
            is Prompt.MarkerTakes -> Tr.t("ui.foot.takeMarkers", "rule" to theftSpellRule(prompt.spell)) to P.ash
            is Prompt.EvadeWhere -> Tr.t("ui.foot.evadeTo") to P.moss
            is Prompt.DeployAltar -> Tr.t("ui.foot.altar") to P.moss
            is Prompt.WrackWithPain -> Tr.t("ui.foot.wrack", "rule" to ruleName("Wrack with Pain")) to P.ash
            is Prompt.ChargeWrap -> Tr.t("ui.foot.wrap") to P.moss
            is Prompt.PaySin -> Tr.t(if (paysInBlood(prompt.caster)) "ui.foot.payBlood" else "ui.foot.paySin") to P.gold
            is Prompt.GoFirst -> Tr.t("ui.foot.first") to P.gold
            is Prompt.StrayShot -> Tr.t("ui.foot.stray") to P.amber
            is Prompt.AutomaticTarget -> Tr.t("ui.foot.auto") to P.gold
            is Prompt.SoundRetreat -> Tr.t("ui.foot.morale") to P.amber
            is Prompt.GameOver -> Tr.t("ui.foot.over") to P.gold
            is Prompt.Failed -> Tr.t("ui.foot.failed") to P.crimson
        }
        if (text.isNotEmpty() || tapNote.isNotEmpty()) Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (color == P.amber) Pill("!", P.amber, filled = true)
            Text(if (tapNote.isNotEmpty() && prompt !is Prompt.GameOver) tapNote else text, color = if (tapNote.isNotEmpty()) P.crimson else color, fontSize = 12.sp, maxLines = 2, modifier = Modifier.weight(1f))
        }
        val m = Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, bottom = 10.dp)
        when (prompt) {
            is Prompt.PickAction -> {} // the action list carries its own confirm buttons
            is Prompt.Deploy -> TacticalButton(if (prompt.redeploy) Tr.t("ui.game.keepRest") else Tr.t("ui.game.deployRest"), { if (!stale()) s.deployRest() }, m, filled = false, enabled = !placing)
            is Prompt.SpendOnInjury -> TacticalButton(Tr.t("ui.game.injury.do"), {
                if (!stale()) s.spendOnInjury(tc.engine.sim.InjurySpend(InjuryDraft.extra, InjuryDraft.bloodbath))
                InjuryDraft.extra = 0; InjuryDraft.bloodbath = false
            }, m)
            is Prompt.GameOver, is Prompt.Failed -> Row(m, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val online = LocalOnline.current
                if (online != null) RematchButton(online, Modifier.weight(1f)) else if (Holder.campaignGame == null) TacticalButton(Tr.t("ui.game.over.restart"), onRestart, Modifier.weight(1f), filled = false)
                TacticalButton(if (online != null) Tr.t("ui.online.leave") else if (Holder.campaignGame != null) Tr.t("ui.campaign.back") else if (Holder.lastWasQuick) Tr.t("ui.game.over.quick") else Tr.t("ui.game.over.new"), onExit, Modifier.weight(1f))
            }
            else -> {}
        }
    }
}

// ---------------------------------------------------------------- log and units tabs

private fun styledLine(line: String, view: ViewState): AnnotatedString = buildAnnotatedString {
    for (s in LogText.spans(line) { id -> view.models.firstOrNull { it.id == id }?.name }) {
        if (s.model == null) append(s.text)
        else withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = if (view.models.firstOrNull { it.id == s.model }?.mine == true) Color(0xFF7FB2DD) else Color(0xFFE07A7A))) { append(s.text) }
    }
}

@Composable
internal fun LogBody(view: ViewState) {
    EventLog(view, Modifier.fillMaxSize(), newestLast = true)
}

@Composable
private fun EventLog(view: ViewState, modifier: Modifier, newestLast: Boolean) {
    val lines = remember(view.log, newestLast) { if (newestLast) view.log else view.log.reversed() }
    val state = rememberLazyListState()
    LaunchedEffect(lines.size) { if (newestLast && lines.isNotEmpty()) state.animateScrollToItem(lines.size - 1) }
    LazyColumn(modifier, state = state, contentPadding = PaddingValues(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        items(lines.size) { i ->
            val line = lines[i]
            if (LogText.kind(line) == LogText.Kind.HEADING) {
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.width(10.dp).height(1.dp).background(P.brass))
                    Text(LogText.heading(line).uppercase(), color = P.brass, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
                    Box(Modifier.weight(1f).height(1.dp).background(P.brass.copy(alpha = 0.5f)))
                }
            } else {
                Text(styledLine(line, view), color = if (LogText.kind(line) == LogText.Kind.DETAIL) P.ash else P.bone, fontSize = 12.sp)
            }
        }
    }
}

@Composable
internal fun UnitsBody(view: ViewState, sel: Int?, setSel: (Int?) -> Unit) {
    val sorted = remember(view.models) { view.models.sortedWith(compareByDescending<ModelView> { it.mine }.thenBy { it.id }) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(sorted, key = { it.id }) { m ->
            Row(
                Modifier.fillMaxWidth().panel(m.id == sel).choice { setSel(if (m.id == sel) null else m.id) }.padding(10.dp).heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                TokenBadge(m.glyph.toString(), m.mine, 30.dp, dim = !m.alive || m.down || m.activated)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(m.name, color = if (m.alive) P.bone else P.muted, fontWeight = FontWeight.Bold, fontFamily = serifFont, maxLines = 1)
                    Text(Tr.t("ui.game.unitCost", "cost" to m.cost, "move" to m.move), color = P.ash, fontSize = 11.sp)
                }
            }
            // the tapped unit opens its sheet, where its state and markers are (APP-27; in portrait this is the only unit sheet)
            if (m.id == sel) UnitSheet(m, Modifier.padding(top = 4.dp), act = view.active.takeIf { m.id == view.activeId })
        }
    }
}

/** What a unit has done so far, newest first, each with the Turn (round) it happened in. */
@Composable
private fun ActionHistory(id: Int, view: ViewState) {
    val mine = remember(view.history, id) { view.history.filter { it.actor == id }.asReversed() }
    Column(Modifier.fillMaxWidth().panel(false).padding(8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(Tr.t("ui.game.actions"), color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
        if (mine.isEmpty()) Text("—", color = P.muted, fontSize = 11.sp)
        mine.forEach { h ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("T${h.turn}", color = P.gold, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(26.dp))
                Text(h.text, color = P.bone, fontSize = 11.sp, modifier = Modifier.weight(1f))
            }
        }
    }
}

private fun dice(n: Int?): String = if (n == null) "–" else if (n > 0) "+$n" else "$n"

/** A model's Movement, Ranged, Melee and Armour in one line (APP-197's small panel). */
@Composable
internal fun StatRow(m: ModelView) = Row(Modifier.fillMaxWidth().testTag("unit.stats"), horizontalArrangement = Arrangement.SpaceBetween) { Stats(m) }

/** APP-254: the same in two columns, for the low panel in landscape. */
@Composable
internal fun StatGrid(m: ModelView, modifier: Modifier = Modifier) = Row(modifier.testTag("unit.stats"), horizontalArrangement = Arrangement.SpaceBetween) {
    Column { Stat("👣", "${m.move}\""); Stat("⚔", dice(m.meleeDice)) }
    Column { Stat("🏹", dice(m.ranged)); Stat("🛡", "${m.armour}") }
}

@Composable
private fun Stats(m: ModelView) {
    Stat("👣", "${m.move}\"")
    Stat("🏹", dice(m.ranged))
    Stat("⚔", dice(m.meleeDice))
    Stat("🛡", "${m.armour}")
}

/** APP-196: one height for the stats and the marks beside them, whatever the emoji font's own: the landscape sheet has no room for its air. */
private fun Modifier.statLine(): Modifier = height(18.dp).wrapContentHeight(unbounded = true)

/** APP-196: a state or a mark of this Activation as an icon, with its words for a screen reader. */
@Composable
private fun Mark(icon: String, words: String, color: Color) = Text(icon, color = color, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.statLine().semantics { contentDescription = words })

/** The marks of a model's state (up, Down or Out of Action; Tough, activated, flying) and of its Activation so far ([act]). */
@Composable
private fun StateMarks(m: ModelView, act: tc.engine.play.ActiveInfo?) {
    when {
        !m.alive -> Mark("☠", "☠", P.crimson)
        m.down -> Mark("⤓", Tr.t("ui.sheet.down"), P.amber)
        else -> Mark("♥", "♥", P.moss)
    }
    // APP-43 E3: markers and other effects have chips of their own; a spent TOUGH is one of them
    if (m.tough && !m.toughUsed) Mark("✚", "TOUGH", P.moss)
    if (m.flying) Mark("🦅", Tr.t("ui.sheet.flying"), P.blue)
    if (m.activated) Mark("✓", Tr.t("ui.sheet.acted"), P.ash)
    // this Activation so far (APP-27): what it did, ticked so it does not read as a stat
    if (act != null) {
        if (act.standingUp) Mark("▲", Tr.t("ui.sheet.stood"), P.amber)
        if (act.moved) Mark("👣✓", Tr.t("ui.sheet.moved"), P.ash)
        if (act.dashed) Mark("⚡✓", Tr.t("ui.sheet.dashed"), P.amber)
        if (act.shot) Mark("🏹✓", Tr.t("ui.sheet.shot"), P.ash)
        if (act.fought) Mark("⚔✓", Tr.t("ui.sheet.fought"), P.ash)
    }
}

/** APP-196: a weapon ([range] in inches, null: melee) or a piece of equipment as a panel lists it; [id] opens its card (null: it has none). */
internal data class KitLine(val icon: String, val name: String, val range: Int?, val id: String?)

/** APP-196: a model's weapons, then its equipment. */
internal fun kitLines(m: ModelView): List<KitLine> {
    val ranges = m.weaponInfo.toMap()
    fun weapon(name: String, range: Int?, id: String?) = KitLine(if (range == null) "⚔" else "🏹", name, range, id)
    return (if (m.weaponRefs.isNotEmpty()) m.weaponRefs.map { weapon(it.name, ranges[it.name], it.id) } else m.weaponInfo.map { (n, r) -> weapon(n, r, null) }) +
        m.gearRefs.map { KitLine("🎒", it.name, null, it.id) }
}

/** APP-196: the narrowest column of the weapons and equipment, and the gap between two. */
private val KIT_COLUMN = 150.dp
private val KIT_GAP = 8.dp

/** APP-196: how many columns the weapons and equipment take in [width]: two where each gets at least [KIT_COLUMN], else one. */
internal fun kitColumns(width: Dp): Int = if (width >= KIT_COLUMN * 2 + KIT_GAP) 2 else 1

/** APP-196: weapons and equipment as one block. With [onInfo] a tap on a line opens its card; without it (APP-197's small panel) the lines are only read, and lower. */
@Composable
internal fun KitBlock(m: ModelView, onInfo: ((String) -> Unit)? = null) {
    val lines = kitLines(m)
    if (lines.isEmpty()) return
    BoxWithConstraints(Modifier.fillMaxWidth().testTag("unit.kit")) {
        val columns = kitColumns(maxWidth)
        Column(verticalArrangement = Arrangement.spacedBy(if (onInfo == null) 2.dp else 0.dp)) {
            lines.chunked(columns).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(KIT_GAP)) {
                    row.forEach { l -> Box(Modifier.weight(1f)) { KitRow(l, onInfo) } }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun KitRow(l: KitLine, onInfo: ((String) -> Unit)?) {
    val id = l.id.takeIf { onInfo != null }
    val line: @Composable () -> Unit = {
        Row(
            Modifier.fillMaxWidth().then(if (onInfo == null) Modifier else Modifier.heightIn(min = 32.dp)).then(if (id != null) Modifier.clickable(role = Role.Button) { onInfo!!(id) } else Modifier).testTag("unit.kit.line"),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(l.icon, color = P.bone, fontSize = 11.sp, lineHeight = 13.sp)
            Text(l.name, color = P.bone, fontSize = 11.sp, lineHeight = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            if (l.range != null) Text("${l.range}\"", color = P.ash, fontSize = 11.sp, lineHeight = 13.sp, maxLines = 1)
        }
    }
    if (id != null) HoverCard({ ItemRows(Holder.data, id) }, Modifier.fillMaxWidth()) { line() } else line()
}

/** What is open on a unit's sheet: one effect's or ability's text at a time ([key]), and the card of a piece of its kit ([item]). */
internal class SheetOpen {
    var key by mutableStateOf<String?>(null)
    var item by mutableStateOf<String?>(null)
    fun flip(k: String) { key = if (key == k) null else k }
}

/**
 * Datasheet of a unit: stats, current state and equipment (the PC list, the Classic layout's panels; the full status has the same parts, [UnitHead],
 * [UnitEffects] and [UnitRules], APP-255). APP-196: compact, one row for the name, one for stats and state, the kit in columns, and effects, keywords and abilities as chips.
 */
@Composable
internal fun UnitSheet(m: ModelView, modifier: Modifier = Modifier, act: tc.engine.play.ActiveInfo? = null) {
    val open = remember(m.id) { SheetOpen() }
    Column(modifier.fillMaxWidth().panel(true).padding(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        UnitHead(m, act)
        UnitKit(m, open)
        UnitEffects(m, open)
        UnitRules(m, open)
    }
}

/** The figure, the names, the stats and the state. [full]: the full status, with room for a larger figure (APP-255). */
@Composable
internal fun UnitHead(m: ModelView, act: tc.engine.play.ActiveInfo?, full: Boolean = false) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        // the badge stands at the figure's corner: a narrow sheet has no room for both beside the name
        val figure = if (full) 64.dp else 32.dp
        if (m.alive) Box(Modifier.size(figure + 4.dp, figure)) {
            UnitFigure(m.modelId, figure, Modifier.align(Alignment.CenterEnd), look = m.look, moving = !m.down)
            Box(Modifier.align(Alignment.BottomStart)) { TokenBadge(m.glyph.toString(), m.mine, 18.dp, dim = m.down) }
        } else TokenBadge(m.glyph.toString(), m.mine, 28.dp, dim = true)
        Text(m.name, color = P.bone, fontWeight = FontWeight.Bold, fontFamily = serifFont, fontSize = if (full) 16.sp else 13.sp, lineHeight = if (full) 19.sp else androidx.compose.ui.unit.TextUnit.Unspecified, maxLines = if (full) 3 else 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Text("${m.cost} ◈", color = P.ash, fontSize = 11.sp, maxLines = 1)
    }
    // APP-64: the books' name when another is shown, and the entry's own (BUILDER-8)
    val names = listOfNotNull(m.bookName.takeIf { it.isNotEmpty() && shownName(it) != it }, m.entryName?.takeIf { it != m.name }?.let { "($it)" })
    if (names.isNotEmpty()) Text(names.joinToString(" · "), color = P.ash, fontSize = 11.sp, lineHeight = 13.sp)
    FlowRow(Modifier.fillMaxWidth().testTag("unit.stats"), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) { Stats(m); StateMarks(m, act) }
}

@Composable
internal fun UnitKit(m: ModelView, open: SheetOpen) {
    open.item?.let { ItemInfoDialog(Holder.data, it) { open.item = null } }
    KitBlock(m) { open.item = it }
}

/** APP-43 E3: what is on the model now: icon, name and count; a tap shows how long it lasts, who gives it and the rule. */
@Composable
internal fun UnitEffects(m: ModelView, open: SheetOpen) {
    if (m.effects.isEmpty()) return
    Chips { m.effects.forEach { e -> SheetChip(e.icon, effectColor(e.kind), e.label + if (e.count > 0) " ${e.count}" else "", open.key == "e:${e.id}", e.ruleName, e.text) { open.flip("e:${e.id}") } } }
    m.effects.firstOrNull { open.key == "e:${it.id}" }?.let { e ->
        val note = listOf(e.until.words, e.source).filter { it.isNotEmpty() }.joinToString(" · ")
        OpenText { if (note.isNotEmpty()) Text(note, color = P.ash, fontSize = 10.sp); if (e.text.isNotEmpty()) RuleText(e.ruleName, shownName(e.ruleName) + ": " + e.text); e.src?.let { SourceLink(it, size = 11.sp) } }
    }
}

/** The keywords, the printed abilities (a tap on one opens its rules) and the model's page in its book. */
@Composable
internal fun UnitRules(m: ModelView, open: SheetOpen) {
    if (m.keywords.isNotEmpty()) KeywordChips(m.keywords)
    if (m.abilityInfo.isNotEmpty()) {
        // powers bought from a list of their own (Goetic Powers, Grail Strains, ...) under that list name, as the books print them
        m.abilityInfo.groupBy { it.group }.toList().sortedBy { it.first != null }.forEach { (group, all) ->
            if (group != null) SheetHeading(group.uppercase())
            Chips { all.forEach { a -> SheetChip("✦", P.brass, Names.heading(a.name), open.key == "a:${a.name}", a.name, a.text) { open.flip("a:${a.name}") } } }
            all.firstOrNull { open.key == "a:${it.name}" && it.text.isNotEmpty() }?.let { a -> OpenText { RuleText(a.name, a.text); a.src?.let { SourceLink(it, size = 11.sp) } } }
        }
    } else if (m.abilities.isNotEmpty()) Text("✦ " + m.abilities.joinToString(", "), color = P.ash, fontSize = 11.sp)
    tc.engine.data.BookRefs.model(m.modelId)?.let { SourceLink(it, size = 11.sp) }   // APP-66: the model's entry in its book
}

@Composable
private fun SheetHeading(text: String) = Text(text, color = P.muted, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em, modifier = Modifier.padding(top = 2.dp))

private val CHIP = RoundedCornerShape(4.dp)

@Composable
private fun Chips(content: @Composable () -> Unit) = FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) { content() }

/** APP-196: the text of the open chip, under its chips. */
@Composable
private fun OpenText(content: @Composable () -> Unit) = Column(Modifier.fillMaxWidth().testTag("sheet.text"), verticalArrangement = Arrangement.spacedBy(2.dp)) { content() }

/** APP-196: an effect or ability as a chip: its icon and name; a tap opens its text ([on]) under the chips, and the mouse resting on it shows [text], the rule [english] names. */
@Composable
private fun SheetChip(icon: String, color: Color, label: String, on: Boolean, english: String, text: String, onTap: () -> Unit) {
    val chip: @Composable () -> Unit = {
        Row(
            Modifier.heightIn(min = 32.dp).clip(CHIP).background(if (on) P.gold.copy(alpha = 0.16f) else P.iron, CHIP).border(1.dp, if (on) P.gold else P.hair, CHIP)
                .clickable(role = Role.Button, onClick = onTap).padding(horizontal = 6.dp).testTag("sheet.chip"),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(icon, color = color, fontSize = 12.sp)
            Text(label, color = P.bone, fontSize = 11.sp, lineHeight = 13.sp, modifier = Modifier.weight(1f, fill = false))
        }
    }
    if (text.isNotEmpty() && !on) HoverCard({ RuleText(english, shownName(english) + ": " + text) }) { chip() } else chip()
}

/** An opened rule: its English name in small type first when the player reads another one (APP-64, to find it in the books), then its text. */
@Composable
private fun RuleText(english: String, text: String) {
    if (shownName(english) != english) Text(english, color = P.muted, fontSize = 10.sp)
    Text(text, color = P.ash, fontSize = 11.sp)
}

/** Reach of the previewed unit and a sheet for each enemy it could actually target (shoot, charge or fight), and no one else. */
@Composable
private fun PreviewTargets(pv: tc.engine.play.Preview, view: ViewState) {
    Text(if (pv.engaged) "⚔ ↩" else "👣 ${pv.moveCells.size}   ⚡ +${(pv.dashCells - pv.moveCells).size}", color = P.bone, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    val ids = (pv.shoot.keys + pv.melee + pv.charge).distinct()
    if (ids.isEmpty()) { Text("🎯 –", color = P.ash, fontSize = 12.sp); return }
    Text("🎯 ${ids.size}", color = P.ash, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    ids.forEach { id ->
        val t = view.model(id) ?: return@forEach
        val how = buildList {
            pv.shoot[id]?.let { add("🏹 " + it.joinToString(", ")) }
            if (id in pv.melee) add("⚔")
            if (id in pv.charge) add("⚔→")
        }.joinToString("  ")
        if (how.isNotEmpty()) Text(how, color = P.gold, fontSize = 11.sp)
        UnitSheet(t)
    }
}

@Composable
private fun Stat(icon: String, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(icon, color = P.bone, fontSize = 13.sp, modifier = Modifier.statLine())   // ⚔ is a plain glyph, not an emoji: black without a colour
        Text(value, color = P.bone, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.statLine())
    }
}

/** One row of the ACTION list, also used for the target list under it. */
@Composable
private fun MenuRow(icon: String, label: String, sub: String?, selected: Boolean, trailing: (@Composable () -> Unit)?, danger: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().panel(selected).choice(onClick = onClick).padding(12.dp).heightIn(min = 40.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(icon, color = if (danger) P.crimson else P.bone, fontSize = 18.sp, fontWeight = if (danger) FontWeight.Bold else FontWeight.Normal)
        Column(Modifier.weight(1f)) {
            Text(label, color = if (danger) P.crimson else P.bone, fontSize = 13.sp, fontWeight = if (danger) FontWeight.Bold else FontWeight.Normal)
            if (sub != null) Text(sub, color = P.ash, fontSize = 11.sp)
        }
        trailing?.invoke()
    }
}

private val BLESSING_GOLD = Color(0xFFFFE9A0)

/** Lets the player cast Black Heart ahead of the next Success Roll of the active model. */
@Composable
private fun BlackHeartArm(sin: Int, armed: Boolean, onToggle: () -> Unit) {
    Column(Modifier.fillMaxWidth().panel(armed).choice { onToggle() }.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(if (armed) Tr.t("ui.game.heart.ready", "rule" to ruleName("Black Heart").uppercase()) else "♥ " + ruleName("Black Heart").uppercase(), color = P.brass, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        Text(if (armed) Tr.t("ui.game.heart.armed", "sin" to sin) else Tr.t("ui.game.heart.arm", "sin" to sin), color = P.ash, fontSize = 12.sp)
    }
}

/** Luck of the Devil (Piece of Silver): lets the player have one die of the next roll count as a 6. */
@Composable
private fun SilverArm(n: Int, armed: Boolean, onToggle: () -> Unit) {
    Column(Modifier.fillMaxWidth().panel(armed).choice { onToggle() }.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        val ruleName = tc.engine.i18n.Names.heading("Luck of the Devil")
        Text("⚅ " + ruleName.uppercase() + " ($n)", color = P.brass, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        Text(Tr.t(if (armed) "ui.game.silver.armed" else "ui.game.silver.arm", "n" to n), color = P.ash, fontSize = 12.sp)
    }
}

/** Lets the player set Blessing Markers aside for the next Success Roll of the active model. */
@Composable
private fun BlessingSetAside(markers: Int, chosen: Int, onPick: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth().panel(chosen > 0).padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(Tr.t("ui.game.bless.aside", "markers" to markers), color = BLESSING_GOLD, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        Text(Tr.t("ui.game.bless.asideText"), color = P.ash, fontSize = 12.sp)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (n in 0..markers.coerceAtMost(6)) {
                Box(Modifier.panel(n == chosen).choice { onPick(n) }.padding(horizontal = 14.dp, vertical = 8.dp)) {
                    Text(if (n == 0) Tr.t("ui.game.none") else "+$n", color = P.bone, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- casting: spell, then target, then the resources to spend

/** Spells that are attacks aimed like a ranged attack: their targets are marked on the map and shown with range and the chance to hit. */
private val ATTACK_SPELLS = setOf("burning-inferno", "necrotic-gaze", "light-of-samael", "fools-reward", "hellfire-spit")

internal fun spellName(spell: String): String = when (spell) {
    // SCENARIOS-23: the ACTIONs a scenario gives are no spells of a model
    tc.engine.sim.CLAIM_RELIC -> Tr.t("scene.claim_action")
    tc.engine.sim.DESTROY_CACHE -> Tr.t("scene.destroy_action")
    tc.engine.sim.UNLOCK_WAGON -> Tr.t("scene.unlock_action")
    tc.engine.sim.CARRY_CRATE -> Tr.t("scene.carry_action")
    tc.engine.sim.DESTROY_CRATE -> Tr.t("scene.destroy_crate_action")
    tc.engine.sim.DRAW_SUPPLIES -> Tr.t("scene.draw_action")
    tc.engine.sim.DROP_CRATE -> Tr.t("scene.drop_action")
    tc.engine.sim.ESCAPE_CRATE -> Tr.t("scene.escape_action")
    tc.engine.sim.TAKE_SAMPLE -> Tr.t("scene.take_action")
    tc.engine.sim.TRADE_SAMPLES -> Tr.t("scene.trade_action")
    tc.engine.sim.STEAL_SAMPLES -> Tr.t("scene.steal_action")
    tc.engine.sim.SECURE_SAMPLES -> Tr.t("scene.secure_action")
    tc.engine.sim.EXPLODE_CLOUD -> Tr.t("scene.explode_action")
    tc.engine.sim.PLACE_CHARGE -> Tr.t("scene.place_action")
    tc.engine.sim.DETONATE_CHARGE -> Tr.t("scene.detonate_action")
    else -> (Holder.data.rules[spell]?.name ?: spell.split('-').joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }).substringBefore(" (")
}

/** SCENARIOS-23: over the models to deploy: how many places are left, or how many reinforcements still arrive this Turn; null without a limit. */
internal fun deployLimit(p: Prompt.Deploy): String? =
    if (p.arriving > 0) Tr.t("ui.game.deploy.arriving", "n" to p.arriving) else if (p.places >= 0 && !p.redeploy) Tr.t("ui.game.deploy.places", "n" to p.places) else null

/** The Classic layout's list for a cast: the spell, then its target, then its cost (the tactical HUD picks the target first, [HudTargetRow]). */
@Composable
internal fun CastFlow(
    p: Prompt.PickAction, view: ViewState, armed: Action?, setArmed: (Action?) -> Unit,
    castSpell: String?, setCastSpell: (String?) -> Unit, castTgt: Pair<Int, String>?, setCastTgt: (Pair<Int, String>?) -> Unit,
    stale: () -> Boolean, s: tc.engine.play.GameDriver,
) {
    // APP-152: right after a cast the next prompt is drawn once with the old choice still held; a choice this prompt does not offer is ignored
    val armedCast = (armed as? Action.Cast)?.takeIf { a -> p.casts.any { it.action == a } }
    val spell = armedCast?.spell ?: castSpell
    fun dist(id: Int): Int? = view.model(id)?.pos?.let { q -> maxOf(JMath.abs(q.x - p.active.pos.x), JMath.abs(q.y - p.active.pos.y)) }

    // 1. the spell or special ACTION
    if (spell == null) {
        for ((sp, list) in p.casts.groupBy { it.action.spell }) {
            // a rule of this model the simulator does not play: named, with "not simulated" instead of odds, and it cannot be taken
            if (list.first().notSimulated != null) { MenuRow("✕", list.first().label, Tr.t("ui.game.cast.notSim"), false, null) {}; continue }
            val costs = list.map { it.cost }.distinct().sorted()
            val sub = when {
                costs.all { it == 0 } -> Tr.t("ui.game.cast.free")
                costs.size == 1 -> Tr.t("ui.game.cast.cost", "cost" to spellMarkers(costs[0], p.active))
                else -> Tr.t("ui.game.cast.range", "from" to costs.first(), "to" to costs.last())
            }
            val n = list.map { it.action.targetId to it.action.cmd }.distinct().size
            MenuRow(if (sp in ATTACK_SPELLS) "🔥" else "✦", spellName(sp), sub, false, { if (n > 1) Pill("$n", P.ash); Text("›", color = P.brass, fontSize = 22.sp) }) {
                if (!stale()) { setArmed(null); setCastTgt(null); setCastSpell(sp) }
            }
        }
        return
    }
    val ofSpell = p.casts.filter { it.action.spell == spell }
    val targets = ofSpell.map { it.action.targetId to it.action.cmd }.distinct()
    val attack = spell in ATTACK_SPELLS
    Text(spellName(spell).uppercase(), color = P.gold, fontSize = 12.sp, fontWeight = FontWeight.Bold)

    // 2. the target (skipped when there is only one way to cast it)
    val tgt = armedCast?.let { it.targetId to it.cmd } ?: castTgt?.takeIf { it in targets } ?: targets.singleOrNull()
    if (tgt == null) {
        if (attack) Text(Tr.t("ui.game.cast.pick"), color = P.ash, fontSize = 11.sp)
        for (t in targets) {
            val cheapest = ofSpell.filter { it.action.targetId == t.first && it.action.cmd == t.second }.minByOrNull { it.cost } ?: continue
            val target = t.first.takeIf { it >= 0 }?.let { view.model(it) }
            val d = if (t.first >= 0) dist(t.first) else null
            // the side panel shows no numbers: the odds are on the map and in the calculations window
            val roll = cheapest.test?.let { Tr.t("ui.game.cast.roll") } ?: cheapest.area?.let { Tr.n("ui.game.affected", it.rows.size) }
            val sub = listOfNotNull(if (attack && d != null) Tr.t("ui.game.cast.away", "d" to d) else null, roll).joinToString(" • ").ifEmpty { null }
            MenuRow(if (attack) "🏹" else "✦", cheapest.label, sub, false, { target?.let { TokenBadge(it.glyph.toString(), it.mine, 24.dp, dim = it.down) } }) {
                if (stale()) return@MenuRow
                setCastTgt(t)
                // a spell with a single price needs no question about resources: it is ready to confirm
                val prices = ofSpell.filter { it.action.targetId == t.first && it.action.cmd == t.second }
                if (prices.size == 1) setArmed(prices[0].action)
            }
        }
        return
    }

    // 3. the resources: how many Sin Markers to spend
    val prices = ofSpell.filter { it.action.targetId == tgt.first && it.action.cmd == tgt.second }.sortedBy { it.cost }
    val target = tgt.first.takeIf { it >= 0 }?.let { view.model(it) }
    if (target != null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TokenBadge(target.glyph.toString(), target.mine, 24.dp, dim = target.down)
        Text(prices.firstOrNull()?.label ?: target.name, color = P.bone, fontSize = 12.sp, modifier = Modifier.weight(1f))
    // a label "Spell: what it does" says more than the spell's name; the colon is there in every language (docs/i18n-glossary-es.md)
    } else prices.firstOrNull()?.label?.takeIf { ':' in it || tgt.second.isNotEmpty() }?.let { Text(it, color = P.bone, fontSize = 12.sp) }
    if (prices.size > 1) Text(Tr.t("ui.game.cast.howMany"), color = P.ash, fontSize = 11.sp)
    for (c in prices) {
        val isArmed = armed == c.action
        val title = if (c.cost == 0) Tr.t("ui.game.cast.take") else Tr.t("ui.game.cast.spend", "cost" to spellMarkers(c.cost, p.active))
        val sub = listOfNotNull(if (c.test != null) Tr.t("ui.game.cast.roll") else null, c.stats?.let { Tr.t("ui.game.cast.attack") }, c.area?.let { Tr.n("ui.game.affected", it.rows.size) }).joinToString(" • ").ifEmpty { null }
        MenuRow("✦", title, sub, isArmed, null) {
            if (stale()) return@MenuRow
            if (isArmed) s.act(c.action) else setArmed(c.action)
        }
        if (isArmed) {
            ExplainToggle(c.explain)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                TacticalButton(if (c.cost > 0) ActCat.Cast.verb else Tr.t("ui.game.cast.takeShort"), { if (!stale()) s.act(c.action) }, Modifier.weight(1f))
                TacticalButton("✕", { setArmed(null) }, Modifier.width(56.dp), color = P.crimson, filled = false)
            }
        }
    }
}

/** The shown rule name of a marker-taking spell (RULES-8). */
private fun theftSpellRule(spell: String) = if (spell == "greedy-hearts") ruleName("Greedy Hearts") else ruleName("What is Yours is Mine")

/** The Altar of Torment prompts (kept apart: ActionBody is already at the size limit of a method). */
@Composable
private fun AltarPrompts(s: GameDriver, p: Prompt, view: ViewState, stale: () -> Boolean) {
    if (p is Prompt.PainEngine) Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val c = view.model(p.carrier.id)
            Text(ruleName("Pain Engine").uppercase(), color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
            Text(Tr.t("ui.prompt.pain.text", "item" to ruleName("Altar of Torment"), "rule" to ruleName("Wrack with Pain"), "victim" to modelName("Wretched"), "model" to (c?.name ?: Tr.t("ui.who.aModelCap")), "n" to p.wretched), color = P.bone)
            Box(Modifier.fillMaxWidth().panel(false).choice { if (!stale()) s.painEngine(true) }.padding(14.dp)) {
                Column {
                    Text(Tr.t("ui.prompt.pain.yes", "model" to modelName("Wretched")), color = P.bone, fontWeight = FontWeight.Bold)
                    Text(Tr.t("ui.prompt.pain.yesSub", "model" to modelName("Wretched")), color = P.ash, fontSize = 12.sp)
                }
            }
            Box(Modifier.fillMaxWidth().panel(false).choice { if (!stale()) s.painEngine(false) }.padding(14.dp)) {
                Column {
                    Text(Tr.t("ui.prompt.pain.no"), color = P.bone, fontWeight = FontWeight.Bold)
                    Text(Tr.t("ui.prompt.pain.noSub", "model" to modelName("Wretched")), color = P.ash, fontSize = 12.sp)
                }
            }
        }
    else if (p is Prompt.BreakOnWheel) Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // SIM-22 (Trench Pilgrims p.12, Procession of the Sacred Affliction p.26)
            val sn = view.model(p.shrine.id)?.name ?: shownName(p.shrine.def.name)
            Text(ruleName("Broken on the Wheel").uppercase(), color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
            Text(Tr.t("ui.prompt.wheel.text", "model" to sn), color = P.bone)
            for (o in p.options) {
                val suggested = o.id == p.suggested?.id
                Box(Modifier.fillMaxWidth().panel(suggested).choice { if (!stale()) s.breakOnWheel(o.id) }.padding(14.dp)) {
                    Column {
                        Text(suggested(view.model(o.id)?.name ?: shownName(o.def.name), suggested), color = P.bone, fontWeight = FontWeight.Bold)
                        Text(Tr.t("ui.prompt.ducats", "cost" to s.state.cost(o)), color = P.ash, fontSize = 12.sp)
                    }
                }
            }
            Box(Modifier.fillMaxWidth().panel(p.suggested == null).choice { if (!stale()) s.breakOnWheel(null) }.padding(14.dp)) {
                Text(suggested(Tr.t("ui.prompt.wheel.no"), p.suggested == null), color = P.bone, fontWeight = FontWeight.Bold)
            }
        }
    else if (p is Prompt.RainingBloodTargets) {
            // APP-7 G5: the nearest enemies are picked; tap to change, then confirm
            var picked by remember(p) { mutableStateOf(p.suggested.toSet()) }
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(ruleName("Raining Blood").uppercase(), color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
                Text(Tr.n("ui.prompt.rain.text", p.n, "model" to (view.model(p.caster.id)?.name ?: shownName(p.caster.def.name))), color = P.bone)
                for (c in p.candidates) {
                    val on = c.id in picked
                    val v = view.model(c.id)
                    Row(Modifier.fillMaxWidth().panel(on).choice { picked = if (on) picked - c.id else if (picked.size < p.n) picked + c.id else picked }.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        v?.let { TokenBadge(it.glyph.toString(), it.mine, 18.dp) }
                        Text((if (on) "✓ " else "") + (v?.name ?: shownName(c.def.name)) + (if (c.blood > 0) "  (" + Tr.t("ui.game.bloodPill", "n" to c.blood) + ")" else ""), color = P.bone)
                    }
                }
                val ok = picked.size == p.n
                Box(Modifier.fillMaxWidth().panel(ok).choice { if (ok && !stale()) s.chooseIds(p.candidates.map { it.id }.filter { it in picked }) }.padding(14.dp)) {
                    Text(if (ok) Tr.t("ui.prompt.rain.do") else Tr.t("ui.prompt.rain.more", "n" to (p.n - picked.size)), color = if (ok) P.bone else P.muted, fontWeight = FontWeight.Bold)
                }
            }
        }
    else if (p is Prompt.RendDice) {
            // APP-7 G5: each die goes to a different model the line touches, one to the attacking model; the automatic pairing is the default
            var pick by remember(p) { mutableStateOf(p.suggested) }
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(ruleName("Rend the World").uppercase(), color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
                Text(Tr.t("ui.prompt.rend.text", "model" to (view.model(p.caster.id)?.name ?: shownName(p.caster.def.name))), color = P.bone)
                p.dice.forEachIndexed { i, d ->
                    Text("D6 = $d", color = P.ash, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (c in p.candidates) {
                            val on = pick[i] == c.id
                            Box(Modifier.panel(on).choice {
                                // taking a model from another die swaps the two dice
                                val j = pick.indexOf(c.id)
                                pick = pick.toMutableList().also { l -> if (j >= 0) l[j] = l[i]; l[i] = c.id }
                            }.padding(horizontal = 10.dp, vertical = 8.dp)) {
                                Text((view.model(c.id)?.name ?: c.def.name).let { if (c.id == p.caster.id) Tr.t("ui.prompt.caster", "model" to it) else it }, color = P.bone, fontSize = 12.sp)
                            }
                        }
                    }
                }
                val ok = p.caster.id in pick && pick.distinct().size == pick.size
                Box(Modifier.fillMaxWidth().panel(ok).choice { if (ok && !stale()) s.chooseIds(pick) }.padding(14.dp)) {
                    Text(if (ok) Tr.t("ui.prompt.rend.do") else Tr.t("ui.prompt.rend.must"), color = if (ok) P.bone else P.muted, fontWeight = FontWeight.Bold)
                }
            }
        }
    else if (p is Prompt.MarkerTakes) {
            // RULES-8 (Court p.21, p.29): the automatic pick is filled in; - and + per model and kind of marker, at most the limit in all, then confirm
            var pick by remember(p) { mutableStateOf(p.suggested.associate { (it.modelId to it.kind) to it.n }) }
            val total = pick.values.sum()
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(theftSpellRule(p.spell).uppercase(), color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
                Text(Tr.t("ui.prompt.take.text", "model" to (view.model(p.caster.id)?.name ?: shownName(p.caster.def.name)), "n" to p.limit), color = P.bone)
                for (c in p.candidates) {
                    val v = view.model(c.id)
                    Column(Modifier.fillMaxWidth().panel(p.available.any { a -> a.modelId == c.id && (pick[c.id to a.kind] ?: 0) > 0 }).padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            v?.let { TokenBadge(it.glyph.toString(), it.mine, 18.dp) }
                            Text(v?.name ?: shownName(c.def.name), color = P.bone, fontWeight = FontWeight.Bold)
                        }
                        for (a in p.available.filter { it.modelId == c.id }) {
                            val key = c.id to a.kind
                            val n = pick[key] ?: 0
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(a.kind.kindName(), color = P.ash, fontSize = 12.sp, modifier = Modifier.weight(1f))
                                TacticalButton("\u2212", { if (n > 0) pick = pick + (key to n - 1) }, Modifier.width(48.dp), filled = false)
                                Text("$n / ${a.n}", color = P.bone, fontSize = 12.sp)
                                TacticalButton("+", { if (n < a.n && total < p.limit) pick = pick + (key to n + 1) }, Modifier.width(48.dp), filled = false)
                            }
                        }
                    }
                }
                Text(Tr.t("ui.prompt.take.count", "n" to total, "limit" to p.limit), color = P.ash, fontSize = 12.sp)
                val takes = p.available.mapNotNull { a -> pick[a.modelId to a.kind]?.takeIf { it > 0 }?.let { MarkerTake(a.modelId, a.kind, it) } }
                Box(Modifier.fillMaxWidth().panel(true).choice { if (!stale()) s.markerTakes(takes) }.padding(14.dp)) {
                    Text(if (takes.isEmpty()) Tr.t("ui.prompt.take.none") else Tr.t("ui.prompt.take.do"), color = P.bone, fontWeight = FontWeight.Bold)
                }
            }
        }
    else if (p is Prompt.EvadeChoice) Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val tn = view.model(p.target.id)?.name ?: p.target.def.name
            val cn = view.model(p.charger.id)?.name ?: p.charger.def.name
            Text("SKIRMISHER", color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
            Text(Tr.t("ui.prompt.evade.text", "charger" to cn, "target" to tn), color = P.bone)
            Text(Tr.t("ui.prompt.evade.odds", "stay" to pct(p.stay), "evade" to pct(p.evade)), color = P.ash, fontSize = 12.sp)
            Box(Modifier.fillMaxWidth().panel(p.suggested).choice { if (!stale()) s.evade(true) }.padding(14.dp)) { Text(suggested(Tr.t("ui.prompt.evade.yes"), p.suggested), color = P.bone, fontWeight = FontWeight.Bold) }
            Box(Modifier.fillMaxWidth().panel(!p.suggested).choice { if (!stale()) s.evade(false) }.padding(14.dp)) { Text(suggested(Tr.t("ui.prompt.evade.no"), !p.suggested), color = P.bone, fontWeight = FontWeight.Bold) }
        }
    else if (p is Prompt.PuppetMove) Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // SIM-15 (Heretic Legions p.8, Heretic Naval Raiders p.22)
            val tn = view.model(p.target.id)?.name ?: p.target.def.name
            val command = p.what == tc.engine.play.HEGEMONS_WILL || p.what == tc.engine.play.SLAVEMASTER
            Text(if (command) Tr.t("ui.prompt.puppet.command", "rule" to ruleName(p.what).uppercase()) else "${p.what.uppercase()}: ${p.rolled}\"", color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
            Text(if (command) Tr.t("ui.prompt.puppet.commandText", "model" to tn) else Tr.t("ui.prompt.puppet.text", "model" to tn, "rolled" to p.rolled), color = P.bone)
            if (p.suggested != p.target.pos) Box(Modifier.fillMaxWidth().panel(true).choice { if (!stale()) s.puppetMove(p.suggested) }.padding(14.dp)) { Text(Tr.t("ui.prompt.useSuggested", "x" to p.suggested.x, "y" to p.suggested.y), color = P.bone, fontWeight = FontWeight.Bold) }
            if (!command) Box(Modifier.fillMaxWidth().panel(p.suggested == p.target.pos).choice { if (!stale()) s.puppetMove(p.target.pos) }.padding(14.dp)) { Text(Tr.t("ui.prompt.puppet.leave"), color = P.ash, fontWeight = FontWeight.Bold) }
        }
    else if (p is Prompt.SarcophagusMine) Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // SIM-15 (Heretic Legions p.14; Naval Raiders p.34), SIM-13 (Black Grail p.13)
            val bn = view.model(p.bearer.id)?.name ?: p.bearer.def.name
            val infernal = p.infernal
            Text(p.what.uppercase(), color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
            Text(Tr.t(if (infernal) "ui.prompt.mine.infernal" else "ui.prompt.mine.sarcophagus", "rule" to ruleName("Infernal Mine"), "model" to bn, "foes" to enemies(p.foes), "friends" to p.friends), color = P.bone)
            Box(Modifier.fillMaxWidth().panel(p.suggested).choice { if (!stale()) s.triggerMine(true) }.padding(14.dp)) { Text(suggested(Tr.t("ui.prompt.mine.yes"), p.suggested), color = P.bone, fontWeight = FontWeight.Bold) }
            Box(Modifier.fillMaxWidth().panel(!p.suggested).choice { if (!stale()) s.triggerMine(false) }.padding(14.dp)) { Text(suggested(Tr.t("ui.prompt.mine.no"), !p.suggested), color = P.bone, fontWeight = FontWeight.Bold) }
        }
    else if (p is Prompt.SelfSacrifice) Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // SIM-13 (Black Grail p.9)
            val an = view.model(p.attacker.id)?.name ?: p.attacker.def.name; val tn = view.model(p.target.id)?.name ?: p.target.def.name
            Text("${ruleName("Self Sacrifice")} (${weaponName("Viscera Cannon")})".uppercase(), color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
            Text(Tr.t("ui.prompt.sacrifice.text", "model" to an, "target" to tn, "blood" to bloodMarkers(p.attacker.blood), "markers" to Tr.n("ui.n.marker", p.target.markers)), color = P.bone)
            for (n in 0..p.max) Box(Modifier.fillMaxWidth().panel(n == p.suggested).choice { if (!stale()) s.selfSacrifice(n) }.padding(14.dp)) {
                Text(suggested(if (n == 0) Tr.t("ui.game.none") else Tr.t("ui.prompt.sacrifice.row", "n" to n), n == p.suggested), color = P.bone, fontWeight = FontWeight.Bold) }
        }
    else if (p is Prompt.LeaveMine) Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // SIM-15 (Heretic Naval Raiders p.34)
            Text(ruleName("Infernal Mine").uppercase(), color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
            Text(Tr.t("ui.prompt.bomb.text", "x" to p.at.x, "y" to p.at.y, "foes" to enemies(p.foes), "friends" to p.friends), color = P.bone)
            Box(Modifier.fillMaxWidth().panel(!p.suggested).choice { if (!stale()) s.leaveMine(false) }.padding(14.dp)) { Text(suggested(Tr.t("ui.prompt.bomb.now"), !p.suggested), color = P.bone, fontWeight = FontWeight.Bold) }
            Box(Modifier.fillMaxWidth().panel(p.suggested).choice { if (!stale()) s.leaveMine(true) }.padding(14.dp)) { Text(suggested(Tr.t("ui.prompt.bomb.leave"), p.suggested), color = P.bone, fontWeight = FontWeight.Bold) }
        }
    else if (p is Prompt.DefuseMine) Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // SIM-40 (Prussia p.29)
            val en = view.model(p.engineer.id)?.name ?: p.engineer.def.name
            Text(ruleName("Defuse Mine").uppercase(), color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
            Text(Tr.t(if (p.ownMine) "ui.prompt.defuse.own" else "ui.prompt.defuse.text", "model" to en), color = P.bone)
            Box(Modifier.fillMaxWidth().panel(p.suggested).choice { if (!stale()) s.defuseMine(true) }.padding(14.dp)) { Text(suggested(Tr.t("ui.prompt.defuse.yes"), p.suggested), color = P.bone, fontWeight = FontWeight.Bold) }
            Box(Modifier.fillMaxWidth().panel(!p.suggested).choice { if (!stale()) s.defuseMine(false) }.padding(14.dp)) { Text(suggested(Tr.t("ui.prompt.defuse.no"), !p.suggested), color = P.bone, fontWeight = FontWeight.Bold) }
        }
    else if (p is Prompt.Choose) Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // SIM-12: any rule with a short list of answers
            Text(p.card.title.uppercase(), color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
            Text(p.card.text, color = P.bone)
            p.card.options.forEachIndexed { i, o -> Box(Modifier.fillMaxWidth().panel(i == p.card.suggested).choice { if (!stale()) s.choose(i) }.padding(14.dp)) {
                Text(suggested(o, i == p.card.suggested), color = P.bone, fontWeight = FontWeight.Bold) } }
        }
    else if (p is Prompt.PickForce) ForcePicker(p.card) { half, ids -> if (!stale()) s.pickForce(half, ids) }
    else if (p is Prompt.ChooseCell) Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // SIM-12: any rule that asks for a place
            val c = p.card; val stay = c.stay
            Text(c.title.uppercase(), color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
            Text(c.text, color = P.bone)
            if (c.suggested != stay) Box(Modifier.fillMaxWidth().panel(true).choice { if (!stale()) s.chooseCell(c.suggested) }.padding(14.dp)) { Text(Tr.t("ui.prompt.useSuggested", "x" to c.suggested.x, "y" to c.suggested.y), color = P.bone, fontWeight = FontWeight.Bold) }
            if (stay != null) Box(Modifier.fillMaxWidth().panel(c.suggested == stay).choice { if (!stale()) s.chooseCell(stay) }.padding(14.dp)) { Text(c.stayText, color = P.ash, fontWeight = FontWeight.Bold) }
        }
    else if (p is Prompt.FaithfulFollowers) Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // SIM-3 (Mercenaries p.7)
            val mn = view.model(p.model.id)?.name ?: p.model.def.name
            val kn = view.model(p.monk.id)?.name ?: p.monk.def.name
            val team = "faithful-followers" !in p.monk.def.abilities      // SIM-12: a Fireteam (Rulebook p.26)
            Text(if (team) "FIRETEAM" else ruleName("Faithful Followers").uppercase(), color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
            if (team) Text(Tr.t("ui.prompt.team.text", "other" to kn, "model" to mn), color = P.bone)
            else Text(Tr.t("ui.prompt.followers.text", "other" to kn, "model" to mn), color = P.bone)
            Box(Modifier.fillMaxWidth().panel(true).choice { if (!stale()) s.faithfulFollowers(true) }.padding(14.dp)) { Text(Tr.t("ui.prompt.team.both"), color = P.bone, fontWeight = FontWeight.Bold) }
            Box(Modifier.fillMaxWidth().panel(false).choice { if (!stale()) s.faithfulFollowers(false) }.padding(14.dp)) { Text(Tr.t("ui.prompt.team.onlyOne", "model" to mn, "other" to kn), color = P.ash, fontWeight = FontWeight.Bold) }
        }
    else if (p is Prompt.BloodFrenzy) Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // SIM-18: once a game (Heretic Naval Raiders p.17, Shark Tooth Talisman)
            val mn = view.model(p.model.id)?.name ?: p.model.def.name
            val tn = view.model(p.target.id)?.name ?: p.target.def.name
            val marked = p.marked.joinToString { view.model(it.id)?.name ?: it.def.name }
            fun pc(d: Double) = pct(d)
            Text(ruleName("Blood Frenzy").uppercase(), color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
            Text(Tr.t("ui.prompt.frenzy.text", "item" to ruleName("Shark Tooth Talisman"), "rule" to ruleName("Blood Frenzy"), "marked" to marked, "model" to mn), color = P.bone)
            Text(Tr.t("ui.prompt.frenzy.odds", "weapon" to p.weapon, "target" to tn, "hitWith" to pc(p.hitWith), "hitWithout" to pc(p.hitWithout), "downWith" to pc(p.downWith), "downWithout" to pc(p.downWithout)), color = P.ash, fontSize = 12.sp)
            Box(Modifier.fillMaxWidth().panel(true).choice { if (!stale()) s.bloodFrenzy(true) }.padding(14.dp)) { Text(Tr.t("ui.prompt.frenzy.yes"), color = P.bone, fontWeight = FontWeight.Bold) }
            Box(Modifier.fillMaxWidth().panel(false).choice { if (!stale()) s.bloodFrenzy(false) }.padding(14.dp)) { Text(Tr.t("ui.prompt.frenzy.no"), color = P.ash, fontWeight = FontWeight.Bold) }
        }
    else if (p is Prompt.EvadeWhere) Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(Tr.t("ui.prompt.evadeTo.head", "rolled" to p.rolled), color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
            Text(Tr.t("ui.prompt.evadeTo.text"), color = P.bone)
            Box(Modifier.fillMaxWidth().panel(true).choice { if (!stale()) s.evadeTo(p.suggested) }.padding(14.dp)) { Text(Tr.t("ui.prompt.useSuggested", "x" to p.suggested.x, "y" to p.suggested.y), color = P.bone, fontWeight = FontWeight.Bold) }
        }
    else if (p is Prompt.RapidRedeploy) Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(ruleName("Rapid Redeployment").uppercase(), color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
            Text(Tr.t("ui.prompt.redeploy.text", "model" to modelName("Silahdar")), color = P.bone)
            Box(Modifier.fillMaxWidth().panel(false).choice { if (!stale()) s.rapidRedeploy(true) }.padding(14.dp)) { Text(Tr.t("ui.prompt.redeploy.yes"), color = P.bone, fontWeight = FontWeight.Bold) }
            Box(Modifier.fillMaxWidth().panel(false).choice { if (!stale()) s.rapidRedeploy(false) }.padding(14.dp)) { Text(Tr.t("ui.prompt.redeploy.no"), color = P.ash, fontWeight = FontWeight.Bold) }
        }
    else if (p is Prompt.DeployAltar) Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(ruleName("Altar of Torment").uppercase(), color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
            Text(Tr.t("ui.prompt.altar.text"), color = P.bone)
        }
    else if (p is Prompt.WrackWithPain) {
            var dice by remember(p) { mutableStateOf(3) }
            var blood by remember(p) { mutableStateOf(0) }
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(ruleName("Wrack with Pain").uppercase(), color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
                Text(Tr.t("ui.prompt.wrack.text", "model" to p.victim.def.name, "armour" to p.armour, "sin" to sinMarkers(p.sin), "blood" to bloodMarkers(p.blood)), color = P.bone)
                val odds = remember(p, dice, blood) { tc.engine.dice.Injury.distribution(dice + blood, -p.armour).probs.filter { tc.engine.dice.Injury.classify(it.key) == tc.engine.dice.InjuryOutcome.OUT_OF_ACTION }.values.sumOf { it.toDouble() } }
                Text(Tr.t("ui.prompt.wrack.dice"), color = P.ash, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (n in 0..3) Box(Modifier.panel(dice == n).choice { dice = n }.padding(horizontal = 18.dp, vertical = 10.dp)) { Text("+$n", color = P.bone, fontWeight = FontWeight.Bold) }
                }
                if (p.blood > 0) {
                    Text(Tr.t("ui.prompt.wrack.blood"), color = P.ash, fontSize = 12.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (n in 0..p.blood) Box(Modifier.panel(blood == n).choice { blood = n }.padding(horizontal = 18.dp, vertical = 10.dp)) { Text("$n", color = P.bone, fontWeight = FontWeight.Bold) }
                    }
                }
                Text(Tr.t("ui.prompt.wrack.odds", "chance" to pct(odds)), color = P.bone, fontWeight = FontWeight.Bold)
                Box(Modifier.fillMaxWidth().panel(false).choice { if (!stale()) s.wrack(dice, blood) }.padding(14.dp)) {
                    Column {
                        Text(Tr.t("ui.prompt.wrack.do", "sin" to sinMarkers(2 * dice)), color = P.bone, fontWeight = FontWeight.Bold)
                        Text(Tr.t("ui.prompt.wrack.doSub", "n" to (dice + blood)), color = P.ash, fontSize = 12.sp)
                    }
                }
            }
        }
}

/** The Silk Bed of Sloth prompts (Taedium Operandi, Morphean Mind, Iscariot's Rope). */
@Composable
private fun SlothPrompts(s: GameDriver, p: Prompt, view: ViewState, stale: () -> Boolean) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when (p) {
            is Prompt.TaediumOperandi -> {
                Text(ruleName("Taedium Operandi").uppercase(), color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
                Text(Tr.t("ui.prompt.taedium.text", "model" to (view.model(p.model.id)?.name ?: p.model.def.name), "what" to RollText.title(p.what), "sin" to sinMarkers(p.sin), "chance" to pct(p.chance)), color = P.bone)
                Box(Modifier.fillMaxWidth().panel(false).choice { if (!stale()) s.taediumOperandi(true) }.padding(14.dp)) { Text(Tr.t("ui.prompt.taedium.yes", "sin" to p.sin), color = P.bone, fontWeight = FontWeight.Bold) }
                Box(Modifier.fillMaxWidth().panel(false).choice { if (!stale()) s.taediumOperandi(false) }.padding(14.dp)) { Text(Tr.t("ui.prompt.taedium.no"), color = P.ash, fontWeight = FontWeight.Bold) }
            }
            is Prompt.MorpheanMind -> {
                Text(ruleName("Morphean Mind").uppercase(), color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
                Text(Tr.t("ui.prompt.morphean.text"), color = P.bone)
                for (e in p.enemies) Box(Modifier.fillMaxWidth().panel(false).choice { if (!stale()) s.morpheanMind(e.id) }.padding(14.dp)) {
                    Column {
                        Text(Tr.t("ui.prompt.morphean.give", "model" to (view.model(e.id)?.name ?: e.def.name)), color = P.bone, fontWeight = FontWeight.Bold)
                        Text(bloodMarkers(e.blood), color = P.ash, fontSize = 12.sp)
                    }
                }
                Box(Modifier.fillMaxWidth().panel(false).choice { if (!stale()) s.morpheanMind(-1) }.padding(14.dp)) { Text(Tr.t("ui.prompt.morphean.keep"), color = P.ash, fontWeight = FontWeight.Bold) }
            }
            is Prompt.Unsummon -> {
                Text(ruleName("Iscariot's Rope").uppercase(), color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
                Text(Tr.t(if (p.model.status == tc.engine.sim.Status.DOWN) "ui.prompt.rope.textDown" else "ui.prompt.rope.text", "model" to (view.model(p.model.id)?.name ?: p.model.def.name), "blood" to bloodMarkers(p.model.blood)), color = P.bone)
                Box(Modifier.fillMaxWidth().panel(false).choice { if (!stale()) s.unsummon(true) }.padding(14.dp)) { Text(Tr.t("ui.prompt.rope.yes"), color = P.bone, fontWeight = FontWeight.Bold) }
                Box(Modifier.fillMaxWidth().panel(false).choice { if (!stale()) s.unsummon(false) }.padding(14.dp)) { Text(Tr.t("ui.prompt.evade.no"), color = P.ash, fontWeight = FontWeight.Bold) }
            }
            else -> {}
        }
    }
}

/** The Black Klismos of Envy prompts (Petty Noble, Meat Shield, Mercurial Blade). */
@Composable
private fun EnvyPrompts(s: GameDriver, p: Prompt, view: ViewState, stale: () -> Boolean) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when (p) {
            is Prompt.PettyNoble -> {
                Text(ruleName("Petty Noble").uppercase(), color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
                Text(Tr.t("ui.prompt.noble.text", "model" to modelName("Hell Knight")), color = P.bone)
                for (k in p.tied) Box(Modifier.fillMaxWidth().panel(false).choice { if (!stale()) s.pettyNoble(k) }.padding(14.dp)) {
                    Column {
                        Text(view.model(k.id)?.name ?: k.def.name, color = P.bone, fontWeight = FontWeight.Bold)
                        Text(Tr.t("ui.prompt.now", "markers" to sinMarkers(k.sin)), color = P.ash, fontSize = 12.sp)
                    }
                }
            }
            is Prompt.MeatShield -> {
                Text(p.rule.uppercase(), color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
                Text(Tr.t("ui.prompt.shield.text", "attacker" to p.attacker.def.name, "target" to p.target.def.name, "shield" to p.wretched.def.name), color = P.bone)
                Box(Modifier.fillMaxWidth().panel(false).choice { if (!stale()) s.meatShield(true) }.padding(14.dp)) {
                    Column {
                        Text(Tr.t("ui.prompt.shield.yes", "model" to p.wretched.def.name), color = P.bone, fontWeight = FontWeight.Bold)
                        Text(Tr.t("ui.prompt.shield.for", "model" to p.wretched.def.name), color = P.ash, fontSize = 12.sp)
                    }
                }
                Box(Modifier.fillMaxWidth().panel(false).choice { if (!stale()) s.meatShield(false) }.padding(14.dp)) {
                    Column {
                        Text(Tr.t("ui.prompt.shield.no"), color = P.bone, fontWeight = FontWeight.Bold)
                        Text(Tr.t("ui.prompt.shield.for", "model" to p.target.def.name), color = P.ash, fontSize = 12.sp)
                    }
                }
            }
            is Prompt.FavourOfTheLord -> {
                Text(ruleName("Favour of the Lord").uppercase(), color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
                Text(Tr.t("ui.prompt.favour.text"), color = P.bone)
                for (k in p.options) Box(Modifier.fillMaxWidth().panel(false).choice { if (!stale()) s.favourOfTheLord(k) }.padding(14.dp)) {
                    Column {
                        Text(view.model(k.id)?.name ?: k.def.name, color = P.bone, fontWeight = FontWeight.Bold)
                        Text(Tr.t("ui.prompt.now", "markers" to Tr.n("ui.n.blessing", k.blessing)), color = P.ash, fontSize = 12.sp)
                    }
                }
                Box(Modifier.fillMaxWidth().panel(false).choice { if (!stale()) s.favourOfTheLord(null) }.padding(14.dp)) { Text(Tr.t("ui.prompt.favour.none"), color = P.ash, fontWeight = FontWeight.Bold) }
            }
            is Prompt.BlessedIcon -> {
                Text(ruleName(p.item).uppercase(), color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
                Text(Tr.t("ui.prompt.icon.text", "item" to ruleName(p.item), "model" to (view.model(p.model.id)?.name ?: p.model.def.name), "what" to RollText.title(p.what)), color = P.bone)
                Box(Modifier.fillMaxWidth().panel(false).choice { if (!stale()) s.blessedIcon(true) }.padding(14.dp)) { Text(Tr.t("ui.prompt.icon.yes", "item" to ruleName(p.item)), color = P.bone, fontWeight = FontWeight.Bold) }
                Box(Modifier.fillMaxWidth().panel(false).choice { if (!stale()) s.blessedIcon(false) }.padding(14.dp)) { Text(Tr.t("ui.prompt.icon.no"), color = P.ash, fontWeight = FontWeight.Bold) }
            }
            is Prompt.MercurialBlade -> {
                Text(ruleName("Mercurial Blade").uppercase(), color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
                Text(Tr.t("ui.prompt.mercurial.text", "weapon" to weaponName("Lying Knife"), "target" to p.target.def.name), color = P.bone)
                p.options.forEachIndexed { i, o -> Box(Modifier.fillMaxWidth().panel(false).choice { if (!stale()) s.mercurialBlade(i) }.padding(14.dp)) { Text(o, color = P.bone, fontWeight = FontWeight.Bold) } }
                Box(Modifier.fillMaxWidth().panel(false).choice { if (!stale()) s.mercurialBlade(-1) }.padding(14.dp)) { Text(Tr.t("ui.prompt.mercurial.none"), color = P.ash, fontWeight = FontWeight.Bold) }
            }
            else -> {}
        }
    }
}
