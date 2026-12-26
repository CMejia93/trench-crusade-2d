package tc.engine.roster

import tc.engine.i18n.Tr
import tc.engine.i18n.Names
import tc.engine.i18n.NameKind
import tc.engine.data.*
import tc.engine.platform.identityMap
import tc.engine.platform.HashMap
import tc.engine.platform.merge

/** A capacity rule the kit of [model] breaks; [slot] when it is about wearing two of one thing. */
data class KitProblem(val model: String, val what: String, val slot: Slot? = null) {
    enum class Slot { ARMOUR, HEADGEAR }
    val text get() = "$model: $what"
}

/** Battlekit capacity (Digital Rulebook, "Battlekit Limits"): hands, shields, HELD items, armour, grenades, headgear, warband limits. */
object Loadout {
    private fun tags(data: GameData, id: String) = data.weapons[id]?.tags ?: data.rules[id]?.tags ?: emptyList()
    private fun name(data: GameData, id: String) = data.weapons[id]?.name ?: data.rules[id]?.name ?: id

    /**
     * Hands each weapon of `ws` takes on this model, in the order given. STRONG (Rulebook p.27) lets a model carry ONE 2-Handed Melee Weapon as if it were
     * 1-Handed, and not a CUMBERSOME one (p.25); in a Silk Bed of Sloth Warband (its models hold Taedium Operandi) every piece of Battlekit with the HEAVY
     * Keyword is also CUMBERSOME (compendium p.41). Reiver Legacy (Kingdom of Alba Shock Troopers, New Antioch p.18) does the same for one 2-Handed Melee
     * Weapon, CUMBERSOME or not.
     */
    private fun handsOf(d: ModelDef, ws: List<WeaponDef>): List<Int> {
        var strong = "STRONG" in d.keywords
        var reiver = "reiver-legacy" in d.abilities
        return ws.map { w ->
            when {
                w.hands != 2 || w.kind != WeaponKind.MELEE -> w.hands
                strong && "CUMBERSOME" !in w.tags && !("HEAVY" in w.tags && "taedium-operandi" in d.abilities) -> { strong = false; 1 }
                reiver && "INNATE" !in w.tags -> { reiver = false; 1 }
                else -> 2
            }
        }
    }

    /**
     * A Takwin Homunculus with Human Hands and an Additional Arm can have an additional 1-Handed Melee Weapon and an additional 1-Handed Ranged Weapon;
     * a Shield still takes one hand (House of Wisdom, Sultanate p.25).
     */
    fun extraArm(d: ModelDef) = "formula-human-hands" in d.gear && "formula-additional-arm" in d.gear

    /** Reasons this model's kit breaks the capacity rules. Mercenaries (all kit INNATE) and models whose own standard kit already exceeds it are exempt. */
    fun problems(data: GameData, d: ModelDef): List<String> = kitProblems(data, d).map { it.text }
    private fun kitProblems(data: GameData, d: ModelDef): List<KitProblem> {
        if (Rosters.fullyFixed(d)) return emptyList()
        val base = data.models[d.id]
        val own = violations(data, d) + buildList {
            if (!lostArmOk(data, d)) add(KitProblem(d.name, Tr.t("kit.lost_arm")))
            // Muscle Damage (campaign, Rulebook p.54): no HEAVY Battlekit; what is part of the model itself does not count
            if ("injury-muscle-damage" in d.abilities && (d.weapons + d.gear).any { "HEAVY" in tags(data, it) && (base == null || !Rosters.isInnate(data, base, it)) })
                add(KitProblem(d.name, Tr.t("kit.muscle_damage")))
        }
        if (base != null && d.key != d.id) {
            val std = violations(data, base).toSet()
            return own.filter { it !in std }
        }
        return if (base != null && violations(data, base).isNotEmpty() && d.key == d.id) emptyList() else own
    }

    /** The Desecrated Saint has several arms: up to three 1-Handed Melee Weapons, or two 1-Handed and one 2-Handed, and no other Battlekit. */
    private fun multiArmed(data: GameData, d: ModelDef): List<KitProblem> {
        val all = d.weapons.mapNotNull { data.weapons[it] }.filter { "INNATE" !in it.tags && it.hands > 0 }
        // One of the hands used for a 1-Handed Melee Weapon can instead hold a Tormentor Chain (compendium p.15): it takes a weapon place, at most one.
        val chains = all.filter { it.id == "tormentor-chain" }
        val ws = all.filter { it.id != "tormentor-chain" }
        val out = ArrayList<KitProblem>()
        if (chains.size > 1) out += KitProblem(d.name, Tr.t("kit.only_one_hand_can_hold", "weapon" to Names.weaponNamed("Tormentor Chain")))
        // "It cannot have any other Battlekit" (p.15), whatever armoury it comes from: only kit a Sin warband names for the Desecrated Saint is allowed,
        // that is kit whose "X only" list names it (Pride's Troop Flag, Glorious Light and Cloak of the Morningstar, p.17; Lust's Lance of Asmoday, p.27;
        // Envy's Usurper's Saw-Wire, p.29) or that its variant entry gives a hand to (`SAINT-ARM`: Sloth's Desidian Matchlock, p.39).
        // Grenades and Special Battlekit (no hands) are not Melee Weapons either.
        fun forSaint(tags: List<String>) = "SAINT-ARM" in tags || tags.any { it.startsWith("REQ:") && "desecrated-saint" in it.removePrefix("REQ:").split('+') }
        if (ws.size + chains.size > 3 || ws.count { it.hands == 2 } > 1 || ws.count { it.kind == WeaponKind.MELEE } > 3)
            out += KitProblem(d.name, Tr.t("kit.up_to_three_handed_melee"))
        val profiles = data.weapons.values.flatMap { w -> w.tags.filter { it.startsWith("DUAL:") }.map { it.removePrefix("DUAL:") } }.toSet()
        val carried = d.weapons.mapNotNull { data.weapons[it] }.filter { "INNATE" !in it.tags && "ABILITY-ATTACK" !in it.tags && it.id !in profiles }
        if (carried.any { it.kind != WeaponKind.MELEE && !forSaint(it.tags) }) out += KitProblem(d.name, Tr.t("kit.can_only_carry_melee_weapons"))
        if (d.gear.any { !forSaint(data.rules[it]?.tags.orEmpty()) }) out += KitProblem(d.name, Tr.t("kit.cannot_have_any_other_battlekit"))
        return out
    }

    /** Hands a piece of kit takes, by itself. */
    fun handsNeeded(data: GameData, id: String): Int = when {
        "INNATE" in tags(data, id) -> 0
        else -> data.weapons[id]?.hands ?: if (tags(data, id).any { it == "SHIELD" || it == "HELD" }) 1 else 0
    }

    /**
     * Does the main hand of [d], or its [off] hand, hold the weapon [id] (Hand Wound, Rulebook p.54)? Both hold one that needs 2 hands. Of the pieces that need 1,
     * in the order it carries them, the first is in the main hand and the next in the off hand.
     */
    fun held(data: GameData, d: ModelDef, id: String, off: Boolean): Boolean {
        val owner = d.weapons.firstOrNull { w -> tags(data, w).any { it == "DUAL:$id" } } ?: id
        return when (handsNeeded(data, owner)) {
            0 -> false
            1 -> (d.weapons + d.gear).filter { handsNeeded(data, it) == 1 && (it == owner || d.weapons.none { w -> tags(data, w).any { t -> t == "DUAL:$it" } }) }
                .withIndex().any { (i, w) -> w == owner && (i > 0) == off }
            else -> true
        }
    }

    /** Lost Arm (campaign, Rulebook p.54): nothing that needs 2 hands, and one piece that needs 1. What is part of the model itself does not count. */
    fun lostArmOk(data: GameData, d: ModelDef): Boolean {
        if ("injury-lost-arm" !in d.abilities) return true
        val base = data.models[d.id]
        val twins = d.weapons.flatMap { w -> tags(data, w).filter { it.startsWith("DUAL:") }.map { it.removePrefix("DUAL:") } }.toSet()
        val hands = (d.weapons + d.gear).filter { it !in twins && (base == null || !Rosters.isInnate(data, base, it)) }.map { handsNeeded(data, it) }
        return hands.sum() <= 1
    }

    /** Violations of the capacity rules by this exact kit, with no allowance for the standard kit. */
    fun violations(data: GameData, d: ModelDef): List<KitProblem> {
        if (d.id == "desecrated-saint") return multiArmed(data, d)
        val out = ArrayList<KitProblem>()
        val ws = d.weapons.mapNotNull { data.weapons[it] }
        val gear = d.gear.distinct().mapNotNull { data.rules[it] }
        val shields = gear.filter { "SHIELD" in it.tags }
        // alternative profiles of one weapon (the Bow of Lethe's two arrows) take one hand between them
        val held = gear.filter { "HELD" in it.tags } + ws.filter { "HELD" in it.tags }.distinctBy { it.name.substringBefore(" (") }
        val counted = ws.filter { "INNATE" !in it.tags && it.hands > 0 }
        val hands = counted.zip(handsOf(d, counted)).toMap(identityMap())
        fun units(of: List<WeaponDef>) = of.sumOf { hands.getValue(it) }
        // the extra arm of a Homunculus holds one more 1-Handed Weapon of each kind
        fun extra(of: List<WeaponDef>) = if (extraArm(d) && of.any { hands.getValue(it) == 1 }) 1 else 0
        for (kind in WeaponKind.values()) {
            val ofKind = counted.filter { it.kind == kind }
            val n = units(ofKind)
            if (n - extra(ofKind) > 2) out += KitProblem(d.name, Tr.t("kit.too_many_weapons_one_handed", "v" to (if (kind == WeaponKind.RANGED) Tr.t("kit.ranged") else Tr.t("kit.melee")), "n" to n))
        }
        if (ws.count { "GRENADE" in it.tags && "INNATE" !in it.tags } > 1) out += KitProblem(d.name, Tr.t("kit.only_one_type_of_grenade"))
        if (gear.count { "ARMOUR" in it.tags } > 1) out += KitProblem(d.name, Tr.t("kit.only_one_suit_of_armour"), KitProblem.Slot.ARMOUR)
        if (shields.size > 1) out += KitProblem(d.name, Tr.t("kit.only_one_shield"))
        if (gear.count { "HEADGEAR" in it.tags } > 1) out += KitProblem(d.name, Tr.t("kit.only_one_piece_of_headgear"), KitProblem.Slot.HEADGEAR)
        if (shields.isNotEmpty()) {
            val sh = shields.first()
            for (kind in WeaponKind.values()) {
                val ofKind = counted.filter { it.kind == kind }
                val ok = units(ofKind) - extra(ofKind) <= 1 ||
                    (ofKind.size == 1 && ofKind[0].hands == 2 && "SHIELD COMBO" in ofKind[0].tags && "SHIELD COMBO" in sh.tags)
                if (!ok) out += KitProblem(d.name, Tr.t("kit.with_a_shield_weapons_are", "v" to (if (kind == WeaponKind.RANGED) Tr.t("kit.ranged") else Tr.t("kit.melee")), "v2" to units(ofKind)))
            }
        }
        // Weight of Sins (Armour of Cobar, Rulebook p.67)
        if (shields.isNotEmpty()) gear.firstOrNull { "BARS-SHIELD" in it.tags }?.let { out += KitProblem(d.name, Tr.t("kit.no_shield_with", "item" to Names.rule(it.name))) }
        // Beelzebub's Embrace (Rulebook p.68): no Weapons, Grenades, Shields or HELD Equipment; what is part of the model or an ability is none of them
        gear.firstOrNull { "BARE-HANDS" in it.tags }?.let { g ->
            if (shields.isNotEmpty() || held.isNotEmpty() || ws.any { "INNATE" !in it.tags && "ABILITY-ATTACK" !in it.tags && "SPECIAL" !in it.tags }) out += KitProblem(d.name, Tr.t("kit.bare_hands", "item" to Names.rule(g.name)))
        }
        if (held.isNotEmpty()) {
            val others = counted.filter { it !in held }
            if (held.size > 2) out += KitProblem(d.name, Tr.t("kit.only_two_hands_to_hold"))
            else if (held.size == 2 && (others.isNotEmpty() || shields.isNotEmpty())) out += KitProblem(d.name, Tr.t("kit.both_hands_are_full_with", "v" to (held.joinToString { name(data, if (it is RuleDef) it.id else (it as WeaponDef).id) })))
            else if (held.size == 1) {
                if (shields.isNotEmpty() && others.isNotEmpty()) out += KitProblem(d.name, Tr.t("kit.a_held_item_leaves_a"))
                if (others.size > 1 || others.any { hands.getValue(it) > 1 }) out += KitProblem(d.name, Tr.t("kit.a_held_item_leaves_a_2"))
            }
        }
        return out
    }

    /** Why `id` cannot be added to `d` (null if it fits). Armour swaps and Headgear swaps are the editor's business. */
    fun whyNot(data: GameData, d: ModelDef, id: String, second: Boolean = false): String? {
        if (!second && (id in d.weapons || id in d.gear)) return null
        val tag = tags(data, id)
        val key = if (second) d.key + "+dup:$id" else (listOf(d.id) + d.key.split('+').drop(1).filter { it != "~$id" } + id).distinct().joinToString("+")
        val ps = runCatching { kitProblems(data, data.model(key)) }.getOrNull() ?: return null
        val before = kitProblems(data, d).toSet()
        // a new armour or headgear replaces the old one in the editor
        val fresh = ps.filter { it !in before && !(("ARMOUR" in tag && it.slot == KitProblem.Slot.ARMOUR) || ("HEADGEAR" in tag && it.slot == KitProblem.Slot.HEADGEAR)) }
        return fresh.firstOrNull()?.what
    }

    /** Warband limit of a weapon or rule for the faction (Court weapons use `limit`, others `limitBy`), or null. */
    fun limitOf(data: GameData, faction: String, id: String, variant: Variant? = null, campaign: Boolean = false): Int? {
        variant?.kitLimit?.get(id)?.let { return it }
        // RULES-37: the Limit of a Campaign Glory Item is the campaign's: one borrowed for a one-off game has the borrowing rule's own
        data.weapons[id]?.let { w -> return w.limitBy[faction]?.takeIf { campaign || "CAMPAIGN:${Rosters.factionTag(faction)}" !in w.tags } ?: if (faction == "Court") w.limit else null }
        val r = data.rules[id] ?: return null
        // the faction's own Limit (LIMIT-SULTANATE:, LIMIT-COURT:, LIMIT-TP:) before the general one
        val own = "LIMIT-${Rosters.factionTag(faction)}:"
        r.tags.firstOrNull { it.startsWith(own) }?.removePrefix(own)?.toIntOrNull()?.let { return it }
        return r.tags.firstOrNull { it.startsWith("LIMIT:") }?.removePrefix("LIMIT:")?.toIntOrNull()
            ?: if (id == "musical-instrument") 1 else null
    }

    /** How many of each weapon and rule the models (id -> count, variant keys allowed) carry, one count per model. */
    fun kitCounts(data: GameData, models: Map<String, Int>): Map<String, Int> {
        val m = HashMap<String, Int>()
        for ((key, n) in models) { val d = data.model(key); (d.weapons + d.gear.distinct() + d.abilities.distinct()).forEach { m.merge(it, n, Int::plus) } }
        return m
    }

    /** Compact capacity line for the editor: "🏹 2/2 hands · ⚔ 1/2 · shield 0/1". */
    fun summary(data: GameData, d: ModelDef): String {
        if (Rosters.fullyFixed(d)) return "Mercenary: kit is INNATE"
        val ws = d.weapons.mapNotNull { data.weapons[it] }.filter { "INNATE" !in it.tags && it.hands > 0 }
        val hs = handsOf(d, ws)
        val r = ws.indices.filter { ws[it].kind == WeaponKind.RANGED }.sumOf { hs[it] }
        val m = ws.indices.filter { ws[it].kind == WeaponKind.MELEE }.sumOf { hs[it] }
        val gear = d.gear.mapNotNull { data.rules[it] }
        val held = gear.count { "HELD" in it.tags } + d.weapons.count { data.weapons[it]?.tags?.contains("HELD") == true }
        val sh = gear.count { "SHIELD" in it.tags }
        val ar = gear.count { "ARMOUR" in it.tags }
        val gr = d.weapons.count { data.weapons[it]?.tags?.contains("GRENADE") == true }
        val cap = if (extraArm(d)) 3 else 2
        return "🏹 $r/$cap · ⚔ $m/$cap · shield $sh/1 · held $held · armour $ar/1 · grenade $gr/1"
    }
}
