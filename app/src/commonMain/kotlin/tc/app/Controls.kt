package tc.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// APP-118: moved from Builder.kt, for the match screen in common code.

/** A small tappable chip. */
@Composable
internal fun Chip(text: String, selected: Boolean, onClick: () -> Unit, color: Color = P.brass, enabled: Boolean = true, modifier0: Modifier = Modifier) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier0.heightIn(min = 36.dp).clip(shape).background(if (selected) color.copy(alpha = 0.25f) else P.slate, shape)
            .border(1.dp, if (selected) color else P.hair, shape).hand(enabled).clickable(enabled = enabled, onClick = onClick).padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = if (!enabled) P.muted else if (selected) color else P.bone, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
}

@Composable
internal fun IconBtn(icon: String, onClick: () -> Unit, enabled: Boolean = true, color: Color = P.bone, size: Int = 40) {
    Box(
        Modifier.size(size.dp).clip(CircleShape).background(P.slate, CircleShape).border(1.dp, if (enabled) P.hair else P.slate, CircleShape).hand(enabled).clickable(enabled = enabled) { if (icon == "✕") Sounds.ui(UiSound.BACK); onClick() },
        contentAlignment = Alignment.Center,
    ) { Text(icon, color = if (enabled) color else P.muted, fontSize = 16.sp, fontWeight = FontWeight.Bold) }
}

// APP-244: Material's own buttons bring their own ripple, not the theme's with its sound (TapSound), so these take their place in this package.

@Composable
internal fun TextButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable RowScope.() -> Unit) =
    androidx.compose.material3.TextButton({ Sounds.tapped(); onClick() }, modifier.focusRing(), enabled, content = content)

@Composable
internal fun Switch(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier, enabled: Boolean = true) =
    androidx.compose.material3.Switch(checked, onCheckedChange?.let { f -> { on: Boolean -> Sounds.tapped(); f(on) } }, modifier.focusRing(), enabled = enabled)

@Composable
internal fun Checkbox(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier, enabled: Boolean = true) =
    androidx.compose.material3.Checkbox(checked, onCheckedChange?.let { f -> { on: Boolean -> Sounds.tapped(); f(on) } }, modifier.focusRing(), enabled)

@Composable
internal fun DropdownMenuItem(text: @Composable () -> Unit, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) =
    androidx.compose.material3.DropdownMenuItem(text, { Sounds.tapped(); onClick() }, modifier.focusRing(), enabled = enabled)
