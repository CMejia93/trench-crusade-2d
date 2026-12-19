# TEST-2: `FullGameStressTest` leaves skirmish games unfinished (plan)

Written against commit 9f8298d; checked again 2026-12-13 against 71a9dd9 (after the overnight run): `FullGameStressTest` still sets `pace = 0.0` without `endPauseMs = 0`. No code changed. Lane: SIM (tests only, unless step 3 finds a real hang).

## Symptom (backlog TEST-2)
The slow `FullGameStressTest` ("random human play against the AI never throws",
`engine/src/test/kotlin/tc/engine/play/FullGameStressTest.kt`) reports 8 games "unfinished … at PickAction" after its 8-second wait
(`done.await(8, SECONDS)`, line ~64). Seen at 269f841. The backlog suspected tabletop movement P6 (d71fbbd).

## Most likely cause (read from the code)
- **ed98137** ("say why an Activation ended and wait before the next one", APP-3) added `InteractiveSession.endPauseMs = 1000`: after
  **every** Activation the game thread waits up to 1 s on `pauseLatch` (`InteractiveSession.kt:~580-587`). **It is not scaled by `pace`.**
- The test sets `s.pace = 0.0` but **never `s.endPauseMs = 0`**. A skirmish game between two 8-10 model warbands has roughly 40-80
  Activations, so 40-80 s of pauses against an 8 s budget. Larger scenarios usually end earlier on objectives or routs, which would explain why
  mostly skirmish games fail.
- The reported prompt is read after the timeout: between pauses the session sits in the next `PickAction` (or `Watching` during a pause), so
  "at PickAction" fits a game that is simply slow, not stuck.
- ed98137 is older than 269f841 and newer than the last green slow run noted in 02 (check `docs/testing.md` for the last slow pass to confirm the order).

## Plan
1. **Prove it (5 min):** add `s.endPauseMs = 0` in the test and run only this class (`:engine:testAll --tests '*FullGameStressTest*'` via the
   PC watcher's slow request, or in the sandbox). Expect 72/72 finished. If any game is still unfinished, go to step 3.
2. **Fix the harness for every session test.** Nine other test classes build an `InteractiveSession` without setting `endPauseMs`
   (`DeployStressTest`, `BloodWindowPromptTest`, `FxTest`, `BlessingPromptTest`, `MortalSufferingPromptTest`, `UndoTest`,
   `RulebookPromptsTest`, `DragSessionTest`, `ExplainTest`). They pass today but each End costs them 1 s. Add a test helper
   `TestShared.session(...)` (or a `fun InteractiveSession.fast() = apply { pace = 0.0; endPauseMs = 0 }`) and use it everywhere except
   `ActivationEndSessionTest`, which tests the pause itself. Expect the quick suite to get noticeably faster (measure before and after;
   record in `docs/testing.md`).
3. **Only if games still hang:** make the test say *why*. Replace the fixed 8 s with a watchdog that fails only when **no prompt has
   changed for 3 s** (keep a counter bumped in the listener), and include in the error: scenario, seed, turn, active model, last 5 log lines,
   and the last action sent. Likely suspects then: (a) the listener's `else -> {}` drops a prompt type added since (Blessing, Black Heart,
   Mortal Suffering, Taedium, Pain Engine, Meat Shield, Wrack with Pain, Morphean Mind, Scourge, Tempt Fate…), and the game waits forever;
   answer each with its "decline" value; (b) `s.act(Move(cell))` rejected because P6 made some `moveCells` transit-only, so the session
   re-asks without calling the listener again: make the test pick from cells the engine says the base can stop on, and add an engine
   assertion that every `moveCells` entry is a legal stop.
4. Also wait on `s.stop()` properly (join the game thread) instead of `Thread.sleep(10)`, so one game's thread cannot still be running when
   the next starts.

## Tests
- `FullGameStressTest`: 72/72 games finished, no uncaught exceptions; runtime recorded.
- Quick suite and slow classes pass; `docs/testing.md` updated with the new times.

## Size
Steps 1-2 and 4: about 1 hour. Step 3 only if needed: 2-3 hours. `[CODE]`.

## Proposed backlog change
- **TEST-2** [CODE]: cause found in planning (likely): the 1 s Activation-end pause (ed98137) is not turned off by `pace = 0`; set
  `endPauseMs = 0` through one test helper for all session tests; watchdog with a clear reason if a game still hangs:
  `docs/plans/archive/2026-12-13-test-2-stress-test-timeouts.md`.

## Outcome (2026-12-13)
- **TEST-2.** Intent: session and stress tests stop timing out on a slow PC. Applied: session tests skip the Activation-end pause; the stress test waits on progress instead of a fixed time. Commits: 34e66e9. Left out: nothing. Phone test: none.
Run in the PLAN-CHAIN thread; details in fixed-bugs.md (these items closed before the 08 rule existed).

## Amendment (2026-12-17, code)
**Recommended model:** [Sonnet]. Christian (2026-12-17): every plan states the model to start it with; the plan was done before model tags existed (2026-12-14); this tag is set now by the 01 rule ("Every backlog item has a model tag"), for reference.
