package tc.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.width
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
import tc.engine.i18n.Tr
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

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun HudActionBar(
    p: Prompt.PickAction, view: ViewState, dashOn: Boolean, setDash: (Boolean) -> Unit,
    onCat: (ActCat) -> Unit, onMore: () -> Unit, onEnd: () -> Unit, modifier: Modifier = Modifier,
    /** APP-53: ⓘ opens the active model's sheet. */
    onInfo: (() -> Unit)? = null,
    /** APP-28 H6: portrait: the buttons wrap to a second row instead of scrolling off the side. */
    wrap: Boolean = false,
    /** SIM-3, Faithful Followers: switches to the other model of a paired Activation. */
    onSwitch: ((tc.engine.sim.Action) -> Unit)? = null,
) {
    val shape = RoundedCornerShape(6.dp)
    val frame = modifier.clip(shape).background(P.iron.copy(alpha = 0.94f), shape).border(1.dp, P.hair, shape)
    val buttons: @Composable () -> Unit = {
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
            if (n > 0) btn("${c.icon} ${if (c == ActCat.Cast) Tr.t("ui.hud.act") else c.title} $n", P.gold, false, true) { onCat(c) }
        }
        p.switchTo?.let { sw -> if (onSwitch != null) btn("⇄ " + (view.pairId?.let { view.model(it) }?.name ?: Tr.t("ui.hud.switch")).take(14), P.gold, false, true) { onSwitch(sw) } }
        if (onInfo != null) btn("ⓘ", P.brass, false, true, onInfo)
        btn("☰", P.brass, false, true, onMore)
        btn(Tr.t("ui.hud.end"), P.crimson, false, true, onEnd)
    }
    if (wrap) androidx.compose.foundation.layout.FlowRow(frame.padding(6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { buttons() }
    else Row(frame.horizontalScroll(rememberScrollState()).padding(6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) { buttons() }
}

/**
 * APP-80 (docs/plans/2026-12-17-app-80-hud-corners-and-panels.md): the two forces at the bottom right, in place of the roster rail:
 * your faction's badge, how many of your models are not Out of Action, "vs", the opponent's count and badge. The app has no faction art yet,
 * so a badge is a disc in the faction's colour with its initials, ringed in the side's colour.
 */
@Composable
internal fun HudForceCounter(view: ViewState, mineFaction: String?, theirFaction: String?, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(6.dp)
    Row(
        modifier.widthIn(max = HudLayout.COUNTER_WIDTH).clip(shape).background(P.iron.copy(alpha = 0.9f), shape).border(1.dp, P.hair, shape).padding(horizontal = 6.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        val (mine, theirs) = forceCounts(view)
        FactionBadge(mineFaction, true)
        Text("$mine", color = P.bone, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Text(Tr.t("ui.hud.vs"), color = P.ash, fontSize = 11.sp, maxLines = 1)
        Text("$theirs", color = P.bone, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        FactionBadge(theirFaction, false)
    }
}

/** APP-80: your models and the opponent's that are not Out of Action (undeployed ones count: they are still in the game). */
internal fun forceCounts(view: ViewState): Pair<Int, Int> = view.models.count { it.mine && it.alive } to view.models.count { !it.mine && it.alive }

/** APP-80: the faction a side plays, as most of its models are entered (a hired Mercenary is entered under its hiring faction too). */
internal fun sideFaction(factions: List<String>): String? = factions.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key

/** APP-80: the badge's letters until there is art: the first letters of the first two words ("New Antioch" NA), or a one-word name's first two. */
internal fun factionInitials(faction: String?): String {
    val words = faction.orEmpty().split(' ').filter { it.isNotBlank() && it.lowercase() !in setOf("of", "the") }
    return when {
        words.isEmpty() -> "?"
        words.size == 1 -> words[0].take(2).uppercase()
        else -> words.take(2).joinToString("") { it.take(1) }.uppercase()
    }
}

/** APP-80: a colour per faction for its badge; any other (or none) takes the side's colour. */
internal fun factionColor(faction: String?, mine: Boolean): Color = when (faction) {
    "New Antioch" -> Color(0xFF3F6FA8)
    "Trench Pilgrims" -> Color(0xFFB59A62)
    "Sultanate" -> Color(0xFF2E8C7E)
    "Court" -> Color(0xFF7A3E8E)
    "Heretic Legions" -> Color(0xFF9E2B25)
    "Heretic Naval Raiders" -> Color(0xFF1F6F86)
    "Black Grail" -> Color(0xFF6B7F2A)
    "Procession" -> Color(0xFFB0702C)
    else -> if (mine) P.blue else P.crimson
}

@Composable
private fun FactionBadge(faction: String?, mine: Boolean) {
    val c = androidx.compose.foundation.shape.CircleShape
    Box(
        Modifier.size(26.dp).clip(c).background(factionColor(faction, mine), c).border(2.dp, if (mine) P.blue else P.crimson, c),
        contentAlignment = Alignment.Center,
    ) { Text(factionInitials(faction), color = P.bone, fontSize = 10.sp, lineHeight = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, style = CenteredText) }
}


/**
 * APP-28 H4: the target card. An attack armed from the map or the action bar shows here, over the bottom right of the map, instead of opening
 * the panel: the target, 🛡 when it is in cover, the chances, and the button to make the attack (or ✕).
 */
@Composable
internal fun HudTargetCard(o: tc.engine.play.Option, verb: String, view: ViewState, onGo: () -> Unit, onCancel: () -> Unit, onMore: () -> Unit, modifier: Modifier = Modifier, onInfo: ((Int) -> Unit)? = null) {
    val shape = RoundedCornerShape(6.dp)
    val t = o.targetId?.let { id -> view.models.firstOrNull { it.id == id } }
    androidx.compose.foundation.layout.Column(
        modifier.clip(shape).background(P.iron.copy(alpha = 0.95f), shape).border(1.dp, P.gold, shape).padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (t != null) TokenBadge(t.glyph.toString(), t.mine, 24.dp, dim = t.down)
            Text(t?.name ?: o.label, color = P.bone, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.weight(1f))
            if (o.cover) Text("🛡", fontSize = 14.sp)
            // APP-53: ⓘ opens the target's sheet
            if (t != null && onInfo != null) Text("ⓘ", color = P.brass, fontSize = 18.sp, modifier = Modifier.clickable { onInfo(t.id) }.padding(horizontal = 6.dp, vertical = 4.dp))
        }
        Text(listOfNotNull(o.weapon, o.range?.let { "$it\"" }, if (o.diving) Tr.t("ui.game.dive") else null).joinToString(" • "), color = P.ash, fontSize = 11.sp, maxLines = 1)
        val st = o.stats
        val line = when {
            o.chance != null && st != null -> Tr.t("ui.hud.oddsCharge", "reach" to pct(o.chance!!), "hit" to pct(st.hit), "down" to pct(st.down), "out" to pct(st.out))
            st != null -> Tr.t("ui.hud.odds", "hit" to pct(st.hit), "down" to pct(st.down), "out" to pct(st.out))
            o.chance != null -> Tr.t("ui.hud.reach", "reach" to pct(o.chance!!))
            else -> o.odds ?: ""
        }
        if (line.isNotEmpty()) Text(line, color = P.gold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        if (o.targetTough) Text(Tr.t("ui.game.toughNote"), color = P.amber, fontSize = 10.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TacticalButton(verb, onGo, Modifier.weight(1f))
            TacticalButton("☰", onMore, Modifier.width(48.dp), filled = false)
            TacticalButton("✕", onCancel, Modifier.width(48.dp), color = P.crimson, filled = false)
        }
    }
}

private fun pct(d: Double) = Tr.pct(d, 0)
