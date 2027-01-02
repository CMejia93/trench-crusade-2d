package tc.engine.sim

import tc.engine.data.GameData
import tc.engine.dice.SeededRng
import tc.engine.play.EyeCamera
import tc.engine.play.Projectiles
import tc.engine.play.V3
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

    /** SIM-71: a 3 by 3 heap of rubble (cells 9-11, 4-6) with the target on its middle; `front` is a column of 2" sandbags on its west side. */
    private fun heap(front: Boolean): Board = board((9..11).flatMap { x -> (4..6).map { y -> p(x, y) to (Terrain.COVER to 1) } }.toMap() +
        if (front) column(9, Terrain.COVER, 2) else emptyMap())
    private val fourSides = listOf(p(2, 5), p(18, 5), p(10, 0), p(10, 10))
    private fun from(b: Board, at: Pos, target: Pos = p(10, 5), id: String = "azeb-skirmisher"): GameState =
        game(b, Triple(0, "azeb-skirmisher", at), Triple(1, id, target))
    private fun covered(g: GameState) = g.inCover(g.models[0], g.models[1])

    @Test fun `p19 a model standing on rubble in plain view has no Cover`() {
        for (at in fourSides) assertFalse(covered(from(heap(false), at)), "from $at")
    }

    @Test fun `p19 sandbags rising over the feet of a model on rubble give Cover from their side only`() {
        for (at in fourSides) assertEquals(at == fourSides[0], covered(from(heap(true), at)), "from $at")
    }

    @Test fun `p19 a line of sandbags covers from across it, not along it or behind the target`() {
        val b = board(column(9, Terrain.COVER, 1))
        assertTrue(covered(from(b, p(2, 5))))
        for (at in listOf(p(10, 0), p(10, 10), p(18, 5))) assertFalse(covered(from(b, at)), "from $at")
    }

    /** SIM-69 (Christian, 2026-12-28): sandbags are 0.35" thick, not an inch, so from a flat angle the line of fire passes beside them: nothing is hidden and there is no Cover. */
    @Test fun `p19 a line of sandbags covers from across it, and not from a flat angle in plain view`() {
        fun bag(i: Int) = i % 20 == 9 && i / 20 in 4..6
        val b = Board(20, 11, List(220) { if (bag(it)) Terrain.COVER else Terrain.OPEN }, obstacles = List(220) { if (bag(it)) 1 else 0 }, looks = List(220) { if (bag(it)) Look.SANDBAGS else Look.NONE })
        fun at(degrees: Int): GameState {
            val g = from(b, p(2, 5)); val t = g.models[1]; t.at = Pt(1000 + (g.rad(t) * 100).toInt() + 1, 550); val a = Math.toRadians(degrees.toDouble())
            val x = t.at.x - (600 * kotlin.math.cos(a)).toInt(); val y = t.at.y + (600 * kotlin.math.sin(a)).toInt()
            g.models[0].pos = Pos(x / 100, y / 100); g.models[0].at = Pt(x, y); return g
        }
        for (d in listOf(0, 30, -30)) assertTrue(covered(at(d)), "$d degrees from straight across")
        for (d in listOf(70, -70)) { val g = at(d); assertEquals(Sight.View.FULL, g.view(g.models[0], g.models[1]), "$d degrees"); assertFalse(covered(g), "$d degrees") }
    }

    /** SIM-71: a 50mm base on 1" of ground, seen only by looking over a 1" barrel `cells` wide, on the same ground. */
    private fun overBarrel(vararg cells: Pos): GameState {
        val w = 20; val h = 11
        fun at(i: Int) = Pos(i % w, i / w)
        val b = Board(w, h, List(w * h) { if (at(it) in cells) Terrain.COVER else Terrain.OPEN }, List(w * h) { if (at(it) in cells || at(it).x >= 10) 1 else 0 },
            obstacles = List(w * h) { if (at(it) in cells) 1 else 0 })
        val g = game(b, Triple(0, "azeb-skirmisher", p(4, 5)), Triple(1, "lion-of-jabir", p(10, 5)))
        g.models[1].at = Pt(1099, 550)
        return g
    }

    @Test fun `p19 a 50mm base seen only over one 1 inch barrel is seen but has no Cover, over a wider one it has`() {
        val one = overBarrel(p(9, 5))
        assertEquals(Sight.View.PARTIAL, one.view(one.models[0], one.models[1]))
        assertFalse(covered(one))
        assertTrue(covered(overBarrel(p(9, 4), p(9, 5))))
    }

    /** SIM-71: two 1" pieces side by side, or one 2" piece, in front of the target. */
    private fun pieces(one: Boolean): Board {
        val w = 20; val h = 11
        fun at(i: Int) = Pos(i % w, i / w)
        val cells = listOf(p(9, 5), p(9, 6))
        val features = (if (one) listOf(cells) else cells.map { listOf(it) }).mapIndexed { i, c -> TerrainFeature("c$i", FeatureKind.CRATER_FIELD, "c$i", c.toSet()) }
        return Board(w, h, List(w * h) { if (at(it) in cells) Terrain.COVER else Terrain.OPEN }, obstacles = List(w * h) { if (at(it) in cells) 1 else 0 }, features = features)
    }

    @Test fun `p19 two narrow pieces side by side do not add up to a wide one`() {
        fun covers(one: Boolean, id: String): Boolean { val g = from(pieces(one), p(2, 5), id = id); g.models[1].at = Pt(1000 + (g.rad(g.models[1]) * 100).toInt() + 1, 600); return covered(g) }
        assertTrue(covers(false, "azeb-skirmisher")); assertFalse(covers(false, "lion-of-jabir")); assertTrue(covers(true, "lion-of-jabir"))
    }

    @Test fun `p19 a gun battery and a cache on rubble in plain view have no Cover`() {
        val g = from(heap(false), p(2, 5))
        g.batteries += GameState.Battery(0); g.placeBattery(g.batteries[0], p(2, 5))
        assertFalse(g.batteryCover(g.batteries[0], g.models[1]))
        val cache = g.sceneMarker(SceneMarkerKind.CACHE, 1, Pt.centreOf(p(10, 5)))
        val gun = data.weaponsOf(g.models[0].def).first { it.kind == tc.engine.data.WeaponKind.RANGED }
        assertFalse(g.cacheContext(g.models[0], gun, cache).targetInCover)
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

    // ---------- SIM-68: a landmark hides only what is behind its own shape (Rulebook p.15; p.30 makes it Impassable, not a wall for sight) ----------

    /** A bare table with [piece] in the middle, and the cells it made impassable. */
    private fun around(piece: Piece): Pair<Board, Set<Pos>> {
        val b = Maps.board(MapLayout("one", "One", 36, 36, listOf(Placement(piece, 16, 16, single = true))))
        return b to b.features.flatMap { it.cells }.filterTo(HashSet()) { b.at(it) == Terrain.WALL && !b.isRim(it) }
    }
    /** Two Azebs [off] hundredths of an inch from level with the middle of the piece, [gap] cells from its left and its right side. */
    private fun across(piece: Piece, gap: Int = 3, off: Int = 0): GameState {
        val (b, cells) = around(piece); val y = (cells.minOf { it.y } + cells.maxOf { it.y } + 1) / 2
        return game(b, Triple(0, "azeb-skirmisher", p(cells.minOf { it.x } - gap, y)), Triple(1, "azeb-skirmisher", p(cells.maxOf { it.x } + gap, y))).also { g ->
            val mid = (cells.minOf { it.y } + cells.maxOf { it.y } + 1) * 50 + off; for (m in g.models) m.at = Pt(m.at.x, mid)
        }
    }

    @Test fun `p15 a model sees past the cross of the Pilgrims' Shrine to one on the belfry`() {
        val b = Maps.board(Battlefields.pilgrimShrine)
        for ((from, to) in listOf(p(8, 28) to p(27, 14), p(9, 28) to p(28, 14), p(35, 7) to p(16, 20))) {
            val g = game(b, Triple(0, "trench-cleric", from), Triple(1, "pit-locust", to)); val (a, t) = g.models
            assertEquals(2, b.heightAt(from)); assertEquals(5, b.heightAt(to))
            assertTrue(g.sees(a, t), "$from to $to"); assertTrue(g.sees(t, a), "$to to $from")
        }
    }

    @Test fun `p15 a model sees over a fountain and across lava, not through a statue, a chimney or a plain landmark`() {
        val fountain = across(TerrainPieces.fountain(), off = 100); assertTrue(fountain.sees(fountain.models[0], fountain.models[1]), "over the basin")
        assertHidden(across(TerrainPieces.fountain()), "right behind its stem")
        val lava = across(TerrainPieces.lavaPool()); assertEquals(Sight.View.FULL, lava.view(lava.models[0], lava.models[1]), "lava is flat")
        for (f in TerrainPieces.StatueFigure.entries) assertHidden(across(TerrainPieces.statue(f), 1), f.title)
        assertHidden(across(TerrainPieces.chimneyStump(), 1), "a chimney"); assertHidden(across(TerrainPieces.landmark(), 2), "a landmark 3 inches high")
    }

    @Test fun `p15 a tower's walls hide what is below their top, and smoke over lava still hides`() {
        val (b, cells) = around(TerrainPieces.tower()); val x0 = cells.minOf { it.x } - 2.0; val x1 = cells.maxOf { it.x } + 3.0; val y = cells.minOf { it.y } + 0.5
        assertTrue(Sight.blocker(b, x0, y, 6.9, x1, y, 6.9) >= 0); assertTrue(Sight.blocker(b, x0, y, 7.1, x1, y, 7.1) < 0)
        val (l, pool) = around(TerrainPieces.lavaPool()); val c = pool.first()
        val at = c.y + 0.5; val x2 = pool.minOf { it.x } - 2.0; val x3 = pool.maxOf { it.x } + 3.0
        val s = Board(l.width, l.height, List(l.width * l.height) { l.at(Pos(it % l.width, it / l.width)) }, features = l.features, smoke = setOf(c))
        assertTrue(Sight.blocker(l, x2, at, 1.0, x3, at, 1.0) < 0); assertTrue(Sight.blocker(s, x2, at, 1.0, x3, at, 1.0) >= 0)
    }

    @Test fun `p19 a fountain the target touches gives Cover, lava does not`() {
        val fountain = across(TerrainPieces.fountain(), 1, off = 100); val (a, t) = fountain.models
        assertEquals(Sight.View.PARTIAL, fountain.view(a, t)); assertTrue(fountain.inCover(a, t)); assertTrue(fountain.ducks(t, a.at), "it can duck behind it")
        val lava = across(TerrainPieces.lavaPool(), 1); val (c, d) = lava.models
        assertTrue(lava.sees(c, d)); assertFalse(lava.inCover(c, d)); assertFalse(lava.ducks(d, c.at), "nothing to duck behind")
    }

    @Test fun `p15 no point on a landmark or on lava can be aimed at, the ground past it can`() {
        for (piece in listOf(TerrainPieces.fountain(), TerrainPieces.lavaPool())) {
            val g = across(piece, 3); val m = g.models[0]; val cells = around(piece).second
            for (c in cells) { assertFalse(g.seesPoint(m, c), "${piece.name} $c"); assertFalse(EyeCamera.lookingAt(g, m, c).hit(g.board) is EyeCamera.Hit.Point, "the crosshair on ${piece.name} $c") }
        }
        val g = across(TerrainPieces.lavaPool(), 3); val far = g.models[1].pos
        assertTrue(g.seesPoint(g.models[0], far)); assertEquals(far, (EyeCamera.lookingAt(g, g.models[0], far).hit(g.board) as? EyeCamera.Hit.Point)?.cell)
    }

    @Test fun `p15 what stops a sight line stands where its shape is`() {
        val (b, cells) = around(TerrainPieces.fountain()); val x = cells.minOf { it.x }; val y = cells.minOf { it.y } + 1.5
        // at 1.2" the line passes over the basin (1.02") and stops at the stem in its middle, 1.2" in
        val t = Sight.stop(b, x - 2.0, y, 1.2, x + 5.0, y, 1.2)
        assertEquals((2.0 + 1.2) / 7, t!!, 1e-6)
        assertEquals(null, Sight.stop(b, x - 2.0, y, 3.2, x + 5.0, y, 3.2))
    }

    @Test fun `SIM-68 a shot that misses flies on over a landmark, and stops at its figure`() {
        val (b, cells) = around(TerrainPieces.statue()); val x = cells.minOf { it.x }.toDouble(); val y = cells.minOf { it.y }.toDouble()
        fun end(z: Double, h: Double) = Projectiles.past(b, V3(x - 3, h, z), V3(x - 1, h, z)).x
        assertTrue(end(y + 1, 2.0) in x..x + 1.0, "the robe: ${end(y + 1, 2.0)}"); assertTrue(end(y + 0.2, 2.0) > x + 2, "over the edge of the plinth"); assertTrue(end(y + 0.2, 1.0) <= x, "the plinth")
    }

    // ---------- SIM-70: the solid parts of terrain hide what is behind them, as they are drawn (Rulebook p.15), and give the Cover of their piece (p.19) ----------

    /** [piece] alone in the middle of a table that is a [setting]. */
    private fun alone(piece: Piece, setting: Setting = Setting.PLAIN): Board = Maps.board(MapLayout("one", "One", 36, 36, listOf(Placement(piece, 14, 14, single = true)), setting = setting))
    /** A masonry wall 4" high from west to east with a door 1" wide in it, and nothing else. */
    private fun wallWithDoor(): Board { val n = 36; fun on(i: Int) = i / n == 17 && i % n in 12..22 && i % n != 17
        return Board(n, n, List(n * n) { if (on(it)) Terrain.BLOCKER else Terrain.OPEN }, obstacles = List(n * n) { if (on(it)) 4 else 0 }, looks = List(n * n) { if (on(it)) Look.MASONRY else Look.NONE },
            features = listOf(TerrainFeature("wall", FeatureKind.RUINED_BUILDING, "Wall", (12..22).map { Pos(it, 17) }.toSet()))) }
    private fun Board.part(kind: SolidPart.Kind): SolidPart = solidParts!!.all.first { it.kind == kind }
    /** A level line [off] beside the middle of [p] at height [y], across it when [cross], else along it, 6" to both sides. */
    private fun Board.clear(p: SolidPart, y: Double, off: Double = 0.0, reach: Double = 6.0): Boolean {
        val x = (p.x0 + p.x1) / 2; val z = (p.z0 + p.z1) / 2; val ns = p.x0 == p.x1       // across it
        return if (ns) Sight.blocker(this, x - reach, z + off, y, x + reach, z + off, y) < 0 else Sight.blocker(this, x + off, z - reach, y, x + off, z + reach, y) < 0
    }

    /** APP-299 (Rulebook p.15): a burnt-out transport hides what its cab and boards hide, not what shows between the bare hoops over its bed. */
    @Test fun `p15 a model is seen between the hoops of a transport, not through its cab`() {
        val b = alone(TerrainPieces.wreckedTransport()); val cells = b.obstacleShapes.wholes.single().cells; val cx = cells.sumOf { it.x + 0.5 } / cells.size; val cz = cells.sumOf { it.y + 0.5 } / cells.size
        fun across(a: Double, y: Double) = Sight.blocker(b, cx + a, cz - 6, y, cx + a, cz + 6, y) < 0
        assertTrue(across(-1.0, 1.6), "between two hoops"); assertFalse(across(-1.0, 1.05), "through the boards of its sides"); assertFalse(across(0.9, 1.0), "through the doors of its cab")
        assertFalse(Sight.blocker(b, cx - 6, cz - 0.4, 1.6, cx + 6, cz - 0.4, 1.6) < 0, "along it, through the back of its cab")
    }

    @Test fun `p15 a lintel hides what is behind it, not what is seen under or over it`() {
        // a wall with a door in it, and nothing else
        val b = wallWithDoor()
        val p = b.part(SolidPart.Kind.LINTEL)
        assertFalse(b.clear(p, 3.9)); assertTrue(b.clear(p, 3.7), "through the door"); assertTrue(b.clear(p, 4.05), "over the wall")
        assertTrue(Sight.blocker(b, 17.5, 10.0, 3.9, 17.5, 20.0, 3.9, parts = false) < 0, "nothing else is in the way")
    }

    @Test fun `p15 a deck's post hides what is right behind it`() {
        val w = 26; val h = 11
        val b = Board(w, h, List(w * h) { Terrain.OPEN }, decks = (10..12).flatMap { x -> (4..6).map { y -> Pos(x, y, 1) to Deck(3, post = true) } }.toMap())
        val p = b.part(SolidPart.Kind.POST); val z = p.z0
        assertTrue(Sight.blocker(b, 4.0, z, 1.0, 20.0, z, 1.0) >= 0); assertTrue(Sight.blocker(b, 4.0, z + 0.1, 1.0, 20.0, z + 0.1, 1.0) < 0, "beside it")
        val t = Sight.stop(b, 4.0, z, 1.0, 20.0, z, 1.0)!!; assertEquals(p.minX, 4 + 16 * t, 1e-6)
    }

    @Test fun `p15 a crane's mast and arm hide, the air under the arm does not`() {
        val b = alone(TerrainPieces.quayCrane()); val m = b.part(SolidPart.Kind.MAST); val z = m.z0
        assertTrue(Sight.blocker(b, m.minX - 5, z, 6.0, m.maxX + 5, z, 6.0) >= 0, "the mast"); assertTrue(Sight.blocker(b, m.minX + 0.2, z - 6, 6.0, m.minX + 0.2, z + 6, 6.0) >= 0, "the mast from the side")
        assertTrue(Sight.blocker(b, m.minX - 0.3, z - 6, 6.0, m.minX - 0.3, z + 6, 6.0) < 0, "beside it, under the arm")
        val a = b.part(SolidPart.Kind.ARM); val x = a.x1 - 1; val y = a.top1 - (a.top1 - a.top0) / (a.x1 - a.x0) - 0.13
        assertTrue(Sight.blocker(b, x, z - 5, y, x, z + 5, y) >= 0, "the arm"); assertTrue(Sight.blocker(b, x, z - 5, y - 0.4, x, z + 5, y - 0.4) < 0, "under it")
    }

    @Test fun `p15 a chimney hides over its wall`() {
        val b = alone(TerrainPieces.building("House", listOf("44.444", "4....4", "4....4", "4....4", "444.44"), List(5) { "......" }), Setting.FOREST)
        val p = b.part(SolidPart.Kind.CHIMNEY); val ns = b.lineGoesOn(p.at, 0, 1); val x = p.at.x + 0.5; val z = p.at.y + 0.5
        // a short line across its wall, clear of the other walls and the rafters
        fun stop(y: Double) = if (ns) Sight.stop(b, x - 0.9, z, y, x + 0.9, z, y) else Sight.stop(b, x, z - 0.9, y, x, z + 0.9, y)
        assertEquals((0.9 - 0.36) / 1.8, stop(4.4)!!, 1e-6); assertEquals(null, stop(5.0), "over it")
    }

    @Test fun `p19 a lintel gives the Cover of its wall to a target that touches it`() {
        val b = wallWithDoor()
        val door = b.part(SolidPart.Kind.LINTEL).at.let { Pos(it.x + 1, it.y) }
        // from 9" up, 4" away, down through the door's lintel onto the target's upper half
        fun covered(gap: Int): Pair<Sight.View, Boolean> { val a = Pt.centreOf(door.step(0, -4)); val t = Pt.centreOf(door.step(0, gap))
            for (up in 30..90) { val ha = up / 10.0; val v = Sight.view(b, a, ha, 32, t, 0.0, 32); if (v == Sight.View.PARTIAL) return v to Sight.cover(b, a, ha, 32, t, 0.0, 32) }
            return Sight.View.NONE to false }
        assertEquals(Sight.View.PARTIAL to true, covered(1), "it touches the wall"); assertEquals(Sight.View.PARTIAL to false, covered(3), "2 inches behind it")
        assertTrue(Sight.sheltered(b, Pt.centreOf(door.step(0, 1)), 0.0, 32), "Court p.17 counts the same piece")
    }

    @Test fun `p19 a deck's post gives the Cover of the deck to a target that touches it`() {
        val w = 26; val h = 11
        val b = Board(w, h, List(w * h) { Terrain.OPEN }, decks = (10..12).flatMap { x -> (4..6).map { y -> Pos(x, y, 1) to Deck(3, post = true) } }.toMap())
        val p = b.solidParts!!.all.first { it.kind == SolidPart.Kind.POST && it.at == Pos(12, 5, 1) }
        fun at(x: Double) = Pt((x * 100).toInt(), (p.z0 * 100).toInt())
        val r = Geometry.radius(32); val a = at(4.0)
        assertEquals(Sight.View.PARTIAL, Sight.view(b, a, 0.0, 32, at(p.maxX + r), 0.0, 32))
        assertTrue(Sight.cover(b, a, 0.0, 32, at(p.maxX + r), 0.0, 32), "it touches the post"); assertTrue(Sight.sheltered(b, at(p.maxX + r), 0.0, 32))
        assertFalse(Sight.cover(b, a, 0.0, 32, at(p.maxX + r + 1), 0.0, 32), "an inch behind it"); assertFalse(Sight.sheltered(b, at(p.maxX + r + 1), 0.0, 32))
    }

    @Test fun `SIM-70 a shot that misses stops at a chimney, the crosshair at a lintel`() {
        val b = alone(TerrainPieces.building("House", listOf("44.444", "4....4", "4....4", "4....4", "444.44"), List(5) { "......" }), Setting.FOREST); val p = b.part(SolidPart.Kind.CHIMNEY); val x = p.at.x + 0.5; val z = p.at.y + 0.5
        assertTrue(Projectiles.past(b, V3(x - 7, 4.5, z), V3(x - 6, 4.5, z)).x in p.minX - 0.2..p.minX); assertTrue(Projectiles.past(b, V3(x - 7, 5.2, z), V3(x - 6, 5.2, z)).x > x + 5)
        val d = wallWithDoor(); val l = d.part(SolidPart.Kind.LINTEL); val mid = (l.x0 + l.x1) / 2
        assertTrue(EyeCamera(V3(mid, 3.9, l.z0 - 5), 0.0, 0.0).hit(d) is EyeCamera.Hit.Blocked); assertTrue(EyeCamera(V3(mid, 3.6, l.z0 - 5), 0.0, 0.0).hit(d) is EyeCamera.Hit.Sky)
    }

    @Test fun `SIM-70 only solid parts in the way is told apart from a wall in the way`() {
        val b = wallWithDoor(); val door = b.part(SolidPart.Kind.LINTEL).at.let { Pos(it.x + 1, it.y) }
        val g = game(b, Triple(0, "azeb-skirmisher", door.step(0, -4)), Triple(1, "azeb-skirmisher", door.step(0, 4)))
        assertTrue(g.sees(g.models[0], g.models[1])); assertFalse(g.partsHide(g.models[0], g.models[1]))
        val shut = game(b, Triple(0, "azeb-skirmisher", door.step(-2, -4)), Triple(1, "azeb-skirmisher", door.step(-2, 4)))
        assertFalse(shut.sees(shut.models[0], shut.models[1])); assertFalse(shut.partsHide(shut.models[0], shut.models[1]), "the wall hides it")
    }

    /** APP-299 (Rulebook p.15, "Line of Sight"): one sees between the bare hoops of a burnt-out transport, slantwise over its bed too, and not through its cab or its bonnet. */
    @Test
    fun `p15 a transport is seen through between its hoops and not through its cab`() {
        val p = PieceCatalog.entry("wrecked-transport")!!.piece()!!
        val b = Maps.board(MapLayout("p", "P", 15, 12, listOf(Placement(p, 5, 5, single = true)), zone = 0))
        // along it from its middle and across it, at a height
        fun seen(a0: Double, c0: Double, a1: Double, c1: Double, h: Double) = Sight.blocker(b, 7.5 + a0, 6 + c0, h, 7.5 + a1, 6 + c1, h) < 0
        assertTrue(seen(-1.0, -4.0, -1.0, 4.0, 1.6), "straight across"); assertTrue(seen(-3.4, -1.8, -0.2, 1.4, 1.55), "slantwise, past two hoops")
        assertTrue(!seen(-1.0, -4.0, -1.0, 4.0, 1.1), "its boards"); assertTrue(!seen(0.9, -4.0, 0.9, 4.0, 1.0), "its doors"); assertTrue(!seen(1.8, -4.0, 1.8, 4.0, 0.8), "its bonnet")
        assertTrue(!seen(4.0, 0.4, -4.0, 0.4, 1.35), "the back wall of its cab")
    }
}
