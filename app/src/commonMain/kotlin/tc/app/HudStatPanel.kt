package tc.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tc.engine.i18n.Tr
import tc.engine.play.ModelView
import tc.engine.play.Prompt

/**
 * APP-186, APP-197, APP-284: the summary of a unit tapped on the table, or of the one selected to activate: its name, Movement, Ranged, Melee and Armour, its base, its
 * weapons with their ranges and its equipment. In landscape ([wide]) a section of the information panel, as narrow as that, with all of it and the unit's effects; in
 * portrait at most [HudGrid.SUMMARY_H] high, the kit as chips on two lines (the rest is in the full status). "Full status" opens the [ModelSheet] ([onFull]); ✕ closes
 * it ([onClose]). APP-271: 👁 looks from its eyes ([onEye]; null: not now).
 */
@Composable
internal fun HudStatPanel(m: ModelView, onFull: () -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier, wide: Boolean = false, onEye: (() -> Unit)? = null) {
    @Composable fun buttons(eye: Modifier, full: Modifier, close: Modifier, reach: Dp) {
        if (onEye != null) SmallButton("👁", "stats.eye", eye, Tr.t("ui.look.button"), "V", ink = P.gold, up = reach, down = reach, onClick = onEye)
        SmallButton(Tr.t("ui.sheet.full"), "stats.full", full, ink = P.gold, size = 11.sp, up = reach, down = reach, lines = if (wide) 2 else 1, onClick = onFull)
        SmallButton("✕", "stats.close", close, Tr.t("ui.close"), up = reach, down = reach, onClick = onClose)
    }
    if (wide) Column(modifier.verticalScroll(rememberScrollState()).padding(6.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Name(m, 2, Modifier)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            val h = Modifier.height(32.dp)
            buttons(h.weight(1f), h.weight(2f), h.weight(1f), 4.dp)
        }
        StatGrid(m, Modifier.fillMaxWidth())
        Text("${m.baseMm} mm", color = P.ash, fontSize = 10.sp, lineHeight = 12.sp)
        KitBlock(m)
        val open = remember(m.id) { SheetOpen() }
        UnitEffects(m, open)
    } else Column(modifier.heightIn(max = HudGrid.SUMMARY_H).hudFrame(P.gold).keepTaps().padding(horizontal = 6.dp, vertical = 2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Name(m, 1, Modifier.weight(1f))
            val h = Modifier.height(22.dp)
            buttons(h.width(32.dp), h.width(92.dp), h.width(32.dp), 9.dp)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            StatRow(m, Modifier.weight(1f).padding(end = 12.dp))
            Text("${m.baseMm} mm", color = P.ash, fontSize = 10.sp, lineHeight = 12.sp, maxLines = 1)
        }
        KitChips(m)
    }
}

@Composable
private fun Name(m: ModelView, lines: Int, modifier: Modifier) =
    Text(m.name, color = P.bone, fontWeight = FontWeight.Bold, fontFamily = serifFont, fontSize = 13.sp, lineHeight = 15.sp, maxLines = lines, overflow = TextOverflow.Ellipsis, modifier = modifier)

/** The kit in short, on at most two lines. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KitChips(m: ModelView) = FlowRow(Modifier.fillMaxWidth().testTag("unit.kit"), horizontalArrangement = Arrangement.spacedBy(8.dp), maxLines = 2) {
    for (l in kitLines(m)) Text(l.icon + " " + l.name + (l.range?.let { " $it\"" } ?: ""), color = P.ash, fontSize = 9.sp, lineHeight = 12.sp, style = TIGHT, maxLines = 1, overflow = TextOverflow.Ellipsis,
        modifier = Modifier.height(12.dp).testTag("unit.kit.line"))
}

/** APP-271: 👁 looks from the unit's eyes; on its small panel and on its full status. */
@Composable
internal fun EyeButton(onClick: () -> Unit) = Tip(Tr.t("ui.keys.look"), "V") { FootButton(Tr.t("ui.look.button"), P.gold, "stats.eye", onClick) }

/** APP-271: whether a unit has eyes to look from: on the table and not Out of Action. */
internal val ModelView.canLook: Boolean get() = alive && pos.x >= 0

/** APP-271: the prompts a look from a unit's eyes may stay open at; any other waits for an answer. */
internal fun lookStays(prompt: Prompt?): Boolean = prompt is Prompt.PickModel || prompt is Prompt.PickAction || prompt is Prompt.Watching

@Composable
private fun FootButton(text: String, color: Color, tag: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(4.dp)
    Box(modifier.heightIn(min = 36.dp).clip(shape).background(P.iron, shape).border(1.dp, color.copy(alpha = 0.6f), shape).hand().clickable(role = Role.Button, onClick = onClick).padding(horizontal = 8.dp).testTag(tag), contentAlignment = Alignment.Center) {
        Text(text, color = color, fontSize = 12.sp, lineHeight = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * APP-197, APP-282: whether the small panel has a place at [prompt]: at any choice or question, and in the opponent's turn. Not while an action plays
 * ([quiet] is off), nor where a tap on a unit answers (Sin Markers), before the match or after it.
 */
internal fun statFits(prompt: Prompt?, quiet: Boolean): Boolean =
    quiet && prompt != null && prompt !is Prompt.PaySin && prompt !is Prompt.Starting && prompt !is Prompt.GameOver && prompt !is Prompt.Failed
