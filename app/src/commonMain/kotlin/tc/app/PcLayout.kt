package tc.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tc.engine.i18n.Tr
import tc.engine.play.ViewState

/**
 * APP-119: the wide PC layout, above [MIN_WIDTH]: both forces in a panel at the left (a model opens its sheet in the list) and the roll history in
 * one at the right, with the match and its HUD between them.
 */
internal object PcLayout {
    val MIN_WIDTH = 1200.dp
    val RAIL = 260.dp
}

@Composable
internal fun PcRoster(view: ViewState, selected: Int?, onPick: (Int?) -> Unit, modifier: Modifier = Modifier, onEye: ((Int) -> Unit)? = null) {
    Box(modifier.background(P.iron).testTag("pc.roster")) { UnitsBody(view, selected, onPick, onEye) }
}

/** The bindings, as the Keys sheet lists them, group by group (its title, a UI text key): what to press and what it does (a UI text key). */
internal val KEY_ROWS = listOf(
    "ui.keys.group.table" to listOf(
        "W A S D" to "ui.keys.pan", "Q / E" to "ui.keys.turn", "+ / \u2212" to "ui.keys.zoom", "Home" to "ui.keys.reset", "0" to "ui.keys.fit", "X" to "ui.keys.view",
        "V" to "ui.keys.look", "T" to "ui.keys.tape", "PgUp / PgDn" to "ui.keys.level"),
    "ui.keys.group.actions" to listOf(
        "M" to "ui.keys.move", "R" to "ui.keys.retreat", "F" to "ui.keys.attack", "C" to "ui.keys.charge", "G" to "ui.keys.act", "Space" to "ui.keys.skip", "Enter" to "ui.keys.confirm",
        "Del" to "ui.keys.end", "Tab" to "ui.keys.next", "1-9" to "ui.keys.choice", "Z" to "ui.keys.undo", "Esc" to "ui.keys.cancel"),
    "ui.keys.group.panels" to listOf(
        "I" to "ui.keys.info", "H" to "ui.keys.rolls", "U" to "ui.keys.forces", "P" to "ui.keys.pause", "K" to "ui.keys.keys"),
)

/** The mouse's part of the Keys sheet: the name of the action (a UI text key) and what it does. */
internal val MOUSE_ROWS = listOf(
    "ui.keys.mouse.hover" to "ui.keys.mouse.hover.does", "ui.keys.mouse.left" to "ui.keys.mouse.left.does",
    "ui.keys.mouse.right" to "ui.keys.mouse.right.does", "ui.keys.mouse.wheel" to "ui.keys.mouse.wheel.does",
    "ui.keys.mouse.drag" to "ui.keys.mouse.drag.does", "ui.keys.mouse.middle" to "ui.keys.mouse.middle.does",
)

@Composable
internal fun KeysDialog(onClose: () -> Unit) {
    // APP-275: K closes it too, once the press that opened it is over
    val opened = remember { uptimeMillis() }
    val lifted = remember { booleanArrayOf(false) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { withFrameNanos { }; runCatching { focus.requestFocus() } }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(Tr.t("ui.keys.title")) },
        text = {
            Column(Modifier.heightIn(max = 800.dp).testTag("keys.sheet").onPreviewKeyEvent { e ->
                if (e.key != Key.K) return@onPreviewKeyEvent false
                if (e.type == KeyEventType.KeyUp) lifted[0] = true else if (lifted[0] || uptimeMillis() - opened > KEY_HELD_MS) onClose()
                true
            }.focusRequester(focus).focusable().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                for ((group, rows) in KEY_ROWS) { KeyGroup(group); for ((key, what) in rows) KeyRow(key, Tr.t(what)) }
                KeyGroup("ui.keys.group.mouse")
                for ((key, what) in MOUSE_ROWS) KeyRow(Tr.t(key), Tr.t(what))
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text(Tr.t("ui.close")) } },
        containerColor = P.slate,
    )
}

/** How long a key that opened the sheet may still be down. */
private const val KEY_HELD_MS = 1000L

@Composable
private fun KeyGroup(title: String) = Text(Tr.t(title).uppercase(), color = P.brass, fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))

@Composable
private fun KeyRow(key: String, what: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(key, color = P.gold, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.width(92.dp))
        Text(what, color = P.bone, fontSize = 13.sp, modifier = Modifier.weight(1f))
    }
}
