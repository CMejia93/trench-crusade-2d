# Free State of Prussia: audit against the V1.1 compendium

Source: `Free-State-of-Prussia-Compendium.pdf` (V1.1). It is the only source used here. Rules are paraphrased. The general rules are audited in `rules-audit-v1.1.md`; the New Antioch entries it shares are audited in `new-antioch-audit-v1.1.md`.

Method: every entry, price, limit, keyword, ability, Armoury Table line and special rule of the book was compared with the engine's `prussia` variant (`Variants.kt`), the data files and the simulator. Both sample lists (6th Gardekorps of Königsberg, Oblique Order and Blitzkrieg formations) were entered model by model, with their printed prices and the 698 total. Tests are in `PrussiaV11Test` (16 tests) and cite the compendium.

## What already matched
- The variant's entry list: 1 Hauptmann (the Lieutenant, 70), 0-1 Sniper Priest, Yeomen, 2-8 Stosstruppen (45), 0-2 Combat Engineers (80), 0-1 Mechanized Heavy Infantry (85 / 95), 0-1 Combat Medic (65); profiles, bases, abilities and keywords.
- Expert Fireteams (up to 3), Concentrated Attack, Masters of the Grenade (+4" for every Grenade), Rapid Assault (+5, Hauptmann and Stosstruppen), Forward Positions (up to 2 Infiltrators, +10), Shock Charge, no Assault Drill and no Battlefield Demolition.
- The Armoury Table: no Grenade Launcher and no Martyrdom Pills (only the Feldkaplan keeps both through the New Antioch table), Automatic Pistol not ELITE only, Submachine Gun limit 4, Machine Gun 1, Sniper Rifle 2, Incendiary Grenades 15, Reinforced and Machine Armour for the Hauptmann and the Mechanized Heavy Infantry only, Heavy Ballistic Shield for Machine Armour only, Holy Smoke for the Feldkaplan only, Tank-Splitter Sword (15, limit 2, Melt Armour).

## Discrepancies found, all fixed in this commit
| # | Rule | Was | Now |
|---|---|---|---|
| P1 | A Bayonet needs a weapon with a Bayonet Lug (Rulebook, Armoury Stipulations). Hugo Graff von Ense and Otto Laubach in both sample lists carry one. | In every warband variant (all five New Antioch ones, and the other factions') a Bayonet was rejected with "Bayonet needs BAYONET LUG": the variant check looked for the Keyword among the model's item ids. | A "needs" entry is met by an item the model carries or by a Keyword of one of its Weapons. |
| P2 | Gas Mask is Equipment with NEGATE GAS; only the Combat Helmet is Headgear (Armoury Tables of every V1.1 book, Rulebook Battlekit). | The Gas Mask was tagged Headgear, so a Combat Helmet and a Gas Mask could not be worn together (the sample Hauptmann and Feldkaplan do). | Tag removed (all factions). |
| P3 | Mechanized Heavy Infantry always has Reinforced Armour (85) or Machine Armour (95) (its Battlekit line; same in the New Antioch book). | The Builder added it bare at 45 and showed that price; a roster with no armour at all was accepted. | It is added with Reinforced Armour (85, the Builder swaps it for Machine Armour as before) and a roster without either armour is an error. |
| P4 | The variant is called Free State of Prussia (cover and Warband Rules). | "Stosstruppen of the Free State of Prussia" (1.0.2). | Renamed in the variant, the in-app rules and the item texts. |
| P5 | Text: Machine Armour said "Limit 1 not counting Mechanized Heavy Infantry" for Prussia; the Prussian Armoury Table has no limit. No entry described the Hauptmann. Melt Armour said "-1 or worse". Machine Armour's Standfast text (and the Wind Amulet's, Sultanate) ended in leaked table text from the next page. | As described. | Limit claim removed, a Hauptmann entry added, Melt Armour follows the book ("-1 or greater", read as any Armour Characteristic), Expert Fireteams spells out Concentrated Attack, both leaks cut. |

Prussia work that was already in the working copy but not in any commit (first committed here, checked against the book above):

| # | Rule | Was (last commit) | Now |
|---|---|---|---|
| P6 | 0-1 Feldkaplan (60) replaces the Trench Cleric; it may take Battlekit from both the New Antioch and the Prussian tables; Holy Smoke is Feldkaplan only. | The Trench Cleric, and Holy Smoke for it. | A `feldkaplan` entry (same profile and abilities), the Trench Cleric is not allowed, `naKit` lets the Feldkaplan keep the Grenade Launcher, Martyrdom Pills and the New Antioch armour rules. |
| P7 | Armoury: Sniper Rifle Limit 2, Incendiary Grenades 15. | Sniper Rifle limit 3, Incendiary 10. | Limit 2 and 15 (the price change is applied in the warband total). |
| P8 | Melt Armour (Tank-Splitter Sword): one Injury die counts as a 6 against a target with Armour, a Shield or an Armour Characteristic. | Listed as not simulated. | Applied in the Injury roll, the AI's odds and the attack breakdown. |
| P9 | Combat Engineers have Defuse Mine, Fortify and Set Mine, no Battlefield Demolition. | Kept Battlefield Demolition. | Prussian Engineers rule drops it. |

Older tests: `NaVariantTest` still used the Trench Cleric in Prussia (now the Feldkaplan), and had an assertion that compared a value with itself (the Prussian Shock Trooper's price); it now checks that losing Assault Drill and gaining Masters of the Grenade are free.

## Things in the book that do not agree with the book or the rules
- **Blitzkrieg sample list, Feldkaplan Rudolf Leopold III**: Pistol (1-Handed) plus Submachine Gun (2-Handed) is three hands of Ranged Weapons, but the Rulebook allows one 2-Handed or two 1-Handed (p.33, Battlekit Limits). The engine follows the Rulebook and rejects the printed model ("3 hands"); the test records it. Without the Pistol the list costs 692, not 698.
- **Engineer Body Armour table (Combat Engineers entry)**: printed as "+1 INJURY DICE, INNATE, RISKY", while the New Antioch book prints "-2 INJURY MODIFIER, INNATE, NEGATE SHRAPNEL" and the Prussian profile says the -2 is included in the Armour value. "+1 INJURY DICE" on armour would make attacks against the wearer worse, so it looks like a printing error. The engine keeps the New Antioch values; Ballistic Box Armour is as printed in both books.
- **Concentrated Attack** says "the Injury Roll for the second attack" here and "any attacks made by the second model" in the New Antioch book. Each qualifying hit of the second member is converted in both, so the simulator treats them the same.
- **Machine Armour for a Hauptmann and a Feldkaplan together**: the Prussian table has no limit, the New Antioch table (the Feldkaplan's) has Limit 1 excluding Mechanized Heavy Infantry. The engine counts both against the limit of 1.

## Abilities printed as equipment, and the reverse (cross-faction check, 2026-12-10)
Every Armoury list (pp.12-14), the Battlekit section (pp.15-17), the model entries (pp.19-34) and both sample lists were checked. Nothing needed changing:
- Rapid Assault (+5, Hauptmann p.19 and Stosstruppen p.27) and Forward Positions (INFILTRATOR, +10, up to 2 Stosstruppen, p.27) are model abilities and are stored as abilities (`rapid-assault`, `stosstruppen-infiltrator`). The sample lists print them on their own lines at 5 and 10, and `PrussiaV11Test` prices every sample model as printed.
- Holy Smoke (15, Feldkaplan only) is in the Equipment table (p.14) and is Equipment in the data.
- No Battlekit the book sells is given free, and no free ability is sold.
- Book note: the Prussian Machine Armour's Standfast says "Minor Wound" (p.16); the New Antioch book (p.8) and the Rulebook Injury Table say "Minor Hit", which the engine keeps ("Minor Wound" is a campaign Trauma result). The Equipment table (p.14) prints Field Shrine "2" and Troop Flag "1" without the Glory sign; they are Glory prices, as in the New Antioch book.

## Still not simulated
- The sample lists' fluff and the assembly guide have no rules.
- The Hauptmann, Stosstruppen and Prussian Yeomen carry their Prussian names in the Builder, the game and the log since BUILDER-8 (2026-12-13, `Variant.renames`); the Builder's kit editor and the unit sheet add the New Antioch entry name in brackets. The Trench Companion export keeps the New Antioch names (its model ids).
- The Dragonslayer exemption of the Tank-Splitter Sword (Patron Skills are not simulated).
- The Prussian price of Incendiary Grenades (15 instead of 10) shows in the warband total, not in a model's own price.

2026-12-11 (conversation 5): the Prussian Yeomen's Bolt-Action Rifle "may be recruited with ... for a reduced cost of 5" (p.25) is now optional and
2-Handed, as for New Antioch Yeomen (see `docs/new-antioch-audit-v1.1.md`, "Innate kit and the reverse"). Bare Yeoman 30 ducats, 35 with the rifle.
