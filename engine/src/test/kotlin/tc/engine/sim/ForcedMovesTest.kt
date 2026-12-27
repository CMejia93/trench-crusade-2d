package tc.engine.sim

import tc.engine.dice.ScriptedRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * SIM-33: Light of Samael (Court V1.1 p.17), the Tormentor Chain's Dragged Forwards (Rulebook V1.1 p.36), the Lance of Asmoday's Yours to Take (Court p.27)
 * and Puppet Master (Heretic Legions p.8) are forced moves through `forcedPath`: free strikes (Rulebook p.18), Falls (p.20), Dangerous terrain (p.25), drawn
 * once; and a Down model cannot be moved for any reason unless it falls (p.11), save for Light of Samael's "even if it is Down".
 */
class ForcedMovesTest {
    private val data = TestShared.data
    private val motions = ArrayList<Motion>()
    private val log = ArrayList<String>()

    /** A 40 x 11 table, open but for the cells of [terrain]; the cells with x up to [ledge] are [high]" up. The first model is Activated. */
    private fun game(vararg ms: Triple<Int, String, Int>, ledge: Int = -1, high: Int = 3, terrain: Map<Int, Terrain> = emptyMap()): GameState {
        motions.clear(); log.clear()
        val b = Board(40, 11, List(40 * 11) { terrain[it % 40] ?: Terrain.OPEN }, heights = List(40 * 11) { if (it % 40 <= ledge) high else 0 })
        val g = GameState(data, b, ms.mapIndexed { i, (side, id, x) -> ModelState(i, side, i, data.model(id), Pos(x, 5)) }, 5, TestShared.cache, log)
        g.choosers[0] = NoChoice; g.choosers[1] = NoChoice
        g.startTurn(tc.engine.dice.SeededRng(1)); g.beginActivation(g.models[0])
        g.motion = { motions += it }
        return g
    }
    private fun ones() = ScriptedRng(List(60) { 1 })
    private fun travels(id: Int = 1) = motions.filterIsInstance<Motion.Travel>().filter { it.actor == id }
    private fun GameState.attackDice(weapon: String) = 2 + Math.abs(cache.get(attackContext(models[0], data.weapon(weapon), models[1])).first.spec.hitNet)
    /** [weapon] hits model 1 with 4s (no Critical), then [then], then 1s. */
    private fun GameState.hit(weapon: String, vararg then: Int) =
        resolveAttack(models[0], data.weapon(weapon), models[1], ScriptedRng(List(attackDice(weapon)) { 4 } + then.toList() + List(60) { 1 }))

    @Test fun `Light of Samael drives a model off a 3 inch ledge - it Falls, even if it is Down (Court p17, Rulebook p20)`() {
        for (down in listOf(false, true)) {
            val g = game(Triple(0, "sorcerer+light-of-samael", 3), Triple(1, "yeoman", 25), ledge = 25)
            if (down) g.models[1].status = Status.DOWN
            g.driveBack(g.models[1], g.models[0], 4, ones())
            assertEquals(Pos(26, 5), g.models[1].pos, "down=$down: $log")
            assertEquals(0, g.board.heightAt(g.models[1].pos))
            assertTrue(log.any { "falls" in it }, "down=$down: $log")
            assertEquals(listOf(Pos(25, 5), Pos(26, 5)), travels().single().path)
        }
    }

    @Test fun `Light of Samael takes a model away from an enemy - a free strike first (Rulebook p18)`() {
        val g = game(Triple(0, "sorcerer+light-of-samael", 3), Triple(1, "lieutenant", 12), Triple(0, "yeoman", 11))
        g.driveBack(g.models[1], g.models[0], 3, ones())
        assertTrue(log.any { "ree strike" in it }, log.toString())
        assertEquals(Pos(15, 5), g.models[1].pos, log.toString())
        assertEquals(1, travels().size)
    }

    @Test fun `Light of Samael cast moves the target through forcedPath, drawn once (Court p17)`() {
        var moved = 0
        for (seed in 1L..40L) {
            val g = game(Triple(0, "sorcerer+light-of-samael", 3), Triple(1, "yeoman", 12))
            g.models[0].sin = 3
            val cast = g.legalActions().filterIsInstance<Action.Cast>().first { it.spell == "light-of-samael" }
            g.apply(cast, tc.engine.dice.SeededRng(seed))
            val t = g.models[1]
            if (t.alive && t.pos != Pos(12, 5)) { moved++; assertTrue(t.pos.x > 12); assertEquals(1, travels().size, log.toString()) }
            else assertTrue(travels().isEmpty())
        }
        assertTrue(moved > 0)
    }

    @Test fun `the Tormentor Chain drags a standing model straight into contact, drawn once (Rulebook p36)`() {
        val g = game(Triple(0, "hell-knight+tormentor-chain", 3), Triple(1, "yeoman", 12))
        g.hit("tormentor-chain")
        assertTrue(g.contact(g.models[1].pos, g.models[1], g.models[0]), "${g.models[1].pos}: $log")
        assertEquals(5, g.models[1].pos.y)
        assertEquals(1, travels().size)
    }

    @Test fun `the Tormentor Chain drags a model through Dangerous terrain - one Risky roll (Rulebook p25, p36)`() {
        val g = game(Triple(0, "hell-knight+tormentor-chain", 3), Triple(1, "yeoman", 12), terrain = mapOf(9 to Terrain.DANGEROUS))
        g.hit("tormentor-chain")
        assertTrue(log.any { "DANGEROUS" in it.uppercase() } || g.models[1].pos.x >= 9, log.toString())
        assertEquals(9, g.models[1].pos.x, "a failed Risky roll stops it there: $log")
    }

    @Test fun `the Tormentor Chain does not drag a Down model (p11) or one on a 50mm base (p36)`() {
        val downed = game(Triple(0, "hell-knight+tormentor-chain", 3), Triple(1, "yeoman", 12))
        downed.models[1].status = Status.DOWN
        downed.hit("tormentor-chain")
        assertEquals(Pos(12, 5), downed.models[1].pos); assertTrue(log.any { "cannot be moved" in it }, log.toString()); assertTrue(travels().isEmpty())
        val big = game(Triple(0, "hell-knight+tormentor-chain", 3), Triple(1, "sorcerer", 12))
        big.hit("tormentor-chain")
        assertEquals(Pos(12, 5), big.models[1].pos, log.toString()); assertTrue(travels().isEmpty())
    }

    @Test fun `Yours to Take pulls a standing target D6 inches straight toward the Lance, drawn once (Court p27)`() {
        val g = game(Triple(0, "hell-knight+lance-of-asmoday", 3), Triple(1, "yeoman", 20))
        g.hit("lance-of-asmoday", 3)
        assertEquals(Pos(17, 5), g.models[1].pos, log.toString())
        assertEquals(1, travels().size)
    }

    @Test fun `Yours to Take leaves a Down target where it is (Rulebook p11)`() {
        val g = game(Triple(0, "hell-knight+lance-of-asmoday", 3), Triple(1, "yeoman", 20))
        g.models[1].status = Status.DOWN
        g.hit("lance-of-asmoday", 3)
        assertEquals(Pos(20, 5), g.models[1].pos, log.toString())
        assertTrue(log.any { "cannot be moved" in it }, log.toString()); assertTrue(travels().isEmpty())
    }

    // ---- SIM-38: a forced move may Climb (Rulebook p.19)
    private fun climbRolls() = log.count { "CLIMB" in it.uppercase() && "fails" !in it }

    @Test fun `the Tormentor Chain drags a model up a sheer side with one Risky roll, or to its foot (Rulebook p19, p36)`() {
        for ((roll, up) in listOf(4 to true, 1 to false)) {
            val g = game(Triple(0, "hell-knight+tormentor-chain", 3), Triple(1, "yeoman", 9), ledge = 6, high = 2)
            assertTrue(g.climbs(Pos(7, 5), Pos(6, 5)), "the side is a Climb, not Open terrain")
            g.hit("tormentor-chain", roll, roll)
            val t = g.models[1]
            if (up) { assertTrue(g.contact(t.pos, t, g.models[0]), "${t.pos}: $log"); assertEquals(2, g.board.heightAt(t.pos)) }
            else assertEquals(Pos(7, 5), t.pos, "a failed climb stops at the foot: $log")
            assertEquals(1, climbRolls(), log.toString())
            // APP-183: dragged to the foot first, then the roll, then up or nothing more
            assertEquals(listOf(true, false), travels().map { it.part })
            assertEquals(listOf(Pos(9, 5), Pos(8, 5), Pos(7, 5)), travels()[0].path)
            assertEquals(Pos(7, 5), travels()[1].path.first()); assertEquals(t.pos, travels()[1].path.last())
            assertEquals(up, travels()[1].path.size > 1)
            assertTrue(!g.act.ended, "the moved model's roll ends no Activation")
        }
    }

    @Test fun `Yours to Take does not climb what its inches do not cover (Rulebook p19, Court p27)`() {
        val g = game(Triple(0, "hell-knight+lance-of-asmoday", 3), Triple(1, "yeoman", 8), ledge = 6, high = 3)
        assertTrue(g.climbs(Pos(7, 5), Pos(6, 5)))
        g.hit("lance-of-asmoday", 2, 4, 4)
        assertEquals(Pos(7, 5), g.models[1].pos, log.toString())
        assertEquals(0, climbRolls(), log.toString())
        // 5 inches cover one step on the flat, 3 up and one on
        val far = game(Triple(0, "hell-knight+lance-of-asmoday", 2), Triple(1, "yeoman", 8), ledge = 6, high = 3)
        far.hit("lance-of-asmoday", 5, 4, 4)
        assertEquals(Pos(6, 5), far.models[1].pos, log.toString())
        assertEquals(1, climbRolls(), log.toString())
    }

    @Test fun `Puppet Master offers the lines that climb when their length and the rise fit (Rulebook p19, Heretic Legions p8)`() {
        val g = game(Triple(0, "heretic-priest", 20), Triple(1, "yeoman", 8), ledge = 6, high = 2)
        assertTrue(g.climbs(Pos(7, 5), Pos(6, 5)))
        assertTrue(Pos(6, 5) !in g.puppetLines(g.models[1], 3), "2 along and 2 up is over 3")
        val lines = g.puppetLines(g.models[1], 4)
        assertTrue(Pos(6, 5) in lines && Pos(5, 5) !in lines, lines.keys.toString())
        // up the ledge is toward nobody: a friend pulled up it gains what the climb's odds leave of the step toward the fight
        val h = game(Triple(0, "heretic-priest", 20), Triple(0, "heretic-trooper+polearm", 8), Triple(1, "yeoman", 1), ledge = 6, high = 2)
        val flat = game(Triple(0, "heretic-priest", 20), Triple(0, "heretic-trooper+polearm", 8), Triple(1, "yeoman", 1))
        val open = flat.puppetWorth(flat.models[0], flat.models[1], Pos(6, 5)); val up = h.puppetWorth(h.models[0], h.models[1], Pos(6, 5))
        assertTrue(up > 0 && up < open, "$up up, $open on the flat")
    }

    @Test fun `a base with no room on top is offered no climbing line (Rulebook p15, p19)`() {
        fun lines(id: String): Set<Pos> {
            // a single cell 2 inches up, at 8,5
            val b = Board(40, 11, List(440) { Terrain.OPEN }, heights = List(440) { if (it == 5 * 40 + 8) 2 else 0 })
            val g = GameState(data, b, listOf(ModelState(0, 0, 0, data.model("heretic-priest"), Pos(20, 5)), ModelState(1, 1, 1, data.model(id), Pos(10, 5))), 5, TestShared.cache, log)
            assertTrue(g.climbs(Pos(9, 5), Pos(8, 5)))
            return g.puppetLines(g.models[1], 6).keys
        }
        assertTrue(Pos(8, 5) in lines("yeoman"))
        assertTrue(Pos(8, 5) !in lines("sorcerer"), "a 50mm base does not stand on it")
    }

    @Test fun `a blow-back still stops at the foot of a climb (Rulebook p17)`() {
        val g = game(Triple(0, "yeoman", 12), Triple(1, "yeoman", 9), ledge = 6, high = 2)
        g.blowBack(g.models[1], g.models[0], 6, ones())
        assertEquals(Pos(7, 5), g.models[1].pos, log.toString())
        assertEquals(0, climbRolls(), log.toString())
    }

    @Test fun `a forced line walks up a trench bank of 3 inches with no Risky roll and for its height (Rulebook p19)`() {
        val hill = (0 until 11).flatMap { y -> (0..6).map { Pos(it, y) } }.toSet()
        log.clear()
        val b = Board(40, 11, List(440) { Terrain.OPEN }, heights = List(440) { if (it % 40 <= 6) 3 else 0 }, features = listOf(TerrainFeature("h", FeatureKind.TRENCH_CORRIDOR, "h", hill)))
        val g = GameState(data, b, listOf(ModelState(0, 0, 0, data.model("hell-knight+tormentor-chain"), Pos(3, 5)), ModelState(1, 1, 1, data.model("yeoman"), Pos(9, 5))), 5, TestShared.cache, log)
        g.choosers[0] = NoChoice; g.choosers[1] = NoChoice
        g.startTurn(tc.engine.dice.SeededRng(1)); g.beginActivation(g.models[0])
        assertTrue(!g.climbs(Pos(7, 5), Pos(6, 5)))
        // MOVE-23 (Christian, 2026-12-26): 2" to the bank, 3" up it: with 5" the third step does not fit, with 8" it gets there
        g.pullToward(g.models[1], g.models[0], 5, ones())
        assertEquals(Pos(7, 5), g.models[1].pos, log.toString())
        assertTrue(Pos(6, 5) !in g.puppetLines(g.models[1], 3) && Pos(6, 5) in g.puppetLines(g.models[1], 4), "a forced line from its foot: 1\" along and 3\" up")
        g.models[1].pos = Pos(9, 5)
        g.pullToward(g.models[1], g.models[0], 8, ones())
        assertTrue(g.contact(g.models[1].pos, g.models[1], g.models[0]) || g.models[1].pos == Pos(4, 5), "${g.models[1].pos}")
        assertEquals(0, climbRolls(), log.toString())
    }

    @Test fun `Puppet Master offers no Down model, and a forced line leaves a Down model where it is (Heretic Legions p8, Rulebook p11)`() {
        val g = game(Triple(0, "heretic-priest", 3), Triple(1, "yeoman", 8), Triple(1, "yeoman", 10))
        g.models[1].status = Status.DOWN
        val targets = g.legalActions().filterIsInstance<Action.Cast>().filter { it.spell == "puppet-master" }.map { it.targetId }
        assertTrue(1 !in targets && 2 in targets, targets.toString())
        g.forcedLine(g.models[0], g.models[1], 3, "Puppet Master", ones())
        assertEquals(Pos(8, 5), g.models[1].pos); assertTrue(travels().isEmpty())
    }

    @Test fun `a forced move is drawn thrown - kind forced, or forced-down for a model that was Down (APP-78)`() {
        for (down in listOf(false, true)) {
            val g = game(Triple(0, "sorcerer+light-of-samael", 3), Triple(1, "yeoman", 12))
            if (down) g.models[1].status = Status.DOWN
            g.driveBack(g.models[1], g.models[0], 3, ones())
            assertEquals(listOf(if (down) "forced-down" else "forced"), travels().map { it.kind }, "down=$down: $log")
        }
    }
}
