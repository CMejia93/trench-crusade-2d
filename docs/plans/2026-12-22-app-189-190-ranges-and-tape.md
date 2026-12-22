# APP-189, APP-190: weapon range rings and a measuring tape (plan)

Written against 3503bb7 (main, 2026-12-22, the planner). No code changed.

**Lane, model, size:** one thread, [CODE] [Sonnet]. APP-189 45-60 min, APP-190 45-60 min.

## Christian's ask (2026-12-22)
"Add player measuring tape tool and unit action ranges to UI (for example a circle with the range of their weapon when selecting the shoot action; if multiple weapons are available, for example a rifle and a grenade, display both ranges)."

## The rules
Rulebook p.16, Pre-measuring: distances may be measured at any time. p.15: measured from the base, to the nearest part. p.21: Long Range begins beyond half the weapon's range.

## Today (3503bb7)
Only the Eye view draws a weapon's ring; the table draws the aim line to one target (`aimLine`, `MoveDraw.kt`, APP-167). `AuraRings.kt` already draws labelled rings on the ground in 2D and 3D. The Attacks button is missing when nothing is in range, which is when a ring helps most.

## APP-189
1. Engine, test first: `PickAction.ranges: List<WeaponRange(id, name, range, battery cell?)>`, every ranged weapon the active model could shoot now (not after RELOAD, not a spent CONSUMABLE), with its real range as `attackContext` uses it, targets or not.
2. While Attacks is choosing a target: a ring per weapon round the active model, radius range + base radius, each its own colour with the weapon's name and inches on it, and a thin dashed ring at half range. Same range, one ring with both names. Once a weapon is chosen only its ring stays. A gun battery's ring is round the battery.
3. Act does the same with the range of each spell or ability that has one, Charge with 12" (p.17).
4. Attacks shows with a count of 0 when the model has ranged weapons and no target: a tap shows the rings and "No target in range or in sight".
5. Drawn by the code of `AuraRings.kt` in 2D and 3D; the Eye view keeps its own.

## APP-190
6. A 📏 button in the ☰ row beside ↶, usable at any time, the opponent's turn included. While on, a drag from a model or a point to another draws a line with the distance; a second tap on 📏 or ✕ ends it. Nothing is sent to the game, and taps do nothing else meanwhile; pinch still zooms.
7. An end on a model snaps to it and is measured from its base's edge, else from the point: `measure(a, b)`, pure, on `Geometry`'s own gap between bases, so it reads exactly what the rules use. With an active model it also says "Long Range" per weapon past half range. Different heights are told beside the distance (`+3" up`).

## Tests
Engine: the ranges of a model with a rifle and a grenade, of one with none, after RELOAD. App: `RangeDrawTest` (radii, half range, merged rings), `measure` against `gapIn` for two bases and for a point, `HudLayoutTest` (the ☰ row with 📏 at 360 dp clears the camera bar). App compile, `:app:testDebugUnitTest`, `quicktest.py --run`.
07: smoke step 7 gains the rings; one phone-only line for measuring by touch.

Commits: one per ID.

## Execution log (APP-189)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|

## Execution log (APP-190)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
