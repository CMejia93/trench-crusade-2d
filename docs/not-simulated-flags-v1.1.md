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

## Flag moved to the rule that is really unsimulated
- Pride: the flag now sits on "Armoury (Superior Arms)" (Petals of Blood Roses, Glorious Advance BLAST redirection).
- Envy: "Envious Eyes" (builder limits the borrowed kit to the New Antioch and Sultanate armouries).
- Gluttony: "Recruitment" (the Desecrated Saint's Seek Exploration Skill is a campaign step).

## Still flagged
Greed: Mammonite Trade Network, The Prince of Greed (campaign). Éire: Followers of Saint Patrick. Alba: Rampant Charge. Fida'i: Art of Assassination (Secret Paths only), Killing Squad. House of Wisdom: Secrets (Cartography & Geometry, Secrets of Takwin, Chemistry & Alchemy), Weapon Collections. Iron Wall: Grand Cannons (gun battery only). The texts of the three partial ones now say what is and is not simulated.

`WarbandRulesTest` now also fails if a variant lists nothing under `notSimulated` but still has a flagged rule.
