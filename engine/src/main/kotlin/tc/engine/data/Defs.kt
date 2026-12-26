package tc.engine.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** What an effect changes. Numeric stats add `amount`; flag stats are "on" when any effect with them applies. */
@Serializable
enum class Stat {
    HIT_DICE,        // net +/- DICE on the to-hit Success Roll
    INJ_DICE,        // net +/- INJURY DICE
    INJ_MOD,         // flat +/- INJURY MODIFIER (armour is separate, see ARMOUR)
    CRIT_BONUS,      // extra INJURY DICE on a critical hit (CRITICAL keyword = +1)
    ARMOUR,          // points of armour protection (becomes a negative injury modifier)
    AUTO_HIT, IGNORE_ARMOUR, ARMOUR_PIERCING, IGNORE_COVER, IGNORE_LONG_RANGE,
    /** IGNORE ELEVATED POSITION: no +1 DICE for standing 3" or more above the target (Infernal Bomb, Gas Bombs). */
    IGNORE_ELEVATED,
    SHOTGUN, FEAR, NEGATE_FEAR, TOUGH,
    /** Armour (counted like ARMOUR) that IGNORE ARMOUR and ARMOUR PIERCING do not reduce (IMPERVIOUS Battlekit). */
    IMPERVIOUS_ARMOUR,
    /** Ophidian Rifle: Cover and Long Range add +1 DICE instead of -1. */
    UNNATURAL_INVERSION,
    /** DEADLY: injury roll is 3D6. */
    DEADLY,
    /** Torture Instrument, Agonising Injuries: the Injury Roll is 1D6 (2D6 for a Bloodbath) and the Blood Markers it causes are doubled. */
    AGONISING,
}

/** Whose attack the effect belongs to: when its owner attacks, when its owner is the target, or both. */
@Serializable
enum class Scope { ATTACKING, DEFENDING, ALWAYS }

/** Situations an effect can be limited to. All listed conditions must hold. */
@Serializable
enum class Cond {
    RANGED, MELEE, LONG_RANGE, SHORT_RANGE,
    TARGET_IN_COVER, TARGET_DOWN, ATTACKER_DOWN, CHARGED, TARGET_TOUGH,
    /** The target has not yet been Activated this Turn (Headtaker ambush). */
    TARGET_NOT_ACTIVATED,
    /** The target is not DEMONIC or BLACK GRAIL (Finish the Fallen). */
    TARGET_LIVING,
    /** The target is DEMONIC or BLACK GRAIL (Spirit of Vengeance, Rulebook p.70). */
    TARGET_UNHOLY,
    /** The weapon is neither HEAVY nor a Grenade (Short-Range Marksmanship). */
    LIGHT_WEAPON,
}

/** The one generic building block: "if conditions hold, change this stat by this much". */
@Serializable
data class Effect(
    val stat: Stat,
    val amount: Int = 1,
    val scope: Scope = Scope.ATTACKING,
    @SerialName("when") val conditions: List<Cond> = emptyList(),
)

enum class WeaponKind { RANGED, MELEE }

@Serializable
data class WeaponDef(
    val id: String,
    val name: String,
    val kind: WeaponKind,
    val range: Int? = null,
    val cost: Int = 0,
    /** Warband limit for this weapon ("Limit: 2" in the armoury); null means unlimited. */
    val limit: Int? = null,
    /** Per-faction warband limits that differ from `limit` (which is the Court's). */
    val limitBy: Map<String, Int> = emptyMap(),
    /** Hands needed: 2 or 1; 0 for grenades, natural weapons and attachments. */
    val hands: Int = 2,
    /** Price in Glory Points (the book's ☼) instead of ducats. */
    val glory: Int = 0,
    /** A faction's own price, in ducats, replacing [cost] and [glory] for that faction's models (with [gloryBy]): the Trench Pilgrims' Martyrdom Pills. */
    val costBy: Map<String, Int> = emptyMap(),
    /** A faction's own price in Glory Points, replacing [cost] and [glory] (with [costBy]): the Trench Pilgrims' Machine Gun costs 2 ☼. */
    val gloryBy: Map<String, Int> = emptyMap(),
    val tags: List<String> = emptyList(),
    val effects: List<Effect> = emptyList(),
)

/** Gear (armour, ammunition, cloaks) and abilities share one shape. */
@Serializable
data class RuleDef(
    val id: String,
    val name: String,
    val cost: Int = 0,
    val tags: List<String> = emptyList(),
    val effects: List<Effect> = emptyList(),
    /** If set, this gear may only be attached to these weapon ids (e.g. ammunition). */
    val onlyWeapons: List<String> = emptyList(),
    /** Price in Glory Points (☼). */
    val glory: Int = 0,
    /** A faction's own price (ducats and Glory), as on [WeaponDef.costBy]. */
    val costBy: Map<String, Int> = emptyMap(),
    val gloryBy: Map<String, Int> = emptyMap(),
)

@Serializable
data class ModelDef(
    val id: String,
    val name: String,
    val faction: String,
    val role: String,
    val baseMm: Int,
    val move: Int,
    /** +/- DICE for the Ranged stat; null means the model has no Ranged stat. */
    val ranged: Int? = null,
    val melee: Int? = null,
    val baseCost: Int,
    /** Price in Glory Points (☼) instead of ducats: Mercenaries. */
    val glory: Int = 0,
    /** The id that resolves to exactly this definition (a variant such as "praetor+blind-rage"); `id` stays the base id. */
    val key: String = id,
    /** Warband limit for this entry (the "0-1" / "0-3" in a warband list); null means unlimited. */
    val max: Int? = null,
    /** How many extra Goetic Powers this entry may take (Praetor 2, or 1 in a Wrath warband; Sorcerer 3; Hell Knight 1 besides Blood Magic). */
    val powerSlots: Int = 0,
    /** Battlekit this entry always has (its cost is in the base cost) and cannot drop. */
    val fixed: List<String> = emptyList(),
    val armour: Int = 0,
    val weapons: List<String> = emptyList(),
    val gear: List<String> = emptyList(),
    /** Ammunition binds to exactly one ranged weapon chosen at deployment: gear id -> weapon id. */
    val ammoOn: Map<String, String> = emptyMap(),
    val abilities: List<String> = emptyList(),
    val keywords: List<String> = emptyList(),
    /** RULES-1: kit borrowed from another armoury -> that armoury's tag (from `id@SRC` tokens in the key); priced as that armoury sells it. */
    val kitSource: Map<String, String> = emptyMap(),
    /** Rules the model has that the engine does not model yet (shown in the UI as "not applied"). */
    val unmodeled: List<String> = emptyList(),
    /**
     * RULES-14: the miniature's height in mm (feet on the base to the top of the head), from `docs/model-heights-v1.1.md` (Christian's reference,
     * written into the data by `tools/model_heights.py`); 0 when unknown, and then [tc.engine.sim.Geometry.bodyHeight] falls back to the base.
     * Upgrades change it with `SET-HEIGHT-MM:` and `ADD-HEIGHT-MM:` (Machine Armour, Takwin formulas; [GameData.model]).
     */
    val heightMm: Int = 0,
    /** RULES-26: a hired model a warband rule took into its ranks: not a MERCENARY any more, its Battlekit still INNATE (Court p.21, p.33). Set by [GameData.model]. */
    val joined: Boolean = false,
) {
    /** The kit is INNATE: paid for in the hire price, and it cannot be changed (Mercenaries p.5). */
    val innateKit: Boolean get() = "MERCENARY" in keywords || joined
    /** APP-177: what [GameData.weaponsOf] and [GameData.gearOf] found for this definition, and in which data. */
    internal class Kit<T>(val data: GameData, val items: List<T>)
    @kotlinx.serialization.Transient internal var weaponKit: Kit<WeaponDef>? = null
    @kotlinx.serialization.Transient internal var gearKit: Kit<RuleDef>? = null
}

@Serializable
data class DataFile<T>(val rulesVersion: String, val items: List<T>, /** RULES-34, models only: entries no warband list has; a piece of Battlekit brings them. */ val kept: List<T> = emptyList())
