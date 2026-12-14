# 3D view: the movement area stays for a second or two after a move (plan)

> Status (2026-12-14, DOCS-6): done (APP-25, 5bb5dc7) before `08-solved.md` existed; the write-up is in `docs/fixed-bugs.md`. Kept as history; nothing to run.

Written against commit 93d6698 (2026-12-12). No code changed. Lane: APP, with a small `InteractiveSession` change (`play/`).
Builds on the "action playing" state of `2026-12-12-view-switch-replay-and-lock.md` (APP-18); do that one first or in the same change.

## Cause (read from the code)
1. Confirming a move calls `s.act(a)`. The engine moves the model and reports a `Motion.Travel`. `InteractiveSession.onMotion`
   (`InteractiveSession.kt:~540-565`) snapshots the view, calls `fxListener(fx, prompt, v)` **with the prompt that is still open**: the old
   `PickAction`, whose `moveCells`/`dashCells` were worked out before the move. Then the game thread **sleeps `fx.ms`**:
   `(300 + 140 × steps) × 1.1 × 1.25 × pace` ms for your own move, about **1.6 s for a 6" move** (2.3 s and more for the AI's).
2. `GameScreen` sets `snap = Snap(p, v)`; `overlays` come from `snap.prompt` (`GameScreen.kt:~310-325`): **the old move area**, while
   `view.models` already has the model at its destination.
3. In **2D** the token animates along its path for those 1.6 s, so the stale area under it reads as "the move in progress". In **3D**
   `HdBoardPane` has no animations: the standee **jumps at once** to the destination, and the old area, centred on where it was, stays until the
   sleep ends and the next `PickAction` (with the remaining allowance) arrives. That is the "sticks for a second or two".
4. Not the cause, but on the same path: `HdBoardPane`'s `SideEffect` pushes `setHighlights(overlays to objectives, …)` on every composition;
   it rebuilds the highlight mesh only when the key changes (`TableRenderer.kt:307`), so the second update is cheap. No change needed there.

## Fix
### A. No movement area while an action plays (both views)
With APP-18's `acting` flag (`play != null`): while `acting`, drop `Overlay.MOVE`, `DASH` and `RETREAT` from `overlays` and hide the route
and armed area (2D already hides route/area while `progress < 1`, `Board.kt:~815`). Keep DEPLOY/CANDIDATE overlays (no fx runs then).
Result: the old area vanishes the moment ✔ is pressed; the new one appears with the next prompt.

### B. Do not wait for an animation that is not shown (3D)
- Replace the `Thread.sleep(ms)` in `onMotion` with a latch wait, like the Activation-end pause already does (`pauseLatch`,
  `skipPause()`): `fxLatch.await(ms)`, and add `fun skipFx()` that releases it.
- `GameScreen`: when the 3D view is shown **and** the fx is the human's own (`!fx.byAi`) **and** it is a `Travel` (move, dash, retreat,
  charge), call `s.skipFx()` after a short beat (250 ms, enough to see the standee land). The next `PickAction` with the remaining movement then
  arrives at once.
- AI actions keep their full wait in 3D (the player needs time to follow them), and 2D keeps all waits (its animations use them).
- The game state, dice and AI choices do not depend on the wait (the KDoc of `endPauseMs` already promises this for pauses), so nothing in the
  engine changes but timing.

### C. A short glide in 3D (optional, recommended)
Until the HD-2D animation phase exists, let `TableRenderer.setModels` glide a standee that changed cell from its old to its new position over
`min(300 ms, fx.ms)` (straight line, or along `Motion.Travel.path` if available through `fx`). Small, self-contained, and it removes the
"teleport". **[decide]** include C here or leave it to the HD-2D animation phase.

## Tests
- Engine: `InteractiveSessionTest` (or a new `FxWaitTest`): `skipFx()` ends the wait of a human Travel at once, the next prompt arrives, and the
  game's log and state are identical to a run without the skip (same seed). AI motions ignore `skipFx` only if we decide so; otherwise the UI
  simply never calls it for them.
- PC app compile.
- Phone check: in 3D, move 6" with a model that has a split Move: the old area disappears at ✔, the remaining area appears within about a
  quarter second; Dash after a Move: same; AI moves in 3D still play at readable speed; 2D unchanged.

## Size
A: 30 min (after APP-18). B: 1-2 hours with the test. C: 1-2 hours. `[CODE]`.

## Proposed backlog items
- **APP-25** [CODE] (also SIM; after APP-18): 3D movement area stays after a move: hide move/dash/retreat overlays while an action plays,
  and `InteractiveSession.skipFx()` so the 3D view does not wait out an animation it does not show for the human's own moves; optional 300 ms
  standee glide: `docs/plans/2026-12-12-3d-move-area-lag.md`.
- **APP-26** [PHONE]: check APP-25 on the phone (steps in the plan).
