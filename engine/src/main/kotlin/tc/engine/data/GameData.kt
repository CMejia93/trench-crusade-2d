package tc.engine.data

import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import tc.engine.platform.concurrentMap
import tc.engine.platform.resourceText
import tc.engine.platform.computeIfAbsent

class DataError(val problems: List<String>) : Exception("Invalid game data:\n" + problems.joinToString("\n") { " - $it" })

/** SIM-25: the weapon id of a shot with a gun battery: this and its place in `GameState.batteries`. */
const val BATTERY_SHOT = "gun-battery-"
/** SCENARIOS-25: the weapon id of a shot with the Gun Battery on the train of V (Rulebook p.84). */
const val TRAIN_GUN = "gun-battery-train"

/** All pilot content, loaded from JSON and validated. Rules edits are data edits. */
class GameData private constructor(
    val rulesVersion: String,
    val models: Map<String, ModelDef>,
    val weapons: Map<String, WeaponDef>,
    val rules: Map<String, RuleDef>,
    /** RULES-34: models that no warband list has and a piece of Battlekit brings (the Trench Companion), or a scenario (the Dragon). [model] finds them; [models] does not list them. */
    private val kept: Map<String, ModelDef> = emptyMap(),
) {
    private val variants = concurrentMap<String, ModelDef>()

    /**
     * A model id, optionally with extra gear: "janissary+musical-instrument" is a Janissary carrying a Musical
     * Instrument (its cost includes the gear; `def.id` stays the base id).
     */
    fun model(id: String): ModelDef {
        models[id]?.let { return it }
        if (id == DRAGON) kept[id]?.let { return it }
        require('+' in id) { "unknown model '$id'" }
        return variants.computeIfAbsent(id) {
            // RULES-1: "id@SRC" is a piece borrowed from another armoury (SRC: NA, TP, SULTANATE, HL...), priced as that armoury sells it
            val sources = it.split('+').drop(1).filter { t -> '@' in t && !t.startsWith("~") && !t.startsWith("dup:") }
                .associate { t -> t.substringBefore('@') to t.substringAfter('@') }
            val parts = it.split('+').mapIndexed { i, t -> if (i > 0 && '@' in t && !t.startsWith("~") && !t.startsWith("dup:")) t.substringBefore('@') else t }.mapNotNull { t -> if (t.startsWith(GOLEM)) null else if (t in LEGACY) LEGACY[t] else t }
            val base = (models[parts[0]] ?: kept[parts[0]] ?: error("unknown model '${parts[0]}'")).let { m -> it.split('+').firstOrNull { t -> t.startsWith(GOLEM) }?.let { t -> golem(m, t.removePrefix(GOLEM)) } ?: m }
            if (parts[0] in kept) return@computeIfAbsent keptModel(it, base, parts.drop(1))
            // an Anchorite Ranged Weapon replaces the Shrine's Catherine Wheel (War Pilgrimage of Saint Methodius, Trench Pilgrims p.16)
            val replaced = if (parts.drop(1).any { g -> weapons[g]?.tags?.contains("ANCHORITE-RANGED") == true }) setOf("catherine-wheel") else emptySet()
            val removed = parts.drop(1).filter { g -> g.startsWith("~") }.map { g -> g.removePrefix("~") }.toSet() + replaced
            val newWeapons = parts.drop(1).filter { g -> weapons.containsKey(g) }.distinct().filter { g -> g !in base.weapons }
            // "dup:sword-axe" is a second copy of a 1-Handed weapon the model already carries.
            val dups = parts.drop(1).filter { g -> g.startsWith("dup:") }.map { g -> g.removePrefix("dup:") }.filter { g -> weapons.containsKey(g) }
            val extra = parts.drop(1).filter { g -> !g.startsWith("~") && !g.startsWith("dup:") && !weapons.containsKey(g) }.map { g -> rule(g) }
            // Goetic Powers and Sin auras (tag POWER) become abilities; everything else is Battlekit.
            val powers = extra.filter { r -> "POWER" in r.tags }
            val dropped = powers.flatMap { r -> r.tags.filter { t -> t.startsWith("DROP:") }.map { t -> t.removePrefix("DROP:") } }.toSet()
            val kw = extra.flatMap { r -> r.tags.filter { t -> t.startsWith("KEYWORD:") }.map { t -> t.removePrefix("KEYWORD:") } }
            val allWeapons = (base.weapons + newWeapons).filter { w -> w !in removed }
            // Ammunition added in the builder is bound to the first ranged weapon it may be used on (the one declared at deployment).
            val newAmmo = extra.filter { r -> "AMMUNITION" in r.tags && r.id !in base.ammoOn }
            val bound = newAmmo.mapNotNull { r -> allWeapons.firstOrNull { w -> weapons[w]?.kind == WeaponKind.RANGED && "GRENADE" !in weapons[w]!!.tags && (r.onlyWeapons.isEmpty() || w in r.onlyWeapons) }?.let { w -> r.id to w } }.toMap()
            fun setTag(prefix: String) = extra.flatMap { r -> r.tags.filter { t -> t.startsWith(prefix) } }.mapNotNull { t -> t.removePrefix(prefix).toIntOrNull() }
            // a granted rule can take a Keyword away (UNKEYWORD:ELITE, the Blessed Flock's Communicants, Procession p.44)
            val keywords = (base.keywords + kw) - extra.flatMap { r -> r.tags.filter { t -> t.startsWith("UNKEYWORD:") }.map { t -> t.removePrefix("UNKEYWORD:") } }.toSet()
            base.copy(
                key = it,
                kitSource = sources,
                // Warband-variant formulas and the like that replace a characteristic (SET-MELEE:1, SET-MM:50, ...).
                ranged = setTag("SET-RANGED:").lastOrNull() ?: base.ranged ?: if (allWeapons.contains("tormentor-chain")) 0 else null,
                melee = setTag("SET-MELEE:").lastOrNull() ?: base.melee,
                move = setTag("SET-MOVE:").lastOrNull() ?: base.move,
                armour = setTag("SET-ARMOUR:").lastOrNull() ?: base.armour,
                ammoOn = (base.ammoOn + bound).filter { (g, w) -> (base.gear + extra.map { r -> r.id }).filter { x -> x !in removed }.contains(g) && allWeapons.contains(w) },
                // A Takwin Homunculus with Human Hands cannot use Pummelling Blows if it is armed with any Melee Weapon (House of Wisdom, Alchemical Formulas).
                weapons = (base.weapons + newWeapons).filter { w -> w !in removed && !(base.id == "takwin-homunculus" && w == "pummelling-blows" && newWeapons.any { n -> weapons[n]?.kind == WeaponKind.MELEE }) } + dups,
                gear = (base.gear + extra.filter { r -> "POWER" !in r.tags }.map { r -> r.id }).filter { g -> g !in removed },
                abilities = (base.abilities - dropped) + powers.map { r -> r.id },
                keywords = keywords,
                joined = "MERCENARY" in base.keywords && "MERCENARY" !in keywords,
                // RULES-14: an upgrade that makes the model bigger sets its height (never lower: Machine Armour on Mechanized Heavy Infantry), Wings add to it
                heightMm = (setTag("SET-HEIGHT-MM:").maxOrNull()?.let { h -> maxOf(base.heightMm, h) } ?: base.heightMm).let { h -> if (h > 0) h + setTag("ADD-HEIGHT-MM:").sum() else h },
                baseMm = setTag("SET-MM:").maxOrNull()?.let { m -> maxOf(base.baseMm, m) } ?: if ((base.gear + extra.filter { r -> "POWER" !in r.tags }.map { r -> r.id }).filter { g -> g !in removed }.any { g -> rules[g]?.tags?.contains("BULKY") == true }) maxOf(base.baseMm, 40) else base.baseMm,
            )
        }
    }
    /**
     * RULES-34: a Trench Companion (Rulebook p.74) by its key: `of:<its owner's entry>` gives it the faction and its Keyword, the other tokens are what was bought
     * for it ([tc.engine.sim.withCompanion] writes the key).
     */
    private fun keptModel(key: String, base: ModelDef, tokens: List<String>): ModelDef {
        val owner = tokens.firstOrNull { it.startsWith("of:") }?.let { model(it.removePrefix("of:")) }
        val hellbeast = tokens.firstOrNull { it.startsWith("companion-hellbeast") }
        val kit = when { "companion-martyrdom" in tokens -> listOf("martyrdom-device"); "companion-mercy" in tokens -> listOf("medi-kit"); else -> emptyList() }
        return base.copy(
            key = key, faction = owner?.faction ?: base.faction,
            keywords = base.keywords + owner?.keywords.orEmpty().filter { it in FACTION_KEYWORDS } + (if (hellbeast != null) listOf("NEGATE FIRE") else emptyList()) + (if ("companion-fireteam" in tokens) listOf("FIRETEAM") else emptyList()),
            weapons = if (hellbeast == null) base.weapons else listOf(if (hellbeast.endsWith("-gas")) "hellbeast-gas" else "hellbeast-fire"),
            gear = tokens.filter { it in rules } + kit,
        )
    }

    /**
     * Model-key tokens of earlier versions, read as today's: the Pit Locust's stingers were a weapon until 2026-12-10 ("poison-stingers",
     * and "fire-stingers" in the Iron Curule of Wrath); they are now the Insectile Stingers ability (Court compendium pp.14 and 36). Null drops the token.
     */
    private val LEGACY: Map<String, String?> = mapOf(
        "poison-stingers" to null, "~poison-stingers" to null, "~fire-stingers" to null, "fire-stingers" to "insectile-stingers-fire",
        // Burning Inferno is the Sorcerer's innate spell (Court p.11), never a bought token: an old key that added it (and so made it a weapon) drops it.
        "burning-inferno" to null, "~burning-inferno" to null,
        // LEADER for a Sorcerer is the Auxilia Sorcerer ability (Court p.11), not Court Battlekit: the old "leader-upgrade" item becomes it
        "leader-upgrade" to "auxilia-sorcerer",
    )

    fun weapon(id: String) = weapons[id] ?: batteryShot(id) ?: error("unknown weapon '$id'")
    private val batteryShots = concurrentMap<String, WeaponDef>()
    /** SIM-25: the Grand Cannon of a gun battery on the table: the cannon's own profile (Sultanate p.21) under an id that says which battery fires. The Gun Battery of V has the same one (Rulebook p.84). */
    private fun batteryShot(id: String): WeaponDef? = if (!id.startsWith(BATTERY_SHOT)) null else weapons["grand-cannon"]?.let { w -> batteryShots.getOrPut(id) { if (id == TRAIN_GUN) w.copy(id = id, name = "Gun Battery", cost = 0) else w.copy(id = id) } }
    fun rule(id: String) = rules[id] ?: error("unknown rule '$id'")

    /**
     * Enhanced Accuracy (Sniper Scope, Rulebook p.74): the Ranged Weapon with "Rifle" in its name that has the scope; of two, the dearer one (the Builder does not
     * ask). Null: no scope, or no rifle.
     */
    fun scopedRifle(m: ModelDef): WeaponDef? =
        if ("sniper-scope" !in m.gear) null else weaponsOf(m).filter { it.kind == WeaponKind.RANGED && "Rifle" in it.name }.maxByOrNull { it.cost }
    fun gearOf(m: ModelDef): List<RuleDef> = (m.gearKit?.takeIf { it.data === this } ?: ModelDef.Kit(this, m.gear.map { rule(it) }).also { m.gearKit = it }).items
    /**
     * A model counts as a LEADER for the Keyword's effect (Rulebook p.26: +1 DICE to Morale Checks) by its own Keywords or by Equipment with the Keyword
     * (the Troop Flag p.41, the Banner of Desert Wind, the Standard of Mammon). One test for the simulator and the Builder (BUILDER-18). "LEADER only" kit
     * still reads the model's own Keywords.
     */
    fun isLeader(m: ModelDef) = "LEADER" in m.keywords || gearOf(m).any { "LEADER" in it.tags }
    fun abilitiesOf(m: ModelDef) = m.abilities.map { rule(it) }
    /** The model's weapons; Masters of the Grenade (Prussia) adds 4" to the range of every Grenade. */
    fun weaponsOf(m: ModelDef): List<WeaponDef> = (m.weaponKit?.takeIf { it.data === this } ?: ModelDef.Kit(this, allWeapons(m)).also { m.weaponKit = it }).items
    /** The weapon [id] as [m] carries it (its Range and Keywords with the model's Skills), or as printed when it is not one of its own. */
    fun weaponOf(m: ModelDef, id: String): WeaponDef = weaponsOf(m).firstOrNull { it.id == id } ?: weapon(id)
    /** What a model's campaign Skills change on its weapons (Rulebook pp.56-57): Champion, Point Blank, Gunslinger, Hip Shot, Far Shot. */
    private fun skilled(m: ModelDef, w: WeaponDef): WeaponDef {
        if (m.abilities.none { it in WEAPON_SKILLS }) return w
        val tags = ArrayList(w.tags); var range = w.range
        if (w.kind == WeaponKind.MELEE) {
            if ("champion" in m.abilities && w.id != "trample" && tags.none { it.startsWith("CLEAVE") }) tags += listOf("CLEAVE 2", CHAMPION_CLEAVE)
        } else {
            if ("point-blank" in m.abilities && "PISTOL" !in tags && tags.none { it.startsWith("BLAST") }) tags += "PISTOL"
            if ("gunslinger" in m.abilities && "PISTOL" in tags) tags += listOf("ASSAULT", "IGNORE OFF-HAND").filter { it !in tags }
            if ("hip-shot" in m.abilities && "ASSAULT" !in tags) tags += "ASSAULT"
            if ("far-shot" in m.abilities && range != null && ("PISTOL" in tags || listOf("Rifle", "Jezzail", "Arquebus").any { it in w.name })) range += 6
        }
        return if (tags.size == w.tags.size && range == w.range) w else w.copy(tags = tags, range = range)
    }
    private fun allWeapons(m: ModelDef): List<WeaponDef> {
        val own = m.weapons.map { id ->
            val w = weapon(id)
            skilled(m, if ("masters-of-the-grenade" in m.abilities && "GRENADE" in w.tags && w.range != null) w.copy(range = w.range + 4) else w)
        }
        // Dual-purpose Battlekit (a range in inches and "Melee", rulebook p.33): the Melee profile is a second weapon that takes no extra hands (tag DUAL:<id>).
        val companions = own.mapNotNull { w -> w.tags.firstOrNull { it.startsWith("DUAL:") }?.removePrefix("DUAL:") }.filter { c -> m.weapons.none { it == c } }.distinct().mapNotNull { weapons[it] }.map { skilled(m, it) }
        // An ability that makes an attack without a Weapon (Insectile Stingers, Court p.14): its profile is tagged ATTACK:<weapon id> on the ability.
        // RULES-37: Beelzebub's Embrace (Rulebook p.68) is Battlekit that does the same.
        val abilityAttacks = (m.abilities + m.gear).mapNotNull { a -> rules[a]?.tags?.firstOrNull { it.startsWith("ATTACK:") }?.removePrefix("ATTACK:") }.distinct().mapNotNull { weapons[it] }
        return own + companions + abilityAttacks
    }

    /**
     * Ducats a weapon, Battlekit item or ability costs a model of `faction`: its armoury price, or the faction's own (`costBy`/`gloryBy`: a Trench Pilgrims
     * Machine Gun costs 2 Glory, not 40 ducats; their Martyrdom Pills 20 ducats, not 1 Glory; Trench Pilgrims p.6).
     */
    fun itemCost(faction: String, id: String, source: String? = null): Int {
        if (source != null) return itemCost(ARMOURY_FACTION[source] ?: faction, id)
        weapons[id]?.let { w -> return if (faction in w.costBy || faction in w.gloryBy) w.costBy[faction] ?: 0 else w.cost }
        val r = rules[id] ?: return 0
        return if (faction in r.costBy || faction in r.gloryBy) r.costBy[faction] ?: 0 else r.cost
    }
    /** Glory Points (☼) the item costs a model of `faction` (see [itemCost]). */
    fun itemGlory(faction: String, id: String, source: String? = null): Int {
        if (source != null) return itemGlory(ARMOURY_FACTION[source] ?: faction, id)
        weapons[id]?.let { w -> return if (faction in w.costBy || faction in w.gloryBy) w.gloryBy[faction] ?: 0 else w.glory }
        val r = rules[id] ?: return 0
        return if (faction in r.costBy || faction in r.gloryBy) r.gloryBy[faction] ?: 0 else r.glory
    }

    /** Base cost plus every weapon, gear item and ability. */
    fun totalCost(m: ModelDef): Int =
        // a Mercenary whose kit is all INNATE (not the Scripture Guardian, which buys melee weapons) pays only its Glory price: its kit has no ducat cost
        // (and a Goetic Power it buys: Greed's first Warlock, Court p.21; Gluttony's Sin Eater, p.33)
        if (m.innateKit && m.fixed.isEmpty()) m.baseCost + abilitiesOf(m).filter { it.id !in models[m.id]?.abilities.orEmpty() }.sumOf { itemCost(m.faction, it.id) } else
        // a Mercenary's fixed kit is INNATE and inside its Glory price (Mercenaries p.5): the Scripture Guardian's Armour and Helmet cost no ducats
        m.innateKit.let { merc ->
            m.baseCost + weaponsOf(m).filter { !merc || it.id !in m.fixed }.sumOf { itemCost(m.faction, it.id, m.kitSource[it.id]) } + gearOf(m).filter { !merc || it.id !in m.fixed }.sumOf { itemCost(m.faction, it.id, m.kitSource[it.id]) } +
                abilitiesOf(m).sumOf { itemCost(m.faction, it.id) }
        }

    /** Glory Points (the book's ☼) a model costs: its own price plus its weapons, gear and abilities. */
    fun gloryCost(m: ModelDef): Int =
        m.glory + weaponsOf(m).sumOf { itemGlory(m.faction, it.id, m.kitSource[it.id]) } + gearOf(m).sumOf { itemGlory(m.faction, it.id, m.kitSource[it.id]) } + abilitiesOf(m).sumOf { itemGlory(m.faction, it.id) }

    /** The Golem of the Book of Golems (campaign, Rulebook p.61): a Takwin Homunculus of the faction [tag] stands for, with its Keyword, GOLEM and UNPROMOTABLE. */
    private fun golem(m: ModelDef, tag: String): ModelDef = m.copy(faction = ARMOURY_FACTION.getValue(tag),
        keywords = m.keywords - "SULTANATE" + when (tag) { "NA" -> "NEW ANTIOCH"; "TP", "PROCESSION" -> "PILGRIM"; "HL", "NAVAL" -> "HERETIC"; "GRAIL" -> "BLACK GRAIL"; "COURT" -> "THE COURT"; else -> "SULTANATE" } + "GOLEM" + "UNPROMOTABLE")

    companion object {
        /** The model-key token of a campaign's Golem: `golem:NA`. */
        const val GOLEM = "golem:"
        private val FACTION_KEYWORDS = setOf("NEW ANTIOCH", "PILGRIM", "SULTANATE", "HERETIC", "BLACK GRAIL", "THE COURT")
        /** RULES-34: the entry of a Trench Companion, a model a piece of Battlekit brings (Rulebook p.74). */
        const val COMPANION = "companion-beast"
        /** SCENARIOS-26: the neutral model of VI (Rulebook p.87). */
        const val DRAGON = "dragon"

        /** RULES-1: the faction whose prices an armoury tag stands for, for a piece borrowed from it (`id@SRC` in a model key). */
        val ARMOURY_FACTION = mapOf("NA" to "New Antioch", "TP" to "Trench Pilgrims", "SULTANATE" to "Sultanate", "HL" to "Heretic Legions",
            "PROCESSION" to "Procession", "NAVAL" to "Heretic Naval Raiders", "GRAIL" to "Black Grail", "COURT" to "Court")
        /** The armoury's name as the books print it ("the Trench Pilgrims Armoury"). */
        val ARMOURY_NAME = mapOf("NA" to "New Antioch", "TP" to "Trench Pilgrims", "SULTANATE" to "Iron Sultanate", "HL" to "Heretic Legions",
            "PROCESSION" to "Procession", "NAVAL" to "Heretic Naval Raiders", "GRAIL" to "Black Grail", "COURT" to "Court")

        private val json = Json { ignoreUnknownKeys = false }

        fun fromJson(modelsJson: String, weaponsJson: String, rulesJson: String): GameData {
            val models = json.decodeFromString(DataFile.serializer(ModelDef.serializer()), modelsJson)
            val weapons = json.decodeFromString(DataFile.serializer(WeaponDef.serializer()), weaponsJson)
            val rules = json.decodeFromString(DataFile.serializer(RuleDef.serializer()), rulesJson)

            val problems = mutableListOf<String>()
            val versions = setOf(models.rulesVersion, weapons.rulesVersion, rules.rulesVersion)
            if (versions.size != 1) problems += "data files disagree on rulesVersion: $versions"

            fun <T> unique(kind: String, items: List<T>, id: (T) -> String): Map<String, T> {
                val dup = items.groupBy(id).filter { it.value.size > 1 }.keys
                dup.forEach { problems += "duplicate $kind id '$it'" }
                return items.associateBy(id)
            }

            val wMap = unique("weapon", weapons.items) { it.id }
            val rMap = unique("rule", rules.items) { it.id }
            val mMap = unique("model", models.items) { it.id }

            for (m in models.items) {
                m.weapons.filter { it !in wMap }.forEach { problems += "model '${m.id}' references unknown weapon '$it'" }
                (m.gear + m.abilities).filter { it !in rMap }.forEach { problems += "model '${m.id}' references unknown rule '$it'" }
                for (w in m.weapons.mapNotNull { wMap[it] }) {
                    if (w.kind == WeaponKind.RANGED && m.ranged == null) problems += "model '${m.id}' has ranged weapon '${w.id}' but no Ranged stat"
                    if (w.kind == WeaponKind.MELEE && m.melee == null) problems += "model '${m.id}' has melee weapon '${w.id}' but no Melee stat"
                }
            }
            for (m in models.items) {
                val ammo = m.gear.mapNotNull { rMap[it] }.filter { "AMMUNITION" in it.tags }
                for (a in ammo) {
                    val w = m.ammoOn[a.id]
                    when {
                        w == null -> problems += "model '${m.id}' has ammunition '${a.id}' but no ammoOn binding"
                        w !in m.weapons -> problems += "model '${m.id}' binds '${a.id}' to '$w', which it does not carry"
                        wMap[w]?.kind != WeaponKind.RANGED -> problems += "model '${m.id}' binds '${a.id}' to non-ranged weapon '$w'"
                        a.onlyWeapons.isNotEmpty() && w !in a.onlyWeapons -> problems += "ammunition '${a.id}' cannot be used on '$w'"
                    }
                }
                val two = m.ammoOn.entries.groupBy { it.value }.filter { it.value.size > 1 }.keys
                two.forEach { problems += "model '${m.id}' has more than one ammunition on weapon '$it'" }
                m.ammoOn.keys.filter { it !in m.gear }.forEach { problems += "model '${m.id}' ammoOn references gear '$it' it does not have" }
            }
            if (problems.isNotEmpty()) throw DataError(problems)
            // BUILD-19: recorded only after the checks above, which read every entry; off (the plain maps) outside the test map
            return GameData(models.rulesVersion, DataReads.recording("models.json", mMap), DataReads.recording("weapons.json", wMap), DataReads.recording("rules.json", rMap), unique("model", models.kept) { it.id })
        }

        /** Loads the bundled pilot data for a rules version, e.g. "v1.1". */
        fun loadBundled(version: String = "v1.1"): GameData {
            fun res(name: String) = resourceText("/data/$version/$name") ?: error("missing resource /data/$version/$name")
            return fromJson(res("models.json"), res("weapons.json"), res("rules.json"))
        }
    }
}

/** The Skills that change a model's weapons ([GameData.weaponsOf]). */
private val WEAPON_SKILLS = setOf("champion", "point-blank", "gunslinger", "hip-shot", "far-shot")
/** On a Melee Weapon that has CLEAVE 2 from Champion (Rulebook p.56): its second attack has -1 DICE. */
const val CHAMPION_CLEAVE = "CHAMPION"
