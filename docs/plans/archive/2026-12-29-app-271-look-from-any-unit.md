# APP-271: look from any unit's eyes, with a rangefinder (plan)

Written against 5c96342f (planning conversation). Read in the code, not run. No code changed.

**Model, size:** [Opus], about 45 min Active (APP-182, 203 and 257 took 28 to 31 min each), one pull request with two commits (engine, app), no gate. No book needed: Rulebook p.15 and p.16 were read for this plan.
**Order:** after APP-269, which is being built now (both change `LaunchedEffect(prompt)` in `GameScreen.kt`). APP-272 builds on it.
**Collisions checked (5c96342f):** APP-269 (being built, uncommitted in its worktree): `GameScreen.kt`, `Sidebar.kt`, the catalogs, ordered. APP-272: locked behind this one. APP-262, APP-263 (findings): 3D opening and `askNext`; nothing here asks the game. SIM-69 (finding): `Sight.blocker`, only called here. Open PRs 146 (APP-164) and 147 (APP-167): `GameScreen.kt`, `HudCamera.kt`, `HdBoard.kt`, `MoveDraw.kt`; they rebase on this work. APP-146: sprites only. Other unmerged branches that name an open ID and share files (SIM-70, SIM-68, APP-261, TEST-25, SCENARIOS-27, 28, 31, APP-264): each is that item's own merged work or names the ID in passing; nothing to order.

## Christian's request (2026-12-29)
Every deployed unit can switch to the first-person view with a button on its small status panel. The view always has a rangefinder that says the distance and what it points at. On a model, the player can tell which parts of it can be targeted.

## The rules
- **Line of Sight (Rulebook p.15):** any part of the target counts, except its base, its hands or feet, and anything carried by or attached to it, such as a weapon or banner. This is Christian's list. The book does not name bayonets in the rule (an example on p.19 says one does not count) nor candles; both are "carried by or attached to".
- **Measuring (p.15, p.16):** at any time; from base to base, or to the nearest part of what has no base.
- The engine already asks this: `Sight.BODY`, nine points, three each at the head (0.9 of the height), the torso (0.55) and the legs (0.2), none on the base, hands, feet or kit. **Line of Sight does not change here.**

## Today
- The Eye view (`EyeCamera`, `EyeOverlay`) opens only for the active model, in `Prompt.PickAction`, while a target or point is chosen (`eyeOffered`).
- The crosshair gives a distance only when out of range, or to the armed target. It never names anything, and `aim` returns null on a wall, smoke or the sky.

## Decided
- **Button:** "👁 View" in `HudStatPanel`, for every living unit on the table, yours, the enemy's and neutral, activated or not. Also in its full status, which is what the wide PC window shows instead of the small panel. Not where `TABLE_3D` is false. From the 2D map it switches to 3D.
- **When:** wherever the small panel shows (`statFits`: picking a unit, your Activation, the opponent's turn). Not during deployment.
- **Only a look:** it spends nothing, picks nothing and never fires. A tap centres the view on that spot.
- **Closing:** ⤢ at the top right, as now; Back and Esc too. It goes back to the table, or the 2D map if it came from there, with the panel still open. It also closes when a prompt needs an answer, targets are chosen, or its model goes Out of Action or leaves the table. It stays open while the opponent acts, and follows its model if that moves.
- **Rangefinder, in this view and in the aiming Eye view, always on:** one plate under the crosshair, at most three lines.
  1. What it is and how far: `Trench Pilgrim · 11.4"`, `Sandbags · 6.2"`, `Ground · 8.0"`, `Smoke · 5.1"`, `Open sky` (no distance).
  2. On a model: `Line of Sight: full`, `partial` or `none`, and `In Cover` when it is.
  3. On a model: `Head ✔ · Torso ✔ · Legs ✖`. ✔ when any of that height's three points is seen.
- On that model the nine points are drawn as small dots: green where seen, grey where hidden. With no Line of Sight all are grey.
- While aiming, the out-of-range message (APP-203) stays, in the plate's first line in amber.
- The names of the parts are for people; for beasts "Torso" and "Legs" are the same heights. APP-272 gives each figure its real parts.

## Steps, commit 1: engine
1. **`play/Rangefinder.kt`**, pure: from `ModelView`s and the `Board`, never `GameState` (the view is open while the game thread runs).
   - `EyeCamera.of(m: ModelView, board, towards)`: eyes as `eyeOf`, with `m.lift`; starts on the nearest enemy of `m`, by its own side, neutral included.
   - `read(eye, looker, models, board): Reading`: the nearest picture under the middle of the screen, friends too, when the rules see that model or the ray reaches its picture (`pick`'s test); else what the ray meets.
   - `Reading`: `Unit(id, inches, view, cover, parts, points)`, `Ground(cell, inches)`, `Terrain(cell, look or terrain, inches)`, `Smoke(cell, inches)`, `Sky`.
   - Distances: `measure(TapeEnd, TapeEnd)` to a model and to the ground (the cell's centre, as firing measures it); `Geometry.baseToCell` to terrain and smoke.
   - Sight: `Sight.showing` for the points, `viewCached` and `coverCached` for the rest. A piece the target is seen over (`Showing.over`) counts as seen.
   - A cover obstacle the ray lands on top of is terrain, not ground.
2. **Names:** `TerrainNames.of(board, cell)`: from `Look`, else `Terrain` (wall, lava, water, wire and so on), a landmark by its own name. Reuse the `piece.*` keys that fit, add the missing ones in en and es.

## Steps, commit 2: app
1. **State** (`GameScreen.kt`): `lookFrom: Int?` beside `eyeCam`. `eyeNow` is the camera when aiming is offered as now, or when `lookFrom` is set. Every use of `eyeNow` that aims or fires (`crossSpot`, `shoot`, `eyeSight`, `fireCross`, `cancel`) asks for the aiming view only. `target(null)`, `LaunchedEffect(prompt)` and `LaunchedEffect(eyeOffered)` set `eyeCam = null` today: they must not close a look that may stay.
2. **Whose eyes:** `HdBoard.kt` ~660 hides `view.activeId`; pass the looking model's id instead, there and in `EyeOverlay` where it means "not the eyes looking". The eye moves with its model (`FxPose`) or, if that shakes, jumps when the move ends.
3. **Own cover:** `leftOut` already follows the camera's `base` and `feet`. The target's own cover and scatter (`aimedAt`) go only when the crosshair has rested 300 ms on a seen model, since they rebuild the table; give `aimedAt` a form that takes `ModelView`s.
4. **Panel:** the button in `HudStatPanel`, wide and tall layouts, tag `stats.eye`; and in `ModelSheet` and the wide window's unit sheet (`Sidebar.kt` ~910), closing the full status when tapped. While looking, the small panel hides and comes back after.
5. **Plate:** `drawAimAt` (`HudTargets.kt`) becomes the plate and the dots. Read again only when the camera or `view` changes. It must not cover 🎯 Fire, the target row or the note, in portrait too.
6. **Keyboard:** V looks from the unit whose panel is open, and back; add it to the Keys sheet.

## Tests
- `RangefinderTest`: base to base in the open, across a height and on a deck, equal to `GameState.apart`; ground equal to `toPoint`; a wall, smoke, a landmark, the sky and off the table; a friend and an enemy; the nearer of two in line. Behind a 1" obstacle: legs hidden, head and torso seen, partial, in Cover (p.15, p.19). Behind a wall: none, no part seen. Looked over from its own sandbags: seen.
- For 500 random pairs on two tables, the view and Cover equal `GameState.view` and `inCover`, looking from any side's model. A model on the Dragon's back too.
- `TerrainNames`: every `Look` and `Terrain` has a name in both languages. `TwoLanguagesTest`.
- App: the button shows for an enemy, an activated and a Down unit, not in deployment; a look in the opponent's turn stays through an action and closes at a question; the aiming view fires as before (`CrosshairTest`, `TargetRowTest`, `TappedModelTest`).
- `--quick --focus`, `:app:compileDebugKotlin`, `:app:compileKotlinWasmJs`, `:app:testAndroidHostTest`, CI. Screenshots of the plate on a model, on terrain and on the sky, in landscape and portrait.

**07:** smoke step 17: one sentence, from a unit's panel 👁 looks from its eyes, and the plate names what is under the crosshair, its distance and the parts seen. No B test.

Commits: `SIM: APP-271 what a model looks at, how far it is and which parts show`, `APP: APP-271 look from any unit's eyes, with a rangefinder`

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-29T10:43:49-05:00 | 2026-12-29T11:13:57-05:00 | 30m | 743d97d0, 45763c8c | done; stale check: small drift |

Started 2026-12-29T10:43:49-05:00 · Resolved 2026-12-29T11:13:57-05:00 · Elapsed 30m · Active 30m

## Outcome (2026-12-29)

**Intent.** Look from the eyes of any unit on the table, yours or not, at any moment of the match, and always read in the Eye view what is under the crosshair, how far it is and which parts of a model are seen.

**Applied solution.** Engine (743d97d0): `Rangefinder.read` gives a `Reading` (`Model`, `Ground`, `Terrain`, `Smoke`, `Sky`) from an `EyeCamera`; `TerrainNames` names the piece; `EyeCamera` has `of`, `from` and `aimedAt` for any `ModelView`. App (45763c8c): 👁 View on the small panel, the full status and the wide window's unit sheet; `plateLines` and `drawAimAt` write the plate; V on the keyboard looks and comes back. Tests: `RangefinderTest` (12), `LookFromUnitTest` (3), `CrosshairTest` (2 more). Seen on the emulator, portrait and landscape: a friend behind boxes, terrain, the sky, and the plate while aiming, clear of the target row.

**Differs from the plan.**
- `Reading.Model`, not `Unit`, which would hide Kotlin's own.
- A figure drawn as a coloured shape through a wall is not what the crosshair is on: the plate names the wall. "Line of Sight: none" is for a model whose picture the crosshair reaches while none of its nine points is seen.
- A unit that moves while you look from it: the eyes stay until the move ends, then jump, so the table is not built anew at each step.
- `SelectionTest` taps an enemy that no button of the open panel covers: in landscape the new button stands where it tapped.

**For APP-272 and APP-275.** `eyeNow` in `GameScreen` is still only the aiming view; a look is `lookFrom` and `lookCam`, and `eyeDrawn` is whichever shows. While looking only V, Esc and Space work (`onKey`). The dots are `drawBodyPoints` in `HudTargets.kt`, given by `Reading.Model.points`.

**Left out.** Nothing. **Phone test:** none; smoke step 17 of 07 says it.
