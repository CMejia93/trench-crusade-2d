package tc.engine.play

import tc.engine.sim.Pos
import tc.engine.sim.Scenario
import tc.engine.sim.TestShared
import tc.engine.sim.Warband
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** RULES-34: the player with Lordship of This World picks a piece and a place, sees the table so, and keeps it (Rulebook p.72). */
class LordshipPromptTest {
    @Test fun `picking a piece, its place and keeping it changes the table the screen shows`() {
        val mine = Warband("me", listOf("praetor+lordship-of-this-world", "hell-knight", "wretched")); val theirs = Warband("ai", listOf("yuzbasi", "janissary"))
        val s = InteractiveSession(TestShared.data, mine, theirs, Scenario.SKIRMISH, 3L, 0, manualDeploy = false, blessingPrompts = true).noPause()
        val start = s.state.board; val seen = ArrayList<String>(); var from: Pos? = null; var to: Pos? = null; var shown = false
        val done = CountDownLatch(1)
        s.listener = { p ->
            when (p) {
                is Prompt.ChooseCell -> { seen += "cell"; val at = p.card.options.last(); if (from == null) from = at else to = at; s.chooseCell(at) }
                is Prompt.Choose -> { seen += "keep"; shown = s.shownBoard !== start && s.shownBoard === s.state.board; s.choose(0) }
                is Prompt.PickModel, is Prompt.GoFirst -> done.countDown()
                else -> {}
            }
        }
        s.pace = 0.0
        s.start()
        assertTrue(done.await(60, TimeUnit.SECONDS), "last prompt ${s.prompt::class.simpleName}")
        assertEquals(listOf("cell", "cell", "keep"), seen); assertTrue(shown, "the table is shown changed before the player keeps it")
        val piece = start.featureAt(from!!)!!
        val after = s.state.board.feature(piece.id)!!
        assertEquals(piece.cells.size, after.cells.size); assertTrue(piece.cells != after.cells && to!! in after.cells)
        assertTrue(s.log.any { "Mark of the Pit" in it }, s.log.take(20).toString())
        s.stop()
    }
}
