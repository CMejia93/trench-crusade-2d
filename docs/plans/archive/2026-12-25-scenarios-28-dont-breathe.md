# SCENARIOS-28: X Don't Breathe (plan)

Written against 75af02ec (main, 2026-12-25). No code changed. Numbers and readings: the SCENARIOS-22 plan.

**Lane, model, size:** [THREAD] [Opus]. 3-4 h active in two parts.
**Order:** ⛓ waits for SCENARIOS-24 (mines, trench sections, `endRoll`), SCENARIOS-23 part 1 (reinforcements) and SCENARIOS-25 part 1 (the 48" table).
**Collisions checked (75af02ec):** SCENARIOS-20/21: a 48" table with uneven zones and four intact buildings. Otherwise none.

## Part 1: the table, mines and gas (about 2 h)
1. Zones of different depth: attacker 10", defender 18" (p.94). `Board.zoneDepth` is one number for both sides: give it one for each, with every reader (`Deployment`, `raidSections`, `BoardDto`, `MapIo`, the tint and the deployment camera). Old saved maps read as before.
2. Six trench sections as in IV; four bunkers, intact buildings that models stand on or beside. Defender 6 models, attacker 6 + D3, the rest as reinforcements (SCENARIOS-23).
3. 12 gas mines: at least 8 in the 20" between the zones, up to 4 in the defender's; 4 are duds, picked in secret. They go off as IV's do, with GAS in place of SHRAPNEL, and leave a Gas Cloud. If one move sets off several, the defender chooses the order.
4. Gas Cloud: 1 BLOOD MARKER for each model within 6" when it appears, and for a model that is Activated within 6". It explodes when hit by a BLAST or FIRE weapon, or caught in a BLAST: an Injury Roll within 3" with +2 INJURY DICE and FIRE, then a push D3" straight away that stops at a model, Impassable terrain or a climb. NEGATE GAS as for any GAS (check p.26 for what it covers and note the reading).

## Part 2: bunkers, scoring, AI (about 1.5 h)
1. Every ELITE model of the attacker has one Demo Charge. Place Demo Charge (in contact with a bunker) and Detonate Demo Charge (any later ACTION, in any Turn): an Injury Roll with IGNORE ARMOUR for each model within 3" of the bunker, and the building is no longer a bunker. If the model that placed it goes Out, the charge is lost.
2. Each Turn: trench sections as in IV; attacker 2 VP for each bunker destroyed that Turn. At the end 4 VP for each bunker a side controls (more models within 1").
3. Deeds: Burning Sight, Combustive, Deep Breaths, Iron Lungs, Poisonous Rage.
4. An Infiltrator of the attacker cannot deploy within 8" of a bunker.
5. AI: attacker ELITE models head for bunkers and detonate once clear, unless the enemies caught are worth more; both sides count the gas in a route's cost and shoot clouds with enemies near. Measure 400 games as in SCENARIOS-24.
6. App: the clouds in 2D and 3D (the smoke drawing, in another colour), charges, buttons; both languages.

## Tests
`DontBreatheTest`, one test for each rule with its page; map files saved before still load (`MapIoTest`); slow whole-game classes. App compile, `:app:testAndroidHostTest`, `:engine:compileKotlinWasmJs`. `PROTOCOL` up by one.
Smoke line (07, replacing one if A is full): set off a gas mine, explode the cloud, blow up a bunker.
When this is done all twelve scenarios are played: update `docs/02-audit-status.md`.

## Amendment (2026-12-26, SCENARIOS-30)
SCENARIOS-23 is done; the waits for SCENARIOS-24 and 25 part 1 stay. A scenario ACTION is not a new `Action.Task`: it is an `Action.Cast` with an id of its own, and the marker (and weapon) in `cmd`, as `CLAIM_RELIC` and `DESTROY_CACHE` (`sim/ScenarioTasks.kt`). The app, the odds, the line and the replay carry it already. Each new one is added to: `specialOptions`, `doSpecial` or `doCast` and `castLabel` (`GameSpecials.kt`), `actionRoll` (`GamePreviews.kt`), `pickAction` (`Ai.kt`), `spellName` (`Sidebar.kt`), and its marker's kind to `SceneMarkerKind`. A marker's height and the steps to it come from the cells it touches (SIM-63), never from `at.cell`: on a corner that is another cell for each side.
Here: Place Demo Charge and Detonate Demo Charge are ids of this kind; gas mines and charges are marker kinds.

## Amendment (2026-12-27, SCENARIOS-36: Christian's answer; the waits are over)
Christian, 2026-12-27: "X keep the book's depths". So the attacker's zone is 10" deep and the defender's 18", with 20" between them (Rulebook p.94), and Part 1 step 1 stands as written. X is the one exception to "The deployment zone are always 6 inches deep" (2026-12-26): every other scenario keeps 6", and a check that a zone is 6" gets X as its named exception. Write it in `docs/rules-audit-v1.1.md` under "Table sizes".
SCENARIOS-24 and SCENARIOS-25 part 1 are on main: nothing holds this item. Not at the same time as SCENARIOS-27, SIM-65 or SIM-66 (all in `Ai.kt`).

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| Thread, Opus | 2026-12-28T02:25:00-05:00 | 2026-12-28T03:12:00-05:00 | 47m | PR 336 | done |

Started 2026-12-28T02:25:00-05:00 · Resolved 2026-12-28T03:12:00-05:00 · Elapsed 47m · Active 47m

Stale check: the plan was last touched at 1365fc33, 51 commits before the start. Its steps still held.

## Outcome (2026-12-28)
- **Intent:** X Don't Breathe, the last of the twelve scenarios: gas mines, Gas Clouds, Bunkers and Demo Charges, on zones as deep as the book prints.
- **Applied solution** (PR 336):
  - `Board.zoneRight` and `zoneOn(left)`: the two zones can differ in depth. A saved map or match without the second depth reads as before. No parapets where they differ.
  - `sim/DontBreathe.kt`: the clouds and what explodes them, the Bunkers, both Demo Charge ACTIONS, the Victory Points, the five deeds and the AI. It hangs on `ScenarioRules.bunkers` and `MineRules.gas`; the mines are IV's (`checkMines`).
  - An attack on a cloud (`EXPLODE_CLOUD`) shares the code of an attack on a supply cache.
  - Table Gas Line (`Maps.gasLine`), 48" x 48": zones of 10" and 18", six trench sections, four pillboxes. No row of it is open for 24"; terrain covers 17% (the validator's target is 20 to 45%, a warning only), since neither zone may hold more.
  - App: gas in 2D and 3D, the three new markers, the buttons, both languages. `PROTOCOL` 27; matches saved with 26 still open.
  - Tests: `DontBreatheTest` (19, with pages), X in `LoopbackMatchTest`, `SavedMatchTest`. Focused quick suite 1,509 passed, slow whole-game classes 58, app tests 582.
- **Measured:** 400 games between the AIs with 700-ducat templates, the bigger warband attacking: the attacker won 66 (16.5%), the defender 330, 4 were drawn; 22 VP to 39 on average, with 1.0 charge placed and 0.75 detonated a game. In runs of 100 games other weights gave 15% to 24%, and leaving the gas out of the AI's reckoning 22%, so the weights stayed at 60.
- **Left out:** the attacker's low share (SCENARIOS-39, finding). The 3D view was not looked at, only 2D.
- **Phone test:** smoke check, step 2.
