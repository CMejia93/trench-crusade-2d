# "Not simulated" flags in `faction-rules.json` (V1.1)

A core rule carries `"sim": false` when the builder prices or validates it but the simulator does not apply it (the app shows a "not simulated" pill). Several flags were left over from before the rules were implemented. Each flag was checked against the engine and its test; the test class that covers the rule is named.

## Cleared (the rule is applied)
| Variant | Rule | Where it is applied / tested |
|---|---|---|
| Pride | Prideful, Proud Standard | `PrideTest` |
| Greed | Greedy | `GreedTest` |
| Lust | Vetiti Voluptas, Mutual Satisfaction, Lustful | `LustTest`, `AltarTest` |
| Envy | Petty Noble, Envious | `EnvyTest` |
| Gluttony | Conspicuous Consumption, Overindulgence, Gluttonous, Leeching Presence | `GluttonyTest` |
| Defenders of the Iron Wall | Marksmanship of the Iron Wall, Siege Jezzail Teams | `sim/SultanateTest` |
| Éire | Berserker, Loose Formation | `GameFactions.kt` (no Blood Markers on a Berserker), `Variants.kt` (the SKIRMISHER swap) |
| Prussia | Tank-Splitter Sword (Melt Armour) | `Injury.rollDetailed(melt)` |
| Abyssinia | Vanguard Forces (Flanking) | `Deployment.kt` |
| Procession, Naval Raiders | Knightly Code, Wrath of God, Chosen Sons, Leviathan Bell | `GameFactions.kt`, `GameAttacks.kt`, `GameMovement.kt`; their info labels cleared by DOCS-3 |
| Rule and model texts (DOCS-16) | Sworn Brethren, Automaton Destrier, Knightly Code, Puppet Master, Fade, Abyssal Armour, Broken on the Wheel, the Witchburner's four rules, the Ammo Monk's two, Unholy Hymns, Frightening Speed | the "not simulated" words inside these `rule-info` and `model-info` texts were stale; `NotSimulatedLabelsTest` now reads both files. Still true: Battlefield Vivisection, Curse on Creation (campaign), Goetic Magick in a Heretic Legions warband |

## Flag moved to the rule that is really unsimulated
- Pride: the flag now sits on "Armoury (Superior Arms)" (Petals of Blood Roses, Glorious Advance BLAST redirection).
- Envy: "Envious Eyes" (builder limits the borrowed kit to the New Antioch and Sultanate armouries).
- Gluttony: "Recruitment" (the Desecrated Saint's Seek Exploration Skill is a campaign step).

## Still flagged
Greed: Mammonite Trade Network, The Prince of Greed (campaign). Éire: Followers of Saint Patrick. Alba: Rampant Charge. Fida'i: Art of Assassination (Secret Paths only), Killing Squad. House of Wisdom: Secrets (Cartography & Geometry, Secrets of Takwin, Chemistry & Alchemy), Weapon Collections. The texts of the three partial ones now say what is and is not simulated.

`WarbandRulesTest` now also fails if a variant lists nothing under `notSimulated` but still has a flagged rule.

## Item labels (DOCS-7, 2026-12-16)
| Item | State | Note |
|---|---|---|
| `masterwork-jezzail` | applied | Enhanced Bullets, +1 DICE and +1 on a Critical (`GameAttacks.kt`) |
| `knighthood` | campaign | labelled in its info panel |
| `battlefield-title` | campaign | labelled in its info panel |
| `field-hospital` | campaign | labelled in its info panel |
| `resurrection-engine` | campaign | labelled in its info panel |
| `salvage-golem` | campaign | labelled in its info panel |
| `esaus-bargain` | campaign | labelled in its info panel |
| `hallowed-anchorite` | campaign | labelled in its info panel |
| `sniper-scope` | not simulated | labelled in its info panel |
| `great-banner-of-new-antioch` | not simulated | labelled in its info panel |
| `smokescreen` | applied | Swathed in Smoke, a quarter chosen after deployment (`GameSmoke.kt`, RULES-22) |
| `bestial-skin-cloak` | not simulated | labelled in its info panel |
| `cruel-helmet` | not simulated | labelled in its info panel |
| `lordship-of-this-world` | not simulated | labelled in its info panel |
| `piece-of-silver` | not simulated | labelled in its info panel |
| `regimental-kasik` | not simulated | labelled in its info panel |
| `trench-companion` | not simulated | labelled in its info panel |
| `petals-of-blood-roses` | not simulated | labelled in its info panel |
| `ducal-winged-armour` | partly | armour, movement and FLYING applied; Steadfast labelled not simulated |
