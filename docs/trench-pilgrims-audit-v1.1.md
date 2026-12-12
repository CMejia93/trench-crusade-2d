# Trench Pilgrims audit (V1.1 compendium, base faction)

Book: Trench Pilgrims Compendium V1.1, pp.5-13. The Warband Variants (Cavalcade of the Tenth Plague p.14, War Pilgrimage of Saint Methodius pp.15-17) are
separate audits. Before this audit the data had none of the faction, so this was a build from the book; the discrepancy list (approved 2026-12-12)
said "missing" for nearly every row. Tests: `TrenchPilgrimsV11Test` (15), plus the faction in `BuilderOptionsTest` and `BareTest`.

## How the faction is stored
- Models have faction `Trench Pilgrims`; data tags use `TP` (`ARMOURY:TP`, `OPTION:TP`, `REQ-TP:`, `LIMIT-TP:`; `Rosters.factionTag`).
- `faction-rules.json` gives every faction a `keyword` (Faction Keyword: `PILGRIM` here, shared with the Procession) and an `alignment` (Faithful/Fallen),
  read as `WarbandRules.faction(f).keyword`. Mercenary hiring still uses one copy of the Mercenary per faction.
- **Per-faction prices** (decided 2026-12-12): an item may carry `costBy`/`gloryBy` maps keyed by faction; an entry in either replaces the item's whole
  price for that faction's models (`GameData.itemCost`/`itemGlory`, used by `totalCost`, `gloryCost`, variant prices, the Builder's price labels and the
  item info panel). Used for the Machine Gun, Sniper Rifle and Submachine Gun (2 ☼ for Trench Pilgrims, ducats elsewhere) and Martyrdom Pills (20 ducats,
  not 1 ☼).
- **Restrictions**: `Rosters.reqOf(tags, tag)` reads `REQ-<tag>:` first, else `REQ:`; for `TP` only `REQ-TP:` counts, because the Trench Pilgrims table
  opens items New Antioch restricts (Automatic Pistol not ELITE only, Misericordia for anyone, Martyrdom Pills for anyone).
- **Limits**: `Loadout.limitOf` reads the faction's `LIMIT-<tag>:` before `LIMIT:` for every faction (it was hard-coded for Sultanate and Court), and
  `validate` uses it.
- Validation: `Rosters.pilgrims` (armoury membership, `REQ-TP:`, the entries' Battlekit sentences, Martyrdom Pills rules) and "must include 1 War Prophet".

## Step 2: where each purchase is printed
| Where | What | Modelled as |
|---|---|---|
| Armoury Tables p.6 | 12 Ranged, 11 Melee, 3 Grenades, 2 Shields, 2 Armour, 11 Equipment | Battlekit `ARMOURY:TP` (existing Rulebook items tagged; Anti-Tank Hammer, Molotov Cocktail, Holy Icon Shield, Blessed Icon new) |
| Trench Pilgrims Battlekit p.7 | Great Flail/Scourge 15 L1, Iron Capirote 7 Headgear, Punt Gun 20 L2, Warcross 5 | Battlekit `ARMOURY:TP` |
| Ecclesiastic Prisoner p.12 | Martyrdom Device 25 (up to 4), Minenhelm +10 (needs the Device) | Battlekit sold only to that entry: `OPTION:TP`, `REQ-TP:ecclesiastic-prisoner`, `LIMIT-TP:4`, `NEEDS-ANY:martyrdom-device` (not `ARMOURY:TP`: not in the Armoury Tables, so Weapon Collections and Envious Eyes cannot take them) |
| Castigator p.10 | Zealot Strength: STRONG +5 | ability `zealot-strength-castigator` (`POWER`, `OPTION:TP`, `KEYWORD:STRONG`) |
| Trench Pilgrims p.11 | Zealot Strength: up to 1, STRONG +5, 32mm base | ability `zealot-strength` (`LIMIT-TP:1`, `SET-MM:32`) |
| Trench Pilgrims p.11 | Martyr Penitent profile (resurrection for 45) | ability `martyr-penitent` +15 (model costs 45), `SET-MELEE:1`, -1 INJURY DICE when hit; decided 2026-12-12 |
| Communicant p.9 | Communicant Cross (always, INNATE, Headgear, NEGATE FEAR/GAS/SHRAPNEL) | `fixed`, 0 ducats; fills the Headgear slot |
| Anchorite Shrine p.13 | Bonebreaker Mace, Catherine Wheel (INNATE); no other Battlekit | `fixed` weapons; no options |
| Printed abilities | Laying on of Hands, Loudspeakers, Memento Mori, Bodyguard, Enforced Orthodoxy, Path of Righteousness, Whip of God, Resurrection, Agile, Blessed Stigmata, Awaited, Feeble Flailing, Mad Dash, Broken on the Wheel | on the entries, shown under "Printed on the profile", never bought |

No Battlekit with Type "Special" in this book; nothing the book sells is given free as a Keyword.

## Entries (pp.8-13)
War Prophet 90 (exactly 1), Communicant 0-1 100, Castigator 0-1 50, Trench Pilgrim 30, Stigmatic Nun 0-4 60, Ecclesiastic Prisoner 20, Anchorite Shrine 0-1 140
(Armour -3 stored as 3). Every entry is PILGRIM (Faithful). The entries print no standard kit: a model is added bare and buys its weapons.
Checked: Nun ranged weapons only Automatic Pistol and Pistol, Grenades only Warcross; Prisoner only the Device and Minenhelm; Anchorite nothing else;
Communicant always has the Cross; Martyrdom Pills not above 32mm (Rulebook p.40) and not on a Martyr Penitent (p.11).

## Fixes outside the faction
| Rule | Was | Now |
|---|---|---|
| Flail/Scourge (Rulebook p.36): +1 DICE | the Sloth variant item had no effect | +1 DICE; Unwieldy (no +1 DICE off-hand) flagged not simulated |
| Weapon Collections (House of Wisdom, Sultanate p.23) | not implemented ("not simulated" note on `wisdom`; the starter prompt said `ironwall`, but the rule is the House of Wisdom's) | `Variant.collections = NA, TP`: one piece from each armoury that the Sultanate Armoury does not sell, with that armoury's restriction; a piece both sell counts for either |
| Envious Eyes (Court p.29) | New Antioch and Sultanate armouries; Glory items borrowable | adds the Trench Pilgrims armoury; only pieces with a cost in ducats (the Field Shrine, Holy Icon Shield and the like are refused) |
| Scripture Guardian restriction | read `REQ:` only | reads the faction's own (`reqOf`) |

## Mercenaries
`communicant-anti-tank-hunter-pilgrims` (5 ☼), `observer-pilgrims` (5 ☼), `scripture-guardian-pilgrims` (7 ☼), copies of the New Antioch entries
(Mercenaries pp.8, 10, 11). Witchburner, Mendelist Ammo Monk and Sister of Saint Cosmas: "finish Mercenaries".

## Not simulated (flagged `UNMODELED`; the warband check warns)
War Prophet: Laying on of Hands, Loudspeakers, Memento Mori. Communicant: Bodyguard. Castigator: Enforced Orthodoxy, Path of Righteousness, Whip of God.
Stigmatic Nun: Blessed Stigmata. Ecclesiastic Prisoner: Martyrdom Device (Detonate, Seek Martyrdom), Minenhelm Last Act, Awaited, Mad Dash.
Anchorite Shrine: Broken on the Wheel (plays with its printed profile). Kit: Punt Gun Overcharge, Anti-Tank Hammer Dangerous, Blessed Icon Talisman,
Flail/Scourge Unwieldy. Campaign: Resurrection.
Simulated: REGENERATE 1, STRONG, TOUGH, FEAR, the NEGATE Keywords (Cross, Iron Capirote), Agile (Nun), Feeble Flailing (-1 DICE, cancelled by the
Minenhelm), IMPERVIOUS (Holy Icon Shield), Molotov Liquid Fire, Warcross IGNORE LONG RANGE, DEADLY and RISKY on the Anchorite's weapons.

## Book inconsistencies
None inside the faction pages. The Martyr Penitent's 45 is printed as a resurrection cost, not an entry price (reading above).

## Noticed, not fixed
- Weapon Collections and Envious Eyes price a borrowed piece at the borrowing model's faction price: Martyrdom Pills taken from the Trench Pilgrims armoury
  would cost a Sultanate or Court model New Antioch's 1 ☼ (Envious Eyes refuses them as a Glory item). Edge case; no other borrowed item differs.
- The Flail/Scourge is also a Sloth variant item (`VARIANT-ITEM:sloth`), so an Envy Hell Knight cannot borrow it from the Trench Pilgrims armoury.
- `tools/faction-rules-gen.py` no longer reproduces `faction-rules.json` (two Pride rules already differed before this audit); the JSON was edited directly.

---

# Cavalcade of the Tenth Plague (Warband Variant, p.14)

Audited 2026-12-12 from the V1.1 compendium page (Markdown copy in the git-ignored `rules/` folder). Variant id `cavalcade` (`roster/Variants.kt`),
rule texts in `faction-rules.json` `variants.cavalcade`. Before this audit nothing of the variant was in the data. Tests: `CavalcadeV11Test`.

## Step 2: where each purchase is printed
| Item | Printed in | Price, Limit, who | Stored as |
|---|---|---|---|
| Hyssop Weave | variant Armoury & Battlekit | 10 ducats, Limit 3, ELITE & Stigmatic Nuns only | `hyssop-weave`: `EQUIPMENT`, `VARIANT-ITEM:cavalcade`, `REQ-TP:ELITE+stigmatic-nun`, `LIMIT:3` |
| Sacrificial Lamb | variant Armoury & Battlekit; who and price in Only the Righteous | 5 ducats each, any PILGRIM model incl. the Anchorite Shrine, not Ecclesiastic Prisoners | `sacrificial-lamb`: `EQUIPMENT`, `CONSUMABLE`, `VARIANT-ITEM:cavalcade`; `kitBan` for the Prisoner |
| STRONG for 1 Stigmatic Nun | Blood of the Lamb (variant rule) | +5 ducats, up to 1 | ability `blood-of-the-lamb-nun`: `POWER`, `VARIANT-ITEM:cavalcade`, `REQ-TP:stigmatic-nun`, `KEYWORD:STRONG`, `LIMIT:1` (no base change) |
| Day of His Wrath ACTION | variant rule, replaces Laying on of Hands | free, War Prophet | granted `day-of-his-wrath` with `DROP:laying-on-of-hands` (like Éire's Strong in Faith) |
| Communicant | Stolen Communicants | 5 ☼, no ducats | `modelPrice` `Price(0, 5)`; its Cross stays free; Battlekit it buys is still ducats |

## Fixes (rule / was / now)
- Variant missing / no Cavalcade warband / `Variant("cavalcade")` with the rules below.
- The Unclean / any number of Ecclesiastic Prisoners / 0-2 (`max`).
- Heaven Awaits / the Builder sells the Martyr Penitent (+15) / refused in Cavalcade (`forbiddenKit`); the Trench Pilgrim shows Heaven Awaits instead of Resurrection (granted `heaven-awaits`, `DROP:resurrection`). Zealot Strength is unchanged.
- Only the Righteous / the Anchorite Shrine "cannot have any other Battlekit" (p.13) / it may take a Sacrificial Lamb in Cavalcade (exception in `Rosters.pilgrims`). Mercenaries have no PILGRIM Keyword (and no other Battlekit, Mercenaries p.5), so they cannot take one.

## Not simulated (variant `notSimulated`, rules flagged `"sim": false`, items `UNMODELED`)
Day of His Wrath ACTION, Favour of the Lord, Hyssop Weave's Purifying Rite, Sacrificial Lamb's Warded by Blood, Blood of the Lamb's extra Castigator Battle Scar (campaign).
Simulated: the STRONG Nun; every Builder rule (prices, limits, bans).

## Book inconsistencies
- Day of His Wrath is printed twice (the replacement rule and the ACTION): shown as one rule.
- "Laying on Hands" (p.14) vs "Laying on of Hands" (War Prophet, p.8): read as the same ACTION.
- "The following piece of Battlekit" introduces two items; the Sacrificial Lamb's who and price come from Only the Righteous.
