package tc.engine.sim

import tc.engine.data.GameData
import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SimTest {
    private val data = TestShared.data
    private val cache = TestShared.cache

    /** Builds a game on an open or custom board with models at exact positions: (side, model id, x, y). */
    private fun setup(vararg ms: Triple<Int, String, Pos>, board: Board = Board.open(20, 12), d: GameData = data): GameState {
        val c = if (d === data) cache else OddsCache(d)
        val models = ms.mapIndexed { i, (side, id, pos) -> ModelState(i, side, i, d.model(id), pos) }
        return GameState(d, board, models, 5, c)
    }
    private fun p(x: Int, y: Int) = Pos(x, y)
    private fun GameState.start(i: Int): GameState { startTurn(SeededRng(1)); beginActivation(models[i]); return this }

    // ---------- board ----------
    @Test
    fun `walls block line of sight and the line is symmetric`() {
        val cells = MutableList(10 * 10) { Terrain.OPEN }
        cells[5 * 10 + 5] = Terrain.WALL
        val b = Board(10, 10, cells)
        assertFalse(b.hasLos(p(2, 5), p(8, 5)))
        assertTrue(b.hasLos(p(2, 2), p(8, 2)))
        for (a in listOf(p(0, 0), p(3, 7), p(9, 2))) for (c in listOf(p(9, 9), p(1, 4), p(6, 6)))
            assertEquals(b.hasLos(a, c), b.hasLos(c, a))
    }

    @Test
    fun `cover touching the target on the line of fire, or under it, counts as cover`() {
        val cells = MutableList(10 * 10) { Terrain.OPEN }
        cells[3 * 10 + 4] = Terrain.COVER
        val b = Board(10, 10, cells)
        assertTrue(b.targetInCover(p(0, 3), p(5, 3)), "cover right in front of the target")
        assertTrue(b.targetInCover(p(0, 0), p(4, 3)), "target standing on the cover")
        assertFalse(b.targetInCover(p(0, 3), p(8, 3)), "cover far in front of the target is not in contact with it")
        assertFalse(b.targetInCover(p(8, 3), p(5, 3)), "cover behind the target, the shooter on the far side, is not between them")
        assertFalse(b.targetInCover(p(0, 0), p(8, 0)))
    }

    // ---------- legal actions ----------
    @Test
    fun `an engaged model can fight, retreat or move beside its enemy but not charge or shoot`() {
        val g = setup(Triple(0, "janissary", p(5, 5)), Triple(1, "azeb-skirmisher", p(6, 5))).start(0)
        val legal = g.legalActions()
        assertTrue(legal.any { it is Action.Fight })
        assertTrue(legal.any { it is Action.Retreat })
        assertTrue(legal.none { it is Action.Charge || it is Action.Shoot })
        // RULES-32 (Rulebook p.17): it may Move as long as it stays within 1" of every enemy it started within 1" of
        val moves = legal.filterIsInstance<Action.Move>()
        assertTrue(moves.isNotEmpty() && moves.all { g.touch(it.to, g.models[0], g.models[1]) })
    }

    @Test
    fun `moves never end beside an enemy, in a wall, or on another model`() {
        val cells = MutableList(20 * 12) { Terrain.OPEN }
        cells[5 * 20 + 7] = Terrain.WALL
        val g = setup(Triple(0, "janissary", p(5, 5)), Triple(1, "azeb-skirmisher", p(9, 5)), Triple(0, "azeb-flamer", p(5, 6)),
            board = Board(20, 12, cells)).start(0)
        val moves = g.legalActions().filterIsInstance<Action.Move>().map { it.to }
        assertTrue(moves.isNotEmpty())
        for (to in moves) {
            assertTrue(cheb(to, p(9, 5)) > 1, "$to is beside the enemy")
            assertTrue(to != p(7, 5) && to != p(5, 6), "$to is blocked")
            assertTrue(cheb(to, p(5, 5)) <= 6)
        }
    }

    @Test
    fun `charge needs line of sight and a path`() {
        val g = setup(Triple(0, "janissary", p(2, 5)), Triple(1, "azeb-skirmisher", p(9, 5))).start(0)
        assertTrue(g.legalActions().any { it is Action.Charge })
        val cells = MutableList(20 * 12) { Terrain.OPEN }
        for (y in 0 until 12) cells[y * 20 + 5] = Terrain.WALL
        val g2 = setup(Triple(0, "janissary", p(2, 5)), Triple(1, "azeb-skirmisher", p(9, 5)), board = Board(20, 12, cells)).start(0)
        assertTrue(g2.legalActions().none { it is Action.Charge })
        val far = setup(Triple(0, "janissary", p(0, 5)), Triple(1, "azeb-skirmisher", p(19, 5))).start(0)
        assertTrue(far.legalActions().none { it is Action.Charge })
    }

    @Test
    fun `a Down model stands up and moves at half speed`() {
        val g = setup(Triple(0, "janissary", p(5, 5)), Triple(1, "azeb-skirmisher", p(15, 5)))
        g.models[0].status = Status.DOWN
        g.startTurn(SeededRng(1)); g.beginActivation(g.models[0])
        assertEquals(Status.ACTIVE, g.models[0].status)
        val far = g.legalActions().filterIsInstance<Action.Move>().maxOf { cheb(it.to, p(5, 5)) }
        assertEquals(3, far)
    }

    @Test
    fun `HEAVY weapons stop non-STRONG models from moving and shooting in one activation`() {
        val json = { m: String -> """{"rulesVersion":"1.1","items":[$m]}""" }
        fun model(id: String, kw: String) = """{"id":"$id","name":"$id","faction":"f","role":"r","baseMm":25,"move":6,"ranged":0,"melee":0,"baseCost":10,"weapons":["cannon","club"],"keywords":[$kw]}"""
        val d = GameData.fromJson(
            json(model("weak", "") + "," + model("strong", "\"STRONG\"")),
            json("""{"id":"cannon","name":"Cannon","kind":"RANGED","range":20,"tags":["HEAVY"]},{"id":"club","name":"Club","kind":"MELEE"}"""),
            json(""),
        )
        for ((id, canBoth) in listOf("weak" to false, "strong" to true)) {
            val g = setup(Triple(0, id, p(2, 5)), Triple(1, id, p(12, 5)), d = d).start(0)
            val shootFirst = g.legalActions().first { it is Action.Shoot }
            g.apply(shootFirst, SeededRng(2))
            assertEquals(canBoth, g.legalActions().any { it is Action.Move }, "$id move after shooting")
            val g2 = setup(Triple(0, id, p(2, 5)), Triple(1, id, p(12, 5)), d = d).start(0)
            g2.apply(g2.legalActions().first { it is Action.Move }, SeededRng(2))
            assertEquals(canBoth, g2.legalActions().any { it is Action.Shoot }, "$id shoot after moving")
        }
    }

    @Test
    fun `shooting is refused after a non-ASSAULT shot ends the chance to fight`() {
        val g = setup(Triple(0, "azeb-skirmisher", p(2, 5)), Triple(1, "azeb-skirmisher", p(8, 5))).start(0)
        g.apply(g.legalActions().first { it is Action.Shoot }, SeededRng(3))
        assertTrue(g.legalActions().none { it is Action.Shoot || it is Action.Charge })
    }

    // ---------- retreat ----------
    @Test
    fun `retreat either escapes or fails after a free strike`() {
        var escaped = 0; var stuck = 0
        for (seed in 1L..300L) {
            val g = setup(Triple(0, "azeb-skirmisher", p(5, 5)), Triple(1, "lion-of-jabir", p(6, 5))).start(0)
            val to = g.legalActions().filterIsInstance<Action.Retreat>().first { it.to == p(1, 5) || it.to.x <= 2 }
            g.apply(to, SeededRng(seed))
            val m = g.models[0]
            if (m.status == Status.ACTIVE) { escaped++; assertEquals(to.to, m.pos) } else { stuck++; assertEquals(p(5, 5), m.pos.takeIf { m.alive } ?: p(5, 5)) }
        }
        assertTrue(escaped > 0 && stuck > 0, "escaped=$escaped stuck=$stuck")
    }

    // ---------- morale ----------
    @Test
    fun `failing morale twice makes a warband flee and lose`() {
        val g = setup(Triple(0, "azeb-skirmisher", p(1, 1)), Triple(0, "azeb-skirmisher", p(1, 3)), Triple(1, "azeb-skirmisher", p(15, 5)))
        g.models[0].status = Status.DOWN; g.models[1].status = Status.DOWN
        g.turn = 1; g.initiative = 1
        g.endTurn(ScriptedRng(listOf(1, 1)))
        assertTrue(g.shaken[0]); assertFalse(g.over)
        g.turn = 2
        g.endTurn(ScriptedRng(listOf(1, 1)))
        assertTrue(g.over); assertEquals(1, g.winner); assertTrue(g.endReason.contains("flees"))
    }

    @Test
    fun `passing a morale check clears Shaken`() {
        val g = setup(Triple(0, "azeb-skirmisher", p(1, 1)), Triple(0, "azeb-skirmisher", p(1, 3)), Triple(1, "azeb-skirmisher", p(15, 5)))
        g.models[0].status = Status.DOWN; g.models[1].status = Status.DOWN
        g.turn = 1; g.initiative = 1
        g.endTurn(ScriptedRng(listOf(1, 1)))
        g.turn = 2
        g.endTurn(ScriptedRng(listOf(6, 5)))
        assertFalse(g.shaken[0]); assertFalse(g.over)
    }

    // ---------- whole games ----------
    private val big = Warband("big", listOf("yuzbasi", "janissary", "brazen-bull", "lion-of-jabir"))
    private val small = Warband("small", listOf("jabirean-alchemist", "sultanate-sapper", "azeb-skirmisher", "azeb-flamer", "azeb-skirmisher"))

    /** TEST-6: quick sample = game 0 (aggressive); all 60 games are the slow test below. */
    @Test
    fun `games keep their invariants and finish quick sample`() = playGames(0 until 1)

    @org.junit.jupiter.api.Tag("slow")
    @Test
    fun `games keep their invariants and always finish`() = playGames(0 until 60)

    private fun playGames(range: IntRange) {
        for (i in range) {
            val bad = ArrayList<String>()
            val r = Simulator.playOne(data, cache, big, small, 5, i,
                if (i % 3 == 0) Personality.AGGRESSIVE else if (i % 3 == 1) Personality.DEFENSIVE else Personality.BALANCED, afterAction = { bad += it.invariantViolations() })
            assertTrue(bad.isEmpty(), bad.toString())
            assertTrue(r.turns <= 5)
        }
    }

    @org.junit.jupiter.api.Tag("slow")
    @Test
    fun `random legal play never throws or breaks invariants`() {
        for (seed in 1L..40L) {
            val rng = SeededRng(seed)
            val g = Simulator.newGame(data, cache, big, small, seed % 2 == 0L, rng)
            var steps = 0
            while (!g.over && steps++ < 5000) {
                g.startTurn(rng)
                while (!g.over) {
                    val side = g.sideToAct() ?: break
                    val m = g.candidates(side).let { it[rng.nextInt(it.size)] }
                    g.beginActivation(m)
                    var guard = 0
                    while (!g.over && g.active != null && guard++ < 12) {
                        val legal = g.legalActions()
                        val a = legal[rng.nextInt(legal.size)]
                        if (a is Action.End) break
                        g.apply(a, rng)
                        assertTrue(g.invariantViolations().isEmpty(), g.invariantViolations().toString())
                    }
                    g.endActivation()
                }
                if (!g.over) g.endTurn(rng)
            }
            assertTrue(g.over)
        }
    }

    @Test
    fun `same seed gives the same game log`() {
        fun run(): List<String> { val l = ArrayList<String>(); Simulator.playOne(data, cache, big, small, 9, 4, log = l); return l }
        assertEquals(run(), run())
    }

    @org.junit.jupiter.api.Tag("slow")
    @Test
    fun `a mirror match is fair`() {
        val w = Warband("mirror", listOf("yuzbasi", "janissary"))
        val r = Simulator.runBatch(data, w, w, 800, seed = 11, cache = cache)
        val diff = Math.abs(r.winRate(0) - r.winRate(1))
        assertTrue(diff < 0.09, "A ${r.winRate(0)} vs B ${r.winRate(1)}")
    }

    @org.junit.jupiter.api.Tag("slow")
    @Test
    fun `the stronger warband wins more often`() {
        val strong = Warband("strong", listOf("yuzbasi", "janissary", "janissary"))
        val weak = Warband("weak", listOf("azeb-skirmisher", "azeb-skirmisher", "azeb-flamer"))
        val r = Simulator.runBatch(data, strong, weak, 300, seed = 21, cache = cache)
        assertTrue(r.winRate(0) > r.winRate(1) + 0.2, "strong ${r.winRate(0)} weak ${r.winRate(1)}")
    }

    @org.junit.jupiter.api.Tag("slow")
    @Test
    fun `batch results do not depend on thread scheduling`() {
        val w = Warband("w", listOf("janissary", "azeb-skirmisher"))
        val a = Simulator.runBatch(data, w, w, 40, seed = 5, cache = cache, parallel = true)
        val b = Simulator.runBatch(data, w, w, 40, seed = 5, cache = OddsCache(data), parallel = false)
        assertEquals(a.wins.toList(), b.wins.toList())
        assertEquals(a.draws, b.draws)
        assertEquals(a.avgTurns, b.avgTurns)
    }
}
