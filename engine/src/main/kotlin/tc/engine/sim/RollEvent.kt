package tc.engine.sim

enum class Tone { GOOD, WARN, BAD, NEUTRAL }

/** One roll of dice as the player should see it: the dice, which ones counted, modifiers, the total and what it meant. */
data class DiceStep(
    val label: String,
    val dice: List<Int>,
    val kept: List<Boolean>,
    /** Net +/- DICE added to the base pool (shown as "+1 D"). */
    val netDice: Int,
    /** Flat modifier added to the total (injury modifier, armour). */
    val flatMod: Int,
    val total: Int,
    val verdict: String,
    val tone: Tone,
)

/** Everything a UI needs to show one dice moment: a title, one or more steps, and a closing badge. */
data class RollEvent(
    val id: Int,
    val turn: Int,
    val title: String,
    val actorId: Int?,
    val targetId: Int?,
    val steps: List<DiceStep>,
    val outcome: String,
    val tone: Tone,
    /** How this roll came about: the dice that were rolled, what changed them at the table and, for attacks and tests, the calculation behind the odds. Built only when a UI listens. */
    val explain: tc.engine.rules.Explanation? = null,
)
