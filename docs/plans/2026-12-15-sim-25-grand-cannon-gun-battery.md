# SIM-25: the Grand Cannon gun battery (plan)

Written against commit 3ba7847 (2026-12-15, Team account). No code changed.

**Lane / model / size:** [THREAD] [Opus], 6-10 h over four phases (roster format, Builder, deployment, firing and Reposition!, AI, both views). The biggest item in this batch.
**Decision (Christian, 2026-12-15):** all of it, AI included (the AI may buy a battery in templates and fires it).

## The rules (Sultanate PDF p.21, checked in the text; buying p.19)
- Defenders of the Iron Wall can include 0-2 Grand Cannons at 60 ducats each (p.19, p.21 Limit 2). Each is either given to a Brazen Bull (works today: `grand-cannon`, REQ brazen-bull, VARIANT-ITEM ironwall) or **added to the Armoury as a gun battery**.
- A battery is a terrain piece at least 1/2" high on a 50mm base, Impassable. It is deployed like a unit.
- **Firing:** once per Turn, a friendly model within 1" of it fires it with a Shoot ACTION, if neither the model nor the battery is within 1" of an enemy and the model has not moved in this Activation. Range and LoS are measured from the battery. An Alchemist adds Mastery of the Elements. Profile: 48", +2 INJURY MODIFIER, HEAVY, IGNORE ARMOUR; Unstoppable Object applies (already in `GameAttacks.kt` ~806 for `grand-cannon`).
- **Reposition! ACTION:** a friendly Brazen Bull in contact with it, instead of a Move, Dash or Charge, moves straight up to its Movement towards the battery, pushing it ahead; both stop if the battery comes within 2" of another model or a terrain piece over 1/2" high.
- In a campaign it returns to the Armoury after the game (nothing to do: no campaign mode, BUILD-1).

## What exists to reuse (3ba7847)
- `Roster(name, models: Map<String, Int>, budget, variant, glory)` (`Roster.kt:10`); saved through `Rosters.toJson/fromJson` (`RosterStore.kt`).
- `Board.pieces` (Board.kt:44): deployable impassable pieces set up during deployment, used by the Altars of Torment (`Deployment.run` ~255-270, `setUpPainEngine`), with Cover and drawn in both views. The battery is the same kind of piece, plus an owner and a "fired this Turn" flag.

## Phases
**G1. Roster and Builder (about 2 h).** Add `armoury: Map<String, Int> = emptyMap()` to `Roster` (default keeps every saved file loading; `fromJson` tolerates its absence; a round-trip test with an old file). `Rosters.validate`: `grand-cannon` in the armoury only in the ironwall variant, cost 60 each, Limit 2 counting both batteries and Bull-carried cannons (p.21). `Rosters.options` offers "Grand Cannon gun battery" as an armoury line; the Builder lists what `options` returns (never a check in `Builder.kt`): an "Armoury" section under the models with +/- and the cost. Templates: `TemplateWorkbench` may buy batteries for ironwall recipes (step G4).
**G2. Deployment (about 1.5 h).** Each battery is deployed like a unit: `Deployment` gets an entry per battery (a 50mm footprint, 1" tall piece, Impassable, Cover), placed by the human with the existing drag-to-deploy (APP-57) or by the AI (`aiDeployBattery`: in the deployment zone with the longest clear lanes towards the middle, near a friendly shooter). New `GameState.batteries: List<Battery(owner side, cells, centre, firedTurn)>` in `GameState.kt`, the cells added to `Board.pieces`.
**G3. Firing and Reposition! (about 2 h).** `legalActions`: a Shoot with the battery for a model within 1" (measured base to piece) that has not moved this Activation, neither within 1" of an enemy, battery not fired this Turn. The attack measures range and LoS from the battery's centre at its height (pass an origin override into the shot code; check first whether SIM-12's Observer code in `GameSultanate.kt` already has one to reuse), uses the `grand-cannon` profile, and Mastery of the Elements for an Alchemist. Reposition!: a Brazen Bull in contact, instead of Move/Dash/Charge, straight towards the battery up to its Move, the battery's cells moved ahead each step, stopped 2" from a model or a piece over 1/2". Both get prompts in `InteractiveSession` ("Fire the gun battery", "Reposition!") and history lines.
**G4. AI and views (about 2 h).** AI: value a battery shot like any shot (the same `bestShot` scoring with the battery as origin); a model near a battery that has not moved weighs "fire the battery" against moving; Bulls use Reposition! when the battery has no target in range and one would be after the push. Templates: allow batteries in ironwall recipes and regenerate the ironwall templates (BUILDER-19 R3 process), measured 40 games before/after. Views: 2D draws the battery as a cannon picture on its piece; 3D a simple cannon mesh or standee on a 50mm plinth (reuse the Altar piece's way of drawing), muzzle flash at the battery on a shot.

## Tests
`GunBatteryTest` citing Sultanate p.21: roster validation (variant, Limit 2 shared with carried cannons, cost), old saved file loads; deployment places it as Impassable with Cover; firing rules (1" both ways, moved model refused, once per Turn, range/LoS from the battery, Unstoppable Object); Reposition! push and the 2" stop. `BuilderOptionsTest`, `WarbandRulesTest`, `SultanateTest` classes, the quick suite and slow classes. App compile after G1, G2, G4.
**Phone:** one line in 07's smoke check (deploy and fire a battery). Update `docs/sultanate-audit-v1.1.md` and remove the battery from `not-simulated-flags-v1.1.md`.

Commits: one per phase, `SIM: SIM-25 G<n> ...`.

## Amendment (2026-12-20, code)
The code moved since 3ba7847, but every block the steps rely on is still there by name (no design choice changed).
- **G1:** `Rosters.options` lists kit for one model, so the Armoury line has its own function beside it, `Rosters.armouryOptions`, built on `validate` the same way. The gun battery count goes to the game as `Warband.batteries`.
- **Profile:** the data gave the Grand Cannon +2 INJURY DICE; Sultanate p.21 prints +2 INJURY MODIFIER (the Glory item, Rulebook p.73, has the DICE). Corrected with G1; it changes the cannon a Brazen Bull carries too.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-20T02:48:17-05:00 | 2026-12-20T02:56:46-05:00 | 0h 08m | e5c6124, b5a4547 | part: G1 (PR 119); stale check: small drift; amended. Stopped before G2 at a context compaction; G2 to G4 not started |
| 2 | 2026-12-20T03:14:00-05:00 | 2026-12-20T03:29:58-05:00 | 0h 15m | b288673 | part: G2; stopped before G3 at a context compaction; G3 and G4 not started, their design is in the notes below |

## Notes for G3 and G4 (design worked out in session 2 from the code; nothing of it written yet)
- **State today:** batteries are deployed (by hand, by Auto and by the AI), drawn on the 2D map and block movement and sight as terrain. `GameState.batteries` holds `Battery(owner)` with `cells`, `centre`, `placed` and `firedTurn` (nothing reads `firedTurn` yet). Helpers are in `GameBattery.kt`. Nothing can fire or push a battery yet.
- **Weapon id for the shot:** use `"gun-battery:<index>"`. Let `GameData.weapon(id)` answer it with a copy of `grand-cannon` under that id, same name. Previews, the AI and `AttackContext.profile` then work unchanged, and `batteryOf(w)` finds the piece.
- **Measuring (G3):** range from `centre` (25mm radius base) to the target's base. Sight and cover from the battery on `board.withoutPieces(b.cells)`, cached per battery, because a piece's own cells block lines that start on them; height `BATTERY_HEIGHT_MM`.
- **When it may fire:** the model is not engaged, can shoot, has not shot, moved, Dashed, Charged or fought in this Activation, and is within 1" of its side's battery; the battery has not fired this Turn and no enemy is within 1" of it. After the shot the model may not move, STRONG included (the book's condition is about the whole Activation).
- **Places to change:** `legalActions`, `attackContext` (long range, cover, `enforceLoadout` off), `doShoot` (distance in the log, `firedTurn`), `intoMelee`, `resolveAttackCore` (distance text; Unstoppable Object checks the id `grand-cannon`, and its push is away from the attacking model), `FxStyle.of`, `attackKind`, `InteractiveSession` (`opt` distance and label, `preview`), `TerminalPlayer` (the shoot line). Mastery of the Elements works through `m.element`.
- **Reposition! (G3):** a special `"reposition"` beside `othismos` (`castOptions`, `SPECIALS`, label, `doCast`, AI). A Brazen Bull in contact, not engaged; "instead of a Move, Dash or Charge ACTION" read as Othismos reads it. Bull and battery move together in one straight line, up to the Bull's Movement, checked on the board without the battery's cells. Both stop when the battery comes within 2" of another model or of terrain over 1/2" high. The player picks the end cell. Write the readings in `docs/sultanate-audit-v1.1.md`.
- **After G3:** drop the "not simulated" marks: `Variants.kt` (ironwall `notSimulated`), `faction-rules.json` and `tools/faction-rules-gen.py`, `docs/not-simulated-flags-v1.1.md`, `docs/sultanate-audit-v1.1.md`, `docs/02-audit-status.md`; rebuild the calculator.
- **G4:** AI weighing and placing, templates (BUILDER-19 R3 process, 40 games before and after), the 3D drawing (`TableMesh.kt` draws every piece as a 2" column, the battery included), the muzzle flash at the battery (an origin on `Motion.Strike`), one smoke-check line in 07.
- **To check at the close-out:** whether the Trench Companion export and import carry Armoury batteries (G1 did not touch them; a finding for 06 if they do not).
