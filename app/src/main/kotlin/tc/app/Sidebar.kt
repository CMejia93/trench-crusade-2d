package tc.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import tc.engine.play.InteractiveSession
import tc.engine.play.ModelView
import tc.engine.play.Option
import tc.engine.play.OddsView
import tc.engine.play.Prompt
import tc.engine.play.ViewState
import tc.engine.sim.Action
import tc.engine.sim.DiceStep
import tc.engine.sim.RollEvent
import tc.engine.sim.Status
import tc.engine.sim.Tone

internal fun toneColor(t: Tone): Color = when (t) { Tone.GOOD -> P.moss; Tone.WARN -> P.amber; Tone.BAD -> P.crimson; Tone.NEUTRAL -> P.ash }
private fun pct(d: Double) = "${Math.round(d * 100)}%"
internal fun ViewState.model(id: Int) = models.firstOrNull { it.id == id }

// ---------------------------------------------------------------- roll feedback toast

/** One rolled die: the ones that count for the result are bright and tinted by the outcome, the rest are dimmed. */
@Composable
private fun Die(value: Int, kept: Boolean, tone: Tone) {
    val shape = RoundedCornerShape(3.dp)
    val c = toneColor(tone)
    Box(
        Modifier.size(18.dp).clip(shape)
            .background(if (kept) c.copy(alpha = 0.30f) else P.iron, shape)
            .border(if (kept) 1.5.dp else 1.dp, if (kept) c else P.hair, shape),
        contentAlignment = Alignment.Center,
    ) { Text("$value", color = if (kept) P.bone else P.muted, fontWeight = if (kept) FontWeight.Bold else FontWeight.Normal, fontSize = 11.sp, lineHeight = 11.sp, style = CenteredText) }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun DiceRow(st: DiceStep) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(st.label, color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.weight(1f, fill = false))
            if (st.netDice != 0) Pill((if (st.netDice > 0) "+" else "") + "${st.netDice}D", if (st.netDice > 0) P.moss else P.crimson)
            if (st.flatMod != 0) Pill((if (st.flatMod > 0) "+" else "") + "${st.flatMod}", P.ash)
            Text("= ${st.total}", color = P.bone, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            Spacer(Modifier.weight(1f))
            Text(st.verdict, color = toneColor(st.tone), fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            st.dice.forEachIndexed { i, d -> Die(d, st.kept.getOrElse(i) { true }, st.tone) }
        }
    }
}

/** The charge being aimed: distance needed against the Movement, the extra the dice must supply, and the chance of getting it. */
@Composable
internal fun ChargeBar(o: Option, move: Int, modifier: Modifier = Modifier) {
    val need = o.need ?: return
    val extra = maxOf(0, need - move)
    val shape = RoundedCornerShape(4.dp)
    Row(
        modifier.clip(shape).background(P.iron.copy(alpha = 0.92f), shape).border(1.dp, P.amber, shape).padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("ƒ", color = P.gold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        Text("🏃 $need\"", color = P.bone, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        Text("👣 $move\"", color = P.gold, fontSize = 10.sp)
        if (extra > 0) Text("+🎲 ≥$extra", color = P.crimson, fontSize = 10.sp, fontWeight = FontWeight.Bold) else Text("✔ no roll needed", color = P.moss, fontSize = 10.sp)
        o.chance?.let { Text(pct(it), color = if (it >= 0.5) P.moss else P.amber, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
        if (o.diving) Text("⤵ risky", color = P.amber, fontSize = 10.sp)
    }
}

/** The success tests an ACTION asks for (risky dash, climb, wire, aim...) with their chances, shown along the top of the map. */
@Composable
internal fun TestsBar(tests: List<tc.engine.play.TestView>, modifier: Modifier = Modifier) {
    if (tests.isEmpty()) return
    val shape = RoundedCornerShape(4.dp)
    Row(
        modifier.clip(shape).background(P.iron.copy(alpha = 0.92f), shape).border(1.dp, P.amber, shape).padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("ƒ", color = P.gold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        tests.forEach { tv ->
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("🎲 " + tv.label.lowercase().replaceFirstChar { it.uppercase() }, color = P.ash, fontSize = 10.sp, maxLines = 1)
                Text(pct(tv.chance), color = if (tv.chance >= 0.7) P.moss else if (tv.chance >= 0.4) P.amber else P.crimson, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** Compact odds of the attack being aimed, shown along the top of the map. */
@Composable
internal fun OddsBar(o: Option, view: ViewState, modifier: Modifier = Modifier) {
    val t = o.targetId?.let { view.model(it) }
    val shape = RoundedCornerShape(4.dp)
    Row(
        modifier.clip(shape).background(P.iron.copy(alpha = 0.92f), shape).border(1.dp, P.gold, shape).padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("ƒ", color = P.gold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        if (t != null) TokenBadge(t.glyph.toString(), t.mine, 16.dp)
        Text(listOfNotNull(o.weapon, o.range?.let { "$it\"" }).joinToString(" "), color = P.ash, fontSize = 10.sp, maxLines = 1)
        o.stats?.let { st ->
            listOf("HIT" to st.hit, "WND" to st.wound, "DWN" to st.down, "OUT" to st.out).forEach { (l, v) ->
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.Bottom) {
                    Text(l, color = P.muted, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                    Text(pct(v), color = P.bone, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        if (o.targetTough) Text("✚", color = P.amber, fontSize = 11.sp)
    }
}

/** Every model an armed attack or ACTION would affect, with its chances, along the top of the map (tap it for the full calculation). */
@Composable
internal fun AreaBar(a: tc.engine.play.AreaView, view: ViewState, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(4.dp)
    val friends = a.rows.count { it.mine }
    Column(
        modifier.widthIn(max = 340.dp).clip(shape).background(P.iron.copy(alpha = 0.92f), shape).border(1.dp, if (friends > 0) P.crimson else P.amber, shape).padding(horizontal = 8.dp, vertical = 3.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text("◎ ${a.label} · ${a.rows.size} affected" + (if (friends > 0) " · $friends of yours" else "") + (if (a.scatter) " · a miss scatters" else ""),
            color = if (friends > 0) P.crimson else P.amber, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        a.rows.take(6).forEach { r ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                view.model(r.id)?.let { TokenBadge(it.glyph.toString(), it.mine, 14.dp) }
                Text(r.name, color = if (r.mine) P.crimson else P.bone, fontSize = 10.sp, maxLines = 1, modifier = Modifier.widthIn(max = 120.dp))
                val odds = when {
                    r.role == "markers, no roll" || (r.hit >= 1.0 && r.down == 0.0 && r.out == 0.0) -> r.note
                    r.out == 0.0 && r.down > 0.0 -> "DWN ${pct(r.down)}"
                    else -> "DWN ${pct(r.down)} · OUT ${pct(r.out)}"
                }
                Text(odds, color = P.ash, fontSize = 10.sp, maxLines = 1)
                if (r.tough) Text("✚", color = P.amber, fontSize = 10.sp)
            }
        }
        if (a.rows.size > 6) Text("+${a.rows.size - 6} more", color = P.muted, fontSize = 9.sp)
        // APP-7 G1: where a miss can land, the opponent choosing
        a.scatterNote?.let { Text(it, color = P.ash, fontSize = 9.sp, maxLines = 3) }
    }
}

/** One dice result as a card (used by the permanent log). */
@Composable
internal fun RollCard(e: RollEvent, view: ViewState) {
    val color = toneColor(e.tone)
    val shape = RoundedCornerShape(4.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(P.slate, shape).border(1.5.dp, color, shape).padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            e.actorId?.let { id -> view.model(id)?.let { TokenBadge(it.glyph.toString(), it.mine, 20.dp) } }
            Text(e.title.uppercase(), color = P.bone, fontWeight = FontWeight.Bold, fontSize = 11.sp, letterSpacing = 0.06.em, modifier = Modifier.weight(1f), maxLines = 2)
            e.targetId?.let { id -> view.model(id)?.let { TokenBadge(it.glyph.toString(), it.mine, 20.dp) } }
        }
        e.steps.forEach { DiceRow(it) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { Pill(e.outcome, color, filled = true) }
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
        if (onAllRolls != null) Text("All rolls… ›", color = P.brass, fontSize = 12.sp, fontWeight = FontWeight.Bold,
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
                rolls.take(if (sheet != null) 3 else 6).forEachIndexed { i, r ->
                    val clock = if (i == 0) clockOf?.invoke(r) else null
                    if (clock != null && clock.rolling(diceNow(clock))) RollStrip(r, view, Modifier.fillMaxWidth().clickable { clock.revealed = true }, clock)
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
        Modifier.fillMaxWidth().panel(selected).clickable(onClick = onClick).padding(10.dp).heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        TokenBadge(m.glyph.toString(), m.mine, 32.dp, dim = m.down)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(m.name, color = P.bone, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif, maxLines = 1)
            Text(subtitle, color = P.ash, fontSize = 12.sp, maxLines = 1)
        }
        if (trailing != null) Pill(trailing, P.brass) else Text("›", color = P.brass, fontSize = 24.sp)
    }
}

@Composable
private fun Telemetry(s: OddsView) {
    val cols = listOf(P.gold, P.amber, Color(0xFFCC5A4A), P.crimson)
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)).background(P.iron)) {
        listOf("HIT" to s.hit, "WND" to s.wound, "DWN+" to s.down, "OUT" to s.out).forEachIndexed { i, (label, v) ->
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
internal enum class ActCat(val icon: String, val title: String, val verb: String) {
    Shoot("🏹", "Shoot", "Fire"), Fight("⚔", "Fight", "Strike"), Charge("🏃", "Charge", "Charge"), Cast("✦", "Spells and special ACTIONS", "Cast"),
}

@Composable
internal fun Sidebar(
    s: tc.engine.play.InteractiveSession, prompt: Prompt, view: ViewState,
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
    /** APP-52: opens the roll history (a "Dice" row under the header); null hides the row. */
    onRollHistory: (() -> Unit)? = null,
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
            Box(Modifier.width(40.dp).height(44.dp).clickable(enabled = canUndo) { onUndo() }, contentAlignment = Alignment.Center) {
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
        if (onRollHistory != null) Row(Modifier.fillMaxWidth().heightIn(min = 36.dp).clickable(onClick = onRollHistory).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("\uD83C\uDFB2  Dice", color = P.bone, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Text("${view.rolls.lastOrNull()?.id ?: 0} ›", color = P.brass, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
        ActiveBanner(view, prompt) { a -> if (s.prompt === prompt) s.act(a) }

        // ---- scrollable body
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (tab) {
                1 -> LogBody(view)
                2 -> UnitsBody(view, unitsSel, setUnitsSel)
                else -> ActionBody(s, prompt, view, selected, select, dashOn, setDash, armed, setArmed, castSpell, setCastSpell, ::stale, previewId, setPreview, preview, sinPick, setSinPick, endText = endText, onBlackHeart = onBlackHeart)
            }
        }

        // ---- pinned footer
        Footer(s, prompt, view, dashOn, armed, setArmed, tapNote, onExit, ::stale, previewId, onRestart)
    }
    if (showGuide) GuideDialog { showGuide = false }
    if (confirmQuit) AlertDialog(
        onDismissRequest = { confirmQuit = false },
        title = { Text("Leave this game?") },
        text = { Text("Restart plays the same match again from deployment with fresh dice.", color = P.ash) },
        confirmButton = {
            Row {
                TextButton(onClick = { confirmQuit = false; onRestart() }) { Text("Restart match", color = P.gold) }
                TextButton(onClick = { confirmQuit = false; onExit() }) { Text("Quit", color = P.crimson) }
            }
        },
        dismissButton = { TextButton(onClick = { confirmQuit = false }) { Text("Keep playing") } },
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
        Text(m.name, color = P.bone, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif, maxLines = 1, modifier = Modifier.weight(1f, fill = false))
        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End)) {
            // APP-27: the unit's state and markers show on its sheet (right panel); here only what can still be done
            if (prompt is Prompt.PickAction && prompt.dashCells.isNotEmpty()) Pill("Can dash", P.moss)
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
            Text(o.name, color = P.ash, fontFamily = FontFamily.Serif, maxLines = 1, modifier = Modifier.weight(1f))
            if (sw != null) Text("⇄ Switch", color = P.gold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(P.hair))
}

@Composable
internal fun ActionBody(
    s: tc.engine.play.InteractiveSession, p: Prompt, view: ViewState,
    selected: tc.engine.sim.ModelState?, select: (tc.engine.sim.ModelState) -> Unit,
    dashOn: Boolean, setDash: (Boolean) -> Unit, armed: Action?, setArmed: (Action?) -> Unit,
    castSpell: String?, setCastSpell: (String?) -> Unit, stale: () -> Boolean,
    previewId: Int? = null, setPreview: (Int?) -> Unit = {}, preview: tc.engine.play.Preview? = null,
    sinPick: Map<Int, Int> = emptyMap(), setSinPick: (Map<Int, Int>) -> Unit = {},
    /** Why the last Activation ended, while the game waits before the next one (null otherwise). */
    endText: String? = null,
    onBlackHeart: () -> Unit = {},
) {
    val listState = rememberLazyListState()
    when (p) {
        Prompt.Starting -> Text("Setting up the game...", color = P.ash, modifier = Modifier.padding(14.dp))
        Prompt.Watching -> if (endText != null) Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("ACTIVATION ENDS", color = P.brass, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
            Text(endText, color = P.bone, fontSize = 13.sp)
            Text("The next Activation starts in a moment. Tap the map to go on now.", color = P.ash, fontSize = 12.sp)
        } else Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("OPPONENT'S TURN", color = P.crimson, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
            Text("Watch the map: each move and attack is shown as it happens. The NORMAL / FAST / NO ANIM button above changes the pace.", color = P.ash, fontSize = 12.sp)
        }
        is Prompt.Deploy -> {
            val cur = selected ?: p.remaining.firstOrNull()
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item { Text(if (p.redeploy) "RAPID REDEPLOYMENT: SELECT A UNIT, THEN TAP A GREEN CELL" else "SELECT A UNIT, THEN TAP A GREEN CELL", color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em) }
                items(p.remaining, key = { it.id }) { m ->
                    view.model(m.id)?.let { mv ->
                        UnitCard(mv, "Move ${mv.move}\" • ${mv.weapons.joinToString(", ")}", m === cur, if (m === cur) "Placing" else null) { select(m) }
                    }
                }
            }
        }
        is Prompt.PickModel -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(p.candidates, key = { it.id }) { m ->
                view.model(m.id)?.let { mv ->
                    UnitCard(mv, "Move ${mv.move}\" • ${mv.weapons.joinToString(", ")}", m.id == previewId, if (m.id == previewId) "Activate" else "Preview") {
                        if (!stale()) { if (m.id == previewId) s.chooseModel(m) else setPreview(m.id) }
                    }
                }
            }
        }
        is Prompt.PickAction -> {
            var setAside by remember(p.hashCode(), view.activeId) { mutableStateOf(s.blessNext) }
            var armHeart by remember(p.hashCode(), view.activeId) { mutableStateOf(s.blackHeartNext) }
            var cat by remember(p) { mutableStateOf<ActCat?>(null) }
            // APP-28 H3: the HUD's action bar opens the panel on one attack list
            LaunchedEffect(HudBridge.cat) { HudBridge.cat?.let { c -> cat = c; HudBridge.cat = null } }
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
                ModePills(p.moveBudget, p.dashBudget, view.active?.dashed == true, p, dashOn, setDash)
                if (shown == null) {
                    if (p.blackHeartSin > 0) BlackHeartArm(p.blackHeartSin, armHeart) { if (!stale()) { s.blackHeartNext = !s.blackHeartNext; armHeart = s.blackHeartNext; onBlackHeart() } }
                    if (activeBless > 0) BlessingSetAside(activeBless, setAside) { n -> if (!stale()) { s.blessNext = n; setAside = n } }
                    val counts = mapOf(ActCat.Shoot to p.shoots.size, ActCat.Fight to p.fights.size, ActCat.Charge to p.charges.size, ActCat.Cast to p.casts.map { it.action.spell }.distinct().size)
                    for (c in ActCat.values()) {
                        val n = counts.getValue(c)
                        if (n > 0) MenuRow(c.icon, c.title, null, false, { Pill("$n", P.ash); Text("›", color = P.brass, fontSize = 22.sp) }) { if (!stale()) cat = c }
                    }
                    if (counts.values.all { it == 0 }) Text("No attacks available from here. Move, dash or end the activation.", color = P.ash, fontSize = 12.sp)
                    MenuRow("✔", "End activation", null, false, null, danger = true) { if (!stale()) s.endActivation() }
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
                        val sub = listOfNotNull(o.weapon, o.range?.let { "$it\"" }, if (o.diving) "Dive" else null, if (o.targetTough) "Tough" else null).joinToString(" • ")
                        MenuRow(icon, o.label, sub.ifEmpty { null }, isArmed, { o.targetId?.let { id -> view.model(id) }?.let { TokenBadge(it.glyph.toString(), it.mine, 24.dp, dim = it.down) } }) {
                            if (stale()) return@MenuRow
                            if (isArmed) s.act(o.action) else setArmed(o.action)
                        }
                        if (isArmed) {
                            if (o.targetTough) Text("TOUGH: first Out of Action becomes Down", color = P.amber, fontSize = 10.sp)
                            ExplainToggle(o.explain)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                TacticalButton(shown.verb, { if (!stale()) s.act(o.action) }, Modifier.weight(1f))
                                TacticalButton("✕", { setArmed(null) }, Modifier.width(56.dp), color = P.crimson, filled = false)
                            }
                        }
                    }
                    if (shown == ActCat.Cast) CastFlow(p, view, armed, setArmed, castSpell, setCastSpell, castTgt, { castTgt = it }, stale, s)
                }
            }
        }
        is Prompt.SpendOnAttack -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val a = view.model(p.attacker.id); val t = view.model(p.target.id)
            Text("INCOMING ATTACK", color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (a != null) TokenBadge(a.glyph.toString(), a.mine, 28.dp)
                Text(a?.name ?: "", color = P.bone, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif, modifier = Modifier.weight(1f, fill = false))
                Text("→", color = P.ash)
                if (t != null) TokenBadge(t.glyph.toString(), t.mine, 28.dp)
            }
            val inc = p.incoming
            if (inc != null) {
                // Every number below comes from the engine (IncomingAttack): the same resolver and odds as the attacker's preview.
                val pct = { d: Double -> tc.engine.rules.Explain.pct(d) }
                Text("${inc.attack} with ${inc.weapon}", color = P.bone, fontWeight = FontWeight.Bold)
                if (inc.keywords.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    inc.keywords.forEach { Pill(it, P.gold) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Pill("${a?.blood ?: p.maxMarkers} blood", P.crimson)
                    Text("Its Success Roll to hit: ${tc.engine.rules.Explain.rollText(inc.hitNet).replaceFirstChar { it.lowercase() }}; 7+ hits, ${inc.critAt}+ is a critical.", color = P.ash, fontSize = 12.sp, modifier = Modifier.weight(1f))
                }
                Text("Each of its Blood Markers you spend gives that roll -1 DICE. Now: hit ${pct(inc.rows[0].pHit)}, ${t?.name ?: "your model"} down or worse ${pct(inc.rows[0].pDown)}.", color = P.bone)
                for (row in inc.rows) {
                    val n = row.spent
                    Box(Modifier.fillMaxWidth().panel(false).clickable { if (!stale()) s.spendOnAttack(n) }.padding(horizontal = 14.dp, vertical = 10.dp)) {
                        Column {
                            Text(if (n == 0) "Don't spend" else "Spend $n  (-$n DICE)", color = P.bone, fontWeight = FontWeight.Bold)
                            Text("hit ${pct(row.pHit)} (critical ${pct(row.pCrit)}) · down or worse ${pct(row.pDown)} · out of action ${pct(row.pOut)}", color = P.ash, fontSize = 12.sp)
                        }
                    }
                }
                inc.notes.forEach { Text("• $it (not counted)", color = P.ash, fontSize = 11.sp) }
                ExplainToggle(listOf(inc.explain))
            } else {
                Text("Spend its Blood Markers (up to ${p.maxMarkers}) for -1 attack die each?", color = P.bone)
                for (n in 0..p.maxMarkers) {
                    Box(Modifier.fillMaxWidth().panel(false).clickable { if (!stale()) s.spendOnAttack(n) }.padding(14.dp)) {
                        Text(if (n == 0) "Don't spend" else "Spend $n  (-$n die${if (n > 1) "s" else ""})", color = P.bone, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        is Prompt.SpendOnTest -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val m = view.model(p.model.id)
            Text("ENEMY SUCCESS ROLL", color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (m != null) TokenBadge(m.glyph.toString(), m.mine, 28.dp)
                Text(m?.name ?: "", color = P.bone, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif, modifier = Modifier.weight(1f, fill = false))
                Pill("${p.markers} blood", P.crimson)
            }
            Text("${p.what}: about to roll${if (p.dice != 0) " with ${if (p.dice > 0) "+" else ""}${p.dice} net dice" else ""}. Spend its Blood Markers for -1 DICE each?", color = P.bone)
            for (n in 0..p.markers) {
                val pct = p.chances.getOrNull(n)?.let { (it * 100).toInt() }
                Box(Modifier.fillMaxWidth().panel(false).clickable { if (!stale()) s.spendOnTest(n) }.padding(14.dp)) {
                    Column {
                        Text(if (n == 0) "Don't spend" else "Spend $n  (-$n die${if (n > 1) "s" else ""})", color = P.bone, fontWeight = FontWeight.Bold)
                        if (pct != null) Text("it succeeds about $pct% of the time", color = P.ash, fontSize = 12.sp)
                    }
                }
            }
        }
        is Prompt.SpendBlessingOnRoll -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val m = view.model(p.model.id)
            Text("BLESSING MARKERS", color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (m != null) TokenBadge(m.glyph.toString(), m.mine, 28.dp)
                Text(m?.name ?: "", color = P.bone, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif, modifier = Modifier.weight(1f, fill = false))
                Pill("${p.markers} blessing", BLESSING_GOLD)
            }
            Text("${p.what}: ${p.dice} dice. Spend Blessing Markers for +1 DICE each?", color = P.bone)
            for (n in 0..p.markers) {
                val pct = p.chances.getOrNull(n)?.let { (it * 100).toInt() }
                Box(Modifier.fillMaxWidth().panel(false).clickable { if (!stale()) s.spendBlessing(n) }.padding(14.dp)) {
                    Column {
                        Text(if (n == 0) "Don't spend" else "Spend $n  (+$n DICE)", color = P.bone, fontWeight = FontWeight.Bold)
                        if (pct != null) Text("${p.dice + n} dice: about $pct% to succeed", color = P.ash, fontSize = 12.sp)
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                var ask by remember { mutableStateOf(s.askBlessing) }
                Switch(checked = ask, onCheckedChange = { ask = it; s.askBlessing = it })
                Text("Ask me before each roll", color = P.bone, fontSize = 12.sp)
            }
        }
        is Prompt.CastBlackHeart -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val m = view.model(p.model.id)
            val serenade = p.what.startsWith("Black Serenade")
            Text(if (serenade) "BLACK SERENADE" else "BLACK HEART", color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (m != null) TokenBadge(m.glyph.toString(), m.mine, 28.dp)
                Text(m?.name ?: "", color = P.bone, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif, modifier = Modifier.weight(1f, fill = false))
            }
            Text("${p.what}: ${p.dice} dice. ${if (serenade) "Spend a Sin Marker for +1 DICE (Horn of Luxuria)?" else "Cast Black Heart for +1 DICE?"} It costs 1 Sin Marker from any of your Demonic models (your warband holds ${p.sin}).", color = P.bone)
            Box(Modifier.fillMaxWidth().panel(false).clickable { if (!stale()) s.castBlackHeart(true) }.padding(14.dp)) {
                Column {
                    Text(if (serenade) "Spend a Sin Marker  (+1 DICE)" else "Cast Black Heart  (+1 DICE)", color = P.bone, fontWeight = FontWeight.Bold)
                    Text("${p.dice + 1} dice: about ${(p.chances[1] * 100).toInt()}% to succeed", color = P.ash, fontSize = 12.sp)
                }
            }
            Box(Modifier.fillMaxWidth().panel(false).clickable { if (!stale()) s.castBlackHeart(false) }.padding(14.dp)) {
                Column {
                    Text("Don't cast", color = P.bone, fontWeight = FontWeight.Bold)
                    Text("${p.dice} dice: about ${(p.chances[0] * 100).toInt()}% to succeed", color = P.ash, fontSize = 12.sp)
                }
            }
        }
        is Prompt.MortalSuffering -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val m = view.model(p.by.id); val t = view.model(p.target.id)
            Text(p.rule.uppercase(), color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (m != null) TokenBadge(m.glyph.toString(), m.mine, 28.dp)
                Text(m?.name ?: "", color = P.bone, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif, modifier = Modifier.weight(1f, fill = false))
            }
            Text("${m?.name ?: "Your model"} would place a Blood Marker next to ${t?.name ?: "the enemy"}. The rule lets it take a Sin Marker for itself instead (it has ${p.sin}). Which do you want?", color = P.bone)
            Box(Modifier.fillMaxWidth().panel(false).clickable { if (!stale()) s.mortalSuffering(false) }.padding(14.dp)) {
                Column {
                    Text("Blood Marker on ${t?.name ?: "the enemy"}", color = P.bone, fontWeight = FontWeight.Bold)
                    Text("Keeps the pressure on: Blood Markers can be spent for extra injury dice or a Bloodbath Roll", color = P.ash, fontSize = 12.sp)
                }
            }
            Box(Modifier.fillMaxWidth().panel(false).clickable { if (!stale()) s.mortalSuffering(true) }.padding(14.dp)) {
                Column {
                    Text("Sin Marker for ${m?.name ?: "my model"}", color = P.bone, fontWeight = FontWeight.Bold)
                    Text("Fuels Goetic Spells; the enemy gets no Blood Marker", color = P.ash, fontSize = 12.sp)
                }
            }
            Text("Stop asking (this match; Options has the saved setting):", color = P.ash, fontSize = 12.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.panel(false).clickable { if (!stale()) { s.sufferingMode = tc.engine.play.SufferingMode.BLOOD; s.mortalSuffering(false) } }.padding(horizontal = 12.dp, vertical = 8.dp)) { Text("Always Blood", color = P.bone, fontSize = 12.sp) }
                Box(Modifier.panel(false).clickable { if (!stale()) { s.sufferingMode = tc.engine.play.SufferingMode.SIN; s.mortalSuffering(true) } }.padding(horizontal = 12.dp, vertical = 8.dp)) { Text("Always Sin", color = P.bone, fontSize = 12.sp) }
            }
        }
        is Prompt.Perversion -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val t = view.model(p.target.id); val by = p.by?.let { view.model(it.id) }
            Text("PERVERSION OF GOD'S LAWS", color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (t != null) TokenBadge(t.glyph.toString(), t.mine, 28.dp)
                Text(t?.name ?: "", color = P.bone, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif, modifier = Modifier.weight(1f, fill = false))
            }
            Text("A Blood Marker would be placed next to ${t?.name ?: "the enemy"}${if (by != null) " by ${by.name}" else ""}. It has ${p.sin} Sin Marker${if (p.sin == 1) "" else "s"} and ${p.blood} Blood Marker${if (p.blood == 1) "" else "s"}. You may remove one of its Sin Markers instead. Which do you want?", color = P.bone)
            Box(Modifier.fillMaxWidth().panel(false).clickable { if (!stale()) s.perversion(false) }.padding(14.dp)) {
                Column {
                    Text("Blood Marker on ${t?.name ?: "the enemy"}", color = P.bone, fontWeight = FontWeight.Bold)
                    Text("Makes it easier to wound: Blood Markers can be spent for extra injury dice or a Bloodbath Roll", color = P.ash, fontSize = 12.sp)
                }
            }
            Box(Modifier.fillMaxWidth().panel(false).clickable { if (!stale()) s.perversion(true) }.padding(14.dp)) {
                Column {
                    Text("Remove a Sin Marker from ${t?.name ?: "the enemy"}", color = P.bone, fontWeight = FontWeight.Bold)
                    Text("Takes away fuel for Goetic Spells; no Blood Marker is placed", color = P.ash, fontSize = 12.sp)
                }
            }
            Text("Stop asking (this match):", color = P.ash, fontSize = 12.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.panel(false).clickable { if (!stale()) { s.perversionMode = tc.engine.play.SufferingMode.BLOOD; s.perversion(false) } }.padding(horizontal = 12.dp, vertical = 8.dp)) { Text("Always Blood", color = P.bone, fontSize = 12.sp) }
                Box(Modifier.panel(false).clickable { if (!stale()) { s.perversionMode = tc.engine.play.SufferingMode.SIN; s.perversion(true) } }.padding(horizontal = 12.dp, vertical = 8.dp)) { Text("Always remove Sin", color = P.bone, fontSize = 12.sp) }
            }
        }
        is Prompt.ScourgeChoice -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val t = view.model(p.target.id); val a = view.model(p.attacker.id)
            Text("NAAMAHRITE SCOURGE", color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (t != null) TokenBadge(t.glyph.toString(), t.mine, 28.dp)
                Text(t?.name ?: "", color = P.bone, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif, modifier = Modifier.weight(1f, fill = false))
            }
            Text("${a?.name ?: "The attacker"} hit ${t?.name ?: "your model"}. You may add IGNORE ARMOUR to the Injury Roll (armour ${p.armour}), in which case a Minor Hit counts as No Effect. If you do not, the attacker gains a Sin Marker.", color = P.bone)
            Box(Modifier.fillMaxWidth().panel(false).clickable { if (!stale()) s.scourge(true) }.padding(14.dp)) {
                Column {
                    Text("Add IGNORE ARMOUR", color = P.bone, fontWeight = FontWeight.Bold)
                    Text("Armour is ignored; a Minor Hit becomes No Effect; no Sin Marker for the attacker", color = P.ash, fontSize = 12.sp)
                }
            }
            Box(Modifier.fillMaxWidth().panel(false).clickable { if (!stale()) s.scourge(false) }.padding(14.dp)) {
                Column {
                    Text("Refuse", color = P.bone, fontWeight = FontWeight.Bold)
                    Text("Armour counts as usual; ${a?.name ?: "the attacker"} gains a Sin Marker", color = P.ash, fontSize = 12.sp)
                }
            }
        }
        is Prompt.TemptFate -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val t = view.model(p.target.id); val c = view.model(p.caster.id)
            Text("TEMPT FATE", color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (t != null) TokenBadge(t.glyph.toString(), t.mine, 28.dp)
                Text(t?.name ?: "", color = P.bone, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif, modifier = Modifier.weight(1f, fill = false))
            }
            Text("${c?.name ?: "The enemy"} rolls the astrágaloi against ${t?.name ?: "your model"}. Bet on 2D6: a wrong bet on less or more than 7 puts it Down, and the roller gains a Sin Marker either way. Exactly 7 earns it a Blessing Marker if you are right, but a wrong guess puts it Down and gives the roller 3 Sin Markers.", color = P.bone)
            for ((bet, label, sub) in listOf(Triple(-1, "Less than 7", "15 chances in 36"), Triple(1, "More than 7", "15 chances in 36"), Triple(0, "Exactly 7", "6 chances in 36"))) {
                Box(Modifier.fillMaxWidth().panel(false).clickable { if (!stale()) s.temptFate(bet) }.padding(14.dp)) {
                    Column {
                        Text(label, color = P.bone, fontWeight = FontWeight.Bold)
                        Text(sub, color = P.ash, fontSize = 12.sp)
                    }
                }
            }
        }
        is Prompt.PainEngine, is Prompt.DeployAltar, is Prompt.WrackWithPain, is Prompt.RapidRedeploy, is Prompt.EvadeChoice, is Prompt.EvadeWhere, is Prompt.BloodFrenzy, is Prompt.FaithfulFollowers, is Prompt.PuppetMove, is Prompt.SarcophagusMine, is Prompt.SelfSacrifice, is Prompt.LeaveMine, is Prompt.Choose, is Prompt.ChooseCell,
        is Prompt.BreakOnWheel, is Prompt.RainingBloodTargets, is Prompt.RendDice -> AltarPrompts(s, p, view) { stale() }
        is Prompt.PettyNoble, is Prompt.MeatShield, is Prompt.MercurialBlade, is Prompt.BlessedIcon, is Prompt.FavourOfTheLord -> EnvyPrompts(s, p, view) { stale() }
        is Prompt.TaediumOperandi, is Prompt.MorpheanMind, is Prompt.Unsummon -> SlothPrompts(s, p, view) { stale() }
        is Prompt.FillPockets -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val t = view.model(p.target.id)
            Text("FOOL'S REWARD", color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (t != null) TokenBadge(t.glyph.toString(), t.mine, 28.dp)
                Text(t?.name ?: "", color = P.bone, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif, modifier = Modifier.weight(1f, fill = false))
            }
            Text("${t?.name ?: "Your model"} survived the blast. It may fill its pockets: ${p.gain} ducats go to your Strongbox, but the spellcaster makes another blast at it.", color = P.bone)
            Box(Modifier.fillMaxWidth().panel(false).clickable { if (!stale()) s.fillPockets(false) }.padding(14.dp)) {
                Column {
                    Text("Refuse", color = P.bone, fontWeight = FontWeight.Bold)
                    Text("The spell ends here", color = P.ash, fontSize = 12.sp)
                }
            }
            Box(Modifier.fillMaxWidth().panel(false).clickable { if (!stale()) s.fillPockets(true) }.padding(14.dp)) {
                Column {
                    Text("Fill its pockets (+${p.gain} ducats)", color = P.bone, fontWeight = FontWeight.Bold)
                    Text("Another flamethrower blast; the ducats only count in a campaign", color = P.ash, fontSize = 12.sp)
                }
            }
        }
        is Prompt.GoFirst -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("INITIATIVE - TURN ${p.turn}", color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
            Text("You have the Initiative: your warband has fewer models standing (${p.mine} against ${p.theirs}), or it won the roll-off. You choose who makes the first Activation of the turn.", color = P.bone)
            Box(Modifier.fillMaxWidth().panel(false).clickable { if (!stale()) s.goFirst(true) }.padding(14.dp)) {
                Column {
                    Text("I activate first", color = P.bone, fontWeight = FontWeight.Bold)
                    Text("Take the first move: grab the best shot or charge before the enemy acts", color = P.ash, fontSize = 12.sp)
                }
            }
            Box(Modifier.fillMaxWidth().panel(false).clickable { if (!stale()) s.goFirst(false) }.padding(14.dp)) {
                Column {
                    Text("Let them go first", color = P.bone, fontWeight = FontWeight.Bold)
                    Text("The opponent activates first, so you answer what it does (and with an odd number of models left, you also get the last Activation)", color = P.ash, fontSize = 12.sp)
                }
            }
        }
        is Prompt.StrayShot -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val m = view.model(p.shooter.id); val t = view.model(p.original.id)
            Text("SHOOTING INTO MELEE", color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
            Text("${m?.name ?: "Your model"} fires at ${t?.name ?: "the enemy"}, which is within 1\" of your own models, and the roll was 1-3. The shot must go to one of your models next to it that ${m?.name ?: "the shooter"} can see and reach with ${p.weapon.name}. Pick which one takes it (tap it on the map or here).", color = P.bone)
            for (o in p.options) {
                val ov = view.model(o.id)
                Box(Modifier.fillMaxWidth().panel(false).clickable { if (!stale()) s.strayShot(o) }.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (ov != null) TokenBadge(ov.glyph.toString(), ov.mine, 28.dp)
                        Text(ov?.name ?: "", color = P.bone, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif)
                    }
                }
            }
        }
        is Prompt.SoundRetreat -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("MORALE CHECK FAILED", color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
            Text("Your warband failed its Morale Check. It can become Shaken and fight on (a second failure at the end of the next turn loses the game), or you can sound the retreat now: the warband flees and you lose the game, saving what is left of it for the campaign.", color = P.bone)
            Box(Modifier.fillMaxWidth().panel(false).clickable { if (!stale()) s.soundRetreat(false) }.padding(14.dp)) {
                Column {
                    Text("Fight on (Shaken)", color = P.bone, fontWeight = FontWeight.Bold)
                    Text("Pass the next Morale Check and the warband is steady again", color = P.ash, fontSize = 12.sp)
                }
            }
            Box(Modifier.fillMaxWidth().panel(false).clickable { if (!stale()) s.soundRetreat(true) }.padding(14.dp)) {
                Column {
                    Text("Sound the retreat", color = P.crimson, fontWeight = FontWeight.Bold)
                    Text("Flee now and lose the game", color = P.ash, fontSize = 12.sp)
                }
            }
        }
        is Prompt.PaySin -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val total = sinPick.values.sum()
            Text("PAY SIN MARKERS", color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
            Text("${p.what} costs ${p.cost} Sin Marker${if (p.cost == 1) "" else "s"}. Sin Markers are shared: take them from any of your Demonic models, wherever they stand. Tap a highlighted model on the map, or use + and -.", color = P.bone, fontSize = 13.sp)
            Text("Chosen $total of ${p.cost}", color = if (total == p.cost) P.moss else P.gold, fontWeight = FontWeight.Bold)
            for (h in p.holders) {
                val mv = view.model(h.id)
                val n = sinPick[h.id] ?: 0
                val have = if (h.inside) h.sin + h.blood else h.sin   // a devoured model pays with its Blood Markers too
                Row(Modifier.fillMaxWidth().panel(n > 0).padding(8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (mv != null) TokenBadge(mv.glyph.toString(), mv.mine, 28.dp)
                    Column(Modifier.weight(1f)) {
                        Text(mv?.name ?: "", color = P.bone, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text(if (h.inside) "devoured: ${h.sin} Sin and ${h.blood} Blood Marker${if (h.blood == 1) "" else "s"}" else "holds ${h.sin} Sin Marker${if (h.sin == 1) "" else "s"}${if (h.id == p.caster.id) " (the caster)" else ""}", color = P.ash, fontSize = 11.sp)
                    }
                    Chip("−", false, { if (n > 0) setSinPick(if (n == 1) sinPick - h.id else sinPick + (h.id to n - 1)) }, enabled = n > 0)
                    Text("$n", color = if (n > 0) P.gold else P.ash, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Chip("+", false, { if (n < have && total < p.cost) setSinPick(sinPick + (h.id to n + 1)) }, enabled = n < have && total < p.cost)
                }
            }
            TacticalButton("Pay ${p.cost} Sin Marker${if (p.cost == 1) "" else "s"}", { if (!stale() && total == p.cost) s.paySin(sinPick) }, Modifier.fillMaxWidth(), enabled = total == p.cost)
            TacticalButton("Let the game choose", { if (!stale()) s.paySinAuto() }, Modifier.fillMaxWidth(), filled = false)
        }
        is Prompt.ChargeWrap -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val m = view.model(p.model.id); val t = view.model(p.target.id)
            Text("CHARGE: CARRY ON?", color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (m != null) TokenBadge(m.glyph.toString(), m.mine, 28.dp)
                Text(m?.name ?: "", color = P.bone, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif, modifier = Modifier.weight(1f, fill = false))
            }
            Text("${m?.name ?: "The model"} has reached ${t?.name ?: "its target"} with ${p.spare}\" of movement to spare. It can circle the target, staying in contact with it, to finish within 1\" of other enemies too (tap a highlighted cell, or pick below).", color = P.bone, fontSize = 13.sp)
            for (o in p.options) {
                val names = o.touching.mapNotNull { id -> view.model(id)?.name }
                Box(Modifier.fillMaxWidth().panel(false).clickable { if (!stale()) s.chargeWrap(o) }.padding(14.dp)) {
                    Column {
                        Text("Circle to ${o.to.x},${o.to.y}  (${o.cost}\")", color = P.bone, fontWeight = FontWeight.Bold)
                        Text("Also within reach of ${names.joinToString().ifEmpty { "${o.touching.size} more enemies" }}", color = P.ash, fontSize = 12.sp)
                    }
                }
            }
            Box(Modifier.fillMaxWidth().panel(false).clickable { if (!stale()) s.stayPut() }.padding(14.dp)) {
                Column {
                    Text("Stay here", color = P.bone, fontWeight = FontWeight.Bold)
                    Text("Stop at the first point of contact", color = P.ash, fontSize = 12.sp)
                }
            }
        }
        is Prompt.SpendBlessingOnInjury -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val t = view.model(p.target.id); val a = view.model(p.attacker.id)
            Text("BLESSING VS INJURY", color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (a != null) TokenBadge(a.glyph.toString(), a.mine, 28.dp)
                Text("→", color = P.ash)
                if (t != null) TokenBadge(t.glyph.toString(), t.mine, 28.dp)
                Text(t?.name ?: "", color = P.bone, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif, modifier = Modifier.weight(1f, fill = false))
                Pill("${p.markers} blessing", BLESSING_GOLD)
            }
            Text("Injury roll of ${p.injuryDice} dice. Spend Blessing Markers for -1 INJURY DICE each?", color = P.bone)
            for (n in 0..p.markers) {
                Box(Modifier.fillMaxWidth().panel(false).clickable { if (!stale()) s.spendBlessing(n) }.padding(14.dp)) {
                    Text(if (n == 0) "Don't spend" else "Spend $n  (-$n INJURY DICE)", color = P.bone, fontWeight = FontWeight.Bold)
                }
            }
        }
        is Prompt.SpendOnInjury -> {
            // state lives in Footer (the confirm button) through InjuryDraft
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val t = view.model(p.target.id)
                Text("INJURY ROLL" + if (p.critical) " • CRITICAL" else "", color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (t != null) TokenBadge(t.glyph.toString(), t.mine, 28.dp)
                    Text(t?.name ?: "", color = P.bone, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif)
                    Pill("${p.markers} blood", P.crimson)
                }
                Text("+1 injury die per Blood Marker, or a Bloodbath (3 dice) for ${p.bloodbathCost}.", color = P.ash, fontSize = 12.sp)
                if (p.bloodbathCost <= p.markers) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Switch(checked = InjuryDraft.bloodbath, onCheckedChange = {
                        InjuryDraft.bloodbath = it
                        InjuryDraft.extra = InjuryDraft.extra.coerceAtMost(p.markers - if (it) p.bloodbathCost else 0)
                    })
                    Text("Bloodbath (cost ${p.bloodbathCost})", color = P.bone)
                }
                val maxExtra = p.markers - if (InjuryDraft.bloodbath) p.bloodbathCost else 0
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    TacticalButton("-", { if (InjuryDraft.extra > 0) InjuryDraft.extra-- }, Modifier.width(56.dp), filled = false)
                    Text("+${InjuryDraft.extra} dice", color = P.bone, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    TacticalButton("+", { if (InjuryDraft.extra < maxExtra) InjuryDraft.extra++ }, Modifier.width(56.dp), filled = false)
                }
            }
        }
        is Prompt.GameOver -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp)) {
            Text(p.summary, color = P.bone, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif, fontSize = 16.sp)
        }
    }
}

/** Tiny holders for state that the body and the footer share. */
internal object InjuryDraft { var extra by mutableStateOf(0); var bloodbath by mutableStateOf(false) }

@Composable
private fun ModePills(move: Int, dashLeft: Int, dashed: Boolean, p: Prompt.PickAction, dashOn: Boolean, setDash: (Boolean) -> Unit) {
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
    s: tc.engine.play.InteractiveSession, prompt: Prompt, view: ViewState, dashOn: Boolean,
    armed: Action?, setArmed: (Action?) -> Unit, tapNote: String, onExit: () -> Unit, stale: () -> Boolean, previewId: Int? = null, onRestart: () -> Unit = {},
) {
    Column(Modifier.fillMaxWidth().background(P.iron)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(P.hair))
        val (text, color) = when (prompt) {
            Prompt.Starting -> "Setting up..." to P.ash
            Prompt.Watching -> "👁 Opponent acting" to P.crimson
            is Prompt.Deploy -> "📍 Tap or drag onto a green cell" to P.moss
            is Prompt.PickModel -> (if (previewId != null) "👁" else "") to P.ash
            is Prompt.PickAction -> "" to P.ash
            is Prompt.SpendOnAttack -> "🩸 Incoming attack: spend its Blood Markers?" to P.ash
            is Prompt.SpendOnTest -> "🩸 Spend its Blood Markers?" to P.ash
            is Prompt.SpendOnInjury -> "🎲 Extra dice / Bloodbath" to P.ash
            is Prompt.SpendBlessingOnRoll -> "✦ Spend Blessing Markers?" to P.ash
            is Prompt.SpendBlessingOnInjury -> "✦ Spend Blessing Markers?" to P.ash
            is Prompt.CastBlackHeart -> "♥ Cast Black Heart?" to P.ash
            is Prompt.MortalSuffering -> "☠ Blood Marker or Sin Marker?" to P.ash
            is Prompt.Perversion -> "☠ Remove a Sin Marker, or place the Blood Marker?" to P.ash
            is Prompt.FillPockets -> "Fill its pockets for ${prompt.gain} ducats?" to P.ash
            is Prompt.ScourgeChoice -> "Ignore armour, or give a Sin Marker?" to P.ash
            is Prompt.TemptFate -> "Bet on the dice" to P.ash
            is Prompt.PettyNoble -> "Petty Noble: which Hell Knight gains a Sin Marker?" to P.ash
            is Prompt.FavourOfTheLord -> "Favour of the Lord: who gains a Blessing Marker?" to P.ash
            is Prompt.MeatShield -> "${prompt.rule}: let ${prompt.wretched.def.name} take the hit?" to P.ash
            is Prompt.BlessedIcon -> "Blessed Icon: keep the Activation going?" to P.ash
            is Prompt.MercurialBlade -> "Mercurial Blade: borrow a Keyword" to P.ash
            is Prompt.TaediumOperandi -> "Taedium Operandi: make the roll Risky?" to P.ash
            is Prompt.MorpheanMind -> "Morphean Mind: give away the Initiative?" to P.ash
            is Prompt.Unsummon -> "Iscariot's Rope: unsummon?" to P.ash
            is Prompt.BreakOnWheel -> "Broken on the Wheel: choose the victim" to P.ash
            is Prompt.PainEngine -> "Torture a Wretched on the Altar?" to P.ash
            is Prompt.RapidRedeploy -> "Rapid Redeployment?" to P.ash
            is Prompt.EvadeChoice -> "⚠ Your Skirmisher is charged: evade?" to P.amber
            is Prompt.PuppetMove -> "↻ Tap a highlighted cell to move it to" to P.moss
            is Prompt.SarcophagusMine -> "⚠ ${prompt.what}: set it off?" to P.amber
            is Prompt.SelfSacrifice -> "☣ Self Sacrifice: how many Blood Markers?" to P.amber
            is Prompt.LeaveMine -> "⚠ Leave the bomb as an Infernal Mine?" to P.amber
            is Prompt.FaithfulFollowers -> (if ("faithful-followers" in prompt.monk.def.abilities) "Faithful Followers: Activate the Monk too?" else "Fireteam: Activate both?") to P.ash
            is Prompt.Choose -> "${prompt.card.title}: choose" to P.ash
            is Prompt.ChooseCell -> "${prompt.card.title}: tap a highlighted cell" to P.moss
            is Prompt.BloodFrenzy -> "Blood Frenzy: use it now?" to P.ash
            is Prompt.RainingBloodTargets -> "Raining Blood: choose the enemies" to P.ash
            is Prompt.RendDice -> "Rend the World: pair the dice" to P.ash
            is Prompt.EvadeWhere -> "↻ Tap a highlighted cell to evade to" to P.moss
            is Prompt.DeployAltar -> "📍 Tap a green cell for the Altar" to P.moss
            is Prompt.WrackWithPain -> "Wrack with Pain: choose the INJURY DICE" to P.ash
            is Prompt.ChargeWrap -> "↻ Tap a highlighted cell to circle the target" to P.moss
            is Prompt.PaySin -> "☠ Tap models to pay Sin Markers" to P.gold
            is Prompt.GoFirst -> "⚑ You have the Initiative" to P.gold
            is Prompt.StrayShot -> "🎯 Your shot strays: pick which of your models takes it" to P.amber
            is Prompt.SoundRetreat -> "⚑ Morale Check failed" to P.amber
            is Prompt.GameOver -> "Game over" to P.gold
        }
        if (text.isNotEmpty() || tapNote.isNotEmpty()) Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (color == P.amber) Pill("!", P.amber, filled = true)
            Text(if (tapNote.isNotEmpty() && prompt !is Prompt.GameOver) tapNote else text, color = if (tapNote.isNotEmpty()) P.crimson else color, fontSize = 12.sp, maxLines = 2, modifier = Modifier.weight(1f))
        }
        val m = Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, bottom = 10.dp)
        when (prompt) {
            is Prompt.PickAction -> {} // the action list carries its own confirm buttons
            is Prompt.Deploy -> TacticalButton(if (prompt.redeploy) "✓ Keep the rest" else "⚡ Deploy rest", { if (!stale()) s.deployRest() }, m, filled = false)
            is Prompt.SpendOnInjury -> TacticalButton("🎲 Injury", {
                if (!stale()) s.spendOnInjury(tc.engine.sim.InjurySpend(InjuryDraft.extra, InjuryDraft.bloodbath))
                InjuryDraft.extra = 0; InjuryDraft.bloodbath = false
            }, m)
            is Prompt.GameOver -> Row(m, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TacticalButton("↻ Restart", onRestart, Modifier.weight(1f), filled = false)
                TacticalButton(if (Holder.lastWasQuick) "Quick match again" else "New game", onExit, Modifier.weight(1f))
            }
            else -> {}
        }
    }
}

// ---------------------------------------------------------------- log and units tabs

private val NAME = Regex("([^#\\n]+?)#(\\d+)\\(([AB])\\)")

private fun styledLine(line: String, view: ViewState): AnnotatedString = buildAnnotatedString {
    var last = 0
    for (m in NAME.findAll(line)) {
        append(line.substring(last, m.range.first))
        val mine = view.models.firstOrNull { it.id == m.groupValues[2].toInt() }?.mine
        val raw = m.groupValues[1]
        // the regex also swallows leading words ("goes to Brazen Bull"); keep only the trailing model name
        val full = view.models.firstOrNull { it.id == m.groupValues[2].toInt() }?.name ?: raw
        val idx = raw.lastIndexOf(full)
        append(if (idx > 0) raw.substring(0, idx) else "")
        withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = if (mine == true) Color(0xFF7FB2DD) else Color(0xFFE07A7A))) { append(full) }
        last = m.range.last + 1
    }
    append(line.substring(last))
}

@Composable
private fun LogBody(view: ViewState) {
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
            if (line.startsWith("---") || line.startsWith("===")) {
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.width(10.dp).height(1.dp).background(P.brass))
                    Text(line.trim('-', '=', ' ').uppercase(), color = P.brass, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
                    Box(Modifier.weight(1f).height(1.dp).background(P.brass.copy(alpha = 0.5f)))
                }
            } else {
                Text(styledLine(line, view), color = if (line.startsWith("  ")) P.ash else P.bone, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun UnitsBody(view: ViewState, sel: Int?, setSel: (Int?) -> Unit) {
    val sorted = remember(view.models) { view.models.sortedWith(compareByDescending<ModelView> { it.mine }.thenBy { it.id }) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(sorted, key = { it.id }) { m ->
            Row(
                Modifier.fillMaxWidth().panel(m.id == sel).clickable { setSel(if (m.id == sel) null else m.id) }.padding(10.dp).heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                TokenBadge(m.glyph.toString(), m.mine, 30.dp, dim = !m.alive || m.down || m.activated)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(m.name, color = if (m.alive) P.bone else P.muted, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif, maxLines = 1)
                    Text("${m.cost} ducats • Move ${m.move}\"", color = P.ash, fontSize = 11.sp)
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
        Text("ACTIONS", color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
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

/** Datasheet of a unit: stats, current state and equipment. Shown in the right-hand panel while a unit is previewed. */
@Composable
internal fun UnitSheet(m: ModelView, modifier: Modifier = Modifier, act: tc.engine.play.ActiveInfo? = null) {
    Column(modifier.fillMaxWidth().panel(true).padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TokenBadge(m.glyph.toString(), m.mine, 28.dp, dim = !m.alive || m.down)
            Column(Modifier.weight(1f)) {
                Text(m.name, color = P.bone, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif, fontSize = 13.sp)
                Text(listOfNotNull(m.entryName?.let { "($it)" }, "${m.cost} ◈").joinToString(" · "), color = P.ash, fontSize = 11.sp)
            }
            if (m.alive) UnitFigure(m.modelId, 56.dp, look = m.look, moving = !m.down)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Stat("👣", "${m.move}\"")
            Stat("🏹", dice(m.ranged))
            Stat("⚔", dice(m.meleeDice))
            Stat("🛡", "${m.armour}")
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
            when {
                !m.alive -> Pill("☠", P.crimson)
                m.down -> Pill("⤓ Down", P.amber)
                else -> Pill("♥", P.moss)
            }
            // APP-43 E3: markers and other effects are listed below with their rules; a spent TOUGH is one of them
            if (m.tough && !m.toughUsed) Pill("✚ Tough", P.moss)
            if (m.activated) Pill("✓ acted", P.ash)
            if (m.flying) Pill("🪽 Flying", P.blue)
            // this Activation so far (APP-27: moved here from the banner over the actions)
            if (act != null) {
                if (act.standingUp) Pill("Stood up", P.amber)
                if (act.moved) Pill("Moved", P.ash)
                if (act.dashed) Pill("Dashed", P.amber)
                if (act.shot) Pill("Shot", P.ash)
                if (act.fought) Pill("Fought", P.ash)
            }
        }
        // APP-43 E3: what is on the model now: icon, name, count, how long it lasts; a tap shows the rule
        if (m.effects.isNotEmpty()) {
            SheetHeading("EFFECTS")
            m.effects.forEach { e -> EffectRow(m.id, e) }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(P.hair))
        var info by remember(m.id) { mutableStateOf<String?>(null) }
        info?.let { ItemInfoDialog(Holder.data, it) { info = null } }
        if (m.keywords.isNotEmpty()) Text(m.keywords.joinToString(" · "), color = P.muted, fontSize = 10.sp)
        val ranges = m.weaponInfo.toMap()
        if (m.weaponRefs.isNotEmpty()) {
            SheetHeading("WEAPONS")
            m.weaponRefs.forEach { w ->
                val r = ranges[w.name]
                InfoRow((if (r == null) "⚔ " else "🏹 ") + w.name + (if (r != null) "  $r\"" else ""), { info = w.id })
            }
        } else m.weaponInfo.forEach { (n, r) -> Text((if (r == null) "⚔ " else "🏹 ") + n + (if (r != null) "  $r\"" else ""), color = P.bone, fontSize = 11.sp) }
        if (m.gearRefs.isNotEmpty()) {
            SheetHeading("EQUIPMENT")
            m.gearRefs.forEach { g -> InfoRow("🎒 " + g.name, { info = g.id }) }
        }
        // the model's printed abilities: tap one to read its rules
        if (m.abilityInfo.isNotEmpty()) {
            // powers bought from a list of their own (Goetic Powers, Grail Strains, ...) under that list name, as the books print them
            val (own, rest) = m.abilityInfo.partition { it.group == null }
            if (own.isNotEmpty()) SheetHeading("ABILITIES")
            own.forEach { a -> AbilityRow(m.id, a.name, a.text) }
            rest.groupBy { it.group!! }.forEach { (g, rs) -> SheetHeading(g.uppercase()); rs.forEach { a -> AbilityRow(m.id, a.name, a.text) } }
        } else if (m.abilities.isNotEmpty()) {
            SheetHeading("ABILITIES")
            Text("✦ " + m.abilities.joinToString(", "), color = P.ash, fontSize = 11.sp)
        }
    }
}

@Composable
private fun SheetHeading(text: String) = Text(text, color = P.muted, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em, modifier = Modifier.padding(top = 2.dp))

/** A weapon or item line with an ⓘ that opens the same panel the warband builder has. */
@Composable
private fun InfoRow(text: String, onInfo: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onInfo), verticalAlignment = Alignment.CenterVertically) {
        Text(text, color = P.bone, fontSize = 11.sp, modifier = Modifier.weight(1f))
        Text("ⓘ", color = P.brass, fontSize = 15.sp, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
    }
}

/** APP-43 E3: one status effect: its icon in the kind's colour, name and count, how long it lasts and who gives it; the rule once tapped. */
@Composable
private fun EffectRow(modelId: Int, e: tc.engine.play.StatusEffect) {
    var open by remember(modelId, e.id) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().clickable(enabled = e.text.isNotEmpty()) { open = !open }, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(e.icon, color = effectColor(e.kind), fontSize = 12.sp)
            Text(e.label + if (e.count > 0) " ${e.count}" else "", color = P.bone, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Text(listOf(e.until.words, e.source).filter { it.isNotEmpty() }.joinToString(" · "), color = P.ash, fontSize = 10.sp, modifier = Modifier.weight(1f))
            if (e.text.isNotEmpty()) Text(if (open) "▴" else "▾", color = P.ash, fontSize = 11.sp)
        }
        if (open) Text(e.ruleName + ": " + e.text, color = P.ash, fontSize = 11.sp)
    }
}

/** An ability: the name, and its rules text once tapped. */
@Composable
private fun AbilityRow(modelId: Int, name: String, text: String) {
    var open by remember(modelId, name) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().clickable(enabled = text.isNotEmpty()) { open = !open }, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("✦ $name", color = P.bone, fontSize = 11.sp, modifier = Modifier.weight(1f))
            if (text.isNotEmpty()) Text(if (open) "▴" else "▾", color = P.ash, fontSize = 11.sp)
        }
        if (open) Text(text, color = P.ash, fontSize = 11.sp)
    }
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
        Text(icon, fontSize = 13.sp)
        Text(value, color = P.bone, fontWeight = FontWeight.Bold, fontSize = 13.sp)
    }
}

/** One row of the ACTION list, also used for the target list under it. */
@Composable
private fun MenuRow(icon: String, label: String, sub: String?, selected: Boolean, trailing: (@Composable () -> Unit)?, danger: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().panel(selected).clickable(onClick = onClick).padding(12.dp).heightIn(min = 40.dp),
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
    Column(Modifier.fillMaxWidth().panel(armed).clickable { onToggle() }.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(if (armed) "♥ BLACK HEART: READY" else "♥ BLACK HEART", color = P.brass, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        Text(if (armed) "+1 DICE on this model's next Success Roll, paid with 1 Sin Marker ($sin in the pool). Tap to take it back." else "Tap to cast it now: +1 DICE on this model's next Success Roll for 1 Sin Marker ($sin in the pool), without being asked.", color = P.ash, fontSize = 12.sp)
    }
}

/** Lets the player set Blessing Markers aside for the next Success Roll of the active model. */
@Composable
private fun BlessingSetAside(markers: Int, chosen: Int, onPick: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth().panel(chosen > 0).padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("✦ BLESSING MARKERS ($markers)", color = BLESSING_GOLD, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        Text("Set aside markers for this model's next Success Roll (+1 DICE each), without being asked.", color = P.ash, fontSize = 12.sp)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (n in 0..markers.coerceAtMost(6)) {
                Box(Modifier.panel(n == chosen).clickable { onPick(n) }.padding(horizontal = 14.dp, vertical = 8.dp)) {
                    Text(if (n == 0) "None" else "+$n", color = P.bone, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- casting: spell, then target, then the resources to spend

/** Spells that are attacks aimed like a ranged attack: their targets are marked on the map and shown with range and the chance to hit. */
private val ATTACK_SPELLS = setOf("burning-inferno", "necrotic-gaze", "light-of-samael", "fools-reward", "hellfire-spit")

private fun spellName(spell: String): String =
    (Holder.data.rules[spell]?.name ?: spell.split('-').joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }).substringBefore(" (")

@Composable
private fun CastFlow(
    p: Prompt.PickAction, view: ViewState, armed: Action?, setArmed: (Action?) -> Unit,
    castSpell: String?, setCastSpell: (String?) -> Unit, castTgt: Pair<Int, String>?, setCastTgt: (Pair<Int, String>?) -> Unit,
    stale: () -> Boolean, s: tc.engine.play.InteractiveSession,
) {
    val armedCast = armed as? Action.Cast
    val spell = armedCast?.spell ?: castSpell
    fun dist(id: Int): Int? = view.model(id)?.pos?.let { q -> maxOf(Math.abs(q.x - p.active.pos.x), Math.abs(q.y - p.active.pos.y)) }

    // 1. the spell or special ACTION
    if (spell == null) {
        for ((sp, list) in p.casts.groupBy { it.action.spell }) {
            // a rule of this model the simulator does not play: named, with "not simulated" instead of odds, and it cannot be taken
            if (list.first().notSimulated != null) { MenuRow("✕", list.first().label, "Not simulated: no odds, cannot be taken here", false, null) {}; continue }
            val costs = list.map { it.cost }.distinct().sorted()
            val sub = when {
                costs.all { it == 0 } -> "Special ACTION; a failed Risky roll ends the activation"
                costs.size == 1 -> "Costs ${costs[0]} Sin Marker(s)"
                else -> "Costs ${costs.first()}-${costs.last()} Sin Markers, you choose"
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
    val tgt = armedCast?.let { it.targetId to it.cmd } ?: castTgt ?: targets.singleOrNull()
    if (tgt == null) {
        if (attack) Text("Pick a target here or tap it on the map. Range and line of sight are checked.", color = P.ash, fontSize = 11.sp)
        for (t in targets) {
            val cheapest = ofSpell.filter { it.action.targetId == t.first && it.action.cmd == t.second }.minByOrNull { it.cost } ?: continue
            val target = t.first.takeIf { it >= 0 }?.let { view.model(it) }
            val d = if (t.first >= 0) dist(t.first) else null
            // the side panel shows no numbers: the odds are on the map and in the calculations window
            val roll = cheapest.test?.let { "Success Roll" } ?: cheapest.area?.let { "${it.rows.size} affected" }
            val sub = listOfNotNull(if (attack && d != null) "$d\" away, in line of sight" else null, roll).joinToString(" • ").ifEmpty { null }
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
    } else if (prices.firstOrNull()?.label?.contains(':') == true || tgt.second.isNotEmpty()) Text(prices.first().label, color = P.bone, fontSize = 12.sp)
    if (prices.size > 1) Text("How many Sin Markers to spend?", color = P.ash, fontSize = 11.sp)
    for (c in prices) {
        val isArmed = armed == c.action
        val title = if (c.cost == 0) "Take the ACTION" else "Spend ${c.cost} Sin Marker${if (c.cost == 1) "" else "s"}"
        val sub = listOfNotNull(if (c.test != null) "Success Roll" else null, c.stats?.let { "attack" }, c.area?.let { "${it.rows.size} affected" }).joinToString(" • ").ifEmpty { null }
        MenuRow("✦", title, sub, isArmed, null) {
            if (stale()) return@MenuRow
            if (isArmed) s.act(c.action) else setArmed(c.action)
        }
        if (isArmed) {
            ExplainToggle(c.explain)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                TacticalButton(if (c.cost > 0) "Cast" else "Take ACTION", { if (!stale()) s.act(c.action) }, Modifier.weight(1f))
                TacticalButton("✕", { setArmed(null) }, Modifier.width(56.dp), color = P.crimson, filled = false)
            }
        }
    }
}

/** The Altar of Torment prompts (kept apart: ActionBody is already at the size limit of a method). */
@Composable
private fun AltarPrompts(s: InteractiveSession, p: Prompt, view: ViewState, stale: () -> Boolean) {
    if (p is Prompt.PainEngine) Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val c = view.model(p.carrier.id)
            Text("PAIN ENGINE", color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
            Text("${c?.name ?: "A model"} carries an Altar of Torment. You can torture one of your ${p.wretched} Wretched on it before deployment: it leaves your warband for the whole game (it is not a casualty), and the Altar then holds a Tortured model that your DEMONIC models can Wrack with Pain for Sin Markers.", color = P.bone)
            Box(Modifier.fillMaxWidth().panel(false).clickable { if (!stale()) s.painEngine(true) }.padding(14.dp)) {
                Column {
                    Text("Torture a Wretched", color = P.bone, fontWeight = FontWeight.Bold)
                    Text("The cheapest Wretched is taken", color = P.ash, fontSize = 12.sp)
                }
            }
            Box(Modifier.fillMaxWidth().panel(false).clickable { if (!stale()) s.painEngine(false) }.padding(14.dp)) {
                Column {
                    Text("Leave the Altar empty", color = P.bone, fontWeight = FontWeight.Bold)
                    Text("A Wretched can still Submit to it during the game", color = P.ash, fontSize = 12.sp)
                }
            }
        }
    else if (p is Prompt.BreakOnWheel) Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // SIM-22 (Trench Pilgrims p.12, Procession of the Sacred Affliction p.26)
            val sn = view.model(p.shrine.id)?.name ?: p.shrine.def.name
            Text("BROKEN ON THE WHEEL", color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
            Text("You can break one of these models on $sn's wheel before deployment. It leaves your warband for the whole game (it is not a casualty). While it is on the wheel, $sn has Armour 0, no TOUGH and no NEGATE SHRAPNEL, and treats Down as a Minor Hit. Its first Out of Action becomes No Effect and gives it back Armour -3, TOUGH and NEGATE SHRAPNEL.", color = P.bone)
            for (o in p.options) {
                val suggested = o.id == p.suggested?.id
                Box(Modifier.fillMaxWidth().panel(suggested).clickable { if (!stale()) s.breakOnWheel(o.id) }.padding(14.dp)) {
                    Column {
                        Text((view.model(o.id)?.name ?: o.def.name) + if (suggested) " (suggested)" else "", color = P.bone, fontWeight = FontWeight.Bold)
                        Text("${s.state.cost(o)} ducats", color = P.ash, fontSize = 12.sp)
                    }
                }
            }
            Box(Modifier.fillMaxWidth().panel(p.suggested == null).clickable { if (!stale()) s.breakOnWheel(null) }.padding(14.dp)) {
                Text("Break no one" + if (p.suggested == null) " (suggested)" else "", color = P.bone, fontWeight = FontWeight.Bold)
            }
        }
    else if (p is Prompt.RainingBloodTargets) {
            // APP-7 G5: the nearest enemies are picked; tap to change, then confirm
            var picked by remember(p) { mutableStateOf(p.suggested.toSet()) }
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("RAINING BLOOD", color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
                Text("Choose ${p.n} enem${if (p.n == 1) "y" else "ies"} within 18\" of ${view.model(p.caster.id)?.name ?: p.caster.def.name}: each takes a Blood Marker.", color = P.bone)
                for (c in p.candidates) {
                    val on = c.id in picked
                    val v = view.model(c.id)
                    Row(Modifier.fillMaxWidth().panel(on).clickable { picked = if (on) picked - c.id else if (picked.size < p.n) picked + c.id else picked }.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        v?.let { TokenBadge(it.glyph.toString(), it.mine, 18.dp) }
                        Text((if (on) "✓ " else "") + (v?.name ?: c.def.name) + (if (c.blood > 0) "  (${c.blood} Blood)" else ""), color = P.bone)
                    }
                }
                val ok = picked.size == p.n
                Box(Modifier.fillMaxWidth().panel(ok).clickable { if (ok && !stale()) s.chooseIds(p.candidates.map { it.id }.filter { it in picked }) }.padding(14.dp)) {
                    Text(if (ok) "Rain blood on these" else "Pick ${p.n - picked.size} more", color = if (ok) P.bone else P.muted, fontWeight = FontWeight.Bold)
                }
            }
        }
    else if (p is Prompt.RendDice) {
            // APP-7 G5: each die goes to a different model the line touches, one to the attacking model; the automatic pairing is the default
            var pick by remember(p) { mutableStateOf(p.suggested) }
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("REND THE WORLD", color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
                Text("Pair each D6 with a model the line touches: it takes that many Blood Markers. Each model takes one die at most, and one die must go to ${view.model(p.caster.id)?.name ?: p.caster.def.name}.", color = P.bone)
                p.dice.forEachIndexed { i, d ->
                    Text("D6 = $d", color = P.ash, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (c in p.candidates) {
                            val on = pick[i] == c.id
                            Box(Modifier.panel(on).clickable {
                                // taking a model from another die swaps the two dice
                                val j = pick.indexOf(c.id)
                                pick = pick.toMutableList().also { l -> if (j >= 0) l[j] = l[i]; l[i] = c.id }
                            }.padding(horizontal = 10.dp, vertical = 8.dp)) {
                                Text((view.model(c.id)?.name ?: c.def.name) + if (c.id == p.caster.id) " (caster)" else "", color = P.bone, fontSize = 12.sp)
                            }
                        }
                    }
                }
                val ok = p.caster.id in pick && pick.distinct().size == pick.size
                Box(Modifier.fillMaxWidth().panel(ok).clickable { if (ok && !stale()) s.chooseIds(pick) }.padding(14.dp)) {
                    Text(if (ok) "Place the Blood Markers" else "One die must go to the caster", color = if (ok) P.bone else P.muted, fontWeight = FontWeight.Bold)
                }
            }
        }
    else if (p is Prompt.EvadeChoice) Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val tn = view.model(p.target.id)?.name ?: p.target.def.name
            val cn = view.model(p.charger.id)?.name ?: p.charger.def.name
            Text("SKIRMISHER", color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
            Text("$cn charges $tn. $tn can evade: it moves D3\" and must end more than 1\" from every enemy.", color = P.bone)
            Text("Charger's chance to arrive: ${(p.stay * 100).toInt()}% if you stay, ${(p.evade * 100).toInt()}% if you evade.", color = P.ash, fontSize = 12.sp)
            Box(Modifier.fillMaxWidth().panel(p.suggested).clickable { if (!stale()) s.evade(true) }.padding(14.dp)) { Text("Evade" + if (p.suggested) " (suggested)" else "", color = P.bone, fontWeight = FontWeight.Bold) }
            Box(Modifier.fillMaxWidth().panel(!p.suggested).clickable { if (!stale()) s.evade(false) }.padding(14.dp)) { Text("Stay" + if (!p.suggested) " (suggested)" else "", color = P.bone, fontWeight = FontWeight.Bold) }
        }
    else if (p is Prompt.PuppetMove) Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // SIM-15 (Heretic Legions p.8, Heretic Naval Raiders p.22)
            val tn = view.model(p.target.id)?.name ?: p.target.def.name
            val command = p.what == tc.engine.play.HEGEMONS_WILL
            Text(if (command) "HEGEMON'S WILL: MOVE COMMAND" else "${p.what.uppercase()}: ${p.rolled}\"", color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
            Text(if (command) "$tn carries out a Move ACTION: tap a highlighted cell." else "Move $tn up to ${p.rolled}\" in a straight line: tap a highlighted cell. Enemies it moves away from make free strikes at it; Dangerous terrain and falls count.", color = P.bone)
            if (p.suggested != p.target.pos) Box(Modifier.fillMaxWidth().panel(true).clickable { if (!stale()) s.puppetMove(p.suggested) }.padding(14.dp)) { Text("Use the suggested cell (${p.suggested.x},${p.suggested.y})", color = P.bone, fontWeight = FontWeight.Bold) }
            if (!command) Box(Modifier.fillMaxWidth().panel(p.suggested == p.target.pos).clickable { if (!stale()) s.puppetMove(p.target.pos) }.padding(14.dp)) { Text("Leave it where it is", color = P.ash, fontWeight = FontWeight.Bold) }
        }
    else if (p is Prompt.SarcophagusMine) Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // SIM-15 (Heretic Legions p.14; Naval Raiders p.34), SIM-13 (Black Grail p.13)
            val bn = view.model(p.bearer.id)?.name ?: p.bearer.def.name
            val infernal = p.what == "Infernal Mine"
            Text(p.what.uppercase(), color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
            Text("An enemy finished a move within 3\" of " + (if (infernal) "the Infernal Mine of $bn" else bn) + ". Set it off? It hits ${p.foes} enem${if (p.foes == 1) "y" else "ies"} and ${p.friends} of your models" + (if (infernal) "." else ", and $bn goes Out of Action."), color = P.bone)
            Box(Modifier.fillMaxWidth().panel(p.suggested).clickable { if (!stale()) s.triggerMine(true) }.padding(14.dp)) { Text("Detonate" + if (p.suggested) " (suggested)" else "", color = P.bone, fontWeight = FontWeight.Bold) }
            Box(Modifier.fillMaxWidth().panel(!p.suggested).clickable { if (!stale()) s.triggerMine(false) }.padding(14.dp)) { Text("Not now" + if (!p.suggested) " (suggested)" else "", color = P.bone, fontWeight = FontWeight.Bold) }
        }
    else if (p is Prompt.SelfSacrifice) Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // SIM-13 (Black Grail p.9)
            val an = view.model(p.attacker.id)?.name ?: p.attacker.def.name; val tn = view.model(p.target.id)?.name ?: p.target.def.name
            Text("SELF SACRIFICE (VISCERA CANNON)", color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
            Text("$an has ${p.attacker.blood} Blood Marker(s) and $tn has ${p.target.markers} marker(s). Each Blood Marker you place on $an puts 1 Infection Marker on $tn.", color = P.bone)
            for (n in 0..p.max) Box(Modifier.fillMaxWidth().panel(n == p.suggested).clickable { if (!stale()) s.selfSacrifice(n) }.padding(14.dp)) {
                Text((if (n == 0) "None" else "$n Blood for $n Infection") + if (n == p.suggested) " (suggested)" else "", color = P.bone, fontWeight = FontWeight.Bold) }
        }
    else if (p is Prompt.LeaveMine) Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // SIM-15 (Heretic Naval Raiders p.34)
            Text("INFERNAL MINE", color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
            Text("The bomb landed at ${p.at.x},${p.at.y}. Exploding now it hits ${p.foes} enem${if (p.foes == 1) "y" else "ies"} and ${p.friends} of your models. Left as a mine, you can set it off when an enemy finishes a move within 3\", or with a Detonate ACTION.", color = P.bone)
            Box(Modifier.fillMaxWidth().panel(!p.suggested).clickable { if (!stale()) s.leaveMine(false) }.padding(14.dp)) { Text("Explode now" + if (!p.suggested) " (suggested)" else "", color = P.bone, fontWeight = FontWeight.Bold) }
            Box(Modifier.fillMaxWidth().panel(p.suggested).clickable { if (!stale()) s.leaveMine(true) }.padding(14.dp)) { Text("Leave it as a mine" + if (p.suggested) " (suggested)" else "", color = P.bone, fontWeight = FontWeight.Bold) }
        }
    else if (p is Prompt.Choose) Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // SIM-12: any rule with a short list of answers
            Text(p.card.title.uppercase(), color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
            Text(p.card.text, color = P.bone)
            p.card.options.forEachIndexed { i, o -> Box(Modifier.fillMaxWidth().panel(i == p.card.suggested).clickable { if (!stale()) s.choose(i) }.padding(14.dp)) {
                Text(o + if (i == p.card.suggested) " (suggested)" else "", color = P.bone, fontWeight = FontWeight.Bold) } }
        }
    else if (p is Prompt.ChooseCell) Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // SIM-12: any rule that asks for a place
            val c = p.card; val stay = c.stay
            Text(c.title.uppercase(), color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
            Text(c.text, color = P.bone)
            if (c.suggested != stay) Box(Modifier.fillMaxWidth().panel(true).clickable { if (!stale()) s.chooseCell(c.suggested) }.padding(14.dp)) { Text("Use the suggested cell (${c.suggested.x},${c.suggested.y})", color = P.bone, fontWeight = FontWeight.Bold) }
            if (stay != null) Box(Modifier.fillMaxWidth().panel(c.suggested == stay).clickable { if (!stale()) s.chooseCell(stay) }.padding(14.dp)) { Text(c.stayText, color = P.ash, fontWeight = FontWeight.Bold) }
        }
    else if (p is Prompt.FaithfulFollowers) Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // SIM-3 (Mercenaries p.7)
            val mn = view.model(p.model.id)?.name ?: p.model.def.name
            val kn = view.model(p.monk.id)?.name ?: p.monk.def.name
            val team = "faithful-followers" !in p.monk.def.abilities      // SIM-12: a Fireteam (Rulebook p.26)
            Text(if (team) "FIRETEAM" else "FAITHFUL FOLLOWERS", color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
            if (team) Text("$kn is in the same Fireteam as $mn and has not been Activated this Turn. Activate both together? They take their ACTIONS in any order and you switch freely, but if a failed roll, a RELOAD weapon or an injury ends one Activation, the other ends too. It uses both Activations.", color = P.bone)
            else Text("$kn stands within 1\" of $mn and has not been Activated this Turn. Activate both together? They take their ACTIONS in any order and you switch freely; if one Activation ends, the other carries on. It uses both Activations.", color = P.bone)
            Box(Modifier.fillMaxWidth().panel(true).clickable { if (!stale()) s.faithfulFollowers(true) }.padding(14.dp)) { Text("Activate both", color = P.bone, fontWeight = FontWeight.Bold) }
            Box(Modifier.fillMaxWidth().panel(false).clickable { if (!stale()) s.faithfulFollowers(false) }.padding(14.dp)) { Text("Only $mn ($kn can be Activated later)", color = P.ash, fontWeight = FontWeight.Bold) }
        }
    else if (p is Prompt.BloodFrenzy) Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // SIM-18: once a game (Heretic Naval Raiders p.17, Shark Tooth Talisman)
            val mn = view.model(p.model.id)?.name ?: p.model.def.name
            val tn = view.model(p.target.id)?.name ?: p.target.def.name
            val marked = p.marked.joinToString { view.model(it.id)?.name ?: it.def.name }
            fun pc(d: Double) = "${(d * 100).toInt()}%"
            Text("BLOOD FRENZY", color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
            Text("$marked within 1\" of $mn has Blood Markers. Once a game, its Shark Tooth Talisman can invoke a Blood Frenzy: +1 DICE to its Melee Attacks this Activation.", color = P.bone)
            Text("${p.weapon} at $tn: hit ${pc(p.hitWith)} with it, ${pc(p.hitWithout)} without; Down or worse ${pc(p.downWith)} with it, ${pc(p.downWithout)} without.", color = P.ash, fontSize = 12.sp)
            Box(Modifier.fillMaxWidth().panel(true).clickable { if (!stale()) s.bloodFrenzy(true) }.padding(14.dp)) { Text("Use", color = P.bone, fontWeight = FontWeight.Bold) }
            Box(Modifier.fillMaxWidth().panel(false).clickable { if (!stale()) s.bloodFrenzy(false) }.padding(14.dp)) { Text("Keep it (asked again in a later Activation)", color = P.ash, fontWeight = FontWeight.Bold) }
        }
    else if (p is Prompt.EvadeWhere) Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("EVADE: ${p.rolled}\"", color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
            Text("Tap a highlighted cell on the map to move there. If a model is left in the way, the charge goes to that model instead.", color = P.bone)
            Box(Modifier.fillMaxWidth().panel(true).clickable { if (!stale()) s.evadeTo(p.suggested) }.padding(14.dp)) { Text("Use the suggested cell (${p.suggested.x},${p.suggested.y})", color = P.bone, fontWeight = FontWeight.Bold) }
        }
    else if (p is Prompt.RapidRedeploy) Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("RAPID REDEPLOYMENT", color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
            Text("Both warbands are on the table. Your Silahdar lets you pick up your models and place them again in your Deployment Zone.", color = P.bone)
            Box(Modifier.fillMaxWidth().panel(false).clickable { if (!stale()) s.rapidRedeploy(true) }.padding(14.dp)) { Text("Redeploy my models", color = P.bone, fontWeight = FontWeight.Bold) }
            Box(Modifier.fillMaxWidth().panel(false).clickable { if (!stale()) s.rapidRedeploy(false) }.padding(14.dp)) { Text("Keep them where they are", color = P.ash, fontWeight = FontWeight.Bold) }
        }
    else if (p is Prompt.DeployAltar) Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("ALTAR OF TORMENT", color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
            Text("Set the Altar anywhere wholly inside your Deployment Zone. It is a 60mm block of impassable terrain; tap the top-left cell of where it should stand.", color = P.bone)
        }
    else if (p is Prompt.WrackWithPain) {
            var dice by remember(p) { mutableStateOf(3) }
            var blood by remember(p) { mutableStateOf(0) }
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("WRACK WITH PAIN", color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
                Text("Injury Roll for the Tortured ${p.victim.def.name} (armour -${p.armour}): +INJURY DICE as you choose. Each of the first (up to 3) dice puts 2 Sin Markers next to the Altar; Out of Action (9 or more) ends the torture, 7 or 8 counts as a Minor Hit. The Altar holds ${p.sin} Sin Marker(s) and ${p.blood} Blood Marker(s).", color = P.bone)
                val odds = remember(p, dice, blood) { tc.engine.dice.Injury.distribution(dice + blood, -p.armour).probs.filter { tc.engine.dice.Injury.classify(it.key) == tc.engine.dice.InjuryOutcome.OUT_OF_ACTION }.values.sumOf { it.toDouble() } }
                Text("INJURY DICE added (2 Sin Markers each)", color = P.ash, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (n in 0..3) Box(Modifier.panel(dice == n).clickable { dice = n }.padding(horizontal = 18.dp, vertical = 10.dp)) { Text("+$n", color = P.bone, fontWeight = FontWeight.Bold) }
                }
                if (p.blood > 0) {
                    Text("Blood Markers spent for +INJURY DICE (no Sin Markers)", color = P.ash, fontSize = 12.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (n in 0..p.blood) Box(Modifier.panel(blood == n).clickable { blood = n }.padding(horizontal = 18.dp, vertical = 10.dp)) { Text("$n", color = P.bone, fontWeight = FontWeight.Bold) }
                    }
                }
                Text("Chance the Tortured model dies: ${Math.round(odds * 100)}%", color = P.bone, fontWeight = FontWeight.Bold)
                Box(Modifier.fillMaxWidth().panel(false).clickable { if (!stale()) s.wrack(dice, blood) }.padding(14.dp)) {
                    Column {
                        Text("Wrack: ${2 * dice} Sin Markers", color = P.bone, fontWeight = FontWeight.Bold)
                        Text("+${dice + blood} INJURY DICE on the roll", color = P.ash, fontSize = 12.sp)
                    }
                }
            }
        }
}

/** The Silk Bed of Sloth prompts (Taedium Operandi, Morphean Mind, Iscariot's Rope). */
@Composable
private fun SlothPrompts(s: InteractiveSession, p: Prompt, view: ViewState, stale: () -> Boolean) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when (p) {
            is Prompt.TaediumOperandi -> {
                Text("TAEDIUM OPERANDI", color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
                Text("${view.model(p.model.id)?.name ?: p.model.def.name} is about to roll: ${p.what}. Once this Activation you can make it a Risky Success Roll (a failure ends the Activation) and place ${p.sin} Sin Marker(s) next to it. The roll passes ${(p.chance * 100).toInt()}% of the time.", color = P.bone)
                Box(Modifier.fillMaxWidth().panel(false).clickable { if (!stale()) s.taediumOperandi(true) }.padding(14.dp)) { Text("Make it Risky: +${p.sin} Sin", color = P.bone, fontWeight = FontWeight.Bold) }
                Box(Modifier.fillMaxWidth().panel(false).clickable { if (!stale()) s.taediumOperandi(false) }.padding(14.dp)) { Text("Roll normally", color = P.ash, fontWeight = FontWeight.Bold) }
            }
            is Prompt.MorpheanMind -> {
                Text("MORPHEAN MIND", color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
                Text("You would hold the Initiative this Turn. Give it to your opponent and pick an enemy model that cannot be the first one they Activate, or keep it.", color = P.bone)
                for (e in p.enemies) Box(Modifier.fillMaxWidth().panel(false).clickable { if (!stale()) s.morpheanMind(e.id) }.padding(14.dp)) {
                    Column {
                        Text("Give it away, bar ${view.model(e.id)?.name ?: e.def.name}", color = P.bone, fontWeight = FontWeight.Bold)
                        Text("${e.blood} Blood Marker(s)", color = P.ash, fontSize = 12.sp)
                    }
                }
                Box(Modifier.fillMaxWidth().panel(false).clickable { if (!stale()) s.morpheanMind(-1) }.padding(14.dp)) { Text("Keep the Initiative", color = P.ash, fontWeight = FontWeight.Bold) }
            }
            is Prompt.Unsummon -> {
                Text("ISCARIOT'S ROPE", color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
                Text("${view.model(p.model.id)?.name ?: p.model.def.name} is in peril (${if (p.model.status == tc.engine.sim.Status.DOWN) "Down, " else ""}${p.model.blood} Blood Marker(s)). Unsummon it back to Hell, taking it Out of Action now?", color = P.bone)
                Box(Modifier.fillMaxWidth().panel(false).clickable { if (!stale()) s.unsummon(true) }.padding(14.dp)) { Text("Unsummon", color = P.bone, fontWeight = FontWeight.Bold) }
                Box(Modifier.fillMaxWidth().panel(false).clickable { if (!stale()) s.unsummon(false) }.padding(14.dp)) { Text("Stay", color = P.ash, fontWeight = FontWeight.Bold) }
            }
            else -> {}
        }
    }
}

/** The Black Klismos of Envy prompts (Petty Noble, Meat Shield, Mercurial Blade). */
@Composable
private fun EnvyPrompts(s: InteractiveSession, p: Prompt, view: ViewState, stale: () -> Boolean) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when (p) {
            is Prompt.PettyNoble -> {
                Text("PETTY NOBLE", color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
                Text("A new Turn begins. Your Hell Knights with the fewest Sin Markers are tied: pick the one that gains a Sin Marker (it hits harder from 3 Sin Markers up).", color = P.bone)
                for (k in p.tied) Box(Modifier.fillMaxWidth().panel(false).clickable { if (!stale()) s.pettyNoble(k) }.padding(14.dp)) {
                    Column {
                        Text(view.model(k.id)?.name ?: k.def.name, color = P.bone, fontWeight = FontWeight.Bold)
                        Text("${k.sin} Sin Marker(s) now", color = P.ash, fontSize = 12.sp)
                    }
                }
            }
            is Prompt.MeatShield -> {
                Text(p.rule.uppercase(), color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
                Text("${p.attacker.def.name} hit your ${p.target.def.name}. A friendly ${p.wretched.def.name} is within 1\": it can take the hit and make the Injury Roll in its place.", color = P.bone)
                Box(Modifier.fillMaxWidth().panel(false).clickable { if (!stale()) s.meatShield(true) }.padding(14.dp)) {
                    Column {
                        Text("Let ${p.wretched.def.name} take it", color = P.bone, fontWeight = FontWeight.Bold)
                        Text("The Injury Roll is made for ${p.wretched.def.name}", color = P.ash, fontSize = 12.sp)
                    }
                }
                Box(Modifier.fillMaxWidth().panel(false).clickable { if (!stale()) s.meatShield(false) }.padding(14.dp)) {
                    Column {
                        Text("Take the hit yourself", color = P.bone, fontWeight = FontWeight.Bold)
                        Text("The Injury Roll is made for ${p.target.def.name}", color = P.ash, fontSize = 12.sp)
                    }
                }
            }
            is Prompt.FavourOfTheLord -> {
                Text("FAVOUR OF THE LORD", color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
                Text("A new Turn begins. Place 1 Blessing Marker next to one of your models.", color = P.bone)
                for (k in p.options) Box(Modifier.fillMaxWidth().panel(false).clickable { if (!stale()) s.favourOfTheLord(k) }.padding(14.dp)) {
                    Column {
                        Text(view.model(k.id)?.name ?: k.def.name, color = P.bone, fontWeight = FontWeight.Bold)
                        Text("${k.blessing} Blessing Marker(s) now", color = P.ash, fontSize = 12.sp)
                    }
                }
                Box(Modifier.fillMaxWidth().panel(false).clickable { if (!stale()) s.favourOfTheLord(null) }.padding(14.dp)) { Text("Place none", color = P.ash, fontWeight = FontWeight.Bold) }
            }
            is Prompt.BlessedIcon -> {
                Text("BLESSED ICON", color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
                Text("${view.model(p.model.id)?.name ?: p.model.def.name} failed a Risky Success Roll (${p.what}). Once a game its Blessed Icon can keep the Activation going.", color = P.bone)
                Box(Modifier.fillMaxWidth().panel(false).clickable { if (!stale()) s.blessedIcon(true) }.padding(14.dp)) { Text("Use the Icon: keep activating", color = P.bone, fontWeight = FontWeight.Bold) }
                Box(Modifier.fillMaxWidth().panel(false).clickable { if (!stale()) s.blessedIcon(false) }.padding(14.dp)) { Text("Save it: the Activation ends", color = P.ash, fontWeight = FontWeight.Bold) }
            }
            is Prompt.MercurialBlade -> {
                Text("MERCURIAL BLADE", color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
                Text("Your Lying Knife attacks ${p.target.def.name}. Pick one Keyword of a Melee Weapon it carries to add to this attack only.", color = P.bone)
                p.options.forEachIndexed { i, o -> Box(Modifier.fillMaxWidth().panel(false).clickable { if (!stale()) s.mercurialBlade(i) }.padding(14.dp)) { Text(o, color = P.bone, fontWeight = FontWeight.Bold) } }
                Box(Modifier.fillMaxWidth().panel(false).clickable { if (!stale()) s.mercurialBlade(-1) }.padding(14.dp)) { Text("Borrow nothing", color = P.ash, fontWeight = FontWeight.Bold) }
            }
            else -> {}
        }
    }
}
