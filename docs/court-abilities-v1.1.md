# Court: abilities stored as Battlekit, and Battlekit Keywords left out (commit114, 2026-12-10)

## The question
The data seemed to list Court abilities (Fear, Insectile Stingers) as equipment. The check was whether the V1.1 Court compendium itself prints abilities in an Armoury list.

## What the book does
No. Every Armoury list in the compendium holds Battlekit only: the Court list (p.7) and the seven variant lists (Pride p.18, Greed p.22, Lust p.26, Envy p.30, Gluttony p.34, Wrath p.37, Sloth p.41). The abilities are printed in each model's own entry:
- **Corpse Candles** (Hell Knight, p.12): a Hell Knight can have the FEAR Keyword for 5 ducats.
- **Auxilia Sorcerer** (Sorcerer, p.11): a Sorcerer can have the LEADER Keyword for 5 ducats.
- **Insectile Stingers** (Pit Locust, p.14): a Melee Attack with CLEAVE 2 and SHRAPNEL "even though it does not have a Melee Weapon". In the Iron Curule of Wrath, FIRE replaces SHRAPNEL (p.36).
- **Hellfire Spit** (Wrath Pit Locust, p.36): an ACTION ability for 10 ducats each.

Two pieces of Battlekit in the lists carry a Keyword in their profile: the **Unholy Relic** (Court Equipment, p.7; profile in the rulebook p.41: Equipment, FEAR) and the **Shroud of Balak** (Sloth Equipment, p.42: TOUGH).

The fault was in our data, which stored the first three abilities as Battlekit.

## Fixes

| # | Rule | Was | Now |
|---|---|---|---|
| A1 | Corpse Candles (p.12) | `fear-upgrade`, tagged Equipment and Court Armoury, named "FEAR". Its 5 ducats counted toward a Greed Hell Knight's 50-ducat Battlekit minimum (p.20), and Uncaring Gluttony (p.33, Equipment only) could chew it. | An ability the Hell Knight buys (`POWER`, `ABILITY`, `OPTION:COURT`), named "Corpse Candles (FEAR)". Same price, same FEAR. Not Battlekit, so the Greed minimum and Uncaring Gluttony leave it alone. |
| A2 | Auxilia Sorcerer (p.11) | `auxilia-sorcerer`, tagged Equipment and Court Armoury: counted toward the Greed minimum, and could be chewed (the chew did nothing, as the Sorcerer kept LEADER). | An ability the Sorcerer buys, like A1. |
| A3 | Insectile Stingers (pp.14, 36) | A weapon, `poison-stingers` "Poison Stingers" (the 1.0.2 name), swapped for a `fire-stingers` weapon in Wrath. A Lying Knife's Mercurial Blade (p.31) could borrow Shrapnel, or Fire in Wrath, from it. | The Pit Locust has no Weapon. `insectile-stingers` is an ability on its entry; in Wrath `insectile-stingers-fire` replaces it (`DROP:`). Each ability names its attack profile with `ATTACK:<id>` (`insectile-stingers-attack`, `insectile-stingers-fire-attack`, tagged `ABILITY-ATTACK`), and `GameData.weaponsOf` adds that profile, so the simulator attacks exactly as before. Mercurial Blade picks only real Melee Weapons (`GameState.borrowableWeapons`). |
| A3b | Usurper's Saw-Wire, De-Coronate (p.31) | The De-Coronate attack was in the list Mercurial Blade picks from. It has no Keywords, so nothing could actually be borrowed: a latent fault, not a live one. | Left out of that list: it is an attack made with Equipment, not a Melee Weapon. |
| B1 | Unholy Relic (rulebook p.41) | No FEAR. The builder warned that it "has no effect in the simulator". | FEAR Keyword and FEAR effect: -1 DICE to Melee Attacks against the bearer. The warning is gone. Uncaring Gluttony can still chew it, as it is Equipment. |
| B2 | Shroud of Balak (p.42) | The TOUGH Keyword was shown, but the simulator's TOUGH check reads effects only, so it never triggered. (`court-audit-v1.1.md` listed it as applied.) | TOUGH effect added: the first Out of Action becomes Down. |
| G1 | Greed Yoke Fiends (p.20) | Battlekit minimum 50 ducats. | 35, as printed (checked on the page image). Praetor, Sorcerer and Hell Knight stay at 50. |

Already correct, unchanged: Hellfire Spit (an ability, no power slot), Locust Gait, Lesser Mark of Cain and Apollyon's Ember (p.38), Jawed Bascinet and Lanx Ciborum Exquisitorum (p.35), Laurels of the Supreme, Glorious Light and Cloak of the Morningstar (p.19), Crown of Hellfire (p.8) and Restraining Muzzle (p.9). Craven Vassalage (p.31) works in the simulator. The book makes it a Campaign Glory Item of Type Special, while the builder lists it with the abilities. That is a label only, left as it is.

## Compatibility
- Saved rosters keep working: the ids `fear-upgrade` and `auxilia-sorcerer` are unchanged. Model keys from earlier versions that name the old stinger weapons are read as today's: `poison-stingers` and `~poison-stingers` are dropped, `fire-stingers` becomes `insectile-stingers-fire` (`GameData.LEGACY`).
- The Builder lists `OPTION:<faction>` rules among a model's ability upgrades (`Builder.kt`, pool). The Trench Companion export names them `up_<name>`, not `up_goetic_<name>`.
- `tools/court-sins.py` writes the new Wrath stingers and the Shroud's TOUGH effect, so a rerun does not bring the old modelling back.

## Tests
`CourtAbilityKitTest` (11 tests, each citing its page). `CourtSinTest`, `CourtTest` and `WarbandRulesTest` were updated for the new ids.

## Not simulated
Nothing new. All seven items above are applied by the simulator.

## Outside this finding (not changed)
- Sultanate: "FEAR (Royal Lion)" (`royal-lion-fear`) is an ability stored as Sultanate Armoury Equipment, the same pattern. Not checked against the Sultanate book.
- Pit Locust: the book gives it LIMITED POTENTIAL (p.14), which the data leaves out. No engine rule reads that Keyword.
