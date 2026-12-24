package tc.engine.play

import tc.engine.data.GameData
import tc.engine.sim.Action
import tc.engine.sim.Board
import tc.engine.sim.Deck
import tc.engine.sim.GameState
import tc.engine.sim.ModelState
import tc.engine.sim.Pos
import tc.engine.sim.Status
import tc.engine.sim.Terrain
import tc.engine.sim.TestShared
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** APP-182 (docs/plans/2026-12-22-app-182-targeting-flow.md, P1): the target first, then the action, then the confirmation, each step undone by one [Targeting.back]. */
class TargetingTest {
    private val data: GameData = TestShared.data
    private val me = ModelState(1, 0, 0, data.model("janissary"), Pos(5, 5))
    private fun mv(id: Int, x: Int, y: Int) = ModelView(id, 'A', "m$id", id < 10, Pos(x, y), Status.ACTIVE, 0, 6, false, 10)
    private val view = ViewState(1, 4, "I", listOf(mv(1, 5, 5), mv(2, 7, 5), mv(11, 15, 5), mv(12, 9, 5), mv(13, 25, 5)), 0, 0, emptyList(), emptyList(), 1)

    private val board = Board(48, 24, List(48 * 24) { Terrain.OPEN })

    private fun shot(id: Int, weapon: String) = Option(Action.Shoot(id, weapon), weapon, null, id, weapon, 24)
    private fun blow(id: Int, weapon: String) = Option(Action.Fight(id, weapon), weapon, null, id, weapon)
    private fun charge(id: Int) = Option(Action.Charge(id), "charge", null, id)
    private fun cast(spell: String, id: Int = -1, cost: Int = 0) = CastView(Action.Cast(spell, id, cost), spell, cost)
    private val undone = CastView(Action.Cast("not-simulated:Odd", -1, 0), "Odd", 0, notSimulated = "text")

    private val p = Prompt.PickAction(me, listOf(shot(11, "rifle"), shot(11, "pistol"), shot(13, "rifle")), listOf(blow(12, "bayonet")), listOf(charge(12), charge(11)), emptySet(), emptySet(),
        casts = listOf(undone, cast("curse", 11, 2), cast("curse", 11, 1), cast("mend", 2), cast("roar"), cast("gaze", 11)))
    private val launcher = PointAction("launcher", "Launcher", false, 36)
    private val rend = PointAction("rend-the-world", "Rend", true, 12, 3)
    private val inferno = PointAction("burning-inferno", "Inferno", false, 36, 3)
    private val points = listOf(launcher, rend, inferno)
    private fun open(kind: TargetKind, points: List<PointAction> = emptyList()) = Targeting(kind, Targeting.entries(kind, p, points, view, board))
    private fun way(id: String, sin: Int = 0) = PointWay(id, id, sin, PointPreview(true, null, action = Action.Shoot(-1, id, at = Pos(sin, 9))))

    @Test fun attacksListEveryShotAndBlowByTargetNearestFirst() {
        val e = Targeting.entries(TargetKind.ATTACKS, p, points, view, board)
        assertEquals(listOf(12, 11, 13, TargetEntry.POINT), e.map { it.id })
        assertEquals(listOf("rifle", "pistol"), e[1].options.map { it.weapon })
        assertEquals(listOf(launcher), e[3].points, "a shot at a point is an attack")
        assertTrue(e[0].gap in 2.0..4.0 && e[0].gap < e[1].gap, "inches base to base: ${e.map { it.gap }}")
    }

    @Test fun chargesAndNoPoints() = assertEquals(listOf(12, 11), Targeting.entries(TargetKind.CHARGE, p, points, view, board).map { it.id })

    @Test fun castsListFriendsEnemiesAndTheActiveModelItself() {
        val e = Targeting.entries(TargetKind.CASTS, p, points, view, board)
        assertEquals(listOf(1, 2, 11, TargetEntry.POINT), e.map { it.id })
        assertEquals(listOf("roar", "Odd"), e[0].casts.map { it.label }, "a cast with no target is its own; one not simulated comes last")
        assertEquals(listOf("curse" to 1, "curse" to 2, "gaze" to 0), e[2].casts.map { it.label to it.cost }, "one spell's costs together, cheapest first")
        assertEquals(listOf(rend, inferno), e[3].points)
        assertTrue(Targeting.entries(TargetKind.CASTS, p, listOf(launcher), view, board).none { it.isPoint })
    }

    @Test fun oneWaySkipsTheActionStepBothWays() {
        val t = open(TargetKind.ATTACKS)
        assertTrue(t.picking); assertNull(t.confirmed)
        val c = t.pick(12)
        assertEquals(TargetStage.CONFIRM, c.stage)
        assertEquals(Action.Fight(12, "bayonet"), c.confirmed?.action)
        assertEquals(t, c.back(), "back to the targets")
        assertNull(c.cancel()); assertNull(t.back()); assertNull(t.cancel())
    }

    @Test fun severalWaysAreAskedAndNothingIsConfirmedBefore() {
        val t = open(TargetKind.ATTACKS); val a = t.pick(11)
        assertEquals(TargetStage.ACTION, a.stage); assertNull(a.confirmed)
        assertSame(a, a.choose(TargetWay(option = shot(13, "rifle"))), "not a way to take this target")
        val c = a.choose(a.ways[1])
        assertEquals(Action.Shoot(11, "pistol"), c.confirmed?.action)
        assertEquals(a, c.back()); assertEquals(t, a.back())
        assertNull(a.cancel()); assertNull(c.cancel())
        assertEquals(13, c.pick(13).entry?.id, "another target can be tapped at any step")
        assertSame(c, c.pick(99))
    }

    @Test fun whatIsNotSimulatedIsNamedButNeverChosen() {
        val own = open(TargetKind.CASTS).pick(1)
        assertEquals(TargetStage.ACTION, own.stage)
        assertSame(own, own.choose(own.ways.single { !it.open }))
        assertEquals("roar", (own.choose(own.ways.first()).confirmed?.action as Action.Cast).spell)
        val only = Targeting(TargetKind.CASTS, listOf(TargetEntry(1, casts = listOf(undone)))).pick(1)
        assertEquals(TargetStage.ACTION, only.stage, "alone it is still shown, not confirmed"); assertNull(only.confirmed)
    }

    @Test fun aPointIsAimedThenChosenThenConfirmed() {
        val t = open(TargetKind.CASTS, points); val aim = t.pick(TargetEntry.POINT)
        assertEquals(TargetStage.AIM, aim.stage); assertTrue(aim.ways.isEmpty())
        assertEquals(aim, aim.aim(Pos(1, 1), emptyList()), "a point nothing can take is not held")
        val two = aim.aim(Pos(4, 4), listOf(way("burning-inferno", 1), way("burning-inferno", 2)))
        assertEquals(TargetStage.ACTION, two.stage); assertEquals(Pos(4, 4), two.point)
        val c = two.choose(two.ways[1])
        assertEquals(2, c.confirmed?.point?.sin)
        assertEquals(two, c.back()); assertEquals(aim, two.back()); assertEquals(t, aim.back())
        val one = aim.aim(Pos(4, 4), listOf(way("launcher")))
        assertEquals(TargetStage.CONFIRM, one.stage); assertEquals(aim, one.back(), "one way: back to the aim")
        assertEquals(Pos(6, 6), one.aim(Pos(6, 6), listOf(way("launcher"))).point, "the point can be moved")
        for (s in listOf(aim, two, c, one)) assertNull(s.cancel())
        assertSame(t, t.aim(Pos(1, 1), listOf(way("launcher"))), "nothing to aim")
    }

    @Test fun aQuestionTheRulesAskCannotBeLeft() {
        val t = Targeting.answers(listOf(13, 12), 1, view, board)
        assertEquals(listOf(12, 13), t.entries.map { it.id })
        val c = t.pick(13)
        assertEquals(13, assertNotNull(c.confirmed).answer); assertNull(c.confirmed?.action)
        assertEquals(t, c.back()); assertEquals(t, c.cancel()); assertEquals(t, t.back())
    }

    @Test fun anAttackOpensWithNoTargetOnlyWhenAWeaponCouldBeShot() {
        val none = p.copy(shoots = emptyList(), fights = emptyList(), charges = emptyList(), casts = emptyList())
        assertNull(Targeting.of(TargetKind.ATTACKS, none, emptyList(), view, board))
        val armed = none.copy(ranges = listOf(WeaponRange("rifle", "Rifle", 24)))
        assertEquals(Targeting(TargetKind.ATTACKS, emptyList()), Targeting.of(TargetKind.ATTACKS, armed, emptyList(), view, board))
        assertNull(Targeting.of(TargetKind.CHARGE, armed, emptyList(), view, board)); assertNull(Targeting.of(TargetKind.CASTS, armed, emptyList(), view, board))
        assertEquals(3, Targeting.of(TargetKind.ATTACKS, p, emptyList(), view, board)?.entries?.size)
    }

    /** APP-220: the distance shown is the one the rules measure (Rulebook p.15, "Within": between the nearest points of the bases), height included. */
    @Test fun theGapIsWhatTheRulesMeasure() {
        val w = 30; val h = 12
        val table = Board(w, h, List(w * h) { Terrain.OPEN }, List(w * h) { if (it % w >= 24) 3 else 0 }, decks = (10..14).flatMap { x -> (2..8).map { y -> Pos(x, y, 1) to Deck(3) } }.toMap())
        val at = listOf("janissary" to Pos(3, 5), "yeoman" to Pos(7, 9), "yeoman" to Pos(26, 5), "yeoman" to Pos(12, 5, 1), "yeoman" to Pos(12, 5), "brazen-bull" to Pos(19, 5))
        val g = GameState(data, table, at.mapIndexed { i, (id, p) -> ModelState(i, i % 2, 0, data.model(id), p) }, 5, TestShared.cache, ArrayList())
        fun shown(m: ModelState) = ModelView(m.id, 'A', "m", true, m.pos, Status.ACTIVE, 0, 6, false, 0, baseMm = g.baseMm(m), heightMm = g.heightMm(m), atX = m.at.x / 100f, atY = m.at.y / 100f)
        for (a in g.models) for (b in g.models) if (a !== b) assertEquals(g.apart(a, b), Targeting.gap(shown(a), shown(b), table), 1e-5, "${a.def.id} at ${a.pos} to ${b.def.id} at ${b.pos}")
        assertEquals(60, g.models[5].def.baseMm, "a 60mm base is among them")
        assertEquals(3.0, Targeting.gap(shown(g.models[3]), shown(g.models[4]), table), 1e-5, "on the deck and right under it")
    }
}
