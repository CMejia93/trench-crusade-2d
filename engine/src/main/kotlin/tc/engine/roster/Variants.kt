package tc.engine.roster

/**
 * A warband variant (Fida'i of Alamut, House of Wisdom, Defenders of the Iron Wall): which entries it forbids, requires or
 * limits differently. Checked against the V1.1 compendia: Sultanate, New Antioch (Papal States, Éire, Alba, Abyssinia), Free State of Prussia, Trench Pilgrims (Cavalcade, Saint Methodius), Procession (Saint Lazarus, Blessed Flock) and the Court
 * (see the audit files in docs, named after the factions); the rest was built from the 1.0.2 books.
 */
data class Variant(
    val id: String,
    val name: String,
    val faction: String,
    val forbidden: Set<String> = emptySet(),
    /** Entries only this variant has. */
    val own: Set<String> = emptySet(),
    val required: Map<String, IntRange> = emptyMap(),
    /** Warband limits that replace the entry's usual "0-n". */
    val max: Map<String, Int> = emptyMap(),
    /** Rules of the variant the simulator does not apply. */
    val notSimulated: List<String> = emptyList(),
    /** Gear, weapons and abilities the variant forbids outright. */
    val forbiddenKit: Set<String> = emptySet(),
    /** Ducats added to (or, negative, taken off) the game size: the warband has this many more or fewer to spend. */
    val budgetAdjust: Int = 0,
    /** Extra Glory Points the warband has to spend. */
    val gloryBonus: Int = 0,
    /** Warband limits of weapons and rules that replace the usual ones. */
    val kitLimit: Map<String, Int> = emptyMap(),
    /** Item -> the only model entries that may carry it. */
    val kitOnly: Map<String, Set<String>> = emptyMap(),
    /** Item -> model entries that may not carry it. */
    val kitBan: Map<String, Set<String>> = emptyMap(),
    /** Item -> at most this many models may carry it. */
    val modelsWith: Map<String, Int> = emptyMap(),
    /** Only these model entries may carry HEAVY weapons (null = no such rule), apart from the [heavyExempt] items. */
    val heavyOnly: Set<String>? = null,
    val heavyExempt: Set<String> = emptySet(),
    /** At most this many HEAVY Ranged Weapons in the warband, not counting the [heavyExempt] items (0 = no such rule). */
    val heavyRangedMax: Int = 0,
    /** Items that must be carried, and by how many models. */
    val requiredKit: Map<String, IntRange> = emptyMap(),
    /** False when the warband does not need its Lieutenant. */
    val needsLieutenant: Boolean = true,
    /** Entries that may also take Battlekit from the faction's own Armoury Table, so the variant's bans and armour restrictions do not apply to them (the Prussian Feldkaplan). */
    val naKit: Set<String> = emptySet(),
    /** Items whose "REQ:" restriction (ELITE only, ...) the variant lifts. */
    val reqLifted: Set<String> = emptySet(),
    /** Price of an item in this variant, replacing the armoury price. */
    val kitCost: Map<String, Int> = emptyMap(),
    /** BUILDER-8: entries this variant prints under another name (entry id to printed name): Prussia's Lieutenant is the Hauptmann. */
    val renames: Map<String, String> = emptyMap(),
    /** Cold Steel: the first copy of each Melee Weapon the warband buys costs half. */
    val coldSteel: Boolean = false,
    /** Rules every model of an entry carries for free ("*" = every entry); they are added when the warband is played and validated. */
    val grants: Map<String, List<String>> = emptyMap(),
    /** Granted rules that a Yoke Fiend wearing a Restraining Muzzle does not get (the Sin abilities of the Court). */
    val unmuzzled: Set<String> = emptySet(),
    /** Items with any of these tags are not allowed (Gluttony: CONSUMABLE Battlekit). */
    val noTags: Set<String> = emptySet(),
    /** Entries that share one warband limit: (entry ids, most models) - Hell Knights and Sin Eaters together. */
    val groupMax: List<Pair<Set<String>, Int>> = emptyList(),
    /** Entries that always have their `fixed` Battlekit and cannot have any other (the Sipahi uses the Mamluk Faris Mercenary entry, Mercenaries p.5 and p.12). */
    val fixedKitOnly: Set<String> = emptySet(),
    /** Entry -> ducats its Battlekit must add up to at least (Golden Seat of Greed). */
    val minKit: Map<String, Int> = emptyMap(),
    /** Entry -> the variant's own price in place of its usual one. */
    val modelPrice: Map<String, Price> = emptyMap(),
    /** Entry -> Goetic Powers it may take beyond the usual number. */
    val extraSlots: Map<String, Int> = emptyMap(),
    /** Pieces of Battlekit from other armouries a Hell Knight may be given (Envious Eyes). */
    val borrowedKit: Int = 0,
    /** False when the warband has no Praetor or Sorcerer entry (Black Klismos of Envy). */
    val needsPraetor: Boolean = true,
    /** False when the Wretched need not be outnumbered by DEMONIC models (Flesh Divan of Lust). */
    val wretchedLimit: Boolean = true,
    /** Other factions' armouries (data tags NA, TP) the warband may buy 1 piece of Battlekit from each (Weapon Collections, House of Wisdom, Sultanate p.23). */
    val collections: List<String> = emptyList(),
    /** Items from other armouries the variant adds to the faction's own Armoury (Saint Methodius's Automatic Rifle, Trench Pilgrims p.16). */
    val extraKit: Set<String> = emptySet(),
)

/** What a model costs in a variant: ducats and Glory Points instead of the entry's own price. [firstOnly]: only the first such model. */
data class Price(val ducats: Int, val glory: Int, val firstOnly: Boolean = false)

/** The Sipahi Automaton Cavalry entries, one per Mamluk Faris loadout (Sultanate p.19, Mercenaries p.12). */
val SIPAHI = setOf("sipahi-automaton", "sipahi-automaton-polearm", "sipahi-automaton-pistol")

/** The Mamluk Faris Mercenary (0-1, Mercenaries p.12), one entry per loadout for each faction that hires it: at most 1 of each set in any warband. */
val MAMLUK = listOf("antioch", "sultanate").map { f -> setOf("mamluk-faris-$f", "mamluk-faris-$f-polearm", "mamluk-faris-$f-pistol") }

object Variants {
    val all: List<Variant> = listOf(
        Variant("fidai", "Fida'i of Alamut - The Cabal of Assassins", "Sultanate",
            forbidden = setOf("yuzbasi", "jabirean-alchemist", "janissary", "lion-of-jabir", "brazen-bull"),
            own = setOf("master-assassin", "dervish"),
            required = mapOf("master-assassin" to 1..1),
            max = mapOf("sultanate-assassin" to 2, "dervish" to 4),
            notSimulated = listOf("Killing Squad Fireteam", "Secret Paths / Hallucinogen Disguise deployment abilities", "Bow of Alamut Temporal Slipstream"),
        ),
        Variant("wisdom", "The House of Wisdom", "Sultanate",
            forbidden = setOf("yuzbasi", "janissary", "sultanate-assassin"),
            own = setOf("janissary-faris", "takwin-homunculus", "azeb-kavass-skirmisher", "azeb-kavass-flamer"),
            required = mapOf("jabirean-alchemist" to 1..2),
            max = mapOf("lion-of-jabir" to 3, "janissary-faris" to 2, "jabirean-alchemist" to 2),
            collections = listOf("NA", "TP"),
            notSimulated = listOf("Alchemist secrets: Cartography & Geometry, Chemistry & Alchemy and Secrets of Takwin", "Enslaved Mind (Fireteam with another model)"),
        ),
        Variant("ironwall", "Defenders of the Iron Wall", "Sultanate",
            forbidden = setOf("yuzbasi", "lion-of-jabir", "sultanate-assassin", "master-assassin", "janissary"),
            own = setOf("silahdar", "janissary-officer") + SIPAHI,
            required = mapOf("silahdar" to 1..1),
            max = mapOf("sultanate-sapper" to 4, "janissary-officer" to 2) + SIPAHI.associateWith { 1 },
            // up to 1 Sipahi (p.19), whichever of the Mamluk Faris's three loadouts it has (Mercenaries p.12)
            groupMax = listOf(SIPAHI to 1),
            fixedKitOnly = SIPAHI,
            forbiddenKit = setOf("cloak-of-alamut", "wind-amulet"),
            grants = mapOf("*" to listOf("marksmanship-iron-wall", "siege-jezzail-teams"), "sultanate-sapper" to listOf("sappers-corps")),
            notSimulated = listOf("Grand Cannon gun batteries and Unstoppable Object push", "Anqa Guard, Explosive Charges, Iron Wall Kalkan (Othismos)", "Banner of Desert Wind's LEADER Keyword (as with the Troop Flag)"),
        ),
        // ---- New Antioch (1.0.2 book, "Warband Variants")
        Variant("papal", "Papal States Intervention Force", "New Antioch",
            forbiddenKit = setOf("trench-mole"),
            required = mapOf("trench-cleric" to 1..1),
            needsLieutenant = false,
            budgetAdjust = -200, gloryBonus = 11,
            requiredKit = mapOf("supreme-pontiffs-crucifix" to 1..1),
            grants = mapOf("trench-cleric" to listOf("lector", "arise-and-be-healed")),
            notSimulated = listOf("Specialist Force is a campaign rule: here the warband has 200 fewer ducats and 11 more Glory than the game size"),
        ),
        Variant("eire", "Éire Rangers", "New Antioch",
            max = mapOf("mech-infantry" to 1, "combat-engineer" to 4, "trench-cleric" to 2),
            kitLimit = mapOf("satchel-charge" to 4),
            modelsWith = mapOf("great-sword-axe" to 3),
            kitBan = mapOf("great-sword-axe" to setOf("mech-infantry")),
            kitOnly = mapOf("reinforced-armour" to setOf("mech-infantry"), "machine-armour" to setOf("mech-infantry")),
            heavyOnly = setOf("mech-infantry"), heavyExempt = setOf("great-sword-axe", "satchel-charge"),
            grants = mapOf(
                "lieutenant" to listOf("loose-formation"),
                "trench-cleric" to listOf("eire-cleric-drop", "arise-and-be-healed", "away-serpents"),
                "*" to listOf("hit-and-run"),
            ),
            notSimulated = listOf("Followers of Saint Patrick (Patrons are not simulated)"),
        ),
        Variant("alba", "Kingdom of Alba Assault Detachment", "New Antioch",
            kitLimit = mapOf("automatic-shotgun" to 1, "grenade-launcher" to 1, "machine-gun" to 1, "sniper-rifle" to 1, "submachine-gun" to 1, "dum-dum-bullets" to 3),
            kitOnly = mapOf("reinforced-armour" to setOf("lieutenant", "mech-infantry"), "machine-armour" to setOf("lieutenant", "mech-infantry")),
            kitCost = mapOf("great-sword-axe" to 7),
            coldSteel = true,
            grants = mapOf(
                "*" to listOf("brave", "rampant-charge", "celtic-machine-armour"),
                "lieutenant" to listOf("highland-strength"),
                "shock-trooper" to listOf("reiver-legacy"),
                "mech-infantry" to listOf("melee-focused"),
            ),
            notSimulated = listOf("Rampant Charge (IGNORE DEFENDED OBSTACLE: obstacles are never defended in the simulator)", "Cold Steel halves the first copy of each Melee Weapon (the discount is in the warband total, not in a model's own price)"),
        ),
        Variant("prussia", "Free State of Prussia", "New Antioch",
            forbidden = setOf("trench-cleric"),
            own = setOf("feldkaplan"),
            required = mapOf("shock-trooper" to 2..8),
            max = mapOf("sniper-priest" to 1, "mech-infantry" to 1, "shock-trooper" to 8),
            forbiddenKit = setOf("trench-mole", "grenade-launcher", "martyrdom-pills"),
            kitLimit = mapOf("submachine-gun" to 4, "machine-gun" to 1, "sniper-rifle" to 2),
            kitCost = mapOf("incendiary-grenade" to 15),
            // the Prussian entries "1 Hauptmann", "Prussian Yeomen" and "2 - 8 Stosstruppen"; the assembly guide names one model "Prussian Yeoman" and "Stosstruppen"
            renames = mapOf("lieutenant" to "Hauptmann", "shock-trooper" to "Stosstruppen", "yeoman" to "Prussian Yeoman"),
            naKit = setOf("feldkaplan"),
            kitOnly = mapOf("reinforced-armour" to setOf("lieutenant", "mech-infantry"), "machine-armour" to setOf("lieutenant", "mech-infantry")),
            reqLifted = setOf("automatic-pistol"),
            grants = mapOf("*" to listOf("masters-of-the-grenade"), "shock-trooper" to listOf("light-melee"), "combat-engineer" to listOf("prussian-engineer")),
        ),
        Variant("abyssinia", "Expeditionary Forces of Abyssinia", "New Antioch",
            forbidden = setOf("sniper-priest"),
            own = setOf("holy-warrior"),
            forbiddenKit = setOf("trench-mole"),
            max = mapOf("combat-medic" to 2, "holy-warrior" to 2, "trench-cleric" to 1),
            kitLimit = mapOf("misericordia" to 2),
            kitBan = mapOf("machine-armour" to setOf("mech-infantry")),
            heavyRangedMax = 3, heavyExempt = setOf("satchel-charge"),
            grants = mapOf("lieutenant" to listOf("short-range-marksmanship"), "yeoman" to listOf("short-range-marksmanship")),
        ),

        // ---- Trench Pilgrims (V1.1 compendium p.14)
        Variant("cavalcade", "Cavalcade of the Tenth Plague", "Trench Pilgrims",
            max = mapOf("ecclesiastic-prisoner" to 2),                          // The Unclean
            modelPrice = mapOf("communicant" to Price(0, 5)),                   // Stolen Communicants: 5 Glory, no ducats
            forbiddenKit = setOf("martyr-penitent"),                            // Heaven Awaits
            kitBan = mapOf("sacrificial-lamb" to setOf("ecclesiastic-prisoner")),   // Only the Righteous
            grants = mapOf("war-prophet" to listOf("day-of-his-wrath"), "trench-pilgrim" to listOf("heaven-awaits")),
            notSimulated = listOf(
                "Day of His Wrath ACTION (War Prophet)", "Favour of the Lord (1 BLESSING MARKER at the start of each Turn)",
                "Hyssop Weave: Purifying Rite ACTION", "Sacrificial Lamb: Warded by Blood", "Blood of the Lamb: the Castigators' extra Battle Scar (campaign)",
            ),
        ),

        // ---- Trench Pilgrims: War Pilgrimage of Saint Methodius (V1.1 compendium pp.15-17)
        Variant("methodius", "War Pilgrimage of Saint Methodius", "Trench Pilgrims",
            // Communicant Heresy: no Communicants, Mendelist Ammo Monks or Communicant Anti-Tank Hunters
            forbidden = setOf("communicant", "ammo-monk-pilgrims", "communicant-anti-tank-hunter-pilgrims"),
            max = mapOf("anchorite-shrine" to 2, "stigmatic-nun" to 3),         // Anchorite Cloister; Chaste Order
            forbiddenKit = setOf("martyr-penitent"),                            // Treasure in Heaven
            kitBan = mapOf("martyrdom-device" to setOf("ecclesiastic-prisoner")),   // Mortal Sin
            // Ranged Weapons (p.16): they replace the Trench Pilgrims Armoury entries, priced in ducats with no Glory
            extraKit = setOf("automatic-rifle"),
            kitCost = mapOf("automatic-rifle" to 40, "machine-gun" to 50, "submachine-gun" to 30),
            kitLimit = mapOf("automatic-rifle" to 1, "machine-gun" to 2, "submachine-gun" to 1),
            grants = mapOf("anchorite-shrine" to listOf("anchorite-armoury", "mortal-sin"), "trench-pilgrim" to listOf("treasure-in-heaven")),
            notSimulated = listOf(
                "Autocannon Full Auto", "Gas Censer: Cloud of Gas", "Trench Mortar: High Trajectory (6\" minimum range)",
                "Grand Anchorite: Impossible to Stop", "Holy Diesel Engine: Advanced Design", "Piston Legs: Grind to Dust ACTION",
                "Wrathful Cherub Face: Cower Before The Lord", "Hallowed Anchorite (campaign)", "Followers of Saint Methodius (Patron, campaign)",
            ),
        ),

        // ---- Procession of the Sacred Affliction (V1.1 compendium pp.39-44)
        Variant("lazarus", "The Knights of Saint Lazarus", "Procession",
            own = setOf("leper-knight"),                                        // Knightly Order: the Castigator entry as a Leper-Knight
            required = mapOf("leper-knight" to 1..3, "procession-stigmatic-nun" to 1..6),
            max = mapOf("leper-knight" to 3, "procession-stigmatic-nun" to 6),  // Sacred Code: 1-6 Nuns
            forbidden = setOf("lazarist-communicant", "lazarist-castigator"),
            // Blessed Armoury: no Ranged Weapon over 15 ducats or costing Glory
            forbiddenKit = setOf("flamethrower", "punt-gun", "sniper-rifle", "submachine-gun"),
            kitCost = mapOf("automatic-pistol" to 15, "great-sword-axe" to 7),
            notSimulated = listOf("Knightly Code (Leper-Knight)", "Sacred Code: no voluntary Retreat ACTION", "Followers of Saint Lazarus (Temporal Lord Patron, campaign)"),
        ),
        Variant("flock", "Procession of the Blessed Flock", "Procession",
            required = mapOf("lazarist-castigator" to 1..3, "lazarist-communicant" to 1..6),   // Shepherds and Lambs
            max = mapOf("lazarist-castigator" to 3, "lazarist-communicant" to 6, "procession-stigmatic-nun" to 2),
            forbidden = setOf("procession-anchorite-shrine", "leper-pilgrim"),                 // Dishevelled Procession
            forbiddenKit = setOf("automatic-pistol", "semi-automatic-rifle", "sniper-rifle", "submachine-gun", "incendiary-grenade", "reinforced-armour"),   // Scavenged Armoury
            grants = mapOf("procession-ecclesiastic-prisoner" to listOf("flagellant-flock"), "lazarist-communicant" to listOf("shepherds-and-lambs")),
            notSimulated = listOf("Guidance (a Communicant far from a Castigator rolls Risky)"),
        ),

        // ---- Heretic Legions (V1.1 compendium pp.14-16)
        Variant("ghosts", "Trench Ghosts", "Heretic Legions",
            own = setOf("barbed-wire-banshee"),
            groupMax = listOf(setOf("chorister", "barbed-wire-banshee") to 1),   // a Barbed Wire Banshee instead of a Chorister
            // Enemies of All: no Mercenaries; Lost Souls: no ARTIFICIAL models
            forbidden = setOf("goetic-warlock-legions", "sin-eater-legions", "war-wolf", "artillery-witch"),
            forbiddenKit = setOf("hellbound-soul-contract", "infernal-brand"),
            // Lost Souls: the Anointed lose their Infernal Brand and still cost 95 (the brand comes off when the warband is played; the price is the entry's)
            grants = mapOf("anointed-heavy-infantry" to listOf("~infernal-brand", "lost-souls-anointed"), "*" to listOf("semi-corporeal", "slow-and-creeping", "undead-horror")),
            notSimulated = listOf(
                "Sarcophagus Mine: Trigger ACTION", "Slow and Creeping: Dash ACTION at 3\"", "Tank Palanquin: Death From On High",
            ),
        ),
        Variant("avarice", "Knights of Avarice", "Heretic Legions",
            collections = listOf("NA", "SULTANATE"),                            // Corrupt Merchants
            forbidden = setOf("death-commando"),                                // Infernal Rivalry
            max = mapOf("goetic-warlock-legions" to 2),
            modelPrice = mapOf("goetic-warlock-legions" to Price(110, 0, firstOnly = true)),
            // Preserve the Loot: nothing that has or gives FIRE or SHRAPNEL; the Grenade Launcher is sold with GAS instead
            noTags = setOf("FIRE", "SHRAPNEL"),
            forbiddenKit = setOf("incendiary-ammunition", "grenade-launcher"),
            grants = mapOf("artillery-witch" to listOf("~infernal-bomb", "gas-bombs", "gas-bombs-witch"), "heretic-priest" to listOf("price-of-greed")),
            notSimulated = listOf(
                "Gas Bombs: Choking Gas", "Price of Greed ACTION", "Coin Hammer: Rune of Mammon", "Golden Calf Altar", "Standard of Mammon: Kneel Before Me",
                "Tarnished Armour: Target of Wrath", "Worship Mammon (Patron, campaign)",
            ),
        ),

        // ---- Heretic Naval Raiders (V1.1 compendium pp.35-38)
        Variant("choir", "The Drowned Choir", "Heretic Naval Raiders",
            required = mapOf("drowned-chorister" to 1..3), max = mapOf("drowned-chorister" to 3),   // A Song Within the Deep
            requiredKit = mapOf("leviathal-chorus" to 1..1),
            forbidden = setOf("heretic-captain", "abyssal-commando", "sea-hag", "anointed-heretic-raider"),   // To No Purpose Save Their Own
            modelPrice = mapOf("naval-wretched" to Price(30, 0)),                                           // A Wretched Chorus
            grants = mapOf("naval-wretched" to listOf("wretched-chorus"), "drowned-chorister" to listOf("mounting-madness")),
            notSimulated = listOf("Dread Harmony (enemy Success Rolls within 8\" become Risky)"),
        ),
        Variant("shoal", "The Leviathan Shoal", "Heretic Naval Raiders",
            max = mapOf("anointed-heretic-raider" to 4),                                                     // Only the Strong Survive
            forbidden = setOf("drowned-chorister", "naval-wretched", "sea-hag"),
            kitLimit = mapOf("sacrificial-blade" to 4),                                                      // Charge and Rend
            reqLifted = setOf("sacrificial-blade"),
            kitOnly = mapOf("sacrificial-blade" to setOf("heretic-captain", "abyssal-commando", "anointed-heretic-raider", "goetic-warlock-naval", "sin-eater-naval")),
            grants = mapOf("*" to listOf("feeding-frenzy"), "anointed-heretic-raider" to listOf("chosen-sons"), "heretic-captain" to listOf("shoal-strong-captain")),
            notSimulated = listOf("Chosen Sons (TOUGH after the first melee Out of Action)"),
        ),

        // ---- Cult of the Black Grail: Dirge of the Lost Hegemon (V1.1 compendium pp.17-18)
        Variant("dirge", "Dirge of the Lost Hegemon", "Black Grail",
            own = setOf("bereaved", "executor"),
            required = mapOf("executor" to 1..1),                                                            // The Executor
            forbidden = setOf("lord-of-tumours", "amalgam", "grail-thrall"),                                  // The Fallen; Grail Thralls become the Bereaved
            max = mapOf("plague-knight" to 2, "grail-hound" to 2, "herald-of-beelzebub" to 2),               // The Lost
            forbiddenKit = setOf("beelzebubs-axe", "black-grail-shield"),                                     // Dishonoured
            kitLimit = mapOf("putrid-shotgun" to 3, "viscera-cannon" to 3),                                   // Hegemon's Last Blessing
            reqLifted = setOf("viscera-cannon"),
            grants = mapOf("executor" to listOf("hegemons-will"), "plague-knight" to listOf("hegemons-will")),
            notSimulated = listOf("Hegemon's Will: Command Bereaved ACTION", "Broken Crown: Locus of Despair"),
        ),

        // ---- The Court of the Seven-Headed Serpent: the seven Deadly Sins (October Rules Review 2026)
        Variant("pride", "The High Cathedra of Pride", "Court",
            requiredKit = mapOf("troop-flag-pride" to 1..1),
            forbiddenKit = setOf("troop-flag"),
            grants = mapOf(
                "praetor" to listOf("superior"), "sorcerer" to listOf("superior"),
                "yoke-fiend" to listOf("prideful"),
                "desecrated-saint" to listOf("oppressive-brilliance"),
                "*" to listOf("non-pavebo", "burning-shame", "proud-standard"),
            ),
            unmuzzled = setOf("prideful"),
            notSimulated = listOf("Glorious Advance (Petals of Blood Roses): the BLAST redirection is not applied"),
        ),
        Variant("greed", "The Golden Seat of Greed", "Court",
            max = mapOf("goetic-warlock" to 2),
            minKit = mapOf("praetor" to 50, "sorcerer" to 50, "hell-knight" to 50, "yoke-fiend" to 35, "yoke-fiend-muzzled" to 35),   // p.20: Yoke Fiends 35
            reqLifted = setOf("reinforced-armour"),
            modelPrice = mapOf("goetic-warlock" to Price(100, 0, firstOnly = true)),
            extraSlots = mapOf("goetic-warlock" to 1),
            grants = mapOf(
                "yoke-fiend" to listOf("greedy"),
                "desecrated-saint" to listOf("amass-wealth"),
                "goetic-warlock" to listOf("warlock-of-greed"),
                "*" to listOf("avaritian-audit", "mammonite-trade-network", "prince-of-greed"),
            ),
            unmuzzled = setOf("greedy"),
            notSimulated = listOf("Mammonite Trade Network and the Bank of Mammon Patron are campaign rules", "The Goetic Warlock's ELITE Keywords apply to every Warlock; only the first costs 100 ducats"),
        ),
        Variant("lust", "The Flesh Divan of Lust", "Court",
            forbiddenKit = setOf("flamethrower", "heavy-flamethrower", "altar-of-torment"),
            kitLimit = mapOf("reinforced-armour" to 1, "altar-of-torment-lust" to 3),
            reqLifted = setOf("iron-maiden-flail", "torture-instrument"),
            wretchedLimit = false,
            grants = mapOf(
                "yoke-fiend" to listOf("lustful"),
                "wretched" to listOf("mutual-satisfaction"), "wretched-arquebus" to listOf("mutual-satisfaction"),
                "desecrated-saint" to listOf("penetrating-gaze"),
                "*" to listOf("vetiti-voluptas"),
            ),
            unmuzzled = setOf("lustful"),
        ),
        Variant("envy", "The Black Klismos of Envy", "Court",
            forbidden = setOf("praetor", "sorcerer"),
            required = mapOf("hell-knight" to 2..5),
            max = mapOf("hell-knight" to 5, "desecrated-saint" to 2),
            needsPraetor = false,
            borrowedKit = 2,
            kitLimit = mapOf("iron-maiden-flail-saint" to 2),
            grants = mapOf(
                "hell-knight" to listOf("petty-noble"),
                "yoke-fiend" to listOf("envious"),
                "desecrated-saint" to listOf("maw-of-comparison"),
                "*" to listOf("potestas-negata", "envious-eyes"),
            ),
            unmuzzled = setOf("envious"),
            notSimulated = listOf("Envious Eyes: the Heretic Legions armoury is not in the data yet (New Antioch, Trench Pilgrims and Sultanate are)"),
        ),
        Variant("gluttony", "The Hungering Throne of Gluttony", "Court",
            max = mapOf("pit-locust" to 4),
            groupMax = listOf(setOf("hell-knight", "sin-eater") to 3),
            forbiddenKit = setOf("chthonic-vessel", "incendiary-ammunition", "unholy-trinket"),
            noTags = setOf("CONSUMABLE"),
            modelPrice = mapOf("sin-eater" to Price(140, 0)),
            extraSlots = mapOf("sin-eater" to 1, "pit-locust" to 1),
            grants = mapOf(
                "yoke-fiend" to listOf("gluttonous"),
                "desecrated-saint" to listOf("leeching-presence"),
                "praetor" to listOf("starving-elite"), "sorcerer" to listOf("starving-elite"), "hell-knight" to listOf("starving-elite"),
                "hunter-left-hand-path" to listOf("starving-elite"), "sin-eater" to listOf("sin-eater-glutton", "starving-elite"),
                "*" to listOf("omnia-devoranda", "conspicuous-consumption", "overindulgence", "starving-masses"),
            ),
            unmuzzled = setOf("gluttonous"),
            notSimulated = listOf("Seek Exploration (Desecrated Saint): a campaign Exploration Step Skill, with no effect in a single game"),
        ),
        Variant("wrath", "The Iron Curule of Wrath", "Court",
            max = mapOf("pit-locust" to 5),
            forbiddenKit = setOf("fiendbound-gatling-gun", "serpent-assault-gun"),
            kitLimit = mapOf("heavy-flamethrower" to 3, "hellblade" to 99),
            grants = mapOf(
                "pit-locust" to listOf("insectile-stingers-fire"),   // FIRE instead of SHRAPNEL in their Insectile Stingers (p.36)
                "yoke-fiend" to listOf("wrathful"),
                "desecrated-saint" to listOf("seething-heat"),
                "*" to listOf("exterminans-omnium"),
            ),
            unmuzzled = setOf("wrathful"),
        ),
        Variant("sloth", "The Silk Bed of Sloth", "Court",
            required = mapOf("sorcerer" to 1..1),
            max = mapOf("praetor" to 1),
            reqLifted = setOf("ophidian-rifle"),
            kitLimit = mapOf("ophidian-rifle" to 99),
            modelPrice = mapOf("hunter-left-hand-path" to Price(0, 5)),
            extraSlots = mapOf("hell-knight" to 1),
            grants = mapOf(
                "hell-knight" to listOf("witch-knight"),
                "yoke-fiend" to listOf("slothful"),
                "desecrated-saint" to listOf("soporific-smog"),
                "*" to listOf("taedium-operandi", "morphean-mind"),
            ),
            unmuzzled = setOf("slothful"),
        ),
    )
    /** The model key with the variant's free rules added (what the simulator plays). */
    fun granted(v: Variant?, key: String): String {
        if (v == null || v.grants.isEmpty()) return key
        val base = key.substringBefore('+')
        val tokens = key.split('+').drop(1)
        val muzzled = "restraining-muzzle" in tokens
        val extra = (v.grants["*"].orEmpty() + v.grants[base].orEmpty()).filter { !(muzzled && it in v.unmuzzled) }
        if (extra.isEmpty()) return key
        return (listOf(base) + (tokens + extra).distinct().sorted()).joinToString("+")
    }
    fun byId(id: String?) = all.firstOrNull { it.id == id }
    fun forFaction(faction: String) = all.filter { it.faction == faction }
}
