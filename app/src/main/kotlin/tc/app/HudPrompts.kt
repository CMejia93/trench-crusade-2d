package tc.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tc.engine.i18n.Tr
import tc.engine.play.Prompt

/**
 * APP-28 H4: which prompts open in the prompt sheet: every choice the game stops for that is neither your Activation's list (the action bar) nor
 * picking a unit (the roster rail and the Activate button). Game Over keeps the drawer: its summary is long and nothing is left to do on the map; so does a game
 * stopped by an error (APP-121).
 */
internal fun Prompt.inSheet(): Boolean = when (this) {
    Prompt.Starting, Prompt.Watching, is Prompt.PickAction, is Prompt.PickModel, is Prompt.GameOver, is Prompt.Failed -> false
    else -> true
}

/**
 * APP-28 H4 (docs/plans/2026-12-12-contextual-unit-hud.md): the prompt sheet, over the bottom of the map, so the models a question is about stay
 * in view and the map above still takes taps (a cell to deploy on, a model to pay Sin Markers). It hosts the game panel's own choice list
 * ([body]) and its line and button ([footer]), so no prompt is written twice. ▾ folds it away ("Your choice" in the top row brings it back);
 * ☰ opens the whole panel (log, units, undo). In landscape the footer sits beside the list, which is what little height there is for.
 */
@Composable
internal fun HudPromptSheet(wide: Boolean, onFold: () -> Unit, onMore: () -> Unit, modifier: Modifier, body: @Composable () -> Unit, footer: @Composable () -> Unit) {
    val shape = RoundedCornerShape(6.dp)
    val buttons: @Composable () -> Unit = {
        MapButton("▾", onClick = onFold)
        Spacer(Modifier.width(6.dp))
        MapButton("☰", onClick = onMore)
    }
    val frame = modifier.clip(shape).background(P.iron.copy(alpha = 0.97f), shape).border(1.dp, P.gold, shape)
    if (wide) Row(frame) {
        Box(Modifier.weight(1f).fillMaxHeight()) { body() }
        Column(Modifier.width(HudLayout.PROMPT_FOOTER).fillMaxHeight(), horizontalAlignment = Alignment.End) {
            Row(Modifier.padding(6.dp)) { buttons() }
            Spacer(Modifier.weight(1f))
            footer()
        }
    } else Column(frame) {
        Row(Modifier.fillMaxWidth().padding(start = 10.dp, end = 6.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(Tr.t("ui.hud.choice"), color = P.gold, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            buttons()
        }
        Box(Modifier.weight(1f).fillMaxWidth()) { body() }
        footer()
    }
}
