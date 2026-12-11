package tc.engine.sim

import tc.engine.data.Effect
import tc.engine.data.GameData
import tc.engine.data.ModelDef
import tc.engine.data.Stat
import tc.engine.data.WeaponDef
import tc.engine.data.WeaponKind
import tc.engine.dice.AttackOdds
import tc.engine.dice.AttackResult
import tc.engine.dice.Attacks
import tc.engine.dice.Injury
import tc.engine.dice.InjuryOutcome
import tc.engine.dice.Rng
import tc.engine.dice.RollResult
import tc.engine.dice.SuccessRoll
import tc.engine.rules.AttackContext
import tc.engine.rules.RangeBand
import tc.engine.rules.ResolvedAttack
import tc.engine.rules.Resolver
import java.util.concurrent.ConcurrentHashMap

enum class Status { ACTIVE, DOWN, OUT }

class ModelState(val id: Int, val side: Int, val slot: Int, var def: ModelDef, var pos: Pos) {
    /** BLESSING MARKERS: spent for +1 DICE on a Success Roll of this model, or for -1 INJURY DICE when the opponent makes an Injury Roll for it. */
    var blessing = 0
        set(v) { field = minOf(6, v) }   // no model can have more than 6 BLESSING MARKERS
    /** Call of the Flesh: the caster this model must move toward with its first ACTION. */
    var lured: ModelState? = null
    var avoidId = -1
    var status = Status.ACTIVE
    var blood = 0
    /** SIN MARKERS (1.1): spent by friendly Court spells; only DEMONIC models gain them. */
    var sin = 0
        set(v) { field = minOf(6, v) }   // no model can have more than 6 SIN MARKERS
    /** Set when Time Slip redeployed this model during the attack being resolved (a retreat then ends). */
    var slipped = false
    /** Iron Maiden Flail: a Wretched was crushed inside it at the start of the game (IGNORE ARMOUR, Sin on a hit). */
    var crushed = false
    /** Jabirean Alchemist - Mastery of the Elements: the keyword (FIRE, GAS or SHRAPNEL) all of its weapons carry. */
    var element: String? = null
    /** Wind Amulet used this activation: +3 to the Movement Characteristic. */
    var windActive = false
    /** Sandstorm (Banner of Desert Wind): the model started this Activation within 12" of an enemy's Banner, so 1 is taken off its Movement Characteristic. */
    var sandstorm = false
    var toughUsed = false
    var activated = false
    var chargedThisTurn = false
    var kills = 0
    var valueTaken = 0
    var eliteKills = 0
    var meleeKillsThisTurn = 0
    var startedActivationDown = false
    var killsThisActivation = 0
    var enemyKills = 0
    var riskySuccesses = 0
    var divingBonus = false
    /** Law of Hell: the model won its freedom and left the game (it is not a casualty). */
    var freed = false
    /** Goetic Spells already cast in this activation. */
    val spellsCast = HashSet<String>()
    var oracleTurn = -1
    /** COVER keyword from a Shovel on Open ground or a Fortify ACTION, kept until the model moves. */
    var fortified = false
    /** Fireteam hits on this model this Turn: team -> the member that hit it (Concentrated Attack). */
    val teamHits = HashMap<String, Int>()
    /** Consumable weapons (Satchel Charge) already used. */
    val usedUp = HashSet<String>()
    /** Charm of Acedia has been cast: the next ACTION's first roll is an automatic Success. */
    var acedia = false
    /** Entropy's Arrow (Sloth): this model may Activate again once every other friendly model has Activated this Turn. */
    var deferred = false
    val alive get() = status != Status.OUT
    /** Devour the Guilty: this model is inside a Sin Eater (it counts as Down, is off the table, and can only fight its captor). */
    var inside = false
    /** The model this Sin Eater has devoured, if any. */
    var devoured: ModelState? = null
    /** Alive and on the battlefield (not devoured). */
    val onTable get() = alive && !inside
}

/** What the active model has already done this activation. */
class ActivationFlags {
    /** Slashing Attack (Assassin's Dagger): a Melee Attack with it placed a Blood Marker this Activation, so a retreat draws no free strikes. */
    var slashed = false
    /** Brand of Moloch, Infanticide: the next Goetic Spell this Activation costs no Sin Markers (a variable cost is paid at its maximum). */
    var freeSpell = false
    /** Pyrite Mirror Pavise, Mocking Reflection: the ACTIONS of an enemy's Warband Entry the model may take as its own, once, right now. */
    var borrowed: Set<String> = emptySet()
    /** All are Beneath Me (Laurels of the Supreme) has already given its Blessing Marker this Activation. */
    var beneath = false
    /** Purge: the model this Sin Eater released this Activation (Devour the Guilty cannot target it again). */
    var purged = -1
    /** Omnia Devoranda: the first Melee Attack at a Down model this Activation has already paid its SIN MARKER. */
    var devoured = false
    var movedOrCharged = false   // Move, Charge and Retreat are mutually exclusive
    /** ACTIONS already taken this Activation (Wrathful and Slothful read it). */
    var taken = 0
    /** Crushed Plate (Ruinous Pernach): the weapon and target of the first Melee Attack this Activation, and how many Melee Attacks have been made. */
    var firstMelee = ""
    var firstMeleeTarget = -1
    var meleeAttacks = 0
    /** Taedium Operandi (Sloth): the once-per-Activation offer has been taken or turned down. */
    var taediumDone = false
    /** Goetic Spells cast this Activation, in order, and whether the Shroud of Balak has already doubled one (Weltschmerz Weave). */
    val castSpells = ArrayList<String>()
    var doubled = false
    var charged = false
    var shot = false
    var shotNonAssault = false
    var heavyShot = false
    var fought = false
    var standingUp = false
    var dashed = false
    /** Multi-step movement (human seat): inches of the Move / the Dash still unspent, and whether that ACTION is still open. */
    var moveLeft = 0
    var moveOpen = false
    var dashLeft = 0
    var dashOpen = false
    var ended = false
    /** Shoot ACTIONS taken and the weapon of the last one (Submachine Gun Quick Bursts). */
    var shots = 0
    var lastShot = ""
    /** The Shoot ACTION just taken is still open (nothing else done since): a Homunculus with an Additional Arm may fire its second weapon. */
    var shootOpen = false
    /** Aim ACTION succeeded: +2 DICE on Ranged Attacks for the rest of the Activation. */
    var aimed = false
    /** Jaws of Iron hit: the Yoke Fiend has +1 DICE on melee attacks against this model for the rest of the Activation. */
    var snapTarget = -1
    /** Melee weapons already used by a Fight ACTION (Annihilator: one Fight ACTION per weapon). */
    val fightWeapons = ArrayList<String>()
}

/**
 * A place a charging model can finish after reaching its target: it keeps going around the target (staying in contact
 * with it) with the movement it has left, to end within 1" of other enemies as well. `path` are the cells after the
 * contact cell, `cost` the movement they use, `touching` the other enemies in reach from there.
 */
class WrapOption(val to: Pos, val path: List<Pos>, val cost: Int, val touching: List<Int>)

/** How an attacker spends the target's Blood Markers on an Injury Roll. */
data class InjurySpend(val extraDice: Int = 0, val bloodbath: Boolean = false) {
    companion object { val NONE = InjurySpend() }
}

/**
 * Decisions about spending Blood Markers. A side with no chooser never spends them. Both the AI and (later) a
 * human UI implement this; the engine validates every answer.
 */
interface BloodChooser {
    /** Called for the defender's side: spend markers on the attacker to add -1 DICE per marker to its to-hit roll. */
    fun spendOnAttackRoll(g: GameState, attacker: ModelState, weapon: WeaponDef, target: ModelState, resolved: ResolvedAttack): Int
    /** Called for the attacker's side after a hit: spend the target's markers for +INJURY DICE or a Bloodbath. */
    fun spendOnInjury(g: GameState, attacker: ModelState, weapon: WeaponDef, target: ModelState, resolved: ResolvedAttack, critical: Boolean): InjurySpend
    /** Before a Success Roll for one of this side's models that holds Blessing Markers: how many to spend for +1 DICE each (the engine caps it at the markers held). */
    fun spendBlessingOnRoll(g: GameState, m: ModelState, dice: Int, risky: Boolean, what: String): Int = g.autoBlessingRoll(m, dice, risky)
    /** When the opponent makes an Injury Roll for this side's model: how many Blessing Markers to spend for -1 INJURY DICE each. */
    fun spendBlessingOnInjury(g: GameState, target: ModelState, attacker: ModelState, injuryDice: Int): Int = g.autoBlessingInjury(target, injuryDice)
    /**
     * Called for the side opposing `m` before a Success Roll that does not target a model (a Dash, climb, Aim, Set Mine...) for `m`, which holds
     * Blood Markers: how many to spend (the engine caps it at the markers held), each adding -1 DICE to the roll. `dice` is the pool's net dice so far.
     */
    fun spendOnTest(g: GameState, m: ModelState, dice: Int, what: String): Int = 0
    /** Before a Success Roll of a model with the Black Heart spell while the side holds a Sin Marker: cast it (1 Sin Marker for +1 DICE)? The default always casts. */
    fun castBlackHeart(g: GameState, m: ModelState, dice: Int, risky: Boolean, what: String): Boolean = true
    /**
     * Court rules say a friendly DEMONIC model that would place a Blood Marker next to an enemy CAN place a Sin Marker next to itself instead (Mortal Suffering,
     * Avaritian Audit): `by` is that model, `target` the enemy and `rule` the rule's name. True takes the Sin Marker, false places the Blood Marker. The default always takes the Sin Marker.
     */
    fun mortalSuffering(g: GameState, by: ModelState, target: ModelState, rule: String): Boolean = true
    /** Fool's Reward (Greed): the target of the spell is still standing; its controller may fill its pockets for [gain] ducats and take another blast. The default never does (the ducats only matter in a campaign). */
    fun fillPockets(g: GameState, target: ModelState, gain: Int): Boolean = false
    /** Naamahrite Scourge (Lust): the target's controller may add IGNORE ARMOUR to the Injury Roll (a Minor Hit then counts as No Effect) instead of giving the attacker a Sin Marker. [armour] is what it would be giving up. The default accepts when it has no armour. */
    fun scourgeIgnoreArmour(g: GameState, target: ModelState, attacker: ModelState, armour: Int): Boolean = armour <= 0
    /** Tempt Fate (Astrágaloi): the bet of the target's controller on the 2D6 roll: -1 less than 7, 0 exactly 7, 1 more than 7. The default bets more than 7 (the likelier side). */
    fun temptFate(g: GameState, target: ModelState, caster: ModelState): Int = 1
    /** Petty Noble: several of your Hell Knights hold the fewest Sin Markers; which one takes the new one. */
    fun pettyNoble(g: GameState, side: Int, tied: List<ModelState>): ModelState = tied.first()
    /** Meat Shield: [wretched] could take the hit that landed on [target]. */
    fun meatShield(g: GameState, target: ModelState, wretched: ModelState, attacker: ModelState): Boolean = g.autoMeatShield(target, wretched)
    /** Lying Knife, Mercurial Blade: which keyword of the target's Melee Weapons to add (an index into [options]; -1 for none). */
    fun mercurialBlade(g: GameState, attacker: ModelState, target: ModelState, options: List<String>): Int = g.autoMercurial(options)
    /** Wrack with Pain: (INJURY DICE added, 0 to 3, then Blood Markers next to the Altar spent for further INJURY DICE). */
    fun wrackWithPain(g: GameState, actor: ModelState, altar: GameState.Altar): Pair<Int, Int> = g.autoWrack(altar) to 0
    /**
     * Perversion of God's Laws (Court, compendium p.6): a Blood Marker would be placed next to `target`, a friendly DEMONIC Court model of the OTHER side that holds Sin Markers;
     * this side (the opponent) can instead remove one of its Sin Markers. `by` is the model that placed it, when there is one. True removes the Sin Marker, false places the Blood Marker.
     * The default removes the Sin Marker.
     */
    fun perversion(g: GameState, target: ModelState, by: ModelState?): Boolean = true
    /**
     * Paying `cost` Sin Markers for `what` (a Goetic Spell cast by `caster`): which of the friendly DEMONIC `holders` give them up, as model id to
     * markers taken (positive amounts adding up to `cost`, no more than a model holds). Null lets the engine take them from the models holding most.
     * Asked only when the choice matters (more than one holder and more markers than the cost).
     */
    fun paySin(g: GameState, caster: ModelState, what: String, cost: Int, holders: List<ModelState>): Map<Int, Int>? = null
    /** The side holding the Initiative chooses who makes the first Activation (rulebook p.16): true to go first, false to let the opponent. The default goes first. */
    fun goFirst(g: GameState, side: Int): Boolean = true
    /** Shooting into Melee (rulebook p.20): the roll sent the shot toward one of the shooter's own models; pick which of `options` (friendly, within 1" of the enemy `original`, in sight and range) takes it. The default picks the cheapest. */
    fun strayShot(g: GameState, shooter: ModelState, weapon: WeaponDef, original: ModelState, options: List<ModelState>): ModelState? = null
    /** A Morale Check failed for `side`, which was not Shaken yet: flee at once and lose the game instead of becoming Shaken (rulebook p.23)? The default never does. */
    fun soundRetreat(g: GameState, side: Int): Boolean = false
    /** A charge has reached its target with movement to spare (`spare` inches): carry on around it to one of `options` (cells in contact with the target and within 1" of another enemy), or null to stop. `from` is the cell of first contact. The default stops. */
    fun chargeWrap(g: GameState, m: ModelState, target: ModelState, from: Pos, options: List<WrapOption>, spare: Int): WrapOption? = null
    /** SKIRMISHER: `charger` has selected `target` of this side as the target of a charge: evade before the charge move? */
    fun evade(g: GameState, target: ModelState, charger: ModelState): Boolean = g.autoEvade(charger, target)
    /** SKIRMISHER: where the evading model ends its D3" move: one of `options` (its own cell is among them). */
    fun evadeTo(g: GameState, target: ModelState, charger: ModelState, options: List<Pos>): Pos = g.autoEvadeCell(charger, target, options)
    /** Taedium Operandi (Sloth): `m` is about to make `what`, a Success Roll with a `chance` of passing. Turn it into a Risky Success Roll and place `sin` Sin Markers next to `m`? The default decides by the odds. */
    fun taediumOperandi(g: GameState, m: ModelState, what: String, sin: Int, chance: Double): Boolean = g.autoTaedium(m, sin, chance)
    /** Morphean Mind (Sloth): `side` would hold the Initiative. Return the id of the enemy model (one of `enemies`) to bar from Activating first while giving the Initiative away, or -1 to keep it. The default keeps it. */
    fun morpheanMind(g: GameState, side: Int, enemies: List<ModelState>): Int = -1
    /** Iscariot's Rope (Sloth): `m` is in peril between ACTIONS. Unsummon it (take it Out of Action)? The default decides by how badly it is hurt. */
    fun unsummon(g: GameState, m: ModelState): Boolean = g.autoUnsummon(m)
}

/** Caches resolved dice for each attack situation; shared across games (thread-safe). */
class OddsCache(val data: GameData) {
    private val map = ConcurrentHashMap<AttackContext, Pair<ResolvedAttack, AttackOdds>>()
    private val specs = ConcurrentHashMap<tc.engine.dice.AttackSpec, AttackOdds>()
    fun odds(spec: tc.engine.dice.AttackSpec): AttackOdds = specs.getOrPut(spec) { Attacks.exact(spec) }
    fun get(ctx: AttackContext): Pair<ResolvedAttack, AttackOdds> =
        map.getOrPut(ctx) { val r = Resolver.resolve(data, ctx); r to Attacks.exact(r.spec) }
}

/**
 * One skirmish. Players (AI or human) only ever call [legalActions] and [apply]; every rule lives here.
 * Simplifications for the prototype are listed in docs/sim-prototype.md.
 */
class GameState(
    val data: GameData,
    startBoard: Board,
    val models: List<ModelState>,
    val maxTurns: Int,
    val cache: OddsCache,
    val log: MutableList<String>? = null,
    val scenario: Scenario = Scenario.SKIRMISH,
    /** Which side deployed on the left edge; decides which trench sections each side can raid. */
    val leftSide: Int = 0,
) {
    /** The table. It changes only when an Altar of Torment is set up (the board object itself is never altered, a copy with the piece on it replaces it). */
    var board: Board = startBoard
        private set
    var turn = 0
    private var acediaActive = false
    private var lureCaller: ModelState? = null
    private var pathMover: ModelState? = null
    private var startEffectsDone = false
    val vp = IntArray(2)
    val deeds = arrayOf(linkedMapOf<String, Int>(), linkedMapOf<String, Int>())   // deed -> turn completed
    private var firstMoralePass = false
    var initiative = 0
    val shaken = BooleanArray(2)
    var over = false
    var winner = -1          // 0, 1, or -1 for a draw
    var endReason = ""
    val choosers = arrayOfNulls<BloodChooser>(2)
    var active: ModelState? = null
    var act = ActivationFlags()
    private var lastSide = -1
    /** Field Shrines each side deployed (they add 3 standing models each to the Morale count, up to +9). */
    private val shrines = IntArray(2)
    /** Models already placed during deployment (INFILTRATORS need to know where the enemy stands). */
    val deployedModels = ArrayList<ModelState>()
    private val rosterSize = IntArray(2).also { r -> models.forEach { r[it.side]++ } }

    /** A terrain piece with the MINED keyword. */
    class Mine(val cells: Set<Pos>, val setter: Int)
    val mines = ArrayList<Mine>()

    /**
     * An Altar of Torment (Glory Item Cartulary): a 60mm impassable piece (two cells by two here) set up in its owner's Deployment Zone after the model that carried it.
     * `victim` is the Wretched being Tortured on it (removed from the warband), `blood` the Blood Markers next to it and `sin` the Sin Markers the owner may spend on Goetic Spells.
     */
    class Altar(val owner: Int, val carrier: ModelState) {
        var cells: Set<Pos> = emptySet()
        var victim: ModelState? = null
        var blood = 0
        var sin = 0
        val placed get() = cells.isNotEmpty()
        val tortured get() = victim != null
    }
    val altars = ArrayList<Altar>()
    /** Hold Your Fire!: the model the opponent must activate next (-1 for none). */
    var forcedNext = -1
    private var lastHitSum = 0
    /** Receives every move, attack and special ACTION after it happened (a UI animates them). */
    var motion: ((Motion) -> Unit)? = null


    // ---------- queries ----------
    fun model(id: Int) = models[id]
    fun enemiesOf(m: ModelState) = models.filter { it.side != m.side && it.onTable }
    fun alliesOf(m: ModelState) = models.filter { it.side == m.side && it.onTable && it.id != m.id && !underAuraOfSin(it) }
    fun occupied(p: Pos) = models.any { it.onTable && it.pos == p }
    fun engaged(m: ModelState) = enemiesOf(m).any { near(it, m) }

    /** Base sizes (see [Sizes]): off, every model is one cell and all distances are as on the plain grid. */
    var baseSizes = true
    /** Cells between the centres of two models when their bases touch. */
    fun clearance(a: ModelState, b: ModelState): Int = if (baseSizes) Sizes.clearance(a.def.baseMm, b.def.baseMm) else 1
    /** Bases in contact or within the one inch of engagement: what the plain grid called "adjacent". */
    fun near(a: ModelState, b: ModelState): Boolean = cheb(a.pos, b.pos) <= clearance(a, b)
    /** Would a model `m` standing on cell `c` touch `e`? (the cell-based twin of [near]) */
    fun touch(c: Pos, m: ModelState, e: ModelState): Boolean = cheb(c, e.pos) <= clearance(m, e)
    /** Whether `m` cannot stand on `p` because its base would overlap another model's (a model already overlapping may still step away; models not yet deployed, at x = -1, take no room). */
    fun crowded(p: Pos, m: ModelState, only: (ModelState) -> Boolean = { true }): Boolean = models.any { o ->
        only(o) && o.onTable && o.pos.x >= 0 && o !== m && cheb(p, o.pos) < clearance(m, o) && !(m.onTable && m.pos.x >= 0 && cheb(m.pos, o.pos) < clearance(m, o) && cheb(p, o.pos) >= cheb(m.pos, o.pos))
    }
    /** The cells around `centre` within `k` cells, the centre excluded: where a model could stand to touch a base `k` cells from its middle. */
    fun ring(centre: Pos, k: Int): List<Pos> = (-k..k).flatMap { dx -> (-k..k).map { dy -> Pos(centre.x + dx, centre.y + dy) } }.filter { it != centre && board.inBounds(it) }
    /** A friendly model (itself included) within 4" carries a Musical Instrument. */
    fun nearInstrument(m: ModelState) = models.any { it.side == m.side && it.status != Status.OUT && "musical-instrument" in it.def.gear && cheb(it.pos, m.pos) <= 4 }
    /** Extra DICE on a Dash's Risky roll: Fanfare (+1) near an instrument, and the Janissaries' Mehterân (+1 more). */
    fun dashDice(m: ModelState): Int = dashDiceParts(m).sumOf { it.second }
    /** What the Dash dice are made of: (label, DICE). */
    fun dashDiceParts(m: ModelState): List<Pair<String, Int>> = buildList {
        if (nearInstrument(m)) add("Fanfare: a friendly Musical Instrument within 4\"" to 1)
        if (nearInstrument(m) && ("mehteran" in m.def.abilities || "janissary-veteran" in m.def.abilities)) add("Mehteran (Janissary)" to 1)
        if ("blind-rage" in m.def.abilities) add("Blind Rage" to 1)
        if (hasKit(m, "thunderbolt-of-alamut")) add("Thunderbolt of Alamut" to 1)
        if (hasKit(m, "formula-startling-speed")) add("Startling Speed (Alchemical Formula)" to 1)
        if ("rapid-assault" in m.def.abilities) add("Rapid Assault" to 1)
        if (wrathAura(m) != 0) add("Seething Heat (Desecrated Saint within 8\")" to wrathAura(m))
        if (sideHas(m.side, "starving-masses") && "ELITE" !in m.def.keywords) add("Starving Masses (not ELITE)" to 1)
        if (goadedForth(m) != 0) add("Goaded Forth: a friendly Yoke Fiend within 8\" in sight" to goadedForth(m))
    }

    /** Glory Lost (Yoke Fiend): +1 DICE on melee attacks while friendly Yoke Fiends hold 3+ Sin Markers between them. */
    fun gloryLost(m: ModelState) =
        if ("glory-lost" in m.def.abilities && models.filter { it.alive && it.side == m.side && "glory-lost" in it.def.abilities }.sumOf { it.sin } >= 3) 1 else 0
    /** Goaded Forth (Wretched): +1 DICE on Dash rolls with a friendly Yoke Fiend within 8" and in line of sight. */
    fun goadedForth(m: ModelState) =
        if ("goaded-forth" in m.def.abilities && models.any { it.alive && it.side == m.side && it.def.id.startsWith("yoke-fiend") && cheb(it.pos, m.pos) <= 8 && board.hasLos(m.pos, it.pos) }) 1 else 0

    // ---------- Desecrated Saint auras (the Sin is carried by the aura ability) ----------
    private fun saintsWith(aura: String) = models.filter { it.alive && aura in it.def.abilities }
    // 1.1: the per-sin auras (Wrath, Envy, Lust, Pride, Sloth, Gluttony, Greed) are replaced by Aura of Sin on every Desecrated Saint.
    /** Court Sin warbands (October Rules Review): the abilities of a side, for the rules a whole warband has. */
    private val sideAbilities by lazy { (0..1).map { side -> models.filter { it.side == side }.flatMap { it.def.abilities }.toSet() } }
    fun sideHas(side: Int, id: String) = id in sideAbilities[side]
    /** A Sin warband replaces Mortal Suffering with a rule of its own. */
    private val mortalSufferingOff by lazy { (0..1).map { side -> sideAbilities[side].any { data.rules[it]?.tags?.contains("NO-MORTAL-SUFFERING") == true } } }
    /** Seething Heat (Wrath): +1 DICE on Melee Attacks and Dash rolls within 8" of a friendly Desecrated Saint, the Saint included. */
    fun wrathAura(m: ModelState) = if (saintsWith("seething-heat").any { it.side == m.side && cheb(it.pos, m.pos) <= 8 }) 1 else 0
    /** Penetrating Gaze (Lust): enemies within 4" of the Saint add no -INJURY MODIFIER from armour (IMPERVIOUS armour still counts). */
    fun lustNegates(t: ModelState) = saintsWith("penetrating-gaze").any { it.side != t.side && cheb(it.pos, t.pos) <= 4 }
    /** Soporific Smog (Sloth): enemies within 8" of the Saint treat Minor Hit as Down. */
    fun slothAura(t: ModelState) = saintsWith("soporific-smog").any { it.side != t.side && cheb(it.pos, t.pos) <= 8 }
    /**
     * Maw of Comparison (Envy, p.29): an enemy within 6" of the Saint cannot charge a model that has another friendly model within 1", does not treat such a model as an
     * interposing enemy, and draws no free strike from it on a charge move (a charge never provokes one in this engine, so that part has nothing to remove).
     */
    private fun envyBlocks(m: ModelState, t: ModelState) = saintsWith("maw-of-comparison").any { it.side != m.side && cheb(it.pos, m.pos) <= 6 } &&
        models.any { it.side == t.side && it.id != t.id && it.onTable && near(it, t) }
    /** Places Blessing Markers (a model never holds more than 6) and returns how many were placed. */
    /** Tabot, Virtuous Rewards (Abyssinia): each time a friendly ACTION removes Blood Markers from friends, every friendly model with a Tabot gets a Blessing Marker. */
    private fun virtuousRewards(by: ModelState) {
        for (c in models.filter { it.side == by.side && it.onTable && it.alive && data.gearOf(it.def).any { g -> "TABOT" in g.tags } }) {
            addBlessing(c, 1); note("  Tabot (Virtuous Rewards): ${name(c)} gains a Blessing Marker")
        }
    }
    fun addBlessing(m: ModelState, n: Int = 1): Int { val before = m.blessing; m.blessing += n; return m.blessing - before }
    /** Default policy for spending Blessing Markers on a Success Roll: spend while one more DICE is worth it (more readily on Risky rolls, which end the activation when they fail). */
    fun autoBlessingRoll(m: ModelState, dice: Int, risky: Boolean): Int {
        val need = if (risky) 0.10 else 0.18
        var j = 0
        while (j < m.blessing && SuccessRoll.passChance(dice + j + 1).toDouble() - SuccessRoll.passChance(dice + j).toDouble() >= need) j++
        return j
    }
    /** Default policy for spending Blessing Markers on an Injury Roll: up to 3, while the dice pool is not already hopeless for the attacker. */
    fun autoBlessingInjury(t: ModelState, injuryDice: Int): Int = minOf(t.blessing, 3, (injuryDice + 3).coerceAtLeast(0))
    /** Spends Blessing Markers on a Success Roll for [m] (the side's chooser decides) and returns the new dice. */
    private fun blessRoll(m: ModelState, dice: Int, risky: Boolean, what: String): Int {
        if (m.blessing <= 0) return dice
        val j = (choosers[m.side]?.spendBlessingOnRoll(this, m, dice, risky, what) ?: autoBlessingRoll(m, dice, risky)).coerceIn(0, m.blessing)
        if (j > 0) { m.blessing -= j; note("  ${name(m)} spends $j Blessing Marker(s): +$j DICE"); rollNote("Blessing Markers spent", m.def.name, j) }
        return dice + j
    }
    /** The Weregild Threshold (Golden Seat of Greed) of the current Turn, in ducats. */
    fun weregildThreshold() = when { turn <= 1 -> 100; turn == 2 -> 80; turn == 3 -> 60; else -> 40 }
    /** A model's worth in ducats; null for Mercenaries paid in Glory (neither above nor below the Threshold). */
    /** Amass Wealth (Greed): enemy models within 8" of the Saint count the Threshold as half its value. */
    fun thresholdFor(t: ModelState): Int =
        if (saintsWith("amass-wealth").any { it.side != t.side && cheb(it.pos, t.pos) <= 8 }) weregildThreshold() / 2 else weregildThreshold()
    /**
     * Lustful (Lust, p.25): an enemy gets -1 DICE on every Success Roll while an unmuzzled Lustful Yoke Fiend is within 1" of it and the friendly Yoke Fiends within 1"
     * of the enemy (that Fiend included) outnumber the enemy's other models within 1" of it.
     */
    fun lustfulPenalty(e: ModelState): Int = if (models.any { f ->
        f.onTable && f.alive && f.side != e.side && "lustful" in f.def.abilities && near(f, e) &&
            models.count { it.onTable && it.alive && it.side == f.side && it.def.id.startsWith("yoke-fiend") && near(it, e) } >
            models.count { it.onTable && it.alive && it.side == e.side && it.id != e.id && near(it, e) }
    }) -1 else 0
    /** Every terrain piece (solid cells of one kind joined edge to edge, up to 8" x 8") that a model standing at `p` is in contact with. */
    private fun piecesAt(p: Pos): List<Set<Pos>> {
        val out = ArrayList<Set<Pos>>()
        for (c in board.neighbors(p) + p) {
            if (out.any { c in it }) continue
            val kind = board.at(c)
            if (kind != Terrain.COVER && kind != Terrain.BLOCKER && kind != Terrain.WALL) continue
            val seen = HashSet<Pos>(); val todo = ArrayDeque<Pos>(); todo += c; seen += c
            while (todo.isNotEmpty()) { val q = todo.removeFirst(); for (n in board.neighbors(q)) if (n !in seen && board.at(n) == kind) { seen += n; todo += n } }
            if (seen.maxOf { it.x } - seen.minOf { it.x } + 1 <= 8 && seen.maxOf { it.y } - seen.minOf { it.y } + 1 <= 8) out += seen
        }
        return out
    }
    /**
     * Leeching Presence (Gluttony, p.32): an enemy model in contact with the same terrain piece (up to 8" x 8") as a Desecrated Saint that is in contact with it
     * gets -1 DICE on its Success Rolls.
     */
    fun leechPenalty(e: ModelState): Int {
        if (!sideHas(1 - e.side, "leeching-presence")) return 0
        val mine = piecesAt(e.pos).ifEmpty { return 0 }
        return if (models.any { s -> s.onTable && s.alive && s.side != e.side && "leeching-presence" in s.def.abilities && piecesAt(s.pos).any { it in mine } }) -1 else 0
    }
    /** Lanx Ciborum Exquisitorum: a model without BLACK GRAIL or DEMONIC within 8" of an enemy's bearer makes its Success Rolls Risky. */
    private fun lanxCarriers(side: Int) = models.filter { it.side == side && it.onTable && it.alive && data.gearOf(it.def).any { g -> g.id == "lanx-ciborum-exquisitorum" } }
    private fun lanxAffects(m: ModelState) = "DEMONIC" !in m.def.keywords && "BLACK GRAIL" !in m.def.keywords
    fun lanxRisky(m: ModelState) = lanxAffects(m) && lanxCarriers(1 - m.side).any { cheb(it.pos, m.pos) <= 8 }
    /** A Success Roll the Lanx made Risky has failed: the activation ends. */
    private fun lanxFail(m: ModelState) { if (m.id == active?.id && lanxRisky(m)) { act.ended = true; note("  Irresistible Delights: the failed Success Roll was Risky; ${name(m)}'s activation ends") } }
    /**
     * Irresistible Delights: when a bearer activates, every other model within 8" without BLACK GRAIL or DEMONIC makes a forced move of 3" straight toward it, nearest first
     * (free strikes as for any forced move). Climbs of more than 1" and drops stop the move; Dangerous ground and Diving Charges are not simulated.
     */
    private fun lanxPull(m: ModelState, rng: Rng) {
        for (t in models.filter { it.onTable && it.alive && it.id != m.id && lanxAffects(it) && cheb(it.pos, m.pos) <= 8 }.sortedBy { cheb(it.pos, m.pos) }) {
            var moved = 0
            while (moved < 3 && !over && t.alive && !near(t, m) && t.status != Status.OUT) {
                val here = cheb(t.pos, m.pos)
                val next = board.neighbors(t.pos).filter { n -> board.passable(n) && !crowded(n, t) && !board.dangerous(n) && !climbs(t.pos, n) && !falls(t.pos, n) && cheb(n, m.pos) < here }
                    .minWithOrNull(compareBy({ cheb(it, m.pos) }, { Math.abs(it.x - m.pos.x) + Math.abs(it.y - m.pos.y) })) ?: break
                if (!forcedStep(t, next, rng)) break
                moved++
            }
            if (moved > 0) note("  Irresistible Delights: ${name(t)} is drawn $moved\" toward ${name(m)}")
        }
    }
    /** Part a Path (Ostentatious Ornamentation): the terrain pieces a bearer is in contact with (not Impassable ones), as (bearer, cells). Remembered until a bearer moves, dies or is chewed up. */
    private var pathKey = 0
    private var pathCells: List<Pair<ModelState, Set<Pos>>> = emptyList()
    private val pathCarriers by lazy { models.filter { data.gearOf(it.def).any { g -> g.id == "ostentatious-ornamentation" } } }
    private fun partedPaths(): List<Pair<ModelState, Set<Pos>>> {
        if (pathCarriers.isEmpty()) return emptyList()
        val live = pathCarriers.filter { it.onTable && it.alive && data.gearOf(it.def).any { g -> g.id == "ostentatious-ornamentation" } }
        val key = live.fold(17) { h, c -> h * 31 + c.id * 1009 + c.pos.x * 53 + c.pos.y }
        if (key != pathKey) { pathKey = key; pathCells = live.map { c -> c to piecesAt(c.pos).filter { piece -> piece.none { board.at(it) == Terrain.WALL } }.flatten().toSet() } }
        return pathCells
    }
    /** Worth the Weregild Threshold (as Amass Wealth may have halved it) or more in ducats; Mercenaries paid in Glory are neither above nor below it. */
    fun aboveThreshold(t: ModelState): Boolean = ducatValue(t)?.let { it >= thresholdFor(t) } == true
    private fun ducatValue(t: ModelState): Int? = if (t.def.baseCost == 0 && t.def.glory > 0) null else data.totalCost(t.def)
    /** Non Pavebo (Pride): standing in Open terrain with nothing that would give COVER within reach. */
    private fun exposed(m: ModelState): Boolean =
        board.at(m.pos) == Terrain.OPEN && !coverKeyword(m) && (-1..1).none { dx -> (-1..1).any { dy -> val p = Pos(m.pos.x + dx, m.pos.y + dy); board.inBounds(p) && board.at(p).let { tt -> tt == Terrain.COVER || tt == Terrain.BLOCKER } } }
    /** Aura of Sin: an enemy model within 6" of a Desecrated Saint does not count as friendly for abilities of its own side. */
    fun underAuraOfSin(x: ModelState) = saintsWith("aura-of-sin").any { it.side != x.side && cheb(it.pos, x.pos) <= 6 }
    /** Totemic: a friendly DEMONIC model activating within 1" of another friendly Desecrated Saint gains a Sin Marker. */
    private fun totemicSin(m: ModelState) {
        if ("DEMONIC" !in m.def.keywords) return
        if (saintsWith("totemic").any { it.side == m.side && it.id != m.id && near(it, m) }) { m.sin++; note("Totemic: ${name(m)} gains a Sin Marker (${m.sin})") }
    }
    /** PILGRIM models without ELITE (and Envious Yoke Fiends) must end a Dash as close as possible to an enemy that was visible when it began. */
    fun pilgrimBound(m: ModelState) = "PILGRIM" in m.def.keywords && "ELITE" !in m.def.keywords
    fun dashCells(m: ModelState, allowance: Int, cells: Set<Pos> = moveCells(m, allowance)): Set<Pos> {
        // Envious (Envy, p.28): a Yoke Fiend without a Restraining Muzzle is bound in the same way.
        if (!pilgrimBound(m) && "envious" !in m.def.abilities) return cells
        val seen = enemiesOf(m).filter { board.hasLos(m.pos, it.pos) }
        if (seen.isEmpty() || cells.isEmpty()) return cells
        fun d(c: Pos) = seen.minOf { cheb(c, it.pos) }
        val best = cells.minOf { d(it) }
        return cells.filterTo(HashSet()) { d(it) == best }
    }
    /** NEGATE X from Battlekit or from the model's own keywords. */
    fun negates(t: ModelState, kw: String) = "NEGATE $kw" in t.def.keywords || data.gearOf(t.def).any { "NEGATE $kw" in it.tags }
    /** Agile (Lion of Jabir): +1 DICE to Risky Success Rolls for Climbing, Jumping, Diving Charges and Dashes. */
    fun agile(m: ModelState) = if ("agile" in m.def.abilities) 1 else 0
    fun isStrong(m: ModelState) = "STRONG" in m.def.keywords
    fun cost(m: ModelState) = data.totalCost(m.def)
    fun rangedWeapons(m: ModelState): List<WeaponDef> = if (m.def.ranged == null) emptyList() else
        data.weaponsOf(m.def).filter { it.kind == WeaponKind.RANGED }.distinctBy { it.id }
    fun meleeWeapons(m: ModelState): List<WeaponDef> = if (m.def.melee == null) emptyList() else data.weaponsOf(m.def).filter { it.kind == WeaponKind.MELEE } + deCoronate(m)
    /** Assault Drill or Reiver Legacy (one HEAVY melee weapon) and Battlefield Demolition (a Satchel Charge) ignore the HEAVY effect. */
    fun heavyIgnored(m: ModelState, w: WeaponDef): Boolean {
        if ("HEAVY" !in w.tags) return false
        if (("assault-drill" in m.def.abilities || "reiver-legacy" in m.def.abilities) && w.kind == WeaponKind.MELEE) return data.weaponsOf(m.def).first { it.kind == WeaponKind.MELEE && "HEAVY" in it.tags }.id == w.id
        return "battlefield-demolition" in m.def.abilities && w.id == "satchel-charge"
    }
    fun isHeavy(m: ModelState, w: WeaponDef) = "HEAVY" in w.tags && !isStrong(m) && !heavyIgnored(m, w)
    fun autoCount(w: WeaponDef): Int = w.tags.firstOrNull { it.startsWith("AUTOMATIC") }?.substringAfter(' ')?.toIntOrNull() ?: 1
    fun blastRadius(w: WeaponDef): Int = w.tags.firstOrNull { it.startsWith("BLAST") }?.substringAfter(' ')?.toIntOrNull() ?: 0
    fun fireteamOf(m: ModelState): String? = m.def.abilities.firstNotNullOfOrNull { a -> data.rules[a]?.tags?.firstOrNull { it.startsWith("FIRETEAM:") }?.removePrefix("FIRETEAM:") }
    fun concentrated(a: ModelState, t: ModelState): Boolean = fireteamOf(a)?.let { team -> t.teamHits[team]?.let { it != a.id } } == true
    private fun coverKeyword(m: ModelState) = m.fortified || data.gearOf(m.def).any { "COVER" in it.tags }
    /** Onward Christian Soldiers: friendly NEW ANTIOCH models within 8" of a Trench Cleric have NEGATE FEAR. */
    private fun onwardAura(m: ModelState) = "NEW ANTIOCH" in m.def.keywords &&
        models.any { it.side == m.side && it.status != Status.OUT && "onward-christian-soldiers" in it.def.abilities && cheb(it.pos, m.pos) <= 8 }
    /** Machine Armour halves the Charge Bonus (D3); Celtic Machine Armour (Kingdom of Alba) keeps the full D6. */
    private fun bulkyCharge(m: ModelState) = data.gearOf(m.def).any { "BULKY" in it.tags } && "celtic-machine-armour" !in m.def.abilities
    /** Bagpipes: friendly models within 8" of a model carrying them have NEGATE FEAR. */
    private fun bagpipesAura(m: ModelState) =
        models.any { it.side == m.side && it.status != Status.OUT && it.onTable && cheb(it.pos, m.pos) <= 8 && data.gearOf(it.def).any { g -> "BAGPIPES" in g.tags } }
    private fun holyWater(m: ModelState) = data.gearOf(m.def).any { "HOLY WATER" in it.tags }
    fun isAssault(w: WeaponDef) = "ASSAULT" in w.tags
    fun noChargeBonus(m: ModelState) = !isStrong(m) && data.weaponsOf(m.def).any { "HEAVY" in it.tags && !heavyIgnored(m, it) }
    fun cleaveCount(w: WeaponDef, m: ModelState? = null): Int =
        if (m != null && ((w.id == "teeth-and-claws" && "cleave-upgrade" in m.def.abilities) || (w.id == "pummelling-blows" && "formula-additional-arm" in m.def.gear))) 2
        else w.tags.firstOrNull { it.startsWith("CLEAVE") }?.substringAfter(' ')?.toIntOrNull() ?: 1
    /** The side whose Moves and Dashes can be split into several steps (the human seat); -1 for none. */
    var multiStepSide = -1
    private val multiStep get() = active?.side == multiStepSide
    /** Inches a Move (or a Dash) could still cover right now. */
    fun moveBudget(): Int { val m = active ?: return 0; return if (multiStep && act.moveOpen) act.moveLeft else if (!act.movedOrCharged) moveAllowance(m, act.standingUp) else 0 }
    fun dashBudget(): Int { val m = active ?: return 0; if (data.gearOf(m.def).any { it.id == "book-of-battle-prayers" }) return 0; return if (multiStep && act.dashOpen) act.dashLeft else if (!act.dashed) moveAllowance(m, act.standingUp).let { a -> if ("slow" in m.def.abilities) minOf(3, a) else a } else 0 }

    /** Indolent Elites (Gluttony, p.33): ELITE models of a Hungering Throne roll D3 for the Charge Bonus instead of D6. */
    fun indolent(m: ModelState) = sideHas(m.side, "starving-masses") && "ELITE" in m.def.keywords
    /** Every equally likely Charge Bonus the model can roll, in inches. */
    private fun chargeBonuses(m: ModelState): List<Int> {
        val die = if (indolent(m)) (1..3).toList().flatMap { listOf(it, it) } else (1..6).toList()   // D3 = D6 halved, rounded up
        return when {
            "charge-of-hatred" in m.def.abilities || noChargeBonus(m) -> listOf(0)
            bulkyCharge(m) -> (1..6).map { (it + 1) / 2 }
            "shock-charge" in m.def.abilities -> die.flatMap { a -> die.map { b -> maxOf(a, b) } }
            else -> die
        }
    }
    /** Chance that a charge along `plan` reaches its target: the Charge Bonus distribution of the model against the distance needed. */
    fun chargeChance(m: ModelState, plan: Plan): Double {
        val hatred = "charge-of-hatred" in m.def.abilities
        val bonuses = chargeBonuses(m)
        val standing = active?.id == m.id && act.standingUp
        val ok = bonuses.count { b -> var total = minOf(12, if (hatred) 12 else moveStat(m) + b); if (standing) total /= 2; total >= plan.cost }
        return ok.toDouble() / bonuses.size
    }

    /** The Movement Characteristic as it stands: the Wind Amulet's +3, Thunderbolt of Alamut's +2, the Sandstorm's -1. */
    fun moveStat(m: ModelState): Int = maxOf(0, m.def.move + (if (m.windActive) 3 else 0) + (if (hasKit(m, "thunderbolt-of-alamut")) 2 else 0) - (if (m.sandstorm) 1 else 0))
    fun hasKit(m: ModelState, id: String) = id in m.def.gear || id in m.def.abilities
    fun moveAllowance(m: ModelState, standing: Boolean = false) = if (standing && "relentless" !in m.def.abilities) moveStat(m) / 2 else moveStat(m)
    fun livingCount(side: Int) = models.count { it.side == side && it.alive }
    fun score(side: Int) = models.filter { it.side != side }.filter { !it.alive && !it.freed }.sumOf { cost(it) }

    /** True while an Off-Hand attack of a Fight ACTION is being resolved. */
    private var offHandNow = false
    /** The weapons a Fight ACTION can use: Melee Weapons, and PISTOLs (a single Ranged Attack within 1" in place of a Melee Attack). */
    fun fightWeapons(m: ModelState): List<WeaponDef> {
        val all = meleeWeapons(m) + (if (m.def.ranged == null) emptyList() else data.weaponsOf(m.def).filter { it.kind == WeaponKind.RANGED && "PISTOL" in it.tags && it.id !in m.usedUp })
        if (m.id != active?.id) return all
        // Alternative modes of one weapon (Tenderiser Maul) cannot both be used in the same Fight ACTION.
        val used = act.fightWeapons.flatMap { id -> data.weapon(id).tags.filter { it.startsWith("ALT-GROUP:") } }
        return all.filter { w -> w.tags.none { it in used } }
    }
    /** Would an attack with `w` now be the Off-Hand (second) attack of the Fight ACTION in progress? */
    /** Copies of this weapon the model carries that have not yet been used in the Fight ACTION in progress. */
    private fun copiesLeft(m: ModelState, w: WeaponDef) = (if (w.id == "de-coronate") 1 else data.weaponsOf(m.def).count { it.id == w.id }) - act.fightWeapons.count { it == w.id }
    private var resolvingFight = false
    fun fightOffHand(a: ModelState, w: WeaponDef): Boolean =
        a.id == active?.id && act.fightWeapons.isNotEmpty() && !act.fought && copiesLeft(a, w) > 0 && (w.kind == WeaponKind.MELEE || "PISTOL" in w.tags) &&
            "IGNORE OFF-HAND" !in a.def.keywords && "annihilator" !in a.def.abilities &&
            // an Additional Arm: only the last of its Melee Attacks is the Off-Hand one
            (!armMelee(a) || act.fightWeapons.size >= meleeWeapons(a).size - 1)

    /**
     * Human Hands with an Additional Arm (House of Wisdom, Sultanate p.25): a Takwin Homunculus with more than one Melee Weapon makes 1 Melee Attack with each
     * (even a CLEAVE one), the Off-Hand modifier on the last; with more than one Ranged Weapon its Shoot ACTION makes 1 Ranged Attack with each of up to two
     * of them (even an AUTOMATIC one), one after the other.
     */
    private fun extraArm(m: ModelState) = "formula-human-hands" in m.def.gear && "formula-additional-arm" in m.def.gear
    private fun armMelee(m: ModelState) = extraArm(m) && meleeWeapons(m).size > 1
    private fun armRanged(m: ModelState) = extraArm(m) && rangedWeapons(m).count { "GRENADE" !in it.tags } > 1
    /** May `w` be fired as the second weapon of the Shoot ACTION just taken? */
    private fun secondGun(m: ModelState, w: WeaponDef) = armRanged(m) && act.shootOpen && act.shots == 1 && w.id != act.lastShot && "GRENADE" !in w.tags

    /** Proud Standard: a friendly Troop Flag bearer who is neither Down nor Out of Action lowers every friendly Critical Success roll by 1 (Pride, compendium p.18). */
    fun proudStandard(side: Int): Boolean = sideHas(side, "proud-standard") &&
        models.any { it.side == side && it.onTable && it.alive && it.status != Status.DOWN && it.def.gear.any { g -> g == "troop-flag-pride" || g == "troop-flag" } }

    /** The reasons a Critical Success is easier for this attack: Proud Standard, and the Vivisector's Pain Amplifier (1 per Blood Marker next to the target). */
    private fun critParts(a: ModelState, w: WeaponDef, t: ModelState): List<Pair<String, Int>> = buildList {
        if (proudStandard(a.side)) add("Proud Standard" to 1)
        if (w.id == "vivisector" && t.blood > 0) add("Pain Amplifier: ${t.blood} Blood Marker(s) on the target" to t.blood)
    }

    /** `infernoPaid`: the Sin Markers paid for a Burning Inferno (its AP and IGNORE ARMOUR depend on them); the cast being resolved by default, any number for a preview. */
    fun attackContext(a: ModelState, w: WeaponDef, t: ModelState, aPos: Pos = a.pos, tPos: Pos = t.pos, charged: Boolean = a.chargedThisTurn, dive: Boolean = a.divingBonus && w.kind == WeaponKind.MELEE, infernoPaid: Int = infernoCost): AttackContext {
        val ranged = w.kind == WeaponKind.RANGED
        val long = ranged && w.range != null && cheb(aPos, tPos) * 2 > w.range
        val parts = buildList<Pair<String, Int>> {
            if (lustfulPenalty(a) != 0) add("Lustful (a Yoke Fiend and its friends outnumber the attacker's side nearby)" to -1)
            if (leechPenalty(a) != 0) add("Leeching Presence (a Desecrated Saint touches the same terrain piece)" to -1)
            // Slothful (Sloth, p.39): +1 DICE on Melee and Ranged Attacks against a target that has Activated this Turn.
            if ("slothful" in a.def.abilities && t.activated) add("Slothful: the target has Activated this Turn" to 1)
            // Tawdry Finery, Most Conspicuous (Gluttony, p.35): -1 DICE on Ranged Attacks against a friend of the wearer within 3" of it (the wearer itself is not counted, as with Queen's Bones).
            if (ranged && models.any { it.side == t.side && it.id != t.id && it.onTable && it.alive && cheb(it.pos, tPos) <= 3 && data.gearOf(it.def).any { g -> g.id == "tawdry-finery" } }) add("Tawdry Finery: the target stands within 3\" of one" to -1)
            // Petty Noble (Envy, p.28): +1 DICE on attacks by a Hell Knight holding 3 or more Sin Markers.
            if ("petty-noble" in a.def.abilities && a.sin >= 3) add("Petty Noble: 3 or more Sin Markers" to 1)
            // Greedy (Greed, p.20): -1 DICE on every attack while another friendly model is within 3".
            if ("greedy" in a.def.abilities && models.any { it.side == a.side && it.id != a.id && it.onTable && it.alive && cheb(it.pos, aPos) <= 3 }) add("Greedy (a friendly model within 3\")" to -1)
            // Queen's Bones (Greed, p.23): +1 DICE against a model worth the Weregild Threshold or more, from a model within 1" of a carrier.
            if (aboveThreshold(t) && models.any { it.side == a.side && it.id != a.id && it.onTable && it.alive && "queens-bones" in it.def.gear && near(it, a) }) add("Queen's Bones: Indentured Computation (target worth ${thresholdFor(t)} or more)" to 1)
            if (!ranged) {
                if (wrathAura(a) != 0) add("Seething Heat (Desecrated Saint within 8\")" to wrathAura(a))
                if (gloryLost(a) != 0) add("Glory Lost: friendly Yoke Fiends hold 3+ Sin Markers" to gloryLost(a))
                if (a.id == active?.id && act.snapTarget == t.id) add("Snap Shut (Jaws of Iron)" to 1)
            }
            if (!ranged && "chewa" in a.def.abilities) {
                val friends = models.count { it.side == a.side && it.id != a.id && it.onTable && cheb(it.pos, tPos) <= clearance(it, t) }
                if (friends > 0) add("Chewa: ${minOf(2, friends)} other friendly model(s) within 1\" of the target" to minOf(2, friends))
            }
            if (!ranged && t.id == retreatingId && "hit-and-run" in t.def.abilities) add("Hit & Run Tactics: the target is making a Retreat" to -1)
            if (ranged && a.id == active?.id && act.aimed) add("Aim ACTION" to 2)
            // Lightbringer Rifle, Pride Comes Before the Fall (Pride, p.18): +3 DICE against a target standing at least 2" higher than the shooter.
            if (w.id == "lightbringer-rifle" && board.groundAt(tPos) - board.groundAt(aPos) >= 2) add("Pride Comes Before the Fall (target at least 2\" higher)" to 3)
            // Elevated position (rulebook p.21): +1 DICE when the shooter's base is at least 3" higher than the target's.
            if (ranged && board.groundAt(aPos) - board.groundAt(tPos) >= 3)
                if ("marksmanship-iron-wall" in a.def.abilities) add("Elevated position (3\" or more above the target), Marksmanship of the Iron Wall (+2 instead of +1)" to 2)
                else add("Elevated position (3\" or more above the target)" to 1)
            // Siege Jezzail Teams (Defenders of the Iron Wall): +1 DICE with a Siege Jezzail while a friendly model stands within 1" of the shooter.
            if (ranged && w.id == "siege-jezzail" && "siege-jezzail-teams" in a.def.abilities && models.any { it.side == a.side && it.id != a.id && it.onTable && it.alive && near(it, a) }) add("Siege Jezzail Teams (a friendly model within 1\")" to 1)
        }
        return AttackContext(
            attackerId = a.def.key, weaponId = w.id, defenderId = t.def.key,
            range = if (long) RangeBand.LONG else RangeBand.SHORT,
            targetInCover = board.targetInCover(aPos, tPos, if (baseSizes) t.def.baseMm else 25) || coverKeyword(t),   // Cover (ranged) / Defended Obstacle (melee)
            targetDown = t.status == Status.DOWN, targetActivated = t.activated, attackerCharged = charged, divingCharge = dive,
            hitAdjust = parts.sumOf { it.second }, hitParts = parts, critParts = critParts(a, w, t), armourNegated = lustNegates(t),
            targetLiving = "DEMONIC" !in t.def.keywords && "BLACK GRAIL" !in t.def.keywords, negateFearAura = !ranged && (onwardAura(a) || bagpipesAura(a)),
            profile = w.takeIf { it.id !in data.weapons },
            enforceLoadout = w.id != "burning-inferno" && w.id != "fools-reward-attack" && w.id != "de-coronate" && w.id != "hellfire-spit",
            offHand = a.id == active?.id && (if (resolvingFight) offHandNow else (offHandNow || fightOffHand(a, w))),
            forceArmourPiercing = (w.id == "burning-inferno" && infernoPaid >= 2) || crushedPlate(a, w, t) || (!ranged && "greedy" in a.def.abilities && aboveThreshold(t)),
            injParts = (if (!ranged && "gluttonous" in a.def.abilities && (t.status == Status.DOWN || t.def.baseMm < a.def.baseMm)) listOf("Gluttonous: the target is Down or on a smaller base" to 1) else emptyList()) +
                (if (w.id == "herodic-hammer" && (ducatValue(t) ?: Int.MAX_VALUE) < (ducatValue(a) ?: 0)) listOf("Herodic Hammer: Beneath Me (target worth less than the attacker)" to 1) else emptyList()) +
                (if (w.id == "de-coronate" && ("ELITE" in t.def.keywords || t.def.baseMm >= a.def.baseMm)) listOf("De-Coronate: the target is ELITE or on an equal or larger base" to 2) else emptyList()),
            extraEffects = (if (w.id == "lying-knife") mercurial?.effects ?: emptyList() else emptyList()) +
                (if (t.activated && (w.id == "desidian-matchlock" || w.id == "desidian-matchlock-melee")) listOf(tc.engine.data.Effect(tc.engine.data.Stat.INJ_MOD, 1)) else emptyList()),
            extraEffectsLabel = if (w.id.startsWith("desidian-matchlock")) "Half-Cocked (Desidian Matchlock): the target has Activated this Turn" else "Mercurial Blade",
            forceIgnoreArmour = (w.id == "burning-inferno" && infernoPaid >= 3) || (w.id == "iron-maiden-flail" && a.crushed),
        )
    }

    /** Taedium Operandi: this attacker may still make its once-per-Activation swap (a Sloth warband's active DEMONIC model with room for the Sin Markers). */
    private fun taediumOffered(a: ModelState) = a.id == active?.id && !act.taediumDone && "DEMONIC" in a.def.keywords && a.sin < 6 && sideHas(a.side, "taedium-operandi")
    /** The default answer to Taedium Operandi: take the Sin Markers only when the roll is very likely to pass (a failure ends the Activation). */
    fun autoTaedium(m: ModelState, sin: Int, chance: Double): Boolean = chance >= (if (sin >= 2) 0.72 else 0.8)
    /**
     * Taedium Operandi (Sloth, compendium p.39): once per Activation, when a friendly DEMONIC model would make a Success Roll, the roll can become a Risky Success Roll
     * and 1 Sin Marker (2 if the model is ELITE) is placed next to it. Declining keeps the offer for the next roll. A roll that is already Risky is not offered.
     * Returns true when the roll has become Risky; the caller rolls it and reports the outcome to [taediumOutcome].
     */
    private fun taediumSwap(m: ModelState, what: String, dice: Int, alreadyRisky: Boolean = false): Boolean {
        if (alreadyRisky || lanxRisky(m) || !taediumOffered(m)) return false
        val gain = minOf(if ("ELITE" in m.def.keywords) 2 else 1, 6 - m.sin)
        if (gain <= 0 || choosers[m.side]?.taediumOperandi(this, m, what, gain, SuccessRoll.passChance(dice).toDouble()) != true) return false
        act.taediumDone = true; m.sin += gain
        note("  Taedium Operandi: ${name(m)}'s Success Roll for $what is Risky; $gain Sin Marker(s) placed next to it (${m.sin})")
        return true
    }
    /** The outcome of a roll that Taedium Operandi made Risky: a failure ends the Activation, a success counts toward Risk It All. */
    private fun taediumOutcome(m: ModelState, swapped: Boolean, ok: Boolean) {
        if (!swapped || m.id != active?.id) return
        if (ok) { if (++m.riskySuccesses >= 2) deed(m.side, "Risk It All") }
        else { riskyFailed = true; act.ended = true; note("  Taedium Operandi: the failed Risky roll ends ${name(m)}'s activation") }
    }
    /** Weltschmerz Weave (Shroud of Balak): no Dash ACTIONS. */
    fun noDash(m: ModelState) = data.gearOf(m.def).any { it.id == "shroud-of-balak" }
    /** Crushed Plate (Wrath, p.38): once the first Melee Attack of the Activation used the Ruinous Pernach, later ones at the same target have ARMOUR PIERCING. */
    private fun crushedPlate(a: ModelState, w: WeaponDef, t: ModelState) =
        w.kind == WeaponKind.MELEE && a.id == active?.id && act.meleeAttacks > 0 && act.firstMelee == "ruinous-pernach" && act.firstMeleeTarget == t.id

    // ---------- pathing ----------
    /** A route: the cells entered after the start, the cumulative movement spent on each, and whether it ends in a Diving Charge. */
    class Plan(val cells: List<Pos>, val cum: List<Int>, val dive: Boolean = false) {
        val cost get() = cum.lastOrNull() ?: 0
    }

    private class Node(val pos: Pos, val cost: Int, val risk: Int, val len: Int = 0)
    /** `transit` are cells the route may pass through but not stop on (a friendly model stands there). */
    private class Search(val cost: Map<Pos, Int>, val risk: Map<Pos, Int>, val parent: Map<Pos, Pos>, val flyFrom: Pos? = null, val transit: Set<Pos> = emptySet()) {
        /** Cells a model can end its move on, with what it costs to get there. */
        val dest: Map<Pos, Int> get() = if (transit.isEmpty()) cost else cost.filterKeys { it !in transit }
    }

    /**
     * Trench walls up to 3" high are treated as Open terrain (rulebook p.19): a step between a TRENCH cell and the ground beside it that rises or
     * drops no more than 3" is an ordinary move, with no climb, no Falling roll and no extra movement.
     */
    fun trenchWall(from: Pos, to: Pos) = (board.at(from) == Terrain.TRENCH || board.at(to) == Terrain.TRENCH) && Math.abs(board.heightAt(to) - board.heightAt(from)) <= 3
    /** A step up of more than 1" is a sheer surface to Climb (a trench wall of up to 3" is not one). */
    fun climbs(from: Pos, to: Pos) = board.heightAt(to) - board.heightAt(from) > 1 && !trenchWall(from, to)
    fun drop(from: Pos, to: Pos) = board.heightAt(from) - board.heightAt(to)
    /** A step down of 3" or more counts as Falling (a trench wall does not). */
    fun falls(from: Pos, to: Pos) = drop(from, to) >= 3 && !trenchWall(from, to)

    /** NEGATE DIFFICULT TERRAIN: the Desecrated Saint, and the unmuzzled Yoke Fiends of the Wrath variant (Wrathful). */
    fun negatesDifficult(m: ModelState) = "NEGATE DIFFICULT TERRAIN" in m.def.keywords || "wrathful" in m.def.abilities

    /** Movement spent entering `to`: difficult ground costs double (also swamp water, which is Dangerous too), a climb costs its height. */
    fun stepCost(from: Pos, to: Pos): Int {
        val t = board.at(to)
        val pm = pathMover
        var base = if (board.isDifficult(to) && !(pm != null && negatesDifficult(pm))) 2 else 1
        if (pm != null && (t == Terrain.OPEN || t == Terrain.DANGEROUS) && saintsWith("daemonium-meridianum").any { it.side != pm.side && cheb(it.pos, to) <= 6 }) base = 2
        // Part a Path (Gluttony, p.35): a piece the Ostentatious Ornamentation touches is Difficult for enemies and Open for friends of the bearer.
        if (pm != null) for ((bearer, cells) in partedPaths()) if (to in cells) base = if (bearer.side != pm.side) 2 else 1
        val up = board.heightAt(to) - board.heightAt(from)
        return if (climbs(from, to)) maxOf(base, up) else base
    }

    /** How many Risky Success Rolls or Falls the step is likely to cost (used to break ties and by the AI). */
    private fun stepRisk(from: Pos, to: Pos): Int =
        (if (climbs(from, to)) 1 else 0) + (if (board.dangerous(to) && !board.dangerous(from)) 1 else 0) + (if (falls(from, to)) 1 else 0)

    /** Cheapest routes by movement spent (ties: fewest risks, then position, so results are deterministic). */
    private fun dijkstra(start: Pos, budget: Int, canStep: (Pos, Pos) -> Boolean, stopAt: (Pos) -> Boolean = { false }): Search {
        val cost = HashMap<Pos, Int>(); val risk = HashMap<Pos, Int>(); val parent = HashMap<Pos, Pos>(); val len = HashMap<Pos, Int>()
        val done = HashSet<Pos>()
        val pq = java.util.PriorityQueue<Node>(compareBy<Node>({ it.cost }, { it.risk }, { it.len }, { it.pos.y }, { it.pos.x }))
        cost[start] = 0; risk[start] = 0; len[start] = 0; pq.add(Node(start, 0, 0, 0))
        while (pq.isNotEmpty()) {
            val n = pq.poll()
            if (!done.add(n.pos)) continue
            if (n.pos != start && stopAt(n.pos)) continue
            for (q in board.neighbors(n.pos)) {
                if (q in done || !canStep(n.pos, q)) continue
                val nc = n.cost + stepCost(n.pos, q)
                if (nc > budget) continue
                val nr = n.risk + stepRisk(n.pos, q)
                val nl = n.len + (if (q.x != n.pos.x && q.y != n.pos.y) 1414 else 1000)   // straight-line length: among equally cheap routes the most direct wins
                val oc = cost[q]
                if (oc == null || nc < oc || (nc == oc && (nr < risk.getValue(q) || (nr == risk.getValue(q) && nl < len.getValue(q))))) {
                    cost[q] = nc; risk[q] = nr; len[q] = nl; parent[q] = n.pos; pq.add(Node(q, nc, nr, nl))
                }
            }
        }
        return Search(cost, risk, parent)
    }

    private fun planTo(start: Pos, goal: Pos, sr: Search): Plan {
        if (sr.flyFrom != null) {
            // FLYING: the path is measured through the air, a straight line.
            val line = board.line(start, goal).drop(1)
            return Plan(line, line.indices.map { it + 1 })
        }
        val cells = ArrayList<Pos>(); var c = goal
        while (c != start) { cells += c; c = sr.parent.getValue(c) }
        cells.reverse()
        return Plan(cells, cells.map { sr.cost.getValue(it) })
    }

    private fun walkable(p: Pos, m: ModelState? = null) = board.passable(p) && (if (m == null) !occupied(p) else !crowded(p, m))

    /** FLYING models measure moves through the air: every free battlefield cell within the allowance is reachable at its straight-line distance. */
    fun isFlying(m: ModelState) = "FLYING" in m.def.keywords

    private fun flightSearch(m: ModelState, allowance: Int, keepOffEnemies: Boolean): Search {
        val enemies = if (keepOffEnemies) enemiesOf(m) else emptyList()
        val cost = HashMap<Pos, Int>()
        cost[m.pos] = 0
        for (dx in -allowance..allowance) for (dy in -allowance..allowance) {
            val c = Pos(m.pos.x + dx, m.pos.y + dy)
            if (c == m.pos || !board.inBounds(c) || !walkable(c, m)) continue
            if (enemies.any { e -> touch(c, m, e) }) continue
            cost[c] = maxOf(Math.abs(dx), Math.abs(dy))
        }
        return Search(cost, emptyMap(), emptyMap(), flyFrom = m.pos)
    }

    private fun moveSearch(m: ModelState, allowance: Int): Search {
        if (isFlying(m)) return flightSearch(m, allowance, keepOffEnemies = true)
        val enemies = enemiesOf(m)
        pathMover = m
        // models move through friendly models (they just cannot stop on one); enemies stay in the way
        val sr = dijkstra(m.pos, allowance, { _, to -> board.passable(to) && !crowded(to, m) { it.side != m.side } && enemies.none { e -> touch(to, m, e) } })
        return Search(sr.cost, sr.risk, sr.parent, null, sr.cost.keys.filter { it != m.pos && crowded(it, m) }.toSet())
    }

    private fun retreatSearch(m: ModelState, allowance: Int): Search { if (isFlying(m)) return flightSearch(m, allowance, keepOffEnemies = false); pathMover = m
        val sr = dijkstra(m.pos, allowance, { _, to -> board.passable(to) && !crowded(to, m) { it.side != m.side } })
        return Search(sr.cost, sr.risk, sr.parent, null, sr.cost.keys.filter { it != m.pos && crowded(it, m) }.toSet()) }

    /** Cells the model can Move to (cannot enter within 1" of an enemy). */
    fun moveCells(m: ModelState, allowance: Int): Set<Pos> = moveSearch(m, allowance).dest.keys - m.pos

    fun retreatCells(m: ModelState, allowance: Int): Set<Pos> {
        val enemies = enemiesOf(m)
        if (enemies.any { e -> near(e, m) && (data.weaponsOf(e.def).any { it.id == "tormentor-chain" } || "barbed-embrace" in e.def.abilities) }) return emptySet()   // Deadly Embrace / Barbed Embrace
        return retreatSearch(m, allowance).dest.keys.filter { it != m.pos && enemies.none { e -> touch(it, m, e) } }.toSet()
    }

    /** The route a Move or Retreat to `to` would take. */
    fun movePlan(m: ModelState, to: Pos, retreat: Boolean = false, budget: Int? = null): Plan? {
        val allowance = budget ?: moveAllowance(m, act.standingUp)
        val sr = if (retreat) retreatSearch(m, allowance) else moveSearch(m, allowance)
        return if (to in sr.dest && to != m.pos) planTo(m.pos, to, sr) else null
    }

    /**
     * Movement spent to reach every cell a model standing at `from` could reach, by the engine's own movement search (difficult ground, climbs,
     * impassable cells), for the map validator. `safeOnly` also forbids Dangerous ground, climbs of more than 1" and falls; `allowed` limits the
     * cells that may be entered (used to test the width of openings for big bases).
     */
    fun probeReach(m: ModelState, budget: Int = 999, safeOnly: Boolean = false, allowed: (Pos) -> Boolean = { true }): Map<Pos, Int> {
        pathMover = m
        return dijkstra(m.pos, budget, { f, to -> board.passable(to) && allowed(to) && (!safeOnly || (!climbs(f, to) && !falls(f, to) && !board.dangerous(to))) }).cost
    }

    /** Move destinations (with routes) for any model, not just the active one. */
    fun allMovePlansFor(m: ModelState): Map<Pos, Plan> {
        val sr = moveSearch(m, m.def.move)
        return (sr.dest.keys - m.pos).associateWith { planTo(m.pos, it, sr) }
    }

    /** Every reachable Move destination with its route (one search, for the AI). */
    fun allMovePlans(m: ModelState): Map<Pos, Plan> {
        val sr = moveSearch(m, moveAllowance(m, act.standingUp))
        return (sr.dest.keys - m.pos).associateWith { planTo(m.pos, it, sr) }
    }

    /** Risky rolls and falls along a plan, for the AI's estimate. */
    fun planHazards(m: ModelState, plan: Plan): List<Pair<Pos, Pos>> {
        if (isFlying(m)) return if (plan.cells.isNotEmpty() && board.dangerous(plan.cells.last()) && !board.dangerous(m.pos)) listOf((plan.cells.getOrNull(plan.cells.size - 2) ?: m.pos) to plan.cells.last()) else emptyList()
        val out = ArrayList<Pair<Pos, Pos>>(); var from = m.pos; var danger = board.dangerous(from)
        for (c in plan.cells) {
            if (climbs(from, c) || falls(from, c) || (board.dangerous(c) && !danger)) out += from to c
            if (board.dangerous(c)) danger = true
            from = c
        }
        return out
    }

    /**
     * Shortest charge route (cells after the start, ending in contact with the target), or null. Charges cannot climb
     * and avoid Dangerous ground. With `dive` the last step must be a drop of 3" or more (a Diving Charge).
     */
    fun chargePlan(m: ModelState, t: ModelState, dive: Boolean = false, maxSteps: Int = 12): Plan? {
        if (near(m, t)) return null
        if (isFlying(m)) {
            // A flying charge goes straight through the air to the nearest free cell touching the target, and cannot pass within 1" of another enemy.
            if (dive) return null
            val others = enemiesOf(m).filter { it.id != t.id && !envyBlocks(m, it) }   // Maw of Comparison: enemies with a friend within 1" are not interposing
            val goals = ring(t.pos, clearance(m, t)).filter { walkable(it, m) && !board.dangerous(it) && others.none { e -> touch(it, m, e) } && cheb(m.pos, it) <= maxSteps }
            for (g in goals.sortedWith(compareBy({ cheb(m.pos, it) }, { it.y }, { it.x }))) {
                val line = board.line(m.pos, g).drop(1)
                if (line.dropLast(1).any { c -> others.any { e -> touch(c, m, e) } }) continue
                return Plan(line, line.indices.map { it + 1 })
            }
            return null
        }
        // Interposing Enemy Models (rulebook p.18): a charge may not take a route that passes within 1" of a different enemy. The nearest enemy can be charged
        // by going round the others; any other target must be reachable by a shortest route that stays clear of them, otherwise the enemy in the way is the one to charge.
        val around = chargeSearch(m, t, dive, maxSteps, avoid = true)
        val nearest = enemiesOf(m).all { e -> e.id == t.id || envyBlocks(m, e) || cheb(m.pos, t.pos) <= cheb(m.pos, e.pos) }
        if (nearest) return around
        val straight = chargeSearch(m, t, dive, maxSteps, avoid = false) ?: return null
        return if (around != null && around.cost <= straight.cost) around else null
    }

    /** The other enemies within 1" of the shortest route to `t`, ignoring them: the ones that stand in the way and must be charged instead (empty if `t` is out of reach). */
    fun interposers(m: ModelState, t: ModelState, maxSteps: Int = 12): List<ModelState> {
        if (isFlying(m)) return emptyList()
        val plan = chargeSearch(m, t, false, maxSteps, avoid = false) ?: return emptyList()
        return enemiesOf(m).filter { e -> e.id != t.id && !envyBlocks(m, e) && plan.cells.any { c -> touch(c, m, e) } }
    }

    /** The charge route to `t` (see [chargePlan]); with `avoid` the route may not come within 1" of any other enemy. */
    private fun chargeSearch(m: ModelState, t: ModelState, dive: Boolean, maxSteps: Int, avoid: Boolean): Plan? {
        pathMover = m
        val others = enemiesOf(m).filter { it.id != t.id && !envyBlocks(m, it) }
        val ok = { to: Pos -> board.passable(to) && !crowded(to, m) { it.side != m.side } && (!avoid || others.none { e -> touch(to, m, e) }) && !board.dangerous(to) }
        val sr = dijkstra(m.pos, maxSteps, { from, to -> ok(to) && !climbs(from, to) && !falls(from, to) }, stopAt = { touch(it, m, t) })
        if (!dive) {
            val goal = sr.cost.filterKeys { touch(it, m, t) && !crowded(it, m) && (!avoid || others.none { e -> touch(it, m, e) }) }.minWithOrNull(compareBy({ it.value }, { it.key.y }, { it.key.x }))?.key ?: return null
            return planTo(m.pos, goal, sr)
        }
        var best: Triple<Pos, Pos, Int>? = null
        for ((n, c) in sr.cost) {
            if (touch(n, m, t)) continue
            for (g in board.neighbors(n)) {
                if (!touch(g, m, t) || !ok(g) || crowded(g, m) || drop(n, g) < 3) continue
                val total = c + stepCost(n, g)
                if (total > maxSteps) continue
                if (best == null || total < best.third || (total == best.third && (g.y < best.second.y || (g.y == best.second.y && g.x < best.second.x)))) best = Triple(n, g, total)
            }
        }
        val (n, g, _) = best ?: return null
        val head = if (n == m.pos) Plan(emptyList(), emptyList()) else planTo(m.pos, n, sr)
        return Plan(head.cells + g, head.cum + (head.cost + stepCost(n, g)), dive = true)
    }

    /**
     * The Charge rule lets a model that has reached its target carry on, as long as it stays in contact with the target
     * and finishes within 1" of another enemy. These are the cells it can finish on with `spare` inches of movement left
     * after the first contact at `from`. Passing near other enemies on the way is allowed (the interposing-enemy limit
     * applies only before contact); climbs, drops of 3" or more and Dangerous ground stay out, as for the rest of a charge.
     */
    fun chargeWraps(m: ModelState, t: ModelState, from: Pos, spare: Int): List<WrapOption> {
        if (spare <= 0 || isFlying(m)) return emptyList()
        val others = enemiesOf(m).filter { it.id != t.id }
        if (others.isEmpty()) return emptyList()
        pathMover = m
        val ok = { to: Pos -> board.passable(to) && !crowded(to, m) { it.side != m.side } && touch(to, m, t) && !board.dangerous(to) }
        val sr = dijkstra(from, spare, { f, to -> ok(to) && !climbs(f, to) && !falls(f, to) })
        val out = ArrayList<WrapOption>()
        for ((c, cost) in sr.cost) {
            if (c == from || cost > spare || crowded(c, m)) continue
            val near = others.filter { touch(c, m, it) }
            if (near.isEmpty()) continue
            out += WrapOption(c, planTo(from, c, sr).cells, cost, near.map { it.id })
        }
        return out.sortedWith(compareBy({ it.cost }, { it.to.y }, { it.to.x }))
    }

    // ---------- SKIRMISHER (Rulebook V1.1, Keywords Glossary) ----------
    // "If an enemy model selects a friendly model with this Keyword as the target of a charge, you can choose to evade with your model before the charge
    // move is made, as long as your model is not within 1" of an enemy model. When a model evades, roll a D3 and move the model that many inches. It must
    // finish this move more than 1" away from all enemy models. If the move results in there being an interposing model between the evading model and the
    // model that is making the charge, then the charging model must choose the interposing model as the target for its charge."
    // "That many inches" is read as a move of up to that length. A Down model cannot be moved for any reason, so it cannot evade.

    fun canEvade(t: ModelState): Boolean = "SKIRMISHER" in t.def.keywords && t.onTable && t.alive && !t.inside && t.status == Status.ACTIVE &&
        enemiesOf(t).none { it.onTable && near(it, t) }

    /** The cells an evading model can finish on with a move of up to `inches`, its own cell included. The route stays more than 1" from enemies and never climbs, falls, or meets Dangerous ground or a mine. */
    fun evadeCells(t: ModelState, inches: Int): List<Pos> {
        pathMover = t
        val foes = enemiesOf(t).filter { it.onTable }
        val ok = { to: Pos -> board.passable(to) && !crowded(to, t) { it.side != t.side } && foes.none { touch(to, t, it) } && !board.dangerous(to) && mines.none { mine -> mine.cells.any { cheb(it, to) <= 1 } } }
        val sr = dijkstra(t.pos, inches, { from, to -> ok(to) && !climbs(from, to) && !falls(from, to) })
        return (listOf(t.pos) + sr.cost.filter { (c, cost) -> c != t.pos && cost <= inches && !crowded(c, t) }.keys).sortedWith(compareBy({ it.y }, { it.x }))
    }

    /** Whom a charge selected on `t` has to go for now that `t` may have moved, and by which route (null if there is no route at all). */
    private fun chargeAfterEvade(m: ModelState, t: ModelState): Pair<ModelState, Plan?> {
        chargePlan(m, t, maxSteps = EVADE_SEARCH)?.let { return t to it }
        val inTheWay = interposers(m, t, EVADE_SEARCH).filter { !envyBlocks(m, it) }.sortedWith(compareBy({ cheb(m.pos, it.pos) }, { it.id }))
        for (x in inTheWay) chargePlan(m, x)?.let { return x to it }
        // nobody to switch to: the charge still heads for its target and falls short
        return t to (chargeSearch(m, t, false, EVADE_SEARCH, avoid = true) ?: chargeSearch(m, t, false, EVADE_SEARCH, avoid = false))
    }

    /** Chance that `m`'s charge still reaches `t` if `t` finishes its evade on `cell` (none if somebody else ends up in the way). */
    private fun reachIfEvadingTo(m: ModelState, t: ModelState, cell: Pos): Double {
        val home = t.pos
        t.pos = cell
        try {
            val (target, plan) = chargeAfterEvade(m, t)
            return if (target !== t || plan == null) 0.0 else chargeChance(m, plan)
        } finally { t.pos = home }
    }

    /**
     * The default destination: where the charger is least likely to arrive, then the farthest from it. Only a handful of cells are tried (the farthest ones, and
     * the farthest of those beside a friend, which may end up in the way): the AI asks this for every charge it considers.
     */
    fun autoEvadeCell(m: ModelState, t: ModelState, options: List<Pos>): Pos {
        val far = options.sortedWith(compareBy({ -cheb(m.pos, it) }, { it.y }, { it.x }))
        val friends = alliesOf(t).filter { it.onTable }
        val tried = (far.take(EVADE_FAR_CELLS) + far.filter { c -> friends.any { cheb(c, it.pos) <= 3 } }.take(EVADE_SCREEN_CELLS)).distinct()
        val chance = tried.associateWith { reachIfEvadingTo(m, t, it) }
        return tried.minWith(compareBy<Pos>({ chance.getValue(it) }, { -cheb(m.pos, it) }, { it.y }, { it.x }))
    }

    /** Chance that `m`'s charge reaches `t` given that `t` evades by the default choice: averaged over the D3. */
    fun chanceAfterEvade(m: ModelState, t: ModelState): Double = (1..3).sumOf { d -> reachIfEvadingTo(m, t, autoEvadeCell(m, t, evadeCells(t, d))) } / 3.0

    /**
     * The chance that `m`'s charge reaches `t` if `t` is expected to evade it, or null if it is expected to stand. The default choice: evade a charger that is the
     * stronger fighter, when that really lowers its chance of arriving. A model holding a scoring objective stays.
     */
    fun evadeOdds(m: ModelState, t: ModelState): Double? {
        if (!canEvade(t)) return null
        if (scenario.vpPerObjectiveEachTurn > 0 && scenario.objectives.any { t.pos in board.objectiveArea(it) }) return null
        fun threat(a: ModelState, d: ModelState, charged: Boolean) = meleeWeapons(a).maxOfOrNull { cache.get(attackContext(a, it, d, charged = charged)).second.pDownOrWorse.toDouble() } ?: 0.0
        if (threat(m, t, true) <= threat(t, m, false)) return null
        val plan = chargePlan(m, t) ?: chargePlan(m, t, dive = true) ?: return null
        val after = chanceAfterEvade(m, t)
        return if (chargeChance(m, plan) - after >= 0.15) after else null
    }

    fun autoEvade(m: ModelState, t: ModelState): Boolean = evadeOdds(m, t) != null

    /** Whether `t` is expected to evade a charge by `m`. */
    fun willEvade(m: ModelState, t: ModelState): Boolean = evadeOdds(m, t) != null

    /** The chance that a charge declared on `t` along `plan` reaches it, an expected evade included. */
    fun chargeOdds(m: ModelState, t: ModelState, plan: Plan): Double = evadeOdds(m, t) ?: chargeChance(m, plan)

    /** Lets `t` evade if it can and wants to; returns whether it did. */
    private fun tryEvade(m: ModelState, t: ModelState, rng: Rng): Boolean {
        if (!canEvade(t) || !(choosers[t.side]?.evade(this, t, m) ?: autoEvade(m, t))) return false
        val inches = (rng.d6() + 1) / 2
        val options = evadeCells(t, inches)
        val to = (choosers[t.side]?.evadeTo(this, t, m, options) ?: autoEvadeCell(m, t, options)).takeIf { it in options } ?: t.pos
        note("  SKIRMISHER: ${name(t)} evades (D3: $inches\"), ${t.pos.x},${t.pos.y} -> ${to.x},${to.y}")
        if (to != t.pos) {
            val from = t.pos
            t.pos = to; t.fortified = false
            motion?.invoke(Motion.Travel(t.id, listOf(from, to), "move"))
        }
        return true
    }

    /** Back-compatible: the ordinary (non-diving) charge route. */
    fun chargePath(m: ModelState, t: ModelState, maxSteps: Int = 12): List<Pos>? = chargePlan(m, t, false, maxSteps)?.cells

    // ---------- turn flow ----------
    fun startTurn(rng: Rng) {
        turn++
        lastSide = -1
        // A Shovel on Open ground gives COVER from the start of the game until the model moves.
        if (turn == 1) for (m in models) if (board.at(m.pos) == Terrain.OPEN && data.weaponsOf(m.def).any { it.id == "shovel" || it.id == "shovel-kit" || it.id == "marid-shovel" }) m.fortified = true
        if (!startEffectsDone) {
            startEffectsDone = true
            // Iron Maiden Flail - Crushed Inside: a Wretched of the same warband is removed from the game (not a casualty).
            for (r in models) { if (data.gearOf(r.def).any { "FIELD SHRINE" in it.tags }) { shrines[r.side]++; note("Site of Worship: side ${'A' + r.side} sets up a Field Shrine") }
                // BLESSED (X): X Blessing Markers when the model is first deployed (Holy Relic is BLESSED 1).
                val blessed = (data.gearOf(r.def).flatMap { it.tags } + r.def.keywords).sumOf { tg -> if (tg.startsWith("BLESSED ") && tg != "BLESSED PSALM") tg.substringAfter(' ').toIntOrNull() ?: 0 else 0 }
                if (blessed > 0) { val n = addBlessing(r, blessed); if (n > 0) note("BLESSED ($blessed): ${name(r)} starts with $n Blessing Marker(s)") }
                if ("mastery-of-elements" in r.def.abilities) { r.element = "FIRE"; note("Mastery of the Elements: ${name(r)}'s weapons are FIRE") } }
            for (k in models.filter { m -> data.weaponsOf(m.def).any { it.id == "iron-maiden-flail" } }) {
                val victim = models.firstOrNull { it.alive && it.side == k.side && "law-of-hell" in it.def.abilities } ?: continue
                victim.status = Status.OUT; victim.freed = true; k.crushed = true
                note("Crushed Inside: a Wretched is fed to ${name(k)}'s Iron Maiden Flail")
            }
            // Conspicuous Consumption (Gluttony, p.33): 2 Sin Markers go to the model worth most (Tawdry Finery counts as the highest; ties to the first model listed).
            for (side in 0..1) if (sideHas(side, "conspicuous-consumption")) {
                val pool = models.filter { it.side == side && it.onTable && it.alive }
                val top = pool.firstOrNull { data.gearOf(it.def).any { g -> g.id == "tawdry-finery" } } ?: pool.maxWithOrNull(compareBy({ cost(it) }, { -it.id }))
                if (top != null) { top.sin = minOf(6, top.sin + 2); note("Conspicuous Consumption: ${name(top)} gains 2 Sin Markers (${top.sin})") }
            }
            for (m in models.filter { it.alive && "forbidden-pleasures" in it.def.abilities }) {
                val slave = models.filter { it.side == m.side && it.alive && "DEMONIC" !in it.def.keywords }.maxByOrNull { cost(it) } ?: continue
                slave.blood = minOf(6, slave.blood + 3)
                note("Forbidden Pleasures: 3 Blood Markers on ${name(slave)}")
            }
        }
        morpheanBar = -1; morpheanBarSide = -1
        models.forEach { it.activated = false; it.deferred = false; it.chargedThisTurn = false; it.meleeKillsThisTurn = 0; it.avoidId = -1; it.lured = null; it.teamHits.clear() }
        pettyNobleSin()
        forcedNext = -1
        lureCaller = null
        val n = IntArray(2) { s -> models.count { it.side == s && it.status == Status.ACTIVE } }
        initiative = when {
            n[0] < n[1] -> 0
            n[1] < n[0] -> 1
            else -> { var a: Int; var b: Int; do { a = rng.d6(); b = rng.d6() } while (a == b); if (a > b) 0 else 1 }
        }
        // Morphean Mind (Sloth, p.39): the side that would hold the Initiative may give it to the opponent and bar one of its models from Activating first.
        if (sideHas(initiative, "morphean-mind")) {
            val foes = models.filter { it.side == 1 - initiative && it.onTable && it.alive }
            val pick = if (foes.isEmpty()) -1 else choosers[initiative]?.morpheanMind(this, initiative, foes) ?: -1
            if (foes.any { it.id == pick }) {
                note("Morphean Mind: side ${'A' + initiative} gives the Initiative to side ${'A' + (1 - initiative)}; ${name(model(pick))} cannot Activate first")
                morpheanBar = pick; morpheanBarSide = 1 - initiative; initiative = 1 - initiative
            }
        }
        note("--- Turn $turn: side ${'A' + initiative} holds initiative")
        goSecond = choosers[initiative]?.goFirst(this, initiative) == false
        if (goSecond) note("  Side ${'A' + initiative} lets side ${'A' + firstSide} make the first Activation")
    }
    /** The side that makes the first Activation of the turn: the one with the Initiative, unless it chose to let the other go first. */
    val firstSide: Int get() = if (goSecond) 1 - initiative else initiative
    private var goSecond = false

    fun candidates(side: Int): List<ModelState> {
        var all = models.filter { it.side == side && it.alive && !it.activated }
        // Entropy's Arrow: once every other friendly model has Activated, the casters Activate again, whichever the player chooses.
        if (all.isEmpty()) all = models.filter { it.side == side && it.alive && it.deferred }
        // Morphean Mind: the model the opponent chose cannot be the first one this side Activates.
        if (morpheanBar >= 0 && morpheanBarSide == side && models.none { it.side == side && it.activated }) {
            val rest = all.filter { it.id != morpheanBar }
            if (rest.isNotEmpty()) all = rest
        }
        val f = if (forcedNext >= 0) models[forcedNext] else null
        return if (f != null && f.side == side && f in all) listOf(f) else all     // Hold Your Fire!
    }
    private var morpheanBar = -1
    private var morpheanBarSide = -1

    /** Which side activates next, or null when everyone has gone. */
    fun sideToAct(): Int? {
        val has = { s: Int -> candidates(s).isNotEmpty() }
        val next = when {
            lastSide == -1 -> if (has(firstSide)) firstSide else 1 - firstSide
            has(1 - lastSide) -> 1 - lastSide
            else -> lastSide
        }
        return if (has(next)) next else null
    }

    /** Taken or placed Down are the same thing (1.1): a Down result also puts a Blood Marker on the model (2 if it was already Down). */
    private fun placeDown(v: ModelState) { addBlood(v, if (v.status == Status.DOWN) 2 else 1); v.status = Status.DOWN }

    /** A Sin Eater lets go of its devoured model: it is deployed Down within 1", or taken Out of Action if there is no room. */
    private fun release(eater: ModelState, why: String, stayIfNoRoom: Boolean = false) {
        val d = eater.devoured ?: return
        val spot = releaseSpot(eater, d)
        if (spot == null && stayIfNoRoom && d.alive) { note("  ${name(d)} cannot be placed within 1\" of ${name(eater)} ($why): it stays inside"); return }
        eater.devoured = null; d.inside = false
        if (spot != null && d.alive) { d.pos = spot; d.status = Status.ACTIVE; placeDown(d); note("  ${name(d)} is released from ${name(eater)} ($why) and lands Down at ${spot.x},${spot.y}") }
        else if (d.alive) { d.status = Status.OUT; note("  ${name(d)} is released from ${name(eater)} ($why) with no room to land: taken Out of Action") }
    }

    /** Where a model released by a Sin Eater lands: a free cell within 1" of it (next to enemy models is fine), or null. */
    private fun releaseSpot(eater: ModelState, d: ModelState): Pos? =
        board.neighbors(eater.pos).filter { walkable(it) && !board.dangerous(it) }.minByOrNull { cheb(it, d.pos) }

    /**
     * Necrotic Gaze is a Ranged Attack with a Range of 24" (Mercenaries Compendium p.13), so the Ranged Attack dice modifiers apply: -1 DICE beyond half range
     * (over 12"), -1 DICE for a target in cover, +2 for an Aim ACTION, +1 from a position 3" or more above the target.
     */
    fun gazeMod(m: ModelState, t: ModelState, note: Boolean = false): Int =
        gazeParts(m, t).onEach { (why, d) -> if (note) rollNote(why, m.def.name, d) }.sumOf { it.second }

    /** The modifiers of a Necrotic Gaze Ranged Attack (Mercenaries p.13), each with its reason. */
    fun gazeParts(m: ModelState, t: ModelState): List<Pair<String, Int>> = buildList {
        if (cheb(m.pos, t.pos) * 2 > 24) add("Long range (beyond 12\")" to -1)
        if (board.targetInCover(m.pos, t.pos, if (baseSizes) t.def.baseMm else 25) || coverKeyword(t)) add("Target in cover" to -1)
        if (m.id == active?.id && act.aimed) add("Aim ACTION" to 2)
        if (board.groundAt(m.pos) - board.groundAt(t.pos) >= 3) add("Elevated position" to 1)
    }

    fun presenceBlocks(t: ModelState) = markerLock(t) != null

    /**
     * Why the side of `t` cannot remove Blood Markers from it: Disturbing Presence (a Goetic Warlock within 1"), or the GOLEM keyword
     * (rulebook keyword glossary: the side of a GOLEM cannot remove its Blood Markers).
     */
    fun markerLock(t: ModelState): String? = when {
        "GOLEM" in t.def.keywords -> "GOLEM"
        enemiesOf(t).any { "disturbing-presence" in it.def.abilities && near(it, t) } -> "Disturbing Presence"
        else -> null
    }

    fun beginActivation(m: ModelState, rng: Rng? = null) {
        require(m.alive && (!m.activated || m.deferred)) { "model cannot activate" }
        m.deferred = false
        lastSide = m.side
        forcedNext = -1
        m.activated = true
        active = m
        totemicSin(m)
        if ("superior" in m.def.abilities && models.any { it.onTable && it.alive && it.def.id.startsWith("wretched") && cheb(it.pos, m.pos) <= 18 && board.hasLos(m.pos, it.pos) }) { m.sin++; note("Superior: ${name(m)} gains a Sin Marker (${m.sin})") }
        if (sideHas(m.side, "non-pavebo") && "ELITE" in m.def.keywords && exposed(m)) { m.sin += 2; note("Non Pavebo: ${name(m)} stands exposed and gains 2 Sin Markers (${m.sin})") }
        if (m.blood + m.blessing + m.sin >= 3 && saintsWith("amass-wealth").any { it.side == m.side && cheb(it.pos, m.pos) <= 8 }) { addBlessing(m); note("Amass Wealth: ${name(m)} activates near the Saint with 3+ markers and gains a Blessing Marker (${m.blessing})") }
        if ("beacon-of-corruption" in m.def.abilities || "craven-vassalage-leviathan" in m.def.abilities) { m.sin++; note("Beacon of Corruption: ${name(m)} gains a Sin Marker (${m.sin})") }
        lureCaller?.let { c -> if (c.alive && c.side != m.side) { m.lured = c; lureCaller = null; note("  ${name(m)} is lured toward ${name(c)}") } }
        act = ActivationFlags()
        if (rng != null && data.gearOf(m.def).any { it.id == "lanx-ciborum-exquisitorum" }) lanxPull(m, rng)
        allAreBeneathMe(m)
        m.killsThisActivation = 0
        m.windActive = false
        // Sandstorm (Iron Wall, Banner of Desert Wind): models that start an Activation within 12" of an enemy that has the Banner (and is not Down) have 1 off their Movement.
        m.sandstorm = enemiesOf(m).any { e -> e.onTable && e.alive && e.status != Status.DOWN && "banner-of-desert-wind" in e.def.gear && cheb(e.pos, m.pos) <= 12 }
        if (m.sandstorm) note("  Sandstorm: ${name(m)} starts within 12\" of the Banner of Desert Wind: -1\" Movement")
        for (e in enemiesOf(m).filter { "barbed-embrace" in it.def.abilities && it.onTable && near(it, m) }) { addBlood(m, 1, e); note("  Barbed Embrace: ${name(e)} places a Blood Marker on ${name(m)}") }
        // Spoils of Lust, Distressing Presence (Lust, p.27): one Blood Marker when an enemy activates within 1" of any carrier.
        enemiesOf(m).firstOrNull { "spoils-of-lust" in it.def.gear && it.onTable && it.alive && near(it, m) }?.let { c ->
            addBlood(m, 1, c); note("  Distressing Presence: ${name(c)}'s Spoils of Lust place a Blood Marker on ${name(m)}")
        }
        m.spellsCast.clear()
        m.riskySuccesses = 0
        m.startedActivationDown = m.status == Status.DOWN
        if (m.inside) { m.status = Status.DOWN; note("> ${name(m)} struggles inside its captor"); motion?.invoke(Motion.Activate(m.id)); return }
        m.devoured?.let { d ->
            if (!d.alive) m.devoured = null
            else {
                d.blood = minOf(6, d.blood + 1); note("  ${name(d)} inside ${name(m)} gains a Blood Marker (${d.blood})")
                if (d.blood >= 6) { d.inside = false; d.status = Status.OUT; m.devoured = null; note("  ${name(d)} is digested: Out of Action"); checkElimination() }
                else if (m.def.faction == "Court" && "hunger-for-sin" in m.def.abilities) { val had = m.sin; m.sin = minOf(6, m.sin + 2); note("  Hunger for Sin: ${name(m)} gains ${m.sin - had} Sin Marker(s) (${m.sin})") }
            }
        }
        // REGENERATE X (keyword) and a Sin Eater's regeneration while it has a devoured model.
        run {
            val kw = m.def.keywords.firstOrNull { it.startsWith("REGENERATE") }?.substringAfter(' ')?.toIntOrNull() ?: (if (m.devoured != null && "hunger-for-sin" in m.def.abilities) 1 else 0)
            // Jawed Bascinet, Ravening Jaws (Gluttony, p.35): REGENERATE 3 while within 1" of an enemy.
            val x = maxOf(kw, if (data.gearOf(m.def).any { it.id == "jawed-bascinet" } && enemiesOf(m).any { near(it, m) }) 3 else 0)
            if (x > 0 && m.blood > 0 && !presenceBlocks(m)) { val n = minOf(x, m.blood); m.blood -= n; note("  REGENERATE: ${name(m)} removes $n Blood Marker(s)") }
        }
        if (m.status == Status.DOWN && m.def.baseMm <= 40 && enemiesOf(m).any { "pin" in it.def.abilities && near(it, m) }) { act.ended = true; note("${name(m)} is pinned by a Lion of Jabir and cannot stand up") }
        else if (m.status == Status.DOWN && rng != null && "ARTIFICIAL" !in m.def.keywords && enemiesOf(m).any { "horn-of-luxuria" in it.def.gear && it.onTable && it.alive && cheb(it.pos, m.pos) <= 4 } && !raptInPleasure(m, rng)) {
            act.ended = true; note("  ${name(m)} cannot tear itself away from the Horn of Luxuria and stays Down")
        }
        else if (m.status == Status.DOWN) { m.status = Status.ACTIVE; act.standingUp = true; note("${name(m)} stands up") }
        // Activating a model that is standing in Dangerous terrain needs a Risky Success Roll.
        if (rng != null && board.dangerous(m.pos) && !riskySuccess(m, rng, 0, "RISKY TERRAIN")) {
            note("  ${name(m)} fails a Risky roll in Dangerous terrain")
            applyHazardInjury(m, 0, rng, "is injured", fire = board.ablaze(m.pos))
            act.ended = true
        }
        note("> ${name(m)} activates at ${m.pos.x},${m.pos.y} (Move ${m.def.move}\"${if (act.standingUp) ", standing up${if ("relentless" in m.def.abilities) "" else ": half movement"}" else ""})")
        motion?.invoke(Motion.Activate(m.id))
    }

    /** Rapt in Pleasure (Horn of Luxuria, Lust p.27): a Down non-ARTIFICIAL model within 4" of the Horn must pass a Success Roll to stand up. */
    private fun raptInPleasure(m: ModelState, rng: Rng): Boolean {
        val dice = testDice(m, 0, false, "RAPT IN PLEASURE")
        val tdm = taediumSwap(m, "RAPT IN PLEASURE", dice)
        val rolled = SuccessRoll.rollDetailed(dice, rng)
        val ok = SuccessRoll.classify(rolled.sum) != RollResult.FAILURE
        taediumOutcome(m, tdm, ok)
        emit("RAPT IN PLEASURE - ${m.def.name}", m, null, listOf(successStep("STAND", dice, rolled)), if (ok) "STANDS UP" else "STAYS DOWN", if (ok) Tone.GOOD else Tone.BAD)
        return ok
    }

    /** Injury-capable Goetic Spells: cheapest Sin Marker cost and reach in inches (blood magic: a melee attack, so the move and a charge). */
    private val injurySpells = mapOf("burning-inferno" to (1 to 36), "light-of-samael" to (2 to 24), "blood-magic" to (1 to -1))

    /** Models of `side` that stand on a scenario objective (they are the ones capturing it). */
    fun objectiveHolders(side: Int): List<ModelState> =
        models.filter { it.onTable && it.side == side && scenario.objectives.any { o -> it.pos in board.objectiveArea(o) } }

    /**
     * Judgement used by the AI for Perversion of God's Laws: can the Court side (`courtSide`) still pay for an injury-capable spell that reaches
     * (potentially: range, not line of sight) a model of the other side that holds an objective?
     */
    fun sinThreatensObjectiveHolders(courtSide: Int): Boolean {
        val victims = objectiveHolders(1 - courtSide)
        if (victims.isEmpty()) return false
        val pool = spellBlood(courtSide)
        return models.any { c ->
            c.onTable && c.side == courtSide && c.status != Status.OUT && injurySpells.any { (spell, info) ->
                spell in c.def.abilities && pool >= info.first && victims.any { v -> cheb(c.pos, v.pos) <= (if (info.second < 0) c.def.move + 12 else info.second) }
            }
        }
    }

    /** NEGATE FIRE: from a keyword (the Witchburner), or from gear or an ability that carries it. */
    fun negatesFire(m: ModelState): Boolean =
        "NEGATE FIRE" in m.def.keywords || data.gearOf(m.def).any { "NEGATE FIRE" in it.tags } || data.abilitiesOf(m.def).any { "NEGATE FIRE" in it.tags }

    fun endActivation() {
        val m = active
        if (m != null && m.alive && data.gearOf(m.def).any { it.id == "crown-of-hellfire" }) {
            // Searing Flames (compendium p.8): 1 Blood Marker next to each enemy within 1", except models with NEGATE FIRE. The marker is a placement like any other:
            // Mortal Suffering may turn it into a Sin Marker for the bearer, Perversion of God's Laws may turn it into a Sin Marker lost.
            for (e in enemiesOf(m).filter { near(it, m) && !negatesFire(it) }) {
                note("  Searing Flames: ${name(e)} is scorched")
                addBlood(e, 1, m)
            }
        }
        if (m != null && m.alive && "oppressive-brilliance" in m.def.abilities)
            for (e in enemiesOf(m).filter { cheb(it.pos, m.pos) <= 8 }) { addBlood(e, 1, m); note("  Oppressive Brilliance: +1 Blood Marker on ${name(e)}") }
        active = null; checkTrenchRaid()
    }

    /**
     * Trench Raider: a warband captures a trench section at least 6" long that lies wholly within 8" of the enemy
     * Deployment Zone (the 3 outer columns) when it has a model in it and no enemy model is within 1" of it.
     */
    fun raidSections(side: Int): List<List<Pos>> {
        val enemyLeft = leftSide != side
        return board.trenchSections.filter { sec -> sec.size >= 6 && sec.all { if (enemyLeft) it.x - 2 <= 8 else (board.width - 3) - it.x <= 8 } }
    }

    fun checkTrenchRaid() {
        if ("Trench Raider" !in scenario.deedVp) return
        for (side in 0..1) {
            if ("Trench Raider" in deeds[side]) continue
            for (sec in raidSections(side)) {
                val mine = models.any { it.side == side && it.onTable && it.pos in sec }
                val contested = models.any { it.side != side && it.onTable && sec.any { c -> cheb(it.pos, c) <= 1 } }
                if (mine && !contested) { deed(side, "Trench Raider"); break }
            }
        }
    }

    // ---------- legal actions ----------
    fun legalActions(): List<Action> {
        val m = active ?: return listOf(Action.End)
        if (act.ended || !m.alive) return listOf(Action.End)
        if (m.inside) {
            val eater = models.firstOrNull { it.devoured === m } ?: return listOf(Action.End)
            return if (act.fought) listOf(Action.End) else meleeWeapons(m).map { Action.Fight(eater.id, it.id) as Action } + Action.End
        }
        // Slothful (Sloth, p.39): no more than 2 ACTIONS in an Activation (a Move or Dash already begun may be carried on).
        val capped = "slothful" in m.def.abilities && act.taken >= 2
        if (capped && !act.moveOpen && !act.dashOpen) return listOf(Action.End)
        val out = ArrayList<Action>()
        val enemies = enemiesOf(m)
        val isEngaged = enemies.any { near(it, m) }
        val allowance = moveAllowance(m, act.standingUp)

        val mb = moveBudget(); val db = dashBudget()
        val reachable = if (!isEngaged && !act.heavyShot && mb > 0) moveCells(m, mb) else emptySet()
        if (db > 0 && !act.heavyShot && !isEngaged && !act.ended && !noDash(m)) dashCells(m, db, if (db == mb) reachable else moveCells(m, db)).forEach { out += Action.Dash(it) }
        if (!isEngaged && !act.heavyShot) reachable.forEach { out += Action.Move(it) }
        if (!act.movedOrCharged && !act.heavyShot) {
            if (!isEngaged) {
                if (!act.shotNonAssault) for (e in enemies.filter { board.hasLos(m.pos, it.pos) && cheb(m.pos, it.pos) <= 12 }) {
                    if (envyBlocks(m, e)) continue
                    if (chargePlan(m, e) != null) out += Action.Charge(e.id)
                    else for (x in interposers(m, e)) {
                        // Interposing Enemy Models: the enemy in the way is charged instead, even without a Line of Sight to it.
                        if (cheb(m.pos, x.pos) <= 12 && !envyBlocks(m, x) && chargePlan(m, x) != null && out.none { it is Action.Charge && !it.dive && it.targetId == x.id && it.second < 0 }) out += Action.Charge(x.id)
                    }
                    if (board.hasDrops && chargePlan(m, e, dive = true) != null) out += Action.Charge(e.id, dive = true)
                    if ("temporal-assassin" in m.def.abilities && !act.fought && chargePlan(m, e) != null) {
                        // Temporal Assassin: a second visible enemy within 12" with a free cell next to it.
                        for (e2 in enemies) if (e2.id != e.id && board.hasLos(m.pos, e2.pos) && cheb(m.pos, e2.pos) <= 12 && !envyBlocks(m, e2) && landingCell(m, e2, e) != null) out += Action.Charge(e.id, second = e2.id)
                    }
                }
            } else {
                // Prideful (Pride, p.17): a Yoke Fiend without a Restraining Muzzle cannot voluntarily make a retreat move
                // Gluttonous (Gluttony, p.32): no Retreat while an enemy within 1" has Blood Markers next to it.
                val gluttonousHeld = "gluttonous" in m.def.abilities && enemiesOf(m).any { near(it, m) && it.blood > 0 }
                if ("prideful" !in m.def.abilities && !gluttonousHeld) retreatCells(m, allowance).forEach { out += Action.Retreat(it) }
            }
        }
        if (isEngaged && !act.shotNonAssault) {
            // Vengeful Scripture (Spoken) may target an enemy within 1".
            for (w in rangedWeapons(m).filter { it.id == "vengeful-scripture" && !act.shot }) for (t in enemies.filter { near(m, it) }) out += Action.Shoot(t.id, w.id)
        }
        if (!isEngaged) {
            for (w in rangedWeapons(m)) {
                if (act.shot && !("QUICK BURSTS" in w.tags && w.id == act.lastShot && act.shots < 2) && !secondGun(m, w)) continue
                if (w.id in m.usedUp) continue
                if ((act.movedOrCharged || act.dashed) && isHeavy(m, w)) continue
                if ((act.charged || act.fought) && !isAssault(w)) continue   // only an ASSAULT weapon can Shoot after a Charge or Fight ACTION
                for (t in enemies) {
                    val d = cheb(m.pos, t.pos)
                    if (w.range != null && d <= w.range && board.hasLos(m.pos, t.pos)) {
                        out += Action.Shoot(t.id, w.id)
                        // Excruciate (compendium p.8) is the player's choice, made before the attack, and needs STRONG or contact with a friendly model.
                        if (canExcruciate(m, w)) out += Action.Shoot(t.id, w.id, "excruciate")
                    }
                }
            }
        }
        if (!act.fought && isEngaged && !act.shotNonAssault) {
            for (w in fightWeapons(m).distinctBy { it.id }) for (t in enemies) {
                if (copiesLeft(m, w) <= 0) continue
                if (!near(m, t)) continue
                if (w.id == "trample" && t.status != Status.DOWN) continue
                out += Action.Fight(t.id, w.id)
            }
        }
        if (m.avoidId >= 0) out.removeAll { (it is Action.Shoot && it.targetId == m.avoidId) || (it is Action.Fight && it.targetId == m.avoidId) || (it is Action.Charge && it.targetId == m.avoidId) }
        if (capped) { out.retainAll { (it is Action.Move && act.moveOpen) || (it is Action.Dash && act.dashOpen) }; out += Action.End; return out.distinct() }
        val lure = m.lured
        if (lure != null && lure.alive && !act.movedOrCharged) {
            // Call of the Flesh: the first ACTION must be a Move, Charge or Retreat toward the caster.
            val charges = out.filter { it is Action.Charge && it.targetId == lure.id }
            val forced = if (charges.isNotEmpty() && cheb(m.pos, lure.pos) <= 12) charges.filter { !(it as Action.Charge).dive }.ifEmpty { charges }
            else {
                fun dest(a: Action) = when (a) { is Action.Move -> a.to; is Action.Retreat -> a.to; else -> null }
                val moves = out.filter { dest(it) != null }
                val best = moves.minOfOrNull { cheb(dest(it)!!, lure.pos) }
                moves.filter { cheb(dest(it)!!, lure.pos) == best }
            }
            if (forced.isNotEmpty()) return forced
        }
        out += castOptions(m)
        if ("hateful" in m.def.abilities && !isEngaged && !act.movedOrCharged) {
            // Hateful: must charge the closest enemy that is not Demonic or Black Grail, if one is within 12" and visible.
            val prey = enemies.filter { cheb(m.pos, it.pos) <= 12 && board.hasLos(m.pos, it.pos) && "DEMONIC" !in it.def.keywords && "BLACK GRAIL" !in it.def.keywords }
                .minByOrNull { cheb(m.pos, it.pos) }
            if (prey != null) {
                val forced = out.filter { it is Action.Charge && it.targetId == prey.id }
                if (forced.isNotEmpty()) return forced
            }
        }
        if ("wrathful" in m.def.abilities && !isEngaged && act.taken == 0 && !act.movedOrCharged) {
            // Wrathful (Wrath, p.36): more than 1" from every enemy with one within 12" in Line of Sight, the first ACTION is a Charge at the closest enemy.
            val seen = enemies.filter { cheb(m.pos, it.pos) <= 12 && board.hasLos(m.pos, it.pos) }
            if (seen.isNotEmpty()) {
                val d = enemies.minOf { cheb(m.pos, it.pos) }
                val prey = enemies.filter { cheb(m.pos, it.pos) == d }.map { it.id }.toSet()
                val forced = out.filter { it is Action.Charge && it.targetId in prey }
                if (forced.isNotEmpty()) return forced
            }
        }
        out += Action.End
        return out.distinct()
    }

    // ---------- applying actions ----------
    /** A Risky Success Roll failed during the action being applied (the Supreme Pontiff's Crucifix keeps the activation going). */
    private var riskyFailed = false
    fun apply(a: Action, rng: Rng) {
        val had = act.borrowed
        val carriedOn = (a is Action.Move && act.moveOpen) || (a is Action.Dash && act.dashOpen)
        applyAction(a, rng)
        if (a !is Action.End && !carriedOn) act.taken++
        if (had.isNotEmpty() && act.borrowed === had) act.borrowed = emptySet()   // a borrowed ACTION is taken right away or not at all
        pettyNobleCheck()
        if (ropeBearers.isNotEmpty() && !over) unsummonWindow()
    }

    private fun applyAction(a: Action, rng: Rng) {
        val m = active ?: error("no active model")
        riskyFailed = false
        val wasEnded = act.ended
        require(a in legalActions()) { "illegal action $a" }
        if (a !is Action.Fight && act.fightWeapons.isNotEmpty()) act.fought = true      // anything else ends the Fight ACTION: no Off-Hand attack later
        if (a !is Action.Shoot) act.shootOpen = false
        if (a !is Action.Cast) { acediaActive = m.acedia; m.acedia = false }
        if (a is Action.Move || a is Action.Dash || a is Action.Charge || a is Action.Retreat) m.fortified = false
        // Taking any ACTION other than a Move or Dash closes an open Move / Dash: its unspent inches are lost.
        if (a !is Action.Move && a !is Action.Dash) { act.moveOpen = false; act.dashOpen = false }
        // Switching between Move and Dash also ends the one that was left: what it had not spent is lost.
        if (a is Action.Dash) act.moveOpen = false
        if (a is Action.Move) act.dashOpen = false
        when (a) {
            is Action.End -> { act.ended = true; note("  ${name(m)} ends its activation") }
            is Action.Move -> {
                val budget = moveBudget()
                val plan = movePlan(m, a.to, budget = budget)!!
                act.movedOrCharged = true
                note("${name(m)} moves ${m.pos.x},${m.pos.y} -> ${a.to.x},${a.to.y} (${plan.cost}\" of ${budget}\")")
                walk(m, plan.cells, rng)
                if (multiStep) { act.moveLeft = budget - plan.cost; act.moveOpen = act.moveLeft > 0 && !act.ended }
            }
            is Action.Dash -> {
                val budget = dashBudget()
                val plan = movePlan(m, a.to, budget = budget)!!
                val first = !act.dashed
                act.dashed = true
                var bonus = dashDice(m)
                // Black Serenade (Horn of Luxuria, Lust p.27): a Lust model dashing may spend 1 Sin Marker as if casting a Goetic Spell for +1 DICE.
                if (first && sideHas(m.side, "vetiti-voluptas") && spellBlood(m.side) >= 1 && models.any { it.side == m.side && it.onTable && it.alive && "horn-of-luxuria" in it.def.gear } &&
                    (choosers[m.side]?.castBlackHeart(this, m, bonus + agile(m), true, "Black Serenade (Horn of Luxuria): RISKY DASH") ?: true) && payBlood(1, m.side, m, "Black Serenade")) {
                    bonus += 1; note("  Black Serenade: ${name(m)} spends a Sin Marker for +1 DICE on the Dash")
                }
                if (!first || riskySuccess(m, rng, bonus + agile(m), "RISKY DASH")) {
                    if (multiStep) { act.dashLeft = budget - plan.cost; act.dashOpen = act.dashLeft > 0 }
                    note("${name(m)} dashes ${m.pos.x},${m.pos.y} -> ${a.to.x},${a.to.y} (${plan.cost}\" of ${budget}\")")
                    walk(m, plan.cells, rng, "dash")
                    if (act.ended) act.dashOpen = false
                } else {
                    note("${name(m)} fails the Risky roll to Dash: activation over")
                    act.ended = true
                }
            }
            is Action.Charge -> doCharge(m, model(a.targetId), a.dive, rng, a.second)
            is Action.Retreat -> doRetreat(m, a.to, rng)
            is Action.Shoot -> {
                val w = data.weaponsOf(m.def).firstOrNull { it.id == a.weaponId } ?: data.weapon(a.weaponId)
                doShoot(m, model(a.targetId), w, rng, excruciate = a.mode == "excruciate" && canExcruciate(m, w))
            }
            is Action.Fight -> doFight(m, model(a.targetId), data.weapon(a.weaponId), rng)
            is Action.Cast -> doCast(m, a, rng)
        }
        acediaActive = false
        if (m.lured != null && (a is Action.Move || a is Action.Retreat || a is Action.Charge)) { m.avoidId = m.lured!!.id; m.lured = null }
        // Inspiring Relic: the bearer does not end its activation after a failed Risky Success Roll
        if (riskyFailed && !wasEnded && act.ended && m.status == Status.ACTIVE && data.gearOf(m.def).any { "INSPIRING RELIC" in it.tags }) { act.ended = false; note("  ${name(m)}'s Inspiring Relic: the activation does not end") }
        if (m.status != Status.ACTIVE) act.ended = true       // a model that is Down (or gone) cannot act any more this turn
        allAreBeneathMe(m)
    }

    /** Laurels of the Supreme - All are Beneath Me: once per Activation, a model that sees an enemy at least 2" below it gains a Blessing Marker. */
    private fun allAreBeneathMe(m: ModelState) {
        if (act.beneath || !m.alive || m.id != active?.id || m.status == Status.OUT || "laurels-of-the-supreme" !in m.def.gear) return
        if (enemiesOf(m).any { it.onTable && board.heightAt(m.pos) - board.heightAt(it.pos) >= 2 && board.hasLos(m.pos, it.pos) }) {
            act.beneath = true; addBlessing(m); note("All are Beneath Me: ${name(m)} looks down on an enemy and gains a Blessing Marker (${m.blessing})")
        }
    }

    /** A free cell within 1" of `target` (not on dangerous ground, not beside `avoid` if possible) for a Temporal Assassin to reappear on. */
    private fun landingCell(m: ModelState, target: ModelState, avoid: ModelState?): Pos? {
        val cells = ring(target.pos, clearance(m, target)).filter { p -> walkable(p, m) && !board.dangerous(p) && touch(p, m, target) }
        return cells.filter { it != m.pos }.minByOrNull { p -> enemiesOf(m).count { it.id != target.id && touch(p, m, it) } * 10 + (if (avoid != null && touch(p, m, avoid)) 1 else 0) }
    }

    /**
     * Temporal Assassin: after the Charge move, a Fight ACTION on the first target; then the Assassin is removed and redeployed within 1" of the
     * second target for a second Fight ACTION. Both attacks use the same Melee Weapon and no further Fight ACTION is allowed this activation.
     */
    private fun temporalStrike(m: ModelState, first: ModelState, second: ModelState, rng: Rng) {
        val w = meleeWeapons(m).maxByOrNull { cache.get(attackContext(m, it, first, charged = true)).second.pDownOrWorse } ?: return
        act.fought = true
        note("  Temporal Assassin: ${name(m)} splits itself through time")
        fun strike(t: ModelState) { repeat(cleaveCount(w, m)) { if (!over && t.alive && m.status == Status.ACTIVE && near(m, t)) resolveAttack(m, w, t, rng) } }
        note("${name(m)} fights ${name(first)} with ${w.name}")
        strike(first)
        if (over || !m.alive || !second.alive) return
        val at = landingCell(m, second, null) ?: return
        note("  ${name(m)} reappears beside ${name(second)} at ${at.x},${at.y}")
        m.pos = at
        motion?.invoke(Motion.Special(m.id, "Temporal Assassin", second.id, SpecialFx.PORTAL))
        note("${name(m)} fights ${name(second)} with ${w.name}")
        strike(second)
    }

    /** Time Slip: after a failed attack on a Sultanate Assassin it may redeploy within 6" and more than 1" from every enemy. */
    private fun timeSlip(t: ModelState) {
        if (!t.alive) return
        val foes = enemiesOf(t)
        val cells = ArrayList<Pos>()
        for (dx in -6..6) for (dy in -6..6) {
            val p = Pos(t.pos.x + dx, t.pos.y + dy)
            if (p == t.pos || !board.inBounds(p) || !walkable(p, t) || board.dangerous(p) || board.heightAt(p) != 0) continue
            if (foes.any { touch(p, t, it) }) continue
            cells += p
        }
        // stay in the fight: the cell closest to an enemy, keeping out of reach of the one that just missed
        val to = cells.minByOrNull { p -> (foes.minOfOrNull { cheb(p, it.pos) } ?: 99) * 1.0 + cheb(p, t.pos) * 0.01 } ?: return
        note("  Time Slip: ${name(t)} slips into the future, now at ${to.x},${to.y}")
        t.pos = to; t.slipped = true
        motion?.invoke(Motion.Special(t.id, "Time Slip", -1, SpecialFx.PORTAL))
    }

    /** The Charge Bonus a model rolls (none for Charge of Hatred or NO CHARGE BONUS; D3 for Machine Armour and Indolent Elites; the best of two dice with Shock Charge). */
    private fun rollChargeBonus(m: ModelState, rng: Rng): Int = if ("charge-of-hatred" in m.def.abilities || noChargeBonus(m)) 0 else when {
        bulkyCharge(m) -> (rng.d6() + 1) / 2          // Machine Armour: D3 instead of D6
        "shock-charge" in m.def.abilities -> if (indolent(m)) maxOf((rng.d6() + 1) / 2, (rng.d6() + 1) / 2) else maxOf(rng.d6(), rng.d6())   // Shock Charge: 2 dice, keep the highest
        indolent(m) -> (rng.d6() + 1) / 2             // Indolent Elites (Gluttony): D3 instead of D6
        else -> rng.d6()
    }

    private fun doCharge(m: ModelState, declared: ModelState, declaredDive: Boolean, rng: Rng, second: Int = -1) {
        var t = declared
        var dive = declaredDive
        var plan: Plan? = chargePlan(m, t, dive)!!
        val start = m.pos
        val hatred = "charge-of-hatred" in m.def.abilities
        val closest = enemiesOf(m).filter { board.hasLos(m.pos, it.pos) }.minOfOrNull { cheb(m.pos, it.pos) }
        if (hatred && closest != null && cheb(m.pos, t.pos) > closest) {
            // Charge of Hatred: charging anything but the closest visible enemy needs a Risky roll first.
            if (!riskySuccess(m, rng, 0, "CHARGE OF HATRED")) { act.movedOrCharged = true; act.ended = true; return }
        }
        act.movedOrCharged = true; act.charged = true; m.chargedThisTurn = true
        // SKIRMISHER: the target may move away before the charge move; a model left in the way is then selected in its place (and may evade in turn).
        val evaded = HashSet<Int>()
        while (evaded.add(t.id) && tryEvade(m, t, rng)) {
            val diving = if (dive) chargePlan(m, t, dive = true) else null
            if (diving != null) { plan = diving; continue }
            dive = false
            val (next, route) = chargeAfterEvade(m, t)
            plan = route
            if (next !== t) { note("  ${name(next)} is in the way: ${name(m)} must charge it instead"); t = next }
        }
        val hadLos = board.hasLos(m.pos, t.pos)
        val bonus = rollChargeBonus(m, rng)
        var total = minOf(12, if (hatred) 12 else moveStat(m) + bonus)
        if (act.standingUp && "relentless" !in m.def.abilities) total /= 2
        val cells = plan?.cells.orEmpty()
        var steps = plan?.cum?.count { it <= total } ?: 0
        while (steps > 0 && (!board.passable(cells[steps - 1]) || crowded(cells[steps - 1], m))) steps--   // a charge that falls short cannot stop on a wall or a model
        val reached = plan != null && steps == cells.size
        var route = cells.take(steps)
        var wrapNote = ""
        if (reached && !dive && steps > 0) {
            // Contact made with movement to spare: the model may carry on around the target to finish near other enemies too.
            val spare = total - plan!!.cost
            val at = cells.last()
            val options = chargeWraps(m, t, at, spare)
            if (options.isNotEmpty()) {
                val pick = choosers[m.side]?.chargeWrap(this, m, t, at, options, spare)?.takeIf { p -> options.any { it === p } }
                if (pick != null) {
                    route = route + pick.path
                    wrapNote = ", then circles to ${pick.to.x},${pick.to.y} (within reach of ${pick.touching.joinToString { name(model(it)) }})"
                }
            }
        }
        if (route.isNotEmpty()) { m.pos = route.last(); motion?.invoke(Motion.Travel(m.id, listOf(start) + route, "charge")) }
        note("${name(m)} ${if (dive) "dives at" else "charges"} ${name(t)} (move ${moveStat(m)}+$bonus): ${if (reached) "reaches" else "falls short"}$wrapNote")
        if (reached && !hadLos) deed(m.side, "No Escape")
        if (reached && second >= 0 && second != t.id && !over) temporalStrike(m, t, model(second), rng)
        if (reached && dive) {
            val before = if (cells.size >= 2) cells[cells.size - 2] else start
            val fell = drop(before, cells.last())
            if (riskySuccess(m, rng, agile(m), "DIVING CHARGE")) {
                m.divingBonus = true
                note("  Diving Charge succeeds: +1 die on its next melee attack")
            } else {
                note("  Diving Charge fails: ${name(m)} is taken Down and must take a Falling Injury Roll")
                m.status = Status.DOWN; addBlood(m, 1)
                fallInjury(m, fell, rng)
                act.ended = true
            }
        }
    }

    // ---------- odds of the tests an ACTION asks for (for the UI) ----------
    /** Chance that a Risky Success Roll with `dice` extra dice passes (certain if the Charm of Acedia is waiting). */
    fun riskyChance(m: ModelState, dice: Int = 0): Double = if (m.acedia) 1.0 else SuccessRoll.passChance(dice).toDouble()

    /** The Risky Success Rolls a Move or Dash along `plan` will need, as (name, chance). Falls are injury rolls, not tests, so they are not listed. */
    fun routeTests(m: ModelState, plan: Plan, dash: Boolean, heart: Boolean = false): List<Pair<String, Double>> {
        val out = ArrayList<Pair<String, Double>>()
        // Black Heart (cast ahead): its +1 DICE goes to the first Success Roll of the route, the one that is taken first
        var extra = if (heart && blackHeartSin(m) > 0) 1 else 0
        fun add(label: String, dice: Int = 0) { out += label to riskyChance(m, dice + extra); extra = 0 }
        if (dash && !act.dashed) add("RISKY DASH", dashDice(m) + agile(m))
        if (isFlying(m)) { if (planHazards(m, plan).isNotEmpty()) add("RISKY WIRE"); return out }
        var from = m.pos; var danger = board.dangerous(from)
        val defused = HashSet<Mine>()
        for (c in plan.cells) {
            if (climbs(from, c)) add("RISKY CLIMB")
            if (board.dangerous(c) && !danger) add("RISKY WIRE")
            if (board.dangerous(c)) danger = true
            // Defuse Mine (Prussia p.29): a Combat Engineer moving into contact with a mine that is not its own halts and takes a Risky Success Roll (as `checkMines` does).
            if ("defuse-mine" in m.def.abilities) for (mine in mines) if (mine !in defused && mine.setter != m.id && mine.cells.any { cheb(it, c) <= 1 }) { defused += mine; add("DEFUSE MINE") }
            from = c
        }
        return out
    }

    /** Tests a Charge asks for besides the Charge Bonus: Charge of Hatred against a farther target, and the Diving Charge landing. */
    fun chargeTests(m: ModelState, t: ModelState, dive: Boolean): List<Pair<String, Double>> {
        val out = ArrayList<Pair<String, Double>>()
        if ("charge-of-hatred" in m.def.abilities) {
            val closest = enemiesOf(m).filter { board.hasLos(m.pos, it.pos) }.minOfOrNull { cheb(m.pos, it.pos) }
            if (closest != null && cheb(m.pos, t.pos) > closest) out += "CHARGE OF HATRED" to riskyChance(m)
        }
        if (dive) out += "DIVING CHARGE" to riskyChance(m)
        return out
    }

    // ---------- Success Rolls of special ACTIONs and spells: one source for the roll and for the odds shown ----------
    /** Modifiers every Success Roll of `m` gets that nobody chooses: Lustful and Leeching Presence (the resolver adds them in `testDice`). */
    fun fixedTestParts(m: ModelState): List<Pair<String, Int>> = buildList {
        lustfulPenalty(m).takeIf { it != 0 }?.let { add("Lustful (Yoke Fiends outnumber this model's friends nearby)" to it) }
        leechPenalty(m).takeIf { it != 0 }?.let { add("Leeching Presence (a Desecrated Saint touches the same terrain piece)" to it) }
    }

    /**
     * The Success Roll a special ACTION or spell asks for: its printed dice, whether it is Risky, and what success and failure do; null if it needs no roll.
     * `vs` is the model rolled against when the ACTION rolls once per model (Living Battering Ram). `doSpecial` and `doCast` roll exactly these dice.
     */
    fun actionRoll(m: ModelState, a: Action.Cast, vs: ModelState? = null): ActionRoll? {
        val t = vs ?: a.targetId.takeIf { it >= 0 }?.let { model(it) }
        val tn = t?.def?.name ?: "the model"
        val self = t?.id == m.id
        fun r(title: String, risky: Boolean, pass: String, fail: String, src: String, vararg parts: Pair<String, Int>) =
            ActionRoll(title, parts.filter { it.second != 0 }, risky, pass, fail, src)
        val ends = "nothing happens and the Activation ends"
        return when (a.spell) {
            "aim" -> r("Aim ACTION", true, "+2 DICE to this model's Ranged Attacks for the rest of the Activation", ends, "New Antioch p.10", "Aim ACTION" to 2)
            "god-is-with-us" -> r("God is With Us! ACTION", true, "1 Blessing Marker next to ${if (self) "this model" else tn}", ends, "New Antioch (Trench Cleric), Prussia (Feldkaplan)")
            "treat" -> r("Treat ACTION", true, if (a.cmd == "stand") "$tn stands up" else "1 Blood Marker removed from ${if (self) "this model" else tn}", ends, "Rulebook p.41 (Medi-kit)",
                "Expert Medic" to (if ("expert-medic" in m.def.abilities) 2 else 0), "Holy Water of Lalibela" to (if (holyWater(m)) 1 else 0))
            "arise-and-be-healed" -> r("Arise and be Healed! ACTION", true, "${if (self) "this model" else tn} stands up and loses up to D3 Blood Markers", ends, "New Antioch (Papal States, Éire, Abyssinia)",
                "Holy Water of Lalibela" to (if (holyWater(m)) 1 else 0))
            "away-serpents" -> r("Away Serpents! ACTION", true, "$tn is taken Down", ends, "New Antioch (Éire Rangers)",
                "Target on a 40mm base or larger" to (if ((t?.def?.baseMm ?: 0) >= 40) -1 else 0))
            "fortify" -> r("Fortify ACTION", true, "this model has COVER until it moves", ends, "Sultanate p.14, Prussia p.29")
            "set-mine" -> r("Set Mine ACTION", false, "the terrain piece gains MINED", "nothing happens", "Sultanate p.14, Prussia p.30", "Set Mine ACTION" to 2)
            "speak-a-blessing" -> r("Speak a Blessing ACTION", false, "1 Blessing Marker next to $tn", "nothing happens", "Rulebook p.65 (Book of Battle Prayers)")
            "devour-the-guilty" ->
                if (t != null && t.side != m.side) r("Devour the Guilty ACTION", true, "$tn is devoured", ends, "Mercenaries p.14")
                else r("Devour the Guilty ACTION", false, "$tn is devoured", "nothing happens", "Mercenaries p.14", "Devouring a friendly model" to 1)
            "school-of-medicine" -> r("School of Medicine ACTION", false, if (a.cmd == "stand") "$tn stands up" else "2 Blood Markers removed from ${if (self) "this model" else tn}", "nothing happens", "Sultanate p.22",
                "School of Medicine" to 1)
            "elemental-change" -> r("Elemental Change ACTION", true, "the weapons' element becomes ${a.cmd}", ends, "Sultanate p.12")
            "ilm-al-mizan" -> r("'Ilm al-Mizan ACTION", true, "$tn stands up and loses up to D3 Blood Markers", ends, "Sultanate p.8")
            "torture" -> r("Torture ACTION (Melee Attack)", false, "$tn is taken Down (no Injury Roll) and this model gains 1 Sin Marker", "nothing happens", "Court p.9",
                "Melee stat" to (m.def.melee ?: 0), "Mutual Satisfaction" to (if ("mutual-satisfaction" in m.def.abilities) 2 else 0))
            "battering-ram" -> if (t == null) null else r("Living Battering Ram against $tn", false, "$tn is taken Down", "$tn stays standing", "Sultanate p.16",
                "Melee stat" to (m.def.melee ?: 0), "Target on a 40mm base or larger" to (if (t.def.baseMm >= 40) -1 else 0))
            "necrotic-gaze" -> if (t == null) null else r("Necrotic Gaze (Ranged Attack, 24\")", false, "no Injury Roll: $tn's Blood Markers are doubled (1 if it has none)", "nothing happens", "Mercenaries p.13",
                "Ranged stat" to (m.def.ranged ?: 0), *gazeParts(m, t).toTypedArray())
            else -> null
        }
    }

    /** Chance that [actionRoll] succeeds, before any choice (Blood Markers the opponent spends, Blessing Markers or Black Heart you spend). */
    fun actionChance(m: ModelState, r: ActionRoll): Double {
        val net = r.net + fixedTestParts(m).sumOf { it.second }
        return if (r.risky) riskyChance(m, net) else SuccessRoll.passChance(net).toDouble()
    }

    /**
     * Rules of `m` that need or change a Success Roll but are not simulated (their rule text says so): the panel shows "not simulated" for them instead of numbers.
     * Today: the Observer's Voice of God ACTION and Eye of God re-rolls (Mercenaries).
     */
    fun notSimulatedRolls(m: ModelState): List<Pair<String, String>> = m.def.abilities.mapNotNull { id ->
        val text = tc.engine.data.RuleInfo.text(id) ?: return@mapNotNull null
        if ("Not simulated" in text && "Success Roll" in text) (tc.engine.data.RuleInfo.name(id) ?: data.rules[id]?.name ?: id) to text else null
    }

    /** The success test a special ACTION asks for, as (name, chance), or null if it needs none. */
    fun specialTest(m: ModelState, a: Action.Cast): Pair<String, Double>? = actionRoll(m, a)?.let { it.title to actionChance(m, it) }

    /** How the chance of an ACTION's Success Roll comes about, for the calculations panel. */
    fun explainAction(m: ModelState, a: Action.Cast, r: ActionRoll): tc.engine.rules.Explanation {
        val lines = ArrayList<tc.engine.rules.ExplainLine>()
        r.parts.forEach { (l, n) -> lines += diceLine(l, n, m.def.name) }
        fixedTestParts(m).forEach { (l, n) -> lines += diceLine(l, n, m.def.name) }
        val net = (r.parts + fixedTestParts(m)).sumOf { it.second }
        fun info(s: String) = tc.engine.rules.ExplainLine(s, m.def.name, null, tc.engine.rules.Kind.INFO)
        if (m.blood > 0) lines += info("Your opponent may spend this model's ${m.blood} Blood Marker(s) for -1 DICE each (not counted in the chance)")
        if (m.blessing > 0) lines += info("You may spend Blessing Markers for +1 DICE each (not counted in the chance)")
        if (m.id == active?.id && blackHeartSin(m) > 0) lines += info("Black Heart: you may pay 1 Sin Marker for +1 DICE (not counted in the chance)")
        val lanx = !r.risky && lanxRisky(m)
        val kind = when { r.risky -> "a Risky Success Roll"; lanx -> "a Success Roll made Risky by Irresistible Delights (Lanx Ciborum Exquisitorum, Court p.35)"; else -> "a Success Roll" }
        val fail = if (lanx) "nothing happens and the Activation ends" else r.onFail
        val what = "${r.title} (${r.source}) takes $kind. Success: ${r.onPass}. Failure: $fail."
        val auto = if (r.risky && m.acedia) "Charm of Acedia: the next Risky Success Roll is an automatic success" else null
        return tc.engine.rules.Explain.test(r.title, what, lines, net, actionChance(m, r), auto)
    }

    // ---------- who an attack or ACTION affects: the resolver reads these, and so does the preview ----------
    /** Swinging Blow (Tenderiser Maul, Mercenaries p.14): one Melee Attack against each enemy within 1", the chosen target first. */
    fun swingTargets(m: ModelState, t: ModelState): List<ModelState> = listOf(t) + enemiesOf(m).filter { it.id != t.id && near(m, it) }

    /** Living Battering Ram (Sultanate p.16): the models the Brazen Bull rolls against. The book says enemy models; the engine takes every model within 1" (backlog SIM item). */
    fun ramTargets(m: ModelState): List<ModelState> = models.filter { it.onTable && it.id != m.id && near(it, m) }

    /** A BLAST attack aimed at `t` (Rulebook p.24): the target, then every model the blast reaches if it hits. On a Bombard the others are only taken Down (Sultanate p.9). */
    fun blastArea(a: ModelState, w: WeaponDef, t: ModelState, radius: Int): Area {
        val bombard = w.id == "murad-bombard"
        val others = blastHits(t.pos, radius, a).filter { it.first.id != t.id }.map { (v, role) -> Affected(v, if (bombard) AreaRole.DOWN_ONLY else role) }
        val cells = HashSet<Pos>()
        for (dx in -radius..radius) for (dy in -radius..radius) {
            val c = Pos(t.pos.x + dx, t.pos.y + dy)
            if (board.inBounds(c) && (c == t.pos || board.hasLos(t.pos, c))) cells += c
        }
        return Area("BLAST $radius\"", cells, listOf(Affected(t, AreaRole.TARGET)) + others, t.pos, radius, "SCATTER" in w.tags)
    }

    /** The models a Shoot or Fight with `w` at `t` would affect when it reaches more than one model; null for a single-target attack. `cost`: Sin paid for a Burning Inferno. */
    fun weaponArea(a: ModelState, w: WeaponDef, t: ModelState, cost: Int = 0): Area? = when {
        w.id == "flame-cannon" -> {
            val line = flameLine(a, t).toSet()
            Area("Greek Fire: a 12\" line", line, greekFireVictims(a, t).map { Affected(it, if (it.pos in line) AreaRole.LINE else AreaRole.NEAR_FRIEND) })
        }
        w.id == "burning-inferno" -> if (cost > 0) blastArea(a, w, t, cost) else null
        blastRadius(w) > 0 -> blastArea(a, w, t, blastRadius(w))
        w.id == "tenderiser-maul" -> swingTargets(a, t).let { v ->
            Area("Swinging Blow: each enemy within 1\"", v.map { it.pos }.toSet(), v.map { Affected(it, if (it.id == t.id) AreaRole.TARGET else AreaRole.EACH) })
        }
        else -> null
    }

    /** The models a spell or special ACTION would affect when it can reach more than one; null otherwise. */
    fun castArea(m: ModelState, a: Action.Cast): Area? {
        val t = a.targetId.takeIf { it >= 0 }?.let { model(it) }
        return when (a.spell) {
            "burning-inferno" -> if (t == null) null else blastArea(m, data.weapon("burning-inferno"), t, a.cost)
            "battering-ram" -> ramTargets(m).let { v -> Area("Living Battering Ram: each model within 1\"", v.map { it.pos }.toSet(), v.map { Affected(it, AreaRole.EACH) }) }
            "raining-blood" -> a.cmd.split(',').filter { it.isNotBlank() }.map { model(it.toInt()) }.let { v ->
                Area("Raining Blood: ${v.size} enemies within 18\"", v.map { it.pos }.toSet(), v.map { Affected(it, AreaRole.MARKERS) })
            }
            "rend-the-world" -> {
                val end = a.cmd.substringBefore(':').split(',').let { Pos(it[0].toInt(), it[1].toInt()) }
                Area("Rend the World: a line to ${end.x},${end.y}", board.line(m.pos, end).toSet(), lineTouches(m, end).map { Affected(it, AreaRole.LINE) })
            }
            "greedy-hearts" -> greedyTakes(m).map { it.first }.distinctBy { it.id }.let { v ->
                Area("Greedy Hearts: models within 3\" above the Weregild Threshold", v.map { it.pos }.toSet(), v.map { Affected(it, AreaRole.MARKERS) })
            }
            else -> null
        }
    }

    /** The attack a spell or ACTION makes (Burning Inferno, Fool's Reward, Hellfire Spit, a Slavemaster command), or null. */
    fun castAttack(m: ModelState, a: Action.Cast): CastAttack? {
        val t = a.targetId.takeIf { it >= 0 }?.let { model(it) } ?: return null
        return when (a.spell) {
            "burning-inferno" -> CastAttack(m, data.weapon("burning-inferno"), t, a.cost)
            "fools-reward" -> CastAttack(m, data.weapon("fools-reward-attack"), t, 0)
            "hellfire-spit" -> CastAttack(m, HELLFIRE_SPIT, t, 0)
            "slavemaster" -> a.cmd.split(':').takeIf { it[0] == "fight" || it[0] == "shoot" }?.let { p -> CastAttack(t, data.weapon(p[2]), model(p[1].toInt()), 0) }
            else -> null
        }
    }

    /** Light of Samael (Court, Pride): an Injury Roll for the target with its armour, no Success Roll (as `doCast` makes it). */
    fun samaelOdds(t: ModelState): tc.engine.dice.AttackOdds =
        cache.odds(tc.engine.dice.AttackSpec(0, 0, -minOf(3, Resolver.armourOf(data, t.def.key)), autoHit = true))

    /**
     * The chances for each model in `area`, worked out with the resolver's own dice: the target's attack; for every other model hit by the blast or the
     * line, the chance the attack hits times its own Injury Roll (no Critical dice, as the resolver rolls it). `w` is null for an ACTION with no weapon.
     */
    fun areaOdds(a: ModelState, w: WeaponDef?, area: Area, cost: Int = 0, cast: Action.Cast? = null): List<AffectedOdds> {
        val target = area.affected.firstOrNull { it.role == AreaRole.TARGET }?.model
        val pMain = if (w != null && target != null) cache.get(attackContext(a, w, target, infernoPaid = cost)).second.pHit.toDouble() else 1.0
        return area.affected.map { (v, role) ->
            val tough = Resolver.hasTough(data, v.def.key) && !v.toughUsed
            when (role) {
                AreaRole.TARGET, AreaRole.EACH ->
                    if (w != null) cache.get(attackContext(a, w, v, infernoPaid = cost)).second.let { o -> AffectedOdds(v, role, o.pHit.toDouble(), o.pDownOrWorse.toDouble(), o.pOutOfAction.toDouble(), "", tough, o.pWound.toDouble()) }
                    else { val p = cast?.let { c -> actionRoll(a, c, v) }?.let { actionChance(a, it) } ?: 0.0; AffectedOdds(v, role, p, p, 0.0, "taken Down on a success") }
                AreaRole.BLAST, AreaRole.NEAR_FRIEND, AreaRole.LINE ->
                    if (w != null) {
                        val o = cache.odds(cache.get(attackContext(a, w, v, infernoPaid = cost)).first.spec.copy(autoHit = true))
                        AffectedOdds(v, role, pMain, pMain * o.pDownOrWorse.toDouble(), pMain * o.pOutOfAction.toDouble(), "", tough, pMain * o.pWound.toDouble())
                    } else AffectedOdds(v, role, 1.0, 0.0, 0.0, if (cast?.spell == "rend-the-world") "Blood Markers equal to the D6 paired with it" else "")
                AreaRole.DOWN_ONLY -> AffectedOdds(v, role, pMain, pMain, 0.0, "taken Down, no Injury Roll")
                AreaRole.MARKERS -> AffectedOdds(v, role, 1.0, 0.0, 0.0, when (cast?.spell) { "raining-blood" -> "+1 Blood Marker"; "greedy-hearts" -> "its markers can be taken"; else -> "" })
            }
        }
    }

    /** Who an attack or ACTION affects and each one's chances, for the calculations panel. */
    fun explainArea(a: ModelState, area: Area, rows: List<AffectedOdds>, weapon: WeaponDef? = null): tc.engine.rules.Explanation {
        fun pct(d: Double) = tc.engine.rules.Explain.pct(d)
        val rules = ArrayList<tc.engine.rules.ExplainLine>()
        fun info(s: String) = tc.engine.rules.ExplainLine(s, "", null, tc.engine.rules.Kind.INFO)
        rules += info(area.label)
        if (area.radius > 0) {
            rules += info("Rulebook p.24: one Success Roll for the attack. If it hits, every model within ${area.radius}\" of the target with Line of Sight to it is hit, and so is every friend of the attacker within 1\" of an enemy that was hit. Only the target gets the Critical dice.")
            rules += info("Each other model's chance below is the chance the attack hits times its own Injury Roll.")
        }
        if (weapon?.id == "burning-inferno") rules += info("Burning Inferno (Court p.11): the Sin Markers paid set the radius; 2 or more give ARMOUR PIERCING and 3 IGNORE ARMOUR. FIRE places 1 extra Blood Marker on each model hit.")
        if (area.scatter) rules += info("SCATTER (Rulebook p.27): on a miss the attack moves 7 minus the roll in inches, in a direction your opponent picks. Who a scattered attack hits is not in these numbers.")
        val people = rows.map { r ->
            val who = "${r.model.def.name}${if (r.model.side == a.side) " (yours)" else ""}: ${r.role.text}"
            val odds = if (r.role == AreaRole.MARKERS || (r.role == AreaRole.LINE && weapon == null)) "" else
                if (r.role == AreaRole.DOWN_ONLY || (weapon == null && r.role == AreaRole.EACH)) " · Down ${pct(r.pDown)}" else " · hit ${pct(r.pHit)} · Down or worse ${pct(r.pDown)} · Out of Action ${pct(r.pOut)}"
            info(who + odds + (if (r.note.isNotEmpty()) " · ${r.note}" else "") + (if (r.tough) " · TOUGH (first Out of Action becomes Down, not counted)" else ""))
        }
        val friends = rows.count { it.model.side == a.side }
        return tc.engine.rules.Explanation("Who is affected", "${rows.size} model${if (rows.size == 1) "" else "s"}${if (friends > 0) ", $friends of yours" else ""}",
            listOf(tc.engine.rules.ExplainSection("Area", rules), tc.engine.rules.ExplainSection("Models (${rows.size})", people)))
    }


    // ---------- explanations of the odds (for the UI) ----------
    private fun diceLine(label: String, n: Int, source: String = "") = tc.engine.rules.ExplainLine(label, source, n, tc.engine.rules.Kind.DICE)

    /** How a test's chance comes about: the dice it starts with, where the extra ones come from, and the roll. `label` is the name `routeTests`, `chargeTests` or `specialTest` gave it. */
    fun explainTest(m: ModelState, label: String): tc.engine.rules.Explanation {
        val dice = ArrayList<tc.engine.rules.ExplainLine>()
        val what = when (label) {
            "RISKY DASH" -> { dashDiceParts(m).forEach { (l, n) -> dice += diceLine(l, n, m.def.name) }; "Dash: before the extra Movement the model must pass a Risky Success Roll. If it fails, the activation ends." }
            "RISKY AIM" -> { dice += diceLine("Aim ACTION", 2, m.def.name); "Aim: a Risky Success Roll. On success the next Ranged Attack this activation gets +2 DICE to hit." }
            "RISKY TREAT" -> { if ("expert-medic" in m.def.abilities) dice += diceLine("Expert Medic", 2, m.def.name); if (holyWater(m)) dice += diceLine("Holy Water of Lalibela", 1, m.def.name); "Treat: a Risky Success Roll to remove Blood Markers from a friendly model." }
            "RISKY ARISE" -> { if (holyWater(m)) dice += diceLine("Holy Water of Lalibela", 1, m.def.name); "Arise and be Healed!: a Risky Success Roll. On success a friendly model within 3\" (or the caster) stands up and loses up to D3 Blood Markers." }
            "RISKY SERPENTS" -> "Away Serpents!: a Risky Success Roll, -1 DICE against a model on a base of 40mm or more. On success the enemy model within 12\" is taken Down."
            "SET MINE" -> { dice += diceLine("Set Mine", 2, m.def.name); "Set Mine: a Success Roll to place the mine." }
            "RISKY CLIMB" -> "Climbing a sheer surface (a step of more than 1\"): a Risky Success Roll. A failure ends the activation and the model may fall."
            "RISKY WIRE" -> "Entering Dangerous ground (barbed wire): a Risky Success Roll. A failure ends the activation."
            "CHARGE OF HATRED" -> "Charge of Hatred: charging a target that is not the closest enemy in sight needs a Risky Success Roll."
            "DIVING CHARGE" -> "Diving Charge: a Risky Success Roll for the landing. A failure ends the activation. A success gives +1 DICE to hit."
            "RISKY PRAYER" -> "God Is With Us: a Risky Success Roll."
            "RISKY FORTIFY" -> "Fortify: a Risky Success Roll."
            "DEFUSE MINE" -> "Defuse Mine (Prussia p.29): the Combat Engineer halts at the mine and takes a Risky Success Roll. A success removes the mine; a failure ends the move and the Activation."
            else -> "A Risky Success Roll: a failure ends the activation."
        }
        if (m.id == active?.id && "black-heart" in m.def.abilities && "black-heart" !in m.spellsCast && spellBlood(m.side) > 0)
            dice += tc.engine.rules.ExplainLine("Black Heart: may pay 1 Sin Marker for +1 DICE (not counted in the chance shown)", m.def.name, null, tc.engine.rules.Kind.INFO)
        val net = dice.filter { it.kind == tc.engine.rules.Kind.DICE }.sumOf { it.amount ?: 0 }
        val title = label.lowercase().replaceFirstChar { it.uppercase() }
        return tc.engine.rules.Explain.test(title, what, dice, net, if (m.acedia) 1.0 else SuccessRoll.passChance(net).toDouble(),
            if (m.acedia) "Charm of Acedia: the next Risky Success Roll is an automatic success" else null)
    }

    /** How the chance of reaching a target with a charge is worked out. */
    fun explainCharge(m: ModelState, plan: Plan, target: ModelState? = null): tc.engine.rules.Explanation {
        val hatred = "charge-of-hatred" in m.def.abilities
        val bulky = bulkyCharge(m)
        val shock = "shock-charge" in m.def.abilities
        val none = noChargeBonus(m)
        val standing = active?.id == m.id && act.standingUp
        val rule = when {
            hatred -> "Charge of Hatred: the model always charges 12\" (no Charge Bonus roll)"
            none -> "HEAVY weapon: no Charge Bonus"
            bulky -> "Charge Bonus: roll 1D6 and halve it, rounded up (BULKY)"
            shock && indolent(m) -> "Charge Bonus: roll 2D3 and keep the highest (Shock Charge; Indolent Elites of the Hungering Throne roll D3)"
            shock -> "Charge Bonus: roll 2D6 and keep the highest (Shock Charge)"
            indolent(m) -> "Charge Bonus: roll 1D3 and add it, in inches, to the Movement (Indolent Elites of the Hungering Throne)"
            else -> "Charge Bonus: roll 1D6 and add it, in inches, to the Movement"
        }
        val bonuses = chargeBonuses(m)
        val ok = bonuses.count { b -> var total = minOf(12, if (hatred) 12 else moveStat(m) + b); if (standing) total /= 2; total >= plan.cost }
        val notes = ArrayList<String>()
        if (plan.dive) notes += "Diving Charge: the landing is a separate Risky roll (shown below)"
        val evading = target?.let { evadeOdds(m, it) }
        if (target != null && evading != null) notes += "SKIRMISHER: ${target.def.name} is expected to evade D3\" first, leaving about ${Math.round(evading * 100)}% to reach it. The figures below are without the evade"
        return tc.engine.rules.Explain.charge("Charge reach", plan.cost, moveStat(m), rule, 12, standing, bonuses.size, ok, notes)
    }

    // ---------- terrain hazards ----------
    /** Sin Markers available to pay for Black Heart if `m` has it and has not cast it this activation, else 0. */
    fun blackHeartSin(m: ModelState): Int =
        if ("black-heart" in m.def.abilities && "black-heart" !in m.spellsCast) spellBlood(m.side) else 0

    /** Whether the owner of a model with Black Heart casts it before this roll (it costs 1 Sin Marker from any friendly DEMONIC model; casting is never automatic for a human). */
    private fun wantsBlackHeart(m: ModelState, dice: Int, risky: Boolean, what: String): Boolean {
        if ("black-heart" !in m.def.abilities || "black-heart" in m.spellsCast || spellBlood(m.side) < 1) return false
        return choosers[m.side]?.castBlackHeart(this, m, dice, risky, what) ?: true
    }

    /** The opponent's window to spend `m`'s Blood Markers (-1 DICE each) on a Success Roll for `m` that is not an attack on a model (attacks have their own step). Returns the dice left. */
    private fun bloodOnTest(m: ModelState, dice: Int, what: String): Int {
        if (m.blood <= 0) return dice
        if (what == "TORTURE" && "mutual-satisfaction" in m.def.abilities) return dice   // Mutual Satisfaction: its Blood Markers cannot add -DICE to a Torture roll
        val cap = 6
        val j = (if (sideHas(1 - m.side, "overindulgence")) minOf(cap, m.blood) else choosers[1 - m.side]?.spendOnTest(this, m, dice, what) ?: 0).coerceIn(0, minOf(cap, m.blood))
        if (j <= 0) return dice
        m.blood -= j
        note("  The opponent spends $j of ${name(m)}'s Blood Markers: -$j DICE on $what")
        rollNote("Blood Markers spent by the opponent", m.def.name, -j)
        return dice - j
    }

    /** Dice for a Success Roll of `m` that is not an attack: the opponent's Blood Marker window, then `m`'s own Black Heart. */
    private fun testDice(m: ModelState, dice0: Int, risky: Boolean, what: String): Int {
        val pen = lustfulPenalty(m)
        if (pen != 0) { note("  Lustful: ${name(m)} takes -1 DICE on $what"); rollNote("Lustful (Yoke Fiend outnumbering its foes)", m.def.name, pen) }
        val leech = leechPenalty(m)
        if (leech != 0) { note("  Leeching Presence: ${name(m)} takes -1 DICE on $what"); rollNote("Leeching Presence (the Saint touches the same terrain piece)", m.def.name, leech) }
        val dice = dice0 + pen + leech
        val d = bloodOnTest(m, dice, what)
        return if (m.id == active?.id) blackHeart(m, d, risky, what) else d
    }

    /** Casts Black Heart for `m` before a Success Roll if its side wants to and can pay: +1 DICE. Returns the dice to roll. */
    private fun blackHeart(m: ModelState, dice: Int, risky: Boolean, what: String): Int {
        if (!wantsBlackHeart(m, dice, risky, what) || !payBlood(1, m.side, m, "Black Heart")) return dice
        m.spellsCast += "black-heart"; note("  ${name(m)} casts Black Heart: +1 DICE"); rollNote("Black Heart (1 Sin Marker paid)", m.def.name, 1)
        motion?.invoke(Motion.Special(m.id, "Black Heart", -1, FxStyle.spell("black-heart", true)))
        return dice + 1
    }

    /** A Risky Success Roll for the active model. Two successes in one activation count toward Risk It All. */
    private fun riskySuccess(m: ModelState, rng: Rng, dice: Int = 0, why: String = "RISKY ROLL"): Boolean {
        if (acediaActive && m.id == active?.id) {
            acediaActive = false
            emit("$why - ${m.def.name}", m, null, emptyList(), "CHARM OF ACEDIA: AUTOMATIC SUCCESS", Tone.GOOD)
            if (++m.riskySuccesses >= 2) deed(m.side, "Risk It All")
            return true
        }
        var dice = testDice(m, dice, true, why)
        dice = blessRoll(m, dice, true, why)
        val rolled = SuccessRoll.rollDetailed(dice, rng)
        val ok = SuccessRoll.classify(rolled.sum) != RollResult.FAILURE
        if (!ok) riskyFailed = true
        val testLabel = when (why) { "AIM" -> "RISKY AIM"; "TREAT" -> "RISKY TREAT"; "GOD IS WITH US!" -> "RISKY PRAYER"; "FORTIFY" -> "RISKY FORTIFY"; "RISKY DASH", "RISKY CLIMB", "RISKY WIRE", "CHARGE OF HATRED", "DIVING CHARGE" -> why; else -> null }
        emit("$why - ${m.def.name}", m, null, listOf(successStep("RISKY", dice, rolled)), if (ok) "SUCCESS" else "FAILED - ACTIVATION ENDS", if (ok) Tone.GOOD else Tone.BAD,
            testLabel?.let { l -> { explainTest(m, l) } })
        if (ok && m.id == active?.id && ++m.riskySuccesses >= 2) deed(m.side, "Risk It All")
        return ok
    }

    /**
     * INJURY DICE a target's kit takes away from an attack with the FIRE and/or GAS Keyword, even one that ignores armour: Alchemist Armour (Protection From Harm,
     * FIRE or GAS), a Fire Shield (Flame Repellent, FIRE) and a Takwin Homunculus's Elemental Resistance (FIRE or GAS). (label, -1 DICE)
     */
    fun elementalGuard(t: ModelState, fire: Boolean, gas: Boolean): List<Pair<String, Int>> = buildList {
        val gear = data.gearOf(t.def)
        if ((fire || gas) && gear.any { "PROTECTION FROM HARM" in it.tags }) add("Alchemist Armour (Protection From Harm)" to -1)
        if (fire && gear.any { it.id == "fire-shield" }) add("Fire Shield (Flame Repellent)" to -1)
        if ((fire || gas) && gear.any { it.id == "formula-elemental-resistance" }) add("Elemental Resistance (Alchemical Formula)" to -1)
    }

    /** Applies an Injury Table result that did not come from an attack (falls, Dangerous terrain). */
    private fun applyHazardInjury(t: ModelState, dice0: Int, rng: Rng, why: String, armour: Boolean = true, fire: Boolean = false) {
        // DANGEROUS TERRAIN (FIRE) (Undo Creation, Wrath): the Injury Roll carries the FIRE Keyword, so an Alchemist's Protection From Harm takes away a die.
        val dice = dice0 + elementalGuard(t, fire, false).sumOf { (label, d) -> note("  ${name(t)}'s $label: $d INJURY DICE"); d }
        val hmod = if (armour) -minOf(3, Resolver.armourOf(data, t.def.key)) else 0
        val hr = Injury.rollDetailed(dice, false, rng)
        val total = hr.sum + hmod
        var outcome = Injury.classify(total)
        val hstep = injuryStep(dice, hmod, false, hr)
        emit("INJURY - ${t.def.name} ($why)", null, t, listOf(hstep), hstep.verdict, hstep.tone)
        if (outcome == InjuryOutcome.OUT_OF_ACTION && Resolver.hasTough(data, t.def.key) && !t.toughUsed) {
            t.toughUsed = true; outcome = InjuryOutcome.DOWN
            note("  ${name(t)}'s TOUGH turns Out of Action into Down")
        }
        when (outcome) {
            InjuryOutcome.NO_EFFECT -> {}
            InjuryOutcome.MINOR_HIT -> addBlood(t, 1)
            InjuryOutcome.DOWN -> { addBlood(t, if (t.status == Status.DOWN) 2 else 1); t.status = Status.DOWN }
            InjuryOutcome.OUT_OF_ACTION -> {
                t.status = Status.OUT
                if (scenario.vpPerTenDucatsTaken) vp[1 - t.side] += (cost(t) + 9) / 10
            }
        }
        note("  ${name(t)} $why: ${outcome.name.lowercase().replace('_', ' ')}")
        // FIRE: one more Blood Marker even on No Effect, but not for DEMONIC models or models with NEGATE FIRE.
        if (fire && outcome != InjuryOutcome.OUT_OF_ACTION && "DEMONIC" !in t.def.keywords && !negatesFire(t)) {
            val before = t.blood; addBlood(t, 1)
            if (t.blood > before) note("  FIRE: +1 Blood Marker on ${name(t)}")
        }
        if (t.id == active?.id && t.status != Status.ACTIVE) act.ended = true
        if (outcome == InjuryOutcome.OUT_OF_ACTION) checkElimination()
    }

    /** Falling 3" or more: an Injury Roll with +1 INJURY DICE for every 3" (none for FLYING models, which never fall). */
    private fun fallInjury(m: ModelState, inches: Int, rng: Rng) {
        if (inches < 3) return
        applyHazardInjury(m, inches / 3, rng, "falls $inches\"")
    }

    /** Walks a model along a route, taking the Risky rolls and Falling Injury Rolls the terrain demands. */
    private fun walk(m: ModelState, cells: List<Pos>, rng: Rng, kind: String = "move") {
        val trail = arrayListOf(m.pos)
        try { walkSteps(m, cells, rng, trail) } finally {
            // a move that stops part way (a failed Risky roll, a fall, a mine) may stop over a friend the route passed through: it ends on the last free cell instead
            while (trail.size > 1 && m.onTable && overlapsModel(m)) { trail.removeAt(trail.size - 1); m.pos = trail.last() }
            if (trail.size > 1) motion?.invoke(Motion.Travel(m.id, trail, kind))
        }
    }

    /** Whether `m`'s base, where it stands, overlaps another model's. */
    private fun overlapsModel(m: ModelState): Boolean = models.any { o -> o !== m && o.onTable && o.pos.x >= 0 && cheb(m.pos, o.pos) < clearance(m, o) }

    private fun walkSteps(m: ModelState, cells: List<Pos>, rng: Rng, trail: MutableList<Pos>) {
        if (isFlying(m)) {
            // FLYING: no climbing, no falling injury; a Risky roll only for ending the move on Dangerous terrain.
            val wasDanger = board.dangerous(m.pos)
            m.pos = cells.last(); trail += cells
            if (board.dangerous(m.pos) && !wasDanger && !riskySuccess(m, rng, 0, "RISKY WIRE")) {
                note("  ${name(m)} fails a Risky roll in Dangerous terrain")
                applyHazardInjury(m, 0, rng, "is injured", fire = board.ablaze(m.pos))
                act.ended = true; return
            }
            if (mines.isNotEmpty()) checkMines(m, rng)
            return
        }
        var rolledDanger = board.dangerous(m.pos)
        for (c in cells) {
            if (climbs(m.pos, c) && !riskySuccess(m, rng, agile(m) + (if (data.gearOf(m.def).any { "MOUNTAINEER" in it.tags }) 1 else 0) + (if ("sappers-corps" in m.def.abilities) 1 else 0), "RISKY CLIMB")) {
                act.ended = true; note("  ${name(m)} fails a Risky roll climbing at ${c.x},${c.y}: activation ends"); return
            }
            val from = m.pos
            m.pos = c
            trail += c
            if (board.dangerous(c) && !rolledDanger) {
                rolledDanger = true
                if (!riskySuccess(m, rng, 0, "RISKY WIRE")) {
                    note("  ${name(m)} fails a Risky roll in Dangerous terrain")
                    applyHazardInjury(m, 0, rng, "is injured", fire = board.ablaze(m.pos))
                    act.ended = true; return
                }
            }
            val d = drop(from, c)
            if (falls(from, c)) { fallInjury(m, d, rng); if (m.status != Status.ACTIVE) return }
            if (mines.isNotEmpty() && !checkMines(m, rng)) return
            if (over) return
        }
    }

    /** The model whose Retreat is being resolved (its free strikes are made against it). */
    internal var retreatingId = -1
    private fun doRetreat(m: ModelState, to: Pos, rng: Rng) {
        retreatingId = m.id
        try { retreat(m, to, rng) } finally { retreatingId = -1 }
    }
    /**
     * One step of a forced move (rulebook p.18): every enemy within 1" of `t` that the step takes it away from makes a free strike at it first. Returns
     * false, leaving `t` where it was, when the strikes put it Down or Out of Action or the game ended; otherwise `t` moves to `next`.
     */
    internal fun forcedStep(t: ModelState, next: Pos, rng: Rng): Boolean {
        if (cannotBeMoved(t)) return false
        val standing = t.status
        for (e in enemiesOf(t).filter { it.onTable && it.status == Status.ACTIVE && near(it, t) && !touch(next, t, it) }) {
            val weapons = fightWeapons(e).filter { (it.id != "trample" || t.status == Status.DOWN) && it.id != "de-coronate" }
            val w = weapons.maxByOrNull { cache.get(attackContext(e, it, t)).second.pDownOrWorse } ?: continue
            note("  free strike by ${name(e)} as ${name(t)} is moved away")
            repeat(if (w.kind == WeaponKind.MELEE) cleaveCount(w, e) else 1) { if (!over && t.alive && t.status == Status.ACTIVE) resolveAttack(e, w, t, rng) }
            if (over || !t.alive || t.status != standing) return false
        }
        t.pos = next
        return true
    }

    /** Press Down: the second Melee Attack of a Herodic Hammer does not earn another one. */
    private var pressingDown = false
    /** Ducats a side has been handed by Fool's Reward (a campaign Strongbox gain; it has no other use in a single game). */
    val pocketed = IntArray(2)

    /** The nearest free cell within 2" of [t] that is a drop of 3" or more (a ledge): [t] falls there and takes the Falling Injury Roll. */
    private fun pushOverLedge(t: ModelState, rng: Rng) {
        val spot = (-2..2).flatMap { dx -> (-2..2).map { dy -> Pos(t.pos.x + dx, t.pos.y + dy) } }.filter { it != t.pos && board.inBounds(it) && board.passable(it) && !occupied(it) && falls(t.pos, it) }
            .minByOrNull { cheb(it, t.pos) } ?: return
        if (cannotBeMoved(t)) return
        val d = drop(t.pos, spot)
        note("  Pride Comes Before the Fall: ${name(t)} is sent over the ledge ($d\" drop)")
        t.pos = spot
        fallInjury(t, d, rng)
    }

    /** Cloak of the Morningstar, Defiant Rebellion: the model cannot be made to make a forced move (the rest of whatever would have moved it still applies). */
    fun cannotBeMoved(t: ModelState): Boolean =
        ("cloak-of-the-morningstar" in t.def.gear).also { if (it) note("  Defiant Rebellion: ${name(t)} cannot be made to make a forced move") }

    /** Disposable Rocket: a model that survives the hit is blown up to [dist]" in a straight line away from the attacker, stopping at a model, Impassable terrain or a climb. */
    private fun blowBack(t: ModelState, from: ModelState, dist: Int, rng: Rng) {
        val dx = (t.pos.x - from.pos.x).toDouble(); val dy = (t.pos.y - from.pos.y).toDouble()
        val len = Math.hypot(dx, dy).coerceAtLeast(1.0)
        val origin = t.pos
        for (i in 1..dist) {
            val next = Pos(Math.round(origin.x + dx / len * i).toInt(), Math.round(origin.y + dy / len * i).toInt())
            if (next == t.pos) continue
            if (!board.inBounds(next) || !walkable(next) || occupied(next) || climbs(t.pos, next)) break
            if (!forcedStep(t, next, rng)) break
        }
        if (t.pos != origin) note("  ${name(t)} is blown ${cheb(t.pos, origin)}\" back by the blast")
    }
    private fun retreat(m: ModelState, to: Pos, rng: Rng) {
        act.movedOrCharged = true
        if (sideHas(m.side, "burning-shame")) models.filter { it.side != m.side && it.alive && it.blessing < 6 }.maxByOrNull { data.totalCost(it.def) }?.let { addBlessing(it); note("  Burning Shame: ${name(it)} gains a Blessing Marker") }
        if (enemiesOf(m).any { near(it, m) && data.gearOf(it.def).any { g -> "TAKWIN BIRD" in g.tags } } && !riskySuccess(m, rng, 0, "CAUSE CONFUSION")) {
            act.ended = true; note("  Takwin Anqa Bird: ${name(m)} cannot retreat and its activation ends"); return
        }
        note("${name(m)} retreats ${m.pos.x},${m.pos.y} -> ${to.x},${to.y}")
        val slashing = act.slashed && m.id == active?.id
        val shadow = slashing || ("shadow-walker" in m.def.abilities && payBlood(2, m.side))
        if (slashing) note("  Slashing Attack: ${name(m)} drew blood this Activation, so enemies within 1\" cannot make free strikes")
        else if (shadow) note("  ${name(m)} casts Shadow-walker: no free strikes")
        for (e in enemiesOf(m).filter { !shadow && near(it, m) && it.status == Status.ACTIVE }) {
            // A free strike is a single Melee Attack with one weapon (CLEAVE X gives X attacks); a PISTOL may make a single Ranged Attack instead.
            val weapons = fightWeapons(e).filter { (it.id != "trample" || m.status == Status.DOWN) && it.id != "de-coronate" }
            val w = weapons.maxByOrNull { cache.get(attackContext(e, it, m)).second.pDownOrWorse } ?: continue
            note("  free strike by ${name(e)}")
            m.slipped = false
            repeat(if (w.kind == WeaponKind.MELEE) cleaveCount(w, e) else 1) { if (!over && m.alive && m.status == Status.ACTIVE && !m.slipped) resolveAttack(e, w, m, rng) }
            if (over) return
            if (m.slipped) { m.slipped = false; note("  the retreat ends after the Time Slip"); return }
            if (m.status != Status.ACTIVE) { act.ended = true; note("  retreat fails"); return }
        }
        walk(m, movePlan(m, to, retreat = true)?.cells ?: listOf(to), rng, "retreat")
    }

    private val coinSong = ArrayList<Boolean>()
    /** Fiendbound Gatling Gun, Excruciate: the model must be STRONG or in contact with a friendly model. */
    fun canExcruciate(m: ModelState, w: WeaponDef) = w.id == "fiendbound-gatling-gun" && (isStrong(m) || alliesOf(m).any { near(it, m) })

    private fun doShoot(m: ModelState, original: ModelState, w: WeaponDef, rng: Rng, excruciate: Boolean = false) {
        act.shot = true
        act.shootOpen = !act.shootOpen || !secondGun(m, w)   // the second weapon of an Additional Arm completes the Shoot ACTION
        act.shots++; act.lastShot = w.id
        if (!isAssault(w)) act.shotNonAssault = true
        if (isHeavy(m, w)) act.heavyShot = true
        if ("CONSUMABLE" in w.tags) m.usedUp += w.id
        if (w.id == "flame-cannon") { greekFire(m, original, w, rng); return }
        var target = original
        note("${name(m)} shoots ${name(original)} with ${w.name} (${cheb(m.pos, original.pos)}\"${if (w.range != null) " of ${w.range}\"" else ""})")
        val friends = alliesOf(m).filter { near(it, original) }
        var strayFail = false
        if (friends.isNotEmpty() && !(w.id == "vengeful-scripture" && near(m, original)) && rng.d6() <= 3) {
            // Shooting into Melee (rulebook p.20): on a 1-3 the SHOOTER picks another of its own models within 1" of the enemy that it can see and reach
            // with this weapon; if there is none, the Ranged Attack is a Failure.
            val options = friends.filter { f -> board.hasLos(m.pos, f.pos) && (w.range == null || cheb(m.pos, f.pos) <= w.range) }
            if (options.isEmpty()) { strayFail = true; note("  shot into melee: no friendly model within reach to take the shot - the attack fails") }
            else {
                val pick = choosers[m.side]?.strayShot(this, m, w, original, options)?.takeIf { p -> options.any { it.id == p.id } }
                    ?: options.minByOrNull { cost(it) }!!
                target = pick
                note("  shot into melee strays: ${name(m)} must target its own ${name(target)}")
            }
        }
        val radius = blastRadius(w)
        var tgt = target
        // Fiendbound Gatling Gun - Excruciate, when the player said so: the attack gains AUTOMATIC 2 and RELOAD.
        if (excruciate) note("  ${name(m)} Excruciates the gun: AUTOMATIC 2 and RELOAD")
        for (i in 0 until (if (excruciate) 2 else if (armRanged(m)) 1 else autoCount(w))) {
            if (over || !m.alive || strayFail) break
            if (i > 0 && !tgt.alive) {
                // AUTOMATIC: later attacks may pick a model within 6" of the others (not with FOCUSED FIRE).
                if ("FOCUSED FIRE" in w.tags) break
                tgt = enemiesOf(m).filter { cheb(it.pos, original.pos) <= 6 && w.range != null && cheb(m.pos, it.pos) <= w.range && board.hasLos(m.pos, it.pos) }
                    .minByOrNull { cheb(m.pos, it.pos) } ?: break
            }
            val hit = if (radius > 0) { blast(m, w, tgt, radius, rng); null } else resolveAttack(m, w, tgt, rng)
            if (w.id == "ring-gun-40") coinSong.add(hit == true)
        }
        // Coin Song: both Ranged Attacks of a 40-Bore Ring Gun were a Success or Critical Success.
        if (w.id == "ring-gun-40") { if (coinSong.size >= 2 && coinSong.all { it }) { addBlessing(m); note("  Coin Song: ${name(m)} gains a Blessing Marker (${m.blessing})") }; coinSong.clear() }
        if (data.gearOf(m.def).any { "INCENDIARY" in it.tags && m.def.ammoOn[it.id] == w.id }) m.usedUp += "incendiary-ammunition"
        if (("RELOAD" in w.tags || excruciate) && !act.ended) { act.ended = true; note("  ${name(m)} must reload: activation ends") }
    }

    /** The cells a Flame Cannon's stream crosses: a straight line from the attacker through the target, up to 12", stopped by a wall or a taller piece. */
    fun flameLine(a: ModelState, t: ModelState): List<Pos> {
        val d = maxOf(1, cheb(a.pos, t.pos))
        val reach = 12
        val end = Pos((a.pos.x + Math.round((t.pos.x - a.pos.x).toDouble() * reach / d)).toInt().coerceIn(0, board.width - 1),
                      (a.pos.y + Math.round((t.pos.y - a.pos.y).toDouble() * reach / d)).toInt().coerceIn(0, board.height - 1))
        val out = ArrayList<Pos>()
        for (c in board.line(a.pos, end).drop(1)) {
            if (board.at(c) == Terrain.WALL || board.heightAt(c) > board.heightAt(a.pos)) break
            out += c
        }
        return out
    }

    /** Models a Flame Cannon stream would hit: everything on the line (friend or foe), plus the attacker's friends within 1" of an enemy hit (1.1). */
    fun greekFireVictims(a: ModelState, t: ModelState): List<ModelState> {
        val line = flameLine(a, t).toSet()
        val inLine = models.filter { it.onTable && it.id != a.id && it.pos in line }
        val enemiesHit = inLine.filter { it.side != a.side }
        val extra = models.filter { it.onTable && it.id != a.id && it.side == a.side && it !in inLine && enemiesHit.any { e -> near(e, it) } }
        return inLine + extra
    }

    /** Greek Fire: no Success Roll; every model the stream touches takes an Injury Roll. */
    private fun greekFire(m: ModelState, t: ModelState, w: WeaponDef, rng: Rng) {
        note("${name(m)} shoots ${name(t)} with ${w.name} (${cheb(m.pos, t.pos)}\" of ${w.range}\")")
        val victims = greekFireVictims(m, t)
        if (victims.isEmpty()) note("  the stream finds nothing")
        for (v in victims) if (!over && v.alive) { if (v.side == m.side) note("  Greek Fire: friendly ${name(v)} is caught in the flames"); resolveAttack(m, w, v, rng, skipHit = true) }
    }

    /** Models hit by a blast centred on `c`: everything within `radius` that sees it, plus the attacker's friends within 1" of an enemy hit. */
    private fun blastVictims(c: Pos, radius: Int, a: ModelState): List<ModelState> = blastHits(c, radius, a).map { it.first }

    /** [blastVictims] with the reason each model is hit: inside the radius (BLAST) or a friend of the attacker within 1" of an enemy hit (NEAR_FRIEND). */
    private fun blastHits(c: Pos, radius: Int, a: ModelState): List<Pair<ModelState, AreaRole>> {
        val inside = models.filter { it.onTable && cheb(it.pos, c) <= radius && (cheb(it.pos, c) == 0 || board.hasLos(c, it.pos)) }
        val enemiesHit = inside.filter { it.side != a.side }
        val extra = models.filter { it.onTable && it.side == a.side && it !in inside && enemiesHit.any { e -> near(e, it) } }
        return inside.map { it to AreaRole.BLAST } + extra.map { it to AreaRole.NEAR_FRIEND }
    }

    /** A BLAST attack: the Success Roll is made once; on a hit every model in the blast radius takes an Injury Roll. SCATTER turns a miss into a nearby blast. */
    private fun blast(a: ModelState, w: WeaponDef, t: ModelState, radius: Int, rng: Rng) {
        val hit = resolveAttack(a, w, t, rng)
        var direct: Pos? = null
        var victims: List<ModelState>
        if (hit) victims = blastArea(a, w, t, radius).affected.filter { it.role != AreaRole.TARGET }.map { it.model }
        else if ("SCATTER" in w.tags) {
            val dist = (7 - lastHitSum).coerceAtLeast(1)
            // The opponent picks the direction: the visible point that hurts the attacker's side most.
            val ring = (-dist..dist).flatMap { dx -> (-dist..dist).map { dy -> Pos(t.pos.x + dx, t.pos.y + dy) } }
                .filter { cheb(it, t.pos) == dist && it.x in 0 until board.width && it.y in 0 until board.height && board.at(it) != Terrain.WALL && board.hasLos(t.pos, it) }
            val best = ring.maxByOrNull { p -> blastVictims(p, radius, a).sumOf { v -> if (v.side == a.side) cost(v) else -cost(v) } }
            if (best == null) { note("  scatter finds no point: the attack misses"); return }
            note("  ${w.name} scatters $dist\" to ${best.x},${best.y}")
            victims = blastVictims(best, radius, a)
            direct = best
        } else return
        for (v in victims) if (!over && v.alive) {
            if (w.id == "murad-bombard" && v.pos == direct) resolveAttack(a, w, v, rng, skipHit = true)
            else if (w.id == "murad-bombard") { placeDown(v); note("  Echoing Blast: ${name(v)} is thrown Down") }
            else resolveAttack(a, w, v, rng, skipHit = true)
        }
    }

    private fun doFight(m: ModelState, t: ModelState, w: WeaponDef, rng: Rng) {
        val off = fightOffHand(m, w)
        if (w.id == "de-coronate") m.usedUp += "usurpers-saw-wire"
        act.fightWeapons += w.id
        // Annihilator: a Desecrated Saint takes one Fight ACTION per Melee Weapon it carries. Anyone else with a second weapon may use it in the
        // same Fight ACTION (the Off-Hand attack, -1 DICE): the ACTION is complete once two weapons have been used or none are left.
        act.fought = if ("annihilator" in m.def.abilities || armMelee(m)) meleeWeapons(m).size <= act.fightWeapons.size
            else act.fightWeapons.size >= 2 || fightWeapons(m).none { copiesLeft(m, it) > 0 }
        if (w.id == "de-coronate") act.fought = true      // it takes the place of every Melee Weapon: the Fight ACTION is complete
        note("${name(m)} fights ${name(t)} with ${w.name}${if (off) " (Off-Hand: -1 DICE)" else ""}")
        offHandNow = off
        resolvingFight = true
        try { doFightAttacks(m, t, w, rng) } finally { offHandNow = false; resolvingFight = false }
    }

    private fun doFightAttacks(m: ModelState, t: ModelState, w: WeaponDef, rng: Rng) {
        val dive = m.divingBonus          // only the next melee attack gets the Diving Charge die
        m.divingBonus = false
        var first = true
        if (w.id == "tenderiser-maul") {
            // Swinging Blow: one Melee Attack against each enemy within 1", the chosen target first.
            val targets = swingTargets(m, t)
            for (v in targets) if (!over && v.alive && m.alive && near(m, v)) resolveAttack(m, w, v, rng)
            return
        }
        repeat(if (w.kind == WeaponKind.RANGED || armMelee(m)) 1 else cleaveCount(w, m)) {
            if (!over && t.alive && (m.inside || near(m, t))) resolveAttack(m, w, t, rng, dive && first)
            first = false
        }
    }

    // ---------- Cast Spell ACTION ----------
    /** Spells that need a Cast Spell ACTION, with the Blood Marker costs the caster may choose from. */
    private val castCosts = mapOf(
        "light-of-samael" to listOf(2), "exquisite-pain" to listOf(1, 2, 3), "what-is-yours-is-mine" to listOf(1, 2, 3),
        "burning-inferno" to listOf(1, 2, 3), "charm-of-acedia" to listOf(1), "coveted-position" to listOf(2),
        "slavemaster" to listOf(1), "uncaring-gluttony" to listOf(2), "call-of-the-flesh" to listOf(2), "left-hand-path" to listOf(2),
        "undo-creation" to listOf(3), "dispassionate-gaze" to listOf(1), "entropys-arrow" to listOf(2), "raining-blood" to listOf(1, 2, 3), "necrotic-gaze" to listOf(0), "goetic-portal" to listOf(2), "greedy-hearts" to listOf(1), "fools-reward" to listOf(1),
    )

    private fun touchesTerrain(p: Pos) = (board.neighbors(p) + p).any { board.at(it).let { t -> t == Terrain.COVER || t == Terrain.BLOCKER || t == Terrain.WALL || t == Terrain.DIFFICULT || t == Terrain.DANGEROUS } }

    /** Short description of a Cast option for menus and logs. */
    fun castLabel(c: Action.Cast): String {
        val spell = (data.rules[c.spell]?.name ?: c.spell.replace('-', ' ')).substringBefore(" (")   // "treat" has no rule of its own
        val t = if (c.targetId >= 0) model(c.targetId) else null
        return when (c.spell) {
            "slavemaster" -> {
                val parts = c.cmd.split(':')
                when (parts[0]) {
                    "sacrifice" -> "$spell: sacrifice ${t!!.def.name}"
                    "move" -> "$spell: ${t!!.def.name} moves"
                    else -> "$spell: ${t!!.def.name} ${if (parts[0] == "fight") "fights" else "shoots"} ${model(parts[1].toInt()).def.name}"
                }
            }
            "uncaring-gluttony" -> "$spell: ${t!!.def.name} loses ${data.rule(c.cmd).name}"
            "left-hand-path" -> "$spell to ${c.cmd}"
            "raining-blood" -> "$spell: 1 Blood Marker on each of ${c.cost} enemies"
            "necrotic-gaze" -> "Necrotic Gaze - ${t!!.def.name}"
            "goetic-portal" -> "Goetic Portal to ${c.cmd.substringBefore(':')}${if (t != null) ", taking ${t.def.name}" else ""}"
            "torture" -> "Torture ACTION - ${t!!.def.name}"
            "tempt-fate" -> "Tempt Fate ACTION (Astrágaloi) - ${t!!.def.name}"
            "wrack" -> "Wrack with Pain ACTION (Altar of Torment)"
            "submit" -> "Submit ACTION - placed on the Altar of Torment"
            "hold-your-fire" -> "Hold Your Fire! - ${t!!.def.name} must activate next"
            "god-is-with-us" -> "God is With Us! - blessing for ${if (t!!.id == active?.id) "self" else t.def.name}"
            "treat" -> "Treat ACTION - ${if (c.cmd == "stand") "stand up" else "remove a Blood Marker from"} ${if (t!!.id == active?.id) "self" else t.def.name}"
            "arise-and-be-healed" -> "Arise and be Healed! - ${if (t!!.id == active?.id) "self" else t.def.name}"
            "away-serpents" -> "Away Serpents! - ${t!!.def.name} must crawl"
            "blessed-psalm" -> "Blessed Psalm - a Blessing Marker for ${t!!.def.name}"
            "speak-a-blessing" -> "Speak a Blessing - ${t!!.def.name}"
            "infanticide" -> "Infanticide ACTION (Brand of Moloch) - ${t!!.def.name} is taken Out of Action, the next Goetic Spell is free"
            "mocking-reflection" -> "Mocking Reflection ACTION - borrow ${t!!.def.name}'s ACTIONS"
            "greedy-hearts" -> "$spell: take the markers of models within 3\" above the Weregild Threshold"
            "fools-reward" -> "$spell: a flamethrower blast at ${t!!.def.name}"
            "lotus-eater" -> "Lotus Eater (Flower of Lytos): ${t!!.def.name} must charge toward this model"
            "unsummon" -> "Unsummon (Iscariot's Rope): take this model Out of Action"
            "hellfire-spit" -> "Hellfire Spit ACTION: a flamethrower blast at ${t!!.def.name}"
            "undo-creation" -> "$spell: set the terrain piece at ${c.cmd} ablaze"
            "dispassionate-gaze" -> "$spell: ${if (t!!.activated) 2 else 1} Blood Marker(s) next to ${t.def.name}"
            "entropys-arrow" -> "$spell: end this Activation, Activate again after the others"
            "set-mine" -> "Set Mine ACTION"
            "devour-the-guilty" -> "Devour the Guilty - ${t!!.def.name}${if (t.side == active?.side) " (friend)" else " (risky)"}"
            "purge" -> "Purge ACTION - release ${(active?.devoured)?.def?.name ?: "the devoured model"}"
            "elemental-change" -> "Elemental Change: ${c.cmd}"
            "ilm-al-mizan" -> "Ilm-al-Mizan: heal ${t!!.def.name}"
            "school-of-medicine" -> "School of Medicine ACTION - ${if (c.cmd == "stand") "stand up" else "remove 2 Blood Markers from"} ${if (t!!.id == active?.id) "self" else t.def.name}"
            else -> spell + (if (t != null) " on ${t.def.name}" else "")
        }
    }

    private val SPECIALS = setOf("devour-the-guilty", "purge", "battering-ram", "wind-amulet", "ilm-al-mizan", "school-of-medicine", "elemental-change", "torture", "break-vessel", "tempt-fate", "wrack", "submit", "aim", "god-is-with-us", "hold-your-fire", "treat", "set-mine", "fortify", "arise-and-be-healed", "away-serpents", "blessed-psalm", "speak-a-blessing", "infanticide", "mocking-reflection", "rend-the-world", "lotus-eater", "unsummon", "hellfire-spit")

    /** The terrain piece (up to 8" x 8") the model is in contact with, if any. */
    private fun terrainPiece(p: Pos): Set<Pos>? {
        fun solid(q: Pos) = board.at(q).let { t -> t == Terrain.COVER || t == Terrain.BLOCKER || t == Terrain.WALL }
        val start = (board.neighbors(p) + p).firstOrNull { solid(it) } ?: return null
        val kind = board.at(start)
        val seen = HashSet<Pos>(); val todo = ArrayDeque<Pos>(); todo += start; seen += start
        while (todo.isNotEmpty()) { val c = todo.removeFirst(); for (n in board.neighbors(c)) if (n !in seen && board.at(n) == kind) { seen += n; todo += n } }
        val w = seen.maxOf { it.x } - seen.minOf { it.x } + 1; val h = seen.maxOf { it.y } - seen.minOf { it.y } + 1
        return if (w <= 8 && h <= 8) seen else null
    }

    /**
     * The terrain pieces Undo Creation can set ablaze: every feature of the table (smoke excepted) and every loose cluster of solid cells that
     * measures up to 8" by 8".
     */
    internal fun undoPieces(): List<Set<Pos>> {
        fun fits(c: Set<Pos>) = c.isNotEmpty() && c.maxOf { it.x } - c.minOf { it.x } + 1 <= 8 && c.maxOf { it.y } - c.minOf { it.y } + 1 <= 8
        val out = ArrayList<Set<Pos>>()
        val inFeature = HashSet<Pos>()
        for (f in board.features) if (f.kind != FeatureKind.SMOKE) { inFeature += f.cells; if (fits(f.cells)) out += f.cells }
        val seen = HashSet<Pos>()
        for (y in 0 until board.height) for (x in 0 until board.width) {
            val p = Pos(x, y)
            if (p in seen || p in inFeature) continue
            val kind = board.at(p)
            if (kind != Terrain.COVER && kind != Terrain.BLOCKER && kind != Terrain.WALL) continue
            val cluster = HashSet<Pos>(); val todo = ArrayDeque<Pos>(); todo += p; cluster += p
            while (todo.isNotEmpty()) { val q = todo.removeFirst(); for (n in board.neighbors(q)) if (n !in cluster && n !in inFeature && board.at(n) == kind) { cluster += n; todo += n } }
            seen += cluster
            if (fits(cluster)) out += cluster
        }
        return out
    }

    /** One cell for each piece Undo Creation can target from here: within 12" of the caster and in its Line of Sight, not yet ablaze (the nearest such cell). */
    private fun undoTargets(m: ModelState): List<Pos> =
        undoPieces().filter { pc -> !pc.all { board.ablaze(it) } }.mapNotNull { pc ->
            pc.filter { cheb(m.pos, it) <= 12 && board.hasLos(m.pos, it) }.minWithOrNull(compareBy({ cheb(m.pos, it) }, { it.y }, { it.x }))
        }.sortedWith(compareBy({ cheb(m.pos, it) }, { it.y }, { it.x })).take(8)

    /** Sin Markers on the friendly models (Rend the World takes them from any of them). */
    fun friendlySin(m: ModelState) = models.filter { it.side == m.side && it.onTable && it.alive }.sumOf { it.sin }

    /** Rend the World: the models touched by a straight line 1mm wide from `m` to `end` (the attacker always is), measured from base edge to line. */
    internal fun lineTouches(m: ModelState, end: Pos): List<ModelState> {
        val ax = m.pos.x.toDouble(); val ay = m.pos.y.toDouble(); val dx = end.x - ax; val dy = end.y - ay
        val len2 = dx * dx + dy * dy
        val out = arrayListOf(m)
        for (o in models) {
            if (o.id == m.id || !o.onTable || !o.alive) continue
            val u = if (len2 == 0.0) 0.0 else (((o.pos.x - ax) * dx + (o.pos.y - ay) * dy) / len2).coerceIn(0.0, 1.0)
            val d = Math.hypot(o.pos.x - (ax + u * dx), o.pos.y - (ay + u * dy))
            if (d <= o.def.baseMm / 2.0 / 25.4 + 0.02) out += o
        }
        return out
    }

    private fun specialOptions(m: ModelState): List<Action.Cast> {
        val out = ArrayList<Action.Cast>()
        val ab = m.def.abilities + act.borrowed      // Mocking Reflection lends an enemy's ABILITIES for the ACTION that follows
        fun add(id: String, t: Int = -1, cmd: String = "") { if (id !in m.spellsCast) out += Action.Cast(id, t, 0, cmd) }
        // Brand of Moloch (Envy): Infanticide takes a friendly Wretched within 1" Out of Action to make the next Goetic Spell free.
        if (!act.freeSpell && data.gearOf(m.def).any { it.id == "brand-of-moloch" } && m.status == Status.ACTIVE)
            for (w in alliesOf(m).filter { it.onTable && it.alive && it.def.id.startsWith("wretched") && near(it, m) }) out += Action.Cast("infanticide", w.id, 0)
        // Pyrite Mirror Pavise (Envy): Mocking Reflection borrows the ACTIONS of an enemy Warband Entry within 1".
        if (act.borrowed.isEmpty() && data.gearOf(m.def).any { it.id == "pyrite-mirror-pavise" } && m.status == Status.ACTIVE)
            for (e in enemiesOf(m).filter { it.onTable && near(it, m) && mockable(it).isNotEmpty() }) add("mocking-reflection", e.id)
        // Flower of Lytos (Sloth, p.41): Lotus Eater, a Charge ACTION in which the target makes the charge move toward the eater.
        if (!act.movedOrCharged && !act.heavyShot && !act.shotNonAssault && enemiesOf(m).none { near(it, m) } && "flower-of-lytos" !in m.usedUp && m.status == Status.ACTIVE &&
            data.gearOf(m.def).any { it.id == "flower-of-lytos" })
            for (e in enemiesOf(m).filter { cheb(m.pos, it.pos) <= 12 && board.hasLos(m.pos, it.pos) && !envyBlocks(m, it) }) out += Action.Cast("lotus-eater", e.id, 0)
        // Hellfire Spit ACTION (Wrath, p.36): an ability, not a weapon. A Pit Locust with 2 or more Sin Markers next to it makes a Ranged Attack at 4" (ASSAULT, FIRE, FLAMETHROWER).
        if ("hellfire-spit" in m.def.abilities && m.sin >= 2 && m.status == Status.ACTIVE && !act.shot && enemiesOf(m).none { near(it, m) })
            for (e in enemiesOf(m).filter { it.id != m.avoidId && cheb(m.pos, it.pos) <= HELLFIRE_SPIT.range!! && board.hasLos(m.pos, it.pos) }) out += Action.Cast("hellfire-spit", e.id, 0)
        // Iscariot's Rope (Sloth, p.41): Unsummon, between ACTIONS.
        if (m.status != Status.OUT && "iscariots-rope" !in m.usedUp && data.gearOf(m.def).any { it.id == "iscariots-rope" }) out += Action.Cast("unsummon", -1, 0)
        // Spear of Apollyon (Wrath, p.38): Rend the World ACTION instead of a Fight ACTION, at an enemy in Line of Sight within 12".
        if (!act.fought && !act.shotNonAssault && m.status == Status.ACTIVE && data.weaponsOf(m.def).any { it.id == "spear-of-apollyon" } && friendlySin(m) > 0) {
            val sin = friendlySin(m)
            for (e in enemiesOf(m).filter { cheb(m.pos, it.pos) <= 12 && board.hasLos(m.pos, it.pos) })
                for (n in 1..minOf(sin, lineTouches(m, e.pos).size, 6)) out += Action.Cast("rend-the-world", e.id, 0, "${e.pos.x},${e.pos.y}:$n")
        }
        if ("aim" in ab && !act.aimed) add("aim")
        if ("god-is-with-us" in ab) (alliesOf(m) + m).filter { it.status != Status.OUT && cheb(it.pos, m.pos) <= 6 && it.blessing < 6 }.forEach { add("god-is-with-us", it.id) }
        if (data.gearOf(m.def).any { it.id == "book-of-battle-prayers" }) alliesOf(m).filter { it.onTable && cheb(it.pos, m.pos) <= 12 && it.blessing < 6 }.forEach { add("speak-a-blessing", it.id) }
        if ("arise-and-be-healed" in ab) (alliesOf(m) + m).filter { it.onTable && cheb(it.pos, m.pos) <= 3 && (it.blood > 0 || (it.status == Status.DOWN && it.id != m.id)) }.forEach { add("arise-and-be-healed", it.id) }
        if ("away-serpents" in ab) enemiesOf(m).filter { it.onTable && it.status == Status.ACTIVE && cheb(it.pos, m.pos) <= 12 }.forEach { add("away-serpents", it.id) }
        if ("blessed-psalm" in ab && m.blessing > 0) alliesOf(m).filter { it.onTable && cheb(it.pos, m.pos) <= 6 && it.blessing < 6 }.forEach { add("blessed-psalm", it.id) }
        if ("hold-your-fire" in ab) enemiesOf(m).filter { !it.activated && board.hasLos(m.pos, it.pos) }.forEach { add("hold-your-fire", it.id) }
        if (data.gearOf(m.def).any { "MEDI-KIT" in it.tags }) for (f in (alliesOf(m) + m).filter { near(it, m) }) {
            if (f.blood > 0) add("treat", f.id, "blood")
            if (f.status == Status.DOWN && f.id != m.id) add("treat", f.id, "stand")
        }
        if ("set-mine" in ab) terrainPiece(m.pos)?.let { piece -> if (mines.none { it.cells == piece }) add("set-mine") }
        if ("fortify" in ab && !m.fortified) add("fortify")
        if ("living-battering-ram" in ab && act.charged) add("battering-ram")
        if (data.gearOf(m.def).any { "WIND AMULET" in it.tags } && "wind-amulet" !in m.usedUp && !act.movedOrCharged && !act.dashed && !act.shot && !act.fought) add("wind-amulet")
        // 'Ilm al-Mizan (Al-inbiq Kit): not within 1" of an enemy; a friendly ARTIFICIAL model within 6" in Line of Sight may stand up and lose Blood Markers.
        if (data.gearOf(m.def).any { "AL-INBIQ" in it.tags } && enemiesOf(m).none { it.onTable && near(it, m) })
            for (f in alliesOf(m).filter { "ARTIFICIAL" in it.def.keywords && it.onTable && (it.blood > 0 || it.status == Status.DOWN) && cheb(it.pos, m.pos) <= 6 && board.hasLos(m.pos, it.pos) }) add("ilm-al-mizan", f.id)
        // School of Medicine (Secrets of the House of Wisdom): a Success Roll with +1 DICE; 2 Blood Markers off, or a Down friend stands up, within 1".
        if (hasKit(m, "secret-medicine")) for (f in (alliesOf(m) + m).filter { it.onTable && near(it, m) }) {
            if (f.blood > 0) add("school-of-medicine", f.id, "blood")
            if (f.status == Status.DOWN && f.id != m.id) add("school-of-medicine", f.id, "stand")
        }
        if ("elemental-change" in ab && m.element != null) listOf("FIRE", "GAS", "SHRAPNEL").filter { it != m.element }.forEach { add("elemental-change", -1, it) }
        if (!act.fought && data.weaponsOf(m.def).any { it.id == "torture-instrument" } && ("DEMONIC" in m.def.keywords || "mutual-satisfaction" in m.def.abilities))
            alliesOf(m).filter { near(it, m) && "DEMONIC" !in it.def.keywords && it.status == Status.ACTIVE }.forEach { add("torture", it.id) }
        if (data.gearOf(m.def).any { it.id == "chthonic-vessel" } && "chthonic-vessel" !in m.usedUp) add("break-vessel")
        // Altar of Torment: a DEMONIC model (or a Wretched with Mutual Satisfaction) within 1" of an Altar holding a Tortured model may Wrack it with Pain; a Wretched may Submit to an empty one.
        for ((i, al) in altars.withIndex()) if (al.owner == m.side && nearAltar(m, al) && m.status == Status.ACTIVE) {
            if (al.tortured && ("DEMONIC" in m.def.keywords || "mutual-satisfaction" in m.def.abilities)) add("wrack", -1, i.toString())
            if (!al.tortured && m.def.id.startsWith("wretched")) add("submit", -1, i.toString())
        }
        if (data.gearOf(m.def).any { it.id == "astragaloi" } && "astragaloi" !in m.usedUp) enemiesOf(m).filter { it.onTable && cheb(m.pos, it.pos) <= 6 }.forEach { add("tempt-fate", it.id) }
        if ("devour-the-guilty" in ab && m.devoured == null && !m.inside) models.filter { it.onTable && it.id != m.id && it.id != act.purged && near(it, m) && it.def.baseMm <= 40 && it.devoured == null }.forEach { add("devour-the-guilty", it.id) }
        if ("purge" in ab && m.devoured != null && releaseSpot(m, m.devoured!!) != null) add("purge")
        return out
    }

    /**
     * Rend the World ACTION (Spear of Apollyon, Wrath p.38): n Sin Markers come off friendly models (the most laden first), n D6 are rolled and each is
     * paired with a different model on the line, the attacker included; the pairing is chosen for the Wrath player: the lowest die goes to the attacker,
     * the highest to the dearest enemies, the rest to friends. Each result is that many Blood Markers next to its model.
     */
    private fun rendTheWorld(m: ModelState, a: Action.Cast, rng: Rng) {
        act.fought = true
        val end = a.cmd.substringBefore(':').split(',').let { Pos(it[0].toInt(), it[1].toInt()) }
        val touched = lineTouches(m, end)
        val n = minOf(a.cmd.substringAfter(':').toInt(), friendlySin(m), touched.size)
        var left = n
        for (o in models.filter { it.side == m.side && it.onTable && it.alive }.sortedWith(compareByDescending<ModelState> { it.sin }.thenBy { it.id })) {
            val take = minOf(o.sin, left); o.sin -= take; left -= take
            if (left == 0) break
        }
        val dice = List(n) { rng.d6() }.sorted()
        note("${name(m)} rends the world: $n Sin Marker(s) removed, ${dice.joinToString(", ", "D6: ")}; the line touches ${touched.joinToString { name(it) }}")
        val order = listOf(m) + touched.filter { it.side != m.side }.sortedWith(compareByDescending<ModelState> { cost(it) }.thenBy { it.id }) + touched.filter { it.side == m.side && it.id != m.id }
        val enemiesFirst = dice.drop(1).sortedDescending()
        val pairs = listOf(m to dice[0]) + order.drop(1).zip(enemiesFirst)
        for ((o, d) in pairs) { note("  $d Blood Marker(s) next to ${name(o)}"); addBlood(o, d, m) }
        checkElimination()
    }

    /**
     * Lotus Eater (Flower of Lytos): a Charge ACTION in which the charger does not move: after the Charge Bonus is rolled the target makes a forced charge move
     * of up to its Movement plus the bonus as close as it can get to the eater (free strikes as for any forced move). Climbs of more than 1", drops and Dangerous ground
     * stop the move rather than being braved.
     */
    private fun lotusEater(m: ModelState, a: Action.Cast, rng: Rng) {
        val t = model(a.targetId)
        act.movedOrCharged = true; act.charged = true; m.chargedThisTurn = true
        m.usedUp += "flower-of-lytos"
        val bonus = rollChargeBonus(m, rng)
        val allowance = t.def.move + bonus
        note("${name(m)} eats the Flower of Lytos: ${name(t)} must charge toward it (Movement ${t.def.move}+$bonus)")
        if (cannotBeMoved(t) || t.status == Status.OUT) { note("  ${name(t)} cannot be moved"); return }
        pathMover = t
        val sr = dijkstra(t.pos, allowance, { f, to -> board.passable(to) && !crowded(to, t) && !board.dangerous(to) && !climbs(f, to) && !falls(f, to) })
        val goal = sr.cost.keys.minWithOrNull(compareBy<Pos>({ if (touch(it, t, m)) 0 else 1 }, { cheb(it, m.pos) }, { sr.cost.getValue(it) }, { it.y }, { it.x })) ?: return
        if (goal == t.pos) { note("  ${name(t)} cannot get any closer"); return }
        val start = t.pos
        var moved = 0
        for (c in planTo(t.pos, goal, sr).cells) { if (over || !forcedStep(t, c, rng)) break; moved++ }
        if (moved > 0) motion?.invoke(Motion.Travel(t.id, listOf(start, t.pos), "charge"))
        note("  ${name(t)} is drawn to ${t.pos.x},${t.pos.y}${if (near(t, m)) ", in contact with ${name(m)}" else ""}")
    }

    /** Iscariot's Rope, Unsummon: the model takes itself Out of Action (as with any non-attack Out of Action, a scenario that scores them gives the opponent the points). The Trauma Step is a campaign matter. */
    private fun unsummon(m: ModelState) {
        m.usedUp += "iscariots-rope"
        m.status = Status.OUT
        note("${name(m)} unsummons itself with Iscariot's Rope: Out of Action")
        if (scenario.vpPerTenDucatsTaken) vp[1 - m.side] += (cost(m) + 9) / 10
        if (m.id == active?.id) act.ended = true
        checkElimination()
    }

    /** The default answer to Iscariot's Rope: a costly model on its last legs (Down, or heavy with Blood Markers) with an enemy close by. */
    fun autoUnsummon(m: ModelState): Boolean = cost(m) >= 50 && (m.status == Status.DOWN || m.blood >= 4) && enemiesOf(m).any { cheb(it.pos, m.pos) <= 8 }
    /** Iscariot's Rope is worth asking about: the bearer is Down or carries 3 or more Blood Markers. */
    fun inPeril(m: ModelState) = m.status == Status.DOWN || m.blood >= 3
    private val ropeBearers by lazy { models.filter { data.gearOf(it.def).any { g -> g.id == "iscariots-rope" } } }
    /** After each ACTION, the other side's rope bearers in peril may unsummon (between ACTIONS, including during another model's Activation). */
    private fun unsummonWindow() {
        val a = active ?: return
        for (o in ropeBearers) {
            if (o.side == a.side || !o.onTable || !o.alive || "iscariots-rope" in o.usedUp || !inPeril(o)) continue
            if (choosers[o.side]?.unsummon(this, o) == true) unsummon(o)
        }
    }

    private fun doSpecial(m: ModelState, a: Action.Cast, rng: Rng) {
        m.spellsCast += a.spell
        val t = if (a.targetId >= 0) model(a.targetId) else null
        motion?.invoke(Motion.Special(m.id, castLabel(a), a.targetId, FxStyle.spell(a.spell, "SPELL" in (data.rules[a.spell]?.tags ?: emptyList()))))
        when (a.spell) {
            "aim" -> if (riskySuccess(m, rng, actionRoll(m, a)!!.net, "AIM")) { act.aimed = true; note("${name(m)} takes aim: +2 DICE on Ranged Attacks this activation") } else act.ended = true
            "god-is-with-us" -> if (riskySuccess(m, rng, actionRoll(m, a)!!.net, "GOD IS WITH US!")) {
                addBlessing(t!!); note("${name(m)} blesses ${name(t)}: a Blessing Marker (${t.blessing})")
            } else act.ended = true
            "speak-a-blessing" -> {
                val dice = testDice(m, blessRoll(m, actionRoll(m, a)!!.net, false, "SPEAK A BLESSING"), false, "SPEAK A BLESSING")
                val tdm = taediumSwap(m, "SPEAK A BLESSING", dice)
                val rolled = SuccessRoll.rollDetailed(dice, rng)
                val ok = SuccessRoll.classify(rolled.sum) != RollResult.FAILURE
                taediumOutcome(m, tdm, ok)
                emit("SPEAK A BLESSING - ${t!!.def.name}", m, t, listOf(successStep("BLESSING", dice, rolled)), if (ok) "BLESSED" else "NOTHING HAPPENS", if (ok) Tone.GOOD else Tone.BAD)
                if (ok) { addBlessing(t); note("${name(m)} speaks a blessing over ${name(t)}: a Blessing Marker (${t.blessing})") } else { note("  the blessing fails"); lanxFail(m) }
            }
            "rend-the-world" -> rendTheWorld(m, a, rng)
            "lotus-eater" -> lotusEater(m, a, rng)
            "hellfire-spit" -> doShoot(m, t!!, HELLFIRE_SPIT, rng)
            "unsummon" -> unsummon(m)
            "hold-your-fire" -> { forcedNext = a.targetId; act.ended = true; note("${name(m)}: Hold Your Fire! The opponent must activate ${name(t!!)} next") }
            "treat" -> if (riskySuccess(m, rng, actionRoll(m, a)!!.net, "TREAT")) {
                if (a.cmd == "stand") { t!!.status = Status.ACTIVE; note("${name(m)} stands ${name(t)} up") }
                else if (presenceBlocks(t!!)) note("  ${markerLock(t)}: the Blood Marker cannot be removed from ${name(t)}")
                else { val had = t.blood; t.blood = maxOf(0, t.blood - 1); note("${name(m)} treats ${name(t)}: -1 Blood Marker"); if (had > t.blood) virtuousRewards(m) }
            } else act.ended = true
            "arise-and-be-healed" -> if (riskySuccess(m, rng, actionRoll(m, a)!!.net, "ARISE AND BE HEALED!")) {
                if (t!!.status == Status.DOWN) { t.status = Status.ACTIVE; note("${name(m)} raises ${name(t)}: it stands up") }
                if (presenceBlocks(t)) note("  ${markerLock(t)}: Markers cannot be removed from ${name(t)}")
                else { val n = (rng.d6() + 1) / 2; val had = t.blood; t.blood = maxOf(0, t.blood - n); note("${name(m)} heals ${name(t)}: -${had - t.blood} Blood Marker(s)"); if (had > t.blood) virtuousRewards(m) }
            } else act.ended = true
            "away-serpents" -> {
                t!!
                if (riskySuccess(m, rng, actionRoll(m, a)!!.net, "AWAY SERPENTS!")) { placeDown(t); note("${name(m)} orders ${name(t)} to crawl like a snake: it is taken Down") } else act.ended = true
            }
            "infanticide" -> {
                t!!.status = Status.OUT
                note("${name(m)} brands ${name(t)} with the mark of Moloch: it is taken Out of Action, and the next Goetic Spell costs no Sin Markers")
                act.freeSpell = true
                checkElimination()
            }
            "mocking-reflection" -> {
                act.borrowed = mockable(t!!)
                note("${name(m)} mimics ${name(t)}: its ACTIONS (${act.borrowed.joinToString { data.rules[it]?.name ?: it }}) can be taken as its own")
            }
            "blessed-psalm" -> { m.blessing--; addBlessing(t!!); note("${name(m)} sings a Blessed Psalm: a Blessing Marker passes to ${name(t)} (${t.blessing})") }
            "devour-the-guilty" -> {
                t!!
                val ok = if (t.side != m.side) riskySuccess(m, rng, actionRoll(m, a)!!.net, "DEVOUR THE GUILTY")
                else {
                    val dd = testDice(m, actionRoll(m, a)!!.net, false, "DEVOUR"); val tdm = taediumSwap(m, "DEVOUR", dd); val rr = SuccessRoll.rollDetailed(dd, rng)
                    val okd = SuccessRoll.classify(rr.sum) != RollResult.FAILURE
                    emit("DEVOUR -> ${t.def.name}", m, t, listOf(successStep("DEVOUR", dd, rr)), if (okd) "DEVOURED" else "NOTHING", Tone.WARN)
                    taediumOutcome(m, tdm, okd); okd
                }
                if (ok) { m.devoured = t; t.inside = true; t.status = Status.DOWN; note("${name(m)} devours ${name(t)}!") }
                else if (t.side != m.side) act.ended = true
                else note("  ${name(m)} fails to devour ${name(t)}")
            }
            "purge" -> {
                // Mercenaries Compendium p.14: the Purge ACTION has no roll. The model lands Down within 1", or stays inside if there is no room;
                // either way the Sin Eater may not Devour that model again in this Activation.
                val d = m.devoured
                release(m, "Purge", stayIfNoRoom = true)
                if (d != null) act.purged = d.id
            }
            "set-mine" -> {
                val md = testDice(m, actionRoll(m, a)!!.net, false, "SET MINE")
                val tdm = taediumSwap(m, "SET MINE", md)
                val rolled = SuccessRoll.rollDetailed(md, rng)
                val ok = SuccessRoll.classify(rolled.sum) != RollResult.FAILURE
                taediumOutcome(m, tdm, ok)
                emit("SET MINE - ${m.def.name}", m, null, listOf(successStep("SET MINE", md, rolled)), if (ok) "SUCCESS" else "FAILED", if (ok) Tone.GOOD else Tone.BAD)
                if (!ok) lanxFail(m)
                if (ok) terrainPiece(m.pos)?.let { mines += Mine(it, m.id); note("${name(m)} mines the terrain piece") }
            }
            "battering-ram" -> for (v in ramTargets(m)) {
                val dice = testDice(m, actionRoll(m, a, v)!!.net, false, "BATTERING RAM")
                val tdm = taediumSwap(m, "BATTERING RAM", dice)
                val rolled = SuccessRoll.rollDetailed(dice, rng)
                val ok = SuccessRoll.classify(rolled.sum) != RollResult.FAILURE
                taediumOutcome(m, tdm, ok)
                emit("BATTERING RAM - ${v.def.name}", m, v, listOf(successStep("HIT", dice, rolled)), if (ok) "DOWN" else "RESISTED", if (ok) Tone.GOOD else Tone.BAD)
                if (ok) { v.status = Status.DOWN; note("  ${name(v)} is bowled over by the Living Battering Ram") }
            }
            "wind-amulet" -> { m.usedUp += "wind-amulet"; m.windActive = true; note("${name(m)} uses the Wind Amulet: +3\" Movement this activation") }
            "ilm-al-mizan" -> if (riskySuccess(m, rng, actionRoll(m, a)!!.net, "ILM-AL-MIZAN")) {
                if (t!!.status == Status.DOWN) { t.status = Status.ACTIVE; note("${name(m)}'s 'Ilm al-Mizan: ${name(t)} stands back up at no cost to its movement") }
                val n = (rng.d6() + 1) / 2
                if (t.blood > 0) { if (presenceBlocks(t)) note("  ${markerLock(t)}: the Blood Markers cannot be removed from ${name(t)}") else { t.blood = maxOf(0, t.blood - n); note("${name(m)} restores ${name(t)}: -$n Blood Marker(s)") } }
            } else act.ended = true
            "school-of-medicine" -> {
                val md = testDice(m, actionRoll(m, a)!!.net, false, "SCHOOL OF MEDICINE")
                val rolled = SuccessRoll.rollDetailed(md, rng)
                val ok = SuccessRoll.classify(rolled.sum) != RollResult.FAILURE
                emit("SCHOOL OF MEDICINE - ${t!!.def.name}", m, t, listOf(successStep("MEDICINE", md, rolled)), if (ok) "HEALED" else "FAILED", if (ok) Tone.GOOD else Tone.BAD)
                if (ok) {
                    if (a.cmd == "stand") { t.status = Status.ACTIVE; note("${name(m)}'s School of Medicine stands ${name(t)} up") }
                    else if (presenceBlocks(t)) note("  ${markerLock(t)}: the Blood Markers cannot be removed from ${name(t)}")
                    else { val had = t.blood; t.blood = maxOf(0, t.blood - 2); note("${name(m)}'s School of Medicine treats ${name(t)}: -2 Blood Markers"); if (had > t.blood) virtuousRewards(m) }
                }
            }
            "elemental-change" -> if (riskySuccess(m, rng, actionRoll(m, a)!!.net, "ELEMENTAL CHANGE")) { m.element = a.cmd; note("${name(m)} changes its element to ${a.cmd}") } else act.ended = true
            "torture" -> {
                act.fought = true
                val td = testDice(m, actionRoll(m, a)!!.net, false, "TORTURE")
                val tdm = taediumSwap(m, "TORTURE", td)
                val rolled = SuccessRoll.rollDetailed(td, rng)
                val ok = SuccessRoll.classify(rolled.sum) != RollResult.FAILURE
                taediumOutcome(m, tdm, ok)
                emit("TORTURE - ${t!!.def.name}", m, t, listOf(successStep("HIT", td, rolled)), if (ok) "SUCCESS" else "FAILED", if (ok) Tone.GOOD else Tone.BAD)
                if (!ok) lanxFail(m)
                if (ok) { t.status = Status.DOWN; m.sin++; note("  ${name(t)} is put Down by torture; ${name(m)} gains a Sin Marker (${m.sin})") }
            }
            "wrack" -> {
                // Wrack with Pain (Altar of Torment): an Injury Roll for the Tortured model with up to +3 INJURY DICE, 2 Sin Markers next to the Altar for each of those dice.
                // Blood Markers next to the Altar can be spent for more INJURY DICE as usual; a Down result counts as a Minor Hit; Out of Action ends the torture.
                val al = altars[a.cmd.toInt()]
                val v = al.victim!!
                val (asked, spendAsked) = choosers[m.side]?.wrackWithPain(this, m, al) ?: (autoWrack(al) to 0)
                val added = asked.coerceIn(0, 3); val spent = spendAsked.coerceIn(0, al.blood)
                al.blood -= spent
                val dice = added + spent
                val mod = -minOf(3, Resolver.armourOf(data, v.def.key))
                val rolled = Injury.rollDetailed(dice, false, rng)
                var outcome = Injury.classify(rolled.sum + mod)
                if (outcome == InjuryOutcome.DOWN) outcome = InjuryOutcome.MINOR_HIT
                al.sin += 2 * added
                val step = injuryStep(dice, mod, false, rolled)
                emit("WRACK WITH PAIN - ${v.def.name}", m, null, listOf(step), when (outcome) { InjuryOutcome.OUT_OF_ACTION -> "OUT OF ACTION"; InjuryOutcome.MINOR_HIT -> "MINOR HIT"; else -> "NO EFFECT" }, if (outcome == InjuryOutcome.OUT_OF_ACTION) Tone.BAD else Tone.GOOD)
                note("  ${name(m)} wracks ${name(v)} with $added INJURY DICE${if (spent > 0) " and $spent spent Blood Marker(s)" else ""}: ${2 * added} Sin Markers next to the Altar (${al.sin})")
                when (outcome) {
                    InjuryOutcome.MINOR_HIT -> { al.blood = minOf(6, al.blood + 1); note("  a Blood Marker is placed next to the Altar (${al.blood})") }
                    InjuryOutcome.OUT_OF_ACTION -> { al.victim = null; al.blood = 0; note("  ${name(v)} dies on the Altar: the torture ends and its Blood Markers are removed") }
                    else -> {}
                }
            }
            "submit" -> {
                // Submit (Altar of Torment): the Wretched leaves the battlefield and the warband, and the Altar holds a Tortured model.
                val al = altars[a.cmd.toInt()]
                m.status = Status.OUT; m.freed = true; al.victim = m
                act.ended = true
                note("${name(m)} submits to the Altar of Torment and leaves the warband")
                checkElimination()
            }
            "tempt-fate" -> {
                // Astragaloi, Tempt Fate ACTION (Lust, p.27): once per game the target's player bets less than 7, exactly 7 or more than 7 against a 2D6 roll.
                t!!
                m.usedUp += "astragaloi"
                val bet = (choosers[t.side]?.temptFate(this, t, m) ?: 1).coerceIn(-1, 1)
                val roll = rng.d6() + rng.d6()
                val right = Integer.signum(roll - 7) == bet
                val betText = when (bet) { -1 -> "less than 7"; 0 -> "exactly 7"; else -> "more than 7" }
                note("${name(m)} tempts fate: ${name(t)}'s player bets $betText and the dice show $roll: ${if (right) "right" else "wrong"}")
                if (bet != 0) {
                    m.sin = minOf(6, m.sin + 1)
                    if (!right) { t.status = Status.DOWN; note("  ${name(t)} is taken Down; ${name(m)} gains a Sin Marker (${m.sin})") } else note("  ${name(m)} gains a Sin Marker (${m.sin})")
                } else if (right) { addBlessing(t); note("  ${name(t)} gains a Blessing Marker (${t.blessing})") }
                else { m.sin = minOf(6, m.sin + 3); t.status = Status.DOWN; note("  ${name(t)} is taken Down; ${name(m)} gains 3 Sin Markers (${m.sin})") }
            }
            "break-vessel" -> { m.usedUp += "chthonic-vessel"; m.sin += 2; note("${name(m)} breaks the Chthonic Vessel: +2 Sin Markers (${m.sin})") }
            "fortify" -> if (riskySuccess(m, rng, actionRoll(m, a)!!.net, "FORTIFY")) { m.fortified = true; note("${name(m)} fortifies: COVER until it moves") } else act.ended = true
        }
    }

    /** MINED terrain: a model that moves into contact with it sets it off (Combat Engineers defuse it; NEGATE MINED ignores it). False if the move must stop. */
    private fun checkMines(m: ModelState, rng: Rng): Boolean {
        for (mine in mines.toList()) {
            if (mine.cells.none { cheb(it, m.pos) <= 1 }) continue
            if ("defuse-mine" in m.def.abilities) {
                val own = mine.setter == m.id
                if (own || riskySuccess(m, rng, 0, "DEFUSE MINE")) { mines.remove(mine); note("${name(m)} defuses the mine"); continue }
                note("${name(m)} fails to defuse the mine (1.1: it does not detonate); the move ends"); act.ended = true; return false
            }
            if ("NEGATE MINED" in m.def.keywords) continue
            mines.remove(mine)
            note("${name(m)} sets off a mine!")
            applyHazardInjury(m, 0, rng, "is hit by a mine")
            if (m.alive && !negates(m, "SHRAPNEL")) { addBlood(m, 1); note("  SHRAPNEL: +1 Blood Marker on ${name(m)}") }
            if (m.status != Status.ACTIVE) return false
        }
        return true
    }

    fun castOptions(m: ModelState): List<Action.Cast> {
        if (act.ended || !m.alive) return emptyList()
        val out = ArrayList<Action.Cast>()
        out += specialOptions(m)
        val pool = spellBlood(m.side)
        val enemies = enemiesOf(m)
        fun see(t: ModelState) = board.hasLos(m.pos, t.pos)
        for (spell in m.def.abilities + act.borrowed + (if ("craven-vassalage-moloch" in m.def.abilities) listOf("burning-inferno") else emptyList())) {
            val costs = castCosts[spell] ?: continue
            if (!spellAvailable(m, spell)) continue
            // After Infanticide the spell costs no Sin Markers: a variable cost is paid at its maximum, whatever the pool holds.
            for (c in (if (act.freeSpell) listOf(costs.max()) else costs.filter { it <= pool })) when (spell) {
                "light-of-samael" -> enemies.filter { cheb(m.pos, it.pos) <= 24 && see(it) }.forEach { out += Action.Cast(spell, it.id, c) }
                "exquisite-pain" -> models.filter { it.onTable && it.alive && it.id != m.id && see(it) && it.blood < 6 }.forEach { out += Action.Cast(spell, it.id, c) }
                "what-is-yours-is-mine" -> models.filter { it.onTable && it.id != m.id && it.blood > 0 && see(it) }.forEach { out += Action.Cast(spell, it.id, c) }
                "burning-inferno" -> if (m.def.ranged != null) enemies.filter { cheb(m.pos, it.pos) <= 36 && see(it) }.forEach { out += Action.Cast(spell, it.id, c) }
                "raining-blood" -> { val near = enemies.filter { cheb(m.pos, it.pos) <= 18 }.sortedBy { cheb(m.pos, it.pos) }; if (near.size >= c) out += Action.Cast(spell, near.first().id, c, near.take(c).joinToString(",") { it.id.toString() }) }
                "charm-of-acedia" -> if (!m.acedia) out += Action.Cast(spell, -1, c)
                "slavemaster" -> for (f in alliesOf(m).filter { it.def.id.startsWith("yoke-fiend") && cheb(m.pos, it.pos) <= 18 }) {
                    out += Action.Cast(spell, f.id, c, "sacrifice")
                    if (f.status != Status.ACTIVE) continue
                    val engaged = enemiesOf(f).filter { near(f, it) }
                    if (engaged.isNotEmpty()) { for (e in engaged) for (w in meleeWeapons(f)) out += Action.Cast(spell, f.id, c, "fight:${e.id}:${w.id}") }
                    else {
                        out += Action.Cast(spell, f.id, c, "move")
                        for (w in rangedWeapons(f)) for (e in enemiesOf(f)) if (w.range != null && cheb(f.pos, e.pos) <= w.range && board.hasLos(f.pos, e.pos)) out += Action.Cast(spell, f.id, c, "shoot:${e.id}:${w.id}")
                    }
                }
                "uncaring-gluttony" -> for (e in enemies.filter { !it.activated }) for (g in e.def.gear.filter { "EQUIPMENT" in data.rule(it).tags }) out += Action.Cast(spell, e.id, c, g)
                "call-of-the-flesh" -> out += Action.Cast(spell, -1, c)
                "left-hand-path" -> if ((act.movedOrCharged || act.dashed) && !act.charged) {
                    val picks = ArrayList<Pos>()
                    val cands = (0 until board.width).flatMap { x -> (0 until board.height).map { y -> Pos(x, y) } }.filter { p ->
                        walkable(p, m) && !board.dangerous(p) && touchesTerrain(p) && cheb(p, m.pos) in 3..24 && enemies.none { e -> touch(p, m, e) }
                    }.sortedWith(compareBy({ p -> enemies.minOfOrNull { e -> cheb(p, e.pos) } ?: 0 }, { it.y }, { it.x }))
                    for (p in cands) { if (picks.size >= 6) break; if (picks.all { q -> cheb(p, q) >= 3 }) picks += p }
                    picks.forEach { out += Action.Cast(spell, -1, c, "${it.x},${it.y}") }
                }
                "necrotic-gaze" -> models.filter { it.onTable && it.id != m.id && cheb(m.pos, it.pos) <= 24 && see(it) }.forEach { out += Action.Cast(spell, it.id, c) }
                "goetic-portal" -> {
                    val cands = (-6..6).flatMap { dx -> (-6..6).map { dy -> Pos(m.pos.x + dx, m.pos.y + dy) } }.filter { p ->
                        p != m.pos && board.inBounds(p) && walkable(p) && !board.dangerous(p) && board.heightAt(p) == board.heightAt(m.pos)
                    }.sortedWith(compareBy({ p -> enemies.minOfOrNull { e -> cheb(p, e.pos) } ?: 0 }, { it.y }, { it.x }))
                    val picks = ArrayList<Pos>()
                    for (p in cands) { if (picks.size >= 6) break; if (picks.all { q -> cheb(p, q) >= 2 }) picks += p }
                    picks.forEach { out += Action.Cast(spell, -1, c, "${it.x},${it.y}") }
                    // Taking an adjacent enemy on a base of 32mm or smaller along: it reappears within 1" of the Warlock.
                    for (e in enemies.filter { near(m, it) && it.def.baseMm <= 32 }) for (p in picks) out += Action.Cast(spell, e.id, c, "${p.x},${p.y}")
                }
                "greedy-hearts" -> if (greedyTakes(m).isNotEmpty()) out += Action.Cast(spell, -1, c)
                "undo-creation" -> undoTargets(m).forEach { out += Action.Cast(spell, -1, c, "${it.x},${it.y}") }
                "dispassionate-gaze" -> enemies.filter { cheb(m.pos, it.pos) <= 12 && see(it) }.forEach { out += Action.Cast(spell, it.id, c) }
                "entropys-arrow" -> if (act.taken == 0) out += Action.Cast(spell, -1, c)
                "fools-reward" -> if (m.def.ranged != null) enemies.filter { cheb(m.pos, it.pos) <= 8 && see(it) }.forEach { out += Action.Cast(spell, it.id, c) }
                "coveted-position" -> models.filter { it.onTable && it.id != m.id && cheb(m.pos, it.pos) <= 12 && see(it) &&
                    models.none { o -> o.onTable && o.id != m.id && o.id != it.id && near(o, it) } }.forEach { out += Action.Cast(spell, it.id, c) }
            }
        }
        return out
    }

    /**
     * Greedy Hearts (Greed): what the caster can take from models within 3" that are at or above the Weregild Threshold, as (model, kind) pairs.
     * It takes Blessing Markers from anyone (denying the enemy) and Sin Markers from anyone while it is DEMONIC; Blood Markers are left where they are.
     */
    fun greedyTakes(m: ModelState): List<Pair<ModelState, String>> {
        val out = ArrayList<Pair<ModelState, String>>()
        for (o in models.filter { it.onTable && it.id != m.id && cheb(it.pos, m.pos) <= 3 }.sortedBy { if (it.side != m.side) 0 else 1 }) {
            val v = ducatValue(o) ?: continue
            if (v < (if (o.side != m.side) thresholdFor(o) else weregildThreshold())) continue
            if (o.blessing > 0 && m.blessing < 6) out += o to "blessing"
            if (o.sin > 0 && "DEMONIC" in m.def.keywords && m.sin < 6) out += o to "sin"
        }
        return out
    }

    /** A Goetic Spell not yet cast this Activation; with a Shroud of Balak, also the one spell it has cast once (Weltschmerz Weave), and nothing once it has been doubled. */
    private fun spellAvailable(m: ModelState, spell: String): Boolean {
        if (act.doubled) return false
        if (spell !in m.spellsCast) return true
        return data.gearOf(m.def).any { it.id == "shroud-of-balak" } && act.castSpells.size == 1 && act.castSpells[0] == spell
    }

    private fun doCast(m: ModelState, a: Action.Cast, rng: Rng) {
        if (a.spell in SPECIALS) { doSpecial(m, a, rng); return }
        if (act.freeSpell) { act.freeSpell = false; note("  Brand of Moloch: the spell costs no Sin Markers") }
        else if (!payBlood(a.cost, m.side, m, a.spell.replace('-', ' ').replaceFirstChar { it.uppercase() })) return
        m.spellsCast += a.spell
        if (a.spell in castCosts) { if (a.spell in act.castSpells) act.doubled = true; act.castSpells += a.spell }
        motion?.invoke(Motion.Special(m.id, castLabel(a), a.targetId, FxStyle.spell(a.spell, "SPELL" in (data.rules[a.spell]?.tags ?: emptyList()))))
        val t = if (a.targetId >= 0) model(a.targetId) else null
        note("${name(m)} casts ${a.spell.replace('-', ' ')} (${a.cost} Sin Markers)${if (t != null) " on ${name(t)}" else ""}")
        when (a.spell) {
            "charm-of-acedia" -> m.acedia = true
            "dispassionate-gaze" -> {
                // Spell (Cost 1, Sloth p.40): 1 Blood Marker next to the target, 2 if it has already Activated this Turn.
                val n = if (t!!.activated) 2 else 1
                note("  Dispassionate Gaze: $n Blood Marker(s) next to ${name(t)}${if (t.activated) " (it has already Activated)" else ""}")
                addBlood(t, n, m)
            }
            "entropys-arrow" -> {
                // Spell (Cost 2, Sloth p.40): the Activation ends at once; once every other friendly model has Activated, this one Activates again.
                m.deferred = true; act.ended = true
                note("  Entropy's Arrow: ${name(m)}'s Activation ends; it will Activate again after the other friendly models")
            }
            "greedy-hearts" -> {
                var left = 6; var got = 0
                for ((o, kind) in greedyTakes(m)) {
                    if (left <= 0) break
                    val n = if (kind == "blessing") minOf(left, o.blessing, 6 - m.blessing) else minOf(left, o.sin, 6 - m.sin)
                    if (n <= 0) continue
                    if (kind == "blessing") { o.blessing -= n; m.blessing += n } else { o.sin -= n; m.sin += n }
                    left -= n; got += n; note("  ${name(m)} takes $n ${kind.uppercase()} Marker(s) from ${name(o)}")
                }
                if (got == 0) note("  Greedy Hearts finds nothing to take")
            }
            "raining-blood" -> for (id in a.cmd.split(',').map { it.toInt() }) { val e = model(id); if (e.alive) { addBlood(e, 1, m); note("  Blood rains on ${name(e)}") } }
            "call-of-the-flesh" -> { lureCaller = m; act.ended = true }
            "uncaring-gluttony" -> { t!!.def = data.model(t.def.key + "+~" + a.cmd); note("  ${name(t)} chews up its ${data.rule(a.cmd).name}") }
            "necrotic-gaze" -> {
                t!!
                gazeMod(m, t, note = true)
                val dice = testDice(m, actionRoll(m, a)!!.net, false, "NECROTIC GAZE")
                val tdm = taediumSwap(m, "NECROTIC GAZE", dice)
                val rr = SuccessRoll.rollDetailed(dice, rng)
                val res = SuccessRoll.classify(rr.sum)
                taediumOutcome(m, tdm, res != RollResult.FAILURE)
                emit("NECROTIC GAZE -> ${t.def.name}", m, t, listOf(successStep("GAZE", dice, rr)), if (res == RollResult.FAILURE) "NOTHING" else "BLOOD", if (res == RollResult.FAILURE) Tone.BAD else Tone.GOOD)
                if (res != RollResult.FAILURE) {
                    val before = t.blood
                    addBlood(t, if (before == 0) 1 else minOf(6, before * 2) - before, m)
                    note("  Necrotic Gaze: Blood Markers on ${name(t)} $before -> ${t.blood}")
                } else note("  Necrotic Gaze fails")
            }
            "goetic-portal" -> {
                val (x, y) = a.cmd.split(':')[0].split(',').map { it.toInt() }
                val oldPos = m.pos
                m.pos = Pos(x, y)
                note("  ${name(m)} steps through a Goetic Portal to $x,$y")
                if (t != null && t.alive && !cannotBeMoved(t)) {
                    val spot = board.neighbors(m.pos).filter { walkable(it) && !board.dangerous(it) }.minByOrNull { cheb(it, oldPos) }
                    if (spot != null) { t.pos = spot; note("  ${name(t)} is dragged through the portal to ${spot.x},${spot.y}") }
                }
            }
            "left-hand-path" -> { val (x, y) = a.cmd.split(',').map { it.toInt() }; m.pos = Pos(x, y); note("  ${name(m)} steps through the Left-Hand Path to $x,$y") }
            "slavemaster" -> {
                t!!
                val parts = a.cmd.split(':')
                when (parts[0]) {
                    "sacrifice" -> { t.status = Status.OUT; note("  ${name(t)} is sacrificed") ; checkElimination() }
                    "move" -> {
                        val foes = enemiesOf(t)
                        val plans = allMovePlansFor(t)
                        val best = plans.filter { (_, pl) -> planHazards(t, pl).isEmpty() }.keys
                            .minWithOrNull(compareBy({ c -> foes.minOfOrNull { e -> cheb(c, e.pos) } ?: 0 }, { it.y }, { it.x }))
                        if (best != null) { t.pos = best; note("  ${name(t)} moves toward the enemy") }
                    }
                    "fight" -> { val v = model(parts[1].toInt()); val w = data.weapon(parts[2]); repeat(cleaveCount(w)) { if (!over && v.alive && t.alive && near(t, v)) resolveAttack(t, w, v, rng) } }
                    "shoot" -> { val v = model(parts[1].toInt()); if (!over) resolveAttack(t, data.weapon(parts[2]), v, rng) }
                }
            }
            "exquisite-pain" -> addBlood(t!!, a.cost, m)
            "what-is-yours-is-mine" -> { val n = minOf(a.cost, t!!.blood); t.blood -= n; m.blood = minOf(6, m.blood + n) }
            "coveted-position" -> { val p = m.pos; m.pos = t!!.pos; t.pos = p }
            "light-of-samael" -> {
                t!!
                val from = t.pos
                applyHazardInjury(t, 0, rng, "is struck by the Light of Samael")
                if (t.alive && t.def.baseMm <= 40 && !cannotBeMoved(t)) {
                    val dx = (from.x - m.pos.x).toDouble(); val dy = (from.y - m.pos.y).toDouble()
                    val len = Math.hypot(dx, dy).coerceAtLeast(1.0)
                    var pos = from
                    for (i in 1..rng.d6()) {
                        val next = Pos(Math.round(from.x + dx / len * i).toInt(), Math.round(from.y + dy / len * i).toInt())
                        if (next == pos || !walkable(next) || climbs(pos, next)) break
                        pos = next
                    }
                    if (pos != from) { t.pos = pos; note("  ${name(t)} is driven back") }
                }
                checkElimination()
            }
            "undo-creation" -> {
                // Spell (Cost 3, Wrath p.37): the terrain piece gains DANGEROUS TERRAIN (FIRE) for the rest of the game.
                val spot = a.cmd.split(',').let { Pos(it[0].toInt(), it[1].toInt()) }
                val piece = undoPieces().firstOrNull { spot in it }
                if (piece != null) { board = board.withFire(piece); note("  Undo Creation: the terrain at ${spot.x},${spot.y} (${piece.size} cells) is DANGEROUS TERRAIN (FIRE) for the rest of the game") }
            }
            "fools-reward" -> {
                t!!
                // Spell (Cost 1): a FLAMETHROWER, SHRAPNEL Ranged Attack at 8". A target left standing may fill its pockets (+10 ducats for its side, 15, 20...): the caster then attacks again.
                var n = 0
                while (!over) {
                    resolveAttack(m, data.weapon("fools-reward-attack"), t, rng)
                    if (!t.alive || over) break
                    val gain = 10 + 5 * n
                    if (choosers[t.side]?.fillPockets(this, t, gain) != true) break
                    pocketed[t.side] += gain; n++
                    note("  ${name(t)} fills its pockets: +$gain ducats for side ${if (t.side == 0) "A" else "B"} (${pocketed[t.side]} in all)")
                }
                checkElimination()
            }
            "burning-inferno" -> {
                t!!
                infernoCost = a.cost
                // A BLAST, FIRE, SCATTER Ranged Attack whose radius is the Sin Markers paid: the target and everything the blast reaches
                // (friends included) take a full Injury Roll with the weapon's keywords, so FIRE adds its extra Blood Marker to each of them.
                try { blast(m, data.weapon("burning-inferno"), t, a.cost, rng) } finally { infernoCost = 0 }
                checkElimination()
            }
        }
    }

    // ---------- The Black Klismos of Envy (Court compendium, pp.28-31) ----------
    /** Petty Noble: the Hell Knights of a side with 2 or more of them in the warband can complete the Petty Noble deed (a 6th Sin Marker next to one of them). */
    private fun pettyNobleCheck() {
        for (side in 0..1) {
            val ks = models.filter { it.side == side && "petty-noble" in it.def.abilities }
            if (ks.size >= 2 && ks.any { it.sin >= 6 }) deed(side, "Petty Noble")
        }
    }
    /** At the start of each Turn, before anyone Activates, the friendly Hell Knight with the fewest Sin Markers gains one (the player chooses among ties). */
    private fun pettyNobleSin() {
        for (side in 0..1) {
            val ks = models.filter { it.side == side && it.alive && "petty-noble" in it.def.abilities }
            if (ks.isEmpty()) continue
            val fewest = ks.minOf { it.sin }
            val tied = ks.filter { it.sin == fewest }
            val pick = (if (tied.size == 1) tied[0] else choosers[side]?.pettyNoble(this, side, tied))?.takeIf { it in tied } ?: tied.first()
            if (pick.sin < 6) { pick.sin++; note("Petty Noble: ${name(pick)} gains a Sin Marker (${pick.sin})") }
        }
        pettyNobleCheck()
    }
    /** Meat Shield: the AI lets a Wretched take the hit when the shielded model is worth more. */
    fun autoMeatShield(target: ModelState, wretched: ModelState) = cost(target) > cost(wretched)
    private var shielding = false
    /** Attacks that hit several models at once cannot be passed to a Wretched (BLAST, Flame Cannon). */
    private fun hitsMany(w: WeaponDef) = blastRadius(w) > 0 || w.id == "flame-cannon"

    /** A keyword a Lying Knife can borrow for one Melee Attack: its label, the tags it adds and the effects it adds. */
    class Mercurial(val label: String, val tags: List<String>, val effects: List<tc.engine.data.Effect>)
    /** What the target's Melee Weapons offer: Critical, Fire, Shrapnel and the effect keywords (+INJURY MODIFIER, +INJURY DICE, IGNORE ARMOUR, DEADLY, AGONISING, +DICE). */
    fun mercurialOptions(t: ModelState): List<Mercurial> {
        val out = ArrayList<Mercurial>()
        for (tw in borrowableWeapons(t).distinctBy { it.id }) {
            fun add(kw: String, tags: List<String>, effects: List<tc.engine.data.Effect>) {
                if (out.none { it.label == "${tw.name}: $kw" }) out += Mercurial("${tw.name}: $kw", tags, effects)
            }
            for (tag in tw.tags) when (tag) {
                "CRITICAL" -> add("Critical", listOf("CRITICAL"), tw.effects.filter { it.stat == tc.engine.data.Stat.CRIT_BONUS })
                "FIRE", "SHRAPNEL" -> add(tag.lowercase().replaceFirstChar { it.uppercase() }, listOf(tag), emptyList())
            }
            for (e in tw.effects.filter { it.conditions.isEmpty() && it.scope != tc.engine.data.Scope.DEFENDING }) when (e.stat) {
                tc.engine.data.Stat.INJ_MOD -> add("+${e.amount} Injury Modifier", emptyList(), listOf(e))
                tc.engine.data.Stat.INJ_DICE -> add("+${e.amount} Injury Dice", emptyList(), listOf(e))
                tc.engine.data.Stat.IGNORE_ARMOUR -> add("Ignore Armour", emptyList(), listOf(e))
                tc.engine.data.Stat.DEADLY -> add("Deadly", emptyList(), listOf(e))
                tc.engine.data.Stat.AGONISING -> add("Agonising Injuries", emptyList(), listOf(e))
                tc.engine.data.Stat.HIT_DICE -> if (e.amount > 0) add("+${e.amount} Dice", emptyList(), listOf(e))
                else -> {}
            }
        }
        return out
    }
    /**
     * The Melee Weapons a Mercurial Blade can pick on [t] (Envy, p.31). An ability's attack is not a Melee Weapon (Insectile Stingers, p.14: "even though
     * it does not have a Melee Weapon"), nor is the Usurper's Saw-Wire's De-Coronate, an attack made with a piece of Equipment (p.31).
     */
    fun borrowableWeapons(t: ModelState): List<WeaponDef> = meleeWeapons(t).filter { "ABILITY-ATTACK" !in it.tags && it.id != "de-coronate" }
    /** The AI's pick for the Mercurial Blade: the keyword that does most (Ignore Armour, Deadly, injury dice, injury modifier...). */
    fun autoMercurial(options: List<String>): Int {
        fun score(l: String): Int = when {
            "Ignore Armour" in l -> 100; "Deadly" in l -> 90
            "Injury Dice" in l -> 30 * (Regex("\\+(\\d+)").find(l.substringAfter(": "))?.groupValues?.get(1)?.toInt() ?: 1)
            "Injury Modifier" in l -> 18 * (Regex("\\+(\\d+)").find(l.substringAfter(": "))?.groupValues?.get(1)?.toInt() ?: 1)
            "Fire" in l -> 12; "Shrapnel" in l -> 10; "Critical" in l -> 8; "Dice" in l -> 14; else -> 1
        }
        return options.indices.maxByOrNull { score(options[it]) } ?: -1
    }
    private var mercurial: Mercurial? = null

    /** Usurper's Saw-Wire, De-Coronate: the Melee Attack the carrier may make once per game in place of a Melee Weapon. */
    private fun deCoronate(m: ModelState): List<WeaponDef> =
        if (m.def.melee != null && data.gearOf(m.def).any { it.id == "usurpers-saw-wire" } && "usurpers-saw-wire" !in m.usedUp && (m.id != active?.id || act.fightWeapons.isEmpty())) listOf(data.weapon("de-coronate")) else emptyList()

    /** What an enemy's Warband Entry offers a Pyrite Mirror Pavise (Mocking Reflection): its ACTIONS from abilities, Goetic Powers included, never Battlekit. */
    private val BORROWABLE = setOf("aim", "god-is-with-us", "arise-and-be-healed", "away-serpents", "blessed-psalm", "hold-your-fire", "set-mine", "fortify")
    /** Brand of Moloch: the cost of the dearest Goetic Spell the model could cast for free that its Sin Markers cannot pay for now (0 if none). */
    fun freeSpellGain(m: ModelState): Int =
        (m.def.abilities + act.borrowed).filter { it !in m.spellsCast }.mapNotNull { castCosts[it]?.max() }.filter { it > spellBlood(m.side) }.maxOrNull() ?: 0
    private fun mockable(e: ModelState): Set<String> = e.def.abilities.filter { it in BORROWABLE || it in castCosts }.toSet()

    // ---------- Altar of Torment (Glory Item Cartulary) ----------
    /** A model with an Altar of Torment among its gear (the Glory item, or the 60-ducat one of a Flesh Divan warband). */
    fun carriesAltar(m: ModelState) = data.gearOf(m.def).any { it.id.startsWith("altar-of-torment") }
    private fun altarCells(anchor: Pos) = setOf(anchor, Pos(anchor.x + 1, anchor.y), Pos(anchor.x, anchor.y + 1), Pos(anchor.x + 1, anchor.y + 1))
    /** The altar of `side`'s warband a model stands within 1" of (own Altars only: its Sin Markers are the warband's). */
    fun nearAltar(m: ModelState, al: Altar) = al.placed && al.cells.any { cheb(it, m.pos) <= (if (baseSizes) Sizes.clearance(m.def.baseMm, 25) else 1) }
    /**
     * Pain Engine (before deployment): the carrier's player may torture one friendly Wretched on the Altar; it leaves the warband (it is not a casualty). The cheapest
     * Wretched is the one taken. Returns the Altar, which has no place on the table until [placeAltar] sets it up.
     */
    fun setUpPainEngine(carrier: ModelState, torture: Boolean): Altar {
        val al = Altar(carrier.side, carrier); altars += al
        val victim = if (torture) models.filter { it.side == carrier.side && it.alive && it.def.id.startsWith("wretched") && !it.inside }.minByOrNull { cost(it) } else null
        if (victim != null) {
            victim.status = Status.OUT; victim.freed = true; al.victim = victim
            note("Pain Engine: ${name(carrier)}'s player tortures ${name(victim)} on the Altar of Torment (it leaves the warband)")
        }
        return al
    }
    /** The top-left cells where a 2 x 2 Altar can stand wholly inside the side's Deployment Zone on open, empty ground. */
    fun altarAnchors(side: Int): Set<Pos> {
        val zone = Deployment.zoneCells(this, side).filter { board.at(it) == Terrain.OPEN && board.obstacleAt(it) == 0 }.toSet()
        return zone.filter { a -> altarCells(a).all { it in zone } }.toSet()
    }
    /** Where the AI sets the Altar: as close to its carrier as the zone allows. */
    fun aiAltarAnchor(al: Altar): Pos? = altarAnchors(al.owner).minByOrNull { cheb(it, al.carrier.pos) * 100 + it.x + it.y }
    /** Sets the Altar on the table: its cells become impassable. */
    fun placeAltar(al: Altar, anchor: Pos) {
        require(anchor in altarAnchors(al.owner)) { "$anchor is not a legal place for the Altar of Torment" }
        al.cells = altarCells(anchor); board = board.withPieces(al.cells)
        note("Side ${'A' + al.owner} sets up its Altar of Torment at ${anchor.x},${anchor.y}")
    }
    /** The AI's use of a set-up that no player is asked about (a game that is not deployed by hand): Pain Engine on every Altar, each set near its carrier. */
    fun autoAltars() {
        for (c in models.filter { carriesAltar(it) && altars.none { al -> al.carrier === it } }) {
            val al = setUpPainEngine(c, true)
            aiAltarAnchor(al)?.let { placeAltar(al, it) }
        }
    }
    /** The INJURY DICE the AI adds to a Wrack with Pain: all 3, since the Sin Markers are what the Altar is for and another Wretched can Submit (0 when there is nobody on it). */
    fun autoWrack(al: Altar): Int = if (al.victim == null) 0 else 3

    /** Markers needed to turn an Injury Roll into a Bloodbath Roll. */
    /** Sin Markers (1.1): a Goetic Spell removes Sin Markers from friendly DEMONIC models on the battlefield. */
    private fun spellPool(side: Int): List<ModelState> = models.filter { spellUnits(it, side) > 0 }
    fun spellBlood(side: Int) = models.sumOf { spellUnits(it, side) } + altars.filter { it.owner == side }.sumOf { it.sin }

    /**
     * Markers `m` offers to pay for `side`'s Goetic Spells: the Sin Markers of a friendly DEMONIC model on the battlefield, or - for a model devoured by one of the
     * side's Sin Eaters (Mercenaries Compendium p.14) - its Blood Markers and Sin Markers alike.
     */
    fun spellUnits(m: ModelState, side: Int): Int = when {
        !m.alive -> 0
        m.inside -> if (models.any { it.devoured === m && it.side == side }) m.sin + m.blood else 0
        m.side == side && ("DEMONIC" in m.def.keywords || sideHas(side, "vetiti-voluptas")) -> m.sin
        else -> 0
    }

    /** Takes `n` markers off `m` for a spell: Sin Markers first, then (a devoured model) Blood Markers. */
    private fun takeUnits(m: ModelState, n: Int) { val s = minOf(m.sin, n); m.sin -= s; m.blood -= (n - s) }

    /**
     * Removes `cost` Sin Markers from the side's friendly DEMONIC models: the ones the side's chooser names when `caster` is given and the choice
     * matters, otherwise from the models holding most first. False (nothing removed) if the side does not have enough.
     */
    private fun payBlood(cost0: Int, side: Int, caster: ModelState? = null, what: String = ""): Boolean {
        val pool = spellPool(side)
        val altarSin = altars.filter { it.owner == side }.sumOf { it.sin }
        if (pool.sumOf { spellUnits(it, side) } + altarSin < cost0) return false
        if (cost0 <= 0) return true
        // Sin Markers next to an Altar of Torment count as if next to a friendly DEMONIC model. They are spent first: no model holds them, so none is lost with a model that falls.
        var cost = cost0
        for (al in altars.filter { it.owner == side && it.sin > 0 }) {
            val take = minOf(al.sin, cost); al.sin -= take; cost -= take
            note("  $what: $take Sin Marker${if (take == 1) "" else "s"} from the Altar of Torment")
            if (cost == 0) return true
        }
        val total = pool.sumOf { spellUnits(it, side) }
        if (caster != null && pool.size > 1 && total > cost) {
            val pick = choosers[side]?.paySin(this, caster, what, cost, pool)
            if (pick != null && pick.values.all { it > 0 } && pick.values.sum() == cost && pick.all { (id, n) -> pool.any { it.id == id && spellUnits(it, side) >= n } }) {
                for ((id, n) in pick) takeUnits(model(id), n)
                note("  $what: ${pick.entries.joinToString { (id, n) -> "$n Sin Marker${if (n == 1) "" else "s"} from ${name(model(id))}" }}")
                return true
            }
        }
        var left = cost
        for (p in pool.sortedByDescending { spellUnits(it, side) }) { val take = minOf(spellUnits(p, side), left); takeUnits(p, take); left -= take; if (left == 0) break }
        return true
    }

    /** Sin Markers spent on the Burning Inferno being resolved (1: BLAST 1"; 2: BLAST 2" + AP; 3: BLAST 3", AP and IGNORE ARMOUR on a direct hit). */
    private var infernoCost = 0
    private fun courtSide(side: Int) = models.any { it.side == side && it.def.faction == "Court" }

    /**
     * Places `n` Blood Markers on `t`. Court warband rules (1.1): Mortal Suffering - a DEMONIC attacker that would deal a Blood Marker
     * to an enemy takes a Sin Marker instead; Perversion of God's Law - a DEMONIC model with Sin Markers may lose one instead of a Blood Marker.
     */
    fun addBlood(t: ModelState, n0: Int, by: ModelState? = null) {
        // Berserker (Éire Rangers): Blood Markers are never placed on the model under any circumstances.
        if ("berserker" in t.def.abilities) { if (n0 > 0) note("  Berserker: no Blood Markers are placed on ${name(t)}"); return }
        var n = n0
        // Vetiti Voluptas (Lust, p.25): an ACTION that would put 2 or more Blood Markers on another friendly model puts 1 there and a Sin Marker on the model taking it.
        if (n >= 2 && by != null && by.side == t.side && by.id != t.id && by.id == active?.id && sideHas(by.side, "vetiti-voluptas")) {
            n = 1; by.sin++; note("  Vetiti Voluptas: only 1 Blood Marker on ${name(t)}; ${name(by)} gains a Sin Marker (${by.sin})")
        }
        repeat(n) {
            val demonicHit = by != null && by.side != t.side && "DEMONIC" in by.def.keywords && courtSide(by.side)
            if (demonicHit && !mortalSufferingOff[by!!.side] && choosers[by.side]?.mortalSuffering(this, by, t, "Mortal Suffering") != false) {
                by.sin++; note("  Mortal Suffering: ${name(by)} gains a Sin Marker (${by.sin}) instead of placing a Blood Marker on ${name(t)}")
            } else if (demonicHit && sideHas(by!!.side, "avaritian-audit") && by.id == active?.id && (ducatValue(t) ?: 0) >= thresholdFor(t) && ducatValue(t) != null &&
                choosers[by.side]?.mortalSuffering(this, by, t, "Avaritian Audit") != false) {
                by.sin++; note("  Avaritian Audit: ${name(t)} is worth ${ducatValue(t)} (Threshold ${thresholdFor(t)}): ${name(by)} gains a Sin Marker (${by.sin})")
            } else if ("DEMONIC" in t.def.keywords && t.sin > 0 && courtSide(t.side) && choosers[1 - t.side]?.perversion(this, t, by) != false) {
                t.sin--; note("  Perversion of God's Laws: ${name(t)} loses a Sin Marker instead of a Blood Marker (${t.sin})")
            } else t.blood = minOf(6, t.blood + 1)
        }
    }

    fun bloodbathCost(t: ModelState, attacker: ModelState? = null): Int {
        val base = if (t.status == Status.DOWN || (attacker != null && concentrated(attacker, t))) 3 else 6
        val pills = if (t.def.baseMm <= 32 && data.gearOf(t.def).any { it.id == "martyrdom-pills" }) 1 else 0   // Martyrdom Pills: 1 less Blood Marker needed
        return maxOf(2, base - pills)                                                                            // never below 2
    }

    /** One attack. A Lying Knife first borrows a keyword (Mercurial Blade) from one Melee Weapon of its target. */
    private fun resolveAttack(a: ModelState, w: WeaponDef, t: ModelState, rng: Rng, dive: Boolean = a.divingBonus && w.kind == WeaponKind.MELEE, skipHit: Boolean = false, forceCrit: Boolean = false): Boolean {
        if (w.id != "lying-knife" || shielding || mercurial != null || t.side == a.side) return resolveAttackCore(a, w, t, rng, dive, skipHit, forceCrit)
        val opts = mercurialOptions(t)
        val i = if (opts.isEmpty()) -1 else (choosers[a.side]?.mercurialBlade(this, a, t, opts.map { it.label }) ?: autoMercurial(opts.map { it.label })).coerceIn(-1, opts.size - 1)
        if (i < 0) return resolveAttackCore(a, w, t, rng, dive, skipHit, forceCrit)
        val pick = opts[i]
        note("  Mercurial Blade: ${name(a)}'s Lying Knife borrows ${pick.label} from ${name(t)}")
        mercurial = pick
        try { return resolveAttackCore(a, w.copy(tags = w.tags + pick.tags), t, rng, dive, skipHit, forceCrit) } finally { mercurial = null }
    }

    private fun resolveAttackCore(a: ModelState, w0: WeaponDef, t: ModelState, rng: Rng, dive: Boolean, skipHit: Boolean, forceCrit: Boolean): Boolean {
        // Undying Fire (Apollyon's Ember, Wrath p.38): all the wearer's Melee Attacks have FIRE.
        val w = if (w0.kind == WeaponKind.MELEE && "FIRE" !in w0.tags && data.gearOf(a.def).any { it.id == "apollyons-ember" }) w0.copy(tags = w0.tags + "FIRE") else w0
        val attackCtx = attackContext(a, w, t, dive = dive)
        if (w.kind == WeaponKind.MELEE && a.id == active?.id) {
            if (act.meleeAttacks == 0) { act.firstMelee = w.id; act.firstMeleeTarget = t.id }
            act.meleeAttacks++
        }
        val (resolved, odds0) = cache.get(attackCtx)
        val spec = resolved.spec
        val attackBase: () -> tc.engine.rules.Explanation = {
            val dist = cheb(a.pos, t.pos)
            val situation = buildList {
                add("${a.def.name} attacks ${t.def.name} with ${w.name}")
                if (w.kind == WeaponKind.RANGED) add("Distance $dist\" of the weapon's ${w.range}\": ${if (attackCtx.range == tc.engine.rules.RangeBand.LONG) "long range (beyond half)" else "short range"}")
                if (attackCtx.targetDown) add("The target was Down")
                if (attackCtx.attackerCharged && w.kind == WeaponKind.MELEE) add("The attacker charged this activation")
            }
            tc.engine.rules.Explain.attack("${w.name}: ${a.def.name} → ${t.def.name}", situation, resolved, odds0)
        }
        val friendly = t.side == a.side
        val wasDown = t.status == Status.DOWN
        if (w.kind == WeaponKind.MELEE && wasDown && a.id == active?.id && !act.devoured && "DEMONIC" in a.def.keywords && sideHas(a.side, "omnia-devoranda")) {
            act.devoured = true; a.sin++; note("  Omnia Devoranda: ${name(a)} attacks a Down model and gains a Sin Marker (${a.sin})")
        }
        val verb = if (w.kind == WeaponKind.RANGED) "shoots" else "strikes"
        val before = t.status

        // The defending side may spend the attacker's Blood Markers for -1 DICE on its to-hit roll.
        var hitNet = spec.hitNet
        rollNotes.clear()
        if (a.inside) { hitNet -= 3; rollNote("Devoured: attacking its captor", a.def.name, -3) }          // a devoured model attacking its captor: -3 DICE
        // Envious (Envy, p.28): Blood Markers cannot be spent for -DICE on a Yoke Fiend's Melee Attack while another friendly Yoke Fiend is within 1".
        val envious = w.kind == WeaponKind.MELEE && "envious" in a.def.abilities && models.any { it.id != a.id && it.side == a.side && it.onTable && it.alive && it.def.id.startsWith("yoke-fiend") && near(it, a) }
        if (envious && a.blood > 0 && !spec.autoHit && !skipHit && !friendly) note("  Envious: ${name(t)}'s side cannot spend ${name(a)}'s Blood Markers (another Yoke Fiend is within 1\")")
        if (!spec.autoHit && !skipHit && !friendly && a.blood > 0 && !envious && !("absolute-faith" in a.def.abilities && w.kind == WeaponKind.RANGED)) {
            val cap = 6
            // Overindulgence (Gluttony, p.33): a side that spends Blood Markers next to enemy models must spend as many as it can.
            val j = (if (sideHas(t.side, "overindulgence")) minOf(cap, a.blood) else choosers[t.side]?.spendOnAttackRoll(this, a, w, t, resolved) ?: 0).coerceIn(0, minOf(cap, a.blood))
            if (j > 0) { a.blood -= j; hitNet -= j; note("  ${name(t)}'s side spends $j of ${name(a)}'s Blood Markers: -$j to hit"); rollNote("Blood Markers spent by the defending side", a.def.name, -j) }
        }
        if (!spec.autoHit && !skipHit) hitNet = blackHeart(a, hitNet, false, "${w.name} -> ${t.def.name}")
        val acediaHit = !spec.autoHit && !skipHit && acediaActive && a.id == active?.id
        if (acediaHit) { acediaActive = false; rollNote("Charm of Acedia: the hit roll is an automatic success", a.def.name, null) }
        if (!spec.autoHit && !skipHit && !acediaHit) hitNet = blessRoll(a, hitNet, false, "${w.name} -> ${t.def.name}")
        // Taedium Operandi (Sloth, p.39): once per Activation a friendly DEMONIC model's Success Roll can become a Risky Success Roll for Sin Markers.
        val taediumRisky = !spec.autoHit && !skipHit && !acediaHit &&
            taediumSwap(a, "${w.name} -> ${t.def.name}", hitNet, alreadyRisky = "RISKY" in w.tags || (w.kind == WeaponKind.MELEE && data.gearOf(t.def).any { "TAKWIN BIRD" in it.tags }))
        val hitRolled = if (spec.autoHit || acediaHit || skipHit) null else SuccessRoll.rollDetailed(hitNet, rng)
        val roll = if (hitRolled == null) (if (forceCrit) RollResult.CRITICAL else RollResult.SUCCESS) else SuccessRoll.classify(hitRolled.sum, spec.critAt)
        taediumOutcome(a, taediumRisky, roll != RollResult.FAILURE)
        val title = "${w.name} -> ${t.def.name}"
        val hitStep = hitRolled?.let { successStep("HIT", hitNet, it) }
        lastHitSum = hitRolled?.sum ?: 0
        if ("FUMBLE" in w.tags && hitRolled != null && hitRolled.sum == 2) {
            note("  FUMBLE: ${name(a)} drops the ${w.name} at its own feet!")
            emit(title, a, t, listOfNotNull(hitStep), "FUMBLE", Tone.BAD, attackBase)
            applyHazardInjury(a, 0, rng, "is caught by its own ${w.name}")
            checkElimination()
            return false
        }
        if (roll == RollResult.FAILURE) {
            note("${name(a)} $verb ${name(t)} with ${w.name}: miss")
            if (w.kind == WeaponKind.MELEE && a.id == active?.id && data.gearOf(t.def).any { "TAKWIN BIRD" in it.tags }) { act.ended = true; note("  Takwin Anqa Bird: the failed attack was a Risky roll; ${name(a)}'s activation ends") }
            if ("RISKY" in w.tags && a.id == active?.id) { act.ended = true; note("  RISKY weapon: the failed Success Roll ends the activation") }
            else if (a.id == active?.id && lanxRisky(a)) lanxFail(a)
            emit(title, a, t, listOfNotNull(hitStep), "MISS", Tone.BAD, attackBase)
            motion?.invoke(Motion.Strike(a.id, t.id, w.name, w.kind == WeaponKind.RANGED, "MISS", before, FxStyle.of(w)))
            if ("time-slip" in t.def.abilities && !friendly) timeSlip(t)
            return false
        }
        val critical = roll == RollResult.CRITICAL
        // Meat Shield (Envy, p.29): a model within 1" of a friendly Wretched of the Court may say the Wretched takes the hit and make the Injury Roll for it instead (not against attacks that hit several models).
        if (!friendly && "meat-shield" in t.def.abilities && !shielding && !hitsMany(w)) {
            val wr = models.filter { it.side == t.side && it.id != t.id && it.onTable && it.alive && it.def.id.startsWith("wretched") && near(it, t) }.minByOrNull { cost(it) }
            if (wr != null && (choosers[t.side]?.meatShield(this, t, wr, a) ?: autoMeatShield(t, wr))) {
                note("  Meat Shield: ${name(wr)} takes the hit meant for ${name(t)}")
                shielding = true
                try { return resolveAttackCore(a, w, wr, rng, dive, true, critical) } finally { shielding = false }
            }
        }
        if (a.id == active?.id && w.id == "jaws-of-iron") { act.snapTarget = t.id; note("  Snap Shut: +1 DICE on ${name(a)}'s melee attacks against ${name(t)} this activation") }
        if (w.id == "iron-maiden-flail" && a.crushed) { a.sin++; note("  Crushed Inside: ${name(a)} gains a Sin Marker (${a.sin})") }
        if (w.id == "tormentor-chain" && !friendly) {
            // Dragged Forwards: no Injury Roll; 1 Blood Marker (+1 for SHRAPNEL), then the target is dragged up to 12" toward the attacker.
            addBlood(t, 1, a); addBlood(t, 1, a)
            var moved = 0
            while (moved < 12 && !near(t, a)) {
                val next = Pos(t.pos.x + Integer.signum(a.pos.x - t.pos.x), t.pos.y + Integer.signum(a.pos.y - t.pos.y))
                if (!walkable(next) || occupied(next) || climbs(t.pos, next)) break
                if (!forcedStep(t, next, rng)) break
                moved++
            }
            note("  Dragged Forwards: ${name(t)} is dragged $moved\" toward ${name(a)}")
            emit(title, a, t, listOfNotNull(hitStep), "DRAGGED", Tone.GOOD, attackBase)
            return true
        }

        // Lance of Asmoday (Lust, p.27): Yours to Take drags the target up to D6" straight toward the attacker before the Injury Roll; New Sensations puts every enemy within 2" of the target Down on a Critical.
        if (w.id == "lance-of-asmoday" && !friendly && t.alive) {
            val d = rng.d6()
            var moved = 0
            while (moved < d && !near(t, a)) {
                val next = Pos(t.pos.x + Integer.signum(a.pos.x - t.pos.x), t.pos.y + Integer.signum(a.pos.y - t.pos.y))
                if (!board.inBounds(next) || !walkable(next) || occupied(next) || climbs(t.pos, next)) break
                if (!forcedStep(t, next, rng)) break
                moved++
            }
            if (moved > 0) note("  Yours to Take: ${name(t)} is pulled $moved\" toward ${name(a)}")
            if (critical) for (v in models.filter { it.onTable && it.alive && it.side != a.side && cheb(it.pos, t.pos) <= 2 }) if (v.status != Status.DOWN) { v.status = Status.DOWN; note("  New Sensations: ${name(v)} is taken Down") }
            if (!t.alive || over) return true
        }
        val bloodAtHit = t.blood
        // The attacking side may spend the target's Blood Markers for +INJURY DICE or a Bloodbath Roll.
        var spend = InjurySpend.NONE
        if (!friendly && t.blood > 0) {
            val q = if (sideHas(a.side, "overindulgence")) InjurySpend(extraDice = t.blood) else choosers[a.side]?.spendOnInjury(this, a, w, t, resolved, critical) ?: InjurySpend.NONE
            val need = if (q.bloodbath) bloodbathCost(t, a) else 0
            if (q.extraDice >= 0 && need + q.extraDice <= t.blood) spend = q
        }
        val bloodbath = spend.bloodbath
        if (bloodbath || spend.extraDice > 0) {
            t.blood -= (if (bloodbath) bloodbathCost(t, a) else 0) + spend.extraDice
            note("  spends target's Blood Markers: ${if (bloodbath) "Bloodbath Roll" else ""}${if (spend.extraDice > 0) " +${spend.extraDice} injury dice" else ""}")
        }
        var dice = spec.injDice + (if (critical) spec.critBonus else 0) + spend.extraDice
        dice += elementalGuard(t, "FIRE" in w.tags || a.element == "FIRE", "GAS" in w.tags || a.element == "GAS").sumOf { (label, d) -> note("  ${name(t)}'s $label: $d INJURY DICE"); d }
        if ("SHRAPNEL" in w.tags && data.gearOf(t.def).any { "BALLISTIC BOX" in it.tags }) { dice -= 1; note("  ${name(t)}'s Ballistic Box Armour: -1 INJURY DICE") }
        var injMod = spec.injMod
        if (critical && ("BULLS EYE" in w.tags || "LIQUID FIRE" in w.tags || w.id == "vengeful-scripture")) {
            // Bull's Eye (Sniper Rifle) and Liquid Fire (Incendiary Grenade): a Critical Success ignores armour.
            injMod = cache.get(attackContext(a, w, t, dive = dive).copy(forceIgnoreArmour = true)).first.spec.injMod
            note("  critical hit: IGNORE ARMOUR")
        }
        if (w.id == "vengeful-scripture") {
            // Unmaking: +1 INJURY MODIFIER per Blood Marker next to the target (counted before any are spent); a Critical Success adds +1 INJURY DICE and the same again.
            injMod += bloodAtHit * (if (critical) 2 else 1)
            if (critical) dice += 1
            if (bloodAtHit > 0) note("  Unmaking: +${bloodAtHit * (if (critical) 2 else 1)} INJURY MODIFIER from $bloodAtHit Blood Marker(s)")
        }
        if (!friendly) {
            // Goetic Spells, paid in Sin Markers: Blood Magic (+1 INJURY DICE) and Blessing of the Serpent Moon (-1 modifier per 2 Sin Markers).
            if ("blood-magic" in a.def.abilities && "blood-magic" !in a.spellsCast && payBlood(1, a.side)) {
                a.spellsCast += "blood-magic"; dice += 1
                note("  ${name(a)} casts Blood Magic: +1 INJURY DICE")
            }
            if ("blessing-serpent-moon" in t.def.abilities) {
                val room = maxOf(0, 3 + injMod)
                val pairs = minOf(3, room, spellBlood(t.side) / 2)
                if (pairs > 0 && payBlood(pairs * 2, t.side)) {
                    injMod -= pairs
                    note("  ${name(t)} casts Blessing of the Serpent Moon: -$pairs INJURY MODIFIER")
                }
            }
        }
        if (!friendly && t.blessing > 0) {
            val bl = (choosers[t.side]?.spendBlessingOnInjury(this, t, a, dice) ?: autoBlessingInjury(t, dice)).coerceIn(0, t.blessing)
            if (bl > 0) { t.blessing -= bl; dice -= bl; note("  ${name(t)} spends $bl Blessing Marker(s): -$bl INJURY DICE") }
        }
        // Naamahrite Scourge, As the Tyrant Made Us (Lust, p.27): the target's player may add IGNORE ARMOUR to the Injury Roll (a Minor Hit then counts as No Effect); if not, the attacker gains a Sin Marker.
        var scourgeMinor = false
        if (w.id == "naamahrite-scourge" && !friendly) {
            val arm = Resolver.armourOf(data, t.def.key)
            if (choosers[t.side]?.scourgeIgnoreArmour(this, t, a, arm) ?: (arm <= 0)) {
                injMod = cache.get(attackCtx.copy(forceIgnoreArmour = true)).first.spec.injMod; scourgeMinor = true
                note("  As the Tyrant Made Us: ${name(t)}'s player adds IGNORE ARMOUR; a Minor Hit will count as No Effect")
            } else { a.sin = minOf(6, a.sin + 1); note("  As the Tyrant Made Us: ${name(a)} gains a Sin Marker (${a.sin})") }
        }
        val injRolled = Injury.rollDetailed(dice, bloodbath, rng, spec.deadly, spec.agonising, spec.melt)
        val total = injRolled.sum + injMod
        val r = AttackResult(true, critical, total, Injury.classify(total))
        var outcome = r.outcome
        if (scourgeMinor && outcome == InjuryOutcome.MINOR_HIT) { outcome = InjuryOutcome.NO_EFFECT; note("  The Minor Hit counts as No Effect") }
        val injStep = injuryStep(dice, injMod, bloodbath, injRolled)
        val bloodBefore = t.blood
        var spellLabel: String? = null
        if (!friendly && (outcome == InjuryOutcome.DOWN || outcome == InjuryOutcome.OUT_OF_ACTION) && "oracle-beast-cloak" in t.def.abilities &&
            t.oracleTurn != turn && payBlood(3, t.side)) {
            t.oracleTurn = turn; outcome = InjuryOutcome.NO_EFFECT; spellLabel = "ORACLE BEAST CLOAK: NO EFFECT"
            note("  ${name(t)} casts Oracle Beast Cloak: the injury is negated")
        }
        if (outcome == InjuryOutcome.OUT_OF_ACTION && "GOLEM" in t.def.keywords && !bloodbath) {
            outcome = InjuryOutcome.DOWN; note("  ${name(t)} is a GOLEM: Out of Action becomes Down")
        }
        if (r.outcome == InjuryOutcome.OUT_OF_ACTION && t.devoured != null) release(t, "the Sin Eater was taken Out of Action")
        if (outcome == InjuryOutcome.OUT_OF_ACTION && resolved.targetHasTough && !t.toughUsed) {
            t.toughUsed = true; outcome = InjuryOutcome.DOWN
            note("  ${name(t)}'s TOUGH turns Out of Action into Down")
        }
        if (outcome == InjuryOutcome.DOWN && data.gearOf(t.def).any { "STANDFAST" in it.tags }) {
            outcome = InjuryOutcome.MINOR_HIT; note("  ${name(t)}'s Machine Armour (Standfast): Down is treated as a Minor Hit")
        }
        if (outcome == InjuryOutcome.MINOR_HIT && slothAura(t)) { outcome = InjuryOutcome.DOWN; note("  Aura of Sloth: Minor Hit becomes Down") }
        var stayUp = false
        if (outcome == InjuryOutcome.DOWN && "too-proud-to-fall" in t.def.abilities && t.alive && payBlood(2, t.side)) {
            stayUp = true; note("  ${name(t)} casts Too Proud to Fall: stays standing")
        }
        if (!friendly && "DEMONIC" in a.def.keywords && sideHas(a.side, "exterminans-omnium") && (a.element == "FIRE" || w.tags.any { it == "FIRE" || it.startsWith("FIRE ") })) {
            a.sin++; note("  Exterminans Omnium: a FIRE attack makes ${name(a)} gain a Sin Marker (${a.sin})")
        }
        if (w.id == "assassins-dagger" && (outcome == InjuryOutcome.MINOR_HIT || outcome == InjuryOutcome.DOWN) && a.id == active?.id) act.slashed = true
        when (outcome) {
            InjuryOutcome.NO_EFFECT -> {}
            // Agonising Injuries (Torture Instrument) double the Blood Markers the roll causes
            InjuryOutcome.MINOR_HIT -> addBlood(t, if (spec.agonising) 2 else 1, a)
            InjuryOutcome.DOWN -> { addBlood(t, (if (t.status == Status.DOWN) 2 else 1) * (if (spec.agonising) 2 else 1), a); if (!stayUp) t.status = Status.DOWN }
            InjuryOutcome.OUT_OF_ACTION -> {
                t.status = Status.OUT
                // Usurper's Saw-Wire, Bitterly Unsatisfying: taking an enemy Out of Action with De-Coronate places 2 Sin Markers next to the attacker.
                if (w.id == "de-coronate" && t.side != a.side) { a.sin = minOf(6, a.sin + 2); note("  Bitterly Unsatisfying: ${name(a)} gains 2 Sin Markers (${a.sin})") }
                a.kills++; a.valueTaken += cost(t)
                a.killsThisActivation++
                if (t.side != a.side) a.enemyKills++
                if ("ELITE" in t.def.keywords) a.eliteKills++
                if (w.kind == WeaponKind.MELEE) a.meleeKillsThisTurn++
                if (scenario.vpPerTenDucatsTaken) vp[1 - t.side] += (cost(t) + 9) / 10   // friendly-fire losses also score for the opponent
                if (t.side != a.side) {
                if (bloodbath && t.enemyKills > 0) deed(a.side, "Personal Revenge")
                if (a.startedActivationDown && a.id == active?.id) deed(a.side, "Resist and Bite")
                if (a.meleeKillsThisTurn >= 2) deed(a.side, "Lord of War")
                if (a.eliteKills >= 2) deed(a.side, "Elite Hunter")
                if (a.enemyKills >= 3) deed(a.side, "Reaper")
                val ctx = attackContext(a, w, t, dive = dive)
                if (dive && w.kind == WeaponKind.MELEE) deed(a.side, "Death From Above")
                if (w.kind == WeaponKind.RANGED && "ELITE" in t.def.keywords && ctx.range == RangeBand.LONG && ctx.targetInCover) deed(a.side, "Sniper")
                }
            }
        }
        val newlyDown = outcome == InjuryOutcome.DOWN && !stayUp && !wasDown
        if (newlyDown && "DEMONIC" in a.def.keywords && sideHas(a.side, "omnia-devoranda")) { a.sin++; note("  Omnia Devoranda: ${name(a)} took ${name(t)} Down and gains a Sin Marker (${a.sin})") }
        if (!friendly && (newlyDown || outcome == InjuryOutcome.OUT_OF_ACTION) && sideHas(a.side, "potestas-negata"))
            models.filter { it.side == a.side && it.id != a.id && it.alive && "DEMONIC" in it.def.keywords && cheb(it.pos, a.pos) <= 6 }.forEach { it.sin++; note("  Potestas Negata: ${name(it)} gains a Sin Marker (${it.sin})") }
        if (w.id == "rocket-propelled-grenade" && t.alive && outcome != InjuryOutcome.OUT_OF_ACTION) blowBack(t, a, rng.d6(), rng)
        fireteamOf(a)?.let { t.teamHits[it] = a.id }
        if (t.alive) for (kw in listOf("FIRE", "SHRAPNEL", "GAS")) {
            // FIRE / SHRAPNEL / GAS: one extra Blood Marker even when the Injury Roll has no effect.
            val incendiary = kw == "FIRE" && w.kind == WeaponKind.RANGED && data.gearOf(a.def).any { "INCENDIARY" in it.tags && a.def.ammoOn[it.id] == w.id } && "incendiary-ammunition" !in a.usedUp
            if (a.element != kw && kw !in w.tags && w.tags.none { it == kw || it.startsWith("$kw ") } && !incendiary) continue
            if (kw == "FIRE" && "DEMONIC" in t.def.keywords) continue
            if (negates(t, kw) && !(kw == "FIRE" && "alchemical-fire" in a.def.gear)) continue
            val before = t.blood; addBlood(t, 1, a)
            if (t.blood > before) note("  $kw: +1 Blood Marker on ${name(t)}")
        }
        // Wounded Pride (Pride, p.19): Blood Markers an attack by a non-ELITE model places next to this model are placed next to the attacker too.
        if (!friendly && a.alive && t.blood > bloodBefore && "wounded-pride" in t.def.abilities && "ELITE" !in a.def.keywords) {
            val placed = t.blood - bloodBefore
            note("  Wounded Pride: ${name(t)} lashes back and places $placed Blood Marker(s) next to ${name(a)}")
            addBlood(a, placed, t)
        }
        // Lightbringer Rifle, Pride Comes Before the Fall (Pride, p.18): a Success or Critical Success makes a target within 2" of a ledge fall over the nearest one.
        if (w.id == "lightbringer-rifle" && roll != RollResult.FAILURE && t.alive && "FLYING" !in t.def.keywords) pushOverLedge(t, rng)
        // Vivisector, Inflict Pain: a Critical Success that leaves a small (40mm or less), non-ARTIFICIAL target standing moves it D3" straight away as a retreat.
        if (w.id == "vivisector" && roll == RollResult.CRITICAL && t.alive && outcome != InjuryOutcome.OUT_OF_ACTION && t.def.baseMm <= 40 && "ARTIFICIAL" !in t.def.keywords && !cannotBeMoved(t)) {
            val d = (rng.d6() + 1) / 2
            note("  Inflict Pain: ${name(t)} is driven back $d\"")
            blowBack(t, a, d, rng)
        }
        // Herodic Hammer, Press Down (Greed, p.23): a hit that leaves a small non-ELITE enemy (32mm or less) in the fight earns one more Melee Attack against it.
        if (w.id == "herodic-hammer" && !pressingDown && !friendly && roll != RollResult.FAILURE && a.alive && t.alive && "ELITE" !in t.def.keywords && t.def.baseMm <= 32 && !over) {
            note("  Press Down: ${name(a)} swings the Herodic Hammer again at ${name(t)}")
            pressingDown = true
            try { resolveAttack(a, w, t, rng) } finally { pressingDown = false }
        }
        if (w.kind == WeaponKind.MELEE && t.alive && t.blood > bloodBefore) {
            val placed = t.blood - bloodBefore
            if ("belly-of-the-beast" in t.def.abilities) { addBlood(a, 1, t); note("  Belly of the Beast: +1 Blood Marker on ${name(a)}") }
            if ("eater-of-the-flesh" in a.def.abilities && "DEMONIC" !in t.def.keywords && "BLACK GRAIL" !in t.def.keywords) {
                val eaten = if (presenceBlocks(a)) 0 else minOf(placed, a.blood); a.blood -= eaten
                if (eaten > 0) note("  Eater of the Flesh: ${name(a)} removes $eaten Blood Marker(s)")
            }
        }
        if (outcome == InjuryOutcome.OUT_OF_ACTION && w.kind == WeaponKind.MELEE && !friendly && "prize-specimens" in a.def.abilities && ("DEMONIC" in t.def.keywords || "BLACK GRAIL" in t.def.keywords)) {
            addBlessing(a); note("  Prize Specimens: ${name(a)} takes ${name(t)} Out of Action in melee and gains a Blessing Marker (${a.blessing})")
        }
        if (outcome == InjuryOutcome.OUT_OF_ACTION && "law-of-hell" in a.def.abilities && "ELITE" in t.def.keywords && t.side != a.side && a.alive) {
            a.status = Status.OUT; a.freed = true
            note("  ${name(a)} has won its freedom (Law of Hell) and leaves the game")
        }
        if (t.alive && t.side != a.side && bloodBefore < 6 && t.blood >= 6) deed(a.side, "Bloodletting")
        run {
            val toughNote = if (r.outcome == InjuryOutcome.OUT_OF_ACTION && outcome == InjuryOutcome.DOWN) "TOUGH: OUT -> DOWN" else null
            val label = spellLabel ?: toughNote ?: injStep.verdict
            val tone = when (outcome) { InjuryOutcome.DOWN -> Tone.WARN; InjuryOutcome.OUT_OF_ACTION -> Tone.BAD; else -> Tone.GOOD }
            emit(title, a, t, listOfNotNull(hitStep, injStep.copy(verdict = label, tone = tone)), (if (critical) "CRIT HIT" else "HIT") + " - " + label, tone, attackBase)
        }
        note("${name(a)} ${if (w.kind == WeaponKind.RANGED) "shoots" else "strikes"} ${name(t)} with ${w.name}: ${if (r.critical) "critical " else ""}hit${if (bloodbath) " (Bloodbath)" else ""}, ${outcome.name.lowercase().replace('_', ' ')}")
        if (t.id == active?.id && !t.alive) act.ended = true
        if (outcome == InjuryOutcome.OUT_OF_ACTION) checkElimination()
        motion?.invoke(Motion.Strike(a.id, t.id, w.name, w.kind == WeaponKind.RANGED, when (outcome) {
            InjuryOutcome.NO_EFFECT -> "NO EFFECT"; InjuryOutcome.MINOR_HIT -> "MINOR HIT"; InjuryOutcome.DOWN -> "DOWN"; InjuryOutcome.OUT_OF_ACTION -> "OUT OF ACTION"
        }, before, FxStyle.of(w)))
        return true
    }

    private fun checkElimination() {
        for (e in models.filter { !it.alive && it.devoured != null }) release(e, "the Sin Eater was taken Out of Action")
        for (s in 0..1) if (livingCount(s) == 0) finish(1 - s, "side ${'A' + s} eliminated")
    }

    private fun finish(w: Int, reason: String) {
        if (over) return
        over = true; winner = w; endReason = reason
        note("=== Game over: ${if (w < 0) "draw" else "side ${'A' + w} wins"} ($reason)")
    }

    // ---------- end of turn ----------
    /** Glorious Deeds that a warband's own rules add to the scenario's list (Petty Noble, Envy), worth 1 VP: the compendium gives no value of its own. */
    private val EXTRA_DEEDS = mapOf("Petty Noble" to 1)
    private fun deed(side: Int, name: String) {
        if ((name !in scenario.deedVp && !(name in EXTRA_DEEDS && scenario.deedVp.isNotEmpty())) || name in deeds[side]) return
        deeds[side][name] = turn
        note("  Glorious Deed for side ${'A' + side}: $name")
    }

    /**
     * Majority of the models standing on the objective wins control; ties and empty objectives are uncontrolled. The objective is the whole terrain
     * piece the marker `o` lies on (v1.1), or the 3x3 cells round the marker on a table that only has a point.
     * Unresolved in the bundled v1.1 text: ties (kept uncontrolled) and how a base lying half over the edge counts (its centre decides).
     */
    fun objectiveController(o: Pos): Int {
        val n = IntArray(2)
        val area = board.objectiveArea(o)
        for (m in models) if (m.onTable && m.pos in area) n[m.side]++
        return when { n[0] > n[1] -> 0; n[1] > n[0] -> 1; else -> -1 }
    }

    fun endTurn(rng: Rng) {
        if (over) return
        if (scenario.morale) { morale(rng); if (over) return }
        if (scenario.vpPerObjectiveEachTurn > 0) for (o in scenario.objectives) {
            val c = objectiveController(o)
            if (c >= 0) { vp[c] += scenario.vpPerObjectiveEachTurn; note("Side ${'A' + c} holds objective ${o.x},${o.y}: +${scenario.vpPerObjectiveEachTurn} VP") }
        }
        if (turn >= maxTurns) endOfGame()
    }

    private fun endOfGame() {
        for (e in models.filter { it.inside }) { e.inside = false; e.status = Status.OUT; note("${name(e)} is still inside a Sin Eater: taken Out of Action") }
        checkTrenchRaid()
        if (!scenario.usesVp) {
            val a = score(0); val b = score(1)
            finish(if (a > b) 0 else if (b > a) 1 else -1, "turn limit, ducats taken A=$a B=$b")
            return
        }
        for (s in 0..1) for (d in deeds[s].keys) vp[s] += scenario.deedVp[d] ?: EXTRA_DEEDS.getValue(d)
        finish(if (vp[0] > vp[1]) 0 else if (vp[1] > vp[0]) 1 else -1, "turn limit, VP A=${vp[0]} B=${vp[1]}")
    }

    /** The DICE on a side's Morale Check: a standing LEADER, Brave (Alba), and Philosophy, Poetry and Theology (House of Wisdom) while the Alchemist that has it is neither Down nor Out of Action. */
    fun moraleDice(s: Int): Int {
        val leader = models.any { it.side == s && it.status == Status.ACTIVE && "LEADER" in it.def.keywords }
        val philosophy = models.any { it.side == s && it.status == Status.ACTIVE && hasKit(it, "secret-philosophy") }
        return (if (leader) 1 else 0) + (if (models.any { it.side == s && "brave" in it.def.abilities }) 1 else 0) + (if (philosophy) 1 else 0)
    }

    private fun morale(rng: Rng) {
        val needs = BooleanArray(2) { s ->
            val down = models.count { it.side == s && it.status != Status.ACTIVE && !it.freed }
            !models.any { it.side == s && it.alive && "proud-defiance" in it.def.abilities } &&
                (shaken[s] || down * 2 >= rosterSize[s] - models.count { it.side == s && it.freed } + minOf(9, 3 * shrines[s]))
        }
        for (s in listOf(initiative, 1 - initiative)) {
            if (!needs[s]) continue
            val dice = moraleDice(s)
            val mr = SuccessRoll.rollDetailed(dice, rng)
            val pass = SuccessRoll.classify(mr.sum) != RollResult.FAILURE
            emit("MORALE - side ${'A' + s}", null, null, listOf(successStep("MORALE", dice, mr)), if (pass) "PASSED" else "FAILED", if (pass) Tone.GOOD else Tone.BAD)
            note("Morale check for side ${'A' + s}: ${if (pass) "pass" else "fail"}")
            if (pass) {
                shaken[s] = false
                if (!firstMoralePass) { firstMoralePass = true; deed(s, "Hold Your Ground") }
            }
            else if (shaken[s]) { finish(1 - s, "side ${'A' + s} flees"); return }
            else if (choosers[s]?.soundRetreat(this, s) == true) { finish(1 - s, "side ${'A' + s} sounds the retreat"); return }
            else shaken[s] = true
        }
    }

    // ---------- invariants (used by tests) ----------
    fun invariantViolations(): List<String> {
        val v = ArrayList<String>()
        val seen = HashSet<Pos>()
        for (m in models.filter { it.onTable }) {
            if (!board.passable(m.pos)) v += "${name(m)} is off the board or inside a wall"
            if (!seen.add(m.pos)) v += "two models share ${m.pos}"
            if (m.blood !in 0..6) v += "${name(m)} has ${m.blood} Blood Markers"
        }
        return v
    }

    // ---------- roll events (for UIs that show the dice) ----------
    /** Called on the game thread for every roll that matters. */
    var rollListener: ((RollEvent) -> Unit)? = null
    private var rollSeq = 0
    /** What changed the dice of the roll about to be made (Black Heart, Blessing or Blood Markers spent...), shown in the roll's explanation; the next [emit] takes them. */
    private val rollNotes = ArrayList<tc.engine.rules.ExplainLine>()
    private fun rollNote(label: String, source: String, dice: Int?) { rollNotes += tc.engine.rules.ExplainLine(label, source, dice, if (dice != null) tc.engine.rules.Kind.DICE else tc.engine.rules.Kind.INFO) }

    /** The explanation that goes with a roll result: each step's dice as rolled, the adjustments made at the table, then the calculation behind the odds (`base`). */
    private fun rollExplanation(title: String, steps: List<DiceStep>, outcome: String, notes: List<tc.engine.rules.ExplainLine>, base: (() -> tc.engine.rules.Explanation)?): tc.engine.rules.Explanation {
        val sections = ArrayList<tc.engine.rules.ExplainSection>()
        steps.forEachIndexed { i, s ->
            val lines = ArrayList<tc.engine.rules.ExplainLine>()
            val faces = s.dice.indices.joinToString(", ") { k -> if (s.kept.getOrElse(k) { true }) "${s.dice[k]}" else "(${s.dice[k]})" }
            lines += tc.engine.rules.ExplainLine("Rolled $faces" + (if (s.dice.size > 2) " (dice in brackets are dropped)" else "") + (if (s.flatMod != 0) ", ${if (s.flatMod > 0) "+" else ""}${s.flatMod} modifier" else "") + ": total ${s.total}")
            if (i == 0) lines += notes
            val injury = s.label == "INJURY" || s.label == "BLOODBATH"
            val chance = if (injury) "" else " (${tc.engine.rules.Explain.pct(SuccessRoll.passChance(s.netDice).toDouble())} to pass before rolling)"
            sections += tc.engine.rules.ExplainSection("${s.label.lowercase().replaceFirstChar { it.uppercase() }} roll", lines, "${s.verdict}$chance", pool = tc.engine.rules.DicePool(2, s.netDice))
        }
        if (steps.isEmpty()) sections += tc.engine.rules.ExplainSection("Result", notes.ifEmpty { listOf(tc.engine.rules.ExplainLine(outcome)) }, outcome)
        base?.invoke()?.let { b -> sections += b.sections.map { it.copy(title = "${b.title}: ${it.title}") } }
        return tc.engine.rules.Explanation(title, outcome, sections)
    }

    private fun emit(title: String, actor: ModelState?, target: ModelState?, steps: List<DiceStep>, outcome: String, tone: Tone, base: (() -> tc.engine.rules.Explanation)? = null) {
        val notes = rollNotes.toList(); rollNotes.clear()
        rollListener?.let { it(RollEvent(++rollSeq, turn, title, actor?.id, target?.id, steps, outcome, tone, rollExplanation(title, steps, outcome, notes, base))) }
        if (log != null) {
            // The log keeps every die: counted dice plain, dropped dice in brackets.
            val detail = steps.joinToString(" | ") { s ->
                s.label + " " + s.dice.indices.joinToString(" ") { i -> if (s.kept.getOrElse(i) { true }) "${s.dice[i]}" else "(${s.dice[i]})" } +
                    (if (s.netDice != 0) " ${if (s.netDice > 0) "+" else ""}${s.netDice}D" else "") +
                    (if (s.flatMod != 0) " ${if (s.flatMod > 0) "+" else ""}${s.flatMod}" else "") + " = ${s.total} ${s.verdict}"
            }
            note("  \uD83C\uDFB2 $title: $detail -> $outcome")
        }
    }
    private fun successStep(label: String, net: Int, rolled: tc.engine.dice.Pool.Rolled): DiceStep {
        val r = SuccessRoll.classify(rolled.sum)
        val (v, t) = when (r) { RollResult.CRITICAL -> "CRITICAL" to Tone.GOOD; RollResult.SUCCESS -> "SUCCESS" to Tone.GOOD; else -> "FAIL" to Tone.BAD }
        return DiceStep(label, rolled.dice, rolled.kept, net, 0, rolled.sum, v, t)
    }
    private fun injuryStep(net: Int, mod: Int, bloodbath: Boolean, rolled: tc.engine.dice.Pool.Rolled): DiceStep {
        val total = rolled.sum + mod
        val o = Injury.classify(total)
        val (v, t) = when (o) {
            InjuryOutcome.NO_EFFECT -> "NO EFFECT" to Tone.GOOD; InjuryOutcome.MINOR_HIT -> "MINOR" to Tone.GOOD
            InjuryOutcome.DOWN -> "DOWN" to Tone.WARN; InjuryOutcome.OUT_OF_ACTION -> "OUT OF ACTION" to Tone.BAD
        }
        return DiceStep(if (bloodbath) "BLOODBATH" else "INJURY", rolled.dice, rolled.kept, net, mod, total, v, t)
    }

    fun name(m: ModelState) = "${m.def.name}#${m.id}(${'A' + m.side})"
    private fun note(s: String) { log?.add(s) }
}

/**
 * The Ranged Attack of the Hellfire Spit ACTION (Iron Curule of Wrath, compendium p.36): an ability of a Pit Locust, not an item in any armoury.
 * Its profile (Range 4", ASSAULT, FIRE, FLAMETHROWER) lives in the engine and is not in the weapon list.
 */
internal val HELLFIRE_SPIT = WeaponDef(
    id = "hellfire-spit", name = "Hellfire Spit", kind = WeaponKind.RANGED, range = 4, hands = 0,
    tags = listOf("ASSAULT", "FIRE", "FLAMETHROWER", "INNATE"), effects = listOf(Effect(Stat.AUTO_HIT)),
)

/** How far to look for a route to a charge target that evaded: longer than any charge, so a charge that now falls short still heads the right way. */
private const val EVADE_SEARCH = 24
/** How many destinations the default evade choice compares: the farthest cells, and the farthest beside a friend. */
private const val EVADE_FAR_CELLS = 5
private const val EVADE_SCREEN_CELLS = 3
