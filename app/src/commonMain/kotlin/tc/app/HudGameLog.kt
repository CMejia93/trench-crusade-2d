package tc.app

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import tc.engine.i18n.Tr
import tc.engine.play.GameLog
import tc.engine.play.GameDriver
import tc.engine.play.InteractiveSession
import tc.engine.play.LogAction
import tc.engine.play.LogActivation
import tc.engine.play.LogTurn
import tc.engine.play.ViewState

/**
 * APP-92: [turns] cut by [f], as the roll history filters (APP-52): Mine and Opponent keep the Activations of that side's models, a model keeps the
 * Activations it took part in (acting or acted on). Turns left empty are dropped.
 */
internal fun filterLog(turns: List<LogTurn>, view: ViewState, f: RollFilter, modelId: Int? = null): List<LogTurn> {
    if (f == RollFilter.ALL) return turns
    val keep: (LogActivation) -> Boolean = when (f) {
        RollFilter.MINE -> { a -> view.model(a.actor)?.mine == true }
        RollFilter.THEIRS -> { a -> view.model(a.actor)?.mine == false }
        else -> { a -> modelId != null && modelId in a.models }
    }
    return turns.mapNotNull { t -> t.activations.filter(keep).takeIf { it.isNotEmpty() }?.let { LogTurn(t.turn, it) } }
}

/** The key of an Activation in the log's open set. */
internal fun logKey(a: LogActivation) = "${a.turn}/${a.no}"

/**
 * APP-92 (docs/plans/2026-12-17-app-92-structured-log.md): the structured log, newest Turn and Activation first. Each Activation is a header (its
 * number and model) that a tap folds or opens; the newest one starts open. Each action names who did what to whom with what, the modifiers its
 * rolls had and its result, then one link per roll behind it: a tap opens that roll's full calculation ([RollCard]) under the action. Filters:
 * All, Mine, Opponent, and Full text (the old line-by-line log, with every die).
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun StructuredLog(s: GameDriver, view: ViewState, modifier: Modifier = Modifier) {
    val latest = view.rolls.lastOrNull()?.id
    val rolls = remember(s, latest) { s.rollHistory() }
    val byId = remember(rolls) { rolls.associateBy { it.id } }
    val turns = remember(view.history, rolls) { GameLog.build(view.history, rolls) { id -> view.model(id)?.name ?: "#$id" } }
    var filter by remember { mutableStateOf(RollFilter.ALL) }
    var text by remember { mutableStateOf(false) }
    val newest = turns.lastOrNull()?.activations?.lastOrNull()?.let(::logKey)
    var toggled by remember { mutableStateOf(setOf<String>()) }
    var openRolls by remember { mutableStateOf(setOf<Int>()) }
    val shown = remember(turns, filter, view.models) { filterLog(turns, view, filter).asReversed() }
    Column(modifier) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val chips = listOf(RollFilter.ALL to Tr.t("ui.hud.filter.all"), RollFilter.MINE to Tr.t("ui.hud.filter.mine"), RollFilter.THEIRS to Tr.t("ui.hud.filter.theirs"))
            chips.forEach { (f, label) -> LogChip(label, !text && filter == f) { text = false; filter = f } }
            LogChip(Tr.t("ui.log.text"), text) { text = true }
        }
        if (text) { Box(Modifier.weight(1f).fillMaxWidth()) { LogBody(view) }; return@Column }
        if (shown.isEmpty()) Text("—", color = P.muted, fontSize = 14.sp, modifier = Modifier.padding(12.dp))
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            shown.forEach { t ->
                stickyHeader(key = "t${t.turn}") {
                    Text(Tr.t("ui.log.turn", "n" to t.turn), color = P.gold, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.fillMaxWidth().background(P.iron).padding(horizontal = 6.dp, vertical = 4.dp))
                }
                t.activations.asReversed().forEach { a ->
                    val key = logKey(a)
                    // the newest Activation starts open, the others folded; a tap flips either
                    val open = (key == newest) != (key in toggled)
                    item(key = "a$key") {
                        val m = view.model(a.actor)
                        Row(Modifier.fillMaxWidth().heightIn(min = 36.dp).clickable { toggled = if (key in toggled) toggled - key else toggled + key }.padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(if (open) "▾" else "▸", color = P.brass, fontSize = 12.sp)
                            m?.let { TokenBadge(it.glyph.toString(), it.mine, 18.dp) }
                            Text(if (a.no == 0) Tr.t("ui.log.before") else Tr.t("ui.log.activation", "n" to a.no, "model" to (m?.name ?: "#${a.actor}")),
                                color = P.brass, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.04.em, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            Text("${a.actions.size}", color = P.muted, fontSize = 11.sp)
                        }
                    }
                    if (open) a.actions.forEachIndexed { i, act ->
                        item(key = "a$key/$i") {
                            LogActionRow(act, view, openRolls, { id -> byId[id]?.titleText }, toggleRoll = { id -> openRolls = if (id in openRolls) openRolls - id else openRolls + id }) { id ->
                                byId[id]?.let { e -> Box(Modifier.padding(top = 3.dp).clickable { openRolls = openRolls - id }) { RollCard(e, view) } }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** One action of the log: the line, its result, its modifiers and its roll links (an open link shows [rollCard] under it). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LogActionRow(a: LogAction, view: ViewState, openRolls: Set<Int>, titleOf: (Int) -> String?, toggleRoll: (Int) -> Unit, rollCard: @Composable (Int) -> Unit) {
    val mine = view.model(a.actor)?.mine
    Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 4.dp, bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(a.text, color = when (mine) { true -> P.bone; false -> P.bone.copy(alpha = 0.85f); null -> P.ash }, fontSize = 12.sp, modifier = Modifier.weight(1f))
            if (a.reaction) Text(Tr.t("ui.log.reaction"), color = P.ash, fontSize = 10.sp)
            if (a.result.isNotEmpty()) Pill(a.result, P.brass)
        }
        a.modifiers.forEach { Text("· $it", color = P.ash, fontSize = 11.sp) }
        // APP-157: the markers this action placed or removed
        if (a.markers.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            a.markers.forEach { Pill(it.text, markerColor(it.kind)) }
        }
        if (a.rollIds.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            a.rollIds.forEach { id ->
                LogChip("🎲 " + (titleOf(id) ?: "#$id"), id in openRolls) { toggleRoll(id) }
            }
        }
        a.rollIds.filter { it in openRolls }.forEach { rollCard(it) }
    }
}

/** APP-157: the pill colour of a marker kind: Blood and Infection crimson, Sin amber, Blessing gold. */
internal fun markerColor(k: tc.engine.play.MarkerKind) = when (k) {
    tc.engine.play.MarkerKind.BLOOD, tc.engine.play.MarkerKind.INFECTION -> P.crimson
    tc.engine.play.MarkerKind.SIN -> P.amber
    tc.engine.play.MarkerKind.BLESSING -> P.gold
}

@Composable
private fun LogChip(label: String, on: Boolean, onClick: () -> Unit) {
    Text(label, color = if (on) P.bg else P.bone, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
        modifier = Modifier.heightIn(min = 32.dp).clip(RoundedCornerShape(4.dp)).background(if (on) P.gold else P.iron).clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp))
}
