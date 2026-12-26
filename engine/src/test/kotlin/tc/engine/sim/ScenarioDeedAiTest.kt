package tc.engine.sim

import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** SIM-60, SIM-61: the AI plays for what its scenario scores: II Hunt for Heroes (Rulebook V1.1 p.80), XI The High Ground (p.97), III Relic Hunt (p.81) and VII Supply Raid (p.89-90). */
class ScenarioDeedAiTest {
    private val data = TestShared.data
    private val cache = TestShared.cache
    private val soldier = "azeb-skirmisher"

    /** An open board of the book's size: rim 2, 6" zones, parapets of 2". */
    private fun open() = Maps.board(MapLayout("bare", "Bare", 36, 36, emptyList(), zone = 6))

    private fun game(sc: Scenario, vararg ms: Triple<Int, String, Pos>, turn: Int = 1, board: Board = open(), left: Int = 0, set: GameState.() -> Unit = {}): GameState {
        val models = ms.mapIndexed { i, (side, id, pos) -> ModelState(i, side, i, data.model(id), pos) }
        val g = GameState(data, board, models, sc.turns, cache, scenario = sc, leftSide = left)
        g.turn = turn - 1; g.set(); g.startTurn(SeededRng(1)); g.beginActivation(models[0])
        for (m in models) m.toughUsed = true
        return g
    }
    private fun GameState.pick(deeds: Boolean = true) = HeuristicAi(Personality.BALANCED, sceneDeeds = deeds).pickAction(this, legalActions(), SeededRng(5))
    private fun GameState.worth(a: Int, t: Int, melee: Boolean = true, dive: Boolean = false): Double {
        val m = models[a]; val w = (if (melee) meleeWeapons(m) else rangedWeapons(m)).first(); val e = models[t]
        return sceneKillWorth(m, w, e, attackContext(m, w, e, dive = dive), m.pos, e.pos)
    }

    @Test fun `II - a Mark is worth its 2 VP, more to the Asset and when it is the last one (p80)`() {
        val g = game(Scenario.II, Triple(0, soldier, Pos(20, 10)), Triple(1, soldier, Pos(21, 10)), Triple(1, soldier, Pos(20, 11)), Triple(0, soldier, Pos(20, 9)))
        g.scene.marks[0] += listOf(1, 2); g.scene.asset[0] = 3
        assertEquals(24.0, g.worth(0, 1)); assertEquals(36.0, g.worth(3, 1), "High Risk, High Reward")
        g.models[2].status = Status.OUT; assertEquals(36.0, g.worth(0, 1), "Kill their Leaders")
        g.deeds[0]["High Risk, High Reward"] = 1; assertEquals(36.0, g.worth(3, 1), "a deed once")
        g.scene.marks[0].clear(); assertEquals(0.0, g.worth(0, 1))
    }

    @Test fun `II - it shoots the Mark, not the dearer model beside it (p80)`() {
        val dear = "sniper-priest"
        fun g(marked: Boolean) = game(Scenario.II, Triple(0, soldier, Pos(20, 18)), Triple(1, "trench-cleric", Pos(28, 17)), Triple(1, dear, Pos(28, 19))) { if (marked) scene.marks[0] += 1 }
        assertTrue(g(true).let { it.aiWorth(it.models[2]) > it.aiWorth(it.models[1]) })
        fun GameState.target(deeds: Boolean = true) = (legalActions().filterIsInstance<Action.Shoot>().let { l -> HeuristicAi(Personality.BALANCED, sceneDeeds = deeds).pickAction(this, l, SeededRng(5)) } as Action.Shoot).targetId
        assertEquals(2, g(false).target()); assertEquals(1, g(true).target()); assertEquals(2, g(true).target(deeds = false), "the AI before")
    }

    @Test fun `II - the Asset walks into the enemy zone in the last Turns when it is safe there, and no other model does (p80, Linebreaker)`() {
        for (left in listOf(true, false)) for (asset in listOf(true, false)) {
            val from = if (left) Pos(31, 1) else Pos(12, 1); val foe = if (left) Pos(12, 34) else Pos(31, 34)
            val g = game(Scenario.II, Triple(0, soldier, from), Triple(1, soldier, foe), turn = 5, left = if (left) 0 else 1) { if (asset) scene.asset[0] = 0 }
            val a = g.pick(); val to = (a as? Action.Move)?.to
            assertEquals(asset, to != null && Deployment.inZone(g, 1, to), "left $left, asset $asset: $a")
        }
        // not in Turn 2, and not once it has infiltrated
        val early = game(Scenario.II, Triple(0, soldier, Pos(31, 1)), Triple(1, soldier, Pos(12, 34)), turn = 2) { scene.asset[0] = 0 }.pick()
        assertFalse(early is Action.Move && early.to.x >= 36, "$early")
    }

    @Test fun `XI - a Diving Charge and the deeds of the pieces count (p97)`() {
        val b = Scenario.XI.board(); val (low, high) = Scenario.XI.objectives.sortedBy { b.objectiveHeight(it) }.let { it.first() to it.last() }
        val g = game(Scenario.XI, Triple(0, soldier, low), Triple(1, soldier, high), Triple(1, soldier, Pos(low.x + 1, low.y)), board = b)
        assertEquals(12.0, g.worth(0, 1, melee = false), "Down with You"); assertEquals(0.0, g.worth(0, 2, melee = false), "the same piece")
        assertEquals(24.0, g.worth(0, 2, dive = true) - g.worth(0, 2), "1 VP for the Diving Charge, 1 for Death From Above")
        g.deeds[0]["Down with You"] = 1; g.deeds[0]["Death From Above"] = 1
        assertEquals(0.0, g.worth(0, 1, melee = false)); assertEquals(12.0, g.worth(0, 2, dive = true) - g.worth(0, 2))
    }

    @Test fun `scenarios without such picks count nothing (Death From Above of IX included)`() {
        val g = game(Scenario.IX, Triple(0, soldier, Pos(20, 10)), Triple(1, soldier, Pos(21, 10)))
        assertEquals(0.0, g.worth(0, 1, dive = true))
    }

    /** Rulebook p.80, p.97: the picks are secret. The AI chooses the same whatever its opponent picked. */
    @Test fun `what the player picked in secret changes nothing the AI does`() {
        val a = Warband("a", listOf("lieutenant", "shock-trooper", "shock-trooper", "sniper-priest", "yeoman", "yeoman"))
        val b = Warband("b", listOf("yuzbasi", "janissary", "janissary", "azeb-skirmisher", "azeb-skirmisher"))
        for (sc in listOf(Scenario.II, Scenario.XI)) for (turn in listOf(1, sc.turns)) {
            fun choices(other: Int): List<Action> = (0..5).map { id ->
                val g = Simulator.newGameUndeployed(data, cache, a, b, true, sc)
                Deployment.run(g, SeededRng(2), humanSide = null) { error("no human") }
                if (sc === Scenario.II) { g.scene.marks[1].clear(); g.scene.marks[1] += if (other == 0) listOf(0) else listOf(3, 1); g.scene.asset[1] = if (other == 0) 6 else 7 } else g.scene.priority[1] = other
                g.turn = turn - 1; g.startTurn(SeededRng(3)); g.beginActivation(g.model(id), SeededRng(4))
                HeuristicAi(Personality.BALANCED).pickAction(g, g.legalActions(), SeededRng(5))
            }
            assertEquals(choices(0), choices(3), "${sc.id} Turn $turn")
        }
    }

    // ---------- SIM-61: III Relic Hunt (Rulebook p.81) and VII Supply Raid (p.89-90) ----------

    private val gunner = "azeb-skirmisher+machine-gun"
    private val far = Pos(38, 1)
    private fun GameState.caches(vararg at: Pos) { at.forEachIndexed { i, c -> scene.markers += sceneMarker(SceneMarkerKind.CACHE, i + 1, Pt.centreOf(c)) } }
    private fun GameState.goal(k: Int, m: Int = 0, deeds: Boolean = true) = goals(models[m], deeds)[k]
    private fun claim(k: Int) = Action.Cast(CLAIM_RELIC, cmd = "$k")

    @Test fun `III - a kill by a Reliquary and a third kill count (p81)`() {
        val g = game(Scenario.III, Triple(0, soldier, Pos(23, 14)), Triple(1, soldier, Pos(22, 14)), Triple(1, soldier, Pos(23, 11))) { placeRelics() }
        assertEquals(12.0, g.worth(0, 1), "Protect the Relic"); assertEquals(0.0, g.worth(0, 2))
        g.models[0].enemyKills = 2; assertEquals(24.0, g.worth(0, 1), "and Blood Sacrifice"); assertEquals(12.0, g.worth(0, 2))
        g.deeds[0]["Blood Sacrifice"] = 1; g.deeds[0]["Protect the Relic"] = 1; assertEquals(0.0, g.worth(0, 1))
    }

    @Test fun `III - a second Reliquary, a third Turn beside one, and a claim past the limit (p81)`() {
        val g = game(Scenario.III, Triple(0, soldier, Pos(22, 14)), Triple(1, soldier, far), turn = 3) { placeRelics() }
        val m = g.models[0]
        assertEquals(18.0, g.markerWorth(m, claim(5)))
        g.scene.claims[m.id] = tc.engine.platform.HashSet<Int>().also { it.add(5) }
        assertEquals(30.0, g.markerWorth(m, claim(5)), "Relic Hunter"); assertEquals(18.0, g.markerWorth(m, claim(4)), "the same one again"); assertEquals(18.0, g.markerWorth(m, claim(5), deeds = false))
        assertEquals(12.0, g.goal(5).on - g.goal(5, deeds = false).on); assertEquals(0.0, g.goal(4).on - g.goal(4, deeds = false).on)
        g.scene.claims.clear(); g.scene.guarding[m.id] = 2 to 1
        assertEquals(12.0, g.goal(4).on - g.goal(4, deeds = false).on, "Implacable Control: Turns 2, 3 and 4"); assertEquals(0.0, g.goal(3).on - g.goal(3, deeds = false).on)
        g.scene.guarding[m.id] = 1 to 1; assertEquals(0.0, g.goal(4).on - g.goal(4, deeds = false).on, "the run is broken")
        for (k in 0..3) g.scene.markers[k].claimedBy = 0
        assertEquals(6.0, g.markerWorth(m, claim(5)), "only what it denies")
    }

    @Test fun `III - it wants only a Reliquary its base can come near, from where it can claim it (p81)`() {
        val b = Maps.board(Maps.byId("burnt-convoy")!!)
        fun at(id: String, p: Pos, deeds: Boolean) = game(Scenario.III, Triple(0, id, p), Triple(1, soldier, far), turn = 3, board = b) { placeRelics(); for (k in 0..3) scene.markers[k].gone = true }.let { g -> g.goals(g.models[0], deeds) }
        // Reliquary 5 lies against the 4" wall of the Redoubt: beside it on the ground, and on the floor 3" up behind the wall
        val ground = Pos(22, 14); val floor = Pos(22, 16)
        assertEquals(listOf(0, 0), listOf(ground, floor).map { at(soldier, ground, false)[0].steps(it) }, "the AI before")
        assertEquals(listOf(0, 1), listOf(ground, floor).map { at(soldier, ground, true)[0].steps(it) })
        assertEquals(2, at("mech-infantry", Pos(22, 11), false).size); assertEquals(0, at("mech-infantry", Pos(22, 11), true).size, "no room for 40 mm")
    }

    @Test fun `VII - each kill counts, and one in the defender's zone more (p90)`() {
        val g = game(Scenario.VII, Triple(1, soldier, Pos(37, 10)), Triple(0, soldier, Pos(36, 10)), Triple(0, soldier, Pos(36, 11))) { scene.attacker = 0; caches(Pos(20, 20)) }
        assertEquals(24.0, g.worth(0, 1), "Stop Them!"); g.deeds[1]["Stop Them!"] = 1; assertEquals(12.0, g.worth(0, 1))
    }

    @Test fun `VII - a HEAVY gun wants to be where it can fire at a cache, others beside it (p89)`() {
        val g = game(Scenario.VII, Triple(0, gunner, Pos(12, 10)), Triple(1, soldier, far), Triple(0, soldier, Pos(12, 12))) { scene.attacker = 0; caches(Pos(26, 10)) }
        assertEquals(0, g.goal(0).steps(Pos(12, 10))); assertTrue(g.goal(0, deeds = false).steps(Pos(12, 10)) > 0); assertTrue(g.goal(0, m = 2).steps(Pos(12, 12)) > 0)
    }

    @Test fun `VII - a free defender goes to the bare cache, not to the one a friend looks after (p90)`() {
        fun g() = game(Scenario.VII, Triple(1, "yeoman", Pos(30, 14)), Triple(1, "yeoman", Pos(30, 11)), Triple(0, soldier, Pos(6, 34)), Triple(0, soldier, Pos(6, 30))) { scene.attacker = 0; caches(Pos(30, 10), Pos(30, 22)) }
        val g = g(); assertEquals(12.0, g.goal(0).on); assertEquals(36.0, g.goal(1).on); assertEquals(36.0, g.goal(0, m = 1).on)
        fun toward(a: Action) = when (a) { is Action.Move -> a.to; is Action.Dash -> a.to; else -> null }?.let { cheb(it, Pos(30, 22)) } ?: 8
        assertTrue(toward(g.pick()) < 8, "${g.pick()}")
        // three left: Save the Supplies!
        val h = game(Scenario.VII, Triple(1, soldier, Pos(30, 14)), Triple(0, soldier, Pos(6, 34))) { scene.attacker = 0; caches(Pos(30, 10), Pos(30, 22), Pos(22, 30)) }
        assertEquals(48.0, h.goal(0).on)
    }
}
