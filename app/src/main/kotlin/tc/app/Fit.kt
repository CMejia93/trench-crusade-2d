package tc.app

import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * APP-122: text that shrinks instead of being cut off. Drawn at [maxSp]; while the layout reports overflow it steps down 1 sp to [minSp]
 * (nothing is drawn until it fits, so there is no flicker). At [minSp] it may still wrap to [maxLines], never ending in "…".
 * (Compose 1.7 has no `autoSize` yet; a BOM with it can replace this.)
 */
@Composable
fun FitText(
    text: String,
    modifier: Modifier = Modifier,
    maxSp: TextUnit = 14.sp,
    minSp: TextUnit = 11.sp,
    maxLines: Int = 1,
    color: Color = Color.Unspecified,
    fontWeight: FontWeight? = null,
    textAlign: TextAlign? = null,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    style: TextStyle = TextStyle.Default,
) {
    var size by remember(text, maxSp, minSp, maxLines) { mutableStateOf(maxSp.value) }
    var settled by remember(text, maxSp, minSp, maxLines) { mutableStateOf(false) }
    Text(
        text, color = color, fontSize = size.sp, fontWeight = fontWeight, textAlign = textAlign, letterSpacing = letterSpacing, style = style,
        maxLines = maxLines, softWrap = maxLines > 1, overflow = TextOverflow.Clip,
        onTextLayout = { r ->
            if (r.hasVisualOverflow && size > minSp.value) size = maxOf(minSp.value, size - 1f) else settled = true
        },
        modifier = modifier.drawWithContent { if (settled) drawContent() },
    )
}

/**
 * APP-122: whether a menu screen can show everything with no page scroll: at least 360 dp each way and 640 dp on one side. Smaller
 * (a split screen, a very small phone) the screens keep a page scroll as a fallback, so nothing is ever out of reach.
 */
fun fitsWithoutScroll(w: Dp, h: Dp): Boolean = w >= 360.dp && h >= 360.dp && (w >= 640.dp || h >= 640.dp)
