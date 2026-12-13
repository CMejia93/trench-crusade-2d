# The Principality of New Antioch: audit against the V1.1 compendium

Source: `The-Principality-of-New-Antioch-Compendium.pdf` (V1.1). It is the only source used here. Rules are paraphrased. The general rules are audited in `rules-audit-v1.1.md`; the Prussia variant has its own compendium (`Free-State-of-Prussia-Compendium.pdf`) and is audited separately.

Method: every entry, price, limit, keyword, ability, Armoury Table line and the four variants in this book (Expeditionary Forces of Abyssinia, Papal States Intervention Force, Éire Rangers, Kingdom of Alba Assault Detachment) were compared with `models.json`, `weapons.json`, `rules.json`, `rule-info.json`, `item-info.json`, `faction-rules.json`, `Variants.kt`, the roster validator and the simulator. Covered by `sim/NewAntiochV11Test`.

## What already matched
- All eight entries: prices (Lieutenant 70, Sniper Priest 50, Trench Cleric 60, Yeoman 30, Shock Trooper 45, Combat Engineer 80 with its fixed kit, Mechanized Heavy Infantry 85 / 95 with Reinforced / Machine Armour, Combat Medic 65), profiles, bases, keywords and warband limits.
- Every price, limit and restriction of the Armoury Table except the lines below.
- Fireteams and Concentrated Attack, Trench Moles (2, or 3 from a 1,000 ducat game), Machine Armour (Bulky, Standfast, Limit 1 not counting Mechanized Heavy Infantry), Satchel Charge 1 per model.
- Abyssinia: Chewa, Anfarro, Short-Range Marksmanship, Healers, Chieftain Panoply, Faith of Ethiopia, Weapons of Mobile Warfare, Holy Water of Lalibela (Healing Waters). Papal: Lector, Swiss Guard (Lieutenant and up to 4), the 500 ducat / 11 Glory Specialist Force as a one-off game adjustment. Éire: Light Infantry, Strong in Faith, Carnyx, Fianna, Hit & Run. Alba: Lightly-armoured, Melee-focused, Strained Supply, Claymore Smiths, Cold Steel, Brave, Bagpipes, Celtic Machine Armour, Dum-Dum Ammunition.

## Discrepancies found, all fixed in this commit
| # | Rule | Was | Now |
|---|---|---|---|
| N1 | Armoury: Automatic Shotgun and Submachine Gun have a Bayonet Lug (p.7). | No Bayonet Lug, so a Bayonet could not be bought for them. | Both carry the tag. |
| N2 | Heavy Ballistic Shield: Machine Armour models only; no limit of its own. | Limit 1 per warband, so three Mechanized Heavy Infantry in Machine Armour could not all carry one. | The limit is gone (Machine Armour itself is the limit). |
| N3 | Alba Highland Strength (p.18): the Lieutenant is STRONG; Shock Troopers replace Assault Drill with Reiver Legacy (ignore the HEAVY effect for 1 Melee Weapon, use one 2-Handed Melee Weapon as 1-Handed). | Shock Troopers were given STRONG (a 1.0.2 rule). | Shock Troopers get Reiver Legacy, not STRONG. It lets a Lochaber Axe (CUMBERSOME, which only bars STRONG) be carried one-handed with a Shield, for one weapon only, and ignores its HEAVY effect in play. |
| N4 | Holy Warriors (p.14) replace God is With Us! with Blessed Psalm and Arise and be Healed!. | They kept God is With Us!. | Removed. |
| N5 | Shotel, Bypass Shield (p.15): ignore the -INJURY MODIFIER of a Shield against the Shotel's Melee Attacks. | Not simulated (listed as such). | Applied in the attack calculation and shown in its breakdown. Armour still counts. |
| N6 | Tabot, Virtuous Rewards (p.15): +1 BLESSING MARKER on the carrier when a friendly ACTION removes Blood or Infection Markers from friends. | Not simulated. | Applied for Treat, Arise and be Healed! and School of Medicine. Infection Markers are not modelled anywhere in the simulator. |
| N7 | Flanking, Vanguard Forces (p.14): deploy in the own zone or against any edge at least 8" from enemies, after all other models and before Infiltrators. | Priced, no effect. | Deployed in its own phase between normal models and Infiltrators; the AI picks the edge cell nearest the enemy. |
| N8 | Berserker (p.17): Blood Markers are never placed on it. | Still placed. | `addBlood` refuses them. |
| N9 | Supreme Pontiff's Crucifix: 3 Glory, free when taken at creation (p.16). | Priced 0, so a replacement would be free too. | Priced 3 Glory; the one taken at creation is subtracted. |
| N10 | Text: Heavy Ballistic Shield and Machine Armour in-app descriptions began with leaked table text; Highland Strength said Shock Troopers are STRONG; no in-app text for Shotel, Anfarro, Tabot, Holy Water, the Crucifix and the Lochaber Axe. | | Fixed or added (`item-info.json`, `rule-info.json`, `faction-rules.json`). |

Older tests that encoded the wrong rules were updated: `NaVariantTest` (Alba Shock Troopers) and `WarbandRulesTest` (Reiver Legacy is described inside Highland Strength).

## Still not simulated
- SKIRMISHER is simulated (see `rules-audit-v1.1.md`), so Loose Formation and the Fianna's Keyword now work. A human player is not asked yet: the engine decides for their models.
- Rampant Charge (IGNORE DEFENDED OBSTACLE): obstacles are never defended in the simulator.
- Followers of Saint Patrick (Patrons).
- Cold Steel halves the first copy of each Melee Weapon in the warband total; since BUILDER-9 (2026-12-13) the discount shows in the price of the first model in the list that carries it.
- Specialist Force is applied as a one-off adjustment (200 ducats fewer, 11 Glory more); its campaign parts (500 ducats, +4 Glory per reinforcement call) are not.
- Flanking does not look for a Scenario rule that makes Infiltrators deploy normally (the simulator has none).

## Notes for the next audit
- The Free State of Prussia has its own V1.1 compendium; it is audited in `prussia-audit-v1.1.md`.

## Abilities printed as equipment, and the reverse (cross-faction check, 2026-12-10)
Every Armoury list, Battlekit section, model entry and variant page (pp.7-18) was checked for an ability stored as Battlekit, Battlekit given free as a rule, or a free ability that we sell.

Already correct: Trench Moles, Chewa, Flanking, Fianna, Berserker, Swiss Guard and Lector are abilities (`POWER`, `ABILITY`); Anfarro, Tabot, Holy Water of Lalibela, the Supreme Pontiff's Crucifix, Armour-Piercing and Dum-Dum Bullets are Equipment, as printed; Carnyx (FEAR) and Bagpipes are free upgrades of a Musical Instrument, because the book gives the Keyword to the instrument; the Combat Medic's and Combat Engineer's INNATE kit is inside their printed 65 and 80 ducats.

| # | Rule | Was | Now |
|---|---|---|---|
| NA1 | Trench Moles (p.11): "Up to 2 Yeomen can be upgraded to Trench Moles" (+10). | `trench-mole` had no requirement; only the Builder's hard-coded checkbox kept it on Yeomen, so the engine accepted a Lieutenant or Shock Trooper Trench Mole. | `REQ:yeoman`: the engine rejects any other entry ("cannot take"). Price unchanged. Test: `NewAntiochV11Test` (only Yeomen can be upgraded to Trench Moles). |

Nothing new is "not simulated".

## Innate kit and the reverse (2026-12-11, conversation 5)
| Rule | Was | Now |
|---|---|---|
| Yeomen (p.11; Prussia p.25 for the Prussian Yeomen): "A Yeoman can be recruited with a Bolt-Action Rifle ... for a reduced cost of 5" | `bolt-action-rifle-yeoman` tagged INNATE with 0 hands: every Yeoman was added with it (35 ducats), the Builder hid it so it could not be removed, and it took no hands (a Yeoman could carry it and a Machine Gun) | an optional pick on the Yeoman entry (`REQ:yeoman`, 2-Handed, 5 ducats): a bare Yeoman costs 30, 35 with the rifle; printed sample warbands are unchanged |

Also checked, correct: the Combat Engineer's Engineer Body Armour and Shovel, the Combat Medic's Standard Armour, Gas Mask, Medi-kit and Misericordia, and the
Mechanized Heavy Infantry's Armour are fixed and INNATE; the Carnyx (FEAR, Éire p.17) and Bagpipes upgrade a Musical Instrument, so they stay Battlekit;
the Troop Flag's LEADER is Battlekit (Rulebook). The Builder no longer lists printed abilities (TOUGH, NEGATE FEAR, Aim, Hold Your Fire!...) as kit
(`docs/builder-options-v1.1.md`). Tests: `BuilderOptionsTest`, `PrussiaV11Test`, `NaVariantTest`.
