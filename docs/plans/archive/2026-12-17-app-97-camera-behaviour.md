# APP-97, APP-101, APP-98, APP-99, APP-100, APP-102: camera behaviour, see-through, Eye view for every ranged attack (plan)

Written against commit 3fbf1b8 (2026-12-17, Team account). No code changed.

**Lane / model / size:** all [THREAD] [Opus] (3D camera and the terrain shader), 4-6 h, two or three sessions in the order of the steps. After the APP-80 plan (APP-87 sets the camera row): ordered, not locked. APP-13's code is done (only its phone check is left), so APP-99 and APP-102 build on it.

**Decided (Christian, 2026-12-17, Match screen review):**
- No two-thumb rotation. A tap on the middle of the left or right edge (not the corners) turns the map 22.5° that way. A model under the tap wins: the camera centres on it.
- A tap on a model centres the camera on it, unless the player is targeting it.
- When the active player changes, zoom in on a model that can activate (the turn passed) or on the model a pending decision affects.
- A long-range shot: zoom in on the shooter, then follow the projectile until it hits or misses.
- A followed unit behind terrain shows clearly (today tinted and blurry) and the see-through area is larger; terrain hiding the active model's target turns see-through too; the same while following a projectile.
- The first-person (Eye view) option for every ranged attack, not only for actions that target terrain.

**Readings taken (tell Christian):** "long range" = a target more than 12" away (the follow only plays for those; Options > Follow the shot still applies). The edge zones are the middle third of the screen's height, 12% of its width on each side.

## Today (3fbf1b8)
Gestures: `HdBoardPane` ~271-305 (pan, pinch, APP-46 two-finger twist and thumb turn). Camera moves: `glide(toX, toZ, toZoom, ms)` ~182, `frame(shot)` ~210. Model picking: `TableSprites.pick`. See-through: `TableRenderer.updateCut` ~660 with `FocusSet.of` (engine `play/FocusSet.kt`: action, armed target, aimed cell, preview; radius `FocusSet.radius(baseMm)`, `MIN_R`/`MAX_R`/`MARGIN`); hidden models also get a tinted silhouette (`TableRenderer.kt` ~525) and the miniature blur. Follow camera: `TableRenderer.followShot` ~749 for point shots (`ShotFlight`, `ShotPath`). Eye view: `play/EyeCamera.kt`, `EyeOverlay` (`HdBoard.kt` ~499), the 👁 button only while aiming a point ACTION.

## Steps
1. **APP-97** Remove the twist and the thumb turn. Edge taps: in the tap handler, before anything else, pick a model (`TableSprites.pick`); if none and the tap is in an edge zone, glide the yaw ±22.5° about the current centre (300 ms). The 45° snap (APP-22) is dropped with this.
2. **APP-101** A tap that picks a model glides the centre to it (zoom kept), then does what the tap did before (preview, sheet, confirm marker of APP-82), except while an attack, charge or spell is armed and the model is a target.
3. **APP-98** `play/CameraFocus.kt` (engine, pure): `focusOf(prompt, view): Int?`: for `PickModel` after the side changed, the candidate nearest the current centre; for a decision prompt (`EvadeChoice`, `SpendOnInjury`, `MeatShield`, `ChooseCell`, … every prompt carrying a model) the model it affects. The app glides to it with a medium zoom when the prompt arrives and the side or the prompt kind changed.
4. **APP-99** Every ranged attack Fx with a target over 12" away: glide to the shooter (400 ms), then `followShot` along a `ShotPath` to the target (or its miss point), as for point shots; skip with a tap.
5. **APP-100** For focus models the cut opens instead of the silhouette: no tint and no miniature blur on a model inside an open cut. Larger cut: `FocusSet.MARGIN` and `MIN_R` raised (start ×1.6, tune on the emulator), the target of the armed action and, during `PickAction`, the target card's model always in the focus set; the followed shell's position is a focus point while following.
6. **APP-102** While choosing the target of a Shoot ACTION, 👁 switches to the shooter's eyes; a tap on an enemy picture in the eye view arms it (the same target card, ✔ / ✕); walls aim at nothing.

## Tests
Engine: `CameraFocusTest` (each prompt kind gives its model); `FocusSetTest` (the larger radius, the target included); `EyeCameraTest` gains picking a model. App compile and app tests; the quick suite and the slow classes (FocusSet is engine). 07: smoke check step 16 (camera) rewritten for edge taps and tap to centre; phone check APP-13 phase 6 still stands.

Commits: one per ID.

## Amendment (2026-12-17, APP-99)
Christian confirmed the reading (2026-12-17): "long range" for following the shot is a target more than 12" away.

## Amendment (2026-12-18, APP-127)
Written against commit d489573 by the planner. APP-127 to APP-129 (backlog, placed above this item) remove the gold chevrons and the ▶ confirm marker over the model: a model that can activate has its base filled, and ▶ Activate moves into the action bar while a model is previewed. For APP-101, step 2's "confirm marker of APP-82" now reads "the pick bar's ▶ Activate of APP-129"; the glide is unchanged. Nothing else in this plan changes.

## Amendment (2026-12-19, plans audit)
Written by the planner against f8a83db, with Christian's approval (plans audit, `docs/plans/2026-12-19-plans-audit.md`). No session yet. APP-141 (backlog, ranked above) adds `CameraDirector.aimTurn`, which picks one of `TableCamera.STEPS` (8) turns when a target is armed (`docs/plans/2026-12-18-app-130-dice-colours-and-hud-panels.md`, "Amendment (2026-12-19, APP-150 planning: framing the target)"). If step 1's 22.5° edge taps change `STEPS` to 16, `aimTurn` searches 16 turns and its `CameraDirectorTest` cases follow; say which in the Outcome. APP-98, APP-99 and APP-101 call APP-141's point `framing`, not the old box.

## Execution log (APP-97)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-20T00:36:25-05:00 | 2026-12-20T00:38:32-05:00 | 2m | PR 111 | done |

Started 2026-12-20T00:36:25-05:00 · Resolved 2026-12-20T00:38:32-05:00 · Elapsed 2m · Active 2m

## Execution log (APP-101)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-20T00:38:32-05:00 | 2026-12-20T00:40:13-05:00 | 1m | PR 112 | done |

Started 2026-12-20T00:38:32-05:00 · Resolved 2026-12-20T00:40:13-05:00 · Elapsed 1m · Active 1m

## Execution log (APP-98)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-20T00:40:23-05:00 | 2026-12-20T00:42:57-05:00 | 2m | PR 113 | done |

Started 2026-12-20T00:40:23-05:00 · Resolved 2026-12-20T00:42:57-05:00 · Elapsed 2m · Active 2m

## Execution log (APP-99)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-20T00:42:57-05:00 | 2026-12-20T00:45:31-05:00 | 2m | PR 114 | done |

Started 2026-12-20T00:42:57-05:00 · Resolved 2026-12-20T00:45:31-05:00 · Elapsed 2m · Active 2m

## Execution log (APP-100)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-20T00:46:12-05:00 | 2026-12-20T00:49:55-05:00 | 3m | PR 115 | done |

Started 2026-12-20T00:46:12-05:00 · Resolved 2026-12-20T00:49:55-05:00 · Elapsed 3m · Active 3m

## Execution log (APP-102)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-20T02:01:37-05:00 | 2026-12-20T02:08:00-05:00 | 6m | PR 117 | done; stale check: small drift |

Started 2026-12-20T02:01:37-05:00 · Resolved 2026-12-20T02:08:00-05:00 · Elapsed 6m · Active 6m

## Outcome (2026-12-20, APP-97)
**Intent.** A tap on the middle of the left or right edge turns the 3D map 22.5°; no two-finger or two-thumb turn.

**Applied solution.** `TableCamera.STEPS` is 16 (22.5° each) and `TableCamera.edgeTurn` says whether a tap is on an edge (12% of the width, the middle third of the height). `HdBoardPane`'s tap handler turns the view 300 ms when no model or ghost is under the finger, before the tap does anything else. Removed: `twisted`, `thumbed`, `settled`, `thumbGrip` and their constants, and the rotation in the pan and pinch gesture. `aimTurn` (APP-141) searches 16 turns. Tests: `TableViewTest` (edge zones, steps), the twist test removed from `MovePaceTest`.

**Differs from the plan.** "That way" is read as: the right edge turns as the Classic layout's ⟳ does, the left edge as ⟲. Those two buttons still turn 45° (two steps). That a model wins over the edge is not covered by a test.

**Left out.** Centring on the model under an edge tap is APP-101 (backlog).

**Phone test.** 07 smoke step 16 and "Touch: moving models" step 6 reworded, step 7 (two thumbs) removed.

## Outcome (2026-12-20, APP-101)
**Intent.** A tap on a model centres the camera on it, unless the player is targeting it.

**Applied solution.** `GameScreen.tapMap` does what the tap did before, then, when `centresOn` allows it, sends the camera to the model (`CameraCtl.centre`), in 2D and 3D; `TableCamera.centring` keeps the zoom and the turn and centres in the part of the screen the HUD leaves free. Not while an action plays, its dice roll, the pause after an Activation runs or a point is being aimed at. Tests: `TableViewTest`, `TappedModelTest`.

**Differs from the plan.** The plan glides first and then does what the tap did. For a unit you tap to preview, that would have replaced the centring at once with the preview's framing (the unit and all its targets), so a unit tapped on the map is centred on, zoom kept, and only a unit picked from a list is framed with its targets.

**Left out.** Nothing. Not checked on a device.

**Phone test.** 07 smoke step 16 reworded.

## Outcome (2026-12-20, APP-98)
**Intent.** When the active player changes, the camera zooms on a model that can activate, or on the model a pending decision affects.

**Applied solution.** `CameraFocus` (engine, pure): `focusOf` gives the model of every prompt (its `when` has no `else`, so a new prompt must say which), the candidate nearest the view for a choice of models; `moves` says when the camera goes: for `PickModel` once the opponent has acted, for a decision when it is of another kind than the last question. `GameScreen` sends the camera there once no action is playing (`CameraCtl.show`, `CameraDirector.forPrompt`: 5" round the model), in 2D and 3D, in what the HUD leaves free. Tests: `CameraFocusTest`.

**Differs from the plan.** `focusOf` takes the view's centre, which "nearest" needs. A card with no model in it (`Choose`) and the questions about a whole side leave the camera where it is. "Camera follows the action" off turns this off too.

**Left out.** Nothing. When the camera moves in a running match has no test; the rule (`moves`) does. Not checked on a device.

**Phone test.** 07 smoke step 16 reworded.

## Outcome (2026-12-20, APP-99)
**Intent.** A shot at a target over 12" away zooms on the shooter, then follows the projectile until it hits or misses.

**Applied solution.** `Projectiles.isLong` (over 12" base to base) and `longFlight` (the path, clear of walls, to the target or to where a miss stops, and when it lands); `HdBoardPane` (`followFx`) glides to the shooter in 400 ms while the dice roll, then flies with the projectile (`TableRenderer.followShot`), and shows both models when it ends; a tap skips it. `followsLong` reads Options > Follow the shot, whose note now says so in English and Spanish. Tests: `ProjectilesTest`, `TappedModelTest`.

**Differs from the plan.** The setting keeps its default, "From Eye view": long shots are followed only when fired from the Eye view, until the player sets it to Always. Always follows the opponent's long shots too ("every ranged attack"). A shot at a point keeps its own follow at any range (APP-13). The 2D map has no follow: it frames both models (APP-141).

**Left out.** Nothing. The flight itself has no screen test. Not checked on a device.

**Phone test.** 07 smoke step 7 reworded.

## Outcome (2026-12-20, APP-100)
**Intent.** A followed or targeted model behind terrain shows clearly, through a larger see-through area.

**Applied solution.** `FocusSet.GROW` (1.6) widens `MIN_R` and `MARGIN`; `isHidden` still goes by the model's own size, so the same models count as hidden. In `TableRenderer` the terrain in the middle of an open cut goes entirely (`OPEN`; the shader kept 30%), the silhouette of a model in the cut fades out (`thinGhosts`) and so does the miniature blur (`setBlur`), and the projectile the camera follows is a focus point (`FocusSet.flying`). Tests: `FocusSetTest`.

**Differs from the plan.** The blur is one setting for the whole view, so it goes for the whole table while a cut is open, not only on the model. The armed target was already in the focus set. The shader is unchanged: the app passes it a larger `cut`.

**Left out.** The tuning on the emulator (step 5): the 1.6 and the full opening are the plan's starting values, not yet seen on a screen. The dials are `FocusSet.GROW` and `TableRenderer.OPEN`.

**Phone test.** 07 "APP-54" step 6 reworded.

## Outcome (2026-12-20, APP-102)
**Intent.** The Eye view for every ranged attack, not only for actions that target a point.

**Applied solution.** `EyeCamera.pick` (engine) gives the model whose picture is under a tap in the Eye view, also from 20 dp beside a small far one; a picture behind a wall, smoke or higher ground is not picked. `EyeCamera.lookingAt` a model puts the crosshair on its body. In `GameScreen`, 👁 (⤢ to come back) shows at the top centre while Attacks picks a target or a shot is armed (`aimsShot`), in both layouts; from 2D it switches to 3D. `EyeOverlay` rings the models the shooter can take and the armed one; a tap arms one (`eyeOption`: the weapon already chosen when it can reach it) and the same target card confirms it. A shot made there counts as fired from the Eye view for Options > Follow the shot. Tests: `EyeCameraTest`, `TargetPickTest`.

**Differs from the plan.** "Every ranged attack" is every Shoot ACTION, as step 6 says: a spell's target is still picked on the table.

**Left out.** Nothing. Not checked on a device.

**Phone test.** 07 smoke step 17 reworded.
