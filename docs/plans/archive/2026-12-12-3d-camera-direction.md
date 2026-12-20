# 3D view: the camera follows actions and frames targets, as the 2D map does (plan)

Written against commit 8edf803 (2026-12-12). No code changed. Lane: APP (`HdBoard.kt`, `Board.kt`, `GameScreen.kt`), with a small engine part
(`play/`). Depends on APP-18 (`FxPlay` with a start time). Goes well before or with `2026-12-12-3d-animations.md`.

## Today (checked on 8edf803)
**2D (`BoardPane`, `Board.kt:~665-731`)** moves its camera (centre + zoom, animated with `moveCam`) in five cases:
| Case | Trigger | Framing |
|---|---|---|
| Follow an action | `LaunchedEffect(fx?.id)` | Travel: the destination, zoomed to fit start and end; Strike/Special with a target: the middle of both, zoomed to fit; self ACTION or Activate: the model at zoom 2.2; over `min(450, ms/2)` ms |
| Aim | `LaunchedEffect(armedTarget)` | Middle of attacker and target, both on screen, 350 ms |
| Preview a unit | `LaunchedEffect(previewId)` + `previewFocus` | The unit and every enemy it could target, 400 ms |
| Move / Dash pressed | `cam.send("focus", radius)` | The active model, zoomed to its reach, 350 ms |
| − + ⤢ | `cam.send` | Animated 200-300 ms |

**3D (`HdBoardPane`, `HdBoard.kt:~97-108`)** handles only `cam.send`: in/out/fit/focus **jump** (no animation; focus ignores the radius
and uses zoom 2.6); only the ⟲ ⟳ turn is animated. It is never given `fx` or `previewFocus`, so **following actions, framing the aim and
framing a preview do not happen at all**.

## Design
One set of framing rules for both views, computed in the engine; each view turns a framing into its own camera and animates to it.

### 1. `play/CameraDirector.kt` (engine, pure)
```kotlin
/** What the camera should show: a box on the table (inches), how long to get there, and whether it is worth moving at all. */
data class Shot(val cx: Double, val cz: Double, val halfW: Double, val halfH: Double, val ms: Int)
object CameraDirector {
    fun forFx(fx: Fx, view: ViewState): Shot?            // the 2D "follow" table above, unchanged
    fun forAim(attacker: ModelView, target: ModelView): Shot
    fun forPreview(points: List<Pos>): Shot?
    fun forFocus(active: ModelView, radius: Float): Shot
}
```
- Lift the numbers from `Board.kt` as they are (margins 2.5", zoom 2.2 for a single model as a box of about ±2.5", 450 ms cap). 2D then calls
  `CameraDirector` and converts a `Shot` with its existing `zoomFor`, so **2D behaves exactly as now** (check: same centre and zoom for a set
  of motions in a test, numbers copied from the current code first).
- `CameraDirectorTest`: Travel frames start and end; a Strike frames both models; a self ACTION frames one model; a preview frames all
  points; a missing model gives null (no move).

### 2. `TableCamera.framing(shot, w, h)` (engine)
- The 3D camera that shows the box: `targetX/Z = shot.cx/cz`, the current `turn` kept, and the **zoom found by projecting the box's four
  corners (at ground height, plus the tallest standee on them) and fitting them inside the screen with a margin**, by bisection on `zoom`
  between `MIN_ZOOM` and `MAX_ZOOM` (a dozen steps; perspective makes a closed form messy). Clamp at `MAX_ZOOM` for a single model.
- `TableViewTest`: the four corners of the shot project inside the screen for every turn (8 with the 45° plan); a smaller box gives a larger zoom.

### 3. `HdBoardPane` animates its camera
- New parameters: `fx`, `fxStart`, `previewId`, `previewFocus` (`armedTarget` is already passed).
- The same four `LaunchedEffect`s as 2D, each computing a `Shot` from `CameraDirector` and calling `glide(tc.framing(shot, w, h), shot.ms)`.
- `glide`: one `Animatable(0f→1f)` that interpolates `targetX`, `targetZ` and `zoom` (zoom in log space so zooming feels even) from the camera
  at the start; launching a new glide cancels the old one. `turn`/`spinDeg` untouched (the turn animation keeps working alongside).
- `cam.send` in/out/fit/focus also glide (200-350 ms) instead of jumping; focus uses the reach radius as 2D does.
- **Panning and pinching cancel the glide.** The player's hand wins; the next action or aim moves the camera again. Same rule added to 2D
  (today a drag during `moveCam` fights the animation).
- Resume rule (APP-18): a pane that appears in the middle of an action (view switch) does not glide; it starts at the action's framing.

### 4. Options
- Options > In a match > **"Camera follows the action"** (on by default), for both views: off keeps aim and preview framing (the player asked
  for those by tapping) but skips the automatic follow of each move and attack, including the AI's.

### 5. Optional later: look round walls
If a framed target is hidden behind a tall piece from the current turn (test: `TableSprites.pick` at the target's projected point hits
something else), glide to the nearest 45° turn that sees both models. Off by default; listed as a follow-up item, not part of this change.

## Sizes
| Step | Days |
|---|---|
| `CameraDirector` + tests, 2D switched to it with no change in behaviour | 0.5 |
| `TableCamera.framing` + tests | 0.25-0.5 |
| `HdBoardPane` glides (follow, aim, preview, focus, − + ⤢), gestures cancel, the Options switch | 0.5-1 |
About 1.5-2 days, `[CODE]` in two sessions (engine, then app).

## Proposed backlog items
- **APP-32** [CODE] (also SIM; after APP-18): 3D camera direction: `play/CameraDirector.kt` shared by 2D and 3D (+ `CameraDirectorTest`),
  `TableCamera.framing`, 3D glides for following actions, aiming, previews, focus and − + ⤢; a drag or pinch cancels a glide (both views);
  Options "Camera follows the action": `docs/plans/2026-12-12-3d-camera-direction.md`.
- **APP-33** [PHONE]: check APP-32 on the phone: the 3D camera follows your moves and the AI's attacks, frames the aim and a previewed unit,
  stops when you drag, and 2D behaves as before.
- **APP-34** [TEAM] (optional): the 3D camera turns to the nearest 45° view that sees both models when the target is hidden.

## Amendment (2026-12-17, code)
**Recommended model:** [Opus]. Christian (2026-12-17): every plan states the model to start it with; the tag on its 03 line.

## Amendment (2026-12-19, plans audit)
APP-32 (this plan's main item) is done (`docs/fixed-bugs.md`). APP-34 (optional, "turn to the nearest 45° view that sees both models when the target is hidden") is dropped at Christian's request (2026-12-19, `docs/plans/2026-12-19-plans-audit.md`): APP-141 (backlog) turns the 3D view at aim time to the eighth that lays the shooter and the target side by side (`CameraDirector.aimTurn`), and APP-100 (backlog) opens a larger see-through cut round followed and targeted models behind terrain. APP-34 is removed from 03 without an 08 entry (nothing was built). The plan moves to `docs/plans/archive/`.
