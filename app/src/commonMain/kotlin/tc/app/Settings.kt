package tc.app

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.staticCompositionLocalOf
import tc.engine.i18n.Lang
import tc.engine.i18n.Tr
import tc.engine.play.InteractiveSession
import tc.engine.play.SeatDriver
import tc.engine.play.SufferingMode
import tc.engine.play.WrapMode
import tc.engine.sim.Personality

/**
 * APP-64: the language in use, provided at the root. Static on purpose: a new value recomposes everything below it, with no state lost (screen, scroll,
 * a match). A text kept in `remember` must take it as a key.
 */
val LocalLang = staticCompositionLocalOf { Lang.EN }

/**
 * The player's application options, kept in private preferences and cached here so any screen can read them.
 * [load] runs once when the activity starts; every setter writes through.
 */
object Settings {
    /** The choices for [endPauseMs]: off, 0.5 s, 1 s, 2 s. */
    val END_PAUSES = listOf(0, 500, 1000, 2000)
    val LANGUAGES = listOf("auto", "en", "es")
    private var prefs: Prefs? = null
    private fun p() = prefs

    /** APP-64: the language of every text: "auto" (default) follows the phone, "en" or "es" overrides it. */
    var language = "auto"; private set
    /** The language a [setting] gives on a phone set to [phone]: any Spanish is Spanish, anything else English. */
    fun langOf(setting: String, phone: String = deviceLanguage()): Lang = when (setting) {
        "en" -> Lang.EN
        "es" -> Lang.ES
        else -> if (phone == "es") Lang.ES else Lang.EN
    }
    private val langState = mutableStateOf(Lang.EN)
    /** The language in use, as state: the root provides it ([LocalLang]), so a change recomposes every screen. */
    val lang: Lang get() = langState.value
    private fun applyLanguage() { langOf(language).let { Tr.lang = it; langState.value = it } }

    // ----- match
    /** Animation length multiplier: 1 normal, 0.5 fast, 0 none. */
    var pace = 1.0; private set
    var askBlessing = true; private set
    var chargeWrap = WrapMode.ASK; private set
    var confirmLeave = true; private set
    /** APP-161: Pass and play goes from one player to the other with no "Pass the phone" screen between them. */
    var skipCurtain = false; private set
    /** Cover markers relative to the active model on the map (APP-23 view C). */
    var showCover = true; private set
    /** APP-169: every aura on the table as a ring, not only those of the selected model and those reaching it. */
    var showAllAuras = false; private set
    /** The camera follows each move and attack, yours and the AI's (APP-32); aiming and previews are framed either way. */
    var cameraFollow = true; private set
    /** APP-253: how long the dice wait for the camera: not at all when it follows nothing. */
    val leadMs: Int get() = if (cameraFollow) tc.engine.play.FxTiming.LEAD_MS else 0
    /** Blood, Infection, Sin and Blessing pips on the 2D tokens (APP-27: off by default, the unit sheet is where status shows). */
    var markerPips = false; private set
    /** APP-43: the row of status effect icons over each model, in 2D and 3D: 0 all models (default), 1 only yours, 2 off. */
    var effectIcons = 0; private set
    /** BUILDER-7: the kit editor lists, greyed with the reason, kit this model could take but cannot right now. */
    var showUnavailableKit = true; private set
    /** The tactical HUD layout (APP-28): the map fills the screen and the panels open from ☰. On by default since APP-47 (a new key, so an old "off" from the preview days does not keep the side panels). */
    var hudLayout = true; private set
    /** APP-13 phase 5: follow a shot at a point in 3D: 2 always, 1 only from the Eye view (default), 0 off. */
    var followShot = 1; private set
    /** APP-132: the id of the player's side colour ([SideColors.PALETTE]); a Compose state so a change redraws the table and badges. */
    private val sideColorState = mutableStateOf("blue")
    val sideColor: String get() = sideColorState.value
    /** APP-135: the figure shown as your avatar, "<faction folder>/<sheet>" (see [Avatars]); null shows your warband's leader. A Compose state. */
    private val avatarState = mutableStateOf<String?>(null)
    val avatar: String? get() = avatarState.value
    /** A window to spend an enemy's Blood Markers before its Success Rolls that do not target a model. */
    var askBloodOnTests = true; private set
    var askEvade = true; private set
    /** SIM-18: ask before your Shark Tooth Talisman invokes its Blood Frenzy. */
    var askBloodFrenzy = true; private set
    /** APP-39: show the last action's timings under the map's top bar. */
    var showTimings = false; private set
    /** APP-112: the map validator's overlay and report in the match setup (a developer tool, off by default; APP-113 hides them while off). */
    var mapAnalysis = false; private set
    /** APP-50: terrain turns see-through round the models an action, an aim or a preview is about: 1 around the action (default), 0 off. */
    var seeThrough = 1; private set
    /** APP-246: with a unit selected, terrain shows up to 2" above it (on by default); off, all of it always. */
    var terrainByHeight = true; private set
    /** APP-51: an action's dice roll on the roll strip while it plays (on by default); the pace still scales it. */
    var diceAnimation = true; private set
    /** APP-244: how loud the sounds of the units and the dice are, and those of the interface: 0 off, 1 low, 2 medium (default), 3 high. */
    var unitSound = 2; private set
    var uiSound = 2; private set
    var suffering = SufferingMode.ASK; private set
    /** The wait after an Activation ends so its reason can be read, in ms (0 off, 500, 1000, 2000). Display only: it changes nothing in the game. */
    var endPauseMs = 1000; private set
    // ----- display
    var keepAwake = true; private set
    /** APP-206: the 3D table is drawn at 0.75 of the resolution, without ambient occlusion. A very hot phone turns it on for a match ([HeatGuard]). */
    var batterySaver = false; private set
    private val immersiveState = mutableStateOf(true)
    val immersive: Boolean get() = immersiveState.value
    var landscape = false; private set
    // ----- defaults for new matches and simulations
    var style: Personality = Personality.BALANCED; private set
    var ducats = 700; private set
    var simGames = 300; private set
    /** The size picked last in Quick match (APP-14). */
    var quickDucats = 700; private set

    fun loadFrom(sp: Prefs) {
        prefs = sp
        language = (sp.string("language") ?: "auto")?.takeIf { it in LANGUAGES } ?: "auto"; applyLanguage()
        pace = (sp.float("pace") ?: 1f).toDouble()
        askBlessing = (sp.bool("askBlessing") ?: true)
        chargeWrap = runCatching { WrapMode.valueOf((sp.string("chargeWrap") ?: "ASK") ?: "ASK") }.getOrDefault(WrapMode.ASK)
        confirmLeave = (sp.bool("confirmLeave") ?: true)
        skipCurtain = (sp.bool("skipCurtain") ?: false)
        showCover = (sp.bool("showCover") ?: true)
        showAllAuras = (sp.bool("showAllAuras") ?: false)
        cameraFollow = (sp.bool("cameraFollow") ?: true)
        markerPips = (sp.bool("markerPips") ?: false)
        effectIcons = (sp.int("effectIcons") ?: 0).takeIf { it in 0..2 } ?: 0
        showUnavailableKit = (sp.bool("showUnavailableKit") ?: true)
        hudLayout = (sp.bool("hudLayout2") ?: true)
        followShot = (sp.int("followShot") ?: 1)
        sideColorState.value = (sp.string("sideColor") ?: "blue")?.takeIf { id -> SideColors.PALETTE.any { it.id == id } } ?: "blue"
        avatarState.value = sp.string("avatar")
        askBloodOnTests = (sp.bool("askBloodOnTests") ?: true)
        askEvade = (sp.bool("askEvade") ?: true)
        askBloodFrenzy = (sp.bool("askBloodFrenzy") ?: true)
        showTimings = (sp.bool("showTimings") ?: false)
        mapAnalysis = (sp.bool("mapAnalysis") ?: false)
        diceAnimation = (sp.bool("diceAnimation") ?: true)
        unitSound = (sp.int("unitSound") ?: 2).takeIf { it in 0..3 } ?: 2
        uiSound = (sp.int("uiSound") ?: 2).takeIf { it in 0..3 } ?: 2
        seeThrough = (sp.int("seeThrough") ?: 1).takeIf { it in 0..1 } ?: 1
        terrainByHeight = (sp.bool("terrainByHeight") ?: true)
        endPauseMs = (sp.int("endPauseMs") ?: 1000).takeIf { it in END_PAUSES } ?: 1000
        suffering = runCatching { SufferingMode.valueOf((sp.string("suffering") ?: "ASK") ?: "ASK") }.getOrDefault(SufferingMode.ASK)
        keepAwake = (sp.bool("keepAwake") ?: true)
        batterySaver = (sp.bool("batterySaver") ?: false)
        immersiveState.value = (sp.bool("immersive") ?: true)
        landscape = (sp.bool("landscape") ?: false)
        style = STYLES.firstOrNull { it.name == (sp.string("style") ?: "") } ?: Personality.BALANCED
        ducats = (sp.int("ducats") ?: tc.engine.roster.Rosters.MIN_BUDGET).takeIf { tc.engine.roster.Format.byKey(it) != null } ?: tc.engine.roster.Rosters.MIN_BUDGET
        simGames = (sp.int("simGames") ?: 300)
        quickDucats = (sp.int("quickDucats") ?: tc.engine.roster.Rosters.MIN_BUDGET).takeIf { tc.engine.roster.Format.byKey(it) != null } ?: tc.engine.roster.Rosters.MIN_BUDGET
    }

    fun setLanguage(v: String) { language = v; p()?.put("language", v); applyLanguage() }
    fun setPace(v: Double) { pace = v; p()?.put("pace", v.toFloat()) }
    fun setEndPause(ms: Int) { endPauseMs = ms; p()?.put("endPauseMs", ms) }
    fun setAskBlessing(v: Boolean) { askBlessing = v; p()?.put("askBlessing", v) }
    fun setChargeWrap(v: WrapMode) { chargeWrap = v; p()?.put("chargeWrap", v.name) }
    fun setSuffering(v: SufferingMode) { suffering = v; p()?.put("suffering", v.name) }
    fun setShowTimings(v: Boolean) { showTimings = v; p()?.put("showTimings", v) }
    fun setMapAnalysis(v: Boolean) { mapAnalysis = v; p()?.put("mapAnalysis", v) }
    fun setDiceAnimation(v: Boolean) { diceAnimation = v; p()?.put("diceAnimation", v) }
    fun setUnitSound(v: Int) { unitSound = v; p()?.put("unitSound", v) }
    fun setUiSound(v: Int) { uiSound = v; p()?.put("uiSound", v) }
    fun setAskEvade(v: Boolean) { askEvade = v; p()?.put("askEvade", v) }
    fun setAskBloodFrenzy(v: Boolean) { askBloodFrenzy = v; p()?.put("askBloodFrenzy", v) }
    fun setAskBloodOnTests(v: Boolean) { askBloodOnTests = v; p()?.put("askBloodOnTests", v) }
    fun setConfirmLeave(v: Boolean) { confirmLeave = v; p()?.put("confirmLeave", v) }
    fun setSkipCurtain(v: Boolean) { skipCurtain = v; p()?.put("skipCurtain", v) }
    fun setCameraFollow(v: Boolean) { cameraFollow = v; p()?.put("cameraFollow", v) }
    fun setMarkerPips(v: Boolean) { markerPips = v; p()?.put("markerPips", v) }
    fun setEffectIcons(v: Int) { effectIcons = v; p()?.put("effectIcons", v) }
    fun setShowUnavailableKit(v: Boolean) { showUnavailableKit = v; p()?.put("showUnavailableKit", v) }
    fun setSeeThrough(v: Int) { seeThrough = v; p()?.put("seeThrough", v) }
    fun setTerrainByHeight(v: Boolean) { terrainByHeight = v; p()?.put("terrainByHeight", v) }
    fun setFollowShot(v: Int) { followShot = v; p()?.put("followShot", v) }
    fun setSideColor(v: String) { sideColorState.value = SideColors.of(v).id; p()?.put("sideColor", sideColor) }
    fun setAvatar(v: String?) { avatarState.value = v; p()?.put("avatar", v) }
    fun setHudLayout(v: Boolean) { hudLayout = v; p()?.put("hudLayout2", v) }
    fun setShowCover(v: Boolean) { showCover = v; p()?.put("showCover", v) }
    fun setShowAllAuras(v: Boolean) { showAllAuras = v; p()?.put("showAllAuras", v) }
    fun setKeepAwake(v: Boolean) { keepAwake = v; p()?.put("keepAwake", v) }
    fun setBatterySaver(v: Boolean) { batterySaver = v; p()?.put("batterySaver", v) }
    fun setImmersive(v: Boolean) { immersiveState.value = v; p()?.put("immersive", v) }
    fun setLandscape(v: Boolean) { landscape = v; p()?.put("landscape", v) }
    fun setStyle(v: Personality) { style = v; p()?.put("style", v.name); Holder.setupStyle = v }
    fun setDucats(v: Int) { ducats = v; p()?.put("ducats", v); Holder.setupDucats = v }
    fun setSimGames(v: Int) { simGames = v; p()?.put("simGames", v) }
    fun setQuickDucats(v: Int) { quickDucats = v; p()?.put("quickDucats", v) }

    /**
     * Puts the saved defaults into the match setup (once per process; the setup screen then keeps its own choices). APP-113: a remembered match
     * setup wins, so the Options defaults for AI style and format count only when nothing is stored.
     */
    fun applyDefaultsToSetup() {
        Holder.setupStyle = style; Holder.setupDucats = ducats
        p()?.all()?.let { SetupPick.fromPrefs(it) }?.toHolder()
    }

    /** APP-113: remembers the match setup across restarts (written when the setup is left and at Start). */
    internal fun saveSetup(pick: SetupPick) {
        val p = p() ?: return
        p.put(SetupPick.KEYS.associateWith { null } + pick.toPrefs())
    }

    /** Hands a new match the options that belong to it. */
    fun applyTo(s: InteractiveSession): InteractiveSession {
        s.pace = pace; s.diceAnimation = diceAnimation; s.endPauseMs = endPauseMs; s.leadMs = leadMs
        for (side in s.seats) applyPrompts(if (side == s.humanSide) s else SeatDriver(s, side))
        return s
    }

    /** What the player wants to be asked, for a game played here or elsewhere. */
    fun applyPrompts(s: tc.engine.play.GameDriver) {
        s.askBlessing = askBlessing; s.chargeWrapMode = chargeWrap; s.askBloodOnTests = askBloodOnTests; s.askEvade = askEvade; s.askBloodFrenzy = askBloodFrenzy; s.sufferingMode = suffering
    }

    fun resetAllIn(sp: Prefs) {
        sp.clear()
        loadFrom(sp); applyDefaultsToSetup()
    }
}
