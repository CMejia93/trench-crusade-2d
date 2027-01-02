package tc.engine.play

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import tc.engine.sim.BattlefieldSets
import tc.engine.sim.Board
import tc.engine.sim.ClearanceMap
import tc.engine.sim.GameState
import tc.engine.sim.Geometry
import tc.engine.sim.Look
import tc.engine.sim.Maps
import tc.engine.sim.ModelState
import tc.engine.sim.PieceCatalog
import tc.engine.sim.Pos
import tc.engine.sim.Pt
import tc.engine.sim.Setting
import tc.engine.sim.Sight
import tc.engine.sim.SolidPart
import tc.engine.sim.Terrain
import tc.engine.sim.TerrainPieces
import tc.engine.sim.TestShared

/** APP-250: a target the rules see (Rulebook p.15, "Line of Sight": any part of the body) shows in the Eye view, and the view starts on a part that shows. */
class EyeSeesTest {
    private val data = TestShared.data

    /** A drawn table's triangles, listed by the cells they lie over, so that a line looks only at those near it. */
    private class Drawn(m: TableMesh, private val w: Int, private val h: Int) {
        private val at = m.positions; private val of = m.indices
        private val cells = Array(w * h) { ArrayList<Int>() }
        private fun corner(t: Int, k: Int) = (3 * of[3 * t + k]).let { V3(at[it].toDouble(), at[it + 1].toDouble(), at[it + 2].toDouble()) }
        private fun span(a: Double, b: Double, n: Int) = floor(minOf(a, b)).toInt().coerceIn(0, n - 1)..floor(maxOf(a, b)).toInt().coerceIn(0, n - 1)
        init {
            for (t in 0 until of.size / 3) {
                val c = List(3) { corner(t, it) }
                for (z in span(c.minOf { it.z }, c.maxOf { it.z }, h)) for (x in span(c.minOf { it.x }, c.maxOf { it.x }, w)) cells[z * w + x].add(t)
            }
        }
        /** Whether nothing drawn is between [a] and [b]. */
        fun clear(a: V3, b: V3): Boolean {
            val d = b - a; val flat = hypot(d.x, d.z)
            for (z in span(a.z, b.z, h)) for (x in span(a.x, b.x, w)) {
                if (flat > 1e-9 && abs((x + 0.5 - a.x) * d.z - (z + 0.5 - a.z) * d.x) / flat > 0.72) continue     // the line passes the cell by
                if (cells[z * w + x].any { crosses(a, d, it) }) return false
            }
            return true
        }
        /** What stands between [a] and [b]: the kinds of drawn-only things, and for the rest the piece it is drawn on, its height in the rules and how high it is drawn. */
        fun behind(a: V3, b: V3, f: Faces, board: Board): Set<String> = (0 until of.size / 3).filter { crosses(a, b - a, it) }.mapTo(LinkedHashSet()) { t ->
            val c = List(3) { corner(t, it) }; val p = Pos((c.sumOf { it.x } / 3).toInt(), (c.sumOf { it.z } / 3).toInt())
            f.named.firstOrNull { t in it.from until it.to }?.trim?.kind?.name ?: "${board.featureAt(p)?.name} ${board.featureAt(p)?.dress} ${board.lookAt(p)} at (${p.x}, ${p.y}), ${board.heightAt(p)} high, drawn to ${(c.maxOf { it.y } * 100).toInt() / 100.0}"
        }
        private fun crosses(a: V3, d: V3, t: Int): Boolean {
            val o = corner(t, 0); val e1 = corner(t, 1) - o; val e2 = corner(t, 2) - o; val p = d cross e2; val k = e1 dot p
            if (abs(k) < 1e-12) return false
            val s = a - o; val u = (s dot p) / k; val q = s cross e1; val v = (d dot q) / k
            return u >= 0 && v >= 0 && u + v <= 1 && ((e2 dot q) / k) in 1e-9..1.0 - 1e-9
        }
    }

    /** The points of [t]'s body that Line of Sight asks for ([Sight.BODY]), as seen from [m]. */
    private fun body(g: GameState, m: ModelState, t: ModelState): List<V3> {
        val x = Geometry.toInches(t.at.x); val z = Geometry.toInches(t.at.y); val dx = x - Geometry.toInches(m.at.x); val dz = z - Geometry.toInches(m.at.y)
        val len = hypot(dx, dz); val r = g.rad(t); val tall = Geometry.bodyHeight(g.baseMm(t), g.heightMm(t)); val foot = g.standing(t.pos, t)
        return Sight.BODY.map { V3(x - dz / len * it.across * r, foot + tall * it.up, z + dx / len * it.across * r) }
    }

    private fun game(b: Board, vararg models: ModelState) = GameState(data, b, models.toList(), 5, TestShared.cache, ArrayList())

    /** Two models of random sizes on random spots of [b] where they can stand; null when they cannot, or, asked for [seen], the first does not see the second. */
    private fun pair(b: Board, rnd: Random, seen: Boolean = true): GameState? {
        val ms = List(2) { i ->
            val p = Pos(rnd.nextInt(b.width), rnd.nextInt(b.height)); val key = listOf("azeb-skirmisher", "janissary", "hell-knight", "yoke-fiend").random(rnd)
            ModelState(i, i, i, data.model(key), if (b.deckOver(p) != null && rnd.nextBoolean()) p.copy(up = 1) else p)
        }
        if (ms[0].pos.flat == ms[1].pos.flat) return null
        val g = game(b, *ms.toTypedArray())
        for (m in ms) {
            if (b.at(m.pos) == Terrain.WALL || !g.fits(m.pos, m)) return null
            val map = b.clearanceFor(g.baseMm(m), g.heightMm(m))
            m.at = ClearanceMap.spotsIn(b, m.pos).map { Pt(m.pos.x * Geometry.UNIT + it.x, m.pos.y * Geometry.UNIT + it.y, m.pos.up) }.filter { map.canStop(it) }.randomOrNull(rnd) ?: return null
        }
        return g.takeIf { !seen || it.sees(ms[0], ms[1]) }
    }

    @Test fun `p15 a target that is seen shows in the drawn table on every map`() {
        var gone = 0; val kinds = ArrayList<Trim.Kind>(); var pairs = 0; var low = 0; var middle = 0; val hidden = ArrayList<String>(); val solid = ArrayList<String>()
        for (l in Maps.all) {
            val b = Maps.board(l); val rnd = Random(7); val drawn = HashMap<Set<Pos>, Pair<Faces, Drawn>>()
            for (g in generateSequence { pair(b, rnd) ?: Unit }.take(4000).filterIsInstance<GameState>().take(100)) {
                val (m, t) = g.models; val cam = EyeCamera.lookingAt(g, m, t); val points = body(g, m, t); pairs++
                val out = cam.leftOut(b, listOf(TableSprites.standee(1, b, Geometry.toInches(t.at.x), Geometry.toInches(t.at.y), g.baseMm(t), g.heightMm(t), t.pos.up)))
                val (faces, whole) = drawn.getOrPut(out) { TableMeshes.build(b, over = out).let { it.faces to Drawn(it, b.width, b.height) } }
                val aside = cam.lines!!.aside(listOf(faces)); val table = if (aside.isEmpty()) whole else Drawn(TableMeshes.build(b, over = out, aside = aside), b.width, b.height)
                if (aside.isNotEmpty()) { gone++; kinds += aside.map { it.kind }; assertTrue(points.none { whole.clear(cam.eye, it) }, "$aside goes though the target shows") }
                val what = "${l.id}: ${m.def.id} at ${m.at} to ${t.def.id} at ${t.at}"
                if (cam.over.isNotEmpty()) low++
                if (points.none { table.clear(cam.eye, it) }) {
                    val behind = cam.lines!!.seen.map { i -> whole.behind(cam.eye, points[i], faces, b) }; val scatter = Trim.Kind.entries.map { it.name }.toSet()
                    (if (behind.any { scatter.containsAll(it) }) hidden else solid) += "$what, sees ${cam.lines!!.seen}, behind $behind"; assertTrue(cam.over.isEmpty(), "$what: behind its own cover")
                }
                // the crosshair is on the middle, or on a point of the body the rules see
                val s = Sight.showing(b, m.at, g.standing(m.pos, m), g.baseMm(m), t.at, g.standing(t.pos, t), g.baseMm(t), g.heightMm(m), g.heightMm(t))
                if (cam.pitch <= EyeCamera.MIN_PITCH + 1e-9 || cam.pitch >= EyeCamera.MAX_PITCH - 1e-9 || s.points.isEmpty()) continue
                fun off(p: V3) = ((p - cam.eye).unit() - cam.forward).let { it dot it } < 1e-12
                if (Sight.BODY.zip(points).any { (q, p) -> q in s.points && off(p) }) middle++
                else assertTrue(off((points[3] - points[6]) * (3.0 / 7) + points[6]), "$what: on the middle")     // 0.5 of its height, between the points at 0.9 and 0.2
            }
        }
        assertTrue(pairs > 1500 && low > 0 && middle > 100, "$pairs pairs, $low over the target's cover, $middle with the middle hidden")
        // APP-257: scatter (Rulebook p.31) never hides a target; SIM-70: nor does a solid part of a terrain piece, since the rules count it too (p.15)
        assertTrue(gone > 5, "$gone with something aside: ${kinds.groupingBy { it }.eachCount()}")
        assertTrue(solid.isEmpty(), "${solid.size} of $pairs behind solid parts:\n" + solid.take(15).joinToString("\n"))
        assertTrue(hidden.isEmpty(), "${hidden.size} of $pairs hidden:\n" + hidden.take(15).joinToString("\n"))
    }

    /** A janissary at ground level, and a skirmisher 3" up whose base touches the sandbags 1" high on the edge between them. */
    private fun nest(far: Double, wall: Boolean = false): GameState {
        val w = 30; val h = 11
        val b = Board(w, h, List(w * h) { val x = it % w; if (x == 5) Terrain.COVER else if (wall && x == 8) Terrain.WALL else Terrain.OPEN }, List(w * h) { if (it % w <= 5) 3 else 0 },
            obstacles = List(w * h) { if (it % w == 5) 1 else 0 }, looks = List(w * h) { if (it % w == 5) Look.SANDBAGS else Look.NONE })
        val g = game(b, ModelState(0, 0, 0, data.model("janissary"), Pos((6 + far).toInt(), 5)), ModelState(1, 1, 1, data.model("azeb-skirmisher"), Pos(4, 5)))
        g.models[0].at = Pt(((6 + far) * 100).toInt() + 50, 550)
        g.models[1].at = Pt(((5 - g.rad(g.models[1])) * 100).toInt(), 550)
        return g
    }

    private fun shows(g: GameState, cam: EyeCamera): Boolean {
        val b = g.board; val t = Drawn(TableMeshes.build(b, over = cam.leftOut(b, emptyList())), b.width, b.height)
        return body(g, g.models[0], g.models[1]).any { t.clear(cam.eye, it) }
    }

    @Test fun `p15 a target that looks over its own sandbags is not hidden by them`() {
        val g = nest(3.0); val (m, t) = g.models; val cam = EyeCamera.lookingAt(g, m, t); val bags = Pos(5, 5)
        assertTrue(g.sees(m, t)); assertTrue(bags in cam.over)
        assertTrue(shows(g, cam)); assertFalse(shows(g, cam.copy(over = emptySet())), "the bags hid it")
        val foe = TableSprites.standee(1, g.board, Geometry.toInches(t.at.x), Geometry.toInches(t.at.y), g.baseMm(t), g.heightMm(t))
        assertEquals(1, cam.pick(g.board, 500.0, 500.0, 1000.0, 1000.0, listOf(foe))?.id, "a tap on it picks it")
        // the bags stay away while the view turns and zooms, and are back with no target or another
        assertEquals(cam.over, cam.turned(0.2, 0.1).zoomed(2.0).over)
        assertEquals(emptySet(), cam.aimedAt(g, m, null).over); assertEquals(null, cam.aimedAt(g, m, null).lines, "nothing is put aside with no target"); assertEquals(cam, cam.aimedAt(g, m, null).aimedAt(g, m, t))
    }

    @Test fun `a target that is not seen keeps its cover in the picture`() {
        val g = nest(3.0, wall = true); val (m, t) = g.models; val cam = EyeCamera.lookingAt(g, m, t)
        assertFalse(g.sees(m, t)); assertEquals(emptySet(), cam.over); assertEquals(emptySet(), cam.leftOut(g.board, emptyList()))
    }

    @Test fun `a target seen over its cover anyway keeps it in the picture`() {
        val g = nest(20.0); val (m, t) = g.models; val cam = EyeCamera.lookingAt(g, m, t)
        assertTrue(g.sees(m, t)); assertEquals(emptySet(), cam.over); assertTrue(shows(g, cam))
    }

    @Test fun `p15 the view starts on the part that is seen when the middle is hidden`() {
        // a step 1" high halfway hides the middle, not the head
        val b = Board(30, 10, List(300) { Terrain.OPEN }, List(300) { if (it % 30 == 12) 1 else 0 })
        val g = game(b, ModelState(0, 0, 0, data.model("azeb-skirmisher"), Pos(3, 5)), ModelState(1, 1, 1, data.model("azeb-skirmisher"), Pos(20, 5)))
        val (m, t) = g.models; val cam = EyeCamera.lookingAt(g, m, t); val head = assertNotNull(cam.project(body(g, m, t)[3], 1000.0, 1000.0))
        assertTrue(abs(head.x - 500) < 1e-6 && abs(head.y - 500) < 1e-6, "$head")
        assertTrue(cam.hit(b, cam.forward, 16.0) is EyeCamera.Hit.Sky, "nothing in the way")
    }

    /** SIM-68: the other way round from the first test: nobody stands in plain view in the picture and is out of sight in the rules. */
    @Test fun `p15 a body in plain view in the drawn table is seen on every map`() {
        var plain = 0; val unseen = ArrayList<String>(); val landmark = ArrayList<String>()
        for (l in Maps.all) {
            val b = Maps.board(l); val rnd = Random(11); val table = Drawn(TableMeshes.build(b), b.width, b.height)
            for (g in generateSequence { pair(b, rnd, seen = false) ?: Unit }.take(1500).filterIsInstance<GameState>().take(100)) {
                val (m, t) = g.models; val eye = EyeCamera.eyeOf(g, m); val points = body(g, m, t)
                if (!points.all { table.clear(eye, it) }) continue
                plain++
                if (g.sees(m, t)) continue
                val what = "${l.id}: ${m.def.id} at ${m.at} to ${t.def.id} at ${t.at}"; unseen += what
                if (points.any { val i = Sight.blocker(b, eye.x, eye.z, eye.y, it.x, it.z, it.y); i in 0 until b.width * b.height && b.landmarkAt(Pos(i % b.width, i / b.width)) != null }) landmark += what
            }
        }
        assertTrue(plain > 300, "$plain in plain view"); assertEquals(emptyList(), landmark, "hidden by a landmark")
        assertEquals(emptyList(), unseen, "in plain view and unseen")          // SIM-69: what is drawn is what hides
    }

    /** SIM-68: what is drawn of a landmark and what blocks sight are one shape ([tc.engine.sim.LandmarkShape]), whichever way it is turned. */
    @Test fun `p15 a landmark hides what its picture hides`() {
        val TP = TerrainPieces; val BF = BattlefieldSets.pieces
        val pieces = TerrainPieces.StatueFigure.entries.flatMap { listOf(TP.statue(it), TP.statue(it, 2, 3), TP.statue(it, 3, 2)) } +
            listOf(TP.chimneyStump(), TP.fountain(), TP.landmark(), BF.getValue("stone-cross")(), BF.getValue("wayside-shrine")(), TP.lavaPool())
        for (piece in pieces) for (turn in 0..3) {
            val b = Maps.board(tc.engine.sim.MapLayout("one", "One", 36, 36, listOf(tc.engine.sim.Placement(piece.turned(turn), 16, 16, single = true))))
            val table = Drawn(TableMeshes.build(b), b.width, b.height); val rnd = Random(3)
            val walls = b.features.flatMap { it.cells }.filter { b.landmarkAt(it) != null }; val cx = walls.sumOf { it.x + 0.5 } / walls.size; val cz = walls.sumOf { it.y + 0.5 } / walls.size
            var airy = 0; var trim = 0; val n = 400
            repeat(n) {
                val way = rnd.nextDouble() * 2 * Math.PI; val off = rnd.nextDouble(-1.5, 1.5); val dx = kotlin.math.cos(way); val dz = kotlin.math.sin(way)
                val a = V3(cx - dx * 4 - dz * off, rnd.nextDouble(0.3, 5.0), cz - dz * 4 + dx * off); val e = V3(cx + dx * 4 - dz * off, rnd.nextDouble(0.3, 5.0), cz + dz * 4 + dx * off)
                val rules = Sight.blocker(b, a.x, a.z, a.y, e.x, e.z, e.y) < 0; val picture = table.clear(a, e)
                if (!rules && picture) airy++; if (rules && !picture) trim++
            }
            assertTrue(airy <= n / 100, "${piece.name}, turned $turn: $airy of $n lines stopped by air"); assertTrue(trim <= n / 20, "${piece.name}, turned $turn: $trim of $n pass through the picture")
        }
    }

    /** How many of [n] lines through the cells [through] the rules stop where the picture shows air, and how many they let through the picture. */
    private fun compare(b: Board, through: List<Pos>, n: Int): Pair<Int, Int> {
        val table = Drawn(TableMeshes.build(b), b.width, b.height); val rnd = Random(3); var airy = 0; var trim = 0
        repeat(n) { k ->
            val p = through[k % through.size]; val x = p.x + rnd.nextDouble(); val z = p.y + rnd.nextDouble(); val y = b.groundAt(p) + b.obstacleAt(p) * rnd.nextDouble(0.05, 1.1); val up = rnd.nextDouble(-0.4, 0.4)
            val way = rnd.nextDouble() * 2 * Math.PI; val dx = kotlin.math.cos(way) * 6; val dz = kotlin.math.sin(way) * 6; val low = b.groundAt(p) + 0.02
            val a = V3(x - dx, maxOf(low, y - up), z - dz); val e = V3(x + dx, maxOf(low, y + up), z + dz)
            val rules = Sight.blocker(b, a.x, a.z, a.y, e.x, e.z, e.y) < 0; val picture = table.clear(a, e)
            if (!rules && picture) airy++; if (rules && !picture) trim++
        }
        return airy to trim
    }

    /** SIM-69 (Rulebook p.15): every obstacle that no model stands on hides what its picture hides: alone, in lines, turns and curves, whichever way they run. A barricade and a fence hide their gaps too, a tree a little of the air between its splinters; on a real place some lines meet its weeds and litter, which hide nothing (p.31). */
    @Test fun `p15 an obstacle hides what its picture hides`() {
        val w = 20; val at = listOf(Pos(3, 3), Pos(6, 3), Pos(7, 3), Pos(8, 3), Pos(3, 6), Pos(3, 7), Pos(3, 8), Pos(6, 6), Pos(7, 6), Pos(7, 7), Pos(10, 6), Pos(11, 7), Pos(11, 8), Pos(13, 10), Pos(14, 9), Pos(6, 12), Pos(7, 12), Pos(8, 12), Pos(9, 12), Pos(10, 12))
        val wrong = java.util.Collections.synchronizedList(ArrayList<String>())
        Look.entries.filter { !it.standable && it != Look.NONE && it !in setOf(Look.TANK, Look.TRUCK, Look.GUN, Look.WAGON, Look.BOILER, Look.CART, Look.BEAMS) }.parallelStream().forEach { look -> for (h in 1..3) for (setting in listOf(Setting.PLAIN, Setting.FOREST, Setting.TOWN)) for (turn in 0..3) {
            val cells = at.map { p -> (1..turn).fold(p) { q, _ -> Pos(w - 1 - q.y, q.x) } }.toSet(); fun on(i: Int) = Pos(i % w, i / w) in cells
            val b = Board(w, w, List(w * w) { if (!on(it)) Terrain.OPEN else if (h > 2) Terrain.BLOCKER else Terrain.COVER }, obstacles = List(w * w) { if (on(it)) h else 0 }, looks = List(w * w) { if (on(it)) look else Look.NONE }, setting = setting,
                features = listOf(tc.engine.sim.TerrainFeature("f", tc.engine.sim.FeatureKind.RUINED_BUILDING, "f", cells)))
            val (airy, trim) = compare(b, cells.toList(), 400)
            if (airy > (if (look == Look.PLANKS || look == Look.FENCE) 80 else if (look == Look.TRUNK) 8 else 4) || trim > (if (setting == Setting.PLAIN) 20 else 32)) wrong += "$look $h high on $setting, turned $turn: $airy of 400 lines stopped by air, $trim pass through the picture"
        } }
        assertTrue(wrong.isEmpty(), wrong.sorted().joinToString("\n"))
    }

    /** SIM-69: the same for the wrecks and the other pieces of the collection that are one thing on several cells. APP-299: the spoked wheels of a gun and a cart hide the gaps between their spokes too. */
    @Test fun `p15 a wreck hides what its picture hides`() {
        val looks = HashSet<Look>(); val wrong = ArrayList<String>()
        for (piece in PieceCatalog.entries.map { it.first.piece }.distinctBy { it.name }) for (turn in 0..3) {
            val b = runCatching { Maps.board(tc.engine.sim.MapLayout("one", "One", 36, 36, listOf(tc.engine.sim.Placement(piece.turned(turn), 13, 13, single = true)))) }.getOrNull() ?: continue
            val cells = b.obstacleShapes.wholes.filter { !it.look.standable }.onEach { looks += it.look }.flatMap { it.cells }; if (cells.isEmpty()) continue
            val (airy, trim) = compare(b, cells, 300)
            val spoked = cells.any { b.lookAt(it) == Look.GUN || b.lookAt(it) == Look.CART }
            val great = cells.any { b.featureAt(it)?.dress.let { d -> d == tc.engine.sim.Dress.GREAT_GUN || d == tc.engine.sim.Dress.GREAT_GUN_PIT } }          // a wheel of it lies beside it, drawn only
            val engine = cells.any { b.featureAt(it)?.dress == tc.engine.sim.Dress.ENGINE }          // its flywheel
            if (airy > (if (engine) 20 else if (spoked) 12 else 3) || trim > (if (great) 24 else 15)) wrong += "${piece.name}, turned $turn: $airy of 300 lines stopped by air, $trim pass through the picture"
        }
        assertTrue(wrong.isEmpty(), wrong.joinToString("\n")); assertEquals(emptySet(), setOf(Look.TANK, Look.TRUCK, Look.GUN, Look.WAGON, Look.BOILER, Look.CART, Look.BEAMS) - looks)
    }

    /** SIM-69 (Rulebook p.19, "Cover"): all round a line, a corner and a curve a 25mm model that touches them has Cover exactly where what is drawn hides part of it. */
    @Test fun `p19 a model that touches a wall has Cover exactly where the drawn wall hides some of it`() {
        val line = (12..18).map { Pos(14, it) }; val w = 30; var hidden = 0; var clear = 0; val wrong = ArrayList<String>()
        for ((name, cells) in listOf("a line" to line, "a corner" to (12..15).map { Pos(14, it) } + (15..18).map { Pos(it, 15) }, "a curve" to (11..13).map { Pos(12, it) } + listOf(Pos(13, 14), Pos(14, 15), Pos(15, 16)) + (16..18).map { Pos(it, 17) }))
            for (look in listOf(Look.SANDBAGS, Look.STONE_WALL, Look.MASONRY)) {
                fun on(i: Int) = Pos(i % w, i / w) in cells
                val b = Board(w, w, List(w * w) { if (on(it)) Terrain.COVER else Terrain.OPEN }, obstacles = List(w * w) { if (on(it)) 1 else 0 }, looks = List(w * w) { if (on(it)) look else Look.NONE },
                    features = listOf(tc.engine.sim.TerrainFeature("f", tc.engine.sim.FeatureKind.RUINED_BUILDING, "f", cells.toSet())))
                val table = Drawn(TableMeshes.build(b), w, w); val id = "azeb-skirmisher"
                val stand = if (name == "a line") Pos(15, 15) else if (name == "a corner") Pos(15, 14) else Pos(14, 14)
                for (d in 0 until 360 step 5) {
                    val t = ModelState(1, 1, 1, data.model(id), stand); val m = ModelState(0, 0, 0, data.model(id), Pos(2, 2)); val g = game(b, m, t)
                    val r = (g.rad(t) * 100).toInt() + 1; if (name == "a line") t.at = Pt(1500 + r, 1550) else if (name == "a corner") t.at = Pt(1500 + r, 1500 - r)
                    val a = Math.toRadians(d.toDouble()); val x = t.at.x + (1200 * kotlin.math.cos(a)).toInt(); val y = t.at.y + (1200 * kotlin.math.sin(a)).toInt()
                    m.pos = Pos(x / 100, y / 100); m.at = Pt(x, y)
                    val eye = EyeCamera.eyeOf(g, m); val behind = body(g, m, t).count { !table.clear(eye, it) }
                    if (behind > 0) hidden++ else clear++
                    if (g.inCover(m, t) != behind > 0) wrong += "$name of $look from $d degrees: $behind of 9 points hidden, Cover ${g.inCover(m, t)}"
                }
            }
        println("hidden $hidden, clear $clear"); assertTrue(hidden > 100 && clear > 100, "$hidden, $clear"); assertTrue(wrong.isEmpty(), wrong.joinToString("\n"))
    }

    /** SIM-69: a 25mm base straight behind one crate, one barrel or one tree keeps its Cover (Rulebook p.19). */
    @Test fun `p19 one crate or barrel straight in front of a 25mm base gives it Cover`() {
        for (look in listOf(Look.CRATES, Look.BARREL, Look.TRUNK, Look.AMMO)) for ((dx, dy) in listOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1)) {
            val w = 30; val c = Pos(15 + dx, 15 + dy); fun on(i: Int) = i == c.y * w + c.x
            val b = Board(w, w, List(w * w) { if (on(it)) Terrain.COVER else Terrain.OPEN }, obstacles = List(w * w) { if (on(it)) 1 else 0 }, looks = List(w * w) { if (on(it)) look else Look.NONE })
            val m = ModelState(0, 0, 0, data.model("azeb-skirmisher"), Pos(15 + 9 * dx, 15 + 9 * dy)); val t = ModelState(1, 1, 1, data.model("azeb-skirmisher"), Pos(15, 15))
            assertTrue(game(b, m, t).inCover(m, t), "$look at $dx, $dy")
        }
    }

    /** SIM-70: the same for the solid parts of every piece that has some ([tc.engine.sim.SolidParts]): lines through each of them. */
    @Test fun `p15 a solid part of terrain hides what its picture hides`() {
        val kinds = HashSet<SolidPart.Kind>(); val wrong = ArrayList<String>()
        fun check(what: String, b: Board, only: Set<SolidPart.Kind>? = null, rails: Boolean = false) {
            val parts = b.solidParts?.all?.filter { only == null || it.kind in only } ?: return
            val table = Drawn(TableMeshes.build(b), b.width, b.height); val rnd = Random(3); var airy = 0; var trim = 0; val n = 200
            repeat(n) { k ->
                val part = parts[k % parts.size]; kinds += part.kind; val at = rnd.nextDouble(); val way = rnd.nextDouble() * 2 * Math.PI; val dx = kotlin.math.cos(way) * 3; val dz = kotlin.math.sin(way) * 3; val up = rnd.nextDouble(-1.0, 1.0)
                val x = part.x0 + (part.x1 - part.x0) * at + rnd.nextDouble(-0.3, 0.3); val z = part.z0 + (part.z1 - part.z0) * at + rnd.nextDouble(-0.3, 0.3)
                val y = part.foot0 + (part.top0 - part.foot0) * rnd.nextDouble(-0.3, 1.3) + (part.top1 - part.top0) * at
                val a = V3(x - dx, y - up, z - dz); val e = V3(x + dx, y + up, z + dz)
                val rules = Sight.blocker(b, a.x, a.z, a.y, e.x, e.z, e.y) < 0; val picture = table.clear(a, e)
                if (!rules && picture && Sight.blocker(b, a.x, a.z, a.y, e.x, e.z, e.y, parts = false) < 0) airy++; if (rules && !picture) trim++
            }
            if (airy > 0 || trim > n / (if (rails) 10 else 20)) wrong += "$what: $airy of $n lines stopped by air, $trim pass through the picture"
        }
        // a barge lies in a canal, and has no place on a bare table
        check("the docks' barge", Maps.board(Maps.all.first { it.id == "canal-docks" }), setOf(SolidPart.Kind.HULL))
        // the tall landship is on maps saved before APP-299 only
        check("the tall landship", Maps.board(tc.engine.sim.MapLayout("one", "One", 36, 36, listOf(tc.engine.sim.Placement(tc.engine.sim.BattlefieldPieces.tallLandship(), 13, 13, single = true)), setting = Setting.RAILYARD)))
        for (piece in PieceCatalog.entries.map { it.first.piece }.distinctBy { it.name }) for (setting in if (piece.dress == null) listOf(Setting.PLAIN, Setting.FOREST, Setting.GARDEN, Setting.RAILYARD) else listOf(Setting.RAILYARD)) for (turn in 0..3)
            runCatching { Maps.board(tc.engine.sim.MapLayout("one", "One", 36, 36, listOf(tc.engine.sim.Placement(piece.turned(turn), 13, 13, single = true)), setting = setting)) }.getOrNull()?.let { check("${piece.name} on $setting, turned $turn", it, rails = piece.dress == tc.engine.sim.Dress.WALKWAY || piece.dress == tc.engine.sim.Dress.CRANE) }          // rails, and the struts and cable of a crane, are drawn only
        assertTrue(wrong.isEmpty(), wrong.joinToString("\n")); assertEquals(emptySet(), SolidPart.Kind.entries.toSet() - kinds)
    }
}
