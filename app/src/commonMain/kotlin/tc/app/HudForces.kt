package tc.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tc.engine.i18n.Tr
import tc.engine.play.GameDriver
import tc.engine.play.ModelView
import tc.engine.play.ViewState
import tc.engine.roster.Variants

/** APP-255: the panels that lie over the whole match, one at a time: a model's full status, the roll history and the two warbands. */
internal enum class FullPanel { MODEL, ROLLS, FORCES }

/**
 * APP-255 (docs/plans/2026-12-27-app-254-255-landscape-and-full-screen-panels.md): the frame of a [FullPanel], as the pause screen has it: dark behind, its
 * own ✕ where ☰ is, and [content] over most of the screen (it takes the modifier that places it, and scrolls inside). ✕, Back and a tap outside
 * close it ([onClose]). The match goes on behind it.
 */
@Composable
internal fun HudFullPanel(wide: Boolean, onClose: () -> Unit, content: @Composable (Modifier) -> Unit) {
    val close by rememberUpdatedState(onClose)
    BackHandler { close() }
    Box(Modifier.fillMaxSize().background(P.bg.copy(alpha = PAUSE_SCRIM)).testTag("full.outside").pointerInput(Unit) { detectTapGestures { close() } }) {
        val (start, top) = HudLayout.fullPanelStart(wide)
        // the inner taps end here: one on the panel itself is not one outside it
        content(Modifier.padding(start = start, top = top, end = HudLayout.FULL_EDGE, bottom = HudLayout.FULL_EDGE).fillMaxSize().pointerInput(Unit) { detectTapGestures { } })
        Box(Modifier.align(Alignment.TopStart).padding(6.dp).testTag("full.close")) { MapButton("✕", active = true) { close() } }
    }
}

/** APP-255: 🎲 in the row at the top left: every roll of the match. */
@Composable
internal fun DiceButton(on: Boolean, onClick: () -> Unit) {
    val says = Tr.t("ui.hud.rolls")
    Tip(says, "H", Modifier.testTag("hud-dice").semantics { contentDescription = says }) { MapButton("\uD83C\uDFB2", active = on, onClick = onClick) }
}

/** APP-255: one kind of model in a warband: how many are [left] of [total], how many of those are [down], and the model whose status a tap opens ([opens]: one still in the game when there is one). */
internal data class ForceKind(val name: String, val opens: ModelView, val total: Int, val left: Int, val down: Int) { val out get() = total - left }

/** The kinds of a side's [models], in the order its list has them. Models named by their player go under the entry's name when there are several of the kind. */
internal fun forceKinds(models: List<ModelView>): List<ForceKind> = models.groupBy { it.modelId }.values.map { ms ->
    val name = ms.map { it.name }.distinct().singleOrNull() ?: ms.firstNotNullOfOrNull { it.entryName } ?: ms.first().name
    ForceKind(name, ms.firstOrNull { it.alive && !it.down } ?: ms.firstOrNull { it.alive } ?: ms.first(), ms.size, ms.count { it.alive }, ms.count { it.down })
}

/**
 * APP-255: both warbands, opened by a tap on the scoreboard: side by side in landscape ([wide]), one under the other in portrait. Each has its name and whose
 * it is, faction and variant, its totals and each kind of model with how many are left; a tap on a kind opens its full status ([onModel]). The Glorious
 * Deeds come last. It shows only what the view holds: a scene's reinforcements as it counts them, and none of a Force left out. [factions]: what the sides'
 * models are, for a warband that does not say (one made up, or saved before).
 */
@Composable
internal fun HudForces(s: GameDriver, view: ViewState, factions: Pair<String?, String?>, modifier: Modifier = Modifier, wide: Boolean, onModel: (Int) -> Unit) {
    val shape = RoundedCornerShape(6.dp)
    Column(modifier.clip(shape).background(P.bg.copy(alpha = 0.97f), shape).border(1.dp, P.gold, shape).verticalScroll(rememberScrollState()).padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (wide) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ForceCard(s, view, true, factions.first, Modifier.weight(1f), onModel)
            ForceCard(s, view, false, factions.second, Modifier.weight(1f), onModel)
        } else {
            ForceCard(s, view, true, factions.first, Modifier, onModel)
            ForceCard(s, view, false, factions.second, Modifier, onModel)
        }
        Text(Tr.t("ui.deeds.title", "scenario" to shownName(s.scenario.name)), color = P.brass, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        GameDeeds(s)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ForceCard(s: GameDriver, view: ViewState, mine: Boolean, seen: String?, modifier: Modifier, onModel: (Int) -> Unit) {
    val side = if (mine) s.humanSide else 1 - s.humanSide
    val band = s.warbands[side]
    val faction = band.faction ?: seen
    val models = view.models.filter { it.mine == mine && !it.neutral }
    val left = models.filter { it.alive }
    val kinds = remember(models) { forceKinds(models) }
    val leftOut = remember(s, view.leftOut) { view.leftOut.count { id -> s.state.models.firstOrNull { it.id == id }?.side == side } }
    val color = SideColors.side(mine)
    Column(modifier.fillMaxWidth().panel().padding(6.dp).testTag(if (mine) "force.mine" else "force.theirs"), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FactionBadge(faction, mine, 28.dp)
            Column(Modifier.weight(1f)) {
                Text(band.name, color = P.bone, fontSize = 14.sp, lineHeight = 17.sp, fontWeight = FontWeight.Bold, fontFamily = serifFont, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val what = listOfNotNull(faction?.let { factionName(it) }, band.variant?.let { Variants.byId(it) }?.let { variantShort(it) })
                if (what.isNotEmpty()) Text(what.joinToString(" · "), color = P.ash, fontSize = 11.sp, lineHeight = 13.sp, modifier = Modifier.testTag("force.what"))
            }
            Text(Tr.t(if (mine) "ui.hud.side.you" else if (LocalTwoPlayers.current) "ui.hud.side.rival" else "ui.hud.side.ai"), color = color, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        FlowRow(Modifier.testTag("force.totals"), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Total(Tr.t("ui.forces.models", "left" to left.size, "total" to models.size), P.bone)
            Total(Tr.t("ui.forces.value", "left" to left.sumOf { it.cost }, "total" to models.sumOf { it.cost }), P.bone)
            Total("${if (mine) view.vpMine else view.vpTheirs} ${Tr.t("ui.map.vp")}", P.gold)
            (if (mine) view.waitingMine else view.waitingTheirs).takeIf { it > 0 }?.let { Total(Tr.t("ui.forces.waiting", "n" to it), P.ash) }
            if (leftOut > 0) Total(Tr.t("ui.forces.leftOut", "n" to leftOut), P.ash)
            view.attacking?.let { a -> Total(Tr.t(if (a == mine) "scene.attacker" else "scene.defender"), color) }
        }
        for (k in kinds) Row(
            Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(RoundedCornerShape(4.dp)).background(P.iron).hand().clickable(role = Role.Button) { onModel(k.opens.id) }.padding(horizontal = 6.dp, vertical = 2.dp).testTag("force.kind"),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(Modifier.size(38.dp).alpha(if (k.left == 0) 0.4f else 1f), contentAlignment = Alignment.Center) { UnitFigure(k.opens.modelId, 38.dp, look = k.opens.look) }
            Text(k.name, color = if (k.left == 0) P.muted else P.bone, fontSize = 12.sp, lineHeight = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            if (k.down > 0) State("⤓${k.down}", Tr.t("ui.forces.down", "n" to k.down), P.amber)
            if (k.out > 0) State("☠${k.out}", Tr.t("ui.forces.out", "n" to k.out), P.crimson)
            Text("${k.left} / ${k.total}", color = if (k.left == 0) P.muted else P.bone, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

@Composable
private fun Total(text: String, color: Color) = Text(text, color = color, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)

/** How many of a kind are Down or Out of Action: a sign and a number, said in words to a screen reader. */
@Composable
private fun State(text: String, says: String, color: Color) = Text(text, color = color, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.semantics { contentDescription = says })
