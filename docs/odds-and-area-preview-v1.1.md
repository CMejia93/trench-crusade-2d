# Success Roll odds and area previews: inventory (V1.1)

Status: built in commit120 (2026-12-10); the inventory below was reviewed first. See "Result (commit120)" at the end. Page numbers are the PDF pages of the V1.1 books (the same as the printed page numbers where I checked them). "Sim" = whether the simulator applies the rule today. "App today" = what a human player sees before confirming.

## How odds are shown today (the path to reuse)

- **Attacks** (Shoot, Fight, Charge): `InteractiveSession.Human.pickAction` → `opt()` builds `GameState.attackContext(m, w, t)` → `GameState.cache.get(ctx)` (`OddsCache` = `Resolver.resolve` + `Attacks.exact`) → `Option(stats = OddsView, explain = Explain.attack(...))`. The app shows it in `OddsBar` (top of the map) and `ExplainToggle` (Sidebar). The resolver uses the same `attackContext` + `Resolver.resolve` when the attack is rolled, so the numbers agree.
- **Tests of ACTIONs** (non-attack Success Rolls): `GameState.specialTest(m, cast)` → `CastView.test: TestView(label, chance, explain = explainTest(...))`. The app shows "about N% to succeed" in `CastFlow` and in `TestsBar`. Only 7 ACTIONs are covered (see below), and the dice in `specialTest` are written separately from the dice in `doSpecial` (two copies).
- **Route tests** (Dash, Climb, Wire, Charge of Hatred, Diving Charge): `routeTests` / `chargeTests` → `TestView`. Covered; Defuse Mine is not (it is rolled in `checkMines` during a move).

## (a) Every action that needs a Success Roll

Rulebook p.12-13: 2D6, +DICE/-DICE cancel; keep the 2 highest (net +) or lowest (net -); 7+ Success, 12+ Critical. Risky: a Failure ends the Activation. Anything can become Risky through Irresistible Delights (Lanx, Court p.35) or Taedium Operandi (Sloth); the sim applies both.

| ACTION / power | Source | Roll | Failure / Risky | Then | Sim | App today |
|---|---|---|---|---|---|---|
| Aim | NA p.10 | Risky, +2 DICE | Activation ends | +2 DICE to Ranged Attacks this Activation | yes | chance + breakdown |
| God is With Us! | NA (Trench Cleric), Prussia (Feldkaplan) | Risky | Activation ends | 1 Blessing Marker, self or friend within 6" | yes | chance + breakdown |
| Treat (Medi-kit) | Rulebook p.41 | Risky; Expert Medic +2, Holy Water +1 | Activation ends | -1 Blood Marker or stand up, within 1" | yes | chance + breakdown |
| Arise and be Healed! | NA (Papal, Éire, Abyssinia) | Risky; Holy Water +1 | Activation ends | stand up, -D3 Blood within 3" | yes | chance + breakdown |
| Away Serpents! | NA (Éire) | Risky; -1 vs 40mm+ base | Activation ends | enemy within 12" Down | yes | chance + breakdown |
| Fortify | Sultanate p.14, Prussia p.29 | Risky | Activation ends | COVER until it moves | yes | chance + breakdown |
| Set Mine | Sultanate p.14, Prussia p.30 | Success Roll, +2 DICE | nothing | terrain piece MINED | yes | chance + breakdown |
| **Burning Inferno** (spell) | Court p.11 | Ranged Attack (Ranged stat, cover, long range...) | SCATTER 7-roll inches, opponent picks direction | BLAST 1/2/3" by Sin paid; 2+: AP; 3: IGNORE ARMOUR on a direct hit; FIRE | yes | **nothing** (target list only) |
| **Necrotic Gaze** (spell) | Mercenaries p.13 | Ranged Attack (24") | nothing | no Injury Roll; target's Blood Markers doubled (or 1) | yes | **nothing** |
| **Torture** (Torture Instrument) | Court p.9 | Melee Attack SR (Mutual Satisfaction +2, Lust p.24) | nothing | friendly target Down, +1 Sin | yes | **nothing** |
| **Living Battering Ram** | Sultanate p.16 | one Success Roll per enemy within 1"; -1 vs 40mm+ | that model stays up | each success: model Down | yes (F1 fixed 2026-12-11) | **nothing** |
| **Devour the Guilty** | Mercenaries p.14 | enemy: Risky; friend: SR +1 | enemy: Activation ends | model devoured | yes | **nothing** |
| **Speak a Blessing** (Book of Battle Prayers) | Rulebook p.65/69 (Glory) | Success Roll | nothing | 1 Blessing Marker | yes | **nothing** |
| **School of Medicine** | Sultanate p.22 | SR +1 | nothing | -2 Blood or stand up within 1" | yes | **nothing** |
| **Elemental Change** | Sultanate p.12 | Risky | Activation ends | swap the element Keyword | yes | **nothing** |
| **'Ilm al-Mizan** (Al-inbiq) | Sultanate p.8 | Risky | Activation ends | ARTIFICIAL friend: stand up, -D3 Blood | yes | **nothing** |
| **Defuse Mine** (during a move) | Prussia p.29 | Risky | move ends | mine removed | yes | **nothing** (not in route tests) |
| Voice of God (Observer) | Mercenaries | Risky | Activation ends | hands the Activation to any model | **not simulated** | not offered |
| Eye of God re-rolls (Observer) | Mercenaries | re-roll failed rolls | - | - | **not simulated** | - |

Powers that attack **without** a Success Roll (part A asks for their injury odds too):

| Power | Source | Roll | Sim | App today |
|---|---|---|---|---|
| Fool's Reward | Court (Greed) | FLAMETHROWER + SHRAPNEL attack, 8"; repeats while the target fills its pockets | yes | nothing |
| Hellfire Spit | Court p.36 | FLAMETHROWER + FIRE, 4" | yes | nothing |
| Light of Samael | Court (Pride) | Injury Roll only, then push D6" | yes | nothing |
| Slavemaster: Shoot / Fight | Court p.9 | the Yoke Fiend's own attack | yes | the Fiend's weapon area (BLAST) from where it stands (APP-7 G4) |
| Rend the World (Spear of Apollyon) | Court p.38 | D6 per Sin Marker, no Success Roll | yes | nothing |

Out of scope (not an ACTION the player confirms, or not a Success Roll): Morale Checks; Tempt Fate (a 2D6 bet, Court); Wrack with Pain (has its own prompt); Rapt in Pleasure stand-up roll (Horn of Luxuria).

## (b) Every weapon, spell or ability with BLAST or more than one target

Rulebook BLAST (p.24): one Success Roll; on a hit every model within X" that has Line of Sight to the target is hit, plus friends of the attacker within 1" of an enemy that was hit; extra Critical dice only for the target. Grenades can target only an enemy model (p.37); other BLAST weapons can also target a point. SCATTER (p.27): a miss moves 7-roll inches, direction chosen by the opponent.

| Weapon / power | Source | Who is affected | Sim | App today |
|---|---|---|---|---|
| Frag Grenade | Rulebook p.37 | BLAST 2" | yes (`blastVictims`) | target's odds only, no area |
| Gas Grenade | Rulebook p.37 | BLAST 3" | yes | target only |
| Satchel Charge | Rulebook p.37 | BLAST 3", SCATTER | yes | target only |
| Grenade Launcher | Rulebook p.34 | BLAST 3" (may target a point) | yes; **point targets not simulated** | target only |
| M.U.R.A.D. Bombard | Sultanate p.9 | BLAST 3", SCATTER; direct hit DEADLY, everyone else in the blast Down (no Injury Roll) | yes | target only |
| Burning Inferno | Court p.11 | BLAST 1-3", SCATTER | yes | nothing |
| Flame Cannon (Greek Fire) | Sultanate p.9 | 12" line, friend or foe, plus friends within 1" of an enemy touched | yes (`greekFireVictims`) | target only (and the "hit" chance shown is an auto-hit) |
| Rend the World | Court p.38 | 12" line, models touched (the attacker must take a die) | yes (`lineTouches`) | nothing |
| Tenderiser Maul, Swinging Blow | Mercenaries p.14 | 1 Melee Attack on each enemy within 1" | yes | first target only |
| Living Battering Ram | Sultanate p.16 | each enemy within 1" | yes, enemies only (F1 fixed 2026-12-11) | nothing |
| Raining Blood | Court p.9 | N enemies within 18", no LoS (N = Sin paid) | yes; the engine picks the N nearest, the player cannot choose | nothing |
| Greedy Hearts | Court p.21 | markers from models within 3" above the Weregild Threshold | yes | nothing |
| Lance of Asmoday, New Sensations | Court p.27 | on a Critical, enemies within 2" of the target Down | yes | target + enemies within 2", chance of a Critical (APP-7 G3; measured before the pull of Yours to Take) |
| AUTOMATIC weapons (e.g. Heavy Flamethrower) | Rulebook | later attacks may switch to a model within 6" | yes (engine picks) | first target only |
| Masterwork Jezzail, Enhanced Bullets | Sultanate p.7 | roll > 7: Injury Roll for the closest enemy within (roll-7)" | yes: `enhancedBulletsVictim`, role `PASS_THROUGH` with the chance of a roll that reaches it (F2 fixed 2026-12-11) | - |
| Petals of Blood Roses | Court (Pride) | BLAST redirection | played (RULES-34); not in the odds, since the new point is rolled for | - |
| Oppressive Brilliance | Court (Pride) | every enemy within 8" at the end of the Saint's Activation | yes | passive, nothing to confirm |

## Findings (not changed here: no rule changes in this task)

- **F1 (SIM, Sultanate p.16).** `doSpecial("battering-ram")` rolls for every model within 1", friends included; the book says "each enemy model". It also uses the Bull's Melee stat as the base dice; the book only says "make a Success Roll" (the -1 DICE for 40mm+ is the only modifier printed). **Fixed 2026-12-11** (user decision: follow the book): `ramTargets` is the enemy models within 1", the roll is plain 2D6 with -1 DICE for a 40mm+ base, and the ACTION is offered only when an enemy is within 1". Tests: `SultanateTest`.
- **F2 (SIM, Sultanate p.7).** Masterwork Jezzail, Enhanced Bullets: neither the pass-through Injury Roll nor the "no D6 to see if a friendly model is hit" part is simulated, and nothing flags it as not simulated. **Fixed 2026-12-11:** `doShoot` skips the shooting-into-melee D6 for a Masterwork Jezzail, and after a hit with a roll over 7 `enhancedBullets` makes an Injury Roll (no Success Roll, no Critical dice) for `enhancedBulletsVictim`; `weaponArea` lists that model with the chance of a roll high enough to reach it. The AI's weapon choice does not count the extra Injury Roll. Tests: `SultanateTest`.
- **F3 (SIM, Rulebook p.24).** BLAST weapons that are not Grenades (Grenade Launcher, Bombard, Burning Inferno) cannot target a point on the battlefield. **Fixed 2026-12-11 in the engine:** `Action.Shoot(at = point)` for a Grenade Launcher or M.U.R.A.D. Bombard (`pointBlast`; Grenades stay model-only, p.38; Burning Inferno is a spell since 054dd2c and keeps its model target). `canShootPoint` checks a point (free, in range and Line of Sight, not a wall, Shoot with that weapon legal now); `doShootPoint` resolves it (no target rules or Cover, no Critical dice for anyone, SCATTER from the point, Echoing Blast takes everyone Down); `pointArea` + `areaOdds` preview it; the AI weighs `pointShots()` (up to 3 per weapon, never catching a friend). Point shots are not in `legalActions`, so the app does not offer them to a human yet. Tests: `BlastPointTest`. **2026-12-18, RULES-15:** Burning Inferno can now target a point too (Court p.11 makes a Ranged Attack with BLAST, so Rulebook p.24's choice of target applies): `infernoAction`, checked by `canInfernoAt`, resolved by `blastAtPoint` (the body shared with `doShootPoint`), previewed by `castArea` + `areaOdds` with the radius the Sin paid, weighed by the AI from `infernoPointCasts()`, and offered in the app's aim-at-a-point list with a 1 to 3 Sin picker. Tests: `InfernoPointTest`.
- **F4 (AI vs resolver, 01-conventions).** The AI does not use the resolver's blast list: for blast weapons it counts enemies with `cheb <= r` (no Line of Sight, no friends within 1" of a hit enemy); for Burning Inferno it uses `passChance(Ranged)` (no cover, long range, auras, Blood Markers) and an Injury Roll with modifier 0 (no armour, no AP). The AI's Treat value ignores Holy Water (+1 DICE) that `specialTest` counts. The resolver itself is consistent: the attack odds shown and rolled come from the same `attackContext`.
- **F5.** `specialTest` and `doSpecial` compute each ACTION's dice separately (two copies).

- **F6 (SIM, Court p.11).** Burning Inferno with 3 Sin Markers: the book applies IGNORE ARMOUR only to the model directly hit; the resolver's `attackContext` gives it to every model in the blast. The preview shows what the resolver does.

## Result (commit120)

Engine (one source for the roll and the odds; no rule changed):
- `GameState.actionRoll(m, cast, vs)` holds the printed dice of every special ACTION and spell with a Success Roll; `doSpecial`/`doCast` roll `actionRoll(...).net`, and `actionChance`/`specialTest`/`explainAction` show it (plus Lustful and Leeching Presence, which `testDice` adds). The old second copy in `specialTest` is gone.
- `blastArea` / `weaponArea` / `castArea` return who an attack or ACTION affects and why (`Area`, `AreaRole`, in `sim/Areas.kt`). The resolver's `blast()` takes its victims from `blastArea`; Swinging Blow from `swingTargets`; Battering Ram from `ramTargets`; Greek Fire, Rend the World, Raining Blood and Greedy Hearts use the functions they already used. `areaOdds` gives each model's chances from the resolver's own attack context (the others in a blast: the chance the attack hits times their own Injury Roll, no Critical dice).
- `castAttack` + `attackContext(..., infernoPaid)`: the attack a spell or ACTION makes (Burning Inferno by Sin paid, Fool's Reward, Hellfire Spit, Slavemaster Shoot/Fight); `samaelOdds` for Light of Samael's Injury Roll.
- Defuse Mine is now among the route tests of a Combat Engineer's move.
- `notSimulatedRolls`: Voice of God and Eye of God appear in the Cast list as "not simulated" (no numbers, cannot be taken).
- AI: blast targets read `weaponArea` (Line of Sight, friends within 1" of an enemy hit); Burning Inferno is valued from `areaOdds`; special ACTIONs use `specialTest` (Treat now counts Holy Water).
- Tests: `OddsPreviewTest` (Set Mine exact with `ScriptedRng`; Necrotic Gaze and Burning Inferno hit frequency with `SeededRng`; preview = resolver for Burning Inferno on three boards, Frag Grenade with a friend and cover, Greek Fire, Swinging Blow; Bombard roles).

App: the side panel shows no numbers, only "How is this calculated?" (the calculations window: the roll, the attack, then who is affected). The map shows the odds bar of a spell's attack, the tests bar, and an area bar listing each affected model with Down / Out chances; the area is tinted and the affected models ringed (yours in red) on the token layer, not in `overlays`/`TerrainKey`.

APP-7 G2 and G6 (2026-12-13): under the attack bar, one line per table choice (`GameState.tableChoices`: 1-3 Blessing Markers spent on the hit roll, 1-3 of the attacker's Blood Markers the opponent may spend, capped as the game caps it) and one line per later shot of an AUTOMATIC weapon (`GameState.automaticPlan`: the chance the shot is still on the first target, else on `automaticNext`, the same pick the game makes; TOUGH not counted). The headline chance assumes no choice taken.

APP-7 G1 (2026-12-13): a SCATTER blast's area bar adds "If it misses (N%), the opponent drops it on: ..." (`GameState.scatterLandings`: for each missing roll the point the game itself picks, `scatterLanding`, and who it catches, summed per model).

Still missing: the miss ring drawn on the map (G1 shows it as text only); Black Heart and Taedium Operandi as table-choice lines; F1, F2, F3, F6 above (backlog SIM items).
