package tc.app

import org.junit.Assert.assertEquals
import org.junit.Test
import tc.engine.play.ModelView
import tc.engine.sim.Board
import tc.engine.sim.Deck
import tc.engine.sim.Pos
import tc.engine.sim.Status
import tc.engine.sim.Terrain

/** MOVE-17: a tap on a table with decks means the level showing, and a model on the other level only where the one showing has none. */
class DeckLevelTest {
    private val board = Board(12, 8, List(96) { Terrain.OPEN }, List(96) { 0 }, decks = (4..7).associate { Pos(it, 3, 1) to Deck(3) })
    private fun mv(id: Int, p: Pos) = ModelView(id, 'a', "m$id", true, p, Status.ACTIVE, 0, 6, false, 30, atX = p.x + 0.5f, atY = p.y + 0.5f)

    @Test fun aTapMeansTheLevelShowing() {
        assertEquals(Pos(5, 3, 1), shownCell(board, 5.5f, 3.5f, 1)); assertEquals(Pos(5, 3), shownCell(board, 5.5f, 3.5f, 0))
        assertEquals("no deck there", Pos(2, 3), shownCell(board, 2.5f, 3.5f, 1))
        val on = mv(1, Pos(5, 3, 1)); val under = mv(2, Pos(5, 3)); val alone = mv(3, Pos(7, 3))
        val all = listOf(on, under, alone)
        assertEquals(1, modelUnder(board, all, 5.5f, 3.5f, 1)?.id); assertEquals(2, modelUnder(board, all, 5.5f, 3.5f, 0)?.id)
        assertEquals("only the other level has one", 3, modelUnder(board, all, 7.5f, 3.5f, 1)?.id)
        assertEquals(1, tapped(all, Pos(5, 3, 1), null)?.id); assertEquals(2, tapped(all, Pos(5, 3), null)?.id)
    }

    @Test fun aSelectedModelShowsItsLevel() {
        assertEquals(1, levelFor(board, mv(1, Pos(5, 3, 1)))); assertEquals(0, levelFor(board, mv(2, Pos(5, 3))))
        assertEquals("not at a deck: the level stays", null, levelFor(board, mv(3, Pos(1, 1))))
        assertEquals(listOf(false, true), listOf(otherLevel(board, mv(1, Pos(5, 3, 1)), 1), otherLevel(board, mv(2, Pos(5, 3)), 1)))
    }
}
