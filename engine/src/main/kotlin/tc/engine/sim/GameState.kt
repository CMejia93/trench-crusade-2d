package tc.engine.sim

import kotlinx.serialization.Serializable
import tc.engine.i18n.Lang
import tc.engine.i18n.Tr
import tc.engine.i18n.Names
import tc.engine.i18n.NameKind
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
import tc.engine.rules.SectionKind
import tc.engine.rules.ResolvedAttack
import tc.engine.rules.Resolver
import kotlin.math.abs
import tc.engine.platform.concurrentMap
import tc.engine.platform.identityMap
import tc.engine.platform.HashMap
import tc.engine.platform.HashSet
import tc.engine.platform.formatted
import tc.engine.platform.Math

enum class Status { ACTIVE, DOWN, OUT }

class ModelState(val id: Int, val side: Int, val slot: Int, var def: ModelDef, pos: Pos) {
    /** Where the centre of the base stands, in hundredths of an inch (Rulebook p.15: models are measured from their bases, not from cells). */
    var at: Pt = Pt.centreOf(pos)
    /** MOVE-17: 0 on the ground or a solid platform, 1 on the [Deck] over it. It is part of [at], so every move, swap and undo carries it. */
    val level: Int get() = at.up
    /** The terrain cell under the centre of the base. Setting it places the base on its best spot in that cell ([GameState.standAt]). */
    var pos: Pos
        get() = at.cell
        set(v) { at = placer?.invoke(this, v) ?: Pt.centreOf(v) }
    /** Finds the spot for the base in a cell; installed by the [GameState] the model plays in. */
    internal var placer: ((ModelState, Pos) -> Pt?)? = null
    /** BLESSING MARKERS: spent for +1 DICE on a Success Roll of this model, or for -1 INJURY DICE when the opponent makes an Injury Roll for it. */
    var blessing = 0
        set(v) { field = minOf(6, v) }   // no model can have more than 6 BLESSING MARKERS
    /** Call of the Flesh: the caster this model must move toward with its first ACTION. */
    var lured: ModelState? = null
    /** Hide / Fade ACTION (Death Commando, Abyssal Commando): enemies cannot choose this model as the target of a Ranged Attack or Charge until it moves, charges, retreats, shoots, or an enemy moves within 1.5". */
    var hidden = false
    var avoidId = -1
    var status = Status.ACTIVE
    var blood = 0
    /** INFECTION MARKERS (Black Grail compendium p.6): up to 6 beside up to 6 Blood Markers; spent like Blood Markers (both kinds may be combined);
     *  one more is placed whenever the model Activates with any. Rules that remove Blood Markers do not remove them unless they say so. */
    var infection = 0
    /** Blood and Infection Markers the opponent can spend on this model's rolls. */
    val markers get() = blood + infection
    /** Spends [n] markers: Blood Markers first, so the Infection Markers stay and keep spreading (the spender's best choice). */
    fun spendMarkers(n: Int) { val b = minOf(n, blood); blood -= b; infection = maxOf(0, infection - (n - b)) }
    /** SIN MARKERS (1.1): spent by friendly Court spells; only DEMONIC models gain them. */
    var sin = 0
        set(v) { val c = minOf(6, v); if (c > field) sinGained += c - field else sinLost += field - c; field = c }   // no model can have more than 6 SIN MARKERS
    /** BUILDER-16: Sin Markers this model gained and lost (spent on spells, given up to Perversion of God's Laws, moved away) over the game. */
    var sinGained = 0
    var sinLost = 0
    /** BUILDER-16: Goetic Spells this model cast over the game (each [spellsCast] entry added once per Activation). */
    var casts = 0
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
    /** SCENARIOS-24: left out of the halved Force before the game (IV, Rulebook p.82): Out of Action and [freed], and on nobody's screen. */
    var benched = false
    /** Survive to Tell the Tale (IV, Rulebook p.83): the Injury Rolls that mines have caused this model. */
    var mineRolls = 0
    /** Goetic Spells already cast in this activation. */
    val spellsCast: MutableSet<String> = HashSet<String>().let { own -> object : MutableSet<String> by own { override fun add(element: String): Boolean = own.add(element).also { if (it) casts++ } } }
    var oracleTurn = -1
    /** COVER keyword from a Shovel on Open ground or a Fortify ACTION, kept until the model moves. */
    var fortified = false
    /** Hegemon's Will (Dirge, p.17): the Turn in which this Bereaved carried out a Command (one each Turn). */
    var commandedTurn = 0
    /** Spirit of the Beast (Bestial Skin Cloak): the Turn in which this model last used it (once per Turn). */
    var beastTurn = 0
    /** Harrowing Assault (Tartarus Claws): the Turn in which this model last used it (once per Turn). */
    var harrowTurn = 0
    /** Fireteam hits on this model this Turn: team -> the member that hit it (Concentrated Attack). */
    val teamHits = HashMap<String, Int>()
    /** Consumable weapons (Satchel Charge) already used. */
    val usedUp = HashSet<String>()
    /** Campaign, Shell-shocked (Rulebook p.54): the D6 at its deployment was a 1-2, so its rolls have -1 DICE this game. */
    var shocked = false
    /** Campaign, Divine Protection (Warrior's Prayer, Rulebook p.50): it has FEAR until the end of this Turn. */
    var fearTurn = -1
    /** Campaign, Rightly Guided (Rulebook p.49): the ACTION that cannot be used on it this game. */
    var guidedFrom: String? = null
    /** SIM-3, Ammunition Sacrament (Mendelist Ammo Monk): "guided", "wrath" or "echo", until the end of the model's next Activation ([sacramentLive] once it has begun). */
    var sacrament: String? = null
    var sacramentLive = false
    /** Charm of Acedia has been cast: the next ACTION's first roll is an automatic Success. */
    var acedia = false
    /** Entropy's Arrow (Sloth): this model may Activate again once every other friendly model has Activated this Turn. */
    var deferred = false
    val alive get() = status != Status.OUT
    /** Devour the Guilty: this model is inside a Sin Eater (it counts as Down, is off the table, and can only fight its captor). */
    var inside = false
    /** The model this Sin Eater has devoured, if any. */
    var devoured: ModelState? = null
    /** Secret Paths (Fida'i of Alamut p.17): off the table until it is Activated, from the second Turn on. */
    var reserve = false
    /** SCENARIOS-23: a reinforcement that has not arrived yet (III, Rulebook p.81; VII, p.90): off the table, it cannot be Activated. */
    var awaiting = false
    /** SCENARIOS-25: it left the table with a crate (V, Rulebook p.85): still part of its Warband for Morale, neither Down nor Out of Action. */
    var escaped = false
    /** Alive and on the battlefield (not devoured, not on the Secret Paths, not a reinforcement still to come, not escaped). */
    val onTable get() = alive && !inside && !reserve && !awaiting && !escaped
}

/** What the active model has already done this activation. */
class ActivationFlags {
    /** Wrathful Cherub Face (Saint Methodius): the model started this Activation within 1" of the Shrine without FEAR, so it must Retreat and takes no Risky ACTION near it. */
    var cherub = false
    /** Blood Frenzy (Shark Tooth Talisman): +1 DICE to the model's Melee Attacks for the rest of this Activation. */
    var bloodFrenzy = false
    /** SIM-18: the player chose to keep the Blood Frenzy at this Activation's first chance; not asked again until the next Activation. */
    var frenzyDeclined = false
    /** Temporal Slipstream (Bow of Alamut): the model the shot put Blood Markers on, until the attacker has chosen; -1 for none. */
    var slipTo = -1
    /** Harrowing Assault (Tartarus Claws): an attack of the ACTION under way took a model Down or Out of Action, so the attacker may move when it is over. */
    var harrow = false
    /** Harrowing Assault: the enemies that move came within 1" of; while there are any, a second Fight ACTION against one of them is open. */
    var harrowFoes: Set<Int> = emptySet()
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
    /** SIM-45: the Fortify ACTION worked this Activation, so the AI does not walk out of the cover it just dug. */
    var dugCover = false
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
    /** MOVE-28: the Charge being made was declared over obstacles ([Action.Charge.rough]). */
    internal var roughCharge = false
    /** The first ACTION of this Activation was a Charge (Janissary Training, campaign, Rulebook p.49). */
    var chargedFirst = false
    var shot = false
    var shotNonAssault = false
    var heavyShot = false
    var fought = false
    /** RULES-40: the Fight ACTION was given up for another one (Torture, Court p.9; Rend the World, p.38): no Fight follows, but it is not a Fight for the Shoot limit (Rulebook p.17). */
    var stoodIn = false
    var standingUp = false
    var dashed = false
    /** Multi-step movement (human seat): hundredths of an inch of the Move / the Dash still unspent, and whether that ACTION is still open. */
    var moveLeft = 0
    var moveOpen = false
    var dashLeft = 0
    var dashOpen = false
    /** SIM-40, Defuse Mine: the model halted at a mine, so the Move or Dash it was taking is over (its Activation is not). */
    var halted = false
    var ended = false
    /** Why the Activation ended, when a rule ended it ([endAct]); the final reason is settled by [endActivation]. */
    var endReason: EndReason? = null
    var endDetail: String? = null
    /** The side's player chose End while other ACTIONS were still legal ([Game.play]). */
    var endChosen = false
    /** [Game.play]'s guard of [ActivationEnd.ACTION_LIMIT] ACTIONS stopped the Activation. */
    var hitLimit = false
    /** Shoot ACTIONS taken and the weapon of the last one (Submachine Gun Quick Bursts). */
    var shots = 0
    var lastShot = ""
    /** The Shoot ACTION just taken is still open (nothing else done since): a Homunculus with an Additional Arm may fire its second weapon. */
    var shootOpen = false
    /** Aim ACTION succeeded: +2 DICE on Ranged Attacks for the rest of the Activation. */
    var aimed = false
    /** Jaws of Iron hit: the Yoke Fiend has +1 DICE on melee attacks against this model for the rest of the Activation. */
    var snapTarget = -1
    /** Headshot (IV, Rulebook p.83): the enemies this model retreated from in this Activation. */
    var retreatedFrom: Set<Int> = emptySet()
    /** Melee weapons already used by a Fight ACTION (Annihilator: one Fight ACTION per weapon). */
    /** Trample (Brazen Bull, Amalgam): an ACTION of its own, beside the Fight ACTION. */
    var trampled = false
    /** Sucked Dry (Armour of the Fly, Rulebook p.67): a Fight ACTION was just taken, so the extra Melee Attack may follow. */
    var suckOpen = false
    /** Hegemon's Will: a Command Bereaved ACTION is under way; each further Command removes another Infection Marker. */
    var commanding = false
    /** APP-269: the one ACTION [active] carries out on another model's order (Slavemaster, Court p.9; Hegemon's Will, Dirge of the Lost Hegemon p.17), and the rule; null in an Activation of its own. */
    var command: Command? = null
    var commandRule = ""
    val fightWeapons = ArrayList<String>()
    /** Campaign, Skill & Expertise (Rulebook p.57): the ACTION under way, and whether its +1 DICE has been used this Activation. */
    var doing: Doing? = null
    var expertDone = false
    /** Campaign, Surgical Strike (p.56): the models that have used it this Activation. */
    val surgical = HashSet<Int>()
}
/** APP-269: the ACTION a model is ordered to carry out ([ActivationFlags.command]). */
@Serializable enum class Command { MOVE, CHARGE, FIGHT, SHOOT }
/** The ACTIONS that Skill & Expertise tells apart; [OWN]: one of the model's Warband Entry. */
enum class Doing { MOVE, CHARGE, RETREAT, DASH, OWN, OTHER }

/**
 * A place a charging model can finish after reaching its target: it keeps going around the target (staying in contact
 * with it) with the movement it has left, to end within 1" of other enemies as well. `path` are the cells after the
 * contact cell, `cost` the movement they use, `touching` the other enemies in reach from there.
 */
@Serializable class WrapOption(val to: Pos, val path: List<Pos>, val cost: Int, val touching: List<Int>)

/** How an attacker spends the target's Blood Markers on an Injury Roll. */
@Serializable data class InjurySpend(val extraDice: Int = 0, val bloodbath: Boolean = false) {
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
    /** Before the first Injury Roll of an attack by a model with Blood Magic (Court p.12) while the side holds a Sin Marker: cast it (1 Sin Marker for +1 INJURY DICE on every Injury Roll of the attack)? `target` is the first model rolled against, `dice` and `injMod` its Injury pool and modifier so far. The default always casts. */
    fun castBloodMagic(g: GameState, caster: ModelState, target: ModelState, dice: Int, injMod: Int): Boolean = true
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
    /** Favour of the Lord (Cavalcade): which of [options] gains a Blessing Marker at the start of the Turn, or null for none. */
    fun favourOfTheLord(g: GameState, side: Int, options: List<ModelState>): ModelState? = g.autoFavour(options)
    /** Meat Shield: [wretched] could take the hit that landed on [target]. */
    fun meatShield(g: GameState, target: ModelState, wretched: ModelState, attacker: ModelState): Boolean = g.autoMeatShield(target, wretched)
    /** Bodyguard (Trench Pilgrims): the Communicant [guard] could take the hit that landed on the PILGRIM [target]. */
    fun bodyguard(g: GameState, target: ModelState, guard: ModelState, attacker: ModelState): Boolean = g.autoMeatShield(target, guard)
    /** Blessed Icon or Unholy Trinket, Talisman (once a game): [m]'s Risky Success Roll ([what]) failed; use the item so that the Activation does not end? The default uses it. */
    fun blessedIcon(g: GameState, m: ModelState, what: String): Boolean = true
    /**
     * Puppet Master ACTION (Heretic Legions p.8, Naval Raiders p.22): [by] may make a forced move with [t] to one of [options] (straight lines of up to [rolled]");
     * [t]'s own cell leaves it where it is. The default: [autoPuppet].
     */
    fun puppetMove(g: GameState, by: ModelState, t: ModelState, rolled: Int, options: List<Pos>, what: String): Pos = g.autoPuppet(by, t, options)
    /**
     * APP-269: [f], the active model for now, carries out the ACTION [command] that [by] ordered ([ActivationFlags.command]): its next step, one of [legal], or
     * [Action.End] when it is done. Asked again until nothing is left of the ACTION. The default, null: a Move by [autoCommandMove], and no other ACTION.
     */
    fun commandAction(g: GameState, by: ModelState, f: ModelState, command: Command, legal: List<Action>): Action? = null
    /** Self Sacrifice (Viscera Cannon, Black Grail p.9): how many Blood Markers (0 to [max]) [a] takes to put as many Infection Markers on [t]. */
    fun selfSacrifice(g: GameState, a: ModelState, t: ModelState, max: Int): Int = g.autoSacrifice(a, t, max)
    /** Infernal Mine (Sea Hag): leave the bomb that landed at [at] as a mine, instead of exploding now on [foes] enemies and [friends] friends? */
    fun leaveMine(g: GameState, hag: ModelState, at: Pos, foes: Int, friends: Int): Boolean = foes <= friends
    /**
     * Defuse Mine (Prussia p.29, Sultanate p.14): [m] just moved into contact with the mine on [mineCells]; halt and try to defuse it, instead of walking on past it
     * (NEGATE MINED)? [ownMine]: it set the mine itself. [left]: what is left of the move, in hundredths of an inch. The default: [autoDefuse].
     */
    fun defuseMine(g: GameState, m: ModelState, mineCells: Set<Pos>, ownMine: Boolean, left: Int): Boolean = g.autoDefuse(m, mineCells, ownMine, left)
    /** What [defuseMine] would answer, for a route preview: never asks the player, and is false when the answer will be theirs. */
    fun expectsDefuse(g: GameState, m: ModelState, mineCells: Set<Pos>, ownMine: Boolean, left: Int): Boolean = defuseMine(g, m, mineCells, ownMine, left)
    /** Sarcophagus Mine (Trench Ghosts): an enemy just finished a move within 3" of [bearer]; detonate now ([foes] enemy and [friends] friendly models would be hit)? The default: when it hits more enemies than friends. */
    fun sarcophagusTrigger(g: GameState, bearer: ModelState, foes: Int, friends: Int, what: String): Boolean = foes > friends
    /**
     * Faithful Followers (Mercenaries p.7): [m] was just Activated within 1" of the un-Activated Ammo Monk [monk]; Activate the Monk too? Or FIRETEAM (Rulebook
     * p.26): [monk] is the other member of its Fireteam; Activate both at once? The default: always with a Monk, [autoTeam] for a Fireteam.
     */
    fun faithfulFollowers(g: GameState, m: ModelState, monk: ModelState): Boolean = "faithful-followers" in monk.def.abilities || g.autoTeam(m, monk)
    /** SIM-12: a rule asks this side to pick one of [card]'s options (its index). The default takes the suggested one. */
    fun choose(g: GameState, card: ChoiceCard): Int = card.suggested
    /** SIM-12: a rule asks this side for a cell. The default takes the suggested one. */
    fun chooseCell(g: GameState, card: CellCard): Pos = card.suggested
    /**
     * SCENARIOS-23: a reinforcement of [side] arrives: which of the models of [spots], and where (one of its points there). [left]: how many the side may still bring this Turn.
     * Null: the AI's choice ([aiReinforcement]).
     */
    fun reinforce(g: GameState, side: Int, spots: Map<ModelState, Map<Pos, List<Pt>>>, left: Int): DeployChoice.Place? = null
    /** Holy Diesel Engine, Advanced Design (Saint Methodius): +2 DICE on [m]'s Dash roll for 1 Blood Marker on it? The default: when the roll has no DICE of its own and [m] holds fewer than 2 Blood Markers. */
    fun advancedDesign(g: GameState, m: ModelState, dice: Int): Boolean = dice <= 0 && m.blood < 2
    /** Lying Knife, Mercurial Blade: which keyword of the target's Melee Weapons to add (an index into [options]; -1 for none). */
    fun mercurialBlade(g: GameState, attacker: ModelState, target: ModelState, options: List<String>): Int = g.autoMercurial(g.mercurialOptions(target))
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
    /**
     * SIM-41, AUTOMATIC (Rulebook p.24): who shot [shot] of [shots] goes at: one of `options` (enemies in range and sight, all within 6" of every target
     * chosen before). Asked only with more than one option. Null takes `suggested`: the last target while it stands, else the nearest option.
     */
    fun automaticTarget(g: GameState, shooter: ModelState, weapon: WeaponDef, shot: Int, shots: Int, options: List<ModelState>, suggested: ModelState): ModelState? = null
    /** A Morale Check failed for `side`, which was not Shaken yet: flee at once and lose the game instead of becoming Shaken (rulebook p.23)? The default never does. */
    fun soundRetreat(g: GameState, side: Int): Boolean = false
    /** A charge has reached its target with movement to spare (`spare` inches): carry on around it to one of `options` (cells in contact with the target and within 1" of another enemy), or null to stop. `from` is the cell of first contact. The default stops. */
    fun chargeWrap(g: GameState, m: ModelState, target: ModelState, from: Pos, options: List<WrapOption>, spare: Int): WrapOption? = null
    /**
     * SIM-18, Blood Frenzy (Heretic Naval Raiders p.17, Shark Tooth Talisman: "Once during a game ... can invoke a Blood Frenzy"): `m` is about to make
     * a Melee Attack at `t` with `w` while a model within 1" has Blood Markers: invoke it now (+1 DICE to its Melee Attacks for the rest of this
     * Activation)? The default always does, the AI's behaviour.
     */
    fun bloodFrenzy(g: GameState, m: ModelState, t: ModelState, w: WeaponDef): Boolean = true
    /** SKIRMISHER: `charger` has selected `target` of this side as the target of a charge: evade before the charge move? */
    fun evade(g: GameState, target: ModelState, charger: ModelState): Boolean = g.autoEvade(charger, target)
    /** APP-7 G5, Raining Blood (Court p.38): the `n` enemies (ids, from `candidates`, those within 18") that each take a Blood Marker. The default is `suggested`, the nearest. */
    fun rainingBlood(g: GameState, m: ModelState, n: Int, candidates: List<ModelState>, suggested: List<Int>): List<Int> = suggested
    /**
     * RULES-8, What is Yours is Mine (Court p.29) and Greedy Hearts (p.21): which markers `m` takes for `spell`, at most `limit` in all, from
     * `candidates`. An answer that is not legal (see [legalTakes]) is replaced by `suggested`, the AI's pick, which is also the default.
     */
    fun markerTakes(g: GameState, m: ModelState, spell: String, limit: Int, candidates: List<ModelState>, suggested: List<MarkerTake>): List<MarkerTake> = suggested
    /**
     * APP-7 G5, Rend the World (Court p.38): `dice` (ascending) were rolled; return the model id each die is paired with, in the same order: distinct ids
     * from `candidates` (the models the line touches), one of them the attacking model `m`. The default is `suggested` (the lowest die on `m`, the
     * highest on the most valuable enemies).
     */
    fun rendTheWorld(g: GameState, m: ModelState, dice: List<Int>, candidates: List<ModelState>, suggested: List<Int>): List<Int> = suggested
    /** SKIRMISHER: where the evading model ends its D3" move: one of `options` (its own cell is among them). */
    fun evadeTo(g: GameState, target: ModelState, charger: ModelState, options: List<Pos>): Pos = g.autoEvadeCell(charger, target, options)
    /** Taedium Operandi (Sloth): `m` is about to make `what`, a Success Roll with a `chance` of passing. Turn it into a Risky Success Roll and place `sin` Sin Markers next to `m`? The default decides by the odds. */
    fun taediumOperandi(g: GameState, m: ModelState, what: String, sin: Int, chance: Double): Boolean = g.autoTaedium(m, sin, chance)
    /** Morphean Mind (Sloth): `side` would hold the Initiative. Return the id of the enemy model (one of `enemies`) to bar from Activating first while giving the Initiative away, or -1 to keep it. The default keeps it. */
    fun morpheanMind(g: GameState, side: Int, enemies: List<ModelState>): Int = -1
    /**
     * Luck of the Devil (Piece of Silver): [side] is about to roll, and may put one of its [GameState.silver] dice in the place of one it would roll. [gain]: how much more
     * likely what matters gets (a target taken Down, a Morale Check passed; 0 for any other roll). A person arms it before the roll and is not asked. The default: [autoSilver].
     */
    fun silver(g: GameState, side: Int, gain: Double): Boolean = g.autoSilver(gain)
    /** Iscariot's Rope (Sloth): `m` is in peril between ACTIONS. Unsummon it (take it Out of Action)? The default decides by how badly it is hurt. */
    fun unsummon(g: GameState, m: ModelState): Boolean = g.autoUnsummon(m)
}

/** SIM-12: a question a rule asks a player, with a few answers to pick from; [suggested] is what the AI does. */
@Serializable data class ChoiceCard(val title: String, val text: String, val options: List<String>, val suggested: Int)
/**
 * SIM-12: a rule asks where something goes: one of [options], or [stay] (null: there is no declining). [m] is the model it is about. [spellMove] (MOVE-12): the
 * destination of a spell move the player cast without one; always asked, and drawn in grape rather than as a Move.
 */
@Serializable data class CellCard(@kotlinx.serialization.Contextual val m: ModelState, val title: String, val text: String, val options: List<Pos>, val suggested: Pos, val stay: Pos? = null, val stayText: String = Tr.t("game.leave_it"), val spellMove: Boolean = false)

/** Caches resolved dice for each attack situation; shared across games (thread-safe). */
class OddsCache(val data: GameData) {
    /** By the language of their texts (APP-172, [Tr.making]): two players of a match may read different ones, and the game itself keeps both. */
    private val maps = List(Tr.MAKINGS) { concurrentMap<AttackContext, Pair<ResolvedAttack, AttackOdds>>() }
    private val specs = concurrentMap<tc.engine.dice.AttackSpec, AttackOdds>()
    fun odds(spec: tc.engine.dice.AttackSpec): AttackOdds = specs.getOrPut(spec) { Attacks.exact(spec) }
    fun get(ctx: AttackContext): Pair<ResolvedAttack, AttackOdds> =
        maps[Tr.making].getOrPut(ctx) { val r = Resolver.resolve(data, ctx); r to odds(r.spec) }
}

/**
 * One skirmish. Players (AI or human) only ever call [legalActions] and [apply]; every rule lives here.
 * Simplifications for the prototype are listed in docs/sim-prototype.md.
 */
/** SCENARIOS-19: what a Glory Point adds to a model's value in Elimination (Christian, 2026-12-25). */
const val GLORY_VALUE = 30
/** Luck of the Devil (Piece of Silver): the dice put aside before deployment. */
const val SILVER_DICE = 3
/** SCENARIOS-26: the side of a neutral model, an enemy of both warbands (Rulebook p.86). It never has Victory Points, deeds or a Morale Check. */
const val NEUTRAL = 2
/** How many sides a game can have models of: the two warbands and the neutral one. */
const val SIDES = 3
/** How high the Dragon's back is above its base, in inches. The book gives no height; at 3" a model that Falls off takes the Injury Roll (Rulebook p.20). */
const val DRAGON_BACK = 3

class GameState(
    val data: GameData,
    startBoard: Board,
    val models: List<ModelState>,
    maxTurns: Int,
    val cache: OddsCache,
    val log: MutableList<String>? = null,
    val scenario: Scenario = Scenario.SKIRMISH,
    leftSide: Int = 0,
) {
    /** The last Turn, as far as it is known: a scenario may roll for one more at its end ([ScenarioRules.endRoll]). */
    var maxTurns: Int = maxTurns
        internal set
    /** Which side deployed on the left edge; decides which trench sections each side can raid. A scenario may give the attacker the left one ([ScenarioRules.attackerLeft]). */
    var leftSide: Int = leftSide
        internal set
    /** The table. It changes only when an Altar of Torment is set up (the board object itself is never altered, a copy with the piece on it replaces it). */
    var board: Board = startBoard
        internal set
    var turn = 0
    internal var acediaActive = false
    /** The Goetic Spell whose Blood Markers are being placed right now (Raining Blood), so a chooser can tell them from an attack's; null otherwise. */
    internal var bloodSpell: String? = null
    internal var lureCaller: ModelState? = null
    internal var pathMover: ModelState? = null
    /** RULES-39: the routes [shortCharge] found (by the target's id), and the table and models they were found for. */
    internal var shortCharges: Pair<List<Any?>, Map<Int, Plan?>> = emptyList<Any?>() to emptyMap()
    internal var startEffectsDone = false
    val vp = IntArray(2)
    val deeds = arrayOf(linkedMapOf<String, Int>(), linkedMapOf<String, Int>())   // deed -> turn completed
    /** BUILD-1: the model that did each deed (its id), where one did: a campaign gives it Experience (Rulebook p.55). */
    val deedBy = arrayOf(HashMap<String, Int>(), HashMap<String, Int>())
    internal var firstMoralePass = false
    var initiative = 0
    val shaken = BooleanArray(2)
    var over = false
    var winner = -1          // 0, 1, or -1 for a draw
    var endReason = ""
    /** The side that lost by failing a Morale Check while Shaken, or -1. */
    var fledSide = -1; internal set
    /** By side; the third is the opponent of whoever fights the Dragon, set for each attack ([opponentIs], SCENARIOS-26). */
    val choosers = arrayOfNulls<BloodChooser>(SIDES)
    /** Who answers for the opponent of [m]: of the Dragon, both are; the one set for the attack under way answers ([opponentIs]). */
    internal fun opponentOf(m: ModelState): BloodChooser? = choosers[if (m.side == NEUTRAL) NEUTRAL else 1 - m.side]
    /** Luck of the Devil (Piece of Silver, Rulebook p.74): the dice each side has put aside showing a 6. */
    val silver = IntArray(SIDES) { s -> if (models.any { it.side == s && "piece-of-silver" in it.def.gear }) SILVER_DICE else 0 }
    var active: ModelState? = null
    var act = ActivationFlags()
    internal var lastSide = -1
    /** Field Shrines each side deployed (they add 3 standing models each to the Morale count, up to +9). */
    internal val shrines = IntArray(SIDES)
    /** Models already placed during deployment (INFILTRATORS need to know where the enemy stands). */
    val deployedModels = ArrayList<ModelState>()
    internal val rosterSize = IntArray(SIDES).also { r -> models.forEach { if (!isCompanion(it)) r[it.side]++ } }

    /** A terrain piece with the MINED keyword, or a Mine Marker of the scenario ([marker], SCENARIOS-24; [setter] is then -1 and [cells] the cell it lies on). */
    class Mine(val cells: Set<Pos>, val setter: Int, val marker: MineMarker? = null)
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
        /** Sin Markers spent from it over the game (for the template tests). */
        var spent = 0
        val placed get() = cells.isNotEmpty()
        val tortured get() = victim != null
    }
    val altars = ArrayList<Altar>()
    /**
     * SIM-25, a Grand Cannon gun battery (Sultanate p.21): an Impassable piece on a 50mm base (two cells by two here) deployed like a unit. [firedTurn] is the
     * Turn it last fired in: "can be used once per Turn".
     */
    class Battery(val owner: Int) {
        var cells: Set<Pos> = emptySet()
        var firedTurn = 0
        val placed get() = cells.isNotEmpty()
        /** The middle of its base, which range and Line of Sight are taken from. */
        val centre: Pt get() = Pt((cells.minOf { it.x } + 1) * Geometry.UNIT, (cells.minOf { it.y } + 1) * Geometry.UNIT, cells.first().up)
        private var bareOf: Pair<Board, Set<Pos>>? = null
        private var bare: Board? = null
        /** [board] without this battery on it: what the gun itself looks over, and the ground it can be pushed over. */
        fun bare(board: Board): Board {
            if (anyones) return board   // SCENARIOS-25: a marker on the wagon, no piece of its own
            val k = bareOf
            if (k == null || k.first !== board || k.second !== cells) { bareOf = board to cells; bare = board.withoutPieces(cells) }
            return bare!!
        }
    }
    val batteries = ArrayList<Battery>()
    /** Where each Anqa Guard was set up, by the id of the model that carried it. */
    val anqaGuards = HashMap<Int, Set<Pos>>()
    /** RULES-30: models taken Down while a move or a roll is still being worked out: whether they Fall is settled after it ([settleLedges]). [ledgeHold] counts the moves under way. */
    internal val ledgeDue = ArrayList<ModelState>()
    internal var ledgeHold = 0
    /** Where each of them landed that a Fall of its own took Down, by id: one the table has no room for there is put back where it fell from, and does not Fall again. */
    internal val fellTo = HashMap<Int, Pos>()
    /** Hold Your Fire!: the model the opponent must activate next (-1 for none). */
    var forcedNext = -1
    internal var lastHitSum = 0
    /** Receives every move, attack and special ACTION after it happened (a UI animates them). */
    var motion: ((Motion) -> Unit)? = null
    /** SIM-16: the rule that lets a model act while it is not the active one, while its code runs; and the one of the last motion sent. */
    internal var offTurnCause: OffTurn? = null
    var motionCause: OffTurn? = null
        private set
    /** SIM-16: motions of a model that is not active and that no rule explains: a bug. Tests make them throw ([strictActors]). */
    var strictActors = false
    internal fun emitMotion(m: Motion) {
        val off = m !is Motion.Activate && m.actor != active?.id && m.actor != pairWaiting?.id
        motionCause = if (off) offTurnCause else null
        if (off && offTurnCause == null) {
            note("  (no rule named for ${model(m.actor).def.name} acting now: $m)")
            check(!strictActors) { "${name(model(m.actor))} acts while ${active?.let { name(it) } ?: "nobody"} is active, and no rule is named: $m" }
        }
        if (m is Motion.Strike && m.actor == testedMotion?.actor) testedMotion = null   // APP-289: the attack is the cast's picture
        motion?.invoke(m)
    }
    /** Runs [block] with [cause] as the rule that lets a model that is not active act. */
    internal inline fun <T> offTurn(cause: OffTurn, block: () -> T): T {
        val before = offTurnCause; offTurnCause = cause
        try { return block() } finally { offTurnCause = before }
    }
    /** Receives the end of each Activation with its reason (a UI shows it); the last one is kept in [lastEnd]. */
    var activationEnded: ((ActivationEnd) -> Unit)? = null
    var lastEnd: ActivationEnd? = null
        internal set


    // ---------- queries ----------
    fun model(id: Int) = models[id]
    fun enemiesOf(m: ModelState) = models.filter { it.side != m.side && it.onTable }
    fun alliesOf(m: ModelState) = models.filter { it.side == m.side && it.onTable && it.id != m.id && !underAuraOfSin(it) }
    /** A model's base point is in cell `p`. Not "no base fits there": two small bases may stand in one cell (SIM-27); ask [crowded] for that. */
    fun occupied(p: Pos) = models.any { it.onTable && it.pos == p }
    /** The model on the table whose base contains the point `pt` (the one centred nearest it when there are several), or null: what stands at a point goes by bases, not cells (SIM-27). */
    fun baseAt(pt: Pt, only: (ModelState) -> Boolean = { true }): ModelState? =
        models.filter { it.onTable && it.pos.x >= 0 && only(it) && pt.distTo(it.at) <= rad(it) + Geometry.EPS }.minByOrNull { pt.distTo(it.at) }
    fun engaged(m: ModelState) = enemiesOf(m).any { near(it, m) }

    // ---------- the Dragon (SCENARIOS-26, Rulebook p.86-88) ----------
    /** VI: the neutral model, an enemy of both sides; null in every other scenario. It is the last of [models]. */
    val dragon: ModelState? = models.firstOrNull { it.side == NEUTRAL }
    /** The radius in inches of the biggest base on the table: 60mm, or the Dragon's. */
    private val biggest: Double = dragon?.let { rad(it) } ?: 1.2
    /**
     * Living Battlefield (Rulebook p.87): [m] with its centre on cell [p] stands on the Dragon's back, a piece of Difficult terrain [DRAGON_BACK]" above its base.
     * Worked out from where the two stand, so a model is on it exactly while the Dragon's base is under its own centre.
     */
    fun onBack(p: Pos, m: ModelState?): Boolean {
        val d = dragon ?: return false
        if (m == null || m === d || !d.onTable || p.up != d.at.up) return false
        val dx = (p.x * Geometry.UNIT + Geometry.UNIT / 2 - d.at.x).toDouble(); val dy = (p.y * Geometry.UNIT + Geometry.UNIT / 2 - d.at.y).toDouble()
        val r = rad(d) * Geometry.UNIT
        return dx * dx + dy * dy <= r * r
    }
    /** [m] is on the Dragon's back. */
    fun rides(m: ModelState): Boolean = m.onTable && onBack(m.pos, m)
    /** [a] on [pa] and [b] on [pb] are the Dragon and a model on its back: nothing lies between them. */
    private fun mounted(a: ModelState, pa: Pos, b: ModelState, pb: Pos): Boolean =
        dragon != null && ((b === dragon && pb == b.pos && onBack(pa, a)) || (a === dragon && pa == a.pos && onBack(pb, b)))
    /** The ways of [m] that a base of [o] closes: those of an enemy, but the Dragon and its base are terrain (Rulebook p.87). */
    internal fun walls(m: ModelState, o: ModelState): Boolean = o.side != m.side && o !== dragon
    /** [m] put down on [c] would be within 1" of its enemy [e], where only a Charge may end. On the Dragon's back it is on terrain, not beside an enemy. */
    internal fun meets(c: Pos, m: ModelState, e: ModelState): Boolean = !(e === dragon && onBack(c, m)) && touch(c, m, e)
    /** Difficult terrain for [m]: the ground's own, or the Dragon's back (Rulebook p.87). */
    internal fun difficultAt(p: Pos, m: ModelState?): Boolean = board.isDifficult(p) || (dragon != null && onBack(p, m))

    init {
        // a spot clear of terrain and bases; else one clear of terrain that may overlap a base (they part the next time either moves), so the base never hangs
        // off the table or into a wall to dodge a neighbour (MOVE-8); only then one that fits no terrain
        models.forEach { m -> m.placer = { mm, p -> standAt(p, mm) ?: standAt(p, mm, only = { false }) ?: standAt(p, mm, terrain = false) } }
        // a model set up on a cell whose centre its base does not fit (beside a wall) stands on the nearest spot of that cell that does
        models.forEach { m -> if (m.pos.x >= 0 && board.inBounds(m.pos) && !board.clearanceFor(baseMm(m), heightMm(m)).canStop(m.at)) standAt(m.pos, m)?.let { m.at = it } }
    }
    /** Cells between the centres of two models when their bases touch (placement only, until P3 of docs/tabletop-movement-v1.1.md). */
    fun clearance(a: ModelState, b: ModelState): Int = Sizes.clearance(a.def.baseMm, b.def.baseMm)

    // ---------- measuring (Rulebook p.15: from the bases; see sim/Geometry.kt) ----------
    private val abilitySets = identityMap<ModelDef, Set<String>>()
    /** The abilities of a model as a set (looked up often, e.g. for auras while pathfinding). */
    internal fun abilitySet(m: ModelState): Set<String> = abilitySets.getOrPut(m.def) { m.def.abilities.toHashSet() }
    private class Known(val defs: Array<ModelDef>, val abilities: Set<String>)
    private var known: Known? = null
    /** Whether any model of the game (alive or not) has ability `id`: a quick way out for auras nobody carries. */
    internal fun anyoneHas(id: String): Boolean {
        val k = known
        if (k != null && k.defs.size == models.size) {
            var same = true
            for (i in k.defs.indices) if (k.defs[i] !== models[i].def) { same = false; break }
            if (same) return id in k.abilities
        }
        return id in Known(Array(models.size) { models[it].def }, models.flatMapTo(HashSet()) { it.def.abilities }).also { known = it }.abilities
    }
    /** A model's base size in mm for measuring and placement. */
    fun baseMm(m: ModelState): Int = m.def.baseMm
    /** RULES-14: how tall `m` is, in mm ([ModelDef.heightMm]; 0: from its base, [Geometry.bodyHeight]). */
    fun heightMm(m: ModelState): Int = m.def.heightMm
    /** Rulebook p.15, Model Placement: the base of `m` centred on cell `p` neither reaches into Impassable terrain or a sheer surface above it nor hangs more than half in the air ([Geometry.place]). Other models are [crowded]. */
    fun fits(p: Pos, m: ModelState): Boolean = board.clearanceFor(baseMm(m), heightMm(m)).stopsIn(p)
    /** Rulebook p.19, Moving through Openings: `m` can pass over cell `p` (half its base fits there). */
    fun squeezes(p: Pos, m: ModelState): Boolean = board.clearanceFor(baseMm(m), heightMm(m)).passesIn(p)
    /** [squeezes] for a step from `from` to `to`: half the base also stays clear along the way, so no slipping between blocks that meet at a corner (MOVE-3). */
    fun squeezes(from: Pos, to: Pos, m: ModelState): Boolean = board.clearanceFor(baseMm(m), heightMm(m)).let { it.passesIn(to) && it.passesBetween(from, to) }
    /**
     * Where in cell `p` the base of `m` would stand: the [ClearanceMap.spots] point nearest `toward` (the cell centre when null) where the base fits the
     * terrain and overlaps no other base (Rulebook p.15, Model Placement). Null when there is none. A model whose base already overlaps another's (it is
     * moving through a friend) may still take a spot that overlaps it less, but only when no spot of the cell is clear (SIM-27); one it stands over or under on a deck does not count (MOVE-17). Bases of models `only` rejects are ignored; with `terrain` false only other bases count.
     */
    fun standAt(p: Pos, m: ModelState, toward: Pt? = null, only: (ModelState) -> Boolean = { true }, terrain: Boolean = true): Pt? {
        if (!board.inBounds(p)) return null
        val map = board.clearanceFor(baseMm(m), heightMm(m)); val r = rad(m)
        val x0 = p.x * Geometry.UNIT; val y0 = p.y * Geometry.UNIT
        val cx = x0 + Geometry.UNIT / 2; val cy = y0 + Geometry.UNIT / 2
        val placed = m.onTable && m.pos.x >= 0
        val reach = (r + biggest + 1.5) * Geometry.UNIT   // the biggest base plus a cell
        var near: ArrayList<ModelState>? = null
        for (o in models) if (o !== m && o.onTable && o.pos.x >= 0 && abs(o.at.x - cx) < reach && abs(o.at.y - cy) < reach && only(o) && !apartByDeck(p, m, o)) (near ?: ArrayList<ModelState>(4).also { near = it }).add(o)
        // leaning toward a point uses the spots next to the centre first (a lattice step either way), so the measured route is not stretched by more than
        // that; the edge spots are only for a base that does not fit nearer the centre (against a wall, MOVE-4). Without a point: nearest the centre first.
        // MOVE-22: equal spots by the cell's own half of the table
        var best: Pt? = null; var bestKey = Long.MAX_VALUE
        val all = ClearanceMap.spotsIn(board, p)
        for (k in all.indices) {
            val off = all[k]
            val sx = x0 + off.x; val sy = y0 + off.y
            val edge = if (k >= ClearanceMap.SPOTS.size) 1L shl 56 else 0L
            val key = edge + if (toward == null) k.toLong() else {
                val dx = (sx - toward.x).toLong(); val dy = (sy - toward.y).toLong()
                (dx * dx + dy * dy) * 32 + k
            }
            if (key >= bestKey) continue
            val s = Pt(sx, sy, p.up)
            if (terrain && !map.canStop(s)) continue
            val nm = near
            var lapped = 0L
            if (nm != null && nm.any { o ->
                    val g = Geometry.gap(s, r, o.at, rad(o))
                    if (g < -Geometry.EPS) lapped = 1L shl 57
                    g < -Geometry.EPS && !(placed && Geometry.gap(m.at, r, o.at, rad(o)).let { now -> now < -Geometry.EPS && g >= now } && !apartByDeck(m.pos, m, o))
                }) continue
            if (key + lapped >= bestKey) continue
            best = s; bestKey = key + lapped
        }
        return best
    }
    /** MOVE-17: `o` stands on the other level of a deck than `m` would on `p`, more than 1" above or below it: their bases do not get in each other's way. Never for a model off the table. */
    internal fun apartByDeck(p: Pos, m: ModelState, o: ModelState): Boolean =
        mounted(m, p, o, o.pos) || board.decks.isNotEmpty() && o.level != p.up && board.inBounds(p) && board.inBounds(o.pos) && abs(standHeight(p, m) - standHeight(o.pos, o)) > 1
    /** The base of `m` put down at `p` would overlap that of `o` (Rulebook p.15); never on the two levels of a deck (MOVE-17, [apartByDeck]). */
    internal fun laps(p: Pt, m: ModelState, o: ModelState): Boolean = Geometry.gap(p, rad(m), o.at, rad(o)) < -Geometry.EPS && !apartByDeck(p.cell, m, o)
    /** MOVE-17: inches up or down between where `m` stands (on `from`) and cell `c` on the other level of a deck; 0 on one level (those distances are flat). */
    private fun deckRise(m: ModelState, from: Pos, c: Pos): Double = if (board.decks.isEmpty() || from.up == c.up || !board.inBounds(from)) 0.0 else abs(standing(from, m) - standing(c))
    /** The point `m` measures from if it stood on cell `c`: where it stands if `c` is its cell, else its [standAt] spot nearest `toward`. */
    fun ptOf(m: ModelState, c: Pos, toward: Pt? = null): Pt {
        if (c == m.pos) return m.at
        if (toward == null && board.inBounds(c)) return board.clearanceFor(baseMm(m), heightMm(m)).spot(c)
        // for measuring, the spot next to the centre nearest `toward` where the base fits the terrain (other bases are [crowded]'s business)
        val cx = c.x * Geometry.UNIT + Geometry.UNIT / 2; val cy = c.y * Geometry.UNIT + Geometry.UNIT / 2
        val lean = if (toward == null) Pt(cx, cy, c.up) else Pt(cx + snapStep(toward.x - cx), cy + snapStep(toward.y - cy), c.up)
        if (!board.inBounds(c)) return lean
        val map = board.clearanceFor(baseMm(m), heightMm(m))
        if (map.canStop(lean) || !map.stopsIn(c)) return lean   // a cell the base only passes over is measured from its lean point
        // against a wall: the spot that fits, nearest the centre (then nearest `toward`)
        var best = lean; var bestKey = Long.MAX_VALUE
        val x0 = c.x * Geometry.UNIT; val y0 = c.y * Geometry.UNIT
        val all = ClearanceMap.spotsIn(board, c)
        for (k in all.indices) {
            val off = all[k]; val s = Pt(x0 + off.x, y0 + off.y, c.up)
            if (!map.canStop(s)) continue
            val edge = if (k >= ClearanceMap.SPOTS.size) 1L shl 56 else 0L
            val key = edge + if (toward == null) k.toLong() else { val dx = (s.x - toward.x).toLong(); val dy = (s.y - toward.y).toLong(); (dx * dx + dy * dy) * 32 + k }
            if (key < bestKey) { best = s; bestKey = key }
        }
        return best
    }
    private fun snapStep(d: Int): Int = when { d >= Geometry.LATTICE / 2 -> Geometry.LATTICE; d <= -Geometry.LATTICE / 2 -> -Geometry.LATTICE; else -> 0 }
    /** Rulebook p.77: the whole base of `m` centred on cell `p` lies inside `cells` (a Deployment Zone). */
    fun whollyIn(p: Pos, m: ModelState, cells: Set<Pos>): Boolean = Geometry.overlapped(ptOf(m, p), rad(m)).all { it.flat in cells || (p.up != 0 && it.copy(up = 1) in cells) }
    /** A model's base radius in inches. */
    fun rad(m: ModelState): Double = Geometry.radius(baseMm(m))
    /** Inches between the nearest points of the bases of `a` standing on `pa` and `b` standing on `pb`, height included (a model not on its own cell stands on its [standAt] spot nearest the other). */
    fun gapIn(a: ModelState, pa: Pos, b: ModelState, pb: Pos): Double {
        if (mounted(a, pa, b, pb)) return 0.0
        val qb = ptOf(b, pb); val qa = ptOf(a, pa, qb)
        return Geometry.edgeDistance(qa, rad(a), standing(pa, a), qb, rad(b), standing(pb, b))
    }
    /** The height `m` stands at on cell `p`, in inches (0 off the table); with no model, the cell's own height. */
    fun standing(p: Pos, m: ModelState? = null): Double = if (board.inBounds(p)) standHeight(p, m).toDouble() else 0.0
    /** [standing] in whole inches, for a cell on the table (MOVE-6: a 60mm base can stand on a level its centre is not over, [Board.standHeight]). */
    fun standHeight(p: Pos, m: ModelState?): Int = if (m == null) board.heightAt(p)
        else if (dragon != null && onBack(p, m)) dragon.let { board.standHeight(it.pos, baseMm(it), heightMm(it)) } + DRAGON_BACK
        else board.standHeight(p, baseMm(m), heightMm(m))
    /** Inches between the bases of two models where they stand. */
    fun apart(a: ModelState, b: ModelState): Double = gapIn(a, a.pos, b, b.pos)
    /** Rulebook p.15, "Within": the bases are at most `n` inches apart. */
    fun within(a: ModelState, b: ModelState, n: Number): Boolean = apart(a, b) <= n.toDouble() + Geometry.EPS
    /** [within] for `a` standing on `pa` and `b` on `pb`. */
    fun withinAt(a: ModelState, pa: Pos, b: ModelState, pb: Pos, n: Number): Boolean = gapIn(a, pa, b, pb) <= n.toDouble() + Geometry.EPS
    /** Inches from the base of `m` (standing on `from`) to a point on the battlefield (the centre of cell `p`). */
    fun toPoint(m: ModelState, p: Pos, from: Pos = m.pos): Double = Geometry.pointToBase(Pt.centreOf(p), ptOf(m, from, Pt.centreOf(p)), rad(m)).let { d -> deckRise(m, from, p).let { if (it == 0.0) d else Math.hypot(d, it) } }
    /** Inches from the base of `m` (standing on `from`) to the nearest point of terrain cell `c` (a terrain piece is measured to its nearest part, p.15). */
    fun toCell(m: ModelState, c: Pos, from: Pos = m.pos): Double = Geometry.baseToCell(ptOf(m, from, Pt.centreOf(c)), rad(m), c).let { d -> deckRise(m, from, c).let { if (it == 0.0) d else Math.hypot(d, it) } }
    /** Rulebook p.24, BLAST: from the centre of the target (cell `c`, at its height; the centre of the target model's base when there is one) to the nearest point of the base of `o`, height included. */
    fun blastReach(c: Pos, o: ModelState, target: ModelState? = null): Double =
        Geometry.blastDistance(target?.at ?: Pt.centreOf(c), standing(target?.pos ?: c, target), o.at, rad(o), standing(o.pos, o))
    // ---------- Line of Sight and Cover from the bodies (Rulebook p.15, p.19; docs/tabletop-movement-v1.1.md, Phase 4) ----------

    /** Rulebook p.15: `a` standing on `pa` sees some part of the body of `b` standing on `pb` (a model off its own cell stands on its spot nearest the other). */
    fun seesAt(a: ModelState, pa: Pos, b: ModelState, pb: Pos): Boolean {
        val qb = if (pb == b.pos) b.at else ptOf(b, pb); val qa = if (pa == a.pos) a.at else ptOf(a, pa, qb)
        return Sight.viewCached(board, qa, standing(qa.cell, a), baseMm(a), qb, standing(qb.cell, b), baseMm(b), heightMm(a), heightMm(b)) != Sight.View.NONE
    }
    /** `a` has a Line of Sight to `b` where they stand. */
    fun sees(a: ModelState, b: ModelState): Boolean = seesAt(a, a.pos, b, b.pos)
    /** How much of `b` `a` sees: all, part (a partial Line of Sight) or none. */
    fun view(a: ModelState, b: ModelState): Sight.View = Sight.viewCached(board, a.at, standing(a.at.cell, a), baseMm(a), b.at, standing(b.at.cell, b), baseMm(b), heightMm(a), heightMm(b))
    /** `m` (standing on `from`) sees the 1mm point at the centre of cell `p`, on whatever stands there (p.15, points on the battlefield or terrain). */
    fun seesPoint(m: ModelState, p: Pos, from: Pos = m.pos): Boolean {
        if (p == from) return true
        val c = Pt.centreOf(p); val q = if (from == m.pos) m.at else ptOf(m, from, c)
        val feet = standing(from, m)
        return Sight.seesPoint(board, q, feet + Geometry.eyeHeight(baseMm(m), heightMm(m)), c, standing(p), rad(m), feet)
    }
    /** `o` has a Line of Sight to the 1mm point at the centre of cell `c` (BLAST, p.24: the models that see the point are hit). */
    fun pointSees(c: Pos, o: ModelState): Boolean = o.pos == c || seesPoint(o, c)
    /** Two 1mm points (cell centres) see each other: what a blast centred on `a` reaches on the ground (both 1mm high). */
    fun pointSeesPoint(a: Pos, b: Pos): Boolean = a == b || Sight.seesPoint(board, Pt.centreOf(a), standing(a) + Sight.POINT, Pt.centreOf(b), standing(b))
    /**
     * Rulebook p.19, Cover: `t` (standing on `tPos`) is in cover from `a` (on `aPos`): a terrain piece at least 1/2" high and as wide as its base, which
     * it touches, partially blocks the Line of Sight ([Sight.cover]). Standing on a piece is contact, not Cover by itself (SIM-71). Also Defended Obstacle (p.21).
     */
    fun inCover(a: ModelState, t: ModelState, aPos: Pos = a.pos, tPos: Pos = t.pos): Boolean {
        val mm = baseMm(t)
        val qt = if (tPos == t.pos) t.at else ptOf(t, tPos); val qa = if (aPos == a.pos) a.at else ptOf(a, aPos, qt)
        return Sight.coverCached(board, qa, standing(qa.cell, a), baseMm(a), qt, standing(qt.cell, t), mm, heightMm(a), heightMm(t))
    }

    /** A distance for logs and the screen: inches with one decimal ("4.5", "12"). */
    fun inch(d: Double): String = (Math.round(d * 10) / 10.0).let { if (it == Math.floor(it)) it.toLong().toString() else Tr.num(it) }
    /**
     * Base contact (Rulebook p.15): `m` can stand on cell `c` with its base touching `e`, to the quarter inch the stand spots allow ([CONTACT]).
     * A charge moves into base contact (Rulebook p.18) and succeeds if it ends within 1" ([touch]).
     */
    fun contact(c: Pos, m: ModelState, e: ModelState): Boolean {
        if (cheb(c, e.pos) > clearance(m, e) + 1 || mounted(m, c, e, e.pos)) return false   // a Charge ends beside the Dragon, not on it
        val s = if (c == m.pos) m.at else standAt(c, m, e.at) ?: return false
        return Geometry.edgeDistance(s, rad(m), standing(c, m), e.at, rad(e), standing(e.pos, e)) <= Geometry.CONTACT + Geometry.EPS
    }
    /** Bases in contact or within 1": engagement (Rulebook pp.17-18). */
    fun near(a: ModelState, b: ModelState): Boolean = within(a, b, 1)
    /** Would a model `m` ending a move on cell `c` be within 1" of `e`? It stands where a move puts it, nearest the centre of the cell (the cell-based twin of [near]). */
    fun touch(c: Pos, m: ModelState, e: ModelState): Boolean = mounted(m, c, e, e.pos) ||
        Geometry.edgeDistance(ptOf(m, c), rad(m), standing(c, m), e.at, rad(e), standing(e.pos, e)) <= 1 + Geometry.EPS
    /** Would a charger `m` on cell `c` be within 1" of its target `e`, standing in that cell as close to it as it can (Rulebook p.18: a charge succeeds within 1")? */
    fun reaches(c: Pos, m: ModelState, e: ModelState): Boolean = withinAt(m, c, e, e.pos, 1)
    /** Whether `m` cannot stand on `p` because its base would overlap another model's (a model already overlapping may still step away; models not yet deployed, at x = -1, take no room). */
    fun crowded(p: Pos, m: ModelState, only: (ModelState) -> Boolean = { true }): Boolean {
        if (!board.inBounds(p)) return false
        // nobody near enough to reach into this cell: nothing to be crowded by
        val cx = p.x * Geometry.UNIT + Geometry.UNIT / 2; val cy = p.y * Geometry.UNIT + Geometry.UNIT / 2
        val reach = (rad(m) + biggest) * Geometry.UNIT + 75
        var near = false
        for (i in models.indices) { val o = models[i]; val at = o.at; if (abs(at.x - cx) < reach && abs(at.y - cy) < reach && o !== m && o.onTable && o.pos.x >= 0 && only(o) && !apartByDeck(p, m, o)) { near = true; break } }
        if (!near) return false
        return standAt(p, m, null, only, terrain = fits(p, m)) == null
    }
    /** The cells around `centre` within `k` cells, the centre excluded: where a model could stand to touch a base `k` cells from its middle. */
    fun ring(centre: Pos, k: Int): List<Pos> = (-k..k).flatMap { dx -> (-k..k).flatMap { dy -> board.levels(centre.x + dx, centre.y + dy) } }.filter { it != centre }
    /** A friendly model (itself included) within 4" carries a Musical Instrument. */
    fun nearKasik(m: ModelState) = models.any { it.side == m.side && it.onTable && it.alive && "regimental-kasik" in it.def.gear && within(it, m, AuraRadius.INSTRUMENT) }
    fun nearInstrument(m: ModelState) = models.any { it.side == m.side && it.status != Status.OUT && ("musical-instrument" in it.def.gear || "bells-of-warding" in it.def.gear) && within(it, m, AuraRadius.INSTRUMENT) || it.side == m.side && it.status != Status.OUT && "angelic-instrument" in it.def.gear && within(it, m, AuraRadius.ANGELIC_INSTRUMENT) }
    /** Glory Lost (Yoke Fiend): +1 DICE on melee attacks while friendly Yoke Fiends hold 3+ Sin Markers between them. */
    fun gloryLost(m: ModelState) =
        if ("glory-lost" in m.def.abilities && models.filter { it.alive && it.side == m.side && "glory-lost" in it.def.abilities }.sumOf { it.sin } >= 3) 1 else 0
    /** Goaded Forth (Wretched): +1 DICE on Dash rolls with a friendly Yoke Fiend within 8" and in line of sight. */
    fun goadedForth(m: ModelState) =
        if ("goaded-forth" in m.def.abilities && models.any { it.alive && it.side == m.side && it.def.id.startsWith("yoke-fiend") && within(it, m, 8) && sees(m, it) }) 1 else 0

    // 1.1: the per-sin auras (Wrath, Envy, Lust, Pride, Sloth, Gluttony, Greed) are replaced by Aura of Sin on every Desecrated Saint.
    /** Court Sin warbands (October Rules Review): the abilities of a side, for the rules a whole warband has. */
    private val sideAbilities by lazy { (0 until SIDES).map { side -> models.filter { it.side == side }.flatMap { it.def.abilities }.toSet() } }
    fun sideHas(side: Int, id: String) = id in sideAbilities.getOrNull(side).orEmpty()   // `1 - side` of the Dragon is nobody's
    /** A Sin warband replaces Mortal Suffering with a rule of its own. */
    internal val mortalSufferingOff by lazy { (0 until SIDES).map { side -> sideAbilities[side].any { data.rules[it]?.tags?.contains("NO-MORTAL-SUFFERING") == true } } }
    /** Part a Path (Ostentatious Ornamentation): the terrain pieces a bearer is in contact with (not Impassable ones), as (bearer, cells). Remembered until a bearer moves, dies or is chewed up. */
    internal var pathKey = 0
    internal var pathCells: List<Pair<ModelState, Set<Pos>>> = emptyList()
    internal val pathCarriers by lazy { models.filter { data.gearOf(it.def).any { g -> g.id == "ostentatious-ornamentation" } } }
    /** NEGATE X from Battlekit or from the model's own keywords. */
    fun negates(t: ModelState, kw: String) = "NEGATE $kw" in t.def.keywords || (kw != "FEAR" && "golgotha-tektites" in t.def.abilities) || data.gearOf(t.def).any { "NEGATE $kw" in it.tags }
    /** Agile (Lion of Jabir): +1 DICE to Risky Success Rolls for Climbing, Jumping, Diving Charges and Dashes. */
    /** Levitate (Artillery Witch, Sea Hag) and the Leviathan Bell (Drowned Chorister): no Risky roll to Climb or Jump, no Injury Roll for a Fall. */
    fun levitates(m: ModelState) = "levitate" in m.def.abilities || "leviathan-bell" in m.def.abilities
    fun levitateName(m: ModelState) = if ("leviathan-bell" in m.def.abilities) "Leviathan Bell" else "Levitate"
    fun agile(m: ModelState) = (if ("agile" in m.def.abilities) 1 else 0) + leapOfFaith(m)
    /** Athletic (campaign, Rulebook p.57): +1 DICE to Climb, Jump or make a Diving Charge, not to Dash. */
    fun athletic(m: ModelState) = if ("athletic" in m.def.abilities) 1 else 0
    /** Leap of Faith (Ragged Vestments, Procession p.17): +1 DICE to the same Risky rolls as Agile, without a Shield or a HEAVY Weapon. */
    fun leapOfFaith(m: ModelState) = if ("ragged-vestments" in m.def.gear && data.gearOf(m.def).none { "SHIELD" in it.tags } && data.weaponsOf(m.def).none { "HEAVY" in it.tags }) 1 else 0
    /** Loping Dash (War Wolf, Heretic Legions p.13): +1 DICE to the Risky Success Roll for a Dash ACTION only. */
    fun lopingDash(m: ModelState) = if ("loping-dash" in m.def.abilities || "fast-as-lightning" in m.def.abilities || "frightening-speed" in m.def.abilities) 1 else 0   // and Fast as Lightning (Naval Raiders p.11)
    fun isStrong(m: ModelState) = "STRONG" in m.def.keywords
    /** BUILDER-9: what each model cost in its warband (by side, then slot), with the variant's prices; null: the plain price. */
    var warbandCosts: Array<List<Int>?> = arrayOf(null, null)
    /** SIM-30: Glory Points per model at the variant's own prices ([gloryOf]). */
    var warbandGlory: Array<List<Int>?> = arrayOf(null, null)
    /** Ducats the model cost: its share of its warband's price when the game knows it (a Prussian Incendiary at 15), else its plain price. */
    fun cost(m: ModelState) = warbandCosts.getOrNull(m.side)?.getOrNull(m.slot) ?: data.totalCost(m.def)
    /** The Glory Points a model and its Battlekit cost: at its warband's own prices when the game knows them, else the plain price. */
    fun gloryOf(m: ModelState) = warbandGlory.getOrNull(m.side)?.getOrNull(m.slot) ?: data.gloryCost(m.def)
    /** SCENARIOS-19: what a model is worth on the table: its Cost, Battlekit included, and [GLORY_VALUE] for each Glory Point, at the warband's own prices. */
    fun worth(m: ModelState) = cost(m) + GLORY_VALUE * gloryOf(m)
    /** RULES-31, Great War (Rulebook p.98): the Victory Points for a model Out of Action: its ducats divided by 10, rounded up, and 3 for each Glory Point, worked out apart. */
    fun takenVp(m: ModelState) = (cost(m) + 9) / 10 + 3 * gloryOf(m)
    /** [m] is Out of Action: in the Great War its opponent scores [takenVp], whoever or whatever did it. */
    internal fun scoreTaken(m: ModelState) { if (scenario.vpPerTenDucatsTaken && m.side != NEUTRAL) vp[1 - m.side] += takenVp(m) }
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
        ?: if (hasKit(m, "companion-fireteam")) "COMPANION" else if (hasKit(m, "formula-enslaved-mind")) "MIND" else null      // Enslaved Mind (House of Wisdom p.23): the Homunculus and its partner
    /** Concentrated Attack (New Antioch p.6). A Mercenary does not benefit from rules for "models in a [Faction] Warband" (Mercenaries p.5); its hits still count for its partner. */
    fun concentrated(a: ModelState, t: ModelState): Boolean = "MERCENARY" !in a.def.keywords && fireteamOf(a)?.let { team ->
        // Sworn Brethren: only a New Antioch partner of the Mamluk Faris has Concentrated Attack (it is a New Antioch rule)
        (team != "SWORN" && team != "COMPANION" || a.def.faction == "New Antioch") && t.teamHits[team]?.let { it != a.id } == true } == true
    internal fun coverKeyword(m: ModelState) = m.fortified || inWaterCover(m) || data.gearOf(m.def).any { "COVER" in it.tags }
    fun isAssault(w: WeaponDef) = "ASSAULT" in w.tags
    /** [t], the target of the charge: against Beelzebub's Wisdom nobody has a Charge Bonus (campaign, Rulebook p.45). */
    fun noChargeBonus(m: ModelState, t: ModelState? = null) = (t != null && "beelzebubs-wisdom" in t.def.abilities) || !isStrong(m) && data.weaponsOf(m.def).any { "HEAVY" in it.tags && !heavyIgnored(m, it) }
    fun cleaveCount(w: WeaponDef, m: ModelState? = null): Int =
        if (m != null && ((w.id == "teeth-and-claws" && "cleave-upgrade" in m.def.abilities) || (w.id == "pummelling-blows" && "formula-additional-arm" in m.def.gear))) 2
        else w.tags.firstOrNull { it.startsWith("CLEAVE") }?.substringAfter(' ')?.toIntOrNull() ?: 1
    /** The sides whose Moves and Dashes can be split into several steps (the human seats; both in a match of two people, APP-105). */
    var multiStepSides: Set<Int> = emptySet()
    /** [multiStepSides] when it is one side; -1 for none. */
    var multiStepSide: Int
        get() = multiStepSides.singleOrNull() ?: -1
        set(v) { multiStepSides = setOf(v) }
    internal val multiStep get() = active?.let { it.side in multiStepSides } == true
    /** Indolent Elites (Gluttony, p.33): ELITE models of a Hungering Throne have BLOCK and roll D3 for the Charge Bonus instead of D6; a Mercenary gets neither (Mercenaries p.5). */
    fun indolent(m: ModelState) = sideHas(m.side, "starving-masses") && "ELITE" in m.def.keywords && "MERCENARY" !in m.def.keywords
    /** The Movement Characteristic as it stands: the Wind Amulet's +3, Thunderbolt of Alamut's +2, the Sandstorm's -1. */
    fun moveStat(m: ModelState): Int = maxOf(0, m.def.move + (if ("millstone-freed" in m.usedUp) 2 else 0) + (if ("swine-hybrid" in m.def.abilities) 2 else 0) + (if (m.windActive) 3 else 0) + (if (hasKit(m, "thunderbolt-of-alamut")) 2 else 0) - (if (m.sandstorm) 1 else 0) - (if ("injury-leg-wound" in m.def.abilities) 2 else 0))
    /** Campaign, Champion (Rulebook p.56): the attack under way is the second one of a weapon that has CLEAVE from this Skill. */
    internal var championSecond = false
    fun hasKit(m: ModelState, id: String) = id in m.def.gear || id in m.def.abilities
    /** The Talisman [m] carries and has not used yet, by its id: a Blessed Icon (Rulebook p.39) or an Unholy Trinket (p.41). */
    fun talisman(m: ModelState): String? = TALISMANS.firstOrNull { hasKit(m, it) && it !in m.usedUp }
    /** SIM-6: does this model have the LEADER Keyword's effect, by itself or from its Equipment ([GameData.isLeader])? */
    fun isLeader(m: ModelState) = data.isLeader(m.def)
    /** Death From On High (Tank Palanquin, Heretic Legions p.14): +3" to the height of the model when deciding Elevated Position for its Ranged Attacks. */
    fun elevBonus(m: ModelState): Int = if ("tank-palanquin" in m.def.gear) 3 else 0
    /**
     * SIM-58: the Movement Characteristic in hundredths of an inch, halved for a model that stood up in this Activation (Rulebook p.11, p.23) and keeping its
     * half inch (p.15, Fractions), but not with Relentless (Desecrated Saint, Court p.15) or Frightening Speed (Grail Hound, Black Grail p.15).
     */
    fun moveAllowanceH(m: ModelState, standing: Boolean = false): Int = standUpHalf(m, Geometry.inches(moveStat(m)), standing)
    /** [units] halved when [m] stood up ([standing]) and has neither Relentless nor Frightening Speed. */
    internal fun standUpHalf(m: ModelState, units: Int, standing: Boolean): Int = if (standing && "relentless" !in m.def.abilities && "frightening-speed" !in m.def.abilities && "nimble" !in m.def.abilities) Geometry.halve(units) else units
    /** Whether the Movement of [m] is the one of a model that stands up: it did in this Activation, or it is Down and would have to (not with Dignified Conduct). */
    fun standsUp(m: ModelState): Boolean = if (m.id == active?.id) act.standingUp else m.status == Status.DOWN && "dignified-conduct" !in m.def.abilities
    fun livingCount(side: Int) = models.count { it.side == side && it.alive && !it.escaped }
    fun score(side: Int) = models.filter { it.side == 1 - side }.filter { !it.alive && !it.freed }.sumOf { worth(it) }
    /** SCENARIOS-19: with [Scenario.valueWins] the Victory Points are the [score], kept up to date as models go Out of Action. */
    internal fun tally() { if (scenario.valueWins) for (s in 0..1) vp[s] = score(s) }

    /** True while an Off-Hand attack of a Fight ACTION is being resolved. */
    internal var offHandNow = false
    internal var resolvingFight = false
    // ---------- pathing ----------
    /** A route: the cells entered after the start, the cumulative movement spent on each (hundredths of an inch), and whether it ends in a Diving Charge. */
    /**
     * MOVE-14: [pts] are the route's corners as points, from where the base stands to the centre of the last cell (each straight run between two of
     * them), with the movement spent at each in [ptsCum]; empty for routes not built by the movement search. MOVE-28: [rough], a Charge's route over obstacles.
     */
    class Plan(val cells: List<Pos>, val cum: List<Int>, val dive: Boolean = false, val reachAt: Int = -1, val pts: List<Pt> = emptyList(), val ptsCum: List<Int> = emptyList(), val rough: Boolean = false) {
        /** Movement the whole route spends, in hundredths of an inch. */
        val len get() = cum.lastOrNull() ?: 0
        /** [len] in whole inches, rounded up (for the screen and logs). */
        val cost get() = (len + Geometry.UNIT - 1) / Geometry.UNIT
        /** For a charge: the movement, in hundredths, that brings the charger within 1" of its target (a success, Rulebook p.18); the route itself goes on into base contact. */
        val needH get() = if (reachAt in cum.indices) cum[reachAt] else len
        /** [needH] in whole inches, rounded up: the total a charge roll has to make. */
        val need get() = (needH + Geometry.UNIT - 1) / Geometry.UNIT
    }

    /** The side that makes the first Activation of the turn: the one with the Initiative, unless it chose to let the other go first. */
    val firstSide: Int get() = if (goSecond) 1 - initiative else initiative
    internal var goSecond = false

    internal var morpheanBar = -1
    internal var morpheanBarSide = -1

    // ---------- applying actions ----------
    /** A Risky Success Roll failed during the action being applied (the Supreme Pontiff's Crucifix keeps the activation going). */
    internal var riskyFailed = false
    /** Faithful Followers (Ammo Monk, Mercenaries p.7): the other model of a paired Activation, waiting with its own flags ([pairFlags]) while [active] acts. */
    var pairWaiting: ModelState? = null
    internal var pairFlags: ActivationFlags? = null
    /** FIRETEAM (Rulebook p.26): the team whose simultaneous Activation is under way; null for none (a pair with an Ammo Monk is none). */
    var jointTeam: String? = null
    /** Voice of God (Observer, Mercenaries p.10): the model whose Activation begins next, whichever side it is on; -1 for none. */
    internal var voiceNext = -1
    /** Explosive Charges (Iron Wall p.20): the terrain pieces mined in secret, by side. */
    class HiddenCharges(val side: Int, val cells: Set<Pos>)
    val hiddenCharges = ArrayList<HiddenCharges>()
    /** SCENARIOS-22: what the scenario keeps track of (secret picks and the like). */
    val scene = SceneState()
    /** Whether the last attack on a point was a Success ([attackPoint]). */
    internal var pointHit = false
    /** While what a Fall counts for is worked out: where the model stood before it ([ledgeCheck]). */
    internal var fellFrom: Pos? = null
    /** The cells of the pieces whose sides are crossed as Open terrain ([handholds]): the objective pieces of a scenario with that rule, and embankments; null when there are none. */
    internal val openFaces: Set<Pos>? by lazy {
        (if (scenario.rules.openSides) scenario.objectives.flatMapTo(HashSet()) { board.objectiveArea(it) } + board.openSides else board.openSides).takeIf { it.isNotEmpty() }
    }
    /** RULES-22: the quarters swathed in smoke, one for each Smokescreen used (Rulebook p.73, [smokePenalty]). */
    val smokeQuarters = ArrayList<SmokeQuarter>()
    /** Guidance (Blessed Flock): the model whose Success Rolls are Risky in this Activation, or -1. */
    internal var guidanceId = -1
    /** Whip of God (Castigator, Trench Pilgrims): D6s set aside per side, each +1 DICE on that side's next Morale Check. */
    val whipDice = IntArray(SIDES)
    /** Gather Knowledge (Combat Biologist, Mercenaries p.9): enemies each side has seen go Out of Action within 1" of one of its Combat Biologists. */
    internal val studied = IntArray(SIDES)
    /** [checked]: false for an action of a game played again, which was legal the first time (APP-223). */
    fun apply(a: Action, rng: Rng, checked: Boolean = true) {
        if (a is Action.Cast && a.spell == FAITHFUL_SWITCH) { switchPair(); return }   // switching halves of a paired Activation is no ACTION
        val had = act.borrowed; val taker = active
        val carriedOn = (a is Action.Move && act.moveOpen) || (a is Action.Dash && act.dashOpen)
        if (act.commanding && !(a is Action.Cast && a.spell == "hegemons-will")) act.commanding = false
        val stood = models.map { it.pos }; val wasUp = if (absorbers.isEmpty()) null else models.map { it.alive }
        if (cainBearers.isNotEmpty()) cainOwed = 0
        applyAction(a, rng, checked)
        retribution(taker)
        if (a !is Action.Fight) act.suckOpen = false
        if (models.any { it.hidden }) hideCheck(a, stood)
        if (!over) blastWatch(stood, rng)
        if (wasUp != null) absorb(stood, wasUp)
        if (a !is Action.End && !carriedOn && !(a is Action.Cast && a.spell == SUCKED_DRY)) act.taken++
        if (had.isNotEmpty() && act.borrowed === had) act.borrowed = emptySet()   // a borrowed ACTION is taken right away or not at all
        pettyNobleCheck()
        visitAll()
        if (ropeBearers.isNotEmpty() && !over) unsummonWindow()
    }

    /** The model whose Retreat is being resolved (its free strikes are made against it). */
    internal var retreatingId = -1
    /** Press Down: the second Melee Attack of a Herodic Hammer does not earn another one. */
    internal var pressingDown = false
    /** Ducats a side has been handed by Fool's Reward (a campaign Strongbox gain; it has no other use in a single game). */
    val pocketed = IntArray(SIDES)

    internal val coinSong = ArrayList<Boolean>()
    /** Models with a Golden Calf Altar (Knights of Avarice): its Illusions make the ground round them Difficult for enemies. */
    internal val calfBearers by lazy { models.filter { "golden-calf-altar" in it.def.gear } }
    /** Amalgams (Black Grail p.16): Absorb. */
    internal val absorbers by lazy { models.filter { "amalgam-rules" in it.def.abilities } }
    /** Infernal Mine (Sea Hag, Naval Raiders p.34): a bomb left where it landed; [owner] is the Sea Hag's id. One per Sea Hag. */
    class InfernalMark(val owner: Int, val pos: Pos)
    val infernalMarks = ArrayList<InfernalMark>()
    /** RULES-37, the Mark of Cain (Rulebook p.73): Blood Markers the ACTION under way has put next to its bearers; -1 between ACTIONS. */
    internal var cainOwed = -1
    internal val cainBearers by lazy { models.filter { MARK_OF_CAIN in it.def.gear } }
    /** RULES-37, Blessings of Beelzebub (Rulebook p.68): the Grail Strain each side's Lord of Tumours favours in this game. */
    internal val favouredStrain = arrayOfNulls<String>(SIDES)
    /** RULES-37, Cup of Filth (Rulebook p.69): the ids of the models that drank from it before deployment. */
    internal val drankFilth = HashSet<Int>()
    /** RULES-37, Beelzebub's Embrace (Rulebook p.68): the model its attacks have hit and how many times in a row in the Melee Attack under way. */
    internal var embraced = -1
    internal var embraceHits = 0
    /** RULES-37, an Armoured Sanctum set up on the table (Rulebook pp.67-68); [carrier] is the id of the model that brought it. */
    class Sanctum(val carrier: Int, val cells: Set<Pos>)
    val sanctums = ArrayList<Sanctum>()
    /** RULES-37, Writ of Absolution (Rulebook p.75): the Marker left where the model with id [model] fell with its Martyrdom Device unused. */
    class DeviceMarker(val model: Int, val pos: Pos, val at: Pt)
    val deviceMarkers = ArrayList<DeviceMarker>()
    internal val ropeBearers by lazy { models.filter { data.gearOf(it.def).any { g -> g.id == "iscariots-rope" } } }
    internal var shielding = false
    /** RULES-18: inside one attack (a BLAST makes many Injury Rolls); [bloodMagicCast] is null until Blood Magic is decided for it, then true once it is cast. */
    internal var bloodMagicScope = false
    internal var bloodMagicCast: Boolean? = null
    /** A keyword a Lying Knife can borrow for one Melee Attack: its label, the tags it adds and the effects it adds. */
    class Mercurial(val label: String, val tags: List<String>, val effects: List<tc.engine.data.Effect>)
    internal var mercurial: Mercurial? = null

    /** Sin Markers spent on the Burning Inferno being resolved (1: BLAST 1"; 2: BLAST 2" + AP; 3: BLAST 3", AP and IGNORE ARMOUR on a direct hit). */
    internal var infernoCost = 0
    /** The model a 3-marker Burning Inferno hits directly (the target on a hit, the model the point scatters onto on a miss): the only one it injures with IGNORE ARMOUR (Court p.11); -1 when none. */
    internal var infernoDirect = -1
    /** RULES-15: set only while [infernoPointCosts] asks [legalActions] whether a Cast Spell ACTION is open now; castOptions then adds one probe cast per payable cost. */
    internal var infernoProbe = false
    /** RULES-6: the point a BLAST being resolved went off at (the centre of its target's base, or where it landed), so each model knows what lies between; null outside a blast. */
    internal var blastPoint: Pt? = null
    // ---------- invariants (used by tests) ----------
    fun invariantViolations(): List<String> {
        val v = ArrayList<String>()
        val standing = models.filter { it.onTable }
        for (m in standing) {
            if (!board.passable(m.pos)) v += "${name(m)} is off the board or inside a wall"
            else if (!standsClear(m)) v += "${name(m)}'s base reaches into terrain at ${m.at}"
            if (m.blood !in 0..6) v += "${name(m)} has ${m.blood} Blood Markers"
            if (m.infection !in 0..6) v += "${name(m)} has ${m.infection} Infection Markers"
        }
        // Rulebook p.15, Model Placement: a base never overlaps another. Two small bases may stand in one 1" cell (SIM-27).
        for ((i, a) in standing.withIndex()) for (b in standing.subList(i + 1, standing.size)) {
            val gap = Geometry.gap(a.at, rad(a), b.at, rad(b))
            if (gap < -Geometry.EPS && !apartByDeck(a.pos, a, b)) v += "${name(a)} at ${a.at} and ${name(b)} at ${b.at} overlap by ${"%.2f".formatted(-gap)}\""
        }
        return v
    }

    // ---------- roll events (for UIs that show the dice) ----------
    /** APP-281: developer option: whether a failed Success Roll of [side] is turned into a success; null in simulations. */
    internal var autoSuccess: ((side: Int) -> Boolean)? = null
    /** Called on the game thread for every roll that matters. */
    var rollListener: ((RollEvent) -> Unit)? = null
    private var rollSeq = 0
    /** APP-209: the rolls of the attacks being made, the innermost last; empty when nobody listens. */
    internal val rollsSoFar = ArrayList<RollSoFar>()
    /** APP-209: the last of [rollsSoFar] that [emit] has finished, set before the [rollListener] hears of it. */
    internal var finished: RollSoFar? = null
    /** APP-209: called when the Injury dice of a roll of [rollsSoFar] are down, before they have any effect. */
    internal var injuryRolled: ((RollSoFar) -> Unit)? = null
    /** APP-209: the hit another model takes in the target's place (Meat Shield, Bodyguard), for the roll of the attack on that model. */
    internal var hitTaken: RollSoFar? = null
    /** APP-209: an attack is being made. */
    internal val attacking: Boolean get() = bloodMagicScope
    /** APP-209: the part already shown of the rolls being made, the innermost last, each under the id it will have if no other roll comes first. */
    internal fun shownSoFar(): List<RollEvent> = rollsSoFar.mapIndexedNotNull { i, r ->
        if (r.shown == 0) return@mapIndexedNotNull null
        val steps = r.stages.take(r.shown).map { it.step }; val at = r.stages[r.shown - 1]
        RollEvent(rollSeq + rollsSoFar.size - i, turn, r.title, r.actor.id, r.target.id, steps, at.outcome, at.tone, rollExplanation(r.title, steps, at.outcome, rollNotes.toList(), r.base), open = true)
    }
    /** APP-13 phase 5: called for every shot at a point and every scattered BLAST shot, after its landing is known. */
    var flightListener: ((ShotFlight) -> Unit)? = null
    private var flightSeq = 0
    /** APP-42, for the pictures only: the radius of the targeted SCATTER attack whose Success Roll is being made (0: none), so its miss can say where it comes down. */
    internal var scatterRadius = 0
    /** SIM-23: the model whose Time Slip waits until the failed SCATTER attack on it has scattered (Sultanate p.13; -1: none). */
    internal var pendingSlip = -1
    /** Glorious Advance (Petals of Blood Roses): what [gloriousAdvance] did to the BLAST whose hit is being made, for [blastResolve]; null: nothing. */
    internal var petals: Petals? = null
    /** The BLAST's target point moved to [to], or found no point (null) and the attack is a miss. */
    internal class Petals(val to: Pos?)
    /** The models the targeted BLAST under way catches and its radius, while its Success Roll is made; empty outside [blastResolve]. */
    internal var blastCaught: List<ModelState> = emptyList()
    internal var blastRadiusNow = 0
    /** APP-70: the answer to "leave it as a mine?" ([leftAsMine]) given while the miss was drawn; null: not asked yet. */
    internal var mineAnswer: Boolean? = null
    /** APP-42, for the pictures only: where the BLAST whose victims are being resolved came down, when that is not its target. */
    internal var blastLanding: Pos? = null
    internal fun flight(shooter: ModelState, aimed: Pos, landing: Pos?, scattered: Boolean, caught: List<ModelState>, arcing: Boolean) {
        flightListener?.let { it(ShotFlight(++flightSeq, shooter.id, aimed, landing, scattered, caught.map { m -> m.id }, arcing, rollSeq)) }
    }
    /** What changed the dice of the roll about to be made (Black Heart, Blessing or Blood Markers spent...), shown in the roll's explanation; the next [emit] takes them. */
    internal val rollNotes = ArrayList<tc.engine.rules.ExplainLine>()
    internal fun rollNote(label: String, source: String, dice: Int?) { rollNotes += tc.engine.rules.ExplainLine(label, source, dice, if (dice != null) tc.engine.rules.Kind.DICE else tc.engine.rules.Kind.INFO) }

    /**
     * The explanation that goes with a roll result, in the order the table plays it (APP-163): the situation, then each phase's calculation (`base`) with the dice
     * rolled for it right under it (to hit, then the Injury dice and armour, then the Injury Roll), and the odds before rolling last. A step with no matching
     * calculation (an ACTION's test, a Morale Check) is its own section; the adjustments made at the table go in the first rolled step.
     */
    private fun rollExplanation(title: String, steps: List<DiceStep>, outcome: String, notes: List<tc.engine.rules.ExplainLine>, base: (() -> tc.engine.rules.Explanation)?): tc.engine.rules.Explanation {
        val sections = ArrayList<tc.engine.rules.ExplainSection>()
        var firstRolled = true
        val silver = Names.heading("Luck of the Devil").let { rule -> notes.any { it.label.startsWith(rule) } }
        val calc = base?.invoke()
        // APP-238: Lustful, Leeching Presence and Unholy Hymns are noted by `testDice` too; one that the calculation already names is not shown again at the table
        fun starts(l: tc.engine.rules.ExplainLine, rule: String) = Tr.read(l.label, Lang.EN).startsWith(rule)
        val named = if (calc == null) emptyList() else listOf("Lustful", "Leeching Presence", "Unholy Hymns").map { Tr.read(Names.rule(it), Lang.EN) }
            .filter { r -> calc.sections.any { s -> s.lines.any { starts(it, r) } } }
        val table = notes.filterNot { n -> named.any { starts(n, it) } }
        fun injuryStep(s: DiceStep) = s.label == "INJURY" || s.label == "BLOODBATH"
        fun rolledSection(s: DiceStep, merged: Boolean): tc.engine.rules.ExplainSection {
            val lines = ArrayList<tc.engine.rules.ExplainLine>()
            val faces = s.dice.indices.joinToString(", ") { k -> if (s.kept.getOrElse(k) { true }) "${s.dice[k]}" else "(${s.dice[k]})" }
            lines += tc.engine.rules.ExplainLine(Tr.t("game.rolled", "faces" to faces) + (if (s.dice.size > 2) " " + Tr.t("game.dice_in_brackets_are_dropped") else "") + (if (s.flatMod != 0) Tr.t("game.modifier", "v" to (if (s.flatMod > 0) "+" else ""), "flatMod" to s.flatMod) else "") + Tr.t("game.total", "total" to s.total))
            if (firstRolled) { lines += table; firstRolled = false }
            val injury = injuryStep(s)
            // APP-273: the D6 of Shooting into Melee passes or fails nothing: one die and the rule, no chance to pass
            if (s.label == "D6") return tc.engine.rules.ExplainSection(Tr.t("game.roll", "v" to Tr.each { s.labelText }), lines + tc.engine.rules.ExplainLine(Tr.t("game.into_melee_rule")), s.verdictText,
                pool = tc.engine.rules.DicePool(1, 0), kind = SectionKind.ROLL, rolled = s.dice, kept = s.kept)
            val chance = if (injury) "" else " " + Tr.t("game.to_pass_before_rolling", "v" to tc.engine.rules.Explain.pct((if (silver) SuccessRoll.passWithSix(s.netDice) else SuccessRoll.passChance(s.netDice)).toDouble()))
            val title = if (merged) Tr.t("explain.rolled") else Tr.t("game.roll", "v" to Tr.each { s.labelText.lowercase().replaceFirstChar { it.uppercase() } })
            return tc.engine.rules.ExplainSection(title, lines, "${s.verdictText}$chance", pool = tc.engine.rules.DicePool((s.dice.size - kotlin.math.abs(s.netDice)).coerceAtLeast(1), s.netDice),
                kind = if (injury) SectionKind.INJURY else SectionKind.HIT, rolled = s.dice, kept = s.kept, injury = injury)
        }
        val hits = ArrayDeque(steps.filter { !injuryStep(it) }); val injuries = ArrayDeque(steps.filter { injuryStep(it) })
        if (steps.isEmpty()) sections += tc.engine.rules.ExplainSection(Tr.t("game.result"), notes.ifEmpty { listOf(tc.engine.rules.ExplainLine(RollText.word(outcome))) }, RollText.word(outcome))
        val before = ArrayList<tc.engine.rules.ExplainSection>()
        calc?.sections?.forEach { sec ->
            when (sec.kind) {
                SectionKind.HIT, SectionKind.ROLL -> {
                    // a BLAST victim's Injury Roll has no to-hit roll of its own: its calculation is not shown
                    if (hits.isNotEmpty() || injuries.isEmpty()) { sections += sec; hits.removeFirstOrNull()?.let { sections += rolledSection(it, true) } }
                }
                SectionKind.INJURY -> { sections += sec }
                SectionKind.ARMOUR -> { sections += sec; injuries.removeFirstOrNull()?.let { sections += rolledSection(it, true) } }
                SectionKind.RESULT -> before += sec.copy(title = Tr.t("explain.before_rolling"))
                else -> sections += sec
            }
        }
        // rolls with no calculation of their own (and Injury dice that had no Armour section) keep one section each
        while (hits.isNotEmpty()) sections += rolledSection(hits.removeFirst(), false)
        while (injuries.isNotEmpty()) sections += rolledSection(injuries.removeFirst(), false)
        sections += before
        return tc.engine.rules.Explanation(RollText.title(title), RollText.word(outcome), sections)
    }

    internal fun emit(title: String, actor: ModelState?, target: ModelState?, steps: List<DiceStep>, outcome: String, tone: Tone, base: (() -> tc.engine.rules.Explanation)? = null, success: Boolean = false, soFar: RollSoFar? = null, failed: Boolean = false) {
        val notes = rollNotes.toList(); rollNotes.clear()
        if (soFar != null) { rollsSoFar.remove(soFar); soFar.id = rollSeq + 1; finished = soFar }
        rollListener?.let { it(RollEvent(++rollSeq, turn, title, actor?.id, target?.id, steps, outcome, tone, rollExplanation(title, steps, outcome, notes, base), success)) }
        if (log != null) {
            // The log keeps every die: counted dice plain, dropped dice in brackets.
            val detail = steps.joinToString(" | ") { s ->
                s.labelText + " " + s.dice.indices.joinToString(" ") { i -> if (s.kept.getOrElse(i) { true }) "${s.dice[i]}" else "(${s.dice[i]})" } +
                    (if (s.netDice != 0) " ${if (s.netDice > 0) "+" else ""}${s.netDice}D" else "") +
                    (if (s.flatMod != 0) " ${if (s.flatMod > 0) "+" else ""}${s.flatMod}" else "") + " = ${s.total} ${s.verdictText}"
            }
            note("  \uD83C\uDFB2 ${RollText.title(title)}: $detail -> ${RollText.word(outcome)}")
        }
        if (success) playTested(failed)
    }
    /** APP-73: the picture of an ACTION or spell whose Success Roll is still to come: sent once the dice are rolled, before what they cause. */
    internal var testedMotion: Motion? = null
    internal fun playTested(failed: Boolean = false) { testedMotion?.let { testedMotion = null; emitMotion(if (failed && it is Motion.Special) it.copy(failed = true) else it) } }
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
        return DiceStep(if (bloodbath) "BLOODBATH" else "INJURY", rolled.dice, rolled.kept, net, mod, total, v, t, injury = true)
    }

    fun name(m: ModelState) = "${Names.model(m.def)}#${m.id}(${if (m.side == NEUTRAL) 'N' else 'A' + m.side})"
    internal fun note(s: String) { log?.add(s) }
}

/**
 * The Ranged Attack of the Hellfire Spit ACTION (Iron Curule of Wrath, compendium p.36): an ability of a Pit Locust, not an item in any armoury.
 * Its profile (Range 4", ASSAULT, FIRE, FLAMETHROWER) lives in the engine and is not in the weapon list.
 */
/**
 * SIM-2: a Martyrdom Device's detonation (Trench Pilgrims, Ecclesiastic Prisoner): every other model within 3" in the Prisoner's Line of Sight "is hit by
 * a Ranged Attack with the SHRAPNEL Keyword", with +1 INJURY DICE within 1" (+2 with a Minenhelm). Index = the extra INJURY DICE (0, 1, 2).
 */
/** Piston Legs, Grind to Dust ACTION (Saint Methodius, Trench Pilgrims p.17): "The attack does not use a Melee Weapon": a plain Melee Attack. */
internal val GRIND_TO_DUST = WeaponDef(id = "grind-to-dust", name = "Grind to Dust", kind = WeaponKind.MELEE, hands = 0, tags = listOf("INNATE"))
/** Gas Censer, Cloud of Gas (Saint Methodius, p.16): no Success Roll, every other model within 6" is hit. */
internal fun censerCloud(w: WeaponDef) = w.copy(effects = w.effects + Effect(Stat.AUTO_HIT))
internal val MARTYRDOM_BLAST: List<WeaponDef> = (0..2).map { n ->
    WeaponDef(id = "martyrdom-blast-$n", name = "Martyrdom Device", kind = WeaponKind.RANGED, range = 3, hands = 0, tags = listOf("SHRAPNEL", "INNATE"),
        effects = listOf(Effect(Stat.AUTO_HIT)) + (if (n > 0) listOf(Effect(Stat.INJ_DICE, n)) else emptyList()))
}

/** Bolgias Gut, Burst ACTION (Grail Thrall, Black Grail p.13): -1 INJURY DICE, GAS and INFECTION MARKERS on every other model within 3" in sight. */
internal val GUT_BURST = WeaponDef(id = "bolgias-gut-burst", name = "Bolgias Gut", kind = WeaponKind.RANGED, range = 3, hands = 0,
    tags = listOf("GAS", "INFECTION MARKERS", "INNATE"), effects = listOf(Effect(Stat.AUTO_HIT), Effect(Stat.INJ_DICE, -1)))

/** Divine Judgement (Witchburner, Mercenaries p.10): a Ranged Attack of 18" with FIRE, IGNORE COVER and IGNORE LONG RANGE that needs no Line of Sight. */
internal val DIVINE_JUDGEMENT = WeaponDef(
    id = "divine-judgement", name = "Divine Judgement", kind = WeaponKind.RANGED, range = 18, hands = 0,
    tags = listOf("FIRE", "INNATE"), effects = listOf(Effect(Stat.IGNORE_COVER), Effect(Stat.IGNORE_LONG_RANGE)),
)

/** The Fallen Warbands (Rulebook: the heretic factions), for Found Guilty. */
internal val FALLEN = setOf("Court", "Heretic Legions", "Heretic Naval Raiders", "Black Grail")

internal val HELLFIRE_SPIT = WeaponDef(
    id = "hellfire-spit", name = "Hellfire Spit", kind = WeaponKind.RANGED, range = 4, hands = 0,
    tags = listOf("ASSAULT", "FIRE", "FLAMETHROWER", "INNATE"), effects = listOf(Effect(Stat.AUTO_HIT)),
)

/** The Ranged Attack a Burning Inferno spell makes (Court p.11). Burning Inferno itself is an innate Goetic Spell, cast with a Cast Spell ACTION: this profile is never a weapon the model carries or shoots. */
const val INFERNO_ATTACK = "burning-inferno-attack"

/** The items with the Talisman rule: once a game a failed Risky Success Roll does not end the Activation (Rulebook p.39, p.41). */
val TALISMANS = listOf("blessed-icon", "unholy-trinket")
