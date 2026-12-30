package tc.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import tc.engine.data.GameData
import tc.engine.data.ModelDef
import tc.engine.data.RuleDef
import tc.engine.data.WeaponKind
import tc.engine.data.ItemInfo
import tc.engine.data.ModelInfo
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import tc.engine.roster.Format
import tc.engine.roster.Loadout
import tc.engine.roster.PowerClass
import tc.engine.roster.Problem
import tc.engine.i18n.Tr
import tc.engine.roster.Roster
import tc.engine.roster.Rosters
import tc.engine.roster.Severity
import tc.engine.roster.Variant
import tc.engine.roster.Variants
import tc.engine.roster.WarbandRules

// ---------------------------------------------------------------- shared helpers

internal fun wbTokens(key: String) = key.split('+').drop(1)
internal fun wbKey(base: String, tokens: Collection<String>) = (listOf(base) + tokens.distinct().sorted()).joinToString("+")

internal fun factionIcon(f: String) = when (f) { "Sultanate" -> "🌙"; "Court" -> "🐍"; "New Antioch" -> "✝"; "Trench Pilgrims" -> "🕯"; "Procession" -> "🔔"; "Heretic Legions" -> "🔥"; "Heretic Naval Raiders" -> "⚓"; "Black Grail" -> "☣"; else -> "⚑" }
private fun dice(n: Int?): String = if (n == null) "–" else if (n > 0) "+$n" else "$n"

/** "55 ◈", "4 ☼" or "40 ◈ + 2 ☼". */
internal fun priceText(ducats: Int, glory: Int) = when { glory == 0 -> "$ducats ◈"; ducats == 0 -> "$glory ☼"; else -> "$ducats ◈ + $glory ☼" }

internal fun statLine(data: GameData, d: ModelDef): String =
    "👣 ${d.move}\"  🏹 ${dice(d.ranged)}  ⚔ ${dice(d.melee)}  🛡 ${tc.engine.rules.Resolver.armourOf(data, d.key)}"

internal fun kitLine(data: GameData, d: ModelDef): String {
    val w = d.weapons.mapNotNull { data.weapons[it] }.joinToString(" · ") { (if (it.kind == WeaponKind.RANGED) "🏹 " else "⚔ ") + shownName(it.name).substringBefore(" (") }
    val g = d.gear.mapNotNull { data.rules[it]?.name?.let(::shownName) }.joinToString(", ")
    return listOf(w, if (g.isEmpty()) "" else "🎒 $g").filter { it.isNotEmpty() }.joinToString("\n")
}

/** What a customised model changes against its standard kit: "+ Gas Mask, − Pistol". Empty for a standard model. */
internal fun kitDiff(data: GameData, key: String): String = wbTokens(key).filter { !it.startsWith("aura-") }.joinToString(", ") { t ->
    val id = t.removePrefix("~").removePrefix("dup:"); (if (t.startsWith("~")) "− " else if (t.startsWith("dup:")) "+ " + Tr.t("ui.builder.second") + " " else "+ ") + shownName(data.rules[id]?.name ?: data.weapons[id]?.name ?: id).substringBefore(" (")
}

/** The warband's faction, or null if it is empty. */
/** A faction key's full name for the screen ("Court" → "The Court of the Seven-Headed Serpent", APP-12). */
internal fun factionName(f: String?): String = if (f == null) "?" else shownName(tc.engine.roster.WarbandRules.displayName(f))

internal fun factionOf(data: GameData, r: Roster): String? = r.models.keys.firstOrNull()?.let { runCatching { data.model(it).faction }.getOrNull() }

/** A readable lineup: "1× Praetor, 2× Hell Knight (+Blind Rage)". */
internal fun lineupOf(data: GameData, r: Roster): String =
    r.models.filterValues { it > 0 }.entries.sortedBy { data.models.keys.indexOf(it.key.substringBefore('+')) }.joinToString(", ") { (k, n) ->
        val d = runCatching { data.model(k) }.getOrNull()
        val extras = wbTokens(k).filter { !it.startsWith("aura-") }.joinToString(", ") { t ->
            val id = t.removePrefix("~"); (if (t.startsWith("~")) Tr.t("ui.builder.without") + " " else "") + shownName(data.rules[id]?.name ?: data.weapons[id]?.name ?: id).substringBefore(" (")
        }
        "${n}× ${d?.name?.let(::shownName) ?: k}" + if (extras.isNotEmpty()) " ($extras)" else ""
    }

/**
 * Is this warband legal in `format` (null: by its own ducats and Glory)? It is checked as saved (APP-72). Returns the blocking problems
 * (empty = legal) and the warnings.
 */
internal fun legality(data: GameData, r: Roster, format: Format?): Pair<List<String>, List<String>> {
    val probs: List<Problem> = Rosters.validate(data, r)
    val other = if (format == null || format.fits(r)) emptyList() else listOf(Tr.t("roster.built_for_not_this_format", "built" to (Format.of(r)?.label ?: "${r.budget} ◈")))
    return other + probs.filter { it.severity == Severity.ERROR }.map { it.text } to probs.filter { it.severity == Severity.WARNING }.map { it.text }
}


/** Short name for chips and cards: "Fida'i of Alamut". */
internal fun variantShort(v: Variant) = shownName(v.name).substringBefore(" - ").removePrefix("The ")

// ---------------------------------------------------------------- unit editor (every faction)

/**
 * Battlekit editor for one model. Equipment is grouped (ranged, melee, grenades, armour, shields, other) and each item is a
 * checkbox with its price; the cost and stats at the top update live. It lists only what the engine accepts on this model in
 * this warband right now (`Rosters.options`, built on `Rosters.validate`), plus what the model already carries: the Builder
 * repeats none of the rules. Court elites also pick Goetic Powers. The result is a variant id such as "praetor+blind-rage+~pistol".
 */
@Composable
internal fun UnitEditor(base: ModelDef, startKey: String, data: GameData, confirmText: String, onConfirm: (String) -> Unit, onCancel: () -> Unit, onPreset: ((String) -> Unit)? = null, others: Map<String, Int> = emptyMap(), variant: String? = null) {
    val vd = Variants.byId(variant)
    var picked by remember(base, startKey) { mutableStateOf(wbTokens(startKey).toSet()) }
    var info by remember { mutableStateOf<String?>(null) }
    val eff = data.model(wbKey(base.id, picked))
    /** Ducats this model costs in the warband: the variant's prices (Alba's Claymores and Cold Steel) count. */
    val unitDucats = Rosters.marginalCost(data, variant, others, wbKey(base.id, picked))
    val na = base.faction == "New Antioch"
    val baseKit = base.weapons + base.gear

    // RULES-1: an option "id@SRC" is a piece borrowed from another armoury; it is priced as that armoury sells it
    fun bare(id: String) = id.substringBefore('@')
    fun srcOf(id: String): String? = id.substringAfter('@', "").ifEmpty { null } ?: eff.kitSource[id]
    fun tagsOf(id: String): List<String> = data.weapons[bare(id)]?.tags ?: data.rules[bare(id)]?.tags ?: emptyList()
    fun nameOf(id: String) = shownName(data.weapons[bare(id)]?.name ?: data.rules[bare(id)]?.name ?: bare(id))
    fun costOf(id: String) = vd?.kitCost?.get(bare(id)) ?: data.itemCost(base.faction, bare(id), srcOf(id))
    fun gloryOf(id: String) = if (vd?.kitCost?.containsKey(bare(id)) == true) 0 else data.itemGlory(base.faction, bare(id), srcOf(id))

    // What the engine allows this model now (the other models of the warband and the variant count); nothing else is listed.
    val key = wbKey(base.id, picked)
    val options = remember(key, others, variant) { Rosters.options(data, Roster("editor", others + (key to (others[key] ?: 0) + 1), 100000, variant, 1000), key) }
    val offered = options.filter { it.allowed && !it.id.startsWith("dup:") }.map { it.id }
    // BUILDER-7: kit this model could take but cannot right now (its kit or the warband stops it), listed greyed with the reason
    var showBlocked by remember { mutableStateOf(Settings.showUnavailableKit) }
    val blocked = if (showBlocked) options.filter { it.kind == tc.engine.roster.Block.NOW && !it.id.startsWith("dup:") }.associate { it.id to (it.reason ?: Tr.t("ui.builder.notNow")) } else emptyMap()
    val device = rememberDevice()
    // POWER rules (Goetic and variant abilities) land in the model's abilities, everything else in its weapons or gear
    fun has(id: String) = bare(id).let { b -> (b in eff.weapons || b in eff.gear || b in eff.abilities) && ('@' !in id || eff.kitSource[b] == srcOf(id)) }
    fun setKit(id: String, on: Boolean) {
        picked = if (on) wbTokens(Rosters.withKit(data, wbKey(base.id, picked), id)).toSet() else {
            val b = bare(id)
            var p = picked.filter { it.substringBefore('@') != b }.toSet() - "dup:$b"
            if (b in baseKit) p = p + "~$b"
            // a dual-purpose weapon's Melee profile goes with it
            data.weapons[b]?.tags?.filter { it.startsWith("DUAL:") }?.map { it.removePrefix("DUAL:") }?.filter { it in baseKit }?.forEach { p = p + "~$it" }
            p
        }
    }
    /** One armour at a time: [Rosters.withKit] swaps a new suit in; dropping it brings the standard one back. */
    fun toggle(id: String, on: Boolean) {
        setKit(id, on)
        if (!on && "ARMOUR" in tagsOf(id)) base.gear.filter { "ARMOUR" in tagsOf(it) && it != id && it !in base.fixed }.forEach { setKit(it, true) }
    }
    /** A second copy of a 1-Handed weapon (two swords, two pistols), when the engine allows it. */
    fun canDouble(id: String): Boolean = options.any { it.id == "dup:$id" && (it.allowed || it.has) }
    /** Court Goetic Powers a model buys (abilities and spells, CLASS:GOETIC) are listed in their own section, not among the kit. */
    fun powerRule(id: String): Boolean = PowerClass.boughtGoetic(data, bare(id))
    /** The other lists the books sell as a class of their own (Secrets, Arts, Formulas, Grail Strains, Plague Knight Ranks): one section each. */
    fun classOf(id: String): PowerClass? = PowerClass.of(data, bare(id))?.takeIf { it != PowerClass.GOETIC }
    /** Rules that are the unit's own abilities rather than gear: shown with its abilities, never under Equipment. */
    fun abilityRule(id: String): Boolean = data.rules[bare(id)]?.tags?.let { t ->
        "ABILITY" in t && "EQUIPMENT" !in t && "SPELL" !in t && !powerRule(id) && classOf(id) == null
    } == true
    /** Variant-granted rules and fireteam letters are not purchases at all. */
    fun notPurchase(id: String): Boolean = data.rules[bare(id)]?.tags?.any { it == "SPECIAL-RULE" || it == "ABILITY-OF-VARIANT" || it.startsWith("FIRETEAM:") } == true
    // listed: what the model carries (to take it off) and what the engine allows it now
    val shownIds = (offered + (eff.weapons + eff.gear + eff.abilities).filter { id -> options.any { it.id == id } } + blocked.keys).distinct()
    val kit = shownIds.filter { !powerRule(it) && !notPurchase(it) && !abilityRule(it) && classOf(it) == null }
    val classItems = shownIds.filter { classOf(it) != null && !notPurchase(it) && !(it in baseKit && costOf(it) == 0) }
    /** Purchasable ability upgrades (a price, a requirement or a limit): listed at the top of the abilities. */
    val upgrades = shownIds.filter { abilityRule(it) && !notPurchase(it) && !(it in baseKit && costOf(it) == 0 && "REQ" !in tagsOf(it).map { t -> t.substringBefore(':') }) }
    fun group(id: String): String = when {
        "GLORY" in tagsOf(id) -> Tr.t("ui.builder.kit.glory")
        bare(id) in data.weapons && "GRENADE" in tagsOf(id) -> Tr.t("ui.builder.kit.grenades")
        data.weapons[bare(id)]?.kind == WeaponKind.RANGED -> Tr.t("ui.builder.kit.ranged")
        bare(id) in data.weapons -> Tr.t("ui.builder.kit.melee")
        "ARMOUR" in tagsOf(id) -> Tr.t("ui.builder.kit.armour")
        "SHIELD" in tagsOf(id) -> Tr.t("ui.builder.kit.shields")
        else -> Tr.t("ui.builder.kit.equipment")
    }

    info?.let { id -> ItemInfoDialog(data, id) { info = null } }
    Dialog(onDismissRequest = onCancel, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxWidth(0.94f).fillMaxHeight(0.92f).clip(RoundedCornerShape(6.dp)).background(P.iron).border(1.dp, P.hair, RoundedCornerShape(6.dp))) {
            // header: name, live cost and stats
            Column(Modifier.fillMaxWidth().background(P.slate).padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(Rosters.displayName(data, variant, base.id).let { n -> if (n != base.name) "${shownName(n)} (${shownName(base.name)})" else shownName(n) }, color = P.bone, fontWeight = FontWeight.Bold, fontFamily = serifFont, fontSize = 18.sp, modifier = Modifier.weight(1f))
                    Text(priceText(unitDucats, data.gloryCost(eff)), color = P.gold, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                }
                Text(statLine(data, eff), color = P.bone, fontSize = 13.sp)
                Text(Loadout.summary(data, eff), color = P.ash, fontSize = 11.sp)
                Loadout.problems(data, eff).forEach { Text("✖ $it", color = Color(0xFFD9534F), fontSize = 11.sp) }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { showBlocked = !showBlocked; Settings.setShowUnavailableKit(showBlocked) }) {
                    Checkbox(checked = showBlocked, onCheckedChange = { showBlocked = it; Settings.setShowUnavailableKit(it) })
                    Text(Tr.t("ui.builder.showUnavailable"), color = P.ash, fontSize = 11.sp)
                }
            }
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                // Court elites: Goetic Powers (spells; the powers that are abilities join the ability upgrades)
                val slots = if (base.faction == "Court") Rosters.powerSlots(data, vd, base) else 0
                val powers = shownIds.filter { powerRule(it) }.map { data.rule(it) }.sortedWith(compareBy(nameOrder()) { shownName(it.name) })
                val powerIds = powers.map { it.id }.toSet()
                val n = picked.count { it in powerIds }

                @Composable fun KitRow(id: String) {
                    val fixed = id in base.fixed || Rosters.isInnate(data, base, id)
                    // every row is something the model has or the engine allows, or (greyed) could take once its kit or the warband changes
                    val why = if (has(id)) null else blocked[id]
                    val ok = why == null
                    val w = data.weapons[bare(id)]
                    val limit = Loadout.limitOf(data, base.faction, bare(id), vd)
                    val note = when {
                        fixed -> Tr.t("ui.builder.always")
                        limit != null -> Tr.t("ui.builder.limit", "n" to limit)
                        "UNMODELED" in tagsOf(id) -> Tr.t("ui.builder.notSim")
                        "CAMPAIGN-ONLY" in tagsOf(id) -> Tr.t("ui.builder.campaignOnly")
                        else -> ""
                    }
                    Row(Modifier.fillMaxWidth().clickable(enabled = !fixed) { if (ok) toggle(id, !has(id)) else device.toast(why, long = true) }, verticalAlignment = Alignment.CenterVertically) {
                        if (ok) Checkbox(checked = has(id), enabled = !fixed, onCheckedChange = { toggle(id, it) })
                        else Text("🔒", fontSize = 16.sp, modifier = Modifier.width(48.dp), textAlign = TextAlign.Center)
                        Column(Modifier.weight(1f)) {
                            Text(nameOf(id).substringBefore(" ("), color = if (ok) P.bone else P.muted, fontSize = 14.sp)
                            if (why != null) Text(why, color = P.ash, fontSize = 12.sp, maxLines = 2)
                            val from = srcOf(id)?.let { Tr.t("ui.builder.from", "armoury" to (GameData.ARMOURY_NAME[it] ?: it)) }
                            val sub = listOfNotNull(w?.range?.let { "$it\"" }, note.ifEmpty { null }, from).joinToString(" · ")
                            if (sub.isNotEmpty()) Text(sub, color = P.ash, fontSize = 10.sp)
                        }
                        if (has(id) && canDouble(id)) {
                            val two = "dup:$id" in picked
                            Row(Modifier.clickable { picked = if (two) picked - "dup:$id" else picked + "dup:$id" }, verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = two, onCheckedChange = { picked = if (it) picked + "dup:$id" else picked - "dup:$id" })
                                Text("×2", color = P.bone, fontSize = 12.sp)
                            }
                        }
                        HoverCard({ ItemRows(data, bare(id)) }) { IconBtn("ⓘ", { info = bare(id) }, size = 32) }
                        Text(priceText(costOf(id), gloryOf(id)), color = P.gold, fontSize = 13.sp, modifier = Modifier.width(48.dp), textAlign = TextAlign.End)
                    }
                }

                /** A Goetic Power row (needs a free power slot). */
                @Composable fun PowerRow(r: RuleDef, spell: Boolean) {
                    val on = r.id in picked
                    val lim = r.tags.firstOrNull { it.startsWith("LIMIT:") }?.removePrefix("LIMIT:")?.toIntOrNull() ?: Int.MAX_VALUE
                    val ok = true   // listed only when the engine allows it (slots and limits included) or the model has it
                    fun setPower(v: Boolean) { picked = if (v) picked + r.id else picked - r.id }
                    Row(Modifier.fillMaxWidth().clickable(enabled = ok) { setPower(!on) }, verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = on, enabled = ok, onCheckedChange = { setPower(it) })
                        Column(Modifier.weight(1f)) {
                            Text(shownName(r.name), color = if (ok) P.bone else P.muted, fontSize = 14.sp)
                            val sub = listOfNotNull(if (spell) Tr.t("ui.builder.spell") + (r.tags.firstOrNull { it.startsWith("COST:") }?.let { " · " + Tr.t("ui.builder.cost", "n" to it.removePrefix("COST:")) } ?: "") else Tr.t("ui.builder.goetic"),
                                if (r.tags.any { it.startsWith("VARIANT-ITEM:") }) Tr.t("ui.builder.sinPower") else null,
                                if ("UNMODELED" in r.tags) Tr.t("ui.builder.notSim") else null, if (lim != Int.MAX_VALUE) Tr.t("ui.builder.limit", "n" to lim) else null).joinToString(" · ")
                            if (sub.isNotEmpty()) Text(sub, color = P.ash, fontSize = 10.sp)
                        }
                        HoverCard({ ItemRows(data, r.id) }) { IconBtn("ⓘ", { info = r.id }, size = 32) }
                        Text("${r.cost}", color = P.gold, fontSize = 13.sp, modifier = Modifier.width(40.dp), textAlign = TextAlign.End)
                    }
                }

                val hasUpgrades = upgrades.isNotEmpty()

                // the model's own rules and abilities, as printed on its profile; purchasable upgrades come first
                @Composable fun AbilitiesBlock() {
                    val printed = ModelInfo.profile(data, eff)
                    val shown = (upgrades + powerIds + classItems).map { nameOf(it).substringBefore(" (").lowercase() }.toSet()
                    val rest = printed.filter { it.name.lowercase() !in shown }
                    if (hasUpgrades || rest.isNotEmpty() || base.keywords.isNotEmpty()) {
                        Text(Tr.t("ui.builder.rules"), color = P.ash, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 2.dp))
                        if (hasUpgrades) {
                            Text(Tr.t("ui.builder.upgrades"), color = P.brass, fontSize = 10.sp, modifier = Modifier.padding(top = 2.dp))
                            upgrades.forEach { KitRow(it) }
                            if (rest.isNotEmpty() || base.keywords.isNotEmpty()) Text(Tr.t("ui.builder.printed"), color = P.brass, fontSize = 10.sp, modifier = Modifier.padding(top = 6.dp))
                        }
                        if (base.keywords.isNotEmpty()) {
                            Text(Tr.t("info.keywords"), color = P.ash, fontSize = 11.sp)
                            KeywordChips(base.keywords, Modifier.padding(top = 2.dp))
                        }
                        rest.forEach { a ->
                            Text(buildAnnotatedString { withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = P.bone)) { append(shownName(a.name)) }; if (a.text.isNotEmpty()) append(": " + a.text) }, color = P.ash, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                            a.src?.let { SourceLink(it, size = 11.sp) }
                        }
                    }
                }
                // Goetic Abilities and Goetic Spells together: both take a power slot (Court p.6)
                @Composable fun GoeticBlock() {
                    if (powers.isEmpty()) return
                    Text("✦ ${PowerClass.GOETIC.heading.uppercase()}  $n / $slots", color = P.ash, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
                    powers.forEach { PowerRow(it, "SPELL" in it.tags) }
                }

                // Goetic Powers come first, or second when there are ability upgrades to show above them
                if (hasUpgrades) { AbilitiesBlock(); GoeticBlock() } else { GoeticBlock(); AbilitiesBlock() }
                // each other class of purchase under its own name (Secrets of the House of Wisdom, Grail Strains, ...)
                classItems.groupBy { classOf(it)!! }.forEach { (c, ids) ->
                    Text(c.heading.uppercase(), color = P.ash, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp, bottom = 2.dp))
                    ids.forEach { KitRow(it) }
                }

                listOf(Tr.t("ui.builder.kit.ranged"), Tr.t("ui.builder.kit.melee"), Tr.t("ui.builder.kit.grenades"), Tr.t("ui.builder.kit.armour"), Tr.t("ui.builder.kit.shields"), Tr.t("ui.builder.kit.equipment"), Tr.t("ui.builder.kit.glory")).forEach { g ->
                    val inGroup = kit.filter { group(it) == g }
                    if (inGroup.isEmpty()) return@forEach
                    Text(g.uppercase(), color = P.ash, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp, bottom = 2.dp))
                    inGroup.forEach { KitRow(it) }
                }
                // Sworn Brethren (Mamluk Faris, Mercenaries p.12): the Faris and 1 ELITE model of the warband form a Fireteam (Rosters.validate checks the pair)
                val faris = Rosters.isFaris(base)
                if (faris || ("ELITE" in base.keywords && others.keys.any { runCatching { Rosters.isFaris(data.model(it)) }.getOrDefault(false) })) {
                    Text(Tr.t("ui.builder.sworn", "rule" to ruleName("Sworn Brethren").uppercase(), "model" to modelName("Mamluk Faris").uppercase()), color = P.ash, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Chip(Tr.t("ui.no"), "sworn-brethren" !in picked, { picked = picked - "sworn-brethren" })
                        Chip(Tr.t("ui.yes"), "sworn-brethren" in picked, { picked = picked + "sworn-brethren" })
                    }
                }
                val ownTeams = !Rosters.fullyFixed(base)   // BUILDER-30: the warband's own Fireteams are not offered to a Mercenary
                // Killing Squad (Fida'i of Alamut p.17) and Enslaved Mind (House of Wisdom p.23): Rosters.validate checks the pairs (SIM-12)
                val mind = "enslaved-partner" in picked || (base.id != "takwin-homunculus" && others.keys.any { runCatching { "formula-enslaved-mind" in data.model(it).gear }.getOrDefault(false) })
                for ((on, id, title) in listOf(Triple(vd?.id == "fidai", "fireteam-a", Tr.t("ui.builder.squad", "rule" to ruleName("Killing Squad").uppercase())), Triple(vd?.id == "wisdom" && mind, "enslaved-partner", Tr.t("ui.builder.mind", "rule" to ruleName("Enslaved Mind").uppercase(), "model" to modelName("Homunculus").uppercase())))) if (on && ownTeams) {
                    Text(title, color = P.ash, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Chip(Tr.t("ui.no"), id !in picked, { picked = picked - id })
                        Chip(Tr.t("ui.yes"), id in picked, { picked = picked + id })
                    }
                }
                if (na && ownTeams) {
                    Text(Tr.t("ui.builder.fireteam"), color = P.ash, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf<String?>(null, "fireteam-a", "fireteam-b").plus(if (vd?.id == "prussia") listOf("fireteam-c") else emptyList()).forEach { f ->
                            Chip(when (f) { null -> Tr.t("ui.none"); "fireteam-a" -> "A"; "fireteam-b" -> "B"; else -> "C" },
                                (f == null && picked.none { it.startsWith("fireteam-") }) || (f != null && f in picked),
                                { picked = picked.filter { !it.startsWith("fireteam-") }.toSet() + listOfNotNull(f) })
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().background(P.slate).padding(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TacticalButton(Tr.t("ui.cancel"), onCancel, Modifier.weight(1f), color = P.crimson, filled = false)
                if (onPreset != null) TacticalButton(Tr.t("ui.builder.presetButton"), { onPreset(wbKey(base.id, picked)) }, Modifier.weight(1f), filled = false)
                TacticalButton("$confirmText · ${priceText(unitDucats, data.gloryCost(eff))}", { onConfirm(wbKey(base.id, picked)) }, Modifier.weight(2f))
            }
        }
    }
}

// ---------------------------------------------------------------- warband cards (builder list and match setup)

@Composable
internal fun WarbandCard(
    data: GameData, r: Roster, format: Format?, selected: Boolean = false, onClick: (() -> Unit)? = null,
    badge: String? = null, actions: (@Composable RowScope.() -> Unit)? = null,
    /** The lobby's narrow pane (APP-16): name, legal pill and cost on one line, the lineup on two; the selected card shows in full. */
    compact: Boolean = false,
    /** APP-115: what goes in the header row before the legal pill (the home's format pill and its ⋮ menu); [onLongClick] opens the same menu. */
    extra: (@Composable RowScope.() -> Unit)? = null, onLongClick: (() -> Unit)? = null,
) {
    if (compact && !selected) { CompactWarbandCard(data, r, format, onClick, badge, extra, onLongClick); return }
    val (errors, warnings) = remember(r, format) { legality(data, r, format) }
    val legal = errors.isEmpty()
    val faction = factionOf(data, r)
    val cost = remember(r) { runCatching { Rosters.cost(data, r) }.getOrDefault(0) }
    val vAdj = Variants.byId(r.variant)
    Column(
        Modifier.fillMaxWidth().panel(selected).tapOrHold(onClick, onLongClick).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("${factionIcon(faction ?: "")} ${r.name}", color = P.bone, fontWeight = FontWeight.Bold, fontFamily = serifFont, fontSize = 16.sp, modifier = Modifier.weight(1f), maxLines = 1)
            if (badge != null) Pill(badge, P.ash)
            extra?.invoke(this)
            Pill(if (legal) Tr.t("ui.builder.legal") else Tr.t("ui.builder.illegal"), if (legal) P.moss else P.crimson, filled = legal)
        }
        Text(listOfNotNull(faction?.let { factionName(it) }, Variants.byId(r.variant)?.let { variantShort(it) }, Tr.n("ui.n.model", r.size)).joinToString(" · "), color = P.ash, fontSize = 12.sp)
        val gl = remember(r) { Rosters.gloryCost(data, r) }
        val budgetNow = r.budget + (vAdj?.budgetAdjust ?: 0); val gloryNow = r.glory + (vAdj?.gloryBonus ?: 0)
        Text("$cost / $budgetNow ◈" + if (gl > 0 || gloryNow > 0) "  ·  $gl / $gloryNow ☼" else "", color = if (cost > budgetNow || gl > gloryNow) P.crimson else P.gold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Text(lineupOf(data, r), color = P.bone, fontSize = 12.sp)
        // a template says how it plays (BUILDER-16)
        remember(r.name) { tc.engine.roster.Templates.named(data, r.name) }?.let { t ->
            Text(t.note, color = P.ash, fontSize = 11.sp, fontStyle = androidx.compose.ui.text.font.FontStyle.Italic)
            if (t.source != "built") Text("📖 " + t.source, color = P.ash, fontSize = 10.sp)
        }
        if (!legal) errors.take(2).forEach { Text("✖ $it", color = Color(0xFFD9534F), fontSize = 11.sp) }
        else if (warnings.isNotEmpty()) Text("⚠ ${warnings.size}", color = P.ash, fontSize = 11.sp)
        var rules by remember { mutableStateOf(false) }
        if (faction != null) Text(Tr.t("ui.builder.coreRules"), color = P.gold, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { rules = true }.padding(vertical = 4.dp))
        if (rules && faction != null) CoreRulesDialog(data, faction, r.variant) { rules = false }
        if (actions != null) Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically, content = actions)
    }
}

/** A card's tap, and (APP-115) its long-press when it has one. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
private fun Modifier.tapOrHold(onClick: (() -> Unit)?, onLongClick: (() -> Unit)?): Modifier = when {
    onClick == null -> this
    onLongClick == null -> clickable(onClick = onClick)
    else -> combinedClickable(onClick = onClick, onLongClick = onLongClick)
}

@Composable
private fun CompactWarbandCard(
    data: GameData, r: Roster, format: Format?, onClick: (() -> Unit)?, badge: String?, extra: (@Composable RowScope.() -> Unit)? = null, onLongClick: (() -> Unit)? = null,
) {
    val legal = remember(r, format) { legality(data, r, format).first.isEmpty() }
    val faction = factionOf(data, r)
    val cost = remember(r) { runCatching { Rosters.cost(data, r) }.getOrDefault(0) }
    Column(
        Modifier.fillMaxWidth().panel(false).tapOrHold(onClick, onLongClick).padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("${factionIcon(faction ?: "")} ${r.name}", color = P.bone, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            if (badge != null) Pill(badge, P.ash)
            extra?.invoke(this)
            Pill(if (legal) "✔" else "✖", if (legal) P.moss else P.crimson, filled = legal)
            Text("$cost ◈", color = P.gold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        Text(lineupOf(data, r), color = P.ash, fontSize = 12.sp, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
    }
}

// ---------------------------------------------------------------- builder: list of saved warbands

/** Home of the builder: the saved warbands, a way to start a new one, and import. [returnLabel] is set when the player came from the match setup. */
@Composable
fun BuilderScreen(
    returnLabel: String?, onBack: () -> Unit, onSavedReturn: () -> Unit,
    /** BUILDER-34: the campaign's own list, 700 ducats only, with no import but the copy from the Builder. */
    campaign: Boolean = false,
) {
    val data = Holder.data
    val device = rememberDevice()
    var refresh by remember { mutableStateOf(0) }
    val shelf: RosterShelf = if (campaign) CampaignRosters else RosterStore
    val saved = remember(refresh) { shelf.all(device) }
    var bringing by remember { mutableStateOf(false) }
    // the saved warband open in the editor, null for a new one or a template's copy
    var own by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<Pair<Roster?, String>?>(null) }   // (roster or null for new, faction)
    var chooseFaction by remember { mutableStateOf(false) }
    // BUILDER-27: a new warband's format, asked with its faction (the Options default picked)
    var newFormat by remember { mutableStateOf(Format.F700) }
    var chooseTemplate by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf<Roster?>(null) }
    var importing by remember { mutableStateOf(false) }
    var importReport by remember { mutableStateOf<String?>(null) }

    val ed = editing
    if (ed != null) {
        WarbandEditor(
            initial = ed.first, faction = ed.second, newFormat = newFormat, saveLabel = if (returnLabel != null) Tr.t("ui.builder.saveBack") else Tr.t("ui.save"),
            onCancel = { editing = null },
            onSave = { r, old ->
                if (!campaign) {
                    if (old != null && !old.equals(r.name, ignoreCase = true)) shelf.delete(device, old)
                    shelf.save(device, r)
                } else if (r.name.equals(own, ignoreCase = true)) shelf.save(device, r)
                else {
                    // nothing already approved is overwritten: a name another one has gets a number
                    own?.let { shelf.delete(device, it) }
                    shelf.save(device, r.copy(name = shelf.freeName(device, r.name)))
                }
                refresh++; editing = null
                if (returnLabel != null) onSavedReturn()
            },
            fixed = if (campaign) Format.F700 else null,
        )
        return
    }
    if (bringing) {
        BringWarbands(data, onBack = { bringing = false }, onBrought = { refresh++ })
        return
    }

    ScreenFrame(Tr.t(if (campaign) "ui.campaign.warbands" else "ui.menu.builder"), onBack, actions = {
        if (campaign) LobbyChip(Tr.t("ui.campaign.bring"), false, { bringing = true }) else LobbyChip(Tr.t("ui.builder.import.do"), false, { importing = true })
    }) {
        BuilderHome(
            data, saved, returnLabel, Modifier.weight(1f),
            onNew = { newFormat = if (campaign) Format.F700 else Format.byKey(Settings.ducats) ?: Format.F700; own = null; chooseFaction = true }, onTemplate = { chooseTemplate = true },
            onEdit = { r -> own = r.name; editing = r to (factionOf(data, r) ?: "Sultanate") },
            onDuplicate = { r ->
                val name = Tr.t("ui.builder.copyName", "name" to r.name)
                shelf.save(device, r.copy(name = if (campaign) shelf.freeName(device, name) else name)); refresh++
            },
            onDelete = { confirmDelete = it },
            empty = Tr.t(if (campaign) "ui.campaign.warbands.empty" else "ui.builder.empty"),
        )
    }
    if (chooseFaction) AlertDialog(
        onDismissRequest = { chooseFaction = false },
        title = { Text(Tr.t("ui.builder.chooseFaction")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!campaign) {
                    Text(Tr.t("ui.ducatsPer"), color = P.ash, fontSize = 12.sp)
                    Row(Modifier.scrollAcross(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Format.entries.forEach { f -> Chip(f.label, newFormat == f, { newFormat = f }) }
                    }
                }
                data.models.values.map { it.faction }.distinct().forEach { f ->
                    TacticalButton("${factionIcon(f)}  ${factionName(f)}", { chooseFaction = false; editing = null to f }, Modifier.fillMaxWidth(), filled = false)
                }
            }
        },
        confirmButton = { TextButton(onClick = { chooseFaction = false }) { Text(Tr.t("ui.cancel")) } },
        containerColor = P.slate,
    )
    // BUILDER-16: a template is copied into the editor as a new warband of your own; the template itself stays as it is
    if (chooseTemplate) TemplatePicker(data, onClose = { chooseTemplate = false }, category = if (campaign) Format.F700.key else null) { t ->
        chooseTemplate = false; own = null
        editing = t.roster().copy(name = Tr.t("ui.builder.mineName", "name" to t.name)) to t.faction
    }
    confirmDelete?.let { r ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text(Tr.t("ui.builder.delete.title", "name" to r.name)) },
            confirmButton = { TextButton(onClick = { shelf.delete(device, r.name); refresh++; confirmDelete = null }) { Text(Tr.t("ui.delete"), color = P.crimson) } },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text(Tr.t("ui.keep")) } },
            containerColor = P.slate,
        )
    }
    importReport?.let { msg ->
        AlertDialog(
            onDismissRequest = { importReport = null },
            title = { Text(Tr.t("ui.builder.tc.import")) },
            text = { Text(msg, fontSize = 13.sp, modifier = Modifier.verticalScroll(rememberScrollState())) },
            confirmButton = { TextButton(onClick = { importReport = null }) { Text(Tr.t("ui.ok")) } },
            containerColor = P.slate,
        )
    }
    if (importing) {
        var paste by remember { mutableStateOf("") }
        var note by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { importing = false },
            title = { Text(Tr.t("ui.builder.import.title")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(value = paste, onValueChange = { paste = it }, label = { Text(Tr.t("ui.builder.import.paste")) }, modifier = Modifier.fillMaxWidth(), maxLines = 5)
                    device.openTextFile?.let { open -> TacticalButton(Tr.t("ui.builder.import.file"), { open { paste = it } }, Modifier.fillMaxWidth(), filled = false) }
                    if (note.isNotEmpty()) Text(note, fontSize = 12.sp)
                }
            },
            confirmButton = {
                TextButton(enabled = paste.isNotBlank(), onClick = {
                    if (tc.engine.roster.TrenchCompanion.looksLike(paste)) {
                        val res = tc.engine.roster.TrenchCompanion.import(data, paste)
                        val r = res.roster
                        if (r == null) { note = res.warnings.joinToString("\n").ifEmpty { Tr.t("ui.builder.import.nothing") } }
                        else {
                            RosterStore.save(device, r); refresh++; importing = false
                            val problems = Rosters.validate(data, r).filter { it.severity == tc.engine.roster.Severity.ERROR }.map { it.text }
                            importReport = buildString {
                                append(Tr.t("ui.builder.import.done", "name" to r.name, "models" to Tr.n("ui.n.model", r.size), "cost" to Rosters.cost(data, r), "budget" to r.budget) + (r.variant?.let { v -> " (${tc.engine.roster.Variants.byId(v)?.name ?: v})" } ?: "") + ".")
                                if (res.warnings.isNotEmpty()) append("\n\n" + Tr.t("ui.builder.import.left") + "\n" + res.warnings.joinToString("\n") { "• $it" })
                                if (problems.isNotEmpty()) append("\n\n" + Tr.t("ui.builder.import.problems") + "\n" + problems.joinToString("\n") { "• $it" })
                            }
                        }
                        return@TextButton
                    }
                    val start = paste.indexOfFirst { it == '{' || it == '[' }
                    val n = if (start >= 0) RosterStore.import(device, paste.substring(start)) else 0
                    if (n > 0) { refresh++; importing = false } else note = Tr.t("ui.builder.import.nothing")
                }) { Text(Tr.t("ui.builder.import.do")) }
            },
            dismissButton = { TextButton(onClick = { importing = false }) { Text(Tr.t("ui.close")) } },
            containerColor = P.slate,
        )
    }
}

// ---------------------------------------------------------------- builder: editing one warband

@Composable
internal fun WarbandEditor(
    initial: Roster?, faction: String, newFormat: Format, saveLabel: String, onCancel: () -> Unit, onSave: (Roster, String?) -> Unit,
    /** BUILDER-34: the one format the list may be; its ducats and Glory, with no way to change them. */
    fixed: Format? = null,
) {
    val data = Holder.data
    var name by remember { mutableStateOf(initial?.name ?: Tr.t("ui.builder.newName", "faction" to faction)) }
    var budget by remember { mutableStateOf(fixed?.startDucats ?: maxOf(Rosters.MIN_BUDGET, initial?.budget ?: newFormat.startDucats)) }
    var glory by remember { mutableStateOf(fixed?.startGlory ?: initial?.glory ?: newFormat.startGlory) }
    // BUILDER-27: the format that sets the ducats and Glory; null is Custom (free − / +), where a list that fits no format opens unchanged
    var chosen by remember { mutableStateOf(fixed ?: if (initial == null) newFormat else Format.of(initial)) }
    var variant by remember { mutableStateOf(initial?.variant) }
    val counts = remember { mutableStateMapOf<String, Int>().apply { initial?.models?.let { putAll(it) } } }
    // SIM-25: the pieces kept in the Armoury (Grand Cannon gun batteries)
    val armoury = remember { mutableStateMapOf<String, Int>().apply { initial?.armoury?.let { putAll(it) } } }
    var tab by remember { mutableStateOf(if (initial == null) 1 else 0) }
    var showProblems by remember { mutableStateOf(false) }
    var showRules by remember { mutableStateOf(false) }
    // editor target: (base def, key being edited or null when adding)
    var edit by remember { mutableStateOf<Pair<ModelDef, String?>?>(null) }
    var leave by remember { mutableStateOf(false) }
    val device = rememberDevice()
    var presets by remember { mutableStateOf(PresetStore.all(device)) }
    // preset dialog: (variant id, name so far, already a preset?)
    var naming by remember { mutableStateOf<Triple<String, String, Boolean>?>(null) }
    /** BUILDER-7: a variant change that takes models or kit away, waiting for the player's OK. */
    var pendingVariant by remember { mutableStateOf<Rosters.Repair?>(null) }

    val vDef = Variants.byId(variant)
    val defs = data.models.values.filter { it.faction == faction && it.id !in Rosters.KIT_ENTRIES && Rosters.variantAllows(vDef, it.id) }
    fun maxOfKind(d: ModelDef): Int = vDef?.max?.get(d.id) ?: d.max ?: 6
    val live = Roster(name.trim(), counts.filterValues { it > 0 }.toMap(), budget, variant, glory, armoury.filterValues { it > 0 }.toMap())
    val gloryUsed = Rosters.gloryCost(data, live)
    val total = Rosters.cost(data, live)
    // BUILDER-9: each line's ducats with the variant's prices; the lines and the Armoury add up to the total
    val lines = Rosters.lineCosts(data, live)
    val budgetNow = budget + (vDef?.budgetAdjust ?: 0)
    val gloryNow = glory + (vDef?.gloryBonus ?: 0)
    val problems = if (live.models.isEmpty()) emptyList() else Rosters.validate(data, live)
    val errors = problems.filter { it.severity == Severity.ERROR }
    val warnings = problems.filter { it.severity == Severity.WARNING }
    // Units are added bare: only INNATE kit stays on the model (Mercenaries keep all of theirs and take nothing more).
    fun plainKey(d: ModelDef) = Rosters.bareKey(data, d.id)
    fun ofKind(id: String) = counts.entries.filter { it.key.substringBefore('+') == id }.sumOf { it.value }
    /** Another copy of this model would break a Limit "X" of the warband. */
    fun overLimit(key: String): Boolean {
        val cnt = Loadout.kitCounts(data, counts.toMap()); val d = data.model(key)
        val per = (d.weapons + d.gear.distinct()).groupingBy { it }.eachCount()
        return per.any { (id, k) -> !Rosters.isInnate(data, d, id) && (Loadout.limitOf(data, faction, id, vDef)?.let { (cnt[id] ?: 0) + k > it } == true) }
    }
    /** BUILDER-7: switch the warband's variant with the engine's repair ([Rosters.repairForVariant]); [pendingVariant] asks first when it takes anything away. */
    fun applyVariant(rep: Rosters.Repair) {
        variant = rep.roster.variant
        counts.clear(); rep.roster.models.forEach { (k, n) -> counts[k] = n }
        armoury.clear(); armoury.putAll(rep.roster.armoury)
    }
    fun pickVariant(id: String?) {
        val rep = Rosters.repairForVariant(data, live.copy(models = counts.toMap()), id)
        if (rep.removed.isEmpty() && rep.dropped.isEmpty() && rep.armouryDropped.isEmpty()) applyVariant(rep) else pendingVariant = rep
    }
    fun add(key: String) { counts[key] = (counts[key] ?: 0) + 1 }
    fun remove(key: String) { val n = counts[key] ?: 0; if (n <= 1) counts.remove(key) else counts[key] = n - 1 }

    BackHandler { leave = true }
    Column(Modifier.fillMaxSize().systemBarsPadding().displayCutoutPadding()) {
        // ---- top bar
        Column(Modifier.fillMaxWidth().background(P.iron).padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IconBtn("←", { leave = true })
                OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true, modifier = Modifier.weight(1f).field { if (name.isNotBlank() && live.models.isNotEmpty() && errors.isEmpty()) onSave(live, initial?.name) }, textStyle = androidx.compose.ui.text.TextStyle(fontSize = 15.sp))
                TacticalButton("💾 $saveLabel", { onSave(live, initial?.name) }, enabled = name.isNotBlank() && live.models.isNotEmpty() && errors.isEmpty())
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${factionIcon(faction)} ${factionName(faction)}", color = P.ash, fontSize = 12.sp)
                Spacer(Modifier.weight(1f))
                Text("$total / $budgetNow ◈", color = if (total > budgetNow) P.crimson else P.gold, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                if (chosen == null) {
                    Box(Modifier.testTag("ducats-less")) { IconBtn("−", { budget = maxOf(Rosters.MIN_BUDGET, budget - 50) }, size = 32) }
                    Box(Modifier.testTag("ducats-more")) { IconBtn("+", { budget += 50 }, size = 32) }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(Tr.t("ui.builder.glory"), color = P.ash, fontSize = 12.sp)
                val flex = chosen == Format.F900
                // BUILDER-27: Flex trades one Glory for 30 ducats and back, so its − / + move both
                Text(if (flex) Tr.t("ui.builder.flexRow", "glory" to glory, "ducats" to budget) else "", color = P.bone, fontSize = 12.sp, maxLines = 1, modifier = Modifier.weight(1f))
                Text("$gloryUsed / $gloryNow ☼", color = if (gloryUsed > gloryNow) P.crimson else P.amber, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                if (flex || chosen == null) {
                    fun setGlory(g: Int) { glory = g; if (flex) budget = Format.flex(g) }
                    Box(Modifier.testTag("glory-less")) { IconBtn("−", { setGlory(glory - 1) }, enabled = glory > if (flex) Format.FLEX_GLORY.first else 0, size = 32) }
                    Box(Modifier.testTag("glory-more")) { IconBtn("+", { setGlory(glory + 1) }, enabled = !flex || glory < Format.FLEX_GLORY.last, size = 32) }
                }
            }
            if (fixed == null) Row(Modifier.scrollAcross(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Format.entries.forEach { f ->
                    Chip(f.label, chosen == f, { if (chosen != f) { chosen = f; budget = f.startDucats; glory = f.startGlory } })
                }
                Chip(Tr.t("ui.builder.formatCustom"), chosen == null, { chosen = null })
            }
            // APP-72: which match format the lobby will list a Custom warband under
            val fits = Format.of(live)
            if (chosen == null) Text(if (fits != null) Tr.t("ui.builder.fits", "format" to fits.label) else Tr.t("ui.builder.fitsNone"), color = if (fits != null) P.ash else P.amber, fontSize = 12.sp)
            Box(Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)).background(P.slate)) {
                Box(Modifier.fillMaxWidth((total.toFloat() / maxOf(1, budgetNow)).coerceIn(0f, 1f)).fillMaxHeight().background(if (total > budgetNow) P.crimson else P.moss))
            }
            if (live.models.isNotEmpty()) Row(Modifier.clickable { showProblems = !showProblems }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (errors.isEmpty()) Pill(fits?.let { Tr.t("ui.builder.legalFor", "format" to it.label) } ?: Tr.t("ui.builder.legal"), P.moss, filled = true) else Pill("✖ ${errors.size}", P.crimson, filled = true)
                if (warnings.isNotEmpty()) Pill("⚠ ${warnings.size}", P.amber)
                Text(errors.firstOrNull()?.text ?: if (showProblems) "" else Tr.t("ui.builder.tapNotes"), color = if (errors.isEmpty()) P.ash else Color(0xFFD9534F), fontSize = 11.sp, maxLines = 2)
            }
            if (showProblems) Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                errors.drop(1).forEach { Text("✖ ${it.text}", color = Color(0xFFD9534F), fontSize = 11.sp) }
                warnings.forEach { Text("⚠ ${it.text}", color = P.ash, fontSize = 11.sp) }
            }
        }
        val flavours = Variants.forFaction(faction)
        // One row decides the warband's flavour: a Sultanate variant, or the Court's Deadly Sin.
        Column(Modifier.fillMaxWidth().background(P.iron).padding(start = 12.dp, end = 12.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Chip(Tr.t("ui.builder.coreRules"), showRules, { showRules = true }, color = P.gold)
                Text(WarbandRules.forRoster(faction, variant).joinToString(" + ") { it.title.substringBefore(" (") }, color = P.ash, fontSize = 11.sp, maxLines = 1)
            }
            if (flavours.isNotEmpty()) Row(Modifier.scrollAcross(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("⚑", fontSize = 16.sp)
                Chip(Tr.t("ui.builder.standard"), variant == null, { pickVariant(null) })
                flavours.forEach { v -> Chip(variantShort(v), variant == v.id, { pickVariant(v.id) }) }
            }
            vDef?.let { v ->
                Text(shownName(v.name) + (if (v.required.isNotEmpty()) " · " + Tr.t("ui.builder.needs") + " " + v.required.entries.joinToString(", ") { (id, r) -> (if (r.first == r.last) "${r.first}" else "${r.first}-${r.last}") + " " + shownName(data.models[id]?.name ?: id) } else ""), color = P.ash, fontSize = 11.sp)
                if (v.notSimulated.isNotEmpty()) Text("⚠ " + Tr.n("ui.builder.variantNotSim", v.notSimulated.size), color = P.amber, fontSize = 11.sp)
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(P.hair))

        // ---- panes
        @Composable
        fun rosterPane(mod: Modifier) {
            Column(mod.verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (counts.isEmpty()) Text(Tr.t("ui.builder.noModels"), color = P.ash, fontSize = 13.sp)
                counts.entries.sortedBy { data.models.keys.indexOf(it.key.substringBefore('+')) }.map { it.key to it.value }.forEach { (key, n) ->
                    val d = data.model(key)
                    val base = data.models.getValue(d.id)
                    Column(Modifier.fillMaxWidth().panel().padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        val merc = Rosters.fullyFixed(d)
                        val added = wbTokens(key).filter { !it.startsWith("~") && !it.startsWith("aura-") }
                        val diff = added.joinToString(", ") { t -> val id = t.removePrefix("dup:"); (if (t.startsWith("dup:")) Tr.t("ui.builder.second") + " " else "") + shownName(data.rules[id]?.name ?: data.weapons[id]?.name ?: id).substringBefore(" (") }
                        val preset = presets.firstOrNull { it.key == key }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            UnitFigure(d.id, 44.dp)
                            Text(shownName(Rosters.displayName(data, variant, key)), color = P.bone, fontWeight = FontWeight.Bold, fontFamily = serifFont, fontSize = 15.sp, modifier = Modifier.weight(1f))
                            if (preset != null) Pill("★ ${preset.name}", P.blue) else if (diff.isNotEmpty()) Pill(Tr.t("ui.builder.custom"), P.amber)
                            Text(priceText(lines[key] ?: 0, n * data.gloryCost(d)) + if (n > 1) " " + Tr.t("ui.builder.forN", "n" to n) else "", color = P.gold, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
                        if (merc) Text(Tr.t("ui.builder.merc"), color = P.ash, fontSize = 10.sp)
                        Text(statLine(data, d), color = P.bone, fontSize = 12.sp)
                        Text(kitLine(data, d).ifEmpty { Tr.t("ui.builder.noEquipment") }, color = P.ash, fontSize = 11.sp)
                        ModelInfo.profile(data, d).map { it.name.substringBefore(" (") }.filter { !it.startsWith("Aura of") }.takeIf { it.isNotEmpty() }?.let { Text("✦ " + it.joinToString(", ", transform = ::shownName), color = P.ash, fontSize = 11.sp) }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            IconBtn("−", { remove(key) }, size = 36)
                            Text("$n", color = P.bone, fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.width(28.dp), textAlign = TextAlign.Center)
                            IconBtn("+", { add(key) }, enabled = ofKind(d.id) < maxOfKind(base) && !overLimit(key), size = 36)
                            Spacer(Modifier.weight(1f))
                            if (!merc && diff.isNotEmpty()) IconBtn(if (preset != null) "★" else "☆", { naming = Triple(key, preset?.name ?: (d.name + " " + diff.replace("+ ", "+").replace("− ", "−").replace(", ", " ")).take(40), preset != null) }, color = P.gold, size = 36)
                            if (Rosters.opensEditor(vDef, d)) TacticalButton(Tr.t("ui.builder.kitButton"), { edit = base to key }, Modifier.height(36.dp))
                        }
                    }
                }
                // SIM-25: the Armoury (Sultanate p.21), what the engine offers for this warband; nothing for most
                val pieces = Rosters.armouryOptions(data, live)
                if (pieces.isNotEmpty()) Text(Tr.t("ui.builder.armoury"), color = P.ash, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                pieces.forEach { o ->
                    val n = armoury[o.id] ?: 0
                    Column(Modifier.fillMaxWidth().panel().padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(Tr.t("ui.builder.battery"), color = P.bone, fontWeight = FontWeight.Bold, fontFamily = serifFont, fontSize = 15.sp, modifier = Modifier.weight(1f))
                            Text(priceText(Rosters.armouryCost(data, Roster("", emptyMap(), armoury = mapOf(o.id to maxOf(1, n)))), 0) + if (n > 1) " " + Tr.t("ui.builder.forN", "n" to n) else "", color = P.gold, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
                        Text(Tr.t("ui.builder.battery.text"), color = P.ash, fontSize = 11.sp)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            IconBtn("−", { if (n <= 1) armoury.remove(o.id) else armoury[o.id] = n - 1 }, enabled = n > 0, size = 36)
                            Text("$n", color = P.bone, fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.width(28.dp), textAlign = TextAlign.Center)
                            IconBtn("+", { armoury[o.id] = n + 1 }, enabled = o.allowed, size = 36)
                            o.reason?.let { Text(it, color = P.ash, fontSize = 11.sp) }
                        }
                    }
                }
            }
        }
        @Composable
        fun catalogPane(mod: Modifier) {
            Column(mod.verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                defs.forEach { d ->
                    val have = ofKind(d.id)
                    val room = have < maxOfKind(d)
                    val shown = data.model(plainKey(d))
                    Column(Modifier.fillMaxWidth().panel().padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            UnitFigure(d.id, 44.dp)
                            Text(shownName(Rosters.displayName(data, variant, d.id)), color = P.bone, fontWeight = FontWeight.Bold, fontFamily = serifFont, fontSize = 15.sp, modifier = Modifier.weight(1f))
                            if (have > 0) Pill("$have", P.blue, filled = true)
                            (vDef?.max?.get(d.id) ?: d.max)?.let { Pill(Tr.t("ui.builder.max", "n" to it), P.ash) }
                            vDef?.required?.get(d.id)?.let { Pill(if (it.first == it.last) Tr.t("ui.builder.exactly", "n" to it.first) else Tr.t("ui.builder.needed", "from" to it.first, "to" to it.last), P.amber) }
                            Text(priceText(Rosters.marginalCost(data, variant, counts.toMap(), plainKey(d)), data.gloryCost(shown)), color = P.gold, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
                        Text(statLine(data, shown), color = P.bone, fontSize = 12.sp)
                        Text(kitLine(data, shown).ifEmpty { Tr.t("ui.builder.noEquipmentAdd") }, color = P.ash, fontSize = 11.sp)
                        val prof = ModelInfo.profile(data, shown).map { it.name.substringBefore(" (") }
                        if (prof.isNotEmpty()) Text("✦ " + prof.joinToString(", "), color = P.ash, fontSize = 11.sp)
                        val mine = presets.filter { it.key.substringBefore('+') == d.id && Rosters.presetFits(data, variant, it.key) }
                        if (mine.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(Tr.t("ui.builder.presets"), color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            Row(Modifier.scrollAcross(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                mine.forEach { pr ->
                                    val pd = runCatching { data.model(pr.key) }.getOrNull()
                                    if (pd != null) {
                                        Chip("★ ${pr.name} · ${priceText(Rosters.marginalCost(data, variant, counts.toMap(), pr.key), data.gloryCost(pd))}", false, { if (room && !overLimit(pr.key)) add(pr.key) }, color = P.blue, enabled = room && !overLimit(pr.key))
                                        IconBtn("✎", { naming = Triple(pr.key, pr.name, true) }, size = 30)
                                    }
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            TacticalButton(Tr.t("ui.builder.add"), { add(plainKey(d)) }, Modifier.height(36.dp), enabled = room)
                            if (Rosters.opensEditor(vDef, d)) TacticalButton(Tr.t("ui.builder.customize"), { edit = d to null }, Modifier.height(36.dp), filled = false, enabled = room)
                        }
                    }
                }
            }
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            if (maxWidth > 720.dp) Row(Modifier.fillMaxSize()) {
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    Text(Tr.t("ui.builder.yours", "n" to counts.values.sum()), color = P.ash, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 12.dp, top = 8.dp))
                    rosterPane(Modifier.weight(1f).fillMaxWidth())
                }
                Box(Modifier.fillMaxHeight().width(1.dp).background(P.hair))
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    Text(Tr.t("ui.builder.addUnits"), color = P.ash, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 12.dp, top = 8.dp))
                    catalogPane(Modifier.weight(1f).fillMaxWidth())
                }
            } else Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Chip(Tr.t("ui.builder.yoursTab", "n" to counts.values.sum()), tab == 0, { tab = 0 }, modifier0 = Modifier.weight(1f))
                    Chip(Tr.t("ui.builder.addUnitsTab"), tab == 1, { tab = 1 }, modifier0 = Modifier.weight(1f))
                }
                if (tab == 0) rosterPane(Modifier.weight(1f).fillMaxWidth()) else catalogPane(Modifier.weight(1f).fillMaxWidth())
            }
        }
    }

    edit?.let { (base, key) ->
        UnitEditor(base, key ?: plainKey(base), data, Tr.t(if (key == null) "ui.builder.doAdd" else "ui.builder.doApply"),
            variant = variant,
            others = counts.toMap().let { m -> if (key != null) m.toMutableMap().also { mm -> val n = mm[key] ?: 0; if (n <= 1) mm.remove(key) else mm[key] = n - 1 } else m },
            onPreset = { nk ->
                val extra = wbTokens(nk).filter { !it.startsWith("~") && !it.startsWith("aura-") }.joinToString(" ") { t -> (data.rules[t]?.name ?: data.weapons[t]?.name ?: t).substringBefore(" (") }
                naming = Triple(nk, presets.firstOrNull { it.key == nk }?.name ?: (base.name + if (extra.isEmpty()) " (" + Tr.t("ui.builder.bare") + ")" else " $extra").take(40), presets.any { it.key == nk })
            },
            onConfirm = { nk ->
                if (key == null) add(nk) else if (nk != key) { remove(key); add(nk) }
                edit = null
            },
            onCancel = { edit = null })
    }
    pendingVariant?.let { rep ->
        val vName = Variants.byId(rep.roster.variant)?.name ?: Tr.t("ui.builder.standardList", "faction" to factionName(faction))
        val lines = rep.dropped.groupingBy { it }.eachCount().map { (k, n) -> (if (n > 1) "$n × " else "") + shownName(Rosters.displayName(data, variant, k)) } +
            rep.removed.groupBy({ it.second }, { it.first }).map { (item, keys) ->
                val who = keys.sumOf { counts[it] ?: 0 }
                Tr.t("ui.builder.itemFrom", "item" to shownName(data.weapons[item]?.name ?: data.rules[item]?.name ?: item).substringBefore(" ("), "who" to (if (who == 1) shownName(Rosters.displayName(data, variant, keys.first())) else Tr.n("ui.n.model", who)))
            } + rep.armouryDropped.map { (_, n) -> (if (n > 1) "$n × " else "") + Tr.t("ui.builder.battery") }
        AlertDialog(
            onDismissRequest = { pendingVariant = null },
            title = { Text(Tr.t("ui.builder.change.title", "name" to vName)) },
            text = { Text(Tr.t("ui.builder.change.text", "list" to lines.joinToString("; ")), color = P.bone, fontSize = 13.sp) },
            confirmButton = { TextButton(onClick = { applyVariant(rep); pendingVariant = null }) { Text(Tr.t("ui.builder.change.do")) } },
            dismissButton = { TextButton(onClick = { pendingVariant = null }) { Text(Tr.t("ui.cancel")) } },
            containerColor = P.slate,
        )
    }
    naming?.let { (key, initial, existing) ->
        var nm by remember(key) { mutableStateOf(initial) }
        val d = runCatching { data.model(key) }.getOrNull()
        AlertDialog(
            onDismissRequest = { naming = null },
            title = { Text(if (existing) Tr.t("ui.builder.preset") else Tr.t("ui.builder.preset.save")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(value = nm, onValueChange = { nm = it }, modifier = Modifier.field(auto = true) { if (nm.isNotBlank()) { PresetStore.save(device, Preset(nm.trim(), key)); presets = PresetStore.all(device); naming = null } }, singleLine = true, label = { Text(Tr.t("ui.builder.preset.name")) })
                    if (d != null) Text("${shownName(d.name)} · ${kitLine(data, d).replace("\n", " ").ifEmpty { Tr.t("ui.builder.noEquipmentLow") }} · ${priceText(data.totalCost(d), data.gloryCost(d))}", color = P.ash, fontSize = 11.sp)
                    if (existing) TextButton(onClick = { PresetStore.delete(device, key); presets = PresetStore.all(device); naming = null }) { Text(Tr.t("ui.builder.preset.delete"), color = P.crimson) }
                }
            },
            confirmButton = { TextButton(enabled = nm.isNotBlank(), onClick = { PresetStore.save(device, Preset(nm.trim(), key)); presets = PresetStore.all(device); naming = null }) { Text(Tr.t("ui.save")) } },
            dismissButton = { TextButton(onClick = { naming = null }) { Text(Tr.t("ui.cancel")) } },
            containerColor = P.slate,
        )
    }
    if (showRules) CoreRulesDialog(data, faction, variant) { showRules = false }
    if (leave) AlertDialog(
        onDismissRequest = { leave = false },
        title = { Text(Tr.t("ui.builder.leave.title")) },
        confirmButton = { TextButton(onClick = { leave = false; onCancel() }) { Text(Tr.t("ui.builder.leave.do"), color = P.crimson) } },
        dismissButton = { TextButton(onClick = { leave = false }) { Text(Tr.t("ui.builder.leave.stay")) } },
        containerColor = P.slate,
    )
}

/** The warband's core rules: the faction's, then its variant's (for the Court, its Deadly Sin), and the Goetic Powers only that variant can take. */
@Composable
internal fun CoreRulesDialog(data: GameData, faction: String, variant: String?, onClose: () -> Unit) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxWidth(0.94f).fillMaxHeight(0.88f).panel().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(Tr.t("ui.builder.coreRulesHead"), color = P.gold, fontWeight = FontWeight.Bold, fontFamily = serifFont, fontSize = 16.sp, modifier = Modifier.weight(1f))
                IconBtn("✕", onClose, size = 36)
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                WarbandRules.forRoster(faction, variant).forEach { set ->
                    Text(set.title, color = P.bone, fontWeight = FontWeight.Bold, fontFamily = serifFont, fontSize = 15.sp, modifier = Modifier.padding(top = 4.dp))
                    if (set.summary.isNotBlank()) Text(set.summary, color = P.ash, fontSize = 12.sp)
                    set.rules.forEach { r ->
                        Column(Modifier.fillMaxWidth().padding(top = 2.dp), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("✦ ${shownName(r.name)}", color = P.bone, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                if (!r.sim) Pill(Tr.t("ui.builder.notSim"), P.amber)
                            }
                            Text(r.text, color = P.ash, fontSize = 12.sp)
                        }
                    }
                }
                Variants.byId(variant)?.takeIf { faction == "Court" }?.let { v ->
                    val powers = WarbandRules.variantPowers(data, v.id)
                    if (powers.isNotEmpty()) {
                        Text(Tr.t("ui.builder.goeticOnly"), color = P.bone, fontWeight = FontWeight.Bold, fontFamily = serifFont, fontSize = 15.sp, modifier = Modifier.padding(top = 4.dp))
                        Text(powers.joinToString(", ") + ".", color = P.ash, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}
