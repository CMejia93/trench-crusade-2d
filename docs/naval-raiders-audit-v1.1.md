# Heretic Naval Raiders audit (V1.1 compendium)

Source: `rules/Heretic-Naval-Raiders-Compendium.md` pp.11-46. Base faction only; the variants are audited in their own sections below once built. Tests: `NavalRaidersV11Test` (both sample lists at 700 ducats), `NavalRaidersSimTest`.

## Placement (decision)
Recommended and taken: its own faction **"Heretic Naval Raiders"** (data tag `NAVAL`), Fallen, HERETIC Keyword stored on every model so the HERETIC Mercenaries (Goetic Warlock, Sin Eater) can be hired. Its variants (Drowned Choir, Leviathan Shoal) become `Variant(..., "Heretic Naval Raiders")`.

## Special rules (p.11)
| Book | Build | Sim |
|---|---|---|
| Fast as Lightning: +1 DICE to the Dash Risky Success Roll | ability `fast-as-lightning` on every entry; uses the Loping Dash hook | yes |
| Unseen Advance: up to 3 non-ELITE models gain INFILTRATOR for +10 each | ability `unseen-advance` (`OPTION:NAVAL`, 10, LIMIT 3, KEYWORD:INFILTRATOR); validation refuses ELITE models | keyword yes (deployment as for other INFILTRATORs) |

## Armoury (pp.12-14)
Every item exists already (Heretic Legions armoury) and gets `ARMOURY:NAVAL` with the same price and Limit, except:
| Item | Book (Naval) | Heretic Legions | Build |
|---|---|---|---|
| Machine Gun | 50 | 40 | costBy Naval 50 |
| Submachine Gun | 25 ducats | 2 Glory | costBy 25, gloryBy 0 |
| Shovel | 5 | not in HL armoury | `shovel-kit` gets ARMOURY:NAVAL |
| Hellbound Soul Contract | Heretic Raiders and Legionnaires, L3 | Troopers | REQ-NAVAL:heretic-raider |
| Reinforced Armour | ELITE and Anointed Heretic Raiders | ELITE and Anointed | REQ-NAVAL:ELITE+anointed-heretic-raider |
| Tartarus Claws | Abyssal Commando only | Death Commando | REQ-NAVAL:abyssal-commando |
| Tormentor Chain | campaign Glory item only (3 Glory, L2) | in the armoury | not added (campaign only) |

New Battlekit (pp.15-18): Boarding Axe (10, 1H, ARMOUR PIERCING, CRITICAL, RISKY; Boarding climb bonus simulated (SIM-15)), Hull Drill (20, Abyssal Commando only, 1H, CRITICAL, HELD, IGNORE ARMOUR, RISKY), Shark Tooth Talisman (10, CONSUMABLE, NEGATE FEAR; Blood Frenzy not simulated), Wrecker's Torch (15, ELITE only, 2H, ARMOUR PIERCING, BLOCK, CUMBERSOME, FIRE, Shield Combo). Blasphemous Staff, Sacrificial Blade, Tartarus Claws, Silenced Pistol, Hellblade: the Heretic Legions ids are reused (same profile and price).

## Entries (pp.20-34)
| Entry (new id) | Price, limit | Kit and abilities | Keywords |
|---|---|---|---|
| Heretic Captain `heretic-captain` | 80, exactly 1 | Puppet Master (not simulated) | HERETIC ELITE LEADER TOUGH |
| Abyssal Commando `abyssal-commando` | 90, 0-1 | Fade ACTION (not simulated), Mist-Shrouded (-1 DICE to Ranged Attacks against it, simulated), Abyssal Armour upgrade +5 on bought Reinforced Armour (water terrain not simulated); only Silenced Pistols as Ranged Weapons and Gas Grenades | HERETIC ELITE INFILTRATOR |
| Drowned Chorister `drowned-chorister` | 65, 0-1 | Unholy Hymns (simulated), Leviathan Bell option +10 (as Levitate, simulated by SIM-15) | HERETIC ELITE FEAR |
| Heretic Raider `heretic-raider` | 30 | Legionnaire +10 (Ranged or Melee +1, never more Legionnaires than Raiders) | HERETIC |
| Wretched `naval-wretched` | 25 | Battlekit up to 10 ducats, at least 1 Weapon; Chattel, Dark Blessing, Law of Hell | HERETIC |
| Anointed Heretic Raider `anointed-heretic-raider` | 95, 0-2 | fixed INNATE Reinforced Armour and Infernal Brand (base 50), no other Armour | HERETIC STRONG |
| Sea Hag `sea-hag` | 100, 0-1 | fixed Infernal Bomb, Infernal Mine upgrade +10 (simulated, SIM-15), no Ranged Weapons or Grenades; Abiotic Life, Levitate | HERETIC ARTIFICIAL NEGATE FEAR NEGATE GAS |
| Goetic Warlock, Sin Eater | Mercenaries | copies `-naval` | |

## Sample lists (pp.41-46), the price check
Beachhead Assault Doctrine 700 and Assassination Force Doctrine 700: entered model by model in `NavalRaidersV11Test`.

## Book inconsistencies
- p.25: the Leviathan Bell paragraph starts with the Abyssal Armour sentence (a copy error); only the Bell sentence is used.
- p.44 sample: Piaget carries an Automatic Shotgun, a Great Sword and a Trench Shield; Keret a Boarding Axe and a Sword. The hand rules decide (Rulebook); noted if the validator objects.

## Result
- Built as its own faction "Heretic Naval Raiders" (tag NAVAL). Both sample lists validate and cost 700 ducats with the printed per-model prices.
- Not simulated (flagged `sim:false` in the faction rules): Puppet Master, Fade ACTION, Abyssal Armour. Infernal Mine (SIM-15), Leviathan Bell, Boarding, Blood Frenzy, Levitate, Dark Blessing, Abiotic Life and Chosen Sons are simulated (SIM-15 batch 1).
- Simulated: Fast as Lightning (Dash +1 DICE), Mist-Shrouded, Unholy Hymns, the Infernal Bomb as for the Artillery Witch, with Infernal Strike, Mighty Explosion and Duck (RULES-6; the Sea Hag's p.34 text gives DEADLY to any model that was the target, the Witch's p.12 only to an enemy).
- Not added: the campaign Tormentor Chains (Glory item, 3, Limit 2), since the Builder has no campaign Glory items list.

## Warband variants (prompts 12-13, pp.35-38)

Tests: `NavalRaidersVariantsV11Test`, `NavalVariantsSimTest`.

### The Drowned Choir (`choir`)
| Rule | Build | Sim |
|---|---|---|
| A Song Within the Deep: 1-3 Drowned Choristers; exactly 1 takes the Leviathal Chorus upgrade (+20): 40mm base, LEADER, TOUGH, Unholy Hymns replaced by Dread Harmony | required drowned-chorister 1..3 (max 3); `leviathal-chorus` (VARIANT-ITEM, 20, Chorister only) requiredKit 1..1, SET-MM:40, KEYWORD LEADER and TOUGH (TOUGH effect), DROP:unholy-hymns | profile yes; Dread Harmony (enemy rolls within 8" become Risky) no |
| A Wretched Chorus: Wretched cost 30, Melee +0; +1 within 8" of a Chorister or the Chorus | modelPrice 30; grant `wretched-chorus` (SET-MELEE:0); +1 DICE to its Melee Attacks within 8" of a friendly Chorister | yes |
| Mounting Madness: +4" to Unholy Hymns if within 8" of another friendly Chorister or the Chorus | grant `mounting-madness` to Choristers; the Hymns range becomes 12" | yes |
| To No Purpose Save Their Own: no Heretic Captain, Abyssal Commando, Sea Hag, Anointed Heretic Raiders | forbidden; the Captain requirement does not apply; the Leviathal Chorus is the LEADER | yes |

Judgment call: the +1 for Wretched near a Chorister is read as Melee +1 DICE (their Melee Characteristic), applied to Melee Attacks only.

### The Leviathan Shoal (`shoal`)
| Rule | Build | Sim |
|---|---|---|
| Charge and Rend: no more Ranged Weapons than Melee Weapons in the warband; no HEAVY Ranged Weapons; Sacrificial Blades Limit 4 and allowed on Anointed Heretic Raiders | validation counts bought Ranged Weapons (Grenades and ability attacks not counted, since the Armoury lists Grenades as their own Type) against bought Melee Weapons over the whole roster; HEAVY Ranged Weapons refused; kitLimit sacrificial-blade 4; Anointed may take it | validation only |
| Chosen Sons: an Anointed gains TOUGH after its first melee Out of Action | text | yes (SIM-15) |
| Feeding Frenzy: +1 DICE to Melee Attacks per model (friend or foe) with BLOOD MARKERS within 1", max +3 | grant `feeding-frenzy` to every model | yes |
| Only the Strong Survive: 0-4 Anointed, up to 1 ELITE for free; Captain STRONG; no Drowned Choristers, Wretched or Sea Hags | max anointed 4; `shoal-chosen` (VARIANT-ITEM, 0, Anointed only, Limit 1, KEYWORD:ELITE); Captain granted STRONG; forbidden | yes |

Judgment call: Charge and Rend is counted over the whole roster ("models in a Leviathan Shoal Warband cannot have more...; remove Ranged Weapons from the Warband Roster"), not per model.
