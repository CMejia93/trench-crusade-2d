package tc.engine.sim

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt
import tc.engine.sim.ObstacleShapes.Maker

/**
 * APP-299 (Christian, 2027-01-02: level tops, several kinds, heaps that are not all the same): what the stores on one cell look like: ammunition boxes of three kinds with the lid shut or open,
 * crates of five kinds, shells that never went off in four kinds of heap. Like [WreckShapes] they block sight as they are drawn and stay in their cell; a [Maker.trim] is drawn only.
 *
 * Which kind: what the piece says ([Dress]), else the cell's place, so that cells side by side differ. The tones are in the order `TableMeshes` lists their colours.
 */
internal object StoreShapes {
    private const val OLIVE = 0
    private const val OLIVE_LID = 1
    private const val PINE = 2
    private const val PALE = 3
    private const val BATTEN = 4
    private const val IRON = 5
    private const val ROPE = 6
    private const val BRASS = 7
    private const val STEEL = 8
    private const val DARK = 9
    private const val STRAW = 10
    private const val RUST = 11
    private const val GLASS = 14
    private const val BAND = 15
    private const val OAK = 16
    /** The tones that are wood, rope or straw; the others are metal. */
    val WOODEN = setOf(PINE, PALE, BATTEN, ROPE, STRAW, OAK)
    private val BOTH = listOf(-1.0, 1.0)

    /** Draws the cell [from] (its twin's, on the far half of a mirrored table) of a piece drawn as [dress]; false for a look that is not one of the stores. */
    fun Maker.stores(look: Look, oh: Double, from: Pos, dress: Dress?): Boolean {
        val k = from.x + 2 * from.y; val j = cellHash(from.x, from.y, 7)
        when (look) {
            Look.AMMO -> when (dress) {
                Dress.ROUNDS -> ammo(oh, 0, false); Dress.ROUNDS_OPEN -> ammo(oh, 0, true); Dress.GRENADES -> ammo(oh, 1, false); Dress.GRENADES_OPEN -> ammo(oh, 1, true)
                Dress.SHELL_BOXES -> ammo(oh, 2, false); Dress.SHELL_BOXES_OPEN -> ammo(oh, 2, true)
                else -> ammo(oh, k % 3, k % 2 == 1)
            }
            Look.CRATES -> crates(oh, if (dress in CRATES) CRATES.indexOf(dress) else k % 5, (j * 3).toInt().coerceAtMost(2), dress in CRATES)
            Look.SHELLS -> shells(oh, k % 4)
            else -> return false
        }
        return true
    }
    private val CRATES = listOf(Dress.CRATE, Dress.CRATE_SLATTED, Dress.CRATE_CHEST, Dress.CRATE_OPEN, Dress.CRATE_BANDED)

    // ---------- boxes

    /** An open box: solid up to what is in it, four boards round that, level at [h1]. What is in it goes on [Maker.trim] at the height this gives. */
    private fun Maker.open(a0: Double, a1: Double, c0: Double, c1: Double, h0: Double, h1: Double, n: Int, deep: Double = 0.14, t: Double = 0.05): Double {
        val f = h1 - deep
        box(a0, a1, h0, f, c0, c1, n); box(a0, a1, f, h1, c0, c0 + t, n); box(a0, a1, f, h1, c1 - t, c1, n); box(a0, a0 + t, f, h1, c0 + t, c1 - t, n); box(a1 - t, a1, f, h1, c0 + t, c1 - t, n)
        trim { box(a0 + t, a1 - t, f, f + 0.01, c0 + t, c1 - t, DARK) }
        return f + 0.01
    }
    /** A rope handle at both ends of a box. */
    private fun Maker.handles(a0: Double, a1: Double, c: Double, h: Double, wide: Double) = trim { for ((a, s) in listOf(a0 to -1.0, a1 to 1.0)) box(minOf(a, a + s * 0.025), maxOf(a, a + s * 0.025), h - 0.025, h + 0.025, c - wide / 2, c + wide / 2, ROPE) }

    /** Ammunition boxes stacked [oh] high: 0 steel cans of cartridges, 1 wooden boxes of grenades, 2 long boxes of shells; the top one shut or [open], its lid standing up behind it. */
    private fun Maker.ammo(oh: Double, kind: Int, open: Boolean) {
        val n = maxOf(1, (oh * 2).toInt()); val t = oh / n
        for (i in 0 until n) { val h = i * t; val top = i == n - 1; val m = h + t
            when (kind) {
                0 -> {
                    fun can(c: Double, a: Double) {
                        box(a - 0.34, a + 0.34, h, m - 0.1, c - 0.11, c + 0.11, OLIVE); box(a - 0.355, a + 0.355, m - 0.1, m - 0.02, c - 0.125, c + 0.125, OLIVE_LID); box(a - 0.14, a + 0.14, m - 0.02, m, c - 0.025, c + 0.025, IRON)
                        trim { box(a + 0.34, a + 0.36, m - 0.26, m - 0.12, c - 0.04, c + 0.04, IRON); for (s in BOTH) box(a - 0.2, a + 0.1, h + 0.12, h + 0.17, minOf(c + s * 0.11, c + s * 0.118), maxOf(c + s * 0.11, c + s * 0.118), BAND) }
                    }
                    if (!top) { can(-0.29, 0.03); can(0.0, -0.04); can(0.29, 0.02) } else if (!open) { can(-0.16, -0.05); can(0.13, 0.04) }
                    else {
                        can(-0.25, -0.05)
                        // the open one: a belt of cartridges folded in it, the lid thrown back on its hinge
                        val y = open(-0.34, 0.34, 0.0, 0.28, h, m - 0.2, OLIVE, 0.1, 0.03); box(-0.34, 0.34, m - 0.2, m, 0.28, 0.31, OLIVE_LID)
                        trim { for (k in 0..6) rod(-0.27 + k * 0.09, y + 0.03, 0.05, -0.27 + k * 0.09, y + 0.03, 0.21, 0.03, 0.03, BRASS, 6); for (k in 0..3) rod(0.08 + k * 0.08, y + 0.08, 0.07, 0.08 + k * 0.08, y + 0.08, 0.23, 0.03, 0.02, BRASS, 6) }
                    }
                }
                1 -> {
                    val l = if (i % 2 == 0) 0.43 else 0.37; val w = if (i % 2 == 0) 0.34 else 0.29; val a = if (i % 2 == 0) 0.0 else 0.02; val c = if (i % 2 == 0) 0.02 else -0.02
                    if (top && open) {
                        val y = open(a - l, a + l, c - w, c + w - 0.05, h, m - 0.24, PINE, 0.1); box(a - l, a + l, m - 0.3, m, c + w - 0.05, c + w - 0.01, PALE)
                        trim { for (x in 0..3) for (z in 0..1) { val p = a - l + 0.17 + x * (2 * l - 0.34) / 3; val q = c - w + 0.17 + z * 0.2; rod(p, y, q, p, y + 0.11, q, 0.062, 0.062, OLIVE, 6, bare = true); rod(p, y + 0.11, q, p, y + 0.16, q, 0.025, 0.02, STEEL, 5, bare = true) }
                            for (s in BOTH) box(a + s * l * 0.6 - 0.04, a + s * l * 0.6 + 0.04, m - 0.28, m - 0.02, c + w - 0.07, c + w - 0.05, BATTEN) }
                    } else {
                        box(a - l, a + l, h, m - 0.07, c - w, c + w, PINE); box(a - l - 0.015, a + l + 0.015, m - 0.07, m, c - w - 0.015, c + w + 0.015, PALE)
                        trim { for (s in BOTH) { box(a - 0.05, a + 0.05, m - 0.16, m - 0.075, minOf(c + s * w, c + s * (w + 0.025)), maxOf(c + s * w, c + s * (w + 0.025)), IRON); for (x in listOf(-0.7, 0.7)) box(a + x * l - 0.04, a + x * l + 0.04, h + 0.02, m - 0.08, minOf(c + s * w, c + s * (w + 0.02)), maxOf(c + s * w, c + s * (w + 0.02)), BATTEN) } }
                    }
                    handles(a - l, a + l, c, h + t * 0.45, 0.26)
                }
                else -> {
                    fun long(c: Double, w: Double) {
                        box(-0.46, 0.46, h, m - 0.06, c - w, c + w, OLIVE); box(-0.47, 0.47, m - 0.06, m, c - w - 0.012, c + w + 0.012, OLIVE_LID)
                        trim { for (x in listOf(-0.28, 0.28)) for (s in BOTH) box(x - 0.035, x + 0.035, m - 0.18, m - 0.065, minOf(c + s * w, c + s * (w + 0.014)), maxOf(c + s * w, c + s * (w + 0.014)), IRON) }
                    }
                    if (!top) { long(-0.225, 0.2); long(0.225, 0.2) } else if (!open) long(0.02, 0.24)
                    else {
                        val y = open(-0.46, 0.46, -0.3, 0.14, h, m - 0.14, OLIVE, 0.16)
                        trim { for (z in 0..2) { val c = -0.19 + z * 0.11; rod(-0.38, y + 0.05, c, 0.12, y + 0.05, c, 0.05, 0.05, BRASS, 6); rod(0.12, y + 0.05, c, 0.36, y + 0.05, c, 0.045, 0.01, STEEL, 6, bare = true) } }
                        // its lid leans on it from behind
                        prism(listOf(Corner(-0.45, h, 0.36), Corner(0.45, h, 0.36), Corner(0.45, h, 0.4), Corner(-0.45, h, 0.4)), listOf(Corner(-0.45, m, 0.15), Corner(0.45, m, 0.15), Corner(0.45, m, 0.19), Corner(-0.45, m, 0.19)), OLIVE_LID)
                    }
                }
            }
        }
    }

    /** One crate on a rectangle, from [h0] to [h1], of the kind 0 framed, 1 slatted, 2 a long chest with iron corners, 3 open, its bottles in straw, 4 bound with iron. */
    private fun Maker.crate(a0: Double, a1: Double, c0: Double, c1: Double, h0: Double, h1: Double, kind: Int) {
        val t = h1 - h0; val a = (a0 + a1) / 2; val c = (c0 + c1) / 2; val o = 0.02
        fun ring(y0: Double, y1: Double, n: Int, out: Double = 0.0) = box(a0 - out, a1 + out, y0, y1, c0 - out, c1 + out, n)
        fun faces(x0: Double, x1: Double, y0: Double, y1: Double, n: Int, out: Double) { box(x0, x1, y0, y1, c0 - out, c0, n); box(x0, x1, y0, y1, c1, c1 + out, n) }
        fun ends(z0: Double, z1: Double, y0: Double, y1: Double, n: Int, out: Double) { box(a0 - out, a0, y0, y1, z0, z1, n); box(a1, a1 + out, y0, y1, z0, z1, n) }
        when (kind) {
            0 -> {
                ring(h0 + 0.08, h1 - 0.08, PINE); ring(h0, h0 + 0.08, BATTEN, o); ring(h1 - 0.08, h1, PALE, o)
                trim {
                    val w = 0.07; for (x in listOf(a0, a1 - w)) faces(x, x + w, h0 + 0.08, h1 - 0.08, BATTEN, o); for (z in listOf(c0, c1 - w)) ends(z, z + w, h0 + 0.08, h1 - 0.08, BATTEN, o)
                    for ((z, s) in listOf(c0 to -1.0, c1 to 1.0)) { val of = listOf(a0 + w to h0 + 0.08, a0 + w to h0 + 0.17, a1 - w to h1 - 0.08, a1 - w to h1 - 0.17); side(minOf(z, z + s * 0.014), maxOf(z, z + s * 0.014), BATTEN, *of.toTypedArray()) }
                }
            }
            1 -> {
                val n = maxOf(2, (t / 0.24).toInt()); val each = (t - 0.05) / n
                box(a0 + 0.02, a1 - 0.02, h0, h1 - 0.05, c0 + 0.02, c1 - 0.02, DARK); for (i in 0 until n) ring(h0 + i * each, h0 + (i + 0.72) * each, if (i % 2 == 0) PINE else PALE)
                // boards across its top, level
                for (i in 0..2) { val w = (a1 - a0) / 3; box(a0 + i * w + (if (i == 0) 0.0 else 0.015), a0 + (i + 1) * w - (if (i == 2) 0.0 else 0.015), h1 - 0.05, h1, c0, c1, if (i == 1) PALE else PINE) }
                trim { for (x in listOf(a0 + 0.03, a1 - 0.1)) faces(x, x + 0.07, h0, h1 - 0.05, BATTEN, o) }
            }
            2 -> {
                ring(h0, h1 - 0.1, OAK); ring(h1 - 0.1, h1, BATTEN, 0.012)
                trim { for (x in listOf(a0 + (a1 - a0) * 0.2, a1 - (a1 - a0) * 0.2)) faces(x - 0.035, x + 0.035, h0, h1 - 0.1, IRON, o); box(a - 0.05, a + 0.05, h1 - 0.2, h1 - 0.04, c0 - 0.03, c0 - 0.012, BRASS)
                    for (x in listOf(a0, a1 - 0.06)) for (y in listOf(h0, h1 - 0.17)) faces(x, x + 0.06, y, y + 0.07, IRON, 0.012) }
                handles(a0, a1, c, h0 + t * 0.55, minOf(0.26, (c1 - c0) * 0.5))
            }
            3 -> {
                val y = open(a0, a1, c0, c1, h0, h1, PINE, 0.13, 0.06)
                trim {
                    box(a0 + 0.06, a1 - 0.06, y, y + 0.06, c0 + 0.06, c1 - 0.06, STRAW)
                    val nx = maxOf(2, ((a1 - a0 - 0.2) / 0.19).toInt()); val nz = maxOf(1, ((c1 - c0 - 0.2) / 0.19).toInt())
                    for (i in 0 until nx) for (k in 0 until nz) if ((i * 2 + k * 3) % 5 != 4) { val p = a0 + 0.06 + (i + 0.5) * (a1 - a0 - 0.12) / nx; val q = c0 + 0.06 + (k + 0.5) * (c1 - c0 - 0.12) / nz; rod(p, y + 0.06, q, p, y + 0.1, q, 0.055, 0.02, GLASS, 6, bare = true); rod(p, y + 0.1, q, p, y + 0.119, q, 0.02, 0.02, BAND, 5, bare = true) }
                    for (x in listOf(a0 + 0.02, a1 - 0.09)) faces(x, x + 0.07, h0, h1 - 0.02, BATTEN, o); ends(c - 0.14, c + 0.14, h0 + t * 0.6, h0 + t * 0.6 + 0.07, BATTEN, o)
                }
            }
            else -> {
                ring(h0, h1 - 0.02, PINE)
                // two iron bands right round it, and its lid's planks between them
                val w = (a1 - a0) * 0.16; for (s in BOTH) box(a + s * (a1 - a0) * 0.27 - w / 2, a + s * (a1 - a0) * 0.27 + w / 2, h0, h1 - 0.005, c0 - 0.012, c1 + 0.012, IRON)
                box(a - (a1 - a0) * 0.18, a + (a1 - a0) * 0.18, h1 - 0.02, h1, c0 + 0.03, c1 - 0.03, PALE)
                trim { ends(c0 + 0.02, c1 - 0.02, h0 + t * 0.62, h0 + t * 0.62 + 0.08, BATTEN, o); faces(a - 0.07, a + 0.07, h1 - 0.24, h1 - 0.1, BRASS, 0.01) }
            }
        }
    }

    /** Crates [oh] high on one cell, in one of three groups: 0 one on another, 1 a tall stack beside a low crate, 2 two side by side under a third. [alike]: all of the same [kind]. */
    private fun Maker.crates(oh: Double, kind: Int, group: Int, alike: Boolean) {
        /** Nothing stands on an open crate. */
        fun of(i: Int, top: Boolean) = (if (alike) kind else (kind + i * 2) % 5).let { if (it == 3 && !top) 0 else it }
        if (alike && oh <= 1.0) return crate(-0.44, 0.44, if (kind == 2) -0.3 else -0.42, if (kind == 2) 0.3 else 0.42, 0.0, oh, kind)
        when (group) {
            0 -> { val n = maxOf(1, oh.toInt()); for (i in 0 until n) { val k = if (i % 2 == 0) 0.44 else 0.36; crate(-k, k, if (i % 2 == 0) -0.43 else -0.3, if (i % 2 == 0) 0.43 else 0.38, oh * i / n, oh * (i + 1) / n, of(i, i == n - 1)) } }
            1 -> { val n = maxOf(1, oh.toInt()); for (i in 0 until n) crate(if (i % 2 == 0) -0.46 else -0.43, if (i % 2 == 0) 0.14 else 0.1, -0.42, if (i % 2 == 0) 0.42 else 0.34, oh * i / n, oh * (i + 1) / n, of(i, i == n - 1)); crate(0.18, 0.46, -0.3, 0.4, 0.0, oh / n * 0.55, of(1, true)) }
            else -> { val h = oh * 0.52; crate(-0.45, 0.45, -0.45, -0.03, 0.0, h, of(0, false)); crate(-0.43, 0.45, 0.02, 0.45, 0.0, h, of(1, false)); crate(-0.37, 0.35, -0.32, 0.31, h, oh, of(2, true)) }
        }
    }

    // ---------- shells

    /** The case of a shell that never went off, from its foot to its mouth, rusted through: the mouth reads as a hole. [tone] 0, 1 or 2. */
    private fun Maker.shell(a0: Double, h0: Double, c0: Double, a1: Double, h1: Double, c1: Double, r: Double, tone: Int, hollow: Boolean = true) {
        val l = sqrt((a1 - a0) * (a1 - a0) + (h1 - h0) * (h1 - h0) + (c1 - c0) * (c1 - c0)); val u = (a1 - a0) / l; val v = (h1 - h0) / l; val w = (c1 - c0) / l
        rod(a0, h0, c0, a1, h1, c1, r, r, RUST + tone, 8)
        trim {
            fun at(d: Double) = Triple(a0 + u * d, h0 + v * d, c0 + w * d)
            val (p, q, s) = at(l * 0.16); val (x, y, z) = at(l * 0.24); rod(p, q, s, x, y, z, r + 0.008, r + 0.008, BAND, 8)                // its driving band
            if (hollow) { val (i, j, k) = at(l + 0.006); rod(a1, h1, c1, i, j, k, r * 0.74, r * 0.74, DARK, 8, bare = true) }
        }
    }
    /** One that lies on [h], [l] long about ([a], [c]), pointing along [way]. */
    private fun Maker.lying(a: Double, c: Double, h: Double, way: Double, l: Double, r: Double, tone: Int, tip: Double = 0.0) {
        val u = cos(way) * l / 2; val v = sin(way) * l / 2; shell(a - u, h + r, c - v, a + u, h + r + tip, c + v, r, tone)
    }
    /** One that leans, its mouth's rim just [oh] high. */
    private fun Maker.leaning(a0: Double, h0: Double, c0: Double, a1: Double, c1: Double, oh: Double, r: Double, tone: Int) {
        val d = hypot(a1 - a0, c1 - c0); var h1 = oh; repeat(12) { val l = hypot(d, h1 - h0); h1 = oh - r * d / l }
        shell(a0, h0, c0, a1, h1, c1, r, tone)
    }

    /** Shells that never went off, in one of four heaps: 0 stacked and slipping, 1 thrown down anyhow, 2 some still standing, 3 about a great one. */
    private fun Maker.shells(oh: Double, heap: Int) { when (heap) {
        0 -> {
            lying(0.0, -0.31, 0.0, 0.04, 0.8, 0.14, 0); lying(0.02, -0.02, 0.0, -0.05, 0.84, 0.14, 1); lying(-0.02, 0.28, 0.0, 0.07, 0.78, 0.14, 2)
            lying(0.03, -0.16, 0.245, 0.02, 0.8, 0.14, 2); lying(-0.02, 0.14, 0.245, -0.06, 0.78, 0.14, 0); leaning(-0.3, 0.6, 0.06, 0.28, -0.04, oh, 0.13, 1)
        }
        1 -> {
            lying(-0.12, -0.26, 0.0, 0.5, 0.56, 0.12, 1); lying(0.22, 0.02, 0.0, 1.9, 0.62, 0.13, 0); lying(-0.2, 0.2, 0.0, -0.6, 0.54, 0.12, 2); lying(-0.02, -0.08, 0.23, 2.5, 0.66, 0.12, 0)
            lying(0.08, 0.16, 0.24, 0.2, 0.6, 0.12, 1); leaning(-0.14, 0.52, 0.1, 0.16, -0.18, oh, 0.12, 2)
        }
        2 -> {
            shell(-0.24, 0.0, -0.22, -0.24, oh, -0.22, 0.15, 0); shell(0.1, 0.0, -0.28, 0.1, oh * 0.78, -0.28, 0.13, 2); leaning(-0.33, 0.0, 0.32, -0.28, 0.06, oh * 0.88, 0.12, 1)
            lying(0.2, 0.26, 0.0, 0.3, 0.5, 0.12, 0); lying(0.3, 0.0, 0.0, 1.5, 0.3, 0.1, 1)
        }
        else -> {
            shell(-0.12, 0.0, 0.1, -0.12, oh * 0.74, 0.1, 0.25, 0); leaning(0.34, 0.0, 0.2, 0.06, -0.04, oh, 0.12, 1)
            lying(0.0, -0.32, 0.0, 0.06, 0.8, 0.12, 2); lying(0.3, -0.12, 0.0, 1.2, 0.3, 0.1, 1); lying(0.2, 0.37, 0.0, 0.0, 0.44, 0.1, 0)
        }
    } }
}
