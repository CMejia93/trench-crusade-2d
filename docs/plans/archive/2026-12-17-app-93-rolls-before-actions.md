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
| 1 | 2026-12-17T04:10:01-05:00 | 2026-12-17T04:34:19-05:00 | 24m | cbf9ad0 | done |

Started 2026-12-17T04:10:01-05:00 · Resolved 2026-12-17T04:34:19-05:00 · Elapsed 24m · Active 24m (mostly test runs; shared with APP-94).

## Execution log (APP-94)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-17T04:16:50-05:00 | 2026-12-17T04:34:19-05:00 | 17m | c42b15a | done (Opus, tagged Sonnet) |

Started 2026-12-17T04:16:50-05:00 · Resolved 2026-12-17T04:34:19-05:00 · Elapsed 17m · Active about 10m (the rest was waiting for the APP-93 test runs).

## Outcome (APP-93, 2026-12-17)
- **Intent:** an action plays only after its dice have rolled and their result has shown, and two roll tests never roll at once.
- **Applied solution:**
  - Engine (`play/`): `FxTiming.sequence` times every dice step of every roll an action brings, each starting 1 s (`RESULT_HOLD_MS`) after the one before has landed; `Fx.beats` carries it, `Fx.startAt` / `waitMs` now cover attacks and moves too, and `Fx.actMs` is the action's own length. An attack plays on its weapon's own timing after its dice, so `strikeBeats`, `settleAt`, `withDice` and `REVEAL_MS` are gone. Effect pops wait for the dice (`EffectPops`).
  - App: `DiceClock` follows the sequence; the strip shows the Injury line only when its dice start, and the rolls of one action take turns on it; the followed shot (3D) leaves after the dice. A tap lands the dice rolling now, the next tap ends the pause.
- **Timing (pace 1):** hit and Injury dice 1 s each, as before (`DICE_MS` stays 2 s, Christian 2026-12-16), each result 1 s: 4 s of dice, then the attack (your own 1.3 to 1.5 s, the AI's 3.3 s). In all, your own hit takes about 5.5 s (was 2.6 s) and the AI's about 7.3 s (was 3.3 s); a miss has one roll of 2 s and the attack follows at once. A single Success Roll is unchanged (3 s). The pace option scales all of it; with the dice animation off nothing waits.
- **Found on the way and fixed:** the roll strip restarted on the number of rolls in the view, which stops at 30, so later in a match new rolls could fail to show it; it now follows the newest roll's id.
- **Tests:** `DiceTimelineTest` (the sequence, taps, pace, a whole game where every action's dice come first one at a time), `StatusEffectsTest` (pops), `DiceClockTest` (app); quick suite, slow classes and app tests green. Not seen running on a phone.
- **Differences from the plan:** the hit and Injury rolls are two steps of one `RollEvent`, so the sequence is by step, not by event. A move's own rolls (Dangerous Terrain) also come before the move, as short rolls. The pause applies only when there are two or more rolls.
- **Left out:** `StrikeFx.hitAt` / `fallAt` are no longer set by the session, but stay as fields that tests use. **Phone test:** smoke check steps 6 and 7.

## Outcome (APP-94, 2026-12-17)
- **Intent:** the roll test panel about 20% larger.
- **Applied solution:** `ROLL_SCALE = 1.2f` (`DiceUi.kt`): `RollStrip` is drawn at 1.2 times the screen density, so dice, badges, text and spacing grow together; `STRIP_WIDTH` (264 dp, was 220) and `rollStripHeight` use it, so the HUD places the strip by its real size. The card a tap opens is never narrower than the strip (264 dp, was 260).
- **Tests:** `RollStripTest` (drawn size against the size placed; room on an 800 x 360 dp screen), `HudLayoutTest` and the other app tests green.
- **Left out:** the full roll card keeps its text size. **Phone test:** smoke check step 7.
