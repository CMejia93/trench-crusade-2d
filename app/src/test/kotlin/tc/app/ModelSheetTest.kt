package tc.app

import org.junit.Assert.assertEquals
import org.junit.Test
import tc.engine.play.HistoryEntry
import tc.engine.sim.RollEvent
import tc.engine.sim.Tone

/** APP-53 (docs/plans/2026-12-13-app-53-model-sheet.md): what the model sheet lists for a model: its actions by Turn and its last rolls. */
class ModelSheetTest {
    private fun roll(id: Int, actor: Int?, target: Int?) = RollEvent(id, 1, "r$id", actor, target, emptyList(), "", Tone.NEUTRAL)

    @Test fun actionsAreGroupedByTurnNewestFirstKeepingTheirOrder() {
        val h = listOf(HistoryEntry(1, 7, "a"), HistoryEntry(1, 8, "other"), HistoryEntry(1, 7, "b"), HistoryEntry(2, 7, "c"))
        val g = actionsByTurn(h, 7)
        assertEquals(listOf(2, 1), g.map { it.first })
        assertEquals(listOf("a", "b"), g[1].second.map { it.text })
        assertEquals(emptyList<Pair<Int, List<HistoryEntry>>>(), actionsByTurn(h, 99))
    }

    @Test fun rollsAreTheLastFiveWithTheModelAsActorOrTargetNewestFirst() {
        val rs = (1..8).map { roll(it, if (it % 2 == 0) 7 else 3, if (it % 4 == 1) 7 else 5) } + roll(9, 4, 5)
        // rolls 1 (target 7), 2, 4, 5 (target 7), 6, 8 involve model 7; the last five, newest first
        assertEquals(listOf(8, 6, 5, 4, 2), rollsOf(rs, 7).map { it.id })
        assertEquals(emptyList<Int>(), rollsOf(rs, 99).map { it.id })
    }
}
