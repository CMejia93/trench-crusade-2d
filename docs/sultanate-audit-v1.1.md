# The Sultanate of the Iron Wall: audit against the V1.1 compendium

Source: `The-Sultanate-of-the-Iron-Wall-Compendium.pdf` (V1.1). It is the only source used. Page numbers are the book's own (contents page). Rules are paraphrased here, not copied. The general rules are audited separately in `rules-audit-v1.1.md`.

Method: every entry, price, limit, keyword, ability, Battlekit item and the three warband variants (Assassins of Alamut / Fida'i, Defenders of the Iron Wall, House of Wisdom) were compared with `models.json`, `weapons.json`, `rules.json`, `rule-info.json`, `Variants.kt`, the roster validator (`Roster.kt`, `Loadout.kt`) and the simulator (`GameState.kt`, `Deployment.kt`). The roster rules are covered by `roster/SultanateTest`, the rules in play by `sim/SultanateTest`.

## What already matched
- Entry stats, base sizes and prices of the Yüzbaşı 75, Jabirean Alchemist 55, Sultanate Assassin 85, Azeb 25 (+5 Light Skirmishers), Sultanate Sapper 50, Janissary 55, Brazen Bull 115, Takwin Homunculus 40, the Faris, Janissary Officers, Kavass Azebs (+5 for +0 Melee), Dervish 55, Silahdar 75 and Sipahi 110 (pp.11-16, 17-26).
- The Armoury prices of the unique items (Alaybozan 10, Flame Cannon 60, Jezzail 7, M.U.R.A.D. Bombard 50, Siege Jezzail 30, Assassin's Dagger 15, Halberd-Gun 30, Titan Zulfiqar 30, Alchemist Armour 50, Al-inbiq 15, Alchemical Ammunition 3, Alchemical Fire 10, Cloak of Alamut 25, Corrosive Ammunition 10, Marid Shovel 15, Holy Relic 2 ☼, Takwin Anqa Bird 2 ☼, Wind Amulet 10) and their profiles (pp.7-10).
- Simulated and already right: Mastery of the Elements and Elemental Change, Unfettered Flame (Alchemical Fire), Protection From Harm, Blend In (Cloak), Gusts of Wind, Cause Confusion (Takwin Bird), Greek Fire (Flame Cannon), Echoing Blast (M.U.R.A.D. Bombard), Living Battering Ram, Trample, Set Mine / Defuse Mine / Fortify / Forward Positions, Temporal Assassin and Time Slip, Mubarizun, Mehteran, Agile, Pin, Whirling Dervishes, Hashashin Leaf, Mirage of Time, the Alchemical Formulas that only change a characteristic or a keyword.
- Variant limits: Fida'i (Master Assassin 1, Assassins 0-2, Dervishes 0-4, no Yüzbaşı / Alchemist / Janissaries / Lions / Bulls), House of Wisdom (1-2 Alchemists, one Homunculus each, Lions 0-3, Faris 0-2, Kavasses 0-3, no Yüzbaşı / Janissaries / Assassins) and Defenders of the Iron Wall (a Silahdar, Sappers 0-4, Janissary Officers 0-2, Sipahi 0-1, no Lions / Yüzbaşı / Assassins, no Cloak or Wind Amulet).

## Discrepancies found, all fixed in this commit

### Data
- **S1** The Master Assassin cost 80; the book says 95 (p.17).
- **S2** The Lion of Jabir carried FEAR (5 ducats) in its base entry, so a bare Lion cost 65 instead of 60. FEAR is the Royal Lion option, +5 (p.15). Added `royal-lion-fear` (like the existing `cleave-upgrade`) and took FEAR off the entry. The Brazen Bull keeps its innate FEAR.
- **S3** Hallucinogen Disguise cost 20; the book says 10 (p.18).
- **S4** Light Skirmishers could be bought for the Kavass Azebs; the Kavasses lose the ability (p.22).
- **S5** Cloak of Alamut had no tags: it is ELITE only, Limit 1 and part of the Sultanate Armoury (p.7).
- **S6** Sniper Rifle is "ELITE & Janissaries only, Limit 2" for the Sultanate; the data had the New Antioch limit of 3 and no restriction. Flamethrower is Limit 3 and Machine Gun Limit 1 for the Sultanate (the data had 2 and 2 from other armouries). Mountaineer Kit is Limit 2 and Troop Flag Limit 1 for the Sultanate (new tag `LIMIT-SULTANATE:n`).
- **S7** Alaybozan is "Sultanate Sappers only", but a Silahdar may take one as well (p.19).
- **S8** Halberd-Gun lacked Shield Combo (p.7).
- **S9** The Dervish had no Counter-Charge (p.17: +1 DICE to Melee Attacks after a CHARGE). `ModelProfileTest` had been asserting the opposite for the Dervish; the Janissary still does not have it.
- **S10** The Silahdar had no Rapid Redeployment (p.19).
- **S11** LIMITED POTENTIAL was missing on the Lion, Brazen Bull and Takwin Homunculus (a campaign keyword; no effect in one game).

### Roster validation (`Roster.kt`, `Loadout.kt`, the builder)
- **S12** The Sultanate Armoury was not a list: the builder offered only kit that at least two Sultanate entries share, so Pistol, Shotgun, Machine Gun, Polearm, Sword/Axe, Great Hammer/Maul, Frag Grenade, Medi-kit, Mountaineer Kit, Musical Instrument, Troop Flag, Binoculars, Gas Mask and others could not be taken, and the validator did not check Sultanate restrictions at all. Every item of the Armoury Table (p.7) now carries `ARMOURY:SULTANATE`, and `Rosters.sultanate` checks every non-standard piece: it must be in the Armoury (or be a variant item), and its "ELITE only / Brazen Bull only / Alchemist only / Sappers only" restriction (`REQ:`, `REQ-SULTANATE:`, which can now name the ELITE Keyword) is enforced. Reinforced Armour is ELITE & Janissaries only, so Dervishes cannot wear it (p.17).
- **S13** Warband limits were not enforced: exactly 1 Yüzbaşı (unless the variant has its own leader), 0-1 Alchemist, 0-2 Sappers, 0-2 Lions, 0-6 Janissaries, 0-1 Brazen Bull, 0-1 Assassin (pp.11-16). The House of Wisdom's 1-2 Alchemists is kept.
- **S14** The Lion of Jabir may only have Armour and a Wind Amulet (p.15); the Brazen Bull only HEAVY Weapons, and a Shovel only if it is a Marid Shovel (p.16). Both are enforced.
- **S15** The Takwin Homunculus has no Battlekit but its Alchemical Formulas (p.24): Human Hands give it Weapons (and a Trench Shield or Fire Shield), the Seal of Solomon Equipment, Gargantuan Size one Brazen Bull Weapon; a Homunculus with Human Hands and a Melee Weapon loses Pummelling Blows (p.25). Previously any weapon was accepted without Human Hands. Gargantuan Size now sets a 60mm base.
- **S16** An Alchemist with the School of Medicine cannot have a Medi-kit (p.23).
- **S17b** Variant pieces keep their own restriction: the Grand Cannon (Defenders of the Iron Wall) is outside the Armoury but still needs a Brazen Bull. The Brazen Bull stays 0-1 in that variant (the variant text does not change it).

### Older tests updated because the rules they encoded were wrong
- `RosterTest`: four Flamethrower Azebs now exceed the Armoury's Limit 3 (three pass, four error).
- `SamplesTest` / `Setup.kt` sample warband: rebuilt with 3 flamers, a shotgun Azeb with Standard Armour and Gas Mask (694 ducats).
- `VariantTest`: Master Assassin costs 95 (+15 default dagger); two Alchemists share the Cloak of Alamut (Limit 1) so one needs `~cloak-of-alamut`; the Brazen Bull is 0-1.
- `ModelProfileTest`: the Dervish now has Counter-Charge.

### Simulation
- **S17** Marksmanship of the Iron Wall (+2 instead of +1 DICE with the Elevated Position modifier), Siege Jezzail Teams (+1 DICE with a friendly model within 1"), the Sappers Corps climb bonus (+1 DICE to the Risky roll for a Sapper) are applied: the variant grants them (`Variants.grants`) to the warband.
- **S18** Fire Shield's Flame Repellent (-1 INJURY DICE against FIRE, even with IGNORE ARMOUR) and the Homunculus's Elemental Resistance (-1 INJURY DICE against FIRE or GAS) join Protection From Harm in `elementalGuard`.
- **S19** Banner of Desert Wind: Sandstorm takes 1" off the Movement Characteristic of a model that starts its Activation within 12" of an enemy bearer who is not Down. Charges now use the Movement Characteristic as it stands (the Wind Amulet's +3 was previously added to Move only).
- **S20** Thunderbolt of Alamut: +2" Movement and +1 DICE to the Dash roll. Startling Speed (Homunculus): +1 DICE to the Dash roll. Additional Arm: Pummelling Blows has CLEAVE 2.
- **S21** Slashing Attack (Assassin's Dagger): once a dagger Melee Attack has placed a Blood Marker, a retreat in that Activation draws no free strikes.
- **S22** 'Ilm al-Mizan (Al-inbiq Kit): the model must be more than 1" from every enemy; the target is an ARTIFICIAL friend within 6" in Line of Sight (it was within 1"), a Down target stands up for free, and D3 Blood Markers come off.
- **S23** School of Medicine ACTION (Success Roll with +1 DICE; 2 Blood Markers off, or a Down friend within 1" stands up) and Philosophy, Poetry and Theology (+1 DICE on the warband's Morale Check while the Alchemist is not Down or Out).
- **S24** Rapid Redeployment: after both sides have deployed and before any Infiltrator, the AI side with a Silahdar re-places its models, now that it has seen the enemy. Since SIM-8 (2026-12-13) a human side is asked too and re-places its models one by one.
- **S25** Hallucinogen Disguise: the Assassin may deploy anywhere at least 8" from every enemy, ignoring every other INFILTRATOR restriction.

## Abilities printed as equipment, and the reverse (cross-faction check, 2026-12-10)
The Court check (commit114, `court-abilities-v1.1.md`) found abilities stored as Battlekit. The same check here, against every Armoury list (p.7), the Battlekit section (pp.8-9), the model entries (pp.11-16), the three variants (pp.17-25) and the Alchemical Formulas. The Sultanate book has no sample lists. Fix pattern as for the Court: an ability a model's entry lets it buy is `POWER`, `ABILITY`, `OPTION:SULTANATE` with its `REQ`, not Equipment and not `ARMOURY:SULTANATE`; ids are unchanged, so saved rosters still load.

Already correct: Alchemical Fire, Cloak of Alamut, Wind Amulet, Takwin Anqā Bird, Hashashin Leaf, Elixir of Al-Khidr, Banner of Desert Wind, Anqā Guard and Explosive Charges are Equipment in an Armoury list and in the data; Mehterân is free for Janissaries, Dervishes and Fāris; Janissary Officers and Fāris get ELITE free; Kavasses cost 30 and lose Light Skirmishers; the Brazen Bull has FEAR built in. The Alchemical Formulas are neither Battlekit nor abilities in the book (a Homunculus "cannot have any Battlekit but can have Alchemical Formulas"): they stay as they are, their own kind of upgrade.

| # | Rule | Was | Now |
|---|---|---|---|
| K1 | Royal Lion (p.15): a Lion of Jabir can have FEAR for +5. | `royal-lion-fear` "FEAR (Royal Lion)", Equipment in the Sultanate Armoury: Battlekit, listed under Equipment, and allowed on a Lion only by a special case of its "Armour and Wind Amulet only" rule. | Lion ability "Royal Lion (FEAR)", listed with the ability upgrades. Same price and FEAR. |
| K2 | Royal Lion (p.15): CLEAVE 2 on its Melee Attacks for +5. | `cleave-upgrade`, Equipment in the Armoury; the simulator read it from gear. | Lion ability "Royal Lion (CLEAVE 2)"; `GameState.cleaveCount` reads it from the abilities. |
| K3 | Janissary Veteran (p.11), +5; the Silahdar "uses the Yüzbaşı Warband Entry" (p.19). | An ability, but tagged `ARMOURY:SULTANATE`, and `REQ:yuzbasi` refused it to a Silahdar. | `OPTION:SULTANATE`, `REQ:yuzbasi+silahdar`. A Defenders of the Iron Wall Silahdar can now buy it. |
| K4 | Light Skirmishers (Azebs, p.14), SKIRMISHER for +5. | Gear in the Armoury, listed under Equipment. | Azeb ability. Kavasses still cannot take it. |
| K5 | Assassin Acolytes (p.17), INFILTRATOR for +10, up to 3 Azebs. | Gear. | Ability (still `VARIANT-ITEM:fidai`, Limit 3). |
| K6 | Art of Assassination (p.17) and Secrets of the House of Wisdom (p.22): "can have one of the following abilities". | Gear, listed under Equipment. | Abilities (still variant items, Limit 1 each, one per model). `Rosters.sultanate` accepts `OPTION:SULTANATE` kit. In-app texts added for all nine, and for S1, S2, S4, S5. |
| K7 | Teeth and Claws (p.15), Trample (p.16: "does not use a Melee Weapon") and Pummelling Blows (p.24): attacks made without a Melee Weapon. | Melee Weapon profiles that the Court's Mercurial Blade (Court p.31: "one Melee Weapon equipped by the target") could borrow from: a Lying Knife against a Brazen Bull was offered "Trample: Ignore Armour". | The three profiles are tagged `ABILITY-ATTACK`, which `GameState.borrowableWeapons` leaves out (as the Insectile Stingers). The attacks themselves are unchanged. |
| K8 | Sipahi Automaton Cavalry (p.19): "at a cost of 110", using the Mamluk Faris entry, whose Battlekit it always has (Mercenaries p.12). | 110 plus its kit: 177 ducats (Jezzail 7, Great Sword 12, Reinforced Armour 40, Alchemical Ammunition 3, Combat Helmet 5). It is not MERCENARY, so the all-INNATE Mercenary price did not apply. | 110: base 43 plus the five items, which are `fixed` (the Combat Medic's convention). A Defenders roster with a Sipahi is 67 ducats cheaper. |

Tests: `SultanateAbilityKitTest` (8 tests, each citing its page). `VariantTest` now finds Mirage of Time among the abilities.

Book note: the Sipahi is "a Mercenary" at a ducat price but replaces the MERCENARY Keyword with SULTANATE, so it is unclear whether the Mercenary rules (all Battlekit INNATE, no other Battlekit) still apply. The fixed price of 110 is read as "its Battlekit is included". The Takwin's Artificial Life reads "-1 DICE to Injury Rolls" (p.24) where the Lion's and Bull's read "-1 INJURY DICE"; the engine applies -1 INJURY DICE to all three.

Nothing new is "not simulated".

Noticed, not changed: the Sipahi has an ARTIFICIAL Keyword the book does not print; its three Mamluk loadouts (p.12) are reduced to the Great Sword one; the Mamluk's Martial Prowess (no HEAVY on the Great Sword, ASSAULT Jezzail) is not applied; and nothing stops a Sipahi buying more Battlekit.

## Sipahi Automaton Cavalry and Special Battlekit (2026-12-11)
The Sipahi (p.19) "uses the Mercenary Entry for a Mamluk Faris, but it replaces the MERCENARY Keyword with the SULTANATE Keyword" (Mercenaries p.12).

| # | Rule | Was | Now |
|---|---|---|---|
| P1 | Mamluk Faris Keywords: MERCENARY, IGNORE OFF-HAND WEAPON (Mercenaries p.12); the Sipahi swaps MERCENARY for SULTANATE. | SULTANATE, ARTIFICIAL, IGNORE OFF-HAND. | SULTANATE, IGNORE OFF-HAND. 'Ilm al-Mizan no longer stands it up; the Vivisector push and the Horn of Luxuria now affect it. |
| P2 | "A Mamluk Faris always has" its Battlekit, and a Mercenary "cannot have any other Battlekit" (Mercenaries p.5, p.12). | Nothing stopped extra kit: the Builder offered grenades, the Rocket-Propelled Grenade, Gas Mask, Troop Flag, Medi-kit, Mountaineer Kit, Sniper Scope, Corrosive Ammunition and others. | `Variant.fixedKitOnly` (Defenders of the Iron Wall: the three Sipahi entries): `validate` refuses any kit outside the entry's `fixed`, so `Rosters.options` offers nothing. |
| P3 | "Either a Great Sword, or a Polearm and a Trench Shield, or a Pistol and a Sword/Axe"; Armour -3 with the Trench Shield. | Only the Great Sword loadout. | Three entries, each 110 ducats with all kit `fixed`: `sipahi-automaton` (Great Sword, base 43), `sipahi-automaton-polearm` (base 38), `sipahi-automaton-pistol` (base 45); one shared 0-1 limit (`groupMax`, `SIPAHI` in `Variants.kt`). Reinforced Armour -2 plus the Trench Shield -1 give -3. Swapping loadouts at the Quartermaster Step is campaign-only. |
| P4 | Martial Prowess: "The Mamluk's Greatsword does not have the HEAVY Keyword, and the Jezzail ... has the ASSAULT Keyword and Shield Combo stipulation." | Not applied (Armoury Great Sword/Axe with HEAVY, plain Jezzail). | Own profiles `mamluk-great-sword` (no HEAVY: Charge Bonus kept) and `mamluk-jezzail` (ASSAULT: can Shoot after a Charge or Fight; Shield Combo: Polearm, Trench Shield and Jezzail together pass the hand limits); Alchemical Ammunition fits it. Simulated: the engine reads both Keywords. |
| P5 | Rocket-Propelled Grenade: Special Battlekit, "a piece of Equipment that can be used once ... as a Ranged Weapon" (Rulebook p.73). | In `weapons.json` with the `SPECIAL` tag (backlog asked whether to give it its own kind). | Decided with the user: no new kind. The weapon entry is the profile the simulator shoots with; `SPECIAL` marks Special Battlekit as on the rules.json items; the Brazen Bull may take it and the Homunculus needs the Seal of Solomon (commit121); the Builder lists it under Glory items. Revisit if more Special Battlekit with a weapon profile appears. |

Tests: `SultanateAbilityKitTest` (Keywords, three loadouts at 110 and 0-1, no other Battlekit, Martial Prowess), `GameDataTest` (22 Sultanate entries).
Book note: the name says "Automaton" but no ARTIFICIAL Keyword is printed; the printed Keywords are followed.

## Still not simulated
- **Defenders of the Iron Wall:** nothing since SIM-25 (the gun battery; readings in "The Grand Cannon gun battery" below).
- **Weapon Collections** (one New Antioch and one Trench Pilgrims item): both armouries are in the data; since RULES-1 (2026-12-13) each piece is priced as the armoury it is taken from sells it (`id@SRC`; Martyrdom Pills from the Trench Pilgrims cost 20 ducats).
- **Enemy Hallucinogen / Secret Paths for the AI:** the AI places the Assassin like any Infiltrator.

Resolved by SIM-6 (2026-12-13): the Banner of Desert Wind and the Troop Flag count as LEADER for Morale Checks. Philosophy, Poetry and Theology's second clause (a Shaken warband's Success Rolls stay normal) needs nothing: the V1.1 Rulebook has no Shaken-Risky rule (only the Quickstart has it), so rolls are never Risky for being Shaken.

## Notes for the next audit
- The stale `sim:false` flags in `faction-rules.json` ("not simulated" pills) have not been reviewed for the earlier Sins or for the Sultanate variants; that is a separate pass.
- New Antioch is next, against `The-Principality-of-New-Antioch-Compendium.pdf`.

2026-12-11 (conversation 5, abilities listed as equipment): the data was right; the Builder listed printed abilities (the Yüzbaşı's TOUGH,
NEGATE FEAR and Mubarizun, Mehterân, Agile, Pin, Time Slip, Set Mine...) as Equipment or upgrade checkboxes because `Rosters.options` returned
them; fixed there (`docs/builder-options-v1.1.md`). Innate kit checked against pp.10-25: the Sapper's Shovel, the Lion's Teeth and Claws, the Bull's
Trample, the Homunculus's Pummelling Blows and the Sipahi's fixed kit are present. Nothing changed in the Sultanate data.

2026-12-12 (power classes, Sultanate pp.17, 22, 25): Art of Assassination (one per Assassin, never the same on two), Secrets of the House of Wisdom
(one per Jabirean Alchemist, never the same on two) and Alchemical Formulas (any number, each once; "cannot have any Battlekit but can have
Alchemical Formulas") are bought for ducats only. Was: tagged `ART`, `SECRET`, `FORMULA`; the limits were already validated, but the Builder showed
Arts and Secrets under "Upgrades you can buy" and Formulas under Equipment (the 2026-12-10 choice). Now: `CLASS:ART`, `CLASS:SECRET`,
`CLASS:FORMULA` (`roster/PowerClass.kt`), each under its own heading in the Builder and sidebar. Test: `PowerClassTest`.

## The Grand Cannon gun battery (SIM-25; Sultanate p.21)
How the simulator reads the rules where the book leaves room:
- **Profile:** +2 INJURY MODIFIER as printed on p.21; the Glory item (Rulebook p.73) has +2 INJURY DICE. A carried cannon uses the same profile.
- **Within 1" of it:** from the model's base to the nearest part of the piece (Rulebook p.15); the same for an enemy near the gun. A model without a Ranged Characteristic cannot fire it, since it must take a Shoot ACTION.
- **"Does not move as part of the same Activation":** before the shot (no Move, Dash, Charge or Fight) and after it, STRONG models included: STRONG lifts HEAVY, not this condition.
- **Measured from the gun:** range, Long Range, Line of Sight and the target's Cover, also for a friend hit by a shot into melee. Elevated Position still looks at the model making the attack, and Unstoppable Object throws the target away "from the attacking model", as printed.
- **Reposition!:** "instead of a Move, Dash or Charge ACTION" is read as for Othismos: it takes the place of the Move, and is not possible within 1" of an enemy or after a move or a HEAVY shot. The player chooses where to stop. The gun and the Bull also stop before the table edge, ground of another height, Dangerous terrain for the Bull, another base, or where the Bull would come within 1" of an enemy. A push that starts with the gun already within 2" of a model or high terrain may take its first inch, and stops there if it is still within 2".
- **The AI:** it fires a gun beside a model that has not moved when that beats what a move would bring, sends the nearest shooter towards a gun that has something to shoot (worth half the gun's best shot once within 1"), counts an enemy gun with its crew beside it as a threat, and has a Brazen Bull push a gun only when nothing is in its range and sight and the push changes that. Unless its player says otherwise, a push stops where the gun sees the most enemies.
- **Templates:** five of the six Iron Wall templates bring one battery; the 700 horde does not (a battery costs it two bodies: 14 wins of 40 with it, 24 without). 40 games each against the New Antioch horde of the category, wins-draws-losses before and after: 700 elite 26-1-13, 22-1-17; 700 horde 24-0-16, unchanged; 800 elite 23-0-17, 22-1-17; 800 horde 18-1-21, 30-0-10; 900 elite 20-1-19, 21-0-19; 900 horde 18-2-20, 21-0-19.
