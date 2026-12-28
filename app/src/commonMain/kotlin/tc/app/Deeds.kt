package tc.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tc.engine.i18n.Tr
import tc.engine.play.GameDriver
import tc.engine.play.InteractiveSession
import tc.engine.sim.Scenario
import tc.engine.sim.ScenarioBrief
import tc.engine.sim.picksLines

/**
 * APP-126 (docs/plans/2026-12-18-scenarios-4-glorious-deeds-for-every-scenario.md): the Glorious Deeds table: Deed (bold, its book page under it),
 * how to complete it, and the VP. A deed the book has and the app cannot score is greyed ("not in this app"). With [done] (yours, then the AI's: deed to turn)
 * a ✓ line under a completed deed says who did it and when. A scenario without deeds shows its one line (Rulebook p.98). The table scrolls inside itself only, or not at all
 * where what holds it does ([scrolls]).
 */
@Composable
internal fun DeedsTable(scenario: Scenario, extra: List<String>, done: List<Map<String, Int>>?, modifier: Modifier = Modifier, scrolls: Boolean = true) {
    val rows = remember(scenario, extra, Settings.lang) { ScenarioBrief.deeds(scenario, extra) }
    val none = remember(scenario, Settings.lang) { ScenarioBrief.noDeedsLine(scenario) }
    Column(modifier.testTag("deeds.table").let { if (scrolls) it.verticalScroll(rememberScrollState()) else it }, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (rows.isEmpty()) Text(none ?: "", color = P.bone, fontSize = 13.sp)
        else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(Tr.t("ui.deeds.deed"), color = P.ash, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(110.dp))
                Text(Tr.t("ui.deeds.how"), color = P.ash, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text(Tr.t("ui.map.vp"), color = P.ash, fontSize = 11.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, modifier = Modifier.width(32.dp))
            }
            for (r in rows) {
                val text = if (r.scored) P.bone else P.muted
                Column(Modifier.testTag("deeds.row").fillMaxWidth().background(P.slate).padding(horizontal = 6.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(Modifier.width(110.dp)) {
                            Text(shownName(r.name), color = text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Text(r.source, color = P.ash, fontSize = 10.sp)
                        }
                        Text(if (r.scored) r.how else r.how + " (" + Tr.t("ui.deeds.unscored") + ")", color = text, fontSize = 12.sp, modifier = Modifier.weight(1f))
                        Text(if (r.scored) "${r.vp}" else "–", color = if (r.scored) P.gold else P.muted, fontSize = 13.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, modifier = Modifier.width(32.dp))
                    }
                    if (done != null) for ((i, side) in done.withIndex()) side[r.name]?.let { turn ->
                        Text(Tr.t("ui.deeds.done", "who" to Tr.t(if (i == 0) "ui.deeds.you" else if (LocalTwoPlayers.current) "ui.hud.filter.theirs" else "ui.deeds.ai"), "turn" to turn), color = P.moss, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

/** APP-126: the table in a dialog titled "Glorious Deeds · <scenario>". */
@Composable
internal fun DeedsDialog(scenario: Scenario, extra: List<String>, done: List<Map<String, Int>>?, secret: List<String> = emptyList(), onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        confirmButton = { TextButton(onClick = onClose) { Text(Tr.t("ui.close")) } },
        title = { Text(Tr.t("ui.deeds.title", "scenario" to shownName(scenario.name))) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SecretPicks(secret)
                DeedsTable(scenario, extra, done, Modifier.heightIn(max = 360.dp))
            }
        },
        containerColor = P.slate,
    )
}

/** SCENARIOS-22: what you picked in secret, and what the opponent has revealed; nothing without either. */
@Composable
private fun SecretPicks(secret: List<String>) {
    if (secret.isNotEmpty()) Column(Modifier.testTag("deeds.secret"), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(Tr.t("ui.deeds.secret"), color = P.ash, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        for (l in secret) Text(l, color = P.bone, fontSize = 13.sp)
    }
}

/** What [DeedsTable] shows for the match in play: the warbands' own deeds, the turns each was completed in (yours first), and the secret picks. */
private class MatchDeeds(s: GameDriver) {
    private val g = s.state
    val extra = (0..1).flatMap { ScenarioBrief.warbandDeeds(g, it) }.distinct()
    val done = listOf(g.deeds[s.humanSide].toMap(), g.deeds[1 - s.humanSide].toMap())
    val secret = g.picksLines(s.view.picks, s.view.picksTheirs)
}

/** APP-255: the same as a section of the warbands panel, which scrolls. */
@Composable
internal fun GameDeeds(s: GameDriver) {
    val d = MatchDeeds(s)
    SecretPicks(d.secret)
    DeedsTable(s.scenario, d.extra, d.done, scrolls = false)
}

/** APP-126: the table for the match in play, with the ✓ lines from the game's record of completed deeds (yours first). */
@Composable
internal fun GameDeedsDialog(s: GameDriver, onClose: () -> Unit) {
    val d = MatchDeeds(s)
    DeedsDialog(s.scenario, d.extra, d.done, d.secret, onClose)
}

/** APP-126: the "Glorious Deeds (n) ▸" link under a scenario; it opens the table. [n] is the number of deeds the scenario lists. */
@Composable
internal fun DeedsLink(scenario: Scenario, tag: String, modifier: Modifier = Modifier, onOpen: () -> Unit) {
    val n = remember(scenario) { scenario.deedVp.size + scenario.unscoredDeeds.size }
    Text(
        Tr.t(if (n > 0) "ui.deeds.link" else "ui.deeds.linkNone", "n" to n), color = P.gold, fontSize = 13.sp, fontWeight = FontWeight.Bold,
        modifier = modifier.testTag(tag).clickable(role = Role.Button, onClick = onOpen).heightIn(min = 48.dp).padding(vertical = 12.dp),
    )
}
