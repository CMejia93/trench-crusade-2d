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
