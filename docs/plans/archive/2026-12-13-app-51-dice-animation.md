# APP-51: Rolling dice for about 2 s while the action plays (plan)

Written against commit 36692bf (2026-12-13). No code changed. Requested by Christian on 2026-12-13 (Team account):
"Attack animations play too fast: a rolling-dice animation of about 2 s on the same result card, playing while the unit's animation plays."

Lane: APP, `[THREAD]`, about 1.5 days. Files: Engine `play/InteractiveSession.kt` (`Fx.rollIds`, Fx lengths), `play/FxTiming.kt`, `play/FxPose.kt`; app `DiceUi.kt` (`RollStrip` rolling state), `Sidebar.kt` (Classic top card), `Options.kt` / `Settings.kt`.

## What the game does today
`GameState` reports a `RollEvent` through `rollListener` while it resolves the attack, before the `Motion.Strike` is emitted, so the
toast shows the final dice the moment the animation starts. Your own Strike lasts `1100` (ranged) or `950` (melee) × 1.1 × 1.25 × pace, about
1.5 s / 1.3 s at pace 1; the AI's lasts 2400 × 1.375 ≈ 3.3 s (`InteractiveSession.kt` ~705-715). The snapshot carries only the last 30 rolls
(`rolls = rollLog.takeLast(30)`, ~878); there is no screen that lists them all (the drawer's log tab is the text log).

## Plan
**Engine (`play/`):**
- `Fx` gets `rollIds: List<Int>`: the ids of the `RollEvent`s recorded since the previous Fx (the session keeps the roll id at the last Fx).
  So the app knows which rolls belong to which animation without matching actor and target.
- `FxTiming.DICE_MS = 2000`. A Fx that carries rolls lasts at least `DICE_MS × pace + REVEAL_MS × pace` (`REVEAL_MS = 600`): your own
  Strike goes from about 1.5 s to about 2.6 s at pace 1; the AI's (3.3 s) already fits. Specials with rolls (spells, tests) get the same floor;
  Fx without rolls keep today's lengths (moves are not slowed).
- `FxTiming.settleAt(step, steps): Float` = the moment, as a fraction of `DICE_MS`, when each dice step lands: steps spread evenly, the last at
  1.0 (hit dice at 1.0 s and injury dice at 2.0 s for a two-step roll).
- `FxPose.impactAt(fx)` is mapped onto that timeline: the wind-up spreads over the hit dice, the shot or blow lands when the hit step settles,
  and the target's Down / Out reaction plays when the injury step settles (today it lands at 30-65% of a shorter Fx). APP-42's projectiles and
  APP-43's pops use the same fractions.
- Tests: `FxTimingTest` (a Strike with rolls lasts at least `DICE_MS + REVEAL_MS` at pace 1 and scales with pace; one without rolls is
  unchanged); `FxPoseTest` (impact never before the hit step settles; Down/Out not before the injury step); `FxSkipTest` (skipping still ends the
  Fx at once); `MovePaceTest` (moves unchanged).
**App:**
- `RollStrip` (APP-49) gets a rolling state driven by the Fx start time (`withFrameMillis`, no state per frame outside the strip): until a step
  settles its dice show random faces changing every 70 ms with a little tumble (`graphicsLayer` rotation and a 2 dp bounce), its total reads
  "= ?", and its verdict is hidden; at its settle time the real faces land, kept and dropped dice take their colours, and the verdict appears;
  at 2.0 s the outcome pill pops (scale 1.2 → 1). The same strip is the top card of the Classic right panel.
- A tap on the strip during the roll shows the result at once (it does not skip the model's animation; the ⏭ skip already does both).
- A roll that belongs to no Fx (a test at a prompt, a Blood Marker roll) rolls for 0.8 s.
- Undo replays show no animation (replays emit no Fx), as today.
- Options (In a match): "Dice animation" on (default) / off; pace still scales it.

## Order and links
After APP-49 (it animates APP-49's `RollStrip`). APP-42 / APP-43 (finding) (3D projectiles and status pops) and APP-30 (backlog) must use the same strike timeline.
Checks: PC app compile; engine tests for any engine piece; phone check APP-54 (reserved for 07, shared by APP-48 to APP-53).

## Risks
- Longer own Strikes (1.5 → 2.6 s) slow your turn; pace 0.5 halves it and the strip tap reveals at once. APP-39's lag numbers should be
  re-read after step 3.

## Proposed backlog item
- **APP-51** [THREAD]: rolling dice for 2 s on the roll strip in step with the attack animation: `Fx.rollIds`, `FxTiming.DICE_MS`, impact and Down/Out on the dice settle times, own Strikes about 2.6 s at pace 1. Plan: `docs/plans/archive/2026-12-13-app-51-dice-animation.md`.

## Amendment (2026-12-17, code)
**Recommended model:** [Sonnet]. Christian (2026-12-17): every plan states the model to start it with; the plan was done before model tags existed (2026-12-14); this tag is set now by the 01 rule ("Every backlog item has a model tag"), for reference.

## Execution log

| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-14T11:13:17-05:00 | 2026-12-14T11:38:00-05:00 | 25m | 5c135c2 | done |

Started 2026-12-14T11:13:17-05:00 · Resolved 2026-12-14T11:38:00-05:00 · Elapsed 25m · Active 25m

## Outcome (2026-12-14)
- **Intent:** attacks no longer flash past: the dice roll for about 2 s on the roll strip while the attack plays, and the blow and the target's fall land when their dice do.
- **Applied solution (5c135c2):**
  - Engine (`play/`): `Fx.rollIds` (the rolls made since the previous animation; each roll goes with one animation at most) and `Fx.diceMs`; `FxTiming.DICE_MS` 2000, `REVEAL_MS` 600, `LOOSE_ROLL_MS` 800, `settleAt`, `diceMs`, `withDice`, `strikeBeats`. An attack or ACTION with dice lasts at least (2000 + 600) × pace: your own Strikes 2.6 s at pace 1 (were 1.3 to 1.5 s), the AI's 3.3 s unchanged; moves unchanged (a roll on the way rolls on its own). `InteractiveSession.diceAnimation` (off: old lengths, no beats).
  - The timeline: `StrikeFx.hitAt` / `fallAt` (set by the session on the Fx's copy of the Strike) are the parts of the animation where the first and the last dice step settle. `FxPose.impactAt` returns `hitAt`, `FxPose.resultAt` the fall, `FxPose.warp` maps real time onto the weapon's own timeline so its wind-up spreads over the hit dice and its impact frame lands on the hit. So the 2D tokens, the 3D poses, the sprite rows (Down/death on the fall), the 2D strike effects (`drawStrikeFx` on the warped time, the result label on the fall) and APP-42's projectiles (`Projectiles` reads `impactAt`) all follow the dice.
  - App: `DiceClock` / `DiceClocks` (`DiceUi.kt`): a roll's clock is fixed when it first shows: with the playing Fx from its start, a roll with no animation for 0.8 s × pace, a roll from an undo's replay (`ViewState.rollsSettled`, new) or with the option off settled. `RollStrip` tumbles random faces every 70 ms (rotation and a 2 dp hop) until each step lands, "= ?" and no verdict meanwhile, then the real faces, kept/dropped colours and the verdict; the outcome pill pops (1.2 → 1) when the last dice land. The HUD strip hides 2.5 s after the dice land; a tap while they roll lands them at once (it does not skip the model's animation). The Classic right panel shows the newest roll as the rolling strip on top, then as its card. Options > In a match > "Dice animation" (on by default; `Settings.diceAnimation`).
- **Tests:** `DiceTimelineTest` (6: settle times, lengths with pace and with the option off, beats and warp, the target stands and keeps its old state until the injury dice, a whole game where every attack carries its own roll and lasts at least 2.6 s with impact and fall on the settle times, no roll shown twice, moves not slowed, the option off plays the same game with the old lengths). Quick suite 1365 tests and the slow classes green; app compile green.
- **Differences from the plan:** the hit and fall times ride on the Strike's `StrikeFx` (copied per Fx) instead of a new parameter on `FxPose.impactAt`, so every reader (2D, 3D, sprites, projectiles) follows the dice without changing its call; the strip tap reveals without pinning (a second tap pins as before). APP-42's "landing on APP-51's dice timeline" and APP-13's "holding the dice until impact" came with it (finding APP-58).
- **Fixed on the way (CI):** the first push failed `HudLayoutTest` (Robolectric): the strip's frame loop read the system clock, which a test keeps paused, so Compose never went idle; the rolling time now advances with the frame clock and the HUD strip waits the dice time once (fix in the commit after 5c135c2).
- **Left out:** nothing from the plan. APP-39's lag numbers should be re-read on the phone with the longer own attacks (plan risk; phone test).
- **Phone test:** APP-54 (07), steps 15-19.
