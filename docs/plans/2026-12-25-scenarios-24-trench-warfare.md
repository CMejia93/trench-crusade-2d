# SCENARIOS-24: IV Trench Warfare (plan)

Written against 75af02ec (main, 2026-12-25). No code changed. Numbers and readings: the SCENARIOS-22 plan.

**Lane, model, size:** [THREAD] [Opus]. 2.5-3.5 h active in three parts.
**Order:** ⛓ waits for SCENARIOS-23 part 1 (attacker and defender, `Action.Task`).
**Collisions checked (75af02ec):** SCENARIOS-22, 23: same files, ordered by the lock. SCENARIOS-20/21: `Maps.board` and `TerrainPieces.zoneTrench`; whoever lands second rebases. BUILD-1: shares part 1's Force pick.

## Part 1: roles, zones and the halved Force (about 1 h)
1. The attacker always has the left zone and the defender the right (`leftSide` from the roles). `Maps.board` digs no zone trench for this scenario: the attacker's zone is bare, the defender's has only its three sections (corridor 4" wide, 8" long, raised ground round it, with a way out for every base: the validator's `zone-exit`).
2. The defender halves its ducats or its models, rounded up (p.82, p.15). In a one-off game the warband is already built, so it fields a part of it: `ForcePick` in `roster/` gives the legal picks for either choice and an automatic one (keeps a LEADER, then the best value). The match setup shows a Force sheet to change it; the AI uses the automatic pick. BUILD-1's picker reuses it.
3. The last Turn: at the end of Turn 5 a D6, 1-2 ends the game (`ScenarioRules.endRoll`; also for VI and X).

## Part 2: the mine markers (about 1 h)
1. The defender places 12 markers in the 12" before its zone and picks 6 live ones in secret: tap to place, Auto for the rest; the AI spreads them over the lanes the attacker is likeliest to use.
2. Slaughter Mines (p.83): the first time a model comes within 3" of a marker its move halts; a dud is removed; a live one goes off as MINED does (`checkMines`), then the model goes on unless it is Down or Out. FLYING models only where a move ends. Extend `GameState.Mine` with trigger distance, live or dud, and owner; `minesOnRoute`, `haltStep` and the AI's route cost read the distance. NEGATE MINED and Defuse Mine work as today.
3. Both players see the markers; only the defender sees which are live. The move preview says "mine?" to the attacker. The AI attacker must not read live or dud: it uses 6 in 12, corrected by what is revealed.

## Part 3: scoring, deeds, AI (about 45 min)
- End of each Turn, for each section at least 6" long: defender 1 VP with a model in it, 2 if no attacker is; attacker 2 VP, 3 if no defender is.
- Deeds: Good Hunting, Headshot, Hold Your Ground, Into the Trenches!, Survive to Tell the Tale.
- An Infiltrator of the attacker deploys within 12" of its zone.
- AI goals: the sections, weighed by the VP they change. Measure 400 AI games for each side and report the attacker's share of wins in the Outcome; no tuning beyond the goals' weights.

## Tests
One test for each rule with its page (`TrenchWarfareTest`), `ForcePick` over every template, SIM-42's mine tests unchanged and green, slow whole-game classes. App compile, `:app:testAndroidHostTest`, `:engine:compileKotlinWasmJs`. `PROTOCOL` up by one.
Smoke line (07, replacing one if A is full): as defender place mines, pick the live ones and halve the warband; as attacker walk into a dud and a live one.

## Amendment (2026-12-26, SCENARIOS-30 and BUILD-1)
SCENARIOS-23 is done: nothing to wait for. A scenario ACTION is not a new `Action.Task`: it is an `Action.Cast` with an id of its own, and the marker (and weapon) in `cmd`, as `CLAIM_RELIC` and `DESTROY_CACHE` (`sim/ScenarioTasks.kt`). The app, the odds, the line and the replay carry it already. Each new one is added to: `specialOptions`, `doSpecial` or `doCast` and `castLabel` (`GameSpecials.kt`), `actionRoll` (`GamePreviews.kt`), `pickAction` (`Ai.kt`), `spellName` (`Sidebar.kt`), and its marker's kind to `SceneMarkerKind`. A marker's height and the steps to it come from the cells it touches (SIM-63), never from `at.cell`: on a corner that is another cell for each side.
Here: the mine markers are a new kind; Defuse Mine stays as it is.
Part 1 step 2: `ForcePick` exists since BUILD-1 (`roster/ForcePick.kt`: `problems`, `auto`, `halvedDucats`, `halvedModels`), and the campaign already halves with it (`campaign/MatchReport.kt`). Do not write it again: only the one-off game's Force sheet in the match setup and the AI's automatic pick are left, about 20 minutes less.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
