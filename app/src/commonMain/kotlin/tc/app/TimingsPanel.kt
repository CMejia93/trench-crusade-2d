package tc.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/** How many actions' timings the panel holds: enough for a Dash, a Move and a Shoot in one screenshot. */
internal const val TIMINGS_SHOWN = 4

/**
 * APP-39: the timings of the last actions (Options > Show timings), oldest first. It is drawn over the HUD's pieces, at the left edge between the ☰ row
 * and the Turn panel, so nothing covers it and it stays for a screenshot; a tap copies the lines.
 */
@Composable
internal fun TimingsPanel(lines: List<String>, modifier: Modifier = Modifier, onCopy: () -> Unit = {}) {
    if (lines.isEmpty()) return
    val device = rememberDevice()
    val all = lines.joinToString("\n")
    var copied by remember { mutableStateOf("") }
    Column(modifier.padding(6.dp).widthIn(max = 300.dp).testTag("hud-timings").background(P.iron.copy(alpha = 0.92f))
        .clickable { device.copy(all); copied = all; onCopy() }.padding(horizontal = 6.dp, vertical = 3.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(if (copied == all) "✓" else "📋", color = P.gold, fontSize = 11.sp)
        for (l in lines) Text(l, color = P.bone, fontSize = 10.sp, lineHeight = 12.sp)
    }
}

/** APP-239: feeds [clock] while it is on screen: every frame of the page, where the platform tells ([eachRefresh]). */
@Composable
internal fun ClockFrames(clock: AnswerClock) = DisposableEffect(clock) {
    val stop = eachRefresh { val now = uptimeMillis(); clock.frame(now); OpenClock.frame(now) }
    onDispose { stop?.invoke() }
}

/** APP-239: how many frames a second the page makes, over the 2D map; the 3D table has its own counter. */
@Composable
internal fun PageRate(clock: AnswerClock, modifier: Modifier = Modifier) {
    var fps by remember { mutableIntStateOf(0) }
    LaunchedEffect(clock) { while (true) { delay(500); fps = clock.fps } }
    if (fps > 0) Text("$fps" + " fps", color = P.bone.copy(alpha = 0.7f), fontSize = 11.sp, modifier = modifier.testTag("hud-page-fps").background(P.iron.copy(alpha = 0.6f)).padding(horizontal = 4.dp))
}

/** APP-239: tells [clock] of every tap (not a drag) anywhere in it, and takes none. */
internal fun Modifier.clocksTaps(clock: AnswerClock?): Modifier = if (clock == null) this else pointerInput(clock) {
    awaitPointerEventScope {
        var from = Offset.Zero
        while (true) {
            val e = awaitPointerEvent(PointerEventPass.Initial)
            val at = e.changes.first().position
            if (e.type == PointerEventType.Press) from = at
            else if (e.type == PointerEventType.Release && (at - from).getDistance() <= viewConfiguration.touchSlop) uptimeMillis().let { clock.tap(it); OpenClock.tap(it) }
        }
    }
}
