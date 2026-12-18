package tc.engine.sim

import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * RULES-15: Burning Inferno aimed at a point. Court p.11: "the spellcaster can make a Ranged Attack with a Range of 36"" with BLAST 1" to 3" (the Sin
 * Markers paid), FIRE, SCATTER, ARMOUR PIERCING from 2, and at 3 IGNORE ARMOUR for a Ranged Attack "that targets an enemy model", or for the model a
 * Failure's "target point scatters" onto. Rulebook p.24, BLAST X": "The target can either be an enemy model or a visible point on the battlefield or on a
 * terrain piece"; p.38 excepts only Grenades.
 */
class InfernoPointTest {
    private val data = TestShared.data
    private val cache = TestShared.cache
    private fun p(x: Int, y: Int) = Pos(x, y)

    private fun game(w: Int, h: Int, vararg ms: Triple<Int, String, Pos>, wall: Pos? = null, sin: Int = 3, log: MutableList<String> = ArrayList()): GameState {
        val b = Board(w, h, List(w * h) { i -> if (wall != null && i == wall.y * w + wall.x) Terrain.WALL else Terrain.OPEN }, null)
        val models = ms.mapIndexed { i, (side, key, pos) -> ModelState(i, side, i, data.model(key), pos) }
        val g = GameState(data, b, models, 5, cache, log)
        g.choosers[0] = NoChoice; g.choosers[1] = NoChoice
        g.startTurn(SeededRng(1)); g.beginActivation(models[0])
        g.models[0].sin = sin
        return g
    }
    /** A Sorcerer at (2,5) on a 50" table, with the only enemy 46" away: no enemy to target, so no Burning Inferno is listed. */
    private fun alone(key: String = "sorcerer", sin: Int = 3, wall: Pos? = null) =
        game(50, 12, Triple(0, key, p(2, 5)), Triple(1, "azeb-skirmisher", p(48, 5)), wall = wall, sin = sin)

    /** The armour modifier of the Injury Roll the log shows for the model named `name` (0 when none is printed), or null if it was not injured. */
    private fun injuryMod(lines: List<String>, name: String): Int? =
        lines.firstOrNull { "Burning Inferno -> $name:" in it && "INJURY" in it }?.let { l ->
            l.substringAfter("INJURY ").substringBefore(" =").split(' ').filter { Regex("[-+][0-9]+").matches(it) }.sumOf { it.toInt() }
        }

    @Test fun `burning inferno can target a free visible point within 36 inches with no enemy in sight - Court p11 Rulebook p24`() {
        val g = alone(wall = p(8, 7))
        val m = g.models[0]
        assertTrue(g.legalActions().filterIsInstance<Action.Cast>().none { it.spell == "burning-inferno" }, "no enemy in range: no cast at a model")
        assertEquals(listOf(1, 2, 3), g.infernoPointCosts(m))
        assertTrue(g.canInfernoAt(m, p(14, 5), 3))
        assertTrue(g.canInfernoAt(m, p(14, 5), 1))
        assertNotNull(g.infernoReason(m, p(8, 7)), "a wall")
        assertFalse(g.canInfernoAt(m, p(8, 7), 1))
        assertFalse(g.canInfernoAt(m, p(14, 9), 1), "behind the wall: no Line of Sight")
        assertFalse(g.canInfernoAt(m, p(45, 5), 1), "beyond 36\"")
        assertFalse(g.canInfernoAt(m, p(48, 5), 1), "a model stands there: target the model")
        assertFalse(g.canInfernoAt(m, p(-1, 5), 1), "off the table")
        assertFalse(g.canInfernoAt(m, p(14, 5), 4), "1 to 3 Sin Markers")
        // the action goes through applyAction although legalActions does not list it
        g.apply(infernoAction(p(14, 5), 2), ScriptedRng(List(40) { 1 }))
        assertTrue("burning-inferno" in m.spellsCast)
    }

    @Test fun `the cost must be payable and a Hell Knight Pledged to Moloch can cast it too - Court p11 p31`() {
        val poor = alone(sin = 1)
        assertEquals(listOf(1), poor.infernoPointCosts(poor.models[0]))
        assertFalse(poor.canInfernoAt(poor.models[0], p(14, 5), 2), "2 Sin Markers not on the warband")
        assertFailsWith<IllegalArgumentException> { poor.apply(infernoAction(p(14, 5), 2), ScriptedRng(List(40) { 1 })) }
        val none = alone(sin = 0)
        assertTrue(none.infernoPointCosts(none.models[0]).isEmpty())
        val knight = alone("hell-knight+craven-vassalage-moloch")
        assertTrue(knight.canInfernoAt(knight.models[0], p(14, 5), 3))
        val plain = alone("hell-knight")
        assertFalse(plain.canInfernoAt(plain.models[0], p(14, 5), 1), "a Hell Knight not Pledged to Moloch does not know the spell")
    }

    @Test fun `a model that cannot take a Cast Spell ACTION now cannot cast at a point`() {
        val g = alone()
        val m = g.models[0]
        g.apply(infernoAction(p(14, 5), 1), ScriptedRng(List(40) { 1 }))
        assertFalse(g.canInfernoAt(m, p(16, 5), 1), "already cast this Activation")
        val ended = alone()
        ended.act.ended = true
        assertFalse(ended.canInfernoAt(ended.models[0], p(14, 5), 1), "the Activation has ended")
        // Call of the Flesh: the first ACTION must be a move toward the caster, so no Cast Spell ACTION yet
        val lured = game(50, 12, Triple(0, "sorcerer", p(2, 5)), Triple(1, "azeb-skirmisher", p(30, 5)))
        lured.models[0].lured = lured.models[1]
        assertFalse(lured.canInfernoAt(lured.models[0], p(14, 5), 1), "a forced move comes first")
        val other = alone()
        assertTrue(other.infernoPointCosts(other.models[1]).isEmpty(), "only the active model")
    }

    @Test fun `three Sin at a point - every model caught keeps its armour less AP and none gets IGNORE ARMOUR or the Critical dice - Court p11 Rulebook p24`() {
        // Sorcerer at 2, two Janissaries (Reinforced Armour, -2; AP +1 at 2 Sin or more: -1) at 12 and 15, the point at 13: both are within 3".
        for (hit in listOf(5, 6)) {   // a Success and a Critical Success
            val log = ArrayList<String>()
            val g = game(30, 1, Triple(0, "sorcerer", p(2, 0)), Triple(1, "janissary", p(11, 0)), Triple(1, "janissary-officer", p(15, 0)), log = log)
            val n = log.size
            g.apply(infernoAction(p(13, 0), 3), ScriptedRng(List(4) { hit } + List(40) { 1 }))
            val lines = log.drop(n)
            assertTrue(lines.any { "at a point on the battlefield, 13,0" in it }, lines.joinToString("\n"))
            assertEquals(-1, injuryMod(lines, "Janissary"), "the Janissary keeps its armour, less AP\n" + lines.joinToString("\n"))
            assertEquals(-1, injuryMod(lines, "Janissary Officer"), "so does the Officer\n" + lines.joinToString("\n"))
            val w = data.weapon(INFERNO_ATTACK)
            for (v in g.models.drop(1)) {
                val ctx = g.attackContext(g.models[0], w, v, infernoPaid = 3, blastAt = Pt.centreOf(p(13, 0)))
                assertTrue(ctx.forceArmourPiercing, "AP at 3 Sin")
                assertFalse(ctx.forceIgnoreArmour, "no model was the target")
            }
            assertTrue(lines.none { "Critical" in it && "INJURY DICE" in it }, "no Critical dice: no model was the target\n" + lines.joinToString("\n"))
            assertFalse(g.act.shot, "a Cast Spell ACTION, not a Shoot")
        }
    }

    @Test fun `three Sin at a point that scatters onto a model's base - that model alone gets IGNORE ARMOUR - Court p11`() {
        // Court p.11: "if the attack is a Failure and the target point scatters onto a model's base, apply the effect of the IGNORE ARMOUR Keyword"
        var scattered = false
        for (seed in 1L..400L) {
            val log = ArrayList<String>()
            // the point at 12 between a friend of the Sorcerer at 10 and two enemies at 14 and 15: the opponent drops a short scatter on the friend
            val g = game(30, 1, Triple(0, "sorcerer", p(2, 0)), Triple(1, "janissary", p(14, 0)), Triple(1, "janissary-officer", p(15, 0)),
                Triple(0, "janissary-faris", p(10, 0)), log = log)
            val n = log.size
            g.apply(infernoAction(p(12, 0), 3), SeededRng(seed))
            val lines = log.drop(n)
            val sc = lines.firstOrNull { "Burning Inferno scatters" in it } ?: continue
            val (x, y) = sc.substringAfter(" to ").split(',').map { it.trim().toInt() }
            val landed = g.models.drop(1).firstOrNull { it.pos == Pos(x, y) } ?: continue
            assertEquals(0, injuryMod(lines, landed.def.name), "seed $seed: the model the blast scatters onto ignores its armour\n" + lines.joinToString("\n"))
            for (other in g.models.drop(1).filter { it !== landed })
                injuryMod(lines, other.def.name)?.let { assertEquals(-1, it, "seed $seed: ${other.def.name} keeps its armour\n" + lines.joinToString("\n")) }
            scattered = true
            break
        }
        assertTrue(scattered, "no seed scattered onto a model")
    }

    @Test fun `the cast is not a Shoot - the Sin Markers are paid once and a Shoot ACTION stays open`() {
        val g = game(30, 12, Triple(0, "sorcerer+pistol", p(2, 5)), Triple(1, "azeb-skirmisher", p(10, 5)), sin = 3)
        val m = g.models[0]
        assertTrue(g.legalActions().any { it is Action.Shoot && it.weaponId == "pistol" })
        g.apply(infernoAction(p(20, 5), 2), ScriptedRng(List(40) { 1 }))
        assertEquals(1, g.spellBlood(0), "2 of 3 Sin Markers paid, once")
        assertFalse(g.act.shot)
        if (!g.act.ended) assertTrue(g.legalActions().any { it is Action.Shoot && it.weaponId == "pistol" }, "a Shoot ACTION is still open")
    }

    @Test fun `the preview of a cast at a point is the blast of the Sin paid with the point's hit chance and no IGNORE ARMOUR`() {
        val g = game(30, 1, Triple(0, "sorcerer", p(2, 0)), Triple(1, "janissary", p(11, 0)), Triple(1, "janissary-officer", p(15, 0)))
        val m = g.models[0]; val w = data.weapon(INFERNO_ATTACK)
        for (c in 1..3) {
            val a = infernoAction(p(13, 0), c)
            val area = assertNotNull(g.castArea(m, a))
            assertEquals(c, area.radius)
            assertEquals(g.pointArea(m, w, p(13, 0), c).affected.map { it.model.id }, area.affected.map { it.model.id })
            assertTrue(area.affected.none { it.role == AreaRole.TARGET }, "no model is the target")
            val pHit = g.cache.get(g.pointContext(m, w, p(13, 0))).second.pHit.toDouble()
            for (r in g.areaOdds(m, w, area, c, a)) assertEquals(pHit, r.pHit, 1e-9)
        }
        assertNull(castAttackOrNull(g, infernoAction(p(13, 0), 3)), "no model target: no single attack")
    }
    private fun castAttackOrNull(g: GameState, a: Action.Cast) = g.castAttack(g.models[0], a)

    @Test fun `the AI weighs casts at a point that catch enemies and no friend`() {
        val g = game(30, 12, Triple(0, "sorcerer", p(2, 5)), Triple(1, "azeb-skirmisher", p(14, 5)), Triple(1, "azeb-skirmisher", p(17, 5)),
            Triple(0, "janissary", p(20, 9)))
        val casts = g.infernoPointCasts()
        assertTrue(casts.isNotEmpty())
        for (a in casts) {
            val at = assertNotNull(infernoPoint(a))
            assertTrue(g.canInfernoAt(g.models[0], at, a.cost), "$a is legal")
            val hit = g.blastHits(at, a.cost, g.models[0]).map { it.first }
            assertTrue(hit.isNotEmpty() && hit.none { it.side == 0 }, "$a catches enemies only")
        }
        assertTrue(casts.any { a -> g.blastHits(infernoPoint(a)!!, a.cost, g.models[0]).size == 2 }, "one cast catches both Azebs")
    }
}
