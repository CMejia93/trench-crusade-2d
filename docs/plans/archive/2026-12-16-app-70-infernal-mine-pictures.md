# APP-70: Infernal Mine pictures: one explosion at the marker, no blast when a bomb is left as a mine (plan)

Written against commit 3de5fee (2026-12-16, Team account). No code changed.

**Lane / model / size:** [CODE] [Opus], 1-1.5 h (two motion changes in the engine, their drawing in 2D and 3D, tests; APP-62 took 1h 19m).
**Order:** before APP-61 (its blast ring hangs off the same strike motions; APP-61 has a ⛓ on this item and an amendment).

## The rule (for what is drawn)
Infernal Mine (Naval Raiders p.34): after rolling for scatter, the Sea Hag's Infernal Bomb can be left in place as a marker and detonated later; when it goes off it is resolved as an Infernal Bomb landing there.

## What the engine does (3de5fee)
- **Detonation:** `GameSpecials.kt` `detonateInfernal` (~386-395) calls `resolveAttack(hag, w, v, rng, skipHit = true)` for each model caught, **without** `reactOnly`. Each victim's `Motion.Strike` therefore draws a shell flying from the Sea Hag to the mine, once per model; when the mine catches no one, nothing is drawn at all.
- **Left as a mine:** `GameAttacks.kt` `doShootPoint` (~401-406) emits the point shot's `Motion.Strike` with `landedAt = landing` and result `HIT`/`SCATTER`, so it is drawn going off, though `leftAsMine` (~403) has just turned it into a marker. In `blastResolve` (~445-449) the target's miss strike was already emitted inside `resolveAttack` (~651-653, `landedAt = scatterLanding(...)`, which `Motion.Strike.goesOff` treats as going off) before `leftAsMine` is asked.
- APP-62 added `StrikeFx.reactOnly` (`FxStyle.kt` ~20-23) for models caught by a shot already drawn; `Motion.Strike.atPoint`/`goesOff` are in `Actions.kt` ~52-55. Drawing: `app/.../FxDraw.kt` `drawStrikeFx` (~227+), `TableRenderer.kt` (~916), `engine/.../play/Projectiles.kt` (~44-105), `FxPose.kt` (~174-175), `SpriteRows.kt` (~101, ~159).

## Steps
1. **A burst with no flight.** Add `burstOnly: Boolean = false` to `StrikeFx`: nothing flies, the shooter stays still, the explosion plays at `landedAt`. In `detonateInfernal`, emit one `Motion.Strike(hag.id, Motion.Strike.POINT, w.name, true, "HIT", Status.ACTIVE, FxStyle.of(w).copy(burstOnly = true), w.id, landedAt = mk.pos)` inside the `offTurn(OffTurn.MINE)` block, before the victims, also when no one is caught; then resolve each victim with `reactOnly = true`.
2. **A bomb that stays a marker.** Decide whether the bomb is left as a mine **before** its strike motion is emitted, so the motion can say so. In `doShootPoint` that is already the order (move the `emitMotion` result to a new value, e.g. `"MINE"`, when `leftAsMine` returned true). In `blastResolve`, the miss strike comes from `resolveAttack`; follow the APP-42 pattern there ("asks for the same point here"): ask `leftAsMine` (or a pure `wouldLeaveMine` that the later call honours, so the chooser is asked once) when the miss strike is built, and give that strike the `"MINE"` result. `goesOff` is false for `"MINE"`: the shell flies and lands, nothing explodes. Optionally draw the marker appearing where it lands (the marker itself is already drawn from the view state).
3. **Drawing.** `Projectiles`: no flight for `burstOnly`; a landing flight with no burst for `"MINE"`. `FxDraw`, `TableRenderer`, `FxPose`, `SpriteRows`: `burstOnly` treated like `reactOnly` for the shooter (no kick, no muzzle flash, no turn) but with the blast drawn at `landedAt`; `CameraDirector` / `FocusSet` focus the mine's cell. Keep 2D and 3D in step (APP-42 rule: the same timing in both).
4. The shot's prompt text (`InteractiveSession.kt` ~865 `prompt.shoots_at_a_point`) shows the result: add a text for `"MINE"` (EN and ES).

## Tests
Engine: new `InfernalMineMotionTest` (Naval Raiders p.34): a detonation that catches two models emits exactly one `burstOnly` strike at the marker and two `reactOnly` strikes; one that catches no one still emits the burst; a point shot and a scattered blast left as a mine emit a strike with result `"MINE"` whose `goesOff` is false, and no victim strikes. `ProjectilesTest`: `burstOnly` has no flight; `"MINE"` has a flight and no burst. App compile and app tests. Quick suite before delivering; the slow classes only if `GameAttacks.kt` changed beyond the motion lines.

Commit: `APP: APP-70 Infernal Mine: one burst at the marker, no blast when left as a mine`.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-20T04:52:26-05:00 | 2026-12-20T05:03:43-05:00 | 0h 11m | PR 125 | done (stale check: small drift, every block still there by name) |

Started 2026-12-20T04:52:26-05:00 · Resolved 2026-12-20T05:03:43-05:00 · Elapsed 0h 11m · Active 0h 11m

## Outcome (2026-12-20)
**Intent.** The pictures of the Sea Hag's Infernal Mine match the rule (Naval Raiders p.34): one explosion at the marker when it goes off, and none when the bomb is left in place as a marker.

**Applied solution.** PR 125. `StrikeFx.burstOnly`: nothing flies and the shooter stays still (`stillShooter`, shared with `reactOnly`); `detonateInfernal` sends one such strike at the marker, also when it catches no one, and its victims only react. A bomb left as a mine has the strike result `"MINE"`: it flies and lands, `goesOff` is false. For a scattered targeted bomb the question is asked when the strike is built (`wouldLeaveMine`, kept in `GameState.mineAnswer`), so the chooser is asked once. Same in 2D, 3D, the camera and the texts (EN and ES). Tests: `InfernalMineMotionTest` (7).

**Different from the plan.** A strike that does not go off now lights only the muzzle, in 2D and 3D. This also changes plain misses of BLAST and cannon shots, which used to light the target. The 3D burst is only a light until the blast ring of APP-61 (backlog).

**Left out.** Nothing.

**Phone test.** None.
