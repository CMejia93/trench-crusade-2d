package tc.engine.sim

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng

/** SCENARIOS-25: the wagons, crates, gun, Victory Points and deeds of V Armoured Train (Rulebook p.84-85). */
class TrainCratesTest {
    private val data = TestShared.data
    private val b = Scenario.V.board()
    private fun at(x: Int, y: Int, up: Int = 0) = Maps.toBoard(Maps.armouredTrain, Pos(x, y, up))
    private val far = at(47, 47)
    private fun game(vararg ms: Triple<Int, String, Pos>): GameState {
        val g = GameState(data, b, ms.mapIndexed { i, (s, id, p) -> ModelState(i, s, i, data.model(id), p) }, 5, TestShared.cache, ArrayList(), scenario = Scenario.V)
        g.setUpTrain(); g.startTurn(SeededRng(1)); for (m in g.models) m.toughUsed = true
        g.beginActivation(g.models[0]); return g
    }
    private val sixes get() = ScriptedRng(List(300) { 6 })
    private val ones get() = ScriptedRng(List(300) { 1 })
    private fun GameState.casts(id: String) = legalActions().filterIsInstance<Action.Cast>().filter { it.spell == id }
    private val GameState.crates get() = scene.markers.filter { it.kind == SceneMarkerKind.CRATE && !it.gone }
    private fun GameState.crate(p: Pos) = sceneMarker(SceneMarkerKind.CRATE, crates.size + 1, Pt.centreOf(p)).also { scene.markers += it }
    private fun GameState.next(m: Int) { endActivation(); models[m].activated = false; beginActivation(models[m]) }
    /** Beside the west door of the first wagon, on the embankment. */
    private val byDoor = at(21, 9)
    private val y = "yeoman"

    @Test fun `three wagons with two locked doors each, all at the height of the tracks (p84)`() {
        val g = game(Triple(0, y, byDoor), Triple(1, y, far))
        assertEquals(listOf(1, 1, 2, 2, 3, 3), g.scene.markers.map { it.number }); assertTrue(g.scene.markers.all { it.kind == SceneMarkerKind.DOOR && !it.open && it.height == 5.0 })
        assertNull(Scenario.V.misfit(Maps.armouredTrain)); assertTrue(trainMisfit(Maps.board(TestTables.fiveSummits)) != null)
        for (d in g.scene.markers) assertTrue(game(Triple(0, y, d.cells[0]), Triple(1, y, far)).casts(UNLOCK_WAGON).isNotEmpty(), "door at ${d.at}")
        assertTrue(game(Triple(0, y, at(22, 23)), Triple(1, y, far)).casts(UNLOCK_WAGON).isEmpty(), "not from under the bridge")
    }

    @Test fun `the first door unlocked puts D3 crates beside the wagon and the second none (p84)`() {
        val g = game(Triple(0, y, byDoor), Triple(1, y, far), Triple(0, y, at(26, 9)))
        assertFalse(g.actionRoll(g.models[0], g.casts(UNLOCK_WAGON).single())!!.risky)
        g.apply(g.casts(UNLOCK_WAGON).single(), sixes)
        assertEquals(3, g.crates.size); assertTrue(g.crates.all { it.wagon == 1 && it.height == 5.0 }); assertFalse(g.act.ended)
        assertEquals(1, g.casts(CARRY_CRATE).size, "the crates of a wagon are alike")
        g.next(2); assertTrue(g.casts(CARRY_CRATE).isEmpty(), "that door is still locked")
        g.apply(g.casts(UNLOCK_WAGON).single(), sixes); assertEquals(3, g.crates.size); assertEquals(1, g.casts(CARRY_CRATE).size, "through the other unlocked door")
        val h = game(Triple(0, y, byDoor), Triple(1, y, far))
        h.apply(h.casts(UNLOCK_WAGON).single(), ones); assertTrue(h.crates.isEmpty()); assertFalse(h.act.ended, "not Risky"); assertTrue(h.casts(UNLOCK_WAGON).isEmpty(), "once an Activation")
    }

    @Test fun `a model with a crate can only Move or Retreat, drop it or escape (p84)`() {
        val g = game(Triple(0, "shock-trooper", at(21, 30)), Triple(1, y, at(21, 38)))
        g.crate(at(20, 30)); g.apply(g.casts(CARRY_CRATE).single(), sixes)
        assertEquals(0, g.crates.single().carrier)
        val left = g.legalActions(); assertTrue(left.any { it is Action.Move })
        assertTrue(left.all { it is Action.Move || it is Action.End || (it is Action.Cast && it.spell == DROP_CRATE) }, left.map { it::class }.distinct().toString())
        assertTrue(g.gunsReady().isEmpty())
    }

    @Test fun `the crate falls when its carrier is the target of a Melee Attack or goes Down (p84)`() {
        val g = game(Triple(0, y, at(21, 30)), Triple(1, y, at(21, 31)))
        val k = g.crate(at(20, 30)); k.carrier = 1
        g.apply(g.legalActions().first { it is Action.Fight }, ones)      // the attack misses: being its target is enough
        assertEquals(-1, k.carrier); assertTrue(g.markerGap(g.models[1], k) in 0.0..1.01); assertTrue(g.markerGap(g.models[0], k) > 0)
        val h = game(Triple(0, y, at(21, 30)), Triple(1, y, far)); val c = h.crate(at(20, 30)); c.carrier = 0
        h.placeDown(h.models[0], sixes); assertEquals(-1, c.carrier); assertTrue(h.markerGap(h.models[0], c) <= 1.01)
    }

    @Test fun `a crate is dropped or handed to a friend, and that ends the Activation (p85)`() {
        for (friend in listOf(false, true)) {
            val g = game(Triple(0, y, at(21, 30)), Triple(1, y, far), Triple(0, y, at(21, 31)))
            val k = g.crate(at(20, 30)); k.carrier = 0
            g.apply(g.casts(DROP_CRATE).first { (it.targetId == 2) == friend }, sixes)
            assertEquals(if (friend) 2 else -1, k.carrier); assertTrue(g.act.ended)
        }
    }

    @Test fun `crates drawn from, destroyed and escaped with score 1, 2 and 3 at the end (p85)`() {
        val g = game(Triple(0, y, at(21, 30)), Triple(1, y, far), Triple(0, y, at(30, 30)))
        g.crate(at(20, 30)); g.apply(g.casts(DRAW_SUPPLIES).single(), sixes); assertEquals(1, g.models[0].blessing); assertTrue(g.crates.isEmpty())
        g.crate(at(20, 30)); g.apply(g.casts(DESTROY_CRATE).single(), sixes); assertTrue(g.crates.isEmpty())
        val k = g.crate(at(20, 30)); k.carrier = 0; g.models[0].pos = at(0, 30); g.apply(g.casts(ESCAPE_CRATE).single(), sixes)
        g.scoreCrates(); assertEquals(6, g.vp[0]); assertEquals(0, g.vp[1])
    }

    @Test fun `a carrier escapes at any edge of either zone and stays in its Warband for Morale (p85)`() {
        for ((p, ok) in listOf(at(0, 30) to true, at(3, 0) to true, at(47, 30) to true, at(3, 30) to false, at(14, 0) to false)) {
            val g = game(Triple(0, y, p), Triple(1, y, at(40, 40)), Triple(0, y, at(30, 30)))
            g.crate(at(20, 30)).carrier = 0
            assertEquals(ok, g.casts(ESCAPE_CRATE).isNotEmpty(), "$p"); if (!ok) continue
            g.apply(g.casts(ESCAPE_CRATE).single(), sixes); g.endActivation()
            assertFalse(g.models[0].onTable); assertEquals(0, g.lostForMorale(0)); assertFalse(g.over); assertTrue(g.crates.isEmpty())
            assertEquals(p == at(47, 30), "Over the Enemy Line" in g.deeds[0]); assertFalse(0 in g.candidates(0).map { it.id })
            assertTrue(g.enemiesOf(g.models[1]).none { it.id == 0 })
        }
        val last = game(Triple(0, y, at(0, 30)), Triple(1, y, far)); last.crate(at(20, 30)).carrier = 0
        last.apply(last.casts(ESCAPE_CRATE).single(), sixes); assertTrue(last.over); assertEquals(1, last.winner, "no enemy models on the battlefield")
    }

    @Test fun `Supply Run and No Stone Left Unturned (p85)`() {
        val g = game(Triple(0, y, at(0, 30)), Triple(1, y, far), Triple(0, y, at(0, 20)), Triple(0, y, at(21, 9)))
        g.crate(at(20, 30)).carrier = 0; g.apply(g.casts(ESCAPE_CRATE).single(), sixes); assertFalse("Supply Run" in g.deeds[0])
        g.next(2); g.crate(at(20, 30)).carrier = 2; g.apply(g.casts(ESCAPE_CRATE).single(), sixes); assertTrue("Supply Run" in g.deeds[0]); assertEquals(2, g.deedBy[0]["Supply Run"])
        g.next(3); g.apply(g.casts(UNLOCK_WAGON).single(), sixes); assertFalse("No Stone Left Unturned" in g.deeds[0])
        g.models[3].pos = g.scene.markers.first { it.kind == SceneMarkerKind.DOOR && it.wagon == 3 }.cells[0]
        g.next(3); g.models[3].spellsCast.clear(); g.apply(g.casts(UNLOCK_WAGON).single(), sixes); assertTrue("No Stone Left Unturned" in g.deeds[0])
    }

    @Test fun `King of the Hill asks for three Activations running by a wagon, not on its roof (p85)`() {
        fun run(vararg ps: Pos): Boolean {
            val g = game(Triple(0, y, ps[0]), Triple(1, y, far))
            for (p in ps) { g.models[0].pos = p; g.next(0) }
            return "King of the Hill" in g.deeds[0]
        }
        val bridge = at(20, 23, 1)
        assertTrue(run(byDoor, bridge, byDoor)); assertFalse(run(byDoor, byDoor)); assertFalse(run(byDoor, byDoor, at(10, 23), byDoor))
        assertFalse(run(at(20, 23), at(20, 23), at(20, 23)), "under the bridge"); assertFalse(run(at(23, 23, 1), at(23, 23, 1), at(23, 23, 1)), "on the roof")
    }

    @Test fun `anyone by the gun who has not moved fires it, and it throws back what it hits (p84)`() {
        val roof = at(22, 22, 1)
        val g = game(Triple(0, y, roof), Triple(1, y, at(45, 24)), Triple(1, y, at(25, 25, 1)))
        fun shots() = g.legalActions().filterIsInstance<Action.Shoot>().filter { it.weaponId == tc.engine.data.TRAIN_GUN }
        assertTrue(g.models[2].pos.up == 1 && g.batteriesInReach(g.models[2]).size == 1, "the other side too")
        val gun = data.weapon(tc.engine.data.TRAIN_GUN); assertEquals("Gun Battery" to 48, gun.name to gun.range)
        val shot = shots().first { it.targetId == 1 }
        g.apply(shot, sixes); assertFalse(g.models[1].alive); assertTrue("Meat-Grinder" in g.deeds[0])
        assertEquals(1, g.batteriesInReach(g.models[2]).size, "no limit of one shot a Turn")
        val h = game(Triple(0, y, roof), Triple(1, y, at(45, 24)))
        h.apply(h.legalActions().first { it is Action.Move }, sixes); assertTrue(h.batteryGuns(h.models[0]).isEmpty(), "it has moved")
    }

    /** The AI opens wagons and carries crates off by itself, and a game with it ends. */
    @Test fun `the AI plays for the crates`() {
        val g = game(Triple(0, y, byDoor), Triple(1, y, far))
        val ai = HeuristicAi(Personality.BALANCED)
        assertTrue(g.trainWorth(g.models[0], g.casts(UNLOCK_WAGON).single()) > 0)
        val c = game(Triple(0, y, at(0, 30)), Triple(1, y, far), Triple(0, y, at(30, 30))); c.crate(at(20, 30)).carrier = 0
        assertEquals(ESCAPE_CRATE, (ai.pickAction(c, c.legalActions(), SeededRng(1)) as Action.Cast).spell)
    }

    // ---------- SIM-66: the AI passes crates on ----------

    /** Side A's carrier on open ground after its Move in Turn [turn], a yeoman of its own beside it nearer the way out, already Activated or not: what the AI does with the crate. */
    private fun handed(turn: Int, activated: Boolean = false, friend: Pos = at(12, 24), carrier: Pos = at(13, 24)): Action {
        val g = game(Triple(0, y, carrier), Triple(1, y, far), Triple(0, y, friend), Triple(0, y, at(40, 2)))
        g.crate(at(20, 30)).carrier = 0; g.turn = turn; g.act.movedOrCharged = true; g.models[2].activated = activated
        return HeuristicAi(Personality.BALANCED).pickAction(g, g.legalActions(), SeededRng(1))
    }
    private fun Action.gives(to: Int) = this is Action.Cast && spell == DROP_CRATE && targetId == to

    @Test fun `SIM-66 the AI hands its crate to a friend who can still walk on with it this Turn (p85)`() {
        assertTrue(handed(3).gives(2), handed(3).toString())
        handed(5, friend = at(4, 24), carrier = at(5, 24)).let { assertTrue(it.gives(2), "in the last Turn too, when that friend gets out: $it") }
    }

    @Test fun `SIM-66 the AI keeps its crate from a friend who has been Activated or is no nearer (p85)`() {
        assertFalse(handed(3, activated = true).gives(2)); assertFalse(handed(3, friend = at(30, 24)).gives(2))
    }

    @Test fun `SIM-66 the AI hands nothing over in the last Turn when nobody can get out (p85)`() {
        assertFalse(handed(5).gives(2)); assertEquals(0.0, game(Triple(0, y, at(13, 24)), Triple(1, y, far), Triple(0, y, at(12, 24))).let { g ->
            g.crate(at(20, 30)).carrier = 0; g.turn = 5; g.act.movedOrCharged = true; g.trainWorth(g.models[0], g.casts(DROP_CRATE).first { it.targetId == 2 }) })
    }

    @Test fun `SIM-66 a carrier goes before the friends who wait for its crate (p85)`() {
        val g = game(Triple(1, y, far), Triple(0, y, at(20, 38)), Triple(0, y, at(14, 38))); g.endActivation()
        g.crate(at(20, 30)).carrier = 1; g.turn = 3
        assertEquals(1, HeuristicAi(Personality.BALANCED).pickModel(g, g.candidates(0), SeededRng(1)).id)
        assertTrue(g.crateHaste(g.models[1]) > 0 && g.crateHaste(g.models[2]) == 0.0)
    }

    @Test fun `SIM-66 in the first two Turns the model soonest at a locked door makes for it (p84)`() {
        val g = game(Triple(0, y, at(3, 9)), Triple(1, y, far), Triple(0, y, at(3, 40)))
        fun best(m: Int) = g.trainGoals(g.models[m]).filter { it.steps(byDoor) == 0 }.maxOf { it.on }
        assertTrue(best(0) > 3 * best(2), "${best(0)} ${best(2)}"); val early = best(0)
        g.turn = 3; assertTrue(best(0) < early)
    }
}
