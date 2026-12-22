package tc.app

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import tc.engine.i18n.Tr
import tc.engine.play.TableCamera
import tc.engine.play.CameraDirector
import tc.engine.play.Projectiles
import tc.engine.play.FxPose
import tc.engine.play.FxTiming
import tc.engine.sim.Status
import tc.engine.play.Shot
import tc.engine.play.Fx
import tc.engine.sim.Motion
import tc.engine.play.EffectPops
import tc.engine.play.TableSprites
import tc.engine.play.V3
import tc.engine.play.ViewState
import tc.engine.play.ModelView
import tc.engine.sim.Board
import tc.engine.sim.Deployment
import tc.engine.sim.Geometry
import tc.engine.sim.Pos
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** APP-118: whether this platform has the 3D table (Filament on Android; not yet on the web, APP-120). */
internal expect val TABLE_3D: Boolean

/** The HD-2D table (HdBoard.kt on Android); shown only where [TABLE_3D]. */
@Composable
internal expect fun HdBoardPane(
    board: Board, view: ViewState, overlays: Map<Pos, Overlay>, attackable: Set<Int>, armedTarget: Int?, cam: CameraCtl,
    modifier: Modifier, onTap: (Pos, Int?, Offset) -> Unit, route: RouteDraw? = null,
    /** APP-119: the mouse rests over a cell (and maybe a model); all null when it leaves the table. */
    onHover: (Pos?, Int?, Offset) -> Unit = { _, _, _ -> },
    /** Dragging the active model's ghost base (null: no drag). */
    drag: DragCtl? = null,
    /** Cover markers by model id (APP-23): true 🛡 in cover from the threat, false 👁 seen in the open. */
    cover: Map<Int, Boolean> = emptyMap(),
    /** The action playing and when it started (APP-18): the camera follows it (APP-32). */
    fx: Fx? = null, fxStart: Long? = null,
    /** The unit being previewed and what to frame with it (APP-32). */
    previewId: Int? = null, previewFocus: List<Pos>? = null,
    /** The opponent's action in words while it plays, as on the 2D map (APP-30 A4). */
    caption: String? = null,
    /** APP-13 phase 4: the Eye view from the active model's eyes (null: the table camera), turned by a drag; a tap aims at the cell under it. */
    eye: tc.engine.play.EyeCamera? = null, onEyeTurn: (tc.engine.play.EyeCamera) -> Unit = {}, onEyeAim: (Pos) -> Unit = {}, eyeAimed: Pos? = null, eyeRange: Int? = null,
    /** APP-102: choosing a Shoot ACTION's target in the Eye view: the models it can take (null: none to pick), and a tap on an enemy's picture.
     *  APP-166: with [eyeGround] (a point is aimed), a tap that picks no picture aims at the ground instead. */
    eyeTargets: Set<Int>? = null, onEyeTarget: (Int) -> Unit = {}, eyeGround: Boolean = false,
    /** APP-95: you are placing your models: the first time, the view starts from behind your Deployment Zone, which is on the table's left when [ownLeft]. */
    deploying: Boolean = false, ownLeft: () -> Boolean = { true },
    /** APP-13 phase 5: a shot at a point to follow with the camera (null: none); [onFlightDone] when it has landed or was skipped. */
    flight: tc.engine.sim.ShotFlight? = null, onFlightDone: () -> Unit = {},
    /** APP-99: the [fx] is a long shot the camera follows: first close on the shooter, then along with the projectile. */
    followFx: Boolean = false,
    /** APP-49: the bands the HUD covers; framings keep the models in the rest of the view. */
    insets: tc.engine.play.ViewInsets = tc.engine.play.ViewInsets.NONE,
    /** APP-141: the bands of the HUD pieces that show now, read when an action starts or a target is picked. */
    insetsNow: () -> tc.engine.play.ViewInsets = { insets },
    /** APP-49: where models stand on screen, for the roll strip's placement. */
    focus: FocusCtl? = null,
    /** APP-53: a long press on a model or cell opens a model sheet; [onCaption]: a tap on the opponent's caption. */
    onLong: (Pos, Int?) -> Unit = { _, _ -> }, onCaption: (() -> Unit)? = null,
    /** APP-74: lets the HUD learn where the caption is, so the roll strip keeps off it. */
    captionModifier: Modifier = Modifier,
    /** APP-50: the cell a point ACTION aims at (null: none); with the action playing, the aim and the preview it says what terrain turns see-through. */
    aimedCell: Pos? = null,
    /** APP-43: the status effect pops to play over the models. */
    pops: EffectPops? = null,
    /** APP-127: the models whose base disc is filled in their side's colour (they can still activate), drawn in the 3D scene. */
    filled: Set<Int> = emptySet(),
    /** MOVE-14: the range of the active model, and the path of ghosts being laid. */
    range: RangeDraw? = null, path: PathDraw? = null,
    /** APP-96: the models that show a ✔ over them (placed in this deployment). */
    marks: Set<Int> = emptySet(),
    /** APP-169: the aura rings to draw on the ground (empty: none). */
    auras: List<AuraRing> = emptyList(),
    /** MOVE-17: the level showing on a table with decks: 1 the decks, 0 the ground under them (the decks are left out). */
    level: Int = 1,
    /** APP-168: the BLAST being aimed (null: none): its ball, cut by terrain, and the marks on the models it would hit. */
    blast: AreaDraw? = null,
)
