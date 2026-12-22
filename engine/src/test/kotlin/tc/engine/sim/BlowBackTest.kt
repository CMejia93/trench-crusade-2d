package tc.engine.sim

import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * SIM-29: a model blown back by its attacker's weapon Falls over a ledge (Rulebook V1.1 p.20), rolls for Dangerous terrain (p.25), stays where it is when Down
 * unless the rule says "even if it is Down" (p.11), and is drawn moving.
 */
class BlowBackTest {
    private val data = TestShared.data
    private val motions = ArrayList<Motion>()
    private val log = ArrayList<String>()

    /** A 40 x 11 table, open but for the cells of [terrain]; the cells with x up to [ledge] are [high]" up. The first model is Activated. */
    private fun game(vararg ms: Triple<Int, String, Int>, ledge: Int = -1, high: Int = 3, terrain: Map<Int, Terrain> = emptyMap()): GameState {
        motions.clear(); log.clear()
        val b = Board(40, 11, List(40 * 11) { terrain[it % 40] ?: Terrain.OPEN }, heights = List(40 * 11) { if (it % 40 <= ledge) high else 0 })
        val g = GameState(data, b, ms.mapIndexed { i, (side, id, x) -> ModelState(i, side, i, data.model(id), Pos(x, 5)) }, 5, TestShared.cache, log)
        g.choosers[0] = NoChoice; g.choosers[1] = NoChoice
        g.startTurn(SeededRng(1)); g.beginActivation(g.models[0])
        g.motion = { motions += it }
        return g
    }
    private fun dice(vararg d: Int) = ScriptedRng(d.toList() + 6)
    /** Every scripted die but the closing 6 was rolled: the number of dice is part of the rule. */
    private fun ScriptedRng.spent() { assertEquals(6, nextInt(6) + 1, log.toString()); assertTrue(runCatching { nextInt(6) }.isFailure, "fewer dice rolled than scripted: $log") }
    private fun GameState.hit(weapon: String, rng: ScriptedRng) = resolveAttack(models[0], data.weapon(weapon), models[1], rng)
    /** The moves drawn for model [id], each after the blow that caused it. */
    private fun travels(id: Int = 1) = motions.filterIsInstance<Motion.Travel>().filter { it.actor == id }

    @Test fun `Mighty Explosion over a 3 inch ledge - it Falls, 1 more INJURY DICE, and the move stops there (p20, Heretic Legions p12)`() {
        val g = game(Triple(0, "artillery-witch", 3), Triple(1, "yeoman", 25), ledge = 25)
        // hit 8; 3D6 (DEADLY) = Minor Hit; D3 = 3; the Fall 3D6, all 1s
        val rng = dice(4, 4, 1, 1, 1, 6, 1, 1, 1)
        g.apply(Action.Shoot(1, "infernal-bomb"), rng)
        rng.spent()
        assertEquals(Pos(26, 5), g.models[1].pos, "the first cell below, not 3 inches away")
        assertEquals(listOf(Pos(25, 5), Pos(26, 5)), travels().single().path)
        assertTrue(motions.indexOfFirst { it is Motion.Strike } < motions.indexOfFirst { it is Motion.Travel }, "hit first, then flying")
    }

    @Test fun `a Fall of 6 inches takes 2 more INJURY DICE (p20), one of 2 inches no roll`() {
        val six = game(Triple(0, "artillery-witch", 3), Triple(1, "yeoman", 25), ledge = 25, high = 6)
        val rng = dice(1, 1, 1, 1)
        six.blowBack(six.models[1], six.models[0], 3, rng)
        rng.spent(); assertEquals(Pos(26, 5), six.models[1].pos)
        val two = game(Triple(0, "artillery-witch", 3), Triple(1, "yeoman", 25), ledge = 25, high = 2)
        val none = dice()
        two.blowBack(two.models[1], two.models[0], 3, none)
        none.spent(); assertEquals(Pos(28, 5), two.models[1].pos)
    }

    @Test fun `Choking Gas into Dangerous terrain - one Risky roll, and a Failure injures it and stops it (p25, Heretic Legions p16)`() {
        fun wire() = game(Triple(0, "artillery-witch", 3), Triple(1, "yeoman", 25), terrain = mapOf(26 to Terrain.DANGEROUS, 27 to Terrain.DANGEROUS, 28 to Terrain.DANGEROUS))
        val failed = wire(); val bad = dice(1, 1, 1, 1)
        failed.blowBack(failed.models[1], failed.models[0], 3, bad)
        bad.spent(); assertEquals(Pos(26, 5), failed.models[1].pos)
        val passed = wire(); val good = dice(4, 4)
        passed.blowBack(passed.models[1], passed.models[0], 3, good)
        good.spent(); assertEquals(Pos(28, 5), passed.models[1].pos, "no second roll in the same move")
        // APP-183: into the wire, the roll, then the rest of the way
        assertEquals(listOf(listOf(25, 26), listOf(26, 27, 28)), travels().map { t -> t.path.map { it.x } }); assertEquals(listOf(true, false), travels().map { it.part })
    }

    @Test fun `Gas Bombs move a Down model over the ledge (Heretic Legions p16)`() {
        val g = game(Triple(0, "artillery-witch+~infernal-bomb+gas-bombs", 3), Triple(1, "yeoman", 25), ledge = 25)
        g.models[1].status = Status.DOWN
        g.hit("gas-bombs", ScriptedRng(listOf(4, 4) + List(30) { 1 }))
        assertTrue(log.any { "Choking Gas" in it }, log.toString())
        assertEquals(Pos(26, 5), g.models[1].pos); assertEquals(1, travels().size)
    }

    @Test fun `a Down model stays where it is for a Grand Cannon, a Rocket and Inflict Pain (p11)`() {
        for ((shooter, weapon, x) in listOf(Triple("brazen-bull+grand-cannon", "grand-cannon", 20), Triple("praetor+rocket-propelled-grenade", "rocket-propelled-grenade", 12), Triple("combat-biologist-antioch", "vivisector", 4))) {
            val g = game(Triple(0, shooter, 3), Triple(1, "lieutenant", x))
            g.models[1].status = Status.DOWN
            // a Critical Success, then the lowest Injury Roll
            g.hit(weapon, ScriptedRng(List(g.attackDice(weapon)) { 6 } + List(30) { 1 }))
            assertTrue(g.models[1].alive, "$weapon: $log")
            assertTrue(log.any { "cannot be moved" in it }, "$weapon: $log")
            assertEquals(Pos(x, 5), g.models[1].pos, weapon); assertTrue(travels().isEmpty(), weapon)
        }
    }
    private fun GameState.attackDice(weapon: String) = 2 + Math.abs(cache.get(attackContext(models[0], data.weapon(weapon), models[1])).first.spec.hitNet)

    @Test fun `a Grand Cannon and a Rocket blow a standing model off the ledge, drawn once each (Sultanate p21, Rulebook p73)`() {
        for ((shooter, weapon, x) in listOf(Triple("brazen-bull+grand-cannon", "grand-cannon", 20), Triple("praetor+rocket-propelled-grenade", "rocket-propelled-grenade", 12))) {
            val g = game(Triple(0, shooter, 3), Triple(1, "brazen-bull", x), ledge = x)
            g.hit(weapon, ScriptedRng(List(g.attackDice(weapon)) { 4 } + List(40) { 1 }))
            assertTrue(g.models[1].pos.x > x, "$weapon: $log")
            assertEquals(0, g.board.heightAt(g.models[1].pos)); assertTrue(g.standsClear(g.models[1]), "its 50mm base fits beneath the ledge"); assertTrue(log.any { "falls" in it }, "$weapon: $log")
            assertEquals(1, travels().size, weapon)
        }
    }

    @Test fun `Inflict Pain never Jumps Down nor comes within 1 inch of another enemy (Mercenaries p9)`() {
        for (high in listOf(2, 3)) {
            val ledge = game(Triple(0, "combat-biologist-antioch", 3), Triple(1, "lieutenant", 4), ledge = 5, high = high)
            val none = dice()
            ledge.blowBack(ledge.models[1], ledge.models[0], 3, none, inflictPain = true)
            none.spent(); assertEquals(Pos(5, 5), ledge.models[1].pos, "a ledge of $high inches")
        }
        val g = game(Triple(0, "combat-biologist-antioch", 3), Triple(1, "lieutenant", 4), Triple(0, "yeoman", 9))
        g.blowBack(g.models[1], g.models[0], 3, ScriptedRng(List(30) { 1 }), inflictPain = true)
        val (_, target, other) = g.models
        assertTrue(target.pos.x > 4 && !g.near(target, other), "${target.pos}")
        assertTrue(g.touch(Pos(target.pos.x + 1, 5), target, other), "one more inch would be too close")
        assertEquals(1, travels().size)
    }

    @Test fun `a FLYING model does not Fall, and rolls for Dangerous terrain only where the move ends (p25)`() {
        val flyer = data.models.values.first { "FLYING" in it.keywords && it.baseMm <= 40 }.id
        val ledge = game(Triple(0, "artillery-witch", 3), Triple(1, flyer, 25), ledge = 25)
        val none = dice()
        ledge.blowBack(ledge.models[1], ledge.models[0], 3, none)
        none.spent(); assertEquals(Pos(28, 5), ledge.models[1].pos)
        val over = game(Triple(0, "artillery-witch", 3), Triple(1, flyer, 25), terrain = mapOf(26 to Terrain.DANGEROUS, 27 to Terrain.DANGEROUS))
        val still = dice()
        over.blowBack(over.models[1], over.models[0], 3, still)
        still.spent(); assertEquals(Pos(28, 5), over.models[1].pos)
    }
    // SIM-32, Rulebook p.26 MINED: "When a model moves into contact with a Marker or terrain piece with the MINED Keyword, the mine will detonate"; one not
    // taken Down or Out of Action "can then continue its move"; FLYING models only set off one they finish a move in contact with. A forced move is a move.
    @Test fun `a model blown into contact with a mine sets it off and goes on when it stays standing (p26)`() {
        val g = game(Triple(0, "artillery-witch", 3), Triple(1, "lieutenant", 12))
        val mine = GameState.Mine(setOf(Pos(14, 6)), 0); g.mines += mine
        g.blowBack(g.models[1], g.models[0], 3, ScriptedRng(List(30) { 1 }))
        assertTrue(mine !in g.mines, log.toString()); assertTrue(log.any { "sets off a mine" in it }, log.toString())
        assertEquals(Status.ACTIVE, g.models[1].status); assertEquals(Pos(15, 5), g.models[1].pos, log.toString())
        assertEquals(1, travels().size)
    }

    @Test fun `a model taken Down by a mine on a forced move stops there (p26)`() {
        val g = game(Triple(0, "artillery-witch", 3), Triple(1, "lieutenant", 12))
        val mine = GameState.Mine(setOf(Pos(14, 6)), 0); g.mines += mine
        g.blowBack(g.models[1], g.models[0], 3, ScriptedRng(List(30) { 6 }))
        val t = g.models[1]
        assertTrue(mine !in g.mines, log.toString())
        assertTrue(!t.alive || t.status != Status.ACTIVE, log.toString())
        if (t.alive) assertEquals(Pos(13, 5), t.pos, "it stops where it touched the mine: $log")
    }

    @Test fun `a FLYING model blown across a mine leaves it, and sets off one it ends beside (p26)`() {
        val flyer = data.models.values.first { "FLYING" in it.keywords && it.baseMm <= 40 && "NEGATE MINED" !in it.keywords }.id
        val across = game(Triple(0, "artillery-witch", 3), Triple(1, flyer, 25))
        val passed = GameState.Mine(setOf(Pos(26, 6)), 0); across.mines += passed
        across.blowBack(across.models[1], across.models[0], 3, ScriptedRng(List(30) { 1 }))
        assertEquals(Pos(28, 5), across.models[1].pos); assertTrue(passed in across.mines, log.toString())
        val ends = game(Triple(0, "artillery-witch", 3), Triple(1, flyer, 25))
        val beside = GameState.Mine(setOf(Pos(29, 6)), 0); ends.mines += beside
        ends.blowBack(ends.models[1], ends.models[0], 3, ScriptedRng(List(30) { 1 }))
        assertEquals(Pos(28, 5), ends.models[1].pos); assertTrue(beside !in ends.mines, log.toString())
    }

    // SIM-40: "When you move a Combat Engineer" is its own player's move, so a forced one offers no attempt; NEGATE MINED (p.30) lets it pass
    @Test fun `a Combat Engineer blown past a mine takes no roll and leaves it (Prussia p29, p26)`() {
        val g = game(Triple(0, "artillery-witch", 3), Triple(1, "combat-engineer", 12))
        val mine = GameState.Mine(setOf(Pos(14, 6)), 0); g.mines += mine
        g.blowBack(g.models[1], g.models[0], 3, ScriptedRng(emptyList()))
        assertEquals(Pos(15, 5), g.models[1].pos, log.toString()); assertTrue(mine in g.mines)
        assertEquals(g.models[0].id, g.active?.id, "the shooter's Activation does not end: $log")
    }
}
