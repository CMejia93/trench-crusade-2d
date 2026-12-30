package tc.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tc.engine.i18n.Tr
import tc.engine.play.InteractiveSession
import tc.engine.play.Prompt
import tc.engine.play.SeatDriver

/** APP-161: the other side is a person too, so nothing on the match screen calls it the AI. */
internal val LocalTwoPlayers = staticCompositionLocalOf { false }

/** APP-161: what a match screen keeps for the next one (the other player's, or a rematch's): whether the table shows in 3D. */
class ScreenKeep {
    internal var hd = START_3D
    /** The board's camera on the screen now, so a test can tap a unit where it stands. */
    internal var focus: FocusCtl? = null
    /** Its commands, so a test can show the whole table (a pinch, or 0 on a keyboard). */
    internal var camera: CameraCtl? = null
}

/**
 * Holds the phone as a match wants it for as long as this is on the screen, so it does not turn round each time one match screen takes the place of another.
 * The match screens under it get the platform returned, which leaves that alone.
 */
@Composable
internal fun holdForMatches(): AppPlatform {
    val platform = LocalPlatform.current
    DisposableEffect(Unit) {
        val release = platform.holdForMatch(Settings.landscape, Settings.immersive, Settings.keepAwake)
        onDispose { release() }
    }
    return remember(platform) { object : AppPlatform by platform { override fun holdForMatch(landscape: Boolean, immersive: Boolean, keepAwake: Boolean): () -> Unit = {} } }
}

/**
 * APP-161 (docs/plans/2026-12-21-app-161-pass-and-play.md): a match of two people on this device. The match screen shows the seat of whoever holds it
 * ([SeatDriver]); when the game asks the other one, and what is playing on the screen has ended, a curtain asks for the phone to be passed on. The match
 * screen is gone while the curtain is up, so nothing secret can show through it. With Options > Skip the curtain the seats change with no curtain.
 * [table] draws the match screen (tests look at the seat it gets).
 */
@Composable
internal fun PassAndPlayScreen(
    s: InteractiveSession, onExit: () -> Unit, onSwap: (InteractiveSession) -> Unit,
    table: @Composable (SeatDriver, ScreenKeep, (Boolean) -> Unit) -> Unit = { d, keep, busy ->
        GameScreen(d, onExit, { n -> (n as? SeatDriver)?.let { onSwap(it.session) } }, keep, busy)
    },
) {
    val held = holdForMatches()
    /** The seat whose player has the phone; the one who set the match up has it first. Kept when Android makes the activity anew. */
    var seat by rememberSaveable(s) { mutableStateOf(s.humanSide) }
    var asked by remember(s) { mutableStateOf(s.promptSeat) }
    var busy by remember(s) { mutableStateOf(false) }
    val keep = remember { ScreenKeep() }
    DisposableEffect(s) {
        val listener: (Prompt) -> Unit = { val now = s.promptSeat; postToUi { asked = now } }
        s.listener = listener
        asked = s.promptSeat
        onDispose { if (s.listener === listener) s.listener = null }
    }
    val next = asked
    val pass = next != null && next != seat && !busy
    LaunchedEffect(pass, next) { if (pass && Settings.skipCurtain) seat = next!! }
    if (pass && !Settings.skipCurtain) Curtain(s.warbands[next!!].name) { seat = next }
    else CompositionLocalProvider(LocalTwoPlayers provides true, LocalPlatform provides held) {
        table(remember(s, seat) { SeatDriver(s, seat) }, keep) { busy = it }
    }
}

/** "Pass the phone to <warband>" on an empty screen, and the button the next player taps. */
@Composable
private fun Curtain(warband: String, onReady: () -> Unit) =
    Box(Modifier.fillMaxSize().background(P.bg).testTag("curtain"), contentAlignment = Alignment.Center) {
        Column(Modifier.widthIn(max = 420.dp).fillMaxWidth().padding(24.dp), verticalArrangement = Arrangement.spacedBy(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            FitText(Tr.t("ui.pass.title", "warband" to warband), maxSp = 22.sp, minSp = 14.sp, maxLines = 3, color = P.bone, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            TacticalButton(Tr.t("ui.pass.ready"), onReady, Modifier.fillMaxWidth().testTag("curtain.ready"))
        }
    }
