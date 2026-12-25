# Heretic Legions: V1.1 audit

Audited 2026-12-12 from the V1.1 compendium (Markdown copy in the git-ignored `rules/` folder), pp.6-13. Before this audit nothing of the faction was in the data:
it was built from the book. The book has no sample lists. Its Warband Variants (Trench Ghosts p.14, Knights of Avarice pp.15-16) are separate audits.
Tests: `HereticLegionsV11Test`, `HereticLegionsSimTest`, `BuilderOptionsTest`, `BareTest`, `MercenaryHiresV11Test`.

## Where it sits in the data
Faction `Heretic Legions`, Fallen, Faction Keyword HERETIC. Tags `ARMOURY:HL`, `OPTION:HL`, `REQ-HL:`, `LIMIT-HL:`; per-faction prices `costBy`/`gloryBy`/`limitBy`.
Only its own `REQ-HL:` restrictions apply (`Rosters.reqOf`). Validation: `Rosters.pilgrims` (armoury lists) plus `Rosters.legions` (entry sentences). Builder icon 🔥.

## Step 2: where each purchase is printed
| Item | Printed in | Price, Limit, who | Stored as |
|---|---|---|---|
| Armoury (p.6) | Armoury Tables | as printed | existing items tagged `ARMOURY:HL`; new `anti-materiel-rifle-hl` (3 ☼ L1; the old `anti-materiel-rifle` is the Mercenary's innate gun), `silenced-pistol` (15 ELITE), `hellbound-soul-contract` (5, Troopers/Legionnaires, L3), `infernal-brand` (5, NEGATE FIRE). Hellblade 1 ☼ L2, Tormentor Chain 3 ☼ L2 open to any model, Automatic Rifle and SMG 2 ☼ |
| Blasphemous Staff, Sacrificial Blade, Tartarus Claws | Battlekit p.7 | 2 ☼ ELITE; 23 ELITE L2; 15 Death Commando | new weapons |
| Heretic Legionnaire | Heretic Troopers p.10 | +10, Ranged or Melee +1, no more Legionnaires than Troopers | abilities `legionnaire-ranged`/`legionnaire-melee` (`OPTION:HL`); ratio and "one of the two" in `Rosters.validate` |
| Reinforced Armour + Infernal Brand | Anointed Heavy Infantry p.11 | always has, INNATE, armour in the profile | `fixed`, baseCost 50 (+40 +5 = 95), Armour on the item |
| Infernal Bomb | Artillery Witch p.12 | always has | `fixed` weapon, INNATE |
| Chainsaw Mouth, Shredding Claws | War Wolf p.13 | always has, Type Special | `fixed`, INNATE, `ABILITY-ATTACK` (like Teeth and Claws) |

Entries: `heretic-priest` 80 (exactly 1), `death-commando` 0-1 90, `chorister` 0-1 65, `heretic-trooper` 30, `legion-wretched` 25, `anointed-heavy-infantry` 0-5 95,
`artillery-witch` 0-1 100 (a 2nd at a Threshold of 1,000), `war-wolf` 0-1 145. Printed abilities (Puppet Master, Hide, Stealth Generator, Unholy Hymns, Chattel,
Dark Blessing, Law of Hell, Abiotic Life, Levitate, Loping Dash) are on the entries, never bought. Mercenaries: `goetic-warlock-legions`, `sin-eater-legions`.

## Simulated
Stealth Generator (-1 DICE to Ranged Attacks at a Death Commando); Unholy Hymns on every Success Roll within 8" (attacks; the rest since RULES-29); Loping Dash; Law of Hell (the Court's code);
the Infernal Bomb's BLAST, SCATTER, IGNORE COVER, IGNORE LONG RANGE, and (RULES-6) Infernal Strike, Mighty Explosion and Duck; the War Wolf's attacks; Legionnaire profiles; every Builder rule; and since RULES-34 Silenced Pistol Silent, Hellbound Soul Contract Fiery Exodus,
Blasphemous Staff Evil Power, Tartarus Claws Harrowing Assault and the Goetic Warlock paying its spells with BLOOD MARKERS.

**Readings (RULES-34, 2026-12-25).** Evil Power is for Success Rolls, not Injury Rolls. Harrowing Assault works only in the bearer's own Activation, after both attacks of a CLEAVE.

## Not simulated (flagged)
Puppet Master, Hide, Chattel (campaign) (Dark Blessing, Abiotic Life, Levitate: simulated by SIM-15), Infernal Bomb
IGNORE ELEVATED POSITION.

## Book inconsistencies
- Blasphemous Staff: "2 ☼" in the Armoury table (p.6), "2 👑" on p.7. The table is followed (2 ☼); check the PDF.
- The Death Commando's Stealth Generator text is missing from the Markdown table; read from the page's plain text.

## Warband variants (prompts 9-10, V1.1 compendium pp.14-16)

Plan and discrepancies: `audits/hl-variants-discrepancies.md` (approved as listed). Tests: `HereticLegionsVariantsV11Test`, `TrenchGhostsSimTest`.

### Trench Ghosts (p.14), variant id `ghosts`

| Rule | How it is built | Simulated |
|---|---|---|
| Barbed Wire Banshee | Own entry (Chorister profile and cost, 65), shares the Chorister's limit of 1; +1 INJURY DICE to Injury Rolls against enemies within 8" of it, in place of Unholy Hymns | yes |
| Enemies of All | All Mercenaries forbidden | yes |
| Lost Souls | War Wolf and Artillery Witch forbidden; Hellbound Soul Contract and Infernal Brand forbidden; the Anointed's Infernal Brand is removed in play and the entry still costs 95 | yes |
| Sarcophagus Mine | 30, Heretic Troopers, Limit 2, Armour -3, no other Battlekit | armour yes, Trigger ACTION no |
| Semi-corporeal | -1 INJURY DICE from Ranged Attacks | yes |
| Slow and Creeping | -1 DICE to attacks against a model making a Retreat | yes; the 3" Dash no |
| Tank Palanquin | 60, Heretic Priest, Armour -3, STRONG, 50mm base, BULKY (D3 Charge Bonus), STANDFAST, no Shield | yes; Death From On High no |
| Undead Horror | FEAR, NEGATE DIFFICULT TERRAIN, NEGATE GAS on every model | yes |

### Knights of Avarice (pp.15-16), variant id `avarice`

| Rule | How it is built | Simulated |
|---|---|---|
| Corrupt Merchants | `collections = NA, SULTANATE`: 1 piece from each, with that armoury's stipulations (the armoury check now accepts collection pieces for every faction that uses it) | yes |
| Gas Bombs | Artillery Witch: Infernal Bomb replaced with Gas Bombs (36", BLAST 3", GAS, -1 INJURY DICE, IGNORE ARMOUR, IGNORE COVER, RELOAD, SCATTER) | attack yes, Choking Gas yes (SIM-15) |
| Goetic Warlocks | Up to 2; the first costs 110 ducats and no Glory | yes |
| Infernal Rivalry | Death Commandos forbidden | yes |
| Mammon's Chosen | Every model at least 80 ducats with its Battlekit, apart from Wretched and Glory-priced Mercenaries | yes (validation) |
| Preserve the Loot | No FIRE or SHRAPNEL Battlekit; Incendiary Ammunition and the normal Grenade Launcher forbidden; a gas Grenade Launcher (30, Limit 2) sold instead | yes |
| Price of Greed | Replaces Puppet Master on the Priest | no |
| Battlekit | Coin Hammer (20, L2, +1 INJURY DICE, HEAVY), Golden Calf Altar (20, L3), Standard of Mammon (25, L1), Tarnished Armour (50, L1, Armour -2, NEGATE GAS) | profiles yes, special rules no |
| Worship Mammon | Patron text only | no (campaign) |

PDF checks: on p.16 the 2026-12-10 Markdown had swapped the rules of the three items. The PDF prints the Gas Bombs' Keywords only up to IGNORE ELEVATED, and Choking Gas is their rule; RELOAD, SCATTER and IGNORE LONG RANGE are kept from the Infernal Bomb by Christian's choice (2026-12-21). Mammon's Chosen exempting Glory-priced Mercenaries is a reading so that the second Goetic Warlock is possible.
