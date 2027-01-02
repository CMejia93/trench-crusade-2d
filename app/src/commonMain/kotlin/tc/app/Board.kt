package tc.app

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.animation.core.VectorConverter
import androidx.compose.ui.graphics.drawscope.withTransform
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.coroutineScope
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Constraints
import kotlin.math.roundToInt
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import tc.engine.i18n.Tr
import tc.engine.play.DragSnap
import tc.engine.play.Fx
import tc.engine.play.LevelLabels
import tc.engine.play.HeightCut
import tc.engine.play.ModelView
import tc.engine.play.Surface
import tc.engine.play.TableGround
import tc.engine.play.TableMeshes
import tc.engine.play.TrenchDecor
import tc.engine.sim.Motion
import tc.engine.sim.Status
import tc.engine.play.ViewState
import tc.engine.play.WholePiece
import tc.engine.sim.Board
import tc.engine.sim.Look
import tc.engine.sim.Pos
import tc.engine.sim.RollEvent
import tc.engine.sim.Terrain
import tc.engine.sim.TileLook
import tc.engine.sim.TileMark

/** What a highlighted cell means. [BLOCKED]: a climb onto it is not allowed (MOVE-13), drawn struck through; a tap says why. */
enum class Overlay { MOVE, DASH, RETREAT, DEPLOY, CANDIDATE, PICKED, BLOCKED, SPELL_MOVE }

// ---------------------------------------------------------------- drawing helpers

private fun DrawScope.poly(color: Color, x: Float, y: Float, s: Float, vararg pts: Float, style: androidx.compose.ui.graphics.drawscope.DrawStyle = Fill) {
    val path = Path()
    for (i in 0 until pts.size / 2) {
        val px = x + pts[2 * i] * s; val py = y + pts[2 * i + 1] * s
        if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
    }
    path.close()
    drawPath(path, color, style = style)
}

/** The amber ⬇ prone badge of a Down model, [k] the arrow's half width: shared by the 2D board and the 3D overlay (APP-144). */
internal fun DrawScope.proneBadge(center: Offset, k: Float) {
    drawCircle(Color(0xFF1A1109), k * 1.25f, center)
    val path = Path().apply { moveTo(center.x - k, center.y - k * 0.5f); lineTo(center.x + k, center.y - k * 0.5f); lineTo(center.x, center.y + k * 0.8f); close() }
    drawPath(path, P.amber, style = Fill)
}

/** A cover marker over a model (APP-23): 🛡 on gold = in cover from the threat, 👁 on red = it sees the model in the open. */
internal fun DrawScope.coverBadge(inCover: Boolean, at: Offset, size: Float) {
    val ring = if (inCover) P.gold else Color(0xFFFF6B5E)
    drawCircle(if (inCover) Color(0xEE2A2208) else Color(0xEE2A0A08), size, at)
    drawCircle(ring, size, at, style = Stroke(1.5f.dp.toPx()))
    drawPen(TextPen(bold = false).also { it.textSize = size * 1.15f }, if (inCover) "🛡" else "👁", at.x, at.y + size * 0.42f)
}

internal fun DrawScope.text(paint: TextPen, str: String, x: Float, y: Float, size: Float, color: Color) {
    paint.textSize = size; paint.color = color.toArgb()
    drawPen(paint, str, x, y)
}

/**
 * What an obstacle looks like: barrels, crates, rocks, debris, sandbags, hedges, fences and planks (cover); wall fragments, pillars, crate stacks and wrecks (sight
 * blockers). The obstacle is the cover: nothing else marks it. A cell of a line (sandbags, hedge, wall fragment) that runs north-south (`upright`,
 * [Board.runsNorthSouth]) is drawn turned a quarter, so the line faces the deployment zones at the left and right edges.
 */
private fun DrawScope.drawObstacle(look: Look, x: Float, y: Float, s: Float, sw: Float, upright: Boolean = false, corners: List<Pair<Int, Int>> = emptyList(), wall: Pair<Surface, Surface>? = null) {
    if (corners.isNotEmpty()) {
        // APP-201: a curve: an arm of the same band from the middle of the cell to each corner it goes on beyond, the end of one a little past the middle
        val c = Offset(x + s * 0.5f, y + s * 0.5f); val far = s * 0.7072f; val back = if (corners.size == 1) s * 0.42f else s * 0.1f
        for ((dx, dy) in corners) rotate(if (dx > 0) dy * 45f else dy * 135f, c) {
            clipRect(c.x - back, y - s, c.x + far, y + 2 * s) { for (k in listOf(-0.2928f, 0.2072f)) obstacleArt(look, x + s * k, y, s, sw, wall) }
        }
        return
    }
    // SCENARIOS-16: a cart is two cells long, so it is turned with its piece too
    if (upright && (look in LINE_LOOKS || look == Look.CART)) rotate(90f, Offset(x + s * 0.5f, y + s * 0.5f)) { obstacleArt(look, x, y, s, sw, wall) }
    else obstacleArt(look, x, y, s, sw, wall)
}

private val LINE_LOOKS = tc.engine.sim.MapValidator.LINE_LOOKS

/** [wall]: what a masonry wall is built of and its broken core, on a table with a setting (SCENARIOS-29); brick and rubble on any other. */
private fun DrawScope.obstacleArt(look: Look, x: Float, y: Float, s: Float, sw: Float, wall: Pair<Surface, Surface>? = null) {
    val dark = Color(0xFF2A1C0E)
    val tiles = TerrainTiles.now
    // APP-171: a box or a shape of the piece in its surface, or in plain [colour] while the tiles are not loaded
    fun box(colour: Color, at: Offset, size: Size, surface: Surface = TableMeshes.obstacleTop(look), turned: Boolean = false) {
        if (tiles == null) drawRect(colour, at, size)
        else { tiles.fill(this, surface, at.x, at.y, size.width, size.height, s, turned); drawRect(dark, at, size, style = Stroke(sw * 0.5f)) }
    }
    fun shape(colour: Color, path: Path) {
        if (tiles == null) drawPath(path, colour)
        else clipPath(path) { tiles.fill(this, TableMeshes.obstacleTop(look), x, y, s, s, s) }
    }
    fun round(r: Float, c: Offset) = Path().apply { addOval(androidx.compose.ui.geometry.Rect(c, r)) }
    when (look) {
        Look.BARREL -> {
            val c = Offset(x + s * 0.5f, y + s * 0.5f)
            shape(Color(0xFF9A6A33), round(s * 0.34f, c))
            drawCircle(dark, s * 0.34f, c, style = Stroke(sw))
            drawLine(dark, Offset(x + s * 0.2f, y + s * 0.4f), Offset(x + s * 0.8f, y + s * 0.4f), sw * 0.8f)
            drawLine(dark, Offset(x + s * 0.2f, y + s * 0.6f), Offset(x + s * 0.8f, y + s * 0.6f), sw * 0.8f)
        }
        Look.CRATES, Look.CRATE_STACK -> {
            val body = if (look == Look.CRATES) Color(0xFFB08440) else Color(0xFF8E6A33)
            box(body, Offset(x + s * 0.12f, y + s * 0.12f), Size(s * 0.76f, s * 0.76f))
            drawRect(dark, Offset(x + s * 0.12f, y + s * 0.12f), Size(s * 0.76f, s * 0.76f), style = Stroke(sw))
            drawLine(dark, Offset(x + s * 0.12f, y + s * 0.12f), Offset(x + s * 0.88f, y + s * 0.88f), sw * 0.8f)
            drawLine(dark, Offset(x + s * 0.88f, y + s * 0.12f), Offset(x + s * 0.12f, y + s * 0.88f), sw * 0.8f)
            if (look == Look.CRATE_STACK) drawRect(Color(0xFFE0C58A), Offset(x + s * 0.12f, y + s * 0.12f), Size(s * 0.76f, s * 0.12f))
        }
        Look.ROCKS -> {
            shape(Color(0xFF8C8C86), Path().apply { listOf(0.2f to 0.62f, 0.3f to 0.3f, 0.58f to 0.2f, 0.82f to 0.42f, 0.76f to 0.76f, 0.4f to 0.84f).forEachIndexed { i, (a, b) -> if (i == 0) moveTo(x + a * s, y + b * s) else lineTo(x + a * s, y + b * s) }; close() })
            poly(Color(0xFF3B3B38), x, y, s, 0.2f, 0.62f, 0.3f, 0.3f, 0.58f, 0.2f, 0.82f, 0.42f, 0.76f, 0.76f, 0.4f, 0.84f, style = Stroke(sw * 0.8f))
        }
        Look.DEBRIS -> {
            val c = Color(0xFF7A6A55)
            box(c, Offset(x + s * 0.18f, y + s * 0.5f), Size(s * 0.3f, s * 0.16f))
            box(c, Offset(x + s * 0.5f, y + s * 0.28f), Size(s * 0.26f, s * 0.2f))
            box(c, Offset(x + s * 0.46f, y + s * 0.64f), Size(s * 0.3f, s * 0.14f))
            drawLine(dark, Offset(x + s * 0.2f, y + s * 0.25f), Offset(x + s * 0.4f, y + s * 0.4f), sw * 0.8f)
        }
        Look.SANDBAGS -> {
            val c = Color(0xFFC2B280)
            if (tiles != null) box(c, Offset(x, y + s * 0.28f), Size(s, s * 0.44f))
            else for (r in 0..1) drawRoundRect(c, Offset(x + s * 0.1f, y + s * (0.28f + 0.26f * r)), Size(s * 0.8f, s * 0.22f), androidx.compose.ui.geometry.CornerRadius(s * 0.1f))
        }
        Look.STONE_WALL -> {
            if (tiles != null) { box(Color.Unspecified, Offset(x, y + s * 0.24f), Size(s, s * 0.52f)); return }
            drawRect(Color(0xFF8B8478), Offset(x + s * 0.06f, y + s * 0.18f), Size(s * 0.88f, s * 0.64f))
            val m = Color(0xFF3A362F)
            drawLine(m, Offset(x + s * 0.06f, y + s * 0.5f), Offset(x + s * 0.94f, y + s * 0.5f), sw * 0.7f)
            drawLine(m, Offset(x + s * 0.4f, y + s * 0.18f), Offset(x + s * 0.4f, y + s * 0.5f), sw * 0.7f)
            drawLine(m, Offset(x + s * 0.7f, y + s * 0.5f), Offset(x + s * 0.7f, y + s * 0.82f), sw * 0.7f)
        }
        Look.MASONRY -> {
            // SCENARIOS-6: a thick wall of brick or stone (a ruined building's, climbed, Rulebook p.30), its courses seen from above, joined to the next cell
            val top = y + s * 0.12f; val course = s * 0.76f / 3
            if (tiles != null) {
                // brick faces with the broken core between them
                box(Color.Unspecified, Offset(x, top), Size(s, s * 0.76f), wall?.first ?: Surface.BRICK); tiles.fill(this, wall?.second ?: Surface.RUBBLE, x, top + s * 0.14f, s, s * 0.48f, s); return
            }
            drawRect(Color(0xFF9A8F80), Offset(x, top), Size(s, s * 0.76f))
            val m = Color(0xFF3A342C)
            for (r in 1..2) drawLine(m, Offset(x, top + course * r), Offset(x + s, top + course * r), sw * 0.6f)
            for ((r, k) in listOf(0 to 0.33f, 0 to 0.8f, 1 to 0.55f, 2 to 0.25f, 2 to 0.72f)) drawLine(m, Offset(x + s * k, top + course * r), Offset(x + s * k, top + course * (r + 1)), sw * 0.6f)
            drawLine(Color(0xFF1E1A15), Offset(x, top), Offset(x + s, top), sw * 0.9f)
            drawLine(Color(0xFF1E1A15), Offset(x, top + s * 0.76f), Offset(x + s, top + s * 0.76f), sw * 0.9f)
        }
        Look.BUNKS -> {
            // SCENARIOS-6: a bunk seen from above, a frame with a blanket thrown over it
            box(Color(0xFF6E5233), Offset(x + s * 0.1f, y + s * 0.2f), Size(s * 0.8f, s * 0.6f))
            drawRect(Color(0xFF5A6048), Offset(x + s * 0.22f, y + s * 0.28f), Size(s * 0.56f, s * 0.44f))
            drawRect(dark, Offset(x + s * 0.1f, y + s * 0.2f), Size(s * 0.8f, s * 0.6f), style = Stroke(sw * 0.7f))
        }
        Look.BEAMS -> {
            // SCENARIOS-6: charred timbers lying across each other
            drawLine(Color(0xFF3A2A1E), Offset(x + s * 0.05f, y + s * 0.4f), Offset(x + s * 0.95f, y + s * 0.5f), s * 0.2f)
            drawLine(Color(0xFF4F3828), Offset(x + s * 0.25f, y + s * 0.85f), Offset(x + s * 0.7f, y + s * 0.15f), s * 0.16f)
        }
        Look.CART -> {
            // SCENARIOS-6: a cart on its side, its bed and a wheel
            box(Color(0xFF7A5A34), Offset(x + s * 0.05f, y + s * 0.45f), Size(s * 0.9f, s * 0.25f))
            drawCircle(Color(0xFF3A2A1E), s * 0.2f, Offset(x + s * 0.32f, y + s * 0.3f), style = Stroke(sw))
            drawLine(Color(0xFF3A2A1E), Offset(x + s * 0.32f, y + s * 0.1f), Offset(x + s * 0.32f, y + s * 0.5f), sw * 0.6f)
        }
        Look.AMMO -> {
            // SCENARIOS-6: two olive ammunition boxes with a stencilled band
            for ((ox, oy) in listOf(0.1f to 0.18f, 0.42f to 0.5f)) {
                drawRect(Color(0xFF56623E), Offset(x + s * ox, y + s * oy), Size(s * 0.48f, s * 0.32f))
                drawRect(Color(0xFFD8C890), Offset(x + s * (ox + 0.04f), y + s * (oy + 0.12f)), Size(s * 0.4f, s * 0.06f))
                drawRect(dark, Offset(x + s * ox, y + s * oy), Size(s * 0.48f, s * 0.32f), style = Stroke(sw * 0.6f))
            }
        }
        Look.SHELLS -> {
            // SCENARIOS-6: rusted shells that never went off, two standing (seen end on) and one lying
            for ((ox, oy, r) in listOf(Triple(0.3f, 0.35f, 0.13f), Triple(0.55f, 0.28f, 0.1f))) {
                drawCircle(Color(0xFF8A5E3C), s * r, Offset(x + s * ox, y + s * oy)); drawCircle(dark, s * r * 0.45f, Offset(x + s * ox, y + s * oy))
            }
            drawRoundRect(Color(0xFF6E4A32), Offset(x + s * 0.3f, y + s * 0.62f), Size(s * 0.5f, s * 0.18f), androidx.compose.ui.geometry.CornerRadius(s * 0.09f))
        }
        Look.TANK, Look.TRUCK, Look.GUN, Look.WAGON, Look.BOILER -> {
            // SCENARIOS-6: scorched armour plate, riveted, with a burnt hole
            val plate = when (look) { Look.TANK -> Color(0xFF4A4A3A); Look.TRUCK, Look.WAGON -> Color(0xFF5A3A26); else -> Color(0xFF4E4A40) }
            box(plate, Offset(x + s * 0.04f, y + s * 0.04f), Size(s * 0.92f, s * 0.92f))
            for ((ox, oy) in listOf(0.14f to 0.14f, 0.86f to 0.14f, 0.14f to 0.86f, 0.86f to 0.86f)) drawCircle(Color(0xFF8A8A7A), s * 0.04f, Offset(x + s * ox, y + s * oy))
            drawCircle(Color(0xFF1A1612), s * 0.16f, Offset(x + s * 0.55f, y + s * 0.45f))
        }
        Look.TRUNK -> {
            // SCENARIOS-29: a shattered trunk from above: roots, bark and the pale split wood
            val c = Offset(x + s * 0.5f, y + s * 0.5f)
            for ((dx, dy) in listOf(-0.42f to -0.36f, 0.4f to 0.4f, 0.42f to -0.3f)) drawLine(Color(0xFF3E3226), c, Offset(c.x + s * dx, c.y + s * dy), s * 0.13f)
            shape(Color(0xFF4A3B2C), round(s * 0.31f, c)); drawCircle(Color(0xFF2A2018), s * 0.31f, c, style = Stroke(sw))
            poly(Color(0xFFA08456), x, y, s, 0.36f, 0.42f, 0.5f, 0.34f, 0.66f, 0.44f, 0.58f, 0.64f, 0.42f, 0.62f)
        }
        Look.TANK_TRAP -> {
            // SCENARIOS-29: girders crossed
            for ((a, b) in listOf((0.12f to 0.12f) to (0.88f to 0.88f), (0.12f to 0.88f) to (0.88f to 0.12f), (0.06f to 0.54f) to (0.94f to 0.46f))) {
                val from = Offset(x + s * a.first, y + s * a.second); val to = Offset(x + s * b.first, y + s * b.second)
                drawLine(Color(0xFF1E1814), from, to, s * 0.19f); drawLine(Color(0xFF7A5238), from, to, s * 0.12f)
            }
        }
        Look.PILLAR -> {
            val c = Offset(x + s * 0.5f, y + s * 0.5f)
            shape(Color(0xFFA39C8E), round(s * 0.32f, c))
            drawCircle(Color(0xFF3A362F), s * 0.32f, c, style = Stroke(sw))
            drawCircle(Color(0xFF3A362F), s * 0.16f, c, style = Stroke(sw * 0.7f))
        }
        Look.WRECK -> {
            box(Color(0xFF5E4A33), Offset(x + s * 0.08f, y + s * 0.3f), Size(s * 0.84f, s * 0.4f))
            drawLine(dark, Offset(x + s * 0.08f, y + s * 0.5f), Offset(x + s * 0.92f, y + s * 0.5f), sw * 0.7f)
            drawCircle(Color(0xFF2B2B2B), s * 0.2f, Offset(x + s * 0.5f, y + s * 0.74f))
            drawCircle(Color(0xFF9A9488), s * 0.2f, Offset(x + s * 0.5f, y + s * 0.74f), style = Stroke(sw * 0.8f))
        }
        Look.PLANKS -> {
            // uneven upright boards seen from above, on a cross rail
            drawRect(Color(0xFF5E4428), Offset(x + s * 0.02f, y + s * 0.5f), Size(s * 0.96f, s * 0.12f))
            for (i in 0..3) {
                val at = Offset(x + s * (0.04f + 0.24f * i), y + s * (if (i % 2 == 0) 0.34f else 0.4f)); val size = Size(s * 0.19f, s * 0.24f)
                box(Color(0xFFA67C45), at, size, turned = true); drawRect(dark, at, size, style = Stroke(sw * 0.6f))
            }
        }
        Look.FENCE -> {
            // two rails between posts, one of them broken
            val rail = Color(0xFF9A7A4C)
            drawLine(rail, Offset(x, y + s * 0.44f), Offset(x + s, y + s * 0.44f), sw)
            drawLine(rail, Offset(x, y + s * 0.58f), Offset(x + s * 0.6f, y + s * 0.66f), sw)
            for (k in listOf(0.1f, 0.6f)) drawRect(Color(0xFF6A4C2C), Offset(x + s * k, y + s * 0.38f), Size(s * 0.16f, s * 0.26f))
        }
        Look.LEDGE -> {
            // a broad flat slab of wall: room to stand
            box(Color(0xFFA39C8E), Offset(x, y + s * 0.08f), Size(s, s * 0.84f))
            drawRect(Color(0xFF3A362F), Offset(x, y + s * 0.08f), Size(s, s * 0.84f), style = Stroke(sw * 0.7f))
        }
        Look.HEDGE -> {
            // a band of bushes running the length of the cell (along the line)
            if (tiles != null) { shape(Color.Unspecified, Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(x, y + s * 0.26f, x + s, y + s * 0.74f, CornerRadius(s * 0.18f))) }); return }
            drawRoundRect(Color(0xFF3E5A31), Offset(x + s * 0.02f, y + s * 0.3f), Size(s * 0.96f, s * 0.4f), androidx.compose.ui.geometry.CornerRadius(s * 0.18f))
            val leaf = Color(0xFF5F8148)
            for (i in 0..2) drawCircle(leaf, s * 0.15f, Offset(x + s * (0.2f + 0.3f * i), y + s * (if (i == 1) 0.45f else 0.52f)))
            drawRoundRect(Color(0xFF1F2E18), Offset(x + s * 0.02f, y + s * 0.3f), Size(s * 0.96f, s * 0.4f), androidx.compose.ui.geometry.CornerRadius(s * 0.18f), style = Stroke(sw * 0.7f))
        }
        else -> {
            // an obstacle with no picture of its own (a cell-only table): a low heap of rubble, never a marker on the ground
            val c = Color(0xFF7A6A55)
            box(c, Offset(x + s * 0.2f, y + s * 0.45f), Size(s * 0.6f, s * 0.25f))
            drawRect(dark, Offset(x + s * 0.2f, y + s * 0.45f), Size(s * 0.6f, s * 0.25f), style = Stroke(sw * 0.7f))
        }
    }
}

/**
 * One terrain tile: tinted base plus a clean vector badge instead of an ASCII character. With `props` off only what is physically on the table is drawn
 * (walls, trench boards, the barrels, crates and rubble standing on a cell, and the tint of its height); what the ground does to a model (Difficult or
 * Dangerous ground, cover) is left out, and the cell looks like open ground. The map shows those properties while a Move, Dash, Charge or Retreat is being planned.
 */
internal fun DrawScope.drawTile(t: Terrain, h: Int, x: Float, y: Float, s: Float, checker: Boolean, paint: TextPen, icons: Boolean = true, ob: Int = 0, look: Look = Look.NONE, props: Boolean = true, rough: Boolean = t == Terrain.DIFFICULT, upright: Boolean = false,
    /** APP-201: the corners its line goes on beyond ([Board.cornersJoined]), and whether what stands on it is drawn with its whole piece ([drawWhole]) instead. */
    corners: List<Pair<Int, Int>> = emptyList(), whole: Boolean = false,
    /** APP-171: what the cell is made of ([TableMeshes.fromAbove]) and whether its boards are turned; null draws it by its terrain alone (the legend). */
    ground: Pair<Surface, Boolean>? = null,
    /** SCENARIOS-20: the middle of the road or track it is part of ([TableMeshes.lane]). */
    lane: Double? = null,
    /** SCENARIOS-29: what the wall on it is built of ([TableGround.wall]). */
    wall: Pair<Surface, Surface>? = null) {
    // what to draw is decided by TileLook (tested in the engine module); this only paints the marks
    val marks = TileLook.marks(t, rough, h, ob, look.standable, props, icons)
    val openFill = if (checker) Color(0xFF2E2A23) else Color(0xFF2A2620)
    val fill = when {
        TileMark.WALL_BLOCK in marks -> Color(0xFFA7ACB4)
        TileMark.TRENCH_PLANKS in marks -> Color(0xFF33291E)
        TileMark.BLOCKER_TINT in marks -> Color(0xFF4B4339)
        TileMark.DIFFICULT_TINT in marks -> Color(0xFF5A4524)
        TileMark.DANGEROUS_TINT in marks -> Color(0xFF5A2626)
        else -> openFill
    }
    // APP-171: the cell's surface, always (mud, water and wire are things on the table); what they do to a model stays a tint and marks, only with [props]
    val tiles = TerrainTiles.now
    if (tiles == null) drawRect(fill, Offset(x, y), Size(s, s))
    else {
        val (surface, turned) = ground ?: when (t) {
            Terrain.WALL -> Surface.RUBBLE to false
            Terrain.TRENCH -> Surface.DUCKBOARDS to false
            Terrain.DIFFICULT -> Surface.MUD to false
            Terrain.DANGEROUS -> Surface.WIRE to false
            else -> Surface.EARTH to false
        }
        tiles.fill(this, surface, x, y, s, s, s, turned, lane = lane)
        if (checker) drawRect(Color(0x0EFFFFFF), Offset(x, y), Size(s, s))
        if (h < 0 && t != Terrain.TRENCH) drawRect(Color.Black.copy(alpha = 0.15f * minOf(-h, 3)), Offset(x, y), Size(s, s))          // SCENARIOS-29: a crater darkens as it goes down
        if (TileMark.BLOCKER_TINT in marks || TileMark.DIFFICULT_TINT in marks || TileMark.DANGEROUS_TINT in marks) drawRect(fill.copy(alpha = 0.45f), Offset(x, y), Size(s, s))
    }
    // raised ground gets lighter with every inch of height, dug ground darker with every inch down
    if (TileMark.HEIGHT_TINT in marks) drawRect(if (h > 0) Color(0xFFF0E2B8).copy(alpha = minOf(0.55f, 0.07f + 0.04f * h)) else Color.Black.copy(alpha = minOf(0.55f, 0.07f - 0.06f * h)), Offset(x, y), Size(s, s))
    val sw = maxOf(1.5f, s * 0.06f)
    if (TileMark.WALL_BLOCK in marks) {
        // Impassable: a pale stone block with a dark cross-hatch and a heavy outline, so it stands out from every walkable tile
        val hatch = if (tiles == null) Color(0xFF2B2E34) else Color(0x662B2E34)
        for (i in 0..4) {
            val k = s * i / 4
            drawLine(hatch, Offset(x, y + k), Offset(x + k, y), sw * 0.8f)
            drawLine(hatch, Offset(x + k, y + s), Offset(x + s, y + k), sw * 0.8f)
            drawLine(hatch, Offset(x + s - k, y), Offset(x + s, y + k), sw * 0.8f)
            drawLine(hatch, Offset(x, y + s - k), Offset(x + k, y + s), sw * 0.8f)
        }
        drawRect(Color(0xFF111418), Offset(x, y), Size(s, s), style = Stroke(sw * 1.4f))
    }
    if (TileMark.OBSTACLE_ART in marks && !whole) drawObstacle(look, x, y, s, sw, upright, corners, wall)
    if (TileMark.BLOCKER_OUTLINE in marks && !whole) {
        // a tall obstacle: dark heavy outline so it reads as something that hides what is behind it
        drawRect(Color(0xFF1A1410), Offset(x, y), Size(s, s), style = Stroke(sw * 1.6f))
        drawRect(Color(0xFFE0C58A), Offset(x + sw * 1.6f, y + sw * 1.6f), Size(s - sw * 3.2f, s - sw * 3.2f), style = Stroke(sw * 0.5f))
    }
    if (TileMark.DANGER_CROSS in marks) {
        // too small for the badge: a red cross-hatch still tells it apart
        val c = Color(0xFFD95A5A).copy(alpha = 0.8f)
        drawLine(c, Offset(x + s * 0.15f, y + s * 0.15f), Offset(x + s * 0.85f, y + s * 0.85f), sw)
        drawLine(c, Offset(x + s * 0.85f, y + s * 0.15f), Offset(x + s * 0.15f, y + s * 0.85f), sw)
    }
    if (TileMark.DANGER_BADGE in marks) {
        poly(Color(0xFFD95A5A), x, y, s, 0.5f, 0.2f, 0.84f, 0.8f, 0.16f, 0.8f, style = Stroke(sw))
        drawLine(Color(0xFFD95A5A), Offset(x + s * 0.5f, y + s * 0.42f), Offset(x + s * 0.5f, y + s * 0.62f), sw)
        drawCircle(Color(0xFFD95A5A), sw * 0.7f, Offset(x + s * 0.5f, y + s * 0.71f))
    }
    if (TileMark.DIFFICULT_STROKES in marks) {
        // too small for the badge: amber diagonal strokes (movement costs double here)
        val c = Color(0xFFC69A4B).copy(alpha = 0.85f)
        drawLine(c, Offset(x + s * 0.12f, y + s * 0.88f), Offset(x + s * 0.88f, y + s * 0.12f), sw)
        drawLine(c, Offset(x + s * 0.12f, y + s * 0.5f), Offset(x + s * 0.5f, y + s * 0.12f), sw)
        drawLine(c, Offset(x + s * 0.5f, y + s * 0.88f), Offset(x + s * 0.88f, y + s * 0.5f), sw)
    }
    if (TileMark.DIFFICULT_BADGE in marks) {
        val c = Color(0xFFC69A4B)
        for (row in 0..1) {
            val yy = y + s * (0.38f + 0.24f * row)
            var px = x + s * 0.16f
            var up = true
            while (px < x + s * 0.8f) {
                drawLine(c, Offset(px, yy + if (up) 0f else -s * 0.09f), Offset(px + s * 0.17f, yy + if (up) -s * 0.09f else 0f), sw * 0.8f)
                px += s * 0.17f; up = !up
            }
        }
    }
    if (TileMark.TRENCH_PLANKS in marks && tiles == null) {
        val plank = Color(0xFF4A3B2A)
        for (i in 1..3) drawLine(plank, Offset(x, y + s * i / 4), Offset(x + s, y + s * i / 4), sw * 0.8f)
    }
    // water that is Dangerous and Difficult at once (swamp): the amber strokes of rough ground beside the warning badge
    if (TileMark.WATER_STROKES in marks) {
        val c = Color(0xFFC69A4B).copy(alpha = 0.9f)
        drawLine(c, Offset(x + s * 0.06f, y + s * 0.94f), Offset(x + s * 0.34f, y + s * 0.66f), sw)
        drawLine(c, Offset(x + s * 0.66f, y + s * 0.94f), Offset(x + s * 0.94f, y + s * 0.66f), sw)
    }
    drawRect(Color(0x38000000), Offset(x, y), Size(s, s), style = Stroke(1f))
    if (TileMark.OBSTACLE_HEIGHT_LABEL in marks && !whole) obstacleLabel(paint, ob, x, y, s)
}

private fun DrawScope.obstacleLabel(paint: TextPen, ob: Int, x: Float, y: Float, s: Float) {
    drawRect(Color(0xAA000000), Offset(x + s * 0.04f, y + s * 0.66f), Size(s * 0.4f, s * 0.3f))
    text(paint, "$ob\"", x + s * 0.24f, y + s * 0.9f, s * 0.22f, Color(0xFFE0C58A))
}

/** APP-201: a piece on several cells of [c] pixels, from above: the parts the 3D table has, lowest first, each in its surface and colour with a dark outline. */
internal fun DrawScope.drawWhole(w: WholePiece, c: Float) {
    val tiles = TerrainTiles.now; val dark = Color(0xFF1A120A); val line = Stroke(maxOf(1f, c * 0.035f))
    // the surface under the part's colour, so its grain still shows
    fun part(rgb: Int, left: Float, top: Float, width: Float, height: Float, turned: Boolean = w.turned) {
        val colour = Color(0xFF000000.toInt() or rgb)
        if (tiles == null) drawRect(colour, Offset(left, top), Size(width, height))
        else { tiles.fill(this, w.surface, left, top, width, height, c, turned); drawRect(colour.copy(alpha = 0.5f), Offset(left, top), Size(width, height)) }
    }
    for (p in w.parts.sortedBy { it.top }) when (p) {
        is WholePiece.Box -> {
            val at = Offset(p.x0.toFloat() * c, p.z0.toFloat() * c); val size = Size((p.x1 - p.x0).toFloat() * c, (p.z1 - p.z0).toFloat() * c)
            part(p.rgb, at.x, at.y, size.width, size.height); drawRect(dark, at, size, style = line)
        }
        is WholePiece.Slab -> {
            val from = Offset(p.x0.toFloat() * c, p.z0.toFloat() * c); val dx = (p.x1 - p.x0).toFloat() * c; val dy = (p.z1 - p.z0).toFloat() * c
            val length = kotlin.math.sqrt(dx * dx + dy * dy); val t = p.thick.toFloat() * c; val at = Offset(from.x, from.y - t / 2)
            // drawn as if it ran to the right, then turned about its start: its boards run along it
            rotate(kotlin.math.atan2(dy, dx) * 180f / JMath.PI.toFloat(), from) { part(p.rgb, at.x, at.y, length, t, turned = false); drawRect(dark, at, Size(length, t), style = line) }
        }
        // APP-299: its outline from above; a wheel is the rectangle it is from there, or round when it lies flat
        is WholePiece.Prism, is WholePiece.Wheel -> {
            val q = if (p is WholePiece.Wheel) p.hull else p as WholePiece.Prism
            val way = Path().apply { q.above.forEachIndexed { i, k -> if (i == 0) moveTo(k.x.toFloat() * c, k.z.toFloat() * c) else lineTo(k.x.toFloat() * c, k.z.toFloat() * c) }; close() }
            clipPath(way) { part(p.rgb, q.minX.toFloat() * c, q.minZ.toFloat() * c, (q.maxX - q.minX).toFloat() * c, (q.maxZ - q.minZ).toFloat() * c) }
            drawPath(way, dark, style = line)
        }
        is WholePiece.Drum -> {
            val at = Offset(p.x.toFloat() * c, p.z.toFloat() * c); val r = p.r.toFloat() * c
            clipPath(Path().apply { addOval(androidx.compose.ui.geometry.Rect(at, r)) }) { part(p.rgb, at.x - r, at.y - r, 2 * r, 2 * r) }
            drawCircle(dark, r, at, style = line); drawCircle(dark, r * 0.25f, at, style = line)
        }
    }
}

/** APP-201: what is drawn over a whole piece: the outline of a tall one, along its edge only, and the height of each of its cells. */
internal fun DrawScope.wholeMarks(board: Board, w: WholePiece, c: Float, paint: TextPen, props: Boolean, icons: Boolean) {
    val own = w.cells.toSet(); val sw = maxOf(1.5f, c * 0.06f)
    for (p in w.cells) {
        val marks = TileLook.marks(board.at(p), board.isDifficult(p), board.groundAt(p), board.obstacleAt(p), board.lookAt(p).standable, props, icons)
        val x = p.x * c; val y = p.y * c
        if (TileMark.BLOCKER_OUTLINE in marks) {
            val open = listOf(0 to -1, 0 to 1, -1 to 0, 1 to 0).filter { (dx, dy) -> p.step(dx, dy) !in own }
            // the dark line on the edge itself, the pale one inside it, joined where the edge goes on in the next cell
            for ((inset, colour, width) in listOf(Triple(0f, Color(0xFF1A1410), sw * 1.6f), Triple(sw * 1.6f, Color(0xFFE0C58A), sw * 0.5f))) for ((dx, dy) in open) {
                fun end(ex: Int, ey: Int) = when { p.step(ex, ey) !in own -> inset; p.step(ex + dx, ey + dy) in own -> -inset; else -> 0f }
                if (dx == 0) { val ly = if (dy < 0) y + inset else y + c - inset; drawLine(colour, Offset(x + end(-1, 0), ly), Offset(x + c - end(1, 0), ly), width) }
                else { val lx = if (dx < 0) x + inset else x + c - inset; drawLine(colour, Offset(lx, y + end(0, -1)), Offset(lx, y + c - end(0, 1)), width) }
            }
        }
        if (TileMark.OBSTACLE_HEIGHT_LABEL in marks) obstacleLabel(paint, board.obstacleAt(p), x, y, c)
    }
}

/** The overlays drawn as regions (one shape with a border) rather than tile by tile. */
internal val REGIONS = setOf(Overlay.MOVE, Overlay.DASH, Overlay.RETREAT, Overlay.DEPLOY, Overlay.SPELL_MOVE)

/** The sides of cell `p` on the border of its region (1 north, 2 south, 4 west, 8 east): where the neighbour is not part of the same overlay. */
internal fun regionEdges(overlays: Map<Pos, Overlay>, p: Pos, o: Overlay): Int {
    var e = 0
    if (overlays[p.step(0, -1)] != o) e = e or 1
    if (overlays[p.step(0, 1)] != o) e = e or 2
    if (overlays[p.step(-1, 0)] != o) e = e or 4
    if (overlays[p.step(1, 0)] != o) e = e or 8
    return e
}

/** The same for a plain set of cells. */
internal fun regionEdges(cells: Set<Pos>, p: Pos): Int =
    (if (p.step(0, -1) !in cells) 1 else 0) or (if (p.step(0, 1) !in cells) 2 else 0) or (if (p.step(-1, 0) !in cells) 4 else 0) or (if (p.step(1, 0) !in cells) 8 else 0)

private fun regionColor(o: Overlay): Color = when (o) { Overlay.MOVE -> P.blue; Overlay.DEPLOY -> P.moss; Overlay.SPELL_MOVE -> P.grape; else -> P.amber }

internal fun DrawScope.regionFill(o: Overlay, x: Float, y: Float, s: Float) {
    drawRect(regionColor(o).copy(alpha = if (o == Overlay.DASH) 0.2f else 0.28f), Offset(x, y), Size(s, s))
}

/** The border sides `edges` of one region cell: solid for Move, Retreat and Deploy, dashed for Dash. */
internal fun DrawScope.regionBorder(o: Overlay, edges: Int, x: Float, y: Float, s: Float) {
    if (edges == 0) return
    val col = regionColor(o).copy(alpha = 0.9f); val w = maxOf(2f, s * 0.08f); val h = w / 2
    val dash = if (o == Overlay.DASH) PathEffect.dashPathEffect(floatArrayOf(s * 0.22f, s * 0.12f)) else null
    if (edges and 1 != 0) drawLine(col, Offset(x, y + h), Offset(x + s, y + h), w, pathEffect = dash)
    if (edges and 2 != 0) drawLine(col, Offset(x, y + s - h), Offset(x + s, y + s - h), w, pathEffect = dash)
    if (edges and 4 != 0) drawLine(col, Offset(x + h, y), Offset(x + h, y + s), w, pathEffect = dash)
    if (edges and 8 != 0) drawLine(col, Offset(x + s - h, y), Offset(x + s - h, y + s), w, pathEffect = dash)
}

internal fun DrawScope.overlayCell(o: Overlay, x: Float, y: Float, s: Float) {
    when (o) {
        Overlay.MOVE -> {
            drawRect(P.blue.copy(alpha = 0.30f), Offset(x, y), Size(s, s))
            drawRect(P.blue.copy(alpha = 0.55f), Offset(x + 1, y + 1), Size(s - 2, s - 2), style = Stroke(1.5f))
        }
        Overlay.DASH -> {
            drawRect(P.amber.copy(alpha = 0.22f), Offset(x, y), Size(s, s))
            drawRect(
                P.amber.copy(alpha = 0.9f), Offset(x + 2, y + 2), Size(s - 4, s - 4),
                style = Stroke(maxOf(1.5f, s * 0.07f), pathEffect = PathEffect.dashPathEffect(floatArrayOf(s * 0.18f, s * 0.12f))),
            )
            drawLine(P.amber.copy(alpha = 0.35f), Offset(x + s * 0.2f, y + s * 0.8f), Offset(x + s * 0.8f, y + s * 0.2f), maxOf(1f, s * 0.05f))
        }
        Overlay.RETREAT -> {
            drawRect(P.crimson.copy(alpha = 0.28f), Offset(x, y), Size(s, s))
            drawRect(P.crimson.copy(alpha = 0.7f), Offset(x + 1, y + 1), Size(s - 2, s - 2), style = Stroke(1.5f))
        }
        Overlay.DEPLOY -> {
            drawRect(P.moss.copy(alpha = 0.30f), Offset(x, y), Size(s, s))
            drawRect(P.moss.copy(alpha = 0.7f), Offset(x + 1, y + 1), Size(s - 2, s - 2), style = Stroke(1.5f))
        }
        Overlay.SPELL_MOVE -> {
            // MOVE-12: where a spell or ability redeploys the model, in grape so it does not read as a Move or Dash
            drawRect(P.grape.copy(alpha = 0.30f), Offset(x, y), Size(s, s))
            drawRect(P.grape.copy(alpha = 0.7f), Offset(x + 1, y + 1), Size(s - 2, s - 2), style = Stroke(1.5f))
        }
        Overlay.CANDIDATE -> drawRect(P.gold.copy(alpha = 0.25f), Offset(x, y), Size(s, s))
        Overlay.BLOCKED -> {
            // MOVE-13: a climb not allowed, struck through
            drawRect(P.crimson.copy(alpha = 0.16f), Offset(x, y), Size(s, s))
            drawLine(P.crimson.copy(alpha = 0.85f), Offset(x + s * 0.18f, y + s * 0.82f), Offset(x + s * 0.82f, y + s * 0.18f), maxOf(1.5f, s * 0.08f))
        }
        Overlay.PICKED -> {
            drawRect(P.gold.copy(alpha = 0.5f), Offset(x, y), Size(s, s))
            drawRect(P.gold, Offset(x + 1, y + 1), Size(s - 2, s - 2), style = Stroke(maxOf(2f, s * 0.08f)))
        }
    }
}

/** APP-242: an area that scores at the end of the Turn: an objective's ([Board.objectiveArea]) or a Trench section's. [owner]: who would score more from it now, 0 you, 1 the opponent, -1 nobody. */
internal class ScoreArea(val area: Set<Pos>, val owner: Int)

internal fun scoreAreas(board: Board, objectives: List<Pos>, objectiveOwners: List<Int>, sectionOwners: List<Int>): List<ScoreArea> =
    objectives.mapIndexed { i, o -> ScoreArea(board.objectiveArea(o), objectiveOwners.getOrElse(i) { -1 }) } +
        (if (sectionOwners.isEmpty()) emptyList() else board.scoredSections.mapIndexed { i, a -> ScoreArea(a, sectionOwners.getOrElse(i) { -1 }) })

/** APP-242: the colour of the border of a [ScoreArea]. */
internal fun ownerColour(owner: Int): Color = when (owner) { 0 -> SideColors.mine; 1 -> SideColors.theirs; else -> P.gold }

/** APP-242: the border round an area that scores: solid and thick in the colour of the side that would score more from it if the Turn ended now, else thinner, dashed and gold. */
internal fun DrawScope.scoreBorder(a: ScoreArea, c: Float) {
    val flat = a.area.mapTo(HashSet()) { it.flat }   // MOVE-17: the cells under a deck and on it are one
    val lines = ArrayList<Pair<Offset, Offset>>()
    for (p in flat) {
        val x = p.x * c; val y = p.y * c
        if (Pos(p.x - 1, p.y) !in flat) lines += Offset(x, y) to Offset(x, y + c)
        if (Pos(p.x + 1, p.y) !in flat) lines += Offset(x + c, y) to Offset(x + c, y + c)
        if (Pos(p.x, p.y - 1) !in flat) lines += Offset(x, y) to Offset(x + c, y)
        if (Pos(p.x, p.y + 1) !in flat) lines += Offset(x, y + c) to Offset(x + c, y + c)
    }
    if (a.owner >= 0) {
        val w = maxOf(3.5f, c * 0.13f); val col = ownerColour(a.owner)
        for ((from, to) in lines) drawLine(Color(0xFF14100C), from, to, w + maxOf(2f, c * 0.06f), StrokeCap.Square)   // so it reads on light ground
        for ((from, to) in lines) drawLine(col, from, to, w, StrokeCap.Square)
    } else {
        val dash = PathEffect.dashPathEffect(floatArrayOf(c * 0.3f, c * 0.2f))   // two to a cell side, so they go on from one cell to the next
        for ((from, to) in lines) drawLine(P.gold, from, to, maxOf(2.5f, c * 0.09f), pathEffect = dash)
    }
}

/** The diamond on an objective's marker cell, filled in the colour of [owner]. */
private fun DrawScope.drawObjective(o: Pos, owner: Int, c: Float) {
    val cx = (o.x + 0.5f) * c; val cy = (o.y + 0.5f) * c
    val col = ownerColour(owner)
    val r = c * 0.18f
    val path = Path().apply { moveTo(cx, cy - r); lineTo(cx + r, cy); lineTo(cx, cy + r); lineTo(cx - r, cy); close() }
    if (owner >= 0) drawPath(path, col.copy(alpha = 0.9f), style = Fill)
    drawPath(path, if (owner >= 0) P.bone else col, style = Stroke(maxOf(1.5f, c * 0.04f)))
}

/** Smoke: a grey haze over the cells it covers (it blocks sight, nothing else). */
internal fun DrawScope.drawSmoke(x: Float, y: Float, s: Float) {
    drawRect(Color(0xFFB9B4AA).copy(alpha = 0.42f), Offset(x, y), Size(s, s))
    drawCircle(Color(0xFFE6E1D6).copy(alpha = 0.22f), s * 0.34f, Offset(x + s * 0.4f, y + s * 0.45f))
    drawCircle(Color(0xFFE6E1D6).copy(alpha = 0.18f), s * 0.24f, Offset(x + s * 0.68f, y + s * 0.62f))
}

/** RULES-22: a quarter a Smokescreen swathes in smoke: a light haze that is seen through, with a dashed edge. */
internal fun DrawScope.drawSmokeQuarter(q: tc.engine.sim.SmokeQuarter, c: Float) {
    val at = Offset(q.left / 100f * c, q.top / 100f * c); val size = Size((q.right - q.left) / 100f * c, (q.bottom - q.top) / 100f * c)
    drawRect(Color(0xFFB9B4AA).copy(alpha = 0.18f), at, size)
    drawRect(Color(0xFFE6E1D6).copy(alpha = 0.7f), at, size, style = Stroke(maxOf(1.5f, c * 0.05f), pathEffect = DASH_SMOKE))
}

/** SCENARIOS-28: the Gas Cloud Markers of X on the table (Rulebook p.94). */
internal fun gasClouds(view: ViewState): List<tc.engine.play.MarkerView> = view.markers.filter { it.kind == tc.engine.sim.SceneMarkerKind.CLOUD }
internal val GAS_EDGE = Color(0xCCB7C95A)
/** A Gas Cloud: a green haze as far as its Blood Markers reach, with a dashed edge, thicker over what its explosion catches. */
internal fun DrawScope.drawGas(k: tc.engine.play.MarkerView, c: Float) {
    val o = Offset(k.x * c, k.y * c)
    drawCircle(Color(0xFF9DB33C).copy(alpha = 0.16f), tc.engine.sim.GAS_REACH * c, o)
    drawCircle(Color(0xFF9DB33C).copy(alpha = 0.2f), tc.engine.sim.GAS_BURST * c, o)
    drawCircle(GAS_EDGE, tc.engine.sim.GAS_REACH * c, o, style = Stroke(maxOf(1.5f, c * 0.05f), pathEffect = DASH_SMOKE))
}

/** On-screen size of a cell (pixels) from which tile icons are drawn. */
internal const val ICON_PX = 22f

/** Longest side, in pixels, of the terrain picture (2048 x 2048 ARGB is 16 MB). */
private const val TERRAIN_MAX_PX = 2048f
/** APP-50: how strongly the terrain's props show while an action plays or you aim. */
private const val FADED = 0.35f
/** APP-239: how long the web's map rests before its sharp tiles are drawn. */
private const val REST_MS = 250L

/** A block of cells: columns `x0 until x1`, rows `y0 until y1`. */
private data class CellWindow(val x0: Int, val x1: Int, val y0: Int, val y1: Int) {
    val xs get() = x0 until x1
    val ys get() = y0 until y1
}

/**
 * What a picture of the ground shows. A board never changes (fire and altars make a new one), so it compares by identity. APP-239: only the ground is in the
 * picture; the areas, edges, decks, altars and objectives are drawn over it ([drawOver]), so a tap or a choice paints nothing again.
 */
internal data class TerrainKey(
    val board: Board, val props: Boolean, val icons: Boolean,
    /** APP-171: the surfaces, once loaded. */
    val tiles: TerrainTiles?,
    /** SCENARIOS-35: what lies loose about on a table with a setting; the map builder leaves it out. */
    val loose: Boolean = true,
)

/** The pictures of the ground kept, the newest first; observable, so the map is redrawn when one is ready. */
internal class TerrainPictures(private val room: Int) {
    class Picture(val key: TerrainKey, val cell: Float, val bitmap: androidx.compose.ui.graphics.ImageBitmap)
    var all by mutableStateOf<List<Picture>>(emptyList())
        private set
    fun has(key: TerrainKey, cell: Float) = all.any { it.key == key && it.cell == cell }
    fun of(key: TerrainKey): Picture? = all.firstOrNull { it.key == key }
    /** The picture of [key], or until it is painted the last one of the same table (before a fire or an altar, or with the other marks). */
    fun nearest(key: TerrainKey): Picture? = of(key) ?: all.firstOrNull { p -> p.key.board.let { b -> b === key.board || b.width == key.board.width && b.height == key.board.height && b.features == key.board.features } }
    /** Keeps [p] in place of the older one of its key; those of another board go, and beyond [room] those not in [wanted]. */
    fun add(p: Picture, wanted: List<TerrainKey>) {
        all = (listOf(p) + all.filter { it.key != p.key && it.key.board === p.key.board && it.key.tiles === p.key.tiles }).sortedBy { it.key !in wanted }.take(room)
    }
    /** Paints those of [wanted] not here yet, one after another, [cell] pixels to a cell. */
    suspend fun paint(wanted: List<TerrainKey>, cell: Float, density: androidx.compose.ui.unit.Density) {
        for (k in wanted) if (!has(k, cell)) add(Picture(k, cell, paintGround(k, cell, density)), wanted)
    }
}

/** The longest the page's only thread works before it gives the browser a turn (APP-239). */
internal val WORK_SLICE = 6.milliseconds

/** Whether the ground can be painted: a page with one thread waits for its surfaces, so nothing is painted twice. */
internal val groundReady: Boolean get() = !ONE_THREAD || TerrainTiles.now != null || TerrainTiles.tried

/** Runs [paint] away from the UI thread, or where there is only one thread a slice at a time: it gets the length of a slice and what to do between two. */
private suspend fun aside(paint: suspend (kotlin.time.Duration, suspend () -> Unit) -> androidx.compose.ui.graphics.ImageBitmap): androidx.compose.ui.graphics.ImageBitmap =
    if (ONE_THREAD) paint(WORK_SLICE) { kotlinx.coroutines.delay(1) }
    else kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { paint(kotlin.time.Duration.INFINITE) {} }

/** Paints the whole ground into a picture ([aside]). */
internal suspend fun paintGround(key: TerrainKey, cell: Float, density: androidx.compose.ui.unit.Density): androidx.compose.ui.graphics.ImageBitmap =
    aside { slice, pause -> paintSliced(key, cell, density, slice, pause) }

/** APP-199, APP-243: a small board (one piece of the palette) as a picture, [cell] pixels to a cell ([aside]). */
internal suspend fun paintPiece(board: Board, cell: Float, density: androidx.compose.ui.unit.Density): androidx.compose.ui.graphics.ImageBitmap =
    aside { slice, pause -> pieceSliced(board, cell, density, slice, pause) }

/** [paintGround] in slices of about [slice] with [pause] between them; it reads only immutable data and has its own Paint. */
internal suspend fun paintSliced(key: TerrainKey, cell: Float, density: androidx.compose.ui.unit.Density, slice: kotlin.time.Duration, pause: suspend () -> Unit): androidx.compose.ui.graphics.ImageBitmap {
    val board = key.board
    return paintSteps(board, cell, density, groundSteps(board, cell, TextPen(), key.icons, key.props, 0 until board.width, 0 until board.height, key.loose), slice, pause)
}

/** [boardPicture] in slices, as [paintSliced]: the ground, then what stands over it in one go. */
internal suspend fun pieceSliced(board: Board, cell: Float, density: androidx.compose.ui.unit.Density, slice: kotlin.time.Duration, pause: suspend () -> Unit): androidx.compose.ui.graphics.ImageBitmap {
    val paint = TextPen()
    val ground = groundSteps(board, cell, paint, false, true, 0 until board.width, 0 until board.height, true)
    return paintSteps(board, cell, density, ground + { drawOver(board, ViewState.EMPTY, emptyMap(), cell, paint, false) }, slice, pause)
}

private suspend fun paintSteps(board: Board, cell: Float, density: androidx.compose.ui.unit.Density, all: Sequence<DrawScope.() -> Unit>, slice: kotlin.time.Duration, pause: suspend () -> Unit): androidx.compose.ui.graphics.ImageBitmap {
    val (w, h) = pictureSize(board, cell)
    val bmp = androidx.compose.ui.graphics.ImageBitmap(w, h)
    val canvas = androidx.compose.ui.graphics.Canvas(bmp); val scope = androidx.compose.ui.graphics.drawscope.CanvasDrawScope()
    val steps = all.iterator()
    while (steps.hasNext()) {
        scope.draw(density, androidx.compose.ui.unit.LayoutDirection.Ltr, canvas, Size(w.toFloat(), h.toFloat())) {
            val began = kotlin.time.TimeSource.Monotonic.markNow()
            do steps.next()(this) while (steps.hasNext() && began.elapsedNow() < slice)
        }
        if (steps.hasNext()) pause()
    }
    // shown smaller than it is painted (zoom 1 shows it at half size): mipmaps keep thin lines from shimmering
    bmp.finished()
    return bmp
}

private fun pictureSize(board: Board, cell: Float): Pair<Int, Int> =
    kotlin.math.ceil((board.width * cell).toDouble()).toInt().coerceAtLeast(1) to kotlin.math.ceil((board.height * cell).toDouble()).toInt().coerceAtLeast(1)

/** The terrain alone: the tiles of [xs] by [ys] and what stands and lies on them. */
internal fun DrawScope.drawGround(board: Board, c: Float, paint: TextPen, icons: Boolean, props: Boolean, xs: IntRange, ys: IntRange, loose: Boolean = true) {
    for (step in groundSteps(board, c, paint, icons, props, xs, ys, loose)) step(this)
}

/** [drawGround] one tile or thing at a time, in the order they are drawn (APP-239: a page with one thread stops between them). */
private fun groundSteps(board: Board, c: Float, paint: TextPen, icons: Boolean, props: Boolean, xs: IntRange, ys: IntRange, loose: Boolean): Sequence<DrawScope.() -> Unit> = sequence {
    val pieces = WholePiece.of(board).filter { w -> w.cells.any { it.x in xs && it.y in ys } }
    val whole = if (pieces.isEmpty()) emptySet() else pieces.filter { !it.onPlinth }.flatMapTo(HashSet()) { it.cells }
    for (y in ys) for (x in xs) yield {
        val p = Pos(x, y)
        // SCENARIOS-11: the rim beyond the battlefield is drawn as the bank it is (raised ground), not as an impassable block
        drawTile(if (board.isRim(p)) Terrain.OPEN else board.at(p), board.groundAt(p), x * c, y * c, c, (x + y) % 2 == 0, paint, icons, board.obstacleAt(p), board.lookAt(p), props, board.isDifficult(p), board.runsNorthSouth(p), board.cornersJoined(p), p in whole,
            if (TerrainTiles.now == null) null else TableMeshes.fromAbove(board, p), TableMeshes.lane(board, p), TableGround.wall(board, p))
        if (board.isDifficult(p) && board.featureAt(p)?.dress == tc.engine.sim.Dress.ICHOR_PIT) drawRect(Color(0x8C7A1A20), Offset(x * c, y * c), Size(c, c))   // SCENARIOS-27: ichor, not water
    }
    // SCENARIOS-29: the torn borders of the grounds and what lies about on a table with a setting
    val borders = TableGround.borders(board); yield {}     // a page with one thread stops between working out the borders and what lies about (SCENARIOS-33)
    val dressing = if (loose) TableGround.of(board).also { yield {} } else borders
    TerrainTiles.now?.let { tiles ->
        for (f in dressing.fringes) if (f.on.x in xs && f.on.y in ys) yield { tiles.fringe(this, f, c) }
        for (i in dressing.flat) if (i.x.toInt() in xs && i.z.toInt() in ys) yield { tiles.bit(this, i, c) }
    }
    // SCENARIOS-15: what lies about in the trenches, under everything the game marks
    TerrainTiles.now?.let { tiles -> for (i in TrenchDecor.of(board)) if (i.cells.any { it.x in xs && it.y in ys }) yield { tiles.decor(this, i, c) } }
    // APP-201: the pieces that are one thing on several cells, under everything the game marks
    for (w in dressing.things) if (w.cells.first().x in xs && w.cells.first().y in ys) yield { drawWhole(w, c) }
    for (w in pieces) yield { drawWhole(w, c); if (!w.onPlinth) wholeMarks(board, w, c, paint, props, icons) }
}

/**
 * What lies over the ground, in map coordinates (a cell is `c` pixels): the highlighted areas, then the edges, decks, ladders, fire, altars and objectives.
 * `xs` / `ys` limit the cells to a window (zoomed in, only what is on screen is drawn); the few objective, altar and fire marks are always drawn.
 * [fade]: how strongly the props of the decks show (APP-50). [cut]: which decks show, [veil] what is above the ceiling (APP-246).
 */
private fun DrawScope.drawOver(
    board: Board, view: ViewState, overlays: Map<Pos, Overlay>, c: Float, paint: TextPen, icons: Boolean, props: Boolean = true,
    xs: IntRange = 0 until board.width, ys: IntRange = 0 until board.height, cut: HeightCut = HeightCut.NONE, fade: Float = 1f,
    veil: CutShape? = null,
) {
    veil?.ground?.let { drawVeil(it, board.width * c, board.height * c, c) }
    if (overlays.isNotEmpty()) for (y in ys) for (x in xs) {
        val p = Pos(x, y)
        overlays[p]?.let { o -> if (o in REGIONS) regionFill(o, x * c, y * c, c) else overlayCell(o, x * c, y * c, c) }
    }
    // a reach region (Move, Dash, Retreat, Deploy) is one shape: filled cells and a single outline along its border, no grid inside
    if (overlays.isNotEmpty()) for (y in ys) for (x in xs) {
        val p = Pos(x, y); val o = overlays[p] ?: continue
        if (o in REGIONS) regionBorder(o, regionEdges(overlays, p, o), x * c, y * c, c)
    }
    // SCENARIOS-11: the battlefield's side edges, a thin line inside the rim
    if (board.rim > 0) {
        val lw = maxOf(1f, c * 0.05f); val line = Color(0x99E8DCC0)
        for (ex in listOf(board.fieldLeft, board.fieldRight + 1)) drawLine(line, Offset(ex * c, ys.first * c), Offset(ex * c, (ys.last + 1) * c), lw)
    }
    // SCENARIOS-12: No Man's Land's edges, a dimmer line inside each parapet (the parapet itself is drawn as the bank it is)
    if (board.parapet > 0) {
        val lw = maxOf(1f, c * 0.04f); val line = Color(0x66E8DCC0)
        for (ex in listOf(board.stripLeft, board.stripRight + 1)) drawLine(line, Offset(ex * c, ys.first * c), Offset(ex * c, (ys.last + 1) * c), lw)
    }
    // sheer faces (a step of 2" or more): a bright line on the high side of the edge, and a dark one on the low side
    val edge = Color(0xFFFFD27A); val shade = Color(0xCC000000); val ew = maxOf(2f, c * 0.09f)
    for (y in ys) for (x in xs) {
        val h0 = board.heightAt(Pos(x, y))
        if (x + 1 < board.width) {
            val d = h0 - board.heightAt(Pos(x + 1, y))
            if (d >= 2) { drawLine(edge, Offset((x + 1) * c - ew / 2, y * c), Offset((x + 1) * c - ew / 2, (y + 1) * c), ew); drawLine(shade, Offset((x + 1) * c + ew / 2, y * c), Offset((x + 1) * c + ew / 2, (y + 1) * c), ew) }
            else if (d <= -2) { drawLine(edge, Offset((x + 1) * c + ew / 2, y * c), Offset((x + 1) * c + ew / 2, (y + 1) * c), ew); drawLine(shade, Offset((x + 1) * c - ew / 2, y * c), Offset((x + 1) * c - ew / 2, (y + 1) * c), ew) }
        }
        if (y + 1 < board.height) {
            val d = h0 - board.heightAt(Pos(x, y + 1))
            if (d >= 2) { drawLine(edge, Offset(x * c, (y + 1) * c - ew / 2), Offset((x + 1) * c, (y + 1) * c - ew / 2), ew); drawLine(shade, Offset(x * c, (y + 1) * c + ew / 2), Offset((x + 1) * c, (y + 1) * c + ew / 2), ew) }
            else if (d <= -2) { drawLine(edge, Offset(x * c, (y + 1) * c + ew / 2), Offset((x + 1) * c, (y + 1) * c + ew / 2), ew); drawLine(shade, Offset(x * c, (y + 1) * c - ew / 2), Offset((x + 1) * c, (y + 1) * c - ew / 2), ew) }
        }
    }
    if (board.decks.isNotEmpty()) drawDecks(board, overlays, c, paint, icons, props, cut, xs, ys, fade)   // MOVE-17
    veil?.decks?.let { drawVeil(it, board.width * c, board.height * c, c) }
    // MOVE-5: ladders and rugged faces, drawn as rungs across the sheer edge (climbed with no Risky roll)
    for (q in board.ladders) {
        if (q.x !in xs || q.y !in ys) continue
        val hq = board.heightAt(q)
        for ((dx, dy) in listOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1)) {
            val beside = if (q.up != 0) board.decks[q.step(dx, dy)] else null
            if (beside != null && beside.h >= hq) continue   // MOVE-17: along the deck, not down from it
            val n = if (beside != null) q.step(dx, dy) else Pos(q.x + dx, q.y + dy)   // SCENARIOS-25: down to a lower deck
            val hn = if (board.inBounds(n)) board.heightAt(n) else 0
            if (hq - hn <= 1) continue
            val ex = if (dx < 0) q.x * c else if (dx > 0) (q.x + 1) * c else q.x * c + c * 0.5f
            val ey = if (dy < 0) q.y * c else if (dy > 0) (q.y + 1) * c else q.y * c + c * 0.5f
            val rail = Color(0xFF8E6A42); val rw = maxOf(1.5f, c * 0.06f)
            for (k in -1..1) {
                val s = k * c * 0.16f
                if (dx != 0) drawLine(rail, Offset(ex - c * 0.18f, ey + s), Offset(ex + c * 0.18f, ey + s), rw)
                else drawLine(rail, Offset(ex + s, ey - c * 0.18f), Offset(ex + s, ey + c * 0.18f), rw)
            }
            if (dx != 0) { drawLine(rail, Offset(ex - c * 0.18f, ey - c * 0.22f), Offset(ex - c * 0.18f, ey + c * 0.22f), rw); drawLine(rail, Offset(ex + c * 0.18f, ey - c * 0.22f), Offset(ex + c * 0.18f, ey + c * 0.22f), rw) }
            else { drawLine(rail, Offset(ex - c * 0.22f, ey - c * 0.18f), Offset(ex + c * 0.22f, ey - c * 0.18f), rw); drawLine(rail, Offset(ex - c * 0.22f, ey + c * 0.18f), Offset(ex + c * 0.22f, ey + c * 0.18f), rw) }
        }
    }
    if (board.hasSmoke) for (y in ys) for (x in xs) if (board.isSmoke(Pos(x, y))) drawSmoke(x * c, y * c, c)
    // Undo Creation: terrain set ablaze for the rest of the game
    for (q in board.fire) {
        drawRect(Color(0xFFE2571C).copy(alpha = 0.38f), Offset(q.x * c, q.y * c), Size(c, c))
        drawCircle(Color(0xFFFFB347).copy(alpha = 0.55f), c * 0.26f, Offset(q.x * c + c * 0.5f, q.y * c + c * 0.58f))
        drawCircle(Color(0xFFFFE08A).copy(alpha = 0.6f), c * 0.12f, Offset(q.x * c + c * 0.5f, q.y * c + c * 0.62f))
    }
    // SIM-12, Chemistry & Alchemy: an Elemental Obstacle, in the colour of its Keyword
    for ((q, kw) in board.elements) {
        val col = when (kw) { "FIRE" -> Color(0xFFE2571C); "GAS" -> Color(0xFF7FA63A); else -> Color(0xFF9AA3AD) }
        drawRect(col.copy(alpha = 0.4f), Offset(q.x * c, q.y * c), Size(c, c))
        for ((dx, dy) in listOf(0.3f to 0.35f, 0.65f to 0.3f, 0.5f to 0.7f)) drawCircle(col.copy(alpha = 0.75f), c * 0.12f, Offset((q.x + dx) * c, (q.y + dy) * c))
    }
    // Altars of Torment: dark iron blocks with spikes and a blood-red rim
    for (q in board.pieces) {
        val ax = q.x * c; val ay = q.y * c
        if (view.batteries.any { q in it.cells }) continue      // SIM-25: drawn whole, below
        if (view.altars.none { q in it.cells }) {      // SIM-12: an Anqa Guard, blue ceramic with a gold rim
            drawRect(Color(0xFF1F4E79), Offset(ax, ay), Size(c, c))
            drawRect(Color(0xFFC9A24B), Offset(ax + c * 0.06f, ay + c * 0.06f), Size(c * 0.88f, c * 0.88f), style = Stroke(width = maxOf(1.5f, c * 0.06f)))
            continue
        }
        drawRect(Color(0xFF2B1A22), Offset(ax, ay), androidx.compose.ui.geometry.Size(c, c))
        drawRect(Color(0xFF8B2E3C), Offset(ax + c * 0.06f, ay + c * 0.06f), androidx.compose.ui.geometry.Size(c * 0.88f, c * 0.88f), style = Stroke(width = maxOf(1.5f, c * 0.06f)))
        drawLine(Color(0xFF8B2E3C), Offset(ax + c * 0.25f, ay + c * 0.25f), Offset(ax + c * 0.75f, ay + c * 0.75f), maxOf(1.5f, c * 0.05f))
        drawLine(Color(0xFF8B2E3C), Offset(ax + c * 0.75f, ay + c * 0.25f), Offset(ax + c * 0.25f, ay + c * 0.75f), maxOf(1.5f, c * 0.05f))
    }
    for (b in view.batteries) gunBattery(Offset((b.cells.minOf { it.x } + 1) * c, (b.cells.minOf { it.y } + 1) * c), 0.96f * c, b.cells.minOf { it.x } + 1 < board.width / 2f, b.fired)
    // what lies next to each Altar: a Tortured model (a spiked wheel), Sin Markers (S) and Blood Markers (B)
    for (al in view.altars) {
        val x0 = al.cells.minOf { it.x } * c; val y0 = al.cells.minOf { it.y } * c
        val label = (if (al.tortured) "⚙ " else "") + (if (al.sin > 0) "S${al.sin} " else "") + (if (al.blood > 0) "B${al.blood}" else "")
        if (label.isNotBlank()) text(paint, label.trim(), x0 + c * 0.1f, y0 + c * 1.1f, c * 0.5f, if (al.mine) Color(0xFFE6C97A) else Color(0xFFD28A8A))
    }
    for (a in scoreAreas(board, view.objectives, view.objectiveOwners, view.sectionOwners)) scoreBorder(a, c)
    view.objectives.forEachIndexed { i, o -> drawObjective(o, view.objectiveOwners.getOrElse(i) { -1 }, c) }
}

// Drawn every frame, so made once: dash patterns of the line of sight, the targeting reticle and a route, and the reticle's tick directions.
private val DASH_SIGHT = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
private val DASH_RETICLE = PathEffect.dashPathEffect(floatArrayOf(9f, 7f))
private val DASH_SMOKE = PathEffect.dashPathEffect(floatArrayOf(16f, 12f))
private val DASH_ROUTE = PathEffect.dashPathEffect(floatArrayOf(10f, 7f))
private val RETICLE_TICKS = listOf(0f to -1f, 0f to 1f, -1f to 0f, 1f to 0f)

/** APP-220: the distance on the plain line to the armed target, as the rules measure it; null when there is no such line: nothing is armed, or the aim line ([RangeDraw.aim]) shows and says it. */
internal fun sightTag(view: ViewState, board: Board, armed: Int?, range: RangeDraw?): String? {
    val a = view.activeId?.let { view.model(it) }; val t = armed?.let { view.model(it) }
    if (a == null || t == null || t.pos.x < 0 || range?.aim != null) return null
    return Tr.num(JMath.round(tc.engine.play.Targeting.gap(a, t, board) * 10) / 10.0) + "\""
}

/**
 * SCENARIOS-23: a marker of the scenario with its number, in both views: a Reliquary is a disc, ringed in the colour of the side that has claimed it this Turn (gold
 * while nobody has); a supply cache is a crate. SCENARIOS-27: a vial with the number of Ichor Samples in a pit, in a pile or on a model. SCENARIOS-24: a Mine Marker is a disc in its side's colour, filled amber when you know it is live and grey for a dud.
 * SCENARIOS-28: a Gas Cloud is a green disc, a Bunker a slab of concrete with its slit, ringed in the colour of the side that controls it, a Demo Charge a bundle with its fuse.
 */
internal fun DrawScope.sceneMarker(k: tc.engine.play.MarkerView, o: Offset, r: Float, pen: TextPen) {
    val rim = when (k.owner) { 0 -> SideColors.side(true); 1 -> SideColors.side(false); else -> P.gold }
    val w = r * 0.22f
    if (k.kind == tc.engine.sim.SceneMarkerKind.RELIC) {
        drawCircle(if (k.owner < 0) Color(0xE6201A12) else rim.copy(alpha = 0.55f).compositeOver(Color(0xFF201A12)), r, o); drawCircle(rim, r, o, style = Stroke(w))
    } else if (k.kind == tc.engine.sim.SceneMarkerKind.MINE) {
        val live = k.live
        drawCircle(if (live == null) Color(0xE6201A12) else if (live) Color(0xFF8A4B12) else Color(0xFF4A4A46), r, o)
        drawCircle(rim, r, o, style = Stroke(w, pathEffect = if (live == false) PathEffect.dashPathEffect(floatArrayOf(r * 0.5f, r * 0.35f)) else null))
        if (live != false) for (i in 0 until 4) { val a = kotlin.math.PI * i / 2 + kotlin.math.PI / 4; val d = Offset(kotlin.math.cos(a).toFloat(), kotlin.math.sin(a).toFloat()); drawLine(P.amber, o + d * r, o + d * (r * 1.35f), w) }
    } else if (k.kind == tc.engine.sim.SceneMarkerKind.DOOR) {      // SCENARIOS-25: shut and barred, or open
        val at = Offset(o.x - r * 0.8f, o.y - r); val size = Size(r * 1.6f, r * 2f)
        drawRect(if (k.open) Color(0xE6120E0A) else Color(0xFF3A4038), at, size); drawRect(if (k.open) P.ash else P.gold, at, size, style = Stroke(w))
        if (!k.open) drawLine(P.gold, Offset(at.x, o.y - r * 0.55f), Offset(at.x + size.width, o.y - r * 0.55f), w)
    } else if (k.kind == tc.engine.sim.SceneMarkerKind.GUN) {
        gunBattery(o, r * 2.2f, true, false); return
    } else if (k.kind == tc.engine.sim.SceneMarkerKind.PIT) {
        drawCircle(Color(0xD9140A0C), r, o); drawCircle(ICHOR, r, o, style = Stroke(w)); text(pen, "${k.count}", o.x, o.y + r * 0.42f, r * 1.2f, P.bone); return
    } else if (k.kind == tc.engine.sim.SceneMarkerKind.SAMPLE) {      // a vial: on the ground, or small at the corner of the token that carries it
        val held = k.carrier >= 0; val q = if (held) Offset(o.x + r * 0.95f, o.y - r * 0.95f) else o; val s = if (held) r * 0.6f else r * 0.9f
        drawRect(ICHOR, Offset(q.x - s * 0.35f, q.y - s * 1.35f), Size(s * 0.7f, s * 0.5f))
        drawCircle(Color(0xFF3A1016), s, q); drawCircle(if (held) rim else ICHOR, s, q, style = Stroke(w))
        text(pen, "${k.count}", q.x, q.y + s * 0.42f, s * 1.3f, P.bone); return
    } else if (k.kind == tc.engine.sim.SceneMarkerKind.CLOUD) {
        drawCircle(Color(0xE6333C12), r, o); drawCircle(GAS_EDGE, r, o, style = Stroke(w))
    } else if (k.kind == tc.engine.sim.SceneMarkerKind.BUNKER) {
        val at = Offset(o.x - r * 1.2f, o.y - r * 0.9f); val size = Size(r * 2.4f, r * 1.8f)
        drawRect(Color(0xFF4C4D49), at, size); drawRect(rim, at, size, style = Stroke(w))
        drawRect(Color(0xFF14120F), Offset(o.x - r * 0.8f, at.y + r * 0.2f), Size(r * 1.6f, r * 0.25f))
    } else if (k.kind == tc.engine.sim.SceneMarkerKind.CHARGE) {
        val at = Offset(o.x - r * 0.75f, o.y - r * 0.6f); val size = Size(r * 1.5f, r * 1.3f)
        drawLine(P.amber, Offset(o.x + r * 0.3f, at.y), Offset(o.x + r * 0.8f, at.y - r * 0.6f), w)
        drawRect(Color(0xFF7A2A1C), at, size); drawRect(rim, at, size, style = Stroke(w))
    } else if (k.carrier >= 0) {      // a crate in a model's arms: small, at the corner of its token
        val q = Offset(o.x + r * 0.95f, o.y - r * 0.95f); val s = r * 1.1f
        drawRect(Color(0xFF5A4024), Offset(q.x - s / 2, q.y - s / 2), Size(s, s)); drawRect(rim, Offset(q.x - s / 2, q.y - s / 2), Size(s, s), style = Stroke(w))
        text(pen, "${k.number}", q.x, q.y + s * 0.3f, s * 0.8f, P.bone); return
    } else {
        val at = Offset(o.x - r * 0.9f, o.y - r * 0.9f); val size = Size(r * 1.8f, r * 1.8f)
        drawRect(Color(0xFF5A4024), at, size); drawRect(Color(0xFFC79A5B), at, size, style = Stroke(w))
        for (y in listOf(-0.45f, 0.45f)) drawLine(Color(0x99C79A5B), Offset(at.x, o.y + r * y), Offset(at.x + size.width, o.y + r * y), w * 0.6f)
    }
    text(pen, "${k.number}", o.x, o.y + r * 0.42f, r * 1.2f, P.bone)
}

/** SCENARIOS-27: the colour of ichor on the markers of VIII. */
private val ICHOR = Color(0xFFD0705A)

private fun DrawScope.drawTokens(
    view: ViewState, board: Board, c: Float, paint: TextPen, pulse: Float, attackable: Set<Int>, armed: Int?,
    fx: Fx? = null, t: Float = 1f, preview: Int? = null,
    /** Cover markers by model id (APP-23): true 🛡 in cover from the threat, false 👁 seen in the open. */
    cover: Map<Int, Boolean> = emptyMap(),
    /** APP-43: the effect pops to play and the pop clock (uptime ms). */
    pops: tc.engine.play.EffectPops? = null, popNow: Long = 0L,
    /** APP-42: where the shot playing ends when not on its target (cells). */
    shotEnd: Offset? = null,
    /** APP-127: the models whose base disc is filled in their side's colour (they can still activate). */
    filled: Set<Int> = emptySet(),
    /** APP-61: the ring or the dust the shot playing leaves where it comes down. */
    landing: tc.engine.play.Projectiles.Landing? = null,
    /** MOVE-17: the models [overAnother]: only [otherLevelMark] draws them. */
    faint: Set<Int> = emptySet(),
    /** APP-182: who is seen and whose status is hidden while a target is chosen. */
    targets: TargetMarks? = null,
    /** APP-203: the models with the burst of an aimed BLAST over them ([drawAreaMarks]). */
    hits: Set<Int> = emptySet(),
    /** APP-220: the distance on the line to the armed target ([sightTag]); null: neither is drawn. */
    sight: String? = null,
) {
    val anim = if (fx != null && t < 1f) fx.motion else null
    val late = ArrayList<() -> Unit>()   // APP-203: the marks of targets, drawn once every token is, so no neighbour covers one
    val heads = HashMap<Int, Offset>()   // APP-43: the point above each drawn token, where its icons and pops go
    val r = c * 0.38f
    val ringW = 2.dp.toPx()
    val active = view.models.firstOrNull { it.id == view.activeId }
    val target = view.models.firstOrNull { it.id == armed }
    // line of sight / range indicator between the active unit and the armed target
    if (active != null && target != null && sight != null) {
        val a = Offset((active.atX) * c, (active.atY) * c)
        val b = Offset((target.atX) * c, (target.atY) * c)
        drawLine(P.gold.copy(alpha = 0.85f), a, b, 2.dp.toPx(), pathEffect = DASH_SIGHT)
        val mx = (a.x + b.x) / 2; val my = (a.y + b.y) / 2
        drawRect(Color(0xCC000000), Offset(mx - c * 0.7f, my - c * 0.3f), Size(c * 1.4f, c * 0.6f))
        text(paint, sight, mx, my + c * 0.14f, c * 0.4f, P.gold)
    }
    // SIM-15: Infernal Mine markers left on the table (SIM-12: and your own hidden Explosive Charges)
    for ((p, mine) in view.mineMarks) {
        val o = Offset((p.x + 0.5f) * c, (p.y + 0.5f) * c)
        drawCircle(Color.Black.copy(alpha = 0.6f), c * 0.3f, o); drawCircle(SideColors.side(mine), c * 0.3f, o, style = Stroke(2.dp.toPx()))
        text(paint, "✹", o.x, o.y + c * 0.13f, c * 0.38f, P.amber)
    }
    for (k in view.markers) sceneMarker(k, Offset(k.x * c, k.y * c), c * 0.42f, paint)
    for (m0 in view.models) {
        // While an animation plays, a mover is drawn part-way along its path, a striker swings or recoils in the manner of its
        // weapon, and a target that was just hit still shows its old state until the blow lands (see FxDraw.kt).
        var m = m0
        val fc = fxCentre(m0, view, anim, t, board)
        val fxx = fc.x; val fyy = fc.y
        if (anim is Motion.Strike && m0.id == anim.target) m = m0.copy(status = tc.engine.play.FxPose.shownStatus(m0, anim, t))
        if (m.pos.x < 0 || !m.alive || m.id in faint) continue
        val cx = fxx * c; val cy = fyy * c
        // the token is drawn at the size of the model's base (25mm is the one-cell token)
        val r = c * 0.38f * (m.baseMm.coerceAtLeast(25) / 25f)
        val base = SideColors.of(m)
        val isActive = m.id == view.activeId
        val done = m.activated && !isActive && m.id != view.pairId
        val fill = if (m.down) lerp(base, Color(0xFF777777), 0.55f).copy(alpha = 0.8f) else base
        // APP-127: a model that can still activate has its base disc filled in its side's colour, translucent so the ground shows through
        if (m.id in filled) drawCircle(base.copy(alpha = BASE_FILL_ALPHA), tc.engine.sim.Geometry.radius(m.baseMm).toFloat() * c, Offset(cx, cy))
        // APP-81: a thin ring the size of the base under every model, in its side's colour, under the other rings
        drawCircle(base.copy(alpha = 0.8f), tc.engine.sim.Geometry.radius(m.baseMm).toFloat() * c, Offset(cx, cy), style = Stroke(1.2f.dp.toPx()))
        if (!m.mine && m.id in attackable) drawCircle(Color(0xFFFF6B5E).copy(alpha = 0.7f), r + 3.dp.toPx(), Offset(cx, cy), style = Stroke(1.5f.dp.toPx()))
        if (m.id == preview) drawCircle(P.gold, r + 5.dp.toPx(), Offset(cx, cy), style = Stroke(3.dp.toPx()))
        drawCircle(Color.Black.copy(alpha = 0.35f), r + 1.dp.toPx(), Offset(cx + 1.5f, cy + 2f))
        drawCircle(fill, r, Offset(cx, cy))
        drawCircle(if (done || m.down) P.bone.copy(alpha = 0.45f) else P.bone, r, Offset(cx, cy), style = Stroke(ringW))
        // SIM-3: the waiting half of a paired Activation, a thin steady ring
        if (m.id == view.pairId) drawCircle(P.gold.copy(alpha = 0.6f), r + 4.dp.toPx(), Offset(cx, cy), style = Stroke(1.2f.dp.toPx()))
        if (isActive) drawCircle(P.gold.copy(alpha = pulse), r + 4.dp.toPx(), Offset(cx, cy), style = Stroke(2.5f.dp.toPx()))
        text(paint, m.glyph.toString(), cx, cy + c * 0.17f, c * 0.5f, if (m.down) P.bone.copy(alpha = 0.7f) else P.bone)
        // marker pips only when the Options ask for them (APP-27: status lives on the unit sheet)
        val hidden = targets != null && m.id in targets.hide   // APP-182
        val pips = Settings.markerPips && !hidden
        // blood markers as pips along the lower rim
        if (pips) for (i in 0 until m.blood) {
            val ang = JMath.toRadians(90.0 + (i - (m.blood - 1) / 2f) * 22.0)
            val pc = Offset(cx + (r * JMath.cos(ang)).toFloat(), cy + (r * JMath.sin(ang)).toFloat())
            drawCircle(Color(0xFF1A0505), c * 0.085f, pc)
            drawCircle(Color(0xFFFF5A4D), c * 0.06f, pc)
        }
        // sin markers (Court): violet pips along the upper rim
        if (pips) for (i in 0 until m.sin) {
            val ang = JMath.toRadians(270.0 + (i - (m.sin - 1) / 2f) * 22.0)
            val pc = Offset(cx + (r * JMath.cos(ang)).toFloat(), cy + (r * JMath.sin(ang)).toFloat())
            drawCircle(Color(0xFF14081F), c * 0.085f, pc)
            drawCircle(Color(0xFFB57CFF), c * 0.06f, pc)
        }
        // blessing markers: pale gold pips along the right rim
        if (pips) for (i in 0 until m.blessing) {
            val ang = JMath.toRadians(0.0 + (i - (m.blessing - 1) / 2f) * 22.0)
            val pc = Offset(cx + (r * JMath.cos(ang)).toFloat(), cy + (r * JMath.sin(ang)).toFloat())
            drawCircle(Color(0xFF2A2208), c * 0.085f, pc)
            drawCircle(Color(0xFFFFE9A0), c * 0.06f, pc)
        }
        // infection markers (Black Grail): sickly green pips along the left rim (SIM-19 part 2, APP-43)
        if (pips) for (i in 0 until m.infection) {
            val ang = JMath.toRadians(180.0 + (i - (m.infection - 1) / 2f) * 22.0)
            val pc = Offset(cx + (r * JMath.cos(ang)).toFloat(), cy + (r * JMath.sin(ang)).toFloat())
            drawCircle(Color(0xFF0C1606), c * 0.085f, pc)
            drawCircle(Color(0xFF9BD23C), c * 0.06f, pc)
        }
        heads[m.id] = Offset(cx, cy - r - 3.dp.toPx())
        // APP-43 E1: what is on the model now, as a row of small icons just above the token
        if (!hidden && effectIconsFor(m)) drawEffectRow(pops?.row(m, fx, t) ?: m.effects, heads.getValue(m.id), maxOf(c * 0.26f, 11.dp.toPx()))
        // APP-203: over the row of icons when it shows and over the reticle of the picked target, and to the left of the burst of an aimed BLAST
        val markR = maxOf(c * 0.22f, 10.dp.toPx())
        val row = if (!hidden && effectIconsFor(m) && m.effects.isNotEmpty()) maxOf(c * 0.26f, 11.dp.toPx()) + 3.dp.toPx() else 0f
        val reticle = if (m.id == armed) 12.dp.toPx() else 0f   // its ring and the tick over it
        val markAt = Offset(cx - if (m.id in hits) markR + c * 0.4f else 0f, cy - r - maxOf(row, reticle) - maxOf(c * 0.24f, 11.dp.toPx()))
        val mark = targets?.sees?.get(m.id)?.also { open -> late += { sightBadge(open, markAt, markR) } }
        if (hidden) Unit else if (m.down) {   // prone badge: downward arrow
            proneBadge(Offset(cx + r * 0.75f, cy - r * 0.7f), c * 0.15f)
        } else if (done) {   // activated check
            val bx = cx + r * 0.75f; val by = cy - r * 0.7f; val k = c * 0.14f
            drawCircle(Color(0xFF0E1A0D), k * 1.35f, Offset(bx, by))
            drawLine(P.moss, Offset(bx - k, by), Offset(bx - k * 0.2f, by + k * 0.8f), 2.dp.toPx())
            drawLine(P.moss, Offset(bx - k * 0.2f, by + k * 0.8f), Offset(bx + k, by - k * 0.7f), 2.dp.toPx())
        }
        cover[m.id]?.let { val k = maxOf(c * 0.2f, 9.dp.toPx()); coverBadge(it, if (mark != null) Offset(markAt.x - markR - k - 2.dp.toPx(), markAt.y) else Offset(cx - r * 0.8f, cy - r * 0.8f), k) }
        if (m.id == armed) {   // dashed targeting reticle with tick marks
            val rr = r + 6.dp.toPx()
            drawCircle(Color(0xFFFF6B5E), rr, Offset(cx, cy), style = Stroke(2.dp.toPx(), pathEffect = DASH_RETICLE))
            for ((dx, dy) in RETICLE_TICKS) {
                drawLine(Color(0xFFFF6B5E), Offset(cx + dx * rr, cy + dy * rr), Offset(cx + dx * (rr + 5.dp.toPx()), cy + dy * (rr + 5.dp.toPx())), 2.dp.toPx())
            }
        }
    }
    for (draw in late) draw()
    targets?.point?.let { (p, open) -> sightBadge(open, Offset((p.x + 0.5f) * c, (p.y + 0.5f) * c), maxOf(c * 0.22f, 10.dp.toPx())) }   // APP-203
    // APP-43 E2: each change of a model's effects pops once over it
    if (pops != null) for ((pop, k) in pops.live(popNow)) {
        val at = heads[pop.modelId] ?: view.models.firstOrNull { it.id == pop.modelId }?.takeIf { it.pos.x >= 0 }?.let { Offset(it.atX * c, it.atY * c - r) } ?: continue
        drawPop(pop, k, at - Offset(0f, maxOf(c * 0.26f, 11.dp.toPx())), maxOf(c * 0.3f, 13.dp.toPx()))
    }
    // effects drawn over the tokens: every kind of motion has its own picture (FxDraw.kt)
    // (none while the action's dice still roll, APP-73, APP-93: t is 0 until they are done)
    if (t > 0f || fx == null || fx.startAt <= 0f) when (anim) {
        is Motion.Activate -> view.models.firstOrNull { it.id == anim.actor }?.let { a ->
            val o = Offset((a.atX) * c, (a.atY) * c)
            drawCircle(P.gold.copy(alpha = (1f - t) * 0.9f), r + c * 0.9f * t, o, style = Stroke(3.dp.toPx()))
            drawCircle(P.gold.copy(alpha = (1f - t) * 0.5f), r + c * 0.45f * t, o, style = Stroke(2.dp.toPx()))
        }
        is Motion.Special -> drawSpecialFx(anim, view, c, t, paint)
        is Motion.Strike -> drawStrikeFx(anim, view, c, t, paint, shotEnd, landing, fx?.actMs ?: 0)
        is Motion.Travel -> drawTravelFx(anim, view, c, t, paint, board)
        else -> {}
    }
}

// ---------------------------------------------------------------- the map pane

/**
 * A route to draw: from `start` through `cells`; the first `split` cells are covered by plain movement, the rest need the dice.
 * APP-40: `arrow` puts an arrowhead at the end (an enemy's charge at your model), `faded` draws it at low alpha (the evade cells are the choice now).
 */
class RouteDraw(val start: Pos, val cells: List<Pos>, val split: Int, val label: String, val arrow: Boolean = false, val faded: Boolean = false,
    /** The steps that go up or down a ladder (MOVE-5), marked with a ladder: no Risky roll there. */
    val ladders: List<Pair<Pos, Pos>> = emptyList(),
    /** APP-292: a Charge's ghost, where [model] would end with a full Charge Bonus, and where it would touch. */
    val ghost: tc.engine.sim.Pt? = null, val model: ModelView? = null, val contacts: List<tc.engine.sim.Pt> = emptyList(),
    /** APP-312: a FLYING mover's way in the air ([flightLine]), drawn by the 3D table in place of the pieces between the cells; empty for one that walks. */
    val flight: List<tc.engine.play.V3> = emptyList())

/** MOVE-5: a small ladder on a dark disc, at a point of a route where a ladder or rugged face is climbed. */
internal fun DrawScope.ladderMark(at: Offset, r: Float) {
    drawCircle(Color(0xE61C1A17), r, at); drawCircle(P.gold, r, at, style = Stroke(maxOf(1f, r * 0.12f)))
    val w = maxOf(1.5f, r * 0.16f)
    for (s in listOf(-1f, 1f)) drawLine(P.bone, Offset(at.x + s * r * 0.32f, at.y - r * 0.62f), Offset(at.x + s * r * 0.32f, at.y + r * 0.62f), w)
    for (k in -1..1) drawLine(P.bone, Offset(at.x - r * 0.32f, at.y + k * r * 0.36f), Offset(at.x + r * 0.32f, at.y + k * r * 0.36f), w)
}

private fun DrawScope.drawRoute(r: RouteDraw, c: Float, paint: TextPen) {
    val pts = listOf(r.start) + r.cells
    fun ctr(p: Pos) = Offset((p.x + 0.5f) * c, (p.y + 0.5f) * c)
    val w = 3.dp.toPx()
    val k = if (r.faded) 0.35f else 1f
    for (i in 0 until pts.size - 1) {
        val col = if (i < r.split) P.gold else P.crimson
        drawLine(col.copy(alpha = 0.95f * k), ctr(pts[i]), ctr(pts[i + 1]), w, pathEffect = DASH_ROUTE)
    }
    for (i in 1 until pts.size) drawCircle((if (i - 1 < r.split) P.gold else P.crimson).copy(alpha = 0.9f * k), c * 0.09f, ctr(pts[i]))
    for ((a, b) in r.ladders) ladderMark((ctr(a) + ctr(b)) / 2f, c * 0.3f)
    val end = ctr(pts.last())
    if (r.arrow && pts.size >= 2) {
        // APP-40: an arrowhead on the last leg, pointing at the charged model
        val from = ctr(pts[pts.size - 2]); val dx = end.x - from.x; val dy = end.y - from.y
        val len = kotlin.math.sqrt(dx * dx + dy * dy).coerceAtLeast(1f); val ux = dx / len; val uy = dy / len
        val tip = Offset(end.x + ux * c * 0.3f, end.y + uy * c * 0.3f); val back = c * 0.4f; val half = c * 0.22f
        val head = Path().apply {
            moveTo(tip.x, tip.y)
            lineTo(tip.x - ux * back - uy * half, tip.y - uy * back + ux * half)
            lineTo(tip.x - ux * back + uy * half, tip.y - uy * back - ux * half)
            close()
        }
        drawPath(head, (if (r.cells.size <= r.split) P.gold else P.crimson).copy(alpha = 0.95f * k))
    }
    drawCircle((if (r.cells.size <= r.split) P.gold else P.crimson).copy(alpha = k), c * 0.34f, end, style = Stroke(w))
    if (r.label.isNotEmpty()) {
        drawRect(Color(0xCC000000), Offset(end.x - c * 0.6f, end.y - c * 0.95f), Size(c * 1.2f, c * 0.5f))
        text(paint, r.label, end.x, end.y - c * 0.58f, c * 0.34f, P.bone)
    }
}

/**
 * The ground and the models an armed attack or ACTION would affect (BLAST, Greek Fire, Swinging Blow...), from the engine's `AreaView`.
 * Drawn on the token layer, never through `overlays`: those are part of `TerrainKey`, and a preview must not repaint the terrain picture.
 */
class AreaDraw(val cells: Set<Pos>, val center: Pos?, val radius: Int, val mine: Map<Int, Boolean>,
    /** APP-7 G1: where the opponent can drop a SCATTER blast that misses, one point per distance. */
    val misses: List<Pos> = emptyList(),
    /** APP-168: where the ball of a BLAST is, for the 3D table, and a mark for each model it would hit (null and none for any other area). */
    val blast: tc.engine.sim.BlastAt? = null, val hits: List<BlastMark> = emptyList()) {
    /** The cells on the map, a deck and the ground under it as one. */
    val ground: Set<Pos> = cells.mapTo(HashSet()) { it.flat }
    /** The sides of [ground]'s cells on its border ([regionEdges]' numbers): a blast is round and terrain cuts it, so its edge is the ground's own. */
    val border: Map<Pos, Int> = if (center == null) emptyMap() else ground.associateWith { p -> regionEdges(ground, p) }.filterValues { it != 0 }
    /** The ground a missed blast would catch from [misses], round as the blast is. */
    val missGround: Set<Pos> = misses.flatMapTo(HashSet()) { m ->
        (-radius..radius).flatMap { dx -> (-radius..radius).filter { dy -> dx * dx + dy * dy <= (radius + 0.5) * (radius + 0.5) }.map { dy -> Pos(m.x + dx, m.y + dy) } }
    } - ground
}

/** APP-168: a model an aimed BLAST would hit: [chance] is its chance to be taken Down or worse, [target] whether it is the one aimed at. */
data class BlastMark(val id: Int, val mine: Boolean, val target: Boolean, val chance: String)

/** The marks of an area: one for each model a BLAST would hit, none for any other area. */
internal fun blastMarks(a: tc.engine.play.AreaView): List<BlastMark> =
    if (a.blast == null) emptyList() else a.rows.map { r -> BlastMark(r.id, r.mine, r.target, if (r.markersOnly) "" else Tr.pct(r.down, 0)) }

/** APP-168: the burst over a model a BLAST would hit, red on an enemy and in your colour on a friend, ringed on the target, its chance under it; [k] the burst's size. */
internal fun DrawScope.blastBadge(m: BlastMark, at: Offset, k: Float) {
    val c = if (m.mine) SideColors.mine else Color(0xFFFF6B5E)
    drawCircle(Color(0xE61A0D08), k * 1.2f, at)
    val star = Path()
    for (i in 0 until 16) {
        val a = 2 * kotlin.math.PI * i / 16; val r = if (i % 2 == 0) k else k * 0.42f
        val x = at.x + (r * kotlin.math.sin(a)).toFloat(); val y = at.y - (r * kotlin.math.cos(a)).toFloat()
        if (i == 0) star.moveTo(x, y) else star.lineTo(x, y)
    }
    star.close(); drawPath(star, c)
    if (m.target) drawCircle(c, k * 1.45f, at, style = Stroke(k * 0.2f))
    if (m.chance.isEmpty()) return
    val pen = TextPen(bold = true).also { it.textSize = k * 1.25f }
    val w = pen.measureText(m.chance) + k * 0.6f; val top = at.y + k * 1.6f
    drawRect(Color(0xCC000000), Offset(at.x - w / 2, top), Size(w, k * 1.45f))
    text(pen, m.chance, at.x, top + k * 1.17f, k * 1.25f, if (m.mine) c else P.bone)
}

private fun DrawScope.drawAreaGround(a: AreaDraw, c: Float) {
    val fill = P.amber.copy(alpha = 0.22f)
    for (p in a.ground) drawRect(fill, Offset(p.x * c, p.y * c), Size(c, c))
    val line = P.amber.copy(alpha = 0.9f); val w = 2.dp.toPx()
    for ((p, e) in a.border) {
        val x = p.x * c; val y = p.y * c
        if (e and 1 != 0) drawLine(line, Offset(x, y), Offset(x + c, y), w)
        if (e and 2 != 0) drawLine(line, Offset(x, y + c), Offset(x + c, y + c), w)
        if (e and 4 != 0) drawLine(line, Offset(x, y), Offset(x, y + c), w)
        if (e and 8 != 0) drawLine(line, Offset(x + c, y), Offset(x + c, y + c), w)
    }
}

/** The miss ring (APP-7 G1): the cells a missed blast can come down on, a dashed ring round each, and the ground it would then catch. */
private fun DrawScope.drawMissRing(a: AreaDraw, c: Float) {
    if (a.misses.isEmpty()) return
    for (p in a.missGround) drawRect(P.crimson.copy(alpha = 0.10f), Offset(p.x * c, p.y * c), Size(c, c))
    for (m in a.misses.toSet()) drawCircle(P.crimson.copy(alpha = 0.9f), c * 0.42f, Offset((m.x + 0.5f) * c, (m.y + 0.5f) * c), style = Stroke(1.5.dp.toPx(), pathEffect = DASH_ROUTE))
}

private fun DrawScope.drawAreaMarks(a: AreaDraw, view: ViewState, c: Float) {
    val w = 2.5.dp.toPx()
    for ((id, mine) in a.mine) {
        val m = view.models.firstOrNull { it.id == id } ?: continue
        val r = maxOf(0.5f, m.baseMm / 25f * 0.5f) * c + w
        drawCircle(if (mine) P.crimson else P.amber, r, Offset((m.atX) * c, (m.atY) * c), style = Stroke(w))
    }
    // APP-168: over the token, clear of its row of effect icons
    for (h in a.hits) {
        val m = view.models.firstOrNull { it.id == h.id && it.pos.x >= 0 } ?: continue
        val up = c * (maxOf(0.5f, m.baseMm / 50f) + 0.78f) + if (m.effects.isEmpty()) 0f else c * 0.32f
        blastBadge(h, Offset(m.atX * c, m.atY * c - up), c * 0.24f)
    }
}

/**
 * APP-199: the terrain of [board] with nothing on it but its objective markers, for the map builder: the match's own picture ([paintGround]), and its tiles drawn directly
 * where the picture would blur. The map is [base] pixels to a cell at zoom 1; [centre] is the table point in the middle of the [vw] x [vh] pane. While a changed map is
 * painted the picture before it stays; on the web's one thread the first one is waited for, as in a match.
 */
@Composable
internal fun TerrainLayer(board: Board, objectives: List<Pos>, base: Float, vw: Float, vh: Float, zoom: () -> Float, centre: () -> Offset) {
    val density = LocalDensity.current
    val view = remember(objectives) { ViewState.EMPTY.copy(objectives = objectives) }
    val worldW = board.width * base; val worldH = board.height * base
    val rasterK = (TERRAIN_MAX_PX / maxOf(worldW, worldH, 1f)).coerceIn(1f, 2f)
    val iconsOn by remember(base) { derivedStateOf { base * zoom() >= ICON_PX } }
    val window by remember(base, vw, vh, rasterK, board.width, board.height) {
        derivedStateOf {
            val z = zoom()
            if (z <= rasterK) null else {
                val ctr = centre()
                val hx = vw / (2 * base * z) + 1; val hy = vh / (2 * base * z) + 1
                fun lo(v: Float) = (JMath.floor(v / 4.0).toInt() * 4).coerceAtLeast(0)
                fun hi(v: Float, n: Int) = (kotlin.math.ceil(v / 4.0).toInt() * 4).coerceAtMost(n)
                CellWindow(lo(ctr.x - hx), hi(ctr.x + hx, board.width), lo(ctr.y - hy), hi(ctr.y + hy, board.height))
            }
        }
    }
    val key = TerrainKey(board, true, iconsOn, TerrainTiles.now, loose = false)
    val pictures = remember { TerrainPictures(1) }
    val ready = groundReady
    LaunchedEffect(key, rasterK, base, ready) { if (ready) pictures.paint(listOf(key), base * rasterK, density) }
    val paint = remember { TextPen() }
    Canvas(
        Modifier
            .layout { m, _ -> val pl = m.measure(Constraints.fixed(worldW.roundToInt(), worldH.roundToInt())); layout(0, 0) { pl.place(0, 0) } }
            .graphicsLayer {
                transformOrigin = TransformOrigin(0f, 0f)
                val z = zoom(); val ctr = centre()
                scaleX = z; scaleY = z
                translationX = vw / 2 - ctr.x * base * z; translationY = vh / 2 - ctr.y * base * z
            },
    ) {
        val w = window; val bmp = pictures.all.firstOrNull()?.bitmap; val xs = w?.xs ?: (0 until board.width); val ys = w?.ys ?: (0 until board.height)
        if (w == null && bmp != null) drawImage(bmp, dstSize = androidx.compose.ui.unit.IntSize(worldW.roundToInt(), worldH.roundToInt()), filterQuality = androidx.compose.ui.graphics.FilterQuality.Medium)
        else if (w != null || !ONE_THREAD) drawGround(board, base, paint, iconsOn, true, xs, ys, loose = false)
        drawOver(board, view, emptyMap(), base, paint, iconsOn, true, xs, ys)
    }
}

/** What [paintPiece] paints, in one go; [props] as in [BoardPane]. The tests compare with it. */
internal fun boardPicture(board: Board, cell: Float, density: androidx.compose.ui.unit.Density, props: Boolean = true): androidx.compose.ui.graphics.ImageBitmap {
    val (w, h) = pictureSize(board, cell); val bmp = androidx.compose.ui.graphics.ImageBitmap(w, h); val paint = TextPen()
    androidx.compose.ui.graphics.drawscope.CanvasDrawScope().draw(density, androidx.compose.ui.unit.LayoutDirection.Ltr, androidx.compose.ui.graphics.Canvas(bmp), Size(w.toFloat(), h.toFloat())) {
        drawGround(board, cell, paint, false, props, 0 until board.width, 0 until board.height); drawOver(board, ViewState.EMPTY, emptyMap(), cell, paint, false, props)
    }
    return bmp.also { it.finished() }
}

/** Commands from the screen to the camera: zoom in, zoom out, or fit the whole table. */
class CameraCtl {
    var n by mutableStateOf(0)
    var cmd by mutableStateOf("")
    /** For "focus": how many cells around the active model must stay in view. */
    var radius by mutableStateOf(0f)
    /** For "centre" (APP-101): the table point to put in the middle of the view, in inches. */
    var at = Offset.Zero
    /** APP-237: whether the game keeps the camera on a model now ([lockOn]: an Activation starts or a unit walks), and whether ⤢ or ⟲ has freed it until the next pick or action. */
    var locked = false
    var freed by mutableStateOf(false)
    /** APP-275: the keys held down, which move the view of the table that shows. */
    internal val held = HeldKeys()
    /** APP-285: the player's hand on the camera that follows a shot, while it does. */
    internal var follow: FollowHand? = null
    fun send(c: String, radius: Float = 0f) {
        // APP-237: ⤢ and ⟲ free a locked camera; either of them again puts it back on the model
        if (locked && c in FREES) { freed = !freed; if (!freed) return }
        cmd = c; this.radius = radius; n++
    }
    /** For "show" (APP-98): what to frame, in what the HUD leaves free at that moment. */
    var shot: tc.engine.play.Shot? = null
    fun show(s: tc.engine.play.Shot) { shot = s; send("show") }
    /** APP-288: for "look": as "show", before a roll with no animation; [looking]: that roll, for [FocusCtl.sent]; [turn]: the 3D view may turn to show both models. */
    internal var looking: Any = Unit
    internal var turn = false
    internal fun look(roll: Any, s: tc.engine.play.Shot, turn: Boolean) { looking = roll; shot = s; this.turn = turn; send("look") }
    fun centre(x: Float, y: Float) { at = Offset(x, y); send("centre") }
    /** For "pick" (APP-279): the unit you selected, brought to the middle once, closer if the whole field shows. */
    var picked: tc.engine.play.ModelView? = null
    fun pick(m: tc.engine.play.ModelView) { picked = m; send("pick") }
}

/** APP-285: what a key does while the 3D camera follows a shot: [skip] ends that as a tap does. */
internal class FollowHand(val zoom: (Float) -> Unit, val skip: () -> Unit)

/** APP-206: the pulse round the active unit: one beat, and how often it is drawn (8 times a second). */
private const val PULSE_MS = 1800
private const val PULSE_STEP_MS = 125

/** How strong the ring is [ms] into a beat: down to 0.4 over the first half and back to 1 over the second. */
private fun pulseAt(ms: Int): Float {
    val half = PULSE_MS / 2
    return if (ms < half) 1f - 0.6f * FastOutSlowInEasing.transform(ms.toFloat() / half) else 0.4f + 0.6f * FastOutSlowInEasing.transform((ms - half).toFloat() / half)
}

/** APP-237: the camera buttons that free a locked camera. */
private val FREES = setOf("fit", "reset")

/** APP-275: the player's own steps from where the camera is, which a table that shows later does not repeat. */
internal val HAND_CAMERA = setOf("in", "out", "turn-left", "turn-right")

/** The camera commands the game gives; the others are the player's hand on the camera (APP-194). */
internal val GAME_CAMERA = setOf("", "show", "look", "focus", "pick")

/**
 * APP-237: the 2D camera locked on the model [id], which stands at [at] (inches), inside the HUD's [bands]; it gets there from the centre [from] as [ease] goes to 1.
 * [walk]: the action in which the model goes there on its own (APP-194), null when it stands still.
 */
private class Hold(val id: Int, val at: Offset, val bands: tc.engine.play.ViewInsets, val from: Offset, val walk: Fx?) { val ease = Animatable(0f) }

@Composable
internal fun BoardPane(
    board: Board, view: ViewState, overlays: Map<Pos, Overlay>, attackable: Set<Int>, armedTarget: Int?,
    cam: CameraCtl,
    /** A tap: the cell, the id of the model whose base is under the finger (two small bases may share a cell, SIM-27) and the table point in inches. [onLong] the first two. */
    modifier: Modifier, onTap: (Pos, Int?, Offset) -> Unit, fx: Fx? = null, previewId: Int? = null, previewFocus: List<Pos>? = null, route: RouteDraw? = null,
    /** Whether the terrain's properties (Difficult / Dangerous ground, cover) are drawn; the heights (APP-205), sheer edges and ladders (APP-229) always are; the game screen turns them on while a move is being planned. */
    props: Boolean = true,
    /** The area and models an armed attack or ACTION would affect; drawn above the terrain picture. */
    area: AreaDraw? = null,
    /** Dragging the active model's ghost base (null: no drag). */
    drag: DragCtl? = null,
    /** When [fx] started (SystemClock.uptimeMillis): a pane that appears while it plays resumes it instead of replaying it (APP-18). */
    fxStart: Long? = null,
    /** Cover markers by model id (APP-23). */
    cover: Map<Int, Boolean> = emptyMap(),
    /** APP-169: the aura rings to draw on the ground (empty: none). */
    auras: List<AuraRing> = emptyList(),
    /** APP-49: the bands the HUD covers; framings keep the models in the rest of the map. */
    insets: tc.engine.play.ViewInsets = tc.engine.play.ViewInsets.NONE,
    /** APP-141: the bands of the HUD pieces that show now, read when an action starts or a target is picked. */
    insetsNow: () -> tc.engine.play.ViewInsets = { insets },
    /** APP-254, APP-284: how far the table's edges may be moved into the view: to the panels that lie over them. */
    over: tc.engine.play.ViewInsets = tc.engine.play.ViewInsets.NONE,
    /** APP-49: where models stand on screen, for the roll strip's placement. */
    focus: FocusCtl? = null,
    /** APP-53: a long press on the map (the cell, or the model's own cell where its base was pressed) opens a model sheet. */
    onLong: (Pos, Int?) -> Unit = { _, _ -> },
    /** APP-50: the cell a point ACTION aims at (null: none). */
    aimedCell: Pos? = null,
    /** APP-43: the status effect pops to play over the models. */
    pops: tc.engine.play.EffectPops? = null,
    /** APP-127: the models whose base disc is filled. */
    filled: Set<Int> = emptySet(),
    /** MOVE-14: the range of the active model, and the path of ghosts being laid. */
    range: RangeDraw? = null, path: PathDraw? = null,
    /** APP-252: the ghost of the model a place is being chosen for. */
    place: PlaceDraw? = null,
    /** APP-292: where the dragged ghost base of a Retreat touches a base or terrain. */
    touching: List<tc.engine.sim.Pt> = emptyList(),
    /** APP-96: the models that show a ✔ over them (placed in this deployment). */
    marks: Set<Int> = emptySet(),
    /** APP-119: the mouse rests over a cell (and maybe a model), as [onTap] would get them; all null when it leaves the table. */
    onHover: (Pos?, Int?, Offset) -> Unit = { _, _, _ -> },
    /** APP-246: how much of the terrain shows. A tap means the deck where it shows, else the ground under it (MOVE-17). */
    cut: HeightCut = HeightCut.NONE,
    /** APP-182: a target is being chosen (null: no): what to frame, who is seen, and whose status is hidden. */
    targets: TargetMarks? = null,
    /** APP-237: the model the camera stays on (null: none); a drag does not pan then, and a zoom keeps the model in the middle. */
    lock: Int? = null,
    /** APP-239: the pictures of the ground, kept by the screen where painting them is dear; null: the pane's own. */
    kept: TerrainPictures? = null,
) {
    val latestCut by rememberUpdatedState(cut)
    val clock = remember { FxClock() }
    // APP-42: where the shot playing ends when not on its target (a miss at a wall, a scattered BLAST on its landing cell), as on the 3D table
    val shotEnd = remember(fx?.id) {
        (fx?.motion as? Motion.Strike)?.let { tc.engine.play.Projectiles.offTarget(it, view, board, fx.actMs, fx.id) }?.let { Offset(it.x.toFloat(), it.z.toFloat()) }
    }
    // APP-61: the ring of its BLAST, or the dust where a miss hits something
    val landing = remember(fx?.id) { fx?.let { tc.engine.play.Projectiles.landing(it.motion, view, board, it.actMs, it.id) } }
    val popNow = rememberPopClock(pops)
    LaunchedEffect(fx?.id, fx?.slowMs, fxStart) { fx?.let { clock.play(it, fxStart) } }   // APP-73: a tap that lands the dice moves the start
    // The camera: a zoom and a centre in cell coordinates. Dragging pans in any direction, pinching zooms.
    val zoom = remember { Animatable(1f) }
    val center = remember { Animatable(Offset(board.width / 2f, board.height / 2f), Offset.VectorConverter) }
    // APP-237: the model the camera is locked on, walking or not
    var hold by remember { mutableStateOf<Hold?>(null) }
    val opening = remember { booleanArrayOf(lock != null) }   // a pane that appears with a lock (the 2D/3D switch) starts on the model
    val latestFx by rememberUpdatedState(fx)
    val latestStart by rememberUpdatedState(fxStart)
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val latestTap by rememberUpdatedState(onTap)
    val latestHover by rememberUpdatedState(onHover)
    val latestLong by rememberUpdatedState(onLong)
    val latestView by rememberUpdatedState(view)
    val latestInsets by rememberUpdatedState(insetsNow)
    val latestDrag by rememberUpdatedState(drag)
    // The gold pulse round the active unit, only while a unit is active. APP-206: in steps, PULSE_STEP_MS apart, since an endless animation asks for
    // a new frame at every refresh even when nothing else moves, which heats the phone.
    val pulseState = remember { mutableFloatStateOf(1f) }
    val pulsing = view.activeId != null
    LaunchedEffect(pulsing) {
        pulseState.floatValue = 1f
        if (!pulsing) return@LaunchedEffect
        var ms = 0
        while (true) { delay(PULSE_STEP_MS.toLong()); ms = (ms + PULSE_STEP_MS) % PULSE_MS; pulseState.floatValue = pulseAt(ms) }
    }
    val paint = remember { TextPen() }

    val paneAt = remember { arrayOfNulls<androidx.compose.ui.layout.LayoutCoordinates>(1) }   // APP-96: where the touch layer is in the window
    BoxWithConstraints(modifier.background(P.bg).clip(RoundedCornerShape(0.dp))) {
        val vw = with(density) { maxWidth.toPx() }; val vh = with(density) { maxHeight.toPx() }
        val base = minOf(vw / board.width, vh / board.height)

        /** Keeps the view inside the map; an axis that fits entirely stays centred. APP-254: what lies under a panel ([over]) can still be brought clear of it. */
        fun clamp(c: Offset, z: Float): Offset {
            val hx = vw / (2 * base * z); val hy = vh / (2 * base * z)
            fun axis(at: Float, half: Float, size: Int, before: Double, after: Double): Float {
                val mid = size / 2f
                return at.coerceIn(minOf(mid, half - before.toFloat() * half * 2), maxOf(mid, size - half + after.toFloat() * half * 2))
            }
            val x = axis(c.x, hx, board.width, over.left, over.right); val y = axis(c.y, hy, board.height, over.top, over.bottom)
            return Offset(x, y)
        }
        /** The centre at zoom [z] that shows the table point [p] in the middle of the part of the map [bands] leave free, wherever on the table it is. */
        fun centring(p: Offset, z: Float, bands: tc.engine.play.ViewInsets): Offset {
            val free = bands.free(vw.toDouble(), vh.toDouble()); val k = base * z
            return Offset(p.x - ((free.left + free.right) / 2 - vw / 2).toFloat() / k, p.y - ((free.top + free.bottom) / 2 - vh / 2).toFloat() / k)
        }
        /**
         * The centre of the view now. Locked on a model (APP-237) it is worked out each time it is read, from the figure's own clock while it walks
         * (APP-194), so the two never drift apart and a lock at rest asks for no frames. The model is in the middle even at the table's edge.
         */
        fun centreNow(): Offset {
            val h = hold ?: return center.value
            val walk = h.walk?.takeIf { it.id == latestFx?.id }
            val at = walk?.let { tc.engine.play.CameraDirector.followed(it, latestView, tc.engine.play.FxTiming.actionT(clock.at(latestFx, latestStart), it.startAt), board) }?.let { (x, y) -> Offset(x, y) } ?: h.at
            return androidx.compose.ui.geometry.lerp(h.from, centring(at, zoom.value, h.bands), h.ease.value)
        }
        /** Ends the lock; the camera stays where it is. */
        suspend fun letGo() { if (hold != null) { val c = centreNow(); hold = null; center.snapTo(c) } }
        // APP-288: how many of the game's framings are under way
        val going = remember { intArrayOf(0) }
        /** Moves the camera to the centre [c] at zoom [z]; a locked one only zooms (APP-237). */
        suspend fun moveCam(c: Offset, z: Float, ms: Int) {
            val zz = z.coerceIn(1f, 4f)
            if (hold != null) { if (ms <= 0) zoom.snapTo(zz) else zoom.animateTo(zz, tween(ms)); return }
            val cc = clamp(c, zz)
            // APP-288: a framing before dice that is there already takes no time
            val there = going[0] > 0 && kotlin.math.abs(zz / zoom.value - 1) < 0.01f && (cc - center.value).getDistance() < 0.05f
            if (ms <= 0 || there) { zoom.snapTo(zz); center.snapTo(cc); return }
            coroutineScope {
                launch { zoom.animateTo(zz, tween(ms)) }
                launch { center.animateTo(cc, tween(ms)) }
            }
        }
        /** Zoom at which a box of half-size (hw, hh) cells around the centre fills the view. */
        fun zoomFor(hw: Float, hh: Float) = minOf(vw / (2 * hw * base), vh / (2 * hh * base)).coerceIn(1f, 3.2f)
        /** The zoom at which [s] fills what [bands] leave free (APP-141: with points, its box and the map's closest zoom). */
        fun zoomOf(s: tc.engine.play.Shot, bands: tc.engine.play.ViewInsets): Float {
            val fit = s.points.isNotEmpty()
            val free = bands.free(vw.toDouble(), vh.toDouble())
            val keep = if (fit) 1 - 2 * tc.engine.play.TableCamera.POINT_MARGIN.toFloat() else 1f
            val fw = free.width.toFloat() * keep; val fh = free.height.toFloat() * keep
            return (if (s.single) tc.engine.play.CameraDirector.SINGLE_ZOOM_2D
                else minOf(fw / (2 * s.halfW.toFloat() * base), fh / (2 * s.halfH.toFloat() * base)).coerceIn(1f, if (fit) 4f else 3.2f)).coerceIn(1f, 4f)
        }
        /**
         * A framing from the shared rules (APP-32, `CameraDirector`) as this map's centre and zoom; with HUD [insets] (APP-49) the box is sized to
         * the free part of the map and centred there. APP-141: a shot with points fits the box round their bases, up to the map's closest zoom.
         */
        suspend fun moveTo(shot: tc.engine.play.Shot, ms: Int = shot.ms, bands: tc.engine.play.ViewInsets = insets) {
            hold?.let { h -> moveCam(h.at, zoomOf(shot.around(h.at.x.toDouble(), h.at.y.toDouble()), h.bands), ms); return }   // APP-237: far enough out for it all
            val s = shot.flat(); val z = zoomOf(s, bands)
            moveCam(centring(Offset(s.cx.toFloat(), s.cz.toFloat()), z, bands), z, ms)
        }
        /** Sends the camera to [stop] of [what] with [move]; the screen's dice wait until it has ended. */
        suspend fun sendTo(what: Any, stop: Int = 0, move: suspend () -> Unit) { going[0]++; try { focus?.sent(what, stop); move() } finally { going[0]-- } }
        /** Whether all of [shot] is in the part of the map [bands] leave free, as the camera stands. */
        fun inView(shot: tc.engine.play.Shot, bands: tc.engine.play.ViewInsets): Boolean {
            val c = centreNow(); val k = base * zoom.value; val free = bands.free(vw.toDouble(), vh.toDouble())
            return shot.points.isNotEmpty() && shot.points.all { p -> val x = (p.x - c.x) * k + vw / 2; val y = (p.z - c.y) * k + vh / 2; val r = p.r * k
                x - r >= free.left && x + r <= free.right && y - r >= free.top && y + r <= free.bottom }
        }
        LaunchedEffect(focus) { focus?.running = { going[0] > 0 || center.isRunning || zoom.isRunning || hold?.let { it.ease.value < 1f } == true } }
        // APP-49: model positions on screen where the camera is heading (read by the HUD once per roll)
        SideEffect {
            // a model the camera is locked on: where it stands, or while it walks where it sets off, as its dice roll
            fun heading(): Offset = hold?.let { h ->
                val from = h.walk?.takeIf { it.id == latestFx?.id }?.let { tc.engine.play.CameraDirector.followed(it, latestView, 0f, board) }?.let { (x, y) -> Offset(x, y) }
                centring(from ?: h.at, zoom.targetValue, h.bands)
            } ?: center.targetValue
            focus?.centre = { if (hold != null) centreNow() else center.targetValue }
            focus?.moving = { center.isRunning || zoom.isRunning || hold?.ease?.isRunning == true }
            focus?.let { it.laid++ }
            focus?.project = { ids ->
                val c = heading(); val z = zoom.targetValue
                ids.mapNotNull { id -> latestView.models.firstOrNull { it.id == id && it.pos.x >= 0 }?.let { m -> ((m.atX - c.x) * base * z + vw / 2) to ((m.atY - c.y) * base * z + vh / 2) } }
            }
            focus?.spot = { p -> val c = heading(); val z = zoom.targetValue; ((p.x + 0.5f - c.x) * base * z + vw / 2) to ((p.y + 0.5f - c.y) * base * z + vh / 2) }
            // APP-96: the table point under a window point (a model dragged in from the deployment row), where the map shows it now
            focus?.toTable = { w ->
                paneAt[0]?.takeIf { it.isAttached }?.let { pc ->
                    val o = pc.windowToLocal(w); val cp = base * zoom.value
                    centreNow().let { at -> Offset((o.x - (vw / 2 - at.x * cp)) / cp, (o.y - (vh / 2 - at.y * cp)) / cp) }
                        .takeIf { it.x >= 0f && it.y >= 0f && it.x < board.width && it.y < board.height }
                }
            }
        }

        // APP-237: the camera locked on a model; before every other framing, which then only zooms, or takes a camera just let go
        val on = lock?.let { id -> view.models.firstOrNull { it.id == id && it.pos.x >= 0 } }
        val walk = fx?.takeIf { on != null && it.motion.actor == on.id && tc.engine.play.CameraDirector.follows(it) }
        LaunchedEffect(on?.id, on?.atX, on?.atY, walk?.id, if (on == null) null else insets, vw, vh) {
            if (on == null) {
                if (hold == null) return@LaunchedEffect
                letGo()
                val back = clamp(center.value, zoom.value)
                if (back != center.value) center.animateTo(back, tween(tc.engine.play.CameraDirector.LOCK_MS))
                return@LaunchedEffect
            }
            val was = hold; val at = Offset(on.atX, on.atY); val fresh = was?.id != on.id
            val going = walk?.takeIf { tc.engine.play.FxTiming.resume(it.ms, fxStart?.let { s -> uptimeMillis() - s } ?: 0L) != null }
            if (!fresh && going == null && was?.at == at && was.bands == insets) return@LaunchedEffect
            val h = Hold(on.id, at, insets, centreNow(), going)
            hold = h; center.stop()
            var z = zoom.value
            if (fresh && z < tc.engine.play.CameraDirector.LOCK_ZOOM) z = zoomOf(tc.engine.play.CameraDirector.forPrompt(on), insets)
            if (going != null) {   // APP-194: not too close to see the ground round a unit that walks
                val free = insets.free(vw.toDouble(), vh.toDouble())
                z = minOf(z, minOf(free.width.toFloat(), free.height.toFloat()) / (2 * tc.engine.play.CameraDirector.AROUND.toFloat() * base)).coerceIn(1f, 4f)
            }
            if (opening[0]) { h.ease.snapTo(1f); zoom.snapTo(z) }
            else {
                // in the pane's own scope: a short action, or a panel that comes in, may start this again before the camera is there
                val ms = if (going != null) tc.engine.play.CameraDirector.FOLLOW_MS else tc.engine.play.CameraDirector.LOCK_MS
                scope.launch { h.ease.animateTo(1f, tween(ms)) }
                if (z != zoom.value) scope.launch { zoom.animateTo(z, tween(ms)) }
            }
            opening[0] = false
        }

        // APP-254: a panel that goes takes the room it gave with it
        LaunchedEffect(over) {
            if (hold != null || center.isRunning) return@LaunchedEffect
            val back = clamp(center.value, zoom.value)
            if (back != center.value) center.animateTo(back, tween(tc.engine.play.CameraDirector.LOCK_MS))
        }

        // APP-275: W A S D, as a drag; under a lock they let the camera go first
        LaunchedEffect(vw, vh, over) {
            cam.held.eachFrame { by ->
                focus?.hand()
                if (hold != null) { cam.freed = true; return@eachFrame }
                val z = zoom.value
                center.snapTo(clamp(center.value + by * (vw / (base * z)), z))
            }
        }
        val since = remember { cam.n }
        LaunchedEffect(cam.n) {
            if (cam.n == since && cam.cmd in HAND_CAMERA) return@LaunchedEffect   // meant for the table that showed before this one
            when (cam.cmd) {
                "in" -> moveCam(center.value, zoom.value * 1.35f, 200)
                "out" -> moveCam(center.value, zoom.value / 1.35f, 200)
                "fit", "reset" -> moveCam(Offset(board.width / 2f, board.height / 2f), 1f, 300)   // APP-87: the 2D map starts on the whole field
                "show" -> cam.shot?.let { moveTo(it, bands = latestInsets()) }
                "look" -> cam.shot?.let { sendTo(cam.looking) { moveTo(it, bands = latestInsets()) } }
                "centre" -> if (lock == null) moveCam(centring(cam.at, zoom.value, insets), zoom.value, 300)   // APP-101: the zoom stays
                "pick" -> cam.picked?.let { m ->
                    repeat(2) { androidx.compose.runtime.withFrameNanos { } }   // the unit's stats and the row have been laid out
                    val bands = latestInsets()
                    val z = if (zoom.value < tc.engine.play.CameraDirector.LOCK_ZOOM) zoomOf(tc.engine.play.CameraDirector.forPrompt(m), bands) else zoom.value
                    moveCam(centring(Offset(m.atX, m.atY), z, bands), z, tc.engine.play.CameraDirector.LOCK_MS)
                }
                "focus" -> {
                    val v = latestView
                    val a = v.models.firstOrNull { it.id == v.activeId } ?: return@LaunchedEffect
                    moveTo(tc.engine.play.CameraDirector.forFocus(a, cam.radius))
                }
            }
        }

        // Follow the action: moves centre on the destination, self-targeted skills on the model, attacks on the middle of both.
        LaunchedEffect(fx?.id) {
            val f = fx ?: return@LaunchedEffect
            // a pane that appears late (the 2D/3D switch) jumps to the end framing without a swing; a finished action is not followed
            val f0 = tc.engine.play.FxTiming.resume(f.ms, fxStart?.let { uptimeMillis() - it } ?: 0L) ?: return@LaunchedEffect
            val late = f0 >= tc.engine.play.FxTiming.FOLLOW_UNTIL
            if (!Settings.cameraFollow) return@LaunchedEffect      // Options: the camera does not follow each action
            // APP-237: the camera is on its model already; it goes along with a unit that moves on its own (APP-194), or stays where ⤢ or ⟲ put it
            if (lock != null || cam.freed || tc.engine.play.CameraDirector.follows(f) && latestView.models.any { it.id == f.motion.actor && it.pos.x >= 0 }) { focus?.sent(f.id, Int.MAX_VALUE); return@LaunchedEffect }
            // APP-288: to the models taking part, then to each one that takes an injury as its dice are about to roll, and back
            val began = uptimeMillis(); var job: kotlinx.coroutines.Job? = null
            val stops = tc.engine.play.CameraDirector.stops(f, latestView.rolls)
            for ((i, stop) in stops.withIndex()) {
                if (i > 0) waitUntil { (latestStart ?: began) + stop.from }
                val el = uptimeMillis() - (latestStart ?: began)
                if (el >= f.ms || stops.getOrNull(i + 1)?.let { it.from <= el } == true) continue
                val shot = tc.engine.play.CameraDirector.forStop(stop, f, latestView)
                if (shot == null || i > 0 && (cam.freed || focus?.taken == true || stop.injured == null && inView(shot, latestInsets()))) { focus?.sent(f.id, i); continue }
                job?.cancel()
                job = launch { sendTo(f.id, i) { moveTo(shot, if (late) 0 else shot.ms, latestInsets()) } }
            }
        }

        // Aiming at a target: the camera goes to the middle of the attacker and the target, zoomed so both are on screen.
        LaunchedEffect(armedTarget) {
            if (armedTarget == null || !Settings.cameraFollow) return@LaunchedEffect
            repeat(2) { androidx.compose.runtime.withFrameNanos { } }   // APP-141: the odds bar and the target card have been laid out
            val v = latestView
            val t = v.models.firstOrNull { it.id == armedTarget } ?: return@LaunchedEffect
            val a = v.models.firstOrNull { it.id == v.activeId } ?: return@LaunchedEffect
            moveTo(tc.engine.play.CameraDirector.forAim(a, t), bands = latestInsets())
        }

        // APP-182: choosing a target: the active model and all of them; APP-268: the active one alone once it is picked.
        LaunchedEffect(targets?.frame, targets?.own) {
            val ids = targets?.frame?.takeIf { it.isNotEmpty() } ?: return@LaunchedEffect
            if (!Settings.cameraFollow) return@LaunchedEffect
            repeat(2) { androidx.compose.runtime.withFrameNanos { } }   // the row has been laid out
            val v = latestView
            val a = v.models.firstOrNull { it.id == v.activeId } ?: return@LaunchedEffect
            val shot = if (ids == listOf(a.id)) tc.engine.play.CameraDirector.forPrompt(a) else tc.engine.play.CameraDirector.forTargets(a, v.models.filter { it.id in ids && it.pos.x >= 0 })
            moveTo(shot, bands = latestInsets())
        }

        // Previewing a unit: frame it together with every enemy it could target.
        LaunchedEffect(previewId) {
            val pts = previewFocus ?: return@LaunchedEffect
            if (previewId == null) return@LaunchedEffect
            moveTo(tc.engine.play.CameraDirector.forPreview(pts) ?: return@LaunchedEffect)
        }

        // The terrain is its own layer in map coordinates (one cell = `base` pixels); panning and zooming only move and scale the finished layer on the
        // render thread (graphicsLayer). A recorded layer is still replayed every frame, and a whole 37x37 table is tens of thousands of vector draws,
        // so the ground is kept as a picture instead: `TerrainPictures` paints the tiles into a bitmap away from the UI thread whenever what they show
        // changes (the map, the detail level), and a frame then draws one image and the few marks and areas over it. The picture holds
        // `rasterK` pixels per map pixel; zoomed in further than that it would blur, so there the tiles are drawn as vectors again, only those in view.
        val iconsOn by remember(base) { derivedStateOf { base * zoom.value >= ICON_PX } }
        val worldW = board.width * base; val worldH = board.height * base
        val rasterK = (TERRAIN_MAX_PX / maxOf(worldW, worldH, 1f)).coerceIn(1f, 2f)
        // null while the picture is sharp enough (zoom up to rasterK); zoomed in, the cells in view plus a margin, in steps of 4 cells so that
        // following the camera re-records the tiles only now and then
        val window by remember(base, vw, vh, rasterK, board) {
            derivedStateOf {
                val z = zoom.value
                if (z <= rasterK) null else {
                    val ctr = centreNow()
                    val hx = vw / (2 * base * z) + 1; val hy = vh / (2 * base * z) + 1
                    fun lo(v: Float) = (JMath.floor(v / 4.0).toInt() * 4).coerceAtLeast(0)
                    fun hi(v: Float, n: Int) = (kotlin.math.ceil(v / 4.0).toInt() * 4).coerceAtMost(n)
                    CellWindow(lo(ctr.x - hx), hi(ctr.x + hx, board.width), lo(ctr.y - hy), hi(ctr.y + hy, board.height))
                }
            }
        }
        val terrainKey = TerrainKey(board, props, iconsOn, TerrainTiles.now)
        val figureSource = rememberFigureSource()
        LaunchedEffect(Unit) { TerrainTiles.load(figureSource) }
        val pictures = kept ?: remember { TerrainPictures(2) }
        // APP-50: while an action plays or you aim, the terrain's pictures (crates, barrels, rubble), heights and ground tints fade to 35% so the
        // line between the models reads clearly. A second picture of the bare table (no props, no pictures) is drawn under the full one, which is
        // then drawn at [fade]: what both pictures share (open ground, walls, trenches, objectives) does not change. Painted the first time it is
        // wanted and kept. Nothing to fade (zoomed out with the properties off) draws as before.
        val playing by remember(fx, fxStart) { derivedStateOf { fx != null && clock.at(fx, fxStart) < 1f } }
        val busy = Settings.seeThrough != 0 && (playing || armedTarget != null || aimedCell != null)
        val fade = remember { Animatable(1f) }
        LaunchedEffect(busy) { fade.animateTo(if (busy) FADED else 1f, tween(if (busy) 200 else 300)) }
        val plainKey = terrainKey.copy(props = false, icons = false)
        // on the web's one thread all three are painted once, before they are wanted: as shown, as while a move is planned (or not), and bare
        val wanted = if (ONE_THREAD) listOfNotNull(terrainKey, terrainKey.copy(props = !props), plainKey.takeIf { Settings.seeThrough != 0 }).distinct()
            else listOfNotNull(terrainKey, plainKey.takeIf { busy || pictures.all.any { p -> p.key.let { !it.props && !it.icons } } }).distinct()
        val ready = groundReady
        LaunchedEffect(wanted, rasterK, base, ready) { if (ready) pictures.paint(wanted, base * rasterK, density) }
        val shown = remember(terrainKey, pictures.all) { pictures.nearest(terrainKey)?.bitmap }
        val bare = remember(plainKey, pictures.all) { pictures.of(plainKey)?.bitmap }
        // APP-239: on the web the picture is drawn zoomed in too while anything moves, and the sharp tiles once it rests
        var sharp by remember { mutableStateOf(!ONE_THREAD) }
        if (ONE_THREAD) LaunchedEffect(Unit) {
            snapshotFlow { listOf(centreNow(), zoom.value, fade.value, playing) }.collectLatest { now -> sharp = false; if (now.last() == false) { kotlinx.coroutines.delay(REST_MS); sharp = true } }
        }
        // the cover marks of models the action or the aim is not about are hidden meanwhile
        val focusIds = if (busy) tc.engine.play.FocusSet.of(view, board, fx.takeIf { playing }, armedTarget, aimedCell).ids else null
        val coverShown = if (focusIds == null) cover else cover.filterKeys { it in focusIds }
        val onTable = Modifier
            .layout { m, _ -> val pl = m.measure(Constraints.fixed(worldW.roundToInt(), worldH.roundToInt())); layout(0, 0) { pl.place(0, 0) } }
            .graphicsLayer {
                transformOrigin = TransformOrigin(0f, 0f)
                val z = zoom.value; val ctr = centreNow()
                scaleX = z; scaleY = z
                translationX = vw / 2 - ctr.x * base * z; translationY = vh / 2 - ctr.y * base * z
            }
        Canvas(onTable) {
            val a = fade.value
            val fading = a < 1f && plainKey != terrainKey
            val w = if (sharp) window else null
            if (w == null && shown != null) {
                val dst = androidx.compose.ui.unit.IntSize(worldW.roundToInt(), worldH.roundToInt())
                val under = bare?.takeIf { fading }
                if (under != null) drawImage(under, dstSize = dst, filterQuality = androidx.compose.ui.graphics.FilterQuality.Medium)
                drawImage(shown, dstSize = dst, alpha = if (under != null) a else 1f, filterQuality = androidx.compose.ui.graphics.FilterQuality.Medium)
            } else if (w != null || !ONE_THREAD) {
                // zoomed in, or the first picture is still being painted: draw the tiles directly (for the first frames only, when zoomed out)
                val xs = w?.xs ?: (0 until board.width); val ys = w?.ys ?: (0 until board.height)
                if (fading) {
                    drawGround(board, base, paint, false, false, xs, ys)
                    val r = androidx.compose.ui.geometry.Rect(xs.first * base, ys.first * base, (xs.last + 1) * base, (ys.last + 1) * base)
                    drawIntoCanvas { it.saveLayer(r, androidx.compose.ui.graphics.Paint().apply { alpha = a }) }
                    drawGround(board, base, paint, iconsOn, props, xs, ys)
                    drawIntoCanvas { it.restore() }
                } else drawGround(board, base, paint, iconsOn, props, xs, ys)
            }
        }
        val veil = remember(board, cut, base) { if (cut.none) null else CutShape(board, cut, base) }   // APP-246
        // the areas and marks over the ground, a layer of their own: a fade or the camera does not draw them again
        Canvas(onTable) {
            val w = window
            drawOver(board, view, overlays, base, paint, iconsOn, props, w?.xs ?: (0 until board.width), w?.ys ?: (0 until board.height), cut, if (board.decks.isEmpty() || plainKey == terrainKey) 1f else fade.value, veil)
        }
        // MOVE-14: the range and the ring round the last ghost as shapes in map pixels, made again only when they change
        val rangeShapes = remember(range?.areas, base) { range?.areas?.map { it to rangePath(tc.engine.play.RangeShape.on(it.loops, 0), base) }.orEmpty() }
        // MOVE-17: the parts of the range on the decks, and the decks themselves
        val deckRanges = remember(range?.areas, base) { range?.areas?.map { a -> tc.engine.play.RangeShape.on(a.loops, 1).takeIf { it.isNotEmpty() }?.let { rangePath(it, base) } }.orEmpty() }
        val decks = remember(board, cut, base) { deckShape(board, base, cut) }
        // APP-205: the height of each level showing, always
        val decksShown = remember(board, cut) { board.decks.keys.filterTo(HashSet()) { cut.deckShown(board, it) } }
        val levelTags = remember(board, decksShown) { LevelTags(LevelLabels.levels(board, cut)) }
        val bases = remember(view.models) { baseSpots(view.models) }
        val over = remember(view.models, view.activeId, board, cut) { if (board.decks.isEmpty()) emptySet() else overAnother(board, view.models, cut, view.activeId) }
        val ringShape = remember(path?.path?.ring, base) { path?.path?.ring?.takeIf { it.isNotEmpty() }?.let { rangePath(it, base) } }
        // Tokens, the route and the effects on top; this layer takes the touches.
        // APP-119: what the pointer last rested on, so a hover is told only when it changes
        val hovered = remember(board) { arrayOfNulls<Pair<Pos, Int?>>(1) }
        Canvas(
            Modifier.fillMaxSize()
                .onGloballyPositioned { paneAt[0] = it }
                .mouseCamera(
                    board,
                    onZoom = { f, o ->
                        focus?.hand()
                        scope.launch {
                            if (hold != null) { zoom.snapTo((zoom.value * f).coerceIn(1f, 4f)); return@launch }   // APP-237: about the model
                            // the table point under the pointer stays under it
                            val was = zoom.value; val z = (was * f).coerceIn(1f, 4f)
                            val at = Offset(center.value.x + (o.x - vw / 2) / (base * was), center.value.y + (o.y - vh / 2) / (base * was))
                            zoom.snapTo(z)
                            center.snapTo(clamp(Offset(at.x - (o.x - vw / 2) / (base * z), at.y - (o.y - vh / 2) / (base * z)), z))
                        }
                    },
                    onPan = { d -> focus?.hand(); if (hold != null) cam.freed = true else scope.launch { val z = zoom.value; center.snapTo(clamp(Offset(center.value.x - d.x / (base * z), center.value.y - d.y / (base * z)), z)) } },
                    onHover = { o ->
                        val hit = o?.let { p ->
                            val cp = base * zoom.value
                            val at = centreNow()
                            val wx = (p.x - (vw / 2 - at.x * cp)) / cp; val wy = (p.y - (vh / 2 - at.y * cp)) / cp
                            val on = modelUnder(board, latestView.models, wx, wy, latestCut)
                            val cell = on?.pos ?: shownCell(board, wx, wy, latestCut)
                            if (board.inBounds(cell)) Triple(cell, on?.id, Offset(wx, wy)) else null
                        }
                        val now = hit?.let { it.first to it.second }
                        if (now != hovered[0]) { hovered[0] = now; latestHover(hit?.first, hit?.second, hit?.third ?: Offset.Zero) }
                    },
                )
                .pointerInput(board, vw, vh) {
                    // a tap on a model's base picks the model, even where the base spills over a neighbouring cell
                    fun pick(o: Offset): Triple<Pos, Int?, Offset> {
                        val cp = base * zoom.value
                        val at = centreNow()
                        val wx = (o.x - (vw / 2 - at.x * cp)) / cp; val wy = (o.y - (vh / 2 - at.y * cp)) / cp
                        val onBase = modelUnder(board, latestView.models, wx, wy, latestCut)
                        return Triple(onBase?.pos ?: shownCell(board, wx, wy, latestCut), onBase?.id, Offset(wx, wy))
                    }
                    detectTapGestures(
                        onLongPress = { o -> val (p, id) = pick(o); if (board.inBounds(p)) latestLong(p, id) },
                        onTap = { o -> val (p, id, at) = pick(o); if (board.inBounds(p)) latestTap(p, id, at) },
                    )
                }
                .pointerInput(board, vw, vh) {
                    detectTransformGestures { _, pan, gz, _ ->
                        if (hold == null || gz != 1f) focus?.hand()
                        scope.launch {
                            val z = (zoom.value * gz).coerceIn(1f, 4f)
                            if (hold == null || gz != 1f) zoom.snapTo(z)
                            if (hold == null) center.snapTo(clamp(Offset(center.value.x - pan.x / (base * z), center.value.y - pan.y / (base * z)), z))
                        }
                    }
                }
                .pointerInput(board, vw, vh) {
                    dragGhost({ latestDrag }, { o ->
                        val cp = base * zoom.value
                        centreNow().let { at -> Offset((o.x - (vw / 2 - at.x * cp)) / cp, (o.y - (vh / 2 - at.y * cp)) / cp) }
                    }) { id, q -> latestView.models.firstOrNull { it.id == id }?.let { m -> onBase(m, q.x, q.y) } == true }
                },
        ) {
            val z = zoom.value; val ctr = centreNow()
            val tx = size.width / 2 - ctr.x * base * z; val ty = size.height / 2 - ctr.y * base * z
            val onScreen = { _: ReachRing, x: Float, y: Float -> Offset(tx + x * base * z, ty + y * base * z) }
            range?.rings?.let { drawReachRings(it, onScreen) }   // APP-189
            val t = clock.at(fx, fxStart)
            val still = fx == null || t >= 1f
            withTransform({ translate(tx, ty); scale(z, z, Offset.Zero) }) {
                for (q in view.smoke) drawSmokeQuarter(q, base)   // RULES-22
                for (k in gasClouds(view)) drawGas(k, base)   // SCENARIOS-28
                for ((i, s) in rangeShapes.withIndex()) { val (a, shape) = s; drawRangeOnLevels(a, shape, deckRanges.getOrNull(i), decks, veil?.ground, base) }
                if (still && auras.isNotEmpty()) drawAuraRings(auras, base)   // APP-169: hidden while an action plays, as the cover marks are
                range?.let { drawRangeMarks(it, base) }
                range?.aim?.let { drawAimLine(it, base) }
                if (area != null && still) { drawMissRing(area, base); drawAreaGround(area, base) }
            }
            levelTags.draw(this, Offset(tx, ty), base * z, bases, path, carried = path?.path?.held != null || drag?.ghost != null)
            withTransform({ translate(tx, ty); scale(z, z, Offset.Zero) }) {
                drawTokens(view, board, base, paint, pulseState.floatValue, attackable, armedTarget, fx, tc.engine.play.FxTiming.actionT(t, fx?.startAt ?: 0f), previewId, coverShown, pops, popNow, shotEnd, filled = filled, landing = landing, faint = if (still) over else emptySet(), targets = targets,
                    hits = if (area != null && still) area.hits.mapTo(HashSet()) { it.id } else emptySet(), sight = sightTag(view, board, armedTarget, range))
                if (board.decks.isNotEmpty() && still) for (m in view.models) if (m.alive && otherLevel(board, m, cut)) otherLevelMark(m, base)   // MOVE-17
                if (area != null && still) drawAreaMarks(area, view, base)
                if (route != null && still) {
                    drawRoute(route, base, paint)
                    if (route.ghost != null && route.model != null) ghostToken(route.model, route.ghost.inches() * base, base, paint, false)
                    contactMarks(route.contacts, base, 4.dp.toPx() / z)
                }
                path?.let { drawGhostPath(it, ringShape, base, paint, 4.dp.toPx() / z) }
                drag?.ghost?.let { g -> drawGhost(g, if (drag.startOk != null) null else view.models.firstOrNull { it.id == drag.from }, base, if (place?.lost == true) P.crimson else P.gold) }
                if (drag?.ghost != null && drag.startOk == null) contactMarks(touching, base, 4.dp.toPx() / z)
                place?.let { ghostToken(it.model, Offset(it.at.x, it.at.y) * base, base, paint, it.lost) }
                if (drag?.held == true && drag.ghost == null) view.models.firstOrNull { it.id == drag.from }?.let { drawHeld(it, base) }
                // APP-96: a ✔ at the top right of each model placed in this deployment
                for (m in view.models) if (m.id in marks && m.pos.x >= 0) {
                    val r = m.baseMm / 50.8f
                    placedMark(Offset((m.atX + r * 0.75f) * base, (m.atY - r * 0.75f) * base), base * 0.24f)
                }
            }
            path?.let { d ->
                fun at(o: Offset) = Offset(tx + o.x * base * z, ty + o.y * base * z)
                drawPathLabels(d, paint, ::at) { o -> at(o - Offset(0f, d.model.baseMm / 50.8f)) }
            }
            range?.aim?.let { l -> rulerLabel(l.label, Offset(tx + (l.ax + l.bx).toFloat() / 2 * base * z, ty + (l.ay + l.by).toFloat() / 2 * base * z), paint, if (l.long) P.amber else Color(0xE8, 0xDF, 0xC8)) }
            range?.rings?.takeIf { it.isNotEmpty() }?.let { drawReachLabels(it, insets.free(size.width.toDouble(), size.height.toDouble()).toRect(), paint, onScreen) }
            // APP-190: the measuring tape, over everything
            range?.tape?.let { t -> val a = Offset(tx + t.from.x * base * z, ty + t.from.y * base * z); val b = Offset(tx + t.to.x * base * z, ty + t.to.y * base * z); drawTape(a, b); drawTapeLabel(t, a, b, paint) }
            drag?.ghost?.takeIf { drag.startOk == null }?.let { g -> rulerLabel(dragRuler(board, g, view.models.firstOrNull { it.id == drag.from }), Offset(tx + g.x * base * z, ty + (g.y - g.radius) * base * z) , paint) }
        }
    }
}

@Composable
internal fun MapButton(label: String, active: Boolean = false, enabled: Boolean = true, scale: Float = 1f, onClick: () -> Unit) {
    val shape = RoundedCornerShape(4.dp)
    Box(
        Modifier.height(28.dp * scale).widthIn(min = 30.dp * scale).clip(shape).background(P.iron.copy(alpha = 0.9f), shape)
            .border(1.dp, if (active) P.brass else P.hair, shape).hand(enabled).clickable(enabled = enabled, onClick = onClick).padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = if (!enabled) P.muted else if (active) P.brass else P.bone, fontWeight = FontWeight.Bold, fontSize = (if (label.length > 1) 10f else 14f).times(scale).sp) }
}

/** Whether the table point (x, y), inches, lies on the base of `m` (with a little room for a finger). */
internal fun onBase(m: ModelView, x: Float, y: Float): Boolean {
    val r = m.baseMm / 50.8f + 0.2f
    return (m.atX - x) * (m.atX - x) + (m.atY - y) * (m.atY - y) <= r * r
}

/** The ghost base being dragged (cell units `c` pixels each, inside the map's transform), with a tape from the model to it. */
private fun DrawScope.drawGhost(g: DragSnap, from: ModelView?, c: Float, ink: Color = P.gold) {
    val at = Offset(g.x * c, g.y * c); val r = g.radius * c
    if (from != null) drawLine(P.gold.copy(alpha = 0.8f), Offset(from.atX * c, from.atY * c), at, 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f)))
    for ((a, b) in g.ladders) ladderMark(Offset((a.x + b.x + 1) * c / 2, (a.y + b.y + 1) * c / 2), c * 0.3f)
    drawCircle(ink.copy(alpha = 0.28f), r, at)
    drawCircle(ink, r, at, style = Stroke(2.dp.toPx()))
}

/** A model picked up with a tap (lift-to-move): a dashed gold ring round its base until it is put down. */
private fun DrawScope.drawHeld(m: ModelView, c: Float) {
    drawCircle(P.gold, (m.baseMm / 50.8f + 0.15f) * c, Offset(m.atX * c, m.atY * c), style = Stroke(2.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(7f, 5f))))
}

/** The ruler's text ("5.6 of 8") on a dark tag, centred above `at` (screen pixels). */
internal fun DrawScope.rulerLabel(text: String, at: Offset, paint: TextPen, ink: Color = Color(0xE8, 0xDF, 0xC8)) {
    val p = rulerPen(paint.bold).apply { color = ink.toArgb() }
    val box = rulerBox(text, at, paint.bold)
    drawRoundRect(Color(0x1C, 0x1A, 0x17, 220), box.topLeft, box.size, CornerRadius(4.dp.toPx()))
    drawPen(p, text, at.x, at.y - 8.dp.toPx())
}

private fun DrawScope.rulerPen(bold: Boolean) = TextPen(bold).apply { textSize = 13.sp.toPx(); fakeBold = true }

/** The dark tag of [rulerLabel]: the one source of its size. */
internal fun DrawScope.rulerBox(text: String, at: Offset, bold: Boolean): androidx.compose.ui.geometry.Rect {
    val p = rulerPen(bold); val half = p.measureText(text) / 2 + 6.dp.toPx(); val y = at.y - 8.dp.toPx()
    return androidx.compose.ui.geometry.Rect(at.x - half, y - p.textSize, at.x + half, y + 5.dp.toPx())
}
