package tc.app

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import tc.engine.play.GameDriver
import tc.engine.play.InteractiveSession
import tc.engine.play.ViewState
import tc.engine.sim.RollEvent

/** APP-52: which rolls the history sheet lists. */
internal enum class RollFilter { ALL, MINE, THEIRS, MODEL }

/** True when the roll was made by one of the player's models (the target's side when nobody rolled), false for the opponent's, null when neither model is known. */
internal fun rollIsMine(e: RollEvent, view: ViewState): Boolean? = view.model(e.actorId ?: e.targetId ?: -1)?.mine

/** [rolls] (oldest first) cut by [f]; [modelId] is the model of [RollFilter.MODEL] (as the one rolling or the one rolled at). */
internal fun filterRolls(rolls: List<RollEvent>, view: ViewState, f: RollFilter, modelId: Int? = null): List<RollEvent> = when (f) {
    RollFilter.ALL -> rolls
    RollFilter.MINE -> rolls.filter { rollIsMine(it, view) == true }
    RollFilter.THEIRS -> rolls.filter { rollIsMine(it, view) == false }
    RollFilter.MODEL -> rolls.filter { modelId != null && (it.actorId == modelId || it.targetId == modelId) }
}

/** The rolls grouped by Turn, the newest Turn first and the newest roll first inside it. */
internal fun rollsByTurn(rolls: List<RollEvent>): List<Pair<Int, List<RollEvent>>> =
    rolls.groupBy { it.turn }.toList().sortedByDescending { it.first }.map { (t, es) -> t to es.asReversed() }

/**
 * APP-52 (docs/plans/2026-12-13-app-52-roll-history.md): every roll of the match, newest first under a sticky header per Turn; a tap expands a line
 * into its full [RollCard]. Filters: All, Mine, Opponent and, when it was opened from a model's sheet ([modelId]), that model. The caller's
 * [modifier] places it: the full-screen panel ([HudFullPanel], APP-255), the list at the right of the wide PC window, or the Classic layout's sheet. The list is read once on open and again when a new roll
 * arrives.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun RollHistorySheet(s: GameDriver, view: ViewState, modelId: Int?, onClose: (() -> Unit)?, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(6.dp)
    val latest = newestRoll(view)
    val all = remember(s, latest) { s.rollHistory() }
    var filter by remember(modelId) { mutableStateOf(if (modelId != null) RollFilter.MODEL else RollFilter.ALL) }
    var open by remember { mutableStateOf(setOf<Int>()) }
    val groups = remember(all, view.models, filter, modelId) { rollsByTurn(filterRolls(all, view, filter, modelId)) }
    Column(modifier.clip(shape).background(P.bg.copy(alpha = 0.97f), shape).border(1.dp, P.gold, shape)) {
        Row(Modifier.fillMaxWidth().padding(start = 10.dp, end = 4.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(Tr.t("ui.hud.diceHead", "n" to all.size), color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em, modifier = Modifier.weight(1f))
            if (onClose == null) Box(Modifier.heightIn(min = 44.dp)) else Box(Modifier.width(44.dp).heightIn(min = 44.dp).clickable(onClick = onClose), contentAlignment = Alignment.Center) { Text("✕", color = P.bone, fontSize = 16.sp) }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val chips = buildList {
                add(RollFilter.ALL to Tr.t("ui.hud.filter.all")); add(RollFilter.MINE to Tr.t("ui.hud.filter.mine")); add(RollFilter.THEIRS to Tr.t("ui.hud.filter.theirs"))
                if (modelId != null) add(RollFilter.MODEL to (view.model(modelId)?.name ?: Tr.t("ui.hud.filter.model")))
            }
            chips.forEach { (f, label) ->
                Text(label, color = if (filter == f) P.bg else P.bone, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.heightIn(min = 32.dp).clip(RoundedCornerShape(4.dp)).background(if (filter == f) P.gold else P.iron).clickable { filter = f }
                        .padding(horizontal = 10.dp, vertical = 7.dp))
            }
        }
        if (groups.isEmpty()) Text("—", color = P.muted, fontSize = 14.sp, modifier = Modifier.padding(12.dp))
        LazyColumn(Modifier.weight(1f, fill = false).fillMaxWidth(), contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            groups.forEach { (turn, es) ->
                stickyHeader(key = "t$turn") {
                    Text("Turn $turn", color = P.gold, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.fillMaxWidth().background(P.iron).padding(horizontal = 6.dp, vertical = 4.dp))
                }
                items(es.size, key = { es[it].id }) { i ->
                    val e = es[i]
                    if (e.id in open) Box(Modifier.clickable { open = open - e.id }) { RollCard(e, view) }
                    else RollLine(e, view, Modifier.clickable { open = open + e.id })
                }
            }
        }
    }
}

/** One roll as a line: who rolled at whom, its title and its outcome. */
@Composable
private fun RollLine(e: RollEvent, view: ViewState, modifier: Modifier) {
    Row(modifier.fillMaxWidth().heightIn(min = 32.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        view.model(e.actorId ?: -1)?.let { TokenBadge(it.glyph.toString(), it.mine, 18.dp) }
        e.targetId?.takeIf { it != e.actorId }?.let { t -> view.model(t)?.let { Text("→", color = P.ash, fontSize = 10.sp); TokenBadge(it.glyph.toString(), it.mine, 18.dp) } }
        Text(e.titleText, color = P.bone, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Pill(e.outcomeText, toneColor(e.tone))
    }
}
