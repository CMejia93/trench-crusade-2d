package tc.engine.sim

import kotlinx.serialization.Serializable
import tc.engine.i18n.Names
import tc.engine.i18n.Tr

/** Everything a player (human or AI) can do with the active model. The engine lists the legal ones. */
@Serializable sealed interface Action {
    /**
     * MOVE-2: [at], when given, is the exact ¼" lattice point in cell [to] the base is put down on ([GameState.reachAt]); null: the cell's best spot.
     * MOVE-14 M2: [via], the ghosts (waypoints) the model walks through in order before [at], each leg the shortest legal route from the end of the one
     * before, all within one budget ([GameState.pathLegs]); needs [at].
     */
    @Serializable data class Move(val to: Pos, val at: Pt? = null, val via: List<Pt> = emptyList()) : Action
    /** `second` >= 0: a Sultanate Assassin splits itself through time (Temporal Assassin) and also strikes that second enemy. `rough` (MOVE-28, Rulebook p.18): by the route over obstacles, climbing, jumping or crossing Dangerous ground, instead of the one that avoids them. */
    @Serializable data class Charge(val targetId: Int, val dive: Boolean = false, val second: Int = -1, val rough: Boolean = false) : Action
    @Serializable data class Retreat(val to: Pos, val at: Pt? = null) : Action
    /** Dash: a Risky roll first (a failure ends the activation), then a move of up to the model's Movement. Once per activation, before or after a Move or Charge. */
    @Serializable data class Dash(val to: Pos, val at: Pt? = null, val via: List<Pt> = emptyList()) : Action
    /**
     * A Ranged Attack. `mode` is "excruciate" for a Fiendbound Gatling Gun the player chose to Excruciate (AUTOMATIC 2 and RELOAD), empty otherwise.
     * `at`: a BLAST weapon that is not a Grenade aimed at a point on the battlefield (Rulebook p.24, p.38); `targetId` is then -1. These are not in
     * `legalActions` (any visible point can be picked): see [GameState.canShootPoint] and [GameState.pointShots].
     */
    @Serializable data class Shoot(val targetId: Int, val weaponId: String, val mode: String = "", val at: Pos? = null) : Action
    @Serializable data class Fight(val targetId: Int, val weaponId: String) : Action
    /** A Cast Spell ACTION. `targetId` is -1 for spells without a target; `cost` is the Blood Markers paid. */
    @Serializable data class Cast(val spell: String, val targetId: Int = -1, val cost: Int = 0, val cmd: String = "") : Action
    @Serializable data object End : Action
}

/**
 * SIM-16: the rules that let a model other than the active one act, with the page. Every [Motion] of a model that is not active has one
 * ([GameState.offTurn] sets it, [GameState.emitMotion] checks it).
 */
enum class OffTurn(private val key: String, private val rule: String? = null) {
    FREE_STRIKE_RETREAT("offturn.free_strike_retreat"),
    FREE_STRIKE_FORCED("offturn.free_strike_forced"),
    EVADE("offturn.evade"),
    FORCED_MOVE("offturn.forced_move"),
    LOTUS_EATER("offturn.lotus_eater", "Lotus Eater"),
    TIME_SLIP("offturn.time_slip", "Time Slip"),
    MINE("offturn.mine");

    /** Its words, in the language of whoever asks now (APP-230). */
    val text: String get() = if (rule == null) Tr.t(key) else Tr.t(key, "rule" to Names.heading(rule))
}

/** What just happened on the board, for a UI that animates it. Sent after the state has already changed. */
@Serializable sealed interface Motion {
    val actor: Int
    /** A model starts its activation. */
    @Serializable data class Activate(override val actor: Int) : Motion
    /**
     * A model moved along `path` (its first cell is where it started). `kind` is move, dash, charge or retreat. MOVE-14 M5: `pts` is the line its base
     * walked (hundredths of an inch, from the point it stood on to the point it ends on), the line the player was shown; empty: cell centre to cell centre.
     */
    @Serializable data class Travel(override val actor: Int, val path: List<Pos>, val kind: String, val pts: List<Pt> = emptyList(),
        /** APP-183: more of the same move follows, once the Success Roll taken here is made; and a last part that brings a stopped model back to where its base fits. */
        val part: Boolean = false, val back: Boolean = false,
        /** APP-288: the model a Charge goes at (after an Evade, the one really charged); -1: none. */
        val target: Int = -1) : Motion
    /**
     * An attack. `result` is MISS, NO EFFECT, MINOR HIT, DOWN or OUT OF ACTION, an id that is never translated (APP-64: what the player reads is made from it); `before` is the target's status before it. `landedAt` is where a
     * BLAST that scattered or was aimed at a point came down (the same cell as [ShotFlight.landing]; APP-42); null: at the target, or a plain miss.
     * APP-62: a shot at a point is one Strike of its own with `target` [POINT], sent before the models it catches: `result` is HIT, SCATTER or MISS and
     * `landedAt` is always set (the aimed point on a miss that does not scatter). Those models' own strikes are [StrikeFx.reactOnly].
     * APP-70: the result "MINE" is a bomb that comes down at `landedAt` and stays there as a marker (Infernal Mine): it flies and lands, nothing goes off.
     * SIM-25: [origin] is where the shot leaves from when that is not the model: the gun battery it fires, which flashes while its crew stands idle.
     */
    @Serializable data class Strike(override val actor: Int, val target: Int, val weapon: String, val ranged: Boolean, val result: String, val before: Status, val fx: StrikeFx = StrikeFx.DEFAULT, val weaponId: String = "", val landedAt: Pos? = null, val origin: Pt? = null) : Motion {
        val atPoint: Boolean get() = target == POINT
        /** The shot goes off where it ends: a hit, or a BLAST that scattered. */
        val goesOff: Boolean get() = result != "MINE" && (result != "MISS" || (landedAt != null && !atPoint))
        /** The model shot at was not hit: a miss, or a missed bomb left as a mine. */
        val missed: Boolean get() = result == "MISS" || result == "MINE"
        companion object { const val POINT = -1 }
    }
    /** A spell or special ACTION; `spell` is the rule's id when something looks for it. */
    @Serializable data class Special(override val actor: Int, val label: String, val target: Int = -1, val fx: SpecialFx = SpecialFx.GENERIC, val spell: String = "",
        /** APP-290: the Success Roll of the cast failed: only the caster's gesture plays. */
        val failed: Boolean = false) : Motion
}
