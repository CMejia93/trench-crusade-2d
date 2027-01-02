package tc.app

import android.content.Context
import android.os.Build
import android.os.PowerManager
import android.view.SurfaceView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

// APP-120: Android's side of Table3d.kt; the drawing itself is in AndroidGpu.kt.

internal actual val TABLE_3D: Boolean = true
internal actual val START_3D: Boolean = true

/** What makes the table's [Gpu3d]; a test puts one that only keeps count here. */
internal var makeGpu: (Context) -> Gpu3d = { AndroidGpu(it) }

@Composable
internal actual fun rememberGpu(): Result<Gpu3d>? {
    val ctx = LocalContext.current
    return remember { runCatching { makeGpu(ctx) } }
}

@Composable
internal actual fun GpuSurface(gpu: Gpu3d, modifier: Modifier) =
    AndroidView(factory = { c -> SurfaceView(c).also { (gpu as? AndroidGpu)?.attach(it) } }, modifier = modifier)

@Composable
internal actual fun rememberSheets(): SheetSource {
    val ctx = LocalContext.current
    return remember(ctx) { AndroidFigures.sheets(ctx) }
}

internal actual fun markPart(part: String, from: Long) {}

@Composable
internal actual fun WhileShown(shown: (Boolean) -> Unit) {
    val life = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(shown, life) {
        val watch = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_START) shown(true) else if (e == Lifecycle.Event.ON_STOP) shown(false) }
        life.addObserver(watch)
        onDispose { life.removeObserver(watch) }
    }
}

/** The phone's thermal status; null before Android 10. */
@Composable
internal actual fun rememberHeat(): State<Int?> {
    val ctx = LocalContext.current
    val heat = remember { mutableStateOf<Int?>(null) }
    if (Build.VERSION.SDK_INT >= 29) DisposableEffect(ctx) {
        val power = ctx.getSystemService(PowerManager::class.java)
        val listener = PowerManager.OnThermalStatusChangedListener { heat.value = it }
        runCatching { heat.value = power.currentThermalStatus; power.addThermalStatusListener(ctx.mainExecutor, listener) }
        onDispose { runCatching { power.removeThermalStatusListener(listener) } }
    }
    return heat
}
