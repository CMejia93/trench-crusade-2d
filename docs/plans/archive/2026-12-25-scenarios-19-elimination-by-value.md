# SCENARIOS-19: Elimination is won by the value taken from the table (plan)

Written against 0b13ee0f (main, 2026-12-25, the planner). No code changed or run.

**Christian, 2026-12-25:** no other points in Elimination. The player who eliminated more value wins: the Cost of the models, each ☼ worth 30 ducats. This replaces SCENARIOS-4's scoring for this mode (1 VP per 10 ducats, rounded up for each model, plus 5 VP for each of eight Glorious Deeds). XII Great War keeps the book's scoring.

**Lane, model, size:** [CODE] [Sonnet], cloud or PC, 1.5-2 h, one commit. No book needed.
**Order:** any time, also before MOVE-22. It does not change how a game is played: the AI never reads the score or these deeds, and no die is rolled for them. Only the winner at the turn limit, and the log lines of the deeds, change.
**Collisions checked (0b13ee0f):** SIM-59 counts Elimination winners: it can judge the same games by the new rule without this code (`GameResult.ducatsTaken`, for lists without ☼). MOVE-22: no shared lines; whichever lands second rebases golden values. TEST-23 (running): its deed tests must use Scenarios I and IX, not Elimination. APP-237: `Board.kt`, other lines. RULES-31 comes later and touches XII only.

## What stays
Five Turns, Morale Checks, and the two ways a game ends early: a warband that flees loses, a warband with no models left loses. Equal value at the turn limit is a draw. Elimination has no objectives, today or after this.

## Steps
1. **`Scenario`:** a field `valueWins: Boolean = false`, true for `SKIRMISH`; its `deedVp` becomes empty and `vpPerTenDucatsTaken` false. Carry the field through `withMap`, the copy at `Scenario.kt:45` and `ScenarioDto` (`Protocol.kt`, default false, so a match saved before keeps the scoring it began with). Look at what `PROTOCOL` asks for when two app versions meet online; raise it if they would disagree on the winner.
2. **The value:** `GameState.worth(m)` = `cost(m)` + 30 × its ☼ at the warband's own prices (`warbandGlory`, else `data.gloryCost`), Battlekit included. `GLORY_VALUE = 30` beside it; not `GLORY_DUCATS` (10), which is the AI's own and stays until RULES-31. A restored match and an online one must have `warbandGlory`, as they have `warbandCosts`.
3. **The score:** `GameState.score(side)` already sums the Cost of the enemy models that are out and not `freed`. Use `worth` for it. With `valueWins`, `vp[s] = score(s)`, set in `checkElimination` and in `endOfGame`, so what the screen reads needs no second number. Summing at that point also counts models that go Out of Action without scoring VP today (digested by a Sin Eater, let out with no room: `GameTurns.kt:109, 193`, `endOfGame`). Check every place that sets `Status.OUT` calls `checkElimination`, or the number on the screen lags.
   A model removed by its own side (Unsummon, a friendly attack) counts for the opponent, as today. A Wretched fed to the Iron Maiden Flail is `freed` and does not.
4. **The end:** the reason at the turn limit gets its own text for this mode (value A and B), not "VP".
5. **Texts (EN, ES):** `ScenarioBrief.lines`: "The side that takes more value Out of Action wins: the ducats of the models and their Battlekit, each ☼ counting as 30". Remove `scenario.brief.houseDeeds` with its use and the `own` branch in `deeds`. `deed.none` says "victory or death (Rulebook p.98)", which is XII's line: Elimination needs one without the page.
6. **Screen:** the score beside the Turn (`ScenarioPill`, `Board.kt`) and the two "Victory Points" lines of the end card (`InteractiveSession.kt:1374, 1384`) say value (👑) instead of VP in this mode. Four digits must fit in the pill on a phone.
7. **Reports:** `Simulator`'s "Average VP" line for this mode says value. `docs/sim-prototype.md` lines 23, 34, 46. The Outcome says that win rates measured in Elimination before this commit used the old scoring (templates, SIM-44 to SIM-52).
8. **Tests:** `ScenarioBriefTest` and `DeedsTest` use Elimination for its eight deeds. Deeds of I and IX move to those; Sharpshooter and The Other Dragon are in no scenario the app plays, so they get a scenario made in the test. New tests: more value wins although the other side took more models; one model of 6 ☼ (180) beats 170 ducats; no rounding (95 beats 94); equal is a draw; a flee and a wipe-out still end it; no deed is logged; a match saved with the old scoring ends by it.

**Checks:** those classes, `ProtocolRoundTripTest`, `SavedMatchTest`, `I18nCatalogTest`, then `python tools/quicktest.py --run`. Seeds must not need changing; if one does, something changed the play: stop and look.
Commit: `SCENARIOS: SCENARIOS-19 Elimination is won by the value taken from the table`
**Phone test:** one line in 07: an Elimination match shows value beside the Turn, and the end card names the winner by it.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| code thread (cloud) | 2026-12-25 00:09 Lima | 2026-12-25 00:37 Lima | 28m | 34ec43cc | done (Sonnet) |

Started 2026-12-25 00:09 Lima · Resolved 2026-12-25 00:37 Lima · Elapsed 28m · Active 28m

## Outcome (2026-12-25)
**Intent:** Elimination is won by the value taken from the table, with no other points (Christian).
**Applied solution** (34ec43cc): `Scenario.valueWins`, `GameState.worth` (Cost with Battlekit + 30 for each Glory Point), `score` sums `worth` and is the number beside the Turn (👑) and on the end card; no deeds in this mode; PROTOCOL 11, matches saved with 10 open and keep their scoring. Tests: `EliminationValueTest`; four seeds play the same game under the old and new scoring (60 checked once). Quick suite 2,569 passed, and the slow classes that read scores (Terrain, Sim, Blood, Scenario, LoopbackMatch, EngineEsSmoke).
**Differences from the plan:** `score` uses `worth` in every mode, so the report's "Ducats of enemy taken out" now counts Glory as 30 in I, IX and XII too (`GloryWorthTest` updated). Sharpshooter and The Other Dragon keep their Spanish names for matches saved before (`ScenarioBrief.savedMatchDeeds`).
**Not checked in the thread:** the app compile and app tests (cloud; CI builds them).
**Win rates** measured in Elimination before this commit used the old scoring (templates, SIM-44 to SIM-52).
**Left out:** nothing.
**Phone test:** smoke check step 18 in 07.
