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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
 * APP-53 (docs/plans/2026-12-13-app-53-model-sheet.md): a model's state now, opened from the map, the roster rail, the target card or the
 * action bar. A panel on the right in landscape (the map stays visible), a bottom sheet in portrait; the placement is the caller's (its
 * [modifier]), the content is the same: the unit's sheet ([UnitSheet]: stats, state, equipment, abilities), "Actions" (what it has done, by
 * Activation (APP-59), the current one first and highlighted) and "Rolls" (the last [ROLLS_SHOWN] rolls it took part in).
 */
@Composable
internal fun ModelSheet(id: Int, view: ViewState, onClose: () -> Unit, modifier: Modifier = Modifier, onAllRolls: (() -> Unit)? = null) {
    val shape = RoundedCornerShape(6.dp)
    val m = view.model(id)
    Column(modifier.clip(shape).background(P.bg.copy(alpha = 0.97f), shape).border(1.dp, P.gold, shape)) {
        Row(Modifier.fillMaxWidth().padding(start = 10.dp, end = 4.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(Tr.t("ui.hud.model"), color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em, modifier = Modifier.weight(1f))
            Box(Modifier.width(44.dp).heightIn(min = 44.dp).clickable(onClick = onClose), contentAlignment = Alignment.Center) { Text("✕", color = P.bone, fontSize = 16.sp) }
        }
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(start = 8.dp, end = 8.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (m == null) { Text("—", color = P.muted, fontSize = 14.sp); return@Column }
            UnitSheet(m, act = view.active.takeIf { m.id == view.activeId })
            ModelActions(id, view)
            ModelRolls(id, view, onAllRolls)
        }
    }
}

/** How many rolls the sheet lists (the roll history sheet, APP-52, holds the rest). */
internal const val ROLLS_SHOWN = 5

/** APP-59: what a model did in one Activation: its own, or a reaction during another model's. */
internal data class ActionGroup(val turn: Int, val activation: Int, val entries: List<HistoryEntry>) {
    val reaction get() = entries.all { it.reaction }
}

/** The Activations a model has acted in, newest first: each one's entries in the order they happened. */
internal fun actionsByActivation(history: List<HistoryEntry>, id: Int): List<ActionGroup> =
    history.filter { it.actor == id }.groupBy { it.turn to it.activation }
        .map { (k, es) -> ActionGroup(k.first, k.second, es) }
        .sortedWith(compareByDescending<ActionGroup> { it.turn }.thenByDescending { it.activation })

/** The last [n] rolls the model took part in (as the one rolling or the one rolled at), newest first. */
internal fun rollsOf(rolls: List<RollEvent>, id: Int, n: Int = ROLLS_SHOWN): List<RollEvent> =
    rolls.filter { it.actorId == id || it.targetId == id }.takeLast(n).asReversed()

@Composable
private fun ModelActions(id: Int, view: ViewState) {
    val groups = remember(view.history, id) { actionsByActivation(view.history, id) }
    // the current Activation is highlighted while the model is the active one
    val current = view.activeId == id
    Column(Modifier.fillMaxWidth().panel(false).padding(8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(Tr.t("ui.game.actions"), color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
        if (groups.isEmpty()) Text("—", color = P.muted, fontSize = 11.sp)
        groups.forEach { g ->
            val now = current && g.turn == view.turn && g.activation == view.activationNo
            Column(
                Modifier.fillMaxWidth().then(if (now) Modifier.background(P.gold.copy(alpha = 0.12f)).padding(2.dp) else Modifier),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                val head = Tr.t(if (g.reaction) "ui.hud.turnReaction" else "ui.hud.turnActivation", "turn" to g.turn)
                Text(head + (if (now) " · " + Tr.t("ui.hud.now") else ""), color = if (now) P.gold else P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                g.entries.forEach { h -> Text(h.text, color = P.bone, fontSize = 11.sp) }
            }
        }
    }
}

@Composable
private fun ModelRolls(id: Int, view: ViewState, onAll: (() -> Unit)?) {
    val rs = remember(view.rolls, id) { rollsOf(view.rolls, id) }
    Column(Modifier.fillMaxWidth().panel(false).padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(Tr.t("ui.hud.rolls"), color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em, modifier = Modifier.weight(1f))
            // APP-52: the whole history, filtered on this model
            if (onAll != null) Text(Tr.t("ui.hud.allRolls"), color = P.brass, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.heightIn(min = 32.dp).clickable(onClick = onAll).padding(horizontal = 6.dp, vertical = 8.dp))
        }
        if (rs.isEmpty()) Text("—", color = P.muted, fontSize = 11.sp)
        rs.forEach { e ->
            val color = toneColor(e.tone)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("T${e.turn}", color = P.gold, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(26.dp))
                view.model(e.actorId ?: -1)?.let { TokenBadge(it.glyph.toString(), it.mine, 16.dp) }
                e.targetId?.takeIf { it != e.actorId }?.let { t -> view.model(t)?.let { Text("→", color = P.ash, fontSize = 10.sp); TokenBadge(it.glyph.toString(), it.mine, 16.dp) } }
                Text(e.titleText, color = P.bone, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text(e.outcomeText, color = color, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }
    }
}
