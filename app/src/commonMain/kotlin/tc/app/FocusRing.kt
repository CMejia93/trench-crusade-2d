package tc.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp

/** APP-274: the gold outline on what has the focus: only after Tab, until the next press of the pointer. */
internal object FocusRing {
    var shown by mutableStateOf(false)
}

/** Watches for Tab and for presses, for everything inside. */
internal fun Modifier.focusRingKeys(): Modifier = onPreviewKeyEvent { e ->
    if (e.key == Key.Tab && e.type == KeyEventType.KeyDown) FocusRing.shown = true
    false
}.pointerInput(Unit) {
    awaitPointerEventScope { while (true) if (awaitPointerEvent(PointerEventPass.Initial).type == PointerEventType.Press) FocusRing.shown = false }
}

internal fun DrawScope.focusOutline() {
    val w = 2.dp.toPx()
    drawRect(P.gold, Offset(w / 2, w / 2), Size(size.width - w, size.height - w), style = Stroke(w))
}

/** For Material's own buttons and switches, which do not take the theme's indication (the others get the outline from [TapSound]). */
internal fun Modifier.focusRing(): Modifier = composed {
    var focused by remember { mutableStateOf(false) }
    Modifier.onFocusChanged { focused = it.hasFocus }.drawWithContent { drawContent(); if (focused && FocusRing.shown) focusOutline() }
}
