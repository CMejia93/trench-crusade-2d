package tc.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier

// APP-120: what the 3D table (HdBoard.kt, TableRenderer.kt) needs from the platform it runs on, besides Gpu3d.kt.

/** APP-118: whether this platform has the 3D table. */
internal expect val TABLE_3D: Boolean
/** Whether a match opens on it, not on the 2D map. */
internal expect val START_3D: Boolean

/** What the 3D table is drawn with, made for one [HdBoardPane]; null while it is still being fetched, a failure when it cannot start here. */
@Composable
internal expect fun rememberGpu(): Result<Gpu3d>?

/** Where [gpu] draws: under what Compose draws over it. */
@Composable
internal expect fun GpuSurface(gpu: Gpu3d, modifier: Modifier)

/** The figures' art. */
@Composable
internal expect fun rememberSheets(): SheetSource

/** APP-240: notes for the browser's own profiler that [part] of opening the table ran from [from] (ms of [uptimeMillis]) until now. */
internal expect fun markPart(part: String, from: Long)

/** Tells [shown] whether the app is on screen, each time that changes. */
@Composable
internal expect fun WhileShown(shown: (Boolean) -> Unit)

/** APP-206: how hot the phone says it is (PowerManager.THERMAL_STATUS_*: 0 none to 6 shutdown), told as it changes; null where nothing tells. */
@Composable
internal expect fun rememberHeat(): State<Int?>
