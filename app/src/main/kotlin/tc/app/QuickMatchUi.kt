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
import tc.engine.play.InteractiveSession
import tc.engine.play.QuickMatch
import tc.engine.play.QuickMatchSetup
import tc.engine.sim.Maps
import tc.engine.sim.Warband

/**
 * Quick match (APP-14): the player picks the game size; the scenario, a table built for it, both warbands and the edge are rolled by
 * [QuickMatch]. A briefing shows the roll with ▶ Start and ↻ Reroll. The player deploys by hand, with ⚡ Deploy rest as in any match.
 * [again]: the player came from "Quick match again" at Game Over, so a new match at the same size is rolled at once.
 */
@Composable
fun QuickMatchScreen(onBack: () -> Unit, onOpenBuilder: () -> Unit, again: Boolean, onStart: (InteractiveSession) -> Unit) {
    val data = Holder.data
    val ctx = LocalContext.current
    val pool = remember { RosterStore.pool(ctx) }
    val sizes = remember(pool) { DUCATS.associateWith { QuickMatch.eligible(data, pool, it).size } }
    var ducats by remember { mutableStateOf(Settings.quickDucats.takeIf { (sizes[it] ?: 0) >= 2 } ?: sizes.entries.firstOrNull { it.value >= 2 }?.key ?: Settings.quickDucats) }
    fun roll(): QuickMatchSetup? = QuickMatch.roll(data, pool, ducats, kotlin.random.Random(System.nanoTime()))
    var match by remember { mutableStateOf(if (again && (sizes[ducats] ?: 0) >= 2) roll() else null) }

    BoxWithConstraints(Modifier.fillMaxSize().systemBarsPadding().displayCutoutPadding()) {
        val wide = lobbyIsWide(maxWidth, maxHeight)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onBack) { Text("< Menu") }
                Text("Quick match", fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
            Text("Choose the size of the game. The scenario, the table, both warbands and your edge are rolled for you.", color = P.ash, fontSize = 13.sp)
            Label("Ducats per warband")
            ChipRow(true) {
                DUCATS.forEach { d ->
                    val ok = (sizes[d] ?: 0) >= 2
                    LobbyChip("$d ◈", ducats == d, { ducats = d; Settings.setQuickDucats(d); match = null }, enabled = ok)
                }
            }
            DUCATS.filter { (sizes[it] ?: 0) < 2 }.takeIf { it.isNotEmpty() }?.let { off ->
                Text(off.joinToString(" ") { d -> "%,d ◈ needs 2 legal warbands built for %,d: you have %d.".format(d, d, sizes[d] ?: 0) } + " Build one in the warband builder.", color = P.ash, fontSize = 12.sp)
                TacticalButton("✎ Warband builder", onOpenBuilder, filled = false)
            }
            val m = match
            if (m == null) TacticalButton("🎲  Roll the match", { match = roll() }, Modifier.fillMaxWidth(), enabled = (sizes[ducats] ?: 0) >= 2)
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
        Text(m.scenario.name, color = P.gold, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Text((if (m.scenario.id in m.map.madeFor) "★ " else "") + m.map.name, color = P.bone, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        if (m.map.scene.isNotEmpty()) Text(m.map.scene, color = P.ash, fontSize = 12.sp)
        Text("You: ${m.mine.name.removePrefix(tc.engine.roster.Templates.PREFIX)} (${factionName(factionOf(data, m.mine))})", color = P.blue, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Text("AI: ${m.theirs.name.removePrefix(tc.engine.roster.Templates.PREFIX)} (${factionName(factionOf(data, m.theirs))})", color = P.crimson, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Text("You play from the ${if (m.humanSide == 0) "left" else "right"} edge · AI style ${Settings.style.name} · you deploy your models (⚡ Deploy rest places the others)", color = P.ash, fontSize = 12.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TacticalButton("↻ Reroll", onReroll, filled = false)
            TacticalButton("▶  Start", onStart)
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
