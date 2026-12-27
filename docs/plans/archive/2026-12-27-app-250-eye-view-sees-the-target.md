# APP-250: a valid target is seen in the Eye view (plan)

Written against 77a43ee (planning conversation). No code changed.

**Lane, model, size:** [THREAD] [Opus], 90-120 min, one pull request, no gate.
**Waits:** APP-248 merged. No `PROTOCOL` change.
**Collisions checked (77a43ee):** all six items of 2026-12-27 (APP-250 to 255) touch `GameScreen.kt`, so they run one at a time, in number order. APP-248 (PR 311, in progress): `UnitFigure.kt`, `Platform.web.kt`, `Table3d.web.kt`; start after it is merged. Old open PRs 146 (APP-164) and 147 (APP-167): `GameScreen.kt`, `HudCamera.kt`, `Board.kt`, `HdBoard.kt`, `InteractiveSession.kt`; they rebase on this work. Also not beside APP-245 or APP-227 (`TableRenderer.kt`).

## Christian's finding (2026-12-27)
"When targeting a model that is in range and activated model has Line of sight, camera seems to be displayed at chest height or lower but not at head level (valid targeted model appears behind terrain could be because incorrect LoS or camera height is not working properly)"

## What the code says (read, nothing was run)
- The camera stands where the rules look from. `EyeCamera.eyeOf` and `Sight` both use the standing height plus `Geometry.eyeHeight` (0.9 of the body). Most models are 34 to 40 mm tall, so the eyes are 1.2 to 1.4" up, just over 1" cover: it looks like chest height beside the terrain.
- **Cause 1, certain in the code:** `Sight.seenOver` (SIM-50) lets A see T when T looks over an obstacle T's own base touches. The Eye view (`EyeCamera.leftOut`, used in `HdBoard.kt`) leaves out only the obstacles that the *looker* looks over. Such a target is valid and is drawn behind its own cover.
- **Cause 2, likely:** a target counts as seen when one of the nine `BODY` points is clear, but `lookingAt` aims at the middle of the body, which can be the hidden part.
- **Cause 3, to measure:** drawn pieces that stand taller or wider than the engine's cells, so the picture hides what the rules see.

## Decided
- The eye stays at the rules' height (Rulebook p.15: look from behind the attacking model). Raising only the camera would show targets that the rules do not allow.
- Line of sight does not change, so no game changes. If step 1 finds a pair the *rules* get wrong, it goes in 06 with the example.

## Steps
1. **Measure first.** A host test over every table of `Maps.all`: models at a sample of standing places (seeded, about 200 pairs a table), kept when `sees` is true. For each pair, count the `BODY` points of the target with a clear straight line from the eye through the triangles of `TableMeshes.build` with today's `leftOut` (the way `EyeTableTest` does it). Print by cause: only through `seenOver`, only an off-centre point, or a drawn piece in the way, and which piece. Put the counts in the log below.
2. **Leave out the target's own cover too:** `EyeCamera.leftOut` takes the aimed target and adds the obstacles it looks over, by the same test as `Sight.seenOver`. They are drawn as the looker's are today, and come back when the aim moves to another target.
3. **Aim at what is seen:** `lookingAt` aims at the middle of the target when that is clear, else at the clear `BODY` point nearest to it.
4. **Drawn pieces in the way:** where step 1 finds a kind of piece standing over its cells by more than 0.1", lower it to the cell when it is one number in its mesh. Anything larger goes in 06.
5. **Tests:** the measure of step 1 stays as a test with a smaller sample: every pair that `sees` accepts has at least one clear body point in the drawn table. One case each for causes 1 and 2, and one that a target *not* seen still has its cover drawn.

**07:** reword the Eye view line of the smoke test: "every target offered can be seen in the Eye view".
Commit: `APP: APP-250 a valid target is never hidden in the Eye view`.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| Code thread (cloud) | 2026-12-27T17:09:04-05:00 | 2026-12-27T17:31:22-05:00 | 22m | PR 312 (9d5ac7c) | done (Opus); stale check: no drift |

Started 2026-12-27T17:09:04-05:00 · Resolved 2026-12-27T17:31:22-05:00 · Elapsed 22m · Active 22m

**Counts of step 1** (800 seen pairs a table, 16,000 in all; "hidden": none of the nine `BODY` points shows in the drawn table):

| | Before | After |
|---|---|---|
| Middle of the target hidden, so the view started on terrain | 2,416 (15%) | 0: it starts on a point that is seen |
| Seen only through `seenOver` | 19 | 19 |
| of those hidden | 8 | 0 |
| Hidden by a drawn piece | 138 | 125 |

No pair was found that the rules get wrong.

## Outcome (2026-12-27)
**Intent:** a target the rules allow must be seen from the active model's eyes, not stand behind terrain. The eye was at the right height all along.

**Applied solution** (PR 312):
- Cause 2 was the common one. `EyeCamera.lookingAt` aims at the middle of the target when it is clear, else at the nearest `BODY` point that is seen.
- Cause 1: `Sight.showing` tells which points are seen and, when the target is seen only over its own cover, which cells to leave out; `EyeCamera.over` carries them to `leftOut` and to `pick`, and `GameScreen` sets them for the target chosen now.
- Cause 3: posts, bags and lumps of earth on a trench's lip stand at most 0.1" over it (`TableMeshes.bank`, `lipBag`), also the bags on a pillbox's roof.
- Tests: `EyeSeesTest`; `EyeCameraTest` turns its view down to the middle by hand where it needs it hidden.

**Different from the plan:** the target's cover goes only when the target is seen in no other way, so a target that shows above its sandbags still shows that it is in cover. The kept test allows 1.2% of the pairs to be hidden by drawn pieces instead of none, because those left are not one number in a mesh.

**Left out:** APP-257 (finding), the thin drawn things that still hide 0.8% of the pairs.

**Phone test:** smoke check, step 17.
