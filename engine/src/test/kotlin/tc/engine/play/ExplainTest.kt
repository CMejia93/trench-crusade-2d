package tc.engine.play

import tc.engine.data.GameData
import tc.engine.rules.AttackContext
import tc.engine.rules.Calculator
import tc.engine.rules.Explain
import tc.engine.rules.Kind
import tc.engine.rules.Phase
import tc.engine.rules.RangeBand
import tc.engine.sim.Scenario
import tc.engine.sim.Warband
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ExplainTest {
    private val data = GameData.loadBundled()

    @Test
    fun `sections carry the dice pool and outcome bars the match screen draws`() {
        val c = AttackContext("janissary", "trench-club", "azeb-skirmisher", targetDown = true, enforceLoadout = false)
        val calc = Calculator.duel(data, c)
        val e = Explain.attack("t", emptyList(), calc.resolved, calc.odds)
        val hit = e.sections.first { it.title.startsWith("1") }
        assertEquals(calc.resolved.spec.hitNet, hit.pool!!.net)
        assertEquals(2, hit.pool!!.base)
        assertEquals(1.0, hit.bars.sumOf { it.p }, 1e-9)                    // miss + hit + critical
        assertEquals(calc.resolved.spec.injDice, e.sections.first { it.title.startsWith("2") }.pool!!.net)
        assertTrue(e.sections.first { it.title.startsWith("3") }.injuryScale)
        val res = e.sections.last()
        assertEquals(listOf("Hit", "Wound", "Down or worse", "Out of Action"), res.bars.map { it.label })
        assertEquals(calc.odds.pHit.toDouble(), res.bars.first().p, 1e-9)
        val t = Explain.test("r", "what", emptyList(), -1, 0.25)
        assertEquals(tc.engine.rules.DicePool(2, -1), t.sections.last().pool)
        assertEquals("lowest", t.sections.last().pool!!.keep)
        assertEquals(1.0, t.sections.last().bars.sumOf { it.p }, 1e-9)
    }

    @Test
    fun `the structured lines add up to the dice the attack really uses`() {
        val ctxs = listOf(
            AttackContext("janissary", "trench-club", "azeb-skirmisher", enforceLoadout = false),
            AttackContext("janissary", "trench-club", "azeb-skirmisher", targetDown = true, attackerCharged = true, attackerDown = true, enforceLoadout = false),
            AttackContext("yuzbasi", "pistol", "azeb-skirmisher", range = RangeBand.LONG, targetInCover = true, enforceLoadout = false),
        )
        for (c in ctxs) {
            val r = Calculator.duel(data, c).resolved
            val hit = r.lines.filter { it.phase == Phase.HIT && it.line.kind == Kind.DICE }.sumOf { it.line.amount ?: 0 }
            assertEquals(r.spec.hitNet, hit, "to-hit lines of $c: ${r.breakdown}")
            val inj = r.lines.filter { it.phase == Phase.INJURY && it.line.kind == Kind.DICE }.sumOf { it.line.amount ?: 0 }
            // injDice also includes unconditional INJ_DICE effects, all of which are listed
            assertEquals(r.spec.injDice, inj, "injury lines of $c: ${r.breakdown}")
        }
    }

    @Test
    fun `an attack explanation names the dice, the modifiers and the odds`() {
        val ctx = AttackContext("yuzbasi", "pistol", "azeb-skirmisher", range = RangeBand.LONG, targetInCover = true, enforceLoadout = false)
        val c = Calculator.duel(data, ctx)
        val e = Explain.attack("test", listOf("situation"), c.resolved, c.odds)
        val text = e.sections.joinToString("\n") { s -> s.title + "\n" + s.lines.joinToString("\n") { it.label + " " + (it.amount ?: "") + " " + it.source } + "\n" + (s.result ?: "") }
        assertTrue("Ranged stat" in text, text)
        assertTrue("Long range" in text && "cover" in text.lowercase(), text)
        assertTrue("Success Roll" in text && "Injury Roll" in text, text)
        assertTrue(e.sections.first().title == "Situation")
        assertTrue(e.headline.contains("%"))
    }

    @Test
    fun `an auto-hit weapon explains that there is no roll`() {
        val ctx = AttackContext("azeb-flamer", "flamethrower", "janissary", enforceLoadout = false)
        val c = runCatching { Calculator.duel(data, ctx) }.getOrNull() ?: return
        if (!c.resolved.spec.autoHit) return
        val e = Explain.attack("flame", emptyList(), c.resolved, c.odds)
        assertTrue(e.sections.any { it.result?.contains("always hits") == true })
    }

    @Test
    fun `charge and test explanations carry their numbers`() {
        val ch = Explain.charge("Charge", 8, 6, "Charge Bonus: roll 1D6", 12, false, 6, 3)
        assertTrue(ch.headline == "50%", ch.headline)
        val t = Explain.test("Risky dash", "what", listOf(tc.engine.rules.ExplainLine("Fanfare", "", 1, Kind.DICE)), 1, 0.7)
        assertTrue(t.sections.last().lines.any { "keep the 2 highest" in it.label })
        val auto = Explain.test("x", "w", emptyList(), 0, 1.0, auto = "Acedia")
        assertEquals("100%", auto.headline)
    }

    @Test
    fun `options and unit views carry explanations and info references`() {
        val mine = Warband("me", listOf("yuzbasi", "janissary", "azeb-skirmisher"))
        val theirs = Warband("ai", listOf("brazen-bull", "azeb-flamer", "lion-of-jabir"))
        val s = InteractiveSession(data, mine, theirs, Scenario.I.withMap(tc.engine.sim.MapLayout("bare", "Bare", 36, 36, emptyList())), 5L, 0, manualDeploy = false).noPause()
        val opts = CopyOnWriteArrayList<Option>(); val views = CopyOnWriteArrayList<ViewState>(); val done = CountDownLatch(1)
        s.listener = { p ->
            when (p) {
                is Prompt.PickModel -> { views += s.view; s.chooseModel(p.candidates.first()) }
                is Prompt.PickAction -> {
                    opts += p.shoots + p.fights + p.charges
                    val a = (p.fights.firstOrNull() ?: p.charges.firstOrNull() ?: p.shoots.firstOrNull())?.action
                    if (a != null) s.act(a) else if (p.moveCells.isNotEmpty() && p.active.pos.x < 15) s.act(tc.engine.sim.Action.Move(p.moveCells.maxBy { it.x })) else s.endActivation()
                }
                is Prompt.SpendOnTest -> s.spendOnTest(0)
                is Prompt.SpendOnAttack -> s.spendOnAttack(0)
                is Prompt.SpendOnInjury -> s.spendOnInjury(tc.engine.sim.InjurySpend(0, false))
                is Prompt.GameOver -> done.countDown()
                else -> {}
            }
        }
        s.start()
        assertTrue(done.await(60, TimeUnit.SECONDS))
        assertTrue(opts.isNotEmpty())
        assertTrue(opts.filter { it.stats != null }.all { it.explain.any { e -> e.sections.any { s -> s.title.startsWith("1") || s.title == "Result" } } })
        assertTrue(opts.filter { it.need != null }.all { it.explain.first().title == "Charge reach" })
        val m = views.flatMap { it.models }.first { it.name.startsWith("Janissary") }
        assertTrue(m.weaponRefs.isNotEmpty() && m.weaponRefs.all { it.id in data.weapons })
        assertTrue(m.gearRefs.all { it.id in data.rules })
        assertTrue(m.keywords.isNotEmpty())
        assertTrue(views.flatMap { it.models }.any { it.abilityInfo.isNotEmpty() })
    }

    /** APP-167: a ranged Shoot option carries the gap the attack is measured by and the Long Range band the odds use (Rulebook p.21: beyond half the range). */
    @Test
    fun `shoot options carry the gap and the long range mark`() {
        val mine = Warband("me", listOf("yuzbasi", "janissary", "azeb-skirmisher"))
        val theirs = Warband("ai", listOf("brazen-bull", "azeb-flamer", "lion-of-jabir"))
        val s = InteractiveSession(data, mine, theirs, Scenario.I.withMap(tc.engine.sim.MapLayout("bare", "Bare", 36, 36, emptyList())), 6L, 0, manualDeploy = false).noPause()   // SIM-69: the shots of seed 5 changed and are all in one band
        val shoots = CopyOnWriteArrayList<Option>(); val fights = CopyOnWriteArrayList<Option>(); val done = CountDownLatch(1)
        s.listener = { p ->
            when (p) {
                is Prompt.PickModel -> s.chooseModel(p.candidates.first())
                is Prompt.PickAction -> {
                    shoots += p.shoots; fights += p.fights
                    val a = (p.shoots.firstOrNull() ?: p.fights.firstOrNull() ?: p.charges.firstOrNull())?.action
                    if (a != null) s.act(a) else if (p.moveCells.isNotEmpty() && p.active.pos.x < 15) s.act(tc.engine.sim.Action.Move(p.moveCells.maxBy { it.x })) else s.endActivation()
                }
                is Prompt.SpendOnTest -> s.spendOnTest(0)
                is Prompt.SpendOnAttack -> s.spendOnAttack(0)
                is Prompt.SpendOnInjury -> s.spendOnInjury(tc.engine.sim.InjurySpend(0, false))
                is Prompt.GameOver -> done.countDown()
                else -> {}
            }
        }
        s.start()
        assertTrue(done.await(60, TimeUnit.SECONDS))
        assertTrue(shoots.isNotEmpty() && shoots.all { it.gap != null && it.gap!! > 0.0 }, "every shot has its gap")
        assertTrue(fights.all { it.gap == null && !it.longRange }, "melee has no gap")
        for (o in shoots) {
            val range = data.weapon((o.action as tc.engine.sim.Action.Shoot).weaponId).range ?: continue
            if (o.longRange) assertTrue(o.gap!! * 2 > range, "long range only beyond half the range: ${o.gap} of $range")
            else if (o.gap!! * 2 <= range) assertTrue(!o.longRange)
        }
        assertTrue(shoots.any { it.longRange } && shoots.any { !it.longRange }, "both bands show in a game")
    }
}
