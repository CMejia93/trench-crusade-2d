# Procession of the Sacred Affliction: V1.1 audit

Audited 2026-12-12 from the V1.1 compendium (Markdown copy in the git-ignored `rules/` folder), pp.11-38 and the sample lists pp.45-52. Before this audit
nothing of the faction was in the data: it was built from the book. Its Warband Variants (Knights of Saint Lazarus p.39, Blessed Flock p.42) are separate audits.
Tests: `ProcessionV11Test` (both sample lists at 700, model by model), `PunishingMillstonesTest`, `BuilderOptionsTest`, `BareTest`, `MercenaryHiresV11Test`.

## Where it sits in the data (decided 2026-12-12)
Its own faction `Procession` (models' `faction`), Faithful, Faction Keyword PILGRIM (`faction-rules.json` `factions.Procession`). Tags: `ARMOURY:PROCESSION`,
`OPTION:PROCESSION`, `REQ-PROCESSION:`, `LIMIT-PROCESSION:`; prices and limits per faction with `costBy`/`gloryBy`/`limitBy` "Procession". As for the Trench
Pilgrims only its own `REQ-` tags apply (`Rosters.reqOf`). Validation shares `Rosters.pilgrims` with the Trench Pilgrims. Builder icon 🔔.

## Step 2: where each purchase is printed
| Item | Printed in | Price, Limit, who | Stored as |
|---|---|---|---|
| Armoury (pp.12-14) | Armoury Tables | see the book; differences below | existing items tagged `ARMOURY:PROCESSION` |
| Bells of Warding, Blessed Millstone, Holy Icon Armour, Penitent's Phylactery, Ragged Vestments | Armoury + Battlekit pp.15-18 | 2 ☼ ELITE L1; 5 Leper-Pilgrims L2; 30; 12 L2; 10 | new `rules.json` items |
| Great Flail/Scourge, Punt Gun, Warcross | Armoury + Battlekit | 15 L3; 20 L1; 5 | the Trench Pilgrims items, `limitBy` Procession |
| Wrath of God | faction special rule p.11 | 15, up to 1, Lazarist Castigator / Leper-Pilgrim / Martyr Penitent | ability `wrath-of-god` (`OPTION:PROCESSION`, `LIMIT:1`, `KEYWORD:NEGATE FEAR`, `SET-MM:32`) |
| Zealot Strength | Castigator p.28, Leper-Pilgrim p.30 | +5; Leper-Pilgrims at most 3 models | the TP abilities with `OPTION:PROCESSION`, `LIMIT-PROCESSION:3` |
| Martyr Penitent | Leper-Pilgrim p.30 | resurrected for 45 | the TP option (+15 on the 30) |
| Martyrdom Device, Minenhelm | Ecclesiastic Prisoner p.34 | 25 (up to 4), +10 | the TP options |
| Communicant Cross or Helm | Lazarist Communicant p.25 | Iron Capirote + Gas Mask at no cost | `fixed`, baseCost 88 so the entry is 100 |
| Bonebreaker Mace, Catherine Wheel | Anchorite Shrine p.38 | INNATE | `fixed`, as in TP |

Entries: `lazarist-prophet` 90 (exactly 1; Gift of the Sacrament, Loudspeakers, Memento Mori), `lazarist-communicant` 0-1 100, `lazarist-castigator` 0-1 50
(Enforced Orthodoxy, Whip of God; no Path of Righteousness), `leper-pilgrim` 30, `procession-stigmatic-nun` 0-4 60, `procession-ecclesiastic-prisoner` 20,
`procession-anchorite-shrine` 0-1 140. Every entry carries `punishing-millstones`. Mercenaries: a `-procession` copy of each PILGRIM Mercenary.

## Armoury differences from the Trench Pilgrims
Automatic Pistol Limit 2 and open to all; Flamethrower has a Bayonet Lug (p.12 footnote; `BAYONET LUG-PROCESSION`); Punt Gun Limit 1; no Machine Gun; Anti-Tank
Hammer open to all (Limit 3); Great Flail Limit 3; Holy Icon Shield 20 ducats and open to all; no Iron Capirote for sale. The item "Holy Icon Shield (2 Glory)" is
now named "Holy Icon Shield" (its price depends on the faction).

## Fixes beyond the new faction
- A Bayonet now needs a weapon with a Bayonet Lug for the Trench Pilgrims too (the check existed only for New Antioch).

## Simulated
Punishing Millstones (+1 INJURY DICE in melee against a Down target; +2 with a Blessed Millstone), the Millstone's -1" Move, Wrath of God's NEGATE FEAR and 32mm base,
Holy Icon Armour (-1, IMPERVIOUS like the Holy Icon Shield), every Builder rule.

## Not simulated (flagged)
Broken on the Wheel (as in TP). Simulated since SIM-2 and SIM-14 (2026-12-13), shared with Trench Pilgrims by ability id: Loudspeakers, Memento Mori, Bodyguard,
Enforced Orthodoxy, Whip of God, Blessed Stigmata, Awaited, Mad Dash, Martyrdom Device, Minenhelm Last Act, Punt Gun Overcharge; the Procession's own: Gift of the
Sacrament (Blood Markers only until INFECTION MARKERS exist), Wrath of God's "never BLOOD MARKERS", Blessed Millstone freeing after a kill (always taken), Penitent's
Phylactery (Repudiation of Sin), Ragged Vestments (Leap of Faith), Bells of Warding (Gathering Call, as a Musical Instrument).

## Book inconsistencies
- Wrath of God forbids Ranged Weapons, but the sample list Purge it with Fire (p.51) gives Aphrah (Wrath of God) a Molotov Cocktail: Grenades are their own
  Armoury table, so a Wrath of God model may carry them.
- p.16 Blessed Millstone says "Crushing Millstones"; the faction rule is "Punishing Millstones" (same rule).
- p.52 Abraham's prices are not printed in the Markdown: Flamethrower 30 + Trench Club 3 = 63 makes the printed 700.

---

# The Knights of Saint Lazarus (Warband Variant, p.41)

Variant id `lazarus`. Tests: `ProcessionVariantsV11Test`. Nothing of it was in the data before.

| Rule | Book | Stored as |
|---|---|---|
| Blessed Armoury | Automatic Pistol 15, Great Sword 7; no Ranged Weapon over 15 or costing ☼ | `kitCost`; `forbiddenKit` Flamethrower, Punt Gun, Sniper Rifle, Submachine Gun (Grenades are their own table) |
| Knightly Order | 1-3 Leper-Knights: Castigator entry, must wear Armour, Melee +2, Knightly Code replaces Whip of God | own entry `leper-knight` (decided 2026-12-12, like the Feldkaplan), `own`, `required` 1-3; Armour checked in `Rosters.pilgrims`; may buy Zealot Strength; not Wrath of God (it forbids Armour) |
| Sacred Code | 1-6 Nuns; no Communicants or Castigators; no voluntary Retreat | `required`/`max` Nuns; `forbidden` |
| Followers of Saint Lazarus | Temporal Lord Patron | text (campaign) |

Not simulated: the Patron. Simulated since SIM-14: Knightly Code (automatic pick), no voluntary Retreat.

# Procession of the Blessed Flock (Warband Variant, p.44)

Variant id `flock`. Tests: `ProcessionVariantsV11Test`.

| Rule | Book | Stored as |
|---|---|---|
| Dishevelled Procession | 0-2 Nuns; no Anchorite Shrines or Leper-Pilgrims | `max`, `forbidden` |
| Flagellant Flock | Prisoners Ranged -1 free; may buy Musket, Blunderbuss, Warcross, Flail/Scourge, Ragged Vestments, Trench Shield | granted `flagellant-flock` (`SET-RANGED:-1`); the Prisoner check in `Rosters.pilgrims` lets the six through |
| Guidance | a Communicant more than 6" from a Castigator rolls Risky | text, not simulated |
| Scavenged Armoury | no Automatic Pistol, Semi-Auto Rifle, Sniper Rifle, SMG, Incendiary Grenades, Reinforced Armour | `forbiddenKit` |
| Shepherds and Lambs | 1-3 Castigators, 1-6 Communicants (read as at least 1 of each, decided 2026-12-12), 1 Castigator per 2 Communicants or part; Communicants lose ELITE | `required`/`max`; ratio in `Rosters.validate`; granted `shepherds-and-lambs` with the new `UNKEYWORD:ELITE` tag (`GameData.model`) |

Also fixed: a variant's banned kit no longer counts against a Mercenary's own kit (the Scripture Guardian's and Witchburner's Reinforced Armour in the Blessed Flock).
Simulated since SIM-14: Guidance (the attack rolls are made Risky, as the Lanx does).
