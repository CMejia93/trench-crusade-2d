package tc.engine.i18n

import java.io.File
import tc.engine.data.Cond
import tc.engine.data.Effect
import tc.engine.data.Scope
import tc.engine.data.Stat
import tc.engine.rules.AttackContext
import tc.engine.rules.Resolver
import tc.engine.sim.AreaRole
import tc.engine.sim.DiceStep
import tc.engine.sim.RollEvent
import tc.engine.sim.RollText
import tc.engine.sim.TestShared
import tc.engine.sim.Tone
import tc.engine.sim.legalActions
import tc.engine.sim.notSimulatedRolls
import tc.engine.sim.startTurn
import tc.engine.sim.beginActivation
import kotlin.test.*

/** APP-64 L2b (APP-68, APP-71): a roll's ids stay English for the code, its words are the player's; the breakdowns and area rows read in Spanish too. */
class RollTextTest {
    private val placeholder = Regex("\\{[A-Za-z]")

    @Test fun `in English every roll word is its id`() {
        val en = Tr.catalog(Lang.EN)
        assertEquals(emptyList(), en.filterKeys { it.startsWith("roll.") && it != "roll.of_side" }.filter { (k, v) -> RollText.keyOf(v) != k }.keys.toList())
        for (id in listOf("HIT", "HIT - OUT OF ACTION", "FAILED - ACTIVATION ENDS")) assertEquals(id, RollText.word(id))
        assertEquals("INJURY - Yeoman (falls 6\")", RollText.title("INJURY - Yeoman (falls 6\")"))
    }

    @Test fun `a roll in Spanish shows its words and names in Spanish and keeps its ids`() = Tr.with(Lang.ES) {
        val yeoman = Names.modelNamed("Yeoman"); val rifle = Names.weaponNamed("Bolt-Action Rifle")
        assertNotEquals("Bolt-Action Rifle", rifle)
        assertEquals("CARRERA ARRIESGADA - $yeoman", RollText.title("RISKY DASH - Yeoman"))
        assertEquals("$rifle -> $yeoman", RollText.title("Bolt-Action Rifle -> Yeoman"))
        assertEquals("HERIDA - $yeoman (cae 6\")", RollText.title("INJURY - Yeoman (cae 6\")"))
        assertEquals("MORAL - bando A", RollText.title("MORALE - side A"))
        assertEquals("IMPACTO CRÍTICO - FUERA DE COMBATE", RollText.word("CRIT HIT - OUT OF ACTION"))
        assertEquals("IMPACTO - TOUGH: FUERA -> DERRIBADO", RollText.word("HIT - TOUGH: OUT -> DOWN"))
        assertEquals("FRACASO - FIN DE ACTIVACIÓN", RollText.word("FAILED - ACTIVATION ENDS"))
        val st = DiceStep("INJURY", listOf(3, 4), listOf(true, true), 0, 0, 7, "DOWN", Tone.WARN)
        val e = RollEvent(1, 1, "Bolt-Action Rifle -> Yeoman", 0, 1, listOf(st), "HIT - DOWN", Tone.WARN)
        assertEquals(listOf("INJURY", "DOWN", "HIT - DOWN"), listOf(st.label, st.verdict, e.outcome))
        assertEquals(listOf("HERIDA", "DERRIBADO", "IMPACTO - DERRIBADO"), listOf(st.labelText, st.verdictText, e.outcomeText))
    }

    /** The literals of every roll the simulation makes: a new one without its Spanish fails here. */
    @Test fun `every roll id written in the code has its words`() {
        val dir = listOf(File("src/main/kotlin/tc/engine/sim"), File("engine/src/main/kotlin/tc/engine/sim")).first { it.isDirectory }
        val code = dir.listFiles()!!.filter { it.extension == "kt" }.flatMap { it.readLines() }
        val ids = LinkedHashSet<String>()
        val str = Regex("\"([^\"]*)\"")
        for (l in code) {
            Regex("successStep\\(\"([^\"]+)\"").findAll(l).forEach { ids += it.groupValues[1] }
            Regex("riskySuccess\\(.*?, \"([^\"]+)\"\\)").findAll(l).forEach { ids += it.groupValues[1] }
            Regex("add\\(\"(RISKY [A-Z ]+|DEFUSE MINE)\"").findAll(l).forEach { ids += it.groupValues[1] }
            if (Regex("(^|[^A-Za-z.])emit\\(").containsMatchIn(l) && "fun emit" !in l) {
                Regex("emit\\(\"([A-Z][A-Z ]+) (?:-|->) ").find(l)?.let { ids += it.groupValues[1] }
                val tail = l.substringAfter("), if (", l.substringAfter("steps, ", ""))
                str.findAll(tail).map { it.groupValues[1] }.filter { it.length > 1 && it == it.uppercase() && '$' !in it && it != " - " }.forEach { ids += it }
            }
        }
        assertTrue(ids.size > 50, "${ids.size} found: $ids")
        assertEquals(emptyList(), ids.filter { RollText.keyOf(it) !in Tr.catalog(Lang.EN) }, "no roll.* text")
    }

    /** The conditions of a modifier ("when ranged and target in cover") and the cover line of an attack's breakdown. */
    @Test fun `a breakdown line says when it applies in the player's language`() {
        val data = TestShared.data
        val eff = Effect(stat = Stat.HIT_DICE, amount = 1, scope = Scope.ATTACKING, conditions = listOf(Cond.RANGED, Cond.TARGET_IN_COVER))
        fun labels() = Resolver.resolve(data, AttackContext("yeoman", "bolt-action-rifle", "yeoman", targetInCover = true, extraEffects = listOf(eff), enforceLoadout = false)).lines.map { it.line.label }
        assertTrue("to-hit dice when ranged and target in cover" in labels() && "Target in cover" in labels(), "${labels()}")
        Tr.with(Lang.ES) {
            val es = labels()
            assertTrue(es.any { it.endsWith("(a distancia y objetivo en cobertura)") } && "Objetivo en cobertura" in es, "$es")
            assertTrue(es.none { placeholder.containsMatchIn(it) || " when " in it })
        }
        for (c in Cond.entries) assertTrue("resolver.cond.${c.name.lowercase()}" in Tr.catalog(Lang.EN), "$c")
    }

    @Test fun `why a model is caught by an area reads in Spanish`() {
        assertEquals(listOf("target", "in the blast", "markers, no roll"), listOf(AreaRole.TARGET, AreaRole.BLAST, AreaRole.MARKERS).map { it.text })
        val en = AreaRole.entries.map { it.text }
        Tr.with(Lang.ES) { AreaRole.entries.forEachIndexed { i, r -> assertNotEquals(en[i], r.text, "$r"); assertFalse(r.text.startsWith("area.")) } }
    }

    /** The panel's "not simulated" rows come from the English book text, under either language (it once searched it for translated words). */
    @Test fun `rules not simulated are found in both languages`() {
        assertTrue(tc.engine.sim.namesUnplayedRoll("A Risky Success Roll; on a Success it moves. Not simulated."))
        assertFalse(tc.engine.sim.namesUnplayedRoll("A Risky Success Roll; on a Success it moves."))
        assertFalse(tc.engine.sim.namesUnplayedRoll("It cannot be deployed there. Not simulated."))
        val data = TestShared.data
        for (m in data.models.values) {
            val w = tc.engine.sim.Warband("t", listOf(m.id))
            val g = tc.engine.sim.Simulator.newGame(data, TestShared.cache, w, w, true, tc.engine.dice.SeededRng(1))
            val model = g.models[0]
            g.startTurn(tc.engine.dice.SeededRng(1)); g.beginActivation(model)
            val en = g.notSimulatedRolls(model).map { it.first }
            assertEquals(en.size, Tr.with(Lang.ES) { g.notSimulatedRolls(model).size }, m.id)
            // DOCS-16: no rule is listed as not simulated while its ACTION is offered
            val offered = g.legalActions().filterIsInstance<tc.engine.sim.Action.Cast>().map { data.rules[it.spell]?.name ?: it.spell }
            assertEquals(emptyList(), en.filter { n -> offered.any { it in n } }, m.id)
        }
    }
}
