# Template synergy sheet (V1.1)

BUILDER-16 (plan `docs/plans/archive/2026-12-12-warband-templates-and-faction-names.md`, section C). One row per subfaction: what its rules produce, what spends it, what a template should carry and what it should not. The rows drive the recipes in `tools/template-recipes.json` (read by `TemplateWorkbench`, run with `TC_WORKBENCH=all`), and the Court rows are checked in play by `TemplateSynergyTest` (Sin Markers gained and spent, spells cast). Pages are PDF pages of the V1.1 books in `rules/`.

Every template is legal (`Rosters.validate`, no ERROR), spends 98-100% of its ducats and all but at most 1 Glory, and carries only "not simulated" warnings, which its note names. Elite lists aim at about 65% of the Field Strength, horde lists at the Field Strength (10 / 11 / 12 at 700 / 800 / 900, Rulebook p.52).

## Court of the Seven-Headed Serpent

| Subfaction | Produces | Spends it / must have | Favour | Avoid |
|---|---|---|---|---|
| Court (standard) | SIN MARKERS: Mortal Suffering, a DEMONIC model's Blood on an enemy becomes a Sin Marker on itself (Court p.6) | Goetic Spells, paid in Sin Markers from any DEMONIC model (Court p.6): a Sorcerer or Praetor with spells | DEMONIC hitters (Hell Knights, Yoke Fiends, the Saint), a Sorcerer with spells | Restraining Muzzles (they switch the Sin abilities off); a list with no spell user |
| Pride | Non Pavebo: 2 Sin Markers to an ELITE model that Activates in the open; Superior: 1 to a Praetor/Sorcerer near Wretched (Court p.17) | The Sorcerer's and Praetor's spells; the Troop Flag (bought once, Proud Standard) | ELITE models, a Troop Flag, a few Wretched near the leaders | Restraining Muzzles; retreating (Burning Shame) |
| Greed | Avaritian Audit: Sin Markers for Blood on enemies worth the Weregild Threshold (Court p.21) | Spells; kit on ELITE models and Yoke Fiends costs 50+ (Recruitment) | Costly DEMONIC hitters, Hell Knights, a Goetic Warlock (first one in ducats) | Restraining Muzzles; cheap ELITE kit (illegal) |
| Lust | Vetiti Voluptas: any friendly model's Sin Markers fuel spells; Wretched need not be outnumbered (Court p.25) | Spells on the Sorcerer and Praetor | Unmuzzled Yoke Fiends (crowding: -1 DICE), Wretched | Flamethrowers (banned), Restraining Muzzles |
| Envy | Petty Noble: 1 Sin Marker each Turn to the poorest Hell Knight; Potestas Negata: 1 to every DEMONIC model within 6" of a kill (Court pp.28-29) | Hell Knights' spells (Blood Magic, Envy powers); no Praetor or Sorcerer, so no LEADER | 2-5 Hell Knights, Desecrated Saints | Restraining Muzzles |
| Gluttony | Omnia Devoranda: Sin Markers for taking models Down and striking Down models (Court p.33) | Spells; ELITE models gain BLOCK | Melee DEMONIC models, Pit Locusts (up to 4), spell users | Restraining Muzzles; CONSUMABLE kit (banned) |
| Wrath | Exterminans Omnium: 1 Sin Marker when a DEMONIC model's FIRE attack causes an Injury Roll (Court p.37); Pit Locust stingers are FIRE | Spells on the Sorcerer and Praetor; unmuzzled Yoke Fiends must Charge | FIRE kit on DEMONIC models only (Heavy Flamethrowers up to 3, Hellblades, Hellfire Spit), 3-5 Pit Locusts, the Saint (Seething Heat) | Fiendbound Gatling Gun and Serpent Assault Gun (banned); FIRE on Wretched (no Sin); Restraining Muzzles |
| Sloth | Taedium Operandi: a DEMONIC model's roll made Risky for 1 Sin Marker, 2 on ELITE (Court p.40) | Exactly 1 Sorcerer; Witch Knights (Hell Knights with an extra power, Court p.39) | The Sorcerer, Hell Knights with powers | Restraining Muzzles |

## The Principality of New Antioch

| Subfaction | Produces | Spends it / must have | Favour | Avoid |
|---|---|---|---|---|
| New Antioch (standard) | Fireteams: Concentrated Attack (New Antioch p.6) | Pairs of models shooting the same target | Shock Troopers, Mechanized Heavy Infantry, a Trench Cleric, armour | Single-model Fireteams (warning) |
| Papal States | 200 fewer ducats, 11 more Glory; free Supreme Pontiff's Crucifix (New Antioch p.16) | The Glory: Mercenaries; the Trench Cleric leads (Lector) | Trench Cleric, Mercenaries, the Crucifix | Trench Moles (banned) |
| Éire Rangers | Fianna: INFILTRATOR and SKIRMISHER Shock Troopers (New Antioch p.17) | Early pressure with skirmishers; Armour-Piercing Bullets | Fianna, up to 2 Trench Clerics, Combat Engineers | Heavy armour on the line (Light Infantry limits) |
| Alba | Claymore Smiths (Great Swords 7), Rampant Charge, Brave (New Antioch p.18) | Charges into melee | Shock Troopers and Heavy Infantry with Great Swords, Dum-Dum Bullets | Reinforced Armour off the Lieutenant (illegal) |
| Free State of Prussia | Up to 3 Fireteams, Masters of the Grenade, Athleticism (Prussia p.11) | Grenades and Rapid Assault Dashes | Shock Troopers with Rapid Assault, Grenades, the Feldkaplan | Heavy armour (Lightly-armoured) |
| Abyssinia | Short-Range Marksmanship, Chewa, two Combat Medics (New Antioch p.14) | Close-range shooting and melee in groups | Yeomen, Holy Warriors, Chewa nobles, Combat Medics | Sniper Priests (banned), Machine Armour (banned) |

## The Sultanate of the Iron Wall

| Subfaction | Produces | Spends it / must have | Favour | Avoid |
|---|---|---|---|---|
| Sultanate (standard) | A Yüzbaşı-led line (Sultanate p.7) | Janissaries hold, the Bull and Lions break in | Janissaries, Azebs, the Brazen Bull, Lions of Jabir | |
| Fida'i of Alamut | Flock of Assassins: 1 Master Assassin, 0-2 Assassins; INFILTRATOR acolytes (Sultanate p.17) | Strikes on isolated enemies | Assassins, Dervishes, Azeb acolytes | Janissaries, Bulls, Lions (banned) |
| House of Wisdom | 1-2 Alchemists, one Homunculus each, 0-3 Lions (Sultanate pp.22-23) | The Alchemists' kit and their Lions | Alchemists, Homunculi, Lions, Fāris | Yüzbaşı, Janissaries, Assassins (banned) |
| Defenders of the Iron Wall | Marksmanship (+2 DICE elevated), Siege Jezzail teams, Sappers (Sultanate p.19) | Elevated shooters in pairs | The Silahdar, Janissary Officers, Sappers | Lions, Assassins, Cloaks of Alamut (banned) |

## Trench Pilgrims and the Procession

| Subfaction | Produces | Spends it / must have | Favour | Avoid |
|---|---|---|---|---|
| Trench Pilgrims (standard) | Blessings from the War Prophet and Nuns (Trench Pilgrims p.8) | Numbers moving forward | Pilgrims, Stigmatic Nuns, a Castigator, the Anchorite Shrine | Glory-priced guns at 700 (no Glory) |
| Cavalcade of the Tenth Plague | Favour of the Lord: 1 Blessing Marker a Turn; Hyssop Weave moves them (Trench Pilgrims p.14) | Blessings on the models that fight | Nuns, Hyssop Weave, Pilgrims | Martyr Penitents (none) |
| Saint Methodius | Up to 2 Anchorite Shrines with modern guns; cheap Machine Guns (Trench Pilgrims p.15) | A slow firebase | Shrines, Machine Guns, armoured Nuns | Communicants, Ammo Monks (banned) |
| Procession (standard) | Punishing Millstones, Wrath of God (Procession pp.8, 11) | Leper-Pilgrims and Nuns in melee | Leper-Pilgrims, Nuns, a Castigator | |
| Knights of Saint Lazarus | Knightly Code: a knight's melee kill removes a Blood Marker (Procession p.41) | 1-3 Leper-Knights, up to 6 Nuns | Leper-Knights, Nuns, melee kit | Ranged weapons over 15 ducats (banned) |
| Blessed Flock | Shepherds and Lambs: 1 Castigator per 2 Communicants (Procession p.44) | Communicants near Castigators | Castigators, Communicants, armed Prisoners | Shrines, Leper-Pilgrims (banned) |

## Heretics

| Subfaction | Produces | Spends it / must have | Favour | Avoid |
|---|---|---|---|---|
| Heretic Legions (standard) | Legionnaires (Heretic Legions p.10); the Priest's blessings | Troopers in numbers, Anointed and Witches behind | Troopers, Anointed Heavy Infantry, an Artillery Witch, a Death Commando | More Legionnaires than Troopers (illegal) |
| Trench Ghosts | Undead Horror: FEAR, NEGATE DIFFICULT TERRAIN and GAS; Semi-corporeal (Heretic Legions p.14) | Walking forward through fire | Troopers, Anointed, the Banshee | Mercenaries, ARTIFICIAL models (banned) |
| Knights of Avarice | Mammon's Chosen (every model 80+), Gas Bombs (Heretic Legions pp.15-16) | Costly models, gas | Anointed, Goetic Warlocks, GAS kit, Witches | FIRE and SHRAPNEL kit (banned) |
| Heretic Naval Raiders (standard) | Fast as Lightning, Unseen Advance (Naval Raiders p.11) | Early boarding | Raiders, Anointed Raiders, the Abyssal Commando | Unseen Advance on ELITE (illegal) |
| Drowned Choir | Mounting Madness, A Wretched Chorus (Naval Raiders p.36) | Choristers close together, Wretched near them | Drowned Choristers, Wretched | Captain, Commando, Sea Hag (banned) |
| Leviathan Shoal | Feeding Frenzy: +1 DICE per bloodied model nearby; Charge and Rend (Naval Raiders p.38) | Melee | Anointed Raiders (up to 4), melee kit | More ranged than melee weapons (illegal), HEAVY guns |

## Cult of the Black Grail

| Subfaction | Produces | Spends it / must have | Favour | Avoid |
|---|---|---|---|---|
| Black Grail (standard) | Infection Markers (Black Grail p.6), Undead Fortitude (p.10) | Plague Knights or a Lord of Tumours up front | Plague Knights, Thralls, Hounds | More than 2 Grail Devotees (illegal) |
| Dirge of the Lost Hegemon | The Executor, the Bereaved (Black Grail p.17) | The Executor leads Plague Knights and gunned Bereaved | The Executor, Bereaved, Plague Knights | Lord of Tumours, Amalgam (banned) |
