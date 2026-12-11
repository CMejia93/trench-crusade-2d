package tc.engine.dice

import kotlin.test.Test
import kotlin.test.assertEquals

/** Melt Armour (Prussia compendium, Tank-Splitter Sword): one Injury die is put aside showing a 6, the rest are rolled, and it counts as a 6. */
class MeltDiceTest {
    @Test fun `the die put aside is not rolled and counts as a 6`() {
        val r = Injury.rollDetailed(0, false, ScriptedRng(listOf(2)), melt = true)
        assertEquals(listOf(6, 2), r.dice)
        assertEquals(8, r.sum)
    }

    @Test fun `with minus Injury dice the 6 can be dropped like any other die`() {
        assertEquals(5, Injury.roll(-1, 0, false, ScriptedRng(listOf(2, 3)), melt = true))
    }

    @Test fun `the exact odds match the roll`() {
        // 6 + one die: 9 or more needs a 3+ on the other die.
        assertEquals(Frac.of(4, 6), Injury.distribution(0, 0, melt = true).probWhere { it >= 9 })
        assertEquals(Frac.ONE, Injury.distribution(-2, 0, melt = true).total())
    }
}
