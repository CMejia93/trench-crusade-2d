package tc.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tc.engine.roster.Format
import tc.engine.roster.Roster
import tc.engine.i18n.Tr
import tc.engine.play.InteractiveSession
import tc.engine.play.QuickMatch
import tc.engine.play.QuickMatchSetup
import tc.engine.sim.Maps
import tc.engine.sim.Warband

/**
 * Quick match (APP-14, APP-124 for the layout): no scrolling at 640 x 360 dp or larger (a page scroll is the fallback below that); the format is a
 * drop-down, the table fills the space left, and ↻ Reroll and ▶ Start are always on screen (stacked under Format in landscape since APP-147,
 * a bottom bar in portrait). The title is centred (APP-147, as Skirmish).
 * The player picks the format; the scenario, a table built for it, both warbands and the edge are rolled by [QuickMatch]. APP-114: the screen
 * opens with a match already rolled (and a new one at once when the format changes); a tap on a warband's line shows its lineup; "Keep my
 * warband" makes ↻ Reroll keep it and roll the rest; ✎ Customise writes the roll into the Skirmish setup and calls [onCustomise].
 * A briefing shows the roll with ▶ Start and ↻ Reroll. The player deploys by hand, with ⚡ Deploy rest as in any match.
 */
@Composable
fun QuickMatchScreen(onBack: () -> Unit, onOpenBuilder: () -> Unit, onCustomise: () -> Unit, onStart: (InteractiveSession) -> Unit) {
    val data = Holder.data
    val ctx = LocalContext.current
    val pool = remember { RosterStore.pool(ctx) }
    val sizes = remember(pool) { Format.entries.associate { it.key to QuickMatch.eligible(data, pool, it).size } }
    var ducats by remember { mutableStateOf(Settings.quickDucats.takeIf { (sizes[it] ?: 0) >= 2 } ?: sizes.entries.firstOrNull { it.value >= 2 }?.key ?: Settings.quickDucats) }
    val format = Format.byKey(ducats) ?: Format.F700
    fun rollIn(f: Format, keepMine: Roster?): QuickMatchSetup? = QuickMatch.roll(data, pool, f, kotlin.random.Random(System.nanoTime()), keepMine)
    var match by remember { mutableStateOf(if ((sizes[ducats] ?: 0) >= 2) rollIn(format, null) else null) }
    var keep by remember { mutableStateOf(false) }
    fun roll(): QuickMatchSetup? = rollIn(format, if (keep) match?.mine else null)

    fun start(m: QuickMatchSetup) {
        Holder.lastWasQuick = true
        onStart(Settings.applyTo(InteractiveSession(data, tc.engine.roster.Rosters.warband(data, m.mine, "You"), tc.engine.roster.Rosters.warband(data, m.theirs, "AI"), m.play, m.seed, m.humanSide, Settings.style, manualDeploy = true, blessingPrompts = true)))
    }
    val canRoll = (sizes[ducats] ?: 0) >= 2
    val pickFormat = { k: Int ->
        ducats = k; Settings.setQuickDucats(k)
        match = Format.byKey(k)?.takeIf { (sizes[k] ?: 0) >= 2 }?.let { rollIn(it, if (keep) match?.mine else null) }
    }
    /** APP-114: the roll becomes the Skirmish setup (scenario, table, format, edge, both warbands, the AI style), remembered, and that screen opens. */
    fun customise(m: QuickMatchSetup) {
        Holder.setupScenario = m.scenario; Holder.setupMapId = m.map.id.takeIf { it != m.scenario.mapId }; Holder.setupDucats = ducats
        Holder.setupEdge = if (m.humanSide == 0) Edge.LEFT else Edge.RIGHT; Holder.setupStyle = Settings.style
        Holder.setupMine = m.mine.name; Holder.setupTheirs = m.theirs.name; Holder.setupTheirFaction = null
        Settings.saveSetup(SetupPick.ofHolder())
        onCustomise()
    }
    val buttons: @Composable (Boolean) -> Unit = { w -> QuickButtons(w, canRoll, match, { match = roll() }, { match?.let { customise(it) } }, { match?.let { start(it) } }) }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = lobbyIsWide(maxWidth, maxHeight)
        val tall = maxHeight >= 700.dp
        val scroll = !fitsWithoutScroll(maxWidth, maxHeight)
        ScreenFrame(Tr.t("ui.menu.quick"), onBack, centerTitle = true) {
            val body = if (scroll) Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).height(if (wide) 312.dp else 592.dp) else Modifier.weight(1f).fillMaxWidth()
            Box(body) {
                if (wide) Row(Modifier.fillMaxSize().padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.weight(0.3f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        QuickSetup(sizes, ducats, pickFormat, keep, { keep = it }, onOpenBuilder) {
                            // APP-147 (Christian, 2026-12-19): the buttons under the Format drop-down and the Keep my warband row (APP-114, APP-151)
                            buttons(true)
                        }
                    }
                    Briefing(match, canRoll, ducats, sizes, { match = roll() }, onOpenBuilder, true, Modifier.weight(0.7f).fillMaxHeight())
                } else Column(Modifier.fillMaxSize()) {
                    Column(Modifier.weight(1f).fillMaxWidth().padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        QuickSetup(sizes, ducats, pickFormat, keep, { keep = it }, onOpenBuilder, showAbout = tall)  // APP-114: the hint gives way on a short portrait screen
                        Briefing(match, canRoll, ducats, sizes, { match = roll() }, onOpenBuilder, false, Modifier.weight(1f).fillMaxWidth())
                    }
                    Box(Modifier.fillMaxWidth().padding(8.dp)) { buttons(false) }
                }
            }
        }
    }
}

/**
 * ↻ Reroll (a first roll when nothing is rolled yet), ✎ Customise and ▶ Start (both off until a match is rolled). APP-151: [stacked] (landscape):
 * Reroll and Customise side by side, Start the full width under them; else (portrait's bottom bar) a third of the width each.
 */
@Composable
private fun QuickButtons(stacked: Boolean, canRoll: Boolean, m: QuickMatchSetup?, onReroll: () -> Unit, onCustomise: () -> Unit, onStart: () -> Unit) {
    if (stacked) Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TacticalButton(Tr.t("ui.quick.reroll"), onReroll, Modifier.weight(1f), filled = false, enabled = canRoll)
            TacticalButton(Tr.t("ui.quick.customise"), onCustomise, Modifier.weight(1f), filled = false, enabled = m != null)
        }
        TacticalButton(Tr.t("ui.quick.start"), onStart, Modifier.fillMaxWidth(), enabled = m != null)
    } else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TacticalButton(Tr.t("ui.quick.reroll"), onReroll, Modifier.weight(1f), filled = false, enabled = canRoll)
        TacticalButton(Tr.t("ui.quick.customise"), onCustomise, Modifier.weight(1f), filled = false, enabled = m != null)
        TacticalButton(Tr.t("ui.quick.start"), onStart, Modifier.weight(1f), enabled = m != null)
    }
}

/** The Format drop-down ([showAbout] false drops the about text), the "Keep my warband" row (APP-114), [under] it (landscape: the buttons, APP-147) (a format with fewer than two lists is greyed, its reason the count), the about text, and the Builder button when a format lacks lists. */
@Composable
private fun ColumnScope.QuickSetup(
    sizes: Map<Int, Int>, ducats: Int, onPick: (Int) -> Unit, keep: Boolean, onKeep: (Boolean) -> Unit, onOpenBuilder: () -> Unit, showAbout: Boolean = true, under: @Composable () -> Unit = {},
) {
    val current = Format.byKey(ducats) ?: Format.F700
    ChoiceBox(
        Tr.t("ui.ducatsPer"), current.label,
        Format.entries.map { f ->
            val have = sizes[f.key] ?: 0
            Choice(f.key, f.label, enabled = have >= 2, reason = Tr.t("ui.quick.needs", "format" to f.label, "have" to have), selected = f.key == ducats)
        },
        onPick, Modifier.fillMaxWidth(),
    )
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        FitText(Tr.t("ui.quick.keep"), Modifier.weight(1f), maxSp = 14.sp, minSp = 11.sp, maxLines = 2, color = P.bone)
        Spacer(Modifier.width(8.dp))
        Switch(checked = keep, onCheckedChange = onKeep, modifier = Modifier.testTag("quick.keep"))
    }
    under()
    if (showAbout) FitText(Tr.t("ui.quick.about"), maxSp = 12.sp, minSp = 10.sp, maxLines = 3, color = P.ash)
    if (Format.entries.any { (sizes[it.key] ?: 0) < 2 }) {
        TacticalButton(Tr.t("ui.setup.builder"), onOpenBuilder, Modifier.fillMaxWidth(), filled = false)
    }
}

/**
 * The briefing panel: the table filling the room left with ⓘ for its scene text, then the rolled match (scenario, table, both warbands, the edge)
 * as one-line [FitText]s, beside the table in landscape ([side]) and under it in portrait. Nothing rolled: the table's place holds a prompt (the
 * "needs" note and the Builder button when the format lacks lists, else a Roll button), never an empty panel.
 */
@Composable
private fun Briefing(
    m: QuickMatchSetup?, canRoll: Boolean, ducats: Int, sizes: Map<Int, Int>, onRoll: () -> Unit, onOpenBuilder: () -> Unit, side: Boolean, modifier: Modifier,
) {
    val data = Holder.data
    var lineup by remember { mutableStateOf<Roster?>(null) }
    var deeds by remember { mutableStateOf(false) }
    if (deeds && m != null) DeedsDialog(m.scenario, emptyList(), null) { deeds = false }   // APP-126
    lineup?.let { r ->
        AlertDialog(
            onDismissRequest = { lineup = null },
            title = { Text("${r.name.removePrefix(tc.engine.roster.Templates.PREFIX)} (${factionName(factionOf(data, r))})") },
            text = { Column(Modifier.verticalScroll(rememberScrollState())) { Text(lineupOf(data, r)) } },
            confirmButton = { TextButton(onClick = { lineup = null }) { Text(Tr.t("ui.close")) } },
        )
    }
    val text: @Composable ColumnScope.() -> Unit = {
        if (m != null) {
            FitText(shownName(m.scenario.name), maxSp = 17.sp, minSp = 12.sp, maxLines = 2, color = P.gold, fontWeight = FontWeight.Bold)
            // APP-126: the Glorious Deeds of this scenario, one line under its name
            FitText(Tr.t(if (m.scenario.deedVp.size + m.scenario.unscoredDeeds.size > 0) "ui.deeds.link" else "ui.deeds.linkNone", "n" to (m.scenario.deedVp.size + m.scenario.unscoredDeeds.size)),
                Modifier.testTag("quick.deeds").clickable(role = Role.Button) { deeds = true }, maxSp = 12.sp, minSp = 10.sp, maxLines = 1, color = P.gold, fontWeight = FontWeight.Bold)
            FitText((if (m.scenario.id in m.map.madeFor) "★ " else "") + shownName(m.map.name), maxSp = 14.sp, minSp = 11.sp, maxLines = 2, color = P.bone, fontWeight = FontWeight.Bold)
            FitText("${Tr.t("ui.setup.you")}: ${m.mine.name.removePrefix(tc.engine.roster.Templates.PREFIX)} (${factionName(factionOf(data, m.mine))})", Modifier.clickable(role = Role.Button) { lineup = m.mine }.testTag("quick.mine"), maxSp = 14.sp, minSp = 11.sp, maxLines = 2, color = SideColors.mine, fontWeight = FontWeight.Bold)
            FitText("${Tr.t("ui.setup.ai")}: ${m.theirs.name.removePrefix(tc.engine.roster.Templates.PREFIX)} (${factionName(factionOf(data, m.theirs))})", Modifier.clickable(role = Role.Button) { lineup = m.theirs }.testTag("quick.theirs"), maxSp = 14.sp, minSp = 11.sp, maxLines = 2, color = SideColors.theirs, fontWeight = FontWeight.Bold)
            FitText(Tr.t(if (m.humanSide == 0) "ui.quick.left" else "ui.quick.right", "style" to styleName(Settings.style)), maxSp = 12.sp, minSp = 10.sp, maxLines = 3, color = P.ash)
        }
    }
    val pic: @Composable (Modifier) -> Unit = { mod ->
        if (m != null) QuickMap(m, mod)
        else Column(mod.testTag("quick.empty"), verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally) {
            if (canRoll) TacticalButton(Tr.t("ui.quick.roll"), onRoll)
            else {
                val f = Format.byKey(ducats) ?: Format.F700
                FitText(Tr.t("ui.quick.needs", "format" to f.label, "have" to (sizes[f.key] ?: 0)) + " " + Tr.t("ui.quick.build"), maxSp = 13.sp, minSp = 10.sp, maxLines = 4, color = P.ash, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                TacticalButton(Tr.t("ui.setup.builder"), onOpenBuilder, filled = false)
            }
        }
    }
    if (side) Row(modifier.panel(true).padding(10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        pic(Modifier.weight(1.2f).fillMaxHeight())
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically), content = text)
    } else Column(modifier.panel(true).padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        pic(Modifier.weight(1f).fillMaxWidth())
        text()
    }
}

/** The rolled table as large as [modifier] allows, with ⓘ for the table's scene text when it has one. */
@Composable
private fun QuickMap(m: QuickMatchSetup, modifier: Modifier) {
    var about by remember { mutableStateOf(false) }
    if (about) AlertDialog(
        onDismissRequest = { about = false },
        title = { Text(shownName(m.map.name)) },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) { Text(m.map.scene) } },
        confirmButton = { TextButton(onClick = { about = false }) { Text(Tr.t("ui.close")) } },
    )
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val b = remember(m.map) { Maps.board(m.map) }
        Box(Modifier.heightIn(max = maxHeight).widthIn(max = maxWidth).aspectRatio(b.width.toFloat() / b.height, matchHeightConstraintsFirst = true).testTag("quick.map")) {
            MapPreview(m.map, m.scenario, false, Modifier.fillMaxSize())
            if (m.map.scene.isNotEmpty()) {
                val desc = Tr.t("ui.setup.aboutTitle")
                Box(
                    Modifier.align(Alignment.TopEnd).size(44.dp).clickable(role = Role.Button) { about = true }.semantics { contentDescription = desc },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.size(28.dp).clip(CircleShape).background(P.bg.copy(alpha = 0.75f)), contentAlignment = Alignment.Center) {
                        Text("ⓘ", color = P.gold, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
