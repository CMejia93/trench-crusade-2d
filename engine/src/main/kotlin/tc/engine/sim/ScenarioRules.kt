package tc.engine.sim

import kotlinx.serialization.Serializable

/** SCENARIOS-22: what each player writes down in secret after deployment. */
@Serializable enum class SecretPicks {
    NONE,
    /** II (Rulebook p.80): up to three enemy ELITE models as Marks and one friendly ELITE model as the Asset. */
    MARKS,
    /** XI (Rulebook p.97): one of the objectives as the top priority. */
    PRIORITY,
}

/** SCENARIOS-22: whose Force a scenario halves: read by the campaign's Force picker (BUILD-1) and, in a one-off game, before deployment ([settleForce], SCENARIOS-24). */
@Serializable enum class HalvedForce { NONE, ATTACKER, DEFENDER,
    /** SCENARIOS-32: each player halves the Force (VIII, Rulebook p.91). */
    BOTH;
    /** Whether it halves the Force of the attacker ([attacks]) or of the defender. */
    fun halves(attacks: Boolean) = this == BOTH || this == (if (attacks) ATTACKER else DEFENDER)
}

/** SCENARIOS-22: how a scenario limits the Force of a campaign game (Rulebook p.76, p.80). A one-off game reads only [halved] and [attacker]. */
@Serializable data class ForceRules(
    /** The players are an attacker and a defender. */
    val roles: Boolean = false,
    /** As many ELITE models as possible must be in the Force (II, Rulebook p.80). */
    val eliteFirst: Boolean = false,
    val halved: HalvedForce = HalvedForce.NONE,
    /** The Force keeps to the warband's Field Strength. */
    val fieldStrength: Boolean = true,
    /** SCENARIOS-24: the side that attacks, where a campaign has settled it and each side already plays with its Force; -1: settled in the game itself. With no [roles] it says only the latter. */
    val attacker: Int = -1,
)

/** SCENARIOS-23, III (Rulebook p.81): a Reliquary Marker, [x]" and [y]" from the battlefield's top left corner; removed at the end of Turn [lasts] (0: it stays). */
@Serializable data class Relic(val x: Int, val y: Int, val lasts: Int = 0)

/**
 * SCENARIOS-24, Slaughter Mines (IV, Rulebook p.82-83): the defender sets up [markers] Mine Markers in the [depth]" before its Deployment Zone and picks in secret
 * which [live] of them are live, the others being duds. A model that moves within [reach]" of one is halted while the marker is revealed.
 */
@Serializable data class MineRules(val markers: Int = 12, val live: Int = 6, val depth: Int = 12, val reach: Int = 3,
    /** SCENARIOS-28 (X, Rulebook p.94): a mine that goes off has GAS in place of SHRAPNEL and leaves a Gas Cloud Marker behind. */
    val gas: Boolean = false,
    /** SCENARIOS-28 (X, p.94): how many of the markers may lie in the defender's own Deployment Zone. */
    val inZone: Int = 0)

/**
 * SCENARIOS-24 (IV, Rulebook p.82-83): the defender's [count] Trench sections in its Deployment Zone. At the end of each Turn each one at least 6" long gives the
 * defender [heldVp] with a model of its own in it, [aloneVp] if no attacker is in it too; the attacker [takenVp], or [clearedVp] if no defender is.
 */
@Serializable data class SectionRules(val count: Int = 3, val heldVp: Int = 1, val aloneVp: Int = 2, val takenVp: Int = 2, val clearedVp: Int = 3)

/**
 * SCENARIOS-26 (VI, Rulebook p.88): the VP of a side whose attack places an Undying Marker next to the Dragon ([markerVp]) or takes it Out of Action ([slainVp]), and
 * of an attack that takes an enemy model Out of Action ([killVp], no more than [killMax] in a Turn).
 */
@Serializable data class DragonRules(val markerVp: Int = 4, val slainVp: Int = 6, val killVp: Int = 1, val killMax: Int = 4)

/** SCENARIOS-25 (V, Rulebook p.84-85): the train's wagons hold Supply Crates; the VP at the end of the game for each one drawn from, destroyed and escaped with. */
@Serializable data class CrateRules(val drawnVp: Int = 1, val destroyedVp: Int = 2, val escapedVp: Int = 3)

/**
 * SCENARIOS-27 (VIII, Rulebook p.91): the three Ichor Pits hold [samples] Ichor Sample Markers each, worth [vp] each at the end of the game to the side that secured
 * it. Infiltrators that use their special deployment rules stay more than [infiltratorGap]" from every pit.
 */
@Serializable data class PitRules(val samples: Int = 6, val vp: Int = 1, val infiltratorGap: Int = 6)

/**
 * SCENARIOS-28 (X, Rulebook p.94-95): the defender's [count] Bunkers. The attacker's VP at the end of a Turn for each one a Demo Charge destroyed in it, and at the end of
 * the game each side's for each one it controls. The attacker's models that use special deployment rules stay more than [infiltratorGap]" from every Bunker.
 */
@Serializable data class BunkerRules(val count: Int = 4, val destroyedVp: Int = 2, val heldVp: Int = 4, val infiltratorGap: Int = 8)

/**
 * SCENARIOS-22 (`docs/plans/2026-12-25-scenarios-22-scenario-rules-hunt-for-heroes-high-ground.md`): the rules of one scenario past what every scenario has
 * ([Scenario]'s own fields). Every field has a default that means "no such rule", so a scenario names only its own, and a new rule is one field here: the whole
 * record goes to the other device and into a saved match as it is ([tc.engine.play.net.ScenarioDto]).
 */
@Serializable data class ScenarioRules(
    val force: ForceRules = ForceRules(),
    /** The table's side in inches (the book's square); 0: any table will do. */
    val size: Int = Maps.W,
    /** The table must have exactly as many objective pieces as the scenario has objectives, not just as many or more. */
    val exactObjectives: Boolean = false,
    /** Every objective piece is at least this many inches tall, and the middle one the tallest (XI, Rulebook p.97); 0: any piece. */
    val pieceHeight: Int = 0,
    /** Infiltrators that use their special deployment rules stay more than this many inches from every objective (0: no such rule). */
    val infiltratorGap: Int = 0,
    /** VP at the end of each Turn for each objective within 1" of one or more of a side's models (II, Rulebook p.80). */
    val nearVp: Int = 0,
    /** VP each time a model takes an enemy Out of Action with a Melee Attack that has the Diving Charge modifier (XI, Rulebook p.97). */
    val diveVp: Int = 0,
    /** With both sides on an objective, the one with the higher model controls it, whatever the numbers (XI, Rulebook p.97). */
    val controlByHeight: Boolean = false,
    /** The sides of the objective pieces have steps and handholds, crossed as Open terrain (XI, Rulebook p.97). */
    val openSides: Boolean = false,
    val secretPicks: SecretPicks = SecretPicks.NONE,
    /** VP at the end of the game for each Mark Out of Action, and for an Asset that is not (II, Rulebook p.80). */
    val markVp: Int = 0, val assetVp: Int = 0,
    /** VP at the end of the game for controlling the opponent's top priority objective, and the same for one's own (XI, Rulebook p.97). */
    val priorityVp: Int = 0,
    /** SCENARIOS-23: how many models a side may deploy; the others are reinforcements, which arrive at the start of each Turn (III, Rulebook p.81; VII, p.90). 0: no limit. */
    val deployCap: Int = 0,
    /** The attacker may deploy D3 models more than [deployCap] (VII, Rulebook p.90). */
    val attackerCapD3: Boolean = false,
    /** Models on bases of 40mm or larger count as 2 toward [deployCap] (III, Rulebook p.81). */
    val bigBasesCountTwo: Boolean = false,
    /** The Reliquary Markers, in the order of their numbers (III, Rulebook p.81). */
    val relics: List<Relic> = emptyList(),
    /** VP at the end of a Turn for each Reliquary a side has claimed, no more than [claimMax] in all; in the last Turn [lastClaimVp] for each, with no limit (III, Rulebook p.81). */
    val claimVp: Int = 0, val claimMax: Int = 0, val lastClaimVp: Int = 0,
    /** How many Supply Cache Markers the players set up in turn, the defender first (VII, Rulebook p.89). */
    val caches: Int = 0,
    /** VP at the end of the game: the attacker's for each cache destroyed, the defender's for each one left (VII, Rulebook p.90). */
    val cacheVp: Int = 0, val cacheKeptVp: Int = 0,
    /** VP at the end of the game for each enemy model Out of Action (VII, Rulebook p.90). */
    val outVp: Int = 0,
    /** SCENARIOS-24: the attacker has the left Deployment Zone and the defender the right one, as the book's map shows (IV, Rulebook p.82). */
    val attackerLeft: Boolean = false,
    /** The defender's Trench sections (IV, Rulebook p.82-83). */
    val sections: SectionRules? = null,
    /** The defender's Mine Markers (IV, Rulebook p.82-83). */
    val mines: MineRules? = null,
    /** At the end of the scenario's last Turn the attacker (with no attacker, the side with the Initiative) rolls a D6: on this or more one more Turn is played (IV, Rulebook p.83; VI, p.88); 0: no roll. */
    val endRoll: Int = 0,
    /** The attacker's models that use special deployment rules are set up within this many inches of its Deployment Zone (IV, Rulebook p.83); 0: no such rule. */
    val attackerNear: Int = 0,
    /** SCENARIOS-26: the neutral Dragon arrives at the start of Turn 2 and what it is worth (VI, Rulebook p.86-88). */
    val dragon: DragonRules? = null,
    /** SCENARIOS-25: the wagons, their crates and the Gun Battery (V, Rulebook p.84-85). */
    val crates: CrateRules? = null,
    /** SCENARIOS-27: the Ichor Pits and their samples (VIII, Rulebook p.91-92). */
    val pits: PitRules? = null,
    /** SCENARIOS-28: the defender's Bunkers and the attacker's Demo Charges (X, Rulebook p.94-95). */
    val bunkers: BunkerRules? = null,
) {
    /** The game starts with more than deployment: the Force is settled or mines are laid first ([Simulator.newGame]). */
    val setsUpFirst: Boolean get() = mines != null || attackerLeft || (force.halved != HalvedForce.NONE && force.roles) || force.halved == HalvedForce.BOTH
    /** The table has markers of the scenario's own: Reliquaries, Supply Caches, a train's doors and crates, Ichor Pits, or Bunkers. */
    val hasMarkers: Boolean get() = relics.isNotEmpty() || caches > 0 || crates != null || pits != null || bunkers != null
}
