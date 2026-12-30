package tc.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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

/**
 * APP-112, APP-125: which option group is open, kept while the app runs (Language at first). One at a time: in landscape the open group's
 * rows fill the right pane; in portrait opening a group closes the one that was open, and its rows fill the height left.
 */
internal object OptionGroups {
    const val FIRST = "language"
    private var open by mutableStateOf<String?>(FIRST)
    val current: String? get() = open
    fun isOpen(id: String): Boolean = open == id
    /** Portrait: a tap on an open group's header closes it, on another opens that one instead. */
    fun toggle(id: String) { open = if (open == id) null else id }
    /** Landscape: a tap on a group's name shows it. */
    fun select(id: String) { open = id }
    /** Back to the first state (tests). */
    fun reset() { open = FIRST }
}

/** A group's header: its name with ▸ / ▾ in portrait, or a tab of the left pane in landscape ([tab]); the whole row is the touch target. */
@Composable
private fun GroupHeader(id: String, title: String, tab: Boolean, modifier: Modifier = Modifier) {
    val isOpen = OptionGroups.isOpen(id)
    Row(
        modifier.fillMaxWidth().panel(isOpen)
            .clickable(onClickLabel = Tr.t(if (isOpen && !tab) "ui.options.group.close" else "ui.options.group.open"), role = Role.Button) {
                if (tab) OptionGroups.select(id) else OptionGroups.toggle(id)
            }
            .testTag("options.group.$id")
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!tab) { Text(if (isOpen) "▾" else "▸", color = P.brass, fontSize = 14.sp); Spacer(Modifier.width(8.dp)) }
        FitText(title.uppercase(), maxSp = 11.sp, minSp = 9.sp, maxLines = 2, color = if (isOpen) P.gold else P.brass, fontWeight = FontWeight.Bold, letterSpacing = 0.08.em)
    }
}

/**
 * APP-125: a setting with a few values: its title and note on the left, the value in a drop-down ([ChoiceBox]) on the right, instead of the
 * sideways-scrolling row of chips it had.
 */
@Composable
private fun <T> ChoiceRow(title: String, note: String, value: T, options: List<Pair<String, T>>, tag: String, onPick: (T) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = P.bone, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            if (note.isNotEmpty()) Text(note, color = P.ash, fontSize = 11.sp)
        }
        Spacer(Modifier.width(10.dp))
        ChoiceBox(
            "", options.firstOrNull { it.second == value }?.first ?: "", options.map { (l, v) -> Choice(v, l, selected = v == value) }, onPick,
            Modifier.width(140.dp).testTag("options.choice.$tag"),
        )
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
    val src = rememberFigureSource()
    // at once where the sheets are listed already (always on Android), else when the list has come
    val all by produceState(remember { Avatars.forTest ?: src.foldersNow()?.let { Avatars.of(it) }.orEmpty() }) { if (value.isEmpty()) value = Avatars.all(src) }
    val factions = remember(all) { Avatars.factions(all) }
    var faction by remember(all) { mutableStateOf(Avatars.sheetOf(Settings.avatar)?.let { s -> all.firstOrNull { it.sheet == s }?.folder } ?: factions.firstOrNull()) }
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
    val device = rememberDevice()
    var language by remember { mutableStateOf(Settings.language) }
    var pace by remember { mutableStateOf(Settings.pace) }
    var endPause by remember { mutableStateOf(Settings.endPauseMs) }
    var ask by remember { mutableStateOf(Settings.askBlessing) }
    var wrap by remember { mutableStateOf(Settings.chargeWrap) }
    var confirm by remember { mutableStateOf(Settings.confirmLeave) }
    var noCurtain by remember { mutableStateOf(Settings.skipCurtain) }
    var showCover by remember { mutableStateOf(Settings.showCover) }
    var showAllAuras by remember { mutableStateOf(Settings.showAllAuras) }
    var follow by remember { mutableStateOf(Settings.cameraFollow) }
    var pips by remember { mutableStateOf(Settings.markerPips) }
    var effectIconsPick by remember { mutableStateOf(Settings.effectIcons) }
    var followShotPick by remember { mutableStateOf(Settings.followShot) }
    var terrainByHeight by remember { mutableStateOf(Settings.terrainByHeight) }
    var seeThroughPick by remember { mutableStateOf(Settings.seeThrough) }
    var bloodAsk by remember { mutableStateOf(Settings.askBloodOnTests) }
    var evadeAsk by remember { mutableStateOf(Settings.askEvade) }
    var frenzyAsk by remember { mutableStateOf(Settings.askBloodFrenzy) }
    var timingsShow by remember { mutableStateOf(Settings.showTimings) }
    var analysisShow by remember { mutableStateOf(Settings.mapAnalysis) }
    var diceToolsShow by remember { mutableStateOf(Settings.diceTools) }
    var diceRoll by remember { mutableStateOf(Settings.diceAnimation) }
    var unitSound by remember { mutableStateOf(Settings.unitSound) }
    var uiSound by remember { mutableStateOf(Settings.uiSound) }
    var suffering by remember { mutableStateOf(Settings.suffering) }
    var awake by remember { mutableStateOf(Settings.keepAwake) }
    var saver by remember { mutableStateOf(Settings.batterySaver) }
    var immersive by remember { mutableStateOf(Settings.immersive) }
    var landscape by remember { mutableStateOf(Settings.landscape) }
    var style by remember { mutableStateOf(Settings.style) }
    var ducats by remember { mutableStateOf(Settings.ducats) }
    var games by remember { mutableStateOf(Settings.simGames) }
    var warbands by remember { mutableStateOf(RosterStore.all(device).size) }
    var presets by remember { mutableStateOf(PresetStore.all(device).size) }
    var confirmClear by remember { mutableStateOf<String?>(null) }
    var picking by remember { mutableStateOf(false) }

    // APP-135: the avatar picker takes the whole screen; Back returns here
    if (picking) { AvatarPicker { picking = false }; return }
    val groups = listOf(
        "language" to Tr.t("ui.options.language.title"), "prompts" to Tr.t("ui.options.prompts"), "view" to Tr.t("ui.options.view"),
        "pace" to Tr.t("ui.options.pace"), "display" to Tr.t("ui.options.display"), "defaults" to Tr.t("ui.options.defaults"),
        "saved" to Tr.t("ui.options.saved"), "developer" to Tr.t("ui.options.developer"), "about" to Tr.t("ui.options.about"),
    ).filter { it.first != "display" || device.phone }   // a web page has no orientation or system bars to set

    /** One group's rows. */
    @Composable fun rows(id: String) {
        when (id) {
            "language" -> {
                // each language in its own words, so either can be found from the other
                ChoiceRow(Tr.t("ui.options.language.title"), Tr.t("ui.options.language.note"), language,
                    listOf(Tr.t("ui.options.language.auto") to "auto", "English" to "en", "Español" to "es"), "language") { language = it; Settings.setLanguage(it) }
            }
            "prompts" -> {
                SwitchRow(Tr.t("ui.options.bless"), Tr.t("ui.options.bless.note"), ask) { ask = it; Settings.setAskBlessing(it) }
                SwitchRow(Tr.t("ui.options.blood"), Tr.t("ui.options.blood.note"), bloodAsk) { bloodAsk = it; Settings.setAskBloodOnTests(it) }
                SwitchRow(Tr.t("ui.options.evade"), Tr.t("ui.options.evade.note"), evadeAsk) { evadeAsk = it; Settings.setAskEvade(it) }
                SwitchRow(Tr.t("ui.options.frenzy", "rule" to ruleName("Blood Frenzy")), Tr.t("ui.options.frenzy.note", "item" to ruleName("Shark Tooth Talisman"), "rule" to ruleName("Blood Frenzy")), frenzyAsk) { frenzyAsk = it; Settings.setAskBloodFrenzy(it) }
                ChoiceRow(Tr.t("ui.options.wrap"), Tr.t("ui.options.wrap.note"), wrap,
                    listOf(Tr.t("ui.options.ask") to WrapMode.ASK, Tr.t("ui.options.wrap.auto") to WrapMode.AUTO, Tr.t("ui.options.never") to WrapMode.NEVER), "wrap") { wrap = it; Settings.setChargeWrap(it) }
                ChoiceRow(Tr.t("ui.options.suffering"), Tr.t("ui.options.suffering.note", "rule" to ruleName("Mortal Suffering"), "faction" to Names.show(NameKind.FACTION, "Court", "Court")), suffering,
                    listOf(Tr.t("ui.options.ask") to SufferingMode.ASK, Tr.t("ui.options.suffering.sin") to SufferingMode.SIN, Tr.t("ui.options.suffering.blood") to SufferingMode.BLOOD), "suffering") { suffering = it; Settings.setSuffering(it) }
                SwitchRow(Tr.t("ui.options.confirm"), Tr.t("ui.options.confirm.note"), confirm) { confirm = it; Settings.setConfirmLeave(it) }
                if (device.passAndPlay) SwitchRow(Tr.t("ui.options.curtain"), Tr.t("ui.options.curtain.note"), noCurtain) { noCurtain = it; Settings.setSkipCurtain(it) }
            }
            "view" -> {
                SideColorRow()
                AvatarRow { picking = true }
                ChoiceRow(Tr.t("ui.options.follow"), Tr.t("ui.options.follow.note"), followShotPick,
                    listOf(Tr.t("ui.options.always") to 2, Tr.t("ui.options.follow.eye") to 1, Tr.t("ui.options.off") to 0), "follow") { followShotPick = it; Settings.setFollowShot(it) }
                ChoiceRow(Tr.t("ui.options.seeThrough"), Tr.t("ui.options.seeThrough.note"), seeThroughPick,
                    listOf(Tr.t("ui.options.seeThrough.on") to 1, Tr.t("ui.options.off") to 0), "seeThrough") { seeThroughPick = it; Settings.setSeeThrough(it) }
                SwitchRow(Tr.t("ui.options.terrainByHeight"), Tr.t("ui.options.terrainByHeight.note"), terrainByHeight) { terrainByHeight = it; Settings.setTerrainByHeight(it) }
                SwitchRow(Tr.t("ui.options.camera"), Tr.t("ui.options.camera.note"), follow) { follow = it; Settings.setCameraFollow(it) }
                SwitchRow(Tr.t("ui.options.cover"), Tr.t("ui.options.cover.note"), showCover) { showCover = it; Settings.setShowCover(it) }
                SwitchRow(Tr.t("ui.options.auras"), Tr.t("ui.options.auras.note"), showAllAuras) { showAllAuras = it; Settings.setShowAllAuras(it) }
                ChoiceRow(Tr.t("ui.options.icons"), Tr.t("ui.options.icons.note"), effectIconsPick,
                    listOf(Tr.t("ui.options.icons.all") to 0, Tr.t("ui.options.icons.mine") to 1, Tr.t("ui.options.off") to 2), "icons") { effectIconsPick = it; Settings.setEffectIcons(it) }
                SwitchRow(Tr.t("ui.options.pips"), Tr.t("ui.options.pips.note"), pips) { pips = it; Settings.setMarkerPips(it) }
            }
            "pace" -> {
                ChoiceRow(Tr.t("ui.options.speed"), Tr.t("ui.options.speed.note"), pace,
                    listOf(Tr.t("ui.options.speed.normal") to 1.0, Tr.t("ui.options.speed.fast") to 0.5, Tr.t("ui.options.speed.none") to 0.0), "speed") { pace = it; Settings.setPace(it) }
                SwitchRow(Tr.t("ui.options.dice"), Tr.t("ui.options.dice.note"), diceRoll) { diceRoll = it; Settings.setDiceAnimation(it) }
                ChoiceRow(Tr.t("ui.options.pause"), Tr.t("ui.options.pause.note"), endPause,
                    listOf(Tr.t("ui.options.off") to 0, "${Tr.num(0.5)} s" to 500, "1 s" to 1000, "2 s" to 2000), "pause") { endPause = it; Settings.setEndPause(it) }
                val volumes = listOf(Tr.t("ui.options.off") to 0, Tr.t("ui.options.sound.low") to 1, Tr.t("ui.options.sound.medium") to 2, Tr.t("ui.options.sound.high") to 3)
                ChoiceRow(Tr.t("ui.options.sound.units"), Tr.t("ui.options.sound.units.note"), unitSound, volumes, "unitSound") { unitSound = it; Settings.setUnitSound(it); Sounds.unit("slash") }
                ChoiceRow(Tr.t("ui.options.sound.ui"), Tr.t("ui.options.sound.ui.note"), uiSound, volumes, "uiSound") { uiSound = it; Settings.setUiSound(it); Sounds.ui(UiSound.CONFIRM) }
            }
            "display" -> {
                SwitchRow(Tr.t("ui.options.awake"), Tr.t("ui.options.awake.note"), awake) { awake = it; Settings.setKeepAwake(it) }
                SwitchRow(Tr.t("ui.options.saver"), Tr.t("ui.options.saver.note"), saver) { saver = it; Settings.setBatterySaver(it) }
                SwitchRow(Tr.t("ui.options.immersive"), Tr.t("ui.options.immersive.note"), immersive) { immersive = it; Settings.setImmersive(it) }
                SwitchRow(Tr.t("ui.options.landscape"), Tr.t("ui.options.landscape.note"), landscape) { landscape = it; Settings.setLandscape(it) }
            }
            "defaults" -> {
                ChoiceRow(Tr.t("ui.setup.style"), "", style, STYLES.map { styleName(it) to it }, "style") { style = it; Settings.setStyle(it) }
                ChoiceRow(Tr.t("ui.ducatsPer"), "", ducats, tc.engine.roster.Format.entries.map { it.label to it.key }, "ducats") { ducats = it; Settings.setDucats(it) }
                ChoiceRow(Tr.t("ui.options.simGames"), "", games, listOf(100, 300, 1000).map { "$it" to it }, "games") { games = it; Settings.setSimGames(it) }
            }
            "saved" -> {
                Text(Tr.n("ui.options.saved.warbands", warbands) + ", " + Tr.n("ui.options.saved.presets", presets) + ".", color = P.bone, fontSize = 13.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TacticalButton(Tr.t("ui.options.clear.warbands"), { confirmClear = "warbands" }, Modifier.weight(1f), color = P.crimson, filled = false, enabled = warbands > 0)
                    TacticalButton(Tr.t("ui.options.clear.presets"), { confirmClear = "presets" }, Modifier.weight(1f), color = P.crimson, filled = false, enabled = presets > 0)
                }
                TacticalButton(Tr.t("ui.options.reset"), {
                    Settings.resetAllIn(device.prefs("options"))
                    language = Settings.language; pace = Settings.pace; endPause = Settings.endPauseMs; followShotPick = Settings.followShot; seeThroughPick = Settings.seeThrough; terrainByHeight = Settings.terrainByHeight; ask = Settings.askBlessing; wrap = Settings.chargeWrap; confirm = Settings.confirmLeave; noCurtain = Settings.skipCurtain; bloodAsk = Settings.askBloodOnTests; evadeAsk = Settings.askEvade; frenzyAsk = Settings.askBloodFrenzy; timingsShow = Settings.showTimings; analysisShow = Settings.mapAnalysis; diceToolsShow = Settings.diceTools; diceRoll = Settings.diceAnimation; unitSound = Settings.unitSound; uiSound = Settings.uiSound; suffering = Settings.suffering; showCover = Settings.showCover; follow = Settings.cameraFollow; pips = Settings.markerPips; effectIconsPick = Settings.effectIcons
                    awake = Settings.keepAwake; saver = Settings.batterySaver; immersive = Settings.immersive; landscape = Settings.landscape
                    style = Settings.style; ducats = Settings.ducats; games = Settings.simGames
                }, Modifier.fillMaxWidth(), filled = false)
            }
            "developer" -> {
                SwitchRow(Tr.t("ui.options.timings"), Tr.t("ui.options.timings.note"), timingsShow) { timingsShow = it; Settings.setShowTimings(it) }
                SwitchRow(Tr.t("ui.options.mapAnalysis"), Tr.t("ui.options.mapAnalysis.note"), analysisShow) { analysisShow = it; Settings.setMapAnalysis(it) }
                SwitchRow(Tr.t("ui.options.diceTools"), Tr.t("ui.options.diceTools.note"), diceToolsShow) { diceToolsShow = it; Settings.setDiceTools(it) }
            }
            "about" -> {
                Text("Trench Crusade 2D Alpha", color = P.bone, fontWeight = FontWeight.Bold)
                Text(Tr.t("ui.options.about.text"), color = P.ash, fontSize = 12.sp)
                Text(Tr.t("ui.options.about.sounds"), color = P.ash, fontSize = 12.sp)
                Text(Tr.t("ui.options.version", "v" to device.version), color = P.ash, fontSize = 12.sp)
                // APP-121: the last crash or stopped game, to copy into a report
                var crash by remember { mutableStateOf(device.crash()) }
                crash?.let { text ->
                    Text(Tr.t("ui.options.crash"), color = P.bone, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Text(text.lineSequence().take(4).joinToString("\n"), color = P.ash, fontSize = 11.sp, maxLines = 4)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TacticalButton(Tr.t("ui.options.crash.copy"), { device.copy(text) }, Modifier.weight(1f), filled = false)
                        TacticalButton(Tr.t("ui.options.crash.clear"), { device.clearCrash(); crash = null }, Modifier.weight(1f), color = P.crimson, filled = false)
                    }
                }
            }
        }
    }

    /** The open group's rows, in a pane that scrolls inside itself when the group is taller than it (decision 1); the page never scrolls. */
    @Composable fun pane(id: String, modifier: Modifier) {
        Column(modifier.verticalScroll(rememberScrollState()).testTag("options.rows").padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { key(id) { rows(id) } }
    }

    // APP-125 (docs/plans/2026-12-18-app-122-menus-without-scrolling.md): landscape in two panes, the group names on the left and the open
    // group's rows on the right; portrait keeps the folding groups, one open at a time, its rows filling the height left. Below
    // [fitsWithoutScroll] the page scrolls as a fallback.
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = lobbyIsWide(maxWidth, maxHeight)
        val scroll = !fitsWithoutScroll(maxWidth, maxHeight)
        val w = maxWidth
        ScreenFrame(Tr.t("ui.menu.options"), onBack) {
            val body = if (scroll) Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).height(if (wide) 312.dp else 560.dp) else Modifier.weight(1f).fillMaxWidth()
            Box(body) {
                if (wide) Row(Modifier.fillMaxSize().padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.width((w * 0.28f).coerceIn(180.dp, 260.dp)).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        // the tabs share the height, at most 48 dp each, so all nine fit a 360 dp tall screen
                        groups.forEach { (id, title) -> GroupHeader(id, title, tab = true, modifier = Modifier.weight(1f, fill = false).heightIn(max = 48.dp).fillMaxHeight()) }
                    }
                    pane(OptionGroups.current ?: OptionGroups.FIRST, Modifier.weight(1f).fillMaxHeight().panel(false))
                } else Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    groups.forEach { (id, title) ->
                        GroupHeader(id, title, tab = false, modifier = Modifier.height(44.dp))
                        if (OptionGroups.isOpen(id)) pane(id, Modifier.weight(1f).fillMaxWidth().panel(false))
                    }
                }
            }
        }
    }

    confirmClear?.let { what ->
        AlertDialog(
            onDismissRequest = { confirmClear = null },
            title = { Text(Tr.t(if (what == "warbands") "ui.options.clear.warbandsTitle" else "ui.options.clear.presetsTitle")) },
            text = { Text(if (what == "warbands") Tr.t("ui.options.clear.warbandsText", "n" to warbands) else Tr.t("ui.options.clear.presetsText", "n" to presets)) },
            confirmButton = {
                TextButton(onClick = {
                    if (what == "warbands") { RosterStore.all(device).forEach { RosterStore.delete(device, it.name) }; warbands = RosterStore.all(device).size }
                    else { PresetStore.all(device).forEach { PresetStore.delete(device, it.key) }; presets = PresetStore.all(device).size }
                    confirmClear = null
                }) { Text(Tr.t("ui.delete")) }
            },
            dismissButton = { TextButton(onClick = { confirmClear = null }) { Text(Tr.t("ui.cancel")) } },
        )
    }
}
