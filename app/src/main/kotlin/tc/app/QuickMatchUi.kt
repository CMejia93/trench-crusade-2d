package tc.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
 * Quick match (APP-14): the player picks the match format; the scenario, a table built for it, both warbands and the edge are rolled by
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

    BoxWithConstraints(Modifier.fillMaxSize().systemBarsPadding().displayCutoutPadding()) {
        val wide = lobbyIsWide(maxWidth, maxHeight)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onBack) { Text(Tr.t("ui.menu.back")) }
                Text(Tr.t("ui.menu.quick"), fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
            Text(Tr.t("ui.quick.about"), color = P.ash, fontSize = 13.sp)
            Label(Tr.t("ui.ducatsPer"))
            ChipRow(true) {
                Format.entries.forEach { f ->
                    val ok = (sizes[f.key] ?: 0) >= 2
                    LobbyChip(f.label, ducats == f.key, { ducats = f.key; Settings.setQuickDucats(f.key); match = null }, enabled = ok)
                }
            }
            Format.entries.filter { (sizes[it.key] ?: 0) < 2 }.takeIf { it.isNotEmpty() }?.let { off ->
                Text(off.joinToString(" ") { f -> Tr.t("ui.quick.needs", "format" to f.label, "have" to (sizes[f.key] ?: 0)) } + " " + Tr.t("ui.quick.build"), color = P.ash, fontSize = 12.sp)
                TacticalButton(Tr.t("ui.setup.builder"), onOpenBuilder, filled = false)
            }
            val m = match
            if (m == null) TacticalButton(Tr.t("ui.quick.roll"), { match = roll() }, Modifier.fillMaxWidth(), enabled = (sizes[ducats] ?: 0) >= 2)
            else Briefing(m, wide, onReroll = { match = roll() }) {
                Holder.lastWasQuick = true
                onStart(Settings.applyTo(InteractiveSession(data, tc.engine.roster.Rosters.warband(data, m.mine, "You"), tc.engine.roster.Rosters.warband(data, m.theirs, "AI"), m.play, m.seed, m.humanSide, Settings.style, manualDeploy = true, blessingPrompts = true)))
            }
        }
    }
}

/** The rolled match: scenario, table picture, both warbands and the edge, with ▶ Start and ↻ Reroll. */
@Composable
private fun Briefing(m: QuickMatchSetup, wide: Boolean, onReroll: () -> Unit, onStart: () -> Unit) {
    val data = Holder.data
    val board = remember(m.map) { Maps.board(m.map) }
    val text: @Composable ColumnScope.() -> Unit = {
        Text(shownName(m.scenario.name), color = P.gold, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Text((if (m.scenario.id in m.map.madeFor) "★ " else "") + shownName(m.map.name), color = P.bone, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        if (m.map.scene.isNotEmpty()) Text(m.map.scene, color = P.ash, fontSize = 12.sp)
        Text("${Tr.t("ui.setup.you")}: ${m.mine.name.removePrefix(tc.engine.roster.Templates.PREFIX)} (${factionName(factionOf(data, m.mine))})", color = P.blue, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Text("${Tr.t("ui.setup.ai")}: ${m.theirs.name.removePrefix(tc.engine.roster.Templates.PREFIX)} (${factionName(factionOf(data, m.theirs))})", color = P.crimson, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Text(Tr.t(if (m.humanSide == 0) "ui.quick.left" else "ui.quick.right", "style" to styleName(Settings.style)), color = P.ash, fontSize = 12.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TacticalButton(Tr.t("ui.quick.reroll"), onReroll, filled = false)
            TacticalButton(Tr.t("ui.quick.start"), onStart)
        }
    }
    val pic: @Composable (Modifier) -> Unit = { mod -> MapPreview(m.map, m.scenario, false, mod.aspectRatio(board.width.toFloat() / board.height)) }
    Column(Modifier.fillMaxWidth().panel(true).padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (wide) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            pic(Modifier.weight(1f).heightIn(max = 220.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp), content = text)
        } else {
            pic(Modifier.fillMaxWidth())
            text()
        }
    }
}
