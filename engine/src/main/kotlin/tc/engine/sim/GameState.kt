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
        internal set
    var turn = 0
    internal var acediaActive = false
    internal var lureCaller: ModelState? = null
    internal var pathMover: ModelState? = null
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
    internal var lastHitSum = 0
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

    // 1.1: the per-sin auras (Wrath, Envy, Lust, Pride, Sloth, Gluttony, Greed) are replaced by Aura of Sin on every Desecrated Saint.
    /** Court Sin warbands (October Rules Review): the abilities of a side, for the rules a whole warband has. */
    private val sideAbilities by lazy { (0..1).map { side -> models.filter { it.side == side }.flatMap { it.def.abilities }.toSet() } }
    fun sideHas(side: Int, id: String) = id in sideAbilities[side]
    /** A Sin warband replaces Mortal Suffering with a rule of its own. */
    internal val mortalSufferingOff by lazy { (0..1).map { side -> sideAbilities[side].any { data.rules[it]?.tags?.contains("NO-MORTAL-SUFFERING") == true } } }
    /** Part a Path (Ostentatious Ornamentation): the terrain pieces a bearer is in contact with (not Impassable ones), as (bearer, cells). Remembered until a bearer moves, dies or is chewed up. */
    internal var pathKey = 0
    internal var pathCells: List<Pair<ModelState, Set<Pos>>> = emptyList()
    internal val pathCarriers by lazy { models.filter { data.gearOf(it.def).any { g -> g.id == "ostentatious-ornamentation" } } }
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
    internal fun coverKeyword(m: ModelState) = m.fortified || data.gearOf(m.def).any { "COVER" in it.tags }
    /** Machine Armour halves the Charge Bonus (D3); Celtic Machine Armour (Kingdom of Alba) keeps the full D6. */
    internal fun bulkyCharge(m: ModelState) = data.gearOf(m.def).any { "BULKY" in it.tags } && "celtic-machine-armour" !in m.def.abilities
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
    internal fun chargeBonuses(m: ModelState): List<Int> {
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
    internal var offHandNow = false
    internal var resolvingFight = false
    /** Weltschmerz Weave (Shroud of Balak): no Dash ACTIONS. */
    fun noDash(m: ModelState) = data.gearOf(m.def).any { it.id == "shroud-of-balak" }
    // ---------- pathing ----------
    /** A route: the cells entered after the start, the cumulative movement spent on each, and whether it ends in a Diving Charge. */
    class Plan(val cells: List<Pos>, val cum: List<Int>, val dive: Boolean = false) {
        val cost get() = cum.lastOrNull() ?: 0
    }

    private class Node(val pos: Pos, val cost: Int, val risk: Int, val len: Int = 0)
    /** `transit` are cells the route may pass through but not stop on (a friendly model stands there). */
    internal class Search(val cost: Map<Pos, Int>, val risk: Map<Pos, Int>, val parent: Map<Pos, Pos>, val flyFrom: Pos? = null, val transit: Set<Pos> = emptySet()) {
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
    internal fun dijkstra(start: Pos, budget: Int, canStep: (Pos, Pos) -> Boolean, stopAt: (Pos) -> Boolean = { false }): Search {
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

    internal fun planTo(start: Pos, goal: Pos, sr: Search): Plan {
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

    internal fun walkable(p: Pos, m: ModelState? = null) = board.passable(p) && (if (m == null) !occupied(p) else !crowded(p, m))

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
    internal fun placeDown(v: ModelState) { addBlood(v, if (v.status == Status.DOWN) 2 else 1); v.status = Status.DOWN }

    /** A Sin Eater lets go of its devoured model: it is deployed Down within 1", or taken Out of Action if there is no room. */
    internal fun release(eater: ModelState, why: String, stayIfNoRoom: Boolean = false) {
        val d = eater.devoured ?: return
        val spot = releaseSpot(eater, d)
        if (spot == null && stayIfNoRoom && d.alive) { note("  ${name(d)} cannot be placed within 1\" of ${name(eater)} ($why): it stays inside"); return }
        eater.devoured = null; d.inside = false
        if (spot != null && d.alive) { d.pos = spot; d.status = Status.ACTIVE; placeDown(d); note("  ${name(d)} is released from ${name(eater)} ($why) and lands Down at ${spot.x},${spot.y}") }
        else if (d.alive) { d.status = Status.OUT; note("  ${name(d)} is released from ${name(eater)} ($why) with no room to land: taken Out of Action") }
    }

    /** Where a model released by a Sin Eater lands: a free cell within 1" of it (next to enemy models is fine), or null. */
    internal fun releaseSpot(eater: ModelState, d: ModelState): Pos? =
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
    internal var riskyFailed = false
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
    internal fun timeSlip(t: ModelState) {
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
    internal fun rollChargeBonus(m: ModelState, rng: Rng): Int = if ("charge-of-hatred" in m.def.abilities || noChargeBonus(m)) 0 else when {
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
    internal var pressingDown = false
    /** Ducats a side has been handed by Fool's Reward (a campaign Strongbox gain; it has no other use in a single game). */
    val pocketed = IntArray(2)

    /** The nearest free cell within 2" of [t] that is a drop of 3" or more (a ledge): [t] falls there and takes the Falling Injury Roll. */
    internal fun pushOverLedge(t: ModelState, rng: Rng) {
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
    internal fun blowBack(t: ModelState, from: ModelState, dist: Int, rng: Rng) {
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

    internal val coinSong = ArrayList<Boolean>()
    internal val ropeBearers by lazy { models.filter { data.gearOf(it.def).any { g -> g.id == "iscariots-rope" } } }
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

    internal var shielding = false
    /** A keyword a Lying Knife can borrow for one Melee Attack: its label, the tags it adds and the effects it adds. */
    class Mercurial(val label: String, val tags: List<String>, val effects: List<tc.engine.data.Effect>)
    internal var mercurial: Mercurial? = null

    /** Sin Markers spent on the Burning Inferno being resolved (1: BLAST 1"; 2: BLAST 2" + AP; 3: BLAST 3", AP and IGNORE ARMOUR on a direct hit). */
    internal var infernoCost = 0
    internal fun checkElimination() {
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
    internal fun deed(side: Int, name: String) {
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
    internal val rollNotes = ArrayList<tc.engine.rules.ExplainLine>()
    internal fun rollNote(label: String, source: String, dice: Int?) { rollNotes += tc.engine.rules.ExplainLine(label, source, dice, if (dice != null) tc.engine.rules.Kind.DICE else tc.engine.rules.Kind.INFO) }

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

    internal fun emit(title: String, actor: ModelState?, target: ModelState?, steps: List<DiceStep>, outcome: String, tone: Tone, base: (() -> tc.engine.rules.Explanation)? = null) {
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
    internal fun successStep(label: String, net: Int, rolled: tc.engine.dice.Pool.Rolled): DiceStep {
        val r = SuccessRoll.classify(rolled.sum)
        val (v, t) = when (r) { RollResult.CRITICAL -> "CRITICAL" to Tone.GOOD; RollResult.SUCCESS -> "SUCCESS" to Tone.GOOD; else -> "FAIL" to Tone.BAD }
        return DiceStep(label, rolled.dice, rolled.kept, net, 0, rolled.sum, v, t)
    }
    internal fun injuryStep(net: Int, mod: Int, bloodbath: Boolean, rolled: tc.engine.dice.Pool.Rolled): DiceStep {
        val total = rolled.sum + mod
        val o = Injury.classify(total)
        val (v, t) = when (o) {
            InjuryOutcome.NO_EFFECT -> "NO EFFECT" to Tone.GOOD; InjuryOutcome.MINOR_HIT -> "MINOR" to Tone.GOOD
            InjuryOutcome.DOWN -> "DOWN" to Tone.WARN; InjuryOutcome.OUT_OF_ACTION -> "OUT OF ACTION" to Tone.BAD
        }
        return DiceStep(if (bloodbath) "BLOODBATH" else "INJURY", rolled.dice, rolled.kept, net, mod, total, v, t)
    }

    fun name(m: ModelState) = "${m.def.name}#${m.id}(${'A' + m.side})"
    internal fun note(s: String) { log?.add(s) }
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
