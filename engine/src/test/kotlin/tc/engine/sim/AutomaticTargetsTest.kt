package tc.engine.sim

import tc.engine.data.WeaponDef
import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * SIM-41, AUTOMATIC (X) (Rulebook p.24): X Ranged Attacks, one after another, that "can target different enemy models if desired, as long as they are all
 * within 6" of each other"; each is resolved "using steps 2 to 6 of the Ranged Attack Sequence" (p.20), so each picks its target and, when that target is
 * next to a friend of the shooter, rolls for Shooting into Melee.
 */
class AutomaticTargetsTest {
    private val data = TestShared.data
    private val praetor = "praetor+heavy-flamethrower"
    private val nun = "stigmatic-nun"
    private val OUT = listOf(6, 6, 6); private val MINOR = listOf(1, 2, 2)

    /** Answers the target question from [picks] (model ids, in order; null: the default) and keeps what it was asked. */
    private class Picker(vararg picks: Int?) : BloodChooser by NoChoice {
        private val left = ArrayDeque(picks.toList())
        val asked = ArrayList<Pair<List<Int>, Int>>()
        override fun mortalSuffering(g: GameState, by: ModelState, target: ModelState, rule: String) = false   // Blood Markers, as a Wrath warband places
        override fun automaticTarget(g: GameState, shooter: ModelState, weapon: WeaponDef, shot: Int, shots: Int, options: List<ModelState>, suggested: ModelState): ModelState? {
            asked += options.map { it.id }.sorted() to suggested.id
            val id = left.removeFirstOrNull() ?: return null
            return g.model(id)
        }
    }

    private fun game(picker: BloodChooser, vararg ms: Triple<Int, String, Pos>): GameState {
        val w = 40
        val g = GameState(data, Board(w, 16, List(w * 16) { Terrain.OPEN }), ms.mapIndexed { i, (s, key, pos) -> ModelState(i, s, i, data.model(key), pos) }, 5, TestShared.cache, ArrayList())
        g.choosers[0] = picker; g.choosers[1] = NoChoice
        g.startTurn(SeededRng(1)); g.beginActivation(g.models[0])
        return g
    }
    private fun GameState.shoot(weapon: String, vararg dice: List<Int>) = doShoot(models[0], models[1], data.weapon(weapon), ScriptedRng(dice.toList().flatten()))
    private fun twoNuns(picker: BloodChooser) = game(picker, Triple(0, praetor, Pos(2, 5)), Triple(1, nun, Pos(8, 5)), Triple(1, nun, Pos(8, 8)))

    @Test fun `a model taken Out of Action is not shot again, the next shot goes to another and the log says so (p 22, p 24)`() {
        val g = twoNuns(Picker())
        g.shoot("heavy-flamethrower", OUT, MINOR)
        assertEquals(Status.OUT, g.models[1].status)
        assertEquals(0, g.models[1].blood, "no marker on a model off the table")
        assertEquals(Status.ACTIVE, g.models[2].status)
        assertTrue(g.models[2].blood > 0, "the second shot hit the other Nun")
        assertTrue(g.log!!.any { "shot 2 of 2" in it && "Stigmatic Nun" in it }, "${g.log}")
    }

    @Test fun `the player may move a later shot to another model while the first still stands (p 24)`() {
        val pick = Picker(2)
        val g = twoNuns(pick)
        g.shoot("heavy-flamethrower", MINOR, OUT)
        assertEquals(listOf(listOf(1, 2) to 1), pick.asked, "asked once, the current target suggested")
        assertEquals(Status.ACTIVE, g.models[1].status); assertEquals(Status.OUT, g.models[2].status)
    }

    @Test fun `with no answer the shots stay on the target while it stands, and say nothing (p 24)`() {
        val g = twoNuns(Picker())
        g.shoot("heavy-flamethrower", MINOR, MINOR)
        assertEquals(0, g.models[2].blood)
        assertFalse(g.log!!.any { "shot 2 of 2" in it })
    }

    @Test fun `every target is within 6 of every other one chosen, not only of the first (p 24)`() {
        // 1 and 2 are 5" apart, 1 and 3 are 5" apart the other way: 2 and 3 are 10" apart
        val g = game(Picker(), Triple(0, "janissary+machine-gun", Pos(2, 8)), Triple(1, "wretched", Pos(12, 8)), Triple(1, "wretched", Pos(12, 3)), Triple(1, "wretched", Pos(12, 13)))
        val (a, b, c) = g.models.drop(1); val w = data.weapon("machine-gun")
        assertEquals(setOf(a, b, c), g.automaticTargets(g.models[0], w, listOf(a)).toSet())
        assertEquals(setOf(a, b), g.automaticTargets(g.models[0], w, listOf(a, b)).toSet())
        assertEquals(setOf(a, c), g.automaticTargets(g.models[0], w, listOf(a, c)).toSet())
    }

    @Test fun `FOCUSED FIRE never switches and a single target asks nothing (Rulebook p 37)`() {
        val focused = Picker(2)
        val g = game(focused, Triple(0, "janissary+automatic-rifle", Pos(2, 5)), Triple(1, nun, Pos(8, 5)), Triple(1, nun, Pos(8, 8)))
        g.doShoot(g.models[0], g.models[1], data.weapon("automatic-rifle"), SeededRng(3))
        assertTrue(focused.asked.isEmpty())
        assertEquals(0, g.models[2].blood); assertEquals(Status.ACTIVE, g.models[2].status)
        val alone = Picker()
        val h = game(alone, Triple(0, praetor, Pos(2, 5)), Triple(1, nun, Pos(8, 5)), Triple(1, nun, Pos(30, 8)))
        h.shoot("heavy-flamethrower", MINOR, MINOR)
        assertTrue(alone.asked.isEmpty(), "the other Nun is out of range")
    }

    @Test fun `each shot at a model next to a friend rolls for Shooting into Melee (p 20, p 24)`() {
        // the friend stands beside the second Nun only: the first shot rolls nothing, the second strays on a 1-3
        fun start() = game(Picker(2), Triple(0, praetor, Pos(2, 5)), Triple(1, nun, Pos(8, 5)), Triple(1, nun, Pos(8, 9)), Triple(0, "wretched", Pos(8, 10)))
        val stray = start()
        stray.shoot("heavy-flamethrower", MINOR, listOf(3), OUT)
        assertEquals(Status.OUT, stray.models[3].status, "it strays to the friend"); assertEquals(Status.ACTIVE, stray.models[2].status)
        val clean = start()
        val titles = ArrayList<String>(); clean.rollListener = { titles += it.title }
        clean.shoot("heavy-flamethrower", MINOR, listOf(4), OUT)
        assertEquals(Status.ACTIVE, clean.models[3].status); assertEquals(Status.OUT, clean.models[2].status)
        assertEquals(1, titles.count { it.startsWith("SHOOTING INTO MELEE") }, "one D6, for the one shot at a model beside the friend (APP-273): $titles")
    }
}
