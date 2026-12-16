package tc.app

import org.junit.Assert.assertEquals
import org.junit.Test
import tc.engine.play.HistoryEntry
import tc.engine.sim.RollEvent
import tc.engine.sim.Tone

/** APP-53 (docs/plans/2026-12-13-app-53-model-sheet.md): what the model sheet lists for a model: its actions by Activation and its last rolls. */
class ModelSheetTest {
    private fun roll(id: Int, actor: Int?, target: Int?) = RollEvent(id, 1, "r$id", actor, target, emptyList(), "", Tone.NEUTRAL)

    @Test fun twoActivationsInOneTurnGiveTwoGroupsNewestFirstKeepingTheirOrder() {
        val h = listOf(HistoryEntry(1, 7, "a", 1), HistoryEntry(1, 7, "b", 1), HistoryEntry(1, 8, "other", 2), HistoryEntry(1, 7, "c", 3), HistoryEntry(2, 7, "d", 4))
        val g = actionsByActivation(h, 7)
        assertEquals(listOf(2 to 4, 1 to 3, 1 to 1), g.map { it.turn to it.activation })
        assertEquals(listOf("a", "b"), g[2].entries.map { it.text })
        assertEquals(listOf(false, false, false), g.map { it.reaction })
        assertEquals(emptyList<ActionGroup>(), actionsByActivation(h, 99))
    }

    @Test fun aReactionInAnEnemysActivationIsItsOwnGroup() {
        val h = listOf(HistoryEntry(1, 7, "a", 1), HistoryEntry(1, 8, "enemy", 2), HistoryEntry(1, 7, "evades 3", 2, reaction = true))
        val g = actionsByActivation(h, 7)
        assertEquals(listOf(true, false), g.map { it.reaction })
        assertEquals(listOf("evades 3"), g[0].entries.map { it.text })
    }

    @Test fun entriesWithoutAnActivationNumberGroupByTurn() {
        val h = listOf(HistoryEntry(1, 7, "a"), HistoryEntry(1, 7, "b"), HistoryEntry(2, 7, "c"))
        assertEquals(listOf(listOf("c"), listOf("a", "b")), actionsByActivation(h, 7).map { g -> g.entries.map { it.text } })
    }

    @Test fun rollsAreTheLastFiveWithTheModelAsActorOrTargetNewestFirst() {
        val rs = (1..8).map { roll(it, if (it % 2 == 0) 7 else 3, if (it % 4 == 1) 7 else 5) } + roll(9, 4, 5)
        // rolls 1 (target 7), 2, 4, 5 (target 7), 6, 8 involve model 7; the last five, newest first
        assertEquals(listOf(8, 6, 5, 4, 2), rollsOf(rs, 7).map { it.id })
        assertEquals(emptyList<Int>(), rollsOf(rs, 99).map { it.id })
    }
}
