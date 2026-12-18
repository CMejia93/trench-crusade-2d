package tc.engine.sim

import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * RULES-8: What is Yours is Mine (Court of the Seven-Headed Serpent p.29: "remove an equal number of BLOOD MARKERS, BLESSING MARKERS OR SIN MARKERS
 * (in any combination) from a model in the spellcaster's Line of Sight (friend or foe) and place it next to the spellcaster") and Greedy Hearts (p.21:
 * "remove up to 6 BLOOD MARKERS, BLESSING MARKERS, INFECTION MARKERS or SIN MARKERS (in any combination) from models (friend or foe) within 3\" of the
 * spellcaster that are above the Weregild Threshold"). The player picks the mix; the AI's pick is the default.
 */
class MarkerTheftSpellsTest {
    private val data = TestShared.data
    private val cache = TestShared.cache
    private fun p(x: Int, y: Int) = Pos(x, y)
    private fun open(w: Int = 40, h: Int = 12) = Board(w, h, List(w * h) { Terrain.OPEN })

    /** The first model is the active caster of side 0, with [sin] Sin Markers; both sides are played by the balanced AI. */
    private fun game(vararg ms: Triple<Int, String, Pos>, sin: Int = 4, setUp: (GameState) -> Unit = {}): GameState {
        val slots = IntArray(2)
        val g = GameState(data, open(), ms.mapIndexed { i, (s, key, pos) -> ModelState(i, s, slots[s]++, data.model(key), pos) }, 5, cache, ArrayList())
        for (s in 0..1) g.choosers[s] = HeuristicAi(Personality.BALANCED)
        g.startTurn(SeededRng(1)); g.beginActivation(g.models[0])
        g.models.forEach { it.sin = 0 }
        g.models[0].sin = sin
        setUp(g)
        return g
    }

    /** Side 0 answers every marker-take prompt with [answer]; [seen] gets the suggestion and candidates it was offered. */
    private fun choose(g: GameState, answer: List<MarkerTake>, seen: MutableList<Pair<List<MarkerTake>, List<Int>>> = ArrayList()) {
        val ai = HeuristicAi(Personality.BALANCED)
        g.choosers[0] = object : Player by ai {
            override fun markerTakes(g: GameState, m: ModelState, spell: String, limit: Int, candidates: List<ModelState>, suggested: List<MarkerTake>): List<MarkerTake> {
                seen += suggested to candidates.map { it.id }; return answer
            }
        }
    }

    private fun activate(g: GameState): List<Action> {
        val ai = HeuristicAi(Personality.BALANCED); val rng = SeededRng(3); val out = ArrayList<Action>()
        while (!g.act.ended && !g.over && out.size < 30) { val a = ai.pickAction(g, g.legalActions(), rng); out += a; g.apply(a, rng) }
        return out
    }
    private fun List<Action>.cast(spell: String) = filterIsInstance<Action.Cast>().filter { it.spell == spell }

    @Test fun `What is Yours is Mine at Cost 3 takes 2 Blessing and 1 Sin Marker from an enemy when chosen (p 29)`() {
        val g = game(Triple(0, "hell-knight+what-is-yours-is-mine", p(5, 5)), Triple(1, "lieutenant", p(12, 5))) { it.models[1].blessing = 3; it.models[1].sin = 2 }
        val m = g.models[0]; val foe = g.models[1]
        choose(g, listOf(MarkerTake(1, MarkerKind.BLESSING, 2), MarkerTake(1, MarkerKind.SIN, 1)))
        g.apply(Action.Cast("what-is-yours-is-mine", 1, 3), SeededRng(1))
        assertEquals(1, foe.blessing); assertEquals(1, foe.sin)
        assertEquals(2, m.blessing)
        assertTrue(g.holdsSin(m), "a Hell Knight is DEMONIC")
        assertEquals(4 - 3 + 1, m.sin, "the Cost is paid, then the Sin Marker taken is placed next to the caster")
    }

    @Test fun `What is Yours is Mine is offered against any model in sight with a Blessing or Sin Marker, friend or foe (p 29)`() {
        val g = game(Triple(0, "hell-knight+what-is-yours-is-mine", p(5, 5)), Triple(0, "praetor", p(5, 9)), Triple(1, "lieutenant", p(20, 5))) {
            it.models[1].sin = 1; it.models[2].blessing = 1
        }
        val targets = g.castOptions(g.models[0]).cast("what-is-yours-is-mine").map { it.targetId }.toSet()
        assertEquals(setOf(1, 2), targets)
    }

    @Test fun `What is Yours is Mine takes only what the target has, and an answer above it is refused (p 29)`() {
        val g = game(Triple(0, "hell-knight+what-is-yours-is-mine", p(5, 5)), Triple(1, "lieutenant", p(12, 5))) { it.models[1].blessing = 1 }
        val seen = ArrayList<Pair<List<MarkerTake>, List<Int>>>()
        choose(g, listOf(MarkerTake(1, MarkerKind.BLESSING, 3)), seen)
        g.apply(Action.Cast("what-is-yours-is-mine", 1, 3), SeededRng(1))
        assertEquals(listOf(MarkerTake(1, MarkerKind.BLESSING, 1)), seen.single().first, "the AI's pick: the one Blessing Marker there is")
        assertEquals(0, g.models[1].blessing); assertEquals(1, g.models[0].blessing)
    }

    @Test fun `the AI casts What is Yours is Mine to take an enemy's Blessing Markers (p 29)`() {
        val g = game(Triple(0, "hell-knight+what-is-yours-is-mine", p(5, 5)), Triple(1, "lieutenant", p(20, 5))) { it.models[1].blessing = 3 }
        assertTrue(activate(g).cast("what-is-yours-is-mine").isNotEmpty())
        assertTrue(g.models[1].blessing < 3)
        assertTrue(g.models[0].blessing > 0)
    }

    @Test fun `Greedy Hearts takes up to 6 markers in any mix from several models, Blood and Infection included (p 21)`() {
        val g = game(Triple(0, "praetor+greedy-hearts", p(5, 5)), Triple(0, "hell-knight", p(5, 8)), Triple(1, "lieutenant", p(8, 5))) {
            it.turn = 4
            it.models[1].blood = 3; it.models[1].infection = 2; it.models[2].blessing = 3
        }
        val m = g.models[0]; val friend = g.models[1]; val foe = g.models[2]
        assertEquals(setOf(1, 2), g.theftCandidates(m, "greedy-hearts", -1).map { it.id }.toSet())
        choose(g, listOf(MarkerTake(1, MarkerKind.BLOOD, 2), MarkerTake(1, MarkerKind.INFECTION, 2), MarkerTake(2, MarkerKind.BLESSING, 2)))
        g.apply(Action.Cast("greedy-hearts", -1, 1), SeededRng(1))
        assertEquals(1, friend.blood); assertEquals(0, friend.infection); assertEquals(1, foe.blessing)
        assertEquals(2, m.blood); assertEquals(2, m.infection); assertEquals(2, m.blessing)
    }

    @Test fun `Greedy Hearts refuses an answer above 6 or above what a model has, and takes the AI's pick instead (p 21)`() {
        val g = game(Triple(0, "praetor+greedy-hearts", p(5, 5)), Triple(1, "lieutenant", p(8, 5))) { it.turn = 4; it.models[1].blessing = 5; it.models[1].sin = 3 }
        val m = g.models[0]; val cands = g.theftCandidates(m, "greedy-hearts", -1); val kinds = theftKinds("greedy-hearts")
        assertFalse(g.legalTakes(m, listOf(MarkerTake(1, MarkerKind.BLESSING, 5), MarkerTake(1, MarkerKind.SIN, 2)), cands, kinds, 6), "7 in all")
        assertFalse(g.legalTakes(m, listOf(MarkerTake(1, MarkerKind.BLESSING, 6)), cands, kinds, 6), "it has only 5")
        assertFalse(g.legalTakes(m, listOf(MarkerTake(0, MarkerKind.BLESSING, 1)), cands, kinds, 6), "not a candidate")
        assertTrue(g.legalTakes(m, listOf(MarkerTake(1, MarkerKind.BLESSING, 4), MarkerTake(1, MarkerKind.SIN, 2)), cands, kinds, 6))
        val seen = ArrayList<Pair<List<MarkerTake>, List<Int>>>()
        choose(g, listOf(MarkerTake(1, MarkerKind.BLESSING, 5), MarkerTake(1, MarkerKind.SIN, 3)), seen)
        g.apply(Action.Cast("greedy-hearts", -1, 1), SeededRng(1))
        val auto = seen.single().first
        assertTrue(auto.sumOf { it.n } <= 6)
        assertEquals(5 - auto.filter { it.kind == MarkerKind.BLESSING }.sumOf { it.n }, g.models[1].blessing)
        assertEquals(3 - auto.filter { it.kind == MarkerKind.SIN }.sumOf { it.n }, g.models[1].sin)
    }

    @Test fun `a model exactly at the Weregild Threshold is not a Greedy Hearts candidate, one above it is (p 21)`() {
        val at = game(Triple(0, "praetor+greedy-hearts", p(5, 5)), Triple(1, "heretic-captain", p(8, 5))) { it.turn = 2; it.models[1].blessing = 2 }
        assertEquals(80, at.ducatValue(at.models[1])); assertEquals(80, at.thresholdFor(at.models[1]))
        assertTrue(at.theftCandidates(at.models[0], "greedy-hearts", -1).isEmpty())
        assertTrue(at.castOptions(at.models[0]).cast("greedy-hearts").isEmpty())
        val above = game(Triple(0, "praetor+greedy-hearts", p(5, 5)), Triple(1, "heretic-captain", p(8, 5))) { it.turn = 3; it.models[1].blessing = 2 }
        assertEquals(listOf(1), above.theftCandidates(above.models[0], "greedy-hearts", -1).map { it.id })
    }

    @Test fun `the AI never takes an enemy's Blood or Infection Markers onto its caster`() {
        val g = game(Triple(0, "praetor+greedy-hearts", p(5, 5)), Triple(1, "lieutenant", p(8, 5))) { it.turn = 4; it.models[1].blood = 3; it.models[1].infection = 3; it.models[1].blessing = 1 }
        val (takes, _) = g.suggestTakes(g.models[0], g.theftCandidates(g.models[0], "greedy-hearts", -1), theftKinds("greedy-hearts"), 6)
        assertEquals(listOf(MarkerTake(1, MarkerKind.BLESSING, 1)), takes)
    }
}
