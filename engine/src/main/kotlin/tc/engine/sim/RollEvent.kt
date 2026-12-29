package tc.engine.sim

import kotlinx.serialization.Serializable

enum class Tone { GOOD, WARN, BAD, NEUTRAL }

/** One roll of dice as the player should see it: the dice, which ones counted, modifiers, the total and what it meant. [label] and [verdict] are ids: show [labelText] and [verdictText]. */
@Serializable data class DiceStep(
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
    /** APP-131: an Injury (or Bloodbath) roll: its dice are drawn red, whatever side rolls them. */
    val injury: Boolean = false,
) {
    val labelText: String get() = RollText.word(label)
    val verdictText: String get() = RollText.word(verdict)
}

/**
 * APP-13 phase 5: where a shot at a point (or a BLAST shot that scattered) flew: the shooter, the point aimed at, where it came down ([landing]:
 * the aimed point on a hit, the scatter point, or null on a plain miss), whether it scattered, the models caught, and whether the weapon arcs
 * (a BLAST weapon lobs its shell; anything else flies straight). [rollId] is the id of the attack's hit roll, so a UI can hold its dice until impact.
 */
@Serializable data class ShotFlight(val id: Int, val shooter: Int, val aimed: Pos, val landing: Pos?, val scattered: Boolean, val caught: List<Int>, val arcing: Boolean, val rollId: Int)

/** Everything a UI needs to show one dice moment: a title, one or more steps, and a closing badge. [title] and [outcome] are ids: show [titleText] and [outcomeText]. */
@Serializable data class RollEvent(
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
    /**
     * APP-73: the Success Roll of an ACTION (a Dash, a RISKY or tested ACTION, a spell), not an attack's or an Injury Roll: the action plays once it has landed.
     * APP-273: also the D6 of Shooting into Melee, which lands before the question and the hit dice that follow it.
     */
    val success: Boolean = false,
    /** APP-209: an attack's roll while the attack is still being made: only its first [steps]; the finished roll takes its place. */
    val open: Boolean = false,
) {
    val titleText: String get() = RollText.title(title)
    val outcomeText: String get() = RollText.word(outcome)
}

/**
 * APP-209: an attack's roll while it is being made, from its hit until [GameState.emit] finishes it: a question asked in between shows the dice rolled so far.
 * An attack inside an attack has its own.
 */
internal class RollSoFar(val title: String, val actor: ModelState, val target: ModelState, val base: () -> tc.engine.rules.Explanation) {
    /** A step rolled, and how the whole roll reads up to it. */
    class Stage(val step: DiceStep, val outcome: String, val tone: Tone)
    val stages = ArrayList<Stage>()
    /** How many [stages] a question has shown with it, and how many of those rolled on a screen. */
    var shown = 0
    var rolled = 0
    /** The id of the finished [RollEvent]; 0 until then. */
    var id = 0
}
