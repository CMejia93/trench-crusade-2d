package tc.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import tc.engine.data.GameData
import tc.engine.data.ItemInfo
import tc.engine.i18n.Tr
import tc.engine.rules.Explanation
import tc.engine.rules.ExplainLine
import tc.engine.rules.ExplainRefs
import tc.engine.rules.ExplainSection
import tc.engine.rules.Kind
import tc.engine.rules.SectionKind

/** The info panel of a weapon, armour, shield or equipment item: the same one the warband builder shows. */
@Composable
internal fun ItemInfoDialog(data: GameData, id: String, onClose: () -> Unit) {
    val name = data.weapons[id]?.name ?: data.rules[id]?.name ?: id
    AlertDialog(
        onDismissRequest = onClose,
        title = { NameTitle(name.substringBefore(" (")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) { ItemRows(data, id) }
        },
        confirmButton = { TextButton(onClick = onClose) { Text(Tr.t("ui.close")) } },
        containerColor = P.slate,
    )
}

/** The rows of an item's card: in its dialog, and in the card shown when the mouse rests on it (APP-119). */
@Composable
internal fun ItemRows(data: GameData, id: String) {
    ItemInfo.rows(data, id).forEach { (label, value, lore, src, keywords) ->
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(label, color = P.ash, fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.width(76.dp))
            if (src != null) SourceLink(src, Modifier.weight(1f)) else if (keywords.isNotEmpty()) KeywordChips(keywords, Modifier.weight(1f)) else Text(value, color = P.bone, fontSize = 13.sp, fontStyle = if (lore) FontStyle.Italic else null, modifier = Modifier.weight(1f))
        }
    }
}

/** A card's title (APP-64): the name as the player reads it, with the English name in small type under it when the two differ, to find it in the books. */
@Composable
internal fun NameTitle(english: String, shown: String = shownName(english)) {
    Column {
        Text(shown, fontFamily = serifFont)
        if (shown != english) Text(english, color = P.ash, fontSize = 12.sp)
    }
}

private fun stripeColor(kind: SectionKind): Color = when (kind) {
    SectionKind.HIT -> P.blue
    SectionKind.INJURY -> P.crimson
    SectionKind.ARMOUR -> P.ash
    SectionKind.RESULT -> P.gold
    SectionKind.ROLL, SectionKind.CHARGE -> P.amber
    SectionKind.OTHER -> P.hair
}

/** A modifier as a coloured chip: a die (or number) with its sign, green when it helps the roll and red when it hurts. */
@Composable
private fun ModifierChip(l: ExplainLine, helpsWhenPositive: Boolean?) {
    val n = l.amount ?: return
    val good = if (helpsWhenPositive == null) null else (n > 0) == helpsWhenPositive
    val c = when (good) { true -> CalcColors.up; false -> CalcColors.down; null -> P.gold }
    Row(Modifier.clip(RoundedCornerShape(10.dp)).background(c.copy(alpha = 0.16f)).padding(horizontal = 6.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        if (l.kind == Kind.DICE) DieIcon(if (n > 0) 5 else 2, size = 14.dp, fill = c)
        Text(if (n > 0) "+$n" else "$n", color = c, fontWeight = FontWeight.Bold, fontSize = 12.sp)
    }
}

/** APP-163: the faces a roll really gave, as the roll card draws them: counted dice solid, dropped dice faint, Injury dice in the Injury colour. */
@Composable
private fun RolledDice(sec: ExplainSection) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        val fill = diceFill(null, sec.injury)
        sec.rolled.forEachIndexed { i, face -> DieIcon(face.coerceIn(1, 6), size = 22.dp, fill = fill, faded = !sec.kept.getOrElse(i) { true }, pip = pipOn(fill)) }
        Text("  ${sec.rolled.size}D6", color = P.bone, fontWeight = FontWeight.Bold, fontSize = 13.sp)
    }
}

/** One step-by-step explanation: dice drawn as dice, modifiers as coloured chips, chances as bars. A line that comes from a weapon, an item or a rule opens its card ([onRef], APP-66). */
@Composable
internal fun ExplanationView(e: Explanation, modifier: Modifier = Modifier, onRef: ((String) -> Unit)? = null) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            DieIcon(6, size = 16.dp, fill = P.gold)
            Text(e.title.uppercase(), color = P.gold, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
        }
        e.sections.forEach { sec ->
            // a positive number helps the roll (extra dice, a higher injury total); a charge's distances have no good or bad side
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).clip(RoundedCornerShape(3.dp)).background(P.iron)) {
                Box(Modifier.width(3.dp).fillMaxHeight().background(stripeColor(sec.kind)))
                Column(Modifier.weight(1f).padding(6.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(sec.title, color = P.bone, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    if (sec.rolled.isNotEmpty()) RolledDice(sec) else sec.pool?.let { DicePoolRow(it, injury = sec.kind == SectionKind.INJURY) }
                    if (sec.injuryScale) InjuryScale()
                    sec.lines.forEach { l ->
                        val ref = l.ref.takeIf { onRef != null }
                        Row(
                            if (ref == null) Modifier else Modifier.fillMaxWidth().clickable(role = Role.Button) { onRef?.invoke(ref) }.testTag("explain.ref"),
                            horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Top,
                        ) {
                            if (l.amount != null) Box(Modifier.widthIn(min = 52.dp)) { ModifierChip(l, if (sec.kind == SectionKind.CHARGE) null else true) }
                            else Text("•", color = P.muted, fontSize = 11.sp)
                            Column(Modifier.weight(1f)) {
                                // underlined: the source, or the line itself when it names none
                                Text(l.label, color = if (l.amount != null) P.bone else P.ash, fontSize = 11.sp, textDecoration = TextDecoration.Underline.takeIf { ref != null && l.source.isEmpty() })
                                if (l.source.isNotEmpty()) Text(l.source, color = if (ref != null) P.gold else P.muted, fontSize = 9.sp, textDecoration = TextDecoration.Underline.takeIf { ref != null })
                            }
                        }
                    }
                    OutcomeBars(sec.bars)
                    sec.result?.let { Text("→ $it", color = P.gold, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}

/** Tr.t("ui.info.how") - a button that opens the main explanation window (no detail is drawn in the side panel). */
@Composable
internal fun ExplainToggle(items: List<Explanation>, modifier: Modifier = Modifier) {
    if (items.isEmpty()) return
    var open by remember { mutableStateOf(false) }
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(3.dp)).border(1.dp, P.hair, RoundedCornerShape(3.dp)).clickable { open = true }.padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text("ƒ", color = P.gold, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        Text(Tr.t("ui.info.how"), color = P.ash, fontSize = 11.sp, modifier = Modifier.weight(1f))
        Text("›", color = P.ash, fontSize = 14.sp)
    }
    if (open) ExplainDialog(items) { open = false }
}

/** The same explanations in a dialog (opened from the calculation bars along the top of the map). */
@Composable
internal fun ExplainDialog(items: List<Explanation>, onClose: () -> Unit) {
    val shown = remember(items, Tr.lang) { ExplainRefs(Holder.data).let { r -> items.map(r::fill) } }
    var info by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(Tr.t("ui.info.how.title"), fontFamily = serifFont) },
        text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) { shown.forEach { e -> ExplanationView(e) { info = it } } } },
        confirmButton = { TextButton(onClick = onClose) { Text(Tr.t("ui.close")) } },
        containerColor = P.slate,
    )
    info?.let { ItemInfoDialog(Holder.data, it) { info = null } }   // over the explanation: closing it returns there
}

/**
 * APP-185 (docs/plans/2026-12-22-app-184-185-hud-by-orientation.md): the one notification: a stripe in the side's colour, an icon box and a message
 * of at most two lines, always [width] wide and as high. The opponent's actions and the end of any Activation ([Notes]) both show in it; it stays
 * until the next one, your next action or a tap.
 */
@Composable
internal fun HudNote(note: Notes.Note, width: androidx.compose.ui.unit.Dp, onTap: () -> Unit, modifier: Modifier = Modifier) {
    val stripe = SideColors.side(note.mine)
    val shape = RoundedCornerShape(4.dp)
    Row(
        modifier.width(width).clip(shape).background(P.iron.copy(alpha = 0.94f)).border(1.dp, stripe.copy(alpha = 0.7f), shape)
            .clickable { onTap() }.height(IntrinsicSize.Min).heightIn(min = HudLayout.NOTE_H),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(4.dp).fillMaxHeight().background(stripe))
        Box(Modifier.width(40.dp).fillMaxHeight().background(stripe.copy(alpha = 0.18f)).testTag("note.icon"), contentAlignment = Alignment.Center) {
            Text(note.icon, color = P.bone, fontSize = 16.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
        Text(note.message, color = P.bone, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(horizontal = 10.dp, vertical = 6.dp).testTag("note.text"))
    }
}
