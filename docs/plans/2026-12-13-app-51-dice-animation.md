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
- **APP-51** [THREAD]: rolling dice for 2 s on the roll strip in step with the attack animation: `Fx.rollIds`, `FxTiming.DICE_MS`, impact and Down/Out on the dice settle times, own Strikes about 2.6 s at pace 1. Plan: `docs/plans/2026-12-13-app-51-dice-animation.md`.
