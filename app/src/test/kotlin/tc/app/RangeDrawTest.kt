package tc.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import tc.engine.data.GameData
import tc.engine.play.CastView
import tc.engine.play.Option
import tc.engine.play.Prompt
import tc.engine.play.ReachView
import tc.engine.play.TapeEnd
import tc.engine.play.TargetEntry
import tc.engine.play.TargetKind
import tc.engine.play.Targeting
import tc.engine.play.WeaponRange
import tc.engine.sim.Action
import tc.engine.sim.ModelState
import tc.engine.sim.Pos
import tc.engine.sim.Pt

/** MOVE-14: the ranges drawn are those of the mode that is on (MOVE-9), with its own refused climbs (MOVE-13). */
class RangeDrawTest {
    private fun box(n: Int) = listOf(listOf(Pt(0, 0), Pt(n, 0), Pt(n, n), Pt(0, n)))
    private val reach = ReachView(move = box(600), dash = box(1200), moveBlocked = mapOf(Pos(2, 0) to "room"), dashBlocked = mapOf(Pos(4, 0) to "movement"))
    private val p = Prompt.PickAction(ModelState(0, 0, 0, GameData.loadBundled().model("janissary"), Pos(0, 0)), emptyList(), emptyList(), emptyList(),
        moveCells = setOf(Pos(1, 0)), retreatCells = emptySet(), dashCells = setOf(Pos(1, 0), Pos(2, 0), Pos(3, 0)), reach = reach)

    @Test fun onlyTheRangeOfTheModeThatIsOnIsDrawn() {
        assertEquals(listOf(RangeArea(Overlay.MOVE, reach.move)), rangeOf(p, MoveCtl.MOVE)!!.areas)
        assertEquals(listOf(RangeArea(Overlay.DASH, reach.dash)), rangeOf(p, MoveCtl.DASH)!!.areas)
    }

    /** APP-260: with movement off nothing is drawn. */
    @Test fun offDrawsNothing() = assertEquals(null, rangeOf(p, MoveCtl.OFF))

    /** APP-259 (Rulebook p.18, Retreating): getting away takes a Retreat, so it is drawn only with Retreat on, and in its own colour. */
    @Test fun inMeleeOneRangeAtATime() {
        val melee = p.copy(retreatCells = setOf(Pos(5, 5)), reach = reach.copy(retreat = box(300)))
        assertEquals(listOf(Overlay.MOVE), rangeOf(melee, MoveCtl.MOVE)!!.areas.map { it.kind })
        assertEquals(listOf(Overlay.DASH), rangeOf(melee, MoveCtl.DASH)!!.areas.map { it.kind })
        assertEquals(listOf(Overlay.RETREAT), rangeOf(melee, MoveCtl.RETREAT)!!.areas.map { it.kind })
        assertTrue(RangeArea(Overlay.RETREAT, box(1)).color != RangeArea(Overlay.DASH, box(1)).color)
        assertEquals("the Classic layout has no Retreat button", listOf(Overlay.RETREAT, Overlay.MOVE), rangeOf(melee, MoveCtl.MOVE, classic = true)!!.areas.map { it.kind })
    }

    @Test fun aRetreatRangeIsDrawnToo() =
        assertEquals(listOf(Overlay.RETREAT), rangeOf(p.copy(reach = ReachView(retreat = box(300))), MoveCtl.RETREAT)!!.areas.map { it.kind })

    /** Each is marked where it crosses the edge of the range: the side shared with a cell in reach. */
    @Test fun refusedClimbsAreMarkedForTheirMode() {
        assertEquals(listOf(Pt(200, 50)), rangeOf(p, MoveCtl.MOVE)!!.climbs)
        assertEquals(listOf(Pt(400, 50)), rangeOf(p, MoveCtl.DASH)!!.climbs)
        assertEquals("room", blockedClimbs(p, dashOn = false)[Pos(2, 0)])
    }

    /** APP-167: the Long Range mark sits half the range plus the base's radius from the shooter's centre, on the line, and only when the line reaches it. */
    @Test fun theAimLineMarksWhereLongRangeBegins() {
        val a = tc.engine.play.ModelView(0, 'x', "a", true, Pos(2, 5), tc.engine.sim.Status.ACTIVE, 0, 6, false, 0, baseMm = 25, atX = 2.5f, atY = 5.5f)
        val far = aimLine(a, 22.5, 5.5, 19.5, 24, true)
        val mark = far.mark!!
        assertEquals(2.5 + 12.0 + 25 / 50.8, mark.first, 1e-6); assertEquals(5.5, mark.second, 1e-6)
        assertEquals("19.5\" / 24\" · long range", far.label)
        assertEquals(12.0, far.halfRange!!, 1e-9)
        val near = aimLine(a, 9.5, 5.5, 6.5, 24, false)
        assertEquals(null, near.mark)
        assertEquals("6.5\" / 24\"", near.label)
    }

    /** APP-220: one distance at a time: the aim line's when it shows, otherwise the plain line's, to one decimal and with the height. */
    @Test fun anAttackShowsOneDistance() {
        val b = tc.engine.sim.Board(24, 12, List(24 * 12) { tc.engine.sim.Terrain.OPEN }, List(24 * 12) { if (it % 24 >= 18) 3 else 0 })
        fun mv(id: Int, x: Int, y: Int) = tc.engine.play.ModelView(id, 'x', "m$id", id == 0, Pos(x, y), tc.engine.sim.Status.ACTIVE, 0, 6, false, 0, baseMm = 25)
        val view = tc.engine.play.ViewState(1, 4, "I", listOf(mv(0, 2, 5), mv(1, 12, 5), mv(2, 20, 5)), 0, 0, emptyList(), emptyList(), 0)
        assertEquals("9.0\"", sightTag(view, b, 1, null)); assertEquals("9.0\"", sightTag(view, b, 1, RangeDraw(emptyList())))
        assertEquals("17 across and 3 up", "17.3\"", sightTag(view, b, 2, null))
        assertEquals("the aim line says it", null, sightTag(view, b, 1, RangeDraw(emptyList(), aim = aimLine(view.models[0], 12.5, 5.5, 9.0, 24, false))))
        assertEquals("nothing is armed", null, sightTag(view, b, null, null))
    }

    /** APP-205: the ruler ends with the height the model would stand at where the last ghost in reach is. */
    @Test fun theRulerSaysTheHeightOfTheLastGhost() = tc.engine.i18n.Tr.with(tc.engine.i18n.Lang.EN) {
        val b = tc.engine.sim.Board(12, 6, List(72) { tc.engine.sim.Terrain.OPEN }, List(72) { when (it % 12) { in 4..5 -> 3; in 8..9 -> -3; else -> 0 } })
        val m = tc.engine.play.ModelView(0, 'x', "a", true, Pos(1, 2), tc.engine.sim.Status.ACTIVE, 0, 6, false, 0, baseMm = 25, atX = 1.5f, atY = 2.5f)
        fun ruler(vararg x: Int): String {
            val paths = tc.engine.play.GhostPaths({ p, dash -> tc.engine.play.PathView(p, p.map { false }, listOf(Pt(150, 250)) + p, p.map { 100 }, 560, 800, emptyList(), emptyList(), dash, Action.Move(p.last().cell, p.last(), p.dropLast(1)), true) }, { _, _ -> emptyList() })
            var path = paths.tap(null, Pt(x[0] * 100 + 50, 250), false)
            for (q in x.drop(1)) path = paths.tap(path, Pt(q * 100 + 50, 250), false)
            return PathDraw(m, path!!, b).ruler
        }
        assertEquals("5.6 of 8 · height 3\"", ruler(4))
        assertEquals("5.6 of 8 · height -3\"", ruler(9))
        assertEquals("5.6 of 8 · height 0\"", ruler(2))
        assertEquals("the last of several", "5.6 of 8 · height -3\"", ruler(4, 8))
        // a dragged Retreat says the same
        val g = tc.engine.play.DragSnap(Pos(4, 2), 4.5f, 2.5f, 2.5f, 8f, 0.5f)
        assertEquals("2.5 of 8 · height 3\"", dragRuler(b, g, m))
    }

    // ---------- APP-189: the reach rings ----------
    private val me = tc.engine.play.ModelView(0, 'x', "a", true, Pos(2, 5), tc.engine.sim.Status.ACTIVE, 0, 6, false, 0, baseMm = 25, atX = 2.5f, atY = 5.5f)
    private val guns = p.copy(ranges = listOf(WeaponRange("rifle", "Rifle", 24), WeaponRange("grenade", "Grenade", 8), WeaponRange("musket", "Musket", 24), WeaponRange("gun-battery-0", "Gun battery", 48, Pt(1100, 600))))
    private val shot = Option(Action.Shoot(1, "musket"), "Musket", null, 1, "Musket", 24)

    @Test fun everyWeaponHasItsRingAndEqualRangesShareOne() {
        val rings = reachRings(Targeting(TargetKind.ATTACKS, emptyList()), guns, emptyList(), me)
        assertEquals(listOf("Rifle · Musket 24\"", "Grenade 8\"", "Gun battery 48\""), rings.map { it.label })
        assertEquals(24 + 25 / 50.8f, rings[0].r, 1e-4f); assertEquals(12 + 25 / 50.8f, rings[0].half!!, 1e-4f)
        assertEquals("a battery's is round the battery", listOf(11f, 6f, 48 + 50 / 50.8f), rings[2].let { listOf(it.cx, it.cy, it.r) })
        assertEquals("each its own colour", 3, rings.map { it.color }.distinct().size)
    }

    @Test fun onceAWeaponIsChosenOnlyItsRingStays() {
        val open = Targeting(TargetKind.ATTACKS, listOf(TargetEntry(1, options = listOf(shot))))
        val all = reachRings(open, guns, emptyList(), me); val one = reachRings(open.pick(1), guns, emptyList(), me).single()
        assertEquals("Musket 24\"", one.label); assertEquals("in the colour it had", all[0].color, one.color)
        // APP-203: the Eye view's crosshair is judged by the same ranges
        assertEquals(guns.ranges, eyeReaches(open, guns, emptyList()))
        assertEquals(listOf("musket"), eyeReaches(open.pick(1), guns, emptyList()).map { it.id })
    }

    @Test fun aChargeAndTheSpellsWithARangeHaveOneToo() {
        val charge = reachRings(Targeting(TargetKind.CHARGE, emptyList()), guns, emptyList(), me).single()
        assertEquals(12, charge.range); assertEquals("no Long Range for a Charge", null, charge.half)
        val casts = guns.copy(casts = listOf(CastView(Action.Cast("puppet-master", 1, 0), "Puppet Master", 0, reach = 12), CastView(Action.Cast("puppet-master", 2, 0), "Puppet Master", 0, reach = 12),
            CastView(Action.Cast("burning-inferno", 1, 1), "Burning Inferno", 1, range = 36, reach = 36), CastView(Action.Cast("aim", -1, 0), "Aim", 0)))
        val spells = reachRings(Targeting(TargetKind.CASTS, emptyList()), casts, emptyList(), me)
        assertEquals(listOf(12, 36), spells.map { it.range }); assertEquals(1, spells[0].names.size)
        assertEquals("Long Range only for the one that makes a Ranged Attack", listOf(false, true), spells.map { it.half != null })
    }

    @Test fun ringLabelsStayInTheFreeScreenAndApart() {
        fun ring(r: Float) = (0..96).map { val q = 2 * Math.PI * it / 96; Offset(200f + r * Math.cos(q).toFloat(), 300f + r * Math.sin(q).toFloat()) }
        val free = Rect(0f, 100f, 400f, 500f)
        val at = ringLabels(listOf(ring(100f), ring(105f), ring(2000f)), listOf(40f, 40f, 40f), free, 26f)
        assertEquals(400f, at[0]!!.y, 0.5f)
        assertTrue("clear of the first: $at", at[1]!!.let { b -> Math.abs(b.x - at[0]!!.x) >= 80f || Math.abs(b.y - at[0]!!.y) >= 26f })
        assertEquals("none of it shows", null, at[2])
    }

    // ---------- APP-190: the measuring tape ----------
    private val board = tc.engine.sim.Board(40, 12, List(40 * 12) { tc.engine.sim.Terrain.OPEN }, List(40 * 12) { if (it % 40 >= 30) 3 else 0 })
    private fun point(x: Double, y: Double) = TapeEnd.of(x, y, Pos(x.toInt(), y.toInt()), board)

    @Test fun theTapeRunsFromTheBasesEdgeAndTellsTheHeight() {
        val t = TapeDraw(TapeEnd.of(me, board), point(12.5, 5.5))
        assertEquals(2.5f + 25 / 50.8f, t.from.x, 1e-3f); assertEquals(12.5f, t.to.x, 1e-3f)
        assertEquals("9.5\"", t.label)
        assertEquals("10\" (+3\" up)", TapeDraw(point(25.0, 5.0), point(35.0, 5.0)).label)
        assertEquals("10\" (3\" down)", TapeDraw(point(35.0, 5.0), point(25.0, 5.0)).label)
    }

    @Test fun fromTheActiveModelItTellsLongRangePerWeapon() {
        val armed = me.copy(weaponInfo = listOf("Rifle" to 24, "Pistol" to 12, "Grenade" to 8, "Knife" to null))
        val t = TapeDraw(TapeEnd.of(armed, board), point(12.5, 5.5))
        assertEquals("Long Range: Pistol · Out of range: Grenade", tapeWeapons(t, armed))
        assertEquals("not between two other places", "", tapeWeapons(TapeDraw(point(1.0, 1.0), point(9.0, 1.0)), armed))
        assertEquals("", tapeWeapons(t, null))
    }
}
