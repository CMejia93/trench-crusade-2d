package tc.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier

// APP-120: the web page's side of Table3d.kt.

/** Not yet: nothing draws it here (APP-120 P2b), so the screens never open it. */
internal actual val TABLE_3D: Boolean = false

@Composable
internal actual fun rememberGpu(): Result<Gpu3d>? = remember { Result.failure(UnsupportedOperationException("3D")) }

@Composable
internal actual fun GpuSurface(gpu: Gpu3d, modifier: Modifier) {}

@Composable
internal actual fun rememberSheets(): SheetSource = NoSheets
private object NoSheets : SheetSource {
    override val names: Set<String> get() = emptySet()
    override val arrived: Int get() = 0
    override fun key(sheet: String, weaponIds: Collection<String>): String? = null
    override fun cut(sheet: String, weaponIds: Collection<String>): SheetCut = error("no sheets")
}

@Composable
internal actual fun WhileShown(shown: (Boolean) -> Unit) {}

@Composable
internal actual fun rememberHeat(): State<Int?> = remember { mutableStateOf(null) }

internal actual fun log3d(what: String, e: Throwable?) { println("TC3D " + what + (e?.let { ": " + it.message } ?: "")) }
