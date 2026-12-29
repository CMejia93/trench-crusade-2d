package tc.engine.play

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import tc.engine.data.GameData
import tc.engine.i18n.Lang
import tc.engine.i18n.Tr
import tc.engine.sim.Board
import tc.engine.sim.Deck
import tc.engine.sim.Dress
import tc.engine.sim.FeatureKind
import tc.engine.sim.GameState
import tc.engine.sim.Look
import tc.engine.sim.Maps
import tc.engine.sim.ModelState
import tc.engine.sim.NEUTRAL
import tc.engine.sim.Pos
import tc.engine.sim.Pt
import tc.engine.sim.Scenario
import tc.engine.sim.Sight
import tc.engine.sim.Status
import tc.engine.sim.Terrain
import tc.engine.sim.TerrainFeature
import tc.engine.sim.TestShared

/** APP-271: the rangefinder of the Eye view says what the rules say of what is under the crosshair (Rulebook p.15 Line of Sight and measuring, p.16, p.19 Cover). */
class RangefinderTest {
    private val data = TestShared.data
    private val w = 30; private val h = 12
    private fun board(walls: Set<Pos> = emptySet(), low: Map<Pos, Look> = emptyMap(), high: (Int) -> Int = { 0 }, smoke: Set<Pos> = emptySet(), decks: Map<Pos, Deck> = emptyMap(), features: List<TerrainFeature> = emptyList()) =
        Board(w, h, List(w * h) { Pos(it % w, it / w).let { p -> if (p in walls) Terrain.WALL else if (p in low) Terrain.COVER else Terrain.OPEN } }, List(w * h) { high(it % w) },
            obstacles = List(w * h) { if (Pos(it % w, it / w) in low) 1 else 0 }, looks = List(w * h) { low[Pos(it % w, it / w)] ?: Look.NONE }, smoke = smoke, decks = decks, features = features)
    private fun game(b: Board, vararg ms: Triple<Int, String, Pos>) = GameState(data, b, ms.mapIndexed { i, (side, id, p) -> ModelState(i, side, i, data.model(id), p) }, 5, TestShared.cache, ArrayList())
    private fun views(g: GameState) = g.models.map { m -> ModelView(m.id, 'A', m.def.id, m.side == 0, m.pos, Status.ACTIVE, 0, 6, false, 0, baseMm = g.baseMm(m), heightMm = g.heightMm(m), atX = m.at.x / 100f, atY = m.at.y / 100f,
        neutral = m === g.dragon, lift = if (g.rides(m)) 3f else 0f) }
    /** What model 0 reads when it looks at model [at], the crosshair raised by [up] radians and turned by [aside]. */
    private fun read(g: GameState, at: Int = 1, up: Double = 0.0, aside: Double = 0.0): Reading {
        val vs = views(g); return Rangefinder.read(EyeCamera.of(vs[0], vs, g.board, vs[at]).turned(aside, up), vs[0], vs, g.board)
    }
    /** What model 0 reads with the crosshair on the middle of [c]. */
    private fun ground(g: GameState, c: Pos): Reading { val vs = views(g); return Rangefinder.read(EyeCamera.lookingAt(g, g.models[0], c), vs[0], vs, g.board) }
    /** The eyes of model 0 looking level along the row, to the right. */
    private fun level(g: GameState, pitch: Double = 0.0): Reading { val vs = views(g); return Rangefinder.read(EyeCamera.of(vs[0], vs, g.board).copy(yaw = PI / 2, pitch = pitch), vs[0], vs, g.board) }

    @Test fun `p15 a model is measured from base to base, in the open, across a height and on a deck`() {
        val high = board(high = { if (it >= 20) 3 else 0 })
        val decks = (10..14).flatMap { x -> (3..7).map { y -> Pos(x, y, 1) to Deck(3) } }.toMap()
        for ((b, to) in listOf(board() to Pos(14, 5), high to Pos(21, 5), board(decks = decks) to Pos(10, 5, 1))) {
            val g = game(b, Triple(0, "yeoman", Pos(3, 5)), Triple(1, "brazen-bull", to)); val r = assertIs<Reading.Model>(read(g), "$to")
            assertEquals(1, r.id); assertEquals(g.apart(g.models[0], g.models[1]), r.inches, 1e-6, "$to")
        }
    }

    @Test fun `p15 in the open all of a model is seen, a friend's too, and the nearer of two in line is read`() {
        val g = game(board(), Triple(0, "yeoman", Pos(3, 5)), Triple(1, "yeoman", Pos(18, 5)), Triple(0, "yeoman", Pos(10, 5)))
        val r = assertIs<Reading.Model>(read(g)); assertEquals(2, r.id, "the friend in front")
        assertEquals(Sight.View.FULL, r.view); assertEquals(false, r.cover); assertEquals(BodyPart.entries.toSet(), r.parts); assertEquals(9, r.points.seen.size)
    }

    @Test fun `p15 and p19 behind a 1 inch obstacle the legs are hidden and it is in Cover`() {
        val g = game(board(low = (0 until h).associate { Pos(17, it) to Look.SANDBAGS }), Triple(0, "yeoman", Pos(3, 5)), Triple(1, "brazen-bull", Pos(19, 5)))
        g.models[1].at = Pt(1920, 550)   // its base touches the bags
        val r = assertIs<Reading.Model>(read(g))
        assertEquals(setOf(BodyPart.HEAD, BodyPart.TORSO), r.parts); assertEquals(Sight.View.PARTIAL, r.view); assertTrue(r.cover)
        assertEquals("piece.sandbags", assertIs<Reading.Terrain>(ground(g, Pos(17, 9))).name)
    }

    @Test fun `p15 behind a wall no part is seen, and the wall is what is read`() {
        val g = game(board(walls = (0 until h).map { Pos(12, it) }.toSet()), Triple(0, "yeoman", Pos(3, 5)), Triple(1, "yeoman", Pos(18, 5)))
        val r = assertIs<Reading.Terrain>(read(g)); assertEquals("terrain.wall", r.name); assertEquals(g.toCell(g.models[0], r.cell), r.inches, 1e-6)
        assertEquals(12, r.cell.x)
    }

    @Test fun `a picture in plain view that the rules do not see is read with no part seen`() {
        // only the edge of its picture, wider than the body's nine points, comes out past the wall
        var none = 0
        for (z in 0 until h) for (a in -60..60) {
            val g = game(board(walls = (0..z).map { Pos(12, it) }.toSet()), Triple(0, "yeoman", Pos(3, 5)), Triple(1, "brazen-bull", Pos(18, 5)))
            val r = read(g, aside = a * 0.002) as? Reading.Model ?: continue
            assertEquals(r.view == Sight.View.NONE, r.parts.isEmpty()); assertEquals(r.view == Sight.View.NONE, r.points.seen.isEmpty()); if (r.view == Sight.View.NONE) none++
        }
        assertTrue(none > 0)
    }

    @Test fun `p15 a model looking over its own sandbags is seen, and sees over them`() {
        val low = (0 until h).associate { Pos(17, it) to Look.SANDBAGS } + (0 until h).associate { Pos(4, it) to Look.SANDBAGS }
        val g = game(board(low = low), Triple(0, "yeoman", Pos(3, 5)), Triple(1, "yeoman", Pos(18, 5)))
        val r = assertIs<Reading.Model>(read(g)); assertTrue(r.parts.isNotEmpty()); assertEquals(g.view(g.models[0], g.models[1]), r.view)
        // the bags in front of its own eyes are not drawn: the ground under them is what the crosshair is on
        assertEquals("terrain.ground", assertIs<Reading.Ground>(ground(g, Pos(4, 5))).name)
    }

    @Test fun `p15 the ground is measured to the point a shot is fired at`() {
        val g = game(board(high = { if (it >= 20) 2 else 0 }), Triple(0, "yeoman", Pos(3, 5)))
        for (c in listOf(Pos(8, 5), Pos(15, 2), Pos(6, 10))) { val r = assertIs<Reading.Ground>(ground(g, c)); assertEquals(c, r.cell); assertEquals(g.toPoint(g.models[0], c), r.inches, 1e-6); assertEquals(TerrainNames.GROUND, r.name) }
        assertEquals("terrain.raised", assertIs<Reading.Terrain>(level(g, pitch = -0.02)).name)
    }

    @Test fun `smoke, a landmark, the sky and off the table`() {
        val cells = (12..13).flatMap { x -> (4..6).map { Pos(x, it) } }.toSet()
        val angel = TerrainFeature("a", FeatureKind.LANDMARK, "Broken angel", cells)
        val s = game(board(smoke = cells), Triple(0, "yeoman", Pos(3, 5)))
        val r = assertIs<Reading.Smoke>(level(s)); assertEquals(Pos(12, 5), r.cell); assertEquals(s.toCell(s.models[0], r.cell), r.inches, 1e-6)
        val l = game(board(walls = cells, features = listOf(angel)), Triple(0, "yeoman", Pos(3, 5)))
        assertEquals("piece.statue-angel", assertIs<Reading.Terrain>(level(l)).name)
        assertEquals("piece.shrine", TerrainNames.of(board(walls = cells, features = listOf(angel.copy(name = "x", dress = Dress.SHRINE))), Pos(12, 5)))
        val o = game(board(), Triple(0, "yeoman", Pos(3, 5)))
        assertEquals(Reading.Sky, level(o, pitch = 0.4)); assertEquals(Reading.Sky, level(o))   // over the far edge
    }

    @Test fun `the view starts on the nearest enemy of the model looking, by its own side`() {
        val g = game(board(), Triple(0, "yeoman", Pos(3, 5)), Triple(1, "yeoman", Pos(18, 5)), Triple(1, "yeoman", Pos(18, 9)), Triple(0, "yeoman", Pos(20, 9)))
        val vs = views(g)
        fun yaw(a: Int, b: Int) = atan2((vs[b].atX - vs[a].atX).toDouble(), (vs[b].atY - vs[a].atY).toDouble())
        assertEquals(yaw(2, 3), EyeCamera.of(vs[2], vs, g.board).yaw, 1e-4, "an enemy's nearest is yours"); assertEquals(yaw(0, 1), EyeCamera.of(vs[0], vs, g.board).yaw, 1e-4)
        assertEquals(EyeCamera.lookingAt(g, g.models[0], g.models[1]), EyeCamera.of(vs[0], vs, g.board), "the same view as while aiming")
    }

    @Test fun `p15 and p19 it agrees with the rules for any two models, whoever looks`() {
        var read = 0; var part = 0; var cover = 0
        for (l in Maps.all.take(2)) {
            val b = Maps.board(l); val rnd = Random(11); var n = 0
            while (n < 500) {
                val ps = List(2) { Pos(rnd.nextInt(b.width), rnd.nextInt(b.height)).let { p -> if (b.deckOver(p) != null && rnd.nextBoolean()) p.copy(up = 1) else p } }
                val side = rnd.nextInt(2); val kinds = List(2) { listOf("yeoman", "hell-knight", "brazen-bull").random(rnd) }
                if (ps[0].flat == ps[1].flat) continue
                val g = game(b, Triple(side, kinds[0], ps[0]), Triple(rnd.nextInt(2), kinds[1], ps[1]))
                if (g.models.any { b.at(it.pos) == Terrain.WALL || !g.fits(it.pos, it) }) continue
                n++
                val (m, t) = g.models
                val r = read(g) as? Reading.Model
                if (g.sees(m, t) && EyeCamera.lookingAt(g, m, t).pitch.let { it > EyeCamera.MIN_PITCH && it < EyeCamera.MAX_PITCH }) assertTrue(r != null, "${l.id}: ${m.pos} to ${t.pos}")
                if (r == null) continue
                read++; if (r.view == Sight.View.PARTIAL) part++; if (r.cover) cover++
                assertEquals(g.view(m, t), r.view); assertEquals(g.inCover(m, t), r.cover); assertEquals(g.apart(m, t), r.inches, 1e-6); assertEquals(r.view != Sight.View.NONE, r.parts.isNotEmpty())
            }
        }
        assertTrue(read > 200 && part > 20 && cover > 10, "$read read, $part partial, $cover in Cover")
    }

    @Test fun `p87 from the Dragon's back and to a model on it`() {
        val yeoman = data.model("yeoman"); val b = Board(40, 40, List(1600) { Terrain.OPEN })
        val g = GameState(data, b, listOf(ModelState(0, 0, 0, yeoman, Pos(20, 20)), ModelState(1, 1, 1, yeoman, Pos(20, 5)), ModelState(2, NEUTRAL, 0, data.model(GameData.DRAGON), Pos(20, 20))), Scenario.VI.turns, TestShared.cache, ArrayList(), Scenario.VI)
        assertTrue(g.rides(g.models[0])); val vs = views(g)
        for ((from, to) in listOf(0 to 1, 1 to 0, 1 to 2)) {
            val r = assertIs<Reading.Model>(Rangefinder.read(EyeCamera.of(vs[from], vs, b, vs[to]), vs[from], vs, b))
            val m = g.models[from]; val t = g.models[r.id]
            assertEquals(g.apart(m, t), r.inches, 1e-6); assertEquals(g.view(m, t), r.view); assertEquals(g.inCover(m, t), r.cover)
        }
        assertEquals(EyeCamera.eyeOf(g, g.models[0]), EyeCamera.of(vs[0], vs, b).eye)
    }

    @Test fun `every look and terrain has a name in both languages`() {
        val keys = Look.entries.map { TerrainNames.of(it) } + Terrain.entries.map { TerrainNames.of(it) } + listOf("terrain.smoke", "terrain.sky")
        val names = Maps.all.flatMap { l -> Maps.board(l).let { b -> (0 until b.width * b.height).flatMap { i -> Pos(i % b.width, i / b.width).let { listOf(TerrainNames.of(b, it), TerrainNames.of(b, it, side = true), TerrainNames.ground(b, it)) } } } }
        val was = Tr.lang
        try { for (l in Lang.entries) { Tr.lang = l; for (k in (keys + names).toSet()) assertTrue(Tr.t(k) != k && Tr.t(k).isNotBlank(), "$k in $l") } } finally { Tr.lang = was }
    }
}
