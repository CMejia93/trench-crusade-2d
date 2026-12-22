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

## Amendment (2026-12-22, code)
Stale check against APP-182 (`HudTargets.kt`, `Targeting.kt`): small drift, no design choice.
- The choice under way is `Targeting` now, not a loose "Attacks is choosing": the rings are worked out from its kind, step and choice (steps 2 and 3).
- Step 4: Attack opens the target row with no icon in it, saying "No target in range or in sight" (`Targeting.of`); the camera shows as much of the longest range as fits.
- Steps 5 and 6: the rings and the tape travel in `RangeDraw`, which both tables already take, so the web page has them too.
- Step 3: spell ranges were literals inside `castOptions`. They move to one table, `CAST_REACH` (`GameSpecials.kt`), which the rules and the rings both read.

## Execution log (APP-189)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 (cloud, tests on the PC, Opus) | 2026-12-22T13:25:40-05:00 | 2026-12-22T13:49:01-05:00 | 23m | PR 185 | stale check: small drift; amended; done (Opus, tagged Sonnet) |

Started Dec 22 1:25 PM · Resolved 1:49 PM · Elapsed 23m · Active 23m

## Execution log (APP-190)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 (cloud, tests on the PC, Opus) | 2026-12-22T13:25:40-05:00 | 2026-12-22T13:49:01-05:00 | 23m | PR 185 | stale check: small drift; amended; done (Opus, tagged Sonnet) |

Started Dec 22 1:25 PM · Resolved 1:49 PM · Elapsed 23m · Active 23m (one session for both items)

## Outcome (2026-12-22, APP-189 and APP-190)
**Intent.** The player sees how far each weapon, spell or Charge reaches while choosing a target, and can measure any distance on the table at any time (Rulebook p.16).

**Applied solution.**
- APP-189, engine: `GameState.gunsReady` (the tests `legalActions` uses, shared through `openGuns`), `PickAction.ranges`, `CastView.reach` from `castReach`, `Targeting.of`.
- APP-189, app: `reachRings`, `drawReachRings`, `drawReachLabels` in `AuraRings.kt`, the same code for the 2D and the 3D table. A solid ring at full range with its names and inches, a thin dashed one at half range. Equal ranges share a ring; once a weapon or spell is chosen only its ring stays, in its colour. Labels stay in the part of the screen the HUD leaves free.
- APP-190: `play/Tape.kt` (`TapeEnd`, `measure`) and the app's `Tape.kt` (`TapeDraw`, `TapeBar`, 📏). An end on a model stays on its base when it moves.
- Tests: `GunsReadyTest`, `TapeTest`, `TargetingTest`; `RangeDrawTest`, `TargetRowTest`, `HudLayoutTest`.

**Differences from the plan.**
- One commit for both items: they share `RangeDraw` and the same lines of `GameScreen`.
- Rings of spells show for those that can be cast now; the ones that need 1", contact or only a Line of Sight have none.
- Engaged, only Vengeful Scripture is ready, with a 1" ring: it may target only an enemy that close.
- To a point the tape reads flat, as the rules' own distance to a point does, except between the two levels of a deck; the height is still told beside it.
- The weapons past half range are listed only when one end is on the active model, with those that do not reach at all.
- Opening a target choice or the Eye view puts the tape away.
- The Classic layout has no 📏.
- `HudLayout.barLayout` gives the action bar's buttons a whole number of dp: with Attack always there, four buttons in portrait left the last one a pixel short.

**Left out.** Nothing.
**Phone test.** APP-190; smoke step 7 gains the rings.
