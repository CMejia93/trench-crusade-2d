# Mercenaries compendium audit (V1.1)

Source of truth: `Mercenaries-Compendium.pdf` (V1.1, 14 pages). Rules are paraphrased. Commit 94 fixed M1-M9 and added three of the missing Mercenaries (see the status below). On 2026-12-12 the last four were added (section "Finishing the compendium" at the end): all 11 entries are now in the data.

## Status (commit 94)
- **M1** The Scripture Guardian has GOLEM, NEGATE FEAR, NEGATE GAS and NEGATE SHRAPNEL. The side of a GOLEM can no longer remove its Blood Markers (Treat, Arise and Be Healed, Ilm al-Mizan, REGENERATE, Eater of the Flesh), and the log names GOLEM or Disturbing Presence as the reason.
- **M2** The Guardian's melee weapons are chosen in the builder from its faction's Armoury (two 1-Handed or one 2-Handed, ducat prices, limits and ELITE/entry restrictions apply). Vengeful Scripture is its only fixed kit. `Rosters.fullyFixed` replaces the old "every Mercenary is INNATE" rule: the other Mercenaries are unchanged. A Mercenary with all-INNATE kit costs only its Glory price, whatever its kit items cost.
- **M4** Necrotic Gaze takes the Ranged Attack dice modifiers (long range beyond 12", cover, Aim, elevated position); the AI scoring uses them too.
- **M5** Purge has no roll; with no room the devoured model stays inside (the action is not offered then); the model just purged cannot be devoured again in the same Activation.
- **M6** Blood and Sin Markers on a devoured model pay for the Sin Eater's side's Goetic Spells (Sin Markers first). The pay prompt shows them.
- **M7** Hunger for Sin stops at 6 Sin Markers. **M8** Barbed Embrace works while the Warlock is Down. **M9** "Flaying Iron Claws" (id `flaying-iron-claws`), 2-Handed.
- M3 is cosmetic and left as it is.
- **Added:** Communicant Anti-Tank Hunter (5 ☼, New Antioch), Combat Biologist (3 ☼, New Antioch and Sultanate), Observer (5 ☼, New Antioch), each with its Glory price and no ducat cost.
  - The Combat Biologist's Gather Knowledge deed is tracked since RULES-34 (1 VP, a reading: the page gives none). The Goetic Warlock pays with BLOOD MARKERS in Heretic Naval Raiders too (a reading: p.13 names only Heretic Legions). The Observer's Eye of God and Voice of God are simulated since SIM-12. Inflict Pain and Pain Amplifier (Vivisector), Temporal Fugue, Prize Specimens, Iron Fists, the Anti-Materiel Rifle, and the Observer's profile are simulated.
- **Still missing:** Witchburner, Mendelist Ammo Monk, Mamluk Faris (New Antioch and Sultanate). Each needs new mechanics (Divine Judgement with no line of sight and the Found Guilty marker, shared Activations for the Ammo Monk's followers, the Automaton Destrier and Sworn Brethren fireteam). The Sister of Saint Cosmas is Pilgrims-only.

## What the compendium says in general (p.5)
- Mercenaries cost Glory (☼) only, and each entry lists which warbands may hire it. Any variant of a listed faction may hire them unless stated otherwise.
- They do not benefit from warband rules worded as "models in a [Faction] Warband" (Concentrated Attack, Hit and Run Tactics), but they still count as friendly models for every other rule.
- Unless stated otherwise their whole Battlekit is INNATE and they can carry no other kit. Armour's Injury Modifier is already in the profile.
- In a campaign they are ordinary warband members (thresholds, Glorious Deeds, Trauma, promotion, experience).

## Entries in the data (3 of 11)
| Entry | Cost, profile, keywords | Verdict |
|---|---|---|
| Goetic Warlock | 4 ☼, 6" +1/+1, armour -2, 40mm, ARTIFICIAL DEMONIC FEAR | Matches |
| Scripture Guardian | 7 ☼, 6" +2/+1, armour -2, 40mm | Profile matches; see M1, M2 |
| Sin Eater | 6 ☼, 6" -/+2, armour -2, 50mm, DEMONIC FEAR STRONG TOUGH | Profile matches; see M5, M6, M7 |

Hiring lists in the data match the book for these three (Warlock: Court; Sin Eater: Court; Guardian: Court, Sultanate, New Antioch).

## Discrepancies in the data and simulator
| # | Entry | Book | Data/engine | Severity |
|---|---|---|---|---|
| M1 | Scripture Guardian | Has the GOLEM keyword: Out of Action becomes Down (except from a Bloodbath), friendly Blood Markers cannot be removed by its own side, NEGATE FEAR and NEGATE GAS, never TOUGH (rulebook keyword glossary). | Keywords are MERCENARY + NEGATE SHRAPNEL. The engine already downgrades Out of Action for GOLEM, but the Guardian lacks the keyword, so it dies like an ordinary model. NEGATE FEAR/GAS and the marker restriction are not implemented for GOLEM at all. | High |
| M2 | Scripture Guardian | Its melee weapons are chosen from the faction Armoury at normal prices (two 1-Handed or one 2-Handed), obeying limits and ELITE restrictions; they are INNATE. | Fixed Sword/Axe + Trench Club, no choice, and three copies of the entry (Court, Sultanate, New Antioch). | Medium |
| M3 | Scripture Guardian | NEGATE SHRAPNEL comes from its Combat Helmet, which is correct, but it is written as a bare keyword rather than gear. | Same effect; cosmetic. | Low |
| M4 | Goetic Warlock | Necrotic Gaze is a Ranged Attack, so range, cover and the other Ranged Attack dice modifiers apply (Range 24"). | Rolls plain Ranged dice only: no long-range or cover modifier. | Medium |
| M5 | Sin Eater | Purge ACTION has no roll. The model is released Down within 1"; if there is no room, it stays inside. A model just purged cannot be re-targeted by Devour the Guilty in the same Activation. | Purge takes a Success Roll (4 dice) and can fail; with no room the devoured model is taken Out of Action; the same-Activation Devour ban is not enforced. | High |
| M6 | Sin Eater | Blood and Sin Markers on the devoured model can be removed to pay for Goetic Spells. | Spell pool is only DEMONIC friends' Sin Markers; the devoured model's markers (and its growing Blood Markers) are not usable. | Medium |
| M7 | Sin Eater | Hunger for Sin gives 2 Sin Markers each Activation while it holds a devoured model (Court). | Gives them, but without the 6-Marker cap used elsewhere. | Low |
| M8 | Goetic Warlock | Barbed Embrace: the Blood Marker is placed on enemies that Activate within 1" of the Warlock. | Only while the Warlock is Active (standing); a Down Warlock does nothing. The book has no such condition. | Low |
| M9 | Goetic Warlock | Flaying Iron Claws is a 2-Handed weapon. | Hands recorded as 0 and the name is spelled "Flayed". | Low |

## Mercenaries missing from the data (8 of 11)
| Entry | Cost | Hired by | Notes |
|---|---|---|---|
| Sister of Saint Cosmas | 2 ☼ | Pilgrims | Not in the sim (Pilgrims are not a simulated faction). |
| Witchburner | 6 ☼ | New Antioch, Pilgrims | Divine Judgement ACTION (18", FIRE, no LOS), Gavel of Justice, no Dash, ELITE, Found Guilty. |
| Mendelist Ammo Monk | 2 ☼ | New Antioch, Pilgrims | No weapons; three Ammunition Sacraments; Faithful Followers shared Activation. |
| Communicant Anti-Tank Hunter | 5 ☼ | New Antioch, Pilgrims | Anti-Materiel Rifle, Iron Fists (CLEAVE 2 unarmed), REGENERATE 1, STRONG, TOUGH. |
| Combat Biologist | 3 ☼ | New Antioch, Sultanate | Vivisector, Gas Grenades, extra Glorious Deed, Blessing Marker on Prize Specimens. |
| Observer | 5 ☼ | New Antioch, Pilgrims | Eye of God re-rolls, Temporal Fugue, Voice of God (activate any model). |
| Mamluk Faris | 4 ☼ | New Antioch, Sultanate | Three loadouts, Automaton Destrier (simulated, SIM-3 batch 2), Sworn Brethren fireteam (not yet). |

(The Mamluk is partly represented by the Sultanate variant's Sipahi at 110 ducats: since 2026-12-11 with all three loadouts, Martial Prowess and the printed Keywords, see `sultanate-audit-v1.1.md` P1-P4.)

Within the simulated factions the missing ones that apply are: New Antioch: Witchburner, Ammo Monk, Anti-Tank Hunter, Combat Biologist, Observer, Mamluk Faris. Sultanate: Combat Biologist, Mamluk Faris. The Sister is Pilgrims-only.

## Not yet checked
- Whether Mercenaries wrongly receive "models in a Warband" bonuses in the sim (no such rule is applied by faction today, so probably fine).
- The Mamluk/Sipahi details (Shield Combo stipulation, ASSAULT Jezzail, -3 armour with a Trench Shield) belong with the Sultanate audit.

## Abilities printed as equipment, and the reverse (cross-faction check, 2026-12-10)
Checked for the entries in the data (Goetic Warlock, Scripture Guardian, Sin Eater, Communicant Anti-Tank Hunter, Combat Biologist, Observer) and for the Sultanate's Sipahi, which uses the Mamluk Faris entry (p.12).

Already correct: the Warlock's Necrotic Gaze and Goetic Portal are Powers (spells); Flaying Iron Claws, Tenderiser Maul, Vengeful Scripture, Spear of the Synod, Vivisector, Gas Grenades and the Anti-Materiel Rifle are Battlekit and stored as weapons; the Glory price of an all-INNATE Mercenary covers its kit. The Combat Helmet of the Scripture Guardian and Sin Eater is still a bare NEGATE SHRAPNEL Keyword (M3 above: same effect, left as it is).

| # | Rule | Was | Now |
|---|---|---|---|
| X1 | Iron Fists (Communicant, p.8): a Melee Attack with CLEAVE 2 "even though it does not have a Melee Weapon". | A Melee Weapon profile that the Court's Mercurial Blade ("one Melee Weapon equipped by the target", Court p.31) could pick. CLEAVE is not one of the Keywords it borrows today, so nothing was offered: a latent fault. | The profile is tagged `ABILITY-ATTACK`, like the Insectile Stingers and the Sultanate's Trample, Teeth and Claws and Pummelling Blows. Test: `MercenaryV11Test` (Iron Fists ... Mercurial Blade cannot borrow). |
| X2 | Sipahi Automaton Cavalry (Sultanate p.19): 110 ducats with the Mamluk Faris Battlekit. | 177 ducats. | 110; see `sultanate-audit-v1.1.md` (K8). |

Nothing new is "not simulated".

## Innate kit missing (2026-12-11, conversation 5)
| Rule | Was | Now |
|---|---|---|
| Goetic Warlock "always has Reinforced Armour and Flaying Iron Claws" (p.13) | Claws only; the -2 sat in the profile's `armour` | Reinforced Armour in its gear, profile `armour` 0: still -2 |
| Sin Eater "always has Reinforced Armour, a Combat Helmet, and a Tenderiser Maul" (p.14) | Maul only, -2 in the profile | Armour and Helmet in its gear, profile 0 |
| Scripture Guardian "always has Reinforced Armour, Combat Helmet, and Vengeful Scripture" (p.12) | Scripture only (fixed), -2 in the profile | Armour and Helmet fixed too; `totalCost` charges a Mercenary nothing for its fixed kit, so it still pays 7 Glory plus the Melee Weapons it buys |
| Combat Biologist "always has Standard armour, Gas Grenades, a Gas Mask, and a Vivisector" (p.9) | no Armour, -1 in the profile | Standard Armour in its gear, profile 0 |
| Observer "always has Standard Armour, a Combat Helmet, a Gas Mask, a Medi-kit, and a Spear of the Synod" (p.10) | no Armour, -1 in the profile | Standard Armour in its gear, profile 0 |

The Warlock's Necrotic Gaze and Goetic Portal ("always has ... cannot lose or replace", p.13) are tagged INNATE like Burning Inferno. No price,
Armour or Glory changes; the simulator played the Armour already (from the profile). Test: `MercenaryV11Test`.

## Finishing the compendium (2026-12-12)
Built from pp.5-7 and p.12, checked on the PDF pages. Every entry is all-INNATE and priced in Glory only, like the Warlock (`Rosters.fullyFixed`: no `fixed` list, `baseCost` 0); its Armour is on the item, the profile's Armour is 0. One copy per hiring faction, as the Scripture Guardian copies are.

| Entry | Ids | Book | Simulated |
|---|---|---|---|
| Sister of Saint Cosmas, 2 ☼, PILGRIM only (p.5) | `sister-of-saint-cosmas-pilgrims` | 6"/Infantry, +0/+0, Armour -1, 25mm; Standard Armour, Gas Mask, Medi-kit, Misericordia; Expert Medic, Finish the Fallen; MERCENARY, NEGATE FEAR | Everything (the Combat Medic's `expert-medic` and `finish-the-fallen`, same wording). Add a Procession copy when that faction exists. |
| Witchburner, 6 ☼, NEW ANTIOCH and PILGRIM (p.6) | `witchburner-antioch`, `witchburner-pilgrims` | 6", +0/+2, Armour -2, 32mm; Reinforced Armour, Combat Helmet, Gavel of Justice (new weapon `gavel-of-justice`: 1-Handed Melee, CRITICAL, FIRE); MERCENARY, ELITE, FEAR, NEGATE DIFFICULT TERRAIN, NEGATE FIRE, TOUGH | Gavel and Keywords; since SIM-3 batch 1 (2026-12-13) also Dignified Conduct, Divine Judgement ACTION (its own 18" attack profile, no Line of Sight), Elitist and Found Guilty (Fallen Warbands: Court, Heretic Legions, Naval Raiders, Black Grail). |
| Mendelist Ammo Monk, 2 ☼, NEW ANTIOCH and PILGRIM (p.7) | `ammo-monk-antioch`, `ammo-monk-pilgrims` | 6", -1/-1, Armour 0, 25mm; Gas Mask only, no weapons, cannot attack; MERCENARY | It has no Shoot or Fight. Ammunition Sacrament ACTION simulated since SIM-3 batch 3 (2026-12-13). Not simulated: Faithful Followers. |
| Mamluk Faris, 4 ☼, NEW ANTIOCH and SULTANATE (p.12) | `mamluk-faris-antioch`, `-antioch-polearm`, `-antioch-pistol`, and the same three for `-sultanate` | 6", +1/+1, Armour -2 (-3 with the Trench Shield), 32mm; Reinforced Armour, Combat Helmet, Jezzail with Alchemical Ammunition, and Great Sword, or Polearm and Trench Shield, or Pistol and Sword/Axe; MERCENARY, IGNORE OFF-HAND WEAPON | One entry per loadout, with the Sipahi's weapons and Martial Prowess (`mamluk-jezzail`, `mamluk-great-sword`); 0-1 across the three loadouts in every warband (`MAMLUK` in `Variants.kt`, checked in `Rosters.validate`). Not simulated (`unmodeled`, as on the Sipahi): Automaton Destrier deployment, Sworn Brethren Fireteam. The Sipahi entries are unchanged. |

### General rules (p.5), checked against all 11
| # | Rule | Was | Now |
|---|---|---|---|
| G1 | Glory prices, 0-1 and hiring factions of the six older entries | Correct (Warlock, Sin Eater: Court; Guardian: any warband, Pilgrims included; Biologist: New Antioch, Sultanate; Anti-Tank Hunter, Observer: New Antioch, Pilgrims) | Unchanged |
| G2 | "Mercenaries can be recruited by any of the Warband Variants", and their Battlekit is INNATE | A variant's Battlekit restrictions were applied to a Mercenary's own kit: the Scripture Guardian (and the new Witchburner and Mamluk) could not join Éire Rangers, whose Reinforced Armour is only for Mechanized Heavy Infantry | The variant restrictions (`kitOnly`, `kitBan`, NO-ARMOUR, `heavyOnly`, `noTags`) skip an all-INNATE Mercenary and the Guardian's fixed kit; the Guardian's bought Melee Weapons are still checked. New Antioch's REQ check (Reinforced Armour for ELITE) skips an all-INNATE Mercenary too (the Mamluk is not ELITE). Test: every Mercenary in every variant of each hiring faction adds no error |
| G3 | Mercenaries do not benefit from "models in a [Faction] Warband" rules, such as Concentrated Attack (p.5; Sworn Brethren p.12) | A Mercenary given a Fireteam letter used Concentrated Attack | `GameState.concentrated` is false for a MERCENARY attacker; its hits still let its New Antioch partner use the rule |

Tests: `MercenaryHiresV11Test` (prices, profiles, a legal warband per hiring faction with Glory totals, an illegal hire per faction that may not hire each one, Mamluk 0-1 across loadouts, every variant, not-simulated warnings, the Ammo Monk has no attacks, Concentrated Attack). `GameDataTest` counts 25 Sultanate entries.

### Book inconsistencies
None found. (The Sipahi's reading of the Mamluk entry is in `sultanate-audit-v1.1.md`.)

### Noticed, not changed
- Defenders of the Iron Wall can hire a Mamluk Faris as well as its Sipahi: the book forbids neither.
- War Pilgrimage of Saint Methodius bans Ammo Monks and Communicant Anti-Tank Hunters (Trench Pilgrims p.15): for its own conversation.
