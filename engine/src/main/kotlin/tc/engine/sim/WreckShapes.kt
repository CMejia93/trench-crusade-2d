package tc.engine.sim

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import tc.engine.sim.ObstacleShapes.Maker

/**
 * APP-299 (Christian, 2027-01-02): the shapes of the kinds of wrecks, guns, wagons and machines, told apart by [Dress]. Their parts block sight as they are drawn and stay in the cells of their piece;
 * what is added in a [Maker.trim] is drawn only: small fittings, and what lies about a wreck on the ground beside it, which gives no Cover.
 *
 * The tones, in the order `WholePiece` lists their colours: steel, rust, rubber and tracks, black, pale metal, wood, brass, canvas, green paint, embers, brick.
 */
internal object WreckShapes {
    private const val STEEL = 0
    private const val RUST = 1
    private const val TRACK = 2
    private const val BLACK = 3
    private const val PALE = 4
    private const val WOOD = 5
    private const val BRASS = 6
    private const val CANVAS = 7
    private const val GREEN = 8
    private const val EMBER = 9
    private const val BRICK = 10
    private val BOTH = listOf(-1.0, 1.0)

    // ---------- small things, for cargo and for what lies about

    /** A box about ([a], [c]) standing on [h], [l] along, [w] across and [t] high, under a lid in another colour. */
    private fun Maker.crate(a: Double, c: Double, h: Double, l: Double, w: Double, t: Double, n: Int, lid: Int) {
        box(a - l / 2, a + l / 2, h, h + t - 0.05, c - w / 2, c + w / 2, n); box(a - l / 2 - 0.015, a + l / 2 + 0.015, h + t - 0.05, h + t, c - w / 2 - 0.015, c + w / 2 + 0.015, lid)
    }
    /** An upright barrel with two hoops. */
    private fun Maker.keg(a: Double, c: Double, h: Double, r: Double, t: Double, n: Int, hoop: Int) {
        rod(a, h, c, a, h + t, c, r, r, n, 10)
        for (k in listOf(0.2, 0.7)) rod(a, h + t * k, c, a, h + t * k + 0.05, c, r + 0.015, r + 0.015, hoop, 10)
    }
    /** An artillery round standing on [h]: its case and its shell. */
    private fun Maker.round(a: Double, c: Double, h: Double, r: Double, t: Double, case: Int, shell: Int) {
        rod(a, h, c, a, h + t * 0.6, c, r, r, case, 8, bare = true); rod(a, h + t * 0.6, c, a, h + t, c, r * 0.9, r * 0.25, shell, 8, bare = true)
    }
    /** One lying on [h], its tip [l] away at the angle [way]. */
    private fun Maker.lying(a: Double, c: Double, h: Double, r: Double, l: Double, way: Double, case: Int, shell: Int) {
        val u = cos(way); val v = sin(way); val y = h + r
        rod(a, y, c, a + u * l * 0.6, y, c + v * l * 0.6, r, r, case, 8); rod(a + u * l * 0.6, y, c + v * l * 0.6, a + u * l, y, c + v * l, r * 0.9, r * 0.25, shell, 8, bare = true)
    }
    /** A bar or a tool's shaft on the ground. */
    private fun Maker.stick(a0: Double, c0: Double, a1: Double, c1: Double, h: Double, r: Double, n: Int, sides: Int = 4) = rod(a0, h + r, c0, a1, h + r, c1, r, r, n, sides, PI / 4)
    /** A spade lying at ([a], [c]), pointing along [way]. */
    private fun Maker.spade(a: Double, c: Double, h: Double, way: Double, shaft: Int, iron: Int) {
        val u = cos(way); val v = sin(way); stick(a, c, a + u * 0.5, c + v * 0.5, h, 0.02, shaft)
        beam(a + u * 0.5, c + v * 0.5, a + u * 0.7, c + v * 0.7, 0.16, h, listOf(0.03 + h, 0.03 + h), iron)
    }
    /** A length of track on the ground, [n] links from ([a], [c]) along [way], bending by [bend] a link. */
    private fun Maker.links(a: Double, c: Double, way: Double, bend: Double, n: Int, wide: Double) {
        var x = a; var z = c; var t = way
        repeat(n) { i -> val u = cos(t) * 0.17; val v = sin(t) * 0.17; beam(x, z, x + u, z + v, wide, 0.0, listOf(0.06, 0.06), if (i % 4 == 2) RUST else TRACK); x += u * 1.22; z += v * 1.22; t += bend }
    }
    /** A road wheel that lies flat. */
    private fun Maker.disc(a: Double, c: Double, r: Double) { rod(a, 0.0, c, a, 0.1, c, r, r * 0.95, TRACK, 10); rod(a, 0.1, c, a, 0.13, c, r * 0.4, r * 0.3, PALE, 6, bare = true) }
    /** A torn plate leaning on or lying by something. */
    private fun Maker.plate(a0: Double, c0: Double, a1: Double, c1: Double, h0: Double, h1: Double, n: Int) = beam(a0, c0, a1, c1, 0.05, 0.0, listOf(h0, h1, h1 * 0.6), n)
    private fun Maker.can(a: Double, c: Double, h: Double, n: Int) { box(a - 0.05, a + 0.05, h, h + 0.24, c - 0.09, c + 0.09, n); box(a - 0.015, a + 0.015, h + 0.24, h + 0.28, c - 0.05, c + 0.05, n) }

    // ---------- tanks

    /** Both tracks of a tank: [belt] is the outline seen from the side, the wheels stand at [at], [r] in radius and [h] up. */
    private fun Maker.tracks(c0: Double, c1: Double, belt: List<Pair<Double, Double>>, at: List<Double>, r: Double, h: Double, ends: List<Triple<Double, Double, Double>>) {
        val mid = belt.sumOf { it.first } / belt.size to belt.sumOf { it.second } / belt.size
        for (s in BOTH) {
            side(minOf(s * c0, s * c1), maxOf(s * c0, s * c1), TRACK, *belt.toTypedArray())
            val inner = belt.map { (a, y) -> mid.first + (a - mid.first) * 0.93 to mid.second + (y - mid.second) * 0.76 }
            side(minOf(s * c1, s * (c1 + 0.02)), maxOf(s * c1, s * (c1 + 0.02)), RUST, *inner.toTypedArray())
            for (a in at) rod(a, h, s * (c1 + 0.02), a, h, s * (c1 + 0.05), r, r * 0.94, TRACK, 10, bare = true)
            for ((a, y, k) in ends) rod(a, y, s * (c1 + 0.02), a, y, s * (c1 + 0.055), k, k * 0.94, TRACK, 12, bare = true)
            trim { for (a in at) rod(a, h, s * (c1 + 0.05), a, h, s * (c1 + 0.07), r * 0.4, r * 0.3, PALE, 6, bare = true); for ((a, y, k) in ends) rod(a, y, s * (c1 + 0.055), a, y, s * (c1 + 0.075), k * 0.4, k * 0.3, PALE, 6, bare = true) }
        }
    }

    /** What lies round the medium tank, whose shape is [Maker.tank]. */
    fun Maker.tankLitter() = trim {
        links(-0.9, wid + 0.36, 0.06, 0.03, 8, 0.36); disc(1.0, wid + 0.5, 0.2); disc(1.42, wid + 0.34, 0.2)
        crate(-1.5, -wid - 0.36, 0.0, 0.44, 0.28, 0.24, GREEN, STEEL); lying(-1.1, -wid - 0.5, 0.0, 0.05, 0.42, 0.5, BRASS, STEEL); lying(-1.0, -wid - 0.24, 0.0, 0.05, 0.42, -0.2, BRASS, STEEL); lying(-0.55, -wid - 0.5, 0.0, 0.05, 0.25, 1.9, BRASS, BRASS)
        can(0.3, -wid - 0.3, 0.0, GREEN); can(0.46, -wid - 0.36, 0.0, RUST); plate(len + 0.2, -0.7, len + 0.5, 0.1, 0.05, 0.34, RUST)
        // stowage: a rolled sheet behind the turret, spare links on the nose, a tow rope along the hull
        rod(-1.6, 1.86, -0.6, -1.6, 1.86, 0.42, 0.11, 0.11, CANVAS, 8); for (c in listOf(-0.45, 0.25)) rod(-1.6, 1.86, c, -1.6, 1.86, c + 0.06, 0.125, 0.125, BLACK, 8)
        for (i in 0..2) side(-0.75 + i * 0.28, -0.53 + i * 0.28, TRACK, 1.3 to 1.1, 1.7 to 0.95, 1.72 to 1.0, 1.32 to 1.15)
        for ((p, q) in listOf(-1.2 to -0.3, -0.3 to 0.5)) rod(p, 1.2, -1.08, q, 1.2 - 0.03, -1.1, 0.025, 0.025, PALE, 4)
    }

    /** A light tank, two men and a small round turret, tail skid and all: its back is burnt out and one track lies behind it. */
    fun Maker.lightTank(oh: Double) {
        tracks(0.64, 0.92, listOf(-1.2 to 0.02, 0.88 to 0.02, 1.38 to 0.46, 1.44 to 0.72, 1.26 to 0.92, -1.22 to 0.68, -1.42 to 0.42), listOf(-0.95, -0.55, -0.15, 0.25, 0.65), 0.15, 0.2, listOf(Triple(1.1, 0.56, 0.3), Triple(-1.18, 0.42, 0.2)))
        side(-0.62, 0.62, STEEL, -1.28 to 0.28, 0.98 to 0.28, 1.24 to 0.6, 0.66 to 0.92, -1.28 to 0.86); side(-0.62, 0.62, STEEL, -1.2 to 0.86, 0.66 to 0.92, 0.5 to 1.16, -0.62 to 1.16)
        rod(-0.06, 1.16, 0.0, -0.06, 1.2, 0.0, 0.5, 0.5, BLACK, 10)
        rod(-0.06, 1.2, 0.0, -0.1, 1.72, 0.03, 0.5, 0.42, RUST, 8, 0.2); rod(-0.1, 1.72, 0.03, -0.1, oh - 0.06, 0.03, 0.2, 0.19, STEEL, 8); rod(-0.1, oh - 0.06, 0.03, -0.1, oh, 0.03, 0.25, 0.12, RUST, 8)
        rod(0.3, 1.44, -0.06, 0.5, 1.41, -0.08, 0.15, 0.11, STEEL, 8); rod(0.5, 1.41, -0.08, 1.16, 1.27, -0.16, 0.055, 0.045, STEEL, 8); rod(1.1, 1.284, -0.153, 1.2, 1.262, -0.165, 0.065, 0.065, BLACK, 8)
        // the skid at its tail, to cross a trench, and the pot of its exhaust
        for (c in listOf(-0.4, 0.4)) rod(-1.26, 0.72, c, -1.46, 0.3, c, 0.035, 0.035, RUST, 6); box(-1.49, -1.43, 0.16, 0.34, -0.46, 0.46, RUST)
        rod(-1.14, 0.98, -0.5, -0.5, 1.06, -0.5, 0.09, 0.09, RUST, 8)
        trim {
            side(-0.3, 0.3, BLACK, 0.99 to 0.74, 1.01 to 0.76, 0.75 to 0.9, 0.73 to 0.88); box(-1.3, -1.28, 0.42, 0.78, -0.3, 0.3, BLACK)          // the driver's hatch, and the hole in its tail
            for (i in 0..4) box(-1.0 + i * 0.09, -0.96 + i * 0.09, 1.0 + i * 0.03, 1.025 + i * 0.03, -0.1, 0.45, BLACK)
            for (c in listOf(-0.5, 0.5)) rod(0.86, 0.9, c, 0.96, 0.9, c, 0.07, 0.08, PALE, 8)
            links(-1.5, wid + 0.26, 0.0, 0.05, 7, 0.26); disc(0.25, wid + 0.34, 0.15); crate(-1.75, -0.35, 0.0, 0.3, 0.36, 0.2, WOOD, CANVAS); can(-1.72, 0.12, 0.0, GREEN)
            lying(0.5, -wid - 0.3, 0.0, 0.035, 0.3, 0.3, BRASS, STEEL); lying(0.75, -wid - 0.4, 0.0, 0.035, 0.3, 2.4, BRASS, STEEL); plate(-0.6, -wid - 0.3, -0.1, -wid - 0.2, 0.06, 0.2, RUST)
        }
    }

    /** A heavy tank: long climbing tracks right round it, a great turret with a broken gun, a small one before it. */
    fun Maker.heavyTank(oh: Double) {
        tracks(0.98, 1.4, listOf(-1.75 to 0.02, 1.2 to 0.02, 2.26 to 0.95, 2.42 to 1.28, 2.2 to 1.55, -1.95 to 1.42, -2.38 to 1.05, -2.34 to 0.6), listOf(-1.55, -1.1, -0.65, -0.2, 0.25, 0.7), 0.21, 0.32, listOf(Triple(1.86, 1.05, 0.3), Triple(-1.98, 0.9, 0.3)))
        side(-0.96, 0.96, STEEL, -2.2 to 0.4, 1.2 to 0.36, 1.98 to 0.98, 2.0 to 1.2, 1.7 to 1.6, -2.1 to 1.6, -2.3 to 1.2)
        sloped(1.6, listOf(-1.5, 1.05, -1.3, 1.3), 1.78, listOf(-1.4, 0.9, -1.15, 1.15), RUST)
        rod(-0.3, 1.78, 0.0, -0.3, 1.82, 0.0, 0.98, 0.98, BLACK, 12)
        // the turret, and the box at its back
        rod(-0.3, 1.82, 0.0, -0.33, 2.56, 0.0, 1.0, 0.8, STEEL, 10, 0.3); sloped(1.94, listOf(-1.62, -1.0, -0.55, 0.55), 2.44, listOf(-1.5, -1.0, -0.5, 0.5), RUST)
        rod(-0.7, 2.5, 0.34, -0.7, 2.86, 0.34, 0.3, 0.27, STEEL, 10); rod(-0.7, 2.86, 0.34, -0.7, oh, 0.34, 0.32, 0.18, RUST, 10)
        rod(0.45, 2.16, -0.06, 0.82, 2.14, -0.08, 0.34, 0.24, RUST, 10); rod(0.82, 2.14, -0.08, 2.2, 1.92, -0.24, 0.13, 0.1, STEEL, 10); rod(2.1, 1.935, -0.228, 2.38, 1.89, -0.26, 0.15, 0.15, BLACK, 10)
        rod(1.34, 1.6, 0.56, 1.34, 1.92, 0.56, 0.32, 0.27, STEEL, 8); rod(1.6, 1.78, 0.56, 1.98, 1.74, 0.56, 0.05, 0.045, BLACK, 6)
        for (c in listOf(-0.62, 0.62)) { rod(-2.06, 1.6, c, -2.06, 2.0, c, 0.11, 0.11, RUST, 8); rod(-2.06, 2.0, c, -2.22, 2.12, c, 0.11, 0.1, BLACK, 8) }
        trim {
            for (s in BOTH) { for (i in 0..2) box(-1.3 + i * 0.9, -0.72 + i * 0.9, 0.78, 1.18, minOf(s * 1.42, s * 1.435), maxOf(s * 1.42, s * 1.435), if (i == 1) BLACK else STEEL)
                for (i in 0..8) { val a = -1.8 + i * 0.45; box(a, a + 0.24, 1.43 + (a + 1.95) * 0.0313, 1.47 + (a + 1.95) * 0.0313, minOf(s * 1.0, s * 1.38), maxOf(s * 1.0, s * 1.38), TRACK) } }
            rod(-0.05, 2.56, -0.3, -0.05, 2.575, -0.3, 0.2, 0.2, BLACK, 8); rod(0.08, 2.58, -0.54, 0.2, 2.76, -0.66, 0.2, 0.2, PALE, 8)           // an open hatch
            rod(-1.72, 1.7, -0.5, -1.72, 1.7, 0.5, 0.1, 0.1, CANVAS, 8); for (i in 0..3) box(-1.64 + i * 0.1, -1.6 + i * 0.1, 1.9, 2.0, -1.0, -0.62, BLACK)
            links(0.4, wid + 0.3, 0.03, 0.02, 10, 0.4); disc(-0.4, wid + 0.36, 0.22); disc(-0.95, wid + 0.5, 0.22)
            for (i in 0..2) lying(-2.0 + i * 0.16, -wid - 0.2 - 0.06 * i, 0.0, 0.07, 0.5, -1.4 + 0.15 * i, BRASS, STEEL); crate(-1.25, -wid - 0.34, 0.0, 0.5, 0.34, 0.28, WOOD, CANVAS); crate(-0.66, -wid - 0.42, 0.0, 0.36, 0.3, 0.2, GREEN, STEEL)
            can(1.0, -wid - 0.26, 0.0, GREEN); plate(len + 0.16, 0.2, len + 0.44, 0.9, 0.06, 0.4, RUST); plate(1.5, -wid - 0.3, 2.1, -wid - 0.22, 0.3, 0.1, STEEL)
        }
    }

    /**
     * A landship of the first kind, no higher than the other tanks: its tracks run right round the long lozenges of its sides, its guns stand in sponsons out from them, a low cab between
     * its horns. One sponson has been hit, and a track is off.
     */
    fun Maker.landship(oh: Double) {
        val belt = listOf(-3.3 to 0.03, 2.2 to 0.03, 3.7 to 0.8, 3.93 to 1.14, 3.6 to 1.48, 2.0 to 1.72, -0.6 to 1.72, -3.4 to 1.03, -3.93 to 0.72, -3.85 to 0.4)
        for (s in BOTH) {
            fun across(c0: Double, c1: Double, draw: (Double, Double) -> Unit) = draw(minOf(s * c0, s * c1), maxOf(s * c0, s * c1))
            across(1.3, 1.92) { p, q -> side(p, q, TRACK, *belt.toTypedArray()) }
            // the plates of its side stand a little in from the track, both faces
            val inner = belt.map { (a, h) -> a * 0.955 to 0.9 + (h - 0.9) * 0.86 }
            across(1.92, 1.98) { p, q -> side(p, q, STEEL, *inner.toTypedArray()) }; across(1.25, 1.3) { p, q -> side(p, q, STEEL, *inner.toTypedArray()) }
            // the shoes of the track, all round it: solid, as they stand out of its edge (p.15: what is drawn hides)
            for (i in belt.indices) { val (a, h) = belt[i]; val (b, k) = belt[(i + 1) % belt.size]; val l = sqrt((b - a) * (b - a) + (k - h) * (k - h)); val u = (b - a) / l; val v = (k - h) / l
                if (i != 0) { val n = maxOf(1, (l / 0.3).toInt()); for (j in 0 until n) { if (s > 0 && i == 1 && j > 1) continue; val t = l * (j + 0.5) / n; val x = a + u * t; val y = h + v * t; val g = l / n * 0.4
                    across(1.27, 1.95) { p, q -> side(p, q, if ((i * 3 + j) % 5 == 0) RUST else PALE_TRACK, x - u * g to y - v * g, x + u * g to y + v * g, x + u * g + v * 0.012 to y + v * g - u * 0.012, x - u * g + v * 0.012 to y - v * g - u * 0.012) } } } }
                trim { // wheels' hubs, rivets along the plates, a hole with a torn rim
                for ((a, h, r) in listOf(Triple(3.3, 1.08, 0.2), Triple(-3.3, 0.68, 0.2))) across(1.98, 2.0) { p, q -> if (s > 0) rod(a, h, p, a, h, q, r, r, RUST, 10) else rod(a, h, q, a, h, p, r, r, RUST, 10) }
                for (k in 0..7) across(1.98, 1.995) { p, q -> val a = -2.9 + k * 0.83; if (a < -1.4 || a > 1.5) box(a, a + 0.05, 0.3, 0.62, p, q, RUST) }
            }
            // the sponson: a bevelled box out from the side, its gun in a round shield at the front of it
            val out = 2.94
            fun plan(a0: Double, a1: Double, n: Int, vararg of: Pair<Double, Double>) = front(a0, a1, n, *of.map { (c, h) -> s * c to h }.toTypedArray())
            plan(-1.5, 0.55, STEEL, 1.98 to 0.2, 2.72 to 0.56, out to 0.72, out to 1.3, 1.98 to 1.42)
            listOf(1.98 to 0.24, 2.5 to 0.52, 2.3 to 1.34, 1.98 to 1.4).let { of -> prism(of.map { (c, h) -> Corner(0.55, h, s * c) }, of.map { (c, h) -> Corner(1.5, 0.84 + (h - 0.84) * 0.5, s * (1.98 + (c - 1.98) * 0.5)) }, STEEL) }
            if (s < 0) { rod(0.72, 0.5, s * 2.5, 0.72, 1.32, s * 2.5, 0.42, 0.4, GREEN, 10); rod(1.04, 0.96, s * 2.5, 1.3, 0.96, s * 2.52, 0.14, 0.1, RUST, 8); rod(1.3, 0.96, s * 2.52, 1.94, 0.95, s * 2.54, 0.06, 0.055, STEEL, 8, bare = true); rod(1.9, 0.95, s * 2.535, 1.99, 0.95, s * 2.546, 0.08, 0.08, BLACK, 8) }
            else { rod(0.72, 0.5, s * 2.48, 0.68, 1.2, s * 2.5, 0.4, 0.36, RUST, 10); rod(1.0, 0.84, s * 2.5, 1.9, 0.52, s * 2.62, 0.06, 0.055, STEEL, 8) }          // its gun hangs
            trim {
                if (s > 0) across(out, out + 0.012) { p, q -> rod(-0.5, 1.0, if (s > 0) p else q, -0.5, 1.0, if (s > 0) q else p, 0.2, 0.17, BLACK, 7, 0.4) }
                else across(out, out + 0.012) { p, q -> box(-1.1, -0.5, 0.82, 1.18, p, q, RUST); box(-0.1, 0.25, 1.06, 1.12, p, q, BLACK) }
            }
        }
        // the hull between the tracks, bowed at the nose, and the cab over it
        side(-1.25, 1.25, STEEL, -3.25 to 0.36, 2.7 to 0.34, 3.42 to 0.9, 3.05 to 1.28, 1.9 to 1.46, -1.4 to 1.46, -3.3 to 0.95)
        side(-1.05, 1.05, GREEN, 1.15 to 1.46, 2.36 to 1.4, 2.3 to oh - 0.06, 1.2 to oh - 0.06); box(1.16, 2.34, oh - 0.06, oh, -1.09, 1.09, RUST)
        sloped(1.46, listOf(-1.3, 0.1, -0.7, 0.7), 1.82, listOf(-1.15, 0.0, -0.6, 0.6), STEEL); rod(-0.2, 1.46, 0.92, -1.5, 1.52, 0.92, 0.08, 0.08, RUST, 8)
        // the beam it was dug out with, still chained across its tracks
        rod(0.55, 1.85, -1.9, 0.5, 1.85, 1.86, 0.1, 0.1, WOOD, 6)
        trim {
            for (c in listOf(-0.62, 0.0, 0.62)) side(c - 0.17, c + 0.17, BLACK, 2.345 to 1.68, 2.365 to 1.68, 2.345 to 1.8, 2.325 to 1.8)                 // the slits of its cab
            rod(2.95, 1.28, 0.0, 3.14, 1.2, 0.0, 0.16, 0.13, GREEN, 8); rod(3.1, 1.2, 0.0, 3.5, 1.16, 0.06, 0.035, 0.03, BLACK, 6)                              // a machine gun in its nose
            rod(-0.6, 1.82, 0.0, -0.6, 1.84, 0.0, 0.3, 0.3, BLACK, 10); rod(-0.95, 1.84, 0.0, -0.88, 1.98, 0.0, 0.05, 0.05, PALE, 4)
            for (c in listOf(-1.6, 1.6)) box(0.4, 0.66, 1.73, 1.97, c - 0.04, c + 0.04, PALE)
            // the track that came off lies out before it; plates and shells by the sponson
            links(len + 0.15, 1.62, 0.0, 0.05, 7, 0.6); plate(len + 0.3, -0.8, len + 0.7, -0.3, 0.06, 0.4, RUST); plate(-2.6, 2.5, -2.0, 2.3, 0.05, 0.3, RUST)
            crate(-2.4, -2.5, 0.0, 0.5, 0.34, 0.26, WOOD, CANVAS); for (i in 0..2) lying(2.5 + i * 0.2, -2.7, 0.0, 0.055, 0.44, 1.4 + 0.15 * i, BRASS, STEEL); disc(2.7, 2.6, 0.2)
        }
    }
    private const val PALE_TRACK = 11

    /** A tank hunter: no turret, a long gun through the sloped face of a low armoured box. */
    fun Maker.tankHunter(oh: Double) {
        tracks(1.0, 1.4, listOf(-1.62 to 0.02, 1.36 to 0.02, 1.86 to 0.42, 1.92 to 0.64, 1.72 to 0.86, -1.7 to 0.86, -1.92 to 0.62, -1.88 to 0.38), listOf(-1.25, -0.85, -0.45, -0.05, 0.35, 0.75, 1.15), 0.2, 0.28, listOf(Triple(1.56, 0.54, 0.24), Triple(-1.6, 0.5, 0.24)))
        side(-0.98, 0.98, STEEL, -1.8 to 0.34, 1.24 to 0.34, 1.62 to 0.44, 1.84 to 0.7, 1.6 to 0.9, -1.8 to 0.9)
        sloped(0.9, listOf(-1.86, 1.56, -1.42, 1.42), 0.96, listOf(-1.86, 1.5, -1.42, 1.42), RUST)
        sloped(0.96, listOf(-1.4, 1.42, -1.3, 1.3), 1.74, listOf(-1.2, 0.5, -0.92, 0.92), GREEN)
        sloped(0.96, listOf(-1.84, -1.34, -0.9, 0.9), 1.3, listOf(-1.78, -1.3, -0.8, 0.8), STEEL)
        rod(0.72, 1.38, 0.24, 1.12, 1.34, 0.25, 0.27, 0.2, STEEL, 10); rod(1.12, 1.34, 0.25, 1.8, 1.22, 0.27, 0.095, 0.08, STEEL, 10); rod(1.72, 1.234, 0.268, 1.95, 1.193, 0.274, 0.13, 0.13, BLACK, 10)
        rod(-0.5, 1.74, -0.42, -0.5, 1.9, -0.42, 0.26, 0.24, STEEL, 10); rod(-0.5, 1.9, -0.42, -0.5, oh, -0.42, 0.27, 0.16, RUST, 10)
        rod(0.06, 1.74, 0.5, 0.06, 1.86, 0.5, 0.12, 0.1, BLACK, 6)
        rod(-1.62, 1.34, -0.66, -1.62, 1.34, 0.3, 0.09, 0.09, RUST, 8)
        trim {
            rod(-0.6, 1.74, 0.42, -0.6, 1.755, 0.42, 0.22, 0.22, BLACK, 8); rod(-0.84, 1.78, 0.44, -0.96, 1.96, 0.46, 0.21, 0.21, PALE, 8)
            for (s in BOTH) { side(minOf(s * 1.475, s * 1.495), maxOf(s * 1.475, s * 1.495), GREEN, -1.7 to 0.5, -0.5 to 0.5, -0.5 to 0.9, -1.7 to 0.9); if (s < 0) side(-1.495, -1.475, RUST, -0.45 to 0.56, 0.3 to 0.4, 0.5 to 0.9, -0.45 to 0.9) }      // what is left of its skirts
            for (i in 0..2) side(-0.9 + i * 0.3, -0.66 + i * 0.3, TRACK, 1.62 to 0.92, 1.84 to 0.74, 1.87 to 0.78, 1.65 to 0.96)
            links(-1.7, wid + 0.34, 0.0, -0.02, 6, 0.36); plate(0.0, wid + 0.16, 0.9, wid + 0.26, 0.42, 0.3, GREEN); disc(1.3, wid + 0.4, 0.2)
            crate(-1.1, -wid - 0.36, 0.0, 0.64, 0.3, 0.22, GREEN, STEEL); crate(-1.15, -wid - 0.34, 0.235, 0.6, 0.26, 0.18, WOOD, CANVAS)
            for (i in 0..2) lying(-0.5 + 0.13 * i, -wid - 0.16, 0.0, 0.055, 0.6, -1.7 + 0.1 * i, BRASS, STEEL); can(0.3, -wid - 0.3, 0.0, GREEN); spade(0.7, -wid - 0.25, 0.0, 0.3, WOOD, PALE)
            disc(-len - 0.35, 0.5, 0.2)
        }
    }

    // ---------- a second transport, and the tractor

    /** A lorry nose down in the mud: a cab over its engine, half of its canvas still on, its load spilled behind it. */
    fun Maker.lorry(oh: Double) {
        for (s in BOTH) side(minOf(s * 0.33, s * 0.43), maxOf(s * 0.33, s * 0.43), BLACK, -2.34 to 0.5, 2.2 to 0.2, 2.2 to 0.34, -2.34 to 0.64)
        for (a in listOf(-1.78, -0.98)) { rod(a, 0.36, -0.7, a, 0.36, 0.7, 0.05, 0.05, BLACK, 6); for (s in BOTH) wheel(a, 0.36, s * 0.84, 0.36, 0.2, TRACK, PALE, uc = s) }
        wheel(1.5, 0.37, 0.72, 0.34, 0.18, TRACK, PALE, uh = 0.4); rod(1.5, 0.28, -0.66, 1.5, 0.24, -0.84, 0.11, 0.11, PALE, 8)                    // one front wheel splayed, the other gone
        for (s in BOTH) guard(1.5, 0.34, 0.43, 0.47, minOf(s * 0.85, s * 0.97), maxOf(s * 0.85, s * 0.97), RUST, 25, 65, 115, 155)
        // the cab
        side(-0.84, 0.84, GREEN, 0.98 to 0.5, 2.24 to 0.36, 2.34 to 0.5, 2.3 to 0.98, 0.98 to 1.06)
        side(-0.84, 0.84, GREEN, 0.94 to 1.06, 1.0 to 1.06, 1.0 to 1.76, 0.94 to 1.76)
        for (s in BOTH) { side(minOf(s * 0.78, s * 0.84), maxOf(s * 0.78, s * 0.84), GREEN, 2.2 to 0.98, 2.28 to 0.98, 2.16 to 1.64, 2.08 to 1.64); side(minOf(s * 0.79, s * 0.84), maxOf(s * 0.79, s * 0.84), GREEN, 1.5 to 1.02, 1.58 to 1.02, 1.58 to 1.7, 1.5 to 1.7) }
        side(-0.9, 0.34, RUST, 0.9 to 1.76, 2.26 to 1.62, 2.26 to 1.69, 0.9 to 1.83); side(0.34, 0.9, RUST, 0.9 to 1.76, 1.62 to 1.69, 1.62 to 1.76, 0.9 to 1.83)
        box(1.12, 1.3, 1.05, 1.34, -0.7, 0.7, BLACK)
        // the bed, its sides, one of them split
        side(-0.955, 0.955, WOOD, -2.42 to 0.72, 0.84 to 0.52, 0.84 to 0.6, -2.42 to 0.8)
        for (s in BOTH) { val c0 = minOf(s * 0.86, s * 0.92); val c1 = maxOf(s * 0.86, s * 0.92)
            if (s < 0) { side(c0, c1, WOOD, -2.4 to 0.8, 0.82 to 0.6, 0.82 to 0.84, -2.4 to 1.02); side(c0, c1, WOOD, -2.4 to 1.05, 0.82 to 0.87, 0.82 to 1.1, -2.4 to 1.26) }
            else { side(c0, c1, WOOD, -0.7 to 0.695, 0.82 to 0.6, 0.82 to 1.1, -0.7 to 1.16); side(c0, c1, WOOD, -2.4 to 0.8, -1.5 to 0.745, -1.3 to 0.9, -2.4 to 1.0) }
            for (a in listOf(-2.3, -0.66, 0.7)) box(a, a + 0.08, 0.86, 1.24, minOf(s * 0.92, s * 0.96), maxOf(s * 0.92, s * 0.96), PALE) }
        // the canvas on the front half, and bare hoops where it burnt off
        front(-0.5, 0.84, CANVAS, -0.9 to 1.2, 0.9 to 1.2, 0.9 to 1.62, 0.56 to 1.92, -0.56 to 1.92, -0.9 to 1.62)
        side(-0.9, -0.86, CANVAS, -1.1 to 1.44, -0.5 to 1.2, -0.5 to 1.62, -0.78 to 1.64)
        for (a in listOf(-1.2, -2.2)) { val r = 0.032; val top = oh - r; for (s in BOTH) { rod(a, 0.84, s * 0.8, a, 1.66, s * 0.8, r, r, PALE, 4); if (a < -2 && s > 0) continue; rod(a, 1.66, s * 0.8, a, top, s * 0.5, r, r, PALE, 4) }
            if (a > -2) rod(a, top, -0.5, a, top, 0.5, r, r, PALE, 4) else rod(a, top, -0.5, a, top - 0.2, 0.1, r, r, PALE, 4) }
        crate(-1.65, -0.45, 0.76, 0.5, 0.5, 0.34, WOOD, CANVAS); keg(-1.05, -0.42, 0.72, 0.2, 0.5, RUST, BLACK)
        trim {
            box(-0.515, -0.5, 1.24, 1.84, -0.52, 0.52, BLACK); for (a in listOf(-0.3, 0.3)) box(a, a + 0.05, 1.92, 1.935, -0.56, 0.56, BLACK)
            for (i in -2..2) side(i * 0.14 - 0.03, i * 0.14 + 0.03, BLACK, 2.33 to 0.54, 2.36 to 0.54, 2.335 to 0.9, 2.305 to 0.9); for (c in listOf(-0.62, 0.62)) rod(2.3, 0.72, c, 2.42, 0.71, c, 0.11, 0.13, PALE, 8)
            rod(1.7, 1.16, -0.38, 1.73, 1.19, -0.38, 0.15, 0.15, BLACK, 10)
            for (s in BOTH) box(1.14, 1.24, 0.86, 0.89, minOf(s * 0.84, s * 0.87), maxOf(s * 0.84, s * 0.87), PALE)
            wheel(1.7, 0.1, -wid - 0.44, 0.34, 0.18, TRACK, PALE, uc = 0.0, uh = 1.0)
            crate(-len - 0.4, -0.3, 0.0, 0.46, 0.46, 0.34, WOOD, CANVAS); crate(-len - 0.42, 0.42, 0.0, 0.36, 0.5, 0.24, GREEN, STEEL); rod(-1.5, 0.2, wid + 0.36, -0.96, 0.2, wid + 0.44, 0.2, 0.2, RUST, 10)
            stick(-0.6, wid + 0.2, 0.3, wid + 0.34, 0.0, 0.035, WOOD); stick(-0.4, wid + 0.5, 0.4, wid + 0.22, 0.02, 0.035, WOOD); can(0.6, wid + 0.4, 0.0, GREEN)
        }
    }

    /**
     * A gun tractor of the two wars: a hood with its radiator, tracks at the back, iron wheels before them, under a flat tin awning on posts. Models stand on the awning (MOVE-7), so it is whole and level,
     * and for sight the piece still fills its cells, as all that is stood on; what hangs from the awning closes most of the gap under it.
     */
    fun Maker.tractor(oh: Double) {
        for (s in BOTH) {
            side(minOf(s * 0.58, s * 0.9), maxOf(s * 0.58, s * 0.9), TRACK, -1.2 to 0.02, 0.1 to 0.02, 0.38 to 0.3, 0.3 to 0.62, -0.05 to 0.8, -1.1 to 0.8, -1.4 to 0.55, -1.38 to 0.24)
            side(minOf(s * 0.9, s * 0.92), maxOf(s * 0.9, s * 0.92), RUST, -1.12 to 0.12, 0.06 to 0.12, 0.26 to 0.32, -0.08 to 0.68, -1.06 to 0.68, -1.28 to 0.5)
            for (a in listOf(-0.95, -0.55, -0.15)) rod(a, 0.24, s * 0.92, a, 0.24, s * 0.95, 0.15, 0.14, PALE, 8, bare = true); rod(-1.1, 0.5, s * 0.92, -1.1, 0.5, s * 0.955, 0.2, 0.19, PALE, 10, bare = true)
            side(minOf(s * 0.52, s * 0.95), maxOf(s * 0.52, s * 0.95), GREEN, -1.44 to 0.86, 0.3 to 0.86, 0.3 to 0.9, -1.44 to 0.9)
        }
        box(-1.3, 1.24, 0.44, 0.66, -0.34, 0.34, BLACK)
        // the front axle: one iron wheel on it, the other lies beside
        rod(1.0, 0.36, -0.74, 1.0, 0.36, 0.74, 0.05, 0.05, BLACK, 6); wheel(1.0, 0.38, -0.78, 0.38, 0.18, RUST, PALE, uc = -1.0, spoked = true); rod(1.0, 0.36, 0.7, 1.0, 0.36, 0.84, 0.1, 0.1, PALE, 8)
        front(-0.1, 1.2, GREEN, -0.38 to 0.66, 0.38 to 0.66, 0.38 to 1.3, 0.22 to 1.48, -0.22 to 1.48, -0.38 to 1.3)
        front(1.2, 1.34, RUST, -0.46 to 0.5, 0.46 to 0.5, 0.46 to 1.44, 0.28 to 1.62, -0.28 to 1.62, -0.46 to 1.44); rod(1.27, 1.62, 0.0, 1.27, 1.7, 0.0, 0.07, 0.06, PALE, 8)
        rod(0.66, 1.44, 0.1, 0.66, 2.2, 0.1, 0.06, 0.06, RUST, 8); rod(0.66, 2.2, 0.1, 0.66, 2.5, 0.1, 0.09, 0.09, BLACK, 8); rod(0.3, 1.42, -0.08, 0.3, 1.74, -0.08, 0.14, 0.14, STEEL, 8)        // its exhaust and its air filter
        // where the driver sat: dashboard, seat, the tank behind it
        box(-0.16, -0.1, 0.9, 1.5, -0.5, 0.5, GREEN); box(-0.86, -0.5, 0.9, 1.16, -0.32, 0.32, BLACK); box(-0.94, -0.86, 0.9, 1.56, -0.32, 0.32, CANVAS)
        rod(-1.2, 1.16, -0.66, -1.2, 1.16, 0.66, 0.24, 0.24, RUST, 12)
        // the awning on its posts
        for (s in BOTH) { rod(-1.36, 0.9, s * 0.86, -1.36, 2.84, s * 0.86, 0.04, 0.04, PALE, 6); rod(0.22, 0.9, s * 0.86, 0.22, 2.84, s * 0.86, 0.04, 0.04, PALE, 6); rod(1.27, 1.3, s * 0.48, 1.3, 2.84, s * 0.84, 0.04, 0.04, PALE, 6) }
        box(-1.47, 1.47, oh - 0.07, oh, -0.97, 0.97, RUST); for (s in BOTH) box(-1.44, 1.44, oh - 0.16, oh - 0.07, minOf(s * 0.84, s * 0.92), maxOf(s * 0.84, s * 0.92), BLACK); for (a in listOf(-1.4, -0.5, 0.4, 1.32)) box(a, a + 0.08, oh - 0.14, oh - 0.07, -0.84, 0.84, BLACK)
        // sheets hang from it, torn
        front(-1.46, -1.42, CANVAS, -0.9 to 1.5, -0.1 to 1.35, 0.86 to 1.6, 0.86 to oh - 0.07, -0.9 to oh - 0.07)
        side(-0.97, -0.93, CANVAS, -1.42 to 1.3, -0.5 to 1.5, 0.1 to 2.1, 0.5 to oh - 0.07, -1.42 to oh - 0.07); side(0.93, 0.97, CANVAS, -1.42 to 1.5, -0.95 to 1.56, 0.2 to 2.1, 1.0 to oh - 0.07, -1.42 to oh - 0.07)
        trim {
            box(1.34, 1.355, 0.6, 1.36, -0.34, 0.34, BLACK); for (i in -2..2) box(1.355, 1.37, 0.6, 1.36, i * 0.13 - 0.02, i * 0.13 + 0.02, PALE)
            for (s in BOTH) { for (i in 0..4) box(0.06 + i * 0.2, 0.15 + i * 0.2, 0.84, 1.18, minOf(s * 0.38, s * 0.395), maxOf(s * 0.38, s * 0.395), BLACK); rod(1.3, 1.2, s * 0.58, 1.42, 1.2, s * 0.58, 0.09, 0.11, PALE, 8) }
            rod(-0.34, 1.5, 0.0, -0.37, 1.53, 0.0, 0.2, 0.2, BLACK, 12); rod(-0.12, 1.3, 0.0, -0.35, 1.51, 0.0, 0.025, 0.025, PALE, 4)
            rod(-1.42, 0.5, 0.0, -1.6, 0.5, 0.0, 0.06, 0.06, PALE, 6)
            wheel(1.1, 0.09, wid + 0.46, 0.38, 0.18, RUST, PALE, uc = 0.0, uh = 1.0, spoked = true); links(-1.3, wid + 0.3, 0.0, 0.03, 7, 0.3)
            can(-len - 0.25, -0.5, 0.0, GREEN); can(-len - 0.3, -0.25, 0.0, RUST); crate(-len - 0.34, 0.35, 0.0, 0.3, 0.44, 0.2, WOOD, CANVAS); spade(-0.5, -wid - 0.3, 0.0, 0.2, WOOD, PALE); stick(0.5, -wid - 0.2, 0.95, -wid - 0.4, 0.0, 0.03, PALE)
        }
    }

    // ---------- guns: each a wreck, or whole in its pit

    /** A heavy machine gun on its tripod behind a shield; a [wreck] has lost a leg and hangs its nose. */
    fun Maker.machineGun(oh: Double, wreck: Boolean) {
        val m = -0.05; val y = 0.56; val nose = if (wreck) 0.4 else 0.72
        rod(m, 0.44, 0.0, m, y, 0.0, 0.09, 0.09, BLACK, 8)
        rod(m, 0.46, 0.0, -0.78, 0.03, 0.0, 0.035, 0.03, STEEL, 6); rod(m, 0.46, 0.0, 0.42, 0.03, -0.38, 0.035, 0.03, STEEL, 6); if (!wreck) rod(m, 0.46, 0.0, 0.42, 0.03, 0.38, 0.035, 0.03, STEEL, 6) else rod(m, 0.46, 0.0, 0.12, 0.26, 0.2, 0.035, 0.03, STEEL, 6)
        box(-0.46, 0.12, y, y + 0.24, -0.08, 0.08, STEEL); val b = y + 0.13
        rod(0.12, b, 0.0, 0.74, nose, 0.0, 0.105, 0.1, if (wreck) RUST else GREEN, 10); val k = (nose - b) / 0.62; rod(0.74, nose, 0.0, 0.94, nose + 0.2 * k, 0.0, 0.05, 0.06, BLACK, 8)
        for (s in BOTH) front(0.16, 0.2, GREEN, s * 0.12 to 0.42, s * 0.4 to 0.36, s * 0.42 to (if (wreck && s > 0) 0.66 else 0.86), s * 0.3 to (if (wreck && s > 0) 0.72 else oh), s * 0.12 to (if (wreck && s > 0) 0.8 else oh))
        box(0.16, 0.2, 0.86, if (wreck) 0.92 else oh - 0.02, -0.12, 0.12, GREEN)
        for (s in BOTH) rod(-0.46, y + 0.12, s * 0.05, -0.56, y + 0.12, s * 0.07, 0.025, 0.025, WOOD, 6)
        box(-0.34, 0.0, 0.0, 0.2, 0.2, 0.42, GREEN)
        trim {
            beam(-0.15, 0.29, -0.15, 0.07, 0.1, 0.15, listOf(0.24, 0.5, 0.7), BRASS, 0.04)                 // the belt, from its box to the breech
            box(-0.3, -0.04, 0.2, 0.215, 0.23, 0.39, BLACK); rod(-0.06, y + 0.24, 0.0, -0.06, y + 0.32, 0.0, 0.02, 0.02, BLACK, 4)
            if (wreck) { crate(-0.5, wid + 0.3, 0.0, 0.32, 0.2, 0.2, GREEN, STEEL); stick(0.3, wid + 0.16, 0.72, wid + 0.32, 0.0, 0.03, STEEL); for (i in 0..4) stick(-0.1 + i * 0.13, -wid - 0.16 - 0.05 * (i % 3), -0.02 + i * 0.13, -wid - 0.13 - 0.07 * (i % 2), 0.0, 0.018, BRASS) }
            else { crate(-0.35, wid + 0.34, 0.0, 0.34, 0.2, 0.2, GREEN, STEEL); crate(0.1, wid + 0.36, 0.0, 0.34, 0.2, 0.2, GREEN, STEEL); crate(-0.14, wid + 0.35, 0.215, 0.34, 0.2, 0.2, GREEN, STEEL); for (i in 0..5) stick(-0.5 + i * 0.1, wid + 0.08 + 0.03 * (i % 3), -0.42 + i * 0.1, wid + 0.1 + 0.02 * (i % 2), 0.0, 0.018, BRASS) }
        }
    }

    /** A bomb of a trench mortar, its fins down. */
    private fun Maker.bomb(a: Double, c: Double, h: Double) { rod(a, h + 0.12, c, a, h + 0.3, c, 0.05, 0.1, GREEN, 8); rod(a, h + 0.3, c, a, h + 0.44, c, 0.1, 0.03, GREEN, 8, bare = true); for (t in listOf(0.0, PI / 2)) beam(a - 0.08 * cos(t), c - 0.08 * sin(t), a + 0.08 * cos(t), c + 0.08 * sin(t), 0.02, h, listOf(h + 0.13, h + 0.13), BLACK) }

    /** A heavy trench mortar on its plate and bipod; a [wreck] has been blown over, its tube on the ground. */
    /** An open mouth from one point to another, [r] in radius outside and [bore] inside, black just inside, so that it reads as a hole from afar. */
    private fun Maker.mouth(a0: Double, h0: Double, c0: Double, a1: Double, h1: Double, c1: Double, r: Double, bore: Double, n: Int) {
        val l = sqrt((a1 - a0) * (a1 - a0) + (h1 - h0) * (h1 - h0) + (c1 - c0) * (c1 - c0)); val u = Corner((a1 - a0) / l, (h1 - h0) / l, (c1 - c0) / l); val k = 12
        fun ring(a: Double, h: Double, c: Double, r: Double) = ObstaclePart.Wheel.ring(Corner(a, h, c), u, r, k)
        val o0 = ring(a0, h0, c0, r); val o1 = ring(a1, h1, c1, r); val i0 = ring(a0, h0, c0, bore); val i1 = ring(a1, h1, c1, bore)
        for (i in 0 until k) { val j = (i + 1) % k; prism(listOf(o0[i], o0[j], i0[j], i0[i]), listOf(o1[i], o1[j], i1[j], i1[i]), n) }
        val d = l - 0.05; rod(a0, h0, c0, a0 + u.x * d, h0 + u.y * d, c0 + u.z * d, bore, bore, BLACK, k, bare = true)
    }
    fun Maker.mortar(oh: Double, wreck: Boolean) {
        if (wreck) {
            rod(-0.5, 0.2, -0.08, -0.47, 0.32, -0.08, 0.48, 0.44, RUST, 10)                                                                   // the plate, torn out of the ground
            rod(-0.34, 0.5, 0.0, 0.64, 0.745, 0.2625, 0.17, 0.16, STEEL, 12); mouth(0.64, 0.745, 0.2625, 0.86, 0.8, 0.3214, 0.198, 0.14, PALE)
            rod(0.3, 0.52, 0.18, 0.5, 0.03, 0.7, 0.04, 0.035, GREEN, 6); rod(0.34, 0.5, 0.18, 0.42, 0.03, -0.42, 0.04, 0.035, GREEN, 6); rod(0.2, 0.635, 0.145, 0.32, 0.665, 0.177, 0.2, 0.2, BLACK, 12)
            crate(-0.1, -0.7, 0.0, 0.5, 0.34, 0.26, WOOD, CANVAS)
            trim { lying(0.4, -0.82, 0.0, 0.09, 0.4, 0.5, GREEN, GREEN); lying(-0.7, 0.5, 0.0, 0.09, 0.4, 0.3, GREEN, GREEN); stick(-0.2, wid + 0.3, 0.5, wid + 0.14, 0.0, 0.035, GREEN); crate(-len - 0.25, 0.1, 0.0, 0.26, 0.4, 0.2, GREEN, STEEL); lying(-0.9, -wid - 0.25, 0.0, 0.09, 0.4, 0.2, GREEN, GREEN) }
            return
        }
        rod(-0.42, 0.0, 0.0, -0.42, 0.1, 0.0, 0.52, 0.5, RUST, 12); rod(-0.42, 0.1, 0.0, -0.42, 0.22, 0.0, 0.2, 0.16, BLACK, 8)
        // the tube, its muzzle as high as the piece
        val a1 = 0.44; val h0 = 0.24; val r = 0.18; var h1 = 1.9; repeat(8) { val l = sqrt((a1 + 0.42) * (a1 + 0.42) + (h1 - h0) * (h1 - h0)); h1 = oh - 0.215 * (a1 + 0.42) / l }
        fun on(t: Double) = -0.42 + (a1 + 0.42) * t to h0 + (h1 - h0) * t
        on(0.88).let { (a, h) -> rod(-0.42, h0, 0.0, a, h, 0.0, r, 0.165, GREEN, 12); mouth(a, h, 0.0, a1, h1, 0.0, 0.215, 0.15, PALE) }; on(0.52).let { (a, h) -> val q = on(0.6); rod(a, h, 0.0, q.first, q.second, 0.0, 0.215, 0.215, BLACK, 12) }
        for (s in BOTH) rod(0.1, 1.14, s * 0.1, 0.86, 0.03, s * 0.56, 0.045, 0.04, GREEN, 8); rod(0.56, 0.468, -0.38, 0.56, 0.468, 0.38, 0.03, 0.03, PALE, 6); rod(0.56, 0.468, 0.0, 0.2, 1.1, 0.0, 0.05, 0.04, PALE, 8)
        trim {
            rod(0.14, 1.06, 0.22, 0.14, 1.06, 0.4, 0.02, 0.02, BLACK, 4); rod(0.14, 1.06, 0.4, 0.14, 1.06, 0.43, 0.1, 0.1, BLACK, 8)
            for ((a, c) in listOf(-0.7 to 1.3, -0.45 to 1.36, -0.58 to 1.58)) bomb(a, c, 0.0); crate(0.15, wid + 0.42, 0.0, 0.5, 0.34, 0.24, WOOD, CANVAS)
        }
    }

    /** A siege gun, twice as large as a field gun: whole, its barrel over the rim of its pit, or a [wreck], a wheel off and its nose on the ground. */
    fun Maker.greatGun(oh: Double, wreck: Boolean) {
        val r = 0.98
        // the trail: two legs of plate, and their spades
        for (s in BOTH) { if (wreck && s > 0) { beam(-1.5, 0.75, 0.0, 0.42, 0.24, 0.0, listOf(0.3, 1.1), GREEN, 0.34); continue }
            beam(-len + 0.16, s * 0.84, 0.1, s * 0.4, 0.26, 0.0, listOf(0.34, 1.34), GREEN, 0.38); box(-len + 0.04, -len + 0.16, 0.0, 0.56, s * 0.84 - 0.14, s * 0.84 + 0.14, RUST) }
        // the wheels
        rod(0.25, if (wreck) 0.98 else r, -1.5, 0.25, if (wreck) 0.6 else r, 1.5, 0.11, 0.11, BLACK, 8)
        wheel(0.25, r, -1.64, r, 0.26, RUST, WOOD, uc = -1.0, spoked = true); if (!wreck) wheel(0.25, r, 1.64, r, 0.26, RUST, WOOD, spoked = true)
        for (s in BOTH) { val d = if (wreck && s > 0) 0.2 else 0.0; box(-0.3, 0.7, 0.86 - d, 1.7 - d, minOf(s * 0.29, s * 0.45), maxOf(s * 0.29, s * 0.45), GREEN) }          // the cheeks it hangs in
        // the shield, two plates and the one over the barrel
        for (s in BOTH) front(0.72, 0.8, GREEN, *(if (wreck && s > 0) arrayOf(0.34 to 0.8, 1.3 to 0.66, 1.2 to 1.7, 0.8 to 1.96, 0.34 to 1.8) else arrayOf(s * 0.34 to 0.9, s * 1.42 to 0.8, s * 1.42 to 2.3, s * 1.1 to oh, s * 0.34 to oh)))
        if (!wreck) box(0.72, 0.8, 2.42, oh - 0.02, -0.34, 0.34, GREEN)
        // the barrel, its jacket, the cylinders over it, the breech
        val b0 = -1.0; val b1 = len - 0.1; val y0 = if (wreck) 1.72 else 1.5; val y1 = if (wreck) 0.34 else 2.46
        fun y(a: Double) = y0 + (y1 - y0) * (a - b0) / (b1 - b0)
        rod(b0, y0, 0.0, b1 - 0.03, y(b1 - 0.03), 0.0, 0.2, 0.15, STEEL, 12); rod(b0 - 0.02, y(b0 - 0.02), 0.0, 1.1, y(1.1), 0.0, 0.26, 0.25, RUST, 12); rod(b1 - 0.34, y(b1 - 0.34), 0.0, b1, y1, 0.0, 0.21, 0.21, BLACK, 12)
        for (c in listOf(-0.13, 0.13)) rod(-0.5, y(-0.5) + 0.34, c, 1.3, y(1.3) + 0.33, c, 0.09, 0.09, PALE, 8)
        box(b0 - 0.4, b0 - 0.02, y(b0 - 0.2) - 0.28, y(b0 - 0.2) + 0.28, -0.28, 0.28, BLACK)
        if (wreck) trim { wheel(-0.7, 0.13, wid - 0.99, r - 0.02, 0.26, RUST, WOOD, uc = 0.0, uh = 1.0, spoked = true) }
        trim {
            for (s in BOTH) if (!wreck || s < 0) for (h in listOf(1.0, 1.5, 2.0)) for (c in listOf(0.6, 1.2)) rod(0.8, h, s * c, 0.83, h, s * c, 0.035, 0.03, BLACK, 5, bare = true)
            if (!wreck) { rod(-0.1, 1.3, 0.44, -0.1, 1.3, 0.66, 0.025, 0.025, BLACK, 4); rod(-0.1, 1.3, 0.66, -0.1, 1.3, 0.7, 0.2, 0.2, BLACK, 12); rod(-0.6, 1.05, -0.62, -0.6, 1.1, -0.62, 0.17, 0.17, BLACK, 8) }
            // its shells
            val c = -wid - 0.5
            if (!wreck) { for (i in 0..3) round(-2.1 + i * 0.27, c, 0.0, 0.11, 0.72, BRASS, STEEL); for (i in 0..2) round(-1.96 + i * 0.27, c - 0.24, 0.0, 0.11, 0.72, BRASS, STEEL); crate(-0.6, c - 0.1, 0.0, 0.8, 0.44, 0.32, WOOD, CANVAS); crate(-0.64, c - 0.08, 0.335, 0.7, 0.36, 0.28, WOOD, CANVAS); keg(-2.3, wid + 0.6, 0.0, 0.2, 0.5, WOOD, BLACK); stick(-1.6, wid + 0.5, 0.1, wid + 0.7, 0.0, 0.03, WOOD); rod(0.1, 0.1, wid + 0.7, 0.3, 0.1, wid + 0.72, 0.1, 0.1, CANVAS, 8) }
            else { lying(-2.0, c + 0.1, 0.0, 0.11, 0.72, 0.3, BRASS, STEEL); lying(-1.3, c + 0.2, 0.0, 0.11, 0.72, -0.5, BRASS, STEEL); round(-2.2, c + 0.25, 0.0, 0.11, 0.72, BRASS, STEEL); crate(0.0, c, 0.0, 0.7, 0.44, 0.32, WOOD, CANVAS); plate(0.9, wid + 0.2, 1.7, wid + 0.34, 0.1, 0.5, GREEN); stick(-1.4, wid + 0.2, -0.4, wid + 0.36, 0.0, 0.04, GREEN) }
        }
    }

    /** The gun of a deck, in the gap of its parapet: on a round foot bolted to the boards, behind a shield as wide as its cells. */
    fun Maker.pedestalGun(oh: Double) {
        val w = minOf(wid, 1.0) - 0.06; val foot = 0.44
        fun y(a: Double) = 1.2 + 0.155 * a
        rod(0.0, 0.0, 0.0, 0.0, 0.08, 0.0, foot, foot, BLACK, 12); rod(0.0, 0.0, 0.0, 0.0, 0.78, 0.0, 0.34, 0.18, STEEL, 10, bare = true); rod(0.0, 0.78, 0.0, 0.0, 0.92, 0.0, 0.25, 0.25, BLACK, 10)
        for (s in BOTH) side(minOf(s * 0.14, s * 0.21), maxOf(s * 0.14, s * 0.21), RUST, -0.26 to 0.92, 0.22 to 0.92, 0.12 to 1.36, -0.16 to 1.36)
        box(-0.49, -0.3, 0.98, 1.3, -0.15, 0.15, BLACK); rod(-0.34, y(-0.34), 0.0, 0.47, y(0.47), 0.0, 0.13, 0.11, STEEL, 12); rod(-0.24, 1.37, 0.0, 0.48, 1.48, 0.0, 0.06, 0.06, PALE, 8)
        for (s in BOTH) front(0.26, 0.32, GREEN, s * 0.17 to 0.86, s * w to 0.96, s * w to oh - 0.34, s * w * 0.76 to oh - (if (s > 0) 0.14 else 0.0), s * 0.17 to oh - (if (s > 0) 0.06 else 0.0))
        box(0.26, 0.32, 1.56, oh - 0.1, -0.17, 0.17, GREEN)
        trim {
            // its barrel reaches out over the edge
            rod(0.47, y(0.47), 0.0, 1.3, y(1.3), 0.0, 0.11, 0.08, STEEL, 12); rod(1.18, y(1.18), 0.0, 1.36, y(1.36), 0.0, 0.115, 0.115, BLACK, 12)
            for (i in 0..7) (i * PI / 4).let { t -> rod(foot * 0.88 * cos(t), 0.08, foot * 0.88 * sin(t), foot * 0.88 * cos(t), 0.12, foot * 0.88 * sin(t), 0.03, 0.03, RUST, 5, bare = true) }
            rod(-0.1, 1.1, 0.21, -0.1, 1.1, 0.33, 0.02, 0.02, BLACK, 4); rod(-0.1, 1.1, 0.33, -0.1, 1.1, 0.36, 0.13, 0.13, BLACK, 10)
            // its rounds, ready on the boards behind it
            for (i in 0..2) round(-len - 0.3, wid - 0.15 - i * 0.16, 0.0, 0.06, 0.44, BRASS, STEEL); crate(-len - 0.36, -wid + 0.2, 0.0, 0.3, 0.44, 0.22, GREEN, STEEL)
        }
    }

    // ---------- carts and wagons; their own colours first: 0 boards, 1 dark, 2 pale boards, 3 iron, then canvas and brass

    /** A cart that broke its back, 1" high: its tail on the one wheel left, the boards snapped off; its front, the shafts and the other wheel lie before it and are drawn only. */
    fun Maker.brokenCart() {
        val wood = 0; val dark = 1; val pale = 2; val iron = 3; val sack = 4
        fun floor(a: Double) = 0.47 - (a + 0.9) * 0.25                       // the bed slopes down to the break
        for (i in 0..4) { val c = -0.34 + i * 0.136; val e = listOf(0.62, 0.8, 0.5, 0.86, 0.68)[i]; side(c, c + 0.122, if (i % 2 == 0) wood else pale, -0.92 to floor(-0.92), e to floor(e), e to floor(e) + 0.05, -0.92 to floor(-0.92) + 0.05) }
        for (a in listOf(-0.8, -0.1)) box(a, a + 0.1, floor(a) - 0.13, floor(a + 0.1) - 0.002, -0.36, 0.36, dark)
        for (s in BOTH) { val c0 = minOf(s * 0.35, s * 0.39); val c1 = maxOf(s * 0.35, s * 0.39); val e = if (s < 0) 0.5 else 0.1
            side(c0, c1, pale, -0.92 to floor(-0.92), e to floor(e), e - 0.1 to floor(e) + 0.16, -0.92 to floor(-0.92) + 0.17); side(c0, c1, wood, -0.92 to floor(-0.92) + 0.2, e - 0.3 to floor(e - 0.3) + 0.2, e - 0.2 to floor(e - 0.2) + 0.36, -0.92 to floor(-0.92) + 0.38)
            for (a in listOf(-0.9, -0.3)) box(a, a + 0.06, floor(a), floor(a) + 0.44, minOf(s * 0.39, s * 0.42), maxOf(s * 0.39, s * 0.42), dark) }
        box(-0.97, -0.92, 0.4, 0.82, -0.36, 0.36, wood); for (s in BOTH) box(-0.98, -0.92, 0.4, 1.0, minOf(s * 0.36, s * 0.43), maxOf(s * 0.36, s * 0.43), dark)
        rod(-0.45, 0.28, -0.44, -0.45, 0.16, 0.47, 0.04, 0.04, dark, 6)
        wheel(-0.45, 0.36, -0.455, 0.36, 0.08, iron, dark, uc = -1.0, spoked = true)
        trim {
            // the front end, thrown clear: its boards, the beam across them and the shafts
            val a = len + 0.16
            for (i in 0..3) beam(a + 0.04 * ((i * 3) % 4), 0.12 + i * 0.14, a + 0.62, 0.02 + i * 0.14, 0.12, 0.0, listOf(0.05, 0.16), if (i % 2 == 0) wood else pale, 0.05)
            beam(a + 0.58, -0.1, a + 0.7, 0.56, 0.08, 0.0, listOf(0.24, 0.24), dark)
            for (c in listOf(0.0, 0.42)) rod(a + 0.66, 0.16, c, a + 1.36, 0.03, c - 0.16, 0.035, 0.025, pale, 6)
            wheel(0.3, 0.05, wid + 0.44, 0.36, 0.08, iron, dark, uc = 0.0, uh = 1.0, spoked = true); stick(a - 0.1, -0.5, a + 0.34, -0.3, 0.0, 0.025, wood); stick(0.6, -wid - 0.2, 1.0, -wid - 0.1, 0.0, 0.03, dark)
            // sacks that slid off
            rod(0.55, 0.11, 0.12, 0.84, 0.1, 0.18, 0.12, 0.1, sack, 8); rod(a + 0.1, 0.1, -0.4, a + 0.3, 0.1, -0.66, 0.1, 0.12, sack, 8)
            keg(-0.35, -wid - 0.42, 0.0, 0.14, 0.34, wood, iron)
        }
    }

    /** What was in a wagon. */
    enum class Load { SHELLS, STORES, TOOLS }

    /**
     * A wagon on its side, hollow: each length of it that the cells hold, its broken end open, its floor and wheels to one side and its roof to the other. The door in the side that is on top is open, so the
     * load inside is seen from above too. Lying so, its axles stand upright.
     */
    fun Maker.wagon(oh: Double, load: Load) {
        val row = own.map { it.first }.distinct().sorted(); val runs = ArrayList<MutableList<Double>>()
        for (a in row) if (runs.isEmpty() || a - runs.last().last() > 1.5) runs += mutableListOf(a) else runs.last() += a
        for (r in runs) if (r.first() > -len + 1) half(r.first() - 0.5, r.last() + 0.5, oh, load) else half(r.last() + 0.5, r.first() - 0.5, oh, load)
        // thrown out through the break and over the ground beside it
        trim {
            val red = 0; val dark = 1; val rust = 2; val board = 5; val brass = 7; val green = 8; val pale = 9; val sack = 10; val steel = 11
            val mid = if (runs.size > 1) (runs[0].last() + runs[1].first()) / 2 else runs[0].last() + 1.15
            stick(mid - 0.5, 0.9, mid + 0.4, 1.3, 0.0, 0.04, board); stick(mid - 0.3, 1.5, mid + 0.5, 1.1, 0.03, 0.04, red); beam(mid - 0.6, -0.6, mid + 0.1, -0.9, 0.16, 0.0, listOf(0.05, 0.05), board); wheel(mid + 0.1, 0.07, -1.5, 0.36, 0.13, rust, 6, uc = 0.0, uh = 1.0)
            when (load) {
                Load.SHELLS -> { for (i in 0..2) lying(mid - 0.5 + i * 0.24, 0.1 + 0.12 * i, 0.0, 0.08, 0.56, 0.9 + 0.5 * i, brass, steel); crate(mid + 0.3, -0.5, 0.0, 0.5, 0.34, 0.24, green, dark); round(mid - 0.5, -0.1, 0.0, 0.08, 0.56, brass, steel); round(mid - 0.3, -0.25, 0.0, 0.08, 0.56, brass, steel) }
                Load.STORES -> { rod(mid - 0.3, 0.22, 0.4, mid + 0.2, 0.22, 0.56, 0.22, 0.22, pale, 10); for (k in listOf(0.2, 0.7)) rod(mid - 0.3 + k * 0.5, 0.22, 0.4 + k * 0.16, mid - 0.25 + k * 0.5, 0.22, 0.416 + k * 0.16, 0.235, 0.235, dark, 10); rod(mid - 0.2, 0.13, -0.3, mid + 0.2, 0.13, -0.4, 0.14, 0.12, sack, 8); crate(mid + 0.4, 0.0, 0.0, 0.36, 0.4, 0.3, pale, dark) }
                Load.TOOLS -> { spade(mid - 0.4, 0.2, 0.0, 0.5, pale, steel); spade(mid - 0.2, 0.0, 0.0, 1.2, pale, steel); stick(mid - 0.1, -0.5, mid + 0.5, -0.3, 0.0, 0.025, pale); beam(mid + 0.4, -0.52, mid + 0.55, -0.1, 0.06, 0.0, listOf(0.06, 0.09, 0.06), steel); crate(mid + 0.5, 0.55, 0.0, 0.34, 0.5, 0.22, green, dark) }
            }
        }
    }

    /** A length of it from its broken end at [from] to its whole one at [to]. */
    private fun Maker.half(from: Double, to: Double, oh: Double, load: Load) {
        val red = 0; val dark = 1; val rust = 2; val inside = 3; val roof = 4; val board = 5; val face = 6; val brass = 7; val green = 8; val pale = 9; val sack = 10; val steel = 11
        val l = abs(to - from); val s = if (to > from) 1.0 else -1.0; val k = if (s < 0) 0.0 else 0.12
        val end = l - 0.22; val top = oh - 0.05; val b0 = -1.2 + k; val b1 = 1.5 - k
        fun a(t: Double) = from + s * t
        fun slab(t0: Double, t1: Double, y0: Double, y1: Double, c0: Double, c1: Double, n: Int) = box(minOf(a(t0), a(t1)), maxOf(a(t0), a(t1)), y0, y1, c0, c1, n)
        // the side it lies on, the whole end, and the floor standing up, all boards snapped at the break
        slab(0.24, end, 0.0, 0.06, b0 + 0.1, b1 - 0.02, inside); slab(end - 0.1, end, 0.06, top - 0.1, b0 + 0.1, b1 - 0.08, red); slab(end, end + 0.03, 0.5, 0.68, b0 + 0.2, b1 - 0.2, dark); slab(end, end + 0.03, oh - 0.9, oh - 0.72, b0 + 0.2, b1 - 0.2, dark)
        for (i in 0..4) { val h = 0.02 + i * (top - 0.12) / 5; slab(0.04 + 0.2 * ((i * 3 + 1) % 4) / 4, end, h, h + (top - 0.12) / 5 - 0.03, b0, b0 + 0.1, if (i % 2 == 0) board else red) }
        val rip = if (l > 5) 1.1 else if (l > 3.5) 0.6 else 0.3
        slab(0.34 + rip, end - 0.1, 0.06, top - 0.1, b1 - 0.08, b1 - 0.001, inside)                                                                             // the lining of its roof
        // the side on top: boards, with the door open over the load
        val d0 = l * 0.36; val d1 = d0 + minOf(1.3, l * 0.38); val w = (b1 - b0) / 6
        for (i in 0..5) { val c = b0 + i * w; val t0 = 0.03 + 0.24 * ((i * 5 + (if (s < 0) 2 else 0)) % 4) / 4
            if (i in 1..4) { slab(t0, d0, top - 0.1, top, c, c + w - 0.03, red); slab(d1, end, top - 0.1, top, c, c + w - 0.03, red) } else slab(t0, end, top - 0.1, top, c, c + w - 0.03, red) }
        for (t in listOf(d0 - 0.08, d1)) slab(t, t + 0.08, top, oh - 0.01, b0 + w, b1 - w, dark)
        if (d1 + 0.7 < end) slab(d1 + 0.12, minOf(end, d1 + 0.12 + (d1 - d0) * 0.9), top, oh, b0 + w, b1 - w - 0.02, board)                            // the door, slid back
        else slab(d0 - 0.2, d0 - 0.1, top, oh, b0 + 0.02, b1 - 0.02, dark)
        // the curve of its roof, torn back from the break
        fun roofed(t0: Double, t1: Double, vararg of: Pair<Double, Double>) = front(minOf(a(t0), a(t1)), maxOf(a(t0), a(t1)), roof, *of)
        roofed(0.95 + rip, end, b1 to 0.0, b1 + 0.2 to 0.12, b1 + 0.34 to 0.7, b1 + 0.38 to oh * 0.5, b1 + 0.34 to oh - 0.75, b1 + 0.2 to oh - 0.2, b1 to top - 0.02)
        roofed(0.45 + rip, 0.95 + rip, b1 to 0.0, b1 + 0.2 to 0.12, b1 + 0.34 to 0.7, b1 + 0.37 to oh * 0.42, b1 to oh * 0.55)
        // its frame, and the wheels on their axles
        for (h in listOf(0.75, oh - 1.0)) slab(0.15, end, h, h + 0.2, b0 - 0.22, b0, dark)
        val axles = if (l > 5) listOf(0.95, 1.9, 4.2, 5.15) else if (l > 3.5) listOf(0.9, 1.75, 3.1) else if (l > 2.5) listOf(1.05, 2.1) else listOf(1.1)
        for ((i, t) in axles.withIndex()) {
            rod(a(t), 0.2, b0 - 0.42, a(t), oh - 0.2, b0 - 0.42, 0.06, 0.06, rust, 6); rod(a(t), 0.35, b0 - 0.4, a(t), 0.48, b0 - 0.4, 0.36, 0.36, rust, 12)
            if ((i + load.ordinal) % 3 != 1) wheel(a(t), oh - 0.42, b0 - 0.4, 0.36, 0.13, rust, face, uc = 0.0, uh = 1.0)
            slab(t - 0.07, t + 0.07, 0.95, oh - 1.0, b0 - 0.16, b0, dark)
        }
        for (h in listOf(0.85, oh - 0.9)) { rod(a(end), h, b0 - 0.1, a(l - 0.08), h, b0 - 0.1, 0.05, 0.05, dark, 6); rod(a(l - 0.08), h, b0 - 0.1, a(l - 0.02), h, b0 - 0.1, 0.13, 0.13, rust) }            // its buffers
        // the load, slid down onto the side it lies on
        val y = 0.06; val m = (d0 + d1) / 2
        when (load) {
            Load.SHELLS -> {
                crate(a(m - 0.3), -0.5, y, 0.6, 0.5, 0.4, pale, dark); crate(a(m - 0.28), -0.46, y + 0.415, 0.5, 0.4, 0.3, green, dark)
                for (i in 0..2) for (j in 0..1) round(a(m + 0.05 + 0.2 * i), 0.1 + 0.2 * j, y, 0.085, 0.62, brass, steel)
                lying(a(0.62), 0.5, y, 0.085, 0.6, if (s > 0) 2.9 else 0.3, brass, steel); if (l > 2.5) { keg(a(end - 0.5), 0.9, y, 0.24, 0.6, pale, dark); crate(a(end - 0.5), -0.3, y, 0.5, 0.7, 0.5, pale, dark) }
            }
            Load.STORES -> {
                keg(a(m), -0.5, y, 0.26, 0.64, pale, dark); keg(a(m + 0.4), 0.05, y, 0.26, 0.64, pale, dark); rod(a(m - 0.5), y + 0.26, 0.45, a(m + 0.1), y + 0.26, 0.6, 0.26, 0.26, pale, 10)
                rod(a(0.4), y + 0.15, -0.2, a(0.8), y + 0.15, -0.05, 0.16, 0.13, sack, 8); rod(a(0.5), y + 0.15, 0.3, a(0.85), y + 0.15, 0.2, 0.15, 0.14, sack, 8); if (l > 2.5) { crate(a(end - 0.5), 0.6, y, 0.6, 0.6, 0.6, pale, dark); crate(a(end - 0.45), -0.4, y, 0.5, 0.5, 0.4, pale, dark); crate(a(end - 0.5), 0.55, y + 0.615, 0.5, 0.5, 0.34, green, dark) }
            }
            Load.TOOLS -> {
                // a bench on its side, racks of spades and picks, long boxes of rifles
                slab(m - 0.5, m + 0.5, y, y + 0.7, 0.96, 1.04, pale); for (t in listOf(m - 0.44, m + 0.36)) slab(t, t + 0.08, y, y + 0.08, 0.5, 0.96, pale)
                crate(a(m), -0.55, y, 1.0, 0.36, 0.3, green, dark); crate(a(m - 0.1), -0.5, y + 0.315, 0.9, 0.3, 0.24, green, dark)
                for (i in 0..2) { rod(a(1.1 + 0.3 * i), y + 0.02, -0.5, a(1.2 + 0.3 * i), 1.3, -0.86, 0.03, 0.03, pale, 4); rod(a(1.2 + 0.3 * i), 1.28, -0.86, a(1.21 + 0.3 * i), 1.55, -0.94, 0.09, 0.06, steel, 4) }
                for (t in listOf(1.0, 1.6)) crate(a(t), 0.1, y, 0.44, 0.5, 0.34, pale, dark); keg(a(end - 0.5), 0.5, y, 0.26, 0.64, rust, dark); keg(a(end - 0.5), -0.2, y, 0.26, 0.64, rust, dark); lying(a(0.6), -0.5, y, 0.085, 0.6, if (s > 0) 2.6 else 0.5, brass, steel)
            }
        }
    }

    // ---------- machines of a factory

    /** A smelting furnace: a brick hearth with its mouth aglow, a hood and the stub of a flue, a ladle tipped before it. */
    fun Maker.furnace(oh: Double) {
        val b = -len + 0.08; val e = 0.45
        sloped(0.0, listOf(b, e, -0.9, 0.9), 0.2, listOf(b, e, -0.9, 0.9), BLACK)
        sloped(0.2, listOf(b + 0.06, e - 0.06, -0.84, 0.84), 1.14, listOf(b + 0.06, e - 0.06, -0.84, 0.84), BRICK)
        sloped(1.14, listOf(b + 0.02, e - 0.02, -0.88, 0.88), 1.22, listOf(b + 0.02, e - 0.02, -0.88, 0.88), RUST); sloped(1.22, listOf(b + 0.1, e - 0.1, -0.8, 0.8), 1.66, listOf(b + 0.55, e - 0.5, -0.36, 0.36), STEEL)
        val m = (b + e) / 2 + 0.03; rod(m, 1.6, 0.0, m, oh - 0.08, 0.0, 0.27, 0.25, BRICK, 10); rod(m, oh - 0.08, 0.0, m, oh, 0.0, 0.3, 0.3, RUST, 10)
        for (c in listOf(-0.84, 0.0, 0.84)) for (x in listOf(b + 0.02, e - 0.08)) if (c != 0.0 || x < 0) box(x, x + 0.08, 0.2, 1.14, minOf(c, c * 1.06) - 0.03, maxOf(c, c * 1.06) + 0.03, RUST)        // iron that holds its bricks
        // the ladle on its stand, and moulds
        for (s in BOTH) box(0.98, 1.06, 0.0, 0.62, minOf(s * 0.4, s * 0.48), maxOf(s * 0.4, s * 0.48), RUST); rod(1.02, 0.56, -0.46, 1.02, 0.56, 0.46, 0.025, 0.025, PALE, 6)
        rod(0.92, 0.34, 0.0, 1.14, 0.86, 0.0, 0.2, 0.28, STEEL, 10)
        for (i in 0..1) crate(0.62 + i * 0.05, -0.62 - i * 0.02, i * 0.13, 0.3, 0.4, 0.13, if (i == 0) STEEL else RUST, PALE)
        trim {
            val f = e - 0.06; front(f, f + 0.02, BLACK, -0.42 to 0.3, 0.42 to 0.3, 0.42 to 0.7, 0.26 to 0.94, -0.26 to 0.94, -0.42 to 0.7); front(f + 0.02, f + 0.035, EMBER, -0.34 to 0.34, 0.34 to 0.34, 0.34 to 0.66, 0.2 to 0.84, -0.2 to 0.84, -0.34 to 0.66)
            for (c in listOf(-0.2, 0.0, 0.2)) box(f + 0.035, f + 0.06, 0.34, 0.74, c - 0.02, c + 0.02, BLACK); rod(1.125, 0.825, 0.0, 1.135, 0.848, 0.0, 0.23, 0.23, EMBER, 10)
            for (i in 0..6) { val a = -1.0 + 0.28 * i; val c = wid + 0.22 + 0.16 * ((i * 3) % 4) / 3; rod(a, 0.0, c, a + 0.04, 0.14 + 0.05 * (i % 3), c, 0.17, 0.05, if (i % 3 == 1) RUST else BLACK, 5) }          // slag
            spade(-0.6, -wid - 0.3, 0.0, 0.1, WOOD, PALE); crate(0.6, -wid - 0.36, 0.0, 0.44, 0.4, 0.24, WOOD, CANVAS); stick(1.3, 0.55, 1.42, -0.4, 0.0, 0.025, PALE)
        }
    }

    /** A steam engine torn from its belts: a bed, the cylinder, a crank and a great flywheel. */
    fun Maker.engine(oh: Double) {
        box(-len + 0.06, len - 0.06, 0.0, 0.16, -0.94, 0.94, BRICK); box(-len + 0.2, len - 0.2, 0.16, 0.5, -0.5, 0.16, GREEN)
        rod(-1.66, 0.86, -0.17, -0.5, 0.86, -0.17, 0.34, 0.34, GREEN, 12); for (a in listOf(-1.74, -0.52)) rod(a, 0.86, -0.17, a + 0.1, 0.86, -0.17, 0.4, 0.4, BRASS, 12); box(-1.5, -0.68, 1.16, 1.4, -0.34, 0.0, STEEL)
        rod(-1.1, 1.4, -0.17, -1.1, oh - 0.1, -0.17, 0.07, 0.07, RUST, 8); rod(-0.42, 0.86, -0.17, 0.35, 0.86, -0.17, 0.05, 0.05, PALE, 8); box(0.22, 0.44, 0.5, 1.0, -0.3, -0.04, RUST)
        val a = 0.94; val h = 1.0; rod(0.4, 0.86, -0.17, a, 1.24, -0.17, 0.055, 0.055, PALE, 6)
        for (c in listOf(-0.44, 0.06)) box(a - 0.14, a + 0.14, 0.5, h + 0.14, c - 0.08, c + 0.08, GREEN)
        rod(a, h, -0.54, a, h, 0.8, 0.07, 0.07, PALE, 8); rod(a, h, -0.24, a, h, -0.1, 0.3, 0.3, STEEL, 10)
        wheel(a, h, 0.52, oh - h, 0.2, STEEL, RUST, spoked = true)
        rod(-0.1, 0.5, -0.32, -0.1, 1.3, -0.32, 0.03, 0.03, PALE, 6); for (s in BOTH) rod(-0.1, 1.3, -0.32, -0.1 + s * 0.16, 1.14, -0.32, 0.055, 0.055, BRASS, 6)                         // its governor
        trim {
            rod(-1.1, oh - 0.16, -0.17, -1.1, oh - 0.13, -0.17, 0.2, 0.2, RUST, 10); rod(-0.68, 1.28, -0.35, -0.68, 1.28, -0.4, 0.09, 0.09, PALE, 10)
            for (x in listOf(-1.6, -0.6, 0.5, 1.5)) rod(x, 0.16, 0.34, x, 0.2, 0.34, 0.05, 0.05, RUST, 6, bare = true)
            crate(-1.3, wid + 0.36, 0.0, 0.5, 0.36, 0.26, WOOD, CANVAS); rod(-0.4, 0.06, wid + 0.4, -0.4, 0.07, wid + 0.4, 0.3, 0.3, BLACK, 12); rod(-0.4, 0.07, wid + 0.4, -0.4, 0.12, wid + 0.4, 0.22, 0.22, CANVAS, 12); can(0.3, wid + 0.3, 0.0, RUST); stick(1.0, -wid - 0.2, 1.5, -wid - 0.34, 0.0, 0.03, PALE)
        }
    }

    /** A run of pipes over the floor, 1" high: two lines on their cradles, flanges, a valve, one length broken. */
    fun Maker.pipes(oh: Double) {
        val e = len - 0.04
        for (a in listOf(-len + 0.7, len - 0.8)) { box(a, a + 0.12, 0.0, 0.16, -0.45, 0.45, BLACK) }
        rod(-e, 0.38, -0.2, e, 0.38, -0.2, 0.22, 0.22, GREEN, 12); var a = -e - 0.03; while (a < e) { rod(a, 0.38, -0.2, minOf(e + 0.03, a + 0.09), 0.38, -0.2, 0.275, 0.275, RUST, 12); a += if (a < 0 && a + 1.15 > 0) 1.15 else 1.1 }
        val gap = 0.35
        rod(-e, 0.27, 0.28, gap - 0.5, 0.27, 0.28, 0.13, 0.13, RUST, 10); rod(gap, 0.27, 0.28, e, 0.27, 0.28, 0.13, 0.13, RUST, 10); for (x in listOf(-e + 0.7, gap + 0.3, e - 0.25)) rod(x, 0.27, 0.28, x + 0.07, 0.27, 0.28, 0.17, 0.17, BLACK, 10)
        // the valve, its wheel as high as the piece
        rod(-0.34, 0.55, -0.2, -0.34, oh - 0.05, -0.2, 0.06, 0.05, PALE, 8); rod(-0.34, oh - 0.05, -0.2, -0.34, oh, -0.2, 0.2, 0.2, RUST, 12)
        trim { rod(gap - 0.5, 0.27, 0.28, gap - 0.485, 0.27, 0.28, 0.1, 0.1, BLACK, 8); rod(gap - 0.45, 0.13, wid + 0.3, gap + 0.12, 0.13, wid + 0.16, 0.13, 0.13, RUST, 10); rod(0.9, 0.0, wid + 0.3, 0.9, 0.07, wid + 0.3, 0.22, 0.22, RUST, 12); stick(-1.2, -wid - 0.2, -0.75, -wid - 0.3, 0.0, 0.03, PALE) }
    }
}
