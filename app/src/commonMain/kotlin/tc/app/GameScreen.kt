package tc.app

import androidx.compose.foundation.focusable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import tc.engine.i18n.Tr
import tc.engine.play.CameraFocus
import tc.engine.play.EndNote
import tc.engine.play.Fx
import tc.engine.play.HeightCut
import tc.engine.play.Ask
import tc.engine.play.GameDriver
import tc.engine.play.InteractiveSession
import tc.engine.play.Preview
import tc.engine.play.Prompt
import tc.engine.play.TargetEntry
import tc.engine.play.TargetKind
import tc.engine.play.TargetWay
import tc.engine.play.Targeting
import tc.engine.play.ViewState
import tc.engine.sim.Action
import tc.engine.sim.ModelState
import tc.engine.sim.paysInBlood
import tc.engine.sim.Pos
import tc.engine.sim.smokeHides

private class Snap(val prompt: Prompt, val view: ViewState, val n: Int)

/** An action's animation and when it started (APP-18): it is consumed when it ends, so nothing can replay it, and a board that appears
 *  while it plays resumes it ([tc.engine.play.FxTiming]). */
private class FxPlay(val fx: Fx, val startedAt: Long)

/** Whether the base of a model lies over a cell (a larger base also covers its neighbours). */
private fun covers(m: tc.engine.play.ModelView, p: Pos): Boolean =
    m.pos == p || (m.alive && m.pos.x >= 0 && m.pos.up == p.up && tc.engine.sim.Sizes.covers(m.baseMm, p.x - m.pos.x, p.y - m.pos.y))

/** APP-186: how far round the selected model's place on screen the stat panel keeps clear, dp. */
private const val STAT_CLEAR = 28.0
/** APP-216: how long the Eye view rests on a spot before the game is asked whether it can be shot. */
private const val CROSS_REST_MS = 150L

/** Which of `models` a tap on cell `p` means (SIM-27: two small bases may share a cell). With a model under the finger (`id`), that one or none; else the one standing in the cell nearest its centre, else one whose base covers it. */
internal fun tapped(models: List<tc.engine.play.ModelView>, p: Pos, id: Int?): tc.engine.play.ModelView? =
    if (id != null) models.firstOrNull { it.id == id }
    else models.filter { it.pos == p }.minByOrNull { (it.atX - p.x - 0.5f) * (it.atX - p.x - 0.5f) + (it.atY - p.y - 0.5f) * (it.atY - p.y - 0.5f) }
        ?: models.firstOrNull { covers(it, p) }

/** APP-99: whether Options > Follow the shot ([setting]: 2 always, 1 from the Eye view, 0 off) follows a long shot of yours ([mine]) or the opponent's. */
internal fun followsLong(setting: Int, mine: Boolean, fromEye: Boolean): Boolean = setting == 2 || (setting == 1 && mine && fromEye)

/** APP-102: whether the target of a Shoot ACTION is being chosen: one is [armed]. */
internal fun aimsShot(armed: Action?, shoots: List<tc.engine.play.Option>): Boolean = armed != null && shoots.any { it.action == armed }

/**
 * APP-165: the casts of the spell being aimed ([castSpell], or the [armed] cast's) that make an attack at a model (Burning Inferno or Light of
 * Samael cast at a target): they have a model target and the odds of an attack. Empty for any other spell, so the Eye view is offered only for these.
 */
internal fun rangedCasts(castSpell: String?, armed: Action?, casts: List<tc.engine.play.CastView>): List<tc.engine.play.CastView> {
    val sp = castSpell ?: (armed as? Action.Cast)?.spell ?: return emptyList()
    return casts.filter { it.action.spell == sp && it.action.targetId >= 0 && it.stats != null }
}

/** APP-165: the cast of [spell] at model [id] a tap in the Eye view arms: the [armed] one when it is at that model already, else the cheapest. */
internal fun eyeCast(id: Int, armed: Action?, spell: List<tc.engine.play.CastView>): tc.engine.play.CastView? {
    val at = spell.filter { it.action.targetId == id }
    return at.firstOrNull { it.action == armed } ?: at.minByOrNull { it.cost }
}

/** APP-102: the shot that takes model [id] as its target: with the [armed] shot's weapon when that can, else the first one listed; null when none can. */
internal fun eyeOption(id: Int, armed: Action?, shoots: List<tc.engine.play.Option>): tc.engine.play.Option? {
    val weapon = shoots.firstOrNull { it.action == armed }?.weapon
    val at = shoots.filter { it.targetId == id }
    return at.firstOrNull { it.weapon == weapon } ?: at.firstOrNull()
}

/**
 * APP-166: the action a tap on model [id] arms while [aim] is aimed at a point (Rulebook p.24: a BLAST is aimed at a model or at a point): the same
 * weapon's shot at it, or Burning Inferno cast at it with the Sin Markers nearest [sin]. Null when [id] is not one of [enemies], when the weapon
 * cannot take it (range, sight), and always for Rend the World, which is aimed along a line.
 */
internal fun pointToTarget(id: Int, aim: tc.engine.play.PointAction, sin: Int, enemies: Set<Int>, shoots: List<tc.engine.play.Option>,
    casts: List<tc.engine.play.CastView>): Action? {
    if (aim.rend || id !in enemies) return null
    if (aim.id == "burning-inferno") return casts.filter { it.action.spell == aim.id && it.action.targetId == id && it.notSimulated == null }
        .minByOrNull { kotlin.math.abs(it.cost - sin) }?.action
    return shoots.firstOrNull { o -> (o.action as? Action.Shoot)?.let { it.targetId == id && it.weaponId == aim.id && it.mode == "" } == true }?.action
}

/** APP-102, APP-165: of the targets [ids] (a shot's or a ranged spell's), the one nearest the active model, which the Eye view first looks at when none is armed. */
internal fun nearestOf(ids: List<Int>, view: ViewState): Int? {
    val a = view.activeId?.let { view.model(it) } ?: return null
    return ids.mapNotNull { view.model(it) }.minByOrNull { kotlin.math.hypot(it.atX - a.atX, it.atY - a.atY) }?.id
}

/**
 * APP-101: whether the camera centres on the model a tap picked ([id], null for a tap on the ground): not while an attack, charge or spell is being
 * aimed ([aiming]) and the model is one of its [targets], nor when the tap has just armed an attack ([armed]): the aim has its own framing.
 */
internal fun centresOn(id: Int?, aiming: Boolean, targets: Set<Int>, armed: Boolean): Boolean = id != null && !armed && !(aiming && id in targets)

/**
 * APP-237: the model the camera stays on, null for none. While an action plays ([fx]): the one it activates or that walks on its own, yours or the
 * opponent's; else the unit you preview while picking one. In the wait between two actions it stays on the one it [was] on. Once your unit is activated
 * the camera is free while you choose (a route, a target, a point), so you can look round the table (Christian, 2026-12-25).
 */
internal fun lockOn(fx: Fx?, prompt: Prompt, previewId: Int?, was: Int?): Int? = when {
    fx != null -> fx.motion.actor.takeIf { fx.motion is tc.engine.sim.Motion.Activate || tc.engine.play.CameraDirector.follows(fx) }
    prompt is Prompt.PickModel -> previewId?.takeIf { id -> prompt.candidates.any { it.id == id } }
    prompt === Prompt.Watching -> was
    else -> null
}

@Composable
/**
 * [onSwap] hands over a new session of the same match: the game rolled back one model action, or started again. APP-161: [keep] is what the match's next
 * screen takes over from this one; [onBusy] is told when an action or its dice start to play here, and when they have ended.
 */
fun GameScreen(s: GameDriver, onExit: () -> Unit, onSwap: (GameDriver) -> Unit = {}, keep: ScreenKeep = remember { ScreenKeep() }, onBusy: (Boolean) -> Unit = {}) {
    val platform = LocalPlatform.current
    DisposableEffect(Unit) {
        // Landscape and full screen unless the options say otherwise: the board gets every pixel it can.
        val release = platform.holdForMatch(Settings.landscape, Settings.immersive, Settings.keepAwake)
        onDispose { release() }
    }
    var snap by remember { mutableStateOf(Snap(s.prompt, s.view, 0)) }
    // The action animation playing now (null: none). While it plays the 2D/3D switch is locked (APP-18).
    var play by remember { mutableStateOf<FxPlay?>(null) }
    // Why the last Activation ended (the engine's reason): shown over the map while the game waits, then for a moment more.
    var endNote by remember { mutableStateOf<EndNote?>(null) }
    // APP-253: the roll with no animation the camera is on its way to; its dice come once it is there
    var look by remember { mutableStateOf<tc.engine.play.RollLook?>(null) }
    var looseDice by remember { mutableStateOf(0) }   // how many such rolls have been shown
    // APP-239: the timings of a match played elsewhere (a game on this device clocks its own answers, APP-39)
    val clock = remember(s) { if (s.local == null) AnswerClock { TableTrial.answered() } else null }
    DisposableEffect(s) {
        // a new session (undo, restart) replaces the old one: show its state, not the old prompt
        snap = Snap(s.prompt, s.view, snap.n + 1); play = null; endNote = null; look = null
        s.setEndPause(Settings.endPauseMs)
        clock?.asked(uptimeMillis(), s.prompt)
        val listener: (Prompt) -> Unit = { p -> clock?.asked(uptimeMillis(), p); postToUi { snap = Snap(p, s.view, snap.n + 1); look = null } }
        // Each move or attack: show the new state and play its animation; the game thread waits for it.
        val fxListener: (tc.engine.play.Fx, Prompt, ViewState) -> Unit = { f, p, v -> clock?.news(uptimeMillis(), f.motion::class.simpleName.orEmpty()); postToUi { snap = Snap(p, v, snap.n + 1); play = FxPlay(f, uptimeMillis()); endNote = null; look = null } }
        // APP-73: a Success Roll with no animation (a failed Dash): its dice roll while the game thread waits for them
        val diceListener: (ViewState) -> Unit = { v -> clock?.news(uptimeMillis(), "dice"); postToUi { snap = Snap(s.prompt, v, snap.n + 1); look = null; looseDice++ } }
        val lookListener: (tc.engine.play.RollLook) -> Unit = { l -> clock?.news(uptimeMillis(), "look"); postToUi { look = l } }
        // An Activation ended: the game thread waits endPauseMs (a tap skips it) before the next one starts.
        val endListener: (tc.engine.play.EndNote, Prompt, ViewState) -> Unit = { n, p, v -> clock?.news(uptimeMillis(), "end"); postToUi { snap = Snap(p, v, snap.n + 1); endNote = n; look = null } }
        s.listener = listener; s.fxListener = fxListener; s.diceListener = diceListener; s.lookListener = lookListener; s.endListener = endListener
        if (s.prompt == Prompt.Starting && !s.running) s.start()
        // APP-121: take off only this screen's own listeners. For a moment two screens can show one session (the Quick match screen turns into
        // the match while the next screen comes in); when the old one went, it took the new one's listeners with it, the screen never saw
        // another prompt and every tap after the first was ignored ("Deploy rest does nothing").
        onDispose {
            if (s.listener === listener) s.listener = null
            if (s.fxListener === fxListener) s.fxListener = null
            if (s.endListener === endListener) s.endListener = null
            if (s.diceListener === diceListener) s.diceListener = null
            if (s.lookListener === lookListener) s.lookListener = null
        }
    }
    // APP-211: a match that is over has nothing to load any more
    val saver = LocalMatchSaver.current
    LaunchedEffect(s, snap.prompt is Prompt.GameOver) { if (snap.prompt is Prompt.GameOver && s.prompt is Prompt.GameOver) saver?.over() else if (s.prompt !is Prompt.Starting) saver?.live() }
    // APP-89: the end of an Activation stays at the bottom until the next action plays, your next Activation starts, or a tap
    LaunchedEffect(snap.prompt is Prompt.PickAction) { if (snap.prompt is Prompt.PickAction) endNote = null }
    // APP-51: each roll's dice clock, fixed when the roll first shows: rolls that go with the animation playing roll in step with it
    val diceClocks = remember(s) { DiceClocks() }
    // APP-244: the sounds of what plays, and of dice that roll with no animation
    val soundScope = rememberCoroutineScope()
    val sounds = remember(s) { SoundRun(soundScope) }
    DisposableEffect(sounds) { onDispose { sounds.stop() } }
    LaunchedEffect(play) { play?.let { p -> sounds.play(p.fx, p.startedAt, snap.view, s.state.board) } }
    LaunchedEffect(snap.n) {
        diceClocks.see(snap.view, play?.fx, play?.startedAt)
        snap.view.rolls.forEach { e -> diceClocks[e]?.let { if (play?.fx?.rollIds?.contains(e.id) == true) sounds.known(it) else sounds.dice(it) } }
    }
    /** APP-73, APP-93: a tap lands the dice rolling now, or ends the pause on their result (APP-253: or the wait for the camera): the animation jumps there. False when its dice are done. */
    fun tapDice(p: FxPlay): Boolean {
        val now = uptimeMillis()
        if (now - p.startedAt >= p.fx.waitMs) return false
        val to = p.fx.skipTo(now - p.startedAt) ?: return false
        diceClocks.move(p.fx.rollIds, now - to)
        play = FxPlay(p.fx, now - to)
        return true
    }
    diceClocks.onTap = { e ->
        val p = play
        if (p != null && e.id in p.fx.rollIds) tapDice(p)
        else diceClocks[e]?.let { c ->
            // a roll with no animation: the game stops waiting for it once its last dice are down
            val now = uptimeMillis()
            tc.engine.play.FxTiming.skipTo(listOf(c.beat), now - c.start)?.let { c.start = now - it }
            if (!c.rolling(now)) s.skipDice()
        }
    }
    /** Lands the dice the action waits for, if any. */
    fun landDice(): Boolean {
        play?.let { if (tapDice(it)) return true }
        if (look != null) { look = null; s.skipDice(); return true }   // APP-253: straight to the dice
        val now = uptimeMillis()
        val c = snap.view.rolls.lastOrNull { it.success || it.open }?.let { diceClocks[it] }?.takeIf { it.rolling(now) } ?: return false
        c.tap(); return true
    }
    // whether the action playing has begun (its dice are done): until then nothing on the map tells how the roll went
    fun diceLeft(p: FxPlay?) = p?.let { it.fx.waitMs - (uptimeMillis() - it.startedAt) } ?: 0L
    var begun by remember(play) { mutableStateOf(diceLeft(play) <= 0) }
    LaunchedEffect(play) { if (!begun) { kotlinx.coroutines.delay(diceLeft(play).coerceAtLeast(0)); begun = true } }
    val acting = play != null
    // APP-88: a Success Roll with no animation (a failed Dash) still rolling: the bar waits for it
    var diceFalling by remember { mutableStateOf(false) }
    LaunchedEffect(snap.n) {
        val now = uptimeMillis()
        val c = snap.view.rolls.lastOrNull { it.success || it.open }?.let { diceClocks[it] }?.takeIf { it.rolling(now) }
        diceFalling = c != null
        // one wait to when its last dice land (a tap that lands them early sends a new snapshot, which restarts this)
        if (c != null) kotlinx.coroutines.delay((c.end() - now).coerceIn(0L, 10_000L))
        diceFalling = false
    }
    val diceRolling = diceFalling || look != null
    LaunchedEffect(acting || diceRolling) { onBusy(acting || diceRolling) }
    // APP-187: your turn starts with a model selected, but the note of how the opponent's Activation ended keeps the action bar's place for a moment, or until a tap
    var noteHold by remember { mutableStateOf(false) }
    LaunchedEffect(noteHold) {
        if (!noteHold) return@LaunchedEffect
        val held = endNote
        kotlinx.coroutines.delay(NOTE_HOLD_MS)
        noteHold = false
        if (endNote === held) endNote = null
    }
    fun skipPause() { s.skipPause(); endNote = null; noteHold = false }
    val prompt = snap.prompt
    // APP-43: arming Black Heart is a tap that takes no snapshot, so its icon is put on the view here; a tick redraws it
    var heartTick by remember { mutableStateOf(0) }
    val view = remember(snap, heartTick) { tc.engine.play.StatusEffects.withBlackHeart(snap.view, s.blackHeartNext) }
    // APP-43 E2: each change of a model's effects pops once; fed every new view (and the attack playing, so a hit model pops at the blow)
    val effectPops = remember(s) { tc.engine.play.EffectPops() }
    remember(view) { effectPops.see(view, play?.fx, play?.startedAt, uptimeMillis()); effectPops.version }

    // APP-244: your turn, and the end of the match, told once each as the prompt comes
    val promptBefore = remember(s) { arrayOf(prompt) }
    LaunchedEffect(prompt) {
        val was = promptBefore[0]; promptBefore[0] = prompt
        when {
            was === prompt || was === Prompt.Starting || was is Prompt.GameOver -> {}
            prompt is Prompt.GameOver -> Sounds.ending(prompt.summary)?.let { Sounds.ui(it) }
            was === Prompt.Watching && prompt !is Prompt.Failed -> Sounds.ui(UiSound.YOUR_TURN)
        }
    }
    // A move waiting for confirmation: the route is drawn on the map and ✔ / ✕ decide.
    var pendingMove by remember { mutableStateOf<PendingMove?>(null) }
    var explainItems by remember { mutableStateOf<List<tc.engine.rules.Explanation>?>(null) }
    var selected by remember { mutableStateOf<ModelState?>(null) }    // unit chosen for deployment
    var gunPicked by remember { mutableStateOf(false) }               // SIM-25: a gun battery, not a model, is the one to deploy next
    var placing by remember { mutableStateOf<Placing?>(null) }       // APP-188: where a model, gun battery or the Altar would stand; the game hears of it at ✔
    var rowDrag by remember { mutableStateOf<Int?>(null) }            // APP-96: the model being carried out of the deployment row
    var rowFinger by remember { mutableStateOf<androidx.compose.ui.geometry.Offset?>(null) }   // APP-96: where that finger is, in the window (null over the row)
    var dashMode by remember { mutableStateOf(false) }
    var retreatMode by remember { mutableStateOf(false) }   // RULES-32: with both open, a drag means a Retreat, not a Move beside the enemies
    var previewId by remember { mutableStateOf<Int?>(null) }          // unit being looked at before activating it
    var tappedPreview by remember { mutableStateOf<Int?>(null) }      // APP-101: the previewed unit, when it was tapped on the map
    var statId by remember { mutableStateOf<Int?>(null) }             // APP-197: the unit in the small panel: `previewId` once selected, else the one tapped
    var armed by remember { mutableStateOf<Action?>(null) }           // the attack card that is locked in
    var castSpell by remember { mutableStateOf<String?>(null) }       // the spell whose targets the player is choosing
    var blessTick by remember { mutableStateOf(0) }                    // APP-139: the ✦ button set Blessing Markers aside (a tap that takes no snapshot)
    var aimed by remember { mutableStateOf<Pair<Prompt, Targeting>?>(null) }   // APP-182: the target being chosen in the tactical HUD, and the prompt it is for
    var refused by remember { mutableStateOf<Pos?>(null) }   // APP-203: the point last tapped while aiming one, seen but not one that can be taken
    var tab by remember { mutableStateOf(0) }
    // APP-28 H1: the tactical HUD (a preview behind Options); APP-139: with no game panel (the Classic layout keeps it)
    val hudLayout = remember { Settings.hudLayout }
    var sheetH by remember { mutableStateOf<androidx.compose.ui.unit.Dp?>(null) }  // APP-185: the model sheet's, as a bottom sheet in portrait (the note goes above it)
    val rowCovered = remember { booleanArrayOf(false) }                            // APP-184: the model sheet stands in the target row's place: Enter does not fire
    val pcNow = remember { booleanArrayOf(false) }                                 // APP-197: the wide PC window, whose list at the left shows a unit's sheet instead of the small panel
    val barCovered = remember { booleanArrayOf(false) }                            // APP-186: the model sheet stands in the pick row's place: a tap on the table only closes it
    val density = androidx.compose.ui.platform.LocalDensity.current
    val focusCtl = remember { FocusCtl().also { keep.focus = it } }        // APP-49: where the board shows the acting models
    val hudRects = remember { HudRects() }        // APP-49: where the HUD pieces are
    var dragging by remember { mutableStateOf(false) }           // APP-214: a finger drags the map
    val pickOrder = remember { arrayOfNulls<Pair<Prompt, List<Int>>>(1) }   // APP-214: the choice and its models, left to right as it opened
    var deedsOpen by remember { mutableStateOf(false) }          // APP-126: the Glorious Deeds table, opened by a tap on the scoreboard
    var rollOn by remember { mutableStateOf(false) }             // APP-131: the roll strip shows at the top centre; the calculation bars start under it
    var menuOpen by remember { mutableStateOf(false) }           // APP-140: the pause screen (Menu, top left): Resume, Options, Rules, Log, Restart, End match
    var rulesOpen by remember { mutableStateOf(false) }          // APP-140: the rules guide over the pause screen
    var optionsOpen by remember { mutableStateOf(false) }        // APP-91: the first screen's Options, over the match
    var sheetId by remember { mutableStateOf<Int?>(null) }       // APP-53: the model whose sheet is open (long-press, rail, ⓘ)
    var historyOpen by remember { mutableStateOf(false) }        // APP-52: the roll history sheet (🎲), all rolls of the match
    var historyModel by remember { mutableStateOf<Int?>(null) }  // APP-52: the model it is filtered on when opened from a model's sheet
    // APP-28 H3: your Activation's choices are the action bar; H4: every other choice opens in the prompt sheet at the bottom (APP-139: Game Over too)
    var promptOpen by remember { mutableStateOf(true) }
    val online = LocalOnline.current
    // APP-140: the game waits (the opponent's next action, the pause after an Activation) while the pause screen is open
    DisposableEffect(s, menuOpen && hudLayout) { s.paused = menuOpen && hudLayout && online == null; onDispose { s.paused = false } }
    LaunchedEffect(hudLayout, prompt) { if (hudLayout) promptOpen = true }
    // APP-253: an action, or a roll without one, closes what lies open over the table before it plays. A question to answer, the pause screen and the roll
    // strip stay, and so does the unit's sheet in the list of the wide PC window, which covers nothing.
    val stripFrom = remember { longArrayOf(0L) }   // when the roll strip may come: with no camera to wait for, once a panel has slid away
    fun closePanels() {
        if (statId != null || sheetId != null && !pcNow[0] || historyOpen || deedsOpen || explainItems != null) stripFrom[0] = uptimeMillis() + SLIDE_MS
        statId = null; if (!pcNow[0]) sheetId = null
        historyOpen = false; deedsOpen = false; explainItems = null
    }
    LaunchedEffect(play?.fx?.id) { if (play != null) closePanels() }
    LaunchedEffect(look) { if (look != null) closePanels() }
    LaunchedEffect(looseDice) { if (looseDice > 0) closePanels() }
    // the camera switched on or off in Options, over the match
    val leadSet = remember(s) { intArrayOf(Settings.leadMs) }
    LaunchedEffect(s, optionsOpen) { if (!optionsOpen && leadSet[0] != Settings.leadMs) { leadSet[0] = Settings.leadMs; s.setLead(Settings.leadMs) } }
    // APP-121: a game stopped by an error is kept as the last crash too, so Options > About can still copy it after the match is left
    LaunchedEffect(prompt) { (prompt as? Prompt.Failed)?.let { platform.saveCrash("game", it.details) } }
    var lastDashFor by remember { mutableStateOf<Int?>(null) }              // a Dash step was just taken by this unit: its next step is a Dash too
    var queued by remember { mutableStateOf<Pair<tc.engine.sim.Pt, Boolean>?>(null) }   // a point tapped while previewing (and whether it is a Dash): the first ghost goes there once the unit is activated
    // MOVE-14: lays and changes the path of ghosts; the path itself is `pendingMove.path`, shared by the 2D map and the 3D table
    val ghosts = remember(s) { PathLayer(s) }
    var grabbed by remember { mutableStateOf<Int?>(null) }                    // the ghost the finger carries (null: the model itself)
    var tapNote by remember { mutableStateOf("") }
    /** A tap turned down, and why. */
    fun refuse(why: String) { tapNote = why; Sounds.ui(UiSound.REFUSE) }
    var legend by remember { mutableStateOf(false) }
    // the HD-2D table (3D terrain, models as standing pictures) instead of the flat map; the 3D view is the default on Android, the map on the web (START_3D)
    var hd by remember { mutableStateOf(keep.hd && !ONE_THREAD) }
    // APP-240: on the web the 3D table is made ready under the 2D map, which stays, taps included, until it shows; `hd` says which of them you see
    var hdOpening by remember { mutableStateOf(keep.hd && ONE_THREAD) }
    fun show3d(on: Boolean) { hdOpening = on && ONE_THREAD && !hd; if (!hdOpening) hd = on }
    LaunchedEffect(hd, hdOpening) { if (!TABLE_3D) { hd = false; hdOpening = false }; keep.hd = hd || hdOpening }   // APP-118: a platform without the 3D table
    // a tap on 2D/3D while an action plays: the switch waits for the action to end (APP-18; a second tap cancels it)
    var pendingSwitch by remember { mutableStateOf(false) }
    LaunchedEffect(acting) { if (!acting && pendingSwitch) { pendingSwitch = false; show3d(!hd && !hdOpening) } }
    // The animation is consumed when it ends: a board created later (the 2D/3D switch) gets no fx and replays nothing.
    // In 3D the human's own move, dash, retreat or charge plays only a beat (its standee starts walking, then glides the rest of the way)
    // and the game's wait is cut short: the next prompt, with the movement left, arrives at once (APP-25; kept with APP-30's animations).
    // APP-39 L2: in 2D too the game no longer waits out your own move, dash, retreat, charge, shot, blow or ACTION: after a beat the next
    // choice is built while the 2D animation plays to its end (the engine has already moved the model, so the new choice matches where it stands).
    // The AI's actions and its reactions during your turn keep their full wait so they can be followed.
    LaunchedEffect(play) {
        val p = play ?: return@LaunchedEffect
        val left = (p.fx.ms - (uptimeMillis() - p.startedAt)).coerceAtLeast(0)
        val own = !p.fx.byAi && !p.fx.reaction && p.fx.motion !is tc.engine.sim.Motion.Activate
        // APP-183: a part of a move that goes on is waited out, so the dice of its climb, jump or wire never roll while the model still walks up to it
        val goesOn = (p.fx.motion as? tc.engine.sim.Motion.Travel)?.part == true
        val skip = own && !goesOn && (!hd || p.fx.motion is tc.engine.sim.Motion.Travel)
        // APP-73, APP-93: an action with dice holds your next choice until they are done and the action has begun
        val beat = minOf(diceLeft(p).coerceAtLeast(0) + 250L, left)
        kotlinx.coroutines.delay(if (skip) beat else left)
        s.skipFx(p.fx.id)   // at the end of a full wait this does nothing, unless a tap landed the dice and the game still counts their whole time
        if (skip && !hd) kotlinx.coroutines.delay(left - beat)   // 2D: the token finishes its path while you already have the next choice
        if (play === p) play = null
    }
    var unitsSel by remember { mutableStateOf<Int?>(null) }
    var sinPick by remember { mutableStateOf<Map<Int, Int>>(emptyMap()) }       // Sin Markers the player has chosen to pay, by model id
    var moveIntent by remember { mutableStateOf(false) }                         // the Move / Dash button was pressed: the map shows what the ground does to the unit
    var ghost by remember { mutableStateOf<tc.engine.play.DragSnap?>(null) }     // the ghost base being dragged (or left where the drag ended)
    var barred by remember { mutableStateOf<tc.engine.play.DragSnap?>(null) }    // APP-252: the `ghost` that stands where its model cannot be placed, shown in red
    var settling by remember { mutableStateOf<Placing?>(null) }                  // APP-252: the model just placed with ✔: its ghost stands until the table has it
    var lifted by remember { mutableStateOf(false) }                             // the active model was picked up with a tap (lift-to-move): the next tap or drag puts it down
    // APP-119: what the mouse rests on (all off with touch): a unit to preview while picking one, an enemy whose attack to show, a cell to show the way to
    var hoverId by remember { mutableStateOf<Int?>(null) }
    var hoverFoe by remember { mutableStateOf<Int?>(null) }
    var hoverCell by remember { mutableStateOf<Pos?>(null) }
    var pointLocked by remember { mutableStateOf(false) }                        // a click settled the aimed point: the mouse no longer moves it
    // APP-190: the measuring tape: whether it is on, and where its two ends were put (null: not laid yet)
    var tapeOn by remember { mutableStateOf(false) }
    var tapeSpots by remember { mutableStateOf<Pair<TapeSpot, TapeSpot>?>(null) }
    fun setTape(on: Boolean) { tapeOn = on; tapeSpots = null }
    val choices = remember { ChoiceKeys() }                                      // the numbered answers of the prompt sheet or the target row (keys 1 to 9)
    val router = remember { arrayOfNulls<(KeyCommand) -> Boolean>(1) }
    val keyFocus = remember { androidx.compose.ui.focus.FocusRequester() }

    // Aiming at a point (APP-6, Rulebook p.24 BLAST "a visible point on the battlefield"; Rend the World, Court p.38): the ACTION picked, the cell tapped,
    // the engine's preview of it and the Sin Markers Rend the World removes. Points are cell centres (SIM-10).
    var pointAim by remember { mutableStateOf<tc.engine.play.PointAction?>(null) }
    var pointAt by remember { mutableStateOf<Pos?>(null) }
    var pointPv by remember { mutableStateOf<tc.engine.play.PointPreview?>(null) }
    var pointSin by remember { mutableStateOf(1) }
    // APP-13 phase 4: the Eye view while aiming at a point in 3D (null: the table camera), and while choosing the target of a Shoot ACTION (APP-102).
    // Back keeps the aimed point or the armed target.
    var eyeCam by remember { mutableStateOf<tc.engine.play.EyeCamera?>(null) }
    // APP-13 phase 5: the newest shot at a point the camera follows (Options > Follow the shot), and whether the last one you fired was aimed from the Eye view
    var firedFromEye by remember { mutableStateOf(false) }
    var followedId by remember { mutableStateOf(view.flights.lastOrNull()?.id ?: 0) }
    val toFollow = view.flights.lastOrNull()?.takeIf { f ->
        f.id > followedId && view.models.firstOrNull { it.id == f.shooter }?.mine == true && (Settings.followShot == 2 || (Settings.followShot == 1 && firedFromEye))
    }
    // APP-99: the attack playing is a shot at a target over 12" away that the camera follows: either side's when it always follows, yours fired from the Eye view otherwise
    val followFx = toFollow == null && play?.fx?.let { f ->
        followsLong(Settings.followShot, view.models.firstOrNull { it.id == f.motion.actor }?.mine == true, firedFromEye) && tc.engine.play.Projectiles.isLong(f.motion, view)
    } == true
    val pointActs: List<tc.engine.play.PointAction> = rememberAsk(s, prompt, initial = emptyList()) { if (prompt is Prompt.PickAction) Ask.pointWeapons() else null }
    fun pointed(pa: tc.engine.play.PointAction, pv: tc.engine.play.PointPreview) {
        pointPv = pv
        // Rend the World: the dice can be no more than the models the line touches (the preview settles the number);
        // Burning Inferno (RULES-15): the Sin Markers paid, 1 to 3, the nearest the warband can pay (the preview settles that too)
        val cast = pointPv?.action as? Action.Cast
        if (pa.rend) cast?.cmd?.substringAfter(':')?.toIntOrNull()?.let { pointSin = it }
        else if (cast != null && cast.cost > 0) pointSin = cast.cost
    }
    fun aimPoint(at: Pos?, sin: Int = pointSin) {
        val pa = pointAim ?: return
        pointAt = at; pointSin = sin
        if (at == null) { pointPv = null; return }
        pointPv = null
        s.ask(Ask.pointAim(pa.id, at, sin)) { pv -> if (pointAim === pa && pointAt == at && !(hudLayout && pointLocked)) pointed(pa, pv) }
    }

    val cam = remember { CameraCtl() }
    // APP-80: the faction each side plays, for the force counter's badges (your side first)
    val factions = remember(s) {
        runCatching {
            val mine = view.models.filter { it.mine }.map { it.id }.toSet()
            val all = s.state.models.toList()
            sideFaction(all.filter { it.id in mine }.map { it.def.faction }) to sideFaction(all.filter { it.id !in mine }.map { it.def.faction })
        }.getOrDefault(null to null)
    }
    // APP-166: while a point is aimed, a tap on an enemy takes it as the target instead, when the weapon can; false leaves the point aim as it is
    fun targetFromPoint(id: Int): Boolean {
        val pa = pointAim ?: return false
        val cur = s.prompt as? Prompt.PickAction ?: return false
        val enemies = view.models.filter { !it.mine && it.alive }.mapTo(HashSet()) { it.id }
        val a = pointToTarget(id, pa, pointSin, enemies, cur.shoots, cur.casts) ?: return false
        pointAim = null; pointAt = null; pointPv = null; tapNote = ""
        armed = a; pendingMove = null; tab = 0; castSpell = null
        return true
    }

    // APP-182: choosing a target in the tactical HUD (Attack, Charge, Act, and the questions that ask only for a target), in steps ([Targeting]).
    // What is chosen is copied to `armed` and the point state above, which the tables, the odds bar and the Eye view draw from.
    val targeting: Targeting? = aimed?.takeIf { it.first === prompt }?.second
    fun targetNow(): Targeting? = aimed?.takeIf { it.first === s.prompt }?.second
    fun target(t: Targeting?, of: Prompt = s.prompt) {
        aimed = t?.let { of to it }; refused = null
        val way = t?.choice
        armed = way?.takeIf { it.point == null }?.action
        val points = t?.entry?.takeIf { it.isPoint }?.points.orEmpty()
        pointAim = points.firstOrNull { it.id == way?.point?.id } ?: points.firstOrNull()
        pointAt = t?.point; pointLocked = t?.point != null
        pointPv = way?.point?.preview; pointSin = (way?.point?.sin ?: 1).coerceAtLeast(1)
        castSpell = null; tapNote = ""
        if (t == null) eyeCam = null
    }
    /** Starts the choice of a target of [kind], [pick] already picked; false when there is none (or [pick] is not one). */
    fun openTargets(kind: TargetKind, pick: Int? = null): Boolean {
        val cur = s.prompt as? Prompt.PickAction ?: return false
        val t = Targeting.of(kind, cur, pointActs, view, s.state.board) ?: return false
        if (pick != null && t.entries.none { it.id == pick }) return false
        pendingMove = null; lifted = false; ghost = null
        setTape(false)   // the taps pick a target now
        target(if (pick != null) t.pick(pick) else t)
        // APP-189, APP-216: no target to frame: as much of the longest range as fits
        if (t.entries.all { it.isPoint }) (t.entries.flatMap { it.points }.mapNotNull { it.range } + if (kind == TargetKind.ATTACKS) cur.ranges.map { it.range } else emptyList()).maxOrNull()?.let { cam.send("focus", it.toFloat()) }
        return true
    }
    /** Turns the Eye view, when it is open, to the picked target. */
    fun lookAtPicked() {
        val id = targetNow()?.entry?.takeIf { !it.isPoint }?.id ?: return
        val old = eyeCam ?: return
        val me = s.state.active ?: return
        val to = s.state.models.firstOrNull { it.id == id && it !== me } ?: return
        runCatching { tc.engine.play.EyeCamera.lookingAt(s.state, me, to).zoomed(old.zoom) }.getOrNull()?.let { eyeCam = it }
    }
    /** Aims the picked point entry at [at]: the engine tells every way to do it there, or why there is none. */
    fun aimAt(at: Pos) {
        val e = targetNow()?.entry?.takeIf { it.isPoint } ?: return
        s.ask(Ask.pointWays(e.points.map { it.id }, at)) { r ->
            val now = targetNow()
            if (now?.entry == e) { target(now.aim(at, r.ways)); if (r.ways.isEmpty()) {
                refuse(r.reason ?: Tr.t("ui.map.aim.notHere"))
                refused = at.takeIf { runCatching { s.state.active?.let { m -> s.state.seesPoint(m, at) } }.getOrNull() == true }
            } }
        }
    }
    /** A tap on the table, or on a picture in the Eye view, while a target is chosen: on a target it picks it, on another enemy it says why not, elsewhere it aims a point. */
    fun tapTarget(t: Targeting, p: Pos, id: Int?) {
        val e = t.entry?.takeIf { it.isPoint }
        val ids = t.entries.mapTo(HashSet()) { it.id }
        // Rend the World is a line through the point: a model there is not its target
        val on = if (e != null && e.points.all { it.rend }) null else tapped(view.models.filter { it.id in ids }, p, id)
        when {
            on != null -> if (on.id != t.entry?.id) { Sounds.tapped(); target(t.pick(on.id)) }
            e != null -> aimAt(p)
            else -> tapped(view.models.filter { !it.mine && it.alive }, p, id)?.takeIf { it.id != t.entry?.id }?.let { m ->
                val g = s.state; val foe = g.models.firstOrNull { it.id == m.id }
                refuse(whyNotTarget(t, m, view, g.board, foe != null && runCatching { g.active?.let { g.smokeHides(it, foe) } }.getOrNull() == true))
            }
        }
    }
    // Per-prompt state is reset here rather than by keying remember on the prompt, so the tap handler can never hold a stale state object.
    LaunchedEffect(prompt) {
        ghosts.reset()
        if (prompt !is Prompt.Watching) settling = null
        pendingMove = null; selected = null; gunPicked = false; placing = null; previewId = null; statId = null; armed = null; castSpell = null; sinPick = emptyMap(); ghost = null; lifted = false
        pointAim = null; pointAt = null; pointPv = null; pointSin = 1; eyeCam = null
        hoverId = null; hoverFoe = null; hoverCell = null; pointLocked = false
        // A Dash in progress stays a Dash across the prompts its step can open (Black Heart, Blood Markers on the RISKY roll):
        // only a new Activation, another unit or a unit that has not Dashed clears it. Clearing it on any other prompt showed the Move's
        // full allowance after a Dash step, and the next tap became a new Move ACTION (fixed-bugs.md, split Dash).
        if (prompt is Prompt.PickModel || (prompt is Prompt.PickAction && (prompt.active.id != lastDashFor || view.active?.dashed != true))) lastDashFor = null
        dashMode = prompt is Prompt.PickAction && lastDashFor == prompt.active.id && prompt.dashCells.isNotEmpty()
        retreatMode = false
        moveIntent = dashMode     // the next step of a Dash in progress keeps the terrain visible
        target(when {
            !hudLayout -> null
            // APP-182: these two ask only for a target
            prompt is Prompt.StrayShot -> Targeting.answers(prompt.options.map { it.id }, prompt.shooter.id, view, s.state.board)
            prompt is Prompt.AutomaticTarget -> Targeting.answers(prompt.options.map { it.id }, prompt.shooter.id, view, s.state.board)
            else -> null
        }, prompt)
    }
    // A model with nothing left to do ends its activation by itself; a point it can still shoot is something to do (APP-216).
    LaunchedEffect(prompt, pointActs.isEmpty()) {
        if (prompt is Prompt.PickAction && prompt.moveCells.isEmpty() && prompt.dashCells.isEmpty() && prompt.retreatCells.isEmpty() &&
            prompt.shoots.isEmpty() && prompt.fights.isEmpty() && prompt.charges.isEmpty() && prompt.casts.none { it.notSimulated == null } && pointActs.isEmpty()
        ) {
            kotlinx.coroutines.delay(700)
            if (s.prompt === prompt) s.endActivation()
        }
    }
    LaunchedEffect(prompt) {
        val q = queued
        if (q != null && prompt is Prompt.PickAction) {
            queued = null
            ghosts.lay({ tap(null, q.first, q.second) }) { g -> pendingMove = g?.let { PendingMove.of(it, prompt.active.pos) } }
        }
        tapNote = ""
        if (prompt is Prompt.SpendOnInjury) { InjuryDraft.extra = 0; InjuryDraft.bloodbath = false }
        if (prompt is Prompt.PickAction || prompt is Prompt.PickModel || prompt is Prompt.Deploy || prompt is Prompt.DeployAltar || prompt is Prompt.ChargeWrap || prompt is Prompt.PaySin || prompt is Prompt.GoFirst || prompt is Prompt.StrayShot || prompt is Prompt.AutomaticTarget || prompt is Prompt.SoundRetreat || prompt is Prompt.EvadeWhere || prompt is Prompt.PuppetMove || prompt is Prompt.SarcophagusMine || prompt is Prompt.SelfSacrifice || prompt is Prompt.LeaveMine || prompt is Prompt.DefuseMine || prompt is Prompt.Choose || prompt is Prompt.PickForce || prompt is Prompt.ChooseCell) tab = 0
    }

    // the ghost base stays only while its move waits for confirmation
    LaunchedEffect(pendingMove) {
        val to = when (val a = pendingMove?.action) { is Action.Move -> a.to; is Action.Dash -> a.to; is Action.Retreat -> a.to; else -> null }
        if (to == null || to != ghost?.to) ghost = null
    }

    // Preview: computed while the game thread waits at this prompt, so reading the engine state is safe.
    val shownPreviewId = previewId ?: hoverId.takeIf { prompt is Prompt.PickModel }
    val preview: Preview? = rememberAsk(s, prompt, shownPreviewId, initial = null) {
        (prompt as? Prompt.PickModel)?.candidates?.firstOrNull { it.id == shownPreviewId }?.let { Ask.preview(it) }
    }
    // The previewed unit and every enemy it could target: the camera frames all of them (APP-101: but a unit tapped on the map is centred on instead).
    val previewFocus: List<Pos>? = preview?.takeIf { previewId != null && it.modelId != tappedPreview }?.let { pv ->
        val ids = listOf(pv.modelId) + pv.shoot.keys + pv.melee + pv.charge
        ids.mapNotNull { id -> view.models.firstOrNull { it.id == id }?.pos }
    }
    val options = if (prompt is Prompt.PickAction) prompt.shoots + prompt.fights + prompt.charges else emptyList()
    val armedOption = options.firstOrNull { it.action == armed }
    // APP-119: hovering an enemy shows what a tap would arm (the odds, the line, the charge's way), without arming it
    val shownOption = armedOption ?: hoverFoe?.takeIf { armed == null && castSpell == null && pendingMove == null && !lifted && pointAim == null }?.let { foe ->
        if (targeting == null) options.firstOrNull { it.targetId == foe } else targeting.takeIf { it.picking }?.entries?.firstOrNull { it.id == foe }?.options?.firstOrNull()
    }
    // APP-102: a Shoot ACTION's target is being chosen or is armed: the Eye view is offered for it, and only its targets are picked there
    val shoots = (prompt as? Prompt.PickAction)?.shoots.orEmpty()
    // APP-165: and while a spell that makes an attack at a model is aimed or armed: the Eye view picks that spell's targets
    val spellAim = (prompt as? Prompt.PickAction)?.let { rangedCasts(castSpell, armed, it.casts) }.orEmpty()
    val shootAim = !acting && pointAim == null && (spellAim.isNotEmpty() || aimsShot(armed, shoots))
    val eyeTargetIds: Set<Int> = if (spellAim.isNotEmpty()) spellAim.mapTo(HashSet()) { it.action.targetId } else shoots.mapNotNullTo(HashSet()) { it.targetId }
    // APP-166: while a point is aimed (not Rend the World), the Eye view also picks the enemies the weapon can take
    val pointFoes: Set<Int>? = pointAim?.takeIf { !it.rend }?.let { pa ->
        val cur = prompt as? Prompt.PickAction ?: return@let null
        val enemies = view.models.filter { !it.mine && it.alive }.mapTo(HashSet()) { it.id }
        enemies.filterTo(HashSet()) { pointToTarget(it, pa, pointSin, enemies, cur.shoots, cur.casts) != null }
    }
    // APP-182: in the tactical HUD the Eye view picks among the targets of a shot, or of a spell that makes an attack, and aims at points; not for Fight nor Charge
    val sighted: Set<Int> = targeting?.takeIf { it.kind == TargetKind.ATTACKS || it.kind == TargetKind.CASTS }?.entries.orEmpty()
        .filter { e -> !e.isPoint && e.id != view.activeId && (e.options.any { it.action is Action.Shoot } || e.casts.any { it.stats != null }) }.mapTo(LinkedHashSet()) { it.id }
    // APP-221: and with a weapon ready and nothing to take, to see how far out of range they are
    val eyeOffered = if (hudLayout) !acting && prompt is Prompt.PickAction && (sighted.isNotEmpty() || targeting?.entries.orEmpty().any { it.isPoint } || (targeting?.kind == TargetKind.ATTACKS && prompt.ranges.isNotEmpty())) else pointAim != null || shootAim
    val eyeNow = eyeCam.takeIf { prompt is Prompt.PickAction && eyeOffered }
    LaunchedEffect(eyeOffered) { if (!eyeOffered) eyeCam = null }
    // an attack made from the target row or the Classic panel: APP-99's follow asks whether it was fired from the Eye view
    fun attack(a: Action) { Sounds.ui(UiSound.CONFIRM); firedFromEye = hd && eyeNow != null; s.act(a) }
    /** APP-182: 👁 looks from the active model's eyes at the picked target or point, else the nearest target (from the 2D map it switches to 3D); a second tap comes back with the choice kept. */
    fun eyeSwitch() {
        if (hd && eyeNow != null) { eyeCam = null; return }
        val me = s.state.active ?: return
        setTape(false)
        val at = targeting?.entry?.id?.takeIf { it in sighted } ?: sighted.firstOrNull().takeIf { pointAt == null }
        eyeCam = runCatching { s.state.models.firstOrNull { it.id == at }?.let { tc.engine.play.EyeCamera.lookingAt(s.state, me, it) } ?: tc.engine.play.EyeCamera.start(s.state, me, pointAt) }.getOrNull()
        show3d(true)
    }
    val targetDraw: TargetMarks? = if (acting || targeting == null) null else remember(targeting, view, refused) { targetMarks(targeting, view, refused) }
    val armedTarget = if (targeting != null) targeting.entry?.id?.takeIf { it != TargetEntry.POINT && it != view.activeId } else options.firstOrNull { it.action == armed }?.targetId ?: (armed as? Action.Cast)?.targetId?.takeIf { it >= 0 }
    // APP-250: the target's own cover, when the rules see it over that, is not drawn; it comes back when another target or a point is aimed at
    val eyeOver = if (eyeNow == null) null else remember(armedTarget, pointAim != null, view) {
        val t = if (pointAim != null) null else armedTarget ?: return@remember null
        runCatching { s.state.active?.let { me -> eyeNow.aimedAt(s.state, me, s.state.models.firstOrNull { it.id == t }).over } }.getOrNull()
    }
    val eyeDrawn = if (eyeOver == null) eyeNow else eyeNow?.copy(over = eyeOver)
    // Cover markers (APP-23), relative to the threat at the moment it matters: (A) a move being planned: each enemy that would see the
    // destination, 🛡 when it is in cover from it, 👁 when in the open; (B) an attack aimed: 🛡 on a target in cover; (C) otherwise, with the option
    // on, each enemy the active model sees, against it (during the AI's turn: your models against the AI's active one).
    val planTo: Pos? = pendingMove?.path?.ghosts?.last()?.cell ?: when (val a = pendingMove?.action) { is Action.Move -> a.to; is Action.Dash -> a.to; is Action.Retreat -> a.to; else -> null } ?: ghost?.to
    val planCover: List<tc.engine.play.CoverMark>? = rememberAsk(s, prompt, planTo, initial = null) {
        val pa = prompt as? Prompt.PickAction
        if (pa == null || planTo == null) null else Ask.cover(pa.active.id, planTo)
    }
    val coverMap: Map<Int, Boolean> = when {
        // while a model moves the marks are stale; during the AI's activation hold, attacks and ACTIONs they stay (your models against the actor)
        play?.fx?.motion is tc.engine.sim.Motion.Travel -> emptyMap()
        planCover != null -> planCover.filter { it.sees }.associate { it.otherId to it.inCover }
        shownOption?.targetId != null -> if (shownOption.cover) mapOf(shownOption.targetId!! to true) else emptyMap()
        targeting != null -> emptyMap()   // APP-182: only the 👁 marks
        Settings.showCover && view.activeId != null -> view.coverMarks.mapValues { it.value.inCover }
        else -> emptyMap()
    }
    // APP-169: the aura rings of the selected model (its sheet, the unit in the small panel, the one being previewed, else the active one) and those reaching it; all of them from Options
    val auraRings = auraRings(view, sheetId ?: statId ?: previewId ?: view.activeId, Settings.showAllAuras)
    val coverNote: String? = planCover?.filter { it.sees }?.let { seen ->
        if (seen.isEmpty()) Tr.t("ui.map.cover.none") else Tr.n("ui.map.cover.some", seen.size, "covered" to seen.count { it.inCover })
    }
    // the targets of the spell being cast are marked on the map like the targets of an attack
    val castTargets: Set<Int> = if (prompt is Prompt.PickAction && castSpell != null) prompt.casts.filter { it.action.spell == castSpell }.mapNotNull { it.action.targetId.takeIf { id -> id >= 0 } }.toSet() else emptySet()
    // APP-182: while a target is chosen, only the enemies that can be taken are marked; the friends a spell can take are in `overlays0`
    val chosenFrom: Set<Int>? = targeting?.entries?.mapNotNullTo(HashSet()) { e -> view.model(e.id)?.takeIf { it.id != view.activeId }?.id }
    val attackable: Set<Int> = if (preview != null) preview.shoot.keys + preview.charge + preview.melee
        else chosenFrom?.filterTo(HashSet()) { view.model(it)?.mine == false } ?: options.mapNotNull { it.targetId }.toSet() + castTargets

    // APP-246: with a unit selected the terrain shows up to 2" above it, on both tables. A ceiling set by hand (▲ ▼, a tap on a slice) lasts until the next
    // choice; while models are placed nothing is selected, so all of it shows until one is set by hand, which then stays
    val placingModels = view.turn == 0 || prompt is Prompt.Deploy || prompt is Prompt.DeployAltar
    var byHand by remember(s) { mutableStateOf<Int?>(null) }
    val aimedCell = pointAt.takeIf { pointAim != null }
    LaunchedEffect(placingModels, view.activeId, previewId, armedTarget, aimedCell, play?.fx?.id) { if (!placingModels) byHand = null }
    val cut = if (placingModels) byHand?.let { HeightCut.byHand(s.state.board, it) } ?: HeightCut.NONE
        else HeightCut.of(view, s.state.board, play?.fx, armedTarget, aimedCell, previewId, byHand, on = Settings.terrainByHeight, eye = eyeNow != null)
    val cutNow by rememberUpdatedState(cut)
    fun shown(x: Float, y: Float): Pos = shownCell(s.state.board, x, y, cutNow)
    /** The level a model put down at ([x], [y]) is meant for (`Ask.deploySnap`): beside a deck, the decks' while they show. */
    fun levelAt(x: Float, y: Float): Int = shown(x, y).let { p -> if (s.state.board.deckOver(p) != null) p.up else if (cutNow.none) 1 else 0 }
    /** A ceiling high enough for [p], where it is cut now. */
    fun raise(p: Pos): Boolean { byHand = cutNow.raisedTo(s.state.board, p) ?: return false; return true }
    val ceilings = remember(s.state.board) { HeightCut.steps(s.state.board) }
    fun step(up: Boolean): Boolean { byHand = cutNow.step(ceilings, up, byHand) ?: return false; return true }
    val levelSwitch: (@Composable () -> Unit)? = if (ceilings.size == 1) null else {
        {
            // what the unit can reach (the one acting, else the one previewed) or aim at above the ceiling
            val more = remember(prompt, preview, attackable, cut, view) {
                val cells = (prompt as? Prompt.PickAction)?.let { it.moveCells + it.dashCells + it.retreatCells } ?: preview?.let { it.moveCells + it.dashCells }.orEmpty()
                !cut.none && (cells.any { cut.isCut(s.state.board, it) } || attackable.any { id -> view.model(id)?.pos?.let { cut.isCut(s.state.board, it) } == true })
            }
            fun go(up: Boolean): (() -> Unit)? = if (cut.step(ceilings, up, byHand) == null) null else { { step(up) } }
            CeilingButtons(if (byHand == HeightCut.UNDER) byHand else cut.ceiling, up = go(true), down = go(false), more = more)
        }
    }

    fun setPath(p: tc.engine.play.GhostPath?) {
        val pa = s.prompt as? Prompt.PickAction
        if (p != null) armed = null
        pendingMove = if (p == null || pa == null) null else PendingMove.of(p, pa.active.pos)
    }

    // Dash shares its cells with Move, so a toggle decides which one a tap means (always Dash once Move is used up).
    fun dashOn(p: Prompt) = p is Prompt.PickAction && p.dashCells.isNotEmpty() && (dashMode || p.moveCells.isEmpty())

    // Switching between Move and Dash re-plans a route that is already waiting for confirmation, so ✔ never confirms the other mode's action.
    fun setDashMode(on: Boolean) {
        dashMode = on; retreatMode = false
        val pm = pendingMove ?: return
        // MOVE-14: the ghosts still in the new range stay, the rest turn red
        if (pm.path == null) setPath(null) else ghosts.lay({ pendingMove?.path?.let { switchTo(it, on) } }) { setPath(it) }
    }

    /** RULES-32: a model within 1" of enemies may Move beside them or Retreat: Retreat on the bar chooses which one a drag means. A tap goes by the cell. */
    fun retreatOn(p: Prompt) = p is Prompt.PickAction && p.retreatCells.isNotEmpty() && !dashOn(p) && (retreatMode || p.moveCells.isEmpty())
    fun toggleRetreat(p: Prompt.PickAction) {
        val on = !retreatOn(p) || p.moveCells.isEmpty()
        if (on) pendingMove = null     // a path of ghosts is a Move's
        setDashMode(false); retreatMode = on
    }

    // Black Heart armed or taken back in the side panel changes the odds of the roll a waiting route needs: ask the engine again.
    fun withFreshTests(pm: PendingMove) {
        pm.path?.let { p -> ghosts.lay({ settle(p) }) { g -> if (pendingMove === pm && g != null) pendingMove = PendingMove.of(g, pm.from) }; return }
        val to = (pm.action as? Action.Retreat)?.to ?: return
        s.ask(Ask.route(to, retreat = true)) { r -> if (pendingMove === pm) pendingMove = PendingMove(pm.action, pm.from, pm.cells, pm.cost, pm.notes, r.tests) }
    }

    // What dragging or putting down the active model means now: the cells of the current mode (Move, Dash with the toggle on, or Retreat when only that is open or its button is on).
    class MoveMode(val cells: Set<Pos>, val dash: Boolean, val retreat: Boolean)
    fun moveMode(pa: Prompt.PickAction): MoveMode {
        val dash = dashOn(pa)
        val retreat = retreatOn(pa)
        return MoveMode(if (dash) pa.dashCells else if (retreat) pa.retreatCells else pa.moveCells, dash, retreat)
    }

    // A Retreat takes no ghosts: its base settles on the reachable spot nearest the table point (x, y) in inches, and its route waits for ✔.
    fun placeGhost(pa: Prompt.PickAction, x: Float, y: Float, onNone: () -> Unit = {}) {
        s.ask(Ask.dragTo(x, y, retreat = true)) { snap ->
            if (snap == null) { onNone(); return@ask }
            val changed = ghost?.to != snap.to || ghost?.at != snap.at
            ghost = snap
            // MOVE-2: a drag puts the base down on the exact ¼" point the ghost shows (snap.at), a tap on the cell's best spot
            if (changed) s.ask(Ask.route(snap.to, retreat = true)) { r ->
                if (ghost !== snap) return@ask
                val cells = r.cells
                if (cells != null) { armed = null; pendingMove = PendingMove(Action.Retreat(snap.to, snap.at), pa.active.pos, cells, "${r.cost}", r.notes, r.tests) }
                else { ghost = null; onNone() }
            }
        }
    }

    // MOVE-14: the finger carries a ghost, or the model itself, which lays a new path.
    fun dragPath(mm: MoveMode, x: Float, y: Float) {
        val to = tablePt(x, y, shown(x, y).up); val i = grabbed
        ghosts.lay({
            val path = pendingMove?.path
            if (i != null && path != null && i < path.ghosts.size) drag(path, i, to) else dragModel(to, mm.dash)
        }, drag = true) { if (it != null) setPath(it) }
    }

    // APP-188: a lift or a tap leaves the ghost standing and the bar asks for ✔; the game hears nothing until then
    fun place(kind: PlaceKind, m: ModelState?, at: tc.engine.play.DragSnap) {
        placing = Placing(kind, m, at); ghost = null; settling = null; tapNote = ""
        if (kind == PlaceKind.MODEL) { selected = m; gunPicked = false } else if (kind == PlaceKind.BATTERY) gunPicked = true
    }
    /** APP-252: [m] cannot be placed at the table point ([x], [y]): its ghost stands there in red. */
    fun bar(m: ModelState, x: Float, y: Float) { barred = tc.engine.play.DragSnap(shown(x, y), x, y, 0f, 0f, s.state.rad(m).toFloat()); ghost = barred }
    fun cancelPlace() { placing = null; ghost = null; tapNote = "" }
    fun confirmPlace() {
        val pl = placing ?: return
        val cur = s.prompt; val to = pl.snap.to
        Sounds.ui(UiSound.CONFIRM)
        cancelPlace()
        when (pl.kind) {
            PlaceKind.MODEL -> pl.model?.takeIf { (cur as? Prompt.Deploy)?.remaining?.contains(it) == true }?.let { settling = pl; s.deploy(it, to, pl.snap.at) }
            PlaceKind.BATTERY -> if ((cur as? Prompt.Deploy)?.batteryAnchors?.contains(to) == true) s.deployBattery(to)
            PlaceKind.ALTAR -> if ((cur as? Prompt.DeployAltar)?.anchors?.contains(to) == true) s.deployAltar(to)
        }
    }

    /** APP-197: a tap on a unit: its small panel, in place of an open sheet; the same unit again closes it. A wide PC window opens its sheet in the list. */
    fun showStats(id: Int) {
        Sounds.tapped()
        if (pcNow[0]) { sheetId = statAfter(sheetId, id); return }
        statId = statAfter(statId.takeIf { sheetId == null }, id)
        sheetId = null
    }
    /** Selects the unit to activate, with its small panel (APP-186). */
    fun select(id: Int, tapped: Boolean) { previewId = id; tappedPreview = id.takeIf { tapped }; statId = id }

    // Reads the session's live prompt rather than anything captured earlier, so it can never be out of date.
    fun tap(p: Pos, id: Int?, at: androidx.compose.ui.geometry.Offset) {
        if (s.pausing) { skipPause(); return }     // a tap during the wait after an Activation only skips the wait
        if (landDice()) return                     // APP-73: nothing can be chosen while an action's dice roll; a tap lands them
        val cur = s.prompt
        val v = s.view
        tapNote = ""
        when (cur) {
            // APP-197: in the opponent's turn a tap reads any unit, but not while an action plays
            is Prompt.Watching -> if (hudLayout && !acting) {
                val on = tapped(v.models.filter { it.alive }, p, id)
                if (on != null) showStats(on.id) else statId = null
            }
            is Prompt.Deploy -> {
                val m = selected?.takeIf { it in cur.remaining } ?: cur.remaining.firstOrNull()
                when {
                    cur.placesBattery(gunPicked) -> if (p in cur.batteryAnchors) place(PlaceKind.BATTERY, null, pieceSnap(p, tc.engine.sim.Geometry.radius(tc.engine.sim.BATTERY_MM).toFloat())) else refuse(Tr.t("ui.map.note.battery"))
                    m == null -> refuse(Tr.t("ui.map.note.deployed"))
                    p !in cur.zoneOf(m) -> refuse(Tr.t("ui.map.note.notGreen"))
                    v.models.any { covers(it, p) } -> refuse(Tr.t("ui.map.note.occupied"))
                    // the cell's best spot, where the game puts a model given only a cell
                    else -> s.state.ptOf(m, p).let { o -> place(PlaceKind.MODEL, m, tc.engine.play.DragSnap(p, o.x / 100f, o.y / 100f, 0f, 0f, s.state.rad(m).toFloat())) }
                }
            }
            is Prompt.PickModel -> {
                // A tap previews a unit (its reach and targets); ▶ Activate under it (APP-214) or a tap on the unit again activates it (APP-82).
                val m = tapped(v.models.filter { mv -> cur.candidates.any { it.id == mv.id } }, p, id)?.let { mv -> cur.candidates.first { it.id == mv.id } }
                val pv = preview.takeIf { previewId != null }   // APP-119: a hovered preview does not turn a tap into an activation
                // APP-76, APP-197: a tap on an enemy, or on a model of yours that cannot activate, opens its small panel; the selected one stays selected
                val other = if (m == null && hudLayout) tapped(v.models.filter { it.alive }, p, id) else null
                when {
                    other != null -> showStats(other.id)
                    m == null && statId != null && statId != previewId -> statId = null
                    m == null && pv != null && tc.engine.play.RangeShape.contains(tc.engine.play.RangeShape.on(pv.reach, p.up), at.x.toDouble(), at.y.toDouble()) -> {
                        // a point in the previewed unit's range: activate it and put its first ghost there
                        val mover = cur.candidates.firstOrNull { it.id == pv.modelId }
                        if (mover != null) { queued = tablePt(at.x, at.y, p.up) to false; s.chooseModel(mover) }
                    }
                    m == null -> if (previewId != null) { previewId = null; statId = null } else refuse(Tr.t("ui.map.note.noUnit"))
                    previewId == m.id && statId != null && statId != m.id -> { Sounds.tapped(); statId = m.id }   // from another unit's panel back to the selected one's
                    previewId == m.id -> { Sounds.tapped(); s.chooseModel(m) }   // APP-82: a second tap on the previewed unit activates it, as ▶ Activate in the bar does (APP-129)
                    else -> { Sounds.tapped(); select(m.id, tapped = true); if (!pcNow[0]) sheetId = null }
                }
            }
            is Prompt.PickAction -> {
                targetNow()?.let { tapTarget(it, p, id); return }   // APP-182
                // aiming at a point (APP-6): every tap moves the aim; the engine says whether the point is legal and why not
                // APP-166: except a tap on an enemy the weapon can take, which targets it
                if (pointAim != null) {
                    val foe = tapped(v.models.filter { !it.mine && it.alive }, p, id)
                    if (foe == null || !targetFromPoint(foe.id)) { pointLocked = true; aimPoint(p) }
                    return
                }
                // Lift-to-move (MOVE-1): a tap on the active model picks it up; the next tap anywhere puts it down on the reachable spot nearest
                // that cell, and its route waits for ✔ as a drag's does. A tap on the held model puts it back; a tap on an enemy drops it and targets.
                // MOVE-14: with a path laid, a tap on its last ghost takes that one away, and one on the model clears the path.
                val held = lifted
                lifted = false
                val path = pendingMove?.path
                val onGhost = if (held || path == null) null else v.model(cur.active.id)?.let { PathDraw(it, path, s.state.board).ghostAt(at) }
                if (path != null && onGhost != null) { if (onGhost == path.ghosts.lastIndex) ghosts.lay({ removeLast(path) }) { setPath(it) }; return }
                if (p == cur.active.pos && (id == null || id == cur.active.id)) {
                    statId = null
                    if (held || path != null) { pendingMove = null; tapNote = Tr.t("ui.map.note.putBack") }
                    else if (moveMode(cur).cells.isEmpty()) refuse(Tr.t("ui.map.note.cannotMove"))
                    else { Sounds.tapped(); lifted = true; pendingMove = null; ghost = null; armed = null; castSpell = null; tapNote = Tr.t("ui.map.note.pickedUp") }
                    return
                }
                // an enemy token: lock it as the target and jump to its card
                val enemy = tapped(v.models.filter { !it.mine && it.alive }, p, id)
                // APP-182: in the tactical HUD it opens the target row with that enemy picked, to attack it, else to charge it, else to cast at it
                if (enemy != null && hudLayout) {
                    if (listOf(TargetKind.ATTACKS, TargetKind.CHARGE, TargetKind.CASTS).none { openTargets(it, enemy.id) }) {
                        refuse(Tr.t("ui.map.note.noAttack"))
                        if (pendingMove == null) showStats(enemy.id)   // APP-197
                    }
                    return
                }
                // APP-197: a friend is no target: its small panel, unless the tap puts the held model down or goes on with a path
                if (hudLayout && !held && pendingMove == null) {
                    val friend = tapped(v.models.filter { it.mine && it.alive && it.id != cur.active.id }, p, id)
                    if (friend != null) { showStats(friend.id); return }
                }
                statId = null
                if (enemy != null) {
                    val o = (cur.shoots + cur.fights + cur.charges).firstOrNull { it.targetId == enemy.id }
                    // a spell chosen in the panel: tapping its target selects the cheapest cast, the panel
                    // then asks how many markers to spend; it comes before an attack at the same model, since the spell is what is being aimed
                    val c = castSpell?.let { sp -> cur.casts.filter { it.action.spell == sp && it.action.targetId == enemy.id }.minByOrNull { it.cost } }
                    if (c != null) { armed = c.action; pendingMove = null; tab = 0; return }
                    if (o != null) { armed = o.action; pendingMove = null; tab = 0; castSpell = null; return }
                    refuse(if (cur.casts.any { it.action.targetId == enemy.id }) Tr.t("ui.map.note.spellFirst") else Tr.t("ui.map.note.noAttack"))
                    return
                }
                val mm = moveMode(cur)
                if (held) {
                    // a held model goes to the reachable point nearest the tap
                    val noRoute = { refuse(Tr.t("ui.map.note.noRoute")) }
                    if (mm.retreat) placeGhost(cur, at.x, at.y, noRoute)
                    else ghosts.lay({ dragModel(tablePt(at.x, at.y, p.up), mm.dash)?.let { settle(it) } }) { setPath(it); if (it == null) noRoute() }
                    return
                }
                val dash = mm.dash
                // MOVE-14: a tap in range lays the first ghost, or one more after the last
                val landed = landed@{ laid: tc.engine.play.GhostPath? ->
                    val path = pendingMove?.path
                    val act: Action.Retreat? = if (laid == null && path == null && p in cur.retreatCells) Action.Retreat(p) else null
                    if (laid == null && act == null) {
                        // a tap out of range leaves the path as it is
                        if (path != null) refuse(blockedClimbs(cur, dash)[p] ?: Tr.t("ui.map.note.outOfReach"))
                        else if (pendingMove != null) pendingMove = null
                        else if (armed != null) armed = null
                        else refuse(blockedClimbs(cur, dash)[p] ?: Tr.t("ui.map.note.outOfReach"))   // MOVE-13: a refused climb says why
                    } else {
                        if (laid != null) { setPath(laid); return@landed }
                        if (act == null) return@landed
                        val pm0 = pendingMove
                        if (pm0 != null && pm0.action == act) { pendingMove = null; lastDashFor = null; Sounds.ui(UiSound.CONFIRM); s.act(act); return@landed }   // tapping the same cell again confirms a Retreat
                        s.ask(Ask.route(p, retreat = true)) { r ->
                            val cells = r.cells
                            if (cells == null) refuse(Tr.t("ui.map.note.noRoute"))
                            else {
                                armed = null
                                pendingMove = PendingMove(act, cur.active.pos, cells, "${r.cost}", r.notes, r.tests)
                            }
                        }
                    }
                }
                if (mm.retreat || mm.cells.isEmpty()) landed(null) else ghosts.lay({ tap(pendingMove?.path, tablePt(at.x, at.y, p.up), dash) }) { landed(it) }
            }
            is Prompt.PaySin -> {
                // tapping a model that holds Sin Markers takes one more from it (up to what it holds); one tap beyond that clears it
                val h = tapped(v.models.filter { mv -> cur.holders.any { it.id == mv.id } }, p, id)?.let { mv -> cur.holders.first { it.id == mv.id } }
                val blood = paysInBlood(cur.caster)
                if (h == null) refuse(Tr.t(if (blood) "ui.map.note.blood" else "ui.map.note.sin"))
                else {
                    val now = sinPick[h.id] ?: 0
                    val total = sinPick.values.sum()
                    sinPick = if (now < (if (blood) h.blood else h.sin) && total < cur.cost) sinPick + (h.id to now + 1) else sinPick - h.id
                }
            }
            is Prompt.StrayShot -> {
                val h = tapped(v.models.filter { mv -> cur.options.any { it.id == mv.id } }, p, id)?.let { mv -> cur.options.first { it.id == mv.id } }
                val t = targetNow()   // APP-182: in the tactical HUD a tap picks, ✔ answers
                if (h != null) { if (t != null) target(t.pick(h.id)) else { Sounds.ui(UiSound.CONFIRM); s.strayShot(h) } } else refuse(Tr.t("ui.map.note.stray"))
            }
            is Prompt.AutomaticTarget -> {
                val h = tapped(v.models.filter { mv -> cur.options.any { it.id == mv.id } }, p, id)?.let { mv -> cur.options.first { it.id == mv.id } }
                val t = targetNow()
                if (h != null) { if (t != null) target(t.pick(h.id)) else { Sounds.ui(UiSound.CONFIRM); s.automaticTarget(h) } } else refuse(Tr.t("ui.map.note.stray"))
            }
            is Prompt.DeployAltar -> if (p in cur.anchors) altarSnap(setOf(p), at.x, at.y)?.let { place(PlaceKind.ALTAR, null, it) } else refuse(Tr.t("ui.map.note.altar"))
            is Prompt.PuppetMove -> if (p in cur.options) { Sounds.ui(UiSound.CONFIRM); s.puppetMove(p) } else refuse(Tr.t("ui.map.note.puppet"))
            is Prompt.ChooseCell -> if (p in cur.card.options) { Sounds.ui(UiSound.CONFIRM); s.chooseCell(p) } else refuse(Tr.t("ui.map.note.cell"))
            is Prompt.EvadeWhere -> if (p in cur.options) { Sounds.ui(UiSound.CONFIRM); s.evadeTo(p) } else refuse(Tr.t("ui.map.note.evade"))
            is Prompt.ChargeWrap -> {
                val o = cur.options.firstOrNull { it.to == p }
                if (o != null) { Sounds.ui(UiSound.CONFIRM); s.chargeWrap(o) } else refuse(Tr.t("ui.map.note.wrap"))
            }
            else -> {}
        }
    }

    // ▶ Activate under the model (APP-214; in the bar while the model is off the screen, APP-129): as the second tap on it, after any pause or dice
    fun activatePreviewed() {
        if (s.pausing || (noteHold && endNote != null)) skipPause()
        else if (!landDice()) (s.prompt as? Prompt.PickModel)?.let { cur -> cur.candidates.firstOrNull { it.id == previewId }?.let { s.chooseModel(it) } }
    }

    // APP-127: the bases filled in their side's colour, the models that can still activate (while you pick, your side is the candidates)
    val filled = remember(view, prompt) { filledBases(view, (prompt as? Prompt.PickModel)?.candidates?.mapTo(HashSet()) { it.id }) }

    val overlays0: Map<Pos, Overlay> = when (prompt) {
        // The green cells of the unit being placed (its own base and deployment rules), not of the first one in the list.
        is Prompt.Deploy -> if (prompt.placesBattery(gunPicked)) prompt.batteryAnchors.associateWith { Overlay.DEPLOY }
            else (selected?.takeIf { it in prompt.remaining } ?: prompt.remaining.firstOrNull())?.let { prompt.zoneOf(it) }.orEmpty()
            .filter { z -> view.models.none { covers(it, z) } }.associateWith { Overlay.DEPLOY }
        is Prompt.ChargeWrap -> prompt.options.associate { it.to to Overlay.MOVE }
        is Prompt.DeployAltar -> prompt.anchors.associateWith { Overlay.DEPLOY }
        is Prompt.PuppetMove -> prompt.options.associateWith { Overlay.MOVE } + (if (prompt.suggested in prompt.options) mapOf(prompt.suggested to Overlay.PICKED) else emptyMap())
        is Prompt.ChooseCell -> prompt.card.options.associateWith { if (prompt.card.spellMove) Overlay.SPELL_MOVE else Overlay.MOVE } + (if (prompt.card.suggested in prompt.card.options) mapOf(prompt.card.suggested to Overlay.PICKED) else emptyMap())
        is Prompt.EvadeWhere -> prompt.options.associateWith { Overlay.MOVE } + mapOf(prompt.suggested to Overlay.PICKED)
        is Prompt.StrayShot -> prompt.options.associate { it.pos to Overlay.CANDIDATE }
        is Prompt.AutomaticTarget -> prompt.options.associate { it.pos to (if (it === prompt.suggested) Overlay.PICKED else Overlay.CANDIDATE) }
        is Prompt.PaySin -> prompt.holders.associate { it.pos to (if ((sinPick[it.id] ?: 0) > 0) Overlay.PICKED else Overlay.CANDIDATE) }
        is Prompt.PickAction -> if (pointAim != null)
            // aiming at a point: the cells it would catch, the aimed cell picked out (APP-6)
            pointPv?.area?.cells.orEmpty().associateWith { Overlay.CANDIDATE } + listOfNotNull(pointAt).associateWith { Overlay.PICKED }
        // APP-182: the models of yours that the ACTION can take
        else if (targeting?.picking == true) chosenFrom.orEmpty().mapNotNull { view.model(it) }.filter { it.mine }.associate { it.pos to Overlay.CANDIDATE }
        else emptyMap()   // MOVE-14: the ranges are shapes, not cells ([rangeDraw])
        else -> emptyMap()
    }
    // While an action plays the prompt is still the one from before it: its move cells and ranges are stale, so none is drawn (APP-25).
    val overlays: Map<Pos, Overlay> = if (acting) overlays0.filterValues { it != Overlay.MOVE && it != Overlay.SPELL_MOVE } else overlays0
    val rangeDraw0: RangeDraw? = if (acting) null else remember(prompt, preview, pointAim == null, targeting == null, dashOn(prompt)) {
        when (prompt) {
            is Prompt.PickModel -> preview?.let { rangeOf(it) }
            is Prompt.PickAction -> if (pointAim != null || targeting != null) null else rangeOf(prompt, dashOn(prompt))
            else -> null
        }
    }
    // APP-167: the line of an armed ranged attack, or of a point being aimed at, with its distance and Long Range mark; drawn by both tables and the Eye view
    val aimLine: AimLine? = if (acting) null else view.models.firstOrNull { it.id == view.activeId }?.let { a ->
        val ao = shownOption; val pv = pointPv; val at = pointAt
        if (ao?.gap != null && ao.targetId != null) view.models.firstOrNull { it.id == ao.targetId }?.takeIf { it.pos.x >= 0 }?.let { t -> aimLine(a, t.atX.toDouble(), t.atY.toDouble(), ao.gap!!, ao.weaponRange, ao.longRange) }
        else if (pointAim != null && at != null && pv?.gap != null && pv.legal) aimLine(a, at.x + 0.5, at.y + 0.5, pv.gap!!, pointAim?.range, pv.longRange)
        else null
    }
    // APP-189: the ranges of what can be chosen, while a target is
    val reachRings: List<ReachRing> = if (acting || targeting == null || prompt !is Prompt.PickAction) emptyList()
        else remember(targeting, prompt, pointActs, view) { view.activeId?.let { view.model(it) }?.let { reachRings(targeting, prompt, pointActs, it) }.orEmpty() }
    // APP-203: what is under the Eye view's crosshair, judged by the chosen weapon, else by all that could be shot now
    val eyeRange: Int? = if (pointAim != null) pointAim?.range else (armedOption?.weaponRange ?: armedOption?.range ?: spellAim.firstOrNull { it.action == armed }?.range)
    val eyeTakes: Set<Int>? = if (hudLayout) sighted else if (shootAim) eyeTargetIds else pointFoes
    val eyeSight: tc.engine.play.EyeCamera.Aim? = eyeNow?.takeIf { !acting && prompt is Prompt.PickAction }?.let { e ->
        val guns = remember(prompt, targeting, pointActs, armed, pointAim, eyeRange) {
            val pa = prompt as Prompt.PickAction
            val gun = (armed as? Action.Shoot)?.weaponId
            when {
                targeting != null -> eyeReaches(targeting, pa, pointActs)
                gun != null && pa.ranges.any { it.id == gun } -> pa.ranges.filter { it.id == gun }
                eyeRange != null -> listOf(tc.engine.play.WeaponRange("", "", eyeRange))
                pointAim != null || armed != null -> emptyList()
                spellAim.isNotEmpty() -> spellAim.mapNotNull { c -> c.range?.let { tc.engine.play.WeaponRange(c.action.spell, "", it) } }
                else -> pa.ranges
            }
        }
        val pictures = remember(view, eyeTakes) {
            view.models.filter { (!it.mine || it.id in eyeTakes.orEmpty()) && it.alive && it.pos.x >= 0 && s.state.board.inBounds(it.pos) }.map { tc.engine.play.TableSprites.standee(s.state.board, it) }
        }
        remember(e, view, guns, pictures) { runCatching { s.state.active?.let { e.aim(s.state, it, pictures, guns) } }.getOrNull() }
    }
    // APP-216: what 🎯 Fire would do to what is under the crosshair while a point ACTION is aimed in the Eye view: asked when the view rests on it, not at each frame
    val crossSpot: CrossSpot? = targeting?.entry?.takeIf { it.isPoint && hd && eyeNow != null && !acting }?.let { CrossSpot(it, eyeSight?.model, eyeSight?.cell) }
    var crossAsked by remember(prompt) { mutableStateOf<Pair<CrossSpot, CrossShots>?>(null) }
    val crossSaid = remember { arrayOfNulls<String>(1) }   // the reason Fire gave, taken back once the view turns away
    val crossTapped = remember { booleanArrayOf(false) }   // Fire was tapped before the game's answer came: the reason follows it
    LaunchedEffect(prompt, crossSpot) {
        if (tapNote.isNotEmpty() && tapNote == crossSaid[0]) tapNote = ""
        crossSaid[0] = null; crossTapped[0] = false
        val on = crossSpot ?: return@LaunchedEffect
        val cur = prompt as? Prompt.PickAction ?: return@LaunchedEffect
        if (crossAsked?.first == on) return@LaunchedEffect
        kotlinx.coroutines.delay(CROSS_REST_MS)
        val cell = on.cell
        val foe = on.model?.let { view.model(it) }
        val points = if (foe == null) on.entry.points else on.entry.points.filter { it.rend }
        val direct = if (foe == null) emptyList() else enemyWays(foe.id, on.entry.points, cur)
        when {
            cell == null -> crossAsked = on to CrossShots(emptyList(), Tr.t("prompt.no_line_of_sight"))
            points.isEmpty() -> crossAsked = on to CrossShots(direct, if (direct.isEmpty() && foe != null) outOfRange(eyeSight) ?: whyNotTarget(targeting!!, foe, view, s.state.board) else null)
            else -> s.ask(Ask.pointWays(points.map { it.id }, cell)) { r -> crossAsked = on to CrossShots(direct + r.ways.map { TargetWay(point = it) }, r.reason) }
        }
    }
    val crossShots: CrossShots? = crossAsked?.takeIf { it.first == crossSpot }?.second
    val crossWay: TargetWay? = crossShots?.let { fireWay(it.ways, targeting?.choice) }
    /** Says in the row why 🎯 cannot fire, once the game has answered. */
    fun crossTell() {
        val said = crossShots
        if (said == null) { crossTapped[0] = true; return }
        crossTapped[0] = false
        said.reason?.let { refuse(it); crossSaid[0] = it }
    }
    LaunchedEffect(crossShots) { if (crossTapped[0] && crossShots != null && crossWay == null) crossTell() }
    // APP-190: the tape between its ends, measured again when a model under one of them moves
    val tapeDraw: TapeDraw? = tapeSpots?.takeIf { tapeOn }?.let { (a, b) -> remember(a, b, view) { TapeDraw(a.end(view, s.state.board), b.end(view, s.state.board)) } }
    val rangeDraw: RangeDraw? = remember(rangeDraw0, aimLine, reachRings, tapeDraw) {
        if (aimLine == null && reachRings.isEmpty() && tapeDraw == null) rangeDraw0 else (rangeDraw0 ?: RangeDraw(emptyList())).copy(aim = aimLine, rings = reachRings, tape = tapeDraw)
    }
    val pathDraw: PathDraw? = pendingMove?.path?.takeIf { !acting && prompt is Prompt.PickAction }?.let { p -> view.models.firstOrNull { it.id == view.activeId }?.let { m -> remember(p, m) { PathDraw(m, p, s.state.board) } } }

    // APP-98, APP-187: when the turn passes to you the camera goes to the nearest model that can activate, which is selected, and when you are asked something to the model it is about.
    // `asked` is the last question; `theirTurn` whether the opponent has acted (not merely reacted) since you last chose a model or an ACTION.
    val asked = remember { arrayOfNulls<Prompt>(1) }
    val theirTurn = remember { booleanArrayOf(true) }
    val activation = remember { arrayOfNulls<Pair<Int, Int>>(1) }   // APP-253: the last Activation of yours the camera went to: its number and its model
    val stoodOn = remember { arrayOfNulls<Int>(1) }                 // APP-253: the model the camera was locked on just before
    val lastSeen = remember { intArrayOf(-1, -1) }   // APP-187: the Turn and the Activation at your last choice (with animations off nothing plays that would set `theirTurn`)
    LaunchedEffect(play?.fx?.id) { play?.fx?.let { if (it.byAi && !it.reaction) theirTurn[0] = true } }
    LaunchedEffect(prompt, acting) {
        if (acting || prompt === Prompt.Watching || prompt === Prompt.Starting) return@LaunchedEffect
        val passed = theirTurn[0] || view.turn != lastSeen[0] || view.activationNo > lastSeen[1]
        val go = CameraFocus.moves(prompt, asked[0], passed)
        asked[0] = prompt
        if (prompt is Prompt.PickModel || prompt is Prompt.PickAction) { theirTurn[0] = false; lastSeen[0] = view.turn; lastSeen[1] = view.activationNo }
        // APP-253: an Activation of yours starts: the camera goes to its model once, unless it is there already
        if (prompt is Prompt.PickAction) {
            val now = view.activationNo to prompt.active.id; val starts = CameraFocus.starts(now, activation[0], stoodOn[0])
            activation[0] = now
            if (starts && Settings.cameraFollow) view.model(prompt.active.id)?.takeIf { it.pos.x >= 0 }?.let { cam.show(tc.engine.play.CameraDirector.forPrompt(it)) }
        }
        if (!go) return@LaunchedEffect
        // the 2D map starts on the whole field: before it is laid out the camera looks at the middle
        val c = focusCtl.centre?.invoke() ?: androidx.compose.ui.geometry.Offset(s.state.board.width / 2f, s.state.board.height / 2f)
        val m = CameraFocus.focusOf(prompt, view, c.x.toDouble(), c.y.toDouble())?.let { view.model(it) } ?: return@LaunchedEffect
        // APP-187: your turn starts with that model selected (not activated), unless you have already tapped one while the last action played
        if (prompt is Prompt.PickModel) { if (previewId != null) return@LaunchedEffect; select(m.id, tapped = true); noteHold = endNote != null }
        if (Settings.cameraFollow && prompt !is Prompt.PickModel) cam.show(tc.engine.play.CameraDirector.forPrompt(m))
    }
    // APP-102: an enemy's picture tapped in the Eye view is armed as the target, with the weapon already chosen when it can reach it
    fun eyeTarget(id: Int) {
        targetNow()?.let { t -> view.model(id)?.let { tapTarget(t, it.pos, id) }; return }   // APP-182
        // APP-166: while aiming at a point, an enemy the weapon cannot take is refused as on the map
        if (pointAim != null) { if (!targetFromPoint(id)) view.model(id)?.let { aimPoint(it.pos) }; return }
        if (spellAim.isNotEmpty()) {
            val c = eyeCast(id, armed, spellAim)
            if (c == null) { refuse(Tr.t("ui.map.note.noAttack")); return }
            armed = c.action; pendingMove = null; tab = 0; tapNote = ""
            return
        }
        val o = eyeOption(id, armed, (s.prompt as? Prompt.PickAction)?.shoots.orEmpty())
        if (o == null) { refuse(Tr.t("ui.map.note.noAttack")); return }
        armed = o.action; pendingMove = null; tab = 0; castSpell = null; tapNote = ""
    }
    // APP-119: the mouse over the table shows what a tap there would: a unit's reach, an enemy's odds, the way to a cell, a deploying model's place, an aim
    fun hover(p: Pos?, id: Int?, at: androidx.compose.ui.geometry.Offset) {
        val cur = s.prompt
        val v = s.view
        val still = !acting && !s.pausing && !diceRolling && !tapeOn
        hoverId = null; hoverFoe = null; hoverCell = null
        if (p == null || !still) { if (cur is Prompt.Deploy && rowDrag == null) ghost = null; return }
        when (cur) {
            is Prompt.PickModel -> hoverId = tapped(v.models.filter { mv -> cur.candidates.any { it.id == mv.id } }, p, id)?.id
            is Prompt.PickAction -> if (pointAim != null) { if (!pointLocked && p != pointAt) aimPoint(p) }
                else {
                    val foe = tapped(v.models.filter { !it.mine && it.alive }, p, id)
                    if (foe != null) hoverFoe = foe.id else if (targeting == null) hoverCell = p
                }
            is Prompt.Deploy -> if (rowDrag == null && placing == null) {   // APP-188: a ghost that waits for ✔ does not follow the mouse
                val m = selected?.takeIf { it in cur.remaining } ?: cur.remaining.firstOrNull()
                if (m != null && !cur.placesBattery(gunPicked) && p in cur.zoneOf(m)) s.ask(Ask.deploySnap(m, at.x, at.y, p.up)) { if (s.prompt === cur) ghost = it }
                else if (m != null && !cur.placesBattery(gunPicked)) bar(m, at.x, at.y)
                else ghost = null
            }
            else -> {}
        }
    }
    val hoverMode = (prompt as? Prompt.PickAction)?.takeIf { pendingMove == null && armed == null && !lifted && pointAim == null && targeting == null && !acting }?.let { moveMode(it) }
    // APP-237: the model the camera stays on; ⤢ and ⟲ free it until the next pick or the next action
    val lastLock = remember { arrayOfNulls<Int>(1) }
    val lockId = if (!Settings.cameraFollow) null else lockOn(play?.fx, prompt, previewId, lastLock[0])
    SideEffect { lastLock[0] = lockId; cam.locked = lockId != null; if (prompt !is Prompt.PickAction) stoodOn[0] = lockId?.takeIf { !cam.freed } }
    LaunchedEffect(prompt, previewId) { if (prompt is Prompt.PickModel || prompt is Prompt.PickAction) cam.freed = false }
    val lastFx = remember { arrayOfNulls<Fx>(1) }
    LaunchedEffect(look) { look?.let { l -> if (Settings.cameraFollow) tc.engine.play.CameraDirector.forRoll(l, view)?.let { cam.show(it) } } }   // APP-253
    LaunchedEffect(play?.fx?.id) { play?.fx?.let { f -> if (lastFx[0]?.let { tc.engine.play.CameraDirector.goesOn(it, f) } != true) cam.freed = false; lastFx[0] = f } }
    val hoverTo = hoverCell?.takeIf { hoverMode != null && it in hoverMode.cells }
    val hoverRoute: tc.engine.play.Reply.Route? = rememberAsk(s, prompt, hoverTo, hoverMode?.dash, initial = null) {
        hoverTo?.let { to -> Ask.route(to, retreat = hoverMode!!.retreat, dash = hoverMode.dash) }
    }

    // APP-119: the ✔ of a move and of an aimed point, for their buttons and for Enter
    fun confirmMove(pm: PendingMove) {
        if (pendingMove !== pm || ghosts.busy) return
        val a = pm.action ?: return
        Sounds.ui(UiSound.CONFIRM)
        pendingMove = null; lastDashFor = if (a is Action.Dash) (prompt as? Prompt.PickAction)?.active?.id else null; s.act(a)
    }
    fun confirmAim() {
        val a = pointAim ?: return
        if (pointPv?.legal != true) return
        Sounds.ui(UiSound.CONFIRM)
        val t = pointAt; firedFromEye = eyeCam != null; pointAim = null; pointAt = null; pointPv = null; eyeCam = null
        if (t != null) s.shootPoint(a.id, t, pointSin)
    }

    // APP-119: the keys. Each does what its button does, only when that button shows.
    fun quiet() = Notes.quiet(acting, diceRolling, endNote != null, prompt is Prompt.Watching)
    /** Sends [a], taken from the target row or with 🎯 Fire, and closes the choice, so a second tap finds nothing to send. */
    fun shoot(a: Action) { Sounds.ui(UiSound.CONFIRM); val fromEye = hd && eyeNow != null; target(null); firedFromEye = fromEye; s.act(a) }
    /** APP-216: 🎯 in the Eye view: shoots what is under the crosshair; false, with the engine's reason in the row, when it cannot be. */
    fun fireCross(tell: Boolean = true): Boolean {
        if (s.prompt !== prompt || targetNow()?.entry?.isPoint != true || crossSpot == null) return false
        val a = crossWay?.action
        if (a == null) { if (tell) crossTell(); return false }
        shoot(a)
        return true
    }
    /** APP-182: sends the confirmed choice of the target row. */
    fun fire(): Boolean {
        // APP-216: at a point with several ways and none chosen yet, the cheapest
        val way = targetNow()?.let { t -> t.confirmed ?: t.point?.let { fireWay(t.aims) } } ?: return false
        val a = way.action
        when (val cur = s.prompt) {
            is Prompt.PickAction -> { if (a == null) return false; shoot(a) }
            is Prompt.StrayShot -> { val m = cur.options.firstOrNull { it.id == way.answer } ?: return false; target(null); Sounds.ui(UiSound.CONFIRM); s.strayShot(m) }
            is Prompt.AutomaticTarget -> { val m = cur.options.firstOrNull { it.id == way.answer } ?: return false; target(null); Sounds.ui(UiSound.CONFIRM); s.automaticTarget(m) }
            else -> return false
        }
        return true
    }
    fun cancel(): Boolean {
        when {
            menuOpen -> menuOpen = false
            sheetId != null -> sheetId = null
            historyOpen -> historyOpen = false
            tapeOn -> setTape(false)
            placing != null -> cancelPlace()
            targeting != null -> if (eyeNow != null) eyeCam = null else target(targeting.back())
            pointAim != null -> { pointAim = null; pointAt = null; pointPv = null; eyeCam = null; tapNote = "" }
            pendingMove != null -> pendingMove = null
            armed != null -> armed = null
            lifted -> { lifted = false; tapNote = "" }
            statId != null && statId != previewId -> statId = null   // APP-197: another unit's small panel first, the selected one stays
            previewId != null -> { previewId = null; statId = null }
            else -> return false
        }
        return true
    }
    /** [cancel] from Esc or a right click, with the sound its ✕ has. */
    fun back(): Boolean = cancel().also { if (it) Sounds.ui(UiSound.BACK) }
    fun confirm(): Boolean {
        val pm = pendingMove
        val cur = prompt as? Prompt.PickAction
        val card = cur?.let { c -> (c.shoots + c.fights + c.charges).firstOrNull { it.action == armed } }
        when {
            pm != null -> confirmMove(pm)
            placing != null && sheetId == null -> confirmPlace()
            targeting != null -> return !rowCovered[0] && (quiet() || targeting.kind == TargetKind.ANSWER) && (fireCross(tell = false) || fire())
            pointAim != null -> confirmAim()
            card != null && quiet() -> attack(card.action)
            prompt is Prompt.PickModel && previewId != null -> activatePreviewed()   // as a second tap on the model
            else -> return false
        }
        return true
    }
    // APP-214: the choice's models left to right as the screen shows them when it opens, then fixed for that choice
    fun pickOrderOf(cur: Prompt.PickModel): List<Int> {
        pickOrder[0]?.takeIf { it.first === cur }?.let { return it.second }
        val project = focusCtl.project
        val order = cur.candidates.map { it.id }.sortedBy { id ->
            if (project == null) view.model(id)?.atX ?: 0f
            else project(listOf(id)).map { it.first }.average().takeIf { !it.isNaN() }?.toFloat() ?: Float.MAX_VALUE
        }
        if (project != null) pickOrder[0] = cur to order
        return order
    }
    LaunchedEffect(prompt) {
        androidx.compose.runtime.withFrameNanos { }   // the board is laid out
        (prompt as? Prompt.PickModel)?.let { if (focusCtl.project != null) pickOrderOf(it) }
    }
    // APP-214: the arrows and Tab: previews the next model ([step] 1) or the one before (-1) and brings it into view, as a tap on it does
    fun nextModel(step: Int = 1): Boolean {
        val cur = prompt as? Prompt.PickModel ?: return false
        val id = pickStep(pickOrderOf(cur), previewId, step) ?: return false
        Sounds.tapped(); select(id, tapped = true); noteHold = false
        view.model(id)?.let { cam.centre(it.atX, it.atY) }
        return true
    }
    fun bar(cmd: Cmd): Boolean {
        val cur = prompt as? Prompt.PickAction ?: return false
        if (!quiet() || pendingMove != null || s.prompt !== cur) return false
        // APP-182: the target row, also while another choice shows in it (the Classic layout lists its attacks in its panel)
        when (cmd) {
            Cmd.SHOOT, Cmd.FIGHT -> return hudLayout && openTargets(TargetKind.ATTACKS)
            Cmd.CHARGE -> return hudLayout && openTargets(TargetKind.CHARGE)
            Cmd.ACT -> return hudLayout && openTargets(TargetKind.CASTS)
            else -> if (pointAim != null || targeting != null) return false
        }
        fun dash(on: Boolean) { moveIntent = true; setDashMode(on); cam.send("focus", (if (on) cur.dashBudget else cur.moveBudget).toFloat()) }
        when {
            cmd == Cmd.MOVE && !dashOn(cur) && cur.moveCells.isNotEmpty() && cur.retreatCells.isNotEmpty() -> { moveIntent = true; toggleRetreat(cur) }
            cmd == Cmd.MOVE && (cur.moveCells.isNotEmpty() || cur.retreatCells.isNotEmpty()) -> dash(false)
            cmd == Cmd.DASH && cur.dashCells.isNotEmpty() -> dash(!dashOn(cur))
            cmd == Cmd.INFO -> sheetId = cur.active.id
            cmd == Cmd.END -> s.endActivation()
            else -> return false
        }
        return true
    }
    fun onKey(k: KeyCommand): Boolean {
        if (optionsOpen || rulesOpen || deedsOpen || explainItems != null) return false
        if (menuOpen) return k.cmd == Cmd.CANCEL && back()
        return when (k.cmd) {
            Cmd.CANCEL -> back()
            Cmd.CONFIRM -> confirm()
            Cmd.CHOICE -> choices.invoke(k.n).also { if (it) Sounds.tapped() }
            Cmd.NEXT -> nextModel()
            Cmd.HIGHER, Cmd.LOWER -> eyeNow == null && step(k.cmd == Cmd.HIGHER)
            Cmd.SKIP -> {
                if (s.pausing || endNote != null) skipPause() else if (!landDice()) play?.let { s.skipFx(it.fx.id); play = null }
                true
            }
            Cmd.UNDO -> if (s.canUndo) { s.undone()?.let(onSwap); true } else false
            else -> bar(k.cmd).also { if (it) Sounds.tapped() }
        }
    }
    SideEffect { router[0] = { onKey(it) } }
    LaunchedEffect(prompt, menuOpen, optionsOpen, rulesOpen, deedsOpen, explainItems, sheetId, targeting) { runCatching { keyFocus.requestFocus() } }

    // APP-101: a tap on a model also puts it in the middle of the map, unless an action plays (the camera follows that) or the tap aims at it
    fun tapMap(p: Pos, id: Int?, at: androidx.compose.ui.geometry.Offset) {
        if (tapeOn) return   // APP-190: while it is on the table is only measured
        if (noteHold && endNote != null) { skipPause(); return }   // APP-187: this tap only ends the note
        if (sheetId != null && barCovered[0] && s.prompt is Prompt.PickModel) { sheetId = null; return }   // APP-186: the row and the stat panel come back, the same model selected
        val free = !acting && !s.pausing && !diceRolling && pointAim == null && targetNow() == null
        val aiming = armed != null || castSpell != null; val targets = attackable
        val note = endNote
        tap(p, id, at)
        if (endNote === note) endNote = null   // APP-185: the end of an Activation is told until your next tap
        if (free && targetNow() == null && centresOn(id, aiming, targets, armed != null)) view.model(id!!)?.let { cam.centre(it.atX, it.atY) }
    }

    BoxWithConstraints(Modifier.fillMaxSize().systemBarsPadding().displayCutoutPadding()
        .testTag("game.root").clocksTaps(clock.takeIf { Settings.showTimings }).secondaryCancel { back() }
        .onPreviewKeyEvent { e ->
            val k = keyCommand(e.key)
            if (k == null || e.isCtrlPressed || e.isAltPressed || e.isMetaPressed) false
            else if (e.type == KeyEventType.KeyDown) router[0]?.invoke(k) == true
            // a focused button presses on the key's way up: Space and Enter are taken then too
            else k.cmd == Cmd.SKIP || k.cmd == Cmd.CONFIRM || k.cmd == Cmd.NEXT
        }
        .focusRequester(keyFocus).focusable()) {
    // APP-119: a wide PC window has the two forces at the left and the roll history at the right, always
    val pc = hudLayout && maxWidth >= PcLayout.MIN_WIDTH && maxWidth > maxHeight
    val sideKeys = hasKeyboard()
    CompositionLocalProvider(LocalKeyHints provides (pc && sideKeys)) {
    Row(Modifier.fillMaxSize()) {
    if (pc) PcRoster(view, sheetId ?: hoverId ?: hoverFoe ?: previewId, onPick = { id -> sheetId = id; id?.let { view.model(it) }?.let { cam.centre(it.atX, it.atY) } },
        modifier = Modifier.width(PcLayout.RAIL).fillMaxHeight())
    BoxWithConstraints(Modifier.weight(1f).fillMaxHeight()) {
        val wide = pc || maxWidth > maxHeight
        val screenW = maxWidth; val screenH = maxHeight   // the HUD's own boxes cannot read the constraints' scope (APP-48)
        // APP-49: the bands the HUD covers, kept out of the camera's framing (the Classic layout has panels beside the map, not over it)
        val promptShown = hudLayout && promptOpen && !menuOpen && prompt.inSheet() && placing == null
        // APP-184: a panel never lies over another from the same side. The model sheet hides what shares its side (in portrait the
        // bar, the deployment row and the target row), which comes back when it closes; one that opens later closes it, and
        // a prompt to answer always wins
        val sheetUp = hudLayout && sheetId != null && !pc && !(promptShown && HudLayout.sheetCovers(HudPanel.PROMPT, wide))
        fun covered(panel: HudPanel) = sheetUp && HudLayout.sheetCovers(panel, wide)
        val sheetSides = !pc && HudLayout.sheetCovers(HudPanel.PROMPT, wide)   // portrait: the sheet and the prompts share the bottom
        LaunchedEffect(promptShown, sheetId, sheetSides) { if (promptShown && sheetSides) sheetId = null }
        LaunchedEffect(prompt is Prompt.Deploy) { if (!pc && HudLayout.sheetCovers(HudPanel.DEPLOY, wide) && prompt is Prompt.Deploy) sheetId = null }
        LaunchedEffect(targeting) { if (targeting != null && !pc && (targeting.picking || sheetSides)) sheetId = null }
        SideEffect { pcNow[0] = pc; rowCovered[0] = covered(HudPanel.TARGETS); barCovered[0] = covered(HudPanel.DEPLOY) }
        // APP-188: while a placement waits, its bar (✕ and ✔) takes the place of the row, or of the Altar's prompt sheet
        val placeShown = placing != null && !menuOpen && !covered(HudPanel.PLACE)
        // APP-182: while a target is chosen, its row takes the action bar's place; a question to answer does not wait for the note of the last action
        val targetShown = targeting != null && !menuOpen && (quiet() || targeting.kind == TargetKind.ANSWER) && !covered(HudPanel.TARGETS)
        // APP-159: in portrait the scoreboard is at the top centre, under the ☰ row and the camera bar (under the pause screen and the full-screen
        // roll history it is not drawn); placed before the map's own overlays, since the stat panel, the calculation bars and the roll strip start under it
        hudRects.layoutTick   // read: the ☰ row, the camera bar and the scoreboard move these pieces when they change size
        val counterShown = wide || (!menuOpen && !historyOpen)
        val counterAt = HudLayout.counterTop(wide, hudRects.rects["hud-top"]?.bottom?.dp, hudRects.rects["hud-camera"]?.bottom?.dp)
        // its bottom edge, which the bars and the roll strip clear
        val counterUnder = counterAt?.takeIf { counterShown }?.let { at -> at + (hudRects.rects["hud-score"]?.let { (it.bottom - it.top).dp } ?: HudLayout.COUNTER_HEIGHT) }
        // APP-236: while you pick a model, the deployment row's panel lists those that can still activate (APP-96: while you deploy, those to place);
        // it takes the bottom instead of the prompt sheet (in landscape too, APP-254)
        val pickShown = hudLayout && !menuOpen && prompt is Prompt.PickModel && quiet() && !(noteHold && endNote != null) && !covered(HudPanel.DEPLOY)
        val rowShown = pickShown || hudLayout && !menuOpen && prompt is Prompt.Deploy && !covered(HudPanel.DEPLOY) && placing == null
        // APP-186, APP-197: the small panel stands at the side away from the unit (APP-254: at the top centre in landscape) and waits while a full sheet or the roll history is open; what is chosen
        // on the table during your Activation closes it (the wide PC window has the unit's sheet in its list at the left)
        val choosing = targeting != null || pointAim != null || pendingMove != null || lifted || placing != null
        LaunchedEffect(choosing) { if (choosing) statId = null }
        val statHandle = HudLayout.rollTop(screenW, HudLayout.STRIP_WIDTH, hudRects.rects["hud-top"]?.right?.dp, hudRects.rects["hud-top"]?.bottom?.dp, hudRects.rects["hud-camera"]?.left?.dp, hudRects.rects["hud-camera"]?.bottom?.dp)
        val statTop = if (wide) HudLayout.statTopWide(hudRects.rects["hud-top"]?.bottom?.dp, statHandle)
            // under the roll strip while it shows, and the roll history's handle
            else maxOf(counterUnder ?: HudLayout.INSET_TOP_PORTRAIT.dp, hudRects.rects["hud-roll"]?.takeIf { rollOn && !it.isEmpty }?.bottom?.dp ?: 0.dp) + HistoryDrawer.HANDLE_HEIGHT + 8.dp
        // APP-254: in landscape it ends over the scoreboard, which the row of units lifts
        val statH = HudLayout.statHeight(screenH, wide).let { h -> if (!wide) h else
            minOf(h, (hudRects.rects["hud-score"]?.takeIf { !it.isEmpty }?.top?.dp ?: screenH) - HudLayout.SHEET_GAP - statTop).coerceAtLeast(80.dp) }
        // APP-254: the dice and the odds stand under it there, or in its place where they have no room
        val statYields = wide && !HudLayout.statLeavesRoom(statTop + statH,
            HudLayout.STRIP_GUESS.takeIf { rollOn }?.let { g -> maxOf(g, hudRects.rects["hud-roll"]?.takeIf { !it.isEmpty }?.let { (it.bottom - it.top).dp } ?: g) },
            hudRects.rects["hud-calc"]?.takeIf { !it.isEmpty }?.let { (it.bottom - it.top).dp },
            screenH - if (rowShown) HudLayout.deployRoom() else HudLayout.INSET_BOTTOM.dp)
        val statModel = statId?.takeIf { !statYields && hudLayout && !pc && !menuOpen && !promptShown && sheetId == null && !historyOpen && !(noteHold && endNote != null) && statFits(prompt, choosing, quiet()) }
            ?.let { view.model(it) }?.takeIf { it.alive }
        val statBottom = if (pickShown) HudLayout.deployRoom() else HudLayout.statBottom(prompt is Prompt.PickAction)
        val lastSide = remember { arrayOfNulls<SlideEdge>(1) }
        fun sideFor(id: Int): SlideEdge {
            val at = focusCtl.project?.invoke(listOf(id)).orEmpty().map { with(density) { it.first.toDp().value.toDouble() to it.second.toDp().value.toDouble() } }
            return HudLayout.panelSide(tc.engine.play.ScreenRect.around(at, STAT_CLEAR), wide, screenW, screenH, lastSide[0]) { HudLayout.statRect(it, screenW, screenH, statTop, statBottom, wide, statH) }.also { lastSide[0] = it }
        }
        // picked as the model is selected, so the camera centres it in the room the panel leaves; the board's camera is not read into this composition
        var statSide by remember(statModel?.id, wide, screenW, screenH, pickShown) {
            mutableStateOf(statModel?.let { m -> androidx.compose.runtime.snapshots.Snapshot.withoutReadObservation { sideFor(m.id) } } ?: lastSide[0]?.takeIf { it in HudLayout.statSides(wide) } ?: HudLayout.edgeOf(HudPanel.STATS, wide))
        }
        // and again whenever the map moves under it
        LaunchedEffect(statModel?.id, wide, screenW, screenH, hd, statTop, statBottom, pickShown) { statModel?.id?.let { id -> snapshotFlow { sideFor(id) }.collect { statSide = it } } }
        fun statAt(side: SlideEdge) = statModel != null && statSide == side
        // APP-254: a unit read in landscape while the camera is locked on another may stand under the panel: the camera goes to it
        LaunchedEffect(statModel?.id, wide) {
            val m = statModel?.takeIf { wide && lockId != null && lockId != it.id && !cam.freed } ?: return@LaunchedEffect
            val at = focusCtl.project?.invoke(listOf(m.id)).orEmpty().map { with(density) { it.first.toDp().value.toDouble() to it.second.toDp().value.toDouble() } }
            if (tc.engine.play.ScreenRect.around(at, STAT_CLEAR)?.overlaps(HudLayout.statRect(SlideEdge.TOP, screenW, screenH, statTop, 0.dp, wide, statH)) == true) { cam.freed = true; cam.centre(m.atX, m.atY) }
        }
        val promptH = HudLayout.promptHeight(screenH)
        // APP-180, APP-184: in landscape these are panels at the sides, not bands along the bottom: what they take of the width at the left and the right
        val promptSideW = HudLayout.promptSideWidth(screenW)
        val sideLeft = if (!wide) 0.dp else if (promptShown) promptSideW + 6.dp else 0.dp
        val sheetRight = if (wide && sheetUp) HudLayout.sheetWidth(screenW) + HudLayout.SHEET_GAP else 0.dp
        val barRoom = if (wide) HudLayout.INSET_BOTTOM else HudLayout.INSET_BOTTOM_PORTRAIT
        val hudInsets = if (hudLayout) tc.engine.play.ViewInsets.of(screenW.value.toDouble(), screenH.value.toDouble(), sideLeft.value.toDouble(),
            if (statAt(SlideEdge.TOP)) (statTop + statH).value.toDouble() else if (wide) HudLayout.INSET_TOP else HudLayout.INSET_TOP_PORTRAIT, sheetRight.value.toDouble(),
            if (placeShown) maxOf(barRoom, HudLayout.PLACE_ROOM.value.toDouble()) else if (targeting != null) HudLayout.TARGET_ROOM.value.toDouble() else if (statAt(SlideEdge.BOTTOM)) (statBottom + statH).value.toDouble() else if (rowShown) HudLayout.deployRoom().value.toDouble() else if (promptShown && !wide) promptH.value + 6.0 else barRoom)
            else tc.engine.play.ViewInsets.NONE
        // APP-254: in landscape these lie over the map's edges on the 2D map, whose edge may then be moved in as far as them
        val overMap = if (!hudLayout || !wide) 0f to 0f else (if (statAt(SlideEdge.TOP)) (statTop + statH) / screenH else 0f) to (if (prompt is Prompt.Deploy || pickShown) HudLayout.deployRoom() / screenH else 0f)
        // The map is limited by the screen height, so the side panels can take the spare width: menu (with the log as a tab) left, dice results right.
        val leftWidth = (maxWidth * 0.21f).coerceIn(224.dp, 272.dp)
        val rightWidth = (maxWidth * 0.16f).coerceIn(176.dp, 224.dp)
        val moveOf = (prompt as? Prompt.PickAction)?.active?.def?.move ?: 0
        val routeDraw: RouteDraw? = if (acting) null else pendingMove?.takeIf { it.path == null }?.let { pm -> RouteDraw(pm.from, pm.cells, pm.cells.size, "${pm.cost}\"", ladders = s.state.board.laddersOn(listOf(pm.from) + pm.cells)) }
            ?: shownOption?.takeIf { it.route != null }?.let { o -> RouteDraw((prompt as Prompt.PickAction).active.pos, o.route!!, o.routeSplit, "${o.need}\"", ladders = s.state.board.laddersOn(listOf(prompt.active.pos) + o.route!!)) }
            // APP-119: the way to the cell under the mouse, faded
            ?: hoverRoute?.takeIf { hoverTo != null }?.cells?.let { cells -> RouteDraw((prompt as Prompt.PickAction).active.pos, cells, cells.size, "${hoverRoute.cost}\"", faded = true, ladders = s.state.board.laddersOn(listOf(prompt.active.pos) + cells)) }
            // APP-40: the enemy's charge at your Skirmisher, while you decide whether (and where) it evades
            ?: (prompt as? Prompt.EvadeChoice)?.takeIf { it.chargePath.size > 1 }?.let { e -> RouteDraw(e.chargePath.first(), e.chargePath.drop(1), e.chargeSplit, "${e.chargeNeed}\"", arrow = true) }
            ?: (prompt as? Prompt.EvadeWhere)?.takeIf { it.chargePath.size > 1 }?.let { e -> RouteDraw(e.chargePath.first(), e.chargePath.drop(1), e.chargePath.size - 1, "", arrow = true, faded = true) }
        // What the ground does (Difficult and Dangerous ground, cover, sheer edges; the heights always show, APP-205) is shown only while the player is planning a move: a Move or Dash button was
        // pressed, a route waits for confirmation, a Charge is locked in, a charge can wrap round its target, or a unit's reach is being previewed. The ? key shows it too.
        val showProps = tc.engine.play.TerrainView.propsVisible(prompt, armed, pendingMove != null, moveIntent, legend, preview != null)
        // the area and models the armed attack or ACTION would affect, as the engine works them out (drawn on the token layer, not in `overlays`)
        val armedCast0 = (prompt as? Prompt.PickAction)?.casts?.firstOrNull { it.action == armed }
        val armedArea = (if (pointAim != null) pointPv?.area else null) ?: shownOption?.area ?: armedCast0?.area
        val areaDraw = armedArea?.takeIf { !acting }?.let { a -> AreaDraw(a.cells, a.center, a.radius, a.rows.associate { it.id to it.mine }, a.scatterAt, a.blast, blastMarks(a)) }
        // Dragging the active unit's base: the ghost settles on the reachable spot nearest the finger and its route waits for ✔ like a tapped move.
        // A held model (lift-to-move) follows a drag that starts anywhere on the table, and lifting the finger puts it down.
        val dragCtl0: DragCtl? = (prompt as? Prompt.PickAction)?.takeIf { targeting == null }?.let { pa ->
            val mm = moveMode(pa)
            if (mm.cells.isEmpty()) null
            else if (mm.retreat) DragCtl(pa.active.id, ghost, onMove = { x, y -> placeGhost(pa, x, y) }, onEnd = { if (lifted) { lifted = false; tapNote = "" } }, held = lifted)
            // MOVE-14: the model lays the first ghost, a ghost is carried on; the ranges and the later ghosts are measured when the finger lifts
            else DragCtl(pa.active.id, null, onMove = { x, y -> if (s.prompt === pa) dragPath(mm, x, y) },
                onEnd = { if (lifted) { lifted = false; tapNote = "" }; grabbed = null; ghosts.lay({ pendingMove?.path?.let { settle(it) } }) { if (pendingMove?.path != null) setPath(it) }
                    pendingMove?.path?.ghosts?.lastOrNull()?.let { g -> g.inches().let { raise(Pos(kotlin.math.floor(it.x).toInt(), kotlin.math.floor(it.y).toInt(), g.up)) } } }, held = lifted,
                ghostAt = { o -> pathDraw?.let { d -> d.ghostAt(o)?.let { i -> i to d.path.ghosts[i].inches() } } }, onGrab = { grabbed = it })
        } ?: placing?.let { pl ->
            // APP-188: the ghost that waits for ✔ can still be dragged; the rest of the table pans as always
            DragCtl(pl.model?.id ?: GUN_TOKEN, ghost ?: pl.snap, onMove = { x, y -> when (pl.kind) {
                    PlaceKind.MODEL -> s.ask(Ask.deploySnap(pl.model!!, x, y, levelAt(x, y))) { if (placing === pl) ghost = it }
                    PlaceKind.BATTERY -> s.ask(Ask.batterySnap(x, y)) { if (placing === pl) ghost = it }
                    PlaceKind.ALTAR -> { ghost = (s.prompt as? Prompt.DeployAltar)?.let { altarSnap(it.anchors, x, y) } }
                } },
                onEnd = { ghost?.let { place(pl.kind, pl.model, it) } }, startOk = { false }, onCancel = { ghost = null },
                ghostAt = { o -> if (pl.grabs(o)) 0 to androidx.compose.ui.geometry.Offset(pl.snap.x, pl.snap.y) else null })
        } ?: (prompt as? Prompt.DeployAltar)?.let { da ->
            // APP-188: as a gun battery: a drag that starts on a cell it may take carries the Altar
            DragCtl(GUN_TOKEN, ghost, onMove = { x, y -> ghost = altarSnap(da.anchors, x, y) }, onEnd = { ghost?.let { if (s.prompt === da) place(PlaceKind.ALTAR, null, it) }; ghost = null },
                startOk = { o -> Pos(kotlin.math.floor(o.x).toInt(), kotlin.math.floor(o.y).toInt()) in da.anchors }, onCancel = { ghost = null })
        } ?: (prompt as? Prompt.Deploy)?.let { dp ->
            // APP-57: a drag that starts on a green cell carries the model being deployed; lifting the finger leaves it there for ✔, as a tap does (APP-188)
            if (dp.placesBattery(gunPicked)) DragCtl(GUN_TOKEN, ghost, onMove = { x, y -> if (s.prompt === dp) s.ask(Ask.batterySnap(x, y)) { if (s.prompt === dp) ghost = it } },
                onEnd = { ghost?.let { g -> if (s.prompt === dp) place(PlaceKind.BATTERY, null, g) }; ghost = null },
                startOk = { o -> Pos(kotlin.math.floor(o.x).toInt(), kotlin.math.floor(o.y).toInt()).let { it in dp.batteryAnchors } }, onCancel = { ghost = null })
            else (selected?.takeIf { it in dp.remaining } ?: dp.remaining.firstOrNull())?.let { m ->
                val zone = dp.zoneOf(m)
                DragCtl(m.id, ghost, onMove = { x, y -> if (s.prompt === dp) s.ask(Ask.deploySnap(m, x, y, levelAt(x, y))) { if (s.prompt === dp) ghost = it } },
                    onEnd = { ghost?.let { g -> if (s.prompt === dp && g !== barred) place(PlaceKind.MODEL, m, g) }; ghost = null },
                    startOk = { o -> shown(o.x, o.y) in zone }, onCancel = { ghost = null })
            }
        }
        // APP-190: while the tape is on every drag on the table lays it; a ghost that waits for ✔ stays where it is
        fun tapeSpot(o: androidx.compose.ui.geometry.Offset, id: Int?): TapeSpot =
            TapeSpot(o.x, o.y, shown(o.x, o.y), id ?: modelUnder(s.state.board, s.view.models, o.x, o.y, cutNow)?.id)
        val dragCtl: DragCtl? = if (!tapeOn) dragCtl0 else DragCtl(dragCtl0?.from, dragCtl0?.ghost, onMove = { _, _ -> }, onEnd = {}, held = dragCtl0?.held == true, startOk = dragCtl0?.startOk,
            tape = TapeDrag({ o, id -> tapeSpot(o, id).let { tapeSpots = it to it } }, { o, id -> tapeSpots = tapeSpots?.copy(second = tapeSpot(o, id)) }))
        // APP-252: the ghost of the model a place is chosen for, from the first touch until it stands there or ✕
        val placeDraw: PlaceDraw? = (dragCtl0?.takeIf { it.startOk != null }?.let { c -> c.ghost?.let { c.from to it } } ?: settling?.let { it.model?.id to it.snap }?.takeIf { (id, _) -> view.models.any { it.id == id && it.pos.x < 0 } })
            ?.let { (id, at) -> view.models.firstOrNull { it.id == id }?.let { m -> remember(m, at, at === barred, s.state.board) { PlaceDraw(m, at, at === barred, s.state.board) } } }
        // APP-96: a model carried out of the deployment row. Over a cell of its zone its ghost settles there (the same snap as APP-57's drag); over
        // any other cell the ghost is red (APP-252) and a short note says why; over the row itself nothing. The lift leaves the ghost standing for ✔ (APP-188), or
        // the token in the row.
        val rowDragCtl = RowDrag(
            onStart = { m -> if ((s.prompt as? Prompt.Deploy)?.remaining?.contains(m) == true) { selected = m; gunPicked = false; rowDrag = m.id; ghost = null; tapNote = "" } },
            onMove = { m, w ->
                rowFinger = w
                val dp = s.prompt as? Prompt.Deploy
                val t = w?.let { focusCtl.toTable?.invoke(it) }
                if (dp == null || m !in dp.remaining || t == null) ghost = null
                else if (shown(t.x, t.y) in dp.zoneOf(m)) { s.ask(Ask.deploySnap(m, t.x, t.y, levelAt(t.x, t.y))) { if (rowDrag == m.id) ghost = it }; tapNote = "" }
                else { bar(m, t.x, t.y); tapNote = Tr.t("ui.map.note.notGreen") }
            },
            onEnd = { m ->
                val dp = s.prompt as? Prompt.Deploy; val g = ghost
                rowDrag = null; rowFinger = null; ghost = null
                if (dp != null && g != null && g !== barred && m in dp.remaining) place(PlaceKind.MODEL, m, g)
            },
            onCancel = { rowDrag = null; rowFinger = null; ghost = null },
        )
        // SIM-25: the same for a gun battery carried out of the row
        val gunDragCtl = PieceDrag(
            onStart = { gunPicked = true; rowDrag = GUN_TOKEN; ghost = null; tapNote = "" },
            onMove = { w ->
                rowFinger = w
                val dp = s.prompt as? Prompt.Deploy
                val t = w?.let { focusCtl.toTable?.invoke(it) }
                if (dp == null || dp.batteries == 0 || t == null) ghost = null
                else {
                    val at = Pos(kotlin.math.floor(t.x).toInt(), kotlin.math.floor(t.y).toInt())
                    if (dp.batteryAnchors.any { at.x - it.x in 0..1 && at.y - it.y in 0..1 }) { s.ask(Ask.batterySnap(t.x, t.y)) { if (rowDrag == GUN_TOKEN) ghost = it }; tapNote = "" }
                    else { ghost = null; tapNote = Tr.t("ui.map.note.battery") }
                }
            },
            onEnd = {
                val g = ghost
                rowDrag = null; rowFinger = null; ghost = null
                if (g != null && ((s.prompt as? Prompt.Deploy)?.batteryAnchors?.contains(g.to) == true)) place(PlaceKind.BATTERY, null, g)
            },
            onCancel = { rowDrag = null; rowFinger = null; ghost = null },
        )
        // APP-96: a ✔ over each of your models placed in this deployment (the engine has no way to move one back, so the mark is the confirmation)
        val placed: Set<Int> = (prompt as? Prompt.Deploy)?.takeIf { !it.redeploy }?.let { dp ->
            val left = dp.remaining.mapTo(HashSet()) { it.id }
            view.models.filter { it.mine && it.alive && it.pos.x >= 0 && it.id !in left }.mapTo(HashSet()) { it.id }
        }.orEmpty()
        // APP-53: a long press on a model (the cell its base covers) opens its sheet
        val longPress: (Pos, Int?) -> Unit = { p, id -> if (hudLayout && !tapeOn) tapped(view.models.filter { it.alive }, p, id)?.let { sheetId = it.id } }
        // APP-89, APP-185: the one notification: the end of an Activation until the next action plays (which clears it, so it is always the newer one),
        // else the opponent's action (or a reaction in your turn) while it plays. A tap on an action's opens the acting model's sheet, on an end's skips the pause.
        // It stands in the action bar's place, so it goes as soon as the actions are yours to choose.
        val note = endNote?.takeIf { prompt !is Prompt.PickAction }?.let { Notes.of(it) } ?: Notes.of(play?.fx, prompt is Prompt.Watching, begun)
        val noteView: @Composable BoxScope.(NotePlace, Boolean) -> Unit = { at, shown ->
            val last = rememberLast(note.takeIf { shown })
            HudSlide(note != null && shown, HudLayout.edgeOf(HudPanel.NOTE, wide), Modifier.align(Alignment.BottomStart)) { last?.let { n ->
                HudNote(n, at.width, { if (n.actor == null) skipPause() else if (hudLayout) sheetId = n.actor }, Modifier.padding(start = at.start, bottom = at.bottom).hudRect("hud-note", hudRects, density))
            } }
        }
        // APP-239: kept through a look at the 3D table on the web, where painting them again is dear
        val mapPictures = if (ONE_THREAD) remember { TerrainPictures(3) } else null
        // APP-246: a tap where the terrain is cut raises the ceiling to there; the next one acts
        fun onSlice(p: Pos): Boolean = !acting && !s.pausing && !diceRolling && !tapeOn && !(noteHold && endNote != null) && raise(p)
        val board: @Composable (Modifier) -> Unit = { mod ->
            Box(mod) {
            if (hd || hdOpening) HdBoardPane(s.state.board, view, overlays, attackable, armedTarget, cam, Modifier.fillMaxSize(), { p, id, at -> tapMap(p, id, at) }, routeDraw, onHover = { p, id, at -> hover(p, id, at) }, dragCtl, cover = coverMap, auras = auraRings, insets = hudInsets, insetsNow = { hudRects.now?.invoke() ?: hudInsets }, focus = focusCtl.takeIf { hd },
                onLong = longPress,
                fx = play?.fx, fxStart = play?.startedAt, previewId = shownPreviewId, previewFocus = previewFocus,
                eye = eyeDrawn, onEyeTurn = { eyeCam = it }, onEyeAim = { p -> if (targeting != null) aimAt(p) else aimPoint(p) }, eyeAimed = pointAt, eyeRange = eyeRange,
                eyeTargets = eyeTakes, eyeSight = eyeSight, onEyeTarget = { eyeTarget(it) }, eyeGround = pointAim != null,
                deploying = (prompt as? Prompt.Deploy)?.redeploy == false, ownLeft = { tc.engine.sim.Deployment.isLeft(s.state, s.humanSide) },
                range = rangeDraw, path = pathDraw, place = placeDraw,
                followFx = followFx, flight = toFollow.takeIf { hd }, onFlightDone = { followedId = maxOf(followedId, view.flights.lastOrNull()?.id ?: 0); firedFromEye = false },
                aimedCell = aimedCell, lock = lockId.takeUnless { cam.freed }, pops = effectPops, filled = filled, marks = placed, cut = cut,
                onSlice = { p -> onSlice(p) }, blast = areaDraw?.takeIf { it.blast != null }, targets = targetDraw,
                onReady = { if (hdOpening) { hdOpening = false; hd = true } })
            if (!hd) BoardPane(
                s.state.board, view, overlays, attackable, armedTarget, legend, cam, Modifier.fillMaxSize().background(P.bg), { p, id, at -> if (id != null || pathDraw?.ghostAt(at) != null || !onSlice(p)) tapMap(p, id, at) },   // a lambda, not ::tap: references to a local function compare equal, so the board kept the first one (and its session) after Undo
                play?.fx, shownPreviewId, previewFocus, routeDraw, showProps, areaDraw, dragCtl,
                fxStart = play?.startedAt, cover = coverMap, auras = auraRings, insets = hudInsets, insetsNow = { hudRects.now?.invoke() ?: hudInsets }, over = overMap, focus = focusCtl, onLong = longPress,
                aimedCell = aimedCell, pops = effectPops, filled = filled, range = rangeDraw, path = pathDraw, place = placeDraw, marks = placed,
                onHover = { p, id, at -> hover(p, id, at) }, cut = cut, targets = targetDraw, lock = lockId.takeUnless { cam.freed }, kept = mapPictures,
            )
            }
        }
        val tools: @Composable () -> Unit = {
            MapButton("−") { cam.send("out") }
            MapButton("+") { cam.send("in") }
            MapButton("⤢") { cam.send("fit") }
            MapButton("?", active = legend) { legend = !legend }
        }
        // what the right panel inspects: a unit picked on the Units tab, the previewed unit, or the unit being aimed at
        val inspectId: Int? = when {
            tab == 2 && unitsSel != null -> unitsSel
            prompt is Prompt.PickModel && previewId != null -> previewId
            armedTarget != null -> armedTarget
            prompt is Prompt.PickAction -> prompt.active.id
            prompt is Prompt.Watching -> view.activeId
            prompt is Prompt.Deploy -> (selected?.takeIf { it in prompt.remaining } ?: prompt.remaining.firstOrNull())?.id
            else -> null
        }
        // every calculation lives along the top of the map: attack odds, charge reach, and the tests an ACTION asks for
        val armedCast = (prompt as? Prompt.PickAction)?.casts?.firstOrNull { it.action == armed }
        val calcTests: List<tc.engine.play.TestView> = pendingMove?.tests ?: ((shownOption?.tests ?: emptyList()) + listOfNotNull(armedCast?.test))
        explainItems?.let { ExplainDialog(it) { explainItems = null } }
        if (clock != null && Settings.showTimings) ClockFrames(clock)
        val timingLines = { TableTrial.lines.ifEmpty { clock?.let { it.lines + OpenClock.lines } ?: s.timingsNow().takeLast(TIMINGS_SHOWN).map { it.text() } } }
        val pageRate: @Composable (Modifier) -> Unit = { mod -> if (clock != null && !hd && Settings.showTimings) PageRate(clock, mod.padding(start = 6.dp, top = HudLayout.TOP_CLEAR)) }
        // APP-216: what 🎯 Fire's mark keeps off while a point is aimed at, in the map's dp
        val markPanels: (androidx.compose.ui.unit.Dp, androidx.compose.ui.unit.Dp) -> List<tc.engine.play.ScreenRect> = { mapW, _ ->
            fun rect(l: androidx.compose.ui.unit.Dp, t: androidx.compose.ui.unit.Dp, r: androidx.compose.ui.unit.Dp, b: androidx.compose.ui.unit.Dp) =
                tc.engine.play.ScreenRect(l.value.toDouble(), t.value.toDouble(), r.value.toDouble(), b.value.toDouble())
            // the Classic layout: only the map's own buttons at the upper right
            if (!hudLayout) listOf(rect(mapW - 52.dp, 0.dp, mapW, 200.dp))
            else buildList {
                hudRects.layoutTick   // read: a piece has moved
                for (tag in listOfNotNull("hud-top", "hud-camera", "hud-targets", "hud-calc", "hud-score".takeIf { counterShown },
                    "hud-turn".takeIf { wide }, "hud-roll".takeIf { rollOn })) hudRects.rects[tag]?.takeIf { !it.isEmpty }?.let { add(it) }
                if (statModel != null) add(HudLayout.statRect(statSide, screenW, screenH, statTop, statBottom, wide, statH))
            }
        }
        val mapWithOverlays: @Composable (Modifier) -> Unit = { mod ->
            Box(mod.watchDrag { dragging = it }) {
                board(Modifier.fillMaxSize())
                // APP-216: 🎯 Fire by the point aimed at on the table; the Eye view has its own button
                targeting?.takeIf { targetShown && it.point != null && !(hd && eyeNow != null) && prompt is Prompt.PickAction && !historyOpen && !rulesOpen && !optionsOpen && !deedsOpen && explainItems == null }?.let { t ->
                    fireWay(t.aims, t.choice)?.let { w ->
                        FireMark(focusCtl, t.point!!, waySin(w), dragging, markPanels, onFire = { if (s.prompt === prompt) fire() }, modifier = Modifier.matchParentSize())
                    }
                }
                // the 3D switch and the view's turn buttons sit on the map itself: the sidebar's button row is too narrow on a phone
                // (the tactical HUD has them all in its camera bar at the upper left instead, APP-48)
                if (!hudLayout) Column(Modifier.align(Alignment.TopEnd).padding(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = Alignment.End) {
                    // locked while an action plays: dimmed, a ring shows the time left, and a tap queues the switch (⏳) for when it ends
                    if (TABLE_3D) ViewSwitchButton(if (pendingSwitch) "⏳" else if (hd) "2D" else if (hdOpening) "3D…" else "3D", hd, play) {
                        if (acting) pendingSwitch = !pendingSwitch else show3d(!hd && !hdOpening)
                    }
                    if (hd) {
                        MapButton("⟲") { cam.send("left") }
                        MapButton("⟳") { cam.send("right") }
                        Compass(cam.yawDeg) { cam.send("home") }
                    }
                    levelSwitch?.invoke()
                }
                // APP-48: on a narrow (portrait) screen the HUD's calculation bars start right of the camera bar, so they never run under it
                // (APP-77: end left of it, now at the upper right)
                // APP-133: centred on the screen (the same inset both sides: the wider of the ☰ row and the camera bar), at most CALC_MAX wide
                // (APP-150: CALC_MAX_WIDE in landscape); on a
                // narrow screen under the ☰ row and the camera bar instead
                hudRects.layoutTick   // read: the ☰ row and the camera bar move this column when they change size
                val calcAt = if (hudLayout) HudLayout.calcPlacement(screenW, hudRects.rects["hud-top"]?.right?.dp, hudRects.rects["hud-top"]?.bottom?.dp, hudRects.rects["hud-camera"]?.bottom?.dp, wide,
                    listOfNotNull(counterUnder, hudRects.rects["hud-roll"]?.takeIf { rollOn && !it.isEmpty }?.bottom?.dp,
                        (statTop + statH).takeIf { wide && statAt(SlideEdge.TOP) }).maxOrNull())
                    else HudLayout.CalcPlacement(0.dp, 0.dp, 4.dp)
                CompositionLocalProvider(LocalCalcShape provides calcAt.shape) {
                Column(Modifier.align(Alignment.TopCenter).padding(top = calcAt.top, start = calcAt.start, end = calcAt.end).widthIn(max = calcAt.shape.max).hudRect("hud-calc", hudRects, density), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    if (tapeOn) TapeBar(tapeDraw, view.activeId?.let { view.model(it) }) { setTape(false) }   // APP-190
                    // APP-102: 👁 looks from the shooter's eyes while its target is chosen (from 2D it switches to 3D); ⤢ comes back with the target kept
                    // (the tactical HUD has it in the target row, APP-182)
                    if (!hudLayout && shootAim) MapButton(if (hd && eyeNow != null) "⤢" else "👁") {
                        if (hd && eyeNow != null) eyeCam = null
                        else {
                            show3d(true)
                            eyeCam = s.state.active?.let { m ->
                                val at = armedTarget ?: nearestOf(eyeTargetIds.toList(), view)
                                runCatching { s.state.models.firstOrNull { it.id == at }?.let { tc.engine.play.EyeCamera.lookingAt(s.state, m, it) } ?: tc.engine.play.EyeCamera.start(s.state, m) }.getOrNull()
                            }
                        }
                    }
                    shownOption?.let { o ->
                        val open = Modifier.clickable { if (o.explain.isNotEmpty()) explainItems = o.explain }
                        if (o.route != null) ChargeBar(o, moveOf, open)
                        if (o.stats != null) OddsBar(o, view, open)
                        // the Cover modifier, visible without opening the calculation (APP-23)
                        if (o.cover) Pill(if (o.coverIgnored) Tr.t("ui.map.cover.ignored") else Tr.t("ui.map.cover.target"), P.gold, modifier = open)
                        // APP-7 G6: the chances if a table choice is taken (Blessing Markers, the opponent's Blood Markers); the bar above assumes none
                        for (c in o.choices) Pill(c, P.bone, modifier = open)
                        // APP-7 G2: the later shots of an AUTOMATIC weapon, and who each goes at
                        for (c in o.autoShots) Pill(c, P.bone, modifier = open)
                    }
                    // a spell or ACTION that makes an attack (Burning Inferno, Fool's Reward, Hellfire Spit, Light of Samael, a Slavemaster command)
                    armedCast?.let { c ->
                        val open = Modifier.clickable { if (c.explain.isNotEmpty()) explainItems = c.explain }
                        if (c.stats != null) OddsBar(tc.engine.play.Option(c.action, c.label, null, c.action.targetId.takeIf { it >= 0 }, spellName(c.action.spell), stats = c.stats), view, open)
                    }
                    armedArea?.let { a -> AreaBar(a, view, Modifier.clickable { explainItems = if (pointAim != null) listOf(a.explain) else armedOption?.explain ?: armedCast?.explain ?: listOf(a.explain) }) }
                    if (coverNote != null && !acting) Pill(coverNote, P.gold)
                    // MOVE-9: a rule makes this model's Dash area smaller than its Move area: say which
                    (prompt as? Prompt.PickAction)?.dashLimit?.takeIf { dashOn(prompt) && !acting && pointAim == null && armed == null }?.let {
                        Text("⚡ $it", color = P.amber, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.background(P.iron.copy(alpha = 0.9f)).padding(horizontal = 6.dp, vertical = 3.dp))
                    }
                    TestsBar(calcTests, Modifier.clickable { calcTests.mapNotNull { it.explain }.takeIf { it.isNotEmpty() }?.let { explainItems = it } })
                } }
                // APP-39: in the Classic layout the timings lie on the map (the HUD draws them over its own pieces, below)
                if (!hudLayout) pageRate(Modifier.align(Alignment.TopCenter))
                if (!hudLayout && Settings.showTimings) TimingsPanel(timingLines(), Modifier.align(Alignment.CenterStart)) { TableTrial.copied = true }
                // APP-185: in the Classic layout the notification lies on the map (the HUD draws it over its own pieces, below)
                if (!hudLayout) BoxWithConstraints(Modifier.fillMaxSize()) {
                    val w = minOf(HudLayout.NOTE_MAX, maxWidth - HudLayout.NOTE_EDGES)
                    noteView(NotePlace((maxWidth - w) / 2, w, 8.dp), true)
                }
                // Aim at a point (APP-6) in the Classic layout (the tactical HUD aims in the target row, APP-182): the point ACTIONs the active model can take now, then the aimed cell with its odds or the reason it is refused
                if (pendingMove == null && !acting && prompt is Prompt.PickAction && pointActs.isNotEmpty() && !hudLayout) {
                    val aim = pointAim
                    if (aim == null) Column(Modifier.align(Alignment.BottomStart).padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        pointActs.forEach { pa ->
                            Text(Tr.t("ui.map.aim.at", "name" to pa.name), color = P.gold, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                                modifier = Modifier.panel(false).clickable { armed = null; castSpell = null; lifted = false; pointAim = pa; pointAt = null; pointPv = null; pointSin = 1; pointLocked = false; tapNote = Tr.t("ui.map.aim.tap") }
                                    .padding(horizontal = 10.dp, vertical = 8.dp))
                        }
                    } else Row(
                        Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp, start = 8.dp, end = 8.dp).panel(true).padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        val pv = pointPv; val at = pointAt
                        Column(Modifier.weight(1f, fill = false)) {
                            Text("◎ ${aim.name}" + (at?.let { " → ${it.x},${it.y}" } ?: ""), color = P.bone, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val line = when {
                                // APP-166: a blast can also be aimed at a model
                                at == null && !aim.rend -> Tr.t("ui.map.aim.orEnemy") + (aim.range?.let { " · ≤ $it\"" } ?: "")
                                at == null -> (aim.range?.let { Tr.t("ui.map.aim.pointIn", "range" to it) } ?: Tr.t("ui.map.aim.point"))
                                pv == null -> "…"
                                !pv.legal -> "✕ " + (pv.reason ?: Tr.t("ui.map.aim.notHere"))
                                pv.hit != null -> Tr.t("ui.map.aim.hit", "chance" to Tr.pct(pv.hit!!, 0)) + (if (pv.longRange) " · " + Tr.t("ui.map.aim.long") else "") + " · " + Tr.n("ui.map.aim.caught", pv.area?.rows?.size ?: 0)
                                else -> Tr.n("ui.map.aim.line", pv.area?.rows?.size ?: 0)
                            }
                            Text(line, color = if (pv != null && !pv.legal) P.crimson else P.ash, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 260.dp))
                        }
                        // the Sin Markers to remove (Rend the World) or to pay (Burning Inferno, RULES-15: 1 to 3, the blast's inches)
                        if (aim.maxSin > 1) {
                            IconBtn("−", { aimPoint(at, (pointSin - 1).coerceAtLeast(1)) }, enabled = at != null && pointSin > 1, size = 32)
                            Text("☠$pointSin", color = P.gold, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            IconBtn("+", { aimPoint(at, (pointSin + 1).coerceAtMost(aim.maxSin)) }, enabled = at != null && pointSin < aim.maxSin, size = 32)
                        }
                        // APP-13 phase 4: look from the model's eyes (from 2D it switches to 3D); tap again to come back to the table with the point kept
                        IconBtn(if (eyeCam != null) "⤢" else "👁", {
                            if (!hd) show3d(true)      // the Eye view lives in the 3D view: from the 2D map it switches to 3D
                            eyeCam = if (eyeCam != null) null else s.state.active?.let { m -> runCatching { tc.engine.play.EyeCamera.start(s.state, m, at) }.getOrNull() }
                        }, color = P.gold, size = 36)
                        IconBtn("✕", { pointAim = null; pointAt = null; pointPv = null; eyeCam = null; tapNote = "" }, color = P.crimson, size = 36)
                        IconBtn("✔", { confirmAim() },
                                enabled = pv?.legal == true, color = P.moss, size = 36)
                    }
                }
                // APP-188: a placement waits for ✔ in the action bar's place (in landscape between the Turn panel and the scoreboard), with what the spot is
                val spotCover: List<tc.engine.play.CoverMark> = rememberAsk(s, prompt, placing, initial = emptyList()) { placing?.let { pl -> pl.model?.let { Ask.cover(it.id, pl.snap.to) } } }
                val shownPlace = rememberLast(placing)
                HudSlide(placeShown, HudLayout.edgeOf(HudPanel.PLACE, wide), Modifier.align(Alignment.BottomCenter)) { shownPlace?.let { pl ->
                    val mv = pl.model?.let { view.model(it.id) }
                    val name = when (pl.kind) {
                        PlaceKind.MODEL -> "${mv?.name ?: pl.model?.def?.name} · ${mv?.baseMm ?: 0} mm"
                        PlaceKind.BATTERY -> Tr.t("ui.builder.battery") + " · ${tc.engine.sim.BATTERY_MM} mm"
                        PlaceKind.ALTAR -> ruleName("Altar of Torment")
                    }
                    HudPlaceBar(name, placeText(s.state.board, tc.engine.sim.Deployment.isLeft(s.state, s.humanSide), pl.snap, spotCover, mv?.baseMm ?: 0, mv?.heightMm ?: 0), tapNote,
                        onInfo = if (hudLayout && mv != null) ({ sheetId = mv.id }) else null, onCancel = { cancelPlace() }, onOk = { confirmPlace() },
                        modifier = Modifier.padding(start = if (wide && hudLayout) HudLayout.COUNTER_WIDTH + 12.dp else 8.dp, end = if (wide && hudLayout) HudLayout.COUNTER_WIDTH + 12.dp else 8.dp, bottom = 8.dp).hudRect("hud-place", hudRects, density))
                } }
                // APP-84: it slides up from the bottom and back down, showing the last move while it goes
                val shownMove = rememberLast(pendingMove)
                HudSlide(pendingMove != null, HudLayout.edgeOf(HudPanel.MOVE, wide), Modifier.align(Alignment.BottomCenter)) { shownMove?.let { pm ->
                    // The movement prompt shows only the move, with Cancel and OK. Black Heart is armed where the activation's
                    // options are (the BLACK HEART card in the side panel), or asked at the roll itself. The text takes what room
                    // is left after the two icons, so OK and Cancel always show, on a narrow phone too.
                    Row(
                        Modifier.padding(bottom = 8.dp, start = 8.dp, end = 8.dp).panel(true).padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        val rough = pm.cells.distinct().count { s.state.board.isDifficult(it) }
                        val dashing = pm.action is Action.Dash || pm.path?.dash == true
                        Column(Modifier.weight(1f, fill = false)) {
                            Text((if (dashing) "⚡ " else if (pm.action is Action.Retreat) "↩ " else "👣 ") + "${pm.cost}\"" + (if (rough > 0) " · " + Tr.t("ui.map.rough", "n" to rough) else ""), color = P.bone, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (pm.notes.isNotEmpty()) Text("⚠ " + pm.notes.joinToString(" · "), color = P.amber, fontSize = 10.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 260.dp))
                        }
                        IconBtn("✕", { pendingMove = null }, color = P.crimson, size = 36)
                        IconBtn("✔", { confirmMove(pm) }, enabled = pm.action != null, color = P.moss, size = 36)
                    }
                } }
            }
        }
        val side: @Composable (Modifier) -> Unit = { mod ->
            Sidebar(
                s, prompt, view, selected, { gunPicked = false; selected = it; placing = null }, dashOn(prompt), { on ->
                    moveIntent = true
                    setDashMode(on)
                    // Move or Dash pressed: bring the active unit and its reach into view
                    (s.prompt as? Prompt.PickAction)?.let { pa -> cam.send("focus", (if (on) pa.dashBudget else pa.moveBudget).toFloat()) }
                },
                armed, { armed = it }, castSpell, { castSpell = it }, tapNote, tab, { tab = it }, onExit, mod,
                previewId, { previewId = it; statId = it; tappedPreview = null }, preview, showLogTab = true, tools = tools, unitsSel = unitsSel, setUnitsSel = { unitsSel = it },
                sinPick = sinPick, setSinPick = { sinPick = it },
                onUndo = { s.undone()?.let(onSwap) }, onRestart = { s.restarted()?.let(onSwap) },
                endText = endNote?.takeIf { it.pauseMs > 0 && prompt is Prompt.Watching }?.text,
                onBlackHeart = { heartTick++; pendingMove?.let { pm -> withFreshTests(pm) } },
                onAttack = { attack(it) }, gunPicked = gunPicked, pickGun = { gunPicked = true; tapNote = ""; placing = null }, placing = placing != null,
            )
        }
        // APP-149: the pieces are measured against this box's own coordinates (onPlaced runs in the layout pass, before any piece's
        // onGloballyPositioned), not a saved origin that could be a frame stale while the bars and cutout padding go away
        if (hudLayout) Box(Modifier.fillMaxSize().onPlaced { hudRects.box = it }) {
            // APP-28 H1, the tactical HUD shell: the map fills the screen; a thin top bar holds ☰ (the pause screen, APP-140) and the turn.
            // Your Activation's choices are the action bar (H3; Attack, Charge and Act choose a target in the row, APP-182), every other choice the prompt sheet at
            // the bottom (H4); there is no game panel (APP-139): `hudRoute` gives every prompt its place.
            mapWithOverlays(Modifier.fillMaxSize())
            val compactRow = HudLayout.menuRowCompact(screenW)
            Row(Modifier.align(Alignment.TopStart).padding(6.dp).widthIn(max = HudLayout.menuRowMaxWidth(screenW)).hudRect("hud-top", hudRects, density), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                // APP-140: Menu opens the pause screen (its own ✕ closes it)
                MapButton(if (menuOpen) "✕" else "☰", active = menuOpen) { menuOpen = !menuOpen }
                // APP-86: Undo beside the Menu, as the game panel's ↶ does it (the game rolls back one model action)
                val canUndo = s.canUndo
                if (online == null) MapButton("↶", enabled = canUndo) { s.undone()?.let(onSwap) }
                // APP-190: at any time, the opponent's turn included (from the Eye view it comes back to the table)
                TapeButton(tapeOn) { setTape(!tapeOn); hoverId = null; hoverFoe = null; hoverCell = null; if (tapeOn) eyeCam = null }
                if (!promptOpen && prompt.inSheet() && !acting) Text(if (compactRow) "!" else Tr.t("ui.map.yourChoice"), color = P.gold, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(4.dp)).background(P.iron.copy(alpha = 0.9f)).clickable { promptOpen = true }.padding(horizontal = 8.dp, vertical = 5.dp))
            }
            // APP-47: the right-hand roll column is gone in the HUD; the newest roll shows for a few seconds (APP-49: as a compact strip placed
            // away from the action, `HudRolls` below), the whole history is the 🎲 chip's roll history and the pause screen's log
            // APP-88: no bar (nor target row) while an animation or action plays, its dice roll, or the opponent's Activation is told to have ended (APP-185); it slides back in after
            val calm = quiet()
            val pa = prompt as? Prompt.PickAction
            val bar = prompt is Prompt.PickAction && !menuOpen && pendingMove == null && targeting == null && calm
            // APP-80: no list of models to activate (a tap on the map previews one); the two forces show instead, on the scoreboard:
            // at the bottom right in landscape, at the top centre in portrait (APP-159).
            // APP-236: none while you pick a model, the pick row has Activate
            val barShown = bar && !covered(HudPanel.BAR)
            // the Activation the bar shows (or last showed, while it slides out)
            val barPrompt = rememberLast(pa.takeIf { bar })
            // APP-128: the bar's equal buttons, sized by how many show; the counter goes above the bar when a centred bar would reach it
            // APP-139: ♥ Black Heart and ✦ Blessing Markers set aside, read again after a tap on either (they take no snapshot)
            val boosts = barPrompt?.let { bp -> remember(bp, view, heartTick, blessTick) { rollBoosts(bp, view, s.blackHeartNext, s.blessNext, s.silverNext) } }
            val barLayout = barPrompt?.let { bp -> HudLayout.barLayout(screenW, barButtonsFor(bp, view, dashOn(bp), info = true, switch = true, points = pointActs, boosts = boosts ?: RollBoosts()).size, wide) }
            // APP-254: and over the row of units in landscape
            val counterLift = HudLayout.counterBottom(if (wide && rowShown) HudLayout.deployRoom() else barRoom.dp.takeIf { barShown && barLayout?.counterAbove != false })
            // APP-185: the notification stands in the action bar's place, never with it (nor with the row you pick a model in),
            // nor with the bar of a placement (APP-188)
            val noteShown = note != null && !barShown && !pickShown && !placeShown && !targetShown
            val noteAt = HudLayout.notePlace(screenW, wide, sideLeft, sheetRight, if (wide) listOf(HudLayout.deployRoom().takeIf { rowShown }) else listOf((promptH + 6.dp).takeIf { promptShown },
                HudLayout.deployRoom().takeIf { rowShown }, ((sheetH ?: 0.dp) + 6.dp).takeIf { sheetUp }))
            // the tops of what the panels at the right end above in landscape (APP-83): the action bar, the note when it runs under them, the counter
            fun bottomTops(): List<androidx.compose.ui.unit.Dp> = buildList {
                if (barShown) add(screenH - barRoom.dp)
                if (targetShown) add(screenH - HudLayout.TARGET_ROOM)
                if (noteShown && noteAt.end > screenW - HudLayout.SHEET_GAP - HudLayout.sheetWidth(screenW)) add(screenH - noteAt.room)
                add(screenH - HudLayout.COUNTER_BOTTOM_ROOM)
                // APP-128: the counter may sit above a wide action bar
                hudRects.rects["hud-score"]?.takeIf { !it.isEmpty }?.let { add(it.top.dp) }
            }
            // APP-182: the target row, over the action bar's place; in landscape between the Turn panel and the scoreboard. APP-84: every panel slides in and out
            // (HudSlide); while one slides out it shows what it last showed
            val rowLast = rememberLast(targeting?.takeIf { targetShown }?.let { it to prompt })
            HudSlide(targetShown, HudLayout.edgeOf(HudPanel.TARGETS, wide), Modifier.align(Alignment.BottomCenter).fillMaxWidth()) { rowLast?.let { (t, of) ->
                val live = { s.prompt === of }
                val (left, right) = HudLayout.targetSides(wide)
                val q = of as? Prompt.PickAction
                val rowBoosts = q?.let { remember(it, view, heartTick, blessTick) { rollBoosts(it, view, s.blackHeartNext, s.blessNext, s.silverNext) } } ?: RollBoosts()
                CompositionLocalProvider(LocalChoiceKeys provides choices) {
                    HudTargetRow(t, view, targetTitle(t, of), if (of is Prompt.PickAction || t.picking) tapNote else "",
                        onPick = { id -> if (live()) { target(t.pick(id)); lookAtPicked() } }, onChoose = { w -> if (live()) target(t.choose(w)) },
                        onBack = { if (live()) { if (eyeNow != null) eyeCam = null else target(t.back()) } },
                        onCancel = if (t.kind == TargetKind.ANSWER) null else ({ if (live()) target(null) }), onGo = { if (live()) fire() },
                        onEye = if (TABLE_3D && eyeOffered && q != null) ({ if (live()) eyeSwitch() }) else null, eyeOn = hd && eyeNow != null,
                        onInfo = { id -> sheetId = id }, onRefused = { refuse(it) }, boosts = rowBoosts, caster = q?.active,
                        onHeart = { if (live()) { s.blackHeartNext = !s.blackHeartNext; heartTick++ } },
                        onBless = { if (live()) { s.blessNext = nextBless(s.blessNext, rowBoosts.blessMax); blessTick++ } },
                        onSilver = { if (live()) { s.silverNext = !s.silverNext; blessTick++ } },
                        modifier = Modifier.padding(start = left, end = right, bottom = 6.dp).hudRect("hud-targets", hudRects, density))
                }
            } }
            // APP-216: 🎯 at the lower right of the Eye view while a point is aimed, over the row and the scoreboard
            if (targetShown && crossSpot != null) {
                hudRects.layoutTick   // read: the row's line over it comes and goes
                FireButton(crossWay, onTap = { fireCross() }, modifier = Modifier.align(Alignment.BottomEnd).padding(end = sheetRight + 10.dp,
                    bottom = HudLayout.fireBottom(screenH, wide, hudRects.rects["hud-targets"]?.takeIf { !it.isEmpty }?.top?.dp, hudRects.rects["hud-score"]?.takeIf { counterShown && !it.isEmpty }?.top?.dp)))
            }
            val sideSheet = if (wide) HudLayout.sheetBounds(screenW, screenH, bottomTops(), HudLayout.cameraEnd(hudRects.rects["hud-camera"]?.bottom?.dp, levelSwitch != null)) else null   // the model sheet's place, at the right
            if (counterShown) {
                // APP-134: landscape has the scoreboard (bottom right) and the Turn panel (bottom left); APP-159: portrait has the scoreboard at the top, the Turn in it
                HudScoreboard(scoreRows(view, factions.first, factions.second, avatar = if (LocalTwoPlayers.current) null else Settings.avatar), onTap = { deedsOpen = true },
                    turn = if (wide) null else turnText(view),
                    modifier = (if (counterAt != null) Modifier.align(Alignment.TopCenter).padding(top = counterAt) else Modifier.align(Alignment.BottomEnd).padding(end = 6.dp, bottom = counterLift)).hudRect("hud-score", hudRects, density))
                if (wide) HudTurnPanel(turnText(view), Modifier.align(Alignment.BottomStart).padding(start = sideLeft + 6.dp, bottom = counterLift).hudRect("hud-turn", hudRects, density))
            }
            // APP-141: the bands of the pieces that show now, for the framing of an action or an aim. Pieces that slide in are taken where they will rest.
            SideEffect { hudRects.now = {
                val r = hudRects.rects
                fun side(tag: String) = r[tag]?.takeIf { !it.isEmpty && HudLayout.inMiddle(screenW, it.left.dp, it.right.dp) }
                val rolls = play?.fx?.rollIds?.isNotEmpty() == true || (!acting && rollOn)
                val strip = if (!rolls) null else HudLayout.rollTop(screenW, HudLayout.rollWidth(screenW, !wide, false), r["hud-top"]?.right?.dp, r["hud-top"]?.bottom?.dp,
                    r["hud-camera"]?.left?.dp, r["hud-camera"]?.bottom?.dp, !wide, counterUnder) + HudLayout.STRIP_GUESS
                HudLayout.momentInsets(screenW, screenH,
                    listOf(r["hud-top"]?.bottom?.dp, side("hud-camera")?.bottom?.dp, strip, side("hud-score")?.takeIf { counterShown && !wide }?.bottom?.dp,
                        r["hud-calc"]?.takeIf { !acting && !it.isEmpty }?.bottom?.dp, (statTop + statH).takeIf { statAt(SlideEdge.TOP) }),
                    // APP-185: the note counts from the action's start, before its dice are done and it shows
                    listOf(if (targetShown) screenH - HudLayout.TARGET_ROOM else null,
                        if (barShown) screenH - barRoom.dp else null, if (promptShown && !wide) screenH - promptH - 6.dp else null,
                        if (rowShown) screenH - HudLayout.deployRoom() else null, if (placeShown) screenH - HudLayout.PLACE_ROOM else null,
                        if (statAt(SlideEdge.BOTTOM)) screenH - statBottom - statH else null,
                        if (noteShown || Notes.of(play?.fx, prompt is Prompt.Watching, begun = true) != null) screenH - noteAt.room else null,
                        side("hud-score")?.takeIf { wide }?.top?.dp, side("hud-turn")?.takeIf { wide }?.top?.dp),
                    left = sideLeft, right = sheetRight)
            } }
            // APP-128: centred on the screen (APP-85 centred it in the room left of the force counter)
            // APP-184: the landscape bar's touch area reaches 3 dp past its frame, so it stands that much lower
            HudSlide(barShown, HudLayout.edgeOf(HudPanel.BAR, wide), Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .padding(start = 6.dp, bottom = if (wide) 3.dp else 6.dp, end = 6.dp)) {
                barPrompt?.let { bp -> Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                    HudActionBar(bp, view, dashOn(bp), { on ->
                        moveIntent = true; setDashMode(on)
                        cam.send("focus", (if (on) bp.dashBudget else bp.moveBudget).toFloat())
                    }, onTargets = { k -> if (s.prompt === bp) openTargets(k) }, onEnd = { if (s.prompt === bp) s.endActivation() },
                    onInfo = { sheetId = bp.active.id },
                    points = pointActs,
                    layout = barLayout ?: HudLayout.barLayout(screenW, 1, wide), onSwitch = { a -> if (s.prompt === bp) s.act(a) },
                    boosts = boosts ?: RollBoosts(),
                    onHeart = { if (s.prompt === bp) { s.blackHeartNext = !s.blackHeartNext; heartTick++; pendingMove?.let { pm -> withFreshTests(pm) } } },
                    onBless = { if (s.prompt === bp) { s.blessNext = nextBless(s.blessNext, boosts?.blessMax ?: 0); blessTick++ } },
                    onSilver = { if (s.prompt === bp) { s.silverNext = !s.silverNext; blessTick++; pendingMove?.let { pm -> withFreshTests(pm) } } },
                    retreating = retreatOn(bp), onRetreat = { if (s.prompt === bp) { moveIntent = true; toggleRetreat(bp); cam.send("focus", bp.moveBudget.toFloat()) } },
                    modifier = Modifier.hudRect("hud-actionbar", hudRects, density))
                } }
            }
            // APP-28 H4: the prompt sheet: the game panel's own list and button for this choice, with the map live beside it.
            // APP-180: from the left under the ☰ row in landscape, from the bottom in portrait
            val sheetPrompt = rememberLast(prompt.takeIf { promptShown })
            hudRects.layoutTick   // read: the side panels start under the ☰ row
            val sheetPlace = if (wide) HudLayout.leftBounds(screenH, promptSideW, hudRects.rects["hud-top"]?.bottom?.dp).let { b -> Modifier.padding(start = 6.dp, bottom = b.bottom).width(b.width).height(b.maxHeight) } else Modifier.padding(6.dp).fillMaxWidth().height(promptH)
            HudSlide(promptShown, HudLayout.edgeOf(HudPanel.PROMPT, wide), Modifier.align(if (wide) Alignment.BottomStart else Alignment.BottomCenter)) {
                sheetPrompt?.let { sp ->
                    val stale = { s.prompt !== sp }
                    CompositionLocalProvider(LocalChoiceKeys provides choices) { HudPromptSheet(onFold = { promptOpen = false },
                        modifier = sheetPlace.hudRect("hud-prompt", hudRects, density),
                        body = { ActionBody(s, sp, view, selected, { gunPicked = false; selected = it }, dashOn(sp), {}, armed, { armed = it }, castSpell, { castSpell = it }, stale, previewId, { previewId = it; statId = it; tappedPreview = null }, preview, sinPick, { sinPick = it }) },
                        footer = { Footer(s, sp, view, false, armed, { armed = it }, tapNote, onExit, stale, previewId, onRestart = { s.restarted()?.let(onSwap) }) }) }
                }
            }
            // APP-96, APP-254: the models still to deploy, or to choose from, side by side along the bottom in both orientations; dragged onto the table
            val rowPrompt = rememberLast(prompt.takeIf { rowShown })
            HudSlide(rowShown, HudLayout.edgeOf(HudPanel.DEPLOY, wide), Modifier.align(Alignment.BottomCenter)) {
                val rowPlace = Modifier.padding(6.dp).fillMaxWidth().hudRect("hud-deploy", hudRects, density)
                (rowPrompt as? Prompt.PickModel)?.let { pm ->
                    HudPickRow(pm.candidates.mapNotNull { view.model(it.id) }, previewId, tapNote,
                        onPick = { id -> if (s.prompt === pm) { select(id, tapped = true); noteHold = false; view.model(id)?.let { cam.centre(it.atX, it.atY) } } },
                        onActivate = { if (s.prompt === pm) activatePreviewed() }, modifier = rowPlace)
                }
                (rowPrompt as? Prompt.Deploy)?.let { dp ->
                    HudDeployRow(dp, view, if (dp.placesBattery(gunPicked)) null else selected?.takeIf { it in dp.remaining } ?: dp.remaining.firstOrNull(), tapNote, rowDrag,
                        onPick = { m -> if (s.prompt === dp) { selected = m; gunPicked = false; tapNote = "" } },
                        onPickGun = { if (s.prompt === dp) { gunPicked = true; tapNote = "" } }, gunDrag = gunDragCtl,
                        onRest = { if (s.prompt === dp) s.deployRest() }, drag = rowDragCtl,
                        modifier = rowPlace)
                }
            }
            // APP-96: the carried model's token under the finger while it is off the table (over it its ghost shows instead)
            val carried = rowDrag?.let { id -> view.model(id) }
            val fingerAt = rowFinger?.takeIf { ghost == null }?.let { w -> hudRects.box?.takeIf { it.isAttached }?.windowToLocal(w) }
            if (carried != null && fingerAt != null) Box(Modifier.offset { androidx.compose.ui.unit.IntOffset((fingerAt.x - 16.dp.toPx()).toInt(), (fingerAt.y - 40.dp.toPx()).toInt()) }) {
                TokenBadge(carried.glyph.toString(), carried.mine, 32.dp)
            }
            // APP-186, APP-197: the small panel of the selected or tapped unit, at the side clear of it; "Full status" opens the sheet in its place
            val statLast = rememberLast(statModel)
            for (side in HudLayout.statSides(wide)) HudSlide(statAt(side), side, Modifier.align(if (side == SlideEdge.BOTTOM) Alignment.BottomCenter else Alignment.TopCenter)) {
                statLast?.let { m ->
                    val at = Modifier.padding(top = if (side == SlideEdge.TOP) statTop else 0.dp, bottom = if (side == SlideEdge.BOTTOM) statBottom else 0.dp).width(HudLayout.statWidth(screenW, wide)).heightIn(max = statH)
                    HudStatPanel(m, onFull = { sheetId = m.id }, onClose = { statId = null }, modifier = at.testTag("hud-stats"), wide = wide)
                }
            }
            // APP-53: a model's sheet, at the right edge under the camera bar (left of the rail when it shows) in landscape, a bottom sheet in portrait
            val sheetShown = rememberLast(sheetId)
            HudSlide(sheetUp, HudLayout.edgeOf(HudPanel.MODEL, wide), Modifier.align(if (wide) Alignment.TopEnd else Alignment.BottomCenter)) {
                sheetShown?.let { id ->
                    // APP-83: in landscape about 30% of the width at the right, clear of the camera row, the action bar, the messages, the counter and both edges
                    val sb = sideSheet
                    val sheetMod = if (sb != null) Modifier.padding(end = HudLayout.SHEET_GAP, top = sb.top, bottom = sb.bottom).width(sb.width).heightIn(max = sb.maxHeight)
                        else Modifier.padding(horizontal = 6.dp, vertical = 6.dp).fillMaxWidth().heightIn(max = screenH * HudLayout.SHEET_PORTRAIT)
                    ModelSheet(id, view, { sheetId = null }, sheetMod.hudRect("hud-sheet", hudRects, density).onGloballyPositioned { c -> sheetH = with(density) { c.size.height.toDp() } }, onAllRolls = { sheetId = null; historyModel = id; historyOpen = true })
                }
            }
            noteView(noteAt, noteShown)
            // APP-48, APP-138: every camera control in one block in the upper right corner, in portrait too, so the view can still be turned while a prompt is read. In the Eye view only ⤢ (back to the table) shows.
            val (camX, camY) = HudLayout.cameraOffset()
            HudCameraBar(
                eye = hd && eyeNow != null,
                switch = { if (TABLE_3D) ViewSwitchButton(if (pendingSwitch) "⏳" else if (hd) "2D" else if (hdOpening) "3D…" else "3D", hd, play, scale = HudLayout.CAMERA_SCALE) { if (acting) pendingSwitch = !pendingSwitch else show3d(!hd && !hdOpening) } },
                onCam = { cam.send(it) }, onEyeBack = { eyeCam = null },
                eyeZoom = eyeNow?.zoom ?: 1.0, onEyeZoom = { f -> eyeCam = eyeCam?.zoomed(f) }, level = levelSwitch,
                modifier = Modifier.align(Alignment.TopEnd).padding(end = camX, top = camY).hudRect("hud-camera", hudRects, density),
            )
            // APP-49, APP-131: the newest roll as a compact strip at the top centre of the screen, in the roller's colour
            HudRolls(view, screenW, !wide, clockOf = { e -> diceClocks.of(e, view, play?.fx, play?.startedAt) }, onShown = { rollOn = it }, gliding = look != null, comesAfter = { if (Settings.leadMs > 0) 0L else 100L }, notBefore = { stripFrom[0] },
                topFor = { w -> val r = hudRects.rects
                    // APP-254: in landscape under the unit's panel while that shows
                    if (wide && statAt(SlideEdge.TOP)) statTop + statH + 4.dp
                    else HudLayout.rollTop(screenW, w, r["hud-top"]?.right?.dp, r["hud-top"]?.bottom?.dp, r["hud-camera"]?.left?.dp, r["hud-camera"]?.bottom?.dp, !wide, counterUnder) },
                onPull = { historyModel = null; historyOpen = true },
                modifier = Modifier.hudRect("hud-roll", hudRects, density))
            // APP-39: the timings, after the map's pieces so none of them covers the lines
            pageRate(Modifier.align(Alignment.TopCenter))
            if (Settings.showTimings) TimingsPanel(timingLines(), Modifier.align(Alignment.CenterStart)) { TableTrial.copied = true }
            // APP-136: the roll history is pulled down from a handle at the top centre, under the roll strip while it shows; any other panel hides the handle and closes it
            val otherPanel = menuOpen || sheetId != null || promptShown || armed != null || targeting != null || tapeOn || explainItems != null || rulesOpen || optionsOpen || deedsOpen
            LaunchedEffect(otherPanel) { if (otherPanel) historyOpen = false }
            val handleTop = if (rollOn) (hudRects.rects["hud-roll"]?.takeIf { !it.isEmpty }?.bottom?.dp?.plus(2.dp)
                ?: HudLayout.rollTop(screenW, HudLayout.STRIP_WIDTH, null, null, null, null, !wide))
                else { val r = hudRects.rects
                    HudLayout.rollTop(screenW, HudLayout.rollWidth(screenW, !wide, false), r["hud-top"]?.right?.dp, r["hud-top"]?.bottom?.dp, r["hud-camera"]?.left?.dp, r["hud-camera"]?.bottom?.dp, !wide, counterUnder) }
            if (!pc) HudHistoryDrawer(s, view, historyModel, historyOpen, otherPanel, handleTop, screenW, screenH, { historyOpen = it; if (!it) historyModel = null })
        } else if (wide) Row(Modifier.fillMaxSize()) {
            side(Modifier.width(leftWidth).fillMaxHeight())
            mapWithOverlays(Modifier.weight(1f).fillMaxHeight())
            LogPanel(view, inspectId, if (inspectId == previewId && prompt is Prompt.PickModel) preview else null, Modifier.width(rightWidth).fillMaxHeight(),
                clockOf = { e -> diceClocks.of(e, view, play?.fx, play?.startedAt) }, onAllRolls = { historyModel = null; historyOpen = true })
        } else Column(Modifier.fillMaxSize()) {
            mapWithOverlays(Modifier.weight(1f).fillMaxWidth())
            side(Modifier.weight(1f).fillMaxWidth())
        }
        // APP-140: the pause screen over the whole match (the game waits while it is open); it slides in from the left, like the old menu
        HudSlide(menuOpen, SlideEdge.LEFT, Modifier.fillMaxSize()) {
            HudPauseScreen(s, view, onResume = { menuOpen = false }, onOptions = { optionsOpen = true }, onRules = { rulesOpen = true },
                onEnd = onExit, onRestart = { menuOpen = false; s.restarted()?.let(onSwap) }, onConcede = { s.concede(); menuOpen = false },
                modifier = Modifier.hudRect("hud-pause", hudRects, density))
        }
        if (rulesOpen) GuideDialog { rulesOpen = false }
        if (deedsOpen) GameDeedsDialog(s) { deedsOpen = false }
        // APP-91: the first screen's Options over the match; back returns to it
        if (optionsOpen) Box(Modifier.fillMaxSize().background(P.bg)) { OptionsScreen { optionsOpen = false } }
        // APP-52: the roll history of the Classic layout, a panel over the right half of the map in landscape, the whole screen in portrait (the HUD pulls it down, APP-136)
        if (historyOpen && !hudLayout) RollHistorySheet(s, view, historyModel, { historyOpen = false },
            (if (wide) Modifier.align(Alignment.TopEnd).fillMaxWidth(0.5f).fillMaxHeight().padding(6.dp) else Modifier.fillMaxSize().padding(6.dp)))
    }
    if (pc) RollHistorySheet(s, view, null, onClose = null, Modifier.width(PcLayout.RAIL).fillMaxHeight().testTag("pc.history"))
    }
    }
    }
}

/**
 * APP-49, APP-131: the newest roll as a compact [RollStrip] at the top centre of the screen ([topFor] gives its top for its width: beside the ☰ row and
 * the camera bar when it fits between them, else under them), which comes with its first dice, once the camera is there (APP-253; [gliding]: it is on its way to a roll with no animation; [comesAfter] ms after the roll, and not before the time [notBefore]). Its dice roll in step
 * with the action (APP-51, [clockOf]); it hides 2.5 s after they land. A tap while they roll lands them at once, one while the game shows their result
 * goes on (APP-93); after that a tap pins it and shows the full [RollCard], a second tap or ✕ closes it. Shown once per roll; the rolls of one action take
 * turns. APP-209: the hit of an attack that asks something stays until the attack goes on. [onShown] tells the screen whether it shows (the calculation bars start under it).
 */
@Composable
private fun BoxScope.HudRolls(view: ViewState, screenW: androidx.compose.ui.unit.Dp, portrait: Boolean, clockOf: (tc.engine.sim.RollEvent) -> DiceClock, onShown: (Boolean) -> Unit,
                              gliding: Boolean, comesAfter: () -> Long, notBefore: () -> Long,
                              topFor: (androidx.compose.ui.unit.Dp) -> androidx.compose.ui.unit.Dp, onPull: () -> Unit, modifier: Modifier) {
    val last = view.rolls.lastOrNull()
    val latestClock by rememberUpdatedState(clockOf)
    var shown by remember { mutableStateOf<tc.engine.sim.RollEvent?>(null) }
    var pinned by remember { mutableStateOf(false) }
    LaunchedEffect(newestRoll(view)) {
        if (last == null) return@LaunchedEffect
        // APP-209: the attack ended with no more dice, so the newest roll is one from before it
        shown?.let { if (it.open && last.id < it.id) { if (!pinned) shown = null; return@LaunchedEffect } }
        // APP-253: the strip of an earlier roll makes way while the camera glides to this one
        if (!pinned && shown?.id != last.id && latestClock(last).let { it.begins() > uptimeMillis() + SLIDE_MS }) shown = null
        kotlinx.coroutines.delay(comesAfter())
        waitUntil(notBefore)
        val now = uptimeMillis()
        for (r in view.rolls.filter { it === last || latestClock(it).rolling(now) }) {
            val clock = latestClock(r)
            waitUntil { clock.begins() }
            pinned = false
            shown = r
            // APP-51: the 2.5 s start when the dice have landed (a tap lands them at once); APP-93: a later roll of the action waits its turn
            if (r === last) waitUntil { clock.end() } else waitUntil { clock.over() }
        }
        if (last.open) return@LaunchedEffect
        kotlinx.coroutines.delay(2500)
        if (shown === last && !pinned) shown = null
    }
    LaunchedEffect(gliding) { if (gliding && !pinned && shown?.open != true) shown = null }
    LaunchedEffect(shown != null) { onShown(shown != null) }
    // APP-84: the strip slides in from the top and back out, showing its last roll while it goes
    val e = rememberLast(shown) ?: return
    val width = HudLayout.rollWidth(screenW, portrait, pinned)
    val clock = clockOf(e)
    HudSlide(shown != null, SlideEdge.TOP, Modifier.align(Alignment.TopCenter).padding(top = topFor(width))) {
        Box(modifier.width(width).testTag("hud-roll").pointerInput(Unit) {
            // APP-136: dragging the strip down pulls the roll history open
            var dragged = 0f
            detectVerticalDragGestures(onDragStart = { dragged = 0f }, onVerticalDrag = { _, dy -> dragged += dy; if (dragged > 24.dp.toPx()) { dragged = Float.NEGATIVE_INFINITY; onPull() } })
        }.clickable {
            if (clock.busy(uptimeMillis())) clock.tap()
            else if (pinned) { pinned = false; shown = null } else pinned = true
        }) {
            if (pinned) Box {
                RollCard(e, view)
                Text("✕", color = P.ash, fontSize = 13.sp, modifier = Modifier.align(Alignment.TopEnd).clickable { pinned = false; shown = null }.padding(horizontal = 6.dp, vertical = 2.dp))
            } else RollStrip(e, view, Modifier.alpha(0.95f), clock)
        }
    }
}

/** APP-187: how long the note of the opponent's last Activation keeps the action bar's place at the start of your turn, ms. */
internal const val NOTE_HOLD_MS = 2_000L

/** APP-49: the HUD pieces' rectangles in dp, relative to the HUD box, recorded as they are laid out and read when a roll strip is placed. */
private class HudRects {
    /** APP-149: the HUD box's layout coordinates; each piece is measured against them in the same layout pass (replaces a saved origin). */
    var box: androidx.compose.ui.layout.LayoutCoordinates? = null
    val rects = HashMap<String, tc.engine.play.ScreenRect>()
    /** APP-141: the bands the pieces that show now leave out of a framing; set on every composition of the HUD, read when the camera moves. */
    var now: (() -> tc.engine.play.ViewInsets)? = null
    /** APP-133, APP-150: counts the changes of the ☰ row's, the camera bar's and the force counter's rectangles, which the top-centre pieces are placed from. */
    var layoutTick by mutableStateOf(0)
}


private fun Modifier.hudRect(tag: String, r: HudRects, density: androidx.compose.ui.unit.Density): Modifier = testTag(tag).onGloballyPositioned { c ->
    // APP-149: the piece's place in the HUD box itself, unclipped (a piece briefly outside the visible area keeps its real place)
    val box = r.box?.takeIf { it.isAttached } ?: return@onGloballyPositioned
    if (!c.isAttached) return@onGloballyPositioned
    val b = box.localBoundingBoxOf(c, clipBounds = false)
    with(density) {
        val rect = tc.engine.play.ScreenRect(b.left.toDp().value.toDouble(), b.top.toDp().value.toDouble(),
            b.right.toDp().value.toDouble(), b.bottom.toDp().value.toDouble())
        val old = r.rects.put(tag, rect)
        if (old != rect && (tag == "hud-top" || tag == "hud-camera" || tag == "hud-score" || tag == "hud-turn" || tag == "hud-roll" || tag == "hud-calc" || tag == "hud-actionbar" || tag == "hud-targets")) r.layoutTick++
    }
}

/**
 * A move the player has picked but not yet confirmed: the path of ghosts of a Move or Dash (MOVE-14), or a Retreat's route. [cost]: its length in words.
 * [action] is null while the path cannot be confirmed (a ghost out of reach, or still under the finger).
 */
private class PendingMove(val action: Action?, val from: Pos, val cells: List<Pos>, val cost: String, val notes: List<String>, val tests: List<tc.engine.play.TestView> = emptyList(),
    val path: tc.engine.play.GhostPath? = null) {
    companion object {
        fun of(p: tc.engine.play.GhostPath, from: Pos): PendingMove {
            val v = p.view
            return PendingMove(p.action, from, v?.let { tc.engine.play.FxPose.stretches(it.line).map { c -> c.first } }.orEmpty(), v?.ruler ?: "–", v?.notes.orEmpty(), v?.tests.orEmpty(), p)
        }
    }
}

/** A table point in inches as the engine's hundredths. */
private fun tablePt(x: Float, y: Float, up: Int = 0) = tc.engine.sim.Pt(JMath.round(x * 100), JMath.round(y * 100), up)

/** The 2D/3D button. While [play] runs it is dimmed and a thin ring fills up with the time the action has left (APP-18). */
@Composable
private fun ViewSwitchButton(label: String, active: Boolean, play: FxPlay?, scale: Float = 1f, onClick: () -> Unit) {
    val ring = remember { androidx.compose.animation.core.Animatable(1f) }
    LaunchedEffect(play) {
        val p = play
        if (p == null) { ring.snapTo(1f); return@LaunchedEffect }
        val el = uptimeMillis() - p.startedAt
        val f0 = tc.engine.play.FxTiming.resume(p.fx.ms, el)
        if (f0 == null) { ring.snapTo(1f); return@LaunchedEffect }
        ring.snapTo(f0)
        ring.animateTo(1f, androidx.compose.animation.core.tween((p.fx.ms - el).toInt().coerceAtLeast(1), easing = androidx.compose.animation.core.LinearEasing))
    }
    val locked = play != null
    Box(
        Modifier.alpha(if (locked) 0.55f else 1f).drawWithContent {
            drawContent()
            if (locked) drawArc(P.brass, -90f, 360f * ring.value, useCenter = false, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx()))
        },
    ) { MapButton(label, active = active, scale = scale, onClick = onClick) }
}

/** Which way the top of the 2D map (north) lies in the 3D view: the arrow turns with the view; a tap goes back to the first view (APP-20). */
@Composable
private fun Compass(yawDeg: Float, onClick: () -> Unit) {
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp)
    Box(
        Modifier.size(28.dp).clip(shape).background(P.iron.copy(alpha = 0.9f), shape).border(1.dp, P.hair, shape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Column(Modifier.rotate(yawDeg), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("▲", color = P.crimson, fontSize = 9.sp, lineHeight = 9.sp)
            Text("N", color = P.bone, fontSize = 9.sp, lineHeight = 9.sp, fontWeight = FontWeight.Bold)
        }
    }
}
