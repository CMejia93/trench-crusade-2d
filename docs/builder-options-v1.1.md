# Builder options and hand limits (V1.1, commit121, 2026-12-10)

Two Builder bugs, checked against the V1.1 Digital Rulebook and the audited compendia (pages are PDF pages). Covered by
`roster/BuilderOptionsTest` (8 tests), `sim/TakwinArmTest` (4) and the corrected `sim/SlothTest`.

## Rule: the Builder lists only what `Rosters.options` returns

`Rosters.options(data, roster, key)` answers, for the model `key` of a warband, every piece of kit it has and whether each other candidate
(`Rosters.candidates`) would be accepted. The answer is `Rosters.validate` itself: the kit is added as the Builder adds it (`Rosters.withKit`: standard
kit put back, a new suit of Armour swapped in, a dual-purpose weapon's Melee profile kept with it) and it is allowed when the warband gets no new error
(counts in the texts ignored; Over budget / Over Glory budget ignored). Kit outside the model's lists (`Rosters.listed`) is refused without running
`validate`, and what the variant grants the model for free is not listed. The Builder shows only allowed kit and what the model carries; it repeats none
of the rules. Decision of 2026-12-10: kit that is blocked only for now (hands full, Limit reached, a NEEDS item missing) is hidden too, not greyed;
`KitOption.reason` keeps the engine's reason if that is ever wanted.

## Problem 1: two 2-Handed Melee Weapons

Rulebook: Battlekit Limits (p.33) one 2-Handed or two 1-Handed Weapons of each kind, one Grenade type, one Armour, one Shield; Shields (p.33) take one hand,
leave one 1-Handed Melee and one 1-Handed Ranged Weapon, no 2-Handed Weapon unless both have Shield Combo (also p.43); Dual-purpose (p.33) counts once;
Two Hands, One Head and a Body (p.34); CUMBERSOME (p.25) needs two hands even for STRONG; HELD (p.26) takes a hand; STRONG (p.27) carries ONE 2-Handed
Melee Weapon as 1-Handed; Lost Arm (p.54) is a campaign injury.

Exceptions printed in the audited books: STRONG entries (Praetor, Hell Knight, Desecrated Saint, Yüzbaşı, Janissary, Brazen Bull, Faris, Silahdar,
Janissary Officer, Mechanized Heavy Infantry NA p.13 / Prussia p.32, Anti-Tank Hunter Mercenaries p.8, Sin Eater); kit that gives STRONG (Highland Strength
NA p.18, Hashashin Leaf Sultanate p.18, Inhuman Strength p.25); Reiver Legacy (NA p.18); Desecrated Saint arms (Court p.15); Hunter of the Left-Hand Path
(Court p.13); Lion of Jabir (Sultanate p.15); Brazen Bull HEAVY Weapons only, Mobile Grand Cannon 1-Handed, Marid Shovel (pp.9, 16, 21); Takwin Human Hands
with Additional Arm (p.25); Dervish IGNORE OFF-HAND (p.17); Scripture Guardian (Mercenaries p.11); Mamluk Martial Prowess (Mercenaries p.12, not simulated).

| Cause | Was | Now |
|---|---|---|
| `Loadout.handsOf` gave the STRONG allowance to every non-CUMBERSOME 2-Handed Melee Weapon | 185 legal-looking pairs accepted (Brazen Bull Great Hammer + Great Sword, Praetor Hellblade + Malebranche, Alba Lieutenant, ...) | one weapon only, like Reiver Legacy |
| Builder hand check used the model without its variant grants | Alba Lieutenant (STRONG from Highland Strength) refused 2-Handed + 1-Handed; Sloth's HEAVY-is-CUMBERSOME ignored | `options` validates with the grants |
| Takwin Human Hands + Additional Arm not implemented | the extra 1-Handed Melee and Ranged Weapon refused; attacks not simulated | capacity +1 one-handed weapon of each kind; Fight: 1 attack per Melee Weapon (CLEAVE ignored), Off-Hand on the last; Shoot: a second Ranged Weapon right after the first, 1 attack each (AUTOMATIC ignored) |

Fixed and variant-granted kit was already counted by `validate` (models are built from `bareKey`, which keeps `fixed`, and `Variants.granted`).

## Problem 2: kit offered to models that cannot have it

The Builder built its own lists: New Antioch's whole `ARMOURY:NA`; for the Court and the Sultanate the base kit, anything two entries carry, a hard-coded
add-on list (Musical Instrument, Crown of Hellfire, Combat Helmet, Gas Mask), `ARMOURY:`/`OPTION:`/`VARIANT-ITEM:`; and its own copy of the REQ rules.
It skipped the Sultanate entry rules, NOT-ARTIFICIAL, NEEDS, the variant kitOnly / kitBan / heavyOnly / noTags / NO-ARMOUR, fixed armour and the grants.
`validate` itself had gaps that had to close first:

| Fix | Was | Now |
|---|---|---|
| Faction lists for New Antioch and the Court (Rulebook p.43) | a Yeoman could take a Hellblade or a Jezzail, a Lieutenant Annihilator | `Rosters.listed`: Armoury, `OPTION:`, `VARIANT-ITEM:`, Goetic Powers, Envious Eyes, the entry's own kit, the grants |
| Scripture Guardian abilities (Mercenaries p.11) | Auxilia Sorcerer, Royal Lion and the like accepted | refused |
| Sultanate grants per entry | Sappers Corps accepted on any model of an Iron Wall warband | only the entries the variant grants it to |
| Takwin Homunculus and Special Battlekit (Rulebook p.73, Sultanate p.25) | a Rocket-Propelled Grenade accepted without the Seal of Solomon | needs the Seal (it is Equipment) |
| INNATE kit of other entries (all factions) | a Sorcerer's Burning Inferno (INNATE, Court p.12) accepted on any model; a Scripture Guardian could take INNATE variant kit (Cloak of the Morningstar) | INNATE kit counts as listed only for its own entry or where a list sells it (`VARIANT-ITEM:`, `OPTION:`, `ARMOURY:`, `WHO:`) |
| Data: `teeth-and-claws`, `trample` | attacks made without a Weapon (Lion of Jabir p.15, Brazen Bull p.16) were not INNATE: a Lion or Bull added with "+ Add" had no attack, and Envious Eyes could borrow them | INNATE (price 0, no price change), like Iron Fists and Pummelling Blows |
| Data: `trench-mole` | only `REQ:yeoman`; the Builder hard-coded a Yeoman checkbox | `OPTION:NA` too; the checkbox is gone |
| Data: `halberd-gun-ranged` | its Melee profile was a separate weapon (listed as "Halberd-Gun (melee)"; a bought Halberd-Gun had no Melee profile) | `DUAL:halberd-gun-melee` (Rulebook p.33 dual-purpose) |

Probe (every faction, variant and model, bare model in its warband): before, 499 items were offered enabled and 3,004 greyed that the engine refuses;
after, `options` matches `validate` item for item (`BuilderOptionsTest`). Examples: Lion of Jabir 36 enabled items before, 4 after (Royal Lion x2,
Armour, Wind Amulet: p.15); Brazen Bull no non-HEAVY Weapons (p.16); Takwin Homunculus only Formulas and Secrets until Human Hands / Seal of Solomon
(p.25); Éire no HEAVY Weapons or Reinforced/Machine Armour off the MHI (NA p.17); Yeoman no Machine Armour, Knighthood, Ducal Winged Armour (until a
Title or Knighthood). Newly offered: Trench Mole for Yeomen (engine option), Grenade Launcher and Martyrdom Pills for the Prussian Feldkaplan (p.23),
Alba Lieutenant 2-Handed + 1-Handed, Alchemical and Corrosive Ammunition as Envious Eyes borrowings (the old list left ammunition out; `validate` already
accepted it). A variant purchase that is INNATE once bought (Cloak of the Morningstar, Craven Vassalage, the Saint's Iron Maiden Flail) stays offered.

Kept in the Builder (editor behaviour, not rules): the armour swap when a suit is unticked (the standard one comes back), the ×2 second-copy toggle
(offered when `options` allows `dup:x`), Fireteam letters, and `variantKitOk` for presets and for repairing a warband when its variant changes.

Not checked on a device; see 03-backlog.md.

## Printed abilities listed as kit (2026-12-11, conversation 5)
`options` answered `has` for every candidate the model already had, which included the entry's own printed abilities and Keyword rules (FEAR, TOUGH,
NEGATE FEAR, Aim, Set Mine, Mehterân, the Hunter's spells...). The Builder files a rule without an `ABILITY` tag under 🎒 Equipment and one with it
under "Upgrades you can buy", so they showed there as ticked checkboxes that did nothing (a Praetor had "FEAR" and "TOUGH" under Equipment).
Now `options` leaves out the entry's printed abilities (unless a token added them); the editor shows them under "Printed on the profile"
(`ModelInfo.profile`) and the Keywords line. Test: `BuilderOptionsTest` "a model's printed abilities are never offered as kit".

## Entry restrictions and variant kit (2026-12-12)
An entry's Battlekit sentence now holds for kit from every source (`kitBan` no longer skips `VARIANT-ITEM:` kit; the Saint's rule in `Loadout`), so `options` stops offering a Pride Sorcerer the Lightbringer Rifle and the like. Details in `docs/fixed-bugs.md`; test `EntryRestrictionTest`.

## Known behaviour (2026-12-13, RULES-2)
- A Yeoman sees two Bolt-Action Rifles in the Builder: its own entry rifle (`bolt-action-rifle-yeoman`, 5 ducats) and the New Antioch Armoury one (10). The book allows both, so this is not a bug.
- The unused 5-ducat `fear` rule was removed from `rules.json` (no model, faction or variant used it); FEAR printed on a model is `fear-innate`.
- RULES-4 (decided 2026-12-13): the Rocket-Propelled Grenade is "a piece of Equipment that can be used once ... as a Ranged Weapon" (Rulebook p.73), so no "cannot have Ranged Weapons" rule refuses it (`Rosters.isRangedWeaponForKit`): a Court Sorcerer may carry one (Court Limit 1), and a Takwin Homunculus carries it with the Seal of Solomon. The Heretic, Procession and Grail armouries do not sell it.
