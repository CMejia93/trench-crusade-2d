# APP-49: A small roll strip placed away from the action (plan)

Written against commit 36692bf (2026-12-13). No code changed. Requested by Christian on 2026-12-13 (Team account):
"When a model acts (a shot, say) the roll card covers a large part of the screen and the models taking part."

Lane: APP, `[CODE]`, about 1 day. Files: `GameScreen.kt` (`RollToast`), `DiceUi.kt` (new `RollStrip`), `HdBoard.kt` / `Board.kt` (report the focus box), engine `play/HudPlacement.kt` (new) and `play/CameraDirector.kt` (insets).

## What the screen does today (HUD layout, landscape)
| Element | Where (`GameScreen.kt` ~600-640) | Size |
|---|---|---|
| ☰, turn / VP chip, "Your choice ☰" | `TopStart` row | 28 dp high |
| 2D/3D switch, ⟲, ⟳, compass (3D only) | `TopEnd` column | about 4 × 34 dp = 136 dp tall |
| −, +, ⤢, ? | `BottomEnd` row | 28 dp |
| Roster rail (`HudRosterRail`) | `CenterEnd`, `heightIn(max = 220.dp)` | on a 360 dp-high screen it spans about y 70-290 |
| Target card (`HudTargetCard`) | `BottomEnd`, 260 dp wide, 52 dp up | about 130 dp tall |
| Roll toast (`RollToast` → full `RollCard`) | `BottomCenter`, 240 dp wide, 70 dp up when the action bar shows | 150-210 dp tall for a hit + injury roll |
| Calculation bars (odds, charge, tests) | `TopCenter` | 1-4 rows |

So on a 360 dp-high phone the top-right column (y 6-142) and the bottom-right row run into the roster rail (y 70-290) and the target card,
and the roll toast covers more than half the height of the screen at its centre, which is where `CameraDirector` frames the attacker and target.

Rolls: `GameState` reports a `RollEvent` through `rollListener` while it resolves the attack, before the `Motion.Strike` is emitted, so the
toast shows the final dice the moment the animation starts. Your own Strike lasts `1100` (ranged) or `950` (melee) × 1.1 × 1.25 × pace, about
1.5 s / 1.3 s at pace 1; the AI's lasts 2400 × 1.375 ≈ 3.3 s (`InteractiveSession.kt` ~705-715). The snapshot carries only the last 30 rolls
(`rolls = rollLog.takeLast(30)`, ~878); there is no screen that lists them all (the drawer's log tab is the text log).

## Plan
- **Compact card.** New `RollStrip` (in `DiceUi.kt`) replaces the full `RollCard` in the toast:
  - header, one line: actor badge → target badge, title (one line, ellipsised), outcome pill;
  - one 22 dp line per `DiceStep`: short label, the dice as 14 dp dice (`DieIcon`), `= total`, verdict;
  - at most 3 step lines; more show as "+N more". About 90 dp tall for a hit + injury roll (today 150-210 dp), 220 dp wide.
  - A tap pins it and expands to today's full `RollCard` (with the Explain toggle); a second tap or ✕ closes it. Unpinned it hides 2.5 s
    after its dice settle (APP-51), not 3.5 s after it appears.
- **Placed where the action is not.** The board panes report where the models in the current Fx are on screen, without recomposing the board
  (fps rule from APP-8 / APP-28): a small holder like `CameraCtl` (`FocusBox`, written from the draw/frame loop of `HdBoardPane` via
  `tc.project(...)` of the actor and target, and from `BoardPane` via its camera offset and zoom). `GameScreen` reads it once per Fx.
- A pure function in the engine, `play/HudPlacement.kt`: `rollAnchor(screen, focus, card, reserved): Anchor` picks, in order, bottom centre
  (above the action bar), top centre (under the calc bars), bottom left, top right (left of the rail): the first spot whose rectangle misses
  the focus box and every reserved rectangle (top-left block, rail, target card, action bar). `HudPlacementTest` covers: focus low → top;
  focus high → bottom; focus filling the centre → a corner; nothing fits → the spot with the least overlap.
- **Framing keeps clear of the HUD.** `CameraDirector` frames the attacker and target in the middle of the whole view. Give it the HUD's
  reserved bands as insets (top about 110 dp, bottom about 70 dp, right about 50 dp, as fractions of the view) so the shot is framed in the
  free part of the screen. `CameraDirectorTest`: with insets, both models project inside the free rectangle for the existing test shots.
- AI turns use the same strip and placement.

## Order and links
After APP-48 (the reserved rectangles assume the camera bar at the upper left). APP-51 builds its rolling dice on this strip.
Checks: PC app compile; engine tests for any engine piece; phone check APP-54 (reserved for 07, shared by APP-48 to APP-53).

## Risks
- Placement depends on the board reporting screen positions every Fx; if it lags a frame the strip may jump once. Read the box at Fx start plus 100 ms.

## Proposed backlog item
- **APP-49** [CODE]: compact roll strip (about 90 dp instead of 150-210) placed away from the acting models; `HudPlacement` + `HudPlacementTest`; `CameraDirector` framing insets. Plan: `docs/plans/2026-12-13-app-49-roll-strip.md`.
