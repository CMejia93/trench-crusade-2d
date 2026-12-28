package tc.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import tc.engine.i18n.Tr
import tc.engine.sim.ForceCard

/**
 * SCENARIOS-24: the defender of a scenario that halves its Force says which half and which models play (IV Trench Warfare, Rulebook p.82), in the prompt sheet: tap a
 * model to leave it out or take it back. SCENARIOS-32: where both players halve theirs (VIII, p.91) the sheet says whose it is. It opens with the best Force of the better half.
 */
@Composable
internal fun ForcePicker(card: ForceCard, onPlay: (half: Int, ids: List<Int>) -> Unit) = Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    var half by remember(card) { mutableStateOf(card.suggested) }
    var pick by remember(card, half) { mutableStateOf(card.halves[half].suggested) }
    val rules = remember(card, half) { card.rules(half) }
    val problems = rules.problems(pick)
    Text(Tr.t("ui.campaign.force").uppercase(), color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
    Text(if (card.side < 0) Tr.t("ui.prompt.force.text") else Tr.t("ui.prompt.force.both", "side" to 'A' + card.side), color = P.bone)
    if (card.halves.size > 1) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        card.halves.forEachIndexed { i, h -> Chip(suggested(Tr.t(if (h.byModels) "ui.campaign.halve.models" else "ui.campaign.halve.ducats"), i == card.suggested), i == half, { half = i }) }
    }
    Text(Tr.t("ui.campaign.force.sum", "cost" to rules.cost(pick), "max" to rules.ducats, "n" to pick.size, "most" to rules.models), color = P.brass, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.testTag("force.sum"))
    for (r in card.rows) {
        val on = r.id in pick
        Row(Modifier.fillMaxWidth().panel(on).choice { pick = card.rows.map { it.id }.filter { if (it == r.id) !on else it in pick } }.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text((if (on) "✓ " else "– ") + r.name, color = if (on) P.bone else P.ash, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Text("${r.cost} 👑", color = P.brass, fontSize = 13.sp)
        }
    }
    problems.firstOrNull()?.let { Text(it, color = P.crimson, fontSize = 13.sp) }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TacticalButton(Tr.t("ui.campaign.force.auto"), { pick = card.halves[half].suggested }, Modifier.weight(1f), filled = false)
        TacticalButton(Tr.t("ui.campaign.force.play"), { onPlay(half, pick) }, Modifier.weight(1f).testTag("force.play"), enabled = problems.isEmpty())
    }
}
