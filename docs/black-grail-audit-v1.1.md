# Cult of the Black Grail audit (V1.1 compendium)

Source: `rules/The-Cult-of-the-Black-Grail-Compendium.md` pp.5-16 (base faction); the variant is in its own section below. Tests: `BlackGrailV11Test` (no sample lists in this book: a full legal warband and illegal warbands per rule), `BlackGrailSimTest`.

## Placement
Own faction **"Black Grail"** (tag `GRAIL`), Fallen, BLACK GRAIL Faction Keyword on every model. Mercenary: the Sin Eater (`sin-eater-grail`, Mercenaries p.? "HERETIC, BLACK GRAIL and THE COURT").

## Special rules (p.6)
| Book | Build | Sim |
|---|---|---|
| INFECTION MARKERS (placed like BLOOD MARKERS, spread at Activation, spent like BLOOD MARKERS) | text; every weapon or ability that places them keeps the Keyword as text | no |
| Terrifying: -1 DICE to the opponent's Morale Checks unless COURT or BLACK GRAIL | text | no |
| Undead Fortitude (every entry but the Amalgam): -1 INJURY DICE unless the attack has FIRE | ability `undead-fortitude` | yes |

## Armoury (p.7) and Battlekit (pp.8-9)
Rulebook items get `ARMOURY:GRAIL` at the printed price: Blunderbuss 5, Bolt-Action Rifle 10, Musket 5, Pistol 6, Shotgun 10; Bayonet 2, Great Hammer/Maul 10, Great Sword/Axe 12, Polearm 7, Sword/Axe 4, Trench Club 3, Trench Knife 1; Gas Grenades 10; Trench Shield 10; Reinforced Armour 40 ELITE, Standard Armour 15; Combat Helmet 5, Field Shrine 2 Glory, Musical Instrument 15 L1, Troop Flag 1 Glory L1, Unholy Trinket 15.

New Battlekit:
| Item | Price, stipulations | Profile | Sim |
|---|---|---|---|
| Beelzebub's Axe | 30, ELITE, L1 | 2H melee, +2 INJURY DICE, HEAVY, INFECTION MARKERS | dice yes, markers no |
| Black Grail Shield | 20, ELITE, Shield Combo | Shield, -1 INJURY MODIFIER; Power of the Black Grail | armour yes, Power no |
| Compound Eyes Helmet | 10, ELITE and Heralds, Headgear, L3 | NEGATE SHRAPNEL, +1 DICE to Ranged Attacks | yes |
| Corruption Belcher | 30, L2 | 2H 8", FLAMETHROWER, GAS, IGNORE ARMOUR | yes |
| Grail Devotee | 15 ducats or 2 Glory, ELITE, at most 2 models, up to 2 each | +1 INJURY MODIFIER to Melee Attacks each | yes |
| Infested Rifle | 15, Bayonet Lug | 2H 18", ARMOUR PIERCING; Semi-Sentient Bullets | profile yes, markers no |
| Parasite Grenades | 15 | Grenade 8", ASSAULT, FUMBLE, IGNORE COVER, IGNORE LONG RANGE; Terrifying Hallucinations | profile yes, forced move no |
| Plague Blade | 7, ELITE, L3 | 1H melee, INFECTION MARKERS | profile yes, markers no |
| Putrid Shotgun | 20, Bayonet Lug, Shield Combo, L2 | 2H 12", +1 DICE, ASSAULT, SHOTGUN, INFECTION MARKERS | profile yes |
| Viscera Cannon | 50, ELITE, L2 | 2H 24", +2 DICE, HEAVY; Self Sacrifice | profile yes, Self Sacrifice no |

Grail Devotee build: two items, `grail-devotee` (15 ducats) and `grail-devotee-glory` (2 Glory); a model may have one of each (2 Devotees), and at most 2 models may have any.

## Entries (pp.10-16)
| Entry | Price, limit | Build |
|---|---|---|
| Lord of Tumours | 130, 0-1 | Crushing Blows (fixed melee attack with CLEAVE 2), Beelzebub's Touch (no), Undead Fortitude; BLACK GRAIL ELITE FEAR LEADER NEGATE GAS STRONG TOUGH; 50mm |
| Plague Knight | 60; with a Lord 0-2, without 1-3 | must have Armour; Ranks (one each): Knight Companion of the Fly +5 (Ranged or Melee +1), Knight of the Rotten Cross +5 L1 (1 Ranged or Melee Weapon from the New Antioch or Heretic Legions Armoury), Plague Almoner +10 (no) |
| Corpse Guard | 55, 0-3 | Bodyguard and Parasite Host (no), Undead Fortitude; ELITE FEAR NEGATE GAS |
| Grail Thrall | 25 | no Battlekit, fixed unarmed melee attack; Overwhelming Horde +1 DICE per friendly model within 3" (yes); 1 Grail Strain, 2 at a Threshold of 1,000 or more: Bolgias Gut 10 (no), Hellfly Host 0 (6" FLYING, loses Undead Fortitude), Leech Grip 7 (Melee +0; Retreat marker no), Tapeworm Throng 10 (no) |
| Herald of Beelzebub | 50, 0-4 | 10" FLYING, Ranged Weapons and a Compound Eyes Helmet only; Infected Proboscis (fixed attack); Maddening Buzzing +10 on 1 (no) |
| Grail Hound | 55, 0-3 | 8", no Battlekit, Teeth & Claws (fixed attack), Frightening Speed (Dash +1 DICE yes; standing up no), Disease Carrier (no), Infested Carcasses +5 (no) |
| Amalgam | 150, 0-1 | Armour -1, 60mm; Gluttonous Arsenal fixed INNATE as two profiles (Melee CLEAVE 3 and 16" ASSAULT AUTOMATIC 3); Corpulent -2 INJURY DICE (yes); Vile Corpus: Bombardment Horde +20 (Ranged +1, Melee +0; BLAST option no); Absorb, Trample, Unstoppable, Curse on Creation (no); TOUGH |

Requirement: at least 1 Lord of Tumours or 1 Plague Knight; with a Lord, at most 2 Plague Knights; without, 1-3. The Lord or a Plague Knight leads.

## Book inconsistencies and PDF checks
- p.8: Grail Devotee "the second ... is paid in 👑 instead of 👑": a symbol is lost. Read as: one Devotee in ducats and one in Glory per model.
- p.16: only one Vile Corpus (Bombardment Horde) is printed though the text says "up to 1 Vile Corpus (see below)".
- The Amalgam's Gluttonous Arsenal profile mixes "Armour" in the table header; taken as Type Special, Melee/16".
- p.11: a Knight of the Rotten Cross weapon is "purchased ... from the New Antioch or Heretic Legions Armoury Tables", so since RULES-1/RULES-3 (2026-12-13) it is priced as that armoury sells it (`id@SRC`: a Hellblade from Heretic Legions costs 1 Glory, no ducats). A roster saved before keeps the base price and gets a note to re-add the weapon. The Markdown text prints no price rule; PDF check still welcome. Grail Devotee (p.8, lost symbol) and the single Vile Corpus (p.16): readings unchanged, PDF checks for Christian (agents do not open PDFs).

## Result
- Built as its own faction "Black Grail" (tag GRAIL); fixed attacks (Crushing Blows, the Thrall, Herald and Hound attacks) are INNATE `ABILITY-ATTACK` weapons like the War Wolf's; the Gluttonous Arsenal is two fixed INNATE weapon profiles (melee and 16").
- Simulated: Undead Fortitude, Corpulent, Overwhelming Horde, Frightening Speed (Dash), Compound Eyes Helmet, Grail Devotees, all weapon profiles.
- Simulated by SIM-13 batch 1: INFECTION MARKERS (placement by the INFECTION MARKERS keyword, Semi-Sentient Bullets on a Critical, Infested Carcasses; spread at Activation; spent with Blood Markers, Blood first; 6 of each; Bloodletting on the 6th of either), Terrifying, Beelzebub's Touch, Parasite Host, Maddening Buzzing, Disease Carrier.
- Not simulated: Bodyguard, Power of the Black Grail, Self Sacrifice, Terrifying Hallucinations, Plague Almoner, Bolgias Gut, Tapeworm Throng, Leech Grip's Retreat marker, the Amalgam's Absorb, Trample, Unstoppable and Curse on Creation, Bombardment Horde's BLAST option.

## Dirge of the Lost Hegemon (prompt 15, pp.17-18), variant id `dirge`

Tests: `DirgeV11Test`, `DirgeSimTest`. Plan: built with the recommended options (standing instruction).

| Rule | Build | Sim |
|---|---|---|
| The Bereaved | Own entry `bereaved` (the Grail Thrall with Ranged +0, 35 ducats): Ranged Weapons, Grenades, a Trench Shield, Standard Armour, a Musical Instrument or a Troop Flag; only Hellfly Host. Grail Thralls are not allowed in the variant (judgment call: "the Bereaved use the Grail Thrall entry") | yes |
| Dishonoured | Beelzebub's Axe and Black Grail Shield forbidden | yes |
| The Executor | Own entry `executor` (Plague Knight, Ranged +1, LEADER, TOUGH, 80), exactly 1; its Ranged rank is `executor-companion-ranged` (+1 to +2); 0-2 Plague Knights | yes |
| The Fallen | No Lord of Tumours or Amalgam | yes |
| Hegemon's Last Blessing | Putrid Shotgun Limit 3, Viscera Cannon Limit 3 and not ELITE only | yes |
| Hegemon's Will | Command Bereaved ACTION on the Executor and Plague Knights | no (needs INFECTION MARKERS) |
| The Lost | 0-2 Grail Hounds, 0-2 Heralds | yes |
| Broken Crown | 20, ELITE, Limit 1; Locus of Despair | no |
| Urn of the Bitter Ashes | 40, ELITE, Limit 1; Sinister Whispers -1 DICE to Ranged Attacks against the bearer or a friendly model within 3" | yes |

**2026-12-12, power classes (Black Grail pp.11, 13).** Grail Strains (up to 1 per Grail Thrall, 2 at a Threshold of 1,000 ducats or more; bought at recruitment or in the Quartermaster Step) and Plague Knight Ranks (one per Plague Knight) are bought for ducats only. Was: tagged "GRAIL STRAIN" and "PLAGUE KNIGHT RANK"; limits validated, but the Builder showed both under "Upgrades you can buy". Now: `CLASS:GRAIL-STRAIN` and `CLASS:PLAGUE-RANK` (`roster/PowerClass.kt`), each under its own heading in the Builder and sidebar. Test: `PowerClassTest`.
