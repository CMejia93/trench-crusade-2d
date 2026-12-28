# Rules audit: general rules and mechanics against the Digital Rulebook V1.1

**Source of truth:** `Trench-Crusade-Digital-Rulebook_V1.1.pdf` (pages 6-44) and, for Sin Markers, the Court of the Seven-Headed Serpent Compendium (p.6). Everything from the 1.0.2 books and the community changelog is set aside: where this document and an older note disagree, this document wins. Page numbers are PDF pages. Rules are paraphrased, not quoted.

Scope: bless/sin/blood markers, initiative and turn flow, movement and terrain, ranged and melee combat, injuries, morale. Faction content (warband lists, special rules, Battlekit that only a faction has) is **not** validated yet: that is the compendium pass.

## Matches (checked, no change)
| Rule | Page | Engine |
|---|---|---|
| Blood and Blessing Markers cap at 6; extra ones are ignored | 14 | setters cap at 6 |
| Blessing spent: +1 DICE on a roll, or -1 INJURY DICE against an Injury Roll | 14 | yes |
| Blood spent by the opponent: -1 DICE on a roll, +1 INJURY DICE | 14 | yes |
| Bloodbath Roll: 6 Blood Markers (3 if the target is Down), never below 2 | 22 | `bloodbathCost` |
| Down: ends the activation, -1 DICE, +1 INJURY DICE in melee, stands up at half Movement | 23 | yes |
| Initiative: fewest models standing, roll-off on a tie | 16 | yes |
| Morale: half the warband (rounded up) Down or Out; Shaken; second failure loses; LEADER +1 DICE | 23, 26 | yes |
| Charge Bonus D6 added to Movement, cap 12"; Diving Charge Risky roll | 18, 22 | yes |
| Injury Modifier cap of -3 in total | 10 | `ARMOUR_CAP` |
| Falling: Injury Roll with +1 INJURY DICE per 3" | 20 | yes |
| Sin Markers: cap 6 per model, tracked per model, spent from any friendly DEMONIC model | Court 6 | yes |
| Mortal Suffering is a choice ("can instead") | Court 6 | `BloodChooser.mortalSuffering` |
| Stream = Difficult only, river = Dangerous only | 30 | fixed in commit 90 (see below) |
| Dash is a Risky roll before moving; Charge target within 12" and visible | 17-18 | yes |

## Fixed in commit 90
| # | Rule | Page | Was | Now |
|---|---|---|---|---|
| D4 | A DEADLY Injury Roll converted to a Bloodbath Roll uses 4D6 | 22 | 3D6 | `Injury.base` = 4 |
| D5 | A stream is Difficult only; a river is Dangerous only. (Swamp is listed under both, so it keeps both for now.) | 19, 29, 30 | rivers and streams were both | rivers cost 1" per cell and still need the Risky roll; streams cost double |
| D3 | Trench walls up to 3" high are Open terrain; other sheer surfaces over 1" are climbed | 19 | a 3" trench bank was a Risky climb and a Fall | no climb, no Fall, going down costs nothing extra; going up costs its height since MOVE-23 (Christian, 2026-12-26) |
| D6 | Shooting from a position at least 3" above the target: +1 DICE | 21 | missing | added (ranged only, ground height) |
| D7 | Defended Obstacle: -1 DICE in melee against a target in cover from the attacker (the COVER keyword gives it too) | 21, 25 | melee had no cover | same cover test as ranged; IGNORE COVER lifts the ranged penalty only |
| D8 | Shooting into melee: on a D6 of 1-3 the shooter picks one of its own models within 1" of the enemy, in sight and in range; if none qualifies the attack fails | 20 | random friend, no sight or range check | the shooter chooses (a prompt for a human, the cheapest model for the AI); no valid model = the attack fails |
| D9 | A free strike is triggered by any movement that takes a model out of an enemy's 1", forced moves included | 18 | only Retreat | also Tormentor Chain drag and Disposable Rocket blow-back |
| D1 | The Initiative holder chooses who makes the first Activation | 16 | always the holder | prompt for a human (go first / let them go first); the AI keeps going first |
| - | Sounding the Retreat: after a failed Morale Check a warband may flee at once instead of becoming Shaken | 23 | missing | prompt for a human; the AI never does |
| - | Interposing Enemy Models: a charge may not pass within 1" of another enemy; that enemy must be charged instead, even unseen | 18 | the route simply went round | the nearest enemy can be charged round the others; any other target needs a shortest route that stays clear, otherwise the enemy in the way is the target (also when not visible) |

Rulings made with the player: trench walls up to 3" are Open (D3); swamps stay both Dangerous and Difficult (D5); the nearest enemy may be charged by routing round others, any other target must use the shortest route (charge routing); the retreat is a human-only button.

## Open
- **Charge range:** the rulebook says the target is within 12". The engine uses straight-line distance for the target and 12" of route for the movement. Left as is.
- **Swamp:** listed under Difficult (p.19) and Dangerous (p.29). Both kept.
- **Perversion of God's Laws (Court 6):** the opponent chooses whether to remove a Sin Marker instead of placing a Blood Marker; the engine decides automatically. Compendium pass.
- **Map generation spec** (`trench_crusade_1_1_tournament_map_generation_spec.md`) is not part of the PDF package and has not been checked against it.

## Quickstart guide (commit 91)
The official Quickstart Rules (4 pages) are in the app as a paraphrased guide: menu button "Quickstart rules", and a "?" button in the match sidebar. The Success and Injury tables are generated from `SuccessRoll.classify` and `Injury.classify`, and `QuickstartTest` pins them to the printed tables, so the guide cannot drift from the engine.

Checked against the rulebook while writing it: everything in the booklet agrees with the Digital Rulebook except one typo. The booklet's Blood Markers paragraph says a marker spent on an Injury Roll adds "-1 INJURY DICE"; the rulebook (p.14) and the booklet's own modifier list say +1 INJURY DICE, which is what the engine does and what the guide says.

## Not yet covered
Campaign rules. The compendia have their own audit docs; the scenarios were compared by RULES-24 (last section).

## SKIRMISHER (Keywords Glossary), added after commit110
The rule: a model with the Keyword that is selected as the target of a charge can evade before the charge move, if it is not within 1" of an enemy. It rolls a D3, moves that many inches and finishes more than 1" from all enemies. If that leaves a model interposed, the charger must charge that model instead.

Readings used by the engine:
- "Move that many inches" is a move of up to that length.
- A Down model cannot evade (Down Results: it cannot be moved for any reason).
- The evade happens before the Charge Bonus is rolled. A Diving Charge that can no longer land on its target becomes an ordinary charge.
- The evade route never climbs, falls or enters Dangerous or mined ground.
- A model forced into the way that also has SKIRMISHER may evade too, once per model per charge.

Choices: the engine decides for AI and human alike (evade a stronger fighter when it lowers the charger's chance by 15 points or more; stay on a scoring objective). `BloodChooser.evade` / `evadeTo` are the hooks for a human prompt, which the app does not have yet. Only a few destinations are compared (the farthest, and the farthest beside a friend). The AI and the charge odds shown use the same numbers (`GameState.evadeOdds`). Tests: `SkirmisherTest`.

## The books against the game's rule list (RULES-24, 2026-12-24)
Every name in the 11 books that could be a rule was compared once with the game's data and engine. "Matched" is a name (or its id) in the data or the code. The names left over were then sorted by hand, with the page read where the name could be a rule: nearly all are headings, lore, credits, campaign rules, or a rule the game has under another name. In the Rulebook the pages read for this are 10-44, 65-66 and those of scenarios I, IX and XII; its campaign pages and the other scenarios were set aside.

| Book | Names | Matched by name | Left over | Rules the game does not know |
|---|---|---|---|---|
| Digital Rulebook | 972 | 373 | 599 | six, all in the game since 2026-12-25 (RULES-30 to 33, RULES-35, BUILDER-31) |
| Court of the Seven-Headed Serpent | 304 | 267 | 37 | none |
| New Antioch | 154 | 133 | 21 | none |
| Free State of Prussia | 134 | 80 | 54 | none |
| Sultanate of the Iron Wall | 198 | 176 | 22 | none |
| Trench Pilgrims | 150 | 136 | 14 | none |
| Procession of the Sacred Affliction | 171 | 109 | 62 | none |
| Heretic Legions | 139 | 124 | 15 | none |
| Heretic Naval Raiders | 152 | 93 | 59 | none |
| Cult of the Black Grail | 126 | 109 | 17 | none |
| Mercenaries | 63 | 55 | 8 | none |

- **Known but not played:** Battlekit and abilities the app labels "not simulated" although they matter in a match are one finding, RULES-34: played since 2026-12-25.
- **Set aside:** lore, campaign rules (pp.45-75, with the Campaign Glory Items a warband can only find in a campaign, p.65), the nine scenarios the app leaves out (II-VIII, X, XI), and 02 "Known gaps".
- **General rules** (pp.10-33, 42-43, 77-98) are listed by name and page in `tools/general-rules.json`: 160 names. 13 of them had no test; TEST-23 added them.
- **Limits of this check:** it finds a rule the game does not have at all. It does not find a rule applied partly wrong.

## General rules added on 2026-12-25 (RULES-30 to 33, RULES-35)
| Rule | Page | Engine |
|---|---|---|
| No markers for -DICE against a Success Roll an enemy's ability forces | 15 | `testDice(forced)`: forced climbs, and Dangerous Terrain on a forced move. Blessing Markers stay allowed; a model moved by a friend is not forced by an enemy |
| A model that starts within 1" of enemies may Move or Dash if it stays within 1" of all of them | 17 | `engagedSearch`: all the way, and never within 1" of another enemy; Down enemies count |
| Taken Down within 1" of a ledge: a Success Roll, or it Falls from the nearest and is then Down | 23, 20 | `ledgeCheck`: with no Down penalty; a ledge is a drop of 3" or more; not for FLYING or levitating models, nor for one already Down |
| A model that dies of that Fall was taken Out of Action by the attacker | 78 | `creditKill`; Sharpshooter does not count |
| XII: 3 Victory Points per ☼ of a model Out of Action, on top of 1 per 10 ducats rounded up | 98 | `takenVp`, at the warband's own prices |
| Tasks at the same moment go in the order the Initiative holder chooses | 16, 23, 77 | the holder's own first (`taskOrder`), after the Initiative |

**Tasks that can meet, and whether their order matters (RULES-35):** two Elemental Obstacles at the start of the first Turn: yes, the second cannot use the piece the first took, so the holder is asked. Petty Noble, Favour of the Lord, Conspicuous Consumption: no, each touches its own side only. Trench Raider and the objectives at the end of a Turn: no. Morale Checks: the holder's first, as before.

## Readings of the ☼ items (RULES-34, 2026-12-25)
Where the page is silent or leaves it to the table, the app does this. Christian can change any of them.
- **Lordship of This World (p.72).** The page moves the piece 6"; the app lets it stop short, does not turn it, and does not let it end on another piece or on an objective. Objectives, a piece with an objective or another piece on it, fixed pieces, and the trenches and parapets of a deployment zone stay where they are.
- **Trench Companion (p.74).** It fights on when its owner is Out of Action. The Mercy Companion drags a Down friend on a Move, not on a Dash.

The Campaign Glory Items of RULES-37 (2026-12-26), sold by a campaign's Quartermaster only:
- **Tables (pp.65-66).** The Procession uses the Pilgrims' table and the Naval Raiders the Heretics'. A campaign weapon cannot be borrowed by another armoury's rules. The Trenchant Galero is Equipment, as its table says, not HEADGEAR. The Rocket-Propelled Grenade counts as Equipment (RULES-4), so a model with Beelzebub's Embrace may have it.
- **Armoured Sanctum (pp.67-68).** It serves a PILGRIM of either side. Its Blood and Blessing Markers are always taken. Going Down by choice places no Blood Marker; the AI never does it.
- **Horn of Joshua (p.70).** It needs no Line of Sight. Objectives, pieces a scenario fixes, and Battlekit set up on the table (a Sanctum, an Altar of Torment, an Anqa Guard) cannot be chosen.
- **Writ of Absolution (p.75).** Any model with a Martyrdom Device within 8" can be chosen, and any Writ gives the +1 DICE. A fallen Prisoner leaves its Marker only while its side still has a living bearer. A Prisoner whose Marker detonates is lost to the warband.
- **The Mark of Cain (p.73).** The page says "a model": a friend's ACTION and the bearer's own count. Markers that Retribution places do not set off another Mark.
- **Demonic Aura Grenade (p.69).** It has no IGNORE LONG RANGE, unlike the other Grenades: the page lists none. Only terrain is ignored for the 3".
- **Armour of the Fly (p.67).** Sucked Dry uses no weapon's rules, and it ends the Fight ACTION: a second weapon must strike first.
- **Beelzebub's Embrace (p.68).** The four hits must be on the same model in one Melee Attack with CLEAVE 4; a hit that another model takes breaks the count.
- **Blessings of Beelzebub (p.68).** The Tapeworm Throng's extra -1 DICE does not count against an attack that ignores Long Range or a model with NEGATE FEAR, as the Strain's own.
- **Cup of Filth (p.69).** Only friendly models drink; the bearer may, if it is ELITE.
- **Locust Spitter (p.71).** The swarm never turns on the shooter, which is neither friend nor foe of itself. Bodyguards may take each hit, since every model has its own Injury Roll.

## Readings of the scenarios (SCENARIOS-22, 2026-12-25)
Where the book is silent or at odds with itself, the app does this.
- **II, how many objectives (p.80).** The text says the first three terrain pieces cover them, the map shows four. Four (Christian, 2026-12-25).
- **Table sizes.** V: 48" with 6" zones: "The deployment zone are always 6 inches deep" (Christian, 2026-12-26). The map (p.84) prints no zone depth; it prints 6" between each embankment and the zone, which on a 48" table would leave 12" zones, so that distance is 12" here. The 12" x 20" embankments, the 8" between them and the 4" x 8" wagons are as printed. VI and VIII print none: 40" with 6" zones, from the 28" between them. Built with their scenarios. X is the one exception to the 6" zones: "X keep the book's depths" (Christian, 2026-12-27), so the attacker's is 10" deep and the defender's 18", with 20" between them (p.94).
- **Battlefield archetype by roll-off.** The player picks the table.
- **II, Kill their Leaders and the VP for Marks (p.80).** They count whatever took the Mark Out of Action.
- **II, Linebreaker (p.80).** An Infiltrator set up in its own zone deployed normally, so it can score it.
- **II and XI, Infiltrators near objectives (p.80, p.97).** The distance binds the special deployment only. A Hallucinogen Disguise ignores it: its own text sets the other INFILTRATOR restrictions aside.
- **XI, handholds (p.97).** Crossing the side costs the movement of its height, like a ladder, with no Risky roll. It is still a ledge for a model thrown or knocked over it.
- **XI, control by height (p.97).** Models at equal height go by numbers.
- **XI, King of the Hill (p.97).** A model that crosses a piece has been on it.
- **XI, how tall an objective is (p.97).** Its highest point, walls and decks included.
- **XI, Back to the Mud (p.97).** When nothing else names who made the model Fall, it is the side whose Activation it is.
- **III and VII, the size of a marker (p.81, p.89).** None is printed: a round token of 25mm. In play distances go to its edge, at set-up to its middle.
- **III and VII, when reinforcements come (p.81, p.90).** After the Initiative and the start-of-Turn tasks. Those with no room this Turn wait for the next one. A side whose every model is Out of Action, reinforcements included, loses at once; both sides without a model on the table is a draw.
- **VII, Morale (p.90).** Reinforcements still to come count as standing. III has no Morale Checks.
- **III and VII, the limit (p.81, p.90).** Gun batteries do not count towards it. A player over it is asked how many places to keep for models that deploy after the others (Infiltrators, Flanking).
- **III, claiming (p.81).** A Down model may claim, as it may take other ACTIONS, and one with an enemy within 1" too.
- **VII, attacking a cache (p.89).** Cover protects it from a Ranged Attack, as a small target; nothing does in melee. AUTOMATIC and CLEAVE go on at the same cache until it is destroyed. A weapon that needs no Success Roll (Flame Cannon) destroys it. "A player" is either side, so the defender may destroy one too, without the attacker's deeds.
- **VII, caches with no room (p.89).** The app offers only places that leave room for the rest while there are any; if none is left, no more are set up.
- **Death From Above (p.78, p.80, p.93, p.97).** It does not score when the Fall, not the Melee Attack, took the enemy Out of Action.
- **IV, the halved Force (p.82, p.15).** In a one-off game "the ducats they can spend" is the defender's own warband, gun batteries included (they stay). Both halves round up. A Trench Companion comes with its owner. The models left out are no casualties.
- **IV, the sides of the table (p.82).** The attacker has the left zone, whichever player it is.
- **IV, a Trench section (p.82-83).** A model counts where its base's middle cell is inside it; a model that is Down counts, as on an objective.
- **IV, Mine Markers (p.82-83).** A round token of 25mm, distances to its edge, height included. Models of both sides have them revealed. The Mine Placement Area is the 12" before the zone, its parapet included. A dud is always taken off the table.
- **IV, NEGATE MINED and Defuse Mine (p.26, p.83).** A model with NEGATE MINED has the marker revealed; a live one stays, known to both sides. Defuse Mine is offered once a marker is revealed live, not before.
- **IV, the attacker's special deployment (p.83).** The 12" bind Infiltrators and the models that come on later alike.
- **IV, the last Turn (p.83).** The attacker rolls after the Victory Points of Turn 5.
- **IV, Into the Trenches! (p.83).** The text sets no limit between the charge and the kill, so a later Activation counts. Headshot is in the same Activation.
- **IV, Survive to Tell the Tale (p.83).** The second Injury Roll scores it if the model is not Out of Action.
- **VI, Undying and going Out of Action (p.87).** The text says both that the Dragon treats Out of Action as Down and that going Out of Action gives it an Undying Marker. An Injury Roll that is not a Bloodbath leaves it Down; a Bloodbath gives it the marker. No other split gives both sentences a meaning. What is not an attack never gives it a marker.
- **VI, how rarely the Dragon gets an Undying Marker (p.87).** Only a Bloodbath Roll brings one, at -3 and one INJURY DIE less: 17.5% from the ground, 37.5% from its back. Five attacks in one Turn bring a fresh Dragon a marker 1% to 8% of the time. Between AIs about 2 games in 100 see one, and it was never slain (SIM-65, done).
- **VI, the Dragon's base and back (p.86-87).** The base is 120mm, the smallest the book allows. Its back is 3" above the base; the book gives no height.
- **VI, on and round the Dragon (p.87).** For a model that passes or climbs it the Dragon is terrain. To end within 1" of it on the ground still takes a Charge.
- **VI, how the Dragon moves (p.86-87).** It neither climbs nor enters Dangerous ground, and no forced move shifts it.
- **VI, the prey (p.86).** A model on its back can be the nearest. The Dragon then stays where it is and attacks the nearest model it can.
- **VI, who answers for the Dragon (p.86).** The player who rolled chooses between equals; in an attack the opponent of the other model answers for it.
- **VI, rolling for the Dragon (p.86).** A player with nobody left to Activate rolls after each Activation of the other side, until the Dragon has been Activated.
- **VI, the last Turn (p.88).** The attacker rolls, says the book, but there is none here: the holder of the Initiative does.
- **VI, the Dragon goes Out of Action (p.87-88).** The models on its back come down unhurt.
- **VI, Off My Back (p.88).** Models of either side on the Dragon count.
- **V, the wagon doors (p.84).** Each wagon has one door on each long side; the D3 crates of a wagon stand beside the first one unlocked and can be taken through any unlocked door of that wagon.
- **V, the names of the ACTIONS (p.84).** The text of Destroy Crate and Draw Supplies says "Carry Crate ACTION"; each is read as its own.
- **V, how many crates (p.84).** One for each model.
- **V, where a dropped crate lies (p.84).** Within 1" and touching no other model; of those places the app takes the one farthest from the enemies.
- **V, handing a crate over (p.84).** The player chooses it. Only a friend that is standing and carries none can take it.
- **V, escaping (p.84).** "In contact with any edge" allows 1/2". The edges of both zones count, their top and bottom ends included.
- **V, models that escaped (p.84-85).** They count for Morale, not as on the battlefield: a side whose last model escapes has none left and loses at once.
- **V, the Gun Battery (p.84).** Either side may fire it, with no limit for a Turn. It has no body of its own.
- **V, King of the Hill (p.85).** The roof of the wagon and the ground under the bridge do not count.
- **V, Meat-Grinder (p.85).** The shot itself takes the enemy Out of Action, not a Fall after it.
- **VIII, in contact with a pit (p.91).** Judged when the ACTION is taken, so a Move away from a pit gives the BLOOD MARKER and a Move up to it does not. No marker if that ACTION took the last sample. The rest of a Move, a second shot or a second strike of the same ACTION is no new one.
- **VIII, forced into a pit (p.91).** The base reaches inside it, not just beside it. Sadistic Wretch goes to the side that forced the move.
- **VIII, the samples (p.91).** Carrying them stops no other ACTION. A model that goes Out of Action leaves them where it was; one that is Down keeps them. Picking up, stealing and securing take all there are.
- **VIII, the long edge (p.91).** The outer edge of either zone; as in V, "in contact" allows 1/2".
- **VIII, For Science and Vial Thief (p.92).** For Science counts what one model secured over the whole game. A model stays a thief until it carries no samples.
- **X, NEGATE GAS (p.94, p.26).** It spares a model the BLOOD MARKER of a gas mine and those of a Gas Cloud. The explosion of a cloud has FIRE, not GAS, so it does not help there.
- **X, a gas mine that goes off (p.94).** The cloud is set up after the Injury Roll of the mine, so its BLOOD MARKER comes on top. It is set up also when the model went Down or Out of Action, and every other mine of the same step still goes off while the model lives. A dud is taken away.
- **X, two clouds at once (p.94).** A model Activated within 6" of several clouds gains one BLOOD MARKER.
- **X, exploding a cloud (p.94).** The 3" go to the edge of the marker, the 6" to its centre, height included in both. An attack aimed at a cloud is worked out as one on a supply cache. A BLAST sets off each cloud in its radius that its middle can see; the explosion of a cloud has no BLAST, so it sets off no other. The nearest model is rolled for first.
- **X, a Bunker (p.94-95).** The whole building: the distances go to its walls, and a model in it or on its roof is at 0". A Down model counts for control, as in a Trench section.
- **X, Demo Charges (p.95).** Placing and detonating are each once an Activation. Destroying a Bunker takes every other charge placed on it away, and the building stays as terrain.
- **X, Deep Breaths (p.95).** The enemy was outside the 6" of every cloud, a rule of the other side moved it inside, and it goes Out of Action within 6" of a cloud before its next Activation is over.
- **X, Iron Lungs (p.95).** The same Bunker at the end of two Turns running.
