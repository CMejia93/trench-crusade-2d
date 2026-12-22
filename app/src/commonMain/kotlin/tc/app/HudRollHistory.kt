package tc.app

import androidx.compose.animation.core.tween
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.AnchoredDraggableState
import androidx.compose.foundation.gestures.DraggableAnchors
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.anchoredDraggable
import androidx.compose.foundation.gestures.animateTo
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.drop
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import tc.engine.i18n.Tr
import tc.engine.play.GameDriver
import tc.engine.play.InteractiveSession
import tc.engine.play.ViewState
import tc.engine.sim.RollEvent

/** APP-52: which rolls the history sheet lists. */
internal enum class RollFilter { ALL, MINE, THEIRS, MODEL }

/** True when the roll was made by one of the player's models (the target's side when nobody rolled), false for the opponent's, null when neither model is known. */
internal fun rollIsMine(e: RollEvent, view: ViewState): Boolean? = view.model(e.actorId ?: e.targetId ?: -1)?.mine

/** [rolls] (oldest first) cut by [f]; [modelId] is the model of [RollFilter.MODEL] (as the one rolling or the one rolled at). */
internal fun filterRolls(rolls: List<RollEvent>, view: ViewState, f: RollFilter, modelId: Int? = null): List<RollEvent> = when (f) {
    RollFilter.ALL -> rolls
    RollFilter.MINE -> rolls.filter { rollIsMine(it, view) == true }
    RollFilter.THEIRS -> rolls.filter { rollIsMine(it, view) == false }
    RollFilter.MODEL -> rolls.filter { modelId != null && (it.actorId == modelId || it.targetId == modelId) }
}

/** The rolls grouped by Turn, the newest Turn first and the newest roll first inside it. */
internal fun rollsByTurn(rolls: List<RollEvent>): List<Pair<Int, List<RollEvent>>> =
    rolls.groupBy { it.turn }.toList().sortedByDescending { it.first }.map { (t, es) -> t to es.asReversed() }

/**
 * APP-52 (docs/plans/2026-12-13-app-52-roll-history.md): every roll of the match, newest first under a sticky header per Turn; a tap expands a line
 * into its full [RollCard]. Filters: All, Mine, Opponent and, when it was opened from a model's sheet ([modelId]), that model. A panel over the
 * right half of the map in landscape, full screen in portrait (the caller's [modifier]). The list is read once on open and again when a new roll
 * arrives.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun RollHistorySheet(s: GameDriver, view: ViewState, modelId: Int?, onClose: (() -> Unit)?, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(6.dp)
    val latest = view.rolls.lastOrNull()?.id
    val all = remember(s, latest) { s.rollHistory() }
    var filter by remember(modelId) { mutableStateOf(if (modelId != null) RollFilter.MODEL else RollFilter.ALL) }
    var open by remember { mutableStateOf(setOf<Int>()) }
    val groups = remember(all, view.models, filter, modelId) { rollsByTurn(filterRolls(all, view, filter, modelId)) }
    Column(modifier.clip(shape).background(P.bg.copy(alpha = 0.97f), shape).border(1.dp, P.gold, shape)) {
        Row(Modifier.fillMaxWidth().padding(start = 10.dp, end = 4.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(Tr.t("ui.hud.diceHead", "n" to all.size), color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em, modifier = Modifier.weight(1f))
            if (onClose == null) Box(Modifier.heightIn(min = 44.dp)) else Box(Modifier.width(44.dp).heightIn(min = 44.dp).clickable(onClick = onClose), contentAlignment = Alignment.Center) { Text("✕", color = P.bone, fontSize = 16.sp) }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val chips = buildList {
                add(RollFilter.ALL to Tr.t("ui.hud.filter.all")); add(RollFilter.MINE to Tr.t("ui.hud.filter.mine")); add(RollFilter.THEIRS to Tr.t("ui.hud.filter.theirs"))
                if (modelId != null) add(RollFilter.MODEL to (view.model(modelId)?.name ?: Tr.t("ui.hud.filter.model")))
            }
            chips.forEach { (f, label) ->
                Text(label, color = if (filter == f) P.bg else P.bone, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.heightIn(min = 32.dp).clip(RoundedCornerShape(4.dp)).background(if (filter == f) P.gold else P.iron).clickable { filter = f }
                        .padding(horizontal = 10.dp, vertical = 7.dp))
            }
        }
        if (groups.isEmpty()) Text("—", color = P.muted, fontSize = 14.sp, modifier = Modifier.padding(12.dp))
        LazyColumn(Modifier.weight(1f, fill = false).fillMaxWidth(), contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            groups.forEach { (turn, es) ->
                stickyHeader(key = "t$turn") {
                    Text("Turn $turn", color = P.gold, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.fillMaxWidth().background(P.iron).padding(horizontal = 6.dp, vertical = 4.dp))
                }
                items(es.size, key = { es[it].id }) { i ->
                    val e = es[i]
                    if (e.id in open) Box(Modifier.clickable { open = open - e.id }) { RollCard(e, view) }
                    else RollLine(e, view, Modifier.clickable { open = open + e.id })
                }
            }
        }
    }
}

/** One roll as a line: who rolled at whom, its title and its outcome. */
@Composable
private fun RollLine(e: RollEvent, view: ViewState, modifier: Modifier) {
    Row(modifier.fillMaxWidth().heightIn(min = 32.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        view.model(e.actorId ?: -1)?.let { TokenBadge(it.glyph.toString(), it.mine, 18.dp) }
        e.targetId?.takeIf { it != e.actorId }?.let { t -> view.model(t)?.let { Text("→", color = P.ash, fontSize = 10.sp); TokenBadge(it.glyph.toString(), it.mine, 18.dp) } }
        Text(e.titleText, color = P.bone, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Pill(e.outcomeText, toneColor(e.tone))
    }
}

/** APP-136: the numbers of the roll history panel that is pulled down from the top centre. */
internal object HistoryDrawer {
    val HANDLE_WIDTH: Dp = 64.dp
    /** The handle's drawn height; its touch area is [HANDLE_TOUCH] tall. */
    val HANDLE_HEIGHT: Dp = 22.dp
    val HANDLE_TOUCH: Dp = 48.dp
    /** The room the action bar and the scoreboard keep at the bottom of the screen while the panel is open. */
    val BOTTOM_ROOM: Dp = 76.dp
    fun panelWidth(screenW: Dp): Dp = minOf(screenW - 12.dp, 520.dp)
    /** About 70% of the screen, and never so tall that the handle's touch area reaches the action bar and the scoreboard. */
    fun panelHeight(screenH: Dp): Dp = minOf(screenH * 0.7f, screenH - HANDLE_TOUCH - BOTTOM_ROOM).coerceAtLeast(120.dp)
    /** The handle shows once something has been rolled, and hides while any other panel is open. */
    fun handleShown(rolls: Int, otherPanelOpen: Boolean): Boolean = rolls > 0 && !otherPanelOpen
}

/**
 * APP-136 (docs/plans/2026-12-18-app-130-dice-colours-and-hud-panels.md): the roll history as a panel pulled down from a handle at the top centre.
 * The handle ([handleTop] from the top while the panel is closed) follows the finger and settles open or closed on release; a tap on it toggles it
 * ([onOpenChange]); the panel's ✕ closes it. [open] is the caller's state; [otherPanel] hides the handle while any other panel is open (it also shows only once something has been rolled).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun BoxScope.HudHistoryDrawer(s: GameDriver, view: ViewState, modelId: Int?, open: Boolean, otherPanel: Boolean, handleTop: Dp, screenW: Dp, screenH: Dp,
                                      onOpenChange: (Boolean) -> Unit) {
    val density = LocalDensity.current
    val panelH = HistoryDrawer.panelHeight(screenH)
    val panelPx = with(density) { panelH.toPx() }
    val velocity = with(density) { 125.dp.toPx() }
    val state = remember { AnchoredDraggableState(false, { it * 0.5f }, { velocity }, tween(SLIDE_MS), exponentialDecay()) }
    remember(panelPx) { state.updateAnchors(DraggableAnchors { false at 0f; true at panelPx }); panelPx }
    val openNow by rememberUpdatedState(open)
    val change by rememberUpdatedState(onOpenChange)
    LaunchedEffect(open, panelPx) { if (state.targetValue != open) state.animateTo(open) }
    LaunchedEffect(state) { snapshotFlow { state.settledValue }.drop(1).collect { if (it != openNow) change(it) } }
    val latest = view.rolls.lastOrNull()?.id
    val count = remember(s, latest) { s.rollHistory().size }
    val offset = state.offset.let { if (it.isNaN()) 0f else it }
    val progress = (offset / panelPx).coerceIn(0f, 1f)
    if (!HistoryDrawer.handleShown(count, otherPanel) && progress == 0f && !open) return
    val y = offset - panelPx + with(density) { handleTop.toPx() } * (1f - progress)
    Column(Modifier.align(Alignment.TopCenter).width(HistoryDrawer.panelWidth(screenW)).offset { IntOffset(0, y.toInt()) }, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.height(panelH).fillMaxWidth()) {
            if (progress > 0f) RollHistorySheet(s, view, modelId, { onOpenChange(false) }, Modifier.fillMaxSize().testTag("hud-history"))
        }
        Box(Modifier.width(HistoryDrawer.HANDLE_WIDTH).height(HistoryDrawer.HANDLE_TOUCH).testTag("hud-handle")
            .anchoredDraggable(state, Orientation.Vertical).clickable { onOpenChange(!open) }, contentAlignment = Alignment.TopCenter) {
            val shape = RoundedCornerShape(bottomStart = 8.dp, bottomEnd = 8.dp)
            Column(Modifier.width(HistoryDrawer.HANDLE_WIDTH).height(HistoryDrawer.HANDLE_HEIGHT).clip(shape).background(P.iron.copy(alpha = 0.95f), shape).border(1.dp, P.gold, shape),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Box(Modifier.width(26.dp).height(3.dp).clip(RoundedCornerShape(2.dp)).background(P.ash))
                Text("\uD83C\uDFB2 $count", color = P.bone, fontSize = 9.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }
    }
}
