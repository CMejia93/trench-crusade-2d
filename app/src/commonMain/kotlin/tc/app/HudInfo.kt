package tc.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tc.engine.play.ViewState
import tc.engine.sim.RollEvent

/** APP-284: a part of the information's side: the dice, the odds or a unit's summary. [tag] names its place; [content] takes its size. */
internal class InfoPart(val panel: HudPanel, val tag: String, val shown: Boolean, val content: @Composable (Modifier) -> Unit)

/** The [parts] that show, in their order: in landscape every one, in portrait the dice and the first of the others (the rest come back when there is room); while a
 * [question] shows (APP-294, at the bottom) the dice or, without them, the first of the others. */
internal fun infoShown(parts: List<InfoPart>, wide: Boolean, question: Boolean = false): List<InfoPart> = parts.filter { it.shown }.let { on ->
    if (wide) return@let on
    val dice = on.filter { it.panel == HudPanel.ROLLS }
    dice + on.filter { it.panel != HudPanel.ROLLS }.take(if (question && dice.isNotEmpty()) 0 else 1)
}

/**
 * APP-284 (docs/plans/2026-12-30-app-282-284-match-screen.md): the information's side. Landscape: one panel against the left edge, from row to row, with [parts] as its
 * sections; the last one takes the height left. Portrait: under the top row, one under the other. Nothing is drawn when there is nothing to show.
 * [place] records where a part (or the panel, "hud-info") stands.
 */
@Composable
internal fun HudInfo(grid: HudGrid, parts: List<InfoPart>, modifier: Modifier = Modifier, question: Boolean = false, place: @Composable (String) -> Modifier) {
    val on = infoShown(parts, grid.wide, question)
    if (!grid.wide) {
        Column(modifier.padding(start = grid.edge, top = grid.panelTop).width(grid.side), verticalArrangement = Arrangement.spacedBy(HudGrid.GAP)) {
            for (p in parts) key(p.panel) { HudSlide(p in on, HudLayout.edgeOf(p.panel, false)) { p.content(place(p.tag).fillMaxWidth()) } }
        }
        return
    }
    val last = rememberLast(on.map { it.panel }.takeIf { it.isNotEmpty() }).orEmpty()
    HudSlide(on.isNotEmpty(), HudLayout.edgeOf(HudPanel.STATS, true), modifier.padding(top = grid.panelTop)) {
        CompositionLocalProvider(LocalNarrow provides true) {
            Sections(place("hud-info").size(grid.side, grid.panelH).hudFrame(P.gold).keepTaps().padding(3.dp)) {
                for (p in parts) if (p.panel in last) key(p.panel) { Box(propagateMinConstraints = true) { p.content(place(p.tag)) } }
            }
        }
    }
}

/** Sections from top to bottom: each as high as it is, but leaving [HudGrid.SECTION_MIN] for every one after it; the last takes the rest. */
@Composable
private fun Sections(modifier: Modifier, content: @Composable () -> Unit) = Layout(content, modifier) { parts, c ->
    val gap = HudGrid.GAP.roundToPx(); val least = HudGrid.SECTION_MIN.roundToPx()
    var left = c.maxHeight
    val placed = parts.mapIndexed { i, p ->
        val after = parts.size - 1 - i
        val most = (left - after * (least + gap)).coerceAtLeast(0)
        p.measure(if (after == 0) Constraints.fixed(c.maxWidth, most) else Constraints(c.maxWidth, c.maxWidth, 0, most)).also { left -= it.height + gap }
    }
    layout(c.maxWidth, c.maxHeight) { var y = 0; for (p in placed) { p.place(0, y); y += p.height + gap } }
}

/** APP-49: the roll that shows now, and whether a tap has pinned it with its full card. */
internal class RollsShown {
    var shown by mutableStateOf<RollEvent?>(null)
    var pinned by mutableStateOf(false)
    fun close() { pinned = false; shown = null }
}

/**
 * APP-49, APP-131: the newest roll, on the information's side, which comes with its first dice, once the camera is there (APP-253; [gliding]: it is on its way to a
 * roll with no animation; [comesAfter] ms after the roll, and not before the time [notBefore]). Its dice roll in step with the action (APP-51, [clockOf]); it hides
 * 2.5 s after they land. Shown once per roll; the rolls of one action take turns. APP-209: the hit of an attack that asks something stays until the attack goes on.
 * [HudRolls] draws it.
 */
@Composable
internal fun rememberRolls(view: ViewState, clockOf: (RollEvent) -> DiceClock, gliding: Boolean, comesAfter: () -> Long, notBefore: () -> Long): RollsShown {
    val r = remember { RollsShown() }
    val last = view.rolls.lastOrNull()
    val latestClock by rememberUpdatedState(clockOf)
    LaunchedEffect(newestRoll(view)) {
        if (last == null) return@LaunchedEffect
        // APP-209: the attack ended with no more dice, so the newest roll is one from before it
        r.shown?.let { if (it.open && last.id < it.id) { if (!r.pinned) r.shown = null; return@LaunchedEffect } }
        // APP-253: the strip of an earlier roll makes way while the camera glides to this one
        if (!r.pinned && r.shown?.id != last.id && latestClock(last).let { it.begins() > uptimeMillis() + SLIDE_MS }) r.shown = null
        kotlinx.coroutines.delay(comesAfter())
        waitUntil(notBefore)
        val now = uptimeMillis()
        for (e in view.rolls.filter { it === last || latestClock(it).rolling(now) }) {
            val clock = latestClock(e)
            waitUntil { clock.begins() }
            r.pinned = false
            r.shown = e
            // APP-51: the 2.5 s start when the dice have landed (a tap lands them at once); APP-93: a later roll of the action waits its turn
            if (e === last) waitUntil { clock.end() } else waitUntil { clock.over() }
        }
        if (last.open) return@LaunchedEffect
        kotlinx.coroutines.delay(2500)
        if (r.shown === last && !r.pinned) r.shown = null
    }
    LaunchedEffect(gliding) { if (gliding && !r.pinned && r.shown?.open != true) r.shown = null }
    return r
}

/**
 * The dice of [r] as a compact strip. A tap while they roll lands them at once, one while the game shows their result goes on (APP-93); after that a tap pins it and shows
 * the full [RollCard], a second tap or ✕ closes it. APP-84: while it slides out it shows its last roll.
 */
@Composable
internal fun HudRolls(r: RollsShown, view: ViewState, clockOf: (RollEvent) -> DiceClock, modifier: Modifier = Modifier) {
    val e = rememberLast(r.shown) ?: return
    val clock = clockOf(e)
    // in portrait the card leaves the table half of the screen; in landscape its section bounds it
    Box(modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState()).clickable {
        if (clock.busy(uptimeMillis())) clock.tap() else if (r.pinned) r.close() else r.pinned = true
    }) {
        if (r.pinned) Box {
            RollCard(e, view)
            Text("✕", color = P.ash, fontSize = 13.sp, modifier = Modifier.align(Alignment.TopEnd).clickable { r.close() }.padding(horizontal = 6.dp, vertical = 2.dp))
        } else RollStrip(e, view, Modifier.alpha(0.95f).fillMaxWidth(), clock)
    }
}
