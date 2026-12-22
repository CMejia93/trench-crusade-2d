# APP-168: a blast drawn as a 3D sphere that terrain cuts, with a mark on every model it would hit (plan)

Written against 16edcb7 (main, 2026-12-20; the planner in the Team planning project). No code changed.

**Lane, model, size:** [THREAD] [Opus]. 2-3 h: an engine shape (tested), a translucent mesh in Filament, the marks in the overlay. Opus: 3D rendering (01, "IDs and tags"). Compare APP-61 (11 min, the blast ring it builds on), APP-30 (1 h 29 min) and APP-13 (1 h 25 min).

## The finding (Christian, 2026-12-20)
"Area of effect attacks should project a 3D sphere and the attacks should be blocked by terrain (for example a corner should block an explosion's sphere). So draw a 3D sphere and when a target would be affected by an attack add an indicator (only visible while the preview area sphere is drawn)."

## The rule (Rulebook p.24, BLAST X", checked in `rules/`)
"A Weapon with BLAST X" has a blast radius in inches equal to X (including vertically) ... every model that has a Line of Sight to the target of the attack and which is within the Weapon's blast radius is hit. In addition, friendly models that are within 1" of an enemy model that was hit by the blast radius are also hit. Measure the blast radius from the centre of the target model's base, or the centre of the visible point you picked, to the closest point on the other model's base."

## Today (16edcb7)
- **The rule is already applied with terrain:** `blastHits` (`GameAttacks.kt` ~363) keeps only models within the radius that see the target (`sees(it, target)`) or the point (`pointSees(c, it)`), plus the 1" friends. The previews use the same function: `pointArea` and `blastArea` (`GamePreviews.kt` ~234-251) give the models (`Affected`, roles `BLAST`, `NEAR_FRIEND`, `TARGET`, `DOWN_ONLY`) and the cells (a square of radius `r` filtered by `pointSeesPoint`, not by distance). So nothing in the rules changes: a corner already stops a blast; the picture does not show it.
- **The picture:** `AreaView.cells` tinted on the ground in 2D and 3D; APP-61 (done today, 5cae033) draws a ring where a BLAST lands when it plays. No sphere, no height, and the caught models are listed in the bar (`ui.map.aim.caught`) but not marked on the table.

## Steps
1. **Engine: the shape, failing tests first** (`BlastShapeTest`, cite p.24). `BlastShape.of(board, centre: V3, radius: Double, rays: Int = 24 x 12)`: for each direction of a sphere grid (24 around, 12 from straight down to straight up), how far the blast reaches before terrain stops it: `Sight.blocker` from the centre along the ray, capped at `radius`. The centre is the same point the rules use: a model target's base centre at the height `sees` uses for it, or the aimed point's centre at `Sight.top(board, cell)` plus the 1 mm point height `pointSees` uses (read both and use the same numbers; name them in the KDoc). Tests: on open ground every ray reaches `radius` above the ground and stops at the ground below; beside a wall corner the rays into the wall stop at its face; a model behind the corner is not in `blastHits` and lies outside the shape where the shape is cut (the shape and the rule agree on that case).
   Expose it on `AreaView` as `shape: BlastShapeView?` (centre and the ray lengths), set by `areaView` whenever `Area.radius > 0` (point aim, an armed BLAST at a model, Burning Inferno). Also cut `pointArea`/`blastArea`'s cells to the radius (distance from the centre to the cell centre ≤ r + 0.5), so the 2D tint is round, not square.
2. **3D sphere** (`TableRenderer` / `TableMesh`): a translucent mesh built from the shape (a vertex per ray end, triangles between neighbours), coloured by the roller's side (`SideColors`) at about 25% alpha with a brighter rim where a ray was cut (the cut face shows as a flat wall in the sphere), depth-tested so terrain in front hides it and drawn after the opaque pass. Rebuilt only when the preview's centre, radius or board changes. Shown while a point is aimed or a BLAST target is armed; removed when the aim ends or the attack plays (APP-61's landing ring then plays as today).
3. **2D**: the round cell tint from step 1, with its edge drawn as a line; cells cut by terrain are simply not tinted (as today).
4. **Marks on the models it would hit**, only while the sphere (or the 2D tint) shows: over each `AreaRow` model's head, a small burst badge (✸), red for an enemy, the side colour for a friend (`mine`), with the row's Down-or-worse chance under it (`pct(r.down)`); the target (`r.target`) gets the badge ringed. In 3D at the cover-badge spot (`HdBoard` ~485, moved left as the Down badge does when both show), in 2D over the token, in the Eye view over the picture (`EyeOverlay` projects the head point).
5. App compile, `:app:testDebugUnitTest`, `python tools/quicktest.py --run`. Commits: `SIM: APP-168 the blast shape that terrain cuts (Rulebook p.24)`, `APP: APP-168 blast sphere and marks on the models it would hit`.

## Order
After APP-166 (point aim and its preview; same screen state) and APP-167 (overlay drawing in the same function). Ordered, not locked.

## Phone test
Frame rate with a translucent mesh, so a phone-only test (07, as `APP-168`): "Aim a BLAST at a point next to a building corner in 3D. Expect: a see-through sphere of the blast's size, flat where the corner cuts it; every model it would hit has a ✸ with its chance; turning the camera stays smooth; the sphere and marks go when the aim is cancelled or the shot is made." Nothing in 03 waits for it.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| code thread, PC (Opus) | 2026-12-21T23:28:09-05:00 | 2026-12-22T00:03:51-05:00 | 36m | 2de29343, b9d976b3 | stale check: small drift; done |

Started 2026-12-21T23:28:09-05:00 · Resolved 2026-12-22T00:03:51-05:00 · Elapsed 36m · Active 36m

## Outcome (2026-12-22)
**Intent.** Show an area attack as a 3D sphere that terrain blocks, and mark each model it would hit while the preview shows.

**Applied solution** ([PR 161](https://github.com/CMejia93/trench-crusade-2d/pull/161)). Who is hit does not change (`blastHits`, Rulebook p.24).
- Engine: `BlastShape` (how far each of 48 x 24 directions reaches before terrain stops it, `Sight.stop`), `GameState.blastAt` (where the ball is), `AreaView.blast`; a blast's `cells` are round (within r + 0.5", height included). Tests: `BlastShapeTest`.
- 3D: `TableRenderer.setBlast`, a see-through mesh in the active side's colour with the highlights' material, brighter where terrain cuts it, hidden by terrain in front.
- 2D: the round tint with the edge of its cells drawn; the ground of a scattered miss is round too.
- Marks: `blastBadge` (a drawn burst, so no font is needed) over each model with its Down-or-worse chance, ringed on the target, in 3D, 2D and the Eye view. Test: `BlastMarksTest`.
- Looked at on the PC's Android emulator (3D at a point and at a model, 2D, Eye view) with a temporary screen that was not committed.

**Differs from the plan.** The preview carries `BlastAt` (five numbers) instead of the shape, and the 3D table works the shape out: about 1,100 rays per target would have made every prompt large on the web worker's wire. The grid is 48 x 24, not 24 x 12, for a cleaner cut. For a model target the radius is measured from its base but terrain is looked for from the middle of its body, as `sees` does. In 3D the mark goes right of a cover or Down badge, since the left is the cover badge's place. The fill is 8% on each side, not 25%: it read as solid on the dark ground.

**Left out.** Nothing.

**Phone test.** APP-168 in 07.
