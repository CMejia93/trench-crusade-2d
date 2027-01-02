package tc.app

import androidx.compose.foundation.focusable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.background
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import tc.engine.i18n.Tr
import tc.engine.play.ModelView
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

private class Snap(val prompt: Prompt, val view: ViewState, val n: Int)

/** APP-286: [p] itself as a key, not one that reads the same. */
private class ThisPrompt(val p: Prompt) { override fun equals(other: Any?) = other is ThisPrompt && other.p === p; override fun hashCode() = 0 }

/** An action's animation and when it started (APP-18): it is consumed when it ends, so nothing can replay it, and a board that appears
 *  while it plays resumes it ([tc.engine.play.FxTiming]). */
private class FxPlay(val fx: Fx, val startedAt: Long, /** How much longer than its own time it takes here (ms), as the game has to be told ([GameDriver.holdFx]). */ val held: Int = 0)

/** APP-288: a roll with no animation that waits for the camera; [ended]: the game has been told to go on to its dice. */
private class Looking(val of: tc.engine.play.RollLook) { var ended = false }
/** APP-288: how long before its moment (ms) a dice step that has to wait for the camera is put off, and by how much at a time. */
private const val GATE_AHEAD = 60L
private const val GATE_STEP = 120L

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

/** APP-13 phase 5: the newest shot at a point in [view], when the camera follows it: yours, after the flight [done] the camera has dealt with, by the [setting]. */
internal fun followedFlight(view: ViewState, done: Int, setting: Int, fromEye: Boolean): tc.engine.sim.ShotFlight? = view.flights.lastOrNull()?.takeIf { f ->
    f.id > done && view.models.firstOrNull { it.id == f.shooter }?.mine == true && followsLong(setting, true, fromEye)
}

/** APP-99: whether [f] is a shot at a target over 12" away that the camera follows: either side's when it always follows, yours fired from the Eye view otherwise. */
internal fun followsFx(f: Fx, view: ViewState, setting: Int, fromEye: Boolean): Boolean =
    followsLong(setting, view.models.firstOrNull { it.id == f.motion.actor }?.mine == true, fromEye) && tc.engine.play.Projectiles.isLong(f.motion, view)

/** APP-285: [f] as this screen plays it: slowed until its projectile lands when the camera follows that ([followedFlight], [followsFx]); [shows]: the 3D table does, with no look open. */
internal fun slowedShot(f: Fx, view: ViewState, board: tc.engine.sim.Board, shows: Boolean, done: Int, setting: Int, fromEye: Boolean): Fx {
    if (!shows) return f
    val flight = followedFlight(view, done, setting, fromEye)
    if (flight == null && !followsFx(f, view, setting, fromEye)) return f
    return tc.engine.play.Projectiles.followLand(f.motion, flight, view, board, f.actMs, f.id)?.let { f.slowed(it) } ?: f
}

/**
 * APP-101: whether the camera centres on the model a tap picked ([id], null for a tap on the ground): not while an attack, charge or spell is being
 * aimed ([aiming]) and the model is one of its [targets], nor when the tap has just armed an attack ([armed]): the aim has its own framing.
 */
internal fun centresOn(id: Int?, aiming: Boolean, targets: Set<Int>, armed: Boolean): Boolean = id != null && !armed && !(aiming && id in targets)

/**
 * APP-237: the model the camera stays on, null for none. While an action plays ([fx]): the one it activates or that walks on its own, yours or the
 * opponent's. In the wait between two actions it stays on the one it [was] on. While you choose (APP-279: the unit to activate too; then a route, a
 * target, a point) the camera is free, so you can look round the table (Christian, 2026-12-29).
 */
internal fun lockOn(fx: Fx?, prompt: Prompt, was: Int?): Int? = when {
    fx != null -> fx.motion.actor.takeIf { fx.motion is tc.engine.sim.Motion.Activate || tc.engine.play.CameraDirector.follows(fx) }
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
    val slower = remember { arrayOfNulls<(Fx, ViewState) -> Fx>(1) }   // APP-285: the animation as this screen plays it ([slowedShot])
    // Why the last Activation ended (the engine's reason): shown over the map while the game waits, then for a moment more.
    var endNote by remember { mutableStateOf<EndNote?>(null) }
    // APP-253: the roll with no animation the camera is on its way to; its dice come once it is there
    var look by remember { mutableStateOf<Looking?>(null) }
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
        val fxListener: (tc.engine.play.Fx, Prompt, ViewState) -> Unit = { f, p, v -> clock?.news(uptimeMillis(), f.motion::class.simpleName.orEmpty()); postToUi {
            snap = Snap(p, v, snap.n + 1)
            val shown = slower[0]?.invoke(f, v) ?: f
            if (shown.ms > f.ms) s.holdFx(f.id, shown.ms - f.ms)
            play = FxPlay(shown, uptimeMillis(), shown.ms - f.ms); endNote = null; look = null
        } }
        // APP-73: a Success Roll with no animation (a failed Dash): its dice roll while the game thread waits for them
        val diceListener: (ViewState) -> Unit = { v -> clock?.news(uptimeMillis(), "dice"); postToUi { snap = Snap(s.prompt, v, snap.n + 1); look = null; looseDice++ } }
        val lookListener: (tc.engine.play.RollLook) -> Unit = { l -> clock?.news(uptimeMillis(), "look"); postToUi { look = Looking(l) } }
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
    val tappedTo = remember(s) { intArrayOf(0, 0) }   // APP-288: the animation last tapped and how far into it that went (ms): no dice up to there wait for the camera
    fun tapDice(p: FxPlay): Boolean {
        val now = uptimeMillis()
        if (now - p.startedAt >= p.fx.waitMs) return false
        val to = p.fx.skipTo(now - p.startedAt) ?: return false
        diceClocks.move(p.fx.rollIds, now - to)
        tappedTo[0] = p.fx.id; tappedTo[1] = to
        play = FxPlay(p.fx, now - to, p.held)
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
        look?.let { l -> look = null; if (!l.ended) { l.ended = true; s.skipDice() }; return true }   // APP-253: straight to the dice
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
    fun skipPause() { s.skipPause(); endNote = null }
    val prompt = snap.prompt
    // APP-187, APP-283: at the start of your turn the note of how the opponent's Activation ended stays for a moment, or until a tap
    LaunchedEffect(endNote, prompt is Prompt.PickModel) {
        val told = endNote?.takeIf { prompt is Prompt.PickModel } ?: return@LaunchedEffect
        kotlinx.coroutines.delay(NOTE_MS)
        if (endNote === told) endNote = null
    }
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
    var moveCtl by remember { mutableStateOf(MoveCtl.OFF) }   // APP-260: what a tap or drag of the active model means
    var previewId by remember { mutableStateOf<Int?>(null) }          // unit being looked at before activating it
    var tappedPreview by remember { mutableStateOf<Int?>(null) }      // APP-101: the previewed unit, when it was tapped on the map
    var statId by remember { mutableStateOf<Int?>(null) }             // APP-197: the unit in the small panel: `previewId` once selected, else the one tapped
    var armed by remember { mutableStateOf<Action?>(null) }           // the attack card that is locked in
    var blessTick by remember { mutableStateOf(0) }                    // APP-139: the ✦ button set Blessing Markers aside (a tap that takes no snapshot)
    var aimed by remember { mutableStateOf<Pair<Prompt, Targeting>?>(null, referentialEqualityPolicy()) }   // APP-182: the target being chosen, and the prompt it is for
    var refused by remember { mutableStateOf<Pos?>(null) }   // APP-203: the point last tapped while aiming one, seen but not one that can be taken
    val pcNow = remember { booleanArrayOf(false) }                                 // APP-197: the wide PC window, whose list at the left shows a unit's sheet instead of the small panel
    val density = androidx.compose.ui.platform.LocalDensity.current
    val focusCtl = remember { FocusCtl().also { keep.focus = it } }        // APP-49: where the board shows the acting models
    val hudRects = remember { HudRects() }        // APP-49: where the HUD pieces are
    var dragging by remember { mutableStateOf(false) }           // APP-214: a finger drags the map
    val pickOrder = remember { arrayOfNulls<Pair<Prompt, List<Int>>>(1) }   // APP-214: the choice and its models, left to right as it opened
    var forcesOpen by remember { mutableStateOf(false) }         // APP-255: the panel of both warbands, opened by a tap on the scoreboard
    var menuOpen by remember { mutableStateOf(false) }           // APP-140: the pause screen (Menu, top left): Resume, Options, Rules, Log, Restart, End match
    var rulesOpen by remember { mutableStateOf(false) }          // APP-140: the rules guide over the pause screen
    var keysOpen by remember { mutableStateOf(false) }           // APP-275: the Keys sheet, by K
    var optionsOpen by remember { mutableStateOf(false) }        // APP-91: the first screen's Options, over the match
    var sheetId by remember { mutableStateOf<Int?>(null) }       // APP-53: the model whose sheet is open (long-press, rail, ⓘ)
    var historyOpen by remember { mutableStateOf(false) }        // APP-52: the roll history sheet (🎲), all rolls of the match
    var historyModel by remember { mutableStateOf<Int?>(null) }  // APP-52: the model it is filtered on when opened from a model's sheet
    // APP-28 H3: your Activation's choices are the action bar; H4: every other choice opens in the prompt sheet at the bottom (APP-139: Game Over too)
    var promptOpen by remember { mutableStateOf(true) }
    val online = LocalOnline.current
    // APP-281: developer dice, not in a match over a network; with the option off they are off too, a match loaded with them on included
    var devTick by remember { mutableStateOf(0) }
    LaunchedEffect(s, optionsOpen, snap.n) { if (online == null && !Settings.diceTools && (s.autoSuccess || s.pickDice)) s.devDice(auto = false, pick = false) }
    // APP-140: the game waits (the opponent's next action, the pause after an Activation) while the pause screen is open
    DisposableEffect(s, menuOpen) { s.paused = menuOpen && online == null; onDispose { s.paused = false } }
    LaunchedEffect(prompt) { promptOpen = true }
    // APP-253: an action, or a roll without one, closes what lies open over the table before it plays. A question to answer, the pause screen and the roll
    // strip stay, and so does the unit's sheet in the list of the wide PC window, which covers nothing.
    val stripFrom = remember { longArrayOf(0L) }   // when the roll strip may come: with no camera to wait for, once a panel has slid away
    fun closePanels() {
        if (statId != null || sheetId != null && !pcNow[0] || historyOpen || forcesOpen || explainItems != null) stripFrom[0] = uptimeMillis() + SLIDE_MS
        statId = null; if (!pcNow[0]) sheetId = null
        historyOpen = false; forcesOpen = false; explainItems = null
    }
    /** APP-255: whether a panel lies over the whole match: a unit's full status, the roll history or the two warbands. One shows at a time: the one opened from another goes back to it. */
    fun fullOpen() = sheetId != null && !pcNow[0] || historyOpen || forcesOpen
    fun closeFull() { if (!pcNow[0]) sheetId = null; historyOpen = false; forcesOpen = false }
    LaunchedEffect(play?.fx?.id) { if (play != null) closePanels() }
    LaunchedEffect(look) { if (look != null) closePanels() }
    LaunchedEffect(looseDice) { if (looseDice > 0) closePanels() }
    // the camera switched on or off in Options, over the match
    val leadSet = remember(s) { intArrayOf(Settings.leadMs) }
    LaunchedEffect(s, optionsOpen) { if (!optionsOpen && leadSet[0] != Settings.leadMs) { leadSet[0] = Settings.leadMs; s.setLead(Settings.leadMs) } }
    // APP-121: a game stopped by an error is kept as the last crash too, so Options > About can still copy it after the match is left
    LaunchedEffect(prompt) { (prompt as? Prompt.Failed)?.let { platform.saveCrash("game", it.details) } }
    var lastStep by remember { mutableStateOf<Pair<MoveCtl, Int>?>(null) }   // the mode and unit of the Move or Dash step just taken: it stays on while it has inches left
    // MOVE-14: lays and changes the path of ghosts; the path itself is `pendingMove.path`, shared by the 2D map and the 3D table
    val ghosts = remember(s) { PathLayer(s) }
    var grabbed by remember { mutableStateOf<Int?>(null) }                    // the ghost the finger carries (null: the model itself)
    var tapNote by remember { mutableStateOf("") }
    /** A tap turned down, and why. */
    fun refuse(why: String) { tapNote = why; Sounds.ui(UiSound.REFUSE) }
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
        val dice = minOf(diceLeft(p).coerceAtLeast(0), left)
        val beat = minOf(dice + 250L, left)
        if (skip) {
            // APP-39: your next choice is worked out during the beat, not after it; the game shows it when the beat is over
            kotlinx.coroutines.delay(dice)
            s.local?.goOn(p.fx.id)
            kotlinx.coroutines.delay(beat - dice)
        } else kotlinx.coroutines.delay(left)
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
    var hoverUnit by remember { mutableStateOf<Int?>(null) }                     // APP-275: the unit under the mouse, whoever's and at any time
    val choices = remember { ChoiceKeys() }                                      // the numbered answers of the prompt sheet or the target row (keys 1 to 9)
    val router = remember { arrayOfNulls<(KeyCommand, Key, Boolean) -> Boolean>(1) }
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
    // APP-271: the unit whose eyes the view only looks from (null: none, or the active model's while it aims), and whether it was opened from the 2D map
    var lookFrom by remember { mutableStateOf<Int?>(null) }
    var lookFlat by remember { mutableStateOf(false) }
    /** Closes that look, back to the table or the 2D map it came from; [panel]: with the unit's small panel, as it was. */
    fun endLook(panel: Boolean = false) {
        val id = lookFrom ?: return
        lookFrom = null; eyeCam = null
        if (lookFlat) { if (play != null) pendingSwitch = true else show3d(false) }
        if (panel && !pcNow[0]) statId = id
    }
    // APP-13 phase 5: the newest shot at a point the camera follows (Options > Follow the shot), and whether the last one you fired was aimed from the Eye view
    var firedFromEye by remember { mutableStateOf(false) }
    var followedId by remember { mutableStateOf(view.flights.lastOrNull()?.id ?: 0) }
    val toFollow = followedFlight(view, followedId, Settings.followShot, firedFromEye)
    // APP-99: the attack playing is a long shot that the camera follows
    val followFx = toFollow == null && play?.fx?.let { followsFx(it, view, Settings.followShot, firedFromEye) } == true
    SideEffect { slower[0] = { f, v -> slowedShot(f, v, s.state.board, hd && (lookFrom == null || eyeCam == null), followedId, Settings.followShot, firedFromEye) } }
    /** APP-285: what is left of the action goes on at normal speed. */
    fun atSpeed() {
        val p = play?.takeIf { it.fx.slowMs > 0 } ?: return
        val now = uptimeMillis(); val from = now - p.fx.played(now - p.startedAt)
        effectPops.retime(now) { from + p.fx.played(it - p.startedAt) }
        play = FxPlay(p.fx.atSpeed(), from, p.held)
    }
    // APP-288: no die rolls, and no action it holds back starts, while the game still moves the camera: its start is put off, a little at a time, until the
    // camera stands ([FocusCtl.still]) or has had its time ([tc.engine.play.FxTiming.STAND_MS]); the game waits as much longer.
    LaunchedEffect(play?.fx?.id) {
        val first = play ?: return@LaunchedEffect
        if (Settings.leadMs <= 0) return@LaunchedEffect
        val f = first.fx
        fun mine() = play?.takeIf { it.fx.id == f.id }
        fun move(p: FxPlay, to: Long) {
            val by = to - p.startedAt
            effectPops.retime(uptimeMillis()) { it + by }
            diceClocks.move(p.fx.rollIds, to)
            play = FxPlay(p.fx, to, p.held + by.toInt())
        }
        val stops = tc.engine.play.CameraDirector.stops(f, snap.view.rolls)
        for (g in tc.engine.play.CameraDirector.gates(f)) {
            fun tapped() = tappedTo[0] == f.id && g <= tappedTo[1]
            waitUntil { (mine()?.startedAt ?: 0L) + g - GATE_AHEAD }
            val i = stops.indexOfLast { it.until <= g }.coerceAtLeast(0)
            val began = mine() ?: return@LaunchedEffect
            val most = minOf(tc.engine.play.FxTiming.STAND_MS - (g - stops[i].from), tc.engine.play.net.HOLD_MAX_MS - began.held)
            var told = began.held
            while (!tapped() && !focusCtl.still(f.id, i)) {
                val p = mine() ?: return@LaunchedEffect
                val now = uptimeMillis()
                if (now - began.startedAt - g >= most) break
                if (p.startedAt + g - now < GATE_AHEAD) {
                    move(p, now + GATE_STEP - g)
                    // the game must not think it over meanwhile
                    if (began.startedAt + p.fx.ms + (told - began.held) - now < 500) { told = p.held + 500; s.holdFx(f.id, told) }
                }
                androidx.compose.runtime.withFrameNanos { }
            }
            val p = mine() ?: return@LaunchedEffect
            if (p.held == began.held) continue
            if (!tapped()) move(p, maxOf(began.startedAt, uptimeMillis() - g))
            mine()?.let { if (it.held > 0) s.holdFx(f.id, it.held) }
        }
    }
    val pointActs: List<tc.engine.play.PointAction> = rememberAsk(s, prompt, initial = emptyList()) { if (prompt is Prompt.PickAction) Ask.pointWeapons() else null }
    fun pointed(pa: tc.engine.play.PointAction, pv: tc.engine.play.PointPreview) {
        pointPv = pv
        // Rend the World: the dice can be no more than the models the line touches (the preview settles the number);
        // Burning Inferno (RULES-15): the Sin Markers paid, 1 to 3, the nearest the warband can pay (the preview settles that too)
        val cast = pointPv?.action as? Action.Cast
        if (pa.rend) cast?.cmd?.substringAfter(':')?.toIntOrNull()?.let { pointSin = it }
        else if (cast != null && cast.cost > 0) pointSin = cast.cost
    }
    fun aimPoint(at: Pos) {
        val pa = pointAim ?: return
        pointAt = at; pointPv = null; statId = null
        s.ask(Ask.pointAim(pa.id, at, pointSin)) { pv -> if (pointAim === pa && pointAt == at && !pointLocked) pointed(pa, pv) }
    }

    val cam = remember { CameraCtl().also { keep.camera = it } }
    // APP-80: the faction each side plays, for the force counter's badges (your side first)
    val factions = remember(s) { runCatching { sideFactions(s) }.getOrDefault(null to null) }
    // APP-182: choosing a target (Attack, Charge, Act, and the questions that ask only for a target), in steps ([Targeting]).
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
        tapNote = ""
        if (t?.entry != null) statId = null   // APP-282: picking a target closes the summary
        if (t != null) endLook() else if (lookFrom == null) eyeCam = null
    }
    // APP-102, APP-165, APP-182: the Eye view picks among the targets of a shot, or of a spell that makes an attack, and aims at points; not for Fight nor Charge
    fun sightedIn(t: Targeting?): Set<Int> = t?.takeIf { it.kind == TargetKind.ATTACKS || it.kind == TargetKind.CASTS }?.entries.orEmpty()
        .filter { e -> !e.isPoint && e.id != view.activeId && (e.options.any { it.action is Action.Shoot } || e.casts.any { it.stats != null }) }.mapTo(LinkedHashSet()) { it.id }
    // APP-221: and with a weapon ready and nothing to take, to see how far out of range they are
    fun eyeOffers(t: Targeting?, p: Prompt.PickAction): Boolean = sightedIn(t).isNotEmpty() || t?.entries.orEmpty().any { it.isPoint } || (t?.kind == TargetKind.ATTACKS && p.ranges.isNotEmpty())
    /** The aiming view from the active model: at the target [picked] or the first it sees, else at [point]. */
    fun aimCamera(picked: Int?, sighted: Set<Int>, point: Pos?): tc.engine.play.EyeCamera? {
        val me = s.state.active ?: return null
        val at = picked?.takeIf { it in sighted } ?: sighted.firstOrNull().takeIf { point == null }
        return runCatching { s.state.models.firstOrNull { it.id == at }?.let { tc.engine.play.EyeCamera.lookingAt(s.state, me, it) } ?: tc.engine.play.EyeCamera.start(s.state, me, point) }.getOrNull()
    }
    /** APP-197: the unit's small panel, in place of an open sheet; a wide PC window opens its sheet in the list. */
    fun openStats(id: Int) { if (pcNow[0]) sheetId = id else { statId = id; sheetId = null } }
    /** Starts the choice of a target of [kind], [pick] already picked; false when there is none (or [pick] is not one). */
    fun openTargets(kind: TargetKind, pick: Int? = null): Boolean {
        val cur = s.prompt as? Prompt.PickAction ?: return false
        // APP-286: the dimmed Charge button, or C: why no Charge can be taken
        if (kind == TargetKind.CHARGE && cur.charges.isEmpty()) whyNoCharge(cur, view, s.state.board)?.let { refuse(it); return true }
        val t = Targeting.of(kind, cur, pointActs, view, s.state.board) ?: run {
            // APP-287: the dimmed Attacks button, or F: why nothing can be shot
            if (kind == TargetKind.ATTACKS) whyNoShot(cur, view, s.state.board)?.let { refuse(it); return true }
            return false
        }
        if (pick != null && t.entries.none { it.id == pick }) return false
        pendingMove = null; lifted = false; ghost = null; moveCtl = MoveCtl.OFF; moveIntent = false   // APP-260
        setTape(false)   // the taps pick a target now
        statId = null
        val picked = if (pick != null) t.pick(pick) else t
        // APP-282: a look from the active unit becomes the aiming view, with no frame of the table between
        if (lookFrom == cur.active.id && (kind == TargetKind.ATTACKS || kind == TargetKind.CASTS) && eyeOffers(picked, cur))
            aimCamera(picked.entry?.id, sightedIn(picked), picked.point)?.let { eyeCam = it; lookFrom = null }
        target(picked)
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
            on != null -> { statId = null; if (on.id != t.entry?.id) { Sounds.tapped(); target(t.pick(on.id)) } }
            e != null -> { statId = null; aimAt(p) }
            // APP-282: a unit that cannot be taken says why and shows its summary
            else -> tapped(view.models.filter { it.alive && it.pos.x >= 0 }, p, id).let { m ->
                if (m == null) statId = null else {
                    if (!m.mine && m.id != t.entry?.id) refuse(whyNotTarget(t, m, view, s.state.board, inTheWay(s.state, m.id), (prompt as? Prompt.PickAction)?.blockedCharges.orEmpty(), (prompt as? Prompt.PickAction)?.blockedShots.orEmpty()))
                    openStats(m.id)
                }
            }
        }
    }
    // Per-prompt state is reset here rather than by keying remember on the prompt, so the tap handler can never hold a stale state object.
    // APP-286: for each new prompt, also one equal to the last (a network match asks again after a lost line): what was chosen for the old one is gone
    LaunchedEffect(ThisPrompt(prompt)) {
        ghosts.reset()
        if (!lookStays(prompt)) endLook()   // APP-271: a question is answered at the table
        if (prompt !is Prompt.Watching) settling = null
        pendingMove = null; selected = null; gunPicked = false; placing = null; previewId = null; statId = lookFrom?.takeIf { !pcNow[0] }; armed = null; sinPick = emptyMap(); ghost = null; lifted = false
        pointAim = null; pointAt = null; pointPv = null; pointSin = 1; if (lookFrom == null) eyeCam = null
        hoverId = null; hoverFoe = null; hoverCell = null; pointLocked = false
        // A split Move or Dash keeps its mode across the prompts its step can open (Black Heart, Blood Markers on the RISKY roll):
        // only a new Activation, another unit or, for a Dash, a unit that has not Dashed clears it. A Dash step shown as a Move made the
        // next tap a new Move ACTION (fixed-bugs.md, split Dash). Every other new prompt starts with movement off (APP-260).
        if (prompt is Prompt.PickModel || (prompt is Prompt.PickAction && (prompt.active.id != lastStep?.second || (lastStep?.first == MoveCtl.DASH && view.active?.dashed != true)))) lastStep = null
        moveCtl = (prompt as? Prompt.PickAction)?.let { startCtl(it, lastStep?.first) } ?: MoveCtl.OFF
        moveIntent = moveCtl != MoveCtl.OFF     // the next step of a move in progress keeps the terrain visible
        target(when {
            // APP-182: these two ask only for a target
            prompt is Prompt.StrayShot -> Targeting.answers(prompt.options.map { it.id }, prompt.shooter.id, view, s.state.board)
            prompt is Prompt.AutomaticTarget -> Targeting.answers(prompt.options.map { it.id }, prompt.shooter.id, view, s.state.board)
            else -> null
        }, prompt)
    }
    // APP-269: an ordered Fight or Shoot (APP-270: or Charge) starts at the choice of its target; the shots at a point are told a moment later and join it while nothing is picked.
    val ordered = remember { arrayOfNulls<Prompt>(1) }
    LaunchedEffect(ThisPrompt(prompt), pointActs) {
        val p = prompt as? Prompt.PickAction ?: return@LaunchedEffect
        if (p.command == tc.engine.sim.Command.CHARGE) { if (ordered[0] !== p && p.charges.isNotEmpty() && openTargets(TargetKind.CHARGE)) ordered[0] = p; return@LaunchedEffect }
        if (p.command != tc.engine.sim.Command.FIGHT && p.command != tc.engine.sim.Command.SHOOT) return@LaunchedEffect
        val points = pointActs.any { !it.cast }
        val now = targetNow()
        val open = if (ordered[0] !== p) points || p.shoots.isNotEmpty() || p.fights.isNotEmpty()
            else points && now != null && now.entry == null && now.entries.none { it.isPoint }
        if (open && openTargets(TargetKind.ATTACKS)) ordered[0] = p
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
        tapNote = ""
        if (prompt is Prompt.SpendOnInjury) { InjuryDraft.extra = 0; InjuryDraft.bloodbath = false }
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
    val shownOption = armedOption ?: hoverFoe?.takeIf { armed == null && pendingMove == null && !lifted && pointAim == null }?.let { foe ->
        if (targeting == null) options.firstOrNull { it.targetId == foe } else targeting.takeIf { it.picking }?.entries?.firstOrNull { it.id == foe }?.options?.firstOrNull()
    }
    val sighted: Set<Int> = sightedIn(targeting)
    val eyeOffered = !acting && prompt is Prompt.PickAction && eyeOffers(targeting, prompt)
    val eyeNow = eyeCam.takeIf { lookFrom == null && prompt is Prompt.PickAction && eyeOffered }
    LaunchedEffect(eyeOffered) { if (!eyeOffered && lookFrom == null) eyeCam = null }
    // APP-271: the unit looked from, where it stood until the move it is making is over: the eyes go with it then, not at each step, which would build the table anew
    val walker = (play?.fx?.motion as? tc.engine.sim.Motion.Travel)?.actor
    val lookStood = remember { arrayOfNulls<tc.engine.play.ModelView>(1) }
    val looker = lookFrom?.let { view.model(it) }?.takeIf { it.canLook }?.let { m -> if (m.id == walker) lookStood[0]?.takeIf { it.id == m.id } ?: m else m }
    SideEffect { lookStood[0] = looker }
    LaunchedEffect(lookFrom, looker == null) { if (looker == null) endLook() }
    val lookCam = if (looker == null || !hd && !hdOpening) null else eyeCam?.let { e -> remember(e, looker, view) { e.from(looker, view.models, s.state.board) } }
    /** Whether 👁 on a unit's panel can look from its eyes now: a match under way, nothing being chosen or to answer. */
    val lookOffered = TABLE_3D && view.turn > 0 && lookStays(prompt) && (hd || !acting) && targeting == null && pointAim == null && pendingMove == null && placing == null
    /** APP-271: 👁 on the panel of the unit [id], anyone's: looks from its eyes at its nearest enemy. It spends and picks nothing. */
    fun startLook(id: Int): Boolean {
        val m = view.model(id)?.takeIf { it.canLook && lookOffered } ?: return false
        val e = runCatching { tc.engine.play.EyeCamera.of(m, view.models, s.state.board) }.getOrNull() ?: return false
        setTape(false); closeFull()
        lifted = false; ghost = null; tapNote = ""   // APP-282: a unit picked up is put back
        if (lookFrom == null) lookFlat = !hd && !hdOpening
        eyeCam = e; lookFrom = id
        show3d(true)
        return true
    }
    /** APP-182: 👁 looks from the active model's eyes at the picked target or point, else the nearest target (from the 2D map it switches to 3D); a second tap comes back with the choice kept. */
    fun eyeSwitch() {
        if (hd && eyeNow != null) { eyeCam = null; return }
        s.state.active ?: return
        setTape(false)
        eyeCam = aimCamera(targeting?.entry?.id, sighted, pointAt)
        show3d(true)
    }
    val targetDraw: TargetMarks? = if (acting || targeting == null) null else remember(targeting, view, refused) { targetMarks(targeting, view, refused) }
    val armedTarget = if (targeting != null) targeting.entry?.id?.takeIf { it != TargetEntry.POINT && it != view.activeId } else options.firstOrNull { it.action == armed }?.targetId ?: (armed as? Action.Cast)?.targetId?.takeIf { it >= 0 }
    // APP-250: the target's own cover, when the rules see it over that, is not drawn, nor (APP-257) the scatter that hides it (Rulebook p.31); it comes back when another target or a point is aimed at
    val eyeAim = if (eyeNow == null) null else remember(armedTarget, pointAim != null, view) {
        val t = if (pointAim != null) null else armedTarget ?: return@remember null
        runCatching { s.state.active?.let { me -> eyeNow.aimedAt(s.state, me, s.state.models.firstOrNull { it.id == t }) } }.getOrNull()
    }
    // APP-271: and in a look, that of the seen model the crosshair rests on
    var lookAimed by remember(lookFrom) { mutableStateOf<Int?>(null) }
    val lookAim = if (lookCam == null || looker == null) null else remember(lookAimed, looker, view) { runCatching { lookCam.aimedAt(looker, lookAimed?.let { view.model(it) }?.takeIf { it.canLook }, view.models, s.state.board) }.getOrNull() }
    val eyeDrawn = lookCam?.let { e -> lookAim?.let { e.withTarget(it) } ?: e } ?: if (eyeAim == null) eyeNow else eyeNow?.withTarget(eyeAim)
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
    // APP-182: while a target is chosen, only the enemies that can be taken are marked; the friends a spell can take are in `overlays0`
    val chosenFrom: Set<Int>? = targeting?.entries?.mapNotNullTo(HashSet()) { e -> view.model(e.id)?.takeIf { it.id != view.activeId }?.id }
    val attackable: Set<Int> = if (preview != null) preview.shoot.keys + preview.charge + preview.melee
        else chosenFrom?.filterTo(HashSet()) { view.model(it)?.mine == false } ?: options.mapNotNull { it.targetId }.toSet()

    // APP-246, APP-280: all of the terrain shows; for a unit in a building, or on its way into one, it shows up to 2" above it, on both tables. A ceiling set by
    // hand (▲ ▼, a tap on a slice or on a wall that opens a building) lasts until the next choice; while models are placed nothing is selected, so all of it shows until one is set by hand, which then stays
    val placingModels = view.turn == 0 || prompt is Prompt.Deploy || prompt is Prompt.DeployAltar
    var byHand by remember(s) { mutableStateOf<Int?>(null) }
    val aimedCell = pointAt.takeIf { pointAim != null }
    LaunchedEffect(placingModels, view.activeId, previewId, armedTarget, aimedCell, play?.fx?.id) { if (!placingModels) byHand = null }
    // APP-280: the route slices once the finger has lifted; while a ghost is held, the one laid before counts, or the point under the finger would move
    val laid = remember(s) { arrayOf(emptyList<Pos>()) }
    pendingMove.let { pm -> if (pm?.path?.held == null) laid[0] = if (pm == null) emptyList() else pm.cells + listOfNotNull((pm.action as? Action.Retreat)?.to) }
    val cut = if (placingModels) byHand?.let { HeightCut.byHand(s.state.board, it) } ?: HeightCut.NONE
        else HeightCut.of(view, s.state.board, play?.fx, armedTarget, aimedCell, previewId, byHand, on = Settings.terrainByHeight, eye = eyeDrawn != null, route = laid[0])
    val cutNow by rememberUpdatedState(cut)
    fun shown(x: Float, y: Float): Pos = shownCell(s.state.board, x, y, cutNow)
    /** The level a model put down at ([x], [y]) is meant for (`Ask.deploySnap`): beside a deck, the decks' while they show. */
    fun levelAt(x: Float, y: Float): Int = shown(x, y).let { p -> if (s.state.board.deckOver(p) != null) p.up else if (cutNow.none) 1 else 0 }
    /** A ceiling high enough for [p], where it is cut now. */
    fun raise(p: Pos): Boolean { byHand = cutNow.raisedTo(s.state.board, p) ?: return false; return true }
    val ceilings = remember(s.state.board) { HeightCut.steps(s.state.board) }
    fun step(up: Boolean): Boolean { byHand = cutNow.step(ceilings, up, byHand) ?: return false; return true }
    val ceilingShown: Ceiling? = if (ceilings.size == 1) null else {
        // what the unit can reach (the one acting, else the one previewed) or aim at above the ceiling
        val more = remember(prompt, preview, attackable, cut, view) {
            val cells = (prompt as? Prompt.PickAction)?.let { it.moveCells + it.dashCells + it.retreatCells } ?: preview?.let { it.moveCells + it.dashCells }.orEmpty()
            !cut.none && (cells.any { cut.isCut(s.state.board, it) } || attackable.any { id -> view.model(id)?.pos?.let { cut.isCut(s.state.board, it) } == true })
        }
        fun go(up: Boolean): (() -> Unit)? = if (cut.step(ceilings, up, byHand) == null) null else { { step(up) } }
        Ceiling(if (byHand == HeightCut.UNDER) byHand else cut.ceiling, up = go(true), down = go(false), more = more)
    }

    fun setPath(p: tc.engine.play.GhostPath?) {
        val pa = s.prompt as? Prompt.PickAction
        if (p != null) { armed = null; statId = null }   // APP-282: laying a path closes the summary
        pendingMove = if (p == null || pa == null) null else PendingMove.of(p, pa.active.pos)
    }

    // APP-260: the mode on now; one with nowhere to go is off.
    fun ctl(p: Prompt): MoveCtl = if (p !is Prompt.PickAction) MoveCtl.OFF else openCtl(p, moveCtl)
    fun dashOn(p: Prompt) = ctl(p) == MoveCtl.DASH

    // Switching between Move and Dash re-plans a route that is already waiting for confirmation, so ✔ never confirms the other mode's action.
    // Off and Retreat clear it (a path of ghosts is a Move's or a Dash's).
    fun setCtl(p: Prompt.PickAction, to: MoveCtl) {
        val from = ctl(p)
        moveCtl = to
        if (to == MoveCtl.OFF || to != from) { lifted = false; tapNote = "" }
        moveIntent = to != MoveCtl.OFF
        val pm = pendingMove ?: return
        if (to == MoveCtl.OFF || to == MoveCtl.RETREAT || from == MoveCtl.RETREAT || pm.path == null) setPath(null)
        // MOVE-14: the ghosts still in the new range stay, the rest turn red
        else ghosts.lay({ pendingMove?.path?.let { switchTo(it, to == MoveCtl.DASH) } }) { setPath(it) }
    }
    /** Sets the mode and, with it on, brings the active unit and its reach into view. */
    fun chooseCtl(p: Prompt.PickAction, to: MoveCtl) {
        endLook(); statId = null   // APP-282
        setCtl(p, to)
        if (to != MoveCtl.OFF) cam.send("focus", (if (to == MoveCtl.DASH) p.dashBudget else p.moveBudget).toFloat())
    }
    /** RULES-32: the bar's Retreat, on and off. */
    fun toggleRetreat(p: Prompt.PickAction) = chooseCtl(p, if (ctl(p) == MoveCtl.RETREAT) MoveCtl.OFF else MoveCtl.RETREAT)
    fun awayNote(p: Prompt.PickAction, cell: Pos): String? = awayKey(p, ctl(p), cell)?.let { Tr.t(it) }

    // Black Heart armed or taken back in the action bar changes the odds of the roll a waiting route needs: ask the engine again.
    fun withFreshTests(pm: PendingMove) {
        pm.path?.let { p -> ghosts.lay({ settle(p) }) { g -> if (pendingMove === pm && g != null) pendingMove = PendingMove.of(g, pm.from) }; return }
        val to = (pm.action as? Action.Retreat)?.to ?: return
        s.ask(Ask.route(to, retreat = true)) { r -> if (pendingMove === pm) pendingMove = PendingMove(pm.action, pm.from, pm.cells, pm.cost, pm.notes, r.tests) }
    }

    // What dragging or putting down the active model means now: the cells of the mode on, none with it off (APP-260).
    class MoveMode(val cells: Set<Pos>, val dash: Boolean, val retreat: Boolean)
    fun moveMode(pa: Prompt.PickAction): MoveMode {
        val mode = ctl(pa)
        val cells = when (mode) { MoveCtl.OFF -> emptySet(); MoveCtl.MOVE -> pa.moveCells; MoveCtl.DASH -> pa.dashCells; MoveCtl.RETREAT -> pa.retreatCells }
        return MoveMode(cells, mode == MoveCtl.DASH, mode == MoveCtl.RETREAT)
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
                if (cells != null) { armed = null; statId = null; pendingMove = PendingMove(Action.Retreat(snap.to, snap.at), pa.active.pos, cells, "${r.cost}", r.notes, r.tests) }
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
        placing = Placing(kind, m, at); ghost = null; settling = null; tapNote = ""; statId = null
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

    /** APP-197, APP-282: a tap on a unit that does not act on it: its summary ([openStats]); the same unit again keeps it. */
    fun showStats(id: Int) { Sounds.tapped(); openStats(id) }
    /** The summary of the unit under a tap, if there is one; a tap on empty ground closes it. */
    fun readUnit(p: Pos, id: Int?): Boolean {
        val on = tapped(s.view.models.filter { it.alive && it.pos.x >= 0 }, p, id)
        if (on == null) statId = null else showStats(on.id)
        return on != null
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
            is Prompt.Watching -> if (!acting) readUnit(p, id)
            is Prompt.Deploy -> {
                if (readUnit(p, id)) return   // APP-282: a unit already on the table is read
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
                // A tap previews a unit (its reach and targets); only ▶ Activate under it (APP-214) or Enter activates it, never a tap (APP-276).
                val m = tapped(v.models.filter { mv -> cur.candidates.any { it.id == mv.id } }, p, id)?.let { mv -> cur.candidates.first { it.id == mv.id } }
                val pv = preview.takeIf { previewId != null }   // APP-119: a hovered preview does not turn a tap into an activation
                // APP-76, APP-197: a tap on an enemy, or on a model of yours that cannot activate, opens its small panel; the selected one stays selected
                val other = if (m == null) tapped(v.models.filter { it.alive }, p, id) else null
                when {
                    other != null -> showStats(other.id)
                    m == null && statId != null && statId != previewId -> statId = null
                    m == null && pv != null && tc.engine.play.RangeShape.contains(tc.engine.play.RangeShape.on(pv.reach, p.up), at.x.toDouble(), at.y.toDouble()) -> {
                        // a point in the previewed unit's range moves nothing until the unit is activated (APP-260)
                        refuse(Tr.t("ui.map.note.activateFirst"))
                    }
                    m == null -> if (previewId != null) { previewId = null; statId = null } else refuse(Tr.t("ui.map.note.noUnit"))
                    previewId == m.id -> { Sounds.tapped(); if (!pcNow[0]) sheetId = null; statId = m.id }   // APP-276: it stays selected, its own panel back
                    else -> { Sounds.tapped(); select(m.id, tapped = true); if (!pcNow[0]) sheetId = null }
                }
            }
            is Prompt.PickAction -> {
                targetNow()?.let { tapTarget(it, p, id); return }   // APP-182
                // Lift-to-move (MOVE-1): a tap on the active model picks it up; the next tap anywhere puts it down on the reachable spot nearest
                // that cell, and its route waits for ✔ as a drag's does. A tap on the held model puts it back; a tap on an enemy drops it and targets.
                // MOVE-14: with a path laid, a tap on its last ghost takes that one away, and one on the model clears the path.
                val held = lifted
                lifted = false
                val path = pendingMove?.path
                val onGhost = if (held || path == null) null else v.model(cur.active.id)?.let { PathDraw(it, path, s.state.board).ghostAt(at) }
                if (path != null && onGhost != null) { if (onGhost == path.ghosts.lastIndex) ghosts.lay({ removeLast(path) }) { setPath(it) }; return }
                if (p == cur.active.pos && (id == null || id == cur.active.id)) {
                    openStats(cur.active.id)   // APP-282: its summary, and what the tap does now
                    if (held || path != null) { pendingMove = null; tapNote = Tr.t("ui.map.note.putBack") }
                    else if (moveMode(cur).cells.isEmpty()) refuse(awayNote(cur, p) ?: if (ctl(cur) == MoveCtl.OFF) Tr.t("ui.map.note.pressMove") else Tr.t("ui.map.note.cannotMove"))
                    else { Sounds.tapped(); lifted = true; pendingMove = null; ghost = null; armed = null; tapNote = Tr.t("ui.map.note.pickedUp") }
                    return
                }
                val enemy = tapped(v.models.filter { !it.mine && it.alive }, p, id)
                // APP-282: with no action pressed an enemy is only read; Attacks, Charge or Act targets it
                if (enemy != null) { showStats(enemy.id); return }
                // APP-197: a friend is no target: its small panel, unless the tap puts the held model down or goes on with a path
                if (!held && pendingMove == null) {
                    val friend = tapped(v.models.filter { it.mine && it.alive && it.id != cur.active.id }, p, id)
                    if (friend != null) { showStats(friend.id); return }
                }
                statId = null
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
                    // APP-259: only the Retreat button Retreats
                    val act: Action.Retreat? = if (laid == null && path == null && p in cur.retreatCells && mm.retreat) Action.Retreat(p) else null
                    if (laid == null && act == null) {
                        // a tap out of range leaves the path as it is
                        if (path != null) refuse(awayNote(cur, p) ?: blockedClimbs(cur, dash)[p] ?: Tr.t("ui.map.note.outOfReach"))
                        else if (pendingMove != null) pendingMove = null
                        else if (armed != null) armed = null
                        else refuse(awayNote(cur, p) ?: blockedClimbs(cur, dash)[p] ?: Tr.t("ui.map.note.outOfReach"))   // MOVE-13: a refused climb says why
                    } else {
                        if (laid != null) { setPath(laid); return@landed }
                        if (act == null) return@landed
                        val pm0 = pendingMove
                        val sent = pm0?.action
                        if (sent is Action.Retreat && sent.to == act.to) { pendingMove = null; lastStep = null; Sounds.ui(UiSound.CONFIRM); s.act(sent); return@landed }   // tapping the same cell again confirms a Retreat
                        placeGhost(cur, at.x, at.y) { refuse(Tr.t("ui.map.note.noRoute")) }   // APP-292: a tap lays the ghost a drag does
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
                val t = targetNow()   // APP-182: a tap picks, ✔ answers
                if (h != null) { if (t != null) target(t.pick(h.id)) else { Sounds.ui(UiSound.CONFIRM); s.strayShot(h) } } else { refuse(Tr.t("ui.map.note.stray")); readUnit(p, id) }
            }
            is Prompt.AutomaticTarget -> {
                val h = tapped(v.models.filter { mv -> cur.options.any { it.id == mv.id } }, p, id)?.let { mv -> cur.options.first { it.id == mv.id } }
                val t = targetNow()
                if (h != null) { if (t != null) target(t.pick(h.id)) else { Sounds.ui(UiSound.CONFIRM); s.automaticTarget(h) } } else { refuse(Tr.t("ui.map.note.stray")); readUnit(p, id) }
            }
            is Prompt.DeployAltar -> if (p in cur.anchors) altarSnap(setOf(p), at.x, at.y)?.let { place(PlaceKind.ALTAR, null, it) } else if (!readUnit(p, id)) refuse(Tr.t("ui.map.note.altar"))
            is Prompt.PuppetMove -> if (p in cur.options) { Sounds.ui(UiSound.CONFIRM); s.puppetMove(p) } else if (!readUnit(p, id)) refuse(Tr.t("ui.map.note.puppet"))
            is Prompt.ChooseCell -> if (p in cur.card.options) { Sounds.ui(UiSound.CONFIRM); s.chooseCell(p) } else if (!readUnit(p, id)) refuse(Tr.t("ui.map.note.cell"))
            is Prompt.EvadeWhere -> if (p in cur.options) { Sounds.ui(UiSound.CONFIRM); s.evadeTo(p) } else if (!readUnit(p, id)) refuse(Tr.t("ui.map.note.evade"))
            is Prompt.ChargeWrap -> {
                val o = cur.options.firstOrNull { it.to == p }
                if (o != null) { Sounds.ui(UiSound.CONFIRM); s.chargeWrap(o) } else if (!readUnit(p, id)) refuse(Tr.t("ui.map.note.wrap"))
            }
            else -> readUnit(p, id)
        }
    }

    // ▶ Activate under the model (APP-214; in the bar while the model is off the screen, APP-129): after any pause or dice
    fun activatePreviewed() {
        if (s.pausing) skipPause()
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
    val rangeDraw0: RangeDraw? = if (acting) null else remember(prompt, preview, pointAim == null, targeting == null, ctl(prompt)) {
        when (prompt) {
            is Prompt.PickModel -> preview?.let { rangeOf(it) }
            is Prompt.PickAction -> if (pointAim != null || targeting != null) null else rangeOf(prompt, ctl(prompt), s.state.board::standableAt)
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
    val eyeRange: Int? = if (pointAim != null) pointAim?.range else (armedOption?.weaponRange ?: armedOption?.range ?: (prompt as? Prompt.PickAction)?.casts?.firstOrNull { it.action == armed && it.action.targetId >= 0 && it.stats != null }?.range)
    val eyeSight: tc.engine.play.EyeCamera.Aim? = eyeNow?.takeIf { !acting && prompt is Prompt.PickAction }?.let { e ->
        val guns = remember(prompt, targeting, pointActs) { targeting?.let { eyeReaches(it, prompt as Prompt.PickAction, pointActs) }.orEmpty() }
        val pictures = remember(view, sighted) {
            view.models.filter { (!it.mine || it.id in sighted) && it.alive && it.pos.x >= 0 && s.state.board.inBounds(it.pos) }.map { tc.engine.play.TableSprites.standee(s.state.board, it) }
        }
        remember(e, view, guns, pictures) { runCatching { s.state.active?.let { e.aim(s.state, it, pictures, guns) } }.getOrNull() }
    }
    // APP-271: the rangefinder, always on in the Eye view: what is under the crosshair, a unit on its way left out
    val eyesOf = if (lookCam != null) looker else if (eyeNow != null) view.activeId?.let { view.model(it) } else null
    val reading: tc.engine.play.Reading? = if (eyeDrawn == null || eyesOf == null) null else remember(eyeDrawn, eyesOf, view, walker) {
        runCatching { tc.engine.play.Rangefinder.read(eyeDrawn, eyesOf, view.models.filter { it.id != walker || it.id == eyesOf.id }, s.state.board) }.getOrNull()
    }
    val eyePlate: (tc.engine.play.SeenParts?, tc.engine.play.FigureAt.Under?) -> List<PlateLine> = { seen, on -> reading?.let { r ->
        val aimedAt = when (r) { is tc.engine.play.Reading.Model -> r.id == shownOption?.targetId; is tc.engine.play.Reading.Ground -> pointAim != null && shownOption?.targetId == null && r.cell == pointAt; else -> false }
        plateLines(r, readingName(r, view), eyeSight, aimLine.takeIf { aimedAt && lookCam == null }, seen, on)
    }.orEmpty() }
    val restsOn = (reading as? tc.engine.play.Reading.Model)?.takeIf { lookCam != null && it.view != tc.engine.sim.Sight.View.NONE }?.id
    LaunchedEffect(lookFrom, restsOn) { if (lookFrom != null && restsOn != lookAimed) { kotlinx.coroutines.delay(CROSS_REST_MS); lookAimed = restsOn } }
    // nor does the camera leave a look to follow a shot
    LaunchedEffect(toFollow?.id, lookCam != null) { if (lookCam != null && toFollow != null) followedId = toFollow.id }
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
            points.isEmpty() -> crossAsked = on to CrossShots(direct, if (direct.isEmpty() && foe != null) outOfRange(eyeSight) ?: whyNotTarget(targeting!!, foe, view, s.state.board, inTheWay(s.state, foe.id), noShot = (prompt as? Prompt.PickAction)?.blockedShots.orEmpty()) else null)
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
    val pathDraw: PathDraw? = pendingMove?.path?.takeIf { !acting && prompt is Prompt.PickAction }?.let { p -> view.models.firstOrNull { it.id == view.activeId }?.let { m -> remember(p, m, view.models) { PathDraw(m, p, s.state.board, view.models) } } }

    // APP-98, APP-187: when the turn passes to you the camera goes to the nearest model that can activate, which is selected, and when you are asked something to the model it is about.
    // `asked` is the last question; `theirTurn` whether the opponent has acted (not merely reacted) since you last chose a model or an ACTION.
    val asked = remember { arrayOfNulls<Prompt>(1) }
    val theirTurn = remember { booleanArrayOf(true) }
    val activation = remember { arrayOfNulls<Pair<Int, Int>>(1) }   // APP-253: the last Activation of yours the camera went to: its number and its model
    val lastSeen = remember { intArrayOf(-1, -1) }   // APP-187: the Turn and the Activation at your last choice (with animations off nothing plays that would set `theirTurn`)
    val spellMoved = remember { booleanArrayOf(false) }              // APP-268: a spell of yours has asked where its model goes
    LaunchedEffect(play?.fx?.id) { play?.fx?.let { if (it.byAi && !it.reaction) theirTurn[0] = true } }
    LaunchedEffect(prompt, acting) {
        if (acting || prompt === Prompt.Watching || prompt === Prompt.Starting) return@LaunchedEffect
        val passed = theirTurn[0] || view.turn != lastSeen[0] || view.activationNo > lastSeen[1]
        val before = asked[0]
        val go = CameraFocus.moves(prompt, before, passed)
        asked[0] = prompt
        if (prompt is Prompt.ChooseCell && prompt.card.spellMove) spellMoved[0] = true
        if (prompt is Prompt.PickModel) spellMoved[0] = false
        if (prompt is Prompt.PickModel || prompt is Prompt.PickAction) { theirTurn[0] = false; lastSeen[0] = view.turn; lastSeen[1] = view.activationNo }
        // APP-253: an Activation of yours starts: the camera goes to its model once;
        // APP-268: and to where it now stands after a spell that moved it, which no walk shows
        if (prompt is Prompt.PickAction) {
            val now = view.activationNo to prompt.active.id; val starts = CameraFocus.starts(now, activation[0])
            activation[0] = now
            val landed = spellMoved[0]; spellMoved[0] = false
            if ((starts || landed) && Settings.cameraFollow) view.model(prompt.active.id)?.takeIf { it.pos.x >= 0 }?.let {
                // APP-279, APP-291: at your zoom, also for your last unit, which activates by itself with no choice before it
                if (starts) cam.pick(it) else cam.show(tc.engine.play.CameraDirector.forPrompt(it))
            }
        }
        if (!go) return@LaunchedEffect
        // the 2D map starts on the whole field: before it is laid out the camera looks at the middle
        val c = focusCtl.centre?.invoke() ?: androidx.compose.ui.geometry.Offset(s.state.board.width / 2f, s.state.board.height / 2f)
        val m = CameraFocus.focusOf(prompt, view, c.x.toDouble(), c.y.toDouble())?.let { view.model(it) } ?: return@LaunchedEffect
        // APP-187: your turn starts with that model selected (not activated), unless you have already tapped one while the last action played
        if (prompt is Prompt.PickModel) {
            val tapped = previewId   // one you tapped while the last action played
            if (tapped == null) select(m.id, tapped = true)
            val one = if (tapped == null) m else view.model(tapped)?.takeIf { t -> prompt.candidates.any { it.id == t.id } }
            if (Settings.cameraFollow) one?.let { cam.pick(it) }   // APP-279: once, to the unit selected
        } else if (Settings.cameraFollow) cam.show(tc.engine.play.CameraDirector.forPrompt(m))
    }
    // APP-102, APP-182: an enemy's picture tapped in the Eye view is picked as the target
    fun eyeTarget(id: Int) { targetNow()?.let { t -> view.model(id)?.let { tapTarget(t, it.pos, id) } } }
    // APP-119: the mouse over the table shows what a tap there would: a unit's reach, an enemy's odds, the way to a cell, a deploying model's place, an aim
    fun hover(p: Pos?, id: Int?, at: androidx.compose.ui.geometry.Offset) {
        val cur = s.prompt
        val v = s.view
        val still = !acting && !s.pausing && !diceRolling && !tapeOn
        hoverId = null; hoverFoe = null; hoverCell = null
        hoverUnit = p?.let { tapped(v.models.filter { it.alive }, it, id) }?.id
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
    // APP-288: nor while it goes to a roll on a target
    val lockId = if (!Settings.cameraFollow || look?.of?.target != null) null else lockOn(play?.fx, prompt, lastLock[0])
    SideEffect { lastLock[0] = lockId; cam.locked = lockId != null }
    LaunchedEffect(prompt, previewId) { if (prompt is Prompt.PickModel || prompt is Prompt.PickAction) cam.freed = false }
    val lastFx = remember { arrayOfNulls<Fx>(1) }
    // APP-253, APP-288: before a roll with no animation the camera goes to its models, and the game goes on once it stands: at once when it had no way to go
    LaunchedEffect(look) {
        val l = look ?: return@LaunchedEffect
        val began = uptimeMillis()
        (if (Settings.cameraFollow) tc.engine.play.CameraDirector.forRoll(l.of, view) else null)?.let { shot ->
            cam.look(l, shot, turn = l.of.actor != null && l.of.target != null)
            suspend fun wait(ok: () -> Boolean) { while (!ok() && uptimeMillis() - began < tc.engine.play.FxTiming.STAND_MS) androidx.compose.runtime.withFrameNanos { } }
            wait { focusCtl.told(l) }
            if (!focusCtl.still(l)) { wait { focusCtl.still(l) }; waitUntil { began + tc.engine.play.FxTiming.LEAD_MS } }
        }
        if (look === l && !l.ended) { l.ended = true; s.skipDice() }
    }
    LaunchedEffect(play?.fx?.id) { play?.fx?.let { f -> if (lastFx[0]?.let { tc.engine.play.CameraDirector.goesOn(it, f) } != true) cam.freed = false; lastFx[0] = f } }
    val hoverTo = hoverCell?.takeIf { hoverMode != null && it in hoverMode.cells }
    val hoverRoute: tc.engine.play.Reply.Route? = rememberAsk(s, prompt, hoverTo, hoverMode?.dash, initial = null) {
        hoverTo?.let { to -> Ask.route(to, retreat = hoverMode!!.retreat, dash = hoverMode.dash) }
    }

    // APP-119: the ✔ of a move, for its button and for Enter
    fun confirmMove(pm: PendingMove) {
        if (pendingMove !== pm || ghosts.busy) return
        val a = pm.action ?: return
        Sounds.ui(UiSound.CONFIRM)
        pendingMove = null
        val mover = (prompt as? Prompt.PickAction)?.active?.id
        lastStep = mover?.let { when (a) { is Action.Dash -> MoveCtl.DASH to it; is Action.Move -> MoveCtl.MOVE to it; else -> null } }
        s.act(a)
    }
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
            sheetId != null && !(pcNow[0] && forcesOpen) -> sheetId = null
            historyOpen -> historyOpen = false
            forcesOpen -> forcesOpen = false
            tapeOn -> setTape(false)
            lookFrom != null -> endLook(panel = true)
            placing != null -> cancelPlace()
            targeting != null -> if (eyeNow != null) eyeCam = null else target(targeting.back())
            pendingMove != null -> pendingMove = null
            lifted -> { lifted = false; tapNote = "" }
            ctl(prompt) != MoveCtl.OFF -> (prompt as? Prompt.PickAction)?.let { setCtl(it, MoveCtl.OFF) }   // APP-260: then the mode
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
        when {
            pm != null -> confirmMove(pm)
            placing != null && sheetId == null -> confirmPlace()
            targeting != null -> return (quiet() || targeting.kind == TargetKind.ANSWER) && (fireCross(tell = false) || fire())
            prompt is Prompt.PickModel && previewId != null -> activatePreviewed()   // as ▶ Activate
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
    // APP-279: a unit you select is brought to the middle once; with "Camera follows the action" off, at the zoom there is
    fun bringTo(m: ModelView) { if (Settings.cameraFollow) cam.pick(m) else cam.centre(m.atX, m.atY) }
    // APP-214: the arrows and Tab: previews the next model ([step] 1) or the one before (-1) and brings it into view, as a tap on it does
    fun nextModel(step: Int = 1): Boolean {
        val cur = prompt as? Prompt.PickModel ?: return false
        val id = pickStep(pickOrderOf(cur), previewId, step) ?: return false
        Sounds.tapped(); select(id, tapped = true)
        view.model(id)?.let { bringTo(it) }
        return true
    }
    fun bar(cmd: Cmd): Boolean {
        val cur = prompt as? Prompt.PickAction ?: return false
        if (!quiet() || pendingMove != null || s.prompt !== cur) return false
        // APP-182: the target row, also while another choice shows in it
        when (cmd) {
            Cmd.FIGHT -> return openTargets(TargetKind.ATTACKS)
            Cmd.CHARGE -> return openTargets(TargetKind.CHARGE)
            Cmd.ACT -> return openTargets(TargetKind.CASTS)
            else -> if (targeting != null) return false
        }
        when {
            // APP-260: M presses the button, R is Retreat
            cmd == Cmd.MOVE && (cur.moveCells.isNotEmpty() || cur.dashCells.isNotEmpty()) -> chooseCtl(cur, nextCtl(cur, ctl(cur)))
            cmd == Cmd.RETREAT && cur.retreatCells.isNotEmpty() -> toggleRetreat(cur)
            cmd == Cmd.END -> { endLook(); s.endActivation() }
            else -> return false
        }
        return true
    }
    // APP-274: Esc with nothing to cancel pauses, but not over a question that only its sheet answers; taken either way, so it never leaves the match
    fun pause(): Boolean {
        if (!(promptOpen && prompt.inSheet() && placing == null)) { Sounds.tapped(); menuOpen = true }
        return true
    }
    // APP-275: Tab among the targets of the row, as a tap on the next one
    fun nextTarget(step: Int): Boolean {
        val t = targetNow()?.takeIf { s.prompt === prompt && (quiet() || it.kind == TargetKind.ANSWER) } ?: return false
        val id = pickStep(t.entries.map { it.id }, t.entry?.id, step) ?: return false
        if (id != t.entry?.id) { Sounds.tapped(); target(t.pick(id)); lookAtPicked() }
        return true
    }
    // and among the models to deploy, the gun batteries last, as in their row
    fun nextDeploy(step: Int): Boolean {
        val dp = (prompt as? Prompt.Deploy)?.takeIf { placing == null && s.prompt === it } ?: return false
        val now = if (dp.placesBattery(gunPicked)) GUN_TOKEN else (selected?.takeIf { it in dp.remaining } ?: dp.remaining.firstOrNull())?.id
        val id = pickStep(dp.remaining.map { it.id } + listOfNotNull(GUN_TOKEN.takeIf { dp.batteries > 0 }), now, step) ?: return false
        if (id == now) return true
        Sounds.tapped(); tapNote = ""; ghost = null
        gunPicked = id == GUN_TOKEN
        dp.remaining.firstOrNull { it.id == id }?.let { selected = it }
        return true
    }
    // what the 2D/3D button, the tape's and the Eye view's ⤢ do
    fun switchView() { if (acting) pendingSwitch = !pendingSwitch else show3d(!hd && !hdOpening) }
    fun toggleTape() { setTape(!tapeOn); hoverId = null; hoverFoe = null; hoverCell = null; if (tapeOn) { endLook(); eyeCam = null } }
    fun eyeBack() { if (lookFrom != null) endLook(panel = true) else eyeCam = null }
    // APP-275: when what Space skips was last over
    val calmAt = remember { longArrayOf(0L) }; val busyWas = remember { booleanArrayOf(false) }
    SideEffect { val busy = acting || diceRolling || endNote != null; if (busyWas[0] && !busy) calmAt[0] = uptimeMillis(); busyWas[0] = busy }
    /** Skips the wait, the dice or the animation, if there is one. */
    fun skip(): Boolean {
        cam.follow?.let { it.skip(); calmAt[0] = uptimeMillis(); return true }   // APP-285: a followed shot, as a tap: the rest of the action still plays
        if (s.pausing || endNote != null) skipPause() else if (!landDice()) { val p = play ?: return false; s.skipFx(p.fx.id); play = null }
        calmAt[0] = uptimeMillis()
        return true
    }
    /** The panels' keys, which close what they opened too; null: [cmd] is none of them. */
    fun panelKey(cmd: Cmd): Boolean? {
        when (cmd) {
            Cmd.PAUSE -> menuOpen = !menuOpen
            Cmd.KEYS -> keysOpen = true
            Cmd.ROLLS, Cmd.FORCES, Cmd.INFO -> when {
                menuOpen || cmd == Cmd.ROLLS && pcNow[0] -> return false   // the wide window always shows the rolls
                cmd == Cmd.INFO -> if (sheetId != null && !pcNow[0]) sheetId = null else {
                    if (lookFrom != null) return false
                    sheetId = hoverUnit ?: statId ?: view.activeId ?: return false
                }
                cmd == Cmd.ROLLS -> { val open = historyOpen; closeFull(); historyModel = null; historyOpen = !open }
                else -> { val open = forcesOpen; closeFull(); forcesOpen = !open }
            }
            else -> return null
        }
        Sounds.tapped()
        return true
    }
    /** The camera's keys; null: [cmd] is none of them. */
    fun cameraKey(cmd: Cmd, key: Key): Boolean? {
        val eye = hd && eyeDrawn != null
        val follow = cam.follow   // APP-285: they go round the shot the camera follows
        when (cmd) {
            Cmd.PAN -> cam.held.go(key)
            Cmd.TURN_LEFT, Cmd.TURN_RIGHT -> if (eye || follow != null) cam.held.go(key) else if (hd) cam.send(if (cmd == Cmd.TURN_LEFT) "turn-left" else "turn-right")
            Cmd.ZOOM_IN, Cmd.ZOOM_OUT -> if (follow != null) follow.zoom(if (cmd == Cmd.ZOOM_IN) EYE_ZOOM_STEP.toFloat() else 1 / EYE_ZOOM_STEP.toFloat()) else if (eye) eyeCam = eyeCam?.zoomed(if (cmd == Cmd.ZOOM_IN) EYE_ZOOM_STEP else 1 / EYE_ZOOM_STEP) else cam.send(if (cmd == Cmd.ZOOM_IN) "in" else "out")
            Cmd.FIT -> if (eye) eyeBack() else cam.send("fit")
            Cmd.RESET -> if (!eye) cam.send("reset")
            Cmd.VIEW -> if (!TABLE_3D || eye) return false else { Sounds.tapped(); switchView() }
            Cmd.TAPE -> { Sounds.tapped(); toggleTape() }
            else -> return null
        }
        return true
    }
    /** [first]: a new press of [key], not the repeat of one held down. */
    fun onKey(k: KeyCommand, key: Key = Key.Unknown, first: Boolean = true): Boolean {
        if (optionsOpen || rulesOpen || keysOpen || explainItems != null) return false
        if (!first && k.cmd !in REPEATS) return true
        panelKey(k.cmd)?.let { return it }
        // APP-271: V looks from the unit whose panel is open, and back; a look takes no other key but Esc and Space
        if (k.cmd == Cmd.LOOK && !menuOpen) return when {
            lookFrom != null -> { endLook(panel = statId == lookFrom || lookFrom != view.activeId); true }
            // APP-282: with no summary open, as the bar's 👁
            else -> (sheetId ?: statId)?.let { startLook(it) } ?: (s.prompt is Prompt.PickAction && quiet() && pendingMove == null && targeting == null && view.activeId?.let { startLook(it) } == true)
        }
        if (menuOpen || fullOpen()) return k.cmd == Cmd.CANCEL && back()
        cameraKey(k.cmd, key)?.let { return it }
        // APP-282: in a look from the active unit its bar stays, and so do the bar's keys
        val barKeys = lookFrom == view.activeId && prompt is Prompt.PickAction && k.cmd in setOf(Cmd.MOVE, Cmd.RETREAT, Cmd.FIGHT, Cmd.CHARGE, Cmd.ACT, Cmd.END)
        if (lookFrom != null && k.cmd != Cmd.CANCEL && k.cmd != Cmd.SKIP && !barKeys) return false
        return when (k.cmd) {
            Cmd.CANCEL -> cam.follow != null && skip() || back() || pause()
            Cmd.CONFIRM -> confirm()
            Cmd.CHOICE -> choices.invoke(k.n).also { if (it) Sounds.tapped() }
            Cmd.NEXT, Cmd.PREV -> (if (k.cmd == Cmd.NEXT) 1 else -1).let { nextTarget(it) || nextDeploy(it) || nextModel(it) }
            Cmd.HIGHER, Cmd.LOWER -> eyeNow == null && step(k.cmd == Cmd.HIGHER)
            Cmd.SKIP -> {
                // APP-275: with nothing to skip it accepts, but not at once: the press may have been meant for what just ended
                if (!skip() && lookFrom == null && uptimeMillis() - calmAt[0] >= ACCEPT_AFTER_MS) confirm()
                true
            }
            Cmd.UNDO -> if (s.canUndo) { s.undone()?.let(onSwap); true } else false
            else -> bar(k.cmd).also { if (it) Sounds.tapped() }
        }
    }
    SideEffect { router[0] = { k, key, first -> onKey(k, key, first) } }
    BackHandler(enabled = lookFrom != null) { back() }   // APP-271: Back leaves the look, not the match
    // APP-275: a button that goes away once clicked takes the focus with it: when nothing here has it and nothing lies over the match, the match takes it back
    var focused by remember { mutableStateOf(false) }
    val alone = !optionsOpen && !rulesOpen && !keysOpen && explainItems == null
    val inWindow = androidx.compose.ui.platform.LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(focused, alone, inWindow) {
        if (!focused || !alone || !inWindow) cam.held.clear()
        if (alone) repeat(FOCUS_TRIES) { if (focused) return@LaunchedEffect; androidx.compose.runtime.withFrameNanos { }; runCatching { keyFocus.requestFocus() } }
    }

    // APP-101: a tap on a model also puts it in the middle of the map, unless an action plays (the camera follows that) or the tap aims at it
    fun tapMap(p: Pos, id: Int?, at: androidx.compose.ui.geometry.Offset) {
        if (tapeOn) return   // APP-190: while it is on the table is only measured
        val free = !acting && !s.pausing && !diceRolling && pointAim == null && targetNow() == null
        val aiming = armed != null; val targets = attackable
        val note = endNote
        // APP-280: a tap on a wall or a roof of a building the move can get into, but not end on, opens it, and is all the tap does
        val pa = s.prompt as? Prompt.PickAction
        if (free && !aiming && !lifted && id == null && pa != null && cutNow.ceiling == null && Settings.terrainByHeight && eyeDrawn == null)
            HeightCut.opens(s.state.board, p, moveMode(pa).cells)?.let { byHand = it; return }
        tap(p, id, at)
        if (endNote === note) endNote = null   // APP-185: the end of an Activation is told until your next tap
        if (free && targetNow() == null && centresOn(id, aiming, targets, armed != null)) view.model(id!!)?.let { m ->
            if ((s.prompt as? Prompt.PickModel)?.candidates?.any { it.id == m.id } == true) bringTo(m) else cam.centre(m.atX, m.atY)
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize().systemBarsPadding().displayCutoutPadding()
        .testTag("game.root").clocksTaps(clock.takeIf { Settings.showTimings }).secondaryCancel { back() }
        .onPreviewKeyEvent { e ->
            val k = keyCommand(e)
            if (e.type == KeyEventType.KeyUp) cam.held.release(e.key)
            if (k == null || e.isCtrlPressed || e.isAltPressed || e.isMetaPressed) false
            else if (e.type == KeyEventType.KeyDown) router[0]?.invoke(k, e.key, cam.held.press(e.key)) == true
            // a focused button presses on the key's way up: Space and Enter are taken then too
            else k.cmd == Cmd.SKIP || k.cmd == Cmd.CONFIRM || k.cmd == Cmd.NEXT || k.cmd == Cmd.PREV
        }
        .onFocusChanged { focused = it.hasFocus }.focusRequester(keyFocus).focusable()) {
    // APP-119: a wide PC window has the two forces at the left and the roll history at the right, always
    val pc = maxWidth >= PcLayout.MIN_WIDTH && maxWidth > maxHeight
    val sideKeys = hasKeyboard()
    CompositionLocalProvider(LocalKeyHints provides (pc && sideKeys)) {
    Row(Modifier.fillMaxSize()) {
    if (pc) PcRoster(view, sheetId ?: hoverId ?: hoverFoe ?: previewId, onPick = { id -> sheetId = id; id?.let { view.model(it) }?.let { cam.centre(it.atX, it.atY) } },
        modifier = Modifier.width(PcLayout.RAIL).fillMaxHeight(), onEye = if (lookOffered) ({ startLook(it) }) else null)
    BoxWithConstraints(Modifier.weight(1f).fillMaxHeight()) {
        val wide = pc || maxWidth > maxHeight
        val screenW = maxWidth; val screenH = maxHeight   // the HUD's own boxes cannot read the constraints' scope (APP-48)
        // APP-49: the bands the HUD covers, kept out of the camera's framing
        val promptShown = promptOpen && !menuOpen && prompt.inSheet() && placing == null
        // APP-255: a panel over the whole match gives way to a new question, to deploying and to a target being chosen; one opened after that stays
        LaunchedEffect(promptShown, prompt) { if (promptShown) closeFull() }
        LaunchedEffect(prompt is Prompt.Deploy) { if (prompt is Prompt.Deploy) closeFull() }
        LaunchedEffect(targeting) { if (targeting != null) closeFull() }
        SideEffect { pcNow[0] = pc }
        val full = when { sheetId != null && !pc -> FullPanel.MODEL; historyOpen -> FullPanel.ROLLS; forcesOpen -> FullPanel.FORCES; else -> null }
        // APP-188: while a placement waits, its bar (✕ and ✔) takes the place of the row, or of the Altar's prompt sheet
        val placeShown = placing != null && !menuOpen
        // APP-182: while a target is chosen, its row takes the action bar's place; a question to answer does not wait for the note of the last action
        val targetShown = targeting != null && !menuOpen && (quiet() || targeting.kind == TargetKind.ANSWER)
        hudRects.layoutTick   // read: the dice bound the question under them in portrait
        // APP-283, APP-284: where everything stands, from the screen's size
        val devTools = online == null && Settings.diceTools
        val grid = remember(screenW, screenH, wide, devTools) { HudGrid.of(screenW, screenH, wide, devTools) }
        // APP-236: while you pick a model, the deployment row's panel lists those that can still activate (APP-96: while you deploy, those to place);
        // it takes the bottom instead of the prompt sheet (in landscape too, APP-254)
        val pickShown = !menuOpen && lookFrom == null && prompt is Prompt.PickModel && quiet()
        val rowShown = pickShown || !menuOpen && prompt is Prompt.Deploy && placing == null
        // APP-282: the summary of the unit selected or tapped; what is chosen on the table during your Activation closes it (the wide PC window has the unit's sheet in its list at the left)
        val statModel = statId?.takeIf { lookFrom == null && !pc && !menuOpen && full == null && statFits(prompt, quiet()) }?.let { view.model(it) }?.takeIf { it.alive }
        val rollClock: (tc.engine.sim.RollEvent) -> DiceClock = { e -> diceClocks.of(e, view, play?.fx, play?.startedAt) }
        val rolls = rememberRolls(view, rollClock, gliding = look != null, comesAfter = { if (Settings.leadMs > 0) 0L else 100L }, notBefore = { stripFrom[0] })
        val rollOn = rolls.shown != null
        // APP-88: no bar while an animation or action plays, its dice roll, or the opponent's Activation is told to have ended (APP-185); APP-282: it stays in a look from the active unit, with 👁 lit
        val pa = prompt as? Prompt.PickAction
        val barShown = pa != null && !menuOpen && (lookFrom == null || lookFrom == pa.active.id) && pendingMove == null && targeting == null && quiet()
        // the Activation the bar shows (or last showed, while it slides out)
        val barPrompt = rememberLast(pa.takeIf { barShown })
        // APP-139: ♥ Black Heart and ✦ Blessing Markers set aside, read again after a tap on either (they take no snapshot)
        val boosts = barPrompt?.let { bp -> remember(bp, view, heartTick, blessTick) { rollBoosts(bp, view, s.blackHeartNext, s.blessNext, s.silverNext) } }
        val barLayout = grid.bar(barPrompt?.let { bp -> barButtonsFor(bp, view, ctl(bp), eye = TABLE_3D && view.model(bp.active.id)?.canLook == true, switch = true, points = pointActs, boosts = boosts ?: RollBoosts()).size } ?: 1)
        // every chance is worked out on the information's side: attack odds, charge reach, and the tests an ACTION asks for
        val armedCast = (prompt as? Prompt.PickAction)?.casts?.firstOrNull { it.action == armed }
        val armedArea = (if (pointAim != null) pointPv?.area else null) ?: shownOption?.area ?: armedCast?.area
        val calcTests: List<tc.engine.play.TestView> = pendingMove?.tests ?: ((shownOption?.tests ?: emptyList()) + listOfNotNull(armedCast?.test))
        val oddsShown = !menuOpen && (shownOption != null || armedCast?.stats != null || armedCast?.intoMelee != null || armedArea != null || calcTests.isNotEmpty())
        // what each side has at the moment
        val infoOn = oddsShown || statModel != null
        val menusW = if (!wide) 0.dp else if (promptShown || targetShown || rowShown || placeShown || pendingMove != null) grid.side else if (barShown) barLayout.width else 0.dp
        // APP-294: a question stands on the menus' side; in portrait it takes what it measures, the most it may until then
        val askedH = hudRects.rects["hud-prompt"]?.takeIf { promptShown && !it.isEmpty }?.height?.dp
        val menusH = if (wide) 0.dp else if (promptShown) (askedH ?: grid.questionMax(0.dp)) + HudGrid.GAP else if (targetShown || rowShown || placeShown || pendingMove != null) HudGrid.CARDS_H + HudGrid.GAP else if (barShown) barLayout.height + HudGrid.GAP else 0.dp
        // APP-293: in portrait the notification takes the action bar's place while no menu stands there
        val noteUp = !wide && menusH == 0.dp
        val rollsH = hudRects.rects["hud-roll"]?.takeIf { rollOn && !it.isEmpty }?.height?.dp?.plus(HudGrid.GAP) ?: 0.dp
        // in portrait the question stands beside one thing at the top: the dice, or else the odds or the summary
        val questionMax = grid.questionMax(if (rollsH > 0.dp) rollsH else if (oddsShown || statModel != null) HudGrid.SUMMARY_H + HudGrid.GAP else 0.dp)
        val statRect = if (wide) screenRect(0.dp, grid.panelTop, grid.side, grid.panelTop + grid.panelH) else screenRect(grid.edge, grid.panelTop, grid.edge + grid.side, grid.panelTop + rollsH + HudGrid.SUMMARY_H)
        // a unit read may stand under its summary: the camera brings it to the middle of the table left free
        LaunchedEffect(statModel?.id, wide) {
            val m = statModel?.takeIf { !(lockId == it.id && !cam.freed) && it.pos.x >= 0 } ?: return@LaunchedEffect
            val at = focusCtl.project?.invoke(listOf(m.id)).orEmpty().map { with(density) { it.first.toDp().value.toDouble() to it.second.toDp().value.toDouble() } }
            if (tc.engine.play.ScreenRect.around(at, STAT_CLEAR)?.overlaps(statRect) == true) { if (lockId != null) cam.freed = true; cam.centre(m.atX, m.atY) }
        }
        // the bands at rest: they change with what is asked, not with the dice of an action, so the camera stays still while one plays
        val restRight = if (!wide) 0.dp else if (promptShown || targeting != null || rowShown || placeShown) grid.side else if (pa != null) barLayout.width else 0.dp
        val restBottom = grid.panelBottom + if (wide) 0.dp else if (promptShown) grid.questionMax(0.dp) + HudGrid.GAP else if (targeting != null || rowShown || placeShown) HudGrid.CARDS_H + HudGrid.GAP else if (pa != null) barLayout.height + HudGrid.GAP else 0.dp
        val restInfo = promptShown && rolls.shown?.open == true || statModel != null || targeting != null && pa != null
        val hudInsets = tc.engine.play.ViewInsets.of(screenW.value.toDouble(), screenH.value.toDouble(), if (wide && restInfo) grid.side.value.toDouble() else 0.0,
            (grid.panelTop + if (wide) 0.dp else if (statModel != null) HudGrid.SUMMARY_H else 0.dp).value.toDouble(), restRight.value.toDouble(), restBottom.value.toDouble())
        // what lies over the map's edges now: the 2D map's own edges may be moved in as far, and the 3D table is turned by a tap beside it
        val overMap = tc.engine.play.ViewInsets.of(screenW.value.toDouble(), screenH.value.toDouble(), if (wide && (infoOn || rollOn)) grid.side.value.toDouble() else 0.0,
            (grid.panelTop + if (wide) 0.dp else if (statModel != null) HudGrid.SUMMARY_H else 0.dp).value.toDouble(), menusW.value.toDouble(), (grid.panelBottom + menusH).value.toDouble())
        val moveOf = (prompt as? Prompt.PickAction)?.active?.def?.move ?: 0
        // APP-312: a FLYING mover's route is drawn as its flight
        fun flight(id: Int?, cells: List<Pos>): List<tc.engine.play.V3> = view.models.firstOrNull { it.id == id && it.flying }
            ?.let { flightLine(s.state.board, tc.engine.sim.Motion.Travel(it.id, cells, "charge"), it) }.orEmpty()
        val routeDraw: RouteDraw? = if (acting) null else pendingMove?.takeIf { it.path == null }?.let { pm -> RouteDraw(pm.from, pm.cells, pm.cells.size, "${pm.cost}\"", ladders = s.state.board.laddersOn(listOf(pm.from) + pm.cells), flight = flight(view.activeId, listOf(pm.from) + pm.cells)) }
            ?: shownOption?.takeIf { it.route != null }?.let { o ->
                // APP-292: and where it would end, with what it would touch there
                val m = view.models.firstOrNull { it.id == (prompt as Prompt.PickAction).active.id }
                val touches = remember(o.endsAt, view.models) { o.endsAt?.let { g -> m?.let { tc.engine.play.BaseContacts.of(s.state.board, view.models, it.id, g, it.baseMm, it.heightMm) } }.orEmpty() }
                RouteDraw((prompt as Prompt.PickAction).active.pos, o.route!!, o.routeSplit, "${o.need}\"", ladders = s.state.board.laddersOn(listOf(prompt.active.pos) + o.route!!), ghost = o.endsAt, model = m, contacts = touches, flight = flight(m?.id, listOf(prompt.active.pos) + o.route!!))
            }
            // APP-119: the way to the cell under the mouse, faded
            ?: hoverRoute?.takeIf { hoverTo != null }?.cells?.let { cells -> RouteDraw((prompt as Prompt.PickAction).active.pos, cells, cells.size, "${hoverRoute.cost}\"", faded = true, ladders = s.state.board.laddersOn(listOf(prompt.active.pos) + cells), flight = flight(prompt.active.id, listOf(prompt.active.pos) + cells)) }
            // APP-40: the enemy's charge at your Skirmisher, while you decide whether (and where) it evades
            ?: (prompt as? Prompt.EvadeChoice)?.takeIf { it.chargePath.size > 1 }?.let { e -> RouteDraw(e.chargePath.first(), e.chargePath.drop(1), e.chargeSplit, "${e.chargeNeed}\"", arrow = true, flight = flight(e.charger.id, e.chargePath)) }
            ?: (prompt as? Prompt.EvadeWhere)?.takeIf { it.chargePath.size > 1 }?.let { e -> RouteDraw(e.chargePath.first(), e.chargePath.drop(1), e.chargePath.size - 1, "", arrow = true, faded = true, flight = flight(e.charger.id, e.chargePath)) }
        // What the ground does (Difficult and Dangerous ground, cover, sheer edges; the heights always show, APP-205) is shown only while the player is planning a move: a Move or Dash button was
        // pressed, a route waits for confirmation, a Charge is locked in, a charge can wrap round its target, or a unit's reach is being previewed.
        val showProps = tc.engine.play.TerrainView.propsVisible(prompt, armed, pendingMove != null, moveIntent, legend = false, previewing = preview != null)
        // the area and models the armed attack or ACTION would affect, as the engine works them out (drawn on the token layer, not in `overlays`)
        val areaDraw = armedArea?.takeIf { !acting }?.let { a -> AreaDraw(a.cells, a.center, a.radius, a.rows.associate { it.id to it.mine }, a.scatterAt, a.blast, blastMarks(a)) }
        // Dragging the active unit's base: the ghost settles on the reachable spot nearest the finger and its route waits for ✔ like a tapped move.
        // A held model (lift-to-move) follows a drag that starts anywhere on the table, and lifting the finger puts it down.
        val dragCtl0: DragCtl? = (prompt as? Prompt.PickAction)?.takeIf { targeting == null }?.let { pa ->
            val mm = moveMode(pa)
            if (mm.cells.isEmpty()) null
            else if (mm.retreat) DragCtl(pa.active.id, ghost, onMove = { x, y -> placeGhost(pa, x, y) }, onEnd = { if (lifted) { lifted = false; tapNote = "" } }, held = lifted)
            // MOVE-14: the model lays the first ghost, a ghost is carried on; the ranges and the later ghosts are measured when the finger lifts
            else DragCtl(pa.active.id, null, onMove = { x, y -> if (s.prompt === pa) dragPath(mm, x, y) },
                onEnd = { if (lifted) { lifted = false; tapNote = "" }; grabbed = null
                    // APP-259: a drag out of the ring in melee says how to get away
                    if (pa.retreatCells.isNotEmpty() && pendingMove?.path?.view?.far?.lastOrNull() == true) refuse(Tr.t("ui.map.note.inMelee"))
                    ghosts.lay({ pendingMove?.path?.let { settle(it) } }) { if (pendingMove?.path != null) setPath(it) }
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
        // APP-292: what the dragged ghost of a Retreat touches
        val touching: List<tc.engine.sim.Pt> = remember(dragCtl?.ghost, dragCtl?.startOk == null, view.models) {
            val g = dragCtl?.ghost?.takeIf { dragCtl.startOk == null }
            val m = g?.let { view.models.firstOrNull { m -> m.id == dragCtl.from } }
            if (g == null || m == null) emptyList()
            else tc.engine.play.BaseContacts.of(s.state.board, view.models, m.id, g.at ?: tc.engine.sim.Pt(kotlin.math.round(g.x * 100).toInt(), kotlin.math.round(g.y * 100).toInt(), g.to.up), m.baseMm, m.heightMm)
        }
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
        val longPress: (Pos, Int?) -> Unit = { p, id -> if (!tapeOn) tapped(view.models.filter { it.alive }, p, id)?.let { sheetId = it.id } }
        // APP-89, APP-185: the one notification: the end of an Activation until the next action plays (which clears it, so it is always the newer one),
        // else the opponent's action (or a reaction in your turn) while it plays. A tap on an action's opens the acting model's sheet, on an end's skips the pause.
        val note = endNote?.takeIf { prompt !is Prompt.PickAction }?.let { Notes.of(it) } ?: Notes.of(play?.fx, prompt is Prompt.Watching, begun)
        // APP-239: kept through a look at the 3D table on the web, where painting them again is dear
        val mapPictures = if (ONE_THREAD) remember { TerrainPictures(3) } else null
        // APP-246: a tap where the terrain is cut raises the ceiling to there; the next one acts
        fun onSlice(p: Pos): Boolean = !acting && !s.pausing && !diceRolling && !tapeOn && raise(p)
        // APP-275: what the mouse can do where it is
        val pointer = when {
            tapeOn -> PointerIcon.Crosshair
            dragging -> GRABBING
            pointAim != null || hd && eyeDrawn != null -> PointerIcon.Crosshair
            hoverUnit != null || hoverTo != null || ghost != null && ghost !== barred -> PointerIcon.Hand
            else -> PointerIcon.Default
        }
        val board: @Composable (Modifier) -> Unit = { mod ->
            Box(mod.pointerHoverIcon(pointer)) {
            // APP-262: on Android the table is covered until its first picture is there, and again back from another app; the web keeps its map meanwhile
            if (hd || hdOpening) { var covered by remember { mutableStateOf(!ONE_THREAD) }
            HdBoardPane(s.state.board, view, overlays, attackable, armedTarget, cam, Modifier.fillMaxSize(), { p, id, at -> tapMap(p, id, at) }, routeDraw, onHover = { p, id, at -> hover(p, id, at) }, dragCtl, cover = coverMap, auras = auraRings, insets = hudInsets, insetsNow = { hudRects.now?.invoke() ?: hudInsets }, focus = focusCtl.takeIf { hd },
                onLong = longPress,
                fx = play?.fx, fxStart = play?.startedAt, previewId = shownPreviewId, previewFocus = previewFocus,
                eye = eyeDrawn, eyeOf = lookFrom ?: view.activeId, eyeLook = lookCam != null, eyePlate = eyePlate, eyeOn = reading as? tc.engine.play.Reading.Model,
                eyeFloor = { (screenH - grid.panelBottom - menusH - (hudRects.rects["hud-note"]?.takeIf { noteUp && note != null && !it.isEmpty }?.height?.dp?.plus(HudGrid.GAP) ?: 0.dp)).value }, over = overMap,
                corner = (if (wide) grid.side else grid.edge) + 2.dp to (if (wide) grid.panelTop else hudRects.rects["hud-calc"]?.takeIf { oddsShown && !it.isEmpty }?.bottom?.dp?.plus(4.dp) ?: grid.panelTop),
                onEyeTurn = { eyeCam = it }, onEyeAim = { p -> if (targeting != null) aimAt(p) else aimPoint(p) }, eyeAimed = pointAt, eyeRange = eyeRange.takeIf { lookCam == null },
                eyeTargets = sighted, eyeSight = eyeSight, onEyeTarget = { eyeTarget(it) }, eyeGround = pointAim != null,
                deploying = (prompt as? Prompt.Deploy)?.redeploy == false, ownLeft = { tc.engine.sim.Deployment.isLeft(s.state, s.humanSide) },
                range = rangeDraw, path = pathDraw, place = placeDraw, touching = touching,
                followFx = followFx && lookCam == null, flight = toFollow.takeIf { hd && lookCam == null }, onFlightDone = { followedId = maxOf(followedId, view.flights.lastOrNull()?.id ?: 0); firedFromEye = false }, onFollowSkip = { atSpeed() },
                aimedCell = aimedCell, lock = lockId.takeUnless { cam.freed }, pops = effectPops, filled = filled, marks = placed, cut = cut,
                onSlice = { p -> onSlice(p) }, blast = areaDraw?.takeIf { it.blast != null }, targets = targetDraw,
                onReady = { covered = false; if (hdOpening) { hdOpening = false; hd = true } }, onLost = { covered = true })
            if (covered) HdCover() }
            if (!hd) BoardPane(
                s.state.board, view, overlays, attackable, armedTarget, cam, Modifier.fillMaxSize().background(P.bg), { p, id, at -> if (id != null || pathDraw?.ghostAt(at) != null || !onSlice(p)) tapMap(p, id, at) },   // a lambda, not ::tap: references to a local function compare equal, so the board kept the first one (and its session) after Undo
                play?.fx, shownPreviewId, previewFocus, routeDraw, showProps, areaDraw, dragCtl,
                fxStart = play?.startedAt, cover = coverMap, auras = auraRings, insets = hudInsets, insetsNow = { hudRects.now?.invoke() ?: hudInsets }, over = overMap, focus = focusCtl, onLong = longPress,
                aimedCell = aimedCell, pops = effectPops, filled = filled, range = rangeDraw, path = pathDraw, place = placeDraw, touching = touching, marks = placed,
                onHover = { p, id, at -> hover(p, id, at) }, cut = cut, targets = targetDraw, lock = lockId.takeUnless { cam.freed }, kept = mapPictures,
            )
            }
        }
        explainItems?.let { ExplainDialog(it) { explainItems = null } }
        if (clock != null && Settings.showTimings) ClockFrames(clock)
        val timingLines = { TableTrial.lines.ifEmpty { clock?.let { it.lines + OpenClock.lines } ?: s.timingsNow().takeLast(TIMINGS_SHOWN).map { it.text() } } }
        val pageRate: @Composable (Modifier) -> Unit = { mod -> if (clock != null && !hd && Settings.showTimings) PageRate(clock, mod.padding(top = grid.panelTop)) }
        // the one message of the top row's centre: the first that applies
        val info: InfoLine? = when {
            menuOpen -> null
            tapNote.isNotEmpty() && !acting -> InfoLine(tapNote, if (targetShown) "target.note" else if (rowShown) "hud-deploy-note" else "hud-tapnote", P.amber)   // APP-259, APP-260: why a tap did nothing
            tapeOn -> InfoLine(tapeText(tapeDraw, view.activeId?.let { view.model(it) }), "tape.text", P.bone)   // APP-190
            acting -> null
            targetShown && targetTitle(targeting!!, prompt).isNotEmpty() -> InfoLine(targetTitle(targeting, prompt), "target.note", P.bone)
            rowShown && prompt is Prompt.Deploy -> InfoLine(deployTitle(prompt), "hud-deploy-note", P.bone)
            // APP-269: the unit carries out an ACTION on another's order: which one, and whose rule
            pa != null && commandText(pa, view) != null -> InfoLine(commandText(pa, view)!!, "hud-command", P.bone)
            coverNote != null -> InfoLine(coverNote, "hud-cover", P.gold)
            // MOVE-9: a rule makes this model's Dash area smaller than its Move area: say which
            pa?.dashLimit != null && dashOn(pa) && pointAim == null && armed == null -> InfoLine("⚡ ${pa.dashLimit}", "hud-dashlimit", P.amber)
            else -> null
        }
        // APP-216: what 🎯 Fire's mark keeps off while a point is aimed at, in the map's dp
        val markPanels: (androidx.compose.ui.unit.Dp, androidx.compose.ui.unit.Dp) -> List<tc.engine.play.ScreenRect> = { _, _ ->
            hudRects.layoutTick   // read: a piece has moved
            listOfNotNull("hud-score", "hud-camera", "hud-turn", "hud-menu", "hud-line".takeIf { info != null }, "hud-note".takeIf { note != null }, "hud-targets".takeIf { targetShown },
                "hud-info".takeIf { wide && (infoOn || rollOn) }, "hud-roll".takeIf { !wide && rollOn }, "hud-calc".takeIf { !wide && oddsShown }).mapNotNull { t -> hudRects.rects[t]?.takeIf { !it.isEmpty } }
        }
        val mapWithOverlays: @Composable (Modifier) -> Unit = { mod ->
            Box(mod.watchDrag { dragging = it }) {
                board(Modifier.fillMaxSize())
                // APP-216: 🎯 Fire by the point aimed at on the table; the Eye view has its own button
                targeting?.takeIf { targetShown && it.point != null && !(hd && eyeNow != null) && prompt is Prompt.PickAction && full == null && !rulesOpen && !optionsOpen && explainItems == null }?.let { t ->
                    fireWay(t.aims, t.choice)?.let { w ->
                        FireMark(focusCtl, t.point!!, waySin(w), dragging, markPanels, onFire = { if (s.prompt === prompt) fire() }, modifier = Modifier.matchParentSize())
                    }
                }
            }
        }
        // the odds: the attack, charge or ACTION aimed, and the tests it asks for; each opens its calculation
        val oddsBody: @Composable (Modifier) -> Unit = { mod ->
            Column(mod.let { if (wide) it.verticalScroll(rememberScrollState()) else it }, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                shownOption?.let { o ->
                    val open = Modifier.clickable { if (o.explain.isNotEmpty()) explainItems = o.explain }
                    if (o.route != null) ChargeBar(o, moveOf, open)
                    if (o.stats != null) OddsBar(o, view, open)
                    // the Cover modifier, visible without opening the calculation (APP-23)
                    if (o.cover) CalcNote(if (o.coverIgnored) Tr.t("ui.map.cover.ignored") else Tr.t("ui.map.cover.target"), P.gold, open)
                    o.intoMelee?.let { CalcNote(it, P.gold, open) }   // APP-273
                    // APP-7 G6: the chances if a table choice is taken (Blessing Markers, the opponent's Blood Markers); the bar above assumes none
                    for (c in o.choices) CalcNote(c, P.bone, open)
                    // APP-7 G2: the later shots of an AUTOMATIC weapon, and who each goes at
                    for (c in o.autoShots) CalcNote(c, P.bone, open)
                }
                // a spell or ACTION that makes an attack (Burning Inferno, Fool's Reward, Hellfire Spit, Light of Samael, a Slavemaster command)
                armedCast?.let { c ->
                    val open = Modifier.clickable { if (c.explain.isNotEmpty()) explainItems = c.explain }
                    if (c.stats != null) OddsBar(tc.engine.play.Option(c.action, c.label, null, c.action.targetId.takeIf { it >= 0 }, spellName(c.action.spell), stats = c.stats), view, open)
                    c.intoMelee?.let { CalcNote(it, P.gold, open) }
                }
                armedArea?.let { a -> AreaBar(a, view, Modifier.clickable { explainItems = if (pointAim != null) listOf(a.explain) else armedOption?.explain ?: armedCast?.explain ?: listOf(a.explain) }) }
                TestsBar(calcTests, Modifier.clickable { calcTests.mapNotNull { it.explain }.takeIf { it.isNotEmpty() }?.let { explainItems = it } })
            }
        }
        // APP-149: the pieces are measured against this box's own coordinates (onPlaced runs in the layout pass, before any piece's
        // onGloballyPositioned), not a saved origin that could be a frame stale while the bars and cutout padding go away
        Box(Modifier.fillMaxSize().onPlaced { hudRects.box = it }) {
            // APP-28 H1, the tactical HUD shell: the map fills the screen, the pieces float over it. APP-283: a row along the top (score, information, camera) and one along the bottom
            // (Turn, notification, ☰ ↶); APP-284: between them the information at the left and the menus at the right, or at the top and the bottom in portrait; APP-294: a question is one of the menus.
            // Your Activation's choices are the action bar (H3; Attack, Charge and Act choose a target in its place, APP-182), every other choice a question on the
            // menus' side (H4); there is no game panel (APP-139): `hudRoute` gives every prompt its place. The panels are drawn after the rows, whose buttons reach under them.
            mapWithOverlays(Modifier.fillMaxSize())
            fun place(tag: String) = Modifier.hudRect(tag, hudRects, density)
            val rowTop = Modifier.align(Alignment.TopStart).padding(top = grid.edge); val rowBottom = Modifier.align(Alignment.BottomStart).padding(bottom = grid.edge)
            HudScore(view.scenarioName, scoreRows(view, factions.first, factions.second, avatar = if (LocalTwoPlayers.current) null else Settings.avatar), view.valueWins,
                rowTop.padding(start = grid.edge).then(place("hud-score")).size(grid.col, grid.topH)) { forcesOpen = true }
            info?.let { HudInfoLine(it.text, if (wide) 2 else 3, it.tag, it.ink, rowTop.padding(start = grid.centreLeft).then(place("hud-line")).size(grid.centreW, grid.topH)) }
            HudCameraPiece(grid, eye = hd && eyeDrawn != null,
                switch = if (TABLE_3D) ({ at, up, down -> ViewSwitchButton(if (pendingSwitch) "⏳" else if (hd) "2D" else if (hdOpening) "3D…" else "3D", hd, play, at, up, down) { switchView() } }) else null,
                // APP-255: every roll of the match (the wide PC window lists them at its right)
                dice = if (pc) null else ({ historyModel = null; historyOpen = true }), diceOn = historyOpen,
                // APP-190: at any time, the opponent's turn included (from the Eye view it comes back to the table)
                tapeOn = tapeOn, onTape = { toggleTape() }, ceiling = ceilingShown, onEyeBack = { eyeBack() }, eyeZoom = eyeDrawn?.zoom ?: 1.0, onEyeZoom = { f -> eyeCam = eyeCam?.zoomed(f) },
                modifier = rowTop.padding(start = grid.rightLeft).then(place("hud-camera")).size(grid.col, grid.topH))
            // APP-281: the dice tools, under the camera's column
            if (devTools) Row(Modifier.align(Alignment.TopStart).padding(start = grid.rightLeft, top = grid.toolsTop).then(place("hud-dev")).size(grid.col, HudGrid.TOOLS_H), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                devTick; snap.n   // read: a tap, or a new state of the match, may have changed them
                val auto = s.autoSuccess; val pick = s.pickDice
                val at = Modifier.weight(1f).height(HudGrid.TOOLS_H)
                SmallButton(Tr.t("ui.dev.auto"), "dev.auto", at, Tr.t("ui.tip.devAuto"), active = auto, size = 11.sp, down = 14.dp) { s.devDice(auto = !auto); devTick++ }
                SmallButton(Tr.t("ui.dev.pick"), "dev.pick", at, Tr.t("ui.tip.devPick"), active = pick, size = 11.sp, down = 14.dp) { s.devDice(pick = !pick); devTick++ }
            }
            HudTurn(turnText(view), rowBottom.padding(start = grid.edge).then(place("hud-turn")).size(grid.col, grid.bottomH))
            // APP-140: ☰ opens the pause screen (its own ✕ closes it). APP-86: ↶ rolls back one model action
            val canUndo = s.canUndo
            HudMenuPiece(grid, menuOpen, { menuOpen = !menuOpen }, canUndo, if (online == null) ({ s.undone()?.let(onSwap) }) else null, rowBottom.padding(start = grid.rightLeft).then(place("hud-menu")).size(grid.col, grid.bottomH))
            // APP-284: the menus' side, over the bottom row or against the right edge
            val menusAt = Modifier.align(if (wide) Alignment.BottomEnd else Alignment.BottomCenter).padding(bottom = grid.panelBottom)
            // APP-185, APP-283: the one notification, with the panels, not in place of one. APP-293: in portrait it takes the action bar's place; a menu
            // there wins it and the note keeps to the bottom row's centre. Where it stands is remembered with it, so one that slides out does not jump
            val noteLast = rememberLast(note?.let { it to noteUp })
            HudSlide(note != null && !menuOpen, HudLayout.edgeOf(HudPanel.NOTE, wide), if (noteLast?.second == true) menusAt else rowBottom.padding(start = grid.centreLeft)) { noteLast?.let { (n, up) ->
                HudNote(n, up, { if (n.actor == null) skipPause() else sheetId = n.actor }, place("hud-note").width(if (up) grid.side else grid.centreW).heightIn(min = if (up) HudGrid.BAR_ROW else grid.bottomH))
            } }
            if ((note == null || noteUp) && !promptOpen && prompt.inSheet() && !acting) HudYourChoice(rowBottom.padding(start = grid.centreLeft).size(grid.centreW, grid.bottomH)) { promptOpen = true }
            // APP-182: the target row, in the action bar's place. APP-84: every panel slides in and out
            // (HudSlide); while one slides out it shows what it last showed
            val rowLast = rememberLast(targeting?.takeIf { targetShown }?.let { it to prompt })
            HudSlide(targetShown, HudLayout.edgeOf(HudPanel.TARGETS, wide), menusAt) { rowLast?.let { (t, of) ->
                val live = { s.prompt === of }
                val q = of as? Prompt.PickAction
                val rowBoosts = q?.let { remember(it, view, heartTick, blessTick) { rollBoosts(it, view, s.blackHeartNext, s.blessNext, s.silverNext) } } ?: RollBoosts()
                CompositionLocalProvider(LocalChoiceKeys provides choices) {
                    HudTargetRow(grid, t, view,
                        onPick = { id -> if (live()) { target(t.pick(id)); lookAtPicked() } }, onChoose = { w -> if (live()) target(t.choose(w)) },
                        onBack = { if (live()) { if (eyeNow != null) eyeCam = null else target(t.back()) } },
                        onCancel = if (t.kind == TargetKind.ANSWER) null else ({ if (live()) target(null) }), onGo = { if (live()) fire() },
                        onEye = if (TABLE_3D && eyeOffered && q != null) ({ if (live()) eyeSwitch() }) else null, eyeOn = hd && eyeNow != null,
                        onInfo = { id -> sheetId = id }, onRefused = { refuse(it) }, boosts = rowBoosts, caster = q?.active,
                        onHeart = { if (live()) { s.blackHeartNext = !s.blackHeartNext; heartTick++ } },
                        onBless = { if (live()) { s.blessNext = nextBless(s.blessNext, rowBoosts.blessMax); blessTick++ } },
                        onSilver = { if (live()) { s.silverNext = !s.silverNext; blessTick++ } },
                        modifier = place("hud-targets"))
                }
            } }
            // APP-216: 🎯 at the lower right of what the panels leave free of the Eye view, while a point is aimed
            if (targetShown && crossSpot != null) FireButton(crossWay, onTap = { fireCross() }, modifier = Modifier.align(Alignment.BottomEnd).padding(end = menusW + 10.dp, bottom = grid.panelBottom + menusH + 8.dp))
            // APP-141: the bands of the pieces that show now, for the framing of an action or an aim. Pieces that slide in are taken where they will rest.
            SideEffect { hudRects.now = {
                val dice = play?.fx?.rollIds?.isNotEmpty() == true || (!acting && rollOn)
                val under = if (wide) emptyList() else listOf("hud-calc" to (oddsShown && !acting), "hud-stats" to (statModel != null)).map { (t, on) -> hudRects.rects[t]?.takeIf { on && !it.isEmpty }?.bottom?.dp }
                // APP-293: an action is framed before its note comes over the bottom row, so its place is kept from the start
                val noteH = if (noteUp && Notes.of(play?.fx, prompt is Prompt.Watching, begun = true) != null) HudGrid.BAR_ROW + HudGrid.GAP else 0.dp
                HudLayout.momentInsets(screenW, screenH, under + listOf(grid.panelTop, if (dice && !wide) grid.panelTop + HudLayout.STRIP_GUESS else null), listOf(screenH - grid.panelBottom - menusH - noteH),
                    left = if (wide && (dice || infoOn)) grid.side else 0.dp, right = menusW)
            } }
            HudSlide(barShown, HudLayout.edgeOf(HudPanel.BAR, wide), menusAt) {
                barPrompt?.let { bp ->
                    HudActionBar(bp, view, ctl(bp), onMove = { if (s.prompt === bp) chooseCtl(bp, nextCtl(bp, ctl(bp))) }, onTargets = { k -> if (s.prompt === bp) openTargets(k) }, onEnd = { if (s.prompt === bp) { endLook(); s.endActivation() } },
                    onEye = if (TABLE_3D && view.model(bp.active.id)?.canLook == true) ({ if (s.prompt === bp) { statId = null; if (lookFrom == bp.active.id) endLook() else startLook(bp.active.id) } }) else null,
                    looking = lookFrom == bp.active.id,
                    points = pointActs,
                    layout = barLayout, onSwitch = { a -> if (s.prompt === bp) { endLook(); statId = null; s.act(a) } },
                    boosts = boosts ?: RollBoosts(),
                    onHeart = { if (s.prompt === bp) { statId = null; s.blackHeartNext = !s.blackHeartNext; heartTick++; pendingMove?.let { pm -> withFreshTests(pm) } } },
                    onBless = { if (s.prompt === bp) { statId = null; s.blessNext = nextBless(s.blessNext, boosts?.blessMax ?: 0); blessTick++ } },
                    onSilver = { if (s.prompt === bp) { statId = null; s.silverNext = !s.silverNext; blessTick++; pendingMove?.let { pm -> withFreshTests(pm) } } },
                    onRetreat = { if (s.prompt === bp) toggleRetreat(bp) },
                    modifier = place("hud-actionbar"))
                }
            }
            // APP-188: a placement waits for ✔, with what the spot is
            val spotCover: List<tc.engine.play.CoverMark> = rememberAsk(s, prompt, placing, initial = emptyList()) { placing?.let { pl -> pl.model?.let { Ask.cover(it.id, pl.snap.to) } } }
            val shownPlace = rememberLast(placing)
            HudSlide(placeShown, HudLayout.edgeOf(HudPanel.PLACE, wide), menusAt) { shownPlace?.let { pl ->
                val mv = pl.model?.let { view.model(it.id) }
                val name = when (pl.kind) {
                    PlaceKind.MODEL -> "${mv?.name ?: pl.model?.def?.name} · ${mv?.baseMm ?: 0} mm"
                    PlaceKind.BATTERY -> Tr.t("ui.builder.battery") + " · ${tc.engine.sim.BATTERY_MM} mm"
                    PlaceKind.ALTAR -> ruleName("Altar of Torment")
                }
                HudPlaceBar(grid, name, placeText(s.state.board, tc.engine.sim.Deployment.isLeft(s.state, s.humanSide), pl.snap, spotCover, mv?.baseMm ?: 0, mv?.heightMm ?: 0),
                    onInfo = if (mv != null) ({ sheetId = mv.id }) else null, onCancel = { cancelPlace() }, onOk = { confirmPlace() }, modifier = place("hud-place"))
            } }
            // the move that waits for ✔: only the move. Black Heart is armed where the activation's options are (♥ in the action bar), or asked at the roll itself.
            val shownMove = rememberLast(pendingMove)
            HudSlide(pendingMove != null, HudLayout.edgeOf(HudPanel.MOVE, wide), menusAt) { shownMove?.let { pm ->
                val rough = pm.cells.distinct().count { s.state.board.isDifficult(it) }
                val dashing = pm.action is Action.Dash || pm.path?.dash == true
                HudConfirm(grid, place("hud-move"), buttons = { at ->
                    SmallButton("✕", "move.cancel", at, Tr.t("ui.cancel"), ink = P.crimson, size = 16.sp, up = 8.dp, down = 4.dp) { pendingMove = null }
                    SmallButton("✔", "move.ok", at, enabled = pm.action != null, active = pm.action != null, ink = P.moss, size = 18.sp, up = 8.dp, down = 4.dp) { confirmMove(pm) }
                }) {
                    Text((if (dashing) "⚡ " else if (pm.action is Action.Retreat) "↩ " else "👣 ") + "${pm.cost}\"" + (if (rough > 0) " · " + Tr.t("ui.map.rough", "n" to rough) else ""), color = P.bone, fontWeight = FontWeight.Bold, fontSize = 13.sp, lineHeight = 14.sp, style = TIGHT,
                        maxLines = if (wide) 4 else 1, overflow = TextOverflow.Ellipsis)
                    if (pm.notes.isNotEmpty()) FitText("⚠ " + pm.notes.joinToString(" · "), maxSp = 10.sp, minSp = 9.sp, maxLines = if (wide) 10 else 1, color = P.amber, style = TIGHT, ellipsis = true)
                }
            } }
            // APP-96, APP-254: the models still to deploy (dragged onto the table), or to choose from
            val rowPrompt = rememberLast(prompt.takeIf { rowShown })
            HudSlide(rowShown, HudLayout.edgeOf(HudPanel.DEPLOY, wide), menusAt) {
                val rowPlace = place("hud-deploy")
                (rowPrompt as? Prompt.PickModel)?.let { pm ->
                    HudPickRow(grid, pm.candidates.mapNotNull { view.model(it.id) }, previewId,
                        onPick = { id -> if (s.prompt === pm) { select(id, tapped = true); endNote = null; view.model(id)?.let { bringTo(it) } } },
                        onActivate = { if (s.prompt === pm) activatePreviewed() }, modifier = rowPlace)
                }
                (rowPrompt as? Prompt.Deploy)?.let { dp ->
                    HudDeployRow(grid, dp, view, if (dp.placesBattery(gunPicked)) null else selected?.takeIf { it in dp.remaining } ?: dp.remaining.firstOrNull(), rowDrag,
                        onPick = { m -> if (s.prompt === dp) { selected = m; gunPicked = false; tapNote = "" } },
                        onPickGun = { if (s.prompt === dp) { gunPicked = true; tapNote = "" } }, gunDrag = gunDragCtl,
                        onRest = { if (s.prompt === dp) s.deployRest() }, drag = rowDragCtl,
                        modifier = rowPlace)
                }
            }
            // APP-294: the question, in the action bar's place: at the right in landscape, over the bottom row in portrait
            val sheetPrompt = rememberLast(prompt.takeIf { promptShown })
            HudSlide(promptShown, HudLayout.edgeOf(HudPanel.PROMPT, wide), menusAt) {
                sheetPrompt?.let { sp ->
                    val stale = { s.prompt !== sp }
                    val at = place("hud-prompt").then(if (wide) Modifier.size(grid.side, grid.panelH) else Modifier.width(grid.side).heightIn(max = questionMax))
                    // as narrow as the side panel it is in, so its answers stand one under the other
                    CompositionLocalProvider(LocalChoiceKeys provides choices, LocalNarrow provides wide) { HudPromptSheet(onFold = { promptOpen = false },
                        asked = sp, modifier = at.hudFrame(P.gold).keepTaps(), fill = wide,
                        body = { ActionBody(s, sp, view, stale, sinPick) { sinPick = it } },
                        title = askText(sp),
                        footer = { Footer(s, sp, onExit, stale, onRestart = { s.restarted()?.let(onSwap) }) }) }
                }
            }
            // APP-96: the carried model's token under the finger while it is off the table (over it its ghost shows instead)
            val carried = rowDrag?.let { id -> view.model(id) }
            val fingerAt = rowFinger?.takeIf { ghost == null }?.let { w -> hudRects.box?.takeIf { it.isAttached }?.windowToLocal(w) }
            if (carried != null && fingerAt != null) Box(Modifier.offset { androidx.compose.ui.unit.IntOffset((fingerAt.x - 16.dp.toPx()).toInt(), (fingerAt.y - 40.dp.toPx()).toInt()) }) {
                TokenBadge(carried.glyph.toString(), carried.mine, 32.dp)
            }
            // APP-284: the information's side: the dice, the odds and the summary of the unit selected or tapped
            val statLast = rememberLast(statModel)
            HudInfo(grid, listOf(
                InfoPart(HudPanel.ROLLS, "hud-roll", rollOn) { at -> HudRolls(rolls, view, rollClock, at) },
                InfoPart(HudPanel.ODDS, "hud-calc", oddsShown, oddsBody),
                InfoPart(HudPanel.STATS, "hud-stats", statModel != null) { at -> statLast?.let { m ->
                    HudStatPanel(m, onFull = { sheetId = m.id }, onClose = { statId = null }, modifier = at, wide = wide, onEye = if (lookOffered && m.canLook) ({ startLook(m.id) }) else null)
                } },
            ), question = promptShown) { place(it) }
            // APP-39: the timings, after the map's pieces so none of them covers the lines
            pageRate(Modifier.align(Alignment.TopCenter))
            if (Settings.showTimings) TimingsPanel(timingLines(), Modifier.align(Alignment.CenterStart).padding(start = if (wide && (infoOn || rollOn)) grid.side else 0.dp)) { TableTrial.copied = true }
            // APP-255: a unit's full status (APP-53), the roll history (APP-52) or the two warbands, over most of the screen
            val fullLast = rememberLast(full); val sheetLast = rememberLast(sheetId)
            HudSlide(full != null, SlideEdge.BOTTOM, Modifier.fillMaxSize()) {
                HudFullPanel(onClose = { if (fullOpen()) cancel() }) { at -> when (fullLast) {
                    FullPanel.MODEL -> sheetLast?.let { id -> ModelSheet(id, view, at.hudRect("hud-sheet", hudRects, density), wide, onEye = if (lookOffered && view.model(id)?.canLook == true) ({ startLook(id) }) else null, onAllRolls = { sheetId = null; historyModel = id; historyOpen = true }) }
                    FullPanel.ROLLS -> RollHistorySheet(s, view, historyModel, at.hudRect("hud-history", hudRects, density))
                    FullPanel.FORCES -> HudForces(s, view, factions, at.hudRect("hud-forces", hudRects, density), wide, onModel = { sheetId = it })
                    null -> {}
                } }
            }
        }
        // APP-140: the pause screen over the whole match (the game waits while it is open); it slides in from the left, like the old menu
        HudSlide(menuOpen, SlideEdge.LEFT, Modifier.fillMaxSize()) {
            HudPauseScreen(s, view, onResume = { menuOpen = false }, onOptions = { optionsOpen = true }, onRules = { rulesOpen = true },
                onEnd = onExit, onRestart = { menuOpen = false; s.restarted()?.let(onSwap) }, onConcede = { s.concede(); menuOpen = false },
                modifier = Modifier.hudRect("hud-pause", hudRects, density))
        }
        if (rulesOpen) GuideDialog { rulesOpen = false }
        if (keysOpen) KeysDialog { keysOpen = false }
        // APP-91: the first screen's Options over the match; back returns to it
        if (optionsOpen) Box(Modifier.fillMaxSize().background(P.bg)) { OptionsScreen { optionsOpen = false } }
    }
    if (pc) RollHistorySheet(s, view, null, Modifier.width(PcLayout.RAIL).fillMaxHeight().testTag("pc.history"))
    }
    }
    }
}

/** APP-187: how long the note of the opponent's last Activation stays at the start of your turn, ms. */
internal const val NOTE_MS = 2_000L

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


/** The pieces others are placed by: the dice and the odds in portrait, a question (its height), and what 🎯 keeps off. */
private val MOVES_OTHERS = setOf("hud-prompt", "hud-roll", "hud-calc", "hud-targets", "hud-line", "hud-note", "hud-info")

/** The message of the top row's centre ([HudInfoLine]). */
private class InfoLine(val text: String, val tag: String, val ink: Color)

private fun screenRect(l: androidx.compose.ui.unit.Dp, t: androidx.compose.ui.unit.Dp, r: androidx.compose.ui.unit.Dp, b: androidx.compose.ui.unit.Dp) =
    tc.engine.play.ScreenRect(l.value.toDouble(), t.value.toDouble(), r.value.toDouble(), b.value.toDouble())

private fun Modifier.hudRect(tag: String, r: HudRects, density: androidx.compose.ui.unit.Density): Modifier = testTag(tag).onGloballyPositioned { c ->
    // APP-149: the piece's place in the HUD box itself, unclipped (a piece briefly outside the visible area keeps its real place)
    val box = r.box?.takeIf { it.isAttached } ?: return@onGloballyPositioned
    if (!c.isAttached) return@onGloballyPositioned
    val b = box.localBoundingBoxOf(c, clipBounds = false)
    with(density) {
        val rect = tc.engine.play.ScreenRect(b.left.toDp().value.toDouble(), b.top.toDp().value.toDouble(),
            b.right.toDp().value.toDouble(), b.bottom.toDp().value.toDouble())
        val old = r.rects.put(tag, rect)
        if (old != rect && tag in MOVES_OTHERS) r.layoutTick++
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
/** APP-275: how many frames the match asks for the focus nothing has. */
private const val FOCUS_TRIES = 30

private fun tablePt(x: Float, y: Float, up: Int = 0) = tc.engine.sim.Pt(JMath.round(x * 100), JMath.round(y * 100), up)

/** The 2D/3D button. While [play] runs it is dimmed and a thin ring fills up with the time the action has left (APP-18). */
@Composable
private fun ViewSwitchButton(label: String, active: Boolean, play: FxPlay?, modifier: Modifier, up: androidx.compose.ui.unit.Dp, down: androidx.compose.ui.unit.Dp, onClick: () -> Unit) {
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
        modifier.alpha(if (locked) 0.55f else 1f).drawWithContent {
            drawContent()
            if (locked) drawArc(P.brass, -90f, 360f * ring.value, useCenter = false, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx()))
        },
    ) { SmallButton(label, "hud-view", Modifier.fillMaxSize(), Tr.t("ui.tip.view"), "X", active = active, size = 11.sp, up = up, down = down, onClick = onClick) }
}
