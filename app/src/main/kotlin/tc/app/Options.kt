package tc.app

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import tc.engine.i18n.Tr
import tc.engine.play.SufferingMode
import tc.engine.play.WrapMode

/** "0.2.136 (136)": the installed version name and code (BUILD-3a; the code is the commit count). */
fun appVersion(ctx: android.content.Context): String = runCatching {
    val p = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
    val code = if (android.os.Build.VERSION.SDK_INT >= 28) p.longVersionCode else @Suppress("DEPRECATION") p.versionCode.toLong()
    "${p.versionName} ($code)"
}.getOrDefault("unknown")

/** One option row: a switch with a title and a line of explanation. */
@Composable
private fun SwitchRow(title: String, note: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = P.bone, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Text(note, color = P.ash, fontSize = 11.sp)
        }
        Spacer(Modifier.width(10.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().panel(false).padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(title.uppercase(), color = P.brass, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.08.em)
        content()
    }
}

@Composable
private fun ChoiceRow(title: String, note: String, content: @Composable RowScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, color = P.bone, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        if (note.isNotEmpty()) Text(note, color = P.ash, fontSize = 11.sp)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), content = content)
    }
}

/** Application options. Everything here is saved at once and read by [Settings]. */
@Composable
fun OptionsScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    var language by remember { mutableStateOf(Settings.language) }
    var pace by remember { mutableStateOf(Settings.pace) }
    var endPause by remember { mutableStateOf(Settings.endPauseMs) }
    var ask by remember { mutableStateOf(Settings.askBlessing) }
    var wrap by remember { mutableStateOf(Settings.chargeWrap) }
    var confirm by remember { mutableStateOf(Settings.confirmLeave) }
    var showCover by remember { mutableStateOf(Settings.showCover) }
    var follow by remember { mutableStateOf(Settings.cameraFollow) }
    var pips by remember { mutableStateOf(Settings.markerPips) }
    var effectIconsPick by remember { mutableStateOf(Settings.effectIcons) }
    var hud by remember { mutableStateOf(Settings.hudLayout) }
    var followShotPick by remember { mutableStateOf(Settings.followShot) }
    var seeThroughPick by remember { mutableStateOf(Settings.seeThrough) }
    var bloodAsk by remember { mutableStateOf(Settings.askBloodOnTests) }
    var evadeAsk by remember { mutableStateOf(Settings.askEvade) }
    var frenzyAsk by remember { mutableStateOf(Settings.askBloodFrenzy) }
    var timingsShow by remember { mutableStateOf(Settings.showTimings) }
    var diceRoll by remember { mutableStateOf(Settings.diceAnimation) }
    var suffering by remember { mutableStateOf(Settings.suffering) }
    var awake by remember { mutableStateOf(Settings.keepAwake) }
    var immersive by remember { mutableStateOf(Settings.immersive) }
    var landscape by remember { mutableStateOf(Settings.landscape) }
    var style by remember { mutableStateOf(Settings.style) }
    var ducats by remember { mutableStateOf(Settings.ducats) }
    var games by remember { mutableStateOf(Settings.simGames) }
    var warbands by remember { mutableStateOf(RosterStore.all(ctx).size) }
    var presets by remember { mutableStateOf(PresetStore.all(ctx).size) }
    var confirmClear by remember { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TextButton(onClick = onBack) { Text("< Menu") }
        Text("Options", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)

        Section(Tr.t("ui.options.language.title")) {
            ChoiceRow(Tr.t("ui.options.language.title"), Tr.t("ui.options.language.note")) {
                // each language in its own words, so either can be found from the other
                listOf(Tr.t("ui.options.language.auto") to "auto", "English" to "en", "Español" to "es").forEach { (l, v) -> Chip(l, language == v, { language = v; Settings.setLanguage(v) }) }
            }
        }

        Section("In a match") {
            ChoiceRow("Animation speed", "How long moves, attacks and the opponent's actions are shown. You can still change it during a match.") {
                listOf("Normal" to 1.0, "Fast" to 0.5, "None" to 0.0).forEach { (l, v) -> Chip(l, pace == v, { pace = v; Settings.setPace(v) }) }
            }
            SwitchRow("Dice animation", "An attack's dice roll on the roll strip while it plays: the blow lands when the hit dice settle and the target falls with the injury dice. A tap on the strip shows the result at once. Off: the result shows at once and your attacks are shorter.", diceRoll) { diceRoll = it; Settings.setDiceAnimation(it) }
            ChoiceRow("Follow the shot", "In 3D, after you fire at a point, the camera follows the shell to where it lands, then comes back. A tap skips it.") {
                listOf("Always" to 2, "From Eye view" to 1, "Off" to 0).forEach { (l, v) -> Chip(l, followShotPick == v, { followShotPick = v; Settings.setFollowShot(v) }) }
            }
            ChoiceRow("See-through terrain", "In 3D, walls and raised ground between the camera and the models an attack, a move or your aim is about turn see-through, so the action behind them shows. In 2D the terrain pictures and the cover marks of the other models fade while an action plays or you aim. Off: the terrain stays as it is.") {
                listOf("Around the action" to 1, "Off" to 0).forEach { (l, v) -> Chip(l, seeThroughPick == v, { seeThroughPick = v; Settings.setSeeThrough(v) }) }
            }
            ChoiceRow("Pause after an Activation", "When a model's Activation ends, why it ended is shown and the game waits this long before the next one. A tap on the map skips the wait.") {
                listOf("Off" to 0, "0.5 s" to 500, "1 s" to 1000, "2 s" to 2000).forEach { (l, v) -> Chip(l, endPause == v, { endPause = v; Settings.setEndPause(v) }) }
            }
            SwitchRow("Ask before spending Blessing Markers", "A prompt before each Success Roll of a model that holds Blessing Markers. Off: only the markers you set aside are spent.", ask) { ask = it; Settings.setAskBlessing(it) }
            SwitchRow("Ask before enemy Success Rolls", "A window to spend an enemy's Blood Markers (-1 DICE each) before its Dashes, climbs and other Success Rolls that do not attack a model. Off: you only get the choice when you are attacked.", bloodAsk) { bloodAsk = it; Settings.setAskBloodOnTests(it) }
            SwitchRow("Ask me about Skirmisher evades", "When the enemy charges one of your SKIRMISHER models, choose whether it evades and where, with the charger's chance both ways. Off: the automatic choice.", evadeAsk) { evadeAsk = it; Settings.setAskEvade(it) }
            SwitchRow("Ask me about Blood Frenzy", "Before your Shark Tooth Talisman invokes its once-a-game Blood Frenzy, choose Use or Keep it, with the chance to hit both ways. Off: used at the first chance.", frenzyAsk) { frenzyAsk = it; Settings.setAskBloodFrenzy(it) }
            SwitchRow("Show timings", "Under the map: how long the last action took, from your tap to the token moving and to your next choice (for finding lag).", timingsShow) { timingsShow = it; Settings.setShowTimings(it) }
            ChoiceRow("Charging round the target", "When a charge reaches its target with movement to spare, it may carry on round the target to finish near other enemies.") {
                listOf("Ask me" to WrapMode.ASK, "Automatic" to WrapMode.AUTO, "Never" to WrapMode.NEVER).forEach { (l, v) -> Chip(l, wrap == v, { wrap = v; Settings.setChargeWrap(v) }) }
            }
            ChoiceRow("Sin Marker instead of Blood Marker", "Court warbands (Mortal Suffering): when your Demonic model would place a Blood Marker on an enemy it may take a Sin Marker instead.") {
                listOf("Ask me" to SufferingMode.ASK, "Sin Marker" to SufferingMode.SIN, "Blood Marker" to SufferingMode.BLOOD).forEach { (l, v) -> Chip(l, suffering == v, { suffering = v; Settings.setSuffering(v) }) }
            }
            SwitchRow("Confirm before leaving a match", "Asks before the Back button abandons a game in progress.", confirm) { confirm = it; Settings.setConfirmLeave(it) }
            SwitchRow("Show cover from the active model", "While a model is active, each enemy it can see shows 🛡 when it is in cover from it, 👁 when it stands in the open. During the AI's turn that is your models against the AI's active one.", showCover) { showCover = it; Settings.setShowCover(it) }
            SwitchRow("Camera follows the action", "The map's camera moves to each move and attack, yours and the AI's, in 2D and 3D. Off: it still frames an attack you aim and a unit you preview.", follow) { follow = it; Settings.setCameraFollow(it) }
            ChoiceRow("Effect icons", "A row of small icons over each model, in 2D and 3D, for what is on it now: markers with their count, Aim, Blessings that last, auras it stands in. A change pops once over the model. Tap the unit for the list and the rules.") {
                listOf("All" to 0, "Mine" to 1, "Off" to 2).forEach { (l, v) -> Chip(l, effectIconsPick == v, { effectIconsPick = v; Settings.setEffectIcons(v) }) }
            }
            SwitchRow("Marker pips on the map", "Blood, Infection, Sin and Blessing Markers as small pips on the 2D tokens. Off: a unit's markers and state show only on its sheet (tap the unit).", pips) { pips = it; Settings.setMarkerPips(it) }
            SwitchRow("Full-screen map (tactical HUD)", "The map fills the screen; the game panel opens from ☰ at the top left and opens by itself when it is your choice; each roll shows for a moment at the bottom. Off: the classic side panels.", hud) { hud = it; Settings.setHudLayout(it) }
        }

        Section("Display") {
            SwitchRow("Keep the screen on", "The screen does not dim or lock during a match.", awake) { awake = it; Settings.setKeepAwake(it) }
            SwitchRow("Full screen in matches", "Hides the status and navigation bars (swipe from the edge to bring them back).", immersive) { immersive = it; Settings.setImmersive(it) }
            SwitchRow("Lock matches to landscape", "Off: the match follows the phone's rotation.", landscape) { landscape = it; Settings.setLandscape(it) }
        }

        Section("Defaults for new games") {
            ChoiceRow("AI style", "") {
                STYLES.forEach { st -> Chip(st.name, style === st, { style = st; Settings.setStyle(st) }) }
            }
            ChoiceRow("Ducats per warband", "") {
                DUCATS.forEach { d -> Chip("$d", ducats == d, { ducats = d; Settings.setDucats(d) }) }
            }
            ChoiceRow("Simulator: games per run", "") {
                listOf(100, 300, 1000).forEach { n -> Chip("$n", games == n, { games = n; Settings.setSimGames(n) }) }
            }
        }

        Section("Saved data") {
            Text("$warbands saved warband${if (warbands == 1) "" else "s"}, $presets saved preset${if (presets == 1) "" else "s"}.", color = P.bone, fontSize = 13.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TacticalButton("Clear warbands", { confirmClear = "warbands" }, Modifier.weight(1f), color = P.crimson, filled = false, enabled = warbands > 0)
                TacticalButton("Clear presets", { confirmClear = "presets" }, Modifier.weight(1f), color = P.crimson, filled = false, enabled = presets > 0)
            }
            TacticalButton("Reset all options", {
                Settings.resetAll(ctx)
                language = Settings.language; pace = Settings.pace; endPause = Settings.endPauseMs; followShotPick = Settings.followShot; seeThroughPick = Settings.seeThrough; ask = Settings.askBlessing; wrap = Settings.chargeWrap; confirm = Settings.confirmLeave; bloodAsk = Settings.askBloodOnTests; evadeAsk = Settings.askEvade; frenzyAsk = Settings.askBloodFrenzy; timingsShow = Settings.showTimings; diceRoll = Settings.diceAnimation; suffering = Settings.suffering; showCover = Settings.showCover; follow = Settings.cameraFollow; pips = Settings.markerPips; effectIconsPick = Settings.effectIcons; hud = Settings.hudLayout
                awake = Settings.keepAwake; immersive = Settings.immersive; landscape = Settings.landscape
                style = Settings.style; ducats = Settings.ducats; games = Settings.simGames
            }, Modifier.fillMaxWidth(), filled = false)
        }

        Section("About") {
            Text("Trench Crusade 2D Alpha", color = P.bone, fontWeight = FontWeight.Bold)
            Text("Rules v1.1. Fan-made tool: it is not affiliated with the game's publisher.", color = P.ash, fontSize = 12.sp)
            Text("Version ${appVersion(ctx)}", color = P.ash, fontSize = 12.sp)
        }
        Spacer(Modifier.height(12.dp))
    }

    confirmClear?.let { what ->
        AlertDialog(
            onDismissRequest = { confirmClear = null },
            title = { Text("Clear saved $what?") },
            text = { Text(if (what == "warbands") "All $warbands saved warbands are deleted from this device. The sample warbands stay." else "All $presets saved presets are deleted from this device.") },
            confirmButton = {
                TextButton(onClick = {
                    if (what == "warbands") { RosterStore.all(ctx).forEach { RosterStore.delete(ctx, it.name) }; warbands = RosterStore.all(ctx).size }
                    else { PresetStore.all(ctx).forEach { PresetStore.delete(ctx, it.key) }; presets = PresetStore.all(ctx).size }
                    confirmClear = null
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmClear = null }) { Text("Cancel") } },
        )
    }
}
