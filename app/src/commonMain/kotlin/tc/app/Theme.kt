package tc.app

import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/** "Trench field map and brass command" palette. */
object P {
    val bg = Color(0xFF11100F)       // viewport / mud
    val iron = Color(0xFF1B1917)     // sidebar
    val slate = Color(0xFF262320)    // cards
    val sel = Color(0xFF332E29)      // selected card
    val hair = Color(0xFF3A3530)     // hairlines
    val brass = Color(0xFFC89B3C)    // active accent
    val bone = Color(0xFFEAE0CC)     // primary text
    val ash = Color(0xFFA39A8C)      // secondary text
    val muted = Color(0xFF6B645B)    // disabled
    val gold = Color(0xFFD4A037)     // objective accent
    val blue = Color(0xFF3E7CB1)     // friendly
    val crimson = Color(0xFFB33A3A)  // enemy / danger
    val amber = Color(0xFFD97724)    // risky
    val moss = Color(0xFF5C8D58)     // safe / cover
    val grape = Color(0xFF8E5BB5)    // MOVE-12: a spell move's cells (not a Move or Dash)
    /** APP-132: the red of Injury dice, kept apart from every side colour (SideColorsTest). */
    val injury = Color(0xFFC0392B)
}

/** APP-132: one colour a player can pick for their side, with the Options text key of its name (TalkBack reads it). */
data class SideColor(val id: String, val nameKey: String, val color: Color)

/**
 * APP-132: the colour of each side, from one place. The player picks [mine] in Options (Settings.sideColor, default blue); the enemy takes orange,
 * or blue when the player picks orange. Red stays for Injury dice ([P.injury]) and for danger ([P.crimson]).
 */
object SideColors {
    val PALETTE = listOf(
        SideColor("blue", "ui.color.blue", Color(0xFF3E7CB1)),
        SideColor("orange", "ui.color.orange", Color(0xFFE08A2E)),
        SideColor("teal", "ui.color.teal", Color(0xFF2A9D8F)),
        SideColor("purple", "ui.color.purple", Color(0xFF8A63C9)),
        SideColor("green", "ui.color.green", Color(0xFF6A994E)),
        SideColor("pink", "ui.color.pink", Color(0xFFD0619A)),
        SideColor("bone", "ui.color.bone", Color(0xFFD9D2C3)),
    )
    fun of(id: String): SideColor = PALETTE.firstOrNull { it.id == id } ?: PALETTE.first()
    /** The enemy's colour for a pick. */
    fun enemyOf(id: String): SideColor = if (id == "orange") PALETTE.first() else of("orange")
    /** The player's colour (a Compose state: a change redraws what reads it). */
    val mine: Color get() = of(Settings.sideColor).color
    /** The colour of a model: its side's, or gold when it is on nobody's (SCENARIOS-26). */
    fun of(m: tc.engine.play.ModelView): Color = if (m.neutral) P.gold else side(m.mine)
    /** The opponent's colour. */
    val theirs: Color get() = enemyOf(Settings.sideColor).color
    fun side(mine: Boolean): Color = if (mine) this.mine else theirs
}

/** Tabular figures, no extra font padding, and the glyphs centred in their line (small text inside a tall line height otherwise sits low). */
private fun TextStyle.tn() = copy(
    fontFeatureSettings = "tnum",
    platformStyle = NoFontPadding,
    lineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center, androidx.compose.ui.text.style.LineHeightStyle.Trim.None),
)

private val base = Typography()

/** Bold serif headings with tracking; tabular figures everywhere so percentages and dice line up. Made on first use: the web has its [serifFont] only once it is fetched (APP-178). */
val TcTypography by lazy { Typography(
    headlineMedium = base.headlineMedium.copy(fontFamily = serifFont, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em).tn(),
    headlineSmall = base.headlineSmall.copy(fontFamily = serifFont, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em).tn(),
    titleMedium = base.titleMedium.copy(fontFamily = serifFont, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em).tn(),
    bodyLarge = base.bodyLarge.tn(),
    bodyMedium = base.bodyMedium.tn(),
    bodySmall = base.bodySmall.tn(),
    labelLarge = base.labelLarge.tn(),
    labelMedium = base.labelMedium.tn(),
    labelSmall = base.labelSmall.tn(),
) }

@Composable
fun TcTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = P.brass, onPrimary = P.bg, secondary = P.gold, onSecondary = P.bg,
            tertiary = P.moss, background = P.bg, onBackground = P.bone, surface = P.bg, onSurface = P.bone,
            surfaceVariant = P.slate, onSurfaceVariant = P.ash, outline = P.hair, outlineVariant = P.hair,
            error = P.crimson, secondaryContainer = P.sel, onSecondaryContainer = P.bone,
            surfaceContainerHighest = P.slate, surfaceContainerHigh = P.slate, surfaceContainer = P.iron,
        ),
        shapes = Shapes(
            extraSmall = RoundedCornerShape(4.dp), small = RoundedCornerShape(4.dp), medium = RoundedCornerShape(6.dp),
            large = RoundedCornerShape(6.dp), extraLarge = RoundedCornerShape(6.dp),
        ),
        typography = TcTypography,
    ) {
        // APP-244: every clickable takes its ripple from here, and with it the sound of a tap
        val ripple = LocalIndication.current
        CompositionLocalProvider(LocalIndication provides remember(ripple) { if (ripple is IndicationNodeFactory) TapSound(ripple) else ripple }, content = content)
    }
}

/** A card surface: slate with a hairline, or the selected look with a brass border. */
fun Modifier.panel(selected: Boolean = false): Modifier {
    val shape = RoundedCornerShape(4.dp)
    return clip(shape).background(if (selected) P.sel else P.slate, shape)
        .border(if (selected) 1.5.dp else 1.dp, if (selected) P.brass else P.hair, shape)
}

/** For text inside small badges: the glyphs are trimmed to their font metrics and centred, so a digit or letter sits in the middle of its box. */
val CenteredText = TextStyle(
    platformStyle = NoFontPadding,
    lineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center, androidx.compose.ui.text.style.LineHeightStyle.Trim.Both),
    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
)

@Composable
fun Pill(text: String, color: Color, filled: Boolean = false, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(3.dp)
    Box(
        modifier.clip(shape).background(if (filled) color else color.copy(alpha = 0.16f), shape)
            .border(1.dp, color.copy(alpha = 0.8f), shape).padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(text.uppercase(), color = if (filled) P.bg else color, fontSize = 10.sp, lineHeight = 10.sp, style = CenteredText, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em, maxLines = 1)
    }
}

@Composable
fun TokenBadge(glyph: String, mine: Boolean, size: Dp = 28.dp, dim: Boolean = false) {
    val a = if (dim) 0.5f else 1f
    Box(
        Modifier.size(size).clip(CircleShape).background(SideColors.side(mine).copy(alpha = a), CircleShape)
            .border(2.dp, P.bone.copy(alpha = a), CircleShape),
        contentAlignment = Alignment.Center,
    ) { Text(glyph, color = P.bone, fontWeight = FontWeight.Bold, fontSize = (size.value * 0.48f).sp, lineHeight = (size.value * 0.48f).sp, style = CenteredText) }
}

@Composable
fun TacticalButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = P.brass, filled: Boolean = true, enabled: Boolean = true) {
    val shape = RoundedCornerShape(4.dp)
    Box(
        modifier.heightIn(min = 48.dp).clip(shape)
            .background(if (!enabled) P.slate else if (filled) color else Color.Transparent, shape)
            .border(1.dp, if (enabled) color else P.muted, shape)
            .choice(enabled, onClick).padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text.uppercase(), color = if (!enabled) P.muted else if (filled) P.bg else color,
            fontWeight = FontWeight.Bold, letterSpacing = 0.06.em, fontSize = 13.sp, maxLines = 1,
        )
    }
}
