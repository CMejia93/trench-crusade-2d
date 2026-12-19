package tc.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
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
 * The player picks the format; the player picks the match format; the scenario, a table built for it, both warbands and the edge are rolled by
 * [QuickMatch]. A briefing shows the roll with ▶ Start and ↻ Reroll. The player deploys by hand, with ⚡ Deploy rest as in any match.
 * [again]: the player came from "Quick match again" at Game Over, so a new match in the same format is rolled at once.
 */
@Composable
fun QuickMatchScreen(onBack: () -> Unit, onOpenBuilder: () -> Unit, again: Boolean, onStart: (InteractiveSession) -> Unit) {
    val data = Holder.data
    val ctx = LocalContext.current
    val pool = remember { RosterStore.pool(ctx) }
    val sizes = remember(pool) { Format.entries.associate { it.key to QuickMatch.eligible(data, pool, it).size } }
    var ducats by remember { mutableStateOf(Settings.quickDucats.takeIf { (sizes[it] ?: 0) >= 2 } ?: sizes.entries.firstOrNull { it.value >= 2 }?.key ?: Settings.quickDucats) }
    val format = Format.byKey(ducats) ?: Format.F700
    fun roll(): QuickMatchSetup? = QuickMatch.roll(data, pool, format, kotlin.random.Random(System.nanoTime()))
    var match by remember { mutableStateOf(if (again && (sizes[ducats] ?: 0) >= 2) roll() else null) }

    fun start(m: QuickMatchSetup) {
        Holder.lastWasQuick = true
        onStart(Settings.applyTo(InteractiveSession(data, tc.engine.roster.Rosters.warband(data, m.mine, "You"), tc.engine.roster.Rosters.warband(data, m.theirs, "AI"), m.play, m.seed, m.humanSide, Settings.style, manualDeploy = true, blessingPrompts = true)))
    }
    val canRoll = (sizes[ducats] ?: 0) >= 2
    val pickFormat = { k: Int -> ducats = k; Settings.setQuickDucats(k); match = null }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = lobbyIsWide(maxWidth, maxHeight)
        val scroll = !fitsWithoutScroll(maxWidth, maxHeight)
        ScreenFrame(Tr.t("ui.menu.quick"), onBack, centerTitle = true) {
            val body = if (scroll) Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).height(if (wide) 312.dp else 592.dp) else Modifier.weight(1f).fillMaxWidth()
            Box(body) {
                if (wide) Row(Modifier.fillMaxSize().padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.weight(0.3f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        QuickSetup(sizes, ducats, pickFormat, onOpenBuilder) {
                            // APP-147 (Christian, 2026-12-19): ↻ Reroll and ▶ Start stacked under the Format drop-down
                            QuickButtons(canRoll, match, { match = roll() }, { match?.let { start(it) } }, Modifier.fillMaxWidth())
                        }
                    }
                    Briefing(match, canRoll, ducats, sizes, { match = roll() }, onOpenBuilder, true, Modifier.weight(0.7f).fillMaxHeight())
                } else Column(Modifier.fillMaxSize()) {
                    Column(Modifier.weight(1f).fillMaxWidth().padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        QuickSetup(sizes, ducats, pickFormat, onOpenBuilder)
                        Briefing(match, canRoll, ducats, sizes, { match = roll() }, onOpenBuilder, false, Modifier.weight(1f).fillMaxWidth())
                    }
                    Row(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        QuickButtons(canRoll, match, { match = roll() }, { match?.let { start(it) } }, Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

/** ↻ Reroll (a first roll when nothing is rolled yet) and ▶ Start (off until a match is rolled). [each] sizes both buttons. */
@Composable
private fun QuickButtons(canRoll: Boolean, m: QuickMatchSetup?, onReroll: () -> Unit, onStart: () -> Unit, each: Modifier) {
    TacticalButton(Tr.t("ui.quick.reroll"), onReroll, each, filled = false, enabled = canRoll)
    TacticalButton(Tr.t("ui.quick.start"), onStart, each, enabled = m != null)
}

/** The Format drop-down, [under] it (landscape: ↻ Reroll and ▶ Start, APP-147) (a format with fewer than two lists is greyed, its reason the count), the about text, and the Builder button when a format lacks lists. */
@Composable
private fun ColumnScope.QuickSetup(sizes: Map<Int, Int>, ducats: Int, onPick: (Int) -> Unit, onOpenBuilder: () -> Unit, under: @Composable () -> Unit = {}) {
    val current = Format.byKey(ducats) ?: Format.F700
    ChoiceBox(
        Tr.t("ui.ducatsPer"), current.label,
        Format.entries.map { f ->
            val have = sizes[f.key] ?: 0
            Choice(f.key, f.label, enabled = have >= 2, reason = Tr.t("ui.quick.needs", "format" to f.label, "have" to have), selected = f.key == ducats)
        },
        onPick, Modifier.fillMaxWidth(),
    )
    under()
    FitText(Tr.t("ui.quick.about"), maxSp = 13.sp, minSp = 10.sp, maxLines = 4, color = P.ash)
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
    val text: @Composable ColumnScope.() -> Unit = {
        if (m != null) {
            FitText(shownName(m.scenario.name), maxSp = 17.sp, minSp = 12.sp, maxLines = 2, color = P.gold, fontWeight = FontWeight.Bold)
            FitText((if (m.scenario.id in m.map.madeFor) "★ " else "") + shownName(m.map.name), maxSp = 14.sp, minSp = 11.sp, maxLines = 2, color = P.bone, fontWeight = FontWeight.Bold)
            FitText("${Tr.t("ui.setup.you")}: ${m.mine.name.removePrefix(tc.engine.roster.Templates.PREFIX)} (${factionName(factionOf(data, m.mine))})", maxSp = 14.sp, minSp = 11.sp, maxLines = 2, color = P.blue, fontWeight = FontWeight.Bold)
            FitText("${Tr.t("ui.setup.ai")}: ${m.theirs.name.removePrefix(tc.engine.roster.Templates.PREFIX)} (${factionName(factionOf(data, m.theirs))})", maxSp = 14.sp, minSp = 11.sp, maxLines = 2, color = P.crimson, fontWeight = FontWeight.Bold)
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
