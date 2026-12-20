package tc.app

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier

/** APP-84: the edge a HUD panel slides in from and back out to. */
internal enum class SlideEdge { LEFT, RIGHT, TOP, BOTTOM }

/** APP-84: how long a panel takes to slide in or out, ms. */
internal const val SLIDE_MS = 220

/**
 * APP-84 (docs/plans/2026-12-17-app-80-hud-corners-and-panels.md): a HUD panel that slides in from [edge] (fading in) when [visible] turns on,
 * and back out when it turns off, instead of appearing and vanishing. [modifier] places it (its `align` in the parent box goes here, not on
 * the content). The content is still drawn while it slides out: give it the last values it showed ([rememberLast]), not ones that are gone.
 */
@Composable
internal fun HudSlide(visible: Boolean, edge: SlideEdge, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val enter = when (edge) {
        SlideEdge.LEFT -> slideInHorizontally(tween(SLIDE_MS)) { -it }
        SlideEdge.RIGHT -> slideInHorizontally(tween(SLIDE_MS)) { it }
        SlideEdge.TOP -> slideInVertically(tween(SLIDE_MS)) { -it }
        SlideEdge.BOTTOM -> slideInVertically(tween(SLIDE_MS)) { it }
    } + fadeIn(tween(SLIDE_MS))
    val exit = when (edge) {
        SlideEdge.LEFT -> slideOutHorizontally(tween(SLIDE_MS)) { -it }
        SlideEdge.RIGHT -> slideOutHorizontally(tween(SLIDE_MS)) { it }
        SlideEdge.TOP -> slideOutVertically(tween(SLIDE_MS)) { -it }
        SlideEdge.BOTTOM -> slideOutVertically(tween(SLIDE_MS)) { it }
    } + fadeOut(tween(SLIDE_MS))
    AnimatedVisibility(visible, modifier, enter, exit) { content() }
}

/** APP-84: the last non-null [value] seen here, so a panel sliding out still has what it showed. */
@Composable
internal fun <T : Any> rememberLast(value: T?): T? {
    val box = remember { arrayOfNulls<Any>(1) }
    if (value != null) box[0] = value
    @Suppress("UNCHECKED_CAST")
    return box[0] as T?
}
