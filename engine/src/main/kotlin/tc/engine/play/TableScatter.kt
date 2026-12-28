package tc.engine.play

import tc.engine.play.WholePiece.Box
import tc.engine.play.WholePiece.Drum
import tc.engine.play.WholePiece.Part
import tc.engine.play.WholePiece.Slab
import tc.engine.sim.Board
import tc.engine.sim.Dress
import tc.engine.sim.FeatureKind
import tc.engine.sim.Look
import tc.engine.sim.Maps
import tc.engine.sim.Pavement
import tc.engine.sim.Pos
import tc.engine.sim.Setting
import tc.engine.sim.Terrain
import kotlin.math.cos
import kotlin.math.sin

/**
 * SCENARIOS-29 (Christian, 2026-12-26: "they also need more decorations like signs, carts, etc (any items that one would find on each scenario)"): what lies about on a table with
 * a setting: signposts, graves, barrows, crates, wire, telephone poles, helmets and leaves, each place its own mix. Scatter terrain is decorative and ignored
 * (Rulebook p.31): only the two views read this, as [TrenchDecor]. Nothing stands on an objective piece or beside its marker, on a ladder's foot or on ground the rules
 * name, and nothing is as big as what gives cover: thin, low, or against a wall.
 */
internal object TableScatter {
    /** An upright picture of [Surface.SIDES] from ([x0], [z0]) to ([x1], [z1]). */
    class Side(val rect: TrenchDecor.Rect, val x0: Double, val z0: Double, val x1: Double, val z1: Double, val y0: Double, val y1: Double, /** The wall it hangs on, if it does. */ val on: Pos? = null,
        /** APP-257: what it is called when it is in the way: the thing it belongs to. */ val trim: Trim = Trim(Trim.Kind.SIGN, Pos(x0.toInt(), z0.toInt())))
    class Scatter(val flat: List<TableGround.Flat>, val sides: List<Side>, val things: List<WholePiece>, /** What was set down and where, for the tests. */ val placed: List<Pair<String, Pos>> = emptyList())

    /** The pictures' places in their layers (`tools/terrain/decor.py`). */
    enum class Bit(val rect: TrenchDecor.Rect, val layer: Surface = Surface.BITS) {
        GRASS(TrenchDecor.Rect(0, 0, 26, 22)), LEAVES(TrenchDecor.Rect(28, 0, 36, 28)), STONES(TrenchDecor.Rect(66, 0, 30, 20)), STRAW(TrenchDecor.Rect(0, 24, 26, 20)), SCORCH(TrenchDecor.Rect(0, 46, 48, 44)),
        BOOTS(TrenchDecor.Rect(98, 0, 18, 44)), PAPERS(TrenchDecor.Rect(66, 22, 24, 18)), HELMET(TrenchDecor.Rect(50, 30, 14, 14)), BOARDS(TrenchDecor.Rect(50, 46, 44, 14)), BRICKS(TrenchDecor.Rect(50, 62, 38, 26)),
        CASES(TrenchDecor.Rect(92, 46, 24, 14)), WHEELRUT(TrenchDecor.Rect(0, 92, 128, 18)), CRACK(TrenchDecor.Rect(90, 62, 36, 28)), RAGS(TrenchDecor.Rect(0, 112, 26, 14)), TIN(TrenchDecor.Rect(30, 112, 10, 10)),
        BONE(TrenchDecor.Rect(44, 112, 16, 12)), NAILS(TrenchDecor.Rect(64, 112, 22, 14)), SPLINTERS(TrenchDecor.Rect(90, 112, 34, 14)),
        // SCENARIOS-33
        BOOKS(TrenchDecor.Rect(0, 0, 30, 20), Surface.BITS2), PAINTING(TrenchDecor.Rect(32, 0, 30, 24), Surface.BITS2), PETALS(TrenchDecor.Rect(64, 0, 34, 26), Surface.BITS2), GLASS(TrenchDecor.Rect(100, 0, 26, 24), Surface.BITS2), APPLES(TrenchDecor.Rect(0, 26, 30, 22), Surface.BITS2), OIL(TrenchDecor.Rect(0, 50, 44, 34), Surface.BITS2),
        GEARS(TrenchDecor.Rect(46, 28, 30, 28), Surface.BITS2), CHAIN(TrenchDecor.Rect(78, 28, 44, 18), Surface.BITS2), ROPE(TrenchDecor.Rect(46, 58, 26, 26), Surface.BITS2), NET(TrenchDecor.Rect(74, 50, 52, 36), Surface.BITS2), WEED(TrenchDecor.Rect(0, 86, 40, 20), Surface.BITS2), TICKETS(TrenchDecor.Rect(42, 88, 30, 18), Surface.BITS2),
        POSTER(TrenchDecor.Rect(74, 88, 22, 30), Surface.BITS2), COAL(TrenchDecor.Rect(98, 88, 28, 20), Surface.BITS2), DRAIN(TrenchDecor.Rect(0, 108, 24, 18), Surface.BITS2), SPANNER(TrenchDecor.Rect(28, 108, 40, 14), Surface.BITS2), HORSESHOE(TrenchDecor.Rect(98, 110, 14, 14), Surface.BITS2),
    }
    val COIL = TrenchDecor.Rect(0, 0, 128, 30); val BARS = TrenchDecor.Rect(0, 32, 44, 40); val BOARD = TrenchDecor.Rect(46, 32, 24, 9)
    /** SCENARIOS-33: what hangs on a wall or stands on posts in the six real places. */
    enum class Hung(val rect: TrenchDecor.Rect) {
        FRAME(TrenchDecor.Rect(46, 44, 26, 20)), BILL_A(TrenchDecor.Rect(74, 32, 22, 30)), BILL_B(TrenchDecor.Rect(98, 32, 22, 30)), SHOP_A(TrenchDecor.Rect(0, 74, 60, 14)), SHOP_B(TrenchDecor.Rect(0, 90, 60, 14)),
        NAMEBOARD(TrenchDecor.Rect(0, 106, 60, 14)), CLOCK(TrenchDecor.Rect(62, 74, 20, 20)), BUOY(TrenchDecor.Rect(62, 96, 20, 20)), TRELLIS(TrenchDecor.Rect(84, 64, 22, 40)), TIMEBOARD(TrenchDecor.Rect(108, 64, 19, 28)),
        HANGNET(TrenchDecor.Rect(84, 106, 42, 22)),
    }

    /** Where a thing goes: against a wall, flat on one ([HUNG]), beside a road (anywhere open where there is none), on the lip of a trench, out in the open, or on the banks beyond the battlefield too. */
    private enum class At { WALL, HUNG, ROAD, LIP, OPEN }
    private enum class Thing(val at: At) {
        SIGNPOST(At.ROAD), GRAVES(At.OPEN), SHRINE_CROSS(At.ROAD), BARROW(At.WALL), CRATES(At.WALL), BARRELS(At.WALL), CHURNS(At.WALL), WHEEL(At.WALL), LADDER(At.WALL), TOOLS(At.WALL), TROUGH(At.WALL), BENCH(At.WALL),
        STRETCHER(At.WALL), LOGS(At.OPEN), STUMP(At.OPEN), BOULDERS(At.OPEN), HAY(At.OPEN), SHELLS(At.OPEN), CASES(At.OPEN), PICKETS(At.OPEN), SPOOL(At.OPEN), TRACKS(At.OPEN), GIRDER(At.OPEN), RIFLES(At.LIP), BUCKETS(At.LIP),
        PLANKS(At.LIP), FENCE(At.ROAD), LANTERN(At.ROAD), CANS(At.WALL), STAKES(At.LIP), RUBBLE(At.WALL), BLOCKS(At.OPEN), HANDCART(At.ROAD), GATE(At.WALL), LEAF(At.ROAD),
        // SCENARIOS-33: a road jammed with carts; a house looted in a hurry; a market day that stopped; a shell works; the last train; cargo left behind
        FINGERPOST(At.ROAD), MILESTONE(At.ROAD), SHAFTS(At.OPEN), BUNDLES(At.ROAD), URN(At.OPEN), STATUARY(At.OPEN), CHAIRS(At.OPEN), FRAMES(At.WALL), BOOKS(At.WALL), TRELLIS(At.HUNG), CAFE(At.OPEN), BASKETS(At.WALL), SHOPSIGN(At.HUNG),
        LAMP(At.OPEN), POSTERS(At.HUNG), BELL(At.OPEN), CASEROWS(At.OPEN), GEARS(At.OPEN), PIPES(At.WALL), CHAINS(At.OPEN), SACKS(At.WALL), TIMEBOARD(At.HUNG), TRUNKS(At.WALL), TROLLEY(At.OPEN), CLOCK(At.OPEN), NAMEBOARD(At.OPEN),
        LEVERS(At.WALL), SLEEPERS(At.OPEN), ROPE(At.OPEN), BOLLARD(At.LIP), NETS(At.HUNG), BUOY(At.HUNG), ANCHOR(At.OPEN),
    }

    private fun mix(s: Setting): List<Pair<Thing, Int>> = when (s) {
        Setting.PLAIN -> emptyList()
        Setting.FOREST -> listOf(Thing.STUMP to 9, Thing.LOGS to 5, Thing.SHELLS to 4, Thing.CASES to 6, Thing.BOULDERS to 4, Thing.CRATES to 4, Thing.SIGNPOST to 2, Thing.GRAVES to 2, Thing.HANDCART to 2, Thing.TOOLS to 2, Thing.SPOOL to 2, Thing.BUCKETS to 1, Thing.BENCH to 2, Thing.LANTERN to 2, Thing.SHRINE_CROSS to 1)
        Setting.FARMYARD -> listOf(Thing.FENCE to 8, Thing.HAY to 4, Thing.CHURNS to 3, Thing.BARROW to 2, Thing.WHEEL to 4, Thing.TROUGH to 2, Thing.CRATES to 4, Thing.BARRELS to 3, Thing.SIGNPOST to 3, Thing.SPOOL to 2, Thing.CANS to 3, Thing.STRETCHER to 2, Thing.TOOLS to 2,
            Thing.BENCH to 2, Thing.GRAVES to 2, Thing.HANDCART to 2, Thing.LANTERN to 2, Thing.LADDER to 1, Thing.STUMP to 3, Thing.RIFLES to 2, Thing.SHRINE_CROSS to 1)
        Setting.WET_MUD -> listOf(Thing.PICKETS to 9, Thing.PLANKS to 8, Thing.STAKES to 8, Thing.GRAVES to 5, Thing.SPOOL to 3, Thing.STUMP to 6, Thing.CASES to 4, Thing.RIFLES to 3, Thing.BUCKETS to 4, Thing.SIGNPOST to 3, Thing.STRETCHER to 2, Thing.CRATES to 4, Thing.BOULDERS to 2, Thing.SHELLS to 2, Thing.SHRINE_CROSS to 1)
        Setting.STONE_DUST -> listOf(Thing.GATE to 1, Thing.LEAF to 1, Thing.BLOCKS to 11, Thing.RUBBLE to 8, Thing.BARRELS to 4, Thing.CRATES to 3, Thing.SHELLS to 4, Thing.CASES to 4, Thing.LADDER to 2, Thing.TOOLS to 2, Thing.WHEEL to 2, Thing.STRETCHER to 2, Thing.LANTERN to 2, Thing.HANDCART to 1, Thing.GRAVES to 2, Thing.BENCH to 1)
        Setting.CLAY -> listOf(Thing.TRACKS to 8, Thing.GIRDER to 6, Thing.PICKETS to 6, Thing.CANS to 6, Thing.SPOOL to 2, Thing.CASES to 4, Thing.GRAVES to 4, Thing.STUMP to 4, Thing.CRATES to 3, Thing.SIGNPOST to 2, Thing.FENCE to 3, Thing.WHEEL to 2, Thing.BOULDERS to 3, Thing.SHRINE_CROSS to 1)
        Setting.CHALK -> listOf(Thing.BOULDERS to 10, Thing.PLANKS to 6, Thing.TOOLS to 4, Thing.BUCKETS to 4, Thing.LOGS to 4, Thing.SPOOL to 3, Thing.STUMP to 4, Thing.GRAVES to 4, Thing.CRATES to 4, Thing.HANDCART to 3, Thing.PICKETS to 5, Thing.LANTERN to 2, Thing.GIRDER to 3, Thing.SIGNPOST to 2, Thing.SHRINE_CROSS to 1)
        Setting.COUNTRY -> listOf(Thing.FINGERPOST to 1, Thing.MILESTONE to 2, Thing.SHAFTS to 3, Thing.BUNDLES to 5, Thing.CANS to 4, Thing.WHEEL to 3, Thing.FENCE to 6, Thing.HANDCART to 2, Thing.HAY to 3, Thing.GRAVES to 3, Thing.SHRINE_CROSS to 1, Thing.CRATES to 3, Thing.STUMP to 2, Thing.STRETCHER to 2, Thing.TRUNKS to 2, Thing.LANTERN to 1, Thing.SIGNPOST to 1)
        Setting.GARDEN -> listOf(Thing.URN to 5, Thing.STATUARY to 4, Thing.CHAIRS to 4, Thing.FRAMES to 4, Thing.BOOKS to 3, Thing.TRELLIS to 5, Thing.TRUNKS to 3, Thing.CRATES to 3, Thing.BENCH to 2, Thing.BARROW to 1, Thing.TOOLS to 2, Thing.BUNDLES to 3, Thing.STUMP to 2, Thing.BLOCKS to 3, Thing.LANTERN to 1)
        Setting.TOWN -> listOf(Thing.CAFE to 4, Thing.BASKETS to 4, Thing.SHOPSIGN to 5, Thing.LAMP to 4, Thing.POSTERS to 6, Thing.BELL to 1, Thing.HANDCART to 2, Thing.TRUNKS to 2, Thing.BUNDLES to 3, Thing.CRATES to 3, Thing.BARRELS to 2, Thing.RUBBLE to 4, Thing.BLOCKS to 3, Thing.BENCH to 2, Thing.STRETCHER to 1, Thing.CHAIRS to 2)
        Setting.WORKS -> listOf(Thing.CASEROWS to 5, Thing.GEARS to 4, Thing.PIPES to 4, Thing.CHAINS to 3, Thing.SACKS to 3, Thing.TIMEBOARD to 2, Thing.POSTERS to 2, Thing.TOOLS to 3, Thing.GIRDER to 4, Thing.BARRELS to 3, Thing.CRATES to 3, Thing.SPOOL to 2, Thing.BARROW to 2, Thing.SHELLS to 4, Thing.CANS to 2, Thing.LADDER to 1, Thing.LAMP to 1)
        Setting.RAILYARD -> listOf(Thing.TRUNKS to 5, Thing.TROLLEY to 3, Thing.CLOCK to 1, Thing.NAMEBOARD to 2, Thing.LEVERS to 2, Thing.SLEEPERS to 4, Thing.STRETCHER to 3, Thing.SACKS to 3, Thing.BENCH to 2, Thing.POSTERS to 4, Thing.CHURNS to 2, Thing.CRATES to 3, Thing.BUNDLES to 3, Thing.LAMP to 2, Thing.GIRDER to 2, Thing.TOOLS to 2, Thing.BARRELS to 1)
        Setting.QUAYSIDE -> listOf(Thing.ROPE to 4, Thing.BOLLARD to 6, Thing.NETS to 3, Thing.CHAINS to 3, Thing.BUOY to 3, Thing.ANCHOR to 2, Thing.CRATES to 5, Thing.SACKS to 4, Thing.BARRELS to 3, Thing.PLANKS to 3, Thing.SPOOL to 1, Thing.HANDCART to 2, Thing.LAMP to 2, Thing.GIRDER to 2, Thing.BUCKETS to 2, Thing.TRUNKS to 1)
    }
    private val BY_THE_LINE = listOf(Thing.SLEEPERS to 2, Thing.TRUNKS to 1, Thing.LEVERS to 1)
    /** What lies flat: near walls, near a trench or a gun, and anywhere. */
    private fun litter(s: Setting): Triple<List<Bit>, List<Bit>, List<Bit>> = when (s) {
        Setting.FOREST -> Triple(listOf(Bit.STONES, Bit.LEAVES, Bit.BOARDS), listOf(Bit.CASES, Bit.BOOTS, Bit.HELMET, Bit.PAPERS), listOf(Bit.LEAVES, Bit.LEAVES, Bit.SPLINTERS, Bit.SCORCH, Bit.GRASS))
        Setting.FARMYARD -> Triple(listOf(Bit.BRICKS, Bit.STRAW, Bit.BOARDS, Bit.PAPERS), listOf(Bit.BOOTS, Bit.PAPERS, Bit.TIN, Bit.HELMET), listOf(Bit.GRASS, Bit.GRASS, Bit.GRASS, Bit.STRAW, Bit.STONES, Bit.BOOTS))
        Setting.WET_MUD -> Triple(listOf(Bit.BOARDS, Bit.RAGS, Bit.TIN), listOf(Bit.BOOTS, Bit.HELMET, Bit.TIN, Bit.RAGS, Bit.CASES, Bit.BOARDS), listOf(Bit.BOOTS, Bit.SCORCH, Bit.BONE, Bit.SPLINTERS, Bit.STONES, Bit.HELMET))
        Setting.STONE_DUST -> Triple(listOf(Bit.STONES, Bit.STONES, Bit.CRACK, Bit.BOARDS, Bit.GRASS, Bit.GRASS, Bit.BRICKS), listOf(Bit.CASES, Bit.HELMET, Bit.PAPERS), listOf(Bit.STONES, Bit.SCORCH, Bit.CRACK, Bit.CRACK, Bit.CASES))
        Setting.CLAY -> Triple(listOf(Bit.BRICKS, Bit.NAILS, Bit.STONES), listOf(Bit.NAILS, Bit.CASES, Bit.HELMET, Bit.RAGS), listOf(Bit.SCORCH, Bit.CRACK, Bit.NAILS, Bit.BONE, Bit.BOOTS, Bit.SPLINTERS))
        Setting.CHALK -> Triple(listOf(Bit.STONES, Bit.BRICKS, Bit.BOARDS), listOf(Bit.BOOTS, Bit.BOARDS, Bit.TIN, Bit.HELMET), listOf(Bit.STONES, Bit.STONES, Bit.SCORCH, Bit.SPLINTERS, Bit.BONE))
        Setting.COUNTRY -> Triple(listOf(Bit.BRICKS, Bit.STRAW, Bit.BOARDS, Bit.STONES), listOf(Bit.BOOTS, Bit.PAPERS, Bit.HELMET), listOf(Bit.GRASS, Bit.STRAW, Bit.STRAW, Bit.STONES, Bit.HORSESHOE, Bit.RAGS, Bit.SCORCH, Bit.GRASS, Bit.BOOTS))
        Setting.GARDEN -> Triple(listOf(Bit.PETALS, Bit.GLASS, Bit.STONES, Bit.BOOKS), listOf(Bit.PAPERS, Bit.BOOTS, Bit.HELMET), listOf(Bit.GRASS, Bit.GRASS, Bit.PETALS, Bit.LEAVES, Bit.PAINTING, Bit.PAPERS, Bit.LEAVES, Bit.BOOKS))
        Setting.TOWN -> Triple(listOf(Bit.GLASS, Bit.BRICKS, Bit.POSTER, Bit.BOARDS, Bit.GLASS, Bit.BRICKS, Bit.PAPERS), listOf(Bit.PAPERS, Bit.CASES, Bit.HELMET), listOf(Bit.PAPERS, Bit.APPLES, Bit.DRAIN, Bit.CRACK, Bit.CRACK, Bit.SCORCH, Bit.STRAW, Bit.GRASS))
        Setting.WORKS -> Triple(listOf(Bit.NAILS, Bit.BRICKS, Bit.COAL, Bit.OIL), listOf(Bit.CASES, Bit.NAILS, Bit.HELMET), listOf(Bit.OIL, Bit.COAL, Bit.GEARS, Bit.SPANNER, Bit.CHAIN, Bit.CASES, Bit.NAILS, Bit.SCORCH))
        Setting.RAILYARD -> Triple(listOf(Bit.TICKETS, Bit.BRICKS, Bit.COAL, Bit.STONES), listOf(Bit.TICKETS, Bit.BOOTS, Bit.RAGS, Bit.HELMET), listOf(Bit.COAL, Bit.OIL, Bit.TICKETS, Bit.PAPERS, Bit.NAILS, Bit.SPANNER, Bit.GRASS))
        Setting.QUAYSIDE -> Triple(listOf(Bit.NET, Bit.BOARDS, Bit.WEED, Bit.STONES), listOf(Bit.WEED, Bit.WEED, Bit.WEED, Bit.CHAIN), listOf(Bit.WEED, Bit.ROPE, Bit.NET, Bit.BOARDS, Bit.CHAIN, Bit.STRAW, Bit.SPLINTERS))
        Setting.PLAIN -> Triple(emptyList(), emptyList(), emptyList())
    }

    private var last: Pair<Board, Scatter>? = null
    fun of(board: Board): Scatter {
        last?.let { (b, s) -> if (b === board) return s }
        return (if (board.setting == Setting.PLAIN) Scatter(emptyList(), emptyList(), emptyList()) else Maker(board).make()).also { last = board to it }
    }

    /** The parts of one thing: `a` runs along it, `c` across, from ([x], [z]) on ground [y] high, turned by [turn] radians. Boxes keep to quarter turns, so only slabs and drums are used. */
    private class Kit(val x: Double, val y: Double, val z: Double, turn: Double) {
        private val u = cos(turn); private val v = sin(turn)
        val wood = ArrayList<Part>(); val bark = ArrayList<Part>(); val posts = ArrayList<Part>(); val iron = ArrayList<Part>(); val stone = ArrayList<Part>(); val bags = ArrayList<Part>(); val hay = ArrayList<Part>(); val earth = ArrayList<Part>(); val cloth = ArrayList<Part>(); val pale = ArrayList<Part>()
        fun px(a: Double, c: Double) = x + a * u - c * v
        fun pz(a: Double, c: Double) = z + a * v + c * u
        fun beam(of: MutableList<Part>, a0: Double, c0: Double, a1: Double, c1: Double, t: Double, y0: Double, tops: List<Double>, rgb: Int, deep: Double? = null) { of += Slab(px(a0, c0), pz(a0, c0), px(a1, c1), pz(a1, c1), t, y + y0, tops.map { y + it }, rgb, deep) }
        /** An upright post [w] square at ([a], [c]). */
        fun post(of: MutableList<Part>, a: Double, c: Double, w: Double, y0: Double, y1: Double, rgb: Int) = beam(if (of === wood) posts else of, a - w / 2, c, a + w / 2, c, w, y0, listOf(y1, y1 - w * 0.3), rgb)
        fun drum(of: MutableList<Part>, a: Double, c: Double, r: Double, y0: Double, y1: Double, rgb: Int) { of += Drum(px(a, c), pz(a, c), r, y + y0, y + y1, rgb) }
        fun crate(a: Double, c: Double, w: Double, d: Double, y0: Double, h: Double, rgb: Int) { beam(wood, a - w / 2, c, a + w / 2, c, d, y0, listOf(y0 + h, y0 + h * 0.96), rgb); beam(wood, a - w / 2 - 0.015, c, a + w / 2 + 0.015, c, d + 0.03, y0 + h * 0.38, listOf(y0 + h * 0.56, y0 + h * 0.54), 0x4E3B27) }
        /** A spoked wheel lying against something: its rim as four beams leaning from [y0], drawn as a flat ring of parts. */
        fun wheel(a: Double, c: Double, r: Double, lean: Double) {
            for (k in listOf(-1.0, 1.0)) { beam(wood, a - r * 0.5, c + lean, a + r * 0.5, c + lean, 0.06, if (k < 0) 0.0 else r * 1.7, listOf(if (k < 0) r * 0.3 else r * 2, if (k < 0) r * 0.3 else r * 2), 0x4A3A28); beam(wood, a + k * r * 0.95 - 0.06, c + lean, a + k * r * 0.95 + 0.06, c + lean, 0.06, r * 0.5, listOf(r * 1.5, r * 1.5), 0x4A3A28)
                beam(wood, a + k * r * 0.5, c + lean, a + k * r * 0.9, c + lean, 0.06, 0.0, listOf(r * 0.3, r * 0.62), 0x4A3A28, r * 0.3); beam(wood, a + k * r * 0.5, c + lean, a + k * r * 0.9, c + lean, 0.06, 0.0, listOf(r * 2, r * 1.6), 0x4A3A28, r * 0.3) }
            beam(wood, a - r * 0.85, c + lean, a + r * 0.85, c + lean, 0.04, r * 0.94, listOf(r * 1.08, r * 1.08), 0x5E4A32); beam(wood, a - 0.03, c + lean, a + 0.03, c + lean, 0.04, 0.05, listOf(r * 1.9, r * 1.9), 0x5E4A32)
        }
        /** SCENARIOS-33: a trunk or a suitcase, two straps round it. */
        fun chest(a: Double, c: Double, w: Double, d: Double, y0: Double, h: Double, rgb: Int) { beam(cloth, a - w / 2, c, a + w / 2, c, d, y0, listOf(y0 + h, y0 + h), rgb); for (s in listOf(-0.3, 0.3)) beam(iron, a + s * w - 0.02, c, a + s * w + 0.02, c, d + 0.03, y0, listOf(y0 + h + 0.012, y0 + h + 0.012), 0x8A7440) }
        /** A light iron chair, its back away from the side [s] it faces. */
        fun chair(a: Double, c: Double, s: Double, rgb: Int) { beam(iron, a - 0.1, c, a + 0.1, c, 0.2, 0.24, listOf(0.27, 0.27), rgb); for (q in listOf(-0.08, 0.08)) { post(iron, a - s * 0.08, c + q, 0.03, 0.0, 0.62, rgb); post(iron, a + s * 0.08, c + q, 0.03, 0.0, 0.24, rgb) }; beam(iron, a - s * 0.08, c - 0.09, a - s * 0.08, c + 0.09, 0.03, 0.46, listOf(0.6, 0.6), rgb) }
        fun fallen(a: Double, c: Double, rgb: Int) { beam(iron, a - 0.02, c - 0.1, a + 0.02, c + 0.1, 0.03, 0.0, listOf(0.2, 0.2), rgb); for (q in listOf(-0.08, 0.08)) { beam(iron, a - 0.3, c + q, a + 0.2, c + q, 0.03, 0.0, listOf(0.03, 0.04), rgb); beam(iron, a + 0.02, c + q, a + 0.2, c + q, 0.03, 0.0, listOf(0.19, 0.17), rgb, 0.03) }; beam(iron, a - 0.3, c - 0.09, a - 0.2, c - 0.09, 0.03, 0.0, listOf(0.04, 0.04), rgb) }
        fun cross(a: Double, c: Double, h: Double, roof: Boolean, rgb: Int = 0x5E4C36) {
            post(wood, a, c, 0.09, 0.0, h, rgb); beam(wood, a, c - h * 0.26, a, c + h * 0.26, 0.07, 0.0, listOf(h * 0.74, h * 0.76), rgb, 0.09)
            if (roof) for (s in listOf(-1.0, 1.0)) beam(wood, a, c, a, c + s * h * 0.36, 0.26, 0.0, listOf(h + 0.08, h * 0.8), 0x4A3A2A, 0.05)
        }
    }

    private class Maker(val b: Board) {
        private val place = TableLook.of(b)!!
        private var seed = b.features.fold(b.setting.ordinal * 131 + 7) { s, f -> (s * 31 + f.x * 64 + f.y) and 0xFFFFFF }
        private fun roll(): Double { seed = (seed * 1103515245 + 12345) and 0x7FFFFFFF; return (seed ushr 8 and 0xFFFF) / 65536.0 }
        private fun <T> List<T>.any() = this[(roll() * size).toInt().coerceAtMost(size - 1)]
        private val flat = ArrayList<TableGround.Flat>(); private val sides = ArrayList<Side>(); private val things = ArrayList<WholePiece>()

        /** Open ground where a thing may lie. */
        private fun free(p: Pos): Boolean {
            if (!b.inBounds(p) || b.isSmoke(p) || b.ablaze(p) || p in b.pieces || p in b.elements || p in b.ladders || b.deckOver(p) != null || b.obstacleAt(p) > 0) return false
            if (b.isRim(p)) return true
            val f = b.featureAt(p); if (f?.isObjective == true && f.floor == null) return false
            return b.at(p) == Terrain.OPEN && (f == null || TableLook.inRuin(b, p) || f.kind == FeatureKind.RAISED_GROUND)
        }
        private val markers = b.features.mapNotNull { it.objectiveMarker?.flat }
        private fun clear(p: Pos) = markers.none { maxOf(kotlin.math.abs(it.x - p.x), kotlin.math.abs(it.y - p.y)) <= 1 } && TableLook.SIDES.none { (dx, dy) -> p.step(dx, dy).let { b.inBounds(it) && it in b.ladders } }
        /**
         * SCENARIOS-34: the columns of a Deployment Zone with no zone trench in them, and the rim behind such a zone: only flat pictures lie there, so nothing can be taken
         * for terrain (Rulebook p.82: none in the attacker's zone; Christian, 2026-12-26: "There shouldn't be any terrain behind the deployment zone").
         */
        private val bare: Set<Int> = run {
            val dug = b.features.filter(Maps::isZoneTrench).flatMapTo(HashSet()) { f -> f.cells.map { it.x } }
            val left = b.fieldLeft until b.fieldLeft + b.zoneOn(true); val right = b.fieldRight - b.zoneOn(false) + 1..b.fieldRight
            ((left + right).filter { it !in dug } + (0 until b.fieldLeft).filter { left.none(dug::contains) } + (b.fieldRight + 1 until b.width).filter { right.none(dug::contains) }).toSet()
        }
        /** SCENARIOS-34: the track along an embankment's top, the middle 4" of it: nothing lies on the rails. */
        private val track: Set<Pos> = b.features.filter { it.dress == Dress.EMBANKMENT }.flatMapTo(HashSet()) { f ->
            val upright = f.h > f.w; val mid = if (upright) f.x + f.w / 2 else f.y + f.h / 2
            f.cells.filter { (if (upright) it.x else it.y) - mid in -2..1 }
        }
        // SCENARIOS-33: on a place that is paved all over only its road and its track are kept clear: the rest is open ground
        private fun road(p: Pos) = b.paving[p]?.surface.let { it != Pavement.CHURNED && TableLook.trodden(place, it) }
        private val lanes = b.paving.keys.any { road(it) }
        private fun high(p: Pos, q: Pos) = b.inBounds(q) && b.groundAt(q) + b.obstacleAt(q) >= b.groundAt(p) + 2 && !b.isRim(q)
        private fun wall(p: Pos) = TableLook.SIDES.firstOrNull { (dx, dy) -> high(p, p.step(dx, dy)) }
        private fun lip(p: Pos) = TableLook.SIDES.firstOrNull { (dx, dy) -> p.step(dx, dy).let { b.inBounds(it) && b.at(it) == Terrain.TRENCH && b.groundAt(it) < b.groundAt(p) } }
        private fun verge(p: Pos) = if (road(p)) null else TableLook.SIDES.firstOrNull { (dx, dy) -> road(p.step(dx, dy)) && b.featureAt(p.step(dx, dy)) == null }

        /** The doors and windows of the ruins ([Board.opening]): nothing is left standing in or beside one, so it reads as a way through. */
        private val doors = (0 until b.height).flatMap { y -> (0 until b.width).flatMap { x -> b.opening(Pos(x, y), 1, 0) + b.opening(Pos(x, y), 0, 1) } }
        private fun byDoor(p: Pos, near: Int) = doors.any { maxOf(kotlin.math.abs(it.x - p.x), kotlin.math.abs(it.y - p.y)) <= near }
        /** A tall whole wall beside [p] that a sign or a poster can hang on: a building's, or dressed stone. */
        private fun face(p: Pos): Pair<Int, Int>? = wall(p)?.takeIf { (dx, dy) -> val q = p.step(dx, dy); b.obstacleAt(p) == 0 && (b.lookAt(q) == Look.MASONRY && b.obstacleAt(q) >= 3 && (TableLook.ruin(b, q)?.piers != true || (if (dx != 0) q.y else q.x) % 3 != 0) || b.groundAt(q) >= b.groundAt(p) + 3 && b.featureAt(q)?.dress == Dress.STONEWORK) }

        fun make(): Scatter {
            val cells = ArrayList<Pos>(); for (y in 0 until b.height) for (x in 0 until b.width) Pos(x, y).let { if (it !in track && free(it) && clear(it)) cells += it }
            wire(); poles(); holes(); garrison(); edging()
            val taken = ArrayList<Pos>(); val placed = ArrayList<Pair<String, Pos>>()
            // where each kind of place is, and what is near a door, worked out once: some 45 things look for one (SCENARIOS-33)
            val spotsOf = HashMap<At, List<Pair<Pos, Pair<Int, Int>>>>(); val shut = listOf(1, 2).associateWith { n -> BooleanArray(b.width * b.height).also { m -> for (p in cells) m[p.y * b.width + p.x] = byDoor(p, n) } }
            fun put(t: Thing) {
                val spots = spotsOf.getOrPut(t.at) { cells.mapNotNull { p -> val side = when (t.at) { At.WALL -> wall(p); At.HUNG -> face(p); At.ROAD -> if (lanes) verge(p) else if (wall(p) == null) 0 to 0 else null; At.LIP -> lip(p); At.OPEN -> if (wall(p) == null && !road(p)) 0 to 0 else null }; side?.takeIf { p.x !in bare }?.let { p to it } } }
                val doored = shut.getValue(if (t.at == At.HUNG || t.at == At.OPEN && place.paving.isNotEmpty()) 1 else 2)
                // not in a rank, and now and then two things together where somebody worked
                val near = roll() < 0.35
                val best = spots.filter { (p, _) -> taken.none { it == p } && !doored[p.y * b.width + p.x] }.maxByOrNull { (p, _) -> val d = if (taken.isEmpty()) 9.0 else kotlin.math.sqrt(taken.minOf { (it.x - p.x) * (it.x - p.x) + (it.y - p.y) * (it.y - p.y) }.toDouble()); (if (near) (if (d in 1.0..2.3) 4.0 else 0.0) else minOf(d, 4.0)) + roll() * 3 + (if (place.paving.isNotEmpty() && p in b.paving) 2.5 else 0.0) } ?: return
                taken += best.first; placed += t.name to best.first; draw(t, best.first, best.second)
            }
            // one of each kind before a second of any, so a crowded table still has its whole mix
            // SCENARIOS-34: by a railway line lies what belongs to one. A bigger table has no more than a small one: with counts by its area V was slower to open
            val due = mix(b.setting) + if (track.isEmpty()) emptyList() else BY_THE_LINE; for (k in 0 until (due.maxOfOrNull { it.second } ?: 0)) for ((t, n) in due) if (k < n) put(t)
            val (walls, trench, open) = litter(b.setting)
            for (p in cells) {
                if (road(p) && roll() > 0.25) continue
                val by = wall(p) != null; val dug = lip(p) != null
                if (roll() > (if (by || dug) 0.3 else 0.14)) continue
                val k = (if (by) walls else if (dug) trench else open).any()
                if (k == Bit.DRAIN && (b.paving[p] == null || TableLook.broken(b, p))) continue
                val lift = 0.003 * (p.x + p.y and 1)
                flat += TableGround.Flat(k.rect, p.x + 0.35 + 0.3 * roll(), b.groundAt(p).toDouble(), p.y + 0.35 + 0.3 * roll(), if (k == Bit.GRASS) 0 else (roll() * 4).toInt(), lift, k.layer).takeIf { i -> fits(p, i) } ?: continue
            }
            for (p in cells) if (b.setting == Setting.WET_MUD && lip(p) == null && wall(p) == null && roll() < 0.02) flat += TableGround.Flat(TrenchDecor.Rect(0, 46, 48, 44), p.x + 0.5, b.groundAt(p).toDouble(), p.y + 0.5, 0).takeIf { fits(p, it) } ?: continue
            return Scatter(flat, sides, things, placed)
        }
        /** Whether a picture lies on level ground all over: not over a trench's edge, into a wall's foot or onto ground the rules name. */
        private fun fits(p: Pos, i: TableGround.Flat): Boolean {
            val w = TrenchDecor.inches(if (i.turn % 2 == 0) i.rect.w else i.rect.h) / 2; val h = TrenchDecor.inches(if (i.turn % 2 == 0) i.rect.h else i.rect.w) / 2
            for (z in kotlin.math.floor(i.z - h).toInt()..kotlin.math.floor(i.z + h).toInt()) for (x in kotlin.math.floor(i.x - w).toInt()..kotlin.math.floor(i.x + w).toInt()) Pos(x, z).let { q -> if (!free(q) || b.groundAt(q) != b.groundAt(p)) return false }
            return true
        }

        /** APP-257: the number of the thing being made, the same for all its parts ([Trim.n]). */
        private var no = 0
        private fun done(p: Pos, k: Kit) {
            fun add(parts: List<Part>, s: Surface, plain: Int, upright: Boolean = false) { if (parts.isNotEmpty()) things += WholePiece.loose(p, s, plain, false, parts, upright, no) }
            add(k.wood, Surface.PLANKS, 0x7A5A34); add(k.bark, Surface.BARK, 0x4A3D30); add(k.posts, Surface.PLANKS, 0x7A5A34, upright = true); add(k.iron, Surface.METAL, 0x4A4A3A); (place.stone?.second ?: place.ruin.wall).let { add(k.stone, it.surface, it.plain) }; add(k.bags, Surface.SANDBAGS_TOP, 0x9A8862); add(k.hay, Surface.SCRUB, 0x4B4B34); add(k.earth, place.b.surface, place.b.plain); add(k.cloth, Surface.CONCRETE, 0x6E6A62); add(k.pale, Surface.CONCRETE, 0x78756C)
            no++
        }

        private fun draw(t: Thing, p: Pos, side: Pair<Int, Int>) {
            val (dx, dy) = side; val y = b.groundAt(p).toDouble(); val against = t.at == At.WALL || t.at == At.HUNG
            // against a wall its back is there; elsewhere it lies as it fell
            val facing = if (side == 0 to 0) roll() * 6.28 else kotlin.math.atan2(dy.toDouble(), dx.toDouble()) + 1.5708
            val turn = if (against) facing else facing + (roll() - 0.5) * 0.7
            val x = p.x + 0.5 + dx * (if (against) 0.12 else 0.0); val z = p.y + 0.5 + dy * (if (against) 0.12 else 0.0)
            val k = Kit(x, y, z, turn); val r = roll()
            /** A picture flat on the wall behind, from [a0] to [a1] along it and [y0] to [y1] up; [out] of it, when it leans there instead. */
            fun hang(h: Hung, a0: Double, a1: Double, y0: Double, y1: Double, out: Double = 0.07) { val c = out - (if (b.lookAt(p.step(dx, dy)) == Look.MASONRY) 0.58 else 0.38); sides += Side(h.rect, k.px(a0, c), k.pz(a0, c), k.px(a1, c), k.pz(a1, c), y + y0, y + y1, p.step(dx, dy), Trim(Trim.Kind.THING, p, no)) }
            fun stand(h: Hung, a0: Double, a1: Double, y0: Double, y1: Double) { sides += Side(h.rect, k.px(a0, 0.0), k.pz(a0, 0.0), k.px(a1, 0.0), k.pz(a1, 0.0), y + y0, y + y1, trim = Trim(Trim.Kind.THING, p, no)) }
            val rock = (place.stone?.second ?: place.ruin.wall).plain
            with(k) { when (t) {
                Thing.SIGNPOST -> { post(wood, 0.0, 0.0, 0.09, 0.0, 1.35, 0x5A452E); beam(wood, -0.08, 0.05, 0.5, 0.09, 0.05, 0.98, listOf(1.2, 1.18), 0x8E7A58); beam(wood, 0.08, 0.05, -0.42, 0.2, 0.05, 0.7, listOf(0.9, 0.92), 0x7E6A4A) }
                Thing.GRAVES -> for (i in 0..(if (r > 0.5) 2 else 1)) { val c = -0.36 + i * 0.36; val a = 0.05 * (i % 2); beam(earth, a - 0.28, c, a + 0.26, c, 0.22, 0.0, listOf(0.03, 0.11, 0.1, 0.03), place.b.plain); cross(a - 0.32, c, 0.5 + 0.16 * roll(), i == 1 && r > 0.6) }
                Thing.SHRINE_CROSS -> { beam(stone, -0.24, 0.0, 0.24, 0.0, 0.46, 0.0, listOf(0.12, 0.1), place.ruin.wall.plain); beam(stone, -0.15, 0.0, 0.15, 0.0, 0.28, 0.1, listOf(0.26, 0.25), place.ruin.wall.plain); cross(0.0, 0.0, 1.5, true) }
                Thing.BARROW -> { beam(wood, -0.28, 0.0, 0.2, 0.0, 0.34, 0.14, listOf(0.42, 0.36), 0x6A5236); beam(wood, -0.22, 0.0, 0.14, 0.0, 0.24, 0.3, listOf(0.44, 0.4), place.b.plain); for (s in listOf(-0.15, 0.15)) beam(wood, 0.1, s, 0.6, s * 1.2, 0.05, 0.0, listOf(0.24, 0.34), 0x5A452E, 0.05); drum(iron, -0.38, 0.0, 0.13, 0.0, 0.2, 0x3A342C) }
                Thing.HANDCART -> { beam(wood, -0.42, 0.0, 0.32, 0.0, 0.46, 0.3, listOf(0.42, 0.4), 0x6A5236); for (s in listOf(-0.23, 0.23)) { beam(wood, -0.42, s, 0.32, s, 0.04, 0.3, listOf(0.62, 0.58), 0x7A6040); beam(wood, 0.3, s, 0.75, s, 0.05, 0.0, listOf(0.36, 0.08), 0x5A452E, 0.05); wheel(-0.05, 0.0, 0.26, s * 1.25) } }
                Thing.CRATES -> { crate(-0.14, 0.0, 0.42, 0.34, 0.0, 0.3, 0x7A5A34); crate(0.28, 0.08, 0.32, 0.28, 0.0, 0.26, 0x6E5638); if (r > 0.4) crate(-0.1, 0.02, 0.34, 0.26, 0.31, 0.24, 0x86683E) }
                Thing.BARRELS -> { drum(wood, -0.18, 0.0, 0.2, 0.0, 0.52, 0x6B4A2C); drum(iron, -0.18, 0.0, 0.21, 0.12, 0.17, 0x3E3A32); drum(wood, 0.24, 0.08, 0.17, 0.0, 0.44, 0x5E4630); if (r > 0.6) drum(wood, 0.04, -0.3, 0.14, 0.0, 0.3, 0x74522F) }
                Thing.CHURNS -> for (i in 0..2) { val a = -0.3 + i * 0.28; drum(iron, a, 0.05 * (i % 2), 0.11, 0.0, 0.34, 0x7E8078); drum(iron, a, 0.05 * (i % 2), 0.07, 0.34, 0.44, 0x8E9088) }
                Thing.CANS -> { drum(iron, -0.2, 0.0, 0.15, 0.0, 0.42, 0x5A5E44); beam(iron, 0.05, 0.0, 0.3, 0.02, 0.12, 0.0, listOf(0.34, 0.33), 0x565A3E); beam(iron, 0.1, 0.18, 0.34, 0.26, 0.12, 0.0, listOf(0.32, 0.32), 0x6A4632) }
                Thing.WHEEL -> { wheel(-0.05, 0.0, 0.36, -0.12); if (r > 0.6) wheel(0.32, 0.0, 0.3, -0.02) }
                Thing.LADDER -> { for (s in listOf(-0.15, 0.15)) beam(wood, s, 0.42, s, -0.26, 0.06, 0.0, listOf(0.08, 2.0), 0x7A5E3C, 0.09); for (i in 0..5) { val q = i / 6.0 + 0.1; beam(wood, -0.15, 0.42 - 0.68 * q, 0.15, 0.42 - 0.68 * q, 0.05, 0.0, listOf(0.08 + 1.92 * q, 0.08 + 1.92 * q), 0x866A46, 0.05) } }
                Thing.TOOLS -> { beam(wood, -0.2, 0.25, -0.12, -0.15, 0.05, 0.0, listOf(0.06, 1.0), 0x7A5E3C, 0.06); beam(iron, -0.24, 0.32, -0.16, 0.2, 0.18, 0.0, listOf(0.04, 0.2), 0x6A6C66, 0.05); beam(wood, 0.15, 0.2, 0.2, -0.15, 0.05, 0.0, listOf(0.05, 0.9), 0x6E5436, 0.06); beam(iron, 0.02, -0.15, 0.38, -0.12, 0.05, 0.0, listOf(0.82, 0.92, 0.8), 0x5A5C56, 0.07); drum(iron, 0.4, 0.12, 0.12, 0.0, 0.2, 0x5E6058) }
                Thing.TROUGH -> { beam(wood, -0.45, 0.0, 0.45, 0.0, 0.34, 0.0, listOf(0.3, 0.3), 0x5E4C36); beam(iron, -0.39, 0.0, 0.39, 0.0, 0.22, 0.28, listOf(0.312, 0.312), 0x2E3A3C) }
                Thing.BENCH -> { beam(wood, -0.42, 0.0, 0.42, 0.0, 0.22, 0.24, listOf(0.3, 0.29), 0x7A5E3C); for (a in listOf(-0.32, 0.32)) post(wood, a, 0.0, 0.1, 0.0, 0.25, 0x5A452E); drum(iron, 0.2, 0.0, 0.06, 0.3, 0.4, 0x7E8078) }
                Thing.STRETCHER -> { for (s in listOf(-0.16, 0.16)) beam(wood, -0.48, s, 0.48, s, 0.04, 0.0, listOf(0.13, 0.13), 0x7A5E3C, 0.05); beam(bags, -0.36, 0.0, 0.36, 0.0, 0.3, 0.05, listOf(0.1, 0.09), 0x8E876E); beam(bags, -0.34, 0.0, -0.18, 0.0, 0.22, 0.1, listOf(0.17, 0.15), 0x7A745E); beam(bags, 0.0, -0.06, 0.12, 0.06, 0.18, 0.09, listOf(0.105, 0.105), 0x6A2A22) }
                Thing.LOGS -> { for (i in 0..2) beam(bark, -0.45 + 0.05 * i, -0.2 + 0.2 * i, 0.4 + 0.08 * i, -0.2 + 0.2 * i, 0.18, 0.0, listOf(0.17, 0.18), if (i == 1) 0x54432F else 0x4A3B2C); beam(bark, -0.4, -0.1, 0.42, -0.08, 0.17, 0.17, listOf(0.34, 0.33), 0x5E4A32) }
                Thing.STUMP -> { drum(bark, 0.0, 0.0, 0.2, 0.0, 0.2 + 0.2 * r, 0x4A3B2C); drum(wood, 0.0, 0.0, 0.13, 0.2 + 0.2 * r, 0.24 + 0.2 * r, 0x8A7450); for (i in 0..3) { val q = i * 1.6 + r; beam(bark, cos(q) * 0.12, sin(q) * 0.12, cos(q) * 0.42, sin(q) * 0.42, 0.11, 0.0, listOf(0.2, 0.03), 0x3E3226) } }
                Thing.BOULDERS -> { beam(stone, -0.3, -0.05, 0.1, 0.05, 0.34, 0.0, listOf(0.2, 0.34, 0.22), place.ruin.wall.plain); beam(stone, 0.12, 0.12, 0.36, 0.2, 0.24, 0.0, listOf(0.2, 0.12), place.ruin.wall.plain); beam(stone, -0.05, -0.32, 0.14, -0.28, 0.17, 0.0, listOf(0.08, 0.14), place.ruin.wall.plain) }
                Thing.BLOCKS -> { beam(stone, -0.36, -0.08, 0.06, 0.06, 0.26, 0.0, listOf(0.24, 0.2), place.ruin.wall.plain); beam(stone, 0.05, 0.22, 0.38, 0.1, 0.24, 0.0, listOf(0.12, 0.22), place.ruin.wall.plain); beam(stone, -0.1, -0.34, 0.16, -0.3, 0.2, 0.0, listOf(0.14, 0.13), place.ruin.rubble.plain); if (r > 0.5) beam(stone, -0.24, 0.0, 0.08, 0.16, 0.2, 0.18, listOf(0.38, 0.3), place.ruin.wall.plain) }
                // what is left of the gate: a leaf still on its feet against the wall, and one the blast laid flat
                Thing.GATE -> { for (i in 0..3) beam(wood, -0.45 + 0.23 * i, 0.0, -0.24 + 0.23 * i, 0.0, 0.08, 0.0, listOf(1.75 - 0.3 * roll(), 1.75 - 0.3 * roll()), 0x5A4329); for (h in listOf(0.35, 1.15)) beam(iron, -0.47, 0.0, 0.46, 0.0, 0.11, h, listOf(h + 0.1, h + 0.1), 0x3A3632) }
                Thing.LEAF -> { for (i in 0..3) beam(wood, -0.6, -0.33 + 0.22 * i, 0.6 - 0.3 * roll(), -0.33 + 0.22 * i, 0.2, 0.0, listOf(0.07, 0.1), 0x5A4329); for (a in listOf(-0.4, 0.25)) beam(iron, a, -0.44, a + 0.02, 0.44, 0.1, 0.05, listOf(0.13, 0.13), 0x3A3632) }
                Thing.RUBBLE -> { beam(stone, -0.45, 0.0, 0.45, 0.0, 0.42, 0.0, listOf(0.06, 0.24, 0.32, 0.14, 0.04), place.ruin.rubble.plain); beam(stone, -0.2, 0.26, 0.1, 0.3, 0.18, 0.0, listOf(0.14, 0.1), place.ruin.wall.plain); beam(stone, 0.18, 0.2, 0.36, 0.3, 0.14, 0.0, listOf(0.1, 0.12), place.ruin.wall.plain) }
                Thing.HAY -> { drum(hay, 0.0, 0.0, 0.4, 0.0, 0.2, 0xA08A50); drum(hay, 0.04, -0.02, 0.26, 0.2, 0.36, 0xAC965A); beam(wood, 0.2, 0.3, 0.05, 0.0, 0.04, 0.0, listOf(0.05, 0.95), 0x7A5E3C, 0.05) }
                Thing.SHELLS -> { for (i in 0..2) beam(iron, -0.3, -0.18 + 0.17 * i, 0.3, -0.18 + 0.17 * i, 0.14, 0.0, listOf(0.14, 0.14), 0x6E6A4E); for (i in 0..1) beam(iron, -0.28, -0.1 + 0.17 * i, 0.28, -0.1 + 0.17 * i, 0.14, 0.14, listOf(0.28, 0.28), 0x7A7554); drum(iron, 0.42, 0.05, 0.07, 0.0, 0.42, 0x8E7A44) }
                Thing.CASES -> for (i in 0..6) { val q = i * 2.4; val d = 0.12 + 0.05 * i; if (i % 3 == 0) beam(iron, cos(q) * d, sin(q) * d, cos(q) * d + 0.22, sin(q) * d + 0.1, 0.08, 0.0, listOf(0.08, 0.08), 0xA88A46) else drum(iron, cos(q) * d, sin(q) * d, 0.05, 0.0, 0.24, 0xA08040) }
                Thing.PICKETS -> { for (i in 0..2) post(iron, -0.4 + 0.4 * i, 0.12 * (i % 2), 0.05, 0.0, 0.55 + 0.2 * roll(), 0x54443A); sides += Side(TrenchDecor.Rect(0, 0, 44, 30), px(-0.45, 0.02), pz(-0.45, 0.02), px(0.5, 0.1), pz(0.5, 0.1), y, y + 0.55, trim = Trim(Trim.Kind.THING, p, no)) }
                Thing.SPOOL -> { drum(wood, 0.0, 0.0, 0.32, 0.0, 0.05, 0x6A5236); drum(iron, 0.0, 0.0, 0.2, 0.05, 0.32, 0x4A3E36); drum(wood, 0.0, 0.0, 0.32, 0.32, 0.37, 0x7A6040) }
                Thing.TRACKS -> for (i in 0..5) { val h = 0.07 + 0.03 * (i % 2); beam(iron, -0.48 + i * 0.165, 0.06 * sin(i * 0.9), -0.35 + i * 0.165, 0.06 * sin(i * 0.9 + 0.5), 0.36, 0.0, listOf(h, h), 0x3E3A34) }
                Thing.GIRDER -> { beam(iron, -0.5, -0.1, 0.45, 0.15, 0.1, 0.0, listOf(0.1, 0.16, 0.42), 0x5E4030, 0.1); beam(iron, -0.2, 0.3, 0.35, 0.05, 0.08, 0.0, listOf(0.08, 0.12), 0x4A3A30, 0.08); beam(iron, -0.4, 0.1, -0.05, 0.28, 0.3, 0.0, listOf(0.05, 0.12), 0x6A4632, 0.04) }
                Thing.RIFLES -> { for (i in 0..2) { val q = i * 2.09; beam(wood, cos(q) * 0.22, sin(q) * 0.22, cos(q) * 0.02, sin(q) * 0.02, 0.05, 0.0, listOf(0.12, 0.95), 0x5A4228, 0.07) }; drum(iron, 0.34, 0.1, 0.12, 0.0, 0.1, 0x59604C) }
                Thing.BUCKETS -> { drum(iron, 0.0, 0.0, 0.12, 0.0, 0.22, 0x6E706A); drum(iron, 0.28, 0.1, 0.1, 0.0, 0.18, 0x5E564C); beam(bags, -0.38, 0.0, -0.14, 0.05, 0.2, 0.0, listOf(0.14, 0.16), 0x7A7056) }
                Thing.PLANKS -> { beam(wood, -0.48, -0.14, 0.44, -0.05, 0.17, 0.0, listOf(0.05, 0.05), 0x7A5E3C); beam(wood, -0.4, 0.1, 0.48, 0.04, 0.16, 0.0, listOf(0.05, 0.1), 0x6A5034); beam(wood, -0.3, -0.3, 0.2, 0.32, 0.14, 0.05, listOf(0.1, 0.09), 0x86683E) }
                Thing.STAKES -> for (i in 0..3) { val a = -0.42 + 0.28 * i; beam(wood, a, 0.06 * (i % 2), a + 0.05, -0.1, 0.08, 0.0, listOf(0.3 + 0.2 * roll(), 0.5 + 0.2 * roll()), 0x5A452E) }
                Thing.FENCE -> { post(wood, -0.42, 0.0, 0.1, 0.0, 0.72, 0x5E4A32); post(wood, 0.4, 0.02, 0.1, 0.0, 0.5 + 0.2 * r, 0x54432F); beam(wood, -0.48, 0.07, 0.48, 0.07, 0.05, 0.0, listOf(0.58, 0.34 + 0.2 * r), 0x7A6040, 0.1); if (r > 0.4) beam(wood, -0.48, 0.07, 0.2, 0.09, 0.05, 0.0, listOf(0.3, 0.06), 0x6A5236, 0.09) }
                Thing.LANTERN -> { post(wood, 0.0, 0.0, 0.08, 0.0, 1.25, 0x4E3B27); beam(wood, 0.0, 0.0, 0.26, 0.0, 0.05, 0.0, listOf(1.2, 1.2), 0x4E3B27, 0.06); beam(iron, 0.19, 0.0, 0.31, 0.0, 0.11, 0.9, listOf(1.08, 1.08), 0xD9A044); beam(iron, 0.17, 0.0, 0.33, 0.0, 0.14, 1.06, listOf(1.12, 1.12), 0x3A3632) }
                // ---------- SCENARIOS-33 ----------
                Thing.FINGERPOST -> { post(wood, 0.0, 0.0, 0.1, 0.0, 1.85, 0x4E3B27); for (i in 0..5) { val q = i * 2.2 + r; val h = 1.72 - 0.19 * i; beam(wood, 0.03 * cos(q), 0.03 * sin(q), 0.58 * cos(q), 0.58 * sin(q), 0.05, 0.0, listOf(h, h - 0.02 * i), if (i % 2 == 0) 0xA2957A else 0x7E6A4A, 0.14) } }
                Thing.MILESTONE -> { beam(stone, -0.15, 0.0, 0.15, 0.0, 0.18, 0.0, listOf(0.4, 0.52, 0.4), rock); beam(earth, -0.26, 0.06, 0.24, 0.04, 0.32, 0.0, listOf(0.02, 0.07, 0.03), place.b.plain) }
                // what is left of a cart: its axle and one wheel, the shafts pointing at nothing
                Thing.SHAFTS -> { beam(wood, -0.38, 0.0, 0.38, 0.05, 0.1, 0.0, listOf(0.3, 0.12), 0x5A452E, 0.1); wheel(0.0, 0.0, 0.3, -0.4); for (s in listOf(-0.2, 0.18)) beam(wood, s, 0.0, s + 0.1, 0.62, 0.06, 0.0, listOf(0.24, 0.07), 0x6A5236, 0.06); drum(iron, 0.42, 0.1, 0.09, 0.0, 0.1, 0x3E3A34) }
                Thing.BUNDLES -> { beam(bags, -0.32, 0.0, 0.0, 0.05, 0.28, 0.0, listOf(0.1, 0.19, 0.21, 0.18, 0.09), 0x84705E); beam(bags, 0.05, 0.16, 0.32, 0.1, 0.24, 0.0, listOf(0.08, 0.15, 0.16, 0.08), 0x76765E); beam(cloth, -0.18, 0.02, -0.14, 0.03, 0.3, 0.0, listOf(0.22, 0.22), 0x3A3430); if (r > 0.4) crate(0.1, -0.2, 0.34, 0.14, 0.0, 0.24, 0x5E3E2A) }
                Thing.URN -> { val q = if (r > 0.75) 0.5 else 1.0; drum(stone, 0.0, 0.0, 0.19, 0.0, 0.1, rock); drum(stone, 0.0, 0.0, 0.09, 0.1, 0.2, rock); drum(stone, 0.0, 0.0, 0.2, 0.2, 0.2 + 0.26 * q, rock); if (q == 1.0) { drum(stone, 0.0, 0.0, 0.24, 0.46, 0.52, 0xA39A84); drum(hay, 0.0, 0.0, 0.17, 0.52, 0.64, 0x46522E) } else { beam(stone, 0.22, 0.1, 0.44, 0.2, 0.14, 0.0, listOf(0.1, 0.05), rock); beam(earth, -0.4, 0.16, -0.1, 0.24, 0.24, 0.0, listOf(0.02, 0.09, 0.02), 0x4A3E2C) } }
                // an angel off its plinth: the body on its side, a wing, the head rolled away
                Thing.STATUARY -> { val m = 0xB0A890; beam(stone, -0.46, -0.05, 0.12, 0.05, 0.25, 0.0, listOf(0.16, 0.27, 0.24), m); beam(stone, -0.2, 0.16, 0.2, 0.34, 0.07, 0.0, listOf(0.3, 0.2, 0.06), m); drum(stone, 0.34, -0.08, 0.1, 0.0, 0.13, m); beam(stone, 0.2, -0.3, 0.44, -0.26, 0.08, 0.0, listOf(0.08, 0.07), m) }
                Thing.CHAIRS -> { chair(-0.24, 0.05, 1.0, 0x8A8E84); if (r > 0.45) chair(0.26, -0.05, -1.0, 0x8A8E84) else fallen(0.26, 0.05, 0x8A8E84) }
                Thing.CAFE -> { drum(iron, 0.0, 0.0, 0.05, 0.0, 0.42, 0x3A3A36); drum(iron, 0.0, 0.0, 0.15, 0.0, 0.04, 0x3A3A36); drum(wood, 0.0, 0.0, 0.23, 0.42, 0.46, 0x86683E); drum(iron, 0.08, 0.05, 0.035, 0.46, 0.56, 0x4A6A4A); chair(-0.36, 0.0, 1.0, 0x6A4A32); if (r > 0.5) chair(0.36, 0.05, -1.0, 0x6A4A32) else fallen(0.36, 0.12, 0x6A4A32) }
                Thing.FRAMES -> { hang(Hung.FRAME, -0.44, 0.1, 0.0, 0.42, 0.12); hang(Hung.FRAME, -0.08, 0.36, 0.0, 0.36, 0.2); beam(wood, -0.34, 0.06, 0.12, 0.06, 0.22, 0.0, listOf(0.26, 0.26), 0x7A5A34); beam(wood, -0.28, 0.04, 0.06, 0.04, 0.03, 0.0, listOf(0.44, 0.44), 0x9A7E42); beam(cloth, -0.24, 0.1, 0.08, 0.1, 0.03, 0.0, listOf(0.38, 0.38), 0x8E8266) }
                Thing.BOOKS -> for (i in 0..7) { val n = i / 4; val a = -0.2 + 0.36 * n + 0.03 * (i % 3); beam(cloth, a - 0.13, 0.02 * (i % 2), a + 0.13, 0.02 * ((i + 1) % 2), 0.19, 0.07 * (i % 4), listOf(0.07 * (i % 4) + 0.06, 0.07 * (i % 4) + 0.06), listOf(0x6A3A30, 0x3E5048, 0x7A6A42, 0x3A3E52, 0x5A4030)[i % 5]) }
                Thing.TRELLIS -> hang(Hung.TRELLIS, -0.4, 0.4, 0.0, 1.45)
                Thing.BASKETS -> for (i in 0..(if (r > 0.5) 2 else 1)) { val a = -0.26 + 0.27 * i; val c = 0.13 * (i % 2); drum(wood, a, c, 0.15, 0.0, 0.17, 0x9A7E4C); drum(hay, a, c, 0.12, 0.17, 0.2, listOf(0x8E4434, 0x7E8240, 0xA08050)[(i + (r * 9).toInt()) % 3]) }
                Thing.SHOPSIGN -> hang(if (r > 0.5) Hung.SHOP_A else Hung.SHOP_B, -0.5, 0.5, 2.22, 2.56, 0.06)
                Thing.POSTERS -> { hang(if (r > 0.5) Hung.BILL_A else Hung.BILL_B, -0.4, 0.04, 0.95, 1.55); if (r > 0.25) hang(if (r > 0.6) Hung.BILL_B else Hung.BILL_A, 0.1, 0.5, 0.8 + 0.2 * r, 1.35 + 0.2 * r) }
                Thing.LAMP -> { drum(iron, 0.0, 0.0, 0.1, 0.0, 0.22, 0x33362F); post(iron, 0.0, 0.0, 0.06, 0.2, 2.55, 0x33362F); beam(iron, -0.16, 0.0, 0.16, 0.0, 0.03, 2.2, listOf(2.24, 2.24), 0x33362F); beam(iron, -0.09, 0.0, 0.09, 0.0, 0.18, 2.55, listOf(2.82, 2.82), if (r > 0.6) 0x4A4E48 else 0xB08A48); beam(iron, -0.12, 0.0, 0.12, 0.0, 0.24, 2.82, listOf(2.86, 2.92, 2.86), 0x2A2C28) }
                Thing.BELL -> { drum(iron, 0.0, 0.0, 0.36, 0.0, 0.1, 0x8A6430); drum(iron, 0.0, 0.0, 0.29, 0.1, 0.34, 0x966E36); drum(iron, 0.0, 0.0, 0.2, 0.34, 0.46, 0x9C763C); beam(wood, -0.5, -0.36, 0.36, -0.42, 0.16, 0.0, listOf(0.16, 0.14), 0x4E3B27); for (i in 0..2) beam(stone, 0.3 + 0.08 * i, -0.1 + 0.2 * i, 0.5, 0.0 + 0.2 * i, 0.14, 0.0, listOf(0.12, 0.05), rock) }
                Thing.CASEROWS -> { for (i in 0..4) for (j in 0..1) drum(iron, -0.32 + 0.16 * i, -0.09 + 0.18 * j, 0.06, 0.0, 0.34, if ((i + j) % 4 == 3) 0x7A6236 else 0xA08444); beam(wood, -0.44, -0.22, 0.44, -0.22, 0.05, 0.0, listOf(0.14, 0.14), 0x6A5236); beam(wood, -0.44, 0.22, 0.44, 0.22, 0.05, 0.0, listOf(0.14, 0.14), 0x6A5236) }
                Thing.GEARS -> { val m = 0x5E5A52; drum(iron, -0.1, 0.0, 0.3, 0.0, 0.1, m); drum(iron, -0.1, 0.0, 0.1, 0.1, 0.24, 0x46423C); for (i in 0..9) { val q = i * 0.628; beam(iron, -0.1 + 0.28 * cos(q), 0.28 * sin(q), -0.1 + 0.38 * cos(q), 0.38 * sin(q), 0.09, 0.0, listOf(0.09, 0.09), m) }; drum(iron, 0.36, 0.24, 0.14, 0.0, 0.08, 0x6E5A46); drum(iron, 0.36, 0.24, 0.05, 0.08, 0.17, 0x46423C) }
                Thing.PIPES -> { for (i in 0..2) beam(iron, -0.5, 0.18 - 0.16 * i, 0.46 - 0.05 * i, 0.18 - 0.16 * i, 0.14, 0.0, listOf(0.14, 0.14), if (i == 1) 0x6A4632 else 0x54524A); for (i in 0..1) beam(iron, -0.46, 0.1 - 0.16 * i, 0.4, 0.1 - 0.16 * i, 0.14, 0.14, listOf(0.28, 0.28), if (i == 1) 0x5E5A50 else 0x74503A); beam(iron, 0.3, -0.18, 0.36, -0.18, 0.16, 0.0, listOf(0.7, 0.7), 0x54524A) }
                Thing.CHAINS -> { drum(iron, 0.0, 0.0, 0.24, 0.0, 0.06, 0x46423C); drum(iron, 0.02, 0.0, 0.17, 0.06, 0.13, 0x57514A); beam(iron, 0.18, 0.05, 0.46, 0.12, 0.07, 0.0, listOf(0.06, 0.05), 0x3E3A34); beam(iron, 0.44, 0.1, 0.5, -0.08, 0.08, 0.0, listOf(0.1, 0.16), 0x6A5A48) }
                Thing.SACKS -> { for (i in 0..2) beam(bags, -0.42 + 0.28 * i, 0.02 * i, -0.16 + 0.28 * i, 0.04, 0.32, 0.0, listOf(0.13, 0.18, 0.13), if (i == 1) 0x8A7C5C else 0x988A68); for (i in 0..1) beam(bags, -0.3 + 0.3 * i, -0.02, -0.04 + 0.3 * i, 0.02, 0.28, 0.16, listOf(0.28, 0.34, 0.28), 0x928462) }
                Thing.TIMEBOARD -> { hang(Hung.TIMEBOARD, -0.36, 0.14, 0.75, 1.5, 0.05); hang(Hung.CLOCK, 0.2, 0.56, 1.2, 1.56, 0.05) }
                Thing.TRUNKS -> { chest(-0.18, 0.0, 0.46, 0.3, 0.0, 0.26, 0x5A3E2A); chest(0.26, 0.08, 0.3, 0.2, 0.0, 0.2, 0x4A4E44); if (r > 0.35) chest(-0.14, 0.0, 0.34, 0.22, 0.26, 0.15, 0x74563A); if (r > 0.6) drum(cloth, 0.26, 0.06, 0.1, 0.2, 0.3, 0x8A7E86) }
                Thing.TROLLEY -> { beam(wood, -0.46, 0.0, 0.4, 0.0, 0.42, 0.14, listOf(0.2, 0.2), 0x6A5236); for (a in listOf(-0.3, 0.26)) for (s in listOf(-0.2, 0.2)) drum(iron, a, s, 0.08, 0.0, 0.12, 0x3A3632); for (s in listOf(-0.18, 0.18)) post(iron, -0.44, s, 0.04, 0.2, 0.72, 0x3E423C); beam(iron, -0.44, -0.2, -0.44, 0.2, 0.04, 0.66, listOf(0.7, 0.7), 0x3E423C); chest(-0.12, 0.02, 0.42, 0.3, 0.2, 0.22, 0x5A3E2A); if (r > 0.4) chest(0.24, -0.04, 0.22, 0.28, 0.2, 0.16, 0x6E5A46) }
                Thing.CLOCK -> { drum(iron, 0.0, 0.0, 0.1, 0.0, 0.2, 0x3A443C); post(iron, 0.0, 0.0, 0.07, 0.2, 2.1, 0x3A443C); stand(Hung.CLOCK, -0.27, 0.27, 2.06, 2.6); beam(iron, -0.14, 0.0, 0.14, 0.0, 0.08, 2.58, listOf(2.62, 2.7, 2.62), 0x3A443C) }
                Thing.NAMEBOARD -> { for (a in listOf(-0.46, 0.46)) post(wood, a, 0.0, 0.08, 0.0, 1.5, 0x5A452E); stand(Hung.NAMEBOARD, -0.62, 0.62, 1.05, 1.38) }
                Thing.LEVERS -> { beam(iron, -0.42, 0.0, 0.42, 0.0, 0.3, 0.0, listOf(0.12, 0.12), 0x3A3E38); for (i in 0..5) { val a = -0.34 + 0.136 * i; val s = if (i == 2 || i == 5) 0.12 else -0.1; beam(iron, a, -s * 0.4, a, s, 0.04, 0.0, listOf(0.14, 0.66), listOf(0x8A3E30, 0x3E5A6A, 0x8A7A3A)[i % 3], 0.1); drum(iron, a, s, 0.03, 0.62, 0.74, 0x8E8A7E) } }
                Thing.SLEEPERS -> { for (i in 0..2) beam(bark, -0.5, -0.24 + 0.24 * i, 0.5, -0.24 + 0.24 * i, 0.18, 0.0, listOf(0.13, 0.13), 0x463626); for (i in 0..2) beam(bark, -0.36 + 0.34 * i, -0.42, -0.34 + 0.34 * i, 0.42, 0.18, 0.13, listOf(0.26, 0.26), 0x54432F); for (i in 0..1) beam(bark, -0.48, -0.16 + 0.26 * i, 0.48, -0.1 + 0.26 * i, 0.18, 0.26, listOf(0.39, 0.39), 0x4C3C2A) }
                Thing.ROPE -> { drum(bags, 0.0, 0.0, 0.29, 0.0, 0.07, 0x8E7A50); drum(bags, 0.02, 0.0, 0.24, 0.07, 0.15, 0x9C875A); drum(bags, 0.0, 0.02, 0.18, 0.15, 0.22, 0xA68F60); beam(bags, 0.24, 0.1, 0.5, 0.3, 0.06, 0.0, listOf(0.05, 0.05), 0x9C875A) }
                Thing.BOLLARD -> { drum(iron, 0.0, 0.0, 0.18, 0.0, 0.06, 0x3E3A34); drum(iron, 0.0, 0.0, 0.12, 0.06, 0.32, 0x4A443C); drum(iron, 0.0, 0.0, 0.17, 0.32, 0.4, 0x57504A); if (r > 0.4) drum(bags, 0.0, 0.0, 0.16, 0.1, 0.18, 0x9C875A) }
                Thing.NETS -> { hang(Hung.HANGNET, -0.5, 0.5, 0.9, 1.5, 0.06); if (free(p)) { drum(bags, -0.1, 0.0, 0.24, 0.0, 0.08, 0x6E6448); for (i in 0..2) drum(wood, -0.24 + 0.14 * i, 0.08 * (i % 2), 0.05, 0.1, 0.13, 0x9A6A3C) } }
                Thing.BUOY -> hang(Hung.BUOY, -0.26, 0.26, 1.0, 1.52, 0.06)
                Thing.ANCHOR -> { val m = 0x4A4038; beam(iron, -0.5, 0.0, 0.42, 0.0, 0.09, 0.0, listOf(0.14, 0.1), m); beam(wood, -0.38, -0.32, -0.36, 0.32, 0.1, 0.0, listOf(0.1, 0.22), 0x54432F); for (s in listOf(-1.0, 1.0)) { beam(iron, 0.42, 0.0, 0.22, s * 0.36, 0.09, 0.0, listOf(0.1, 0.14), m); beam(iron, 0.28, s * 0.3, 0.1, s * 0.42, 0.18, 0.0, listOf(0.1, 0.05), m) }; drum(iron, -0.56, 0.0, 0.07, 0.0, 0.1, m) }
            } }
            done(p, k)
        }

        /**
         * What the men of a fort left on it: a gun off its carriage on a bastion, a torn flag on the highest, their colours down its walls. On the tops everything lies in the
         * corners, two inches and more from the marker, thin or lower than any cover.
         */
        private fun garrison() {
            if (b.setting != Setting.STONE_DUST) return
            val works = b.features.filter { it.dress == Dress.STONEWORK && it.isObjective && it.objectiveMarker != null }; val highest = works.maxByOrNull { f -> f.cells.maxOf { b.groundAt(it.flat) } } ?: return
            for ((i, f) in works.withIndex()) {
                val m = f.objectiveMarker!!.flat; val cells = f.cells.filter { it.up == 0 }.map { it.flat }.toSet(); val high = cells.maxOf { b.groundAt(it) }
                fun open(p: Pos) = p in cells && b.groundAt(p) == high && b.obstacleAt(p) == 0 && p !in b.ladders && maxOf(kotlin.math.abs(p.x - m.x), kotlin.math.abs(p.y - m.y)) >= 2 && TableLook.SIDES.none { (dx, dy) -> p.step(dx, dy).let { b.inBounds(it) && it in b.ladders } }
                val spots = cells.filter { open(it) }.sortedBy { TableLook.hash(it.x, it.y, 240) }; if (spots.isEmpty()) continue
                for (p in spots) if (roll() < 0.5) flat += TableGround.Flat(listOf(Bit.STONES, Bit.CRACK, Bit.CASES, Bit.GRASS, Bit.PAPERS).any().rect, p.x + 0.5, high.toDouble(), p.y + 0.5, 0)
                if (f === highest) { flag(spots.first(), high.toDouble()); colours(cells, high); spots.getOrNull(1)?.let { draw(Thing.CASES, it, 0 to 0) }; continue }
                // each bastion its own: a gun with its muzzle over the wall, a cable drum, another gun, the wounded and their stores
                val post = spots.firstNotNullOfOrNull { p -> TableLook.SIDES.firstOrNull { (dx, dy) -> p.step(dx, dy) !in cells }?.let { p to it } }
                if (i % 2 == 0 && post != null) { gun(post.first, post.second, high.toDouble()); spots.firstOrNull { it != post.first }?.let { draw(Thing.CASES, it, 0 to 0) } }
                else { draw(if (i % 4 == 1) Thing.SPOOL else Thing.STRETCHER, spots.first(), 0 to 0); spots.getOrNull(1)?.let { draw(if (i % 4 == 1) Thing.SHELLS else Thing.BUCKETS, it, 0 to 0) } }
            }
        }
        private fun gun(p: Pos, to: Pair<Int, Int>, y: Double) {
            val k = Kit(p.x + 0.5, y, p.y + 0.5, kotlin.math.atan2(to.second.toDouble(), to.first.toDouble()) + 0.12)
            with(k) { beam(iron, -0.42, 0.0, 0.0, 0.0, 0.3, 0.1, listOf(0.44, 0.42), 0x4A4E48); beam(iron, 0.0, 0.0, 0.95, 0.0, 0.18, 0.14, listOf(0.36, 0.34), 0x565A52); beam(iron, 0.9, 0.0, 1.04, 0.0, 0.25, 0.1, listOf(0.4, 0.4), 0x42463F)
                for (s in listOf(-0.22, 0.22)) beam(wood, -0.46, s, 0.3, s, 0.09, 0.0, listOf(0.12, 0.3), 0x5A4329); drum(wood, -0.2, 0.36, 0.13, 0.0, 0.08, 0x4A3A28); drum(iron, -0.2, 0.36, 0.05, 0.08, 0.12, 0x3A3632) }
            done(p, k)
        }
        private fun flag(p: Pos, y: Double) {
            val k = Kit(p.x + 0.5, y, p.y + 0.5, 0.5); with(k) { post(wood, 0.0, 0.0, 0.08, 0.0, 3.4, 0x5E4A32); for (i in 0..3) { val a = 0.04 + 0.27 * i; val sag = 0.06 * i; val torn = listOf(0.0, 0.08, 0.2, 0.5)[i]; beam(cloth, a, 0.04 * (i % 2), a + 0.27, 0.04 * ((i + 1) % 2), 0.03, 2.35 - sag + torn, listOf(3.3 - sag, 3.24 - sag), if (i == 0) 0x3A2C26 else 0x6E2A22) } }
            done(p, k)
        }
        /** Two long cloths down the walls of [cells], hung from its lip, their ends torn. */
        private fun colours(cells: Set<Pos>, high: Int) {
            val walls = cells.flatMap { p -> TableLook.SIDES.map { p to it } }.filter { (p, s) -> val q = p.step(s.first, s.second); q !in cells && b.inBounds(q) && b.groundAt(q) + 4 <= high && free(q) && clear(q) && p !in b.ladders && q !in b.ladders }
            val picked = walls.sortedBy { (p, s) -> TableLook.hash(p.x * 3 + s.first, p.y * 3 + s.second, 241) }.distinctBy { it.second }.take(3)
            for ((p, s) in picked) {
                val (dx, dy) = s; val k = Kit(p.x + 0.5 + dx * 0.55, 0.0, p.y + 0.5 + dy * 0.55, if (dx != 0) 1.5708 else 0.0)
                for (i in 0..2) { val a = -0.36 + 0.24 * i; k.beam(k.cloth, a, 0.0, a + 0.24, 0.0, 0.03, high - 2.3 - 0.7 * TableLook.hash(p.x + i, p.y, 242), listOf(high - 0.06, high - 0.06), if (i == 1) 0x3A2C26 else 0x6E2A22) }
                k.beam(k.wood, -0.42, 0.0, 0.42, 0.0, 0.07, high - 0.1, listOf(high.toDouble(), high.toDouble()), 0x5A4329); done(p.step(dx, dy), k)
            }
        }

        /** Barbed wire stands over the ground it makes Dangerous: iron pickets in rows and the coils between them. */
        private fun wire() {
            for (f in b.features) if (f.kind == FeatureKind.BARBED_WIRE) {
                val ns = f.h > f.w; val long = if (ns) f.h else f.w; val wide = if (ns) f.w else f.h; val y = b.groundAt(f.cells.first()).toDouble()
                for (row in 0 until wide * 2) { val c = (row + 0.5) / 2; val kit = Kit(f.x.toDouble(), y, f.y.toDouble(), 0.0)
                    fun x(a: Double, o: Double) = if (ns) f.x + o else f.x + a
                    fun z(a: Double, o: Double) = if (ns) f.y + a else f.y + o
                    for (i in 0 until long) {
                        val bend0 = 0.1 * sin(i * 1.7 + row); val bend1 = 0.1 * sin((i + 1) * 1.7 + row); val h = 0.5 + 0.12 * sin(i * 2.3 + row * 1.1)
                        sides += Side(TrenchDecor.Rect((i * 44 + row * 23) % 80, 0, 44, 30), x(i.toDouble(), c + bend0), z(i.toDouble(), c + bend0), x(i + 1.0, c + bend1), z(i + 1.0, c + bend1), y, y + h, trim = Trim(Trim.Kind.THING, f.cells.first(), no))
                        if ((i + row) % 2 == 0) { val a = i + 0.5; val px = x(a, c) - f.x; val pz = z(a, c) - f.y; kit.post(kit.iron, px, pz, 0.05, 0.0, 0.62 + 0.14 * roll(), 0x4E4038) }
                    }
                    done(f.cells.first(), kit) }
            }
        }

        /** The earth thrown up round shell holes: clods along their edge, so torn ground reads as torn ground from the side too. */
        private fun holes() {
            for (f in b.features) if (f.kind == FeatureKind.CRATER_FIELD && f.dress == null) for (p in f.cells) if (p.up == 0 && b.at(p) == Terrain.DIFFICULT) for ((dx, dy) in TableLook.SIDES) {
                val q = p.step(dx, dy); if (q.x in bare || !free(q) || b.groundAt(q) != b.groundAt(p) || roll() < 0.12) continue
                val k = Kit(p.x + 0.5 + dx * 0.5, b.groundAt(p).toDouble(), p.y + 0.5 + dy * 0.5, if (dx != 0) 1.5708 else 0.0); val h = 0.12 + 0.14 * roll()
                k.beam(k.earth, -0.5 + 0.1 * roll(), 0.06 * roll(), 0.5 - 0.1 * roll(), -0.06 * roll(), 0.3 + 0.16 * roll(), 0.0, listOf(0.02, h, h * (0.5 + 0.6 * roll()), 0.03), place.a.plain); done(q, k)
            }
        }

        /** SCENARIOS-33: the edges men laid: a town's kerb round its square, broken in places; the pale edge of a platform; the iron along a quay. All of it an inch's tenth high or less. */
        private fun edging() {
            if (b.setting != Setting.TOWN && b.setting != Setting.RAILYARD && b.setting != Setting.QUAYSIDE) return
            for (y in 0 until b.height) for (x in 0 until b.width) { val p = Pos(x, y); if (!free(p) || !clear(p) || b.isRim(p)) continue
                for ((dx, dy) in TableLook.SIDES) { val q = p.step(dx, dy); if (!b.inBounds(q)) continue
                    val (iron, rgb, high) = when (b.setting) {
                        Setting.TOWN -> if (b.paving[p]?.surface == Pavement.COBBLES && b.paving[q]?.surface == Pavement.FLAGSTONES && b.groundAt(q) == b.groundAt(p) && b.obstacleAt(q) == 0 && !TableLook.broken(b, q)) Triple(false, 0xA69C88, 0.09) else null
                        Setting.RAILYARD -> if (b.featureAt(p)?.dress == Dress.STONEWORK && b.groundAt(p) >= b.groundAt(q) + 2) Triple(false, 0xB8AE98, 0.035) else null
                        else -> if (b.at(q) == Terrain.TRENCH && b.featureAt(q)?.dress == Dress.CANAL && b.groundAt(q) < b.groundAt(p)) Triple(true, 0x5A4A3E, 0.05) else null
                    } ?: continue
                    if (roll() < 0.14) continue
                    val k = Kit(x + 0.5 + dx * 0.42, b.groundAt(p).toDouble(), y + 0.5 + dy * 0.42, if (dx != 0) 1.5708 else 0.0); val gone = if (roll() < 0.2) 0.35 * roll() else 0.0
                    k.beam(if (iron) k.iron else k.pale, -0.49 + gone, 0.0, 0.49, 0.0, 0.15, 0.0, listOf(high, high), rgb); done(p, k) } }
        }

        /** Telephone poles along a road, one here and there leaning, the wire sagging from one to the next. */
        private fun poles() {
            if (b.setting != Setting.FARMYARD && b.setting != Setting.FOREST && b.setting != Setting.CLAY && b.setting != Setting.COUNTRY && b.setting != Setting.RAILYARD) return
            val lane = b.paving.filter { it.value.surface == Pavement.ROAD || it.value.surface == Pavement.RAILS }.keys; if (lane.isEmpty()) return
            val turned = b.paving.getValue(lane.first()).turned
            val edge = lane.filter { !road(if (turned) it.step(-1, 0) else it.step(0, -1)) }.map { if (turned) it.step(-1, 0) else it.step(0, -1) }.filter { free(it) && clear(it) }.sortedBy { if (turned) it.y else it.x }
            var from: Triple<Double, Double, Double>? = null; var at = -9
            for (p in edge) {
                val here = if (turned) p.y else p.x; if (here - at < 7) continue
                val y = b.groundAt(p).toDouble(); val x = p.x + 0.5; val z = p.y + 0.35; val kit = Kit(x, y, z, if (turned) 0.0 else 1.5708); val high = 3.1 + 0.3 * roll()
                kit.post(kit.wood, 0.0, 0.0, 0.13, 0.0, high, 0x54432F); kit.beam(kit.wood, -0.42, 0.0, 0.42, 0.0, 0.07, 0.0, listOf(high - 0.25, high - 0.22), 0x5E4A32, 0.1)
                for (a in listOf(-0.36, 0.36)) kit.drum(kit.stone, a, 0.0, 0.04, high - 0.24, high - 0.12, 0xB8B4A0)
                val end = Triple(x, y + high - 0.16, z)
                from?.let { (fx, fy, fz) -> if (here - at < 16) { val n = 6; kit.iron += Slab(fx, fz, end.first, end.third, 0.014, 0.0, List(n + 1) { i -> val t = i / n.toDouble(); fy + (end.second - fy) * t - 0.4 * 4 * t * (1 - t) }, 0x23201C, 0.016) } }
                done(p, kit); from = end; at = here
            }
        }
    }
}
