package tc.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import tc.engine.play.Fx
import tc.engine.sim.EndReason
import tc.engine.sim.Motion
import tc.engine.sim.Pos
import tc.engine.sim.SpecialFx
import tc.engine.sim.Status

/** APP-89, APP-90 (docs/plans/2026-12-17-app-85-action-bar-and-notifications.md): which actions show at the bottom, and their icons. */
class NotesTest {
    private val shot = Motion.Strike(1, 2, "Rifle", true, "DOWN", Status.ACTIVE)

    @Test fun eachKindHasItsIcon() {
        assertEquals("🎯", Notes.icon(shot))
        assertEquals("⚔", Notes.icon(Motion.Strike(1, 2, "Sword", false, "MISS", Status.ACTIVE)))
        assertEquals("✚", Notes.icon(Motion.Special(1, "Heal", 2, SpecialFx.HEAL)))
        assertEquals("▲", Notes.icon(Motion.Special(1, "Bless", 2, SpecialFx.BLESS)))
        assertEquals("▼", Notes.icon(Motion.Special(1, "Curse", 2, SpecialFx.CURSE)))
        assertEquals("✨", Notes.icon(Motion.Special(1, "Spell", 2, SpecialFx.LIGHT)))
        assertEquals("➜", Notes.icon(Motion.Travel(1, listOf(Pos(0, 0)), "move")))
        assertEquals("•", Notes.icon(Motion.Activate(1)))
        assertEquals("☠", Notes.icon(EndReason.OUT_OF_ACTION))
        assertEquals("⬇", Notes.icon(EndReason.TAKEN_DOWN))
        assertEquals("⚡✕", Notes.icon(EndReason.RISKY_FAILED))
        assertEquals("⌛", Notes.icon(EndReason.NO_ACTIONS_LEFT))
        for (r in EndReason.values()) Notes.icon(r)   // every reason has one
    }

    @Test fun onlyTheOpponentsActionsAndReactionsShowAtTheBottom() {
        val ai = Fx(1, shot, 1000, byAi = true, text = "Yuzbasi shoots")
        val mine = Fx(2, shot, 1000, byAi = false, text = "Yeoman shoots")
        val reaction = Fx(3, shot, 1000, byAi = true, text = "Janissary reacts", reaction = true)
        assertEquals("🎯 Yuzbasi shoots", Notes.caption(ai, watching = true, begun = true))
        assertNull("your own action: map and log only", Notes.caption(mine, watching = false, begun = true))
        assertEquals("🎯 Janissary reacts", Notes.caption(reaction, watching = false, begun = true))
        assertNull("not before its dice are done", Notes.caption(ai, watching = true, begun = false))
        assertNull(Notes.caption(null, watching = true, begun = true))
    }
}
