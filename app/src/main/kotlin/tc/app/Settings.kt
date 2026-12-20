package tc.app

import android.content.Context
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.staticCompositionLocalOf
import tc.engine.i18n.Lang
import tc.engine.i18n.Tr
import tc.engine.play.InteractiveSession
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
    private var prefs: android.content.SharedPreferences? = null
    private fun p() = prefs

    /** APP-64: the language of every text: "auto" (default) follows the phone, "en" or "es" overrides it. */
    var language = "auto"; private set
    /** The language a [setting] gives on a phone set to [phone]: any Spanish is Spanish, anything else English. */
    fun langOf(setting: String, phone: java.util.Locale = java.util.Locale.getDefault()): Lang = when (setting) {
        "en" -> Lang.EN
        "es" -> Lang.ES
        else -> if (phone.language == "es") Lang.ES else Lang.EN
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
    /** Cover markers relative to the active model on the map (APP-23 view C). */
    var showCover = true; private set
    /** The camera follows each move and attack, yours and the AI's (APP-32); aiming and previews are framed either way. */
    var cameraFollow = true; private set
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
    /** APP-51: an action's dice roll on the roll strip while it plays (on by default); the pace still scales it. */
    var diceAnimation = true; private set
    var suffering = SufferingMode.ASK; private set
    /** The wait after an Activation ends so its reason can be read, in ms (0 off, 500, 1000, 2000). Display only: it changes nothing in the game. */
    var endPauseMs = 1000; private set
    // ----- display
    var keepAwake = true; private set
    var immersive = true; private set
    var landscape = true; private set
    // ----- defaults for new matches and simulations
    var style: Personality = Personality.BALANCED; private set
    var ducats = 700; private set
    var simGames = 300; private set
    /** The size picked last in Quick match (APP-14). */
    var quickDucats = 700; private set

    fun load(ctx: Context) {
        val sp = ctx.getSharedPreferences("options", Context.MODE_PRIVATE); prefs = sp
        language = sp.getString("language", "auto")?.takeIf { it in LANGUAGES } ?: "auto"; applyLanguage()
        pace = sp.getFloat("pace", 1f).toDouble()
        askBlessing = sp.getBoolean("askBlessing", true)
        chargeWrap = runCatching { WrapMode.valueOf(sp.getString("chargeWrap", "ASK") ?: "ASK") }.getOrDefault(WrapMode.ASK)
        confirmLeave = sp.getBoolean("confirmLeave", true)
        showCover = sp.getBoolean("showCover", true)
        cameraFollow = sp.getBoolean("cameraFollow", true)
        markerPips = sp.getBoolean("markerPips", false)
        effectIcons = sp.getInt("effectIcons", 0).takeIf { it in 0..2 } ?: 0
        showUnavailableKit = sp.getBoolean("showUnavailableKit", true)
        hudLayout = sp.getBoolean("hudLayout2", true)
        followShot = sp.getInt("followShot", 1)
        sideColorState.value = sp.getString("sideColor", "blue")?.takeIf { id -> SideColors.PALETTE.any { it.id == id } } ?: "blue"
        avatarState.value = sp.getString("avatar", null)
        askBloodOnTests = sp.getBoolean("askBloodOnTests", true)
        askEvade = sp.getBoolean("askEvade", true)
        askBloodFrenzy = sp.getBoolean("askBloodFrenzy", true)
        showTimings = sp.getBoolean("showTimings", false)
        mapAnalysis = sp.getBoolean("mapAnalysis", false)
        diceAnimation = sp.getBoolean("diceAnimation", true)
        seeThrough = sp.getInt("seeThrough", 1).takeIf { it in 0..1 } ?: 1
        endPauseMs = sp.getInt("endPauseMs", 1000).takeIf { it in END_PAUSES } ?: 1000
        suffering = runCatching { SufferingMode.valueOf(sp.getString("suffering", "ASK") ?: "ASK") }.getOrDefault(SufferingMode.ASK)
        keepAwake = sp.getBoolean("keepAwake", true)
        immersive = sp.getBoolean("immersive", true)
        landscape = sp.getBoolean("landscape", true)
        style = STYLES.firstOrNull { it.name == sp.getString("style", "") } ?: Personality.BALANCED
        ducats = sp.getInt("ducats", tc.engine.roster.Rosters.MIN_BUDGET).takeIf { tc.engine.roster.Format.byKey(it) != null } ?: tc.engine.roster.Rosters.MIN_BUDGET
        simGames = sp.getInt("simGames", 300)
        quickDucats = sp.getInt("quickDucats", tc.engine.roster.Rosters.MIN_BUDGET).takeIf { tc.engine.roster.Format.byKey(it) != null } ?: tc.engine.roster.Rosters.MIN_BUDGET
    }

    fun setLanguage(v: String) { language = v; p()?.edit()?.putString("language", v)?.apply(); applyLanguage() }
    fun setPace(v: Double) { pace = v; p()?.edit()?.putFloat("pace", v.toFloat())?.apply() }
    fun setEndPause(ms: Int) { endPauseMs = ms; p()?.edit()?.putInt("endPauseMs", ms)?.apply() }
    fun setAskBlessing(v: Boolean) { askBlessing = v; p()?.edit()?.putBoolean("askBlessing", v)?.apply() }
    fun setChargeWrap(v: WrapMode) { chargeWrap = v; p()?.edit()?.putString("chargeWrap", v.name)?.apply() }
    fun setSuffering(v: SufferingMode) { suffering = v; p()?.edit()?.putString("suffering", v.name)?.apply() }
    fun setShowTimings(v: Boolean) { showTimings = v; p()?.edit()?.putBoolean("showTimings", v)?.apply() }
    fun setMapAnalysis(v: Boolean) { mapAnalysis = v; p()?.edit()?.putBoolean("mapAnalysis", v)?.apply() }
    fun setDiceAnimation(v: Boolean) { diceAnimation = v; p()?.edit()?.putBoolean("diceAnimation", v)?.apply() }
    fun setAskEvade(v: Boolean) { askEvade = v; p()?.edit()?.putBoolean("askEvade", v)?.apply() }
    fun setAskBloodFrenzy(v: Boolean) { askBloodFrenzy = v; p()?.edit()?.putBoolean("askBloodFrenzy", v)?.apply() }
    fun setAskBloodOnTests(v: Boolean) { askBloodOnTests = v; p()?.edit()?.putBoolean("askBloodOnTests", v)?.apply() }
    fun setConfirmLeave(v: Boolean) { confirmLeave = v; p()?.edit()?.putBoolean("confirmLeave", v)?.apply() }
    fun setCameraFollow(v: Boolean) { cameraFollow = v; p()?.edit()?.putBoolean("cameraFollow", v)?.apply() }
    fun setMarkerPips(v: Boolean) { markerPips = v; p()?.edit()?.putBoolean("markerPips", v)?.apply() }
    fun setEffectIcons(v: Int) { effectIcons = v; p()?.edit()?.putInt("effectIcons", v)?.apply() }
    fun setShowUnavailableKit(v: Boolean) { showUnavailableKit = v; p()?.edit()?.putBoolean("showUnavailableKit", v)?.apply() }
    fun setSeeThrough(v: Int) { seeThrough = v; p()?.edit()?.putInt("seeThrough", v)?.apply() }
    fun setFollowShot(v: Int) { followShot = v; p()?.edit()?.putInt("followShot", v)?.apply() }
    fun setSideColor(v: String) { sideColorState.value = SideColors.of(v).id; p()?.edit()?.putString("sideColor", sideColor)?.apply() }
    fun setAvatar(v: String?) { avatarState.value = v; p()?.edit()?.apply { if (v == null) remove("avatar") else putString("avatar", v) }?.apply() }
    fun setHudLayout(v: Boolean) { hudLayout = v; p()?.edit()?.putBoolean("hudLayout2", v)?.apply() }
    fun setShowCover(v: Boolean) { showCover = v; p()?.edit()?.putBoolean("showCover", v)?.apply() }
    fun setKeepAwake(v: Boolean) { keepAwake = v; p()?.edit()?.putBoolean("keepAwake", v)?.apply() }
    fun setImmersive(v: Boolean) { immersive = v; p()?.edit()?.putBoolean("immersive", v)?.apply() }
    fun setLandscape(v: Boolean) { landscape = v; p()?.edit()?.putBoolean("landscape", v)?.apply() }
    fun setStyle(v: Personality) { style = v; p()?.edit()?.putString("style", v.name)?.apply(); Holder.setupStyle = v }
    fun setDucats(v: Int) { ducats = v; p()?.edit()?.putInt("ducats", v)?.apply(); Holder.setupDucats = v }
    fun setSimGames(v: Int) { simGames = v; p()?.edit()?.putInt("simGames", v)?.apply() }
    fun setQuickDucats(v: Int) { quickDucats = v; p()?.edit()?.putInt("quickDucats", v)?.apply() }

    /**
     * Puts the saved defaults into the match setup (once per process; the setup screen then keeps its own choices). APP-113: a remembered match
     * setup wins, so the Options defaults for AI style and format count only when nothing is stored.
     */
    fun applyDefaultsToSetup() {
        Holder.setupStyle = style; Holder.setupDucats = ducats
        p()?.all?.let { SetupPick.fromPrefs(it) }?.toHolder()
    }

    /** APP-113: remembers the match setup across restarts (written when the setup is left and at Start). */
    internal fun saveSetup(pick: SetupPick) {
        val e = p()?.edit() ?: return
        SetupPick.KEYS.forEach { e.remove(it) }
        for ((k, v) in pick.toPrefs()) when (v) {
            is String -> e.putString(k, v)
            is Int -> e.putInt(k, v)
            is Boolean -> e.putBoolean(k, v)
        }
        e.apply()
    }

    /** Hands a new match the options that belong to it. */
    fun applyTo(s: InteractiveSession): InteractiveSession {
        s.pace = pace; s.diceAnimation = diceAnimation; s.endPauseMs = endPauseMs; s.askBlessing = askBlessing; s.chargeWrapMode = chargeWrap; s.askBloodOnTests = askBloodOnTests; s.askEvade = askEvade; s.askBloodFrenzy = askBloodFrenzy; s.sufferingMode = suffering
        return s
    }

    fun resetAll(ctx: Context) {
        ctx.getSharedPreferences("options", Context.MODE_PRIVATE).edit().clear().apply()
        load(ctx); applyDefaultsToSetup()
    }
}
