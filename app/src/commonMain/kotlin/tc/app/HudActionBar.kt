package tc.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tc.engine.i18n.Tr
import tc.engine.play.PointAction
import tc.engine.play.Prompt
import tc.engine.play.TargetKind
import tc.engine.play.ViewState

/**
 * APP-28 H3 (docs/plans/2026-12-12-contextual-unit-hud.md): in the tactical HUD, your Activation's choices as one bar at the bottom of the map
 * instead of the side panel. APP-85 (docs/plans/2026-12-17-app-85-action-bar-and-notifications.md): centred and compact, in the order
 * 👁 (APP-282), Movement, Charge / Retreat, Spells / Abilities, Attacks, End. There is no Move button: the move cells show by default and
 * Dash is a toggle (on: the Dash cells; off: the Move cells). Charge and Retreat share a slot (Charge when there is a target, Retreat when the
 * model is engaged; both when a rule gives both). Attacks is one button for Shoot and Fight. APP-139: the HUD has no
 * game panel: Black Heart (♥) and the Blessing Markers set aside (✦ +n) are buttons of the bar. APP-182: Attacks, Charge and Act all choose a
 * target in the row that takes the bar's place ([HudTargetRow]).
 */

/**
 * APP-85: one button of the action bar: what it shows and does, worked out without Compose so the order can be tested. APP-128: an [icon]
 * over a short [label], and a [count] as a small badge in the top right corner, so the label fits the narrower equal-size buttons.
 */
internal data class BarButton(val id: String, val icon: String, val label: String = "", val count: Int? = null, val selected: Boolean = false, val enabled: Boolean = true,
    /** APP-139: what TalkBack reads for a button whose icon and label say little on their own (♥, ✦ +n); null: the icon and label. */
    val desc: String? = null,
    /** APP-215: greyed but still tappable: Act when every spell is blocked (the row tells why), APP-286: Charge when no enemy in sight can be charged (the top row tells why). */
    val dim: Boolean = false,
    /** APP-282: a second icon beside [icon] (the movement button's ⚡), which of the two is on (0, 1, null: neither) and which have no step left. */
    val icon2: String = "", val lit: Int? = null, val struck: Set<Int> = emptySet())

/**
 * APP-139: Black Heart and the Blessing Markers set aside, for the active model's next Success Roll, as the bar shows them. [heartSin]: the Sin
 * Markers that can pay for Black Heart (0: no ♥); [heartArmed]: it is cast on the next roll. [blessMax]: the Blessing Markers the model can
 * set aside (0: no ✦); [blessNext]: how many are set aside now.
 */
internal data class RollBoosts(val heartSin: Int = 0, val heartArmed: Boolean = false, val blessMax: Int = 0, val blessNext: Int = 0,
    /** Luck of the Devil (Piece of Silver): the dice put aside (0: no ⚅), and whether the next roll takes one. */
    val silver: Int = 0, val silverArmed: Boolean = false)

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

/** SIM-58: a movement budget in hundredths of an inch as the buttons show it: whole inches, or one decimal in the player's number format ("2.5"). */
internal fun budgetInches(h: Int): String = ((h + 5) / 10).let { if (it % 10 == 0) "${it / 10}" else Tr.num(it / 10.0) }

/**
 * APP-85: the action bar's buttons in Christian's order: 👁 (APP-282), ⚡ Dash, Charge / Retreat, Spells, Attacks, the Faithful Followers switch (SIM-3),
 * End. [retreating]: a drag means a Retreat and not a Move beside the enemies (RULES-32), as it always does with no Move cells. APP-139: ♥ Black Heart and ✦ +n (Blessing Markers set
 * aside) after Attacks, each only when the model can use it ([boosts]). APP-182: [points], the ACTIONs that can be aimed at a point, count with Act or Attacks.
 */
internal fun barButtons(p: Prompt.PickAction, mode: MoveCtl, dashed: Boolean, eye: Boolean, switchName: String?, points: List<PointAction> = emptyList(),
    boosts: RollBoosts = RollBoosts(), looking: Boolean = false): List<BarButton> = buildList {
    if (eye) iconAndLabel(Tr.t("ui.look.button")).let { (i, l) -> add(BarButton("eye", i, l, selected = looking)) }
    // APP-260: one button for off, Move, Dash. Off shows the inches the next press gives. APP-282: both icons, the one on lit.
    if (p.moveCells.isNotEmpty() || p.dashCells.isNotEmpty() || dashed) {
        val dash = mode == MoveCtl.DASH || p.moveCells.isEmpty() && mode != MoveCtl.MOVE
        val lit = when (mode) { MoveCtl.MOVE -> 0; MoveCtl.DASH -> 1; else -> null }
        val label = if (dash) (if (dashed) "" else "🎲 ") + "${budgetInches(p.reach.dashBudget)}\"" else "${budgetInches(p.reach.moveBudget)}\""
        val struck = buildSet { if (p.moveCells.isEmpty()) add(0); if (p.dashCells.isEmpty()) add(1) }
        add(BarButton("move", "👣", label, selected = lit != null, enabled = !dash || p.dashCells.isNotEmpty(),
            desc = Tr.t(when (lit) { 0 -> "ui.hud.movement.move"; 1 -> "ui.hud.movement.dash"; else -> "ui.hud.movement.off" }), icon2 = "⚡", lit = lit, struck = struck))
    }
    if (p.charges.isNotEmpty()) add(BarButton("charge", ActCat.Charge.icon, ActCat.Charge.title, p.charges.size))
    else if (p.blockedCharges.isNotEmpty()) add(BarButton("charge", ActCat.Charge.icon, ActCat.Charge.title, dim = true))   // APP-286: a tap says why
    if (p.retreatCells.isNotEmpty()) add(BarButton("retreat", "↩", Tr.t("ui.hud.retreat"), selected = mode == MoveCtl.RETREAT))
    val spells = (p.casts.map { it.action.spell } + points.filter { it.cast }.map { it.id }).distinct().size
    if (spells > 0) add(BarButton("cast", ActCat.Cast.icon, Tr.t("ui.hud.act"), spells))
    else if (p.blockedCasts.isNotEmpty()) add(BarButton("cast", ActCat.Cast.icon, Tr.t("ui.hud.act"), dim = true))
    val attacks = p.shoots.size + p.fights.size + points.count { !it.cast }
    // APP-189: with no target too, while a weapon could be shot: a tap shows how far each reaches
    if (attacks > 0 || p.ranges.isNotEmpty()) add(BarButton("attacks", if (p.fights.isEmpty()) ActCat.Shoot.icon else ActCat.Fight.icon, Tr.t("ui.hud.attacks"), attacks))
    else if (p.blockedShots.isNotEmpty()) add(BarButton("attacks", ActCat.Shoot.icon, Tr.t("ui.hud.attacks"), dim = true))   // APP-287: a tap says why
    if (boosts.heartSin > 0) add(BarButton("heart", "♥", Tr.t("ui.hud.heart"), selected = boosts.heartArmed,
        desc = Tr.t(if (boosts.heartArmed) "ui.game.heart.armed" else "ui.game.heart.arm", "sin" to boosts.heartSin)))
    if (boosts.blessMax > 0) add(BarButton("bless", "✦", "+${boosts.blessNext}", selected = boosts.blessNext > 0,
        desc = Tr.t("ui.hud.bless.desc", "n" to boosts.blessNext, "max" to boosts.blessMax.coerceAtMost(BLESS_STEP_MAX))))
    if (boosts.silver > 0) add(BarButton("silver", "⚅", Tr.t("ui.hud.silver"), boosts.silver, selected = boosts.silverArmed, desc = Tr.t(if (boosts.silverArmed) "ui.game.silver.armed" else "ui.game.silver.arm", "n" to boosts.silver)))
    if (p.switchTo != null && switchName != null) add(BarButton("switch", "⇄", switchName))
    val (endIcon, endLabel) = iconAndLabel(Tr.t(if (p.command != null) "ui.hud.commandDone" else "ui.hud.end"))   // APP-269: "Done" closes the order, not the Activation
    add(BarButton("end", endIcon, endLabel))
}

/** APP-269: what goes on while a unit carries out an ACTION on another's order ("Slavemaster: Yoke Fiend moves"); null in an Activation. */
internal fun commandText(p: Prompt.PickAction, view: ViewState): String? {
    val rule = ruleName(p.commandRule ?: return null); val name = view.model(p.active.id)?.name ?: p.active.def.name
    return when (p.command ?: return null) {
        tc.engine.sim.Command.MOVE -> Tr.t("card.specials.moves", "spell" to rule, "v" to name)
        tc.engine.sim.Command.CHARGE -> Tr.t("card.specials.command_charge", "spell" to rule, "model" to name)
        tc.engine.sim.Command.FIGHT -> Tr.t("card.specials.command_fight", "spell" to rule, "model" to name)
        tc.engine.sim.Command.SHOOT -> Tr.t("card.specials.command_shoot", "spell" to rule, "model" to name)
    }
}

/** APP-128: the bar's buttons as [HudActionBar] shows them, so the screen can lay the bar out (and move the counter) before drawing it. */
internal fun barButtonsFor(p: Prompt.PickAction, view: ViewState, mode: MoveCtl, eye: Boolean, switch: Boolean, points: List<PointAction> = emptyList(),
    boosts: RollBoosts = RollBoosts(), looking: Boolean = false): List<BarButton> {
    val switchName = if (!switch) null else view.pairId?.let { view.model(it) }?.name ?: Tr.t("ui.hud.switch")
    return barButtons(p, mode, view.active?.dashed == true, eye, switchName, points, boosts, looking)
}

/** APP-139: the bar's ♥ and ✦ for the active model, read from the prompt, the view (its Blessing Markers) and what the player has set. */
internal fun rollBoosts(p: Prompt.PickAction, view: ViewState, heartArmed: Boolean, blessNext: Int, silverArmed: Boolean = false): RollBoosts =
    RollBoosts(p.blackHeartSin, heartArmed && p.blackHeartSin > 0, view.activeId?.let { view.model(it) }?.blessing ?: 0, blessNext, view.silver, silverArmed && view.silver > 0)

@Composable
internal fun HudActionBar(
    p: Prompt.PickAction, view: ViewState, mode: MoveCtl,
    /** APP-260: the movement button, pressed. */
    onMove: () -> Unit,
    /** APP-182: Attacks, Charge or Act tapped: choose a target for it. */
    onTargets: (TargetKind) -> Unit, onEnd: () -> Unit, modifier: Modifier = Modifier,
    /** APP-282: 👁 looks from the active model's eyes, and back ([looking]: it does now); null: no 👁. */
    onEye: (() -> Unit)? = null, looking: Boolean = false,
    /** APP-128: how large the buttons are and in how many rows ([HudGrid.bar]). */
    layout: BarLayout,
    /** SIM-3, Faithful Followers: switches to the other model of a paired Activation. */
    onSwitch: ((tc.engine.sim.Action) -> Unit)? = null,
    /** The ACTIONs that can be aimed at a point now ([barButtons]). */
    points: List<PointAction> = emptyList(),
    /** APP-139: ♥ and ✦ as shown ([rollBoosts]); a tap on ♥ toggles Black Heart, one on ✦ steps the markers set aside ([nextBless]). */
    boosts: RollBoosts = RollBoosts(), onHeart: () -> Unit = {}, onBless: () -> Unit = {}, onSilver: () -> Unit = {},
    /** RULES-32, APP-259: Retreat on the bar, on and off; only with it on does a tap or drag Retreat. */
    onRetreat: () -> Unit = {},
) {
    val list = barButtonsFor(p, view, mode, onEye != null, onSwitch != null, points, boosts, looking)
    HudBar(list, layout, modifier) { b ->
        when (b.id) {
            "eye" -> onEye?.invoke()
            "move" -> onMove()
            "charge" -> onTargets(TargetKind.CHARGE)
            "retreat" -> onRetreat()
            "cast" -> onTargets(TargetKind.CASTS)
            "attacks" -> onTargets(TargetKind.ATTACKS)
            "heart" -> onHeart()
            "bless" -> onBless()
            "silver" -> onSilver()
            "switch" -> p.switchTo?.let { onSwitch?.invoke(it) }
            "end" -> onEnd()
        }
    }
}

/**
 * APP-128, APP-284: a bar of equal buttons laid out by [layout] (rows of `perRow`; a short last row starts at the left), each an icon over a short label with its count as a
 * badge. Without room for the labels ([BarLayout.labels]) the icon stands alone and TalkBack still reads the name (a label of up to 3 characters, the ✦ button's "+1", and
 * the movement button's inches stay: they are the button's state).
 */
@Composable
internal fun HudBar(list: List<BarButton>, layout: BarLayout, modifier: Modifier = Modifier, onPress: (BarButton) -> Unit) {
    val hints = LocalKeyHints.current   // APP-119
    @Composable fun button(b: BarButton) {
        val color = barColor(b)
        val ink = if (!b.enabled || b.dim) P.muted else if (b.selected) color else P.bone
        val s = RoundedCornerShape(4.dp)
        val label = if (layout.labels) b.label else if (b.id == "move") b.label.replace(" ", "") else b.label.takeIf { b.icon.isEmpty() || it.length <= 3 }.orEmpty()
        val read = b.desc ?: b.label.takeIf { label.isEmpty() && it.isNotEmpty() }
        Box(
            Modifier.testTag("hud-barbtn").let { m -> if (read != null) m.semantics { contentDescription = read } else m }.size(layout.buttonW, layout.buttonH).clip(s).background(P.iron.copy(alpha = 0.94f), s).background(if (b.selected) color.copy(alpha = 0.22f) else P.slate, s)
                .border(1.dp, if (b.selected) color else P.hair, s).hand(b.enabled).clickable(enabled = b.enabled) { onPress(b) }.padding(horizontal = 2.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (b.icon2.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) { StepIcons(b, if (layout.labels) 15.sp else 12.sp, 19.sp) }
                else if (b.icon.isNotEmpty()) Text(b.icon, color = ink, fontSize = 17.sp, lineHeight = 19.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                if (label.isNotEmpty()) Text(label, color = ink, fontSize = 9.sp, lineHeight = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            barKey(b.id)?.takeIf { hints }?.let { Text(it, color = P.brass, fontSize = 8.sp, lineHeight = 9.sp, maxLines = 1, modifier = Modifier.align(Alignment.TopStart).padding(top = 1.dp)) }
            if (b.count != null) Text("${b.count}", color = P.bone, fontSize = 9.sp, lineHeight = 9.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                modifier = Modifier.align(Alignment.TopEnd).padding(top = 2.dp).clip(RoundedCornerShape(3.dp)).background(color.copy(alpha = 0.55f)).padding(horizontal = 3.dp, vertical = 1.dp))
        }
    }
    Column(modifier.width(layout.width), verticalArrangement = Arrangement.spacedBy(HudGrid.GAP)) {
        for (row in list.chunked(layout.perRow)) Row(horizontalArrangement = Arrangement.spacedBy(HudGrid.GAP)) { for (b in row) button(b) }
    }
}

private fun barColor(b: BarButton): Color = when (b.id) { "move" -> if (b.lit == 1) P.amber else P.blue; "retreat" -> P.crimson; "end" -> P.crimson; "eye" -> P.brass; else -> P.gold }

/**
 * APP-282: the movement button's two icons. An emoji takes no text colour, so each is painted over in its own: bone with movement off, else the
 * colour of the step that is on and muted for the other; one whose step is used up is struck through.
 */
@Composable
private fun StepIcons(b: BarButton, size: androidx.compose.ui.unit.TextUnit, line: androidx.compose.ui.unit.TextUnit) {
    for ((i, icon) in listOf(b.icon, b.icon2).withIndex()) {
        val ink = when (b.lit) { null -> P.bone; i -> barColor(b); else -> P.muted }
        val struck = i in b.struck
        Text(icon, color = ink, fontSize = size, lineHeight = line, maxLines = 1, modifier = Modifier.drawWithContent {
            drawIntoCanvas { c ->
                c.saveLayer(Rect(0f, 0f, this.size.width, this.size.height), Paint().apply { colorFilter = ColorFilter.tint(ink) })
                drawContent()
                c.restore()
            }
            if (struck) drawLine(P.bone, Offset(0f, this.size.height * 0.8f), Offset(this.size.width, this.size.height * 0.2f), 1.5.dp.toPx())
        })
    }
}

/** APP-134, APP-283: one side of the score ([HudScore]). [vp] is null when the scenario shows none; [active] is the side whose model has the current Activation. */
internal data class ScoreRow(val mine: Boolean, val faction: String?, val left: Int, val vp: Int?, val active: Boolean, val avatarKey: String? = null, val modelId: String? = null, val look: Int = 0,
    /** SCENARIOS-23: how many of [left] are reinforcements still to come, and whether this side attacks (null: the scenario has no attacker). */
    val waiting: Int = 0, val attacks: Boolean? = null)

/** APP-134: the two rows, yours first: models not Out of Action ([forceCounts]), VP, and the side acting (the active model's, none between Activations). */
internal fun scoreRows(view: ViewState, mineFaction: String?, theirFaction: String?, showVp: Boolean = true, avatar: String? = Settings.avatar): List<ScoreRow> {
    val (mine, theirs) = forceCounts(view)
    val actingMine = view.activeId?.let { id -> view.models.firstOrNull { it.id == id }?.mine }
    // APP-135: your avatar is the figure you picked ([avatar]), else your warband's leader; the opponent's is its leader
    val mineLeader = Avatars.leaderOf(view, true); val theirLeader = Avatars.leaderOf(view, false)
    return listOf(
        ScoreRow(true, mineFaction, mine, view.vpMine.takeIf { showVp }, actingMine == true, avatar, mineLeader?.modelId, mineLeader?.look ?: 0, view.waitingMine, view.attacking),
        ScoreRow(false, theirFaction, theirs, view.vpTheirs.takeIf { showVp }, actingMine == false, null, theirLeader?.modelId, theirLeader?.look ?: 0, view.waitingTheirs, view.attacking?.not()),
    )
}

/** APP-134: "Turn 2 / 5", or the deployment before Turn 1. */
internal fun turnText(view: ViewState): String =
    if (view.turn == 0) Tr.t("ui.hud.turn.deploy") else Tr.t("ui.hud.turn", "turn" to view.turn, "max" to view.maxTurns)

/** APP-80: your models and the opponent's that are not Out of Action (undeployed ones count: they are still in the game). */
internal fun forceCounts(view: ViewState): Pair<Int, Int> = view.models.count { it.mine && it.alive } to view.models.count { !it.mine && it.alive }

/** APP-80: the faction a side plays, as most of its models are entered (a hired Mercenary is entered under its hiring faction too). */
internal fun sideFaction(factions: List<String>): String? = factions.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key

/** APP-256: the faction of your side and of the other one, from the warbands (a web match just started has no models in its view yet), else from the table's models. */
internal fun sideFactions(s: tc.engine.play.GameDriver): Pair<String?, String?> {
    fun of(side: Int) = s.warbands.getOrNull(side)?.faction ?: sideFaction(s.state.models.filter { it.side == side }.map { it.def.faction })
    return of(s.humanSide) to of(1 - s.humanSide)
}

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
