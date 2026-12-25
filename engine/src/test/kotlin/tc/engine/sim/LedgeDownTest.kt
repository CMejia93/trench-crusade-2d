package tc.engine.sim

import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * RULES-30, Down Results (Rulebook V1.1 p.23): a model that would be taken Down within 1" of a ledge takes a Success Roll first; on a Failure it Falls from the
 * nearest ledge (p.20) and is then Down. A model that an attack takes Down and that dies of the Fall was taken Out of Action by the attacker (p.78).
 */
class LedgeDownTest {
    private val data = TestShared.data
    private val log = ArrayList<String>()
    private val motions = ArrayList<Motion>()
    private val rolls = ArrayList<RollEvent>()

    /** The cells with x up to 10 are [high]" up; model 0 is Activated. */
    private fun game(vararg ms: Triple<Int, String, Int>, high: Int = 3, dive: Boolean = false, sc: Scenario = Scenario.IX): GameState {
        log.clear(); motions.clear(); rolls.clear()
        val b = Board(30, 11, List(330) { Terrain.OPEN }, heights = List(330) { val x = it % 30; if (dive) (if (x < 8) high + 4 else if (x <= 10 && it / 30 in 5..6) high else 0) else if (x <= 10) high else 0 })
        val g = GameState(data, b, ms.mapIndexed { i, (side, id, x) -> ModelState(i, side, i, data.model(id), Pos(x, 5)) }, 5, TestShared.cache, log, sc)
        g.choosers[0] = NoChoice; g.choosers[1] = NoChoice
        g.startTurn(SeededRng(1)); g.beginActivation(g.models[0])
        g.motion = { motions += it }; g.rollListener = { rolls += it }
        return g
    }
    private fun ledgeRolls() = rolls.filter { it.title.startsWith("LEDGE") }
    /** 1s for the roll at the ledge, then [then] for the Injury Roll of the Fall. */
    private fun fail(then: Int = 1) = ScriptedRng(listOf(1, 1) + List(60) { then })
    private fun pass() = ScriptedRng(List(60) { 4 })
    private fun GameState.hitDice(w: String) = 2 + Math.abs(cache.get(attackContext(models[0], data.weapon(w), models[1])).first.spec.hitNet)

    @Test fun `Down at the edge with a failed roll - it Falls, takes the Injury Roll and is Down (Rulebook p20, p23)`() {
        val g = game(Triple(0, "yeoman", 2), Triple(1, "yeoman", 10))
        g.placeDown(g.models[1], fail())
        val t = g.models[1]
        assertEquals(Pos(11, 5), t.pos, log.toString()); assertEquals(Status.DOWN, t.status)
        assertEquals(2, t.blood, "the marker of the Down result, and that of the Minor Hit of the Fall")
        assertEquals(1, ledgeRolls().size); assertEquals(0, ledgeRolls()[0].steps[0].netDice, "it is not Down yet: no -1 DICE")
        assertTrue(rolls.any { it.title.startsWith("INJURY") }, rolls.map { it.title }.toString())
        assertEquals(listOf(Pos(10, 5), Pos(11, 5)), motions.filterIsInstance<Motion.Travel>().single().path)
    }

    @Test fun `with a passed roll it is Down where it was (Rulebook p23)`() {
        val g = game(Triple(0, "yeoman", 2), Triple(1, "yeoman", 10))
        g.placeDown(g.models[1], pass())
        assertEquals(Pos(10, 5), g.models[1].pos); assertEquals(Status.DOWN, g.models[1].status)
        assertEquals("HOLDS ON", ledgeRolls().single().outcome); assertTrue(motions.isEmpty())
    }

    @Test fun `no roll 2 inches from the edge, on a low step, for a FLYING or levitating model, or for one already Down (Rulebook p23)`() {
        val none = ScriptedRng(emptyList())
        val far = game(Triple(0, "yeoman", 2), Triple(1, "yeoman", 8)); far.placeDown(far.models[1], none)
        val low = game(Triple(0, "yeoman", 2), Triple(1, "yeoman", 10), high = 2); low.placeDown(low.models[1], none)
        val down = game(Triple(0, "yeoman", 2), Triple(1, "yeoman", 10)); down.models[1].status = Status.DOWN; down.placeDown(down.models[1], none)
        for (g in listOf(far, low, down)) { assertEquals(Status.DOWN, g.models[1].status); assertTrue(g.models[1].pos.x <= 10) }
        val flier = data.models.values.first { "FLYING" in it.keywords && it.baseMm <= 40 }.id
        val fly = game(Triple(0, "yeoman", 2), Triple(1, flier, 10)); fly.placeDown(fly.models[1], none)
        val witch = data.models.values.first { "levitate" in it.abilities }.id
        val lev = game(Triple(0, "yeoman", 2), Triple(1, witch, 10)); lev.placeDown(lev.models[1], none)
        assertEquals(Pos(10, 5), fly.models[1].pos); assertEquals(Pos(10, 5), lev.models[1].pos)
    }

    @Test fun `an attack takes it Down - the Fall comes after the attack's roll card, and a second swing of CLEAVE does not follow it down (Rulebook p23)`() {
        val g = game(Triple(0, "yeoman+great-sword-axe", 9), Triple(1, "yeoman", 10), high = 6)
        val w = "great-sword-axe"
        assertTrue(g.cleaveCount(data.weapon(w), g.models[0]) >= 1)
        val n = g.hitDice(w)
        // a hit, an Injury Roll of 7 or 8 (Down), then a failed roll at the ledge and a Fall without effect
        var fell = false
        for (seed in 1L..200L) {
            val h = game(Triple(0, "yeoman+great-sword-axe", 9), Triple(1, "yeoman", 10), high = 6)
            h.resolveAttack(h.models[0], data.weapon(w), h.models[1], SeededRng(seed))
            val i = rolls.indexOfFirst { it.title.startsWith("LEDGE") }
            if (i < 0) continue
            assertTrue("DOWN" in rolls[i - 1].outcome, rolls.map { it.title + it.outcome }.toString())
            if (rolls[i].outcome == "FALLS") { fell = true; assertEquals(0, h.board.heightAt(h.models[1].pos)); assertTrue(!h.models[1].alive || !h.near(h.models[0], h.models[1])) }
        }
        assertTrue(fell && n > 0)
    }

    @Test fun `two attacks of one Fight ACTION - the second asks again whether it is still in reach (Rulebook p23, CLEAVE p25)`() {
        val (who, cleaver) = data.models.values.filter { it.baseMm <= 40 && it.melee != null }.firstNotNullOf { d -> data.weaponsOf(d).firstOrNull { it.kind == tc.engine.data.WeaponKind.MELEE && "CLEAVE 2" in it.tags }?.let { d.id to it } }
        var fell = 0
        for (seed in 1L..300L) {
            val h = game(Triple(0, who, 9), Triple(1, "yeoman", 10), high = 6)
            h.doFight(h.models[0], h.models[1], cleaver, SeededRng(seed))
            val i = rolls.indexOfFirst { it.title.startsWith("LEDGE") && it.outcome == "FALLS" }
            if (i < 0) continue
            fell++
            assertTrue(rolls.drop(i + 1).none { "->" in it.title }, rolls.map { it.title }.toString())
        }
        assertTrue(fell > 0)
    }

    @Test fun `killed by the Fall, it was taken Out of Action by the attacker (Rulebook p78)`() {
        var kills = 0
        for (seed in 1L..600L) {
            val g = game(Triple(0, "yeoman+great-sword-axe", 9), Triple(1, "lieutenant", 10), high = 9)
            g.models[0].eliteKills = 1
            g.resolveAttack(g.models[0], data.weapon("great-sword-axe"), g.models[1], SeededRng(seed))
            if (g.models[1].alive || rolls.none { it.title.startsWith("LEDGE") }) continue
            kills++
            assertEquals(2, g.models[0].eliteKills); assertEquals(1, g.models[0].enemyKills); assertEquals(1, g.models[0].meleeKillsThisTurn)
            assertTrue("Elite Hunter" in g.deeds[0], g.deeds[0].toString())
        }
        assertTrue(kills > 0)
    }

    @Test fun `a failed Dangerous terrain roll at the edge - the move is drawn first, then the Fall, and nothing pulls it back up (Rulebook p23, p25)`() {
        log.clear(); motions.clear(); rolls.clear()
        val b = Board(30, 11, List(330) { if (it % 30 == 10) Terrain.DANGEROUS else Terrain.OPEN }, heights = List(330) { if (it % 30 <= 10) 3 else 0 })
        var fell = false
        for (seed in 1L..200L) {
            motions.clear(); rolls.clear()
            val g = GameState(data, b, listOf(ModelState(0, 0, 0, data.model("yeoman"), Pos(7, 5)), ModelState(1, 1, 1, data.model("yeoman"), Pos(28, 1))), 5, TestShared.cache, log)
            g.choosers[0] = NoChoice; g.choosers[1] = NoChoice
            g.startTurn(SeededRng(1)); g.beginActivation(g.models[0]); g.motion = { motions += it }; g.rollListener = { rolls += it }
            g.apply(Action.Move(Pos(10, 5)), SeededRng(seed))
            if (ledgeRolls().singleOrNull()?.outcome != "FALLS") continue
            fell = true
            assertEquals(0, g.board.heightAt(g.models[0].pos)); assertTrue(g.act.ended)
            val last = motions.filterIsInstance<Motion.Travel>().last()
            assertEquals("forced", last.kind); assertEquals(listOf(Pos(10, 5), g.models[0].pos), last.path)
        }
        assertTrue(fell)
    }

    @Test fun `a Lightbringer hit sends it over the ledge once (Court p18, Rulebook p23)`() {
        for (seed in 1L..100L) {
            val g = game(Triple(0, "hell-knight+lightbringer-rifle", 2), Triple(1, "hell-knight", 10), high = 4)
            g.apply(Action.Shoot(1, "lightbringer-rifle"), SeededRng(seed))
            if (log.any { "sent over the ledge" in it }) assertTrue(ledgeRolls().isEmpty())
        }
    }

    @Test fun `a failed Diving Charge that lands beside another ledge (Rulebook p22, p23)`() {
        var asked = false
        for (seed in 1L..60L) {
            val g = game(Triple(0, "yeoman", 7), Triple(1, "yeoman", 10), dive = true)
            val dive = g.legalActions().filterIsInstance<Action.Charge>().firstOrNull { it.dive } ?: error("no Diving Charge: ${g.legalActions()}")
            g.apply(dive, SeededRng(seed))
            if ("LEDGE - Yeoman" !in rolls.map { it.title }) continue
            asked = true
            assertTrue(rolls.any { it.title.startsWith("DIVING CHARGE") }); assertTrue(g.act.ended)
        }
        assertTrue(asked)
    }
}
