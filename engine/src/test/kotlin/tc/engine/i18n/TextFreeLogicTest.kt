package tc.engine.i18n

import tc.engine.data.*
import tc.engine.play.LogText
import tc.engine.roster.*
import tc.engine.rules.*
import tc.engine.sim.*
import kotlin.test.*

/** APP-64 L0: what used to be decided by reading an English text is decided by an id, a flag or a marker. */
class TextFreeLogicTest {
    private val data = TestShared.data

    @Test fun `log lines are told apart by their markers and the names found by their tags`() {
        assertEquals(LogText.Kind.HEADING, LogText.kind("--- Turn 2: el bando A")); assertEquals(LogText.Kind.HEADING, LogText.kind("=== Fin"))
        assertEquals(LogText.Kind.DETAIL, LogText.kind("  queda Down")); assertEquals(LogText.Kind.LINE, LogText.kind("Yeoman carga"))
        assertEquals("Turn 2", LogText.heading("--- Turn 2"))
        val names = mapOf(3 to "Brazen Bull", 12 to "Yeoman")
        assertEquals(listOf(LogText.Span("El bando gasta 2 de "), LogText.Span("Brazen Bull", 3), LogText.Span(" contra "), LogText.Span("Yeoman", 12), LogText.Span(": -2")),
            LogText.spans("El bando gasta 2 de Brazen Bull#3(A) contra Yeoman#12(B): -2", names::get))
        assertEquals(listOf(LogText.Span("sin nombres")), LogText.spans("sin nombres", names::get))
    }

    @Test fun `a warband over budget is a budget problem and nothing else is`() {
        val ps = Rosters.validate(data, Roster("t", mapOf("praetor" to 5), 10, null, 0)).filter { it.severity == Severity.ERROR }
        assertEquals(ps.filter { it.text.startsWith("Over ") }, ps.filter { it.budget })
        assertTrue(ps.any { it.budget }); assertTrue(ps.any { !it.budget }, "$ps")
    }

    @Test fun `swapping armour or headgear is no problem, a second item in full hands is`() {
        val worn = data.models.values.first { m -> m.gear.any { "ARMOUR" in data.rules[it]?.tags.orEmpty() } && Loadout.problems(data, m).isEmpty() && !Rosters.fullyFixed(m) }
        val other = data.rules.values.first { "ARMOUR" in it.tags && it.id !in worn.gear && Loadout.problems(data, data.model("${worn.id}+${it.id}")).any { p -> "armour" in p } }
        assertNull(Loadout.whyNot(data, worn, other.id))
    }

    @Test fun `the resolver marks the armour lines the attack's keywords come from`() {
        val w = data.weapons.values.first { w -> w.effects.any { it.stat == Stat.IGNORE_ARMOUR && it.conditions.isEmpty() } }
        val r = Resolver.resolve(data, AttackContext("yeoman", w.id, "yeoman", profile = w, enforceLoadout = false))
        assertTrue(r.lines.any { it.line.mark == LineMark.IGNORE_ARMOUR }); assertTrue("IGNORE ARMOUR" in attackKeywords(w, r))
        val e = Explain.attack("t", emptyList(), r, tc.engine.dice.Attacks.exact(r.spec))
        assertEquals(listOf(SectionKind.HIT, SectionKind.INJURY, SectionKind.ARMOUR, SectionKind.RESULT), e.sections.map { it.kind })
    }

    @Test fun `the AI borrows the strongest effect by what it does`() {
        val g = Simulator.newGameUndeployed(data, TestShared.cache, Warband("a", listOf("yeoman")), Warband("b", listOf("yeoman")), true)
        fun o(label: String, stat: Stat? = null, n: Int = 1, vararg tags: String) = GameState.Mercurial(label, tags.toList(), if (stat == null) emptyList() else listOf(Effect(stat, n)))
        val crit = o("Arma: Crítico", Stat.CRIT_BONUS, 1, "CRITICAL"); val fire = o("Arma: Fuego", null, 1, "FIRE")
        val dice = o("Arma: dados", Stat.INJ_DICE, 2); val ignore = o("Arma: ignora", Stat.IGNORE_ARMOUR)
        assertEquals(3, g.autoMercurial(listOf(crit, fire, dice, ignore))); assertEquals(2, g.autoMercurial(listOf(crit, fire, dice))); assertEquals(1, g.autoMercurial(listOf(crit, fire)))
        assertEquals(-1, g.autoMercurial(emptyList()))
    }
}
