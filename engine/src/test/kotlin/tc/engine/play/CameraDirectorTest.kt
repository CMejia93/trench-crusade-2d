package tc.engine.play

import tc.engine.sim.Motion
import tc.engine.sim.Pos
import tc.engine.sim.Status
import tc.engine.sim.StrikeFx
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** APP-32: one set of framing rules for both views; the numbers are the 2D map's (Board.kt before APP-32), and the 3D camera fits the box. */
class CameraDirectorTest {
    private fun mv(id: Int, x: Int, y: Int) = ModelView(id, 'A', "m$id", id < 10, Pos(x, y), Status.ACTIVE, 0, 6, false, 10, atX = x + 0.5f, atY = y + 0.5f)
    private val view = ViewState(1, 4, "I", listOf(mv(1, 4, 5), mv(11, 12, 9)), 0, 0, emptyList(), emptyList(), 1)
    private fun fx(m: Motion) = Fx(1, m, 1000, false, "")

    @Test fun aMoveFramesStartAndEndCentredOnTheEnd() {
        val s = assertNotNull(CameraDirector.forFx(fx(Motion.Travel(1, listOf(Pos(4, 5), Pos(5, 5), Pos(7, 6)), "move")), view))
        assertEquals(7.5, s.cx); assertEquals(6.5, s.cz)
        assertEquals(3 + 2.5, s.halfW); assertEquals(1 + 2.5, s.halfH)
        assertEquals(450, s.ms)
    }

    @Test fun anAttackFramesBothModels() {
        val s = assertNotNull(CameraDirector.forFx(fx(Motion.Strike(1, 11, "Rifle", true, "hit", Status.ACTIVE, StrikeFx.DEFAULT)), view))
        assertEquals(8.5, s.cx); assertEquals(7.5, s.cz)
        assertEquals(4 + 2.5, s.halfW); assertEquals(2 + 2.5, s.halfH)
    }

    @Test fun aSelfActionFramesTheModel() {
        val s = assertNotNull(CameraDirector.forFx(fx(Motion.Special(1, "Aim")), view))
        assertTrue(s.single); assertEquals(4.5, s.cx); assertEquals(5.5, s.cz)
    }

    // ---------- APP-194: the camera goes along with a unit that moves on its own ----------

    @Test fun onlyAMoveOfItsOwnIsFollowed() {
        val path = listOf(Pos(4, 5), Pos(7, 6))
        for ((kind, on) in listOf("move" to true, "dash" to true, "retreat" to true, "evade" to true, "charge" to false, "forced" to false, "forced-down" to false))
            assertEquals(on, CameraDirector.follows(fx(Motion.Travel(1, path, kind))), kind)
        for (m in listOf(Motion.Strike(1, 11, "Rifle", true, "hit", Status.ACTIVE, StrikeFx.DEFAULT), Motion.Special(1, "Aim"), Motion.Activate(1)))
            assertEquals(false, CameraDirector.follows(fx(m)), "$m")
    }

    @Test fun theFollowedPointIsWhereTheFigureIsDrawn() {
        val bent = Motion.Travel(1, listOf(Pos(4, 5), Pos(8, 5), Pos(8, 9)), "move")
        val end = view.copy(models = listOf(mv(1, 8, 9), mv(11, 12, 9)))
        val f = fx(bent).copy(diceMs = 400, startAt = 0.4f)
        fun at(t: Float) = assertNotNull(CameraDirector.followed(f, end, FxTiming.actionT(t, f.startAt)))
        assertEquals(4.5f to 5.5f, at(0f))
        assertEquals(at(0f), at(0.39f), "it stands still while its dice roll")
        val half = at(0.7f)
        assertEquals(8.5f, half.first, 1e-3f); assertEquals(5.5f, half.second, 1e-3f)   // half of the 8" is the corner
        assertEquals(8.5f to 9.5f, at(1f))
        for (i in 0..20) assertEquals(FxPose.centre(end.models[0], end, bent, i / 20f), CameraDirector.followed(f, end, i / 20f), "the figure's place at $i")
        assertNull(CameraDirector.followed(fx(bent.copy(actor = 99)), end, 0.5f))
    }

    @Test fun aMoveInPartsIsOneAction() {
        val a = fx(Motion.Travel(1, listOf(Pos(4, 5), Pos(6, 5)), "move", part = true)); val b = fx(Motion.Travel(1, listOf(Pos(6, 5), Pos(8, 5)), "move"))
        assertTrue(CameraDirector.goesOn(a, b)); assertTrue(!CameraDirector.goesOn(b, a), "the move before had ended")
        assertTrue(!CameraDirector.goesOn(a, fx(Motion.Travel(11, listOf(Pos(6, 5), Pos(8, 5)), "move"))), "another unit's move")
        assertEquals(CameraDirector.followed(a, view, 1f), CameraDirector.followed(b, view, 0f), "no jump between the parts")
    }

    /** The unit stands in the middle of what the HUD leaves free, the zoom is kept when the ground round it fits, and the view eases there. */
    @Test fun theFollowingViewStandsOnTheUnit() {
        val bands = ViewInsets.of(800.0, 360.0, 0.0, 76.0, 0.0, 0.0); val free = bands.free(800.0, 360.0)
        for (turn in 0 until TableCamera.STEPS) {
            val near = TableCamera(30, 30, turn = turn, zoom = TableCamera.MAX_ZOOM); val z = near.followZoom(800.0, 360.0, bands)
            assertTrue(z < near.zoom, "too close to see 5\" round it: eased out")
            assertEquals(1.0, near.copy(zoom = 1.0).followZoom(800.0, 360.0, bands), "a far view is kept")
            val c = near.following(12.0, 17.0, z, 1.0, 800.0, 360.0, bands)
            assertEquals(z, c.zoom); assertEquals(turn, c.turn)
            val p = assertNotNull(c.project(V3(12.0, 0.0, 17.0), 800.0, 360.0))
            assertTrue(Math.abs(p.x - (free.left + free.right) / 2) < 8 && Math.abs(p.y - (free.top + free.bottom) / 2) < 8, "turn $turn: $p in $free")
            val start = near.following(12.0, 17.0, z, 0.0, 800.0, 360.0, bands)
            assertEquals(near.targetX, start.targetX, 1e-9); assertEquals(near.targetZ, start.targetZ, 1e-9); assertEquals(near.zoom, start.zoom, 1e-9)
        }
        assertEquals(0.0, CameraDirector.followEase(0)); assertEquals(0.5, CameraDirector.followEase(125)); assertEquals(1.0, CameraDirector.followEase(900))
    }

    /** APP-253: the glide is over before the dice, also for a roll with no animation. */
    @Test fun theCameraArrivesWithinTheLead() {
        val f = fx(Motion.Strike(1, 11, "Rifle", true, "hit", Status.ACTIVE, StrikeFx.DEFAULT))
        assertTrue(assertNotNull(CameraDirector.forFx(f.copy(ms = 6000, leadMs = 450), view)).ms < FxTiming.LEAD_MS)
        val pair = assertNotNull(CameraDirector.forRoll(RollLook(1, 11), view)); assertEquals(2, pair.points.size); assertTrue(pair.ms < FxTiming.LEAD_MS)
        val one = assertNotNull(CameraDirector.forRoll(RollLook(1, null), view)); assertEquals(view.models.single { it.id == 1 }.atX.toDouble(), one.cx, 1e-9); assertTrue(one.ms < FxTiming.LEAD_MS)
        assertNull(CameraDirector.forRoll(RollLook(null, null), view))
    }

    // ---------- APP-288: the camera shows both models, then the one that takes an injury ----------

    @Test fun aChargeFramesItsRouteAndItsTarget() {
        for (path in listOf((4..11).map { Pos(it, 5) }, listOf(Pos(4, 5), Pos(5, 5)))) {   // the second falls short
            val f = fx(Motion.Travel(1, path, "charge", target = 11)); val s = assertNotNull(CameraDirector.forFx(f, view))
            assertEquals(path.map { it.x + 0.5 } + 12.5, s.points.map { it.x }); assertEquals(9.5, s.points.last().z)
            assertTrue(CameraDirector.turns(f))
        }
        assertTrue(!CameraDirector.turns(fx(Motion.Travel(1, listOf(Pos(4, 5), Pos(5, 5)), "forced"))))
        assertTrue(!CameraDirector.turns(fx(Motion.Special(1, "Aim"))) && CameraDirector.turns(fx(Motion.Special(1, "Curse", 11))))
    }

    private fun step(injury: Boolean) = tc.engine.sim.DiceStep(if (injury) "INJURY" else "HIT", listOf(4, 5), listOf(true, true), 0, 0, 9, "SUCCESS", tc.engine.sim.Tone.GOOD, injury)
    private fun roll(id: Int, target: Int?, vararg injury: Boolean, actor: Int? = 1) = tc.engine.sim.RollEvent(id, 1, "r", actor, target, injury.map { step(it) }, "HIT", tc.engine.sim.Tone.GOOD)
    /** An animation of [m] with the dice of [rolls], timed as the session does. */
    private fun rolling(m: Motion, rolls: List<tc.engine.sim.RollEvent>, lead: Int = 450, act: Int = 1000): Fx {
        val beats = FxTiming.sequence(rolls.map { r -> RollSpan(r.id, r.steps.map { it.dice.size }, 0, r.steps.indices.filter { r.steps[it].injury }.toSet()) }, 1.0, lead, lead)
        val wait = beats.last().end
        return Fx(1, m, wait + act, false, "", rollIds = rolls.map { it.id }, diceMs = wait - lead, startAt = wait.toFloat() / (wait + act), beats = beats, leadMs = lead)
    }
    private val shoots = Motion.Strike(1, 11, "Rifle", true, "DOWN", Status.ACTIVE, StrikeFx.DEFAULT)

    @Test fun theCameraGoesToTheModelThatTakesTheInjuryAndBack() {
        val rolls = listOf(roll(7, 11, false, true)); val f = rolling(shoots, rolls); val (hit, injury) = f.beats.single().steps
        assertEquals(listOf(CameraStop(0, 450), CameraStop(hit.land, injury.start, 11), CameraStop(injury.land, f.waitMs)), CameraDirector.stops(f, rolls))
        assertEquals(listOf(450, injury.start, f.waitMs), CameraDirector.gates(f))
        val on = assertNotNull(CameraDirector.forStop(CameraDirector.stops(f, rolls)[1], f, view))
        assertEquals(12.5, on.cx); assertEquals(9.5, on.cz); assertEquals(CameraDirector.AROUND, on.halfW); assertEquals(FxTiming.GLIDE_MS, on.ms)
        assertEquals(2, CameraDirector.forStop(CameraStop(0, 450), f, view)!!.points.size)
        val missed = listOf(roll(7, 11, false))
        assertEquals(listOf(CameraStop(0, 450)), CameraDirector.stops(rolling(shoots, missed), missed), "a miss never leaves the two")
    }

    @Test fun aBlastGoesFromOneModelToTheNext() {
        val rolls = listOf(roll(7, 11, false, true), roll(8, 12, true)); val f = rolling(shoots, rolls)
        assertEquals(listOf(null, 11, 12, null), CameraDirector.stops(f, rolls).map { it.injured })
        assertEquals(f.beats[0].steps[1].land, CameraDirector.stops(f, rolls)[2].from)
        // dice that begin with an injury: the camera starts there
        assertEquals(listOf(12, null), CameraDirector.stops(rolling(shoots, rolls.drop(1)), rolls).map { it.injured })
    }

    @Test fun aFallFramesTheModelThatFalls() {
        val fell = listOf(roll(7, 1, true, actor = null)); val way = listOf(Pos(4, 5), Pos(6, 5))
        val f = rolling(Motion.Travel(1, way, "charge", target = 11), fell, act = 0)
        assertEquals(listOf<Int?>(1), CameraDirector.stops(f, fell).map { it.injured }, "and stays: nothing is left to play")
        assertEquals(4.5, CameraDirector.forStop(CameraDirector.stops(f, fell)[0], f, view)!!.cx)
        assertEquals(listOf<Int?>(null), CameraDirector.stops(rolling(Motion.Travel(1, way, "move"), fell), fell).map { it.injured }, "the camera already goes along with a unit that walks")
        assertEquals(listOf(CameraStop(0, 0)), CameraDirector.stops(fx(shoots), emptyList())); assertEquals(emptyList(), CameraDirector.gates(fx(shoots)))
    }

    @Test fun aMissingModelGivesNoShot() = assertNull(CameraDirector.forFx(fx(Motion.Activate(99)), view))

    @Test fun aPreviewFramesEveryPoint() {
        val s = assertNotNull(CameraDirector.forPreview(listOf(Pos(2, 2), Pos(10, 4), Pos(6, 8))))
        assertEquals(6.5, s.cx); assertEquals(5.5, s.cz); assertEquals(4 + 2.5, s.halfW); assertEquals(3 + 2.5, s.halfH)
        assertNull(CameraDirector.forPreview(emptyList()))
    }

    /** APP-95: behind your zone, your zone along the bottom of the free part, the opponent's side ahead, for both sides, tables and screens. */
    @Test fun theDeploymentViewLooksFromBehindYourZoneAtTheOpponents() {
        val bands = ViewInsets(top = 0.1, bottom = 0.3)
        for ((bw, bh) in listOf(37 to 37, 48 to 36, 30 to 48)) for (left in listOf(true, false)) for ((w, h) in listOf(2400.0 to 1080.0, 1600.0 to 900.0)) {
            val at = "$bw x $bh, left $left, $w x $h"
            val c = TableCamera(bw, bh, turn = 5).deployment(left, 3, w, h, bands)
            val back = if (left) 0.0 else bw.toDouble()
            assertTrue(if (left) c.eye.x < 0 else c.eye.x > bw, "the eye is behind the back edge: $at ${c.eye}")
            assertEquals(if (left) 1.0 else -1.0, c.forward.let { it.x / kotlin.math.hypot(it.x, it.z) }, 1e-9, at)
            assertTrue(c.zoom in TableCamera.MIN_ZOOM..3.0, "$at zoom ${c.zoom}")
            val free = bands.free(w, h)
            for (z in listOf(0.0, bh.toDouble())) for (x in listOf(back, if (left) 3.0 else bw - 3.0)) {
                val p = assertNotNull(c.project(V3(x, 0.0, z), w, h))
                assertTrue(p.x in free.left..free.right && p.y in free.top..free.bottom, "the zone shows whole: $at ${p.x}, ${p.y} zoom ${c.zoom}")
            }
            val mine = c.project(V3(back, 0.0, bh / 2.0), w, h)!!; val theirs = c.project(V3(bw - back, 0.0, bh / 2.0), w, h)!!
            assertTrue(theirs.y < mine.y && mine.y > free.bottom - free.height * 0.06, "the opponent ahead, your edge at the bottom: $at")
        }
    }

    @Test fun theDeploymentViewIsAtAMediumZoomWhenTheZoneFits() {
        assertEquals(3.0, TableCamera(60, 20).deployment(true, 3, 2400.0, 1080.0).zoom)
        assertEquals(-5, TableCamera(37, 37, turn = 15).stepsTo(10)); assertEquals(3, TableCamera(37, 37, turn = 15).stepsTo(2))
    }

    @Test fun theFramingKeepsTheBoxOnScreenInEveryView() {
        val shot = Shot(10.0, 12.0, 4.0, 3.0, 300)
        for (turn in 0 until TableCamera.STEPS) {
            val c = TableCamera(30, 30, turn = turn).framing(shot, 1600.0, 900.0)
            assertEquals(turn, c.turn)
            for (sx in listOf(-1.0, 1.0)) for (sz in listOf(-1.0, 1.0)) {
                val p = assertNotNull(c.project(tc.engine.play.V3(shot.cx + sx * shot.halfW, 0.0, shot.cz + sz * shot.halfH), 1600.0, 900.0))
                assertTrue(p.x in 0.0..1600.0 && p.y in 0.0..900.0, "turn $turn corner $sx,$sz at $p")
            }
        }
    }

    @Test fun aSmallerBoxIsShownCloser() {
        val cam = TableCamera(30, 30)
        val wide = cam.framing(Shot(15.0, 15.0, 8.0, 8.0, 0), 1600.0, 900.0)
        val tight = cam.framing(Shot(15.0, 15.0, 2.5, 2.5, 0), 1600.0, 900.0)
        assertTrue(tight.zoom > wide.zoom, "${tight.zoom} > ${wide.zoom}")
        assertTrue(tight.zoom <= TableCamera.MAX_ZOOM)
    }

    /** APP-49: with the HUD's bands as insets, the framed attacker and target land in the free part of the view, in every turn of the view. */
    @Test fun insetsKeepTheFramedModelsInTheFreePartOfTheView() {
        val w = 1600.0; val h = 720.0
        // the HUD on an 800 x 360 dp phone at 2 px per dp: top 110 dp (☰ row, camera bar, calc bars), bottom 70 dp (action bar), right 50 dp (rail)
        val insets = ViewInsets.of(800.0, 360.0, 0.0, 110.0, 50.0, 70.0)
        val free = insets.free(w, h)
        val shots = listOf(
            assertNotNull(CameraDirector.forFx(fx(Motion.Strike(1, 11, "Rifle", true, "hit", Status.ACTIVE, StrikeFx.DEFAULT)), view)),
            CameraDirector.forAim(mv(1, 10, 14), mv(11, 16, 12)),
            assertNotNull(CameraDirector.forFx(fx(Motion.Special(1, "Aim")), view)),
        )
        for (shot in shots) for (turn in 0 until TableCamera.STEPS) {
            val c = TableCamera(30, 30, turn = turn).framing(shot, w, h, insets)
            if (shot.points.isNotEmpty()) {   // APP-141: the models themselves, not a box round them
                val s = seen(c, shot, w, h)
                assertTrue(s.left >= free.left && s.right <= free.right && s.top >= free.top && s.bottom <= free.bottom, "turn $turn shot $shot at $s, free $free")
                assertTrue(Math.abs((s.top + s.bottom) / 2 - (free.top + free.bottom) / 2) < h * 0.02, "turn $turn: centred at $s, free $free")
                continue
            }
            for (sx in listOf(-1.0, 1.0)) for (sz in listOf(-1.0, 1.0)) for (y in listOf(0.0, TableCamera.FRAME_HEIGHT)) {
                val p = assertNotNull(c.project(V3(shot.cx + sx * shot.halfW, y, shot.cz + sz * shot.halfH), w, h))
                assertTrue(p.x in free.left..free.right && p.y in free.top..free.bottom, "turn $turn shot $shot corner $sx,$sz,$y at $p, free $free")
            }
            // and the middle of the shot is near the middle of the free part, not of the whole view
            val m = assertNotNull(c.project(V3(shot.cx, 0.0, shot.cz), w, h))
            assertTrue(Math.abs(m.y - (free.top + free.bottom) / 2) < h * 0.08, "turn $turn: centre at ${m.y}, free centre ${(free.top + free.bottom) / 2}")
        }
    }

    // ---------- APP-141: the models taking part fill the free part of the screen ----------

    private val W = 800.0; private val H = 360.0
    /** The HUD while an action plays in landscape: the ☰ row and the roll strip at the top, nothing at the bottom. */
    private val acting = ViewInsets.of(W, H, 0.0, 76.0, 0.0, 0.0)
    /** What the framed bases and bodies cover on screen. */
    private fun seen(c: TableCamera, shot: Shot, w: Double = W, h: Double = H): ScreenRect {
        val s = shot.points.flatMap { p -> (0 until 16).flatMap { i -> val a = Math.PI * i / 8
            listOf(p.y, p.y + p.h).map { y -> assertNotNull(c.project(V3(p.x + p.r * Math.sin(a), y, p.z + p.r * Math.cos(a)), w, h)) } } }
        return ScreenRect(s.minOf { it.x }, s.minOf { it.y }, s.maxOf { it.x }, s.maxOf { it.y })
    }
    private fun share(c: TableCamera, shot: Shot, insets: ViewInsets): Double {
        val f = insets.free(W, H); val s = seen(c, shot)
        assertTrue(s.left >= f.left && s.right <= f.right && s.top >= f.top && s.bottom <= f.bottom, "$s inside $f")
        return maxOf(s.width / f.width, s.height / f.height)
    }
    private fun strike(vararg m: ModelView): Shot =
        assertNotNull(CameraDirector.forFx(fx(Motion.Strike(1, 11, "Rifle", true, "hit", Status.ACTIVE, StrikeFx.DEFAULT)), view.copy(models = m.toList())))

    @Test fun twoModelsOnADiagonalFillTheFreeScreenAtEveryTurn() {
        val shot = strike(mv(1, 10, 10), mv(11, 18, 18))   // 11.3" apart on the diagonal
        for (turn in 0 until TableCamera.STEPS) {
            val c = TableCamera(30, 30, turn = turn).framing(shot, W, H, acting)
            assertTrue(share(c, shot, acting) >= 0.65 || c.zoom == TableCamera.MAX_ZOOM, "turn $turn: ${share(c, shot, acting)} at zoom ${c.zoom}")
            val box = TableCamera(30, 30, turn = turn).framing(shot.copy(points = emptyList()), W, H, acting)
            assertTrue(c.zoom > box.zoom, "turn $turn: closer than the box: ${c.zoom} > ${box.zoom}")
        }
    }

    @Test fun modelsInBaseContactAreFramedAtTheClosestZoom() {
        val a = mv(1, 14, 14); val b = mv(11, 15, 14)
        for (turn in 0 until TableCamera.STEPS) {
            val cam = TableCamera(30, 30, turn = turn)
            assertEquals(TableCamera.MAX_ZOOM, cam.framing(strike(a, b), W, H, acting).zoom, "turn $turn")
            assertEquals(0, CameraDirector.aimTurn(CameraDirector.forAim(a, b), cam, W, H, acting), "turn $turn")
        }
    }

    @Test fun aMoveKeepsItsStartAndEndOnScreen() {
        val path = (4..10).map { Pos(it, 5) }
        val shot = assertNotNull(CameraDirector.forFx(fx(Motion.Travel(1, path, "move")), view))
        assertEquals(path.map { it.x + 0.5 }, shot.points.map { it.x })
        for (turn in 0 until TableCamera.STEPS) share(TableCamera(30, 30, turn = turn).framing(shot, W, H, acting), shot, acting)
    }

    @Test fun anAimTurnsTheViewToLayBothModelsAcrossTheScreen() {
        // turn 0 looks along the table's diagonal, so these two stand one behind the other
        val cam = TableCamera(30, 30)
        val deep = CameraDirector.forAim(mv(1, 11, 11), mv(11, 18, 18))
        // the HUD while aiming in landscape: the odds bar at the top, the target card at the bottom
        val aiming = ViewInsets.of(W, H, 0.0, 60.0, 0.0, 182.0, 0.55)
        for (insets in listOf(acting, aiming)) {
            val by = CameraDirector.aimTurn(deep, cam, W, H, insets)
            val turned = cam.turned(by).framing(deep, W, H, insets)
            assertTrue(by != 0 && turned.zoom >= cam.framing(deep, W, H, insets).zoom * CameraDirector.TURN_GAIN, "turned $by to ${turned.zoom}")
            assertEquals(0, CameraDirector.aimTurn(deep, cam.turned(by).copy(spinDeg = 0.0), W, H, insets), "it stays once turned")
            val still = turned.copy(spinDeg = 0.0)
            assertTrue(share(still, deep, insets) >= 0.65 || still.zoom == TableCamera.MAX_ZOOM, "share ${share(still, deep, insets)}")
        }
        assertEquals(0, CameraDirector.aimTurn(CameraDirector.forAim(mv(1, 11, 18), mv(11, 18, 11)), cam, W, H, acting), "already across the screen")
    }

    /** APP-182: choosing a target frames the active model and every target, in both orientations, whatever the turn. */
    @Test fun everyTargetIsFramedInsideTheFreeScreen() {
        val me = mv(1, 6, 8); val foes = listOf(mv(11, 20, 5), mv(12, 14, 22), mv(13, 9, 15))
        val shot = CameraDirector.forTargets(me, foes)
        assertEquals(4, shot.points.size); assertEquals(13.5, shot.cx); assertEquals(14.0, shot.cz)
        for ((w, h) in listOf(800.0 to 360.0, 360.0 to 800.0)) {
            val row = ViewInsets.of(w, h, 0.0, 40.0, 0.0, 70.0); val free = row.free(w, h)
            for (turn in 0 until TableCamera.STEPS) {
                val c = TableCamera(30, 30, turn = turn)
                val s = seen(c.turned(CameraDirector.aimTurn(shot, c, w, h, row)).framing(shot, w, h, row).copy(spinDeg = 0.0), shot, w, h)
                assertTrue(s.left >= free.left && s.right <= free.right && s.top >= free.top && s.bottom <= free.bottom, "$w x $h turn $turn: $s inside $free")
            }
        }
        assertEquals(1, CameraDirector.forTargets(me, listOf(me, foes[0])).points.count { it.x == 6.5 }, "a cast on itself counts once")
        assertTrue(CameraDirector.forTargets(me, emptyList()).single, "only itself: a close-up")
    }

    /** APP-182: a target behind a 6" wall makes the view turn until it shows, and stay there. */
    @Test fun aTargetBehindAWallMakesTheViewTurn() {
        val shot = CameraDirector.forTargets(mv(1, 8, 12), listOf(mv(11, 20, 12)))
        val cam = TableCamera(30, 30, turn = 14)   // along a table axis
        val row = ViewInsets.of(W, H, 0.0, 40.0, 0.0, 70.0)
        // the wall stands beside the target on the side the camera looks from, whichever that is
        val eye = cam.framing(shot, W, H, row).eye
        val side = if (Math.abs(eye.z - 12.5) >= Math.abs(eye.x - 20.5)) 0 to (if (eye.z > 12.5) 2 else -2) else (if (eye.x > 20.5) 2 else -2) to 0
        val wall = (-3..3).map { if (side.first == 0) Pos(20 + it, 12 + side.second) else Pos(20 + side.first, 12 + it) }.toSet()
        val board = tc.engine.sim.Board(30, 30, List(900) { if (Pos(it % 30, it / 30) in wall) tc.engine.sim.Terrain.WALL else tc.engine.sim.Terrain.OPEN })
        assertTrue(CameraDirector.inView(shot, cam.framing(shot, W, H, row), board) < 2, "the wall hides one from here")
        val by = CameraDirector.aimTurn(shot, cam, W, H, row, board)
        val turned = cam.turned(by).framing(shot, W, H, row).copy(spinDeg = 0.0)
        assertTrue(by != 0, "it turns")
        assertEquals(2, CameraDirector.inView(shot, turned, board), "both show from there")
        assertEquals(0, CameraDirector.aimTurn(shot, turned, W, H, row, board), "and it stays")
        val open = tc.engine.sim.Board(30, 30, List(900) { tc.engine.sim.Terrain.OPEN })
        assertEquals(CameraDirector.aimTurn(shot, cam, W, H, row), CameraDirector.aimTurn(shot, cam, W, H, row, open), "with nothing in the way the board changes nothing")
    }

    @Test fun modelsOnARoofAreFramedOnTheRoof() {
        val open = List(900) { tc.engine.sim.Terrain.OPEN }
        val shot = strike(mv(1, 10, 10), mv(11, 16, 12))
        assertEquals(shot, shot.on(tc.engine.sim.Board(30, 30, open)), "flat ground changes nothing")
        val roof = tc.engine.sim.Board(30, 30, open, heights = List(900) { if (it / 30 == 10) 4 else 0 })
        val up = shot.on(roof)
        assertEquals(listOf(roof.heightAt(Pos(10, 10)).toDouble(), 0.0), up.points.map { it.y })
        assertTrue(up.points[0].y > 0)
        share(TableCamera(30, 30).framing(up, W, H, acting), up, acting)
    }

    @Test fun the2dMapFitsTheBoxRoundTheBases() {
        val a = mv(1, 4, 5); val f = CameraDirector.forAim(a, mv(11, 12, 9)).flat(); val r = tc.engine.sim.Geometry.radius(a.baseMm)
        assertEquals(8.5, f.cx, 1e-9); assertEquals(7.5, f.cz, 1e-9); assertEquals(4 + r, f.halfW, 1e-9); assertEquals(2 + r, f.halfH, 1e-9)
        val preview = assertNotNull(CameraDirector.forPreview(listOf(Pos(2, 2), Pos(10, 4))))
        assertTrue(preview.points.isEmpty() && preview.flat() == preview, "a preview keeps its box")
    }

    @Test fun noInsetsFrameAsBefore() {
        val shot = Shot(10.0, 12.0, 4.0, 3.0, 300)
        assertEquals(TableCamera(30, 30).framing(shot, 1600.0, 900.0), TableCamera(30, 30).framing(shot, 1600.0, 900.0, ViewInsets.NONE))
        assertEquals(ScreenRect(0.0, 0.0, 1600.0, 900.0), ViewInsets.NONE.free(1600.0, 900.0))
    }
}
