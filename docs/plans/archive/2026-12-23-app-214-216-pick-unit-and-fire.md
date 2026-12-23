# APP-214, APP-216: pick a unit from beside it, fire at the point you look at (plan)

Written against 0026d0c (main, 2026-12-23, the planner). No code changed.

**Lane, model, size:** two threads. APP-214 [THREAD] [Sonnet], 60-90 min. APP-216 [THREAD] [Opus], about 2 h, after APP-203 (it needs its `EyeCamera.aim`) and APP-193 (finding).

## Christian's findings (2026-12-23)
- "when chosing which unit to activate, hide orange cells under models, also add left and right arrows nect to the model (as UI elements) to cycle the unit to activate"
- "add the activate button under below the model (as UI element) to activate."
- "when point aiming at the scenario with a weapon/spell that can add a fire button to get the 3d point and shoot there (allow only if in range of ranged action)"

## APP-214: choosing the unit
Today: `GameScreen.kt` ~794 paints each candidate's cell (`Overlay.CANDIDATE`), ▶ Activate is in the bar (APP-129) and only Tab cycles units (`nextModel`, ~959).
1. No cells for `Prompt.PickModel`, in 2D and 3D. The filled bases (APP-127) already show who can activate. `Prompt.StrayShot` and point aiming keep theirs.
2. `PickMarks` (new, commonMain, over the table; both layouts): ‹ and › at the two sides of the previewed model and ▶ Activate under it. Each takes touches over 48 dp. With one candidate there are no arrows.
3. **Order:** left to right as the screen shows them when the choice opens, then fixed for that choice, so › always goes on and comes round. `nextModel(step)` serves the arrows and Tab.
4. A step previews the next unit and brings it into view, as a tap does today (reach, stat panel, camera).
5. **Place:** from `focusCtl.project` in a `snapshotFlow`, as `sideFor` (~1087) does, so they follow a pan, a zoom and a turn. A pure function `HudLayout.pickMarks(rect, screen, panels)` keeps them on the screen and off the panels: Activate goes above the model when there is no room below, an arrow moves in along the edge. They hide while a finger drags or the camera moves, during an action, a pause or an open sheet.
6. The bar keeps ⓘ. Its ▶ Activate shows only while the model is off the screen. A second tap on the model and Enter still activate.
7. Tests: `HudLayoutTest` for `pickMarks` (each edge and corner, both orientations, every panel); `SelectionTest`: no candidate cell, › goes round all and back, ‹ undoes it, Activate starts the one previewed, in 2D and with the 3D table's projection faked. 07, smoke steps 4 and 14.

## APP-216: Fire at a point
Today (APP-182): Attack, "A point", tap the ground, then ✔; in the Eye view the crosshair is not used, only the tap. And `pointWeapons` (`InteractiveSession.kt` ~1485) offers "A point" only while the weapon also has an enemy to shoot, since `canShootPoint` asks `legalActions` for a Shoot; the Rulebook (p.24, BLAST) lets it target "a visible point on the battlefield", enemy or no enemy.
8. **Engine, failing test first:** a Grenade Launcher with no enemy in range or sight is offered "A point" and can shoot one. Pull the "may this model take a Shoot ACTION with this weapon now" test out of `legalActions` (`GameTurns.kt` ~455-475) into one function that both use; `canShootPoint` and `pointWeapons` ask that, not the list. The Attack button then shows for a point alone. Who may shoot, engaged models and one-shot weapons stay as they are, each with a case. The AI's `pointShots` does not change.
9. (APP-221, a quick fix in 06, comes first: it offers the Eye view with no target to take.) **Fire in the Eye view:** with a point weapon, Burning Inferno or Rend the World picked, a round 🎯 Fire button at the lower right, clear of the row. It takes the point under the crosshair (`EyeCamera.aim`, the 3D point with its level) through `pointWays` and shoots at once.
10. **Lit only when it can be done:** in range, in Line of Sight, free ground. Otherwise greyed, and a tap says the engine's reason ("out of range", "no line of sight"). It is asked as the view comes to rest, not at each frame. Several ways (Sin Markers): it uses the one chosen in the row, else the cheapest, and shows the cost.
11. **An enemy under the crosshair:** the weapon targets it as an enemy when it can (the engine refuses a point where a model stands).
12. **In the table view,** 2D and 3D, the same Fire button stands beside the aimed point once one is tapped, placed as in APP-214. ✔ in the row still works. `Enter` fires.
13. Tests: `PointTargetSessionTest` for step 8; `EyeCameraTest`: the point fired at is the one under the crosshair, on the ground, on a roof and on a deck; `TargetRowTest`: lit, greyed with its reason, one shot for a double tap. A picture at 411 x 891 and 891 x 411. 07, smoke step 17.

Commits: `APP: APP-214 choose the unit from beside it`, `SIM: APP-216 a BLAST weapon can target a point with no enemy in sight`, `APP: APP-216 Fire at the point under the crosshair`.

## Execution log (APP-214)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 (cloud) | 2026-12-23T12:07-05:00 | 2026-12-23T12:31-05:00 | 0h 24m | `APP: APP-214 choose the unit from beside it` | wait: CI |
| 2 (cloud) | 2026-12-23T13:03-05:00 | 2026-12-23T13:58-05:00 | 0h 55m | `APP: APP-214` two test fix commits; `DOCS:` close-out | fix: CI 51396079978, 51405528643; done |

Started 2026-12-23T12:07-05:00 · Resolved 2026-12-23T13:58-05:00 · Elapsed 1h 51m · Active 1h 19m

## Execution log (APP-216)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 (cloud) | 2026-12-23T14:43-05:00 | 2026-12-23T15:20-05:00 | 0h 37m | 37413428, bdfa95c4 | wait: CI |
| 2 (cloud) | 2026-12-23T15:30-05:00 | 2026-12-23T15:48-05:00 | 0h 18m | 5e749bae | fix: CI 51428972399; wait: CI |
| 3 (cloud) | 2026-12-23T15:55-05:00 | 2026-12-23T15:57-05:00 | 0h 02m | `DOCS:` close-out | done |

Started 2026-12-23T14:43-05:00 · Resolved 2026-12-23T15:57-05:00 · Elapsed 1h 14m · Active 0h 57m

## Outcome (2026-12-23), APP-214
**Intent.** Choose the unit to activate from the table: no orange cells under the models, arrows beside the unit and Activate under it.

**Applied.** `PickMarks.kt` (commonMain) and `HudLayout.pickMarks` place ‹, › and ▶ Activate from `FocusCtl.project`; `FocusCtl.moving` and `laid` (set by both boards) hide them while the camera moves. `nextModel(step)` serves the arrows and Tab, left to right as the choice opened. The bar offers ▶ only while the model is off the screen. Tests: `HudLayoutTest` (`pickMarks`), `SelectionTest` (the arrows in both orientations; the marks over a faked projection). App tests green on 1b70d763.

**Differences from the plan.** ▶ Activate starts under the arrows' height, not right under a small model, so they do not overlap. The arrows are 48 dp beside the model and can cover a close neighbour; a tap there steps instead of selecting it.

## Outcome (2026-12-23), APP-216
**Intent.** Fire at the point you look at, with a weapon or spell that can take a point, and with no enemy needed.

**Applied.** Engine (37413428): `legalActions(points = true)` also lists a Shoot at a point for each BLAST weapon that may shoot now; `canShootPoint`, `pointWeapons` and the session's own check ask that, the AI still asks the plain list. App (bdfa95c4): `FireButton` (`HudTargets.kt`) at the lower right of the Eye view takes what is under the crosshair, asked 150 ms after the view rests; grey, a tap puts the engine's reason in the row, also when it comes before the game has answered (5e749bae). An enemy there is the target when the weapon can take it. `fireWay` keeps the way chosen in the row, else takes the cheapest, and the button shows its ☠ cost. `FireMark` (`PickMarks.kt`) is the same button beside the aimed point in 2D and 3D, placed by `FocusCtl.spot`. Enter fires. Tests: `PointTargetSessionTest`, `EyeCameraTest`, `TargetRowTest`, `HudLayoutTest`; pictures looked at in 411 x 891 and 891 x 411.

**Differences from the plan.** The shared test is a parameter of `legalActions`, not a function pulled out of it: the gun loop stays the one place that decides. 🎯 is in the tactical HUD only; the Classic layout keeps its own confirm. The web page has the button on the table only, since it has no Eye view. An Activation with nothing left but a point to shoot no longer ends by itself. On a phone the table's button can cover a model close to the point; ✔ in the row does the same.

**Phone test:** smoke step 17.
