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
| 3 | 2026-12-20T03:53:00-05:00 | 2026-12-20T04:10:04-05:00 | 0h 17m | 50c0166 | part: G3; stopped before G4 at a context compaction; G4 and the close-out not started, the design is in the notes below |
| 4 | 2026-12-20T04:19:36-05:00 | 2026-12-20T04:52:15-05:00 | 0h 32m | d325bf7 (PR 124) | done: G4 and the close-out |

Started 2026-12-20T02:48:17-05:00 · Resolved 2026-12-20T04:52:15-05:00 · Elapsed 2h 03m · Active 1h 12m

## Notes for G4 (design worked out in session 3 from the code; nothing of it written yet)
- **State today:** batteries are deployed, fire and are pushed (`GameBattery.kt`; readings in `docs/sultanate-audit-v1.1.md`). The shot's weapon id is `gun-battery-<index>` (`BATTERY_SHOT`, a copy of `grand-cannon`); `batteryOf(w)`, `shotGap`, `shotSees`, `batteriesInReach(m)`, `batteryGuns(m)` and `repositionSteps` are the helpers. The AI already fires when the shot is the best legal action, but does not plan for it.
- **Before anything:** measure the six ironwall templates on the unchanged code (40 games: `-PtemplateReport=40 -PtemplateOnly=<ids>`, `-PtestHeap=4g`; writes `engine/build/template-report-only.md`). Ids: `sultanate-ironwall-{700,800,900}-{elite-wall-siege-guard,horde-wall-sappers}`.
- **AI (`Ai.kt`):** in `potentialAt`, count the guns of `batteriesInReach` when the model can shoot, has not moved and the spot is where it stands, so moving weighs against firing (`pickModel` uses it too). Moves get a pull towards an own battery for its nearest ranged friend, about half the shot's value within 1" and fading with distance. `threat()` counts enemy batteries in reach of their crew (`batterySees`, `shotSees` and `shotGap` need a target position parameter).
- **AI, Reposition!:** a `"reposition"` case in the Cast scoring, about 0.4 to 0.5 of the best shot, only when the gun has no target now and would have one after the push (a helper that swaps `b.cells` and `board` for the check). `reposition()` suggests the stop that sees the most enemies in range, the farthest on ties (today: the last stop).
- **Templates:** `Template` gets `armoury` (read in templates.json, passed to `roster()`), the `Sultanate/ironwall` recipe in `tools/template-recipes.json` gets an `armoury` key, and `TemplateWorkbench.search` counts its cost, validates and writes it. Regenerate with `-Pworkbench=Sultanate/ironwall`, merge with `tools/merge-templates.cjs`, keep the six ids, measure the same 40 games again.
- **Muzzle flash:** an origin (`Pt?`) on `Motion.Strike` (`sim/Actions.kt`), set in both `emitMotion` calls of `resolveAttackCore`; used by `Projectiles.strike` and `isLong`, the 2D `drawStrikeFx` (`FxDraw.kt`), and to keep the crew standing idle (`SpriteRows`, `FxPose.centre`).
- **3D:** `TableMeshes.build(board)` draws every piece cell as a `g + 2.0` column, the battery too. Give it the battery list: a low plinth with a cannon of boxes and a drum. Callers: `TableRenderer.setBoard(b)`, called from `HdBoard.kt` with `view.batteries` at hand (`BatteryView(mine, cells, fired)`). `drawnTop` and `solidTop` must agree with what is drawn. The 2D map already draws the gun (`gunBattery` in `HudDeployRow.kt`).
- **Also:** one smoke-check line in 07 (deploy, fire and push a battery); the app compile.
- **To check at the close-out:** whether the Trench Companion export and import carry Armoury batteries (G1 did not touch them; a finding for 06 if they do not).

## Outcome (2026-12-20)
**Intent.** The Grand Cannon gun battery of the Defenders of the Iron Wall (Sultanate p.21) playable from the Builder to the table, by the player and by the AI.

**Applied solution.** G1 to G3: PRs 119, 120 and 122 (roster and Builder, deployment, firing and Reposition!). G4 (d325bf7, PR 124): the AI weighs a battery shot against moving, sends the nearest shooter to a gun with something to shoot, counts an enemy's manned gun as a threat and pushes a gun with no target (`Ai.kt`, `GameBattery.kt`); `Template.armoury` and the recipe's `armoury` / `noArmoury`; `Motion.Strike.origin`, so shot, flash and camera start at the gun and the crew stands idle; `Board.guns`, so the 3D table draws a cannon on a plinth and `drawnTop` / `solidTop` agree with it. Tests: `GunBatteryTest`, `TableViewTest`, `ProjectilesTest`, `TemplatesTest`. Readings and the before and after games: `docs/sultanate-audit-v1.1.md`.

**Different from the plan.** Five of the six Iron Wall templates bring a battery: the 700 horde won 14 of 40 games with one and 24 without, so it keeps its old list. The AI's crew rule looks at the nearest shooter only, not at who could spare the Activation.

**Left out.** Trench Companion export drops Armoury batteries (BUILDER-24, finding); the 3D cannon does not darken once it has fired, as the 2D one does (APP-160, finding).

**Phone test.** None of its own (07 smoke step 3).
