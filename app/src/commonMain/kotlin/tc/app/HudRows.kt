package tc.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tc.engine.i18n.Tr

/*
 * APP-283 (docs/plans/2026-12-30-app-282-284-match-screen.md): the pieces of the match's top row (score, information, camera) and bottom row (Turn, notification,
 * ☰ ↶). They float over the map with nothing behind them; [HudGrid] gives each its place and size.
 */

/** Takes touches [up] over, [down] under and [side] beside what the parent draws, which keeps its size. */
internal fun Modifier.reach(up: Dp = 0.dp, down: Dp = 0.dp, side: Dp = 0.dp): Modifier = layout { m, c ->
    val u = up.roundToPx(); val s = side.roundToPx()
    val p = m.measure(Constraints.fixed(c.maxWidth + s * 2, c.maxHeight + u + down.roundToPx()))
    layout(c.maxWidth, c.maxHeight) { p.place(-s, -u) }
}

private val ROW_SHAPE = RoundedCornerShape(6.dp)
/** The frame of a piece of the two rows and of the panels between them. */
internal fun Modifier.hudFrame(line: Color = P.hair): Modifier = clip(ROW_SHAPE).background(P.iron.copy(alpha = 0.92f), ROW_SHAPE).border(1.dp, line, ROW_SHAPE)
/** A panel's own taps end in it, so none reaches the table under it. */
internal fun Modifier.keepTaps(): Modifier = pointerInput(Unit) { detectTapGestures { } }

/**
 * A small button of the HUD: drawn in the size [modifier] gives it, it takes touches [up], [down] and [side] past that. [tag] is on what is drawn; [says] is read by
 * TalkBack and by the mouse's card.
 */
@Composable
internal fun SmallButton(face: String, tag: String, modifier: Modifier = Modifier, says: String? = null, key: String? = null, active: Boolean = false, enabled: Boolean = true,
    ink: Color? = null, size: TextUnit = 14.sp, up: Dp = 0.dp, down: Dp = 0.dp, side: Dp = 0.dp, lines: Int = 1, more: @Composable BoxScope.() -> Unit = {}, onClick: () -> Unit) {
    val shape = RoundedCornerShape(4.dp)
    val body: @Composable (Modifier) -> Unit = { m ->
        Box(m.testTag(tag)) {
            Box(Modifier.reach(up, down, side).let { r -> if (says != null) r.semantics { contentDescription = says } else r }.hand(enabled).clickable(enabled = enabled, onClick = onClick).padding(top = up, bottom = down, start = side, end = side)) {
                Box(Modifier.fillMaxSize().clip(shape).background(P.iron.copy(alpha = 0.92f), shape).border(1.dp, if (active) P.brass else P.hair, shape), contentAlignment = Alignment.Center) {
                    FitText(face, Modifier.padding(horizontal = 1.dp), maxSp = size, minSp = if (size.value > 9f) 9.sp else size, maxLines = lines, color = if (!enabled) P.muted else ink ?: if (active) P.brass else P.bone, fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center, style = TIGHT)
                    more()
                }
            }
        }
    }
    // the card's own box takes the place, the button fills it
    if (says != null) Tip(says, key, modifier) { body(Modifier.fillMaxSize()) } else body(modifier)
}

/** What the camera piece shows of the map's ceiling (APP-246): [now] in inches (null: all of the terrain), a step up or down (null: none further), and whether something above can be reached ([more]). */
internal class Ceiling(val now: Int?, val up: (() -> Unit)?, val down: (() -> Unit)?, val more: Boolean)

/**
 * The camera piece: 2D/3D, 🎲, 📏 and ▼ 8" ▲, equally wide; on one line in landscape, the ceiling on a second in portrait. In the Eye view ⤢ (back to the table) takes
 * 2D/3D's place and − ×2 + the ceiling's. [switch] draws the 2D/3D button in the place it is given; [dice] is null where the rolls are always listed (the wide PC window).
 */
@Composable
internal fun HudCameraPiece(grid: HudGrid, eye: Boolean, switch: (@Composable (Modifier, up: Dp, down: Dp) -> Unit)?, dice: (() -> Unit)?, diceOn: Boolean, tapeOn: Boolean, onTape: () -> Unit,
    ceiling: Ceiling?, onEyeBack: () -> Unit, modifier: Modifier = Modifier, eyeZoom: Double = 1.0, onEyeZoom: (Double) -> Unit = {}) {
    val h = HudGrid.BUTTON_H
    // the first line reaches up to the screen's edge, the last one down past its section, until each is 40 dp high
    val up1 = if (grid.wide) 2.dp else grid.edge
    val reachDown = HudGrid.TOUCH - h - if (grid.wide) up1 else 0.dp
    val cell = Modifier.height(h)
    @Composable fun first(m: Modifier, down: Dp) {
        if (eye) SmallButton("⤢", "hud-eye-back", m, Tr.t("ui.target.table"), "0", up = up1, down = down, onClick = onEyeBack)
        else switch?.invoke(m, up1, down)
    }
    @Composable fun rolls(m: Modifier, down: Dp) = dice?.let { SmallButton("🎲", "hud-dice", m, Tr.t("ui.hud.rolls"), "H", active = diceOn, up = up1, down = down, onClick = it) }
    @Composable fun tape(m: Modifier, down: Dp) = SmallButton("📏", "hud-tape", m, Tr.t("ui.tape.button"), "T", active = tapeOn, up = up1, down = down, onClick = onTape)
    val second = eye || ceiling != null
    @Composable fun low(m: Modifier, up: Dp) {
        if (eye) SmallButton("−", "eye.out", m, enabled = eyeZoom > 1.005, up = up, down = reachDown) { onEyeZoom(1 / EYE_ZOOM_STEP) }
        else ceiling?.let { c -> SmallButton("▼", "level.down", m, Tr.t("ui.map.level.lower"), "PgDn", enabled = c.down != null, up = up, down = reachDown) { c.down?.invoke() } }
    }
    @Composable fun now(m: Modifier) = Box(m.hudFrame(), contentAlignment = Alignment.Center) {
        val all = !eye && ceiling?.now == null
        FitText(if (eye) eyeZoomLabel(eyeZoom) else ceiling?.now?.let { "$it\"" } ?: Tr.t("ui.map.level.all"), Modifier.padding(horizontal = 1.dp).testTag(if (eye) "eye.zoom" else "level.now"), maxSp = 12.sp, minSp = 9.sp, color = if (all || eye) P.bone else P.brass, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, style = TIGHT)
    }
    @Composable fun high(m: Modifier, up: Dp) {
        if (eye) SmallButton("+", "eye.in", m, enabled = eyeZoom < tc.engine.play.EyeCamera.FOV_DEG / tc.engine.play.EyeCamera.MIN_FOV_DEG - 0.005, up = up, down = reachDown) { onEyeZoom(EYE_ZOOM_STEP) }
        else ceiling?.let { c -> SmallButton("▲", "level.up", m, Tr.t("ui.map.level.higher"), "PgUp", enabled = c.up != null, up = up, down = reachDown,
            more = { if (c.more) Box(Modifier.align(Alignment.TopEnd).padding(3.dp).size(7.dp).background(P.amber, CircleShape).testTag("level.more")) }) { c.up?.invoke() } }
    }
    val gap = Arrangement.spacedBy(2.dp)
    if (grid.wide) Row(modifier.padding(top = up1), horizontalArrangement = gap, verticalAlignment = Alignment.Top) {
        val m = cell.weight(1f)
        if (eye || switch != null) first(m, reachDown)
        rolls(m, reachDown); tape(m, reachDown)
        if (second) { low(m, up1); now(m); high(m, up1) }
    } else Column(modifier) {
        Row(horizontalArrangement = gap) {
            val m = cell.weight(1f); val down = if (second) 0.dp else reachDown
            if (eye || switch != null) first(m, down)
            rolls(m, down); tape(m, down)
        }
        if (second) Row(horizontalArrangement = gap) { val m = cell.weight(1f); low(m, 0.dp); now(m); high(m, 0.dp) }
    }
}

/**
 * The score: the scenario's name over your avatar and VP and the opponent's, yours always at the left ([rows]: yours, then theirs). The side acting has its ring lit; ⚔ or 🛡
 * on an avatar says who attacks. [crowns]: the VP are 👑. A tap opens the panel of both warbands.
 */
@Composable
internal fun HudScore(title: String, rows: List<ScoreRow>, crowns: Boolean, modifier: Modifier = Modifier, onTap: () -> Unit) = Tip(Tr.t("ui.tip.forces"), "U", modifier) {
    Column(Modifier.fillMaxSize().hudFrame().hand().clickable(onClick = onTap).padding(horizontal = 4.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, color = P.ash, fontSize = 9.sp, lineHeight = 10.sp, style = TIGHT, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.height(10.dp).testTag("score.title"))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            val mine = rows.first { it.mine }; val theirs = rows.first { !it.mine }
            SideFace(mine); Vp(mine, crowns)
            Text("–", color = P.ash, fontSize = 13.sp, lineHeight = 15.sp, style = TIGHT)
            Vp(theirs, crowns); SideFace(theirs)
        }
    }
}

@Composable
private fun Vp(r: ScoreRow, crowns: Boolean) = Text("${r.vp ?: 0}" + if (crowns) "👑" else "", color = P.gold, fontSize = 14.sp, lineHeight = 16.sp, style = TIGHT, fontWeight = FontWeight.Bold, maxLines = 1,
    softWrap = false, modifier = Modifier.testTag(if (r.mine) "score.mine" else "score.theirs"))

@Composable
private fun SideFace(r: ScoreRow) = Box(Modifier.size(19.dp)) {
    val side = SideColors.side(r.mine)
    val tag = Modifier.testTag(if (r.mine) "avatar.mine" else "avatar.theirs")
    if (r.active) Box(Modifier.testTag("score.acting").reach(1.dp, 1.dp, 1.dp).background(P.gold, CircleShape))
    if (r.avatarKey != null || !r.modelId.isNullOrEmpty()) AvatarImage(r.avatarKey, r.modelId, r.look, r.faction, r.mine, 19.dp, side, tag)
    else Box(tag) { FactionBadge(r.faction, r.mine, 19.dp) }
    r.attacks?.let { a ->
        val role = Tr.t(if (a) "scene.attacker" else "scene.defender")
        Text(if (a) "\u2694" else "🛡", color = P.bone, fontSize = 9.sp, lineHeight = 10.sp, style = TIGHT, maxLines = 1,
            modifier = Modifier.align(Alignment.BottomEnd).background(P.iron.copy(alpha = 0.85f), CircleShape).testTag("score.role").semantics { contentDescription = role })
    }
}

/** The information of the moment, one message in the top row's centre; its text shrinks to 10 sp before it ends in "…". */
@Composable
internal fun HudInfoLine(text: String, lines: Int, tag: String, ink: Color, modifier: Modifier = Modifier) = Box(modifier.hudFrame().padding(horizontal = 5.dp), contentAlignment = Alignment.Center) {
    FitText(text, Modifier.testTag(tag), maxSp = 12.sp, minSp = 10.sp, maxLines = lines, color = ink, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, style = TIGHT, ellipsis = true)
}

/** "Turn 2 / 5" at the left of the bottom row. */
@Composable
internal fun HudTurn(text: String, modifier: Modifier = Modifier) = Box(modifier.hudFrame().padding(horizontal = 4.dp), contentAlignment = Alignment.Center) {
    FitText(text, maxSp = 12.sp, minSp = 9.sp, color = P.bone, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, style = TIGHT)
}

/** ☰ and ↶ at the right of the bottom row, half each ([onUndo] null: ☰ alone, online). They reach up to 40 dp. */
@Composable
internal fun HudMenuPiece(grid: HudGrid, menuOpen: Boolean, onMenu: () -> Unit, canUndo: Boolean, onUndo: (() -> Unit)?, modifier: Modifier = Modifier) = Row(modifier, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
    val m = Modifier.weight(1f).fillMaxHeight(); val up = HudGrid.TOUCH - grid.bottomH - grid.edge
    SmallButton(if (menuOpen) "✕" else "☰", "hud-menu", m, Tr.t("ui.tip.menu"), "P", active = menuOpen, size = 16.sp, up = up, down = grid.edge, onClick = onMenu)
    if (onUndo != null) SmallButton("↶", "hud-undo", m, Tr.t("ui.tip.undo"), "Z", enabled = canUndo, size = 16.sp, up = up, down = grid.edge, onClick = onUndo)
}

/** A question folded away: a tap in the bottom row's centre brings it back. */
@Composable
internal fun HudYourChoice(modifier: Modifier = Modifier, onClick: () -> Unit) = Box(modifier.testTag("hud-choice").hudFrame(P.gold).hand().clickable(onClick = onClick).padding(horizontal = 4.dp), contentAlignment = Alignment.Center) {
    FitText(Tr.t("ui.map.yourChoice"), Modifier.fillMaxWidth(), maxSp = 12.sp, minSp = 9.sp, maxLines = 2, color = P.gold, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, style = TIGHT)
}
