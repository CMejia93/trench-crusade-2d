package tc.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import tc.engine.dice.Keep
import tc.engine.dice.Pool
import tc.engine.dice.RollKind
import tc.engine.play.Prompt

/** APP-281: the sums behind the sheet of developer dice. */
class DevDiceTest {
    private fun roll(rolled: Int, sixes: Int, keep: Int, mode: Keep) = Prompt.PickDice(RollKind.SUCCESS, List(rolled) { 1 }, sixes, keep, mode, "")

    @Test fun theDiceThatCountAreThoseOfTheRoll() {
        assertEquals(listOf(false, true, true), keptDice(listOf(1, 5, 3), 2, Keep.HIGHEST))
        assertEquals(listOf(true, false, true), keptDice(listOf(1, 5, 3), 2, Keep.LOWEST))
        assertEquals(listOf(true, true), keptDice(listOf(6, 2), 2, Keep.ALL))
    }

    @Test fun theButtonsFillDiceThatAddUp() {
        for ((mode, rolled) in listOf(Keep.ALL to 2, Keep.HIGHEST to 3, Keep.LOWEST to 4)) for (sum in listOf(2, 7, 12)) {
            val dice = diceFor(roll(rolled, 0, 2, mode), sum)!!
            assertEquals(rolled, dice.size); assertEquals(sum, Pool.keepSum(dice.toIntArray(), 2, mode))
        }
    }

    @Test fun aDieSetAsideAsASixRulesOutWhatItCannotMake() {
        assertNull(diceFor(roll(1, 1, 2, Keep.ALL), 2))
        assertEquals(listOf(1), diceFor(roll(1, 1, 2, Keep.ALL), 7))
        // with -DICE the 6 is dropped, so a 2 can be made
        assertEquals(listOf(1, 1), diceFor(roll(2, 1, 2, Keep.LOWEST), 2))
    }
}
