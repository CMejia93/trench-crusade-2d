package tc.app

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import tc.engine.i18n.NameKind
import tc.engine.i18n.Names
import tc.engine.i18n.Tr
import tc.engine.play.SufferingMode
import tc.engine.play.WrapMode

/** "0.2.136 (136)": the installed version name and code (BUILD-3a; the code is the commit count). */
fun appVersion(ctx: android.content.Context): String = runCatching {
    val p = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
    val code = if (android.os.Build.VERSION.SDK_INT >= 28) p.longVersionCode else @Suppress("DEPRECATION") p.versionCode.toLong()
    "${p.versionName} ($code)"
}.getOrDefault(Tr.t("ui.options.unknownVersion"))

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

/** APP-112: which option groups are open, kept while the app runs (Language and the prompts open at first). */
internal object OptionGroups {
    val OPEN_AT_FIRST = setOf("language", "prompts")
    private val open = mutableStateMapOf<String, Boolean>()
    fun isOpen(id: String): Boolean = open[id] ?: (id in OPEN_AT_FIRST)
    fun toggle(id: String) { open[id] = !isOpen(id) }
    /** Back to the first state (tests). */
    fun reset() { open.clear() }
}

/** A group of options that folds: a header row with ▸ / ▾ (the whole row is the touch target), its rows below while open. */
@Composable
private fun Group(id: String, title: String, content: @Composable ColumnScope.() -> Unit) {
    val isOpen = OptionGroups.isOpen(id)
    Column(Modifier.fillMaxWidth().panel(false)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp)
                .clickable(onClickLabel = Tr.t(if (isOpen) "ui.options.group.close" else "ui.options.group.open"), role = Role.Button) { OptionGroups.toggle(id) }
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(if (isOpen) "▾" else "▸", color = P.brass, fontSize = 14.sp)
            Spacer(Modifier.width(8.dp))
            Text(title.uppercase(), color = P.brass, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.08.em)
        }
        AnimatedVisibility(isOpen) {
            Column(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
        }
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

/**
 * APP-132: "Your colour": the seven side colours as 48 dp touch targets (a 40 dp swatch each), the chosen one ringed, and the opponent's swatch
 * beside them. [SideColors] reads the pick from [Settings.sideColor], so the table, badges and bases follow it at once.
 */
@Composable
internal fun SideColorRow() {
    val pick = Settings.sideColor
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(Tr.t("ui.options.sideColor"), color = P.bone, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Text(Tr.t("ui.options.sideColor.note"), color = P.ash, fontSize = 11.sp)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            SideColors.PALETTE.forEach { c ->
                val on = c.id == pick
                val name = Tr.t(c.nameKey)
                Box(
                    Modifier.weight(1f).heightIn(min = 48.dp).testTag("sideColor." + c.id)
                        .selectable(selected = on, role = Role.RadioButton, onClick = { Settings.setSideColor(c.id) })
                        .semantics { contentDescription = name },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.size(40.dp).clip(CircleShape).background(c.color, CircleShape).border(if (on) 3.dp else 1.dp, if (on) P.bone else P.hair, CircleShape))
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(Tr.t("ui.options.sideColor.opponent"), color = P.ash, fontSize = 12.sp)
            Box(Modifier.size(24.dp).testTag("sideColor.opponent").clip(CircleShape).background(SideColors.theirs, CircleShape).border(1.dp, P.hair, CircleShape))
        }
    }
}

/**
 * APP-135: "Your avatar": the figure on your scoreboard row, the one picked here or, with none picked, your warband's leader; "Change" opens
 * [AvatarPicker].
 */
@Composable
internal fun AvatarRow(onChange: () -> Unit) {
    val pick = Settings.avatar
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(Tr.t("ui.options.avatar"), color = P.bone, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Text(Tr.t("ui.options.avatar.note"), color = P.ash, fontSize = 11.sp)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            AvatarImage(pick, null, 0, null, true, 48.dp, SideColors.mine, Modifier.testTag("avatar.current"))
            Text(if (pick == null) Tr.t("ui.options.avatar.leader") else Avatars.sheetOf(pick).orEmpty().replace('-', ' '), color = P.bone, fontSize = 13.sp, modifier = Modifier.weight(1f))
            Chip(Tr.t("ui.options.avatar.change"), false, onChange, modifier0 = Modifier.testTag("avatar.change"))
        }
    }
}

/**
 * APP-135: the avatar picker, full screen: a faction drop-down, "Your leader" (no fixed figure) and a grid of that faction's figures, 56 dp each.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AvatarPicker(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val all = remember { Avatars.all(ctx) }
    val factions = remember(all) { Avatars.factions(all) }
    var faction by remember { mutableStateOf(Avatars.sheetOf(Settings.avatar)?.let { s -> all.firstOrNull { it.sheet == s }?.folder } ?: factions.firstOrNull()) }
    ScreenFrame(Tr.t("ui.options.avatar"), onBack) {
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            ChoiceBox(Tr.t("ui.setup.faction"), faction?.let { factionName(Avatars.folderName(it)) } ?: "", factions.map { Choice(it, factionName(Avatars.folderName(it)), selected = it == faction) }, { faction = it })
            Chip(Tr.t("ui.options.avatar.leader"), Settings.avatar == null, { Settings.setAvatar(null); onBack() }, modifier0 = Modifier.testTag("avatar.leader"))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                all.filter { it.folder == faction }.forEach { a ->
                    val on = Settings.avatar == a.key
                    val name = a.sheet.replace('-', ' ')
                    Box(Modifier.size(56.dp).testTag("avatar." + a.key).selectable(selected = on, role = Role.RadioButton, onClick = { Settings.setAvatar(a.key); onBack() }).semantics { contentDescription = name }, contentAlignment = Alignment.Center) {
                        AvatarImage(a.key, null, 0, null, true, 52.dp, if (on) P.bone else P.hair)
                    }
                }
            }
        }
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
    var analysisShow by remember { mutableStateOf(Settings.mapAnalysis) }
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
    var picking by remember { mutableStateOf(false) }

    // APP-135: the avatar picker takes the whole screen; Back returns here
    if (picking) { AvatarPicker { picking = false }; return }
    ScreenFrame(Tr.t("ui.menu.options"), onBack) {
    Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {

        Group("language", Tr.t("ui.options.language.title")) {
            ChoiceRow(Tr.t("ui.options.language.title"), Tr.t("ui.options.language.note")) {
                // each language in its own words, so either can be found from the other
                listOf(Tr.t("ui.options.language.auto") to "auto", "English" to "en", "Español" to "es").forEach { (l, v) -> Chip(l, language == v, { language = v; Settings.setLanguage(v) }) }
            }
        }

        Group("prompts", Tr.t("ui.options.prompts")) {
            SwitchRow(Tr.t("ui.options.bless"), Tr.t("ui.options.bless.note"), ask) { ask = it; Settings.setAskBlessing(it) }
            SwitchRow(Tr.t("ui.options.blood"), Tr.t("ui.options.blood.note"), bloodAsk) { bloodAsk = it; Settings.setAskBloodOnTests(it) }
            SwitchRow(Tr.t("ui.options.evade"), Tr.t("ui.options.evade.note"), evadeAsk) { evadeAsk = it; Settings.setAskEvade(it) }
            SwitchRow(Tr.t("ui.options.frenzy", "rule" to ruleName("Blood Frenzy")), Tr.t("ui.options.frenzy.note", "item" to ruleName("Shark Tooth Talisman"), "rule" to ruleName("Blood Frenzy")), frenzyAsk) { frenzyAsk = it; Settings.setAskBloodFrenzy(it) }
            ChoiceRow(Tr.t("ui.options.wrap"), Tr.t("ui.options.wrap.note")) {
                listOf(Tr.t("ui.options.ask") to WrapMode.ASK, Tr.t("ui.options.wrap.auto") to WrapMode.AUTO, Tr.t("ui.options.never") to WrapMode.NEVER).forEach { (l, v) -> Chip(l, wrap == v, { wrap = v; Settings.setChargeWrap(v) }) }
            }
            ChoiceRow(Tr.t("ui.options.suffering"), Tr.t("ui.options.suffering.note", "rule" to ruleName("Mortal Suffering"), "faction" to Names.show(NameKind.FACTION, "Court", "Court"))) {
                listOf(Tr.t("ui.options.ask") to SufferingMode.ASK, Tr.t("ui.options.suffering.sin") to SufferingMode.SIN, Tr.t("ui.options.suffering.blood") to SufferingMode.BLOOD).forEach { (l, v) -> Chip(l, suffering == v, { suffering = v; Settings.setSuffering(v) }) }
            }
            SwitchRow(Tr.t("ui.options.confirm"), Tr.t("ui.options.confirm.note"), confirm) { confirm = it; Settings.setConfirmLeave(it) }
        }

        Group("view", Tr.t("ui.options.view")) {
            SideColorRow()
            AvatarRow { picking = true }
            ChoiceRow(Tr.t("ui.options.follow"), Tr.t("ui.options.follow.note")) {
                listOf(Tr.t("ui.options.always") to 2, Tr.t("ui.options.follow.eye") to 1, Tr.t("ui.options.off") to 0).forEach { (l, v) -> Chip(l, followShotPick == v, { followShotPick = v; Settings.setFollowShot(v) }) }
            }
            ChoiceRow(Tr.t("ui.options.seeThrough"), Tr.t("ui.options.seeThrough.note")) {
                listOf(Tr.t("ui.options.seeThrough.on") to 1, Tr.t("ui.options.off") to 0).forEach { (l, v) -> Chip(l, seeThroughPick == v, { seeThroughPick = v; Settings.setSeeThrough(v) }) }
            }
            SwitchRow(Tr.t("ui.options.camera"), Tr.t("ui.options.camera.note"), follow) { follow = it; Settings.setCameraFollow(it) }
            SwitchRow(Tr.t("ui.options.cover"), Tr.t("ui.options.cover.note"), showCover) { showCover = it; Settings.setShowCover(it) }
            ChoiceRow(Tr.t("ui.options.icons"), Tr.t("ui.options.icons.note")) {
                listOf(Tr.t("ui.options.icons.all") to 0, Tr.t("ui.options.icons.mine") to 1, Tr.t("ui.options.off") to 2).forEach { (l, v) -> Chip(l, effectIconsPick == v, { effectIconsPick = v; Settings.setEffectIcons(v) }) }
            }
            SwitchRow(Tr.t("ui.options.pips"), Tr.t("ui.options.pips.note"), pips) { pips = it; Settings.setMarkerPips(it) }
            SwitchRow(Tr.t("ui.options.hud"), Tr.t("ui.options.hud.note"), hud) { hud = it; Settings.setHudLayout(it) }
        }

        Group("pace", Tr.t("ui.options.pace")) {
            ChoiceRow(Tr.t("ui.options.speed"), Tr.t("ui.options.speed.note")) {
                listOf(Tr.t("ui.options.speed.normal") to 1.0, Tr.t("ui.options.speed.fast") to 0.5, Tr.t("ui.options.speed.none") to 0.0).forEach { (l, v) -> Chip(l, pace == v, { pace = v; Settings.setPace(v) }) }
            }
            SwitchRow(Tr.t("ui.options.dice"), Tr.t("ui.options.dice.note"), diceRoll) { diceRoll = it; Settings.setDiceAnimation(it) }
            ChoiceRow(Tr.t("ui.options.pause"), Tr.t("ui.options.pause.note")) {
                listOf(Tr.t("ui.options.off") to 0, "${Tr.num(0.5)} s" to 500, "1 s" to 1000, "2 s" to 2000).forEach { (l, v) -> Chip(l, endPause == v, { endPause = v; Settings.setEndPause(v) }) }
            }
        }

        Group("display", Tr.t("ui.options.display")) {
            SwitchRow(Tr.t("ui.options.awake"), Tr.t("ui.options.awake.note"), awake) { awake = it; Settings.setKeepAwake(it) }
            SwitchRow(Tr.t("ui.options.immersive"), Tr.t("ui.options.immersive.note"), immersive) { immersive = it; Settings.setImmersive(it) }
            SwitchRow(Tr.t("ui.options.landscape"), Tr.t("ui.options.landscape.note"), landscape) { landscape = it; Settings.setLandscape(it) }
        }

        Group("defaults", Tr.t("ui.options.defaults")) {
            ChoiceRow(Tr.t("ui.setup.style"), "") {
                STYLES.forEach { st -> Chip(styleName(st), style === st, { style = st; Settings.setStyle(st) }) }
            }
            ChoiceRow(Tr.t("ui.ducatsPer"), "") {
                tc.engine.roster.Format.entries.forEach { f -> Chip(f.label, ducats == f.key, { ducats = f.key; Settings.setDucats(f.key) }) }
            }
            ChoiceRow(Tr.t("ui.options.simGames"), "") {
                listOf(100, 300, 1000).forEach { n -> Chip("$n", games == n, { games = n; Settings.setSimGames(n) }) }
            }
        }

        Group("saved", Tr.t("ui.options.saved")) {
            Text(Tr.n("ui.options.saved.warbands", warbands) + ", " + Tr.n("ui.options.saved.presets", presets) + ".", color = P.bone, fontSize = 13.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TacticalButton(Tr.t("ui.options.clear.warbands"), { confirmClear = "warbands" }, Modifier.weight(1f), color = P.crimson, filled = false, enabled = warbands > 0)
                TacticalButton(Tr.t("ui.options.clear.presets"), { confirmClear = "presets" }, Modifier.weight(1f), color = P.crimson, filled = false, enabled = presets > 0)
            }
            TacticalButton(Tr.t("ui.options.reset"), {
                Settings.resetAll(ctx)
                language = Settings.language; pace = Settings.pace; endPause = Settings.endPauseMs; followShotPick = Settings.followShot; seeThroughPick = Settings.seeThrough; ask = Settings.askBlessing; wrap = Settings.chargeWrap; confirm = Settings.confirmLeave; bloodAsk = Settings.askBloodOnTests; evadeAsk = Settings.askEvade; frenzyAsk = Settings.askBloodFrenzy; timingsShow = Settings.showTimings; analysisShow = Settings.mapAnalysis; diceRoll = Settings.diceAnimation; suffering = Settings.suffering; showCover = Settings.showCover; follow = Settings.cameraFollow; pips = Settings.markerPips; effectIconsPick = Settings.effectIcons; hud = Settings.hudLayout
                awake = Settings.keepAwake; immersive = Settings.immersive; landscape = Settings.landscape
                style = Settings.style; ducats = Settings.ducats; games = Settings.simGames
            }, Modifier.fillMaxWidth(), filled = false)
        }

        Group("developer", Tr.t("ui.options.developer")) {
            SwitchRow(Tr.t("ui.options.timings"), Tr.t("ui.options.timings.note"), timingsShow) { timingsShow = it; Settings.setShowTimings(it) }
            SwitchRow(Tr.t("ui.options.mapAnalysis"), Tr.t("ui.options.mapAnalysis.note"), analysisShow) { analysisShow = it; Settings.setMapAnalysis(it) }
        }

        Group("about", Tr.t("ui.options.about")) {
            Text("Trench Crusade 2D Alpha", color = P.bone, fontWeight = FontWeight.Bold)
            Text(Tr.t("ui.options.about.text"), color = P.ash, fontSize = 12.sp)
            Text(Tr.t("ui.options.version", "v" to appVersion(ctx)), color = P.ash, fontSize = 12.sp)
            // APP-121: the last crash or stopped game, to copy into a report
            var crash by remember { mutableStateOf(CrashLog.read(ctx)) }
            crash?.let { text ->
                Text(Tr.t("ui.options.crash"), color = P.bone, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text(text.lineSequence().take(4).joinToString("\n"), color = P.ash, fontSize = 11.sp, maxLines = 4)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TacticalButton(Tr.t("ui.options.crash.copy"), { CrashLog.copy(ctx, text) }, Modifier.weight(1f), filled = false)
                    TacticalButton(Tr.t("ui.options.crash.clear"), { CrashLog.clear(ctx); crash = null }, Modifier.weight(1f), color = P.crimson, filled = false)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
    }
    }

    confirmClear?.let { what ->
        AlertDialog(
            onDismissRequest = { confirmClear = null },
            title = { Text(Tr.t(if (what == "warbands") "ui.options.clear.warbandsTitle" else "ui.options.clear.presetsTitle")) },
            text = { Text(if (what == "warbands") Tr.t("ui.options.clear.warbandsText", "n" to warbands) else Tr.t("ui.options.clear.presetsText", "n" to presets)) },
            confirmButton = {
                TextButton(onClick = {
                    if (what == "warbands") { RosterStore.all(ctx).forEach { RosterStore.delete(ctx, it.name) }; warbands = RosterStore.all(ctx).size }
                    else { PresetStore.all(ctx).forEach { PresetStore.delete(ctx, it.key) }; presets = PresetStore.all(ctx).size }
                    confirmClear = null
                }) { Text(Tr.t("ui.delete")) }
            },
            dismissButton = { TextButton(onClick = { confirmClear = null }) { Text(Tr.t("ui.cancel")) } },
        )
    }
}
