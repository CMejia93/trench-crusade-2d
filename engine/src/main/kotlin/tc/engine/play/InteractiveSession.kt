@file:UseContextualSerialization(ModelState::class)   // APP-106: a model crosses the wire as its id

package tc.engine.play

import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import kotlinx.serialization.UseContextualSerialization
import tc.engine.i18n.Tr
import tc.engine.i18n.Names
import tc.engine.i18n.NameKind
import tc.engine.data.GameData
import tc.engine.data.WeaponDef
import tc.engine.dice.Keep
import tc.engine.dice.Rng
import tc.engine.dice.RollKind
import tc.engine.dice.SeededRng
import tc.engine.rules.ResolvedAttack
import tc.engine.sim.strayOptions
import tc.engine.sim.meleeRisk
import tc.engine.sim.Action
import tc.engine.sim.anyones
import tc.engine.sim.awaitingOf
import tc.engine.sim.placesLeft
import tc.engine.sim.reinforcementSpots
import tc.engine.sim.castBlocked
import tc.engine.sim.MarkerTake
import tc.engine.sim.legalTakes
import tc.engine.sim.takeable
import tc.engine.sim.theftKinds
import tc.engine.sim.DeployChoice
import tc.engine.sim.Deployment
import tc.engine.sim.aiWheelVictim
import tc.engine.sim.tableChoices
import tc.engine.sim.automaticPlan
import tc.engine.sim.automaticTargets
import tc.engine.sim.scatterLandings
import tc.engine.sim.bathOnly
import tc.engine.sim.blastAt
import tc.engine.sim.autoEvade
import tc.engine.sim.autoEvadeCell
import tc.engine.sim.chargeChance
import tc.engine.sim.chanceAfterEvade
import tc.engine.sim.Game
import tc.engine.sim.GameState
import tc.engine.sim.HeuristicAi
import tc.engine.sim.InjurySpend
import tc.engine.sim.ModelState
import tc.engine.sim.OddsCache
import tc.engine.sim.Personality
import tc.engine.sim.Player
import tc.engine.sim.KnownAction
import tc.engine.sim.PickMemory
import tc.engine.sim.RollEvent
import tc.engine.sim.Pos
import tc.engine.sim.Geometry
import tc.engine.sim.Render
import tc.engine.sim.Scenario
import tc.engine.sim.Simulator
import tc.engine.sim.Status
import tc.engine.sim.Warband
import tc.engine.sim.WrapOption
import tc.engine.sim.cheb
import tc.engine.sim.actionChance
import tc.engine.sim.actionRoll
import tc.engine.sim.areaOdds
import tc.engine.sim.attackContext
import tc.engine.sim.incomingAttack
import tc.engine.sim.withBlood
import tc.engine.sim.autoBlessingInjury
import tc.engine.sim.autoBlessingRoll
import tc.engine.sim.autoMeatShield
import tc.engine.sim.autoFavour
import tc.engine.sim.autoMercurial
import tc.engine.sim.mercurialOptions
import tc.engine.sim.autoTaedium
import tc.engine.sim.autoUnsummon
import tc.engine.sim.autoWrack
import tc.engine.sim.blackHeartSin
import tc.engine.sim.bloodbathCost
import tc.engine.sim.injurySpends
import tc.engine.sim.spendsAllOrNone
import tc.engine.sim.castArea
import tc.engine.sim.castAttack
import tc.engine.sim.castLabel
import tc.engine.sim.spellMoveCells
import tc.engine.sim.chargeOdds
import tc.engine.sim.chargeSplit
import tc.engine.sim.chargeBlocks
import tc.engine.sim.shotsLost
import tc.engine.sim.chargePlan
import tc.engine.sim.shortCharge
import tc.engine.sim.chargeCells
import tc.engine.sim.onlyFallsShort
import tc.engine.sim.chargeTests
import tc.engine.sim.declaredCharge
import tc.engine.sim.climbs
import tc.engine.sim.dashBudget
import tc.engine.sim.dashBudgetH
import tc.engine.sim.dashCells
import tc.engine.sim.dashLimit
import tc.engine.sim.fallOf
import tc.engine.sim.wallDown
import tc.engine.sim.explainAction
import tc.engine.sim.explainArea
import tc.engine.sim.explainCharge
import tc.engine.sim.explainTest
import tc.engine.sim.falls
import tc.engine.sim.isFlying
import tc.engine.sim.moveBudget
import tc.engine.sim.moveBudgetH
import tc.engine.sim.blockedClimbsH
import tc.engine.sim.pointMoveLegal
import tc.engine.sim.reachField
import tc.engine.sim.dashPrey
import tc.engine.sim.legLine
import tc.engine.sim.legPlan
import tc.engine.sim.ROUTE_MARGIN
import tc.engine.sim.climbsAcross
import tc.engine.sim.climbsOver
import tc.engine.sim.jumpsOver
import tc.engine.sim.riseOf
import tc.engine.sim.moveCellsH
import tc.engine.sim.movePlan
import tc.engine.sim.movePlanH
import tc.engine.sim.reachAt
import tc.engine.sim.Command
import tc.engine.sim.autoPuppet
import tc.engine.sim.autoSacrifice
import tc.engine.sim.batteriesInReach
import tc.engine.sim.batteriesToDeploy
import tc.engine.sim.batteryOf
import tc.engine.sim.gunsReady
import tc.engine.sim.shotGap
import tc.engine.sim.shotSees
import tc.engine.sim.batteryAnchors
import tc.engine.sim.canStandAt
import tc.engine.sim.retreatPointOk
import tc.engine.sim.notSimulatedRolls
import tc.engine.sim.objectiveLeader
import tc.engine.sim.sectionLeaders
import tc.engine.sim.picksOf
import tc.engine.sim.dangerousTo
import tc.engine.sim.bunkerHolder
import tc.engine.sim.mineMarkers
import tc.engine.sim.mineRisks
import tc.engine.sim.planHazards
import tc.engine.sim.routeTests
import tc.engine.sim.samaelOdds
import tc.engine.sim.spellBlood
import tc.engine.sim.spellUnits
import tc.engine.sim.weaponArea
import tc.engine.sim.willEvade
import tc.engine.sim.pointBlast
import tc.engine.sim.canShootPoint
import tc.engine.sim.castReach
import tc.engine.sim.pointContext
import tc.engine.sim.pointArea
import tc.engine.sim.canRend
import tc.engine.play.net.MatchMark
import tc.engine.play.net.OptionsDto
import tc.engine.sim.Board
import tc.engine.sim.giveUp
import tc.engine.sim.rendReason
import tc.engine.sim.canRendAt
import tc.engine.sim.INFERNO_ATTACK
import tc.engine.sim.infernoAction
import tc.engine.sim.infernoPoint
import tc.engine.sim.infernoPointCosts
import tc.engine.sim.infernoReason
import tc.engine.sim.rendAction
import tc.engine.sim.friendlySin
import tc.engine.sim.lineTouches
import tc.engine.sim.isCastAtPoint
import tc.engine.sim.legalActions
import tc.engine.platform.synchronizedList
import tc.engine.platform.copyOnWriteList
import tc.engine.platform.nanoTime
import tc.engine.platform.identityHash
import tc.engine.platform.Mailbox
import tc.engine.platform.Latch
import tc.engine.platform.Monitor
import tc.engine.platform.GameThread
import tc.engine.platform.InterruptedException
import tc.engine.platform.HashMap
import tc.engine.platform.synchronized
import tc.engine.platform.formatted
import tc.engine.platform.Math
import kotlin.concurrent.Volatile

/** One thing the human can do from a prompt, with its label and the exact odds for attacks. */
/** Hit / wound / down-or-worse / out-of-action chances, each 0..1. */
@Serializable data class OddsView(val hit: Double, val wound: Double, val down: Double, val out: Double)

@Serializable data class Option(
    val action: Action, val label: String, val odds: String?,
    val targetId: Int? = null, val weapon: String? = null, val range: Int? = null,
    val stats: OddsView? = null, val targetTough: Boolean = false, val diving: Boolean = false,
    /** Charges only: the route (cells after the start), how many of its cells are covered by the plain Movement, the distance needed, and the chance the dice reach it. */
    val route: List<Pos>? = null, val routeSplit: Int = 0, val need: Int? = null, val chance: Double? = null,
    /** Other tests the ACTION asks for (Diving Charge landing, Charge of Hatred). */
    val tests: List<TestView> = emptyList(),
    /** How every chance of this option is worked out: the charge reach, the attack, then each test. */
    val explain: List<tc.engine.rules.Explanation> = emptyList(),
    /** Every model the attack would affect when it reaches more than one (BLAST, Greek Fire, Swinging Blow), with its chances; null for one target. */
    val area: AreaView? = null,
    /** Attacks only: the target is in cover from the attacker or has the COVER Keyword (Rulebook p.19, p.21, p.25; SIM-11). */
    val cover: Boolean = false,
    /** ...and the weapon ignores it (IGNORE COVER), so it costs no dice. */
    val coverIgnored: Boolean = false,
    /** APP-273: the warning that the shot rolls for Shooting into Melee first (Rulebook p.20); null when it does not. */
    val intoMelee: String? = null,
    /**
     * APP-7 G6: the chances if a choice made at the table is taken, one line each: your Blessing Markers spent on the hit roll (+1 DICE each),
     * or the opponent spending this model's Blood Markers on it (-1 DICE each). The headline ([stats]) assumes none.
     */
    val choices: List<String> = emptyList(),
    /** APP-7 G2: an AUTOMATIC attack's later shots, one line each: who each goes at and its chances ([automaticPlan]). */
    val autoShots: List<String> = emptyList(),
    /** APP-167: a ranged attack's gap in inches, measured as the attack measures it (base to base, or from the gun of a battery), and whether it is at Long Range (beyond half the weapon's range, unless something removes it). Null for any other option. */
    val gap: Double? = null, val longRange: Boolean = false, val weaponRange: Int? = null,
    /** APP-292: Charges only: where the model would stand if the Charge Bonus covers the whole [route]. */
    val endsAt: tc.engine.sim.Pt? = null,
)

/**
 * Cover between two models, for the screen (SIM-11, `docs/plans/2026-12-12-cover-indicator.md`): [otherId] is the enemy (for [InteractiveSession.coverFrom])
 * or the attacker (for [InteractiveSession.coverAgainst]); whether it sees the model, whether the model is in cover from it (p.19 terrain, or the
 * COVER Keyword, p.25) and whether that cover is the Keyword (Fortify, Dug In p.41, a Kalkan), which does not depend on where the enemy stands.
 * It is the same test the attacks use (`GameState.inCover` || `coverKeyword`, the Resolver's `targetInCover`).
 */
@Serializable data class CoverMark(val otherId: Int, val sees: Boolean, val inCover: Boolean, val keyword: Boolean)

/**
 * SIM-10: an ACTION the active model can aim at a point on the battlefield now. [id] is the weapon id for a BLAST shot that is not a Grenade (Rulebook
 * p.24), "rend-the-world" (Court, Wrath p.38) or "burning-inferno" (RULES-15, Court p.11). [range] in inches; [maxSin] the Sin Markers Rend the World
 * may remove, or the most Burning Inferno may be paid with (0 for a shot).
 */
@Serializable data class PointAction(val id: String, val name: String, val rend: Boolean, val range: Int?, val maxSin: Int = 0) {
    /** APP-182: a spell or special ACTION (the action bar's Act), not a shot (its Attack). */
    val cast: Boolean get() = rend || id == "burning-inferno"
}

/**
 * SIM-10: what aiming [PointAction] at a cell centre would do. [reason] says why it is not legal (null when it is); [longRange] for a shot beyond half
 * its range; [hit] the chance the shot hits (null for Rend the World, which has no roll); [area] the cells and models it would catch with their odds;
 * [action] the action to send when legal.
 */
@Serializable data class PointPreview(val legal: Boolean, val reason: String?, val longRange: Boolean = false, val hit: Double? = null, val area: AreaView? = null, val action: Action? = null,
    /** APP-167: inches from the shooter's base to the aimed point, as the shot measures it (legal shots at a point only). */
    val gap: Double? = null)

/**
 * APP-189: a ranged weapon the active model could Shoot with now, whether or not anyone is in reach ([gunsReady]): its [range] in inches from the base's edge
 * (Rulebook p.15), or from the edge of the gun battery's base when [battery], its centre, is set (Sultanate p.21).
 */
@Serializable data class WeaponRange(val id: String, val name: String, val range: Int, val battery: tc.engine.sim.Pt? = null)

/** APP-182: one legal way to aim [PointAction] [id], shown as [name], at a point: with [sin] Sin Markers (0 for a shot), and what it would do. */
@Serializable data class PointWay(val id: String, val name: String, val sin: Int, val preview: PointPreview)

/** APP-182: every way to aim at one point ([InteractiveSession.pointWays]); with none, [reason] says why. */
@Serializable data class PointAims(val ways: List<PointWay>, val reason: String? = null)

/** One model caught by an [AreaView]: why, and its chance to be hit, taken Down or worse, and taken Out of Action (0..1). */
@Serializable data class AreaRow(val id: Int, val name: String, val mine: Boolean, val role: String, val hit: Double, val down: Double, val out: Double, val note: String = "", val tough: Boolean = false, val target: Boolean = false,
    /** It only gets or loses markers: there is no roll to show a chance of. */
    val markersOnly: Boolean = false)

/** The ground and the models an attack or ACTION would affect, from the same engine functions that resolve it (`GameState.weaponArea` / `castArea`). */
@Serializable data class AreaView(val label: String, val cells: Set<Pos>, val center: Pos?, val radius: Int, val scatter: Boolean, val rows: List<AreaRow>, val explain: tc.engine.rules.Explanation,
    /** APP-7 G1: where the opponent can drop a missed SCATTER blast, and who it catches with what chance ("If it misses ..."); null when it does not scatter. */
    val scatterNote: String? = null, val scatterAt: List<Pos> = emptyList(),
    /** APP-168: where the ball of a BLAST is; null for any other area. */
    val blast: tc.engine.sim.BlastAt? = null)

/** A model as the UI needs to draw it: immutable, so it can be shown while the game thread keeps running. */
@Serializable data class ModelView(
    val id: Int, val glyph: Char, val name: String, val mine: Boolean, val pos: Pos, val status: Status,
    val blood: Int, val move: Int, val activated: Boolean, val cost: Int,
    /** Base diameter in mm: the token is drawn at that size. */
    val baseMm: Int = 25,
    /** RULES-14: the miniature's height in mm (0: from the base); the picture and Line of Sight both use it ([tc.engine.sim.Geometry.bodyHeight]). */
    val heightMm: Int = 0,
    /** BUILDER-8: the entry's own name when the warband's book prints another one (the Hauptmann is a "Lieutenant"), so the rules can be found under either. */
    val entryName: String? = null,
    val tough: Boolean = false, val weapons: List<String> = emptyList(),
    /** Sin Markers (Court, 1.1). */
    val sin: Int = 0,
    /** Blessing Markers: +1 DICE on a Success Roll or -1 INJURY DICE each, spent automatically. */
    val blessing: Int = 0,
    /** Datasheet for the preview card: dice modifiers (null = none), armour, equipment, abilities, and whether Tough is spent. */
    val ranged: Int? = null, val meleeDice: Int? = null, val armour: Int = 0, val gear: List<String> = emptyList(),
    val abilities: List<String> = emptyList(), val toughUsed: Boolean = false, val flying: Boolean = false, val weaponInfo: List<Pair<String, Int?>> = emptyList(),
    /** Ids for the ⓘ panels of its weapons and gear, the printed abilities (name and rules text) and keywords. */
    val weaponRefs: List<ItemRef> = emptyList(), val gearRefs: List<ItemRef> = emptyList(),
    val abilityInfo: List<tc.engine.data.InfoRule> = emptyList(), val keywords: List<String> = emptyList(),
    /** Where the centre of the base stands, in inches from the table's top-left corner (Rulebook p.15; `pos` is the cell under it). A view draws the base here. */
    val atX: Float = pos.x + 0.5f, val atY: Float = pos.y + 0.5f,
    /** INFECTION MARKERS (Black Grail): spent like Blood Markers, one more each time the model Activates. */
    val infection: Int = 0,
    /** APP-36: the model's `models.json` id (`ModelDef.id`), for its sprite sheet. */
    val modelId: String = "",
    /** APP-36: which of its model's looks it wears (the nth model with this id on its side, by model id): a renderer takes it modulo its variations. */
    val look: Int = 0,
    /** APP-43: what is on the model now (markers, blessings that last, auras), buffs first ([StatusEffects.of]). */
    val effects: List<StatusEffect> = emptyList(),
    /** APP-64: the model's English name, which a card shows in small type under [name] when the two differ ("" when the view has none). */
    val bookName: String = "",
    /** SCENARIOS-26: on nobody's side (the Dragon of VI): drawn in gold, an enemy to both. */
    val neutral: Boolean = false,
    /** SCENARIOS-26: inches above the ground under it that it stands on another model, the Dragon's back. */
    val lift: Float = 0f,
) { val alive get() = status != Status.OUT; val down get() = status == Status.DOWN }

/** Everything a screen needs, copied at a moment when the game thread is paused. */
@Serializable data class ActiveInfo(val moved: Boolean, val dashed: Boolean, val shot: Boolean, val fought: Boolean, val standingUp: Boolean)

/** One thing a model did: the Turn (round) it did it in and a short description. */
/** Where a dragged ghost base settles: the cell `to`, the spot (inches) the model would stand on, the movement the route spends of what it may (inches), and the base radius. */
/** Where a dragged ghost base settles: cell [to], at table point ([x], [y]) in inches; [at] is that exact ¼" point when it is not the cell's best spot (MOVE-2). */
@Serializable data class DragSnap(val to: Pos, val x: Float, val y: Float, val inches: Float, val of: Float, val radius: Float, val at: tc.engine.sim.Pt? = null,
    /** The steps of the route that climb a ladder or rugged face (MOVE-5). */
    val ladders: List<Pair<Pos, Pos>> = emptyList()) {
    /** The ruler's text: "5.6 of 8". */
    val ruler: String get() = Tr.t("prompt.of", "v" to fmt(inches), "v2" to fmt(of))
    private fun fmt(v: Float): String = (Math.round(v * 10) / 10.0).let { if (it == Math.floor(it)) it.toLong().toString() else Tr.num(it) }
}
@Serializable data class HistoryEntry(
    val turn: Int, val actor: Int, val text: String,
    /** APP-59: the Activation it happened in, counted over the game from 1 (0: not known). */
    val activation: Int = 0,
    /** APP-59: done while the model was not the active one (nor the other half of a paired Activation). */
    val reaction: Boolean = false,
    /** APP-92/APP-142: the ids of the rolls ([RollEvent.id]) made for this entry since the entry before it (an Activation's opening rolls go with its first entry). */
    val rollIds: List<Int> = emptyList(),
    /** APP-157: the markers models gained or lost since the entry before it (same rule as [rollIds]). */
    val markers: List<MarkerDelta> = emptyList(),
    /** APP-92: what kind of entry it is, for the structured log ([GameLog]). */
    val kind: LogKind = LogKind.OTHER,
    /** APP-92: the model it was done to (a Strike's or Special's target), or null. */
    val target: Int? = null,
    /** APP-92: the weapon's English name, as [tc.engine.sim.Motion.Strike.weapon], or the Special's label; "" for none. */
    val weapon: String = "",
    /** APP-92: an id never translated: a Strike's result (MISS, DOWN...), or the move's kind; "" for none. */
    val result: String = "",
    /** APP-92: the inches a move covered (0 for anything else). */
    val inches: Int = 0,
)

/** An Altar of Torment on the table: `mine` is whether it is yours, `blood` and `sin` the markers next to it, `tortured` whether it holds a Tortured model. */
@Serializable data class AltarView(val mine: Boolean, val cells: Set<Pos>, val tortured: Boolean, val blood: Int, val sin: Int)
/** SIM-25: a Grand Cannon gun battery on the table: `mine` is whether it is yours, `fired` whether it was used this Turn. */
@Serializable data class BatteryView(val mine: Boolean, val cells: Set<Pos>, val fired: Boolean)

/** SCENARIOS-23: a marker of the scenario, its middle at ([x], [y]) inches. [owner]: who has claimed it this Turn, 0 = you, 1 = the opponent, -1 = nobody. */
@Serializable data class MarkerView(val kind: tc.engine.sim.SceneMarkerKind, val number: Int, val x: Float, val y: Float, val at: Pos, val owner: Int = -1, val height: Float = 0f,
    /** SCENARIOS-24, a Mine Marker: live (true) or a dud (false), for the side that set it up and once it is revealed; null while you do not know. */
    val live: Boolean? = null,
    /** SCENARIOS-25: a wagon's door that is unlocked; and the id of the model that carries a crate, which is then shown where that model stands (-1: nobody). */
    val open: Boolean = false, val carrier: Int = -1,
    /** SCENARIOS-27: the Ichor Sample Markers in a pit, in a pile or on the model that carries them. */
    val count: Int = 0)

@Serializable data class ViewState(
    val turn: Int, val maxTurns: Int, val scenarioName: String, val models: List<ModelView>,
    val vpMine: Int, val vpTheirs: Int, val log: List<String>, val objectives: List<Pos>,
    val activeId: Int?,
    /** APP-242: who would score more from each objective if the Turn ended now ([objectiveLeader]): 0 = you, 1 = the opponent, -1 = nobody or both the same. */
    val objectiveOwners: List<Int> = emptyList(),
    val altars: List<AltarView> = emptyList(),
    val batteries: List<BatteryView> = emptyList(),
    val active: ActiveInfo? = null,
    /** The most recent dice moments, oldest first; ids only ever grow. */
    val rolls: List<RollEvent> = emptyList(),
    /** APP-51: rolls up to this id were made before the game went live (an undo's replay): a screen shows them settled, without rolling dice. */
    val rollsSettled: Int = 0,
    /** Every move and attack so far, oldest first. */
    val history: List<HistoryEntry> = emptyList(),
    /** APP-59: the Activation under way, or the last one, as [HistoryEntry.activation] counts them. */
    val activationNo: Int = 0,
    /** APP-13 phase 5: the latest shots at a point and scattered BLAST shots, oldest first; ids only ever grow. */
    val flights: List<tc.engine.sim.ShotFlight> = emptyList(),
    /** While a model is active: each enemy of it that it sees, keyed by id, and whether that enemy is in cover from it (SIM-11, for APP-23 view C). */
    val coverMarks: Map<Int, CoverMark> = emptyMap(),
    /** SIM-3, Faithful Followers: the other model of a paired Activation, waiting while [activeId] acts. */
    val pairId: Int? = null,
    /** SIM-15: Infernal Mine markers on the table (cell, yours). */
    val mineMarks: List<Pair<Pos, Boolean>> = emptyList(),
    /** APP-106: how many lines of the game's log came before the first of [log], which holds only the last ones. */
    val logFrom: Int = 0,
    /** APP-169: every aura on the table, for the screens to draw as rings round its source ([Auras]). */
    val auras: List<AuraView> = emptyList(),
    /** RULES-22: the quarters of the battlefield a Smokescreen swathes in smoke; two may be the same. */
    val smoke: List<tc.engine.sim.SmokeQuarter> = emptyList(),
    /** SCENARIOS-19: [vpMine] and [vpTheirs] are values taken Out of Action, not Victory Points. */
    val valueWins: Boolean = false,
    /** Luck of the Devil (Piece of Silver): the dice you have put aside. */
    val silver: Int = 0,
    /** SCENARIOS-22: what you picked in secret after deployment, and what the opponent has revealed of its own (all of it once the game is over). */
    val picks: tc.engine.sim.ScenePicks = tc.engine.sim.ScenePicks(), val picksTheirs: tc.engine.sim.ScenePicks = tc.engine.sim.ScenePicks(),
    /** SCENARIOS-23: the Reliquaries or Supply Caches on the table. */
    val markers: List<MarkerView> = emptyList(),
    /** SCENARIOS-23: how many reinforcements each side still has to come. */
    val waitingMine: Int = 0, val waitingTheirs: Int = 0,
    /** SCENARIOS-23: you attack (true) or defend (false); null in a scenario without the two. */
    val attacking: Boolean? = null,
    /** SCENARIOS-24: the side with the left Deployment Zone: a scenario may give it to the attacker once the match has begun. */
    val leftSide: Int = 0,
    /** SCENARIOS-24: the models left out of a halved Force, which are not in [models]. */
    val leftOut: List<Int> = emptyList(),
    /** APP-242: as [objectiveOwners], for each Trench section of a scenario that scores them (IV), in the order of [tc.engine.sim.Board.scoredSections]; empty in any other. */
    val sectionOwners: List<Int> = emptyList(),
) {
    companion object { val EMPTY = ViewState(0, 0, "", emptyList(), 0, 0, emptyList(), emptyList(), null) }
}

/** A Cast Spell ACTION the player may take: its button label and the Blood Markers it costs. */
/** One test an ACTION asks for (a Risky Success Roll and so on) and its chance, 0..1. */
@Serializable data class TestView(val label: String, val chance: Double, val explain: tc.engine.rules.Explanation? = null)

/**
 * MOVE-14 M1: the ranges of a [Prompt.PickAction] for the map, each a list of closed loops of points (hundredths of an inch; fill with the even-odd
 * rule, so an enemy's 1" zone is a hole), drawn from where the model stands now: [move] solid, [dash] dashed, [retreat] when only a Retreat is open.
 * Budgets in hundredths. [moveBlocked] / [dashBlocked] (MOVE-13, settled for MOVE-15): the refused climbs of each range, with the reason, marked on the
 * edge of the range that is shown, but for those onto pieces nobody stands on (MOVE-29), which only a tap asks about. [dashPoints]: a bound Dash (PILGRIM, Envious) may only end on these points, drawn as marks; [dash] is then empty.
 */
@Serializable data class ReachView(
    val move: List<List<tc.engine.sim.Pt>> = emptyList(), val dash: List<List<tc.engine.sim.Pt>> = emptyList(), val retreat: List<List<tc.engine.sim.Pt>> = emptyList(),
    val moveBudget: Int = 0, val dashBudget: Int = 0,
    val moveBlocked: Map<Pos, String> = emptyMap(), val dashBlocked: Map<Pos, String> = emptyMap(),
    val dashPoints: List<tc.engine.sim.Pt> = emptyList(),
) {
    /** The fields these shapes were made from, so the first ghost needs none built again. */
    @Transient internal var fields: Map<Triple<tc.engine.sim.Pt, Int, tc.engine.sim.MoveMode>, tc.engine.sim.ReachField> = emptyMap()
}

/**
 * MOVE-14 M2: a path through ghosts, as [InteractiveSession.pathPreview] measured it. [points]: each ghost where it is put (the legal point nearest the
 * one asked for, on the range of its leg), the last one the end; [far]: a ghost that could not be put near where it was asked (more than 0.5" away, so
 * the screen shows it red). [line]: the polyline from the model through every leg's corners. [legs]: each leg's movement; [total] of [budget], all in
 * hundredths. [notes] and [tests]: the hazards and Risky rolls on the way, leg by leg. [action]: what to send to commit the path, null when a leg has
 * no legal point at all. [chain]: whether another ghost may follow (a bound Dash and Call of the Flesh take none). [hops]: the gaps it goes over (APP-295).
 */
@Serializable data class PathView(
    val points: List<tc.engine.sim.Pt>, val far: List<Boolean>, val line: List<tc.engine.sim.Pt>, val legs: List<Int>, val total: Int, val budget: Int,
    val notes: List<String>, val tests: List<TestView>, val dash: Boolean, val action: Action?,
    val chain: Boolean = true,
    val hops: List<Hop> = emptyList(),
) {
    /** Movement left at the last ghost, in hundredths. */
    val left: Int get() = budget - total
    /** [line] cut at the ghosts: the polyline of each leg. */
    val legLines: List<List<tc.engine.sim.Pt>> by lazy {
        var from = 0
        points.map { p ->
            val to = (from + 1 until line.size).firstOrNull { line[it] == p } ?: (line.size - 1)
            line.subList(from, to + 1).also { from = to }
        }
    }
    /** The length of leg `i` in words: "3.2". */
    fun legText(i: Int): String = fmt(legs[i])
    /** The ruler's text: "5.6 of 8". */
    val ruler: String get() = Tr.t("prompt.of", "v" to fmt(total), "v2" to fmt(budget))
    private fun fmt(h: Int): String = (Math.round(h / 10.0) / 10.0).let { if (it == Math.floor(it)) it.toLong().toString() else Tr.num(it) }
}

/** APP-295: a step of a path over a gap, from the cell at one edge to the cell at the other. [jump]: a Jump with its Risky roll (Rulebook p.20); else the base just steps across. */
@Serializable data class Hop(val from: Pos, val to: Pos, val jump: Boolean)

/** An item (weapon, armour, equipment) or ability of a model: the id the info panel looks up, and its name. */
@Serializable data class ItemRef(val id: String, val name: String)

/**
 * A spell or special ACTION the player can take. `test`: the Success Roll it asks for. `stats`: the odds of the attack it makes, if any. `area`: the models it
 * would affect, if more than one. `explain`: every calculation, in order, for the calculations panel. `notSimulated`: shown instead of numbers. `cells` (MOVE-12): every cell a spell move cast without one can land on; the cell is picked on the map after.
 */
@Serializable data class CastView(
    val action: Action.Cast, val label: String, val cost: Int, val test: TestView? = null,
    val stats: OddsView? = null, val area: AreaView? = null, val explain: List<tc.engine.rules.Explanation> = emptyList(), val notSimulated: String? = null,
    val cells: List<Pos> = emptyList(),
    /** APP-174: the range in inches of the ranged attack the caster itself makes with it (the ring of the Eye view); null for any other cast. */
    val range: Int? = null,
    /** APP-189: the inches the spell or ability itself reaches from the caster ([castReach]); null when it has no range of its own. */
    val reach: Int? = null,
    /** APP-215: why the spell cannot be cast now; null for a cast that can be taken. Such a view is in [Prompt.PickAction.blockedCasts] only. */
    val blocked: String? = null,
    /** APP-273: as [Option.intoMelee], for a spell that shoots (Divine Judgement, Hellfire Spit). */
    val intoMelee: String? = null,
)

/** One animation the UI should play. `ms` is how long the game thread waits for it; `text` is a caption for the opponent's actions. */
/**
 * APP-39 L1: where the time goes after you answer with an action (milliseconds, on the game thread): until the first motion starts, waiting out
 * animations, building view snapshots, and until the next choice is published (of which [promptBuild] is building that choice).
 */
class ActionTiming(val action: String) {
    var toFirstMotion = -1L; var waits = 0L; var snapshotNanos = 0L; var snapshotCount = 0; var toNextPrompt = -1L; var promptBuild = -1L
    val snapshots get() = snapshotNanos / 1_000_000.0
    fun text() = "$action: moves after ${toFirstMotion.coerceAtLeast(0)} ms · animation waits $waits ms · $snapshotCount snapshots ${"%.1f".formatted(snapshots)} ms · next choice after $toNextPrompt ms (built in $promptBuild ms)"
}

/**
 * [reaction]: the opponent's model acts during your Activation because a rule lets it (SIM-16): shown as a reaction, not as the opponent's turn.
 * APP-51: [rollIds] are the ids of the rolls ([RollEvent.id]) made since the previous animation, the dice this one shows.
 * APP-93: they roll one at a time from the animation's start, as [beats] says, and take [diceMs] in all (0: no rolling dice).
 * APP-73, APP-93: [startAt] is the part of [ms] the dice take before the action itself starts ([FxTiming.actionT]); 0 for an action with no dice.
 * APP-253: before the dice, or before the action when it has none, the camera glides for [leadMs], a part of [ms] and of every beat (0: it is there already).
 * APP-285: the first [slowMs] of the action play [FxTiming.FOLLOW_SLOW] times slower, while the screen's camera follows the shot. Only a screen sets it
 * ([slowed]). [ms] is always real time; every other time here, [startAt] included, counts in the action's normal time ([played], [realAt]).
 */
@Serializable data class Fx(val id: Int, val motion: tc.engine.sim.Motion, val ms: Int, val byAi: Boolean, val text: String, val reaction: Boolean = false,
              val rollIds: List<Int> = emptyList(), val diceMs: Int = 0, val startAt: Float = 0f,
              val beats: List<RollBeat> = emptyList(), val leadMs: Int = 0, val slowMs: Int = 0) {
    /** How long the camera and the dice hold the action back (ms from the start of the animation). */
    val waitMs: Int get() = if (startAt > 0f) leadMs + diceMs else 0
    /** How long the whole animation takes at normal speed (ms). */
    private val normalMs: Int get() = ms - (FxTiming.FOLLOW_SLOW - 1) * slowMs
    /** How long the action itself plays once its dice are done (ms, at normal speed). */
    val actMs: Int get() = normalMs - waitMs
    /** APP-285: this animation with its action slowed until [land] ms into it (at normal speed), when the shot lands. */
    fun slowed(land: Int): Fx = atSpeed().let { f -> land.coerceIn(0, f.actMs).let { f.copy(ms = f.ms + (FxTiming.FOLLOW_SLOW - 1) * it, slowMs = it) } }
    /** APP-285: this animation all at normal speed. */
    fun atSpeed(): Fx = if (slowMs == 0) this else copy(ms = normalMs, slowMs = 0)
    /** APP-285: how far into the animation it is in normal time, [elapsed] real ms after its start. */
    fun played(elapsed: Long): Long = played(elapsed.toDouble()).toLong()
    private fun played(elapsed: Double): Double = when {
        slowMs == 0 || elapsed <= waitMs -> elapsed
        elapsed <= waitMs + FxTiming.FOLLOW_SLOW * slowMs -> waitMs + (elapsed - waitMs) / FxTiming.FOLLOW_SLOW
        else -> elapsed - (FxTiming.FOLLOW_SLOW - 1) * slowMs
    }
    /** APP-285: the way back from [played]: how long after the start (real ms) the moment [at] of the normal time comes. */
    fun realAt(at: Int): Int = if (slowMs == 0 || at <= waitMs) at else at + (FxTiming.FOLLOW_SLOW - 1) * minOf(at - waitMs, slowMs)
    /** APP-285: the part of the normal time played (0..1) when the part [t] of the real time has. */
    fun part(t: Float): Float = if (slowMs == 0) t else (played(t.toDouble() * ms) / normalMs).toFloat().coerceIn(0f, 1f)
    /** APP-253: where a tap [elapsed] ms in takes it: while the camera glides, to the first dice (or the action); then as [FxTiming.skipTo]. */
    fun skipTo(elapsed: Long): Int? = if (elapsed < leadMs) leadMs else FxTiming.skipTo(beats, elapsed)
}

/** APP-253: the models of a roll that no animation shows, for the camera: who rolls ([actor]) and against whom ([target]); null: nobody. */
@Serializable data class RollLook(val actor: Int?, val target: Int?)

/**
 * The end of an Activation as the player sees it: the engine's reason ([tc.engine.sim.ActivationEnd]), the model, whether it is the player's,
 * the sentence to show and how long the game waits before the next Activation (0: no wait).
 */
@Serializable data class EndNote(val id: Int, val end: tc.engine.sim.ActivationEnd, val name: String, val mine: Boolean, val text: String, val pauseMs: Int)

/** What a unit could do from where it stands, for previewing before it is activated. */
@Serializable data class Preview(
    val modelId: Int, val moveCells: Set<Pos>, val dashCells: Set<Pos>,
    /** Enemy id -> the weapons that reach it (with distances). */
    val shoot: Map<Int, List<String>>, val charge: Set<Int>, val melee: Set<Int>, val engaged: Boolean,
    /** MOVE-14 M3: the Move range as closed loops (hundredths of an inch, even-odd), for the map. */
    val reach: List<List<tc.engine.sim.Pt>> = emptyList(),
)

/** The answer to a [Prompt.PaySin]: Sin Markers from each model, by model id. */
@Serializable data class SinPayment(val take: Map<Int, Int>)
/** The answer to a [Prompt.PaySin] that leaves the choice to the game. */
data object AutoSin

/** What the human seat does when a charge could circle its target: ask, let the AI's judgement decide, or never circle. */
enum class WrapMode { ASK, AUTO, NEVER }

/** What the human seat does when a Court rule offers a Sin Marker for itself instead of a Blood Marker on an enemy (Mortal Suffering): ask each time, always take the Sin Marker, or always place the Blood Marker. */
enum class SufferingMode { ASK, SIN, BLOOD }

/** The answer to a [Prompt.ChargeWrap] that stops where the charge made contact. */
data object NoWrap
/** The answer to a [Prompt.ChargeWrap] that carries on to the option ending on `to` (by cell, so it survives a replay). */
@Serializable data class WrapChoice(val to: Pos)

/** A model the player picked, by id (a [ModelState] belongs to one run of the game; ids carry over to a replay). */
@Serializable data class PickedModel(val id: Int)
/** A deployment placement, by model id. */
@Serializable data class PlacedModel(val id: Int, val at: Pos, val pt: tc.engine.sim.Pt? = null)

/**
 * One answer the player gave, in a form that survives into a replay of the same game. [undoPoint] marks the answers
 * that start a model action (deploying a model, picking one to activate, choosing its action): Undo rolls the game
 * back to just before the last of them. [options]: the options each side had changed since the answer before, by side (APP-107).
 */
data class Step(val answer: Any, val undoPoint: Boolean, val options: Map<Int, OptionsDto> = emptyMap())

/**
 * APP-223: a model or an action nobody was asked for, the AI's or the only one there was, made when [at] answers had been given. [draws]: the numbers it took
 * from the dice (the AI breaks its ties with them). [chosen]: other ACTIONS were legal. With these a game is played again without working them out.
 */
data class Pick(val at: Int, val answer: Any, val draws: Long, val chosen: Boolean)

/** APP-107: [side] gave the match up: it conceded, or walked out of a match over the network ([left], APP-210), or was away so long that the other player claimed it ([gone]). */
@Serializable data class Concession(val side: Int, val gone: Boolean = false, val left: Boolean = false)

/**
 * APP-105: what one human seat has set for itself: which windows it is asked about, and what it has set aside for its next roll. [InteractiveSession]
 * has the same names for the options of its own seat ([InteractiveSession.humanSide]); the other seat's are in [InteractiveSession.options].
 */
class SeatOptions {
    /** APP-106: told of every change, so a seat on another device can pass it to the game. */
    @Volatile internal var onChange: (() -> Unit)? = null
    private inner class Opt<T>(@Volatile private var v: T) {
        operator fun getValue(o: Any?, p: kotlin.reflect.KProperty<*>): T = v
        operator fun setValue(o: Any?, p: kotlin.reflect.KProperty<*>, x: T) { v = x; onChange?.invoke() }
    }
    /** APP-106: the language this seat reads, when it is not the device's own (a player on another phone); null: [Tr.lang]. */
    @Volatile var lang: tc.engine.i18n.Lang? = null
    /** What happens when a charge of yours could carry on round its target (see [Prompt.ChargeWrap]). Only matters when the session prompts at all. */
    var chargeWrapMode by Opt(WrapMode.ASK)
    /** Offer a window to spend an enemy's Blood Markers before its Success Rolls that do not target a model (needs the session to prompt at all). */
    var askBloodOnTests by Opt(true)
    /** SIM-7: ask the human whether (and where) its SKIRMISHER models evade a charge; false: the automatic choice. */
    var askEvade by Opt(true)
    /** SIM-18: ask the human before its Shark Tooth Talisman invokes the Blood Frenzy; false: invoked at the first chance, as the AI does. */
    var askBloodFrenzy by Opt(true)
    /** What to do when a Court rule offers a Sin Marker instead of a Blood Marker on an enemy (only matters when the session prompts at all). */
    var sufferingMode by Opt(SufferingMode.ASK)
    /** What the human seat does when Perversion of God's Laws lets it strip a Sin Marker instead of placing a Blood Marker: SIN removes the Sin Marker, BLOOD places the Blood Marker. */
    var perversionMode by Opt(SufferingMode.ASK)
    /** Ask before each Success Roll of a model that holds Blessing Markers. Off: only the markers set aside with [blessNext] are spent on rolls. */
    var askBlessing by Opt(true)
    /** Blessing Markers the player has set aside for the next Success Roll of the model they activate (cleared when the next model is picked). */
    var blessNext by Opt(0)
    /** Black Heart is armed: the active model casts it (if it can pay) before its next Success Roll without being asked. Cleared when it is cast and when the next model is picked. */
    var blackHeartNext by Opt(false)
    /** Luck of the Devil (Piece of Silver) is armed: the next roll this side makes, Injury Rolls apart, has one die that counts as a 6. Cleared when it is used and when the next model is picked. */
    var silverNext by Opt(false)
    /** APP-281, developer option: every Success Roll of this side that would fail is a 7. */
    var autoSuccess by Opt(false)
    /** APP-281, developer option: every roll of the game is shown to be changed before it counts. */
    var pickDice by Opt(false)

    /** Takes the settings of [o]; what is set aside for a roll is not a setting. */
    internal fun copySettings(o: SeatOptions) {
        chargeWrapMode = o.chargeWrapMode; askBloodOnTests = o.askBloodOnTests; askEvade = o.askEvade; askBloodFrenzy = o.askBloodFrenzy
        sufferingMode = o.sufferingMode; perversionMode = o.perversionMode; askBlessing = o.askBlessing; lang = o.lang
        autoSuccess = o.autoSuccess; pickDice = o.pickDice
    }
}

/** What the game is waiting for. A UI shows the matching controls and answers through [InteractiveSession]. */
@Serializable sealed interface Prompt {
    @Serializable data object Starting : Prompt
    /** The opponent is acting: nothing to answer, just watch. */
    @Serializable data object Watching : Prompt
    /**
     * Place one of [remaining]. [zones] holds, for each of them by model id, the cells it may be placed on: its own base against the models already
     * deployed and its own deployment rules (Flanking, Forward Positions, INFILTRATOR). Highlight and check with [zoneOf] for the model the player chose.
     * SIM-25: or one of your [batteries] gun batteries, its top-left cell on one of [batteryAnchors] ([InteractiveSession.deployBattery]).
     */
    @Serializable data class Deploy(
        val remaining: List<ModelState>, val zones: Map<Int, Set<Pos>>, val redeploy: Boolean = false, val batteries: Int = 0, val batteryAnchors: Set<Pos> = emptySet(),
        /** SCENARIOS-23: how many models you may still deploy, where the scenario sets a limit (a big base may take two); the others wait. -1: no limit. */
        val places: Int = -1,
        /** SCENARIOS-23: the start of a Turn: [remaining] are reinforcements, and this many may (and must) still arrive now. 0: the deployment itself. */
        val arriving: Int = 0,
    ) : Prompt {
        /** The player places a gun battery now: it was picked, or no model is left. */
        fun placesBattery(picked: Boolean) = batteries > 0 && batteryAnchors.isNotEmpty() && (picked || remaining.isEmpty())
        fun zoneOf(m: ModelState): Set<Pos> = zones[m.id].orEmpty()
    }
    @Serializable data class PickModel(val candidates: List<ModelState>) : Prompt
    @Serializable data class PickAction(
        val active: ModelState, val shoots: List<Option>, val fights: List<Option>, val charges: List<Option>,
        val moveCells: Set<Pos>, val retreatCells: Set<Pos>, val dashCells: Set<Pos> = emptySet(),
        val casts: List<CastView> = emptyList(),
        /** Inches a Move / a Dash could still cover (a Move can be spent in several steps). */
        val moveBudget: Int = 0, val dashBudget: Int = 0,
        /** Sin Markers the warband could pay for Black Heart if the active model may still cast it this activation; 0 when it cannot. */
        val blackHeartSin: Int = 0,
        /** SIM-3, Faithful Followers: the other model of a paired Activation is waiting; [InteractiveSession.act] with this switches to it (no ACTION). */
        val switchTo: Action.Cast? = null,
        /** MOVE-9: the rule that makes the Dash area smaller than the Move area, in words; null when none does. */
        val dashLimit: String? = null,
        /**
         * MOVE-13 (Rulebook p.15, p.19): cells a Move could only reach by a climb that is not allowed, with the reason in words (no room for the base on
         * top, not enough movement to finish the climb). The overlay shows them struck through; a tap shows the reason. [dashBlockedClimbs]: the same for a Dash.
         */
        val blockedClimbs: Map<Pos, String> = emptyMap(), val dashBlockedClimbs: Map<Pos, String> = emptyMap(),
        /** MOVE-14 M1: the Move, Dash and Retreat ranges as smooth shapes, for the map (the cell sets above stay for the AI-facing code and tests). */
        val reach: ReachView = ReachView(),
        /** APP-189: the ranged weapons the model could Shoot with now, with a target or without one. */
        val ranges: List<WeaponRange> = emptyList(),
        /** APP-215: the Goetic Spells of the active model that cannot be cast now, each with its reason ([CastView.blocked]). */
        val blockedCasts: List<CastView> = emptyList(),
        /**
         * APP-269: [active] is not Activated: it carries out this one ACTION on an order ([commandRule]: "Slavemaster" or "Hegemon's Will", in English), and
         * [InteractiveSession.endActivation] closes the order only. Null in an Activation.
         */
        val command: Command? = null, val commandRule: String? = null,
        /** APP-286: the enemies in sight within 12" that cannot be Charged now, each with the reason in words. */
        val blockedCharges: Map<Int, String> = emptyMap(),
        /** APP-287: the enemies that could be Shot at but for a Fight or a Charge, each with the reason in words. */
        val blockedShots: Map<Int, String> = emptyMap(),
    ) : Prompt
    /**
     * SIM-15, Puppet Master: [by] of yours may move [target] up to [rolled]" in a straight line to one of [options]; [suggested] is the automatic pick
     * ([target]'s own cell: leave it). Answer with [InteractiveSession.puppetMove].
     */
    @Serializable data class PuppetMove(val by: ModelState, val target: ModelState, val rolled: Int, val options: List<Pos>, val suggested: Pos, val what: String = Names.rule("Puppet Master")) : Prompt
    /**
     * SIM-15, Sarcophagus Mine: an enemy finished a move within 3" of your [bearer]. Detonate now ([foes] enemies and [friends] of yours would be hit, and
     * the bearer goes Out of Action)? [suggested] is the automatic answer. Answer with [InteractiveSession.triggerMine].
     */
    @Serializable data class SarcophagusMine(val bearer: ModelState, val foes: Int, val friends: Int, val suggested: Boolean, val what: String = Names.rule("Sarcophagus Mine")) : Prompt {
        /** An Infernal Mine marker of [bearer] goes off, not something it carries. */
        val infernal get() = what == tc.engine.sim.INFERNAL_MINE
    }
    /** SIM-13, Self Sacrifice (Viscera Cannon, Black Grail p.9): 0 to [max] Blood Markers on [attacker] for as many Infection Markers on [target]. Answer with [InteractiveSession.selfSacrifice]. */
    @Serializable data class SelfSacrifice(val attacker: ModelState, val target: ModelState, val max: Int, val suggested: Int) : Prompt
    /** SIM-15, Infernal Mine (Naval Raiders p.34): the bomb of [hag] landed at [at]; leave it there as a mine, or explode now on [foes] enemies and [friends] of yours? Answer with [InteractiveSession.leaveMine]. */
    @Serializable data class LeaveMine(val hag: ModelState, val at: Pos, val foes: Int, val friends: Int, val suggested: Boolean) : Prompt
    /**
     * SIM-40, Defuse Mine (Prussia p.29): your [engineer] just moved into contact with the mine on [mineCells] ([ownMine]: it set the mine itself). Halt and
     * take the Risky Success Roll, or walk past (NEGATE MINED)? [suggested] is the automatic answer. Answer with [InteractiveSession.defuseMine].
     */
    @Serializable data class DefuseMine(val engineer: ModelState, val mineCells: Set<Pos>, val ownMine: Boolean, val suggested: Boolean) : Prompt
    /**
     * SIM-3, Faithful Followers (Mercenaries p.7): [model], just Activated, stands within 1" of your [monk], which has not been Activated this Turn.
     * Activate the Monk with it? Answer with [InteractiveSession.faithfulFollowers].
     */
    @Serializable data class FaithfulFollowers(val model: ModelState, val monk: ModelState) : Prompt
    /** SIM-12: a rule asks you to pick one of [card]'s options. Answer with [InteractiveSession.choose] (the index). */
    @Serializable data class Choose(val card: tc.engine.sim.ChoiceCard) : Prompt
    /**
     * APP-281, developer option: the dice of a roll as they fell, to be changed. [rolled] are the thrown dice, [sixes] more are set aside as a 6, and
     * [keep] of all of them count by [mode]. [title] is the roll or ACTION under way, [actorId] its model. Answer with [GameDriver.pickDice].
     */
    @Serializable data class PickDice(
        val kind: RollKind, val rolled: List<Int>, val sixes: Int, val keep: Int, val mode: Keep, val title: String, val actorId: Int? = null,
    ) : Prompt
    /** SIM-12: a rule asks where something goes. Answer with [InteractiveSession.chooseCell]: one of the card's cells, or its `stay`. */
    @Serializable data class ChooseCell(val card: tc.engine.sim.CellCard) : Prompt
    /** SCENARIOS-24: you defend a scenario that halves your Force (IV, Rulebook p.82): which models play. Answer with [InteractiveSession.pickForce]. */
    @Serializable data class PickForce(val card: tc.engine.sim.ForceCard) : Prompt
    /**
     * [attacker] attacks your [target] and holds Blood Markers: spend 0..[maxMarkers] of them for -1 DICE each on its Success Roll to hit. [incoming] is what
     * is happening and the chances with 0, 1, 2... spent, from the same resolver and odds as the attacker's preview (its `explain` is the full calculation).
     * [allOrNone] here and below: Overindulgence (Court p.33), the only answers are none and the most allowed.
     */
    @Serializable data class SpendOnAttack(val attacker: ModelState, val target: ModelState, val maxMarkers: Int, val incoming: tc.engine.sim.IncomingAttack? = null, val allOrNone: Boolean = false) : Prompt
    /** The opponent's Success Roll for [model] (which holds [markers] Blood Markers) is about to be made with [dice] net dice: spend 0..[markers] of them for -1 DICE each. [chances] is the chance to pass with 0, 1, 2... spent. */
    @Serializable data class SpendOnTest(val model: ModelState, val what: String, val dice: Int, val markers: Int, val chances: List<Double>, val allOrNone: Boolean = false) : Prompt
    /** Answer with an [InjurySpend]; with [allOrNone]: none, all as INJURY DICE, or a Bloodbath Roll with the rest as INJURY DICE. */
    @Serializable data class SpendOnInjury(val attacker: ModelState, val target: ModelState, val critical: Boolean, val markers: Int, val bloodbathCost: Int, /** The markers pay for a Bloodbath Roll only (Mendelist Chemicals, Cockroach Vitality). */ val bathOnly: Boolean = false, val allOrNone: Boolean = false) : Prompt
    /** Before a Success Roll of one of your models that holds Blessing Markers: spend 0..[markers] for +1 DICE each. [chances] is the chance to pass with 0, 1, 2... markers spent. */
    @Serializable data class SpendBlessingOnRoll(val model: ModelState, val what: String, val dice: Int, val markers: Int, val chances: List<Double>) : Prompt
    /** The opponent is making an Injury Roll for your model: spend 0..[markers] Blessing Markers for -1 INJURY DICE each. */
    @Serializable data class SpendBlessingOnInjury(val target: ModelState, val attacker: ModelState, val injuryDice: Int, val markers: Int) : Prompt
    /** Before a Success Roll of your model with Black Heart: cast it (1 Blood Marker for +1 DICE)? Answer with a Boolean. [chances] is the chance to pass without and with it. */
    /** A model of yours would place a Blood Marker next to [target]; [rule] lets it take a Sin Marker instead ([InteractiveSession.mortalSuffering]). */
    @Serializable data class MortalSuffering(val by: ModelState, val target: ModelState, val rule: String, val sin: Int) : Prompt
    /**
     * Perversion of God's Laws: a Blood Marker would be placed next to [target], a DEMONIC model of your opponent that holds [sin] Sin Markers (and [blood] Blood Markers); [by]
     * is what places it, when something does. Answer with [InteractiveSession.perversion]: true removes one of its Sin Markers, false lets the Blood Marker be placed.
     */
    @Serializable data class Perversion(val target: ModelState, val by: ModelState?, val sin: Int, val blood: Int) : Prompt
    /** Fool's Reward: [target] of yours survived the blast. Answer with [InteractiveSession.fillPockets]: true adds [gain] ducats to your Strongbox and takes another blast, false ends the spell. */
    @Serializable data class FillPockets(val target: ModelState, val gain: Int) : Prompt
    /** Naamahrite Scourge: [attacker] hit your [target] (armour [armour]). Answer with [InteractiveSession.scourge]: true adds IGNORE ARMOUR to the Injury Roll (a Minor Hit counts as No Effect), false gives the attacker a Sin Marker. */
    @Serializable data class ScourgeChoice(val attacker: ModelState, val target: ModelState, val armour: Int) : Prompt
    /** Tempt Fate (Astrágaloi): [caster] targets your [target]. Answer with [InteractiveSession.temptFate]: -1 less than 7, 0 exactly 7, 1 more than 7. */
    @Serializable data class TemptFate(val caster: ModelState, val target: ModelState) : Prompt
    /** Pain Engine: [carrier]'s Altar of Torment may have one of your [wretched] tortured on it before deployment. Answer with [InteractiveSession.painEngine]. */
    @Serializable data class PainEngine(val carrier: ModelState, val wretched: Int) : Prompt
    /**
     * SIM-22, Broken on the Wheel: before deployment one of [options] may be broken on [shrine]'s wheel (it leaves the warband for the game); [suggested] is
     * the AI's pick, if it has one. Answer with [InteractiveSession.breakOnWheel].
     */
    @Serializable data class BreakOnWheel(val shrine: ModelState, val options: List<ModelState>, val suggested: ModelState?) : Prompt
    /** APP-7 G5, Raining Blood: choose [n] enemies of [candidates] (within 18") for a Blood Marker each; [suggested] is the automatic pick. Answer with [InteractiveSession.chooseIds]. */
    @Serializable data class RainingBloodTargets(val caster: ModelState, val n: Int, val candidates: List<ModelState>, val suggested: List<Int>) : Prompt
    /**
     * RULES-8, What is Yours is Mine (Court p.29) or Greedy Hearts (p.21): [caster] takes up to [limit] markers in all from [candidates], in any mix of
     * [kinds]; [available] holds, per model and kind, the most that can be taken; [suggested] is the automatic pick. Answer with [InteractiveSession.markerTakes].
     */
    @Serializable data class MarkerTakes(
        val caster: ModelState, val spell: String, val limit: Int, val kinds: List<tc.engine.sim.MarkerKind>, val candidates: List<ModelState>,
        val available: List<MarkerTake>, val suggested: List<MarkerTake>,
    ) : Prompt
    /** APP-7 G5, Rend the World: pair each of [dice] (ascending) with a different model of [candidates], one of them [caster]; [suggested] is the automatic pairing (ids in dice order). Answer with [InteractiveSession.chooseIds]. */
    @Serializable data class RendDice(val caster: ModelState, val dice: List<Int>, val candidates: List<ModelState>, val suggested: List<Int>) : Prompt
    /**
     * SIM-7: your SKIRMISHER [target] is charged by [charger]: evade? [stay] and [evade] are the charger's chances to arrive; [suggested] is the default choice.
     * APP-40: [chargePath] is the charger's route if [target] stays (its own cell first, then the cells it enters, ending within 1" of [target]; empty when
     * it has none); the first [chargeSplit] cells after its own are within its Move, the rest need the charge roll ([chargeNeed] inches in all).
     * Answer with [InteractiveSession.evade].
     */
    @Serializable data class EvadeChoice(
        val target: ModelState, val charger: ModelState, val stay: Double, val evade: Double, val suggested: Boolean,
        val chargePath: List<Pos> = emptyList(), val chargeSplit: Int = 0, val chargeNeed: Int = 0,
    ) : Prompt
    /**
     * SIM-18, Blood Frenzy (Heretic Naval Raiders p.17): your [model] with a Shark Tooth Talisman is about to attack [target] with [weapon] while [marked]
     * (within 1") have Blood Markers. Invoke the once-per-game Blood Frenzy now (+1 DICE to its Melee Attacks for the rest of this Activation)?
     * [hitWith] / [hitWithout] and [downWith] / [downWithout] are this attack's chances to hit and to put the target Down or worse. Answer with
     * [InteractiveSession.bloodFrenzy]: true uses it, false keeps it (not asked again this Activation).
     */
    @Serializable data class BloodFrenzy(
        val model: ModelState, val target: ModelState, val weapon: String, val marked: List<ModelState>,
        val hitWith: Double, val hitWithout: Double, val downWith: Double, val downWithout: Double,
    ) : Prompt
    /** SIM-7: where [target] evades to after rolling [rolled]" (D3): one of [options]; [suggested] is the default cell. Answer with [InteractiveSession.evadeTo]. */
    @Serializable data class EvadeWhere(val target: ModelState, val charger: ModelState, val rolled: Int, val options: List<Pos>, val suggested: Pos, val chargePath: List<Pos> = emptyList()) : Prompt
    /** SIM-8, Rapid Redeployment (Defenders of the Iron Wall): redeploy now that the enemy has deployed? Answer with [InteractiveSession.rapidRedeploy]. */
    @Serializable data class RapidRedeploy(val side: Int) : Prompt
    /** Set [carrier]'s Altar of Torment (2 x 2 cells) anywhere wholly inside your Deployment Zone: tap the top-left cell, one of [anchors]. Answer with [InteractiveSession.deployAltar]. */
    @Serializable data class DeployAltar(val carrier: ModelState, val anchors: Set<Pos>) : Prompt
    /**
     * Wrack with Pain: [actor] works the Altar. Add 0 to 3 INJURY DICE (2 Sin Markers each) and spend up to [blood] of the Blood Markers next to the Altar for more. The
     * Tortured model dies on a roll of 9 or more (7 or 8 counts as a Minor Hit); [armour] is its armour modifier. Answer with [InteractiveSession.wrack].
     */
    @Serializable data class WrackWithPain(val actor: ModelState, val victim: ModelState, val armour: Int, val blood: Int, val sin: Int) : Prompt
    /** Petty Noble (Envy): your Hell Knights [tied] hold the fewest Sin Markers; pick which one gains the Sin Marker at the start of the turn. Answer with [InteractiveSession.pettyNoble]. */
    @Serializable data class PettyNoble(val side: Int, val tied: List<ModelState>) : Prompt
    /** Favour of the Lord (Cavalcade): pick one of [options] to gain a Blessing Marker at the start of the Turn. Answer with [InteractiveSession.favourOfTheLord] (null for none). */
    @Serializable data class FavourOfTheLord(val side: Int, val options: List<ModelState>) : Prompt
    /** Meat Shield (Envy): [attacker] hit your [target]; your Wretched [wretched] within 1" can take the hit instead. Answer with [InteractiveSession.meatShield]: true lets the Wretched take it. */
    @Serializable data class MeatShield(val target: ModelState, val wretched: ModelState, val attacker: ModelState, val rule: String = "Meat Shield") : Prompt
    /** Blessed Icon or Unholy Trinket (Talisman, once a game): your [model] failed [what], a Risky Success Roll. Answer with [InteractiveSession.blessedIcon]: true keeps the Activation going. */
    @Serializable data class BlessedIcon(val model: ModelState, val what: String) : Prompt {
        /** The English name of the item asked about, the one the model carries. */
        val item: String get() = if ("unholy-trinket" in model.def.gear) "Unholy Trinket" else "Blessed Icon"
    }
    /** Mercurial Blade (Envy): [attacker]'s Lying Knife is about to hit [target]; pick one of [options] to borrow from a Melee Weapon of the target. Answer with [InteractiveSession.mercurialBlade] (the index, or -1 for none). */
    @Serializable data class MercurialBlade(val attacker: ModelState, val target: ModelState, val options: List<String>) : Prompt
    /** Taedium Operandi (Sloth): your [model] is about to make [what] (a roll with a [chance] of passing). Answer with [InteractiveSession.taediumOperandi]: true makes it a Risky Success Roll and places [sin] Sin Marker(s) next to the model. */
    @Serializable data class TaediumOperandi(val model: ModelState, val what: String, val sin: Int, val chance: Double) : Prompt
    /** Morphean Mind (Sloth): you would hold the Initiative. Answer with [InteractiveSession.morpheanMind]: the id of an enemy in [enemies] to bar from Activating first (the Initiative goes to your opponent), or -1 to keep it. */
    @Serializable data class MorpheanMind(val side: Int, val enemies: List<ModelState>) : Prompt
    /** Iscariot's Rope (Sloth): your [model] is in peril. Answer with [InteractiveSession.unsummon]: true takes it Out of Action. */
    @Serializable data class Unsummon(val model: ModelState) : Prompt
    @Serializable data class CastBlackHeart(val model: ModelState, val what: String, val dice: Int, val sin: Int, val chances: List<Double>) : Prompt {
        /** The Horn of Luxuria's Black Serenade asks, not the Black Heart spell. */
        val serenade get() = what == tc.engine.sim.BLACK_SERENADE_DASH
    }
    /**
     * Blood Magic (Court p.12): [model] hit [target] and is about to make its Injury Rolls. Answer with [InteractiveSession.castBloodMagic]: true pays 1 of the [sin] Sin Markers for +1 INJURY DICE on every Injury Roll of the attack.
     * [chances] are the target's odds of Down or worse and of Out of Action on the first roll with [dice] Injury dice, then with one more: [down, out, downWith, outWith].
     */
    @Serializable data class CastBloodMagic(val model: ModelState, val target: ModelState, val dice: Int, val sin: Int, val chances: List<Double>) : Prompt
    /**
     * Paying [cost] Sin Markers for [what], a Goetic Spell of [caster]: they can come from any of the [holders] (friendly DEMONIC models, anywhere on the
     * table). Answer with [InteractiveSession.paySin] (how many each gives up, adding up to [cost]) or [InteractiveSession.paySinAuto].
     */
    @Serializable data class PaySin(val caster: ModelState, val what: String, val cost: Int, val holders: List<ModelState>) : Prompt
    /** A charge has reached its target with [spare] inches left: answer with one of [options] ([InteractiveSession.chargeWrap]) to carry on around the target to it, or [InteractiveSession.stayPut]. */
    @Serializable data class ChargeWrap(val model: ModelState, val target: ModelState, val from: Pos, val options: List<WrapOption>, val spare: Int) : Prompt
    /** You hold the Initiative this turn (rulebook p.16): answer true to make the first Activation, false to let the opponent ([InteractiveSession.goFirst]). */
    @Serializable data class GoFirst(val side: Int, val turn: Int, val mine: Int, val theirs: Int) : Prompt
    /** Your shot into melee strayed (rulebook p.20): pick which of [options], your own models within 1" of [original], takes it ([InteractiveSession.strayShot]). */
    @Serializable data class StrayShot(val shooter: ModelState, val weapon: WeaponDef, val original: ModelState, val options: List<ModelState>) : Prompt
    /**
     * SIM-41: shot [shot] of [shots] of your AUTOMATIC weapon (Rulebook p.24): pick which of [options] it goes at, enemies in range and sight and within
     * 6" of every target so far; [suggested] is the last target, or the nearest when that one is gone ([InteractiveSession.automaticTarget]).
     */
    @Serializable data class AutomaticTarget(val shooter: ModelState, val weapon: WeaponDef, val shot: Int, val shots: Int, val options: List<ModelState>, val suggested: ModelState) : Prompt
    /** Your Morale Check failed (rulebook p.23): answer true to sound the retreat (flee and lose the game now), false to become Shaken ([InteractiveSession.soundRetreat]). */
    @Serializable data class SoundRetreat(val side: Int) : Prompt
    @Serializable data class GameOver(val summary: String) : Prompt
    /**
     * APP-121: the game stopped on an error in the engine ([message], one line; [details], the stack trace to copy into a report). The game thread has
     * ended; the screen offers Restart and the way back, as at [GameOver]. Before APP-121 such an error was uncaught and closed the whole app.
     */
    @Serializable data class Failed(val message: String, val details: String) : Prompt
}

/**
 * Runs one game against the AI on a background thread and turns the engine's "ask the player" calls into prompts a
 * UI can answer at its own pace. The game thread blocks while a prompt is open, so the state may be read freely
 * (from any thread) whenever [prompt] is not [Prompt.Starting] and the listener has just fired.
 *
 * APP-105: with both sides in [seats] two people play: each choice is asked of the seat it belongs to ([promptSeat]), only that seat's answer counts (the
 * `seat` of every answer function), and each seat has its own prompt, view and options ([promptFor], [viewFor], [options]). Undo is off then.
 */
class InteractiveSession(
    override val data: GameData,
    private val mine: Warband, private val theirs: Warband,
    override val scenario: Scenario = Scenario.I,
    val seed: Long = nanoTime(),
    override val humanSide: Int = 0,
    val aiStyle: Personality = Personality.BALANCED,
    val manualDeploy: Boolean = true,
    /** Ask the player when to spend Blessing Markers; false spends them with the default policy (for tests and automatic play). */
    val blessingPrompts: Boolean = false,
    /** Answers of an earlier run of this same game (same seed): they are replayed instantly, without prompts, before the game goes live. Used by [undone]. */
    private val replay: List<Step> = emptyList(),
    /** APP-105: the sides played by people; the AI plays the others. [humanSide] is always one of them, and plays [mine]. */
    val seats: Set<Int> = setOf(humanSide),
    /** APP-107: the options by side the game of [replay] started with; null: what is set when this one starts. */
    private val firstOptions: List<OptionsDto>? = null,
    /** APP-107: how the game of [replay] was given up after its last answer, if it was. */
    givenUp: Concession? = null,
    /** APP-211: the table the game of [replay] had at one of its choices, when it was saved ([agrees]). */
    private val expected: MatchMark? = null,
    /** APP-223: the picks of the game of [replay]; null when it kept none: then it thinks and checks everything again. */
    private val known: List<Pick>? = null,
) : GameDriver {
    /** APP-106: both open lists, by side. */
    override val warbands: List<Warband> = if (humanSide == 0) listOf(mine, theirs) else listOf(theirs, mine)

    /** The whole log. With two people each line is in every language ([Tr.forAll]): a seat reads it in its view, anyone else with [Tr.read]. */
    val log = ArrayList<String>()
    private val rollLog = synchronizedList<RollEvent>()

    /** APP-52: every roll made so far, oldest first (a copy; snapshots keep only the last 30). After an Undo the new session holds only the replayed rolls. */
    override fun rollHistory(): List<RollEvent> = rollHistory(humanSide)
    /** APP-172: the rolls after the one with the id [after], as [side] reads them; last, what has been shown of the attack being made ([RollEvent.open], APP-209). */
    fun rollHistory(side: Int, after: Int = 0): List<RollEvent> = (synchronized(rollLog) { rollLog.filter { it.id > after } } + soFar).let { rs -> if (two) langOf(side).let { l -> rs.map { it.told(l) } } else rs }
    /** APP-51: the id of the last roll handed to an animation (or passed over while none played): later rolls go with the next [Fx]. */
    private var rollMark = 0
    @Volatile private var rollsSettled = 0
    /** APP-209: what the last view shows of the rolls being made ([GameState.shownSoFar]). */
    @Volatile private var soFar: List<RollEvent> = emptyList()
    /** APP-209: how many steps of an attack's roll came down before a question, by the id of the finished roll: they do not roll again. */
    private val rolledSteps = HashMap<Int, Int>()
    /** APP-209: the table as the Injury dice of the last attack came down, before they had any effect. */
    private var injuryView: Pair<tc.engine.sim.RollSoFar, Views>? = null
    private val flightLog = ArrayList<tc.engine.sim.ShotFlight>()
    override val state: GameState
    /** What is open now, and the seat that is asked (null: nobody, or both). One value, so a reader never pairs a prompt with the wrong seat. */
    private class Open(val prompt: Prompt, val seat: Int?, val id: Int)
    @Volatile private var open = Open(Prompt.Starting, null, 0)
    /** What the game waits for, whichever seat it is asked of ([promptSeat]). */
    override var prompt: Prompt
        get() = open.prompt
        private set(p) { open = Open(p, null, open.id) }
    /** APP-106: counts the prompts; an answer sent with the number of an earlier one is dropped ([answerTo]). */
    val promptId: Int get() = open.id
    /** APP-105: the side whose answer the game waits for; null while nothing is asked. */
    val promptSeat: Int? get() = open.seat
    /** APP-105: what [side] sees: its own prompts, [Prompt.Watching] while the other seat is asked, and the end of the game in its own words. */
    fun promptFor(side: Int): Prompt {
        val o = open
        return if (o.prompt is Prompt.GameOver) Prompt.GameOver(summary(side)) else if (o.seat == null || o.seat == side) o.prompt else Prompt.Watching
    }
    /** Snapshot taken just before each prompt, for [humanSide]; safe to read from any thread. */
    override val view: ViewState get() = views.own
    /** APP-105: [view] as [side] may see it. The side an AI plays has none. */
    fun viewFor(side: Int): ViewState { require(side in seats) { "side $side is not a human seat" }; return if (side == humanSide) views.own else views.other }
    /** One moment of the table for each human seat ([other] is empty with a single one), with the board and the deeds by side it had then. */
    private class Views(val own: ViewState, val other: ViewState, val board: Board, val deeds: List<Map<String, Int>>)
    @Volatile private var views: Views
    /** APP-107: the board and the deeds by side of the moment [viewFor] shows; safe to read from any thread. */
    val shownBoard: Board get() = views.board
    val shownDeeds: List<Map<String, Int>> get() = views.deeds
    /** APP-107: the table before anything was put on it. */
    val startBoard: Board
    /** Called on the game thread each time the prompt (or the log) changes. Post to the UI thread yourself. */
    @Volatile override var listener: ((Prompt) -> Unit)? = null
    /** Called on the game thread for each move or attack; the game thread then waits for the animation. */
    @Volatile override var fxListener: ((Fx, Prompt, ViewState) -> Unit)? = null
    /** Called on the game thread when an Activation ends; the game thread then waits [endPauseMs] (or until [skipPause]) before the next Activation. */
    @Volatile override var endListener: ((EndNote, Prompt, ViewState) -> Unit)? = null
    /**
     * APP-73: receives the Success Roll of an ACTION that no animation shows (a Dash that fails, a Diving Charge's roll), with the table as it stood
     * when the dice were rolled; the game then waits until they land ([skipDice] lands them at once). Null: no wait.
     */
    @Volatile override var diceListener: ((ViewState) -> Unit)? = null
    /** APP-253, APP-288: called before [diceListener], so that the camera is on that roll's models and still before it; not with [leadMs] 0. */
    @Volatile override var lookListener: ((RollLook) -> Unit)? = null
    private var rolledView: Views? = null
    @Volatile private var diceWait: Wait? = null

    /**
     * APP-106: follows the game for a seat whose screen is elsewhere ([tc.engine.play.net.HostSeat]). Called on the game thread, after [viewFor] and
     * [promptFor] hold the moment it is about; each animation and note comes as [seat] sees it.
     */
    interface Watcher {
        val seat: Int
        /** A new prompt, for either seat, or the end. */
        fun asked()
        fun fx(fx: Fx)
        fun ended(note: EndNote)
        /** APP-253: the camera goes to the roll that [dice] shows next. */
        fun look(look: RollLook)
        fun dice()
    }
    private val watchers = copyOnWriteList<Watcher>()
    fun watch(w: Watcher) { require(w.seat in seats) { "side ${w.seat} is not a human seat" }; watchers.add(w) }
    fun unwatch(w: Watcher) { watchers.remove(w); for (x in listOf(fxWait, held?.first, pauseWait, diceWait)) x?.done(w.seat) }

    /**
     * The game waiting for an animation, a note or the dice: [cut] ends it at once (the screen on this device). With no such screen it also ends when every
     * watching seat says it is [done] (APP-106); beside one, a remote seat never cuts short what that screen shows. It never lasts longer than its own time.
     */
    private class Wait(val id: Int, seats: Set<Int>) {
        val latch = Latch()
        /** APP-39: opens with [latch], but not when the game only goes on thinking ([goOn]): what it shows next still waits for this. */
        val over = Latch()
        private val left = seats.toMutableSet()
        /** APP-285: how much longer than its own time a screen plays it (ms): the most any of them asked for. */
        @Volatile private var extra = 0
        fun hold(ms: Int) { synchronized(left) { extra = maxOf(extra, ms) } }
        /** Waits for [l] until [end] ([nanoTime]) and what a screen asked for on top have passed. */
        fun await(l: Latch, end: Long) {
            while (true) {
                val ns = end + extra * 1_000_000L - nanoTime()
                if (ns <= 0 || l.await((ns + 999_999) / 1_000_000)) return
            }
        }
        fun cut() { over.open(); latch.open() }
        fun goOn() = latch.open()
        fun done(seat: Int) { if (synchronized(left) { left.remove(seat) && left.isEmpty() }) cut() }
    }
    private fun waitFor(id: Int, local: Any?) = Wait(id, if (local != null) emptySet() else watchers.map { it.seat }.toSet())
    /** APP-106: [seat]'s own screen has played the animation [id], read the note [id], or shown the dice. */
    fun fxDone(id: Int, seat: Int) { fxWaits(id).forEach { it.done(seat) } }
    fun pauseDone(id: Int, seat: Int) { pauseWait?.takeIf { it.id == id }?.done(seat) }
    fun diceDone(seat: Int) { diceWait?.done(seat) }
    /**
     * How long the game waits after an Activation ends so its reason can be read (ms; 0 for no wait). Only this session waits: the game state,
     * the dice and the AI's choices are the same with any value, and headless simulations have no session and no wait.
     */
    @Volatile var endPauseMs = 1000
    /**
     * APP-253: how long the dice and the action wait for the camera (ms; 0, as in tests and simulations, for no wait): set by the screen, which knows whether
     * its camera follows ([FxTiming.LEAD_MS]). Only waited when there is something to look at anew ([lead]); the game itself is the same with any value.
     */
    @Volatile var leadMs = 0
    /** APP-253: the actor and the target the camera was last sent to; null when a question may have moved it since. */
    private var lookedAt: RollLook? = null
    /** APP-253: an action has been chosen and nothing of it has been shown yet. */
    private var newAction = true
    @Volatile private var pauseWait: Wait? = null
    /** APP-212: the wait before each of the AI's actions (ms; 0 for none, which tests use). */
    @Volatile var aiBeatMs = AI_BEAT_MS
    /** APP-212: called on the game thread as the wait before an AI action begins, with the model about to act. */
    @Volatile internal var onAiBeat: ((Int) -> Unit)? = null
    /** True while the game waits after an Activation ended, or before an AI action (APP-212). */
    override val pausing: Boolean get() = pauseWait != null
    /** Animation and pause length multiplier: 1 normal, 0.5 fast, 0 none. */
    @Volatile var pace = 1.0
    /** APP-51: the dice of an action roll on screen while it plays (Options > Dice animation); off, actions keep their own lengths. */
    @Volatile var diceAnimation = true
    /** APP-39: the last 20 actions' timings, newest last ([ActionTiming]); always kept, cheap (a few clock reads per action). */
    val timings = copyOnWriteList<ActionTiming>()
    private var timing: ActionTiming? = null
    private var answeredAt = 0L
    private fun msSince(t: Long) = (nanoTime() - t) / 1_000_000
    private val seatOptions = Array(2) { SeatOptions() }
    /** APP-105: the options of the human seat [side]; the ones below are [humanSide]'s. */
    fun options(side: Int): SeatOptions = seatOptions[side]
    /**
     * APP-107: the options the game plays by: those each seat had when the last answer was taken. A change made while the game runs on counts from the
     * next answer, so the answers and their options ([Step]) are all a replay needs to ask the same questions.
     */
    internal val inForce = Array(2) { SeatOptions() }
    /** APP-107: the options by side the game started with; what is set now until it starts. */
    @Volatile var startOptions: List<OptionsDto> = emptyList()
        get() = field.ifEmpty { seatOptions.map { OptionsDto(it) } }
        private set
    override var chargeWrapMode by seatOptions[humanSide]::chargeWrapMode
    override var askBloodOnTests by seatOptions[humanSide]::askBloodOnTests
    override var askEvade by seatOptions[humanSide]::askEvade
    override var askBloodFrenzy by seatOptions[humanSide]::askBloodFrenzy
    override var sufferingMode by seatOptions[humanSide]::sufferingMode
    override var perversionMode by seatOptions[humanSide]::perversionMode
    override var askBlessing by seatOptions[humanSide]::askBlessing
    override var blessNext by seatOptions[humanSide]::blessNext
    override var blackHeartNext by seatOptions[humanSide]::blackHeartNext
    override var silverNext by seatOptions[humanSide]::silverNext
    override var autoSuccess by seatOptions[humanSide]::autoSuccess
    override var pickDice by seatOptions[humanSide]::pickDice
    /** The human seat whose model acts now: the seat the previews and the aiming functions work for. */
    private val acting: Int get() = state.active?.side?.takeIf { it in seats } ?: humanSide
    private var fxId = 0
    private val historyLog = synchronizedList<HistoryEntry>()
    /** APP-59: one more for every Activation (a replay counts the same ones again). */
    private var activationNo = 0
    /** APP-92: the id of the last roll a [HistoryEntry] has taken. */
    private var historyRollMark = 0
    /** APP-92: the ids of the rolls made since the last history entry; they go with the next one. */
    private fun historyRolls(): List<Int> = synchronized(rollLog) { rollLog.filter { it.id > historyRollMark }.map { it.id } }.also { ids -> ids.lastOrNull()?.let { historyRollMark = it } }
    /** APP-157: each model's Blood, Infection, Sin and Blessing Marker counts when the last history entry was recorded. */
    private val markerMark = HashMap<Int, IntArray>()
    /** APP-157: the marker changes of models on the table since the last history entry; they go with the next one. */
    private fun historyMarkers(): List<MarkerDelta> {
        val out = ArrayList<MarkerDelta>()
        for (m in state.models) {
            if (!m.alive || !m.onTable) continue
            val now = intArrayOf(m.blood, m.infection, m.sin, m.blessing)
            val old = markerMark[m.id] ?: IntArray(4)
            for (k in 0 until 4) if (now[k] != old[k]) out.add(MarkerDelta(m.id, MarkerKind.entries[k], now[k] - old[k]))
            markerMark[m.id] = now
        }
        return out
    }
    /** APP-183: the inches of the parts already shown of a move that goes on ([tc.engine.sim.Motion.Travel.part]). */
    private var partInches = 0f
    /** APP-92: [e] with the structured fields of the motion it records; [walked]: the inches of the whole move. */
    private fun logged(e: HistoryEntry, m: tc.engine.sim.Motion, walked: Int): HistoryEntry = when (m) {
        is tc.engine.sim.Motion.Activate -> e
        is tc.engine.sim.Motion.Travel -> e.copy(kind = LogKind.TRAVEL, result = m.kind, inches = walked)
        is tc.engine.sim.Motion.Strike -> e.copy(kind = if (m.ranged) LogKind.SHOOT else LogKind.FIGHT, target = m.target.takeIf { it != tc.engine.sim.Motion.Strike.POINT }, weapon = m.weapon, result = m.result)
        is tc.engine.sim.Motion.Special -> e.copy(kind = LogKind.SPECIAL, target = m.target.takeIf { it >= 0 }, weapon = m.label)
    }

    private val rng = SeededRng(seed)
    /** APP-281: the dice the game is played with: [rng]'s, or what a player with developer dice makes of them. */
    private val gameDice = object : Rng {
        override fun nextInt(bound: Int): Int = rng.nextInt(bound)
        override fun d6(): Int = picked(intArrayOf(rng.d6()), RollKind.D6, 1, Keep.ALL, 0)[0]
        override fun dice(count: Int, kind: RollKind, keep: Int, mode: Keep, sixes: Int): IntArray = picked(IntArray(count) { rng.d6() }, kind, keep, mode, sixes)
    }
    private val pickingDice: Boolean get() = seats.any { inForce[it].pickDice }
    /** The real dice are always drawn first, so the numbers drawn, the AI's picks and [MatchMark] are those of any match. */
    private fun picked(rolled: IntArray, kind: RollKind, keep: Int, mode: Keep, sixes: Int): IntArray {
        if (rolled.isEmpty() || !pickingDice) return rolled
        val roll = state.rollsSoFar.lastOrNull()
        val title = roll?.title ?: state.act.doing?.name ?: ""
        val p = Prompt.PickDice(kind, rolled.toList(), sixes, keep, mode, title, roll?.actor?.id ?: state.active?.id)
        val answer = ask(acting, p) { a -> a is List<*> && a.size == rolled.size && a.all { it is Int && it in 1..6 } } as List<*>
        val chosen = IntArray(rolled.size) { answer[it] as Int }
        if (!chosen.contentEquals(rolled)) state.note(LogText.DETAIL + Tr.t("log.rolls.developer_chosen"))
        return chosen
    }
    /** The answers given, each with the seat that gave it. */
    private val answers = Mailbox<Given>()
    /** An answer: who gave it and, when it came over a wire, to which prompt ([promptId]). */
    private class Given(val seat: Int, val answer: Any, val to: Int?)
    private var thread: GameThread? = null
    @Volatile private var stopped = false
    /** Everything the player has answered so far (the replayed answers first), oldest first. */
    private val steps = synchronizedList<Step>()
    /** APP-107: a copy of every answer taken so far, oldest first. */
    val answered: List<Step> get() = synchronized(steps) { steps.toList() }
    /** APP-107: called on the game thread after each answer it takes, before anything comes of it: the moment to save the match ([tc.engine.play.net.MatchRecord]). */
    @Volatile var onAnswered: (() -> Unit)? = null
    /** APP-249: called on the game thread when a player on any seat has a new choice, which is on the screen by then: [answered], [mark] and the picks hold all that came before it. */
    @Volatile var onAsked: (() -> Unit)? = null
    private var replayAt = 0
    /** APP-223: every pick so far that no person made, oldest first. */
    private val picks = synchronizedList<Pick>()
    /** APP-223: the [picks] made up to the choice after [answers] answers. */
    fun picksUpTo(answers: Int): List<Pick> = synchronized(picks) { picks.filter { it.at <= answers } }
    private var knownAt = 0
    /** APP-211: the table at the last choice a player was asked for; null before the first. */
    @Volatile var mark: MatchMark? = null
        private set
    /** APP-211: false when the replay did not come to the table it was saved with: a rule, a list or the AI has changed since. Settled when the first prompt opens. */
    @Volatile var agrees = expected == null
        private set
    private fun markNow(seat: Int): MatchMark {
        val g = state
        val table = listOf(g.turn, g.active?.id, seat, g.vp[0], g.vp[1], synchronized(rollLog) { rollLog.size }, rng.drawn) +
            g.models.map { m -> listOf(m.id, m.at.x, m.at.y, m.at.up, m.status.name, m.blood, m.infection, m.sin, m.blessing, m.activated, m.toughUsed, m.inside) }
        return MatchMark(steps.size, tc.engine.play.net.FairDice.digest(table.toString()))
    }
    /** True from the start until the game first waits for the player after the replayed answers: no animation, no pauses. */
    @Volatile private var replaying = replay.isNotEmpty()
    /** APP-211: the answers of an earlier run are still being played again: [answered] does not hold them all yet. */
    val catchingUp: Boolean get() = replaying
    internal val players: Array<Player>

    private class Stop : RuntimeException()
    private class GivenUp : RuntimeException()

    /** APP-107: who gave the match up, when somebody did; the match ends by it at the next choice anyone is asked for. */
    @Volatile var conceded: Concession? = givenUp
        private set
    /** The match did end by [conceded]: the last Turn had not ended it first. */
    @Volatile private var endedByConceding = false
    /**
     * APP-107: [side] loses the match, at its own word, because it [left] or because it has been away too long ([gone]). The game ends at once when it waits for an answer;
     * otherwise at the next choice, with nothing more shown before it.
     */
    fun concede(side: Int, gone: Boolean = false, left: Boolean = false) {
        require(side in 0..1)
        synchronized(answers) { if (conceded != null || prompt is Prompt.GameOver || prompt is Prompt.Failed || stopped) return; conceded = Concession(side, gone, left) }
        answers.offer(Given(side, Unit, null))
        paused = false
        for (x in listOf(fxWait, held?.first, pauseWait, diceWait)) x?.cut()
    }
    override fun concede() = concede(humanSide)
    /** Nothing is shown: a replay, or a match already given up. */
    private val unseen: Boolean get() = replaying || conceded != null

    init {
        require(humanSide in seats && seats.all { it in 0..1 }) { "the seats $seats must hold the human side $humanSide" }
        val a = if (humanSide == 0) mine else theirs
        val b = if (humanSide == 0) theirs else mine
        state = Simulator.newGameUndeployed(data, OddsCache(data), a, b, aOnLeft = true, scenario = scenario, log = log)
        startBoard = state.board
        views = Views(ViewState.EMPTY, ViewState.EMPTY, startBoard, listOf(emptyMap(), emptyMap()))
        state.rollListener = { e -> finished(e); rollLog.add(e); if (e.success) rolledView = if (!unseen && (diceListener != null || watchers.isNotEmpty())) snapshot() else null }
        state.injuryRolled = { r -> injuryView = if (!unseen && (diceListener != null || watchers.isNotEmpty())) r to snapshot() else null }
        state.flightListener = { synchronized(flightLog) { flightLog.add(it) } }
        state.motion = { onMotion(it) }
        state.activationEnded = { onActivationEnd(it) }
        state.multiStepSides = seats
        state.autoSuccess = { side -> side in seats && inForce[side].autoSuccess && !pickingDice }
        players = Array(2) { if (it in seats) Human(it) else HeuristicAi(aiStyle) }
    }

    override fun start() {
        check(thread == null) { "already started" }
        startOptions = firstOptions ?: seatOptions.map { OptionsDto(it) }
        startOptions.forEachIndexed { side, o -> o.applyTo(inForce[side]) }
        fun play() {
            try {
                // The wheel and the Pain Engine are warband choices, asked with automatic deployment too (SIM-22); the placing ones only come with manual deployment.
                class Hooks(val side: Int) : tc.engine.sim.AltarHooks {
                    private fun ask(p: Prompt, valid: (Any) -> Boolean): Any = ask(side, p, valid)
                    override fun breakOnWheel(g: GameState, shrine: ModelState, options: List<ModelState>): ModelState? {
                        val id = ask(Prompt.BreakOnWheel(shrine, options, g.aiWheelVictim(options))) { it is Int && (it == -1 || options.any { o -> o.id == it }) } as Int
                        return options.firstOrNull { it.id == id }
                    }
                    override fun torture(carrier: ModelState): Boolean {
                        val wretched = state.models.count { it.side == carrier.side && it.alive && it.def.id.startsWith("wretched") }
                        if (wretched == 0) return false
                        return ask(Prompt.PainEngine(carrier, wretched)) { it is Boolean } as Boolean
                    }
                    override fun place(carrier: ModelState, anchors: Set<Pos>): Pos =
                        ask(Prompt.DeployAltar(carrier, anchors)) { it is Pos && it in anchors } as Pos
                    override fun choose(card: tc.engine.sim.ChoiceCard): Int = ask(Prompt.Choose(card)) { it is Int && it in card.options.indices } as Int
                    @Suppress("UNCHECKED_CAST")
                    override fun force(card: tc.engine.sim.ForceCard): List<Int> = ask(Prompt.PickForce(card)) { a -> a is List<*> && a.all { it is Int } && card.fits(a as List<Int>) } as List<Int>
                    override fun chooseCell(card: tc.engine.sim.CellCard): Pos = ask(Prompt.ChooseCell(card)) { it is Pos && (it in card.options || it == card.stay) } as Pos
                    override fun rapidRedeploy(side: Int): Boolean = ask(Prompt.RapidRedeploy(side)) { it is Boolean } as Boolean
                    override fun redeploy(remaining: List<ModelState>): DeployChoice {
                        val zones = remaining.associate { it.id to Deployment.redeployCells(state, it) }
                        return ask(Prompt.Deploy(remaining, zones, redeploy = true)) { a -> a is DeployChoice.Auto || (a is DeployChoice.Place && a.model in remaining && a.at in zones[a.model.id].orEmpty() && (a.pt == null || (a.pt.cell == a.at && Deployment.pointOk(state, a.model, a.pt)))) } as DeployChoice
                    }
                }
                val hooks = seats.associateWith { Hooks(it) }
                Deployment.run(state, gameDice, if (manualDeploy) seats else emptySet(), { hooks[it] }, seats) { side, remaining ->
                    // Each model's own cells: its base and its deployment rules decide where it may go, not those of the first one in the list.
                    val zones = remaining.associate { it.id to Deployment.allowedCells(state, it) }
                    val guns = state.batteriesToDeploy(side).size; val anchors = if (guns > 0) state.batteryAnchors(side) else emptySet()
                    ask(side, Prompt.Deploy(remaining, zones, batteries = guns, batteryAnchors = anchors, places = state.placesLeft(side) ?: -1)) { a -> a is DeployChoice.Auto || (a is DeployChoice.PlaceBattery && a.at in anchors) || (a is DeployChoice.Place && a.model in remaining && a.at in zones[a.model.id].orEmpty() && (a.pt == null || (a.pt.cell == a.at && Deployment.pointOk(state, a.model, a.pt)))) } as DeployChoice
                }
                Game(state, players, memory).play(gameDice)
                publish(Prompt.GameOver(summary()))
            } catch (_: GivenUp) {
                endedByConceding = true
                conceded!!.let { state.giveUp(it.side, why(null)) }
                publish(Prompt.GameOver(summary()))
            } catch (_: Stop) {
            } catch (_: InterruptedException) {
            } catch (e: Throwable) {
                // APP-121: an uncaught error on this thread closes the whole app on Android; end the game on a card instead
                // APP-223: a saved match that breaks while it is played again is one that does not come back the same
                if (replaying && expected != null) agrees = false
                if (!stopped) fail(e)
            }
        }
        thread = GameThread("game") { if (two) Tr.forAll { play() } else play() }
        thread!!.start()   // after it is kept: in the browser start() returns when the game is over, and stop() needs it
    }

    /** APP-121: the error that stopped the game (with its stack trace), or null. */
    @Volatile var failure: Throwable? = null
        private set

    private fun fail(e: Throwable) {
        failure = e
        val text = e.stackTraceToString()
        val p = Prompt.Failed((e::class.simpleName ?: "Error") + (e.message?.let { ": " + it.lineSequence().first().take(200) } ?: ""), text)
        // the state may be what broke: keep the last good view when a new one cannot be taken, and never let the listener throw again here
        runCatching { views = snapshot() }
        prompt = p
        runCatching { listener?.invoke(p) }
        watchers.forEach { runCatching { it.asked() } }
    }

    override val running: Boolean get() = thread?.isAlive == true

    /** Abandon the game (the thread ends at its next prompt). */
    override fun stop() { stopped = true; thread?.interrupt() }

    /** [stop], then wait up to [ms] for the game thread to end (tests start the next game only once the last one is gone; TEST-2). */
    fun stopAndWait(ms: Long = 2000) { stop(); thread?.join(ms) }

    // ---------- answers from the UI ----------
    // APP-105: `seat` is the side that answers; an answer from a seat that is not asked is ignored
    /** Never blocks. Answers that arrive while no prompt is open (double taps) are dropped when the next prompt opens. */
    override fun answer(a: Any, seat: Int) { if (!stopped) answers.offer(Given(seat, a, null)) }
    /** APP-106: [answer] to the prompt numbered [id] only: one that closed meanwhile ignores it. */
    fun answerTo(id: Int, a: Any, seat: Int) { if (!stopped) answers.offer(Given(seat, a, id)) }
    /**
     * APP-140: true while the pause screen is open. The game thread then starts nothing new: the next action of the opponent is not shown or
     * played, and the wait after an Activation does not run down. An animation already playing finishes. Setting it false lets the game go on.
     */
    @Volatile override var paused = false
        set(v) { field = v; if (!v) synchronized(pauseLock) { pauseLock.wakeAll() } }
    private val pauseLock = Monitor()
    /** Holds the game thread while [paused]; a stop wakes it. */
    private fun holdWhilePaused() {
        if (!paused) return
        synchronized(pauseLock) {
            while (paused && !stopped) try { pauseLock.await(100) } catch (_: InterruptedException) { throw Stop() }
        }
        if (stopped) throw Stop()
    }
    /** Cuts short the wait after an Activation ended (a tap). Does nothing when the game is not waiting. */
    override fun skipPause() { pauseWait?.cut() }
    /** APP-73: lands the Success Roll the game is waiting for (a tap). Does nothing when it waits for none. */
    override fun skipDice() { diceWait?.cut() }
    @Volatile private var fxWait: Wait? = null
    /**
     * Cuts short the wait for the animation now playing (APP-25: the 3D view, which does not animate moves, skips the human's own so the
     * next prompt and the remaining movement arrive at once). Only the timing changes: the game state, dice and AI choices are the same.
     * Does nothing unless the animation [fxId] ([Fx.id]) is the one playing, so a late skip never cuts a later action short.
     */
    override fun skipFx(fxId: Int) { fxWaits(fxId).forEach { it.cut() } }
    override fun holdFx(fxId: Int, extraMs: Int) { fxWaits(fxId).forEach { it.hold(extraMs) } }
    /**
     * APP-39: the game goes on behind the animation [fxId], so your next choice is worked out while your model starts to move, but nothing new is shown
     * (no prompt, dice, note or other animation) until [skipFx] or the end of the animation's time. Only the timing changes, as with [skipFx].
     */
    fun goOn(fxId: Int) { fxWait?.takeIf { it.id == fxId }?.goOn() }
    /** APP-39: the animation the game went on behind ([goOn]) and when its time is up ([nanoTime]). */
    @Volatile private var held: Pair<Wait, Long>? = null
    private fun fxWaits(id: Int) = listOfNotNull(fxWait, held?.first).filter { it.id == id }
    /** Waits out what is left of the animation the game went on behind ([goOn]); called before anything new is shown. */
    private fun settle() {
        val (wait, end) = held ?: return
        val w0 = nanoTime()
        try { wait.await(wait.over, end) } catch (_: InterruptedException) { throw Stop() } finally { held = null; timing?.let { it.waits += msSince(w0) } }
        if (stopped) throw Stop()
    }

    // ---------- helpers for the UI ----------
    /** Hazards (risky rolls, falls) on the route to `to`, as short sentences. Only valid while a PickAction prompt is open. */
    /** The route a Move, Dash or Retreat to `to` would take, with its length. Only valid while a PickAction prompt is open. */
    fun routeFor(to: Pos, retreat: Boolean = false, dash: Boolean = false): Pair<List<Pos>, Int>? {
        val g = state; val m = g.active ?: return null
        val plan = g.movePlanH(m, to, retreat, if (retreat) null else if (dash) g.dashBudgetH() else g.moveBudgetH()) ?: return null
        return plan.cells to plan.cost
    }

    /**
     * Dragging a ghost base (docs/tabletop-movement-v1.1.md, decision 7): of the `cells` the active model may move to, the one whose stand spot (where
     * the model would end, [tc.engine.sim.GameState.ptOf]) is nearest the finger at (`x`, `y`) inches, with that spot, the movement the route spends
     * and what the model may spend. Only valid while a PickAction prompt is open.
     */
    fun dragTo(x: Float, y: Float, cells: Set<Pos>, retreat: Boolean = false, dash: Boolean = false, fine: Boolean = true): DragSnap? {
        val g = state; val m = g.active ?: return null
        val fx = x * 100f; val fy = y * 100f
        var best: Pos? = null; var spot: tc.engine.sim.Pt? = null; var bestD = Float.MAX_VALUE
        for (c in cells) {
            val sp = g.ptOf(m, c)
            val d = (sp.x - fx) * (sp.x - fx) + (sp.y - fy) * (sp.y - fy)
            if (d < bestD || (d == bestD && best != null && (c.y < best.y || (c.y == best.y && c.x < best.x)))) { bestD = d; best = c; spot = sp }
        }
        val to = best ?: return null
        val budget = if (retreat) null else if (dash) g.dashBudgetH() else g.moveBudgetH()
        val plan = g.movePlanH(m, to, retreat, budget) ?: return null
        val of = (budget ?: g.moveBudgetH()) / 100f
        fun ladders(pl: tc.engine.sim.GameState.Plan?) = if (pl == null) emptyList() else g.board.laddersOn(listOf(m.pos) + pl.cells)
        val coarse = DragSnap(to, spot!!.x / 100f, spot.y / 100f, plan.len / 100f, of, g.rad(m).toFloat(), ladders = ladders(plan))
        if (!fine) return coarse
        if (retreat) {
            // MOVE-2: a Retreat goes to a whole cell's route (its length is the route's), then the base settles on the ¼" point nearest the finger
            // in that cell or the cell under the finger, wherever it fits
            val under = tc.engine.sim.Pt(Math.round(fx), Math.round(fy), to.up).cell
            var bp: tc.engine.sim.Pt? = null; var bd = Float.MAX_VALUE; var bplan = plan
            for (c in listOf(to, under).distinct()) {
                if (c != to && c !in cells) continue
                val pl = if (c == to) plan else g.movePlanH(m, c, true, null) ?: continue
                for (p in g.board.clearanceFor(g.baseMm(m), g.heightMm(m)).lattice(c)) {
                    val d = (p.x - fx) * (p.x - fx) + (p.y - fy) * (p.y - fy)
                    if (d < bd && g.retreatPointOk(m, p)) { bp = p; bd = d; bplan = pl }
                }
            }
            val p = bp ?: return coarse
            if (p == spot) return coarse
            return DragSnap(p.cell, p.x / 100f, p.y / 100f, bplan.len / 100f, of, g.rad(m).toFloat(), p, ladders(bplan))
        }
        // MOVE-2: the legal ¼" point nearest the finger, in that cell or the cell under the finger (two routes planned, 16 points each)
        val allowance = budget ?: g.moveBudgetH()
        val under = tc.engine.sim.Pt(Math.round(fx), Math.round(fy), to.up).cell
        var bestPt: tc.engine.sim.Pt? = null; var bestLen = 0; var bestPd = Float.MAX_VALUE; var bestPlan: tc.engine.sim.GameState.Plan? = null
        for (c in listOf(to, under).distinct()) {
            if (c != to && c !in cells) continue
            val pl = if (c == m.pos) null else g.movePlanH(m, c, false, allowance) ?: continue
            for (p in g.board.clearanceFor(g.baseMm(m), g.heightMm(m)).lattice(c)) {
                val d = (p.x - fx) * (p.x - fx) + (p.y - fy) * (p.y - fy)
                if (d >= bestPd) continue
                val len = g.reachAt(m, p, allowance, pl) ?: continue
                bestPt = p; bestLen = len; bestPd = d; bestPlan = pl
            }
        }
        val p = bestPt ?: return coarse
        if (p == spot) return coarse
        return DragSnap(p.cell, p.x / 100f, p.y / 100f, bestLen / 100f, of, g.rad(m).toFloat(), p, ladders(g.legPlan(m, p, bestPlan)))
    }

    /**
     * APP-57: dragging [model] onto the table while a [Prompt.Deploy] is open: of the cells it is offered, the one whose best spot is nearest the finger at
     * ([x], [y]) inches, then the nearest ¼" point of that cell or of the cell under the finger that [Deployment.pointOk] accepts. There is no route, so
     * [DragSnap.inches] and [DragSnap.of] are 0. Answer the prompt with [deploy] at [DragSnap.to] and [DragSnap.at].
     */
    fun deploySnap(model: ModelState, x: Float, y: Float, up: Int = 0): DragSnap? {
        val zone = (prompt as? Prompt.Deploy)?.zoneOf(model)?.ifEmpty { null } ?: return null
        // MOVE-17: with a deck under the finger, the level showing (`up`) says which of the two is meant
        val cells = if (state.board.decks.isEmpty()) zone else zone.filterTo(HashSet()) { state.board.deckOver(it) == null || it.up == up }.ifEmpty { zone }
        val g = state; val fx = x * 100f; val fy = y * 100f
        fun d(p: tc.engine.sim.Pt) = (p.x - fx) * (p.x - fx) + (p.y - fy) * (p.y - fy)
        // SCENARIOS-23: a reinforcement goes only on the points that touch the edge
        if (model.awaiting) {
            val p = g.reinforcementSpots(model).values.flatten().minByOrNull { d(it) } ?: return null
            return DragSnap(p.cell, p.x / 100f, p.y / 100f, 0f, 0f, g.rad(model).toFloat(), p)
        }
        val to = cells.minWith(compareBy({ d(g.ptOf(model, it)) }, { it.y }, { it.x }))
        val spot = g.ptOf(model, to); val r = g.rad(model).toFloat()
        val under = tc.engine.sim.Pt(Math.round(fx), Math.round(fy), to.up).cell
        val p = setOf(to, under).filter { it in cells }.flatMap { g.board.clearanceFor(g.baseMm(model), g.heightMm(model)).lattice(it) }
            .sortedBy { d(it) }.firstOrNull { Deployment.pointOk(g, model, it) }
        if (p == null || p == spot) return DragSnap(to, spot.x / 100f, spot.y / 100f, 0f, 0f, r)
        return DragSnap(p.cell, p.x / 100f, p.y / 100f, 0f, 0f, r, p)
    }

    /** SIM-25: [deploySnap] for a gun battery: of [Prompt.Deploy.batteryAnchors], the one whose base would be centred nearest the finger. Answer with [deployBattery] at [DragSnap.to]. */
    fun batterySnap(x: Float, y: Float): DragSnap? {
        val at = (prompt as? Prompt.Deploy)?.batteryAnchors?.minWithOrNull(compareBy({ (it.x + 1 - x) * (it.x + 1 - x) + (it.y + 1 - y) * (it.y + 1 - y) }, { it.y }, { it.x })) ?: return null
        return DragSnap(at, at.x + 1f, at.y + 1f, 0f, 0f, tc.engine.sim.Geometry.radius(tc.engine.sim.BATTERY_MM).toFloat())
    }

    // ---------- MOVE-14: free movement (ranges, ghosts, the movement line) ----------
    private val fieldLock = Any()
    private val fieldCache = HashMap<Triple<tc.engine.sim.Pt, Int, tc.engine.sim.MoveMode>, tc.engine.sim.ReachField>()
    private var fieldKey: Any? = null

    /** End cells a range is limited to: Call of the Flesh keeps a Move to its cells, a Retreat to its own. A bound Dash has its own points (MOVE-10, reachField). */
    private fun rangeCells(g: GameState, m: ModelState, mode: tc.engine.sim.MoveMode, moves: Set<Pos>, retreats: Set<Pos>): Set<Pos>? = when (mode) {
        tc.engine.sim.MoveMode.MOVE -> if (m.lured != null && !g.act.movedOrCharged) moves else null
        tc.engine.sim.MoveMode.DASH -> null
        tc.engine.sim.MoveMode.RETREAT -> retreats
    }

    /** The [tc.engine.sim.ReachField] of the active model from `from` with `budget`, kept while the same prompt is open (a new ghost builds one more). */
    private fun field(g: GameState, m: ModelState, from: tc.engine.sim.Pt, budget: Int, mode: tc.engine.sim.MoveMode, cells: Set<Pos>?): tc.engine.sim.ReachField =
        synchronized(fieldLock) {
            val key = Triple(g.turn, m.id, identityHash(prompt))
            if (fieldKey != key) { fieldCache.clear(); fieldKey = key; (prompt as? Prompt.PickAction)?.reach?.fields?.let { fieldCache.putAll(it) } }
            fieldCache.getOrPut(Triple(from, budget, mode)) { g.reachField(m, from, budget, mode, cells) }
        }

    /** MOVE-14 M1: the ranges for [Prompt.PickAction.reach], from where the model stands. A Dash with the Move's budget and no rule narrowing it shares the Move's shape. */
    private fun reachView(g: GameState, m: ModelState, moves: Set<Pos>, dashes: Set<Pos>, retreats: Set<Pos>, blocked: Map<Pos, String>, dashBlocked: Map<Pos, String>): ReachView {
        val mb = g.moveBudgetH(); val db = g.dashBudgetH()
        val bound = dashes.isNotEmpty() && g.dashPrey(m).isNotEmpty()
        val own = bound || g.engaged(m)   // RULES-32: a model that may walk away from its enemies may not with a Dash
        val cache = HashMap<Triple<Int, Set<Pos>?, Boolean>, tc.engine.sim.ReachField>()
        fun f(budget: Int, mode: tc.engine.sim.MoveMode): tc.engine.sim.ReachField {
            val cells = rangeCells(g, m, mode, moves, retreats)
            return if (mode == tc.engine.sim.MoveMode.RETREAT) g.reachField(m, m.at, budget, mode, cells) else cache.getOrPut(Triple(budget, cells, own && mode == tc.engine.sim.MoveMode.DASH)) { g.reachField(m, m.at, budget, mode, cells) }
        }
        val move = if (moves.isEmpty()) emptyList() else f(mb, tc.engine.sim.MoveMode.MOVE).outlines()
        val dashField = if (dashes.isEmpty()) null else f(db, tc.engine.sim.MoveMode.DASH)
        val retreatBudget = maxOf(g.moveAllowanceH(m, g.act.standingUp), db)
        return ReachView(
            move = move, dash = if (dashField == null || bound) emptyList() else dashField.outlines(),
            retreat = if (retreats.isEmpty()) emptyList() else f(retreatBudget, tc.engine.sim.MoveMode.RETREAT).outlines(),
            moveBudget = mb, dashBudget = db, moveBlocked = blocked, dashBlocked = dashBlocked,
            dashPoints = if (bound && dashField != null) dashField.points().keys.sortedWith(compareBy({ it.y }, { it.x })) else emptyList()).also { v ->
            v.fields = buildMap {
                if (moves.isNotEmpty()) put(Triple(m.at, mb, tc.engine.sim.MoveMode.MOVE), f(mb, tc.engine.sim.MoveMode.MOVE))
                if (dashField != null) put(Triple(m.at, db, tc.engine.sim.MoveMode.DASH), dashField)
            }
        }
    }

    /** The hazards (Risky rolls, falls, mines) along `plan` from where the model stands, as short sentences. `later`: a further leg of a path ([minesOnRoute]). */
    private fun hazardNotes(g: GameState, m: ModelState, plan: tc.engine.sim.GameState.Plan, later: Boolean = false): List<String> = g.planHazards(m, plan).mapNotNull { (f, t) ->
        when {
            // MOVE-23: a model that levitates climbs and jumps with no roll
            g.levitates(m) && (cheb(f, t) > 1 || g.climbs(f, t, m)) && (g.climbsOver(f, t, m) || !g.falls(f, t, m)) && !g.dangerousTo(t, m) -> null
            !g.levitates(m) && g.climbsOver(f, t, m) -> Tr.t("prompt.climb_over_to_risky", "tX" to t.x, "tY" to t.y)
            !g.levitates(m) && (g.climbsAcross(f, t, m) || (cheb(f, t) == 1 && g.climbs(f, t, m))) -> Tr.t("prompt.climb_up_at_risky_roll", "v" to (g.riseOf(f, t, m)), "tX" to t.x, "tY" to t.y)
            !g.levitates(m) && cheb(f, t) > 1 -> Tr.t("prompt.jump_the_gap_to_risky", "tX" to t.x, "tY" to t.y)
            g.falls(f, t, m) -> Tr.t("prompt.fall_at_injury_roll", "v" to (g.fallOf(f, t, m)), "tX" to t.x, "tY" to t.y)
            g.dangerousTo(t, m) -> Tr.t("prompt.wire_at_risky_roll_injury", "tX" to t.x, "tY" to t.y)
            else -> null   // a mine, below
        }
    } + mineNotes(g, m, plan, later) + wallNote(g, m, plan)
    /** MOVE-30: why a way down a trench wall of 3" takes no Injury Roll (Rulebook p.19, p.20), once. */
    private fun wallNote(g: GameState, m: ModelState, plan: tc.engine.sim.GameState.Plan): List<String> =
        (listOf(m.pos) + plan.cells).zipWithNext().firstOrNull { (f, t) -> g.wallDown(f, t, m) }?.let { (f, t) -> listOf(Tr.t("prompt.trench_wall_no_injury_roll", "v" to g.fallOf(f, t, m))) }.orEmpty()
    private fun mineNotes(g: GameState, m: ModelState, plan: tc.engine.sim.GameState.Plan, later: Boolean = false, cells: List<Pos> = plan.cells): List<String> =
        g.mineRisks(m, cells, later).map { (at, live) -> Tr.t(if (live < 1) "prompt.marker_at" else "prompt.mine_at_injury_roll", "tX" to at.x, "tY" to at.y) }

    /**
     * MOVE-14 M2: measures a path through ghosts for the active model, one Move (or one Dash when `dash`), from where it stands: each requested point
     * (hundredths of an inch) is put on the legal point nearest it in the range of its leg (what is left after the legs before), and each leg is the
     * route from the end of the one before. Nothing moves; send [PathView.action] to commit it. Only valid while a PickAction prompt is open.
     */
    fun pathPreview(points: List<tc.engine.sim.Pt>, dash: Boolean = false): PathView? {
        val g = state; val m = g.active ?: return null
        val p = prompt as? Prompt.PickAction ?: return null
        if (points.isEmpty()) return null
        val mode = if (dash) tc.engine.sim.MoveMode.DASH else tc.engine.sim.MoveMode.MOVE
        val budget = if (dash) g.dashBudgetH() else g.moveBudgetH()
        val cells = rangeCells(g, m, mode, p.moveCells, p.retreatCells)
        val single = cells != null || (dash && g.dashPrey(m).isNotEmpty())   // a bound Dash or Call of the Flesh takes one ghost only
        val snapped = ArrayList<tc.engine.sim.Pt>(); val far = ArrayList<Boolean>(); val legs = ArrayList<Int>()
        val line = arrayListOf(m.at); val notes = ArrayList<String>(); val tests = ArrayList<TestView>()
        val crossed = ArrayList<Pair<Pos, Pos>>()
        if (dash && !g.act.dashed) notes += Tr.t("prompt.dash_risky_roll_first_if")
        synchronized(fieldLock) {
            val home = m.at
            try {
                var from = m.at; var left = budget
                for ((i, req) in points.withIndex()) {
                    val f = field(g, m, from, left, mode, if (i == points.size - 1) cells else null)
                    val at = f.nearest(req) ?: break
                    if (single && points.size > 1) break
                    val cost = f.costAt(at) ?: break
                    snapped += at; far += req.distTo(at) > 0.5; legs += cost
                    m.at = from
                    val plan = if (at.cell == m.pos) null else g.legPlan(m, at, g.movePlanH(m, at.cell, budget = left + ROUTE_MARGIN))
                    line += g.legLine(m, at, plan).drop(1)
                    if (plan != null) {
                        tests += g.routeTests(m, plan, dash && i == 0, options(acting).blackHeartNext && i == 0, options(acting).silverNext && i == 0).map { (l, c) -> TestView(tc.engine.sim.RollText.title(l), c, g.explainTest(m, l)) }
                        notes += hazardNotes(g, m, plan, later = i > 0)
                        if (!g.isFlying(m)) (listOf(m.pos) + plan.cells).zipWithNext().filterTo(crossed) { (f, t) -> cheb(f, t) > 1 && !g.climbsOver(f, t, m) }
                    }
                    left -= cost; from = at
                }
            } finally { m.at = home }
        }
        val total = legs.sum()
        val action: Action? = if (snapped.size != points.size) null else snapped.last().let { end ->
            if (dash) Action.Dash(end.cell, end, snapped.dropLast(1)) else Action.Move(end.cell, end, snapped.dropLast(1))
        }
        return PathView(snapped, far, line, legs, total, budget, notes.distinct(), tests, dash, action, chain = !single, hops = crossed.map { (f, t) -> Hop(f, t, g.jumpsOver(f, t, m)) })
    }

    /**
     * MOVE-14 M2: the range left round the last ghost of a path (what remains of the budget after [pathPreview]'s legs), as closed loops in hundredths
     * (fill even-odd); empty when nothing is left. Only valid while a PickAction prompt is open.
     */
    fun remainingField(points: List<tc.engine.sim.Pt>, dash: Boolean = false): List<List<tc.engine.sim.Pt>> {
        val pv = pathPreview(points, dash) ?: return emptyList()
        if (pv.action == null || pv.left <= 0 || !pv.chain) return emptyList()
        val g = state; val m = g.active ?: return emptyList()
        val mode = if (dash) tc.engine.sim.MoveMode.DASH else tc.engine.sim.MoveMode.MOVE
        return field(g, m, pv.points.last(), pv.left, mode, null).outlines()
    }

    /** The Risky Success Rolls a Move, Dash or Retreat to `to` would need, with their chances. Only valid while a PickAction prompt is open. */
    fun routeTests(to: Pos, retreat: Boolean = false, dash: Boolean = false): List<TestView> {
        val g = state; val m = g.active ?: return emptyList()
        val plan = g.movePlanH(m, to, retreat, if (retreat) null else if (dash) g.dashBudgetH() else g.moveBudgetH()) ?: return emptyList()
        return g.routeTests(m, plan, dash, options(acting).blackHeartNext, options(acting).silverNext).map { (l, c) -> TestView(tc.engine.sim.RollText.title(l), c, g.explainTest(m, l)) }
    }

    fun routeNotes(to: Pos, retreat: Boolean = false, dash: Boolean = false): List<String> {
        val g = state; val m = g.active ?: return emptyList()
        val plan = g.movePlanH(m, to, retreat, if (retreat) null else if (dash) g.dashBudgetH() else g.moveBudgetH()) ?: return emptyList()
        val dashNote = (if (dash && !g.act.dashed) listOf(Tr.t("prompt.dash_risky_roll_first_if")) else emptyList()) +
            (if (retreat) listOf(Tr.t("prompt.adjacent_enemies_strike_first")) else emptyList())
        return dashNote + hazardNotes(g, m, plan)
    }

    fun glyph(m: ModelState, side: Int = humanSide) = Render.glyph(m, side)
    /** Why the game ended, in the language being read, told to [side] (null: to both). */
    private fun why(side: Int?): String {
        val c = conceded?.takeIf { endedByConceding } ?: return state.endReason
        return when {
            c.gone -> Tr.t("net.was_away")
            c.left -> Tr.t("net.gave_up")
            c.side == side -> Tr.t("prompt.you_conceded")
            else -> Tr.t("prompt.warband_conceded", "warband" to warbands[c.side].name)
        }
    }
    /** [why] after the line that names the winner: a concession is a sentence of its own, any other reason stands in brackets. */
    private fun because(side: Int?): String = why(side).let { w -> if (endedByConceding && conceded?.let { !it.gone && !it.left } == true) w else "($w)" }
    /** How the game ended, told to [side]. */
    fun summary(side: Int = humanSide): String = reading(side) {
        val me = side; val them = 1 - side; val person = them in seats   // APP-105: the opponent is a person, not the AI
        val head = when (state.winner) { me -> Tr.t("prompt.you_win"); them -> Tr.t(if (person) "prompt.your_opponent_wins" else "prompt.the_ai_wins"); else -> Tr.t("prompt.draw") }
        val vp = "\n" + Tr.t(if (scenario.valueWins) { if (person) "prompt.value_you_opponent" else "prompt.value_you_ai" } else { if (person) "prompt.victory_points_you_opponent" else "prompt.victory_points_you_ai" }, "v" to state.vp[me], "v2" to state.vp[them])
        "$head ${Tr.read(because(me))}$vp" + deedLines(listOf(me to Tr.t("prompt.your"), them to Tr.t(if (person) "prompt.your_opponent_s" else "prompt.ai_name")))
    }
    /** A line for each side of [who] (with the name it goes by) that completed deeds. */
    private fun deedLines(who: List<Pair<Int, String>>): String = who.filter { state.deeds[it.first].isNotEmpty() }
        .joinToString("") { "\n" + Tr.t("prompt.deeds", "second" to it.second, "v" to state.deeds[it.first].keys.joinToString { d -> Tr.t("scenario.brief.deed", "name" to Names.shown(d), "vp" to tc.engine.sim.ScenarioBrief.vpOf(scenario, d)) }) }
    /** APP-161: how the game ended, for two people at one screen: each side by its warband's name. */
    fun sharedSummary(): String = reading(humanSide) {
        val a = humanSide; val b = 1 - humanSide
        val head = state.winner?.takeIf { it in 0..1 }?.let { Tr.t("prompt.warband_wins", "warband" to warbands[it].name) } ?: Tr.t("prompt.draw")
        val vp = Tr.t(if (scenario.valueWins) "prompt.value_named" else "prompt.victory_points_named", "a" to warbands[a].name, "v" to state.vp[a], "b" to warbands[b].name, "v2" to state.vp[b])
        "$head ${Tr.read(because(null))}\n$vp" + deedLines(listOf(a, b).map { it to warbands[it].name })
    }

    // ---------- animation ----------
    /**
     * APP-73: waits for the dice of every Success Roll of an ACTION that no animation has taken, so neither the next action, the next choice nor the
     * end of the Activation shows its result before it lands. Rolls made after the last of them are left for the next animation.
     */
    private fun awaitLooseDice(rolls: List<RollEvent> = synchronized(rollLog) { rollLog.filter { it.id > rollMark }.toList() }) {
        val last = rolls.lastOrNull { it.success } ?: return
        rollMark = maxOf(rollMark, last.id)
        val l = diceListener
        if (l == null && watchers.isEmpty()) return
        val ms = if (!diceAnimation) 0 else FxTiming.sequence(listOf(span(last)), pace).lastOrNull()?.steps?.last()?.land ?: 0
        if (unseen || ms <= 0) return
        lookFirst(pair(last.actorId, last.targetId))
        showDice(rolledView ?: snapshot(), ms)
    }
    private fun span(r: RollEvent) = RollSpan(r.id, r.steps.map { it.dice.size }, rolledSteps[r.id] ?: 0, injuries(r.steps))
    private fun injuries(steps: List<tc.engine.sim.DiceStep>): Set<Int> = steps.indices.filterTo(HashSet()) { steps[it].injury }
    /** APP-288: the model that takes the Injury Roll with which the dice still to be shown of [rolls] begin; null when they begin with another. */
    private fun injuredFirst(rolls: List<RollEvent>): Int? {
        val r = rolls.firstOrNull { it.steps.size > (rolledSteps[it.id] ?: 0) } ?: return null
        return if (r.steps[rolledSteps[r.id] ?: 0].injury) r.targetId ?: r.actorId else null
    }

    /** APP-209: the roll of an attack is finished: what was shown of it keeps its place under the final id. */
    private fun finished(e: RollEvent) {
        soFar = emptyList()
        state.finished?.takeIf { it.id == e.id && it.rolled > 0 }?.let { rolledSteps[e.id] = it.rolled }
    }

    /**
     * APP-209: a question inside an attack waits until every die rolled for that attack has landed: its hit, then its injury, with the table as it stood
     * before they had any effect. What is shown here does not roll again with the attack's own animation.
     * APP-288: the camera goes to the model that takes the injury between the two.
     */
    private fun awaitAttackDice() {
        if (unseen || !state.attacking) return
        state.rollsSoFar.forEach { it.shown = it.stages.size }
        if (diceListener == null && watchers.isEmpty()) return
        val loose = synchronized(rollLog) { rollLog.filter { it.id > rollMark }.toList() }
        val open = state.rollsSoFar.filter { it.stages.size > it.rolled }
        if (loose.isEmpty() && open.isEmpty()) return
        fun span(r: tc.engine.sim.RollSoFar, to: Int = r.stages.size) = r.stages.take(to).map { it.step }.let { st -> RollSpan(0, st.map { it.dice.size }, r.rolled, injuries(st)) }
        fun landed(spans: List<RollSpan>) = if (!diceAnimation) 0 else FxTiming.sequence(spans, pace).lastOrNull()?.steps?.last()?.land ?: 0
        val before = injuryView?.takeIf { (r, _) -> r in open }?.second
        fun table() = if (before == null) snapshot() else Views(before.own.copy(rolls = rollsFor(humanSide)), if (two) before.other.copy(rolls = rollsFor(1 - humanSide)) else before.other, before.board, before.deeds)
        val last = open.lastOrNull()
        val injury = last?.let { r -> (r.rolled until r.stages.size).firstOrNull { r.stages[it].step.injury } }
        var spans = loose.map { span(it) } + open.dropLast(1).map { span(it) }
        loose.lastOrNull()?.let { rollMark = it.id }
        open.dropLast(1).forEach { it.rolled = it.stages.size }
        // the hit first, on its own: the camera leaves for the injured model in the pause that shows its result
        if (leading && last != null && injury != null && (spans.isNotEmpty() || injury > last.rolled)) {
            val ms = landed(spans + span(last, injury))
            if (ms > 0) {
                lookFirst(pair(last.actor.id, last.target.id))
                last.shown = injury
                showDice(table(), ms + ((FxTiming.RESULT_HOLD_MS * pace).toInt() - leadMs).coerceAtLeast(0))
                last.shown = last.stages.size; last.rolled = injury
                spans = emptyList()
            }
        }
        val ms = landed(spans + listOfNotNull(last?.let { span(it) }))
        val look = if (last == null) loose.last().let { pair(it.actorId, it.targetId) } else if (injury == last.rolled) RollLook(null, last.target.id) else pair(last.actor.id, last.target.id)
        last?.let { it.rolled = it.stages.size }
        if (ms <= 0) return
        lookFirst(look)
        showDice(table(), ms)
    }

    /**
     * APP-253: how long what comes next waits for the camera: [leadMs] when it is about other models than the last, or, with [dice], when they open
     * an action (you may have looked round the table while you chose it); else 0. A move without dice does not wait: the camera walks along with its unit.
     * APP-288: [dice] also for an action on a target with none.
     */
    private fun lead(at: RollLook, dice: Boolean): Int {
        val anew = at != lookedAt || dice && newAction
        lookedAt = at
        newAction = false
        return if (anew && leading) leadMs else 0
    }
    /** APP-253: the camera goes first ([leadMs]) and somebody may see it. */
    private val leading: Boolean get() = leadMs > 0 && !unseen && pace > 0
    /** What a roll or an action of [actor] on [target] is about. */
    private fun pair(actor: Int?, target: Int?) = RollLook(actor, target?.takeIf { it >= 0 && it != actor })

    /**
     * APP-253: sends the camera to a roll that no animation shows, and waits until it is there or a tap ([skipDice]) ends the wait. APP-288: always told, as a question
     * may have left the camera moving; the screen ends the wait once the camera stands still, at once when it does already.
     */
    private fun lookFirst(look: RollLook) {
        if (look.actor == null && look.target == null) return
        lead(look, dice = true)
        val l = lookListener
        if (!leading || l == null && watchers.isEmpty()) return
        settle()
        awaitScreen(l, FxTiming.STAND_MS) { l?.invoke(look); watchers.forEach { it.look(look) } }
    }

    /** Shows [vs] while the dice of its last rolls come down, for [ms] or until they are skipped. */
    private fun showDice(vs: Views, ms: Int) {
        settle()
        val l = diceListener
        views = vs; val v = vs.own
        awaitScreen(l, ms) { l?.invoke(v); watchers.forEach { it.dice() } }
    }
    /** Tells the screens with [tell] and waits [ms], or until they are done ([skipDice]). [local]: this device's own listener. */
    private fun awaitScreen(local: Any?, ms: Int, tell: () -> Unit) {
        val wait = waitFor(0, local)
        diceWait = wait
        tell()
        val w0 = nanoTime()
        try { wait.latch.await(ms.toLong()) } catch (_: InterruptedException) { throw Stop() } finally { diceWait = null; timing?.let { it.waits += msSince(w0) } }
        if (stopped) throw Stop()
    }

    private fun onMotion(m: tc.engine.sim.Motion) {
        if (stopped) throw Stop()
        settle()
        if (!replaying) holdWhilePaused()   // APP-140: the opponent's next action waits for the pause screen
        injuryView = null   // APP-209: the table has moved on
        // APP-51: the rolls made since the last animation are this one's dice (taken here even when nothing plays, so they never go with a later one)
        val taken = synchronized(rollLog) { rollLog.filter { it.id > rollMark }.toList() }
        val g = state
        val actorSide = g.model(m.actor).side
        val byAi = actorSide != humanSide
        // SIM-16: the opponent's model acting while one of yours is active is a reaction a rule allows (a SKIRMISHER evade, a free strike...),
        // not the opponent's turn: the prompt stays yours and the text names the rule
        fun reactionFor(side: Int) = actorSide != side && g.active?.side == side && m !is tc.engine.sim.Motion.Activate
        val reaction = reactionFor(humanSide)
        fun nm(id: Int) = Names.model(g.model(id).def)
        // what it did, without its name: the unit's own history shows only this
        fun strikeResult(s: tc.engine.sim.Motion.Strike) = if (s.result == "MINE") Tr.t("prompt.left_as_a_mine") else tc.engine.sim.RollText.word(s.result)   // APP-70
        // APP-183: the parts of one move are one entry, made when the move is over, with all its inches and rolls
        val part = m is tc.engine.sim.Motion.Travel && m.part
        // APP-212: the AI waits a beat before each of its actions: once for a move in parts, and not for a reaction to yours
        val beat = actorSide !in seats && !reaction && m !is tc.engine.sim.Motion.Activate && partInches == 0f
        var walked = 0
        if (m is tc.engine.sim.Motion.Travel) {
            val inches = if (m.pts.size > 1) FxPose.travelInches(m) else (m.path.size - 1).toFloat()
            val all = partInches + (if (m.back) -inches else inches)
            walked = Math.round(all); partInches = if (part) all else 0f
        } else if (m is tc.engine.sim.Motion.Activate) partInches = 0f
        val deed = when (m) {
            is tc.engine.sim.Motion.Activate -> Tr.t("prompt.deed_activates")
            is tc.engine.sim.Motion.Travel -> when (m.kind) { "charge" -> Tr.t("prompt.deed_charges", "n" to walked); "dash" -> Tr.t("prompt.deed_dashes", "n" to walked); "retreat" -> Tr.t("prompt.deed_retreats", "n" to walked); "evade" -> Tr.t("prompt.deed_evades", "n" to walked); else -> Tr.t("prompt.deed_moves", "n" to walked) }
            is tc.engine.sim.Motion.Strike -> if (m.fx.burstOnly) Tr.t("prompt.mine_goes_off", "weapon" to m.weapon) else if (m.atPoint) Tr.t("prompt.shoots_at_a_point", "weapon" to m.weapon, "result" to strikeResult(m)) else Tr.t("prompt.with", "v" to Tr.t(if (m.ranged) "log.attacks.verb_shoots" else "log.attacks.verb_strikes"), "v2" to nm(m.target), "weapon" to m.weapon, "result" to strikeResult(m))
            is tc.engine.sim.Motion.Special -> m.label
        }
        val plain = nm(m.actor) + (if (m is tc.engine.sim.Motion.Special) ": " else " ") + deed
        fun textFor(side: Int) = if (!reactionFor(side)) plain else Tr.t("prompt.reaction", "v" to (g.motionCause?.text ?: Tr.t("prompt.a_rule")), "plain" to plain)
        val text = textFor(humanSide)
        if (m is tc.engine.sim.Motion.Activate) activationNo++
        else if (!part) historyLog.add(HistoryEntry(g.turn, m.actor, deed.ifEmpty { text }, activationNo, reaction = g.active?.id != m.actor && g.pairWaiting?.id != m.actor,
            rollIds = historyRolls(), markers = historyMarkers()).let { logged(it, m, walked) })
        // APP-73: a move or ACTION takes its own Success Roll and plays once it has landed; before anything else such a roll lands on its own
        val test = taken.lastOrNull { it.success }
        // (APP-183: a move that ended where it took the roll has nothing left to play: its dice land on their own too)
        // (APP-261: a part that only climbs has its height to play)
        val way = (m as? tc.engine.sim.Motion.Travel)?.let { t -> g.model(t.actor).let { FxPose.way(g.board, t, g.baseMm(it), g.heightMm(it), g.isFlying(it)) } }
        val still = way?.total == 0f
        val tested = test != null && test.actorId == m.actor && !still && (m is tc.engine.sim.Motion.Travel || m is tc.engine.sim.Motion.Special)
        if (beat) aiBeat(m.actor)
        if (test != null && !tested) awaitLooseDice(taken)
        val rolls = if (test == null || tested) taken else taken.filter { it.id > test.id }
        taken.lastOrNull()?.let { rollMark = it.id }
        // APP-253: an Activation is the camera's own time: nothing rolls or acts while it plays
        val target = when (m) { is tc.engine.sim.Motion.Strike -> m.target; is tc.engine.sim.Motion.Special -> m.target; is tc.engine.sim.Motion.Travel -> m.target; else -> null }
        val dice = m !is tc.engine.sim.Motion.Activate && diceAnimation && rolls.isNotEmpty()
        // APP-288: whatever is done to a target waits for the camera, with dice or not; dice that begin with an injury, for the camera on the model that takes it
        val about = pair(m.actor, target)
        val hurt = if (dice && (m as? tc.engine.sim.Motion.Travel)?.kind !in CameraDirector.FOLLOWED) injuredFirst(rolls)?.takeIf { it != m.actor || about.target != null } else null
        val lead = lead(if (hurt != null) RollLook(null, hurt) else about, dice || m is tc.engine.sim.Motion.Strike || about.target != null).takeIf { m !is tc.engine.sim.Motion.Activate } ?: 0
        lookedAt = about
        if (m is tc.engine.sim.Motion.Activate) newAction = true
        if (unseen) return
        timing?.let { if (it.toFirstMotion < 0) it.toFirstMotion = msSince(answeredAt) }
        val l = fxListener
        if (l == null && watchers.isEmpty()) return
        // The opponent's actions are held longer so each one can be followed; APP-161: the opponent of whoever is the only one looking.
        val theirs = if (l == null) watchers.singleOrNull()?.let { it.seat != actorSide } ?: byAi else byAi
        val base = when (m) {
            is tc.engine.sim.Motion.Activate -> if (theirs) 1800 else 0
            // APP-39 L2: your own moves at walking pace; the screen cuts the game's wait short and plays it out while the next choice is built.
            // APP-45: by the distance walked, not the number of path points, so one long straight run is not over in a blink (about 1.1 s for 6")
            is tc.engine.sim.Motion.Travel -> travelBase(m, theirs, way!!)
            is tc.engine.sim.Motion.Strike -> if (theirs) 2400 else if (m.ranged) 1100 else 950
            is tc.engine.sim.Motion.Special -> if (theirs) 1900 else 900
        }
        val own = (base * 1.1 * 1.25 * pace).toInt()
        // APP-93, APP-130: every action follows its dice, which roll one test at a time, each step for as long as it has dice
        val shown = if (m is tc.engine.sim.Motion.Activate) emptyList() else rolls
        val beats = if (!diceAnimation) emptyList() else FxTiming.sequence(shown.map { span(it) }, pace, lead, if (leading) leadMs else 0)
        val diceMs = beats.lastOrNull()?.let { it.end - lead } ?: 0
        if (diceMs + own <= 0) return
        val ms = lead + diceMs + own
        // the prompt of a seat that was asked stays open while its own model acts, or a reaction to it; before anything else the seat watches
        val asked = open.seat ?: humanSide
        if (actorSide != asked && !reactionFor(asked) && prompt !== Prompt.Watching) prompt = Prompt.Watching
        val vs = snapshot(); views = vs; val v = vs.own
        val id = ++fxId
        // APP-42: the shooter's kick and muzzle flash wait for the moment its first shot is launched
        val timed = if (m is tc.engine.sim.Motion.Strike && m.fx.kind.ranged)
            m.copy(fx = m.fx.copy(launchAt = Projectiles.launchAt(m, v, state.board, own, id))) else m
        val told = Fx(id, timed, ms, byAi, text, reaction, shown.map { it.id }, diceMs, startAt = (lead + diceMs).toFloat() / ms, beats = beats, leadMs = lead)
        val fx = if (two) told.told(langOf(humanSide)) else told
        // a latch rather than a sleep so the UI can cut the wait short (skipFx); set before the listener so a skip from it is not lost
        val wait = waitFor(fx.id, l)
        fxWait = wait
        l?.invoke(fx, prompt, v)
        for (w in watchers) w.fx(if (w.seat == humanSide) fx else told.copy(byAi = actorSide != w.seat, reaction = reactionFor(w.seat), text = textFor(w.seat)).told(langOf(w.seat)))
        val w0 = nanoTime()
        try { wait.await(wait.latch, w0 + ms * 1_000_000L) } catch (e: InterruptedException) { throw Stop() } finally {
            if (!wait.over.isOpen) held = wait to w0 + ms * 1_000_000L   // before fxWait goes, so a skip always finds one of the two
            fxWait = null; timing?.let { it.waits += msSince(w0) }
        }
        if (stopped) throw Stop()
    }

    /** The engine reports why an Activation ended: log it, show it and hold the next Activation for [endPauseMs]. */
    private fun onActivationEnd(e: tc.engine.sim.ActivationEnd) {
        if (stopped) throw Stop()
        settle()
        val m = state.model(e.modelId)
        val mine = m.side == humanSide
        // CHOSEN: the engine knows a side's player ended it; this session knows which side is the human's and which the AI's
        // (APP-105: with two people the sentence goes to both, so it names neither)
        val text = e.message(Names.model(m.def), byHuman = if (seats.size > 1) null else mine)
        log.add(Tr.t("prompt.activation_ends", "text" to text))
        historyLog.add(HistoryEntry(e.turn, m.id, Tr.t("prompt.activation_ends", "text" to text), activationNo, rollIds = historyRolls(), markers = historyMarkers(), kind = LogKind.END))
        if (unseen) return
        awaitLooseDice()   // APP-73: a Dash that fails says so once its dice have landed
        val l = endListener
        if (l == null && watchers.isEmpty()) return
        val ms = endPauseMs.coerceAtLeast(0)
        val told = EndNote(++fxId, e, Names.model(m.def), mine, text, ms)
        val note = if (two) told.told(langOf(humanSide)) else told
        val wait = waitFor(note.id, l)
        // while the game waits nothing can be answered: the old ACTION buttons give way to the watching panel
        if (ms > 0) { pauseWait = wait; prompt = Prompt.Watching }
        val vs = snapshot(); views = vs; val v = vs.own
        l?.invoke(note, prompt, v)
        for (w in watchers) w.ended(if (w.seat == humanSide) note else told.copy(mine = m.side == w.seat).told(langOf(w.seat)))
        if (ms <= 0) return
        sit(wait, ms)
    }

    /** APP-212: holds the AI's next action for [aiBeatMs]; a pause holds it and a tap ([skipPause]) skips it. */
    private fun aiBeat(actor: Int) {
        val ms = aiBeatMs
        if (unseen || pace <= 0 || ms <= 0 || (fxListener == null && watchers.isEmpty())) return
        val wait = Wait(0, emptySet())
        pauseWait = wait
        onAiBeat?.invoke(actor)
        sit(wait, ms)
    }

    /** Waits out [wait], the current [pauseWait], for [ms] unless it is cut. */
    private fun sit(wait: Wait, ms: Int) {
        try {
            // APP-140: in short slices, so the wait does not run down while the pause screen is open
            var left = ms.toLong()
            while (left > 0 && !wait.latch.isOpen) {
                holdWhilePaused()
                val slice = minOf(left, 50L)
                if (wait.latch.await(slice)) break
                left -= slice
            }
        } catch (_: InterruptedException) { throw Stop() } finally { pauseWait = null }
        if (stopped) throw Stop()
        holdWhilePaused()   // a tap that skipped the wait under the pause screen: what comes next still waits for it
    }

    /**
     * SIM-11: for each enemy of [modelId] on the table, whether it sees [modelId] standing on [at] (where it stands when null; a destination being
     * planned otherwise) and whether that spot is in cover from it (Rulebook p.19, p.21). The COVER Keyword (p.25; Fortify, Dug In p.41) counts only
     * where the model stands now: moving away ends Fortify and Dug In. Call it while the game thread waits at a prompt (as [routeFor]).
     */
    fun coverFrom(modelId: Int, at: Pos? = null): List<CoverMark> {
        val g = state; val m = g.model(modelId)
        val tPos = at ?: m.pos
        val kw = tPos == m.pos && g.coverKeyword(m)
        return g.enemiesOf(m).filter { it.alive && it.pos.x >= 0 }.map { e ->
            val sees = g.seesAt(e, e.pos, m, tPos)
            CoverMark(e.id, sees, sees && (kw || g.inCover(e, m, e.pos, tPos)), kw)
        }
    }

    /** SIM-11: every enemy of [attackerId] that it can see, keyed by id, and whether that enemy is in cover from it (same test as [coverFrom]). */
    fun coverAgainst(attackerId: Int): Map<Int, CoverMark> = coverAgainst(state, state.model(attackerId))

    private fun coverAgainst(g: GameState, a: ModelState): Map<Int, CoverMark> =
        g.enemiesOf(a).filter { it.alive && it.pos.x >= 0 && g.sees(a, it) }.associate { t ->
            val kw = g.coverKeyword(t)
            t.id to CoverMark(a.id, true, kw || g.inCover(a, t), kw)
        }

    // ---------- point-targeted ACTIONs (SIM-10; the app's tap-a-point mode, APP-6, and Eye view, APP-13) ----------

    /** APP-193: the ACTIONs legal at one PickAction prompt, so that dragging an aim does not work them out again for each cell. */
    @Volatile private var legalKept: Pair<Prompt.PickAction, List<Action>>? = null
    private fun legalNow(g: GameState): List<Action> {
        val p = prompt as? Prompt.PickAction ?: return g.legalActions(points = true)
        legalKept?.let { (of, list) -> if (of === p) return list }
        return g.legalActions(points = true).also { legalKept = p to it }
    }

    /** The active model's ACTIONs that can target a point now (empty unless a PickAction prompt for your model is open). */
    fun pointWeapons(): List<PointAction> {
        val p = prompt as? Prompt.PickAction ?: return emptyList()
        val g = state; val m = g.active ?: return emptyList()
        if (m.id != p.active.id) return emptyList()
        val legal = legalNow(g)
        val shots = legal.filterIsInstance<Action.Shoot>().filter { it.mode == "" }.map { it.weaponId }.distinct().mapNotNull { wid ->
            val w = g.data.weaponsOf(m.def).firstOrNull { it.id == wid } ?: g.data.weapon(wid)
            if (g.pointBlast(w)) PointAction(w.id, Names.shown(w.name), false, w.range) else null
        }
        val rend = if (g.act.command == null && g.canRend(m)) listOf(PointAction("rend-the-world", Tr.t("prompt.rend_the_world"), true, 12, minOf(g.friendlySin(m), 6))) else emptyList()
        // RULES-15: Burning Inferno at a point (Court p.11, Rulebook p.24), whenever the spell can be cast now; no enemy needs to be in sight
        val inferno = g.infernoPointCosts(m).takeIf { it.isNotEmpty() && g.act.command == null }?.let { costs ->
            val w = g.data.weapon(INFERNO_ATTACK)
            listOf(PointAction("burning-inferno", Names.shown(w.name), false, w.range, costs.max()))
        } ?: emptyList()
        return shots + rend + inferno
    }

    /** What aiming [id] (a [PointAction.id]) at the cell [at] would do; [sin] is the Sin Markers to remove for Rend the World, or to pay for Burning Inferno. Call it at a PickAction prompt. */
    fun previewPoint(id: String, at: Pos, sin: Int = 1): PointPreview {
        val g = state; val m = g.active ?: return PointPreview(false, Tr.t("prompt.no_model_is_acting"))
        if (id == "rend-the-world") {
            g.rendReason(m, at)?.let { return PointPreview(false, it) }
            val touched = g.lineTouches(m, at).size
            val n = sin.coerceIn(1, minOf(g.friendlySin(m), touched, 6).coerceAtLeast(1))
            if (!g.canRendAt(m, at, n)) return PointPreview(false, Tr.t("prompt.no_sin_marker_to_remove"))
            val a = g.rendAction(m, at, n)
            return PointPreview(true, null, area = g.castArea(m, a)?.let { areaView(g, m, null, it, cast = a) }, action = a)
        }
        if (id == "burning-inferno") {
            // RULES-15: the nearest payable cost to [sin] (the Sin Markers paid, 1 to 3: the blast's inches); no model is the target
            g.infernoReason(m, at)?.let { return PointPreview(false, it) }
            val costs = g.infernoPointCosts(m)
            val cost = costs.minByOrNull { kotlin.math.abs(it - sin) } ?: return PointPreview(false, Tr.t("prompt.no_sin_marker_to_remove"))
            val a = infernoAction(at, cost)
            val w = g.data.weapon(INFERNO_ATTACK)
            val long = w.range != null && g.toPoint(m, at) * 2 > w.range
            val hit = g.cache.get(g.pointContext(m, w, at)).second.pHit.toDouble()
            return PointPreview(true, null, long, hit, g.castArea(m, a)?.let { areaView(g, m, w, it, cost, a) }, a, g.toPoint(m, at))
        }
        val w = g.data.weaponsOf(m.def).firstOrNull { it.id == id } ?: return PointPreview(false, Tr.t("prompt.the_model_has_no_such"))
        val reason = when {
            !g.pointBlast(w) -> Tr.t("prompt.cannot_target_a_point", "weapon" to Names.show(NameKind.WEAPON, w.id, w.name))
            legalNow(g).none { it is Action.Shoot && it.weaponId == w.id && it.mode == "" } -> Tr.t("prompt.cannot_shoot_now", "weapon" to Names.show(NameKind.WEAPON, w.id, w.name))
            !g.board.inBounds(at) -> Tr.t("prompt.off_the_table")
            g.board.at(at) == tc.engine.sim.Terrain.WALL -> Tr.t("prompt.a_wall")
            g.baseAt(tc.engine.sim.Pt.centreOf(at)) != null -> Tr.t("prompt.a_model_stands_there_target")
            w.range != null && g.toPoint(m, at) > w.range + Geometry.EPS -> Tr.t("prompt.out_of_range", "range" to w.range)
            !g.seesPoint(m, at) -> Tr.t("prompt.no_line_of_sight")
            else -> null
        }
        if (reason != null || !g.canShootPoint(m, w, at) { legalNow(g) }) return PointPreview(false, reason ?: Tr.t("prompt.cannot_shoot_there"))
        val long = w.range != null && g.toPoint(m, at) * 2 > w.range
        val hit = g.cache.get(g.pointContext(m, w, at)).second.pHit.toDouble()
        return PointPreview(true, null, long, hit, areaView(g, m, w, g.pointArea(m, w, at)), Action.Shoot(-1, w.id, at = at), g.toPoint(m, at))
    }

    /**
     * APP-182: every legal way to aim the point ACTIONs [ids] ([PointAction.id]) at [at]: one per weapon, and one per number of Sin Markers for those
     * paid with them. With none, the reason of the first that has one.
     */
    fun pointWays(ids: List<String>, at: Pos): PointAims {
        val aims = pointWeapons().filter { it.id in ids }.flatMap { a ->
            (if (a.maxSin > 0) 1..a.maxSin else 0..0).map { sin -> PointWay(a.id, a.name, sin, previewPoint(a.id, at, sin)) }
        }
        // a number of markers that cannot be paid is previewed as the nearest that can: each ACTION once
        val ways = aims.filter { it.preview.legal && it.preview.action != null }.distinctBy { it.preview.action }
            .map { w -> (w.preview.action as? Action.Cast)?.cost?.takeIf { it > 0 }?.let { w.copy(sin = it) } ?: w }
        return PointAims(ways, if (ways.isEmpty()) aims.firstNotNullOfOrNull { it.preview.reason } else null)
    }

    /** Takes [id] at [at] when [previewPoint] finds it legal (the same action the map would send); false otherwise. */
    fun shootPoint(id: String, at: Pos, sin: Int = 1, seat: Int = humanSide): Boolean {
        val a = previewPoint(id, at, sin).action ?: return false
        act(a, seat); return true
    }

    /** What `m` could do from where it stands. Only valid while a PickModel prompt is open (the game thread is paused). */
    fun preview(m: ModelState): Preview {
        val g = state
        val enemies = g.enemiesOf(m)
        val engaged = enemies.any { g.near(it, m) }
        val allowance = g.moveAllowanceH(m, g.standsUp(m))
        val moves = g.moveCellsH(m, allowance)
        val dash = if (engaged) g.dashCells(m, allowance) else g.dashCells(m, allowance, moves)
        val shoot = LinkedHashMap<Int, MutableList<String>>()
        if (!engaged) for (w in g.rangedWeapons(m) + g.batteriesInReach(m)) for (e in enemies) {
            val d = g.shotGap(m, w, e)
            if (w.range != null && d <= w.range + Geometry.EPS && g.shotSees(m, w, e)) shoot.getOrPut(e.id) { mutableListOf() } += "${Names.shown(w.name)} ${g.inch(d)}\""
        }
        val charge = if (engaged) emptySet() else enemies.filter { g.sees(m, it) && g.within(m, it, 12) && (g.chargePlan(m, it) != null || g.chargePlan(m, it, rough = true) != null || g.onlyFallsShort(m, it)) }.map { it.id }.toSet()
        val melee = if (engaged) enemies.filter { g.near(it, m) }.map { it.id }.toSet() else emptySet()
        val reach = if (moves.isEmpty()) emptyList() else g.reachField(m, m.at, allowance, tc.engine.sim.MoveMode.MOVE, if (m.lured != null) moves else null).outlines()
        return Preview(m.id, moves, dash, shoot, charge, melee, engaged, reach)
    }

    override fun <R> query(ask: Ask<R>, done: (R) -> Unit) = done(ask.read(reply(ask.query)))

    /** APP-106: the answer to [q], as the functions above give it to the seat the open prompt asks, in the language of [seat]. Call it while that prompt is open. */
    fun reply(q: Query, seat: Int = humanSide): Reply = reading(seat) {
        fun cells(retreat: Boolean, dash: Boolean): Set<Pos> = (prompt as? Prompt.PickAction)?.let { if (retreat) it.retreatCells else if (dash) it.dashCells else it.moveCells }.orEmpty()
        fun model(id: Int) = state.models.firstOrNull { it.id == id }
        when (q) {
            is Query.DragTo -> Reply.Snap(dragTo(q.x, q.y, cells(q.retreat, q.dash), q.retreat, q.dash, q.fine))
            is Query.DeploySnap -> Reply.Snap(model(q.model)?.let { deploySnap(it, q.x, q.y, q.up) })
            is Query.BatterySnap -> Reply.Snap(batterySnap(q.x, q.y))
            is Query.Route -> routeFor(q.to, q.retreat, q.dash).let { r ->
                Reply.Route(r?.first, r?.second ?: 0, if (r == null) emptyList() else routeTests(q.to, q.retreat, q.dash), if (r == null) emptyList() else routeNotes(q.to, q.retreat, q.dash))
            }
            is Query.Path -> Reply.Path(pathPreview(q.points, q.dash), if (q.remaining) remainingField(q.points, q.dash) else emptyList())
            is Query.ModelPreview -> Reply.ModelPreview(model(q.model)?.let { preview(it) })
            is Query.PointWeapons -> Reply.PointWeapons(pointWeapons())
            is Query.PointAim -> Reply.PointAim(previewPoint(q.id, q.at, q.sin))
            is Query.PointWays -> Reply.PointWays(pointWays(q.ids, q.at))
            is Query.Cover -> Reply.Cover(if (model(q.model) == null) emptyList() else coverFrom(q.model, q.at))
            is Query.Report -> Reply.Report(if (prompt !is Prompt.GameOver) emptyList() else (0..1).map { tc.engine.campaign.MatchReport.of(state, it, q.forces[it], q.names[1 - it]) })
        }
    }

    // ---------- plumbing ----------
    /** APP-7 G6: [Option.choices] as text ([tableChoices]). */
    private fun tableChoices(g: GameState, m: ModelState, w: tc.engine.data.WeaponDef, t: ModelState, ctx: tc.engine.rules.AttackContext, r: tc.engine.rules.ResolvedAttack): List<String> {
        fun pc(x: Double) = Tr.pct(x, 0)
        return g.tableChoices(m, w, t, ctx, r).map { Tr.t("prompt.hit_down_or_worse", "label" to it.label, "v" to pc(it.pHit), "v2" to pc(it.pDown)) + (it.note?.let { n -> "; $n" } ?: "") }
    }

    private fun snapshot(): Views {
        val t0 = nanoTime()
        val v = Views(snapshotFor(humanSide), if (seats.size > 1) snapshotFor(1 - humanSide) else ViewState.EMPTY, state.board, state.deeds.map { it.toMap() })
        timing?.let { it.snapshotNanos += nanoTime() - t0; it.snapshotCount++ }
        return v
    }

    /** APP-106: runs [block] with its texts in the language [side] reads ([SeatOptions.lang]). */
    private inline fun <T> reading(side: Int, block: () -> T): T = Tr.readAs(if (two) langOf(side) else options(side).lang, block)
    private fun langOf(side: Int): tc.engine.i18n.Lang = options(side).lang ?: Tr.lang
    /** APP-172: two people play, so the game words its texts for both and each seat takes its own. */
    private val two: Boolean get() = seats.size > 1

    /** The last rolls in the language being read, with what has been shown of the attack being made (APP-209). On the game thread. */
    private fun rollsNow(): List<RollEvent> {
        soFar = state.shownSoFar()
        return (synchronized(rollLog) { rollLog.takeLast(30).toList() } + soFar).let { rs -> if (two) rs.map { it.told(Tr.lang) } else rs }
    }
    private fun rollsFor(side: Int): List<RollEvent> = reading(side) { rollsNow() }

    /** The table as [side] may see it: whose models, points and objectives are its own, and only its own secrets. */
    private fun snapshotFor(side: Int): ViewState = reading(side) {
        val g = state
        val picks = g.picksOf(side, own = true); val picksTheirs = g.picksOf(1 - side, own = false)
        // SCENARIOS-22: a Mark and an Asset show on the model, to the side that picked it until it is revealed
        fun picked(id: Int): List<StatusEffect> = buildList {
            if (id in picks.marks || id in picksTheirs.marks) add(StatusEffect("mark", Tr.t("effect.mark"), StatusEffect.Kind.MARKER, icon = "◎", text = Tr.t("effect.mark_text")))
            if (id == picks.asset || id == picksTheirs.asset) add(StatusEffect("asset", Tr.t("effect.asset"), StatusEffect.Kind.MARKER, icon = "★", text = Tr.t("effect.asset_text")))
        }
        ViewState(
            g.turn, g.maxTurns, Names.shown(scenario.name),
            g.models.filter { !it.inside && !it.benched }.map {
                ModelView(it.id, glyph(it, side), Names.model(it.def), it.side == side, it.pos, it.status, it.blood, it.def.move, it.activated, g.cost(it),
                    modelId = it.def.id, look = g.models.count { o -> o.side == it.side && o.id < it.id && SpriteRows.baseModel(o.def.id) == SpriteRows.baseModel(it.def.id) },
                    baseMm = it.def.baseMm, heightMm = it.def.heightMm, entryName = g.data.models[it.def.id]?.name?.takeIf { n -> n != it.def.name }?.let { n -> Names.shown(n) }, sin = it.sin, blessing = it.blessing, infection = it.infection, tough = tc.engine.rules.Resolver.hasTough(g.data, it.def.key), weapons = g.data.weaponsOf(it.def).map { w -> w.name },
                    ranged = it.def.ranged, meleeDice = it.def.melee, armour = tc.engine.rules.Resolver.armourOf(g.data, it.def.key),
                    gear = g.data.gearOf(it.def).map { r -> Names.shown(r.name) }, abilities = g.data.abilitiesOf(it.def).map { r -> Names.shown(r.name) },
                    toughUsed = it.toughUsed, flying = g.isFlying(it), weaponInfo = g.data.weaponsOf(it.def).map { w -> Names.shown(w.name) to w.range },
                    weaponRefs = g.data.weaponsOf(it.def).map { w -> ItemRef(w.id, Names.shown(w.name)) }.distinctBy { r -> r.id },
                    gearRefs = g.data.gearOf(it.def).map { r -> ItemRef(r.id, Names.shown(r.name)) },
                    bookName = it.def.name, abilityInfo = tc.engine.data.ModelInfo.profile(g.data, it.def), keywords = it.def.keywords,
                    atX = it.at.x / 100f, atY = it.at.y / 100f, neutral = it === g.dragon, lift = if (it.onTable && g.rides(it)) tc.engine.sim.DRAGON_BACK.toFloat() else 0f,
                    effects = StatusEffects.of(g, it, blackHeartArmed = options(side).blackHeartNext && it.side == side) + (if (it.alive) picked(it.id) else emptyList()))
            },
            g.vp[side], g.vp[1 - side], log.toList().takeLast(200).map { Tr.read(it) }, scenario.objectives, g.active?.id,
            valueWins = scenario.valueWins, silver = g.silver[side],
            objectiveOwners = scenario.objectives.map { o -> val c = g.objectiveLeader(o); if (c < 0) -1 else if (c == side) 0 else 1 },
            altars = g.altars.filter { it.placed }.map { AltarView(it.owner == side, it.cells, it.tortured, it.blood, it.sin) },
            batteries = g.batteries.filter { it.placed && !it.anyones }.map { BatteryView(it.owner == side, it.cells, it.firedTurn == g.turn && g.turn > 0) },
            active = if (g.active == null) null else g.act.let { ActiveInfo(it.movedOrCharged, it.dashed, it.shot, it.fought, it.standingUp) },
            rolls = rollsNow(), rollsSettled = rollsSettled,
            flights = synchronized(flightLog) { flightLog.takeLast(5).toList() },
            pairId = g.pairWaiting?.takeIf { it.alive && g.pairFlags?.ended == false }?.id,
            mineMarks = g.infernalMarks.map { it.pos to (g.model(it.owner).side == side) } + g.deviceMarkers.map { it.pos to (g.model(it.model).side == side) } +
                g.hiddenCharges.filter { it.side == side }.map { h -> h.cells.minWith(compareBy({ it.y }, { it.x })) to true },      // SIM-12: only the side that planted them knows
            coverMarks = g.active?.let { a -> if (a.alive && a.pos.x >= 0 && (seats.size == 1 || a.side == side)) coverAgainst(g, a) else null } ?: emptyMap(),
            auras = Auras.of(g), smoke = g.smokeQuarters.toList(),
            history = synchronized(historyLog) { historyLog.toList() }.let { es -> if (two) es.map { it.told(Tr.lang) } else es },
            activationNo = activationNo, logFrom = maxOf(0, log.size - 200),
            picks = picks, picksTheirs = picksTheirs,
            markers = g.scene.markers.filter { !it.gone }.map { k ->
                val by = if (k.carrier >= 0) g.model(k.carrier) else null; val at = by?.at ?: k.at
                MarkerView(k.kind, k.number, at.x / 100f, at.y / 100f, at.cell, if (by != null) (if (by.side == side) 0 else 1) else (if (k.kind == tc.engine.sim.SceneMarkerKind.BUNKER) g.bunkerHolder(k) else if (k.setter >= 0) g.model(k.setter).side else k.claimedBy).let { if (it < 0) -1 else if (it == side) 0 else 1 }, (if (by != null) g.standing(by.pos, by) else k.height).toFloat(), open = k.open, carrier = k.carrier, count = k.count)
            } +
                g.batteries.filter { it.anyones }.map { b -> MarkerView(tc.engine.sim.SceneMarkerKind.GUN, 1, b.centre.x / 100f, b.centre.y / 100f, b.centre.cell, height = g.board.heightAt(b.cells.first()).toFloat()) } +
                g.mineMarkers().map { MarkerView(tc.engine.sim.SceneMarkerKind.MINE, it.number, it.at.x / 100f, it.at.y / 100f, it.at.cell, if (it.side == side) 0 else 1, it.height.toFloat(), it.live.takeIf { _ -> it.known || it.side == side }) },
            sectionOwners = g.sectionLeaders().map { if (it < 0) -1 else if (it == side) 0 else 1 },
            leftSide = g.leftSide, leftOut = g.models.filter { it.benched }.map { it.id },
            waitingMine = g.awaitingOf(side).size, waitingTheirs = g.awaitingOf(1 - side).size,
            attacking = if (g.scene.attacker < 0) null else g.scene.attacker == side,
        )
    }

    private fun publish(asked: Prompt, seat: Int? = null) { val p = if (two && seat != null) asked.told(langOf(seat)) else asked; val vs = snapshot(); settle(); views = vs; open = Open(p, seat, open.id + 1); listener?.invoke(p); watchers.forEach { it.asked() } }

    /** The next answer of the record, for a choice [seat] has now; null when there is none left that fits. */
    private fun recorded(seat: Int, valid: (Any) -> Boolean): Any? {
        if (expected != null && steps.size == expected.answers) agrees = markNow(seat) == expected
        if (replayAt >= replay.size) return null
        val r = replay[replayAt++]
        val a = fromStep(r.answer)
        if (a != null && valid(a)) {
            for ((side, o) in r.options) o.applyTo(inForce[side])
            steps.add(r)
            return a
        }
        replayAt = replay.size   // the record no longer fits the game: play on live from here
        if (expected != null) agrees = false
        return null
    }

    /** APP-223: notes the picks no person makes, and gives those of the record back, moving the dice on by what they took. */
    private val memory = object : PickMemory {
        private fun next(): Pick? {
            val l = known ?: return null
            while (knownAt < l.size && l[knownAt].at < steps.size) knownAt++
            return l.getOrNull(knownAt)?.takeIf { it.at == steps.size }?.also { knownAt++; rng.skip(it.draws); picks.add(it) }
        }
        private fun <T : Any> noted(chosen: Boolean, think: () -> T): T {
            val at = steps.size; val drawn = rng.drawn
            return think().also { picks.add(Pick(at, toStep(it), rng.drawn - drawn, chosen)) }
        }
        override fun model(side: Int, cands: List<ModelState>, think: () -> ModelState): ModelState {
            if (side in seats) return think()   // asked, or the only one: quick either way
            val p = next() ?: return noted(cands.size > 1, think)
            return cands.firstOrNull { it.id == (p.answer as? PickedModel)?.id } ?: error("the record picks a model that cannot act: ${p.answer}")
        }
        override fun known(side: Int): KnownAction? {
            if (stopped) throw Stop()
            next()?.let { p -> return KnownAction(p.answer as? Action ?: error("the record has no action: ${p.answer}"), p.chosen) }
            // no pick: a person was asked, and no prompt is built for an answer already there
            if (known == null || side !in seats || replay.getOrNull(replayAt)?.answer !is Action) return null
            return recorded(side) { it is Action }?.let { KnownAction(it as Action, true) }
        }
        override fun action(side: Int, legal: List<Action>, think: () -> Action): Action = (if (side in seats && legal.size > 1) think() else noted(legal.size > 1, think)).also { newAction = true }
    }

    /** Opens a prompt for [seat] and waits for an answer of that seat that `valid` accepts; anything else is ignored. A replayed game answers from its record first. */
    private fun ask(seat: Int, p: Prompt, valid: (Any) -> Boolean): Any {
        if (stopped) throw Stop()
        if (p is Prompt.PickModel) for (o in listOf(options(seat), inForce[seat])) { o.blackHeartNext = false; o.silverNext = false }   // what is armed belongs to one activation
        recorded(seat, valid)?.let { return it }
        if (replaying) {
            synchronized(rollLog) { rollLog.lastOrNull()?.id?.let { rollMark = it; rollsSettled = it } }
            state.rollsSoFar.forEach { it.shown = it.stages.size; it.rolled = it.shown }
            state.shownSoFar().maxOfOrNull { it.id }?.let { rollsSettled = it }
        }
        if (replaying) for (side in seats) { options(side).blessNext = inForce[side].blessNext; options(side).blackHeartNext = inForce[side].blackHeartNext; options(side).silverNext = inForce[side].silverNext; options(side).autoSuccess = inForce[side].autoSuccess; options(side).pickDice = inForce[side].pickDice }   // what was still set aside, and APP-281: the developer dice as saved
        replaying = false
        awaitAttackDice()
        awaitLooseDice()   // APP-73: the next choice waits for a Success Roll no animation showed
        answers.clear()
        if (conceded != null) throw GivenUp()
        // APP-253: the camera goes to the model a question is about, so what follows the answer waits for it to come back
        if (p !is Prompt.PickAction && CameraFocus.focusOf(p, viewFor(seat), 0.0, 0.0) != null) lookedAt = null
        mark = markNow(seat)
        publish(p, seat)
        runCatching { onAsked?.invoke() }   // as onAnswered
        try {
            while (true) {
                val given = answers.take(); val a = given.answer
                if (conceded != null) throw GivenUp()
                if (given.seat != seat || (given.to != null && given.to != open.id) || !runCatching { valid(a) }.getOrDefault(false)) continue
                val changed = seats.associateWith { OptionsDto(options(it)) }.filter { (side, o) -> o != OptionsDto(inForce[side]) }
                for ((side, o) in changed) o.applyTo(inForce[side])
                steps.add(Step(toStep(a), p is Prompt.Deploy || p is Prompt.PickModel || p is Prompt.PickAction, changed))
                runCatching { onAnswered?.invoke() }   // a match that cannot be saved goes on
                return a
            }
        } catch (e: InterruptedException) { throw Stop() }
    }

    /** A point shot or Rend the World at a point (SIM-10): legal by the engine's own checks, as `applyAction` makes them. */
    /** APP-286: the reasons of [Prompt.PickAction.blockedCharges] in words. */
    private fun chargeBlockText(b: tc.engine.sim.ChargeBlock): String = when (b) {
        tc.engine.sim.ChargeBlock.MOVED -> Tr.t("prompt.charge_moved")
        tc.engine.sim.ChargeBlock.SHOT -> Tr.t("prompt.charge_shot")
        tc.engine.sim.ChargeBlock.ENGAGED -> Tr.t("prompt.charge_engaged")
        tc.engine.sim.ChargeBlock.IN_THE_WAY -> Tr.t("prompt.charge_in_the_way")
        tc.engine.sim.ChargeBlock.NO_WAY -> Tr.t("prompt.charge_no_way")
        tc.engine.sim.ChargeBlock.RULE -> Tr.t("prompt.charge_rule")
    }
    /** MOVE-13: the reasons of [PickAction.blockedClimbs] in words. */
    private fun climbBlockText(b: Map<Pos, tc.engine.sim.ClimbBlock>): Map<Pos, String> = b.mapValues { (_, r) ->
        when (r) {
            tc.engine.sim.ClimbBlock.ROOM -> Tr.t("prompt.climb_blocked_room")
            tc.engine.sim.ClimbBlock.MOVEMENT -> Tr.t("prompt.climb_blocked_movement")
            tc.engine.sim.ClimbBlock.NO_LANDING -> Tr.t("prompt.climb_blocked_no_landing")
        }
    }

    private fun pointLegal(g: GameState, m: ModelState, a: Action): Boolean = when {
        a is Action.Shoot && a.at != null -> (g.data.weaponsOf(m.def).firstOrNull { it.id == a.weaponId })?.let { g.canShootPoint(m, it, a.at) } ?: false
        // MOVE-2, MOVE-14: a Move or Dash put down on an exact point (through ghosts), or a Retreat on an exact point of a cell it may reach
        (a is Action.Move && a.at != null) || (a is Action.Dash && a.at != null) || (a is Action.Retreat && a.at != null) -> g.pointMoveLegal(m, a)
        else -> g.isCastAtPoint(m, a)
    }

    internal fun toStep(a: Any): Any = when (a) {
        is ModelState -> PickedModel(a.id)
        is DeployChoice.Place -> PlacedModel(a.model.id, a.at, a.pt)
        else -> a
    }
    internal fun fromStep(a: Any): Any? = when (a) {
        is PickedModel -> state.models.firstOrNull { it.id == a.id }
        is PlacedModel -> state.models.firstOrNull { it.id == a.id }?.let { DeployChoice.Place(it, a.at, a.pt) }
        else -> a
    }

    // ---------- undo and restart ----------
    /** Can the last model action be taken back? Never with two people: it would take back the other one's choices too (APP-105). */
    override val canUndo: Boolean get() = seats.size == 1 && prompt !== Prompt.Starting && steps.any { it.undoPoint }

    /**
     * The same game rolled back to just before the player's last model action (deploying a model, picking one, or choosing its
     * action, with everything the opponent did after it): a fresh session that replays the earlier answers and then waits for the
     * player. This session is stopped; null when there is nothing to undo.
     */
    override fun undone(): InteractiveSession? {
        if (seats.size > 1) return null
        val st = synchronized(steps) { steps.toList() }
        val i = st.indexOfLast { it.undoPoint }
        if (i < 0 || prompt === Prompt.Starting) return null
        stop()
        return again(seed, st.subList(0, i), picksUpTo(i))
    }

    /** A brand-new game with the same warbands, scenario and settings (a new seed, so the dice differ). This session is stopped. */
    override fun restarted(): InteractiveSession = restarted(nanoTime())
    /** APP-117: [restarted] with the dice of [seed]. */
    fun restarted(seed: Long): InteractiveSession { stop(); return again(seed, emptyList()) }

    private fun again(seed: Long, replay: List<Step>, known: List<Pick>? = null): InteractiveSession {
        val n = InteractiveSession(data, mine, theirs, scenario, seed, humanSide, aiStyle, manualDeploy, blessingPrompts, replay, seats, startOptions.takeIf { replay.isNotEmpty() }, known = known)
        n.pace = pace; n.diceAnimation = diceAnimation; n.endPauseMs = endPauseMs; n.leadMs = leadMs; n.aiBeatMs = aiBeatMs
        for (side in seats) n.options(side).copySettings(options(side))
        return n
    }

    /** Makes the choices the player has handed over (circling a charge's target in [WrapMode.AUTO]). */
    private val helper by lazy { HeuristicAi(aiStyle) }

    /** The human seat: every engine decision becomes a prompt. */
    /** The models `area` would affect, each with the odds the engine works out for it. */
    private fun areaView(g: GameState, m: ModelState, w: WeaponDef?, area: tc.engine.sim.Area, cost: Int = 0, cast: Action.Cast? = null): AreaView {
        val rows = g.areaOdds(m, w, area, cost, cast)
        val landings = g.scatterLandings(m, w, area, cost)
        val caught = landings.flatMap { l -> l.hit.map { it to l.p } }.groupBy({ it.first.id }, { it.second }).mapValues { it.value.sum() }
        val scatterNote = if (landings.isEmpty()) null else {
            fun pc(x: Double) = Tr.pct(x, 0)
            val miss = landings.sumOf { it.p }
            Tr.t("prompt.if_it_misses_the_opponent", "v" to pc(miss)) + " " + (if (caught.isEmpty()) Tr.t("prompt.nobody") else caught.entries.sortedByDescending { it.value }.joinToString(", ") { (id, p) ->
                val v = g.model(id); (if (v.side == acting) Tr.t("prompt.your_2") + " " else "") + "${Names.model(v.def)} ${pc(p)}" })
        }
        return AreaView(area.label, area.cells, area.center, area.radius, area.scatter,
            rows.map { r -> AreaRow(r.model.id, Names.model(r.model.def), r.model.side == acting, r.role.text, r.pHit, r.pDown, r.pOut, r.note, r.tough, r.role == tc.engine.sim.AreaRole.TARGET, r.role == tc.engine.sim.AreaRole.MARKERS) },
            g.explainArea(m, area, rows, w), scatterNote, landings.mapNotNull { it.at }, g.blastAt(area))
    }

    /** A spell or special ACTION with its Success Roll, the attack it makes and the models it affects, all from the engine's own functions. */
    private fun castView(g: GameState, m: ModelState, c: Action.Cast): CastView {
        val roll = g.actionRoll(m, c)
        val test = roll?.let { TestView(it.title, g.actionChance(m, it), g.explainAction(m, c, it)) }
        val atk = g.castAttack(m, c)
        var stats: OddsView? = null
        val explain = ArrayList<tc.engine.rules.Explanation>()
        test?.explain?.let { explain += it }
        if (atk != null) {
            val ctx = g.attackContext(atk.attacker, atk.weapon, atk.target, infernoPaid = atk.cost, infernoDirectHit = true)
            val (r, o) = g.cache.get(ctx)
            stats = OddsView(o.pHit.toDouble(), o.pWound.toDouble(), o.pDownOrWorse.toDouble(), o.pOutOfAction.toDouble())
            val situation = buildList {
                add(Tr.t("prompt.attacks_with", "v" to atk.attacker.def.name, "v2" to atk.target.def.name, "v3" to atk.weapon.name) + if (atk.cost > 0) " " + Tr.n("prompt.sin_marker_paid", atk.cost) else "")
                if (atk.weapon.kind == tc.engine.data.WeaponKind.RANGED) add(Tr.t("prompt.distance_of", "v" to (g.inch(g.apart(atk.attacker, atk.target))), "v2" to atk.weapon.range, "v3" to (if (ctx.range == tc.engine.rules.RangeBand.LONG) Tr.t("prompt.long_range_beyond_half") else Tr.t("prompt.short_range"))))
                if (ctx.targetDown) add(Tr.t("prompt.the_target_is_down"))
            }
            explain += tc.engine.rules.Explain.attack("${g.castLabel(c)}: ${Names.model(atk.attacker.def)} → ${Names.model(atk.target.def)}", situation, r, o).withBlood(g, atk.attacker, atk.weapon, atk.target, r)
        } else if (c.spell == "light-of-samael" && c.targetId >= 0) {
            val t = g.model(c.targetId); val o = g.samaelOdds(t)
            stats = OddsView(1.0, o.pWound.toDouble(), o.pDownOrWorse.toDouble(), o.pOutOfAction.toDouble())
            explain += tc.engine.rules.Explanation(Tr.t("prompt.text", "v" to t.def.name, "rule" to Names.rule("Light of Samael")), Tr.t("prompt.no_success_roll_down_or", "v" to tc.engine.rules.Explain.pct(o.pDownOrWorse.toDouble())), listOf(
                tc.engine.rules.ExplainSection(Tr.t("prompt.injury_roll"), listOf(
                    tc.engine.rules.ExplainLine(Tr.t("prompt.no_success_roll_an_injury", "v" to t.def.name)),
                    tc.engine.rules.ExplainLine(Tr.t("prompt.armour_of", "v" to t.def.name), t.def.name, -minOf(3, tc.engine.rules.Resolver.armourOf(g.data, t.def.key)), tc.engine.rules.Kind.MOD),
                    tc.engine.rules.ExplainLine(Tr.t("prompt.if_it_survives_on_a")),
                ), injuryScale = true),
                tc.engine.rules.ExplainSection(Tr.t("prompt.result"), listOf(
                    tc.engine.rules.ExplainLine(Tr.t("prompt.wound", "v" to tc.engine.rules.Explain.pct(o.pWound.toDouble()))),
                    tc.engine.rules.ExplainLine(Tr.t("prompt.down_or_worse", "v" to tc.engine.rules.Explain.pct(o.pDownOrWorse.toDouble()))),
                    tc.engine.rules.ExplainLine(Tr.t("prompt.out_of_action", "v" to tc.engine.rules.Explain.pct(o.pOutOfAction.toDouble()))),
                )),
            ))
        }
        val pointInferno = infernoPoint(c) != null   // RULES-15: no model target, so no CastAttack; its blast still has the spell's weapon and Sin paid
        val area = g.castArea(m, c)?.let { areaView(g, atk?.attacker ?: m, atk?.weapon ?: if (pointInferno) g.data.weapon(INFERNO_ATTACK) else null, it, atk?.cost ?: if (pointInferno) c.cost else 0, c) }
        area?.let { explain += it.explain }
        val range = atk?.takeIf { it.attacker === m && it.weapon.kind == tc.engine.data.WeaponKind.RANGED }?.weapon?.range
        val intoMelee = atk?.takeIf { c.spell == "hellfire-spit" || c.spell == "divine-judgement" }?.let { g.intoMeleeWarning(it.attacker, it.weapon, it.target, it.attacker.side) }
        return CastView(c, g.castLabel(c), c.cost, test, stats, area, explain, cells = g.spellMoveCells(m, c), range = range, reach = castReach(c.spell), intoMelee = intoMelee)
    }

    private inner class Human(private val side: Int) : Player {
        // this seat's own options and prompts (the same names as the session's, which are [humanSide]'s)
        private val own = inForce[side]
        private var blessNext: Int
            get() = own.blessNext
            set(v) { own.blessNext = v; options(side).blessNext = v }
        private var blackHeartNext: Boolean
            get() = own.blackHeartNext
            set(v) { own.blackHeartNext = v; options(side).blackHeartNext = v }
        private var silverNext: Boolean
            get() = own.silverNext
            set(v) { own.silverNext = v; options(side).silverNext = v }
        private val askBlessing by own::askBlessing
        private val askBloodOnTests by own::askBloodOnTests
        private val askEvade by own::askEvade
        private val askBloodFrenzy by own::askBloodFrenzy
        private val sufferingMode by own::sufferingMode
        private val perversionMode by own::perversionMode
        private val chargeWrapMode by own::chargeWrapMode
        private fun ask(p: Prompt, valid: (Any) -> Boolean): Any = ask(side, p, valid)
        private fun glyph(m: ModelState) = glyph(m, side)

        override fun spendBlessingOnRoll(g: GameState, m: ModelState, dice: Int, risky: Boolean, what: String): Int {
            if (!blessingPrompts) return g.autoBlessingRoll(m, dice, risky)
            if (blessNext > 0) { val n = minOf(blessNext, m.blessing); blessNext = 0; return n }
            if (!askBlessing || m.blessing <= 0) return 0
            val chances = (0..m.blessing).map { tc.engine.dice.SuccessRoll.passChance(dice + it).toDouble() }
            return ask(Prompt.SpendBlessingOnRoll(m, what, dice, m.blessing, chances)) { it is Int && it in 0..m.blessing } as Int
        }

        override fun castBlackHeart(g: GameState, m: ModelState, dice: Int, risky: Boolean, what: String): Boolean {
            if (!blessingPrompts) return true
            if (blackHeartNext) { blackHeartNext = false; return true }
            val chances = listOf(tc.engine.dice.SuccessRoll.passChance(dice).toDouble(), tc.engine.dice.SuccessRoll.passChance(dice + 1).toDouble())
            return ask(Prompt.CastBlackHeart(m, what, dice, g.spellBlood(m.side, m), chances)) { it is Boolean } as Boolean
        }

        /** Never asked: it could come before almost every roll. */
        override fun silver(g: GameState, side: Int, gain: Double): Boolean {
            if (!blessingPrompts) return super.silver(g, side, gain)
            return silverNext.also { if (it) silverNext = false }
        }

        override fun castBloodMagic(g: GameState, caster: ModelState, target: ModelState, dice: Int, injMod: Int): Boolean {
            if (!blessingPrompts) return true
            fun odds(d: Int): Pair<Double, Double> {
                val dist = tc.engine.dice.Injury.distribution(d.coerceIn(-10, 10), injMod)
                return dist.probWhere { tc.engine.dice.Injury.classify(it).let { o -> o == tc.engine.dice.InjuryOutcome.DOWN || o == tc.engine.dice.InjuryOutcome.OUT_OF_ACTION } }.toDouble() to
                    dist.probWhere { tc.engine.dice.Injury.classify(it) == tc.engine.dice.InjuryOutcome.OUT_OF_ACTION }.toDouble()
            }
            val (d0, o0) = odds(dice); val (d1, o1) = odds(dice + 1)
            return ask(Prompt.CastBloodMagic(caster, target, dice, g.spellBlood(caster.side, caster), listOf(d0, o0, d1, o1))) { it is Boolean } as Boolean
        }

        override fun mortalSuffering(g: GameState, by: ModelState, target: ModelState, rule: String): Boolean {
            if (!blessingPrompts) return true
            when (sufferingMode) { SufferingMode.SIN -> return true; SufferingMode.BLOOD -> return false; SufferingMode.ASK -> {} }
            return ask(Prompt.MortalSuffering(by, target, rule, by.sin)) { it is Boolean } as Boolean
        }

        override fun scourgeIgnoreArmour(g: GameState, target: ModelState, attacker: ModelState, armour: Int): Boolean {
            if (!blessingPrompts) return armour <= 0
            return ask(Prompt.ScourgeChoice(attacker, target, armour)) { it is Boolean } as Boolean
        }

        override fun temptFate(g: GameState, target: ModelState, caster: ModelState): Int {
            if (!blessingPrompts) return 1
            return ask(Prompt.TemptFate(caster, target)) { it is Int } as Int
        }

        override fun puppetMove(g: GameState, by: ModelState, t: ModelState, rolled: Int, options: List<Pos>, what: String): Pos {
            val auto = g.autoPuppet(by, t, options)
            if (!blessingPrompts) return auto
            return ask(Prompt.PuppetMove(by, t, rolled, options, auto, what)) { it is Pos && (it == t.pos || it in options) } as Pos
        }

        override fun commandAction(g: GameState, by: ModelState, f: ModelState, command: Command, legal: List<Action>): Action =
            reading(side) { askAction(g, legal) }.also { newAction = true }

        override fun selfSacrifice(g: GameState, a: ModelState, t: ModelState, max: Int): Int {
            val auto = g.autoSacrifice(a, t, max)
            if (!blessingPrompts) return auto
            return ask(Prompt.SelfSacrifice(a, t, max, auto)) { it is Int && it in 0..max } as Int
        }

        override fun leaveMine(g: GameState, hag: ModelState, at: Pos, foes: Int, friends: Int): Boolean {
            val auto = super.leaveMine(g, hag, at, foes, friends)
            if (!blessingPrompts) return auto
            return ask(Prompt.LeaveMine(hag, at, foes, friends, auto)) { it is Boolean } as Boolean
        }

        override fun defuseMine(g: GameState, m: ModelState, mineCells: Set<Pos>, ownMine: Boolean, left: Int): Boolean {
            val auto = super.defuseMine(g, m, mineCells, ownMine, left)
            if (!blessingPrompts) return auto
            return ask(Prompt.DefuseMine(m, mineCells, ownMine, auto)) { it is Boolean } as Boolean
        }
        override fun expectsDefuse(g: GameState, m: ModelState, mineCells: Set<Pos>, ownMine: Boolean, left: Int): Boolean =
            !blessingPrompts && super.defuseMine(g, m, mineCells, ownMine, left)

        override fun sarcophagusTrigger(g: GameState, bearer: ModelState, foes: Int, friends: Int, what: String): Boolean {
            val auto = super.sarcophagusTrigger(g, bearer, foes, friends, what)
            if (!blessingPrompts || foes == 0) return auto
            return ask(Prompt.SarcophagusMine(bearer, foes, friends, auto, what)) { it is Boolean } as Boolean
        }

        override fun choose(g: GameState, card: tc.engine.sim.ChoiceCard): Int {
            if (!blessingPrompts) return card.suggested
            return ask(Prompt.Choose(card)) { it is Int && it in card.options.indices } as Int
        }

        override fun chooseCell(g: GameState, card: tc.engine.sim.CellCard): Pos {
            if (!blessingPrompts && !card.spellMove) return card.suggested
            return ask(Prompt.ChooseCell(card)) { it is Pos && (it in card.options || it == card.stay) } as Pos
        }

        /** SCENARIOS-23: the rest of this Turn's reinforcements of this seat come on by themselves. */
        private var restOf = 0
        override fun reinforce(g: GameState, side: Int, spots: Map<ModelState, Map<Pos, List<tc.engine.sim.Pt>>>, left: Int): DeployChoice.Place? {
            if (!manualDeploy || restOf == g.turn) return null
            val a = ask(Prompt.Deploy(spots.keys.toList(), spots.entries.associate { (m, z) -> m.id to z.keys }, arriving = left)) {
                it is DeployChoice.Auto || (it is DeployChoice.Place && spots[it.model]?.get(it.at)?.let { pts -> it.pt == null || it.pt in pts } == true)
            }
            if (a is DeployChoice.Place) return a
            restOf = g.turn
            return null
        }

        override fun faithfulFollowers(g: GameState, m: ModelState, monk: ModelState): Boolean {
            if (!blessingPrompts) return super.faithfulFollowers(g, m, monk)
            return ask(Prompt.FaithfulFollowers(m, monk)) { it is Boolean } as Boolean
        }

        override fun bloodFrenzy(g: GameState, m: ModelState, t: ModelState, w: WeaponDef): Boolean {
            if (!blessingPrompts || !askBloodFrenzy) return true
            val marked = g.models.filter { it.alive && it.onTable && it.blood > 0 && it.id != m.id && g.near(it, m) }
            fun odds(on: Boolean): tc.engine.dice.AttackOdds {
                val was = g.act.bloodFrenzy
                g.act.bloodFrenzy = on
                try { return g.cache.get(g.attackContext(m, w, t)).second } finally { g.act.bloodFrenzy = was }
            }
            val with = odds(true); val without = odds(false)
            return ask(Prompt.BloodFrenzy(m, t, w.name, marked, with.pHit.toDouble(), without.pHit.toDouble(), with.pDownOrWorse.toDouble(), without.pDownOrWorse.toDouble())) { it is Boolean } as Boolean
        }

        override fun evade(g: GameState, target: ModelState, charger: ModelState): Boolean {
            if (!blessingPrompts || !askEvade) return g.autoEvade(charger, target)
            val plan = g.declaredCharge(charger, target)
            val stay = plan?.let { g.chargeChance(charger, it, target) } ?: 0.0
            val path = plan?.let { listOf(charger.pos) + it.cells }.orEmpty()
            val split = plan?.let { g.chargeSplit(charger, it) } ?: 0
            return ask(Prompt.EvadeChoice(target, charger, stay, g.chanceAfterEvade(charger, target), g.autoEvade(charger, target), path, split, plan?.need ?: 0)) { it is Boolean } as Boolean
        }

        override fun rainingBlood(g: GameState, m: ModelState, n: Int, candidates: List<ModelState>, suggested: List<Int>): List<Int> {
            if (!blessingPrompts || candidates.size <= n) return suggested
            @Suppress("UNCHECKED_CAST")
            return ask(Prompt.RainingBloodTargets(m, n, candidates, suggested)) { a -> a is List<*> && a.size == n && a.distinct().size == n && a.all { id -> candidates.any { it.id == id } } } as List<Int>
        }

        override fun markerTakes(g: GameState, m: ModelState, spell: String, limit: Int, candidates: List<ModelState>, suggested: List<MarkerTake>): List<MarkerTake> {
            if (!blessingPrompts) return suggested
            val kinds = theftKinds(spell)
            @Suppress("UNCHECKED_CAST")
            val available = candidates.flatMap { c -> kinds.mapNotNull { k -> g.takeable(m, c, k).takeIf { it > 0 }?.let { MarkerTake(c.id, k, it) } } }
            return ask(Prompt.MarkerTakes(m, spell, limit, kinds, candidates, available, suggested)) { a -> a is List<*> && a.all { it is MarkerTake } && g.legalTakes(m, a as List<MarkerTake>, candidates, kinds, limit) } as List<MarkerTake>
        }

        override fun rendTheWorld(g: GameState, m: ModelState, dice: List<Int>, candidates: List<ModelState>, suggested: List<Int>): List<Int> {
            if (!blessingPrompts || dice.size <= 1) return suggested   // one die: it must go to the caster
            @Suppress("UNCHECKED_CAST")
            return ask(Prompt.RendDice(m, dice, candidates, suggested)) { a -> a is List<*> && a.size == dice.size && a.distinct().size == dice.size && m.id in a && a.all { id -> candidates.any { it.id == id } } } as List<Int>
        }

        override fun evadeTo(g: GameState, target: ModelState, charger: ModelState, options: List<Pos>): Pos {
            val auto = g.autoEvadeCell(charger, target, options)
            if (!blessingPrompts || !askEvade || options.size <= 1) return auto
            val rolled = options.maxOf { maxOf(Math.abs(it.x - target.pos.x), Math.abs(it.y - target.pos.y)) }
            val path = g.declaredCharge(charger, target)?.let { listOf(charger.pos) + it.cells }.orEmpty()
            return ask(Prompt.EvadeWhere(target, charger, rolled, options, auto, path)) { it is Pos && it in options } as Pos
        }

        override fun favourOfTheLord(g: GameState, side: Int, options: List<ModelState>): ModelState? {
            if (!blessingPrompts) return g.autoFavour(options)
            val r = ask(Prompt.FavourOfTheLord(side, options)) { it === NO_FAVOUR || (it is ModelState && it in options) }
            return r as? ModelState
        }

        override fun pettyNoble(g: GameState, side: Int, tied: List<ModelState>): ModelState {
            if (!blessingPrompts) return tied.first()
            return ask(Prompt.PettyNoble(side, tied)) { it is ModelState && it in tied } as ModelState
        }

        override fun meatShield(g: GameState, target: ModelState, wretched: ModelState, attacker: ModelState): Boolean {
            if (!blessingPrompts) return g.autoMeatShield(target, wretched)
            return ask(Prompt.MeatShield(target, wretched, attacker)) { it is Boolean } as Boolean
        }

        override fun bodyguard(g: GameState, target: ModelState, guard: ModelState, attacker: ModelState): Boolean {
            if (!blessingPrompts) return g.autoMeatShield(target, guard)
            return ask(Prompt.MeatShield(target, guard, attacker, "Bodyguard")) { it is Boolean } as Boolean
        }

        override fun blessedIcon(g: GameState, m: ModelState, what: String): Boolean {
            if (!blessingPrompts) return true
            return ask(Prompt.BlessedIcon(m, what)) { it is Boolean } as Boolean
        }

        override fun mercurialBlade(g: GameState, attacker: ModelState, target: ModelState, options: List<String>): Int {
            if (!blessingPrompts) return g.autoMercurial(g.mercurialOptions(target))
            return ask(Prompt.MercurialBlade(attacker, target, options)) { it is Int && it in -1 until options.size } as Int
        }

        override fun taediumOperandi(g: GameState, m: ModelState, what: String, sin: Int, chance: Double): Boolean {
            if (!blessingPrompts) return g.autoTaedium(m, sin, chance)
            return ask(Prompt.TaediumOperandi(m, what, sin, chance)) { it is Boolean } as Boolean
        }

        override fun morpheanMind(g: GameState, side: Int, enemies: List<ModelState>): Int {
            if (!blessingPrompts) return -1
            return ask(Prompt.MorpheanMind(side, enemies)) { it is Int && (it == -1 || enemies.any { e -> e.id == it }) } as Int
        }

        override fun unsummon(g: GameState, m: ModelState): Boolean {
            if (!blessingPrompts) return g.autoUnsummon(m)
            return ask(Prompt.Unsummon(m)) { it is Boolean } as Boolean
        }

        override fun wrackWithPain(g: GameState, actor: ModelState, altar: GameState.Altar): Pair<Int, Int> {
            if (!blessingPrompts) return g.autoWrack(altar) to 0
            val v = altar.victim!!
            val armour = minOf(3, tc.engine.rules.Resolver.armourOf(g.data, v.def.key))
            return ask(Prompt.WrackWithPain(actor, v, armour, altar.blood, altar.sin)) { it is Pair<*, *> && it.first is Int && it.second is Int && (it.first as Int) in 0..3 && (it.second as Int) in 0..altar.blood }
                .let { it as Pair<*, *>; (it.first as Int) to (it.second as Int) }  // typed copy, no unchecked cast (BUILD-6)
        }

        override fun fillPockets(g: GameState, target: ModelState, gain: Int): Boolean {
            if (!blessingPrompts) return false
            return ask(Prompt.FillPockets(target, gain)) { it is Boolean } as Boolean
        }

        override fun perversion(g: GameState, target: ModelState, by: ModelState?): Boolean {
            if (!blessingPrompts) return helper.perversion(g, target, by)
            when (perversionMode) { SufferingMode.SIN -> return true; SufferingMode.BLOOD -> return false; SufferingMode.ASK -> {} }
            return ask(Prompt.Perversion(target, by, target.sin, target.blood)) { it is Boolean } as Boolean
        }

        override fun goFirst(g: GameState, side: Int): Boolean {
            if (!blessingPrompts) return true
            val n = { x: Int -> g.models.count { it.side == x && it.status == tc.engine.sim.Status.ACTIVE && !it.awaiting } }
            return ask(Prompt.GoFirst(side, g.turn, n(side), n(1 - side))) { it is Boolean } as Boolean
        }

        override fun strayShot(g: GameState, shooter: ModelState, weapon: WeaponDef, original: ModelState, options: List<ModelState>): ModelState? {
            if (!blessingPrompts || options.size == 1) return null
            return ask(Prompt.StrayShot(shooter, weapon, original, options)) { it is ModelState && it in options } as ModelState
        }

        override fun automaticTarget(g: GameState, shooter: ModelState, weapon: WeaponDef, shot: Int, shots: Int, options: List<ModelState>, suggested: ModelState): ModelState? {
            if (!blessingPrompts) return null
            return ask(Prompt.AutomaticTarget(shooter, weapon, shot, shots, options, suggested)) { it is ModelState && it in options } as ModelState
        }

        override fun soundRetreat(g: GameState, side: Int): Boolean {
            if (!blessingPrompts) return false
            return ask(Prompt.SoundRetreat(side)) { it is Boolean } as Boolean
        }

        override fun paySin(g: GameState, caster: ModelState, what: String, cost: Int, holders: List<ModelState>): Map<Int, Int>? {
            if (!blessingPrompts) return null
            val a = ask(Prompt.PaySin(caster, what, cost, holders)) { a ->
                a === AutoSin || (a is SinPayment && a.take.values.all { it > 0 } && a.take.values.sum() == cost && a.take.all { (id, n) -> holders.any { it.id == id && g.spellUnits(it, caster.side, caster) >= n } })
            }
            return (a as? SinPayment)?.take
        }

        override fun chargeWrap(g: GameState, m: ModelState, target: ModelState, from: Pos, options: List<WrapOption>, spare: Int): WrapOption? {
            if (!blessingPrompts || chargeWrapMode == WrapMode.NEVER) return null
            if (chargeWrapMode == WrapMode.AUTO) return helper.chargeWrap(g, m, target, from, options, spare)
            val a = ask(Prompt.ChargeWrap(m, target, from, options, spare)) { it === NoWrap || (it is WrapChoice && options.any { o -> o.to == it.to }) }
            return if (a is WrapChoice) options.first { it.to == a.to } else null
        }

        override fun spendBlessingOnInjury(g: GameState, target: ModelState, attacker: ModelState, injuryDice: Int): Int {
            if (!blessingPrompts) return g.autoBlessingInjury(target, injuryDice)
            return ask(Prompt.SpendBlessingOnInjury(target, attacker, injuryDice, target.blessing)) { it is Int && it in 0..target.blessing } as Int
        }

        override fun pickModel(g: GameState, cands: List<ModelState>, rng: Rng): ModelState {
            blessNext = 0
            return if (cands.size == 1) cands[0] else ask(Prompt.PickModel(cands)) { it is ModelState && it in cands } as ModelState
        }

        override fun pickAction(g: GameState, legal: List<Action>, rng: Rng): Action = if (legal.size == 1) Action.End else reading(side) { askAction(g, legal) }

        private fun askAction(g: GameState, legal: List<Action>): Action {
            val entry = nanoTime()
            val m = g.active!!
            fun opt(a: Action, label: String, w: WeaponDef?, t: ModelState?, charged: Boolean = m.chargedThisTurn, dive: Boolean = false): Option {
                if (w == null || t == null) return Option(a, label, null, t?.id)   // APP-286: a Charge with no Melee Weapon still has its target
                val d = dive || (m.divingBonus && w.kind == tc.engine.data.WeaponKind.MELEE)
                val ctx = g.attackContext(m, w, t, charged = charged, dive = d)
                val (r, o) = g.cache.get(ctx)
                val distIn = g.shotGap(m, w, t)
                val dist = g.inch(distIn)
                val situation = buildList {
                    add(Tr.t("prompt.attacks_with_2", "v" to m.def.name, "v2" to t.def.name, "weapon" to Names.show(NameKind.WEAPON, w.id, w.name)))
                    if (w.kind == tc.engine.data.WeaponKind.RANGED) add(Tr.t("prompt.distance_of_the_weapon_s", "dist" to dist, "range" to w.range, "v" to (if (ctx.range == tc.engine.rules.RangeBand.LONG) Tr.t("prompt.long_range_beyond_half") else Tr.t("prompt.short_range"))))
                    if (ctx.targetDown) add(Tr.t("prompt.the_target_is_down"))
                    if (charged && w.kind == tc.engine.data.WeaponKind.MELEE) add(Tr.t("prompt.the_attacker_charged_this_activation"))
                }
                val area = g.weaponArea(m, w, t)?.let { areaView(g, m, w, it) }
                return Option(
                    a, label, Render.odds(g, m, w, t, charged, d), t.id, w.name, Math.round(distIn).toInt(),   // whole inches for the screen until P5
                    OddsView(o.pHit.toDouble(), o.pWound.toDouble(), o.pDownOrWorse.toDouble(), o.pOutOfAction.toDouble()),
                    r.targetHasTough && !t.toughUsed, d,
                    explain = listOf(tc.engine.rules.Explain.attack("${Names.shown(w.name)}: ${Names.model(m.def)} → ${Names.model(t.def)}", situation, r, o).withBlood(g, m, w, t, r)) + listOfNotNull(area?.explain),
                    area = area,
                    cover = ctx.targetInCover, coverIgnored = ctx.targetInCover && r.lines.any { it.line.mark == tc.engine.rules.LineMark.COVER_IGNORED },
                    intoMelee = if (a is Action.Shoot) g.intoMeleeWarning(m, w, t, side) else null,
                    gap = if (w.kind == tc.engine.data.WeaponKind.RANGED) distIn else null, longRange = w.kind == tc.engine.data.WeaponKind.RANGED && ctx.range == tc.engine.rules.RangeBand.LONG,
                    weaponRange = if (w.kind == tc.engine.data.WeaponKind.RANGED) w.range else null,
                    choices = tableChoices(g, m, w, t, ctx, r),
                    autoShots = g.automaticPlan(m, w, t, ctx).map { s ->
                        fun pc(x: Double) = Tr.pct(x, 0)
                        Tr.t("prompt.shot", "shot" to s.shot, "v" to t.def.name) + (if (s.then != null) " (${pc(s.pOnTarget)})" else "") + " " + Tr.t("prompt.hit_down_or_worse_2", "v" to pc(s.pHit), "v2" to pc(s.pDown)) +
                            (s.then?.let { n -> " " + Tr.t("prompt.else_hit_down_or_worse", "v" to glyph(n), "v2" to n.def.name, "v3" to (pc(1 - s.pOnTarget)), "v4" to pc(s.thenHit), "v5" to pc(s.thenDown)) } ?: "")
                    }.let { l -> if (l.isNotEmpty() && blessingPrompts && g.automaticTargets(m, w, listOf(t)).any { it !== t }) l + Tr.t("prompt.later_shots_choice") else l },
                )
            }
            val shoots = legal.filterIsInstance<Action.Shoot>().map {
                val w = g.data.weaponOf(m.def, it.weaponId); val t = g.model(it.targetId)
                val ex = it.mode == "excruciate"
                if (it.mode == "fullauto") return@map opt(it, Tr.t("prompt.shoot_with_full_auto_automatic", "v" to glyph(t), "v2" to t.def.name, "weapon" to Names.show(NameKind.WEAPON, w.id, w.name), "v3" to (g.inch(g.apart(m, t)))), tc.engine.sim.fullAuto(w), t)
                if (it.mode == "overcharge") return@map opt(it, Tr.t("prompt.shoot_with_overcharge_blast_reload", "v" to glyph(t), "v2" to t.def.name, "weapon" to Names.show(NameKind.WEAPON, w.id, w.name), "v3" to (g.inch(g.apart(m, t)))), tc.engine.sim.overcharged(w), t)
                if (g.batteryOf(w) != null) return@map opt(it, Tr.t("prompt.fire_the_battery", "v" to glyph(t), "v2" to t.def.name, "v4" to g.inch(g.shotGap(m, w, t))), w, t).copy(weapon = Tr.t("prompt.gun_battery"))
                opt(it, Tr.t("prompt.shoot_with", "v" to glyph(t), "v2" to t.def.name, "weapon" to Names.show(NameKind.WEAPON, w.id, w.name), "v3" to (if (ex) " " + Tr.t("prompt.excruciate_attacks_then_reload") else ""), "v4" to (g.inch(g.apart(m, t)))), w, t).let { o -> if (ex) o.copy(weapon = Tr.t("prompt.excruciate", "weapon" to Names.show(NameKind.WEAPON, w.id, w.name))) else o }
            }
            val fights = legal.filterIsInstance<Action.Fight>().map {
                val w = g.data.weaponOf(m.def, it.weaponId); val t = g.model(it.targetId)
                opt(it, Tr.t("prompt.fight_with", "v" to glyph(t), "v2" to t.def.name, "weapon" to Names.show(NameKind.WEAPON, w.id, w.name)), w, t)
            }
            val charges = legal.filterIsInstance<Action.Charge>().map {
                val t = g.model(it.targetId)
                val best = g.meleeWeapons(m).maxByOrNull { w -> g.cache.get(g.attackContext(m, w, t, charged = true, dive = it.dive || m.divingBonus)).second.pDownOrWorse }
                val plan = g.chargePlan(m, t, it.dive, rough = it.rough) ?: g.shortCharge(m, t)   // RULES-39: declared though it falls short
                val what = if (it.dive) Tr.t("prompt.diving_charge") else if (it.rough) Tr.t("prompt.charge_over_obstacles") else Tr.t("prompt.charge")
                val also = if (it.second >= 0) " " + Tr.t("prompt.text_2", "v" to glyph(g.model(it.second)), "v2" to g.model(it.second).def.name, "rule" to Names.rule("Temporal Assassin")) else ""
                val o = opt(it, Tr.t("prompt.needs", "what" to what, "v" to glyph(t), "v2" to t.def.name, "also" to also, "v3" to (plan?.cost)) + (if (it.dive) Tr.t("prompt.risky_roll") else "") + (if (g.willEvade(m, t, it.rough)) Tr.t("prompt.may_evade") else "") + plan?.let { p -> (if (it.rough) hazardNotes(g, m, p) else mineNotes(g, m, p, cells = chargeCells(p))).joinToString("") { n -> ", $n" } }.orEmpty(), best, t, charged = true, dive = it.dive)
                if (plan == null) o else {
                    val tests = g.chargeTests(m, t, it.dive, it.rough).map { (l, c) -> TestView(tc.engine.sim.RollText.title(l), c, g.explainTest(m, l)) }
                    o.copy(route = plan.cells, endsAt = g.standAt(plan.cells.last(), m, t.at), routeSplit = g.chargeSplit(m, plan), need = plan.need, chance = g.chargeOdds(m, t, plan), tests = tests,
                        explain = listOf(g.explainCharge(m, plan, t)) + o.explain + tests.mapNotNull { tv -> tv.explain })
                }
            }
            val moves = legal.filterIsInstance<Action.Move>().map { it.to }.toSet()
            val retreats = legal.filterIsInstance<Action.Retreat>().map { it.to }.toSet()
            val dashes = legal.filterIsInstance<Action.Dash>().map { it.to }.toSet()
            // ACTIONs and roll rules of this model that the simulator does not play: listed with "not simulated" instead of numbers (they cannot be taken)
            val (switches, acts) = legal.filterIsInstance<Action.Cast>().partition { it.spell == tc.engine.sim.FAITHFUL_SWITCH }
            val casts = acts.map { castView(g, m, it) } + (if (g.act.command != null) emptyList() else g.notSimulatedRolls(m)).map { (name, text) -> CastView(Action.Cast("not-simulated:$name", -1, 0), name, 0, notSimulated = text) }
            val blockedCasts = g.castBlocked(m, acts).map { b ->
                CastView(Action.Cast(b.spell, -1, b.cost), Names.shown((g.data.rules[b.spell]?.name ?: b.spell).substringBefore(" (")), b.cost, blocked = b.reason)
            }
            val blocked = if (moves.isEmpty()) emptyMap() else climbBlockText(g.blockedClimbsH(m, g.moveBudgetH()) - moves)
            val dashBlocked = if (dashes.isEmpty()) emptyMap() else climbBlockText(g.blockedClimbsH(m, g.dashBudgetH()) - dashes - moves)
            val pick = Prompt.PickAction(m, shoots, fights, charges, moves, retreats, dashes, casts, g.moveBudget(), g.dashBudget(), g.blackHeartSin(m), switches.firstOrNull(), if (dashes.isEmpty()) null else g.dashLimit(m, g.act.standingUp),
                blockedClimbs = blocked, dashBlockedClimbs = dashBlocked, blockedCasts = blockedCasts,
                reach = reachView(g, m, moves, dashes, retreats, blocked, dashBlocked),
                ranges = g.gunsReady().map { (w, r) -> g.batteryOf(w).let { b -> WeaponRange(w.id, if (b != null) Tr.t("prompt.gun_battery") else Names.shown(w.name), r, b?.centre) } },
                command = g.act.command, commandRule = g.act.commandRule.takeIf { g.act.command != null },
                blockedCharges = g.chargeBlocks(legal).mapValues { (_, b) -> chargeBlockText(b) },
                blockedShots = g.shotsLost().mapValues { Tr.t("prompt.shot_lost") })
            timing?.let { t -> t.promptBuild = msSince(entry); settle(); t.toNextPrompt = msSince(answeredAt); timings.add(t); while (timings.size > 20) timings.removeAt(0) }
            timing = null
            val a = ask(pick) { it is Action && (it in legal || pointLegal(g, m, it)) } as Action
            if (!replaying) { timing = ActionTiming(a::class.simpleName ?: "Action"); answeredAt = nanoTime() }
            return a
        }

        override fun spendOnAttackRoll(g: GameState, attacker: ModelState, weapon: WeaponDef, target: ModelState, resolved: ResolvedAttack): Int =
            reading(side) { g.incomingAttack(attacker, weapon, target, resolved) }.let { inc ->
                ask(Prompt.SpendOnAttack(attacker, target, inc.rows.last().spent, inc, g.spendsAllOrNone(side))) { n -> inc.rows.any { it.spent == n } } as Int
            }

        override fun spendOnTest(g: GameState, m: ModelState, dice: Int, what: String): Int {
            if (!blessingPrompts || !askBloodOnTests || m.markers <= 0) return 0
            val cap = minOf(6, m.markers)
            val chances = (0..cap).map { tc.engine.dice.SuccessRoll.passChance(dice - it).toDouble() }
            val all = g.spendsAllOrNone(side)
            return ask(Prompt.SpendOnTest(m, what, dice, cap, chances, all)) { it is Int && it in 0..cap && (!all || it == 0 || it == cap) } as Int
        }

        override fun spendOnInjury(g: GameState, attacker: ModelState, weapon: WeaponDef, target: ModelState, resolved: ResolvedAttack, critical: Boolean): InjurySpend =
            ask(Prompt.SpendOnInjury(attacker, target, critical, target.markers, g.bloodbathCost(target, attacker, weapon), bathOnly = g.bathOnly(target), allOrNone = g.spendsAllOrNone(side))) { it in g.injurySpends(attacker, target, weapon) } as InjurySpend
    }
}

/** The answer "none" to a [Prompt.FavourOfTheLord] (a prompt answer cannot be null). */
internal val NO_FAVOUR = Any()

/**
 * How long a move plays before the pace setting (ms), by the distance walked (APP-45). The AI's moves keep their slower pace so they can be
 * followed; your own Dash is about 1.1 s for 6" at normal pace, and your Move crosses the table at [MOVE_PACE] of that speed (APP-208). Long moves
 * are capped at 10" over the ground; what is climbed on the way comes on top (APP-261, [TravelWay.total]). 0 when there is no way left to walk (APP-183).
 */
internal fun travelBase(m: tc.engine.sim.Motion.Travel, byAi: Boolean, way: TravelWay = FxPose.way(null, m)): Int {
    val inches = way.total
    return if (inches == 0f) 0 else if (byAi) (700 + 260 * inches).toInt() else ((100 + 110 * inches) / (if (m.kind == "move") MOVE_PACE else 1f)).toInt()
}

/** APP-208: how fast your own Move crosses the table, against a Dash of the same length. */
internal const val MOVE_PACE = 0.5f

/** APP-212: how long the game waits before each of the AI's actions (ms), whatever the pace. */
const val AI_BEAT_MS = 500

/** APP-273: what the target card says of a shot that rolls for Shooting into Melee (Rulebook p.20): who it goes at on a 1-3; null when there is no D6. */
internal fun GameState.intoMeleeWarning(m: ModelState, w: WeaponDef, t: ModelState, seat: Int): String? {
    val friends = meleeRisk(m, w, t).ifEmpty { return null }
    val options = strayOptions(m, w, friends)
    return if (options.isEmpty()) Tr.t("prompt.into_melee_fails") else Tr.t("prompt.into_melee", "names" to options.joinToString(", ") { "${tc.engine.sim.Render.glyph(it, seat)} ${Names.model(it.def)}" })
}
