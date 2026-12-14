# 3D → 2D switch replays the last animation; lock the view switch while an action plays (plan)

> Status (2026-12-14, DOCS-6): done (APP-18, 118c5f8) before `08-solved.md` existed; the write-up is in `docs/fixed-bugs.md`. Kept as history; nothing to run.

Written against commit 93d6698 (2026-12-12). No code changed. Lane: APP (bug fix, `GameScreen.kt` and `Board.kt`; no engine change).
Shares the "an action is playing" state with the 3D movement-area plan (`2026-12-12-3d-move-area-lag.md`): do them together or this one first.

## Cause (read from the code)
1. Each move or attack arrives through `s.fxListener` (`GameScreen.kt:69`): `snap = Snap(p, v, …); fx = f`. **Nothing ever sets `fx` back to
   null** except a new session (line 65). The game thread just sleeps `fx.ms` (`InteractiveSession.kt:~563`), it does not wait for the UI.
2. The 3D pane `HdBoardPane` takes no `fx` (its KDoc: "Not yet here: animations"), so while in 3D the last `fx` sits unused in state.
3. Tapping **2D** (`hd = !hd`, line 381) composes a **new** `BoardPane`. Its `progress = remember { Animatable(1f) }` is fresh, and
   `LaunchedEffect(fx?.id)` (Board.kt:635 and the camera follow at :693) runs for the stale `fx`: `progress.snapTo(0f)` and the animation and
   camera swing play again. The same happens on any other recomposition that recreates `BoardPane` (e.g. a change of the `board` key).
4. Nothing stops the switch mid-action today, so switching during an AI move replays half of it in 2D or drops it in 3D.

## Fix

### A. An action has a start time and an end (GameScreen)
Replace `var fx: Fx?` with a small holder:
```kotlin
private class FxPlay(val fx: Fx, val startedAt: Long /* SystemClock.uptimeMillis() */) {
    fun elapsed(now: Long) = (now - startedAt).coerceAtLeast(0)
    fun running(now: Long) = elapsed(now) < fx.ms
}
var play by remember { mutableStateOf<FxPlay?>(null) }
```
- `fxListener` sets `play = FxPlay(f, uptimeMillis())`.
- `LaunchedEffect(play?.fx?.id) { val p = play ?: return@…; delay(p.fx.ms.toLong()); if (play === p) play = null }`: **the animation is
  consumed**. After it ends nothing can replay it.
- `val acting = play != null` is the one "an action is playing" flag (used by B and by the movement-area plan).
- `BoardPane(fx = play?.fx, fxStart = play?.startedAt, …)`.

### B. BoardPane resumes instead of restarting (Board.kt)
- New parameter `fxStart: Long?`. In `LaunchedEffect(fx?.id)`: start at `f0 = elapsed / fx.ms`, `progress.snapTo(f0)`, animate the rest
  (`tween(fx.ms - elapsed)`); skip entirely when `f0 >= 1`. The camera follow runs only when `f0 < 0.25` (a pane that appears late jumps to the end
  framing, no swing).
- This makes the board safe on any recomposition, not just the view switch. With A, a finished action reaches the board as `fx = null`.

### C. Lock the view switch while an action plays
- The **2D / 3D** button (`GameScreen.kt:381`) is disabled while `acting`: drawn dimmed, with a thin progress ring for the time left.
- A tap while locked **queues** the switch: `pendingSwitch = true`, the button shows "⏳", and the switch happens when `play` becomes null.
  **[decide]** queue (recommended: the tap is not lost, nothing breaks) or ignore the tap.
- "Actions playing" = any `Fx` (Travel: move/dash/charge/retreat; Strike: shoot/fight; Special: casts and ACTIONs; Activate for the AI's
  1.8 s activation hold). Also lock while a dice roll animation is on screen if `DiceUi` has one running (check `DiceUi.kt`; it reads `RollEvent`s).
- Not locked: the end-of-Activation toast (`endNote`), the AI thinking between actions, any prompt. The player may switch then.
- The ⟲ ⟳ turn buttons stay usable while acting: they only move the 3D camera (no state).

### D. Same idea in 3D, later
When 3D gets animations (HD-2D later phase), `HdBoardPane` takes the same `fx` + `fxStart` and follows the same resume rule, so switching
either way is safe by construction.

## Tests
- No Compose UI tests in the app today (`BUILD-7` undecided), so: move the arithmetic of B into the engine side or a pure app helper,
  `fun fxResume(ms: Int, elapsed: Long): Float?` (null = done), with JVM unit tests: 0 → 0f, half → 0.5f, ≥ ms → null.
- PC app compile.
- Phone check (backlog item below): (1) Move a model in 3D, wait 3 s, tap 2D: no animation, no camera swing. (2) Tap 2D during your own move:
  the button is dimmed, the switch happens when the move ends. (3) During an AI turn the button unlocks between actions. (4) Undo and Restart
  still show the right state in both views.

## Size
About 2 hours. `[CODE]`.

## Proposed backlog items
- **APP-18** [CODE]: fix the 3D → 2D switch replaying the last animation (stale `fx`, never cleared) and lock the 2D/3D button while an action
  plays, a tap while locked queues the switch: `docs/plans/2026-12-12-view-switch-replay-and-lock.md`.
- **APP-19** [PHONE]: check APP-18 on the phone (steps in the plan).
