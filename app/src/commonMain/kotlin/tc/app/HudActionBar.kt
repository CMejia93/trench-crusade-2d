package tc.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tc.engine.i18n.Tr
import tc.engine.play.Option
import tc.engine.play.Prompt
import tc.engine.play.ViewState

/**
 * APP-28 H3 (docs/plans/2026-12-12-contextual-unit-hud.md): in the tactical HUD, your Activation's choices as one bar at the bottom of the map
 * instead of the side panel. APP-85 (docs/plans/2026-12-17-app-85-action-bar-and-notifications.md): centred and compact, in the order
 * Status panel (ⓘ), Dash, Charge / Retreat, Spells / Abilities, Attacks, End. There is no Move button: the move cells show by default and
 * Dash is a toggle (on: the Dash cells; off: the Move cells). Charge and Retreat share a slot (Charge when there is a target, Retreat when the
 * model is engaged; both when a rule gives both). Attacks is one button for Shoot and Fight. APP-137: Attacks and Charge mark their targets
 * on the board ([TargetMode]) instead of opening the game panel's list; a tap on a marked model shows the target card. APP-139: the HUD has no
 * game panel: Act opens the spell sheet ([HudSpellSheet]), and Black Heart (♥) and the Blessing Markers set aside (✦ +n) are buttons of the bar.
 */

/**
 * APP-85: one button of the action bar: what it shows and does, worked out without Compose so the order can be tested. APP-128: an [icon]
 * over a short [label], and a [count] as a small badge in the top right corner, so the label fits the narrower equal-size buttons.
 */
internal data class BarButton(val id: String, val icon: String, val label: String = "", val count: Int? = null, val selected: Boolean = false, val enabled: Boolean = true,
    /** APP-139: what TalkBack reads for a button whose icon and label say little on their own (♥, ✦ +n); null: the icon and label. */
    val desc: String? = null)

/**
 * APP-139: Black Heart and the Blessing Markers set aside, for the active model's next Success Roll, as the bar shows them. [heartSin]: the Sin
 * Markers that can pay for Black Heart (0: no ♥); [heartArmed]: it is cast on the next roll. [blessMax]: the Blessing Markers the model can
 * set aside (0: no ✦); [blessNext]: how many are set aside now.
 */
internal data class RollBoosts(val heartSin: Int = 0, val heartArmed: Boolean = false, val blessMax: Int = 0, val blessNext: Int = 0)

/** APP-139: the most Blessing Markers the ✦ button steps through, as the game panel's row offered them (0 to 6). */
internal const val BLESS_STEP_MAX = 6

/** APP-139: the next number of Blessing Markers set aside after a tap on ✦: one more, and back to 0 after the most the model can set aside. */
internal fun nextBless(now: Int, markers: Int): Int {
    val top = markers.coerceIn(0, BLESS_STEP_MAX)
    return if (now >= top) 0 else now + 1
}


/** APP-128: a catalog text that starts with its icon ("✔ End") as icon and label; a text with no icon in front is all label. */
internal fun iconAndLabel(text: String): Pair<String, String> {
    val cut = text.indexOf(' ')
    return if (cut > 0 && text.substring(0, cut).none { it.isLetterOrDigit() }) text.substring(0, cut) to text.substring(cut + 1).trim() else "" to text
}

/**
 * APP-85: the action bar's buttons in Christian's order: ⓘ, ⚡ Dash, Charge / Retreat, Spells, Attacks, the Faithful Followers switch (SIM-3),
 * End. [retreating]: the Retreat cells are the ones shown (Dash off and no Move cells). APP-139: ♥ Black Heart and ✦ +n (Blessing Markers set
 * aside) after Attacks, each only when the model can use it ([boosts]).
 */
internal fun barButtons(p: Prompt.PickAction, dashOn: Boolean, dashed: Boolean, info: Boolean, switchName: String?, mode: TargetMode? = null,
    boosts: RollBoosts = RollBoosts()): List<BarButton> = buildList {
    if (info) add(BarButton("info", "ⓘ"))
    if (p.dashCells.isNotEmpty() || dashed) add(BarButton("dash", "⚡", (if (dashed) "" else "🎲 ") + "${p.dashBudget}\"", selected = dashOn, enabled = p.dashCells.isNotEmpty()))
    if (p.charges.isNotEmpty()) add(BarButton("charge", ActCat.Charge.icon, ActCat.Charge.title, p.charges.size, selected = mode == TargetMode.Charge))
    if (p.retreatCells.isNotEmpty()) add(BarButton("retreat", "↩", Tr.t("ui.hud.retreat"), selected = !dashOn && p.moveCells.isEmpty()))
    val spells = p.casts.map { it.action.spell }.distinct().size
    if (spells > 0) add(BarButton("cast", ActCat.Cast.icon, Tr.t("ui.hud.act"), spells))
    val attacks = p.shoots.size + p.fights.size
    if (attacks > 0) add(BarButton("attacks", if (p.fights.isEmpty()) ActCat.Shoot.icon else ActCat.Fight.icon, Tr.t("ui.hud.attacks"), attacks, selected = mode == TargetMode.Attacks))
    if (boosts.heartSin > 0) add(BarButton("heart", "♥", Tr.t("ui.hud.heart"), selected = boosts.heartArmed,
        desc = Tr.t(if (boosts.heartArmed) "ui.game.heart.armed" else "ui.game.heart.arm", "sin" to boosts.heartSin)))
    if (boosts.blessMax > 0) add(BarButton("bless", "✦", "+${boosts.blessNext}", selected = boosts.blessNext > 0,
        desc = Tr.t("ui.hud.bless.desc", "n" to boosts.blessNext, "max" to boosts.blessMax.coerceAtMost(BLESS_STEP_MAX))))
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
internal fun barButtonsFor(p: Prompt.PickAction, view: ViewState, dashOn: Boolean, info: Boolean, switch: Boolean, mode: TargetMode? = null,
    boosts: RollBoosts = RollBoosts()): List<BarButton> {
    val switchName = if (!switch) null else view.pairId?.let { view.model(it) }?.name ?: Tr.t("ui.hud.switch")
    return barButtons(p, dashOn, view.active?.dashed == true, info, switchName, mode, boosts)
}

/** APP-139: the bar's ♥ and ✦ for the active model, read from the prompt, the view (its Blessing Markers) and what the player has set. */
internal fun rollBoosts(p: Prompt.PickAction, view: ViewState, heartArmed: Boolean, blessNext: Int): RollBoosts =
    RollBoosts(p.blackHeartSin, heartArmed && p.blackHeartSin > 0, view.activeId?.let { view.model(it) }?.blessing ?: 0, blessNext)

/**
 * APP-137 (docs/plans/2026-12-18-app-130-dice-colours-and-hud-panels.md): what Attacks or Charge in the action bar is choosing a target for.
 * While one is set the board marks only its targets and "Tap a target" shows at the top centre.
 */
internal enum class TargetMode { Attacks, Charge }

/** APP-137: the options a [TargetMode] picks from: Attacks every shot and blow (Shoot and Fight), Charge every charge. */
internal fun targetsFor(mode: TargetMode, shoots: List<Option>, fights: List<Option>, charges: List<Option>): List<Option> = when (mode) {
    TargetMode.Attacks -> shoots + fights
    TargetMode.Charge -> charges
}

/**
 * APP-137: the ways the [armed] option's target can be taken, the target card's chips (two weapons, or Shoot and Fight). From the [mode]'s
 * options, or with no mode (an enemy tapped first) from the armed option's own kind: attacks with attacks, charges with charges. Always holds
 * [armed] itself; one entry means no chips.
 */
internal fun cardChoices(armed: Option, mode: TargetMode?, shoots: List<Option>, fights: List<Option>, charges: List<Option>): List<Option> {
    val pool = mode?.let { targetsFor(it, shoots, fights, charges) } ?: if (charges.any { it.action == armed.action }) charges else shoots + fights
    val same = pool.filter { it.targetId != null && it.targetId == armed.targetId }
    return if (same.any { it.action == armed.action }) same else listOf(armed)
}

/** APP-137: a chip's text: the kind's icon (🏹 Shoot, ⚔ Fight, 🏃 Charge) and the weapon. */
internal fun choiceLabel(o: Option, shoots: List<Option>, fights: List<Option>): String {
    val icon = when { shoots.any { it.action == o.action } -> ActCat.Shoot.icon; fights.any { it.action == o.action } -> ActCat.Fight.icon; else -> ActCat.Charge.icon }
    return "$icon ${o.weapon ?: o.label}"
}

@Composable
internal fun HudActionBar(
    p: Prompt.PickAction, view: ViewState, dashOn: Boolean, setDash: (Boolean) -> Unit,
    /** APP-139: Act opens the spell sheet; Attacks and Charge go to [onTargets] (APP-137). */
    onCast: () -> Unit, onEnd: () -> Unit, modifier: Modifier = Modifier,
    /** APP-53: ⓘ opens the active model's sheet. */
    onInfo: (() -> Unit)? = null,
    /** APP-128: how wide the buttons are and in how many rows (portrait wraps to two rows instead of scrolling off the side, APP-28 H6). */
    layout: BarLayout,
    /** SIM-3, Faithful Followers: switches to the other model of a paired Activation. */
    onSwitch: ((tc.engine.sim.Action) -> Unit)? = null,
    /** APP-137: the target choice now under way (its button is lit), and Attacks or Charge tapped (a second tap on the lit one leaves it). */
    targetMode: TargetMode? = null, onTargets: (TargetMode) -> Unit = {},
    /** APP-139: ♥ and ✦ as shown ([rollBoosts]); a tap on ♥ toggles Black Heart, one on ✦ steps the markers set aside ([nextBless]). */
    boosts: RollBoosts = RollBoosts(), onHeart: () -> Unit = {}, onBless: () -> Unit = {},
) {
    val list = barButtonsFor(p, view, dashOn, onInfo != null, onSwitch != null, targetMode, boosts)
    HudBar(list, layout, modifier) { b ->
        when (b.id) {
            "info" -> onInfo?.invoke()
            "dash" -> setDash(!dashOn)
            "charge" -> onTargets(TargetMode.Charge)
            "retreat" -> setDash(false)
            "cast" -> onCast()
            "attacks" -> onTargets(TargetMode.Attacks)
            "heart" -> onHeart()
            "bless" -> onBless()
            "switch" -> p.switchTo?.let { onSwitch?.invoke(it) }
            "end" -> onEnd()
        }
    }
}

/**
 * APP-128: a bar of equal buttons laid out by [layout] (rows of `perRow`), each an icon over a short label with its count as a badge.
 * APP-129: shared by the action bar ([HudActionBar]) and the bar while you pick a model ([pickBarButtons]).
 * APP-184: in landscape ([BarLayout.slim]) it is half as high: icon, label and count on one line in a 24 dp button that takes touches over 40 dp;
 * a narrow button drops its label, which TalkBack still reads (a label of up to 3 characters, the ✦ button's "+1", stays: it is the button's state).
 */
@Composable
internal fun HudBar(list: List<BarButton>, layout: BarLayout, modifier: Modifier = Modifier, onPress: (BarButton) -> Unit) {
    val shape = RoundedCornerShape(6.dp)
    val frame = modifier.clip(shape).background(P.iron.copy(alpha = 0.94f), shape).border(1.dp, P.hair, shape).padding(HudLayout.BAR_PAD)
    val hints = LocalKeyHints.current   // APP-119
    @Composable fun button(b: BarButton) {
        val color = barColor(b)
        val ink = if (!b.enabled) P.muted else if (b.selected) color else P.bone
        val s = RoundedCornerShape(4.dp)
        Box(
            Modifier.testTag("hud-barbtn").let { m -> b.desc?.let { d -> m.semantics { contentDescription = d } } ?: m }.size(layout.buttonW, HudLayout.BAR_BTN_H).clip(s).background(if (b.selected) color.copy(alpha = 0.22f) else P.slate, s)
                .border(1.dp, if (b.selected) color else P.hair, s).clickable(enabled = b.enabled) { onPress(b) }.padding(horizontal = 3.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (b.icon.isNotEmpty()) Text(b.icon, color = ink, fontSize = 17.sp, lineHeight = 19.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                if (b.label.isNotEmpty()) Text(b.label, color = ink, fontSize = 10.sp, lineHeight = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            barKey(b.id)?.takeIf { hints }?.let { Text(it, color = P.brass, fontSize = 8.sp, lineHeight = 9.sp, maxLines = 1, modifier = Modifier.align(Alignment.TopStart).padding(top = 1.dp)) }
            if (b.count != null) Text("${b.count}", color = P.bone, fontSize = 9.sp, lineHeight = 9.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                modifier = Modifier.align(Alignment.TopEnd).padding(top = 2.dp).clip(RoundedCornerShape(3.dp)).background(color.copy(alpha = 0.55f)).padding(horizontal = 3.dp, vertical = 1.dp))
        }
    }
    if (layout.slim) {
        Box(modifier.height(layout.height), contentAlignment = Alignment.Center) {
            Box(Modifier.matchParentSize().padding(vertical = (layout.height - HudLayout.BAR_BTN_H_WIDE) / 2 - HudLayout.BAR_PAD).clip(shape).background(P.iron.copy(alpha = 0.94f), shape).border(1.dp, P.hair, shape))
            Row(Modifier.padding(horizontal = HudLayout.BAR_PAD), horizontalArrangement = Arrangement.spacedBy(HudLayout.BAR_GAP)) { for (b in list) SlimBarButton(b, layout) { onPress(b) } }
        }
        return
    }
    // the bar is as wide as its buttons; the screen centres it (APP-128)
    Column(frame, verticalArrangement = Arrangement.spacedBy(HudLayout.BAR_GAP), horizontalAlignment = Alignment.CenterHorizontally) {
        for (row in list.chunked(layout.perRow)) Row(horizontalArrangement = Arrangement.spacedBy(HudLayout.BAR_GAP), verticalAlignment = Alignment.CenterVertically) {
            for (b in row) button(b)
        }
    }
}

private fun barColor(b: BarButton): Color = when (b.id) { "dash" -> P.amber; "retreat" -> P.blue; "end" -> P.crimson; "info" -> P.brass; else -> P.gold }

/** APP-184: a button of the landscape bar: [HudLayout.BAR_BTN_H_WIDE] high as drawn, in a touch area [HudLayout.BAR_TOUCH_H] high. */
@Composable
private fun SlimBarButton(b: BarButton, layout: BarLayout, onPress: () -> Unit) {
    val color = barColor(b)
    val ink = if (!b.enabled) P.muted else if (b.selected) color else P.bone
    val s = RoundedCornerShape(4.dp)
    // Dash's 🎲 and distance are state, not a name, so they stay on a narrow button too
    val label = if (b.id == "dash" && !layout.labels) b.label.replace(" ", "")
        else b.label.takeIf { it.isNotEmpty() && (layout.labels || b.icon.isEmpty() || it.length <= 3) }
    val read = b.desc ?: b.label.takeIf { label == null && it.isNotEmpty() }
    Box(
        Modifier.testTag("hud-barbtn").let { m -> if (read != null) m.semantics { contentDescription = read } else m }.size(layout.buttonW, HudLayout.BAR_TOUCH_H).clickable(enabled = b.enabled, onClick = onPress),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.testTag("hud-barbtn-face").size(layout.buttonW, HudLayout.BAR_BTN_H_WIDE).clip(s).background(if (b.selected) color.copy(alpha = 0.22f) else P.slate, s)
            .border(1.dp, if (b.selected) color else P.hair, s).padding(horizontal = 3.dp), contentAlignment = Alignment.Center) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                if (b.icon.isNotEmpty()) Text(b.icon, color = ink, fontSize = 14.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                if (label != null) Text(label, color = ink, fontSize = 10.sp, lineHeight = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (b.count != null) Text("${b.count}", color = P.bone, fontSize = 9.sp, lineHeight = 9.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                    modifier = Modifier.clip(RoundedCornerShape(3.dp)).background(color.copy(alpha = 0.55f)).padding(horizontal = 3.dp, vertical = 1.dp))
            }
            barKey(b.id)?.takeIf { LocalKeyHints.current }?.let { Text(it, color = P.brass, fontSize = 8.sp, lineHeight = 9.sp, maxLines = 1, modifier = Modifier.align(Alignment.TopStart).padding(top = 1.dp)) }
        }
    }
}

/** APP-134: one side's line on the scoreboard. [vp] is null when the scenario shows none; [active] is the side whose model has the current Activation. */
internal data class ScoreRow(val mine: Boolean, val faction: String?, val left: Int, val vp: Int?, val active: Boolean, val avatarKey: String? = null, val modelId: String? = null, val look: Int = 0)

/** APP-134: the two rows, yours first: models not Out of Action ([forceCounts]), VP, and the side acting (the active model's, none between Activations). */
internal fun scoreRows(view: ViewState, mineFaction: String?, theirFaction: String?, showVp: Boolean = true, avatar: String? = Settings.avatar): List<ScoreRow> {
    val (mine, theirs) = forceCounts(view)
    val actingMine = view.activeId?.let { id -> view.models.firstOrNull { it.id == id }?.mine }
    // APP-135: your avatar is the figure you picked ([avatar]), else your warband's leader; the opponent's is its leader
    val mineLeader = Avatars.leaderOf(view, true); val theirLeader = Avatars.leaderOf(view, false)
    return listOf(
        ScoreRow(true, mineFaction, mine, view.vpMine.takeIf { showVp }, actingMine == true, avatar, mineLeader?.modelId, mineLeader?.look ?: 0),
        ScoreRow(false, theirFaction, theirs, view.vpTheirs.takeIf { showVp }, actingMine == false, null, theirLeader?.modelId, theirLeader?.look ?: 0),
    )
}

/** APP-134: "Turn 2 / 5", or the deployment before Turn 1. */
internal fun turnText(view: ViewState): String =
    if (view.turn == 0) Tr.t("ui.hud.turn.deploy") else Tr.t("ui.hud.turn", "turn" to view.turn, "max" to view.maxTurns)

/**
 * APP-134 (docs/plans/2026-12-18-app-130-dice-colours-and-hud-panels.md): the scoreboard, one row per side (at the bottom right in landscape):
 * a stripe in the side's colour, its badge, You or AI, the models left and the VP, and a ▶ on the side that is acting. A tap on it is the
 * entry to the Glorious Deeds table when APP-126 builds that ([onTap]). The avatar (APP-135) sits beside the badge.
 * APP-159: in portrait, at the top centre, [turn] is a thin header over the two rows, which are a little lower.
 */
@Composable
internal fun HudScoreboard(rows: List<ScoreRow>, modifier: Modifier = Modifier, turn: String? = null, onTap: (() -> Unit)? = null) {
    val shape = RoundedCornerShape(6.dp)
    Column(
        modifier.widthIn(max = if (turn == null) HudLayout.COUNTER_WIDTH else HudLayout.COUNTER_WIDTH_PORTRAIT).clip(shape).background(P.iron.copy(alpha = 0.9f), shape).border(1.dp, P.hair, shape)
            .let { m -> if (onTap != null) m.clickable(onClick = onTap) else m }.padding(vertical = 3.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        if (turn != null) Text(turn, color = P.bone, fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.align(Alignment.CenterHorizontally).padding(horizontal = 8.dp).testTag("score.turn"))
        for (r in rows) {
            val side = SideColors.side(r.mine)
            Row(Modifier.height(if (turn == null) 30.dp else 26.dp).testTag(if (r.mine) "score.mine" else "score.theirs").padding(end = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                Box(Modifier.width(4.dp).fillMaxHeight().background(side))
                FactionBadge(r.faction, r.mine, 22.dp)
                // APP-135: the side's avatar beside the badge (the picked figure, else the leader's; the badge again when there is no sheet)
                if (r.avatarKey != null || !r.modelId.isNullOrEmpty()) AvatarImage(r.avatarKey, r.modelId, r.look, r.faction, r.mine, 24.dp, side, Modifier.testTag(if (r.mine) "avatar.mine" else "avatar.theirs"))
                Text(Tr.t(if (r.mine) "ui.hud.side.you" else if (LocalTwoPlayers.current) "ui.hud.side.rival" else "ui.hud.side.ai"), color = P.bone, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                Text("\u265F${r.left}", color = P.bone, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                r.vp?.let { Text("$it ${Tr.t("ui.map.vp")}", color = P.gold, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
                if (r.active) Text("\u25B6", color = side, fontSize = 11.sp, maxLines = 1)
            }
        }
    }
}

/** APP-134: "Turn 2 / 5" at the bottom left in landscape, in the scoreboard's panel style. */
@Composable
internal fun HudTurnPanel(text: String, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(6.dp)
    Text(text, color = P.bone, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1,
        modifier = modifier.clip(shape).background(P.iron.copy(alpha = 0.9f), shape).border(1.dp, P.hair, shape).padding(horizontal = 8.dp, vertical = 5.dp))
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
    else -> SideColors.side(mine)
}

@Composable
internal fun FactionBadge(faction: String?, mine: Boolean, size: androidx.compose.ui.unit.Dp) {
    val c = androidx.compose.foundation.shape.CircleShape
    Box(
        Modifier.size(size).clip(c).background(factionColor(faction, mine), c).border(2.dp, SideColors.side(mine), c),
        contentAlignment = Alignment.Center,
    ) { Text(factionInitials(faction), color = P.bone, fontSize = if (size < 26.dp) 9.sp else 10.sp, lineHeight = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, style = CenteredText) }
}


/**
 * APP-28 H4: the target card. An attack armed from the map or the action bar shows here, over the bottom right of the map, instead of opening
 * the panel: the target, 🛡 when it is in cover, the chances, and the button to make the attack (or ✕). APP-137: when the target can be taken
 * several ways ([choices], two or more), a row of chips under the name switches between them ([onPick]); the ☰ that opened the panel is gone.
 */
@Composable
internal fun HudTargetCard(
    o: tc.engine.play.Option, verb: String, view: ViewState, onGo: () -> Unit, onCancel: () -> Unit, modifier: Modifier = Modifier, onInfo: ((Int) -> Unit)? = null,
    choices: List<Pair<tc.engine.play.Option, String>> = emptyList(), onPick: (tc.engine.play.Option) -> Unit = {},
) {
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
        if (choices.size > 1) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for ((c, label) in choices) {
                val on = c.action == o.action
                val cs = RoundedCornerShape(4.dp)
                Text(label, color = if (on) P.gold else P.bone, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("hud-chip").widthIn(max = 180.dp).clip(cs).background(if (on) P.gold.copy(alpha = 0.22f) else P.slate, cs)
                        .border(1.dp, if (on) P.gold else P.hair, cs).clickable { onPick(c) }.padding(horizontal = 8.dp, vertical = 5.dp))
            }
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
            TacticalButton("✕", onCancel, Modifier.width(48.dp), color = P.crimson, filled = false)
        }
    }
}

private fun pct(d: Double) = Tr.pct(d, 0)
