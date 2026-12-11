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
    fun isAssault(w: WeaponDef) = "ASSAULT" in w.tags
    fun noChargeBonus(m: ModelState) = !isStrong(m) && data.weaponsOf(m.def).any { "HEAVY" in it.tags && !heavyIgnored(m, it) }
    fun cleaveCount(w: WeaponDef, m: ModelState? = null): Int =
        if (m != null && ((w.id == "teeth-and-claws" && "cleave-upgrade" in m.def.abilities) || (w.id == "pummelling-blows" && "formula-additional-arm" in m.def.gear))) 2
        else w.tags.firstOrNull { it.startsWith("CLEAVE") }?.substringAfter(' ')?.toIntOrNull() ?: 1
    /** The side whose Moves and Dashes can be split into several steps (the human seat); -1 for none. */
    var multiStepSide = -1
    internal val multiStep get() = active?.side == multiStepSide
    /** Indolent Elites (Gluttony, p.33): ELITE models of a Hungering Throne roll D3 for the Charge Bonus instead of D6. */
    fun indolent(m: ModelState) = sideHas(m.side, "starving-masses") && "ELITE" in m.def.keywords
    /** The Movement Characteristic as it stands: the Wind Amulet's +3, Thunderbolt of Alamut's +2, the Sandstorm's -1. */
    fun moveStat(m: ModelState): Int = maxOf(0, m.def.move + (if (m.windActive) 3 else 0) + (if (hasKit(m, "thunderbolt-of-alamut")) 2 else 0) - (if (m.sandstorm) 1 else 0))
    fun hasKit(m: ModelState, id: String) = id in m.def.gear || id in m.def.abilities
    fun moveAllowance(m: ModelState, standing: Boolean = false) = if (standing && "relentless" !in m.def.abilities) moveStat(m) / 2 else moveStat(m)
    fun livingCount(side: Int) = models.count { it.side == side && it.alive }
    fun score(side: Int) = models.filter { it.side != side }.filter { !it.alive && !it.freed }.sumOf { cost(it) }

    /** True while an Off-Hand attack of a Fight ACTION is being resolved. */
    internal var offHandNow = false
    internal var resolvingFight = false
    // ---------- pathing ----------
    /** A route: the cells entered after the start, the cumulative movement spent on each, and whether it ends in a Diving Charge. */
    class Plan(val cells: List<Pos>, val cum: List<Int>, val dive: Boolean = false) {
        val cost get() = cum.lastOrNull() ?: 0
    }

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
    internal fun temporalStrike(m: ModelState, first: ModelState, second: ModelState, rng: Rng) {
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

    /** The model whose Retreat is being resolved (its free strikes are made against it). */
    internal var retreatingId = -1
    /** Press Down: the second Melee Attack of a Herodic Hammer does not earn another one. */
    internal var pressingDown = false
    /** Ducats a side has been handed by Fool's Reward (a campaign Strongbox gain; it has no other use in a single game). */
    val pocketed = IntArray(2)

    internal val coinSong = ArrayList<Boolean>()
    internal val ropeBearers by lazy { models.filter { data.gearOf(it.def).any { g -> g.id == "iscariots-rope" } } }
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
