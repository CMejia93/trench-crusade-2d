# APP-73 and APP-75: an action with a Success Roll plays only after its dice land, and they roll 1 s longer (plan)

Written against commit 480762f (2026-12-16, Team account). No code changed.

**Lane / model / size:** APP-73 [CODE] [Opus], 50-90 min (engine timing, both views, `DiceTimelineTest`; APP-62 took 1h 19m, APP-60 19m). APP-75 [CODE] [Opus], 10-20 min, run in the same session as APP-73 (one constant and its tests; tagged Opus only because it shares the session).

**Decided (Christian, 2026-12-16):** only Success Rolls of ACTIONs (Dash and other RISKY or tested ACTIONs, spells and other `Special` actions) roll 1 s longer; attack dice keep `DICE_MS` = 2000 ms.

## What happens today (480762f)
- `InteractiveSession.onMotion` (~873-905): a `Travel` (Move, Dash, Charge, Retreat) carries no dice (`shown = emptyList()`); its rolls show as loose rolls for `LOOSE_ROLL_MS` = 800 ms (`DiceUi.kt` ~234) while the model already walks. A `Special` carries its rolls with `diceMs = DICE_MS`, but its picture starts at t = 0 too.
- `GameScreen.kt` ~151-164 (APP-25, APP-39 L2): your own actions free the next choice after a 250 ms beat; in 3D a `Travel` glides on.
- `RollEvent` has no kind: a Success Roll and an attack's hit roll both use `successStep` (`GameState.kt` ~839).

## Steps (APP-73)
1. **Mark Success Rolls of ACTIONs:** add `val success: Boolean = false` to `RollEvent`; pass it through `emit` from the Success Roll call sites of ACTIONs: `riskySuccess` (`GameRolls.kt` ~71) and the `successStep` callers in `GameMovement` (2), `GameSpecials` (11) and `GameTurns` (2), each checked by hand. Not `GameAttacks` (attacks) and not Injury rolls.
2. **Attach them to the action:** in `onMotion`, a `Travel` or `Special` takes the rolls made since the previous animation when one of them is `success` (`shown`); its `diceMs` is the Success Roll time (step 5). Add `startAt: Float` to `Fx` = `diceMs / ms` when it carries a Success Roll (0 otherwise); `ms = diceMs + the action's own length` (not `withDice`'s max: the action now follows the dice).
3. **Play after the dice:** `FxPose` (`centre`, `travelEase` callers ~172) and the 2D effects (`FxDraw`) read the action's own time as `((t − startAt) / (1 − startAt)).coerceIn(0, 1)`: the model stands still while the dice roll, then moves. One helper in `FxTiming` (`actionT(t, startAt)`), used by both views.
4. **Hold your own next choice until the dice land:** in `GameScreen`'s `LaunchedEffect(play)` the beat becomes `startAt × ms + 250` for an fx with `startAt > 0`; a tap on the strip (`clock.revealed`) lands the dice at once and starts the action (end the wait early through `skipFx` as today). A failed Success Roll with no motion (a Dash that fails) must not show "dash failed" before its dice land: check the order of the `EndNote` and the roll; if the toast can come first, the session holds the `EndNote` for the roll's dice time.
5. **APP-75 (same session):** `FxTiming.SUCCESS_DICE_MS = DICE_MS + 1000` (3000 ms at pace 1), used for an fx that carries a Success Roll and for a loose Success Roll (`DiceUi.kt` ~234: `LOOSE_ROLL_MS` stays for other loose rolls). Attacks keep `DICE_MS`.
6. **07:** smoke check step 6 ("the token starts moving at once") becomes: the Dash dice roll for about 3 s, the token moves when they land, the next choices appear while it walks; a tap on the dice starts it at once.

## Tests
`DiceTimelineTest`: a Dash with a RISKY roll carries its roll, `diceMs` = `SUCCESS_DICE_MS`, `startAt` > 0, and the mover is at its start until `startAt` (`FxPose.centre`); an attack keeps `DICE_MS`; a Move with no roll keeps `startAt` 0. `FxPoseTest` and `FxSkipTest` updated for the Dash wait. App compile; quick suite and slow classes before delivering.

Commits: `APP: APP-73 actions with a Success Roll start when the dice land`, `APP: APP-75 Success Rolls roll 1 s longer` (one commit is fine).

## Execution log (APP-73)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-16T17:03:35-05:00 | 2026-12-16T17:25:00-05:00 | 21m | d8561b9 | done (APP-73 and APP-75 together); 1670 quick and app tests, then the slow classes, 0 failed |

## Execution log (APP-75)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-16T17:03:35-05:00 | 2026-12-16T17:25:00-05:00 | 21m | d8561b9 | done (APP-73 and APP-75 together); 1670 quick and app tests, then the slow classes, 0 failed |

Started 2026-12-16T17:03:35-05:00 · Resolved 2026-12-16T17:25:00-05:00 · Elapsed 21m · Active 21m (mostly test runs).

## Outcome (2026-12-16)
**Intent.** An ACTION with a Success Roll should play after its dice land, not while they roll, and those dice should roll 1 second longer.

**Applied solution** (d8561b9). `RollEvent.success` marks the Success Rolls of ACTIONs. `InteractiveSession` gives such a Move, Dash or spell its dice (`SUCCESS_DICE_MS`, 3 s) followed by its own length, and `Fx.startAt` says where the action begins; both views hold the model still until then (`FxTiming.actionT`). Your next choice waits for the dice plus the usual 250 ms. A tap on the dice or on the map lands them at once. Attack dice keep 2 s.

**Differences from the plan.**
- The engine sent a spell's animation before its roll, not after, so `showCast` and `playTested` now hold it back until the Success Roll is made.
- A failed Dash has no motion, so its dice are held as loose dice (3 s) and the end-of-Activation note and the next prompt wait for them (`awaitLooseDice`).
- Captions and effects on the map stay hidden until the dice land.
- `FxPoseTest` and `FxSkipTest` needed no change. A new test in `AntiochTest` covers the order of a spell's roll and its animation.

**Left out.** Rolls that are not an ACTION's own Success Roll keep their timing: Morale, Rapt in Pleasure, Kneel Before Me, Dangerous Terrain on a forced move, and RISKY TERRAIN at the start of an Activation.

**Phone test.** No new one. Smoke check step 6 and the APP-39 lag test in 07 have the new text. Not seen running on a phone yet.
