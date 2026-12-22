package tc.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tc.engine.play.ModelView

/**
 * APP-186 (docs/plans/2026-12-22-app-186-188-selection-and-deployment.md): the selected model's numbers while you choose whom to activate: name,
 * Movement, Ranged, Melee and Armour, its state and markers, and its weapons with their ranges. It opens by itself, on the side [HudLayout.panelSide]
 * gives, clear of the model. ⓘ opens the full [ModelSheet] in its place ([onInfo]); ✕ closes it until the next selection ([onClose]).
 */
@Composable
internal fun HudStatPanel(m: ModelView, onInfo: () -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(6.dp)
    Column(modifier.clip(shape).background(P.bg.copy(alpha = 0.95f), shape).border(1.dp, P.gold, shape).padding(start = 8.dp, end = 4.dp, bottom = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(m.name, color = P.bone, fontWeight = FontWeight.Bold, fontFamily = serifFont, fontSize = 13.sp, lineHeight = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            HeadButton("ⓘ", "stats.info", onInfo)
            HeadButton("✕", "stats.close", onClose)
        }
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(end = 4.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            StatRow(m)
            Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                StatePill(m)
                for (e in m.effects) Text(e.icon + if (e.count > 0) " ${e.count}" else "", color = effectColor(e.kind), fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
            for ((name, range) in m.weaponInfo) Text(weaponLine(name, range), color = P.bone, fontSize = 11.sp, lineHeight = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun HeadButton(icon: String, tag: String, onClick: () -> Unit) =
    Box(Modifier.size(36.dp).clickable(role = Role.Button, onClick = onClick).testTag(tag), contentAlignment = Alignment.Center) {
        Text(icon, color = if (icon == "✕") P.bone else P.brass, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    }
