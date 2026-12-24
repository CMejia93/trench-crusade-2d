package tc.engine.data

import tc.engine.i18n.Lang
import tc.engine.i18n.Names
import tc.engine.i18n.Tr
import tc.engine.play.StatusEffects
import tc.engine.rules.AttackContext
import tc.engine.rules.Calculator
import tc.engine.rules.Explain
import tc.engine.rules.ExplainLine
import tc.engine.rules.ExplainRefs
import tc.engine.rules.ExplainSection
import tc.engine.rules.Explanation
import tc.engine.sim.TestShared
import java.io.File
import kotlin.test.*

/** APP-66 "View in book": every weapon, item, rule, model and printed ability names the V1.1 book page that defines it (`book-refs.json`). */
class BookRefTest {
    private val data = TestShared.data
    /** The PDF pages of each book of the Library (the app's LibraryStoreTest checks that the ids are the catalog's). */
    private val pages = mapOf("rulebook" to 98, "quickstart" to 4, "prussia" to 75, "heretic-legions" to 16, "naval-raiders" to 79, "mercenaries" to 14,
        "sacred-affliction" to 89, "court" to 42, "black-grail" to 18, "new-antioch" to 18, "sultanate" to 26, "trench-pilgrims" to 17)
    private val file = BookRefs.file

    @Test fun `every page is a page of a Library book`() {
        assertEquals(pages.keys, BookRefs.SHORT.keys)
        val all = file.items + file.models + file.abilities
        assertTrue(all.size > 800, "${all.size}")
        assertEquals(emptyList(), all.filter { (_, r) -> r.page !in 1..(pages[r.book] ?: 0) }.map { "${it.key}: ${it.value}" })
    }

    @Test fun `every weapon, item, rule and model has its page`() {
        assertEquals(emptyList(), (data.weapons.keys + data.rules.keys).filter { BookRefs.item(it) == null && "item:$it" !in file.none })
        assertEquals(emptyList(), data.models.keys.filter { BookRefs.model(it) == null && "model:$it" !in file.none })
        assertEquals(emptyList(), data.models.keys.flatMap { m -> ModelInfo.abilities(m).map { "$m/${it.name}" } }.filter { it !in file.abilities && "ability:$it" !in file.none })
        assertEquals(emptyList(), file.none.filter { it.value.isBlank() }.keys.toList(), "a missing page needs its reason")
    }

    @Test fun `no page is kept for something that is gone`() {
        val texts = setOf("blood-markers", "blessing-markers", "infection-markers", "sin-markers", "diving-charge", "tough-keyword", "dug-in", "bagpipes-aura")   // rule texts with no rule entry
        assertEquals(emptySet(), file.items.keys - data.weapons.keys - data.rules.keys - texts)
        assertEquals(emptySet(), file.models.keys - data.models.keys)
        assertEquals(emptySet(), file.abilities.keys - data.models.keys.flatMap { m -> ModelInfo.abilities(m).map { "$m/${it.name}" } }.toSet())
    }

    @Test fun `known pages`() {
        assertEquals("Court p.9", BookRefs.item("torture-instrument").toString())            // Torture Instrument
        assertEquals("Rulebook p.37", BookRefs.item("trench-club").toString())
        assertEquals("Mercenaries p.12", BookRefs.item("sworn-brethren").toString())
        assertEquals("Sultanate p.15", BookRefs.item("teeth-and-claws").toString())          // the Lion of Jabir's, not the Trench Companion's (Rulebook p.74)
        assertEquals(BookRef("court", 10), BookRefs.model("praetor+fear-upgrade"))
        assertEquals("Procession p.11", BookRefs.ability("lazarist-castigator", "Punishing Millstones").toString())
    }

    @Test fun `the card, the profile and the status effects carry the page`() {
        val row = ItemInfo.rows(data, "torture-instrument").single { it.src != null }
        assertEquals("Source" to "Court p.9", row.label to row.value)
        Tr.with(Lang.ES) { assertEquals("Fuente", ItemInfo.rows(data, "torture-instrument").single { it.src != null }.label) }
        for (m in data.models.keys) for (a in ModelInfo.profile(data, data.model(m)))
            assertTrue(a.src != null || "ability:$m/${a.name}" in file.none, "$m: ${a.name}")
        assertEquals(emptyList(), StatusEffects.SOURCES.keys.filter { StatusEffects.source(it) == null })
    }

    /** An explanation opens the card of an ability too: its own text, no price, "Ability". */
    @Test fun `the card of an ability reads as one`() {
        val rows = ItemInfo.rows(data, "corpulent").associate { it.label to it.value }
        assertEquals("Ability", rows["Category"]); assertNull(rows["Cost"]); assertTrue("-2 DICE to Injury Rolls" in rows["Rules"]!!, "$rows") // Black Grail p.16
        val printed = ItemInfo.rows(data, "mubarizun").associate { it.label to it.value }
        assertTrue("TOUGH" in printed["Rules"]!!, "$printed")
    }

    @Test fun `an attack's explanation carries its weapon and its ability`() {
        // Yüzbaşı with a Great Hammer/Maul against a TOUGH target: the weapon's own effects and Mubarizun (Sultanate p.11)
        val c = AttackContext("yuzbasi", "great-hammer-maul", "brazen-bull", enforceLoadout = false)
        val refs = Calculator.duel(data, c).resolved.lines.mapNotNull { it.line.ref }.toSet()
        assertTrue("great-hammer-maul" in refs && "mubarizun" in refs, "$refs")
        val e = Calculator.duel(data, c).let { ExplainRefs(data).fill(Explain.attack("t", emptyList(), it.resolved, it.odds)) }
        val all = e.sections.flatMap { it.lines }.mapNotNull { it.ref }
        assertTrue(all.containsAll(listOf("great-hammer-maul", "mubarizun")))
        assertEquals(emptyList(), all.filter { ItemInfo.rows(data, it).isEmpty() })
    }

    /** The labels of the modifiers (`mod.`) that the engine asks for, with the names it puts in them, in the language of now; a number reads as 2. */
    private fun modLabels(): List<Pair<String, String>> {
        val src = listOf(File("src/main/kotlin/tc/engine/sim"), File("engine/src/main/kotlin/tc/engine/sim")).first { it.isDirectory }
        val call = Regex("Tr\\.[tn]\\(\"(mod\\.[a-z_]+)\"((?:[^()]|\\([^()]*\\))*)\\)"); val arg = Regex("\"(\\w+)\" to (?:Names\\.(\\w+)\\(\"([^\"]+)\"\\))?")
        return src.listFiles()!!.filter { it.extension == "kt" }.sortedBy { it.name }.flatMap { call.findAll(it.readText()).toList() }.map { c ->
            val args = arg.findAll(c.groupValues[2]).associate { a ->
                val name = a.groupValues[3]
                a.groupValues[1] to when (a.groupValues[2]) { "rule" -> Names.rule(name); "heading" -> Names.heading(name); "modelNamed" -> Names.modelNamed(name); "weaponNamed" -> Names.weaponNamed(name); "" -> "2"; else -> error(c.value) }
            }
            val texts = Tr.catalog(Tr.lang); val key = c.groupValues[1]
            key to Tr.fill(texts[key] ?: texts.getValue("$key.many"), args + ("n" to "2"))
        }
    }

    /** APP-230: a modifier opens the same card in Spanish as in English. */
    @Test fun `the label of a modifier finds its rule in both languages`() {
        val en = modLabels(); val inEnglish = ExplainRefs(data).let { r -> en.map { r.find(it.second) } }
        val (es, inSpanish) = Tr.with(Lang.ES) { modLabels().let { l -> l to ExplainRefs(data).let { r -> l.map { r.find(it.second) } } } }
        assertEquals(Tr.catalog(Lang.EN).keys.filter { it.startsWith("mod.") }.map { it.removeSuffix(".one").removeSuffix(".many") }.toSet(), en.map { it.first }.toSet(), "each label is asked for with its names written there")
        assertEquals(emptyList(), (en + es).filter { '{' in it.second })
        assertTrue(inEnglish.count { it != null } > 25, "$inEnglish")
        assertEquals(emptyList(), en.indices.filter { inEnglish[it] != null && inEnglish[it] != inSpanish[it] }.map { "${en[it].second}: ${inEnglish[it]}; ${es[it].second}: ${inSpanish[it]}" })
    }

    @Test fun `a line that only names its rule finds it`() {
        val r = ExplainRefs(data)
        assertEquals("overwhelming-horde", r.find("Overwhelming Horde: 2 other friendly model(s) within 3\""))
        assertEquals("infected-proboscis", r.find("Infected Proboscis"), "the ability, not its attack profile")
        assertEquals("slow-and-creeping", r.find("Slow and Creeping: the target is making a Retreat"))
        assertEquals("marksmanship-iron-wall", r.find("Elevated position (3\" or more above the target), Marksmanship of the Iron Wall (+2 instead of +1)"))
        for (none in listOf("", "Long Range (beyond half the Range)", "Target in Cover", "Attacker is Down", "Slowly", "Rolled 4, 5")) assertNull(r.find(none), none)
        // an id the data does not have (an attack profile of its own) gives no card
        val e = r.fill(Explanation("t", "", listOf(ExplainSection("s", listOf(ExplainLine("x", ref = "no-such-id"))))))
        assertNull(e.sections[0].lines[0].ref)
    }
}
