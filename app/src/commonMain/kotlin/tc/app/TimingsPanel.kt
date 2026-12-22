package tc.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** How many actions' timings the panel holds: enough for a Dash, a Move and a Shoot in one screenshot. */
internal const val TIMINGS_SHOWN = 4

/**
 * APP-39: the timings of the last actions (Options > Show timings), oldest first. It is drawn over the HUD's pieces, at the left edge between the ☰ row
 * and the Turn panel, so nothing covers it and it stays for a screenshot; a tap copies the lines.
 */
@Composable
internal fun TimingsPanel(lines: List<String>, modifier: Modifier = Modifier) {
    if (lines.isEmpty()) return
    val device = rememberDevice()
    val all = lines.joinToString("\n")
    var copied by remember { mutableStateOf("") }
    Column(modifier.padding(6.dp).widthIn(max = 300.dp).testTag("hud-timings").background(P.iron.copy(alpha = 0.92f))
        .clickable { device.copy(all); copied = all }.padding(horizontal = 6.dp, vertical = 3.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(if (copied == all) "✓" else "📋", color = P.gold, fontSize = 11.sp)
        for (l in lines) Text(l, color = P.bone, fontSize = 10.sp, lineHeight = 12.sp)
    }
}
