# APP-62: a shot at a point is drawn once, and also when it catches no one (plan)

Written against commit 3ba7847 (2026-12-15, Team account). No code changed.

**Lane / model / size:** [CODE] [Opus], 45-60 min (engine motion plus both views; APP-42's last session took 24 min).
**Order:** after SIM-23 (both change the shell's `landedAt`); before APP-61 (its looks build on this shell).

## What is wrong (3ba7847)
`GameAttacks.doShootPoint` (~311-376): the shot sends no Motion of its own. `flight(...)` records the `ShotFlight` (used by the follow camera), then each victim gets `resolveAttack(..., skipHit = true)`, which emits one `Motion.Strike` per model. So:
- no model caught → no Motion → neither the 2D map nor the 3D table draws the shell (only the followed camera shows it);
- several caught → the shell replays once per model.
`blastResolve` (a BLAST at a model that scatters) has the same shape: one Strike from the attack itself, then one per victim.

## Steps
1. **One Motion for the shot.** In `doShootPoint`, after the landing is known and before victims resolve, emit one `Motion.Strike` for the shot itself, with `target = -1` (or a new `Motion.Shot(actor, from, landedAt, weapon, fx)` if `target = -1` breaks the views; decide after reading `Motion` and its users, `tools/grep.sh -n "Motion.Strike" -- app engine`). It carries `landedAt` (`at` on a hit, the scatter point, or the last point on a miss with no scatter) and the hit dice.
2. **Victims only react.** The per-victim strikes made with `skipHit = true` from a point or blast shot get `fx.reactOnly = true` (new field on `StrikeFx`): the views draw no projectile, muzzle flash or kick for them, only the target's recoil, fall and roll. Same in `blastResolve` for the scattered victims.
3. **Views.** 2D (`FxDraw.kt`, `Board.kt`) and 3D (`TableRenderer.flyShots`, `Projectiles.launchAt`): draw the shell for the shot motion to its `landedAt`; for `reactOnly` strikes skip the flight. The roll strip keeps one roll card per Injury Roll.
4. **History.** The session's history line for the shot motion: "shoots <weapon> at a point: HIT/SCATTER/MISS"; per-victim lines stay.

## Tests
- Engine: `PointShotMotionTest`: a point shot into empty ground emits exactly one projectile motion with `landedAt`; a shot catching three models emits one projectile motion and three `reactOnly` strikes; a scattered BLAST at a model likewise.
- `ProjectilesTest`/`ShotFlightTest` still pass. App compile on the PC; a look at a Grenade into empty ground in both views (add one line to 07's smoke check only if the core flow changed; it should not).

Commit: `SIM: APP-62 one motion per point shot; victims only react`.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-15T21:42:02-05:00 | 2026-12-15T23:00:51-05:00 | 1h 19m | 7073a00 | done (stale check: small drift, SIM-23 and SIM-27 changed how a direct hit is found) |

Started 2026-12-15T21:42:02-05:00 · Resolved 2026-12-15T23:00:51-05:00 · Elapsed 1h 19m · Active 1h 19m (incl. waiting on tests and on RULES-6, which was changing the same two functions)

## Outcome (2026-12-15)
**Intent.** A shot at a point is drawn once, also when it catches no one, and the models a BLAST catches no longer replay the shell each.
**Applied solution** (7073a00).
- `doShootPoint` sends one `Motion.Strike` with `target = Motion.Strike.POINT` (-1) after the landing is known and before the models it catches: `result` HIT, SCATTER or MISS, `landedAt` always set (the aimed point on a miss without SCATTER). It comes after `flight(...)`, so the follow camera flies with that shell.
- `StrikeFx.reactOnly` (a parameter of `resolveAttack`, passed on by Meat Shield and Bodyguard) marks the models caught: no projectile, muzzle flash, light, kick or turn of the shooter; their recoil, fall, result and roll stay.
- `Strike.goesOff` says whether the shot explodes where it ends; `Projectiles`, `FxPose`, `SpriteRows`, `CameraDirector`, `FocusSet`, `FxDraw.kt` and `TableRenderer` handle both cases.
- History: "shoots <weapon> at a point: HIT/SCATTER/MISS" (`prompt.shoots_at_a_point`, English and Spanish).
**Differences from the plan.**
- `reactOnly` also covers the other models caught when a BLAST hits its target, not only a scatter: they replayed the shell too.
- The follow camera of a BLAST at a model that scatters arrives with the first caught model's reaction, as it did before with the replayed shell (its `ShotFlight` is still sent after the shot's own motion).
**Note for APP-61.** A point miss has a `landedAt` too: use `goesOff`, not `landedAt != null`, to choose between the blast ring and the miss dust; a `reactOnly` strike gets neither.
**Tests.** `PointShotMotionTest` (8) and a history check in `PointTargetSessionTest`. On the PC: quick suite and the slow classes before merging APP-64 L2, then the quick suite, the app compile, the app tests and `EngineEsSmokeTest` on the merged code, 0 failed. The two views were not looked at on a screen: only their shared maths is tested.
**Left out.** APP-70 (finding): Infernal Mines.
**Phone test:** none (smoke check steps 7 and 17 cover it).
