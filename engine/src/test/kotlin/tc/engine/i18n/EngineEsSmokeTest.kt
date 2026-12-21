package tc.engine.i18n

import tc.engine.data.*
import tc.engine.dice.SeededRng
import tc.engine.roster.*
import tc.engine.rules.*
import tc.engine.sim.*
import org.junit.jupiter.api.Tag
import kotlin.test.*

/** APP-64 L2 and L2b: the engine's own texts run in Spanish with no text missing, no placeholder left over and no English sentence or roll word in the log. */
class EngineEsSmokeTest {
    private val data = TestShared.data
    private val cache = TestShared.cache
    private val placeholder = Regex("\\{[A-Za-z][A-Za-z0-9]*\\}")

    /** Words that only an English sentence has: a Spanish text never holds one (names from the data are taken out first). */
    private val english = Regex("\\b(the|with|its|is|are|gains|takes|from|this|that|into|until|stays|fails)\\b")
    private val dataNames: List<String> by lazy {
        // Glorious Deed names are book names too (names.es.json keeps them in English); SCENARIOS-5's tables made a seeded game score The Real Killer
        (data.models.values.map { it.name } + data.weapons.values.map { it.name } + data.rules.values.map { it.name } + tc.engine.sim.Scenario.all.flatMap { it.deedVp.keys }).map { it.substringBefore(" (") }
            .filter { it.length > 3 }.sortedByDescending { it.length }
    }
    private val tag = Regex("[^#\\n]+?#\\d+\\([AB]\\)")

    private fun englishWords(line: String): List<String> {
        var s = tag.replace(line, " ")
        for (n in dataNames) if (n in s) s = s.replace(n, " ")
        return english.findAll(s.lowercase()).map { it.value }.toList()
    }

    private fun warband(faction: String) = Warband(faction, data.models.values.filter { it.faction == faction && "MERCENARY" !in it.keywords }.map { Rosters.bareKey(data, it.id) })
    private val factions = listOf("Sultanate", "Court", "New Antioch", "Trench Pilgrims", "Procession", "Heretic Legions", "Heretic Naval Raiders", "Black Grail")

    /** Quick sample (TEST-4): two factions. The other six are the slow test below. */
    @Test fun `a seeded game under Spanish has no missing text and no placeholder left`() = spanishGames(listOf(0, 1))

    @Tag("slow")
    @Test fun `seeded games of every faction under Spanish have no missing text`() = spanishGames(factions.indices.toList())

    private fun spanishGames(which: List<Int>) {
        Tr.resetMisses()
        val lines = ArrayList<String>()
        Tr.with(Lang.ES) {
            for (i in which) {
                val f = factions[i]
                val w = warband(f)
                val rng = SeededRng(500L + i)
                val log = ArrayList<String>()
                val g = Simulator.newGame(data, cache, w, w, i % 2 == 0, rng, scenario = Scenario.IX, log = log)
                Game(g, arrayOf(HeuristicAi(Personality.BALANCED), HeuristicAi(Personality.BALANCED))).play(rng)
                lines += log
            }
        }
        assertTrue(lines.size > 100, "the games wrote a log")
        assertEquals(emptyList(), lines.filter { placeholder.containsMatchIn(it) }.take(5), "placeholders left over")
        assertEquals(emptyList(), Tr.misses.toList(), "texts the log asked for that Spanish lacks")
        val eng = lines.filter { "\uD83C\uDFB2" !in it }.map { it to englishWords(it) }.filter { it.second.isNotEmpty() }.distinctBy { it.first.replace(Regex("[0-9]+"), "#") }
        assertEquals(emptyList(), eng.take(12).map { "${it.second}: ${it.first}" }, "English sentences in the Spanish log (${eng.size})")
        val rolls = lines.filter { "\uD83C\uDFB2" in it }
        assertTrue(rolls.size > 50, "the games rolled dice")
        val words = rolls.map { it to rollWords.findAll(tag.replace(it, " ")).map { w -> w.value }.toList() }.filter { it.second.isNotEmpty() }
        assertEquals(emptyList(), words.take(12).map { "${it.second}: ${it.first}" }, "English roll words in the Spanish log (${words.size})")
    }
    /** Words of a roll's title, steps, verdicts and outcome that have a Spanish one (APP-68); TOUGH, FUMBLE and the weapon Keywords stay. */
    private val rollWords = Regex("\\b(HIT|MISS|SUCCESS|FAIL|FAILED|CRITICAL|CRIT|MINOR|EFFECT|DOWN|ACTION|INJURY(?! (?:DICE|MODIFIER))|DASH|CLIMB|WIRE|TERRAIN|MORALE|PASSED|SCATTER|side|BLESSING|SHIELD|ACTIVATION)\\b")

    @Test fun `a roster with problems, the Guide and an Explanation run under Spanish`() {
        Tr.resetMisses()
        Tr.with(Lang.ES) {
            val ps = Rosters.validate(data, Roster("t", mapOf("praetor" to 5), 10, null, 0))
            assertTrue(ps.isNotEmpty())
            val texts = ps.map { it.text } + Quickstart.sections.flatMap { s -> listOf(s.title) + s.blocks.flatMap { b ->
                when (b) { is GuideBlock.Para -> listOf(b.text); is GuideBlock.Bullets -> b.items; is GuideBlock.InApp -> listOf(b.text); is GuideBlock.Table -> listOf(b.title) + b.header + b.rows.flatten() } } }
            val w = data.weapons.values.first { it.kind == WeaponKind.RANGED }
            val r = Resolver.resolve(data, AttackContext("yeoman", w.id, "yeoman", profile = w, enforceLoadout = false))
            val e = Explain.attack("t", emptyList(), r, tc.engine.dice.Attacks.exact(r.spec))
            val all = texts + e.sections.flatMap { s -> listOf(s.title, s.result.orEmpty()) + s.lines.map { it.label } }
            assertEquals(emptyList(), all.filter { placeholder.containsMatchIn(it) }.take(5))
            assertEquals(emptyList(), all.map { it to englishWords(it) }.filter { it.second.isNotEmpty() }.take(8).map { "${it.second}: ${it.first}" })
        }
        assertEquals(emptyList(), Tr.misses.toList())
    }

    @Test fun `the percentages and numbers follow the language`() {
        assertEquals("58%", Explain.pct(0.583)); assertEquals("5.0%", Explain.pct(0.05))
        Tr.with(Lang.ES) { assertEquals("58\u00a0%", Explain.pct(0.583)); assertEquals("5,0\u00a0%", Explain.pct(0.05)) }
    }

    /** What the words say never changes what the game does (APP-64): the same seeded game ends the same in both languages. */
    @Test fun `the same seeded game ends the same in English and in Spanish`() = sameGames(listOf(0))

    @Tag("slow")
    @Test fun `the same seeded games of every faction end the same in English and in Spanish`() = sameGames(factions.indices.toList())

    private fun sameGames(which: List<Int>) {
        fun play(lang: Lang, f: String, i: Int) = Tr.with(lang) {
            val w = warband(f); val rng = SeededRng(700L + i)
            val g = Simulator.newGame(data, cache, w, w, i % 2 == 0, rng, scenario = Scenario.IX, log = ArrayList())
            Game(g, arrayOf(HeuristicAi(Personality.BALANCED), HeuristicAi(Personality.BALANCED))).play(rng)
            listOf(g.winner, g.turn, g.vp.toList(), g.models.map { Triple(it.alive, it.pos, it.blood) }, g.deeds.map { it.keys.toList() })
        }
        for (i in which) assertEquals(play(Lang.EN, factions[i], i), play(Lang.ES, factions[i], i), factions[i])
    }
}
