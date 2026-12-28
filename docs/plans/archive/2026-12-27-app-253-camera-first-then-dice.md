# APP-253: panels close and the camera arrives, then the dice roll (plan)

Written against 77a43ee (planning conversation). No code changed.

**Lane, model, size:** [THREAD] [Opus], 2 to 2.5 h, one pull request, two commits, no gate.
**Waits:** APP-252. `PROTOCOL` 24 (step 1).
**Collisions checked (77a43ee):** all six items of 2026-12-27 (APP-250 to 255) touch `GameScreen.kt`, so they run one at a time, in number order. APP-248 (PR 311, in progress): `UnitFigure.kt`, `Platform.web.kt`, `Table3d.web.kt`; start after it is merged. Old open PRs 146 (APP-164) and 147 (APP-167): `GameScreen.kt`, `HudCamera.kt`, `Board.kt`, `HdBoard.kt`, `InteractiveSession.kt`; they rebase on this work. Not beside an AI or engine item that edits `InteractiveSession.kt` (MOVE-25: `hazardNotes`, other lines).

## Christian's findings (2026-12-27)
- "Do not make any rolls while camera is moving to focus on action or models."
- "When a turn ends, center camera to active model."
- "If an action takes place and there is a panel being displayed, hide it first"

## Today
Dice and camera start together. `InteractiveSession.onMotion` plans the beats of an `Fx` from 0 (`FxTiming.sequence`); the app glides for up to 450 ms (`CameraDirector.forFx`), and `HudRolls` shows the strip after only 100 ms. Rolls without an animation (`awaitLooseDice`, `awaitAttackDice`, `showDice`) do the same. When an Activation ends, the camera moves only when the choice of a unit comes and the turn has passed. An Activation that starts without a choice moves it nowhere: `Motion.Activate` has 0 ms for your own model, and `focusOf` gives null for `PickAction`.

## Decided
- One order for every action: panels close, the camera glides, the dice roll, the action plays.
- The wait is fixed and short, 450 ms (`FxTiming.LEAD_MS`), and is there only when there is something to look at anew: the first `Fx` or roll of an action, or one whose actor or target is not that of the last. Attack, Injury and Blood rolls of one attack follow each other as today.
- "A turn ends" is read as an Activation ending: the camera centres on the model that acts next. While you still have to choose, that is the unit selected for you, as today.
- Once your unit is active the camera is free again (APP-237, his choice of 2026-12-25); this is one glide, not a lock.
- Only questions that wait for an answer stay open.

## Part 1: the camera first
1. **Engine:** `InteractiveSession.leadMs` (like `endPauseMs`: set by the app, 0 by default, so tests and simulations do not change). `Fx.leadMs: Int = 0`; `ms` includes it, and every beat and `startAt` move by it. The rolls without an animation wait it too, before the listener is called. `PROTOCOL` 24 with its line in the list; a match saved with 23 still opens.
2. **App:** `leadMs` is `LEAD_MS` when `Settings.cameraFollow` and the animations are on, else 0. The glide of `forFx`, `SHOOTER_MS` and `forPrompt` ends within the lead. The strip, its sound and `DiceClock` start at the first beat, not 100 ms after the event. A Move with a Success Roll: camera on the unit, dice, walk.
3. **A tap still skips:** during the lead it goes to the dice, then as today (`FxTiming.skipTo`).
4. **Online:** `RemoteSession` counts the lead in `playUntil`; the host's value holds for both.
5. **The next model:** when an `Activate` arrives with 0 ms, or a `PickAction` for another model than the last, the camera glides once to that model. The opponent's stays as it is (`lockOn`). It comes after the end note, not under it.

Commit: `APP: APP-253 no roll while the camera moves, and the camera goes to the next model`.

## Part 2: panels close first
6. **One function, `closePanels()`,** in `GameScreen.kt`: model sheet, summary, roll history, Glorious Deeds, explanations and the "⋯" menu. APP-255's panels join it. Called when an `Fx` or a roll begins, at the start of the lead, so the 220 ms slide is over before the dice.
7. **Not closed:** a prompt to answer, the pause screen (offline it stops the game; online it is the player's own choice), and the roll strip.
8. When the camera has no lead to wait for (follow off) and a panel was open, the lead is the slide's 220 ms: the app draws the strip that much later and the engine does not wait.

Commit: `APP: APP-253 an action closes the open panels first`.

## Tests
`DiceTimelineTest` and `DiceClockTest`: no beat before the lead; no second lead for the same actor and target; with `leadMs` 0 every time is as today. `MovePaceTest`: a Move without a roll is not longer when the camera is already on the unit. `RollStripTest`: no strip while the camera glides; a tap in the lead shows the dice. App: with the model sheet open, an AI action closes it before the strip; a prompt stays. A `PickAction` for a new unit moves the camera to it once and then leaves it free. Same seed, same game with and without the lead.

**07:** reword the lines of moving, shooting and fighting: "the camera arrives, then the dice roll"; add "an open panel closes when an action plays".

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 (cloud, Opus) | 2026-12-27T18:51:39-05:00 | 2026-12-27T19:51:55-05:00 | 60 min | 9576413, PR 315 | done |

Stale check: no drift that mattered.

## Outcome (2026-12-27)
- **Intent:** nothing rolls while the camera moves, a panel left open does not hide the action, and the camera is on the model that acts next.
- **Applied:** `InteractiveSession.leadMs` (the app sets 450 ms while its camera follows, `FxTiming.LEAD_MS`), `Fx.leadMs` inside `Fx.ms` and every beat; `lead` decides when there is something else to look at. App: `closePanels` in `GameScreen.kt`, `CameraFocus.starts` for the next model, the strip comes with its first dice. `PROTOCOL` 24. Commit 9576413, PR 315 (one commit for both parts). Tests: `DiceTimelineTest`, `HitBeforeQuestionTest`, `CameraDirectorTest`, `CameraFocusTest`, `RoomHostTest`, and the new `CameraFirstTest` for the screen.
- **Differs:** a roll with no animation is announced to the screen first (`lookListener`, `HostFrame.LookEvent`), or the camera would not have known where to go during the wait. After a question in the middle of an attack the dice wait again, since the question may have moved the camera. An opponent's Activation itself gets no wait: nothing rolls in it, and it is the camera's own time. The strip of an earlier roll leaves while the camera glides. In the wide PC window the unit's sheet stays in its list, where it covers nothing. There is no "⋯" menu any more.
- **Left out:** nothing; found on the way: APP-258 (06). **Phone test:** none (smoke check, steps 6, 7, 9, 15 and 16).
