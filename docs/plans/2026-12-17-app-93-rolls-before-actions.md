# APP-93 and APP-94: every roll before its action, one roll at a time, a larger roll panel (plan)

Written against commit 3fbf1b8 (2026-12-17, Team account). No code changed.

**Lane / model / size:** APP-93 [CODE] [Opus], 45-90 min (engine timing in `InteractiveSession`/`FxTiming`, extends APP-73, which took 21m). APP-94 [CODE] [Sonnet], 10-20 min, same session after it.

## Decided (Christian, 2026-12-17)
- Rolls first: an action plays only after its dice have rolled and the result has shown.
- Never two roll tests at once. When an action needs two rolls (a hit roll then an Injury roll; a fight), each result shows for about 1 s before the next roll starts.
- The roll test panel about 20% larger.

**Reading taken (tell Christian):** for a two-roll action the order is: hit dice roll, result ~1 s, Injury dice roll, result ~1 s, then the strike or shot plays with its outcome (Down, Out of Action). A single-roll action plays right after its result, as APP-73 does for Success Rolls.

## Today (3fbf1b8)
APP-73 (08) makes a Dash, a RISKY or tested ACTION and a spell start when their Success Roll dice land (`Fx.startAt`, `waitMs`), dice roll 3 s (APP-75). Attacks keep 2 s dice, and the strike and its hit dice play together (`FxTiming.strikeBeats`, `InteractiveSession.kt` ~933-942). Strips: `RollStrip` and `DiceClock` / `DiceClocks` (`DiceUi.kt` ~148-247), placed by `HudRolls` (`GameScreen.kt` ~801).

## Steps (APP-93)
1. Attacks use the tested path: the Motion starts at `startAt` after the last roll's result has shown; `waitMs` covers all rolls.
2. A roll sequence: each `RollEvent` of one Fx gets its own start: roll i starts at the end of roll i-1 plus `FxTiming.RESULT_HOLD_MS = 1000`. `DiceClocks.of` takes that start, so only one strip rolls at a time; a later strip appears when it starts.
3. A tap still lands the current dice (APP-73) and moves to the next roll; a second tap skips the hold.
4. The AI's actions follow the same order (watching them is the same Fx).
5. Check `ActionTiming` (APP-39): the wait it reports grows; note the new numbers in the Outcome.

## Steps (APP-94)
6. `RollStrip`, `DieIcon` sizes and text in the strip scaled by `ROLL_SCALE = 1.2f` in one place; `rollStripHeight` uses it, so `HudPlacement` keeps placing the strip clear of the other pieces.

## Tests
Engine: `FxTimingTest` (or a new `RollSequenceTest`): a shot with a hit and an Injury roll gives start times with the 1 s hold and a Motion starting after both; a single Success Roll keeps APP-73's timing. App: `HudLayoutTest` with the larger strip. App compile, app tests, the quick suite and the slow classes. 07: smoke check step 6 (dice) says the attack plays after its dice.

Commits: `APP: APP-93 rolls one at a time, actions after their dice`, `APP: APP-94 roll panel 20% larger`.

## Amendment (2026-12-17, APP-93)
Christian confirmed the reading (2026-12-17): hit dice, ~1 s hold, Injury dice, ~1 s hold, then the strike or shot with its outcome.

## Execution log (APP-93)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|

## Execution log (APP-94)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
