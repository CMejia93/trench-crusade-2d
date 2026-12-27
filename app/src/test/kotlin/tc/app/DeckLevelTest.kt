package tc.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import tc.engine.play.HeightCut
import tc.engine.play.ModelView
import tc.engine.sim.Board
import tc.engine.sim.Deck
import tc.engine.sim.Pos
import tc.engine.sim.Status
import tc.engine.sim.Terrain

/** MOVE-17: a tap on a table with decks means the deck where it shows and the ground where it does not (APP-246), and a model on the other level only where the one showing has none. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class DeckLevelTest {
    private val board = Board(12, 8, List(96) { Terrain.OPEN }, List(96) { 0 }, decks = (4..7).associate { Pos(it, 3, 1) to Deck(3) })
    private val up = HeightCut.NONE
    private val low = HeightCut(2)
    private fun mv(id: Int, p: Pos) = ModelView(id, 'a', "m$id", true, p, Status.ACTIVE, 0, 6, false, 30, atX = p.x + 0.5f, atY = p.y + 0.5f)

    @Test fun aTapMeansTheLevelShowing() {
        assertEquals(Pos(5, 3, 1), shownCell(board, 5.5f, 3.5f, up)); assertEquals(Pos(5, 3), shownCell(board, 5.5f, 3.5f, low))
        assertEquals("no deck there", Pos(2, 3), shownCell(board, 2.5f, 3.5f, up))
        val on = mv(1, Pos(5, 3, 1)); val under = mv(2, Pos(5, 3)); val alone = mv(3, Pos(7, 3))
        val all = listOf(on, under, alone)
        assertEquals(1, modelUnder(board, all, 5.5f, 3.5f, up)?.id); assertEquals(2, modelUnder(board, all, 5.5f, 3.5f, low)?.id)
        assertEquals("only the other level has one", 3, modelUnder(board, all, 7.5f, 3.5f, up)?.id)
        assertEquals(1, tapped(all, Pos(5, 3, 1), null)?.id); assertEquals(2, tapped(all, Pos(5, 3), null)?.id)
    }

    @Test fun aModelOnTheLevelThatDoesNotShowIsMarked() {
        val on = mv(1, Pos(5, 3, 1)); val under = mv(2, Pos(5, 3)); val beside = mv(3, Pos(1, 1))
        assertEquals(listOf(false, true, false), listOf(on, under, beside).map { otherLevel(board, it, up) })
        assertEquals(listOf(true, false, false), listOf(on, under, beside).map { otherLevel(board, it, low) })
    }

    /** APP-246: a model on a deck that is not drawn still is, unless it is right over another one. */
    @Test fun onlyAModelRightOverAnotherIsLeftOut() {
        val on = mv(1, Pos(5, 3, 1)); val under = mv(2, Pos(5, 3)); val alone = mv(3, Pos(7, 3, 1)); val all = listOf(on, under, alone)
        assertEquals(setOf(1), overAnother(board, all, low, null)); assertEquals("the active one never", emptySet<Int>(), overAnother(board, all, low, 1))
        assertEquals("the deck shows", emptySet<Int>(), overAnother(board, all, up, null))
    }

    @Test fun onlyWhatIsAboveTheCeilingIsVeiled() {
        val b = Board(12, 8, List(96) { Terrain.OPEN }, List(96) { if (it % 12 == 9) 3 else 0 }, decks = board.decks)
        val s = CutShape(b, low, 10f)
        assertEquals(androidx.compose.ui.geometry.Rect(90f, 0f, 100f, 80f), s.ground!!.getBounds()); assertNull("the deck is not drawn, so nothing of it is veiled", s.decks)
        assertNull(CutShape(b, HeightCut(5), 10f).ground); assertNull(deckShape(b, 10f, low)); assertEquals(40f, deckShape(b, 10f, up)!!.getBounds().left)
    }
}
