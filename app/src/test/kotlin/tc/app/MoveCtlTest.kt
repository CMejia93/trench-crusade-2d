package tc.app

import org.junit.Assert.assertEquals
import org.junit.Test
import tc.engine.data.GameData
import tc.engine.play.Prompt
import tc.engine.sim.ModelState
import tc.engine.sim.Pos

/** APP-260: one button for off, Move and Dash. APP-259: in melee the way out is the Retreat button (Rulebook p.18). */
class MoveCtlTest {
    private val some = setOf(Pos(1, 0))
    private val both = Prompt.PickAction(ModelState(0, 0, 0, GameData.loadBundled().model("janissary"), Pos(0, 0)), emptyList(), emptyList(), emptyList(),
        moveCells = some, retreatCells = emptySet(), dashCells = some)

    private fun presses(p: Prompt.PickAction): List<MoveCtl> = generateSequence(MoveCtl.OFF) { nextCtl(p, it) }.drop(1).take(3).toList()

    @Test fun theButtonCyclesAndSkipsWhatIsNotOpen() {
        assertEquals(listOf(MoveCtl.MOVE, MoveCtl.DASH, MoveCtl.OFF), presses(both))
        assertEquals(listOf(MoveCtl.MOVE, MoveCtl.OFF, MoveCtl.MOVE), presses(both.copy(dashCells = emptySet())))
        assertEquals(listOf(MoveCtl.DASH, MoveCtl.OFF, MoveCtl.DASH), presses(both.copy(moveCells = emptySet())))
        assertEquals(listOf(MoveCtl.OFF, MoveCtl.OFF, MoveCtl.OFF), presses(both.copy(moveCells = emptySet(), dashCells = emptySet())))
    }

    @Test fun inMeleeRetreatNeverTurnsOnByItself() {
        val melee = both.copy(retreatCells = setOf(Pos(4, 4)))
        assertEquals(listOf(MoveCtl.MOVE, MoveCtl.DASH, MoveCtl.OFF), presses(melee))
        assertEquals(MoveCtl.OFF, nextCtl(melee.copy(moveCells = emptySet(), dashCells = emptySet()), MoveCtl.OFF))
        assertEquals(MoveCtl.MOVE, nextCtl(melee, MoveCtl.RETREAT))
    }

    @Test fun aModeWithNowhereToGoIsOff() {
        assertEquals(MoveCtl.OFF, openCtl(both.copy(moveCells = emptySet()), MoveCtl.MOVE))
        assertEquals("a split Move goes on", MoveCtl.MOVE, openCtl(both, MoveCtl.MOVE))
        assertEquals("a Dash in two steps stays a Dash", MoveCtl.DASH, openCtl(both, MoveCtl.DASH))
        assertEquals(MoveCtl.OFF, openCtl(both, MoveCtl.RETREAT))
    }

    /** APP-282: both icons always, the mode's lit, a used-up step struck through, and the inches the button stands for. */
    @Test fun theButtonShowsBothIcons() {
        fun button(p: Prompt.PickAction, mode: MoveCtl, dashed: Boolean = false) = barButtons(p, mode, dashed, false, null).single { it.id == "move" }
        for (mode in listOf(MoveCtl.OFF, MoveCtl.MOVE, MoveCtl.DASH)) button(both, mode).let { assertEquals("👣" to "⚡", it.icon to it.icon2); assertEquals(emptySet<Int>(), it.struck) }
        assertEquals(listOf(null, 0, 1), listOf(MoveCtl.OFF, MoveCtl.MOVE, MoveCtl.DASH).map { button(both, it).lit })
        assertEquals(listOf(false, false, true), listOf(MoveCtl.OFF, MoveCtl.MOVE, MoveCtl.DASH).map { "🎲" in button(both, it).label })
        assertEquals("Move used up", setOf(0), button(both.copy(moveCells = emptySet()), MoveCtl.OFF).struck)
        assertEquals("Dash used up", setOf(1), button(both.copy(dashCells = emptySet()), MoveCtl.MOVE).struck)
        assertEquals("no 🎲 once Dashed", false, "🎲" in button(both, MoveCtl.DASH, dashed = true).label)
        assertEquals(3, listOf(MoveCtl.OFF, MoveCtl.MOVE, MoveCtl.DASH).map { button(both, it).desc }.distinct().size)
    }

    @Test fun aTapAwayFromTheReachSaysWhatToPress() {
        val melee = both.copy(retreatCells = setOf(Pos(4, 4)))
        val away = Pos(4, 4); val near = Pos(1, 0)
        assertEquals("ui.map.note.inMelee", awayKey(melee, MoveCtl.OFF, away))
        assertEquals("ui.map.note.inMelee", awayKey(melee, MoveCtl.DASH, away))
        assertEquals("ui.map.note.pressMove", awayKey(melee, MoveCtl.OFF, near))
        assertEquals(null, awayKey(melee, MoveCtl.RETREAT, away))
        assertEquals(null, awayKey(both, MoveCtl.MOVE, away))
        assertEquals("ui.map.note.pressMove", awayKey(both, MoveCtl.OFF, away))
    }
}
