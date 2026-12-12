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
Stealth Generator (-1 DICE to Ranged Attacks at a Death Commando); Unholy Hymns for enemy attacks within 8"; Loping Dash; Law of Hell (the Court's code);
the Infernal Bomb's BLAST, SCATTER, IGNORE COVER, IGNORE LONG RANGE; the War Wolf's attacks; Legionnaire profiles; every Builder rule.

## Not simulated (flagged)
Puppet Master, Hide, Unholy Hymns on non-attack Success Rolls, Dark Blessing, Chattel (campaign), Abiotic Life, Levitate, Infernal Bomb Infernal Strike / Mighty
Explosion / Duck / IGNORE ELEVATED POSITION, Silenced Pistol Silent, Blasphemous Staff Evil Power, Tartarus Claws Harrowing Assault, Hellbound Soul Contract
Fiery Exodus, Goetic Warlock paying spells with BLOOD MARKERS in this faction.

## Book inconsistencies
- Blasphemous Staff: "2 ☼" in the Armoury table (p.6), "2 👑" on p.7. The table is followed (2 ☼); check the PDF.
- The Death Commando's Stealth Generator text is missing from the Markdown table; read from the page's plain text.
