package tc.app

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import tc.engine.data.ItemInfo
import tc.engine.i18n.Tr
import kotlin.math.sqrt

/** APP-198 (docs/plans/2026-12-22-app-196-198-status-panels-and-keywords.md): every keyword has a colour and a drawing. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-port")
class KeywordStyleTest {
    @get:Rule val rule = createComposeRule()

    /** Ranges, hands and weapon types stay text; "Negate" and "Range" alone are cut words of the data. */
    private val plain = Regex("Range( .*)?|Melee(/.*)?|[12]-Handed|Two-handed|Held|Headgear|Pistol|Shotgun|Grenade|Armour|Special|Ammunition \\(.*\\)|Negate")

    private fun json(name: String): JsonObject = Json.parseToJsonElement(File("../engine/src/main/resources/data/v1.1/$name").readText()).jsonObject
    private fun strings(a: JsonArray?) = a.orEmpty().map { it.jsonPrimitive.content }

    private val ofModels: Set<String> by lazy { Holder.data.models.values.flatMap { it.keywords }.toSet() }
    private val granted: Set<String> by lazy { Holder.data.rules.values.flatMap { it.tags }.filter { it.startsWith("KEYWORD:") }.map { it.removePrefix("KEYWORD:") }.toSet() }
    private val ofItems: Set<String> by lazy { json("item-info.json").getValue("items").jsonObject.values.flatMap { strings(it.jsonObject["keywords"]?.jsonArray) }.toSet() }

    @Test fun everyKeywordHasAStyle() {
        assertTrue("found: ${ofModels.size}, ${granted.size}, ${ofItems.size}", ofModels.size > 20 && granted.size > 10 && ofItems.size > 60)
        assertEquals("no style", emptyList<String>(), (ofModels + granted + ofItems.filterNot { plain.matches(it) }).filter { KeywordStyle.of(it) == null })
        assertEquals("these stay text", emptyList<String>(), ofItems.filter { plain.matches(it) && KeywordStyle.of(it) != null })
    }

    @Test fun numbersCaseVerbsAndSignsAreRead() {
        assertEquals(KeywordStyle(KeywordGroup.DAMAGE, "cleave"), KeywordStyle.of("CLEAVE 2"))
        assertEquals(KeywordStyle.of("BLAST"), KeywordStyle.of("Blast 3\""))
        assertEquals(KeywordStyle(KeywordGroup.HANDLING, "assault"), KeywordStyle.of("/24\" Assault"))
        assertEquals(KeywordStyle(KeywordGroup.PROTECTION, "gas", KeywordMark.NEGATE), KeywordStyle.of("NEGATE GAS"))
        assertEquals(KeywordStyle(KeywordGroup.DAMAGE, "long-range", KeywordMark.IGNORE), KeywordStyle.of("Ignore Long"))
        assertEquals(KeywordStyle(KeywordGroup.DAMAGE, "dice"), KeywordStyle.of("+1 DICE"))
        assertEquals("armour lowers the injury", KeywordGroup.PROTECTION, KeywordStyle.of("-1 Injury Modifier")!!.group)
        assertEquals("fewer dice are a drawback", KeywordGroup.HANDLING, KeywordStyle.of("-1 Injury Dice")!!.group)
        assertNull(KeywordStyle.of("BAGPIPES")); assertNull(KeywordStyle.of("NEGATE BAGPIPES"))
    }

    /** KeywordIcons.kt is what tools/keyword_icons.py makes of the SVG files, and every path has a shape on the grid. */
    @Test fun everyIconParsesAndMatchesItsDrawing() {
        val svgs = File("../tools/icons/keywords").listFiles { f -> f.extension == "svg" }!!.associate { f ->
            val paths = Regex("<path[^>]*>").findAll(f.readText()).map { it.value }.toList()
            val (line, fill) = paths.partition { "fill=\"none\"" in it }
            fun d(l: List<String>) = l.joinToString("") { Regex("\\bd=\"([^\"]*)\"").find(it)!!.groupValues[1] }
            f.nameWithoutExtension to (d(fill) to d(line))
        }
        assertEquals("run python3 tools/keyword_icons.py", svgs, KeywordIcons.all.mapValues { it.value.fill to it.value.line })
        for ((name, icon) in KeywordIcons.all) for (d in listOf(icon.fill, icon.line).filter { it.isNotEmpty() }) {
            val b = KeywordPaths.path(d).getBounds()
            assertTrue("$name is empty", b.width > 0f || b.height > 0f)   // a straight line has no width or no height
            assertTrue("$name leaves the grid: $b", b.left >= -0.5f && b.top >= -0.5f && b.right <= 24.5f && b.bottom <= 24.5f)
        }
    }

    private fun contrast(a: Color, b: Color): Float { val (hi, lo) = listOf(a.luminance(), b.luminance()).sortedDescending(); return (hi + 0.05f) / (lo + 0.05f) }
    private fun dist(a: Color, b: Color): Double { val r = (a.red - b.red) * 255.0; val g = (a.green - b.green) * 255.0; val c = (a.blue - b.blue) * 255.0; return sqrt(r * r + g * g + c * c) }

    @Test fun everyColourReadsAndIsApartFromTheSidesAndTheOthers() {
        for (g in KeywordGroup.entries) {
            assertTrue("$g on a card: ${contrast(g.color, P.slate)}", contrast(g.color, P.slate) >= 4.5f)
            for (side in listOf("blue", "orange")) assertTrue("$g vs $side", dist(g.color, SideColors.of(side).color) >= 50.0)
            for (o in KeywordGroup.entries) if (g < o) assertTrue("$g vs $o", dist(g.color, o.color) >= 50.0)
        }
    }

    /** Icon and word together; one with no style is its word alone. Drawn whole, marks included. */
    @Test fun aChipHasItsIconAndItsWord() {
        rule.setContent { TcTheme { KeywordChips(listOf("ELITE", "NEGATE FIRE", "IGNORE ARMOUR", "BAGPIPES")) } }
        rule.waitForIdle()
        assertEquals(4, rule.onAllNodesWithTag("keyword", useUnmergedTree = true).fetchSemanticsNodes().size)
        assertEquals("BAGPIPES has none", 3, rule.onAllNodesWithTag("keyword.icon", useUnmergedTree = true).fetchSemanticsNodes().size)
        for (w in listOf("ELITE", "NEGATE FIRE", "IGNORE ARMOUR", "BAGPIPES")) assertEquals(w, 1, rule.onAllNodesWithText(w, useUnmergedTree = true).fetchSemanticsNodes().size)
    }

    /** The card's Keywords row is chips, its ranges and hands plain words. */
    @Test fun anItemsCardShowsItsKeywordsAsChips() {
        val row = ItemInfo.rows(Holder.data, "satchel-charge").single { it.label == Tr.t("info.keywords") }
        assertEquals(row.value, row.keywords.joinToString(", "))
        rule.setContent { TcTheme { androidx.compose.foundation.layout.Column { ItemRows(Holder.data, "satchel-charge") } } }
        rule.waitForIdle()
        assertEquals(row.keywords.size, rule.onAllNodesWithTag("keyword", useUnmergedTree = true).fetchSemanticsNodes().size)
        assertEquals(row.keywords.count { KeywordStyle.of(it) != null }, rule.onAllNodesWithTag("keyword.icon", useUnmergedTree = true).fetchSemanticsNodes().size)
    }
}
