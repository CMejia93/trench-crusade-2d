package tc.app

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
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
import tc.engine.play.Prompt
import tc.engine.play.ViewState

/**
 * APP-140 (docs/plans/2026-12-18-app-130-dice-colours-and-hud-panels.md): the pause screen the Menu button (☰, top left) opens over the whole match,
 * replacing the APP-91 left menu. The dark see-through layer takes every touch (the map cannot be turned or zoomed under it) and holds the game:
 * the caller sets `InteractiveSession.paused` while it is open. Buttons, large and centred: Resume, Options, Rules, Log (the structured log of APP-92 at full height,
 * with a way back), Save match (APP-211, where the match can be saved), Restart, Concede and End match, each with its own question (APP-210: Concede ends the match with its result, End match leaves it with none;
 * on a screen too low for one column the buttons stand in two under Resume); APP-139 removed its "Game panel" button with the panel. System back is Resume,
 * or back from the log. Its own ✕ is in its top right corner (APP-283), as on every full panel.
 */
@Composable
internal fun HudPauseScreen(
    s: tc.engine.play.GameDriver, view: ViewState, onResume: () -> Unit, onOptions: () -> Unit, onRules: () -> Unit, onEnd: () -> Unit, onRestart: () -> Unit, onConcede: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var ask by remember { mutableStateOf<PauseAsk?>(null) }
    var showLog by remember { mutableStateOf(false) }
    var deeds by remember { mutableStateOf(false) }
    var keys by remember { mutableStateOf(false) }   // APP-119
    val keyboard = hasKeyboard()
    val saver = LocalMatchSaver.current
    val online = LocalOnline.current != null   // APP-108: the match does not wait for this screen, and only a rematch starts it again
    BackHandler { if (showLog) showLog = false else onResume() }
    Box(modifier.fillMaxSize().testTag("hud-pause").background(P.bg.copy(alpha = PAUSE_SCRIM))
        // the default (Main) pass: the buttons have had the touch before the layer takes it from the map beneath
        .pointerInput(Unit) { awaitEachGesture { awaitFirstDown().consume() } }) {
        if (showLog) Column(Modifier.fillMaxSize().padding(top = 6.dp)) {
            Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = CLOSE_ROOM + 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TacticalButton("←", { showLog = false }, Modifier.widthIn(min = 56.dp), filled = false)
                Text(Tr.t("ui.hud.menu.log").uppercase(), color = P.brass, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
            Box(Modifier.weight(1f).fillMaxWidth().padding(top = 6.dp)) { StructuredLog(s, view, Modifier.fillMaxSize()) }
        } else BoxWithConstraints(Modifier.fillMaxSize()) {
            val columns = if (maxHeight < PAUSE_LOW) 2 else 1
            val over = s.prompt is Prompt.GameOver || s.prompt is Prompt.Failed
            val buttons = buildList<@Composable (Modifier) -> Unit> {
                add { TacticalButton(Tr.t("ui.menu.options"), onOptions, it, filled = false) }
                add { TacticalButton(Tr.t("ui.hud.pause.rules"), onRules, it, filled = false) }
                add { TacticalButton(Tr.t("ui.hud.menu.log"), { showLog = true }, it, filled = false) }
                add { TacticalButton(Tr.t("ui.deeds.menu"), { deeds = true }, it.testTag("pause.deeds"), filled = false) }   // APP-126
                if (keyboard) add { TacticalButton(Tr.t("ui.keys.title"), { keys = true }, it.testTag("pause.keys"), filled = false) }
                // APP-211
                if (saver != null) add { TacticalButton(Tr.t("ui.hud.pause.save"), { saver.save() }, it.testTag("pause.save"), filled = false, enabled = !over) }
                if (!online && Holder.campaignGame == null) add { TacticalButton(Tr.t("ui.hud.pause.restart"), { ask = PauseAsk.RESTART }, it, color = P.crimson, filled = false) }
                add { TacticalButton(Tr.t("ui.hud.pause.concede"), { ask = PauseAsk.CONCEDE }, it.testTag("pause.concede"), color = P.crimson, filled = false, enabled = !over) }
                add { TacticalButton(Tr.t("ui.hud.pause.end"), { ask = PauseAsk.END }, it, color = P.crimson, filled = false) }
            }
            // the title gives its room to the buttons when they need all of the height
            val rows = (buttons.size + columns - 1) / columns + 1
            val titled = maxHeight >= 56.dp * rows + 48.dp
            Column(Modifier.align(Alignment.Center).widthIn(max = if (columns == 2) 560.dp else 360.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (titled) Text(Tr.t(if (online) "ui.online.title" else "ui.hud.paused").uppercase(), color = P.brass, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 4.dp))
                TacticalButton(Tr.t("ui.hud.pause.resume"), onResume, Modifier.fillMaxWidth())
                for (row in buttons.chunked(columns)) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (b in row) b(Modifier.weight(1f))
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        Box(Modifier.align(Alignment.TopEnd).padding(9.dp)) { SmallButton("✕", "pause.close", Modifier.size(36.dp, 30.dp), Tr.t("ui.close"), active = true, up = 9.dp, down = 6.dp, side = 4.dp, onClick = onResume) }
    }
    if (deeds) GameDeedsDialog(s) { deeds = false }
    if (keys) KeysDialog { keys = false }
    ask?.let { a ->
        AlertDialog(
            onDismissRequest = { ask = null },
            title = { Text(Tr.t(a.title)) },
            text = { Text(Tr.t(if (online && a == PauseAsk.END) "ui.online.leave.text" else a.text), color = P.ash) },
            confirmButton = {
                TextButton(onClick = { ask = null; when (a) { PauseAsk.RESTART -> onRestart(); PauseAsk.CONCEDE -> onConcede(); PauseAsk.END -> onEnd() } }, modifier = Modifier.testTag("pause.confirm")) {
                    Text(Tr.t(a.yes), color = P.crimson)
                }
            },
            dismissButton = { TextButton(onClick = { ask = null }) { Text(Tr.t("ui.game.leave.stay")) } },
            containerColor = P.slate,
        )
    }
}

/** What the pause screen asks before it does it, by the keys of its texts. */
private enum class PauseAsk(val title: String, val text: String, val yes: String) {
    RESTART("ui.hud.pause.restart.title", "ui.game.leave.text", "ui.game.leave.restart"),
    CONCEDE("ui.hud.pause.concede.title", "ui.hud.pause.concede.text", "ui.hud.pause.concede"),
    END("ui.hud.pause.end.title", "ui.hud.pause.end.text", "ui.hud.pause.end"),
}

/** Below this height the pause screen's buttons stand in two columns. */
private val PAUSE_LOW = 480.dp

/** How dark the pause screen's layer is (the map shows through); the plan asks for about 70%. */
internal const val PAUSE_SCRIM = 0.7f
