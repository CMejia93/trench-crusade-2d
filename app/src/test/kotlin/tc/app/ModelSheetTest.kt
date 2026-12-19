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

    /** APP-142: each roll comes right after the action that claims it; one nobody claims goes into its model's Activation of that turn. */
    @Test fun timelinePutsEachRollAfterItsActionAndAnUnclaimedOneInItsActivation() {
        val h = listOf(
            HistoryEntry(1, 7, "dash", 1, rollIds = listOf(1)), HistoryEntry(1, 8, "enemy", 2, rollIds = listOf(3)),
            HistoryEntry(1, 7, "shoot", 3, rollIds = listOf(4, 5)), HistoryEntry(2, 7, "later", 4, rollIds = listOf(9)),
        )
        // roll 2: model 7 rolled at in turn 1, claimed by nobody; between its first Activation's roll (1) and the third's (4); roll 6 is another model's
        val rs = listOf(roll(1, 7, null), roll(2, 8, 7), roll(3, 8, null), roll(4, 7, 8), roll(5, 7, 8), roll(6, 8, 3), roll(9, 7, null))
        val t = timeline(h, rs, 7)
        assertEquals(listOf(2 to 4, 1 to 3, 1 to 1), t.map { it.turn to it.activation })
        assertEquals(listOf(listOf(9)), t[0].entries.map { e -> e.rolls.map { it.id } })
        assertEquals(listOf(listOf(4, 5)), t[1].entries.map { e -> e.rolls.map { it.id } })
        assertEquals(listOf(listOf(1)), t[2].entries.map { e -> e.rolls.map { it.id } })
        assertEquals(listOf(2), t[2].loose.map { it.id })
        assertEquals(emptyList<Int>(), t[1].loose.map { it.id } + t[0].loose.map { it.id })
        assertEquals(emptyList<TimelineGroup>(), timeline(h, rs, 99))
    }

    @Test fun anActionWithoutRollsListsNone() {
        val t = timeline(listOf(HistoryEntry(1, 7, "stand", 1)), listOf(roll(1, 3, 5)), 7)
        assertEquals(listOf(emptyList<Int>()), t.single().entries.map { e -> e.rolls.map { it.id } })
    }
}
