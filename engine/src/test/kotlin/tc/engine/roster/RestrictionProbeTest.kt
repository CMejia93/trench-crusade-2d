package tc.engine.roster

import tc.engine.data.GameData
import tc.engine.data.WeaponKind
import kotlin.test.Test

/** PROBE (not committed): every candidate `Rosters.options` offers a restricted model that the book's entry or variant rule should block. */
class RestrictionProbeTest {
    private val data = GameData.loadBundled()

    private fun tags(id: String) = data.weapons[id]?.tags ?: data.rules[id]?.tags ?: emptyList()
    private fun isWeapon(id: String) = data.weapons[id] != null
    private fun ranged(id: String) = data.weapons[id]?.let { it.kind == WeaponKind.RANGED && "GRENADE" !in it.tags } == true
    private fun grenade(id: String) = data.weapons[id]?.let { "GRENADE" in it.tags } == true
    private fun melee(id: String) = data.weapons[id]?.kind == WeaponKind.MELEE
    private fun battlekit(id: String): Boolean {
        val t = tags(id)
        if ("ABILITY" in t || "POWER" in t || "SPECIAL-RULE" in t || "ABILITY-OF-VARIANT" in t) return false
        return isWeapon(id) || "EQUIPMENT" in t || "ARMOUR" in t || "SHIELD" in t
    }
    private fun armour(id: String) = "ARMOUR" in tags(id) && data.rules[id] != null
    private fun shield(id: String) = "SHIELD" in tags(id)

    /** Why the book forbids `id` on model `m` (base entry id) in variant `v`, with `extra` abilities on the probed key. */
    private fun ban(v: Variant?, faction: String, m: String, extra: Set<String>, id: String): String? {
        val vid = v?.id
        val cost = v?.kitCost?.get(id) ?: data.itemCost(faction, id)
        val glory = data.itemGlory(faction, id)
        if (!battlekit(id)) return null
        when (m) {
            "sorcerer" -> if (isWeapon(id) && data.weapons[id]!!.kind == WeaponKind.RANGED) return "Court p.11: Sorcerer no Ranged Weapons or Grenades"
            "hunter-left-hand-path" -> { if ((data.weapons[id]?.hands ?: 0) == 2) return "Court p.13: Hunter no 2-Handed"; if (shield(id)) return "Court p.13: Hunter no Shields" }
            "wretched", "legion-wretched", "naval-wretched" -> if (cost > 10 || glory > 0) return "Wretched: Battlekit up to 10 ducats (cost $cost, glory $glory)"
            "yoke-fiend" -> { if (ranged(id) && cost > 30) return "Court p.15: Yoke Fiend Ranged Weapon 30 or less"
                if (vid == "lust" && (armour(id) || shield(id))) return "Court Lust: Lustful Yoke Fiend no Armour or Shields" }
            "pit-locust" -> if (id != "crown-of-hellfire") return "Court p.14: Pit Locust only a Crown of Hellfire"
            "hell-knight" -> if (armour(id) && id != "infernal-iron-armour") return "Court p.12: Hell Knight only Infernal Iron Armour"
            "desecrated-saint" -> if (!(melee(id) || id == "tormentor-chain")) return "Court p.15: Desecrated Saint only Melee Weapons and a Tormentor Chain"
            "death-commando", "abyssal-commando" -> { if (ranged(id) && id != "silenced-pistol" && id != "tormentor-chain") return "Commando: only Silenced Pistols and Tormentor Chains"
                if (grenade(id) && id != "gas-grenade") return "Commando: only Gas Grenades" }
            "anointed-heavy-infantry", "anointed-heretic-raider" -> if (armour(id)) return "Anointed: apart from Armour"
            "artillery-witch", "sea-hag" -> if (ranged(id) || grenade(id)) return "Witch/Hag: no Ranged Weapons or Grenades"
            "war-wolf" -> return "HL p.13: War Wolf no other Battlekit"
            "stigmatic-nun", "procession-stigmatic-nun" -> { if (ranged(id) && id != "pistol" && id != "automatic-pistol") return "Nun: only Pistols and Automatic Pistols"
                if (grenade(id) && id != "warcross") return "Nun: only Warcrosses"
                if (vid == "methodius" && armour(id) && id != "standard-armour") return "Methodius Chaste Order: Standard Armour only" }
            "ecclesiastic-prisoner", "procession-ecclesiastic-prisoner" -> {
                if (vid == "methodius" && id == "martyrdom-device") return "Methodius Mortal Sin"
                if (id != "martyrdom-device" && id != "minenhelm" && !(vid == "flock" && id in setOf("musket", "blunderbuss", "warcross", "flail-scourge", "ragged-vestments", "trench-shield"))) return "Prisoner: only Martyrdom Device and Minenhelm" }
            "anchorite-shrine", "procession-anchorite-shrine" -> if (!(vid == "cavalcade" && id == "sacrificial-lamb") && !(vid == "methodius" && ("ANCHORITE-RANGED" in tags(id) || "ANCHORITE-KIT" in tags(id)))) return "Shrine: no other Battlekit"
            "lazarist-communicant" -> if (id == "martyrdom-pills") return "Procession p.24: no Martyrdom Pills"
            "grail-thrall", "grail-hound" -> return "Grail: no Battlekit"
            "amalgam" -> return "Grail: Amalgam no other Battlekit"
            "herald-of-beelzebub" -> if (!(isWeapon(id) && data.weapons[id]!!.kind == WeaponKind.RANGED && !grenade(id)) && id != "compound-eyes-helmet") return "Grail: Herald only Ranged Weapons and Compound Eyes Helmet"
            "bereaved" -> if (!(isWeapon(id) && data.weapons[id]!!.kind == WeaponKind.RANGED) && id !in setOf("trench-shield", "standard-armour", "musical-instrument", "troop-flag")) return "Dirge: Bereaved list"
            "mech-infantry" -> { if (armour(id) && id != "reinforced-armour" && id != "machine-armour") return "NA: MHI apart from Armour"
                if (vid == "abyssinia" && id == "machine-armour") return "Abyssinia: Chieftain Panoply"
                if (vid == "alba" && id == "great-sword-axe") return "Alba: MHI no Great Sword/Axe" }
            "lion-of-jabir" -> if (!armour(id) && "WIND AMULET" !in tags(id)) return "Sultanate: Lion only Armour and Wind Amulet"
            "brazen-bull" -> if (isWeapon(id) && "HEAVY" !in tags(id) && id != "marid-shovel") return "Sultanate: Bull only HEAVY weapons"
            "sipahi-automaton", "sipahi-automaton-polearm", "sipahi-automaton-pistol" -> return "Sipahi: no other Battlekit"
        }
        if ("wrath-of-god" in extra && (ranged(id) || armour(id))) return "Procession p.11: Wrath of God no Ranged Weapons or Armour"
        if ("berserker" in extra && armour(id)) return "Eire: Berserker no Armour"
        if ("sarcophagus-mine" in extra.map { it } && id != "sarcophagus-mine") return "Ghosts: Sarcophagus Mine no other Battlekit"
        if ("tank-palanquin" in extra && shield(id)) return "Ghosts: Tank Palanquin no Shield"
        when (vid) {
            "gluttony" -> if ("CONSUMABLE" in tags(id)) return "Gluttony: no CONSUMABLE"
            "ghosts" -> if (id == "hellbound-soul-contract" || id == "infernal-brand") return "Ghosts: Lost Souls"
            "avarice" -> if (("FIRE" in tags(id) || "SHRAPNEL" in tags(id)) && id != "grenade-launcher") return "Avarice: no FIRE/SHRAPNEL"
            "shoal" -> if (ranged(id) && "HEAVY" in tags(id)) return "Shoal: no HEAVY Ranged"
            "lazarus" -> if (ranged(id) && (cost > 15 || glory > 0)) return "Lazarus Blessed Armoury: Ranged cost > 15 or Glory (cost $cost glory $glory)"
            "flock" -> if (id in setOf("automatic-pistol", "semi-automatic-rifle", "sniper-rifle", "submachine-gun", "incendiary-grenade", "reinforced-armour")) return "Flock: Scavenged Armoury"
            "dirge" -> if (id == "beelzebubs-axe" || id == "black-grail-shield") return "Dirge: Dishonoured"
            "ironwall" -> if (id == "cloak-of-alamut" || id == "wind-amulet") return "Defenders: Far from the Sublime Gate"
        }
        return null
    }

    @Test fun probe() {
        val out = StringBuilder()
        val probes = mapOf(
            "Procession" to listOf("lazarist-castigator" to "wrath-of-god", "leper-pilgrim" to "wrath-of-god"),
        )
        val factions = data.models.values.map { it.faction }.distinct()
        for (f in factions) {
            val variants = listOf<Variant?>(null) + Variants.all.filter { it.faction == f }
            for (v in variants) {
                val ownOther = Variants.all.filter { it.id != v?.id }.flatMap { it.own }.toSet() - (v?.own ?: emptySet())
                for (m in data.models.values.filter { it.faction == f && !Rosters.fullyFixed(it) && it.id !in Rosters.KIT_ENTRIES && it.id !in ownOther && it.id !in (v?.forbidden ?: emptySet()) }) {
                    val keys = mutableListOf(Rosters.bareKey(data, m.id) to emptySet<String>())
                    // abilities that carry a restriction: probe the model with them too
                    for (a in listOf("wrath-of-god", "berserker", "sarcophagus-mine", "tank-palanquin")) {
                        val k = Rosters.bareKey(data, m.id, listOf(a))
                        val r = Roster("p", mapOf(k to 1), 100000, v?.id, 1000)
                        val e0 = Rosters.validate(data, Roster("p", mapOf(keys[0].first to 1), 100000, v?.id, 1000)).filter { it.severity == Severity.ERROR }.map { it.text.replace(Regex("[0-9]+"), "#") }.toSet()
                        val e1 = Rosters.validate(data, r).filter { it.severity == Severity.ERROR }.map { it.text.replace(Regex("[0-9]+"), "#") }.toSet()
                        if ((e1 - e0).isEmpty()) keys += k to setOf(a)
                    }
                    for ((key, extra) in keys) {
                        val r = Roster("p", mapOf(key to 1), 100000, v?.id, 1000)
                        val opts = runCatching { Rosters.options(data, r, key) }.getOrElse { out.appendLine("ERR $f ${v?.id} $key ${it.message}"); emptyList() }
                        for (o in opts) {
                            if (o.has || !o.allowed || o.id.startsWith("dup:")) continue
                            val why = ban(v, f, m.id, extra, o.id) ?: continue
                            val src = tags(o.id).filter { it.startsWith("VARIANT-ITEM:") || it.startsWith("ARMOURY:") || it.startsWith("OPTION:") || it == "INNATE" || it == "GLORY" }.joinToString(",")
                            out.appendLine("$f | ${v?.id ?: "-"} | ${m.id}${if (extra.isEmpty()) "" else "+" + extra.joinToString("+")} | ${o.id} | $why | $src")
                        }
                    }
                }
            }
        }
        java.io.File("build/restriction-probe.txt").writeText(out.toString())
    }
}
