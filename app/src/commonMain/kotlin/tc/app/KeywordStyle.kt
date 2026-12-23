package tc.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** APP-198: what a keyword is about, by colour. Each reads on [P.slate] and is apart from both side colours (KeywordStyleTest). */
internal enum class KeywordGroup(val color: Color) {
    RANK(Color(0xFFE9C45A)),
    FACTION(Color(0xFFEAE0CC)),
    DAMAGE(Color(0xFFFF6B5E)),
    PROTECTION(Color(0xFF8CC56B)),
    MOVEMENT(Color(0xFF5FD0C5)),
    HANDLING(Color(0xFFB3A6C6)),
}

/** What is drawn over a keyword's icon: a slash for NEGATE, an arrow through it for IGNORE. */
internal enum class KeywordMark { NONE, NEGATE, IGNORE }

/** APP-198: how a keyword is shown: its colour and its drawing ([KeywordIcons], by name). */
internal data class KeywordStyle(val group: KeywordGroup, val icon: String, val mark: KeywordMark = KeywordMark.NONE) {
    companion object {
        /** The icons of each group; an icon's name is its keyword in lower case with dashes. */
        private val GROUPS: Map<String, KeywordGroup> = listOf(
            KeywordGroup.RANK to "elite,leader,mercenary,strong,tough,fireteam",
            KeywordGroup.FACTION to "sultanate,the-court,new-antioch,pilgrim,heretic,black-grail,demonic,artificial,golem",
            KeywordGroup.DAMAGE to "fire,gas,shrapnel,critical,deadly,blast,cleave,armour-piercing,fear,infection-markers,flamethrower,injury,dice",
            KeywordGroup.PROTECTION to "cover,block,shield,regenerate,impervious,blessed",
            KeywordGroup.MOVEMENT to "flying,infiltrator,skirmisher",
            KeywordGroup.HANDLING to "heavy,cumbersome,reload,risky,fumble,unpromotable,limited-potential,assault,automatic,scatter,deployable,consumable,innate,bayonet-lug,shield-combo,impassable-terrain",
        ).flatMap { (g, names) -> names.split(',').map { it to g } }.toMap()

        /** Other spellings in the data. */
        private val ALIASES = mapOf("injury-dice" to "injury", "injury-modifier" to "injury", "long" to "long-range", "alchemical-fire" to "fire")

        private val LEADING = Regex("^(/\\d+\"|[+\\-\u2212]\\d+)\\s+")
        private val TRAILING = Regex("\\s+\\d+\"?$")

        /** The style of a keyword as the data prints it ("CLEAVE 2", "Blast 3\"", "+1 Dice"); null: it has none (a range, a hand, a weapon's type). */
        fun of(keyword: String): KeywordStyle? {
            val word = keyword.trim().lowercase()
            val name = word.replace(LEADING, "").replace(TRAILING, "").replace(' ', '-')
            fun icon(n: String): String? = (ALIASES[n] ?: n).takeIf { it in KeywordIcons.all }
            for (verb in listOf("negate-", "ignores-", "ignore-")) if (name.startsWith(verb)) {
                val of = icon(name.removePrefix(verb)) ?: return null
                return if (verb == "negate-") KeywordStyle(KeywordGroup.PROTECTION, of, KeywordMark.NEGATE)
                else KeywordStyle(if (of == "off-hand" || of == "defended-obstacle") KeywordGroup.HANDLING else KeywordGroup.DAMAGE, of, KeywordMark.IGNORE)
            }
            val less = word.startsWith("-") || word.startsWith("\u2212")
            return when {
                // armour takes from the injury roll of a hit on its bearer; fewer dice are a drawback of the weapon itself
                less && name == "injury-modifier" -> KeywordStyle(KeywordGroup.PROTECTION, "injury")
                less && (name == "injury-dice" || name == "dice") -> KeywordStyle(KeywordGroup.HANDLING, icon(name)!!)
                else -> icon(name)?.let { i -> GROUPS[i]?.let { KeywordStyle(it, i) } }
            }
        }
    }
}

/** The paths of an icon and of the marks, parsed once. */
internal object KeywordPaths {
    private val cache = HashMap<String, Path>()
    fun path(d: String, evenOdd: Boolean = false): Path = cache.getOrPut(if (evenOdd) "$d*" else d) { PathParser().parsePathString(d).toPath().apply { if (evenOdd) fillType = PathFillType.EvenOdd } }

    const val SLASH = "M3 21L21 3"
    /** The gap left on both sides of a mark, so it stays apart from the icon in the one colour. */
    const val SLASH_GAP = "M-0.1 19.9L19.9 -0.1L24.1 4.1L4.1 24.1Z"
    const val ARROW = "M1.2 12H18"
    const val ARROW_HEAD = "M16.5 7L23 12L16.5 17Z"
    const val ARROW_GAP = "M0 9H14.5V4L25 12L14.5 20V15H0Z"
}

private val ROUND_LINE = Stroke(2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
private val MARK_LINE = Stroke(2.4f, cap = StrokeCap.Round)

/** Draws the icon of [style] over the whole canvas, in its group's colour. */
private fun DrawScope.keywordIcon(style: KeywordStyle) {
    val icon = KeywordIcons.all.getValue(style.icon)
    val color = style.group.color
    fun DrawScope.base() {
        if (icon.fill.isNotEmpty()) drawPath(KeywordPaths.path(icon.fill, evenOdd = true), color)
        if (icon.line.isNotEmpty()) drawPath(KeywordPaths.path(icon.line), color, style = ROUND_LINE)
    }
    scale(size.width / 24f, size.height / 24f, pivot = Offset.Zero) {
        when (style.mark) {
            KeywordMark.NONE -> base()
            KeywordMark.NEGATE -> {
                clipPath(KeywordPaths.path(KeywordPaths.SLASH_GAP), ClipOp.Difference) { base() }
                drawPath(KeywordPaths.path(KeywordPaths.SLASH), color, style = MARK_LINE)
            }
            KeywordMark.IGNORE -> {
                clipPath(KeywordPaths.path(KeywordPaths.ARROW_GAP), ClipOp.Difference) { base() }
                drawPath(KeywordPaths.path(KeywordPaths.ARROW), color, style = MARK_LINE)
                drawPath(KeywordPaths.path(KeywordPaths.ARROW_HEAD), color)
            }
        }
    }
}

@Composable
private fun KeywordIconView(style: KeywordStyle, size: Dp) = Canvas(Modifier.size(size).testTag("keyword.icon")) { keywordIcon(style) }

private val KEYWORD_SHAPE = RoundedCornerShape(4.dp)

/** APP-198: a keyword as its icon and its word in its group's colour, always both, so the colour is never the only sign; one with no style is its word in grey. */
@Composable
internal fun KeywordChip(keyword: String, modifier: Modifier = Modifier) {
    val style = KeywordStyle.of(keyword)
    if (style == null) {
        Text(keyword, color = P.ash, fontSize = 10.sp, lineHeight = 14.sp, maxLines = 1, modifier = modifier.padding(vertical = 2.dp).testTag("keyword"))
        return
    }
    val c = style.group.color
    Row(
        modifier.background(c.copy(alpha = 0.08f), KEYWORD_SHAPE).border(1.dp, c.copy(alpha = 0.45f), KEYWORD_SHAPE).padding(horizontal = 4.dp, vertical = 2.dp).testTag("keyword"),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        KeywordIconView(style, 14.dp)
        Text(keyword, color = c, fontSize = 10.sp, lineHeight = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

/** Keywords as chips that wrap. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun KeywordChips(keywords: List<String>, modifier: Modifier = Modifier) =
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) { keywords.forEach { KeywordChip(it) } }
