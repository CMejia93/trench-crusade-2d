package tc.engine.sim

import tc.engine.data.GameData
import tc.engine.dice.SeededRng
import tc.engine.play.EyeCamera
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Phase 4 of docs/tabletop-movement-v1.1.md: Line of Sight from a model's eyes to any part of the target's body (Rulebook V1.1 p.15, "Line of Sight",
 * "Partial Line of Sight", "Points on the battlefield"), Cover from a terrain piece the target touches that partially blocks it (p.19, "Cover"), and
 * BLAST hitting the models that see the point (p.24).
 */
class SightTest {
    private val data = GameData.loadBundled()
    private val cache = OddsCache(data)
    private fun p(x: Int, y: Int) = Pos(x, y)

    private fun game(board: Board, vararg ms: Triple<Int, String, Pos>): GameState {
        val models = ms.mapIndexed { i, (side, id, pos) -> ModelState(i, side, i, data.model(id), pos) }
        val g = GameState(data, board, models, 5, cache, ArrayList())
        g.startTurn(SeededRng(1)); g.beginActivation(models[0])
        return g
    }

    /** A 20x11 table; `pieces` maps cells to (kind, obstacle height); `ground` raises cells. */
    private fun board(pieces: Map<Pos, Pair<Terrain, Int>> = emptyMap(), ground: Map<Pos, Int> = emptyMap(), smoke: Set<Pos> = emptySet()): Board {
        val w = 20; val h = 11
        fun at(i: Int) = Pos(i % w, i / w)
        return Board(w, h, List(w * h) { pieces[at(it)]?.first ?: Terrain.OPEN }, List(w * h) { ground[at(it)] ?: 0 },
            obstacles = List(w * h) { pieces[at(it)]?.second ?: 0 }, smoke = smoke)
    }

    /** A run of cells in column `x`, rows 4-6. */
    private fun column(x: Int, t: Terrain, height: Int) = (4..6).associate { Pos(x, it) to (t to height) }

    @Test fun `p15 in the open the whole body is seen`() {
        val g = game(board(), Triple(0, "azeb-skirmisher", p(2, 5)), Triple(1, "azeb-skirmisher", p(10, 5)))
        assertEquals(Sight.View.FULL, g.view(g.models[0], g.models[1]))
        assertFalse(g.inCover(g.models[0], g.models[1]))
    }

    @Test fun `p19 a 1 inch barricade the target touches gives a partial Line of Sight and Cover`() {
        val g = game(board(column(9, Terrain.COVER, 1)), Triple(0, "azeb-skirmisher", p(2, 5)), Triple(1, "azeb-skirmisher", p(10, 5)))
        assertEquals(Sight.View.PARTIAL, g.view(g.models[0], g.models[1]), "the legs are hidden, the head and shoulders are not")
        assertTrue(g.sees(g.models[0], g.models[1]))
        assertTrue(g.inCover(g.models[0], g.models[1]))
    }

    @Test fun `p19 the same barricade two inches in front of the target hides its legs but gives no Cover`() {
        val g = game(board(column(7, Terrain.COVER, 1)), Triple(0, "azeb-skirmisher", p(2, 5)), Triple(1, "azeb-skirmisher", p(10, 5)))
        assertEquals(Sight.View.PARTIAL, g.view(g.models[0], g.models[1]))
        assertFalse(g.inCover(g.models[0], g.models[1]), "the model is not in contact with the piece")
    }

    @Test fun `p19 a piece narrower than the base gives no Cover`() {
        val crate = mapOf(p(9, 5) to (Terrain.COVER to 1))
        val azeb = game(board(crate), Triple(0, "azeb-skirmisher", p(2, 5)), Triple(1, "azeb-skirmisher", p(10, 5)))
        assertTrue(azeb.inCover(azeb.models[0], azeb.models[1]), "a 1\" crate is as wide as a 25mm base")
        val lion = game(board(crate), Triple(0, "azeb-skirmisher", p(2, 5)), Triple(1, "lion-of-jabir", p(12, 5)))
        lion.models[1].at = Pt(1099, 550)    // base touching the crate
        assertFalse(lion.inCover(lion.models[0], lion.models[1]), "but not as wide as a 50mm one")
    }

    @Test fun `p19 a piece lower than half an inch gives no Cover`() {
        val g = game(board(column(9, Terrain.COVER, 0)), Triple(0, "azeb-skirmisher", p(2, 5)), Triple(1, "azeb-skirmisher", p(10, 5)))
        assertFalse(g.inCover(g.models[0], g.models[1]))
    }

    @Test fun `p15 a wall fragment taller than the model hides it, and a model 3 inches up sees over it`() {
        val wall = column(9, Terrain.BLOCKER, 2)
        val low = game(board(wall), Triple(0, "azeb-skirmisher", p(2, 5)), Triple(1, "azeb-skirmisher", p(14, 5)))
        assertEquals(Sight.View.NONE, low.view(low.models[0], low.models[1]))
        assertFalse(low.sees(low.models[0], low.models[1]))
        val platform = (1..3).flatMap { x -> (3..7).map { y -> Pos(x, y) } }.associateWith { 3 }
        val high = game(board(wall, platform), Triple(0, "azeb-skirmisher", p(2, 5)), Triple(1, "azeb-skirmisher", p(14, 5)))
        assertTrue(high.sees(high.models[0], high.models[1]), "the eyes are 4.3\" up, the line clears the wall")
        assertFalse(high.inCover(high.models[0], high.models[1]), "the target does not touch the wall")
    }

    /** SIM-53: a Hunter 3" up and a Lazarist Communicant (40 mm base, 52 mm tall) 21.5" away behind two stone steps, 3" and 2" high; without them when `steps` is false. */
    private fun behindSteps(steps: Boolean): GameState {
        val w = 30; val h = 11
        fun ground(p: Pos) = when { p.x <= 4 -> 3; !steps || p.x != 21 -> 0; p.y in 3..5 -> 3; p.y == 6 -> 2; else -> 0 }
        val b = Board(w, h, List(w * h) { Terrain.OPEN }, List(w * h) { ground(Pos(it % w, it / w)) })
        val g = game(b, Triple(0, "hunter-left-hand-path", p(2, 6)), Triple(1, "lazarist-communicant", p(24, 5)))
        g.models[0].at = Pt(250, 650); g.models[1].at = Pt(2400, 560)
        return g
    }

    @Test fun `p15 the air beside a helmet is no part of the target`() {
        val open = behindSteps(false)
        assertEquals(Sight.View.FULL, open.view(open.models[0], open.models[1]))
        assertTrue(open.legalActions().any { it is Action.Shoot }, "in range and in the open: a shot")
        val g = behindSteps(true)
        assertEquals(Sight.View.NONE, g.view(g.models[0], g.models[1]), "the steps cover the whole figure")
        assertFalse(g.sees(g.models[0], g.models[1]))
        assertFalse(g.legalActions().any { it is Action.Shoot }, "nothing of it to shoot at")
    }

    @Test fun `p15 a big base half behind a wall is still seen`() {
        val wall = (0..5).associate { Pos(9, it) to (Terrain.BLOCKER to 4) }
        val g = game(board(wall), Triple(0, "azeb-skirmisher", p(2, 5)), Triple(1, "desecrated-saint", p(12, 5)))
        g.models[0].at = Pt(250, 600); g.models[1].at = Pt(1250, 600)   // the wall ends level with the middle of both
        assertEquals(Sight.View.PARTIAL, g.view(g.models[0], g.models[1]))
    }

    @Test fun `p15 a taller body shows over a wall that hides a smaller one`() {
        val wall = (2..8).associate { Pos(9, it) to (Terrain.BLOCKER to 2) }
        // RULES-14: bodies are the models' own heights (docs/model-heights-v1.1.md): the Azeb 34 mm, the Desecrated Saint 82 mm (the 50mm Lion of Jabir
        // that stood here was 2.25" tall from its base; it is 38 mm now and hides too)
        val g = game(board(wall), Triple(0, "lion-of-jabir", p(2, 5)), Triple(1, "azeb-skirmisher", p(10, 3)), Triple(1, "desecrated-saint", p(11, 7)))
        assertFalse(g.sees(g.models[0], g.models[1]), "a 1.34\" Azeb hides behind a 2\" wall")
        assertTrue(g.sees(g.models[0], g.models[2]), "a 3.23\" Desecrated Saint's head shows over it")
    }

    @Test fun `p15 smoke hides but is no Cover`() {
        val smoke = (4..6).map { Pos(9, it) }.toSet()
        val g = game(board(smoke = smoke), Triple(0, "azeb-skirmisher", p(2, 5)), Triple(1, "azeb-skirmisher", p(10, 5)))
        assertFalse(g.sees(g.models[0], g.models[1]))
        assertFalse(g.inCover(g.models[0], g.models[1]))
    }

    @Test fun `p24 BLAST hits only the models that see the point`() {
        val wall = column(9, Terrain.BLOCKER, 3)
        val g = game(board(wall), Triple(0, "azeb-skirmisher", p(2, 5)), Triple(1, "azeb-skirmisher", p(10, 5)), Triple(1, "azeb-skirmisher", p(7, 7)))
        assertFalse(g.pointSees(p(8, 5), g.models[1]), "behind the wall")
        assertTrue(g.pointSees(p(8, 5), g.models[2]), "in the open")
        val hit = g.blastHits(p(8, 5), 3, g.models[0]).map { it.first.id }
        assertTrue(2 in hit && 1 !in hit, "hit: $hit")
    }

    @Test fun `p15 a point on the ground behind a low wall is out of sight, one in front of it is not`() {
        val wall = column(9, Terrain.BLOCKER, 2)
        val g = game(board(wall), Triple(0, "azeb-skirmisher", p(2, 5)))
        assertFalse(g.seesPoint(g.models[0], p(10, 5)))
        assertTrue(g.seesPoint(g.models[0], p(8, 5)))
    }

    // ---------- SIM-50: a model touching low cover sees over it (Christian, 2026-12-22; Rulebook p.15 and p.19 do not say how) ----------

    /** A 30x11 table with a 3" parapet over x 0-5 and an obstacle `ob` high along its lip (x = 5); `deck` makes the parapet a gun deck. */
    private fun nest(ob: Int = 1, look: Look = Look.SANDBAGS, deck: Boolean = false, smoke: Set<Pos> = emptySet()): Board {
        val w = 30; val h = 11
        fun lip(i: Int) = !deck && i % w == 5
        return Board(w, h, List(w * h) { if (lip(it)) Terrain.COVER else Terrain.OPEN }, List(w * h) { if (!deck && it % w <= 5) 3 else 0 },
            obstacles = List(w * h) { if (lip(it)) ob else 0 }, looks = List(w * h) { if (lip(it)) look else Look.NONE }, smoke = smoke,
            decks = if (!deck) emptyMap() else (0..5).flatMap { x -> (0 until h).map { y ->
                Pos(x, y, 1) to if (x == 5) Deck(3, Terrain.COVER, ob, look) else Deck(3) } }.toMap())
    }

    /** `id` in the nest, its base `gap` inches from the obstacle on the lip, and an Azeb on the ground, its centre `d` + 1/2" from the foot of the parapet. */
    private fun overLip(b: Board, id: String, d: Double, gap: Double = 0.0): GameState {
        val r = Geometry.radius(data.model(id).baseMm); val up = if (b.decks.isEmpty()) 0 else 1
        val g = game(b, Triple(0, id, Pos(3, 5, up)), Triple(1, "azeb-skirmisher", p(10, 5)))
        g.models[0].at = Pt(((5 - gap - r) * 100).toInt(), 550, up)
        g.models[1].at = Pt(((6 + d) * 100).toInt() + 50, 550)
        return g
    }

    private fun assertSeenBothWays(g: GameState, what: String) {
        val (high, low) = g.models
        assertTrue(g.sees(high, low), "$what: sees over the sandbags it touches")
        assertFalse(g.inCover(high, low), "$what: the man on open ground touches nothing")
        assertEquals(Sight.View.PARTIAL, g.view(low, high), "$what: is seen back, only partly")
        assertTrue(g.inCover(low, high), "$what: and is in Cover")
    }

    private fun assertHidden(g: GameState, what: String) {
        assertFalse(g.sees(g.models[0], g.models[1]), what); assertFalse(g.sees(g.models[1], g.models[0]), "$what, nor back")
    }

    @Test fun `p15 a model in a raised nest sees over the sandbags it touches and is seen in Cover`() {
        for (id in listOf("janissary", "hell-knight")) for (d in listOf(2.0, 6.0, 13.0)) assertSeenBothWays(overLip(nest(), id, d), "$id at $d")
    }

    @Test fun `p15 the same over the sandbags of a gun deck`() {
        for (d in listOf(2.0, 6.0, 13.0)) assertSeenBothWays(overLip(nest(deck = true), "janissary", d), "deck at $d")
    }

    @Test fun `p15 one cell away from the sandbags nothing changes`() {
        for (deck in listOf(false, true)) for (d in listOf(2.0, 6.0)) assertHidden(overLip(nest(deck = deck), "janissary", d, gap = 1.0), "deck $deck at $d")
    }

    @Test fun `p15 a wall fragment taller than the eyes and smoke on the sandbags still hide`() {
        for (d in listOf(2.0, 6.0, 13.0)) {
            assertHidden(overLip(nest(2, Look.STONE_WALL), "janissary", d), "wall at $d")
            assertHidden(overLip(nest(smoke = (0..10).map { Pos(5, it) }.toSet()), "janissary", d), "smoke at $d")
        }
    }

    @Test fun `p15 only the obstacle is looked over, not the ground under it`() {
        assertHidden(overLip(nest(), "janissary", 0.1), "a man at the foot of the parapet is under its lip")
    }

    @Test fun `p15 the crates a model stands on are ground to it`() {
        val stack = (3..5).flatMap { x -> (3..7).map { y -> Pos(x, y) to (Terrain.COVER to 2) } }.toMap()
        val b = board(stack); val r = Geometry.radius(25)
        assertFalse(Sight.looksOver(b, Pos(5, 5), 4.5, 5.5, 3.2, r, 2.0), "level with its feet")
        assertTrue(Sight.looksOver(b, Pos(5, 5), 4.5, 5.5, 2.2, r, 1.0), "from a floor 1 inch lower it is an obstacle")
    }

    @Test fun `p19 a barricade both models touch still gives Cover`() {
        val g = game(board(column(6, Terrain.COVER, 1)), Triple(0, "azeb-skirmisher", p(5, 5)), Triple(1, "azeb-skirmisher", p(7, 5)))
        assertTrue(g.sees(g.models[0], g.models[1])); assertTrue(g.inCover(g.models[0], g.models[1])); assertTrue(g.inCover(g.models[1], g.models[0]))
    }

    @Test fun `p15 the points on the ground and the Eye view agree`() {
        val g = overLip(nest(), "janissary", 6.0); val m = g.models[0]
        assertTrue(g.seesPoint(m, p(12, 5)), "over the sandbags")
        assertFalse(g.seesPoint(m, p(6, 5)), "under the lip")
        // from x = 10: the lines to x = 9 skim less than 1mm over the lip, where the crosshair takes the lip (as in EyeCameraTest, the standard tables)
        for (x in 10..24) for (y in 1..9) {
            val hit = EyeCamera.lookingAt(g, m, p(x, y)).hit(g.board) as? EyeCamera.Hit.Point
            assertEquals(g.seesPoint(m, p(x, y)), hit?.cell == p(x, y), "($x, $y)")
        }
        val back = overLip(nest(), "janissary", 6.0, gap = 1.0)
        assertFalse(back.seesPoint(back.models[0], p(12, 5)), "not from an inch behind them")
    }

    @Test fun `p31 smoke in the way is told apart from a wall`() {
        fun hides(b: Board, at: Pos = p(12, 5)): Boolean {
            val g = game(b, Triple(0, "azeb-skirmisher", p(2, 5)), Triple(1, "azeb-skirmisher", at))
            return g.smokeHides(g.models[0], g.models[1]).also { assertEquals(it, g.smokeHides(g.models[1], g.models[0]), "both ways") }
        }
        val smoke = (2..8).map { p(7, it) }.toSet(); val wall = (0..10).associate { p(5, it) to (Terrain.WALL to 0) }
        assertTrue(hides(board(smoke = smoke)))
        assertFalse(hides(board()), "nothing in the way")
        assertFalse(hides(board(wall)), "a wall")
        assertFalse(hides(board(smoke = smoke), p(5, 5)), "the smoke is behind it")
        val g = game(board(wall, smoke = smoke), Triple(0, "azeb-skirmisher", p(2, 5)), Triple(1, "azeb-skirmisher", p(12, 5)))
        assertFalse(g.smokeHides(g.models[0], g.models[1]), "the wall comes first")
        assertTrue(g.smokeHides(g.models[1], g.models[0]), "from the other side the smoke does")
        // the sandbag ring and the smoke of the table where it was reported (Cinder Shelf, gone with SCENARIOS-21): the lines to the legs stop at the sandbags, those over them at the smoke
        val shelf = game(Maps.board(MapLayout("ring", "Ring", 36, 36, listOf(Placement(TerrainPieces.sandbagRing(5), 21, 5, single = true))).withSmoke(17, 5)), Triple(0, "shock-trooper", p(31, 9)), Triple(1, "heretic-raider", p(23, 7)))
        assertFalse(shelf.sees(shelf.models[0], shelf.models[1])); assertTrue(shelf.smokeHides(shelf.models[0], shelf.models[1]))
        val part = game(board(smoke = setOf(p(7, 5))), Triple(0, "azeb-skirmisher", p(2, 5)), Triple(1, "azeb-skirmisher", p(8, 5)))
        assertEquals(!part.sees(part.models[0], part.models[1]), part.smokeHides(part.models[0], part.models[1]), "only where there is no Line of Sight")
    }
}
