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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tc.engine.i18n.Tr
import tc.engine.play.ModelView
import tc.engine.play.Prompt

/**
 * APP-186, APP-197 (docs/plans/2026-12-22-app-196-198-status-panels-and-keywords.md): the small panel of a unit tapped on the table, or of the one
 * selected to activate: its name, Movement, Ranged, Melee and Armour, its weapons with their ranges and its equipment. It stands on the side
 * [HudLayout.panelSide] gives, clear of the unit; in landscape ([wide], APP-254) at the top centre, low: the name beside the buttons, the stats two by two
 * beside the weapons and equipment. "Full status" opens the [ModelSheet] in its place ([onFull]); "Close" closes it ([onClose]).
 * APP-271: "👁 View" looks from its eyes ([onEye]; null: not now).
 */
@Composable
internal fun HudStatPanel(m: ModelView, onFull: () -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier, wide: Boolean = false, onEye: (() -> Unit)? = null) {
    val shape = RoundedCornerShape(6.dp)
    val frame = modifier.clip(shape).background(P.bg.copy(alpha = 0.95f), shape).border(1.dp, P.gold, shape).padding(6.dp)
    val name: @Composable (Modifier) -> Unit = { at ->
        Text(m.name, color = P.bone, fontWeight = FontWeight.Bold, fontFamily = serifFont, fontSize = 13.sp, lineHeight = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = at)
    }
    if (wide) Column(frame, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            name(Modifier.weight(1f))
            if (onEye != null) EyeButton(onEye)
            FootButton(Tr.t("ui.sheet.full"), P.gold, "stats.full", onFull)
            FootButton(Tr.t("ui.close"), P.bone, "stats.close", onClose)
        }
        Row(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatGrid(m, Modifier.width(96.dp))
            Box(Modifier.weight(1f)) { KitBlock(m) }
        }
    } else Column(frame, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        name(Modifier)
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            StatRow(m)
            KitBlock(m)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FootButton(Tr.t("ui.close"), P.bone, "stats.close", onClose)
            if (onEye != null) EyeButton(onEye)
            FootButton(Tr.t("ui.sheet.full"), P.gold, "stats.full", onFull, Modifier.weight(1f))
        }
    }
}

/** APP-271: 👁 looks from the unit's eyes; on its small panel and on its full status. */
@Composable
internal fun EyeButton(onClick: () -> Unit) = Tip(Tr.t("ui.keys.look"), "V") { FootButton(Tr.t("ui.look.button"), P.gold, "stats.eye", onClick) }

/** APP-271: whether a unit has eyes to look from: on the table and not Out of Action. */
internal val ModelView.canLook: Boolean get() = alive && pos.x >= 0

/** APP-271: the prompts a look from a unit's eyes may stay open at, those the small panel has a place at ([statFits]); any other waits for an answer. */
internal fun lookStays(prompt: Prompt?): Boolean = prompt is Prompt.PickModel || prompt is Prompt.PickAction || prompt is Prompt.Watching

@Composable
private fun FootButton(text: String, color: Color, tag: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(4.dp)
    Box(modifier.heightIn(min = 36.dp).clip(shape).background(P.iron, shape).border(1.dp, color.copy(alpha = 0.6f), shape).hand().clickable(role = Role.Button, onClick = onClick).padding(horizontal = 8.dp).testTag(tag), contentAlignment = Alignment.Center) {
        Text(text, color = color, fontSize = 12.sp, lineHeight = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** APP-197: the unit the small panel shows after a tap on [tapped] (null: empty ground), with [shown] in it: the tapped one, or none when it is the same again. */
internal fun statAfter(shown: Int?, tapped: Int?): Int? = tapped.takeIf { it != shown }

/**
 * APP-197: whether the small panel has a place at [prompt]: while you pick a unit, during your Activation and in the opponent's turn. Not while a target
 * or a point is being chosen or a move is laid out ([choosing]), an action plays ([quiet] is off), nor at a prompt that waits for a unit or an answer.
 */
internal fun statFits(prompt: Prompt?, choosing: Boolean, quiet: Boolean): Boolean =
    quiet && !choosing && lookStays(prompt)
