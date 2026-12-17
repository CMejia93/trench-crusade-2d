package tc.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tc.engine.i18n.Tr
import tc.engine.play.ViewState

/**
 * APP-91 (docs/plans/2026-12-17-app-80-hud-corners-and-panels.md): the game menu the Menu button (☰, top left) opens as a left panel:
 * Options (the first screen's, over the match), End / Restart (a small dialog: end the match, restart it, or cancel back to it), the game
 * panel (Black Heart, Blessing set-aside and the other choices the action bar leaves out, APP-86) and the log under them.
 */
@Composable
internal fun HudGameMenu(view: ViewState, onOptions: () -> Unit, onPanel: () -> Unit, onEnd: () -> Unit, onRestart: () -> Unit, modifier: Modifier = Modifier) {
    var ask by remember { mutableStateOf(false) }
    Column(modifier.background(P.bg.copy(alpha = 0.97f)).border(1.dp, P.hair)) {
        Row(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TacticalButton(Tr.t("ui.menu.options"), onOptions, Modifier.weight(1f), filled = false)
            TacticalButton(Tr.t("ui.hud.menu.end"), { ask = true }, Modifier.weight(1f), color = P.crimson, filled = false)
        }
        TacticalButton(Tr.t("ui.hud.menu.panel"), onPanel, Modifier.fillMaxWidth().padding(horizontal = 8.dp), filled = false)
        Text(Tr.t("ui.hud.menu.log").uppercase(), color = P.brass, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 10.dp, top = 10.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(P.hair))
        Box(Modifier.weight(1f).fillMaxWidth()) { LogBody(view) }
    }
    if (ask) AlertDialog(
        onDismissRequest = { ask = false },
        title = { Text(Tr.t("ui.game.leave.title")) },
        text = { Text(Tr.t("ui.game.leave.text"), color = P.ash) },
        confirmButton = {
            Row {
                TextButton(onClick = { ask = false; onRestart() }) { Text(Tr.t("ui.game.leave.restart"), color = P.gold) }
                TextButton(onClick = { ask = false; onEnd() }) { Text(Tr.t("ui.game.leave.quit"), color = P.crimson) }
            }
        },
        dismissButton = { TextButton(onClick = { ask = false }) { Text(Tr.t("ui.game.leave.stay")) } },
        containerColor = P.slate,
    )
}
