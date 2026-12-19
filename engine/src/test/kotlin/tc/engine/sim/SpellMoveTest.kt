package tc.engine.sim

import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** MOVE-12: spells that redeploy a model offer the human seat every legal cell, picked on the map, instead of a few sampled buttons. */
class SpellMoveTest {
    private val data = TestShared.data
    private val cache = TestShared.cache
    private fun p(x: Int, y: Int) = Pos(x, y)

    /** The first model is the active caster of side 0 with 4 Sin Markers; side 0 is the human seat when [human]. */
    private fun game(vararg ms: Triple<Int, String, Pos>, cover: Set<Pos> = emptySet(), human: Boolean = true): GameState {
        val w = 30; val h = 12
        val b = Board(w, h, List(w * h) { i -> if (Pos(i % w, i / w) in cover) Terrain.COVER else Terrain.OPEN })
        val slots = IntArray(2)
        val g = GameState(data, b, ms.mapIndexed { i, (s, key, pos) -> ModelState(i, s, slots[s]++, data.model(key), pos) }, 5, cache, ArrayList())
        if (human) g.multiStepSide = 0
        g.startTurn(SeededRng(1)); g.beginActivation(g.models[0])
        g.models.forEach { it.sin = 0 }
        g.models[0].sin = 4
        return g
    }

    /** Answers the cell question with [pick] (the index into its options) and keeps the card it was shown. */
    private class CellPicker(val pick: (List<Pos>) -> Pos) : BloodChooser by NoChoice.declineSuffering() {
        var card: CellCard? = null
        override fun chooseCell(g: GameState, card: CellCard): Pos { this.card = card; return pick(card.options) }
    }

    private fun casts(g: GameState, spell: String) = g.legalActions().filterIsInstance<Action.Cast>().filter { it.spell == spell }

    @Test fun `Left-Hand Path offers every cell in contact with terrain within 24 and lands on the one picked (Court p 13)`() {
        // Court p.13: "redeploy it in contact with a terrain piece within 24" and more than 1" from any enemy model"
        val cover = setOf(p(15, 5))
        val g = game(Triple(0, "hunter-left-hand-path", p(2, 5)), Triple(1, "yeoman", p(28, 10)), cover = cover)
        g.act.movedOrCharged = true
        val lhp = casts(g, "left-hand-path")
        assertEquals(1, lhp.size, "one Cast, the cell chosen on the map: $lhp")
        assertEquals("", lhp[0].cmd)
        val hunter = g.models[0]
        val cells = g.spellMoveCells(hunter, lhp[0])
        // a cover obstacle can be stood in, so its own cell is in contact with it too
        val around = (14..16).flatMap { x -> (4..6).map { y -> p(x, y) } }.toSet()
        assertTrue(cells.isNotEmpty() && cells.all { it in around }, "only cells touching the terrain piece: $cells")
        assertEquals(cells.toSet(), around.filter { g.walkable(it, hunter) }.toSet(), "every such cell, no sampling")

        val target = cells.last()
        val picker = CellPicker { target }
        g.choosers[0] = picker
        g.apply(lhp[0], SeededRng(1))
        assertEquals(target, hunter.pos)
        assertEquals(2, hunter.sin, "the cost (2) is paid once")
        assertTrue(picker.card!!.spellMove, "asked as a spell move (drawn in grape)")
    }

    @Test fun `the AI seat keeps its sampled Left-Hand Path destinations`() {
        val g = game(Triple(0, "hunter-left-hand-path", p(2, 5)), Triple(1, "yeoman", p(28, 10)), cover = setOf(p(15, 5)), human = false)
        g.act.movedOrCharged = true
        val lhp = casts(g, "left-hand-path")
        assertTrue(lhp.isNotEmpty() && lhp.size <= 6 && lhp.all { it.cmd.isNotEmpty() }, "$lhp")
    }

    @Test fun `Goetic Portal offers every cell within 6 and takes the carried enemy along (Mercenaries p 9)`() {
        val g = game(Triple(0, "goetic-warlock", p(10, 5)), Triple(1, "azeb-skirmisher", p(11, 5)))
        val gp = casts(g, "goetic-portal")
        assertEquals(listOf(-1, 1), gp.map { it.targetId }, "alone, or taking the adjacent enemy: $gp")
        assertTrue(gp.all { it.cmd.isEmpty() })
        val warlock = g.models[0]; val from = warlock.pos
        val cells = g.spellMoveCells(warlock, gp[1])
        assertTrue(cells.all { cheb(it, from) in 1..6 }, "within 6\"")
        assertTrue(cells.size > 6, "every cell, not six sampled ones: ${cells.size}")
        val target = cells.filter { cheb(it, from) == 6 }.maxBy { it.x }
        g.choosers[0] = CellPicker { target }
        g.apply(gp[1], SeededRng(1))
        assertEquals(target, warlock.pos)
        assertTrue(cheb(g.models[1].pos, warlock.pos) <= 1, "the enemy reappears next to the Warlock: ${g.models[1].pos}")
        assertEquals(2, warlock.sin)
    }
}
