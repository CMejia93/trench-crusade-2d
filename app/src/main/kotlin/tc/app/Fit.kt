package tc.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.Role
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextLayoutResult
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
 * APP-148: above [minSp] a line that ends in the middle of a word counts as not fitting too ("QUICKSTAR / T RULES"); with [shrinkFirst] the
 * text stays on one line down to [minSp] and only then wraps.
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
    shrinkFirst: Boolean = false,
) {
    var size by remember(text, maxSp, minSp, maxLines) { mutableStateOf(maxSp.value) }
    var lines by remember(text, maxSp, minSp, maxLines) { mutableStateOf(if (shrinkFirst) 1 else maxLines) }
    var settled by remember(text, maxSp, minSp, maxLines) { mutableStateOf(false) }
    Text(
        text, color = color, fontSize = size.sp, fontWeight = fontWeight, textAlign = textAlign, letterSpacing = letterSpacing, style = style,
        maxLines = lines, softWrap = lines > 1, overflow = TextOverflow.Clip,
        onTextLayout = { r ->
            when {
                (r.hasVisualOverflow || r.splitsWord()) && size > minSp.value -> size = maxOf(minSp.value, size - 1f)
                r.hasVisualOverflow && lines < maxLines -> lines = maxLines
                else -> settled = true
            }
        },
        modifier = modifier.drawWithContent { if (settled) drawContent() },
    )
}

/** Whether a line of this layout ends in the middle of a word. */
private fun TextLayoutResult.splitsWord(): Boolean {
    val t = layoutInput.text.text
    return (0 until lineCount - 1).any { val e = getLineEnd(it); e in 1 until t.length && t[e - 1].isLetterOrDigit() && t[e].isLetterOrDigit() }
}

/**
 * APP-122: whether a menu screen can show everything with no page scroll: at least 360 dp each way and 640 dp on one side. Smaller
 * (a split screen, a very small phone) the screens keep a page scroll as a fallback, so nothing is ever out of reach.
 */
fun fitsWithoutScroll(w: Dp, h: Dp): Boolean = w >= 360.dp && h >= 360.dp && (w >= 640.dp || h >= 640.dp)

/**
 * APP-123: one option of a [ChoiceBox]. [note] is a second, smaller line; a disabled option is greyed and shows [reason] instead (it cannot be
 * picked). [group] starts a small heading above the option when it differs from the option before. [selected] marks the current pick.
 */
data class Choice<T>(
    val value: T, val text: String, val note: String? = null, val enabled: Boolean = true, val reason: String? = null,
    val group: String? = null, val selected: Boolean = false,
)

/**
 * APP-123 (decision 2 of docs/plans/2026-12-18-app-122-menus-without-scrolling.md): a 48 dp field with a small [label] (none when blank) over the
 * current [value] and ▾, opening a drop-down list of [options]. The value shrinks to fit ([FitText]) and never ends in "…"; the open list may
 * scroll inside itself, the screen never does. [open] lets a caller open it (the Skirmish screen's missing-item note does).
 * APP-147: the open list is never taller than [menuMaxHeight], so Material always finds room for it above or below the field (with no cap a
 * list taller than the window ran past its bottom edge and its last options could not be reached); it opens scrolled to the current pick.
 */
@Composable
fun <T> ChoiceBox(
    label: String,
    value: String,
    options: List<Choice<T>>,
    onPick: (T) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    valueColor: Color = P.bone,
    open: MutableState<Boolean> = remember { mutableStateOf(false) },
) {
    Box(modifier) {
        Row(
            Modifier.fillMaxWidth().height(48.dp).panel(open.value)
                .clickable(enabled = enabled, role = Role.DropdownList, onClickLabel = label.ifBlank { null }) { open.value = true }
                .padding(start = 10.dp, end = 6.dp, top = 3.dp, bottom = 3.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Column(Modifier.weight(1f).height(42.dp), verticalArrangement = Arrangement.Center) {
                if (label.isNotBlank()) FitText(label.uppercase(), maxSp = 10.sp, minSp = 8.sp, color = P.ash, fontWeight = FontWeight.Bold, style = TIGHT)
                Box(Modifier.weight(1f, fill = false), contentAlignment = Alignment.CenterStart) {
                    FitText(value, maxSp = 14.sp, minSp = 10.sp, maxLines = 2, color = if (enabled) valueColor else P.muted, fontWeight = FontWeight.Bold, style = TIGHT)
                }
            }
            Text("▾", color = if (enabled) P.gold else P.muted, fontSize = 14.sp)
        }
        val scroll = rememberScrollState()
        DropdownMenu(
            expanded = open.value, onDismissRequest = { open.value = false }, scrollState = scroll,
            modifier = Modifier.widthIn(min = 200.dp, max = 420.dp).heightIn(max = menuMaxHeight()),
        ) {
            // APP-147: once the current pick is laid out, scroll so it shows with one row of the options before it above it
            var pickedAt by remember { mutableStateOf<Int?>(null) }
            val row = with(LocalDensity.current) { 48.dp.roundToPx() }
            LaunchedEffect(pickedAt) { pickedAt?.let { scroll.scrollTo(maxOf(0, it - row)) } }
            var lastGroup: String? = null
            options.forEach { c ->
                if (c.group != null && c.group != lastGroup) {
                    Text(c.group.uppercase(), color = P.ash, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 12.dp, top = 8.dp, bottom = 2.dp))
                }
                lastGroup = c.group
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(c.text, color = if (!c.enabled) P.muted else if (c.selected) P.gold else P.bone, fontSize = 14.sp, fontWeight = if (c.selected) FontWeight.Bold else null)
                            val second = if (c.enabled) c.note else c.reason ?: c.note
                            if (second != null) Text(second, color = P.ash, fontSize = 12.sp, lineHeight = 15.sp)
                        }
                    },
                    onClick = { open.value = false; onPick(c.value) },
                    enabled = c.enabled,
                    modifier = if (c.selected) Modifier.onGloballyPositioned { if (pickedAt == null) pickedAt = it.positionInParent().y.toInt() } else Modifier,
                )
            }
        }
    }
}

/**
 * APP-147: the tallest a [ChoiceBox] list may be: the height Material places a menu in (the window's visible frame, which leaves out the
 * system bars), less its 48 dp margin above and below, and 8 dp more; at least 144 dp (three rows).
 */
@Composable
internal fun menuMaxHeight(): Dp {
    val density = LocalDensity.current
    val view = LocalView.current
    val screen = LocalConfiguration.current.screenHeightDp.dp
    val frame = android.graphics.Rect().also { view.getWindowVisibleDisplayFrame(it) }.height()
    val window = if (frame > 0) with(density) { frame.toDp() } else screen
    return maxOf(144.dp, window - 48.dp - 48.dp - 8.dp)
}

/** Text with no font padding and a line as tall as the glyphs, so a label and a two-line value fit a 48 dp field. */
internal val TIGHT = TextStyle(
    platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false),
    lineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center, androidx.compose.ui.text.style.LineHeightStyle.Trim.Both),
)
