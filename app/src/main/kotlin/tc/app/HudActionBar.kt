package tc.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tc.engine.i18n.Tr
import tc.engine.play.Prompt
import tc.engine.play.ViewState

/**
 * APP-28 H3 (docs/plans/2026-12-12-contextual-unit-hud.md): in the tactical HUD, your Activation's choices as one bar at the bottom of the map
 * instead of the side panel. APP-85 (docs/plans/2026-12-17-app-85-action-bar-and-notifications.md): centred and compact, in the order
 * Status panel (ⓘ), Dash, Charge / Retreat, Spells / Abilities, Attacks, End. There is no Move button: the move cells show by default and
 * Dash is a toggle (on: the Dash cells; off: the Move cells). Charge and Retreat share a slot (Charge when there is a target, Retreat when the
 * model is engaged; both when a rule gives both). Attacks is one button for Shoot and Fight: it opens that list, or the panel's list of both.
 * Everything else (Black Heart, Blessing set-aside, the log) is behind the Menu at the top left (APP-86).
 */
internal object HudBridge {
    /** The attack list the action bar asked the game panel to open (consumed by the panel). */
    var cat by mutableStateOf<ActCat?>(null)
}

/**
 * APP-85: one button of the action bar: what it shows and does, worked out without Compose so the order can be tested. APP-128: an [icon]
 * over a short [label], and a [count] as a small badge in the top right corner, so the label fits the narrower equal-size buttons.
 */
internal data class BarButton(val id: String, val icon: String, val label: String = "", val count: Int? = null, val selected: Boolean = false, val enabled: Boolean = true)

/** APP-128: a catalog text that starts with its icon ("✔ End") as icon and label; a text with no icon in front is all label. */
internal fun iconAndLabel(text: String): Pair<String, String> {
    val cut = text.indexOf(' ')
    return if (cut > 0 && text.substring(0, cut).none { it.isLetterOrDigit() }) text.substring(0, cut) to text.substring(cut + 1).trim() else "" to text
}

/**
 * APP-85: the action bar's buttons in Christian's order: ⓘ, ⚡ Dash, Charge / Retreat, Spells, Attacks, the Faithful Followers switch (SIM-3),
 * End. [retreating]: the Retreat cells are the ones shown (Dash off and no Move cells).
 */
internal fun barButtons(p: Prompt.PickAction, dashOn: Boolean, dashed: Boolean, info: Boolean, switchName: String?): List<BarButton> = buildList {
    if (info) add(BarButton("info", "ⓘ"))
    if (p.dashCells.isNotEmpty() || dashed) add(BarButton("dash", "⚡", (if (dashed) "" else "🎲 ") + "${p.dashBudget}\"", selected = dashOn, enabled = p.dashCells.isNotEmpty()))
    if (p.charges.isNotEmpty()) add(BarButton("charge", ActCat.Charge.icon, ActCat.Charge.title, p.charges.size))
    if (p.retreatCells.isNotEmpty()) add(BarButton("retreat", "↩", Tr.t("ui.hud.retreat"), selected = !dashOn && p.moveCells.isEmpty()))
    val spells = p.casts.map { it.action.spell }.distinct().size
    if (spells > 0) add(BarButton("cast", ActCat.Cast.icon, Tr.t("ui.hud.act"), spells))
    val attacks = p.shoots.size + p.fights.size
    if (attacks > 0) add(BarButton("attacks", if (p.fights.isEmpty()) ActCat.Shoot.icon else ActCat.Fight.icon, Tr.t("ui.hud.attacks"), attacks))
    if (p.switchTo != null && switchName != null) add(BarButton("switch", "⇄", switchName))
    val (endIcon, endLabel) = iconAndLabel(Tr.t("ui.hud.end"))
    add(BarButton("end", endIcon, endLabel))
}

/**
 * APP-129: the bar while you pick a model in the tactical HUD: nothing until a model is [previewed]; then ⓘ (its sheet, labelled with its
 * name, cut by the button's ellipsis) and ▶ Activate, in that order. A second tap on the previewed model still activates it (APP-82).
 */
internal fun pickBarButtons(previewed: tc.engine.play.ModelView?, info: Boolean): List<BarButton> = buildList {
    if (previewed == null) return@buildList
    if (info) add(BarButton("info", "ⓘ", previewed.name))
    val (icon, label) = iconAndLabel(Tr.t("ui.hud.activate"))
    add(BarButton("activate", icon, label))
}

/** APP-128: the bar's buttons as [HudActionBar] shows them, so the screen can lay the bar out (and move the counter) before drawing it. */
internal fun barButtonsFor(p: Prompt.PickAction, view: ViewState, dashOn: Boolean, info: Boolean, switch: Boolean): List<BarButton> {
    val switchName = if (!switch) null else view.pairId?.let { view.model(it) }?.name ?: Tr.t("ui.hud.switch")
    return barButtons(p, dashOn, view.active?.dashed == true, info, switchName)
}

@Composable
internal fun HudActionBar(
    p: Prompt.PickAction, view: ViewState, dashOn: Boolean, setDash: (Boolean) -> Unit,
    /** A list of the game panel to open: Charge, Cast, Shoot or Fight; null: the panel's own list (Shoot and Fight both there). */
    onCat: (ActCat?) -> Unit, onEnd: () -> Unit, modifier: Modifier = Modifier,
    /** APP-53: ⓘ opens the active model's sheet. */
    onInfo: (() -> Unit)? = null,
    /** APP-128: how wide the buttons are and in how many rows (portrait wraps to two rows instead of scrolling off the side, APP-28 H6). */
    layout: BarLayout,
    /** SIM-3, Faithful Followers: switches to the other model of a paired Activation. */
    onSwitch: ((tc.engine.sim.Action) -> Unit)? = null,
) {
    val list = barButtonsFor(p, view, dashOn, onInfo != null, onSwitch != null)
    HudBar(list, layout, modifier) { b ->
        when (b.id) {
            "info" -> onInfo?.invoke()
            "dash" -> setDash(!dashOn)
            "charge" -> onCat(ActCat.Charge)
            "retreat" -> setDash(false)
            "cast" -> onCat(ActCat.Cast)
            "attacks" -> onCat(if (p.fights.isEmpty()) ActCat.Shoot else if (p.shoots.isEmpty()) ActCat.Fight else null)
            "switch" -> p.switchTo?.let { onSwitch?.invoke(it) }
            "end" -> onEnd()
        }
    }
}

/**
 * APP-128: a bar of equal buttons laid out by [layout] (rows of `perRow`), each an icon over a short label with its count as a badge.
 * APP-129: shared by the action bar ([HudActionBar]) and the bar while you pick a model ([pickBarButtons]).
 */
@Composable
internal fun HudBar(list: List<BarButton>, layout: BarLayout, modifier: Modifier = Modifier, onPress: (BarButton) -> Unit) {
    val shape = RoundedCornerShape(6.dp)
    val frame = modifier.clip(shape).background(P.iron.copy(alpha = 0.94f), shape).border(1.dp, P.hair, shape).padding(HudLayout.BAR_PAD)
    @Composable fun button(b: BarButton) {
        val color = when (b.id) { "dash" -> P.amber; "retreat" -> P.blue; "end" -> P.crimson; "info" -> P.brass; else -> P.gold }
        val ink = if (!b.enabled) P.muted else if (b.selected) color else P.bone
        val s = RoundedCornerShape(4.dp)
        Box(
            Modifier.testTag("hud-barbtn").size(layout.buttonW, HudLayout.BAR_BTN_H).clip(s).background(if (b.selected) color.copy(alpha = 0.22f) else P.slate, s)
                .border(1.dp, if (b.selected) color else P.hair, s).clickable(enabled = b.enabled) { onPress(b) }.padding(horizontal = 3.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (b.icon.isNotEmpty()) Text(b.icon, color = ink, fontSize = 17.sp, lineHeight = 19.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                if (b.label.isNotEmpty()) Text(b.label, color = ink, fontSize = 10.sp, lineHeight = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (b.count != null) Text("${b.count}", color = P.bone, fontSize = 9.sp, lineHeight = 9.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                modifier = Modifier.align(Alignment.TopEnd).padding(top = 2.dp).clip(RoundedCornerShape(3.dp)).background(color.copy(alpha = 0.55f)).padding(horizontal = 3.dp, vertical = 1.dp))
        }
    }
    // the bar is as wide as its buttons; the screen centres it (APP-128)
    Column(frame, verticalArrangement = Arrangement.spacedBy(HudLayout.BAR_GAP), horizontalAlignment = Alignment.CenterHorizontally) {
        for (row in list.chunked(layout.perRow)) Row(horizontalArrangement = Arrangement.spacedBy(HudLayout.BAR_GAP), verticalAlignment = Alignment.CenterVertically) {
            for (b in row) button(b)
        }
    }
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
