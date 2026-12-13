package tc.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tc.engine.play.Prompt
import tc.engine.play.ViewState

/**
 * APP-28 H3 (docs/plans/2026-12-12-contextual-unit-hud.md): in the tactical HUD, your Activation's choices as one bar at the bottom of the map
 * instead of the side panel: Move and Dash (today's mode pills), one button per kind of attack with how many there are (a tap opens the
 * game panel on that list, the same list as before), ☰ for everything else (Black Heart, Blessing set-aside, the log) and End.
 * The map stays clear while you move.
 */
internal object HudBridge {
    /** The attack list the action bar asked the game panel to open (consumed by the panel). */
    var cat by mutableStateOf<ActCat?>(null)
}

@Composable
internal fun HudActionBar(
    p: Prompt.PickAction, view: ViewState, dashOn: Boolean, setDash: (Boolean) -> Unit,
    onCat: (ActCat) -> Unit, onMore: () -> Unit, onEnd: () -> Unit, modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(6.dp)
    Row(
        modifier.clip(shape).background(P.iron.copy(alpha = 0.94f), shape).border(1.dp, P.hair, shape).horizontalScroll(rememberScrollState()).padding(6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        @Composable
        fun btn(text: String, color: Color, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
            val s = RoundedCornerShape(4.dp)
            Box(
                Modifier.heightIn(min = 44.dp).widthIn(min = 52.dp).clip(s).background(if (selected) color.copy(alpha = 0.22f) else P.slate, s)
                    .border(1.dp, if (selected) color else P.hair, s).clickable(enabled = enabled, onClick = onClick).padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center,
            ) { Text(text, color = if (!enabled) P.muted else if (selected) color else P.bone, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
        }
        val canMove = p.moveCells.isNotEmpty(); val canDash = p.dashCells.isNotEmpty()
        val dashed = view.active?.dashed == true
        btn("👣 ${p.moveBudget}\"", P.blue, canMove && !dashOn, canMove) { setDash(false) }
        btn(if (dashed) "⚡ ${p.dashBudget}\"" else "⚡ 🎲 ${p.dashBudget}\"", P.amber, dashOn, canDash) { setDash(true) }
        val counts = mapOf(ActCat.Shoot to p.shoots.size, ActCat.Fight to p.fights.size, ActCat.Charge to p.charges.size, ActCat.Cast to p.casts.map { it.action.spell }.distinct().size)
        for (c in ActCat.values()) {
            val n = counts.getValue(c)
            if (n > 0) btn("${c.icon} ${if (c == ActCat.Cast) "Act" else c.title} $n", P.gold, false, true) { onCat(c) }
        }
        btn("☰", P.brass, false, true, onMore)
        btn("✔ End", P.crimson, false, true, onEnd)
    }
}
