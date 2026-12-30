package tc.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tc.engine.i18n.Tr
import tc.engine.play.HistoryEntry
import tc.engine.play.ViewState
import tc.engine.sim.RollEvent

/**
 * APP-53 (docs/plans/2026-12-13-app-53-model-sheet.md): a model's full status now, opened from the map, its summary, the target row, the action bar or
 * the warbands panel, in the full-screen panel (APP-255; [modifier] places it): the parts of the unit's sheet ([UnitHead], [UnitEffects], [UnitKit],
 * [UnitRules]) and one list, "Actions" ([ModelTimeline]): what it did in its latest Activation (APP-59; highlighted while it goes on), each action followed
 * by the dice it rolled, and the earlier ones behind "All" (APP-196). One column in portrait; in landscape ([wide]) the figure, the stats and the actions
 * at the left, its weapons, kit and rules at the right, each scrolling on its own.
 */
@Composable
internal fun ModelSheet(id: Int, view: ViewState, modifier: Modifier = Modifier, wide: Boolean = false, onEye: (() -> Unit)? = null, onAllRolls: (() -> Unit)? = null) {
    val shape = RoundedCornerShape(6.dp)
    val m = view.model(id)
    val open = remember(id) { SheetOpen() }
    @Composable fun part(content: @Composable () -> Unit) =
        Column(Modifier.fillMaxWidth().panel(true).padding(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) { content() }
    Box(modifier.clip(shape).background(P.bg.copy(alpha = 0.97f), shape).border(1.dp, P.gold, shape)) {
        if (m == null) { Text("—", color = P.muted, fontSize = 14.sp, modifier = Modifier.padding(12.dp)); return@Box }
        val act = view.active.takeIf { m.id == view.activeId }
        if (wide) Row(Modifier.fillMaxWidth().padding(6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Column(Modifier.weight(0.39f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                part { UnitHead(m, act, full = true); if (onEye != null) EyeButton(onEye); UnitEffects(m, open) }
                ModelTimeline(id, view, onAllRolls)
            }
            // the panel's ✕ stands at the right of its top
            Column(Modifier.weight(0.61f).verticalScroll(rememberScrollState()).padding(end = CLOSE_ROOM - 6.dp)) { part { UnitKit(m, open); UnitRules(m, open) } }
        } else Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            part { UnitHead(m, act, full = true, end = CLOSE_ROOM); if (onEye != null) EyeButton(onEye); UnitKit(m, open); UnitEffects(m, open); UnitRules(m, open) }
            ModelTimeline(id, view, onAllRolls)
        }
    }
}

/** APP-59: what a model did in one Activation: its own, or a reaction during another model's. */
internal data class ActionGroup(val turn: Int, val activation: Int, val entries: List<HistoryEntry>) {
    val reaction get() = entries.all { it.reaction }
}

/** The Activations a model has acted in, newest first: each one's entries in the order they happened. */
internal fun actionsByActivation(history: List<HistoryEntry>, id: Int): List<ActionGroup> =
    history.filter { it.actor == id }.groupBy { it.turn to it.activation }
        .map { (k, es) -> ActionGroup(k.first, k.second, es) }
        .sortedWith(compareByDescending<ActionGroup> { it.turn }.thenByDescending { it.activation })

/** APP-142: an action of the model's and the dice it rolled ([HistoryEntry.rollIds], looked up in the rolls). */
internal data class TimelineEntry(val entry: HistoryEntry, val rolls: List<RollEvent>)

/** APP-142: one Activation of the model: its actions with their rolls, then its rolls of that turn that no action claims ([loose]). */
internal data class TimelineGroup(val turn: Int, val activation: Int, val reaction: Boolean, val entries: List<TimelineEntry>, val loose: List<RollEvent>)

/**
 * APP-142: the model's Activations, newest first, as [actionsByActivation] groups them, each action followed by its rolls. A roll the model took
 * part in (as the one rolling or the one rolled at) that no history entry claims, such as an Injury Roll or a test made on the opponent's
 * action, goes to the model's last group of that turn that began at or before it (by roll id), else to the first group of the turn; with no
 * group in that turn it is left out (the roll history holds it).
 */
internal fun timeline(history: List<HistoryEntry>, rolls: List<RollEvent>, id: Int): List<TimelineGroup> {
    val byId = rolls.associateBy { it.id }
    val claimed = history.flatMapTo(HashSet()) { it.rollIds }
    val groups = actionsByActivation(history, id)
    val first = groups.map { g -> g.entries.flatMap { it.rollIds }.minOrNull() }
    val loose = List(groups.size) { ArrayList<RollEvent>() }
    for (r in rolls.sortedBy { it.id }) {
        if (r.id in claimed || (r.actorId != id && r.targetId != id)) continue
        val ofTurn = groups.indices.filter { groups[it].turn == r.turn }
        if (ofTurn.isEmpty()) continue
        val at = ofTurn.filter { (first[it] ?: Int.MAX_VALUE) <= r.id }.maxByOrNull { first[it]!! } ?: ofTurn.minByOrNull { groups[it].activation }!!
        loose[at].add(r)
    }
    return groups.mapIndexed { i, g -> TimelineGroup(g.turn, g.activation, g.reaction, g.entries.map { e -> TimelineEntry(e, e.rollIds.mapNotNull { byId[it] }) }, loose[i]) }
}

/** APP-142: "Actions" and "Rolls" as one list; a roll line shows the dice's outcome, a tap opens its [RollCard] in place. APP-196: only the latest Activation shows until "All" is tapped. */
@Composable
private fun ModelTimeline(id: Int, view: ViewState, onAll: (() -> Unit)?) {
    val groups = remember(view.history, view.rolls, id) { timeline(view.history, view.rolls, id) }
    var open by remember { mutableStateOf(emptySet<Int>()) }
    var all by remember(id) { mutableStateOf(false) }
    // the current Activation is highlighted while the model is the active one
    val current = view.activeId == id
    @Composable fun rollLine(e: RollEvent) {
        if (e.id in open) Box(Modifier.padding(start = 10.dp).clickable { open = open - e.id }) { RollCard(e, view) }
        else Row(
            Modifier.fillMaxWidth().padding(start = 10.dp).heightIn(min = 32.dp).clickable { open = open + e.id }.testTag("sheet.roll"),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text("🎲", fontSize = 11.sp)
            Text(e.titleText, color = P.ash, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text(e.outcomeText, color = toneColor(e.tone), fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
    Column(Modifier.fillMaxWidth().panel(false).padding(6.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(Tr.t("ui.game.actions"), color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em, modifier = Modifier.weight(1f))
            // APP-52: the whole history, filtered on this model
            if (onAll != null) Text(Tr.t("ui.hud.allRolls"), color = P.brass, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.heightIn(min = 32.dp).clickable(onClick = onAll).padding(horizontal = 6.dp, vertical = 8.dp))
        }
        if (groups.isEmpty()) Text("—", color = P.muted, fontSize = 11.sp)
        (if (all) groups else groups.take(1)).forEach { g ->
            val now = current && g.turn == view.turn && g.activation == view.activationNo
            Column(
                Modifier.fillMaxWidth().then(if (now) Modifier.background(P.gold.copy(alpha = 0.12f)).padding(2.dp) else Modifier),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                val head = Tr.t(if (g.reaction) "ui.hud.turnReaction" else "ui.hud.turnActivation", "turn" to g.turn)
                Text(head + (if (now) " · " + Tr.t("ui.hud.now") else ""), color = if (now) P.gold else P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                g.entries.forEach { te ->
                    Text(te.entry.text, color = P.bone, fontSize = 11.sp)
                    te.rolls.forEach { rollLine(it) }
                }
                g.loose.forEach { rollLine(it) }
            }
        }
        if (groups.size > 1) Box(Modifier.fillMaxWidth().heightIn(min = 32.dp).clickable { all = !all }.testTag("sheet.all"), contentAlignment = Alignment.CenterStart) {
            Text(Tr.t("ui.sheet.allActivations", "n" to groups.size) + if (all) " ▴" else " ▾", color = P.brass, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
    }
}
