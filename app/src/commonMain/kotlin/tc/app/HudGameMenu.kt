package tc.app

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tc.engine.i18n.Tr
import tc.engine.play.ViewState

/**
 * APP-140 (docs/plans/2026-12-18-app-130-dice-colours-and-hud-panels.md): the pause screen the Menu button (☰, top left) opens over the whole match,
 * replacing the APP-91 left menu. The dark see-through layer takes every touch (the map cannot be turned or zoomed under it) and holds the game:
 * the caller sets `InteractiveSession.paused` while it is open. Buttons, large and centred: Resume, Options, Rules, Log (the structured log of APP-92 at full height,
 * with a way back), Restart and End match (one confirm dialog); APP-139 removed its "Game panel" button with the panel. System back is Resume,
 * or back from the log. Its own ✕ sits where the ☰ was, so the screen can be closed from the same place.
 */
@Composable
internal fun HudPauseScreen(
    s: tc.engine.play.GameDriver, view: ViewState, onResume: () -> Unit, onOptions: () -> Unit, onRules: () -> Unit, onEnd: () -> Unit, onRestart: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var ask by remember { mutableStateOf(false) }
    var showLog by remember { mutableStateOf(false) }
    var deeds by remember { mutableStateOf(false) }
    var keys by remember { mutableStateOf(false) }   // APP-119
    val keyboard = hasKeyboard()
    BackHandler { if (showLog) showLog = false else onResume() }
    Box(modifier.fillMaxSize().background(P.bg.copy(alpha = PAUSE_SCRIM))
        // the default (Main) pass: the buttons have had the touch before the layer takes it from the map beneath
        .pointerInput(Unit) { awaitEachGesture { awaitFirstDown().consume() } }) {
        if (showLog) Column(Modifier.fillMaxSize().padding(top = 44.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TacticalButton("←", { showLog = false }, Modifier.widthIn(min = 56.dp), filled = false)
                Text(Tr.t("ui.hud.menu.log").uppercase(), color = P.brass, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
            Box(Modifier.weight(1f).fillMaxWidth().padding(top = 6.dp)) { StructuredLog(s, view, Modifier.fillMaxSize()) }
        } else Column(Modifier.align(Alignment.Center).widthIn(max = 360.dp).fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(Tr.t("ui.hud.paused").uppercase(), color = P.brass, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 4.dp))
            TacticalButton(Tr.t("ui.hud.pause.resume"), onResume, Modifier.fillMaxWidth())
            TacticalButton(Tr.t("ui.menu.options"), onOptions, Modifier.fillMaxWidth(), filled = false)
            TacticalButton(Tr.t("ui.hud.pause.rules"), onRules, Modifier.fillMaxWidth(), filled = false)
            TacticalButton(Tr.t("ui.hud.menu.log"), { showLog = true }, Modifier.fillMaxWidth(), filled = false)
            TacticalButton(Tr.t("ui.deeds.menu"), { deeds = true }, Modifier.fillMaxWidth().testTag("pause.deeds"), filled = false)   // APP-126
            if (keyboard) TacticalButton(Tr.t("ui.keys.title"), { keys = true }, Modifier.fillMaxWidth().testTag("pause.keys"), filled = false)
            TacticalButton(Tr.t("ui.hud.pause.restart"), { ask = true }, Modifier.fillMaxWidth(), color = P.crimson, filled = false)
            TacticalButton(Tr.t("ui.hud.pause.end"), { ask = true }, Modifier.fillMaxWidth(), color = P.crimson, filled = false)
        }
        Box(Modifier.align(Alignment.TopStart).padding(6.dp)) { MapButton("✕", active = true, onClick = onResume) }
    }
    if (deeds) GameDeedsDialog(s) { deeds = false }
    if (keys) KeysDialog { keys = false }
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

/** How dark the pause screen's layer is (the map shows through); the plan asks for about 70%. */
internal const val PAUSE_SCRIM = 0.7f
