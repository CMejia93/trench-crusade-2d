package tc.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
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

/** The bindings, as the Keys sheet lists them: what to press and what it does (a UI text key). */
internal val KEY_ROWS = listOf(
    "M" to "ui.keys.move", "D" to "ui.keys.dash", "R" to "ui.keys.retreat", "S / F" to "ui.keys.attack", "C" to "ui.keys.charge", "A" to "ui.keys.act",
    "I" to "ui.keys.info", "E" to "ui.keys.end", "Tab" to "ui.keys.next", "1-9" to "ui.keys.choice", "Enter" to "ui.keys.confirm",
    "Space" to "ui.keys.skip", "Z" to "ui.keys.undo", "V" to "ui.keys.look", "PgUp / PgDn" to "ui.keys.level", "Esc" to "ui.keys.cancel",
)

/** The mouse's part of the Keys sheet: the name of the action (a UI text key) and what it does. */
internal val MOUSE_ROWS = listOf(
    "ui.keys.mouse.hover" to "ui.keys.mouse.hover.does", "ui.keys.mouse.left" to "ui.keys.mouse.left.does",
    "ui.keys.mouse.right" to "ui.keys.mouse.right.does", "ui.keys.mouse.wheel" to "ui.keys.mouse.wheel.does",
    "ui.keys.mouse.drag" to "ui.keys.mouse.drag.does",
)

@Composable
internal fun KeysDialog(onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(Tr.t("ui.keys.title")) },
        text = {
            Column(Modifier.heightIn(max = 560.dp).verticalScroll(rememberScrollState()).testTag("keys.sheet"), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                for ((key, what) in KEY_ROWS) KeyRow(key, Tr.t(what))
                for ((key, what) in MOUSE_ROWS) KeyRow(Tr.t(key), Tr.t(what))
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text(Tr.t("ui.close")) } },
        containerColor = P.slate,
    )
}

@Composable
private fun KeyRow(key: String, what: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(key, color = P.gold, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.width(92.dp))
        Text(what, color = P.bone, fontSize = 13.sp, modifier = Modifier.weight(1f))
    }
}
