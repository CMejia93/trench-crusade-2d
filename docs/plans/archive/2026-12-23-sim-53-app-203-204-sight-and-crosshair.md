# SIM-53, APP-203, APP-204: Line of Sight that matches the figure, a crosshair that says what it sees (plan)

Written against 649b253 (main, 2026-12-22, the planner). No code changed.

**Lane, model, size:** each its own thread. SIM-53 [THREAD] [Opus], 1.5-2 h (part of it games; never beside another item that measures the AI). APP-203 [CODE] [Sonnet], 60-75 min. APP-204 [CODE] [Opus], 45-60 min.

## Christian's finding (2026-12-22, two phone pictures)
- Aiming from height, the target is in Line of Sight but cannot be seen in the Eye view: "is this a problem of camera placement?"
- Valid Line of Sight: the crosshair turns red. Line of Sight but beyond the weapon's reach: a cross in its place, with the range to the point and the weapon's maximum.
- While targeting, on any view: an eye over what is in Line of Sight, a target icon in its place when it is also a valid target.

## What is wrong (read in the code and measured on the picture; step 1 confirms it)
- **Not the camera.** `EyeCamera.eyeOf` and `Sight.view` use the same point: the base's centre, 0.9 of the body's height.
- **The points looked at.** `Sight` asks for 9 points of the target: 0.2, 0.55 and 0.9 of its height, at the middle and 0.6 of the base's radius to each side. One clear point is a Line of Sight. In the picture (a Hunter 21.5" from a Lazarist Communicant, 40 mm base, 52 mm tall) the stone steps cover the whole figure, and the only clear point is the high left one: empty air beside its helmet.
- **How often this can happen.** In the first idle frame of the 88 sprite sheets, a point 0.6 to the side is on the figure in 9% of them at 0.9 of the height, 16% at 0.55 and 27% at 0.2.
- **The book:** Rulebook p.15, "check if it can see any part of the target model (do not count the target's base, its hands or feet, or anything that is carried by or attached to the target such as a weapon or banner)". Air beside the helmet is no part of it, so this is a rules bug, not a choice.

## SIM-53: look only at the figure
1. `SightTest`, failing first: a 41 mm model on high ground and a 40 mm base, 52 mm target behind two steps, placed so that only the old high side point is clear. Today `view` is PARTIAL; expect NONE, and no Shoot in `legalActions`.
2. `Sight.kt`: the side points go in to a distance of their own per height, in place of the one `ACROSS`; the heights stay:

   | Height | To each side, of the base's radius | On the figure, share of the sheets |
   |---|---|---|
   | 0.9 | 0.15 | 81% |
   | 0.55 | 0.3 | 90% |
   | 0.2 | 0.1 | 93% |

   One list of nine (up, across) pairs, read by `view`, `cover` and `seenOver`. Keep the order (middle first at each height), since `view` with `whole` false stops at the first clear one.
3. Tests that expect a sight or a Cover at the edge of a base: check each against p.15 and p.19 before changing it, and list them in the Outcome. A big base half behind a wall is still seen.
4. App test: read the sheets' first idle frame and check that each of the nine points is on the figure in at least 75% of them, so redrawn figures (APP-146) keep matching.
5. Seeded games change: update the golden values in the same commit. Play 100 games of Scenario I before and after and report wins, shots per game and time (under 3% slower).
6. `docs/tabletop-movement-v1.1.md`, P4: the new points, one line.

## APP-203: the crosshair and the marks
7. **What is under the crosshair,** worked out in the engine so it is tested without a screen: `EyeCamera.aim(g, m, standees, w, h)` gives a model or a point, whether `m` sees it and the inches to it. A model whose picture the middle is on and that `m` sees (`g.sees`) comes first, even where the part in the middle is hidden; then the ground (`hit` is a `Point`, seen by `g.seesPoint`). Distance: `g.apart` to a model, `g.toPoint` to a point.
8. **The weapon:** the chosen way's (`Targeting.choice`), else the point ACTION being aimed, else the longest in `Prompt.PickAction.ranges`. With no range at all there is no cross.
9. **Three states** in `EyeOverlay` (`HdBoard.kt`):

   | Under the crosshair | Drawn |
   |---|---|
   | No Line of Sight, a wall, the sky | white crosshair, as today |
   | Line of Sight, within the weapon's range | the same crosshair in red (`0xFFFF6B5E`, the 2D reticle's) |
   | Line of Sight, beyond it | an X in place of the crosshair, amber, and under it `ui.target.outOfRange`: "Out of range: 26.3" away, 24" at most" |

   The message takes the place of the distance tag, never both. The state follows the view as it turns and zooms. Black outline of 1 dp under the lines, so red reads on brick and on the red silhouettes.
10. **The marks over the enemies** (`sightBadge` in `HudTargets.kt`, drawn by `Board.kt`, `HdBoard.kt` and `EyeOverlay`, so 2D, 3D, the Eye view and the web get it): seen and not a valid target, 👁 at full strength with a grey ring (today it is dim); a valid target, a drawn target icon (ring, dot and four ticks, gold). Draw it, no emoji: it must be the same on every phone.
11. `targetMarks`: the picked target keeps its target icon (today it loses its mark). A valid target of an attack that needs no Line of Sight (Divine Judgement) gets the icon too. The 🛡 of a picked target in Cover moves 24 dp to the left, as it does for a Down model. For a point: 👁 on the aimed point when it is seen but cannot be taken, the target icon when it can.
12. The meaning of both icons goes in the map legend and in English and Spanish.

## APP-204: the Eye view shows what is seen over low cover
Found while planning: since SIM-50 a model looks over the sandbags its base touches, and `EyeCamera.hit` agrees, but the picture still draws them, so they can hide a target it may shoot.
13. `Sight.lookedOver(b, x, y, eye, base, feet)`: the cells `looksOver` is true for, on both levels.
14. While the Eye view is open, `TableRenderer` draws the table without the obstacles on those cells (`TableMeshes.build` with a set of cells whose ground only is drawn, as `fired` is passed today); closing it puts them back. Build it off the frame loop if it takes over 16 ms.
15. Tests: `TableMesh` without the set equals today's; with it, no triangle over those cells rises above their ground, and the neighbours close their sides. From a nest, for targets 2" and 6" away that `sees` says are seen, no triangle of that mesh crosses the line from the eye to at least one of the nine points.

## Tests and docs
- SIM-53: `python tools/quicktest.py --run` plus the slow sight and AI classes in `docs/testing.md`.
- APP-203: `EyeCameraTest` for step 7 (a seen model, a hidden one, ground in and out of range, a wall, the sky); `TargetRowTest` for the marks; a picture of each crosshair state at 411 x 891 and 891 x 411. App compile, `:app:testDebugUnitTest`, `NoHardcodedUiTextTest`.
- 07: smoke steps 7 and 17 reworded for the crosshair and the two icons. No new phone test.

Commits: one per ID.

## Amendment (2026-12-22, code)
Step 4 counts a side point on both sides of the figure and takes the mean: a model facing left is drawn mirrored about its anchor, so each point falls on either side of the sheet. Taken one by one on the sheets, which all face right, the point on the back side at 0.9 is on 72% of the figures. The step 2 table is a mean of the same kind.

## Execution log (SIM-53)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 (Opus 5.6) | 2026-12-22T22:11:18-05:00 | 2026-12-22T23:51:12-05:00 | 1h 39m | 7bf50121 | done; amended |

Started 2026-12-22T22:11:18-05:00 · Resolved 2026-12-22T23:51:12-05:00 · Elapsed 1h 39m · Active 1h 39m

## Execution log (APP-203)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 (Opus 5.6; tagged Sonnet) | 2026-12-23T03:38:02-05:00 | 2026-12-23T04:09:17-05:00 | 31m | PR 223 | done; stale check: small drift |

Started 2026-12-23T03:38:02-05:00 · Resolved 2026-12-23T04:09:17-05:00 · Elapsed 31m · Active 31m

## Execution log (APP-204)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-22T23:07:25-05:00 | 2026-12-22T23:48:53-05:00 | 41m | PR 208 | done; stale check: small drift |

Started 2026-12-22T23:07:25-05:00 · Resolved 2026-12-22T23:48:53-05:00 · Elapsed 41m · Active 41m

## Outcome (APP-204, 2026-12-22)
**Intent:** the Eye view should show what the model sees over the low cover it touches, not the cover.

**Applied solution (PR 208).** `Sight.lookedOver` lists the cells `looksOver` is true for, on both levels. `TableMeshes.build(over = ...)` draws only the ground on them; without the set the mesh is the same as before, compared array by array with the old code on all 11 tables. `EyeCamera.leftOut` is the set the app uses. `TableRenderer.setBoard` rebuilds when the set changes (the Eye view opens, closes, or its eye moves), not on a turn or a zoom.
- **Build time:** 13 to 20 ms on the PC (median 15.7 ms, 11 tables), 37 to 337 ms on the PC's emulator. So it is built on its own thread, with the old mesh showing until it is ready. Not measured on a phone.
- **What lies on those cells:** marks, ranges, base discs and the Eye view's rings lie on the ground there. Trench things and gun batteries never stand on such a cell. `EyeInset` is a 2D map and needs nothing. The web has no 3D table, so no Eye view, and needs no change.

**Differences from the plan.** A piece another model stands on stays drawn, or that model would hang in the air. A wreck with a looked-over cell is not drawn whole; its other cells each show a fragment, because they still block the sight (APP-217, finding).

**Tests.** `EyeTableTest` (new, 7; the last reads the body's points from `Sight`, so it follows SIM-53). Engine tests picked by `quicktest.py`: 468 passed, 1 skipped. App: compile and 335 passed. Seen on the PC's emulator before and after on two tables with a temporary screen that was not committed.

**Left out.** APP-217 (finding). **Phone test:** none.

## Outcome (SIM-53, 2026-12-22)
**Intent.** A model could shoot at a target it could not see in the Eye view, because Line of Sight counted empty air beside the figure as part of it (Rulebook p.15, "any part of the target model").

**Applied solution** (7bf50121). `Sight.BODY`: one list of nine points, the middle first at each height, read by `view`, `cover` and `seenOver`; to each side 0.3 of the base's radius at 0.55 of the height, 0.15 at 0.9 and 0.1 at 0.2, in place of 0.6. Tests: two in `SightTest` (a figure behind two steps was PARTIAL, now NONE with no Shoot; a big base half behind a wall is still seen) and `SightPointsTest` in the app (each point on at least 75% of the 88 sheets: the side points 82% at 0.9, 86% at 0.55, 93% at 0.2).
- **Changed expectations: none about sight or Cover.** One seeded game, in `TwoSeatSessionTest`, had become a 6-6 draw, which reads the same from both sides; it plays another seed. No other golden value changed.
- 100 games of Scenario I, same seeds (Sultanate: Yüzbaşı, 2 Janissaries, 2 Azeb Skirmishers; New Antioch: Lieutenant, 4 Yeomen; both BALANCED):

   | | Before | After |
   |---|---|---|
   | Wins, Sultanate-New Antioch (draws) | 81-18 (1) | 73-20 (7) |
   | Shots per game | 16.98 | 16.32 |
   | Charges per game | 0.85 | 0.76 |
   | VP per game | 13.51-8.93 | 13.30-9.42 |
   | Time, median | 24.66 s (3 runs) | 25.16 s (4 runs), +2.0% |

   Too few games to say the balance moved. A fourth "before" run took 39.84 s, much slower than the rest, and is left out; with it the difference is +0.6%. Runs of one version differ by up to 1.4 s, more than the 3% limit, so the time is within the limit only as far as this can tell.

**Left out.** Nothing. **Phone test:** none.

## Outcome (APP-203, 2026-12-23)
**Intent.** The Eye view's crosshair should say whether the model sees what is under it and whether the weapon reaches it, and every view should tell a target from an enemy that is only seen.

**Applied solution (PR 223).** `EyeCamera.aim` tells what is under the crosshair: the nearest model seen whose picture the middle is on, else the ground, with the distance. The crosshair is red in Line of Sight and in range, an amber X with "Out of range: 26.3" away, 24" at most" beyond it, white otherwise (`drawAimAt`, `HudTargets.kt`). An enemy that can be taken has a drawn gold target icon, one only seen a 👁 ringed in grey (`sightBadge`), in 2D, 3D and the Eye view; the picked target keeps its icon, a target that needs no Line of Sight has one, and so does the point aimed at (👁 when it is seen but refused). Both icons are in the map legend, in English and Spanish.

**Differences from the plan.**
- `aim` takes no screen size (the middle is the same on every one). It takes the weapons that count and gives back the range it judged by.
- The ranges are those of the rings on the ground (`eyeReaches`, shared with `reachRings`), so a spell is judged by its own range, and a weapon that reaches wins over a longer one that is told only when none does.
- A gun battery is measured from its own base (Sultanate p.21).
- The distance is rounded up to 0.1", so it never reads as the range itself.
- Where marks met: the 2D icon stands over the reticle and the row of effect icons, and left of a BLAST's burst; in 3D the Down badge also moves left.
- An enemy whose only ways cannot be taken (a spell that is not simulated) is no longer marked as a target.

**Follow-up.** On the 2D map a neighbour's token could cover the picked target's icon: the icons are now drawn after all the tokens.

**Tests.** `EyeCameraTest` (5 new), `TargetRowTest`, `RangeDrawTest`, `CrosshairTest` (new: the three states drawn at 411 x 891 and 891 x 411, and the icons). App tests: 363 passed; engine tests picked by `quicktest.py`: 321, 0 failed, 1 skipped. Played on the PC's emulator in 2D, 3D and the Eye view.

**Left out.** Nothing. Findings: APP-220, APP-221, APP-222. **Phone test:** smoke steps 7 and 17.
