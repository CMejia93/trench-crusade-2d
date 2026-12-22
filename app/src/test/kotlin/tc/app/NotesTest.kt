package tc.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import tc.engine.play.EndNote
import tc.engine.play.Fx
import tc.engine.sim.ActivationEnd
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
        assertEquals("▶", Notes.icon(Motion.Activate(1)))
        assertEquals("☠", Notes.icon(EndReason.OUT_OF_ACTION))
        assertEquals("⬇", Notes.icon(EndReason.TAKEN_DOWN))
        assertEquals("⚡✕", Notes.icon(EndReason.RISKY_FAILED))
        assertEquals("⌛", Notes.icon(EndReason.NO_ACTIONS_LEFT))
        assertEquals("📜", Notes.icon(EndReason.RULE))
        // APP-185: every reason has one of its own kind, never a neutral dot
        for (r in EndReason.values()) assertTrue("$r", Notes.icon(r).isNotBlank() && Notes.icon(r) != "•")
        for (x in SpecialFx.values()) assertTrue("$x", Notes.icon(Motion.Special(1, "x", 2, x)).isNotBlank())
    }

    @Test fun onlyTheOpponentsActionsAndReactionsShowAtTheBottom() {
        val ai = Fx(1, shot, 1000, byAi = true, text = "Yuzbasi shoots")
        val mine = Fx(2, shot, 1000, byAi = false, text = "Yeoman shoots")
        val reaction = Fx(3, shot, 1000, byAi = true, text = "Janissary reacts", reaction = true)
        assertEquals(Notes.Note("🎯", "Yuzbasi shoots", mine = false, actor = 1), Notes.of(ai, watching = true, begun = true))
        assertNull("your own action: map and log only", Notes.of(mine, watching = false, begun = true))
        assertEquals(Notes.Note("🎯", "Janissary reacts", mine = false, actor = 1), Notes.of(reaction, watching = false, begun = true))
        assertNull("not before its dice are done", Notes.of(ai, watching = true, begun = false))
        assertNull(Notes.of(null, watching = true, begun = true))
    }

    /** APP-185: the end of an Activation is told in the same way, an icon and a message with the Turn folded in, for every reason. */
    @Test fun everyEndIsANoteWithAnIconAndAMessage() {
        for (r in EndReason.values()) for (mine in listOf(true, false)) {
            val end = ActivationEnd(4, 0, 2, r)
            val n = Notes.of(EndNote(1, end, "Yeoman", mine, end.message("Yeoman", mine), 0))
            assertEquals(Notes.icon(r), n.icon)
            assertEquals("Turn 2 · " + end.message("Yeoman", mine), n.message)
            assertEquals(mine, n.mine)
            assertNull("a tap skips the pause, it opens no sheet", n.actor)
        }
    }

    /** APP-185: the end of an Activation holds the bar's place only while the opponent goes on; an action or its dice always do. */
    @Test fun theEndNoteFreesTheBarOnceTheTurnIsYours() {
        assertFalse(Notes.quiet(acting = false, diceRolling = false, endShown = true, watching = true))
        assertTrue(Notes.quiet(acting = false, diceRolling = false, endShown = true, watching = false))
        assertTrue(Notes.quiet(acting = false, diceRolling = false, endShown = false, watching = true))
        assertFalse(Notes.quiet(acting = true, diceRolling = false, endShown = false, watching = false))
        assertFalse(Notes.quiet(acting = false, diceRolling = true, endShown = false, watching = false))
    }
}
