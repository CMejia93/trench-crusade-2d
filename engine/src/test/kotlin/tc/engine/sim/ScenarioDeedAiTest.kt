package tc.engine.sim

import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** SIM-60: the AI plays for the Marks, the Asset and the deeds of II Hunt for Heroes (Rulebook V1.1 p.80) and XI The High Ground (p.97). */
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
}
