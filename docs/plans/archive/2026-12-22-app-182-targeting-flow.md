# APP-182: one targeting flow for every attack, spell and ability (plan)

Written against 3503bb7 (main, 2026-12-22, the planner). No code changed.

**Lane, model, size:** [THREAD] [Opus]. 3-4.5 h Active in four parts. Touches `GameScreen.kt` in many places: no other HUD item runs beside it.

## Christian's ask (2026-12-22)
Hide the action panel; show a row of icons, one per possible target, instead of the targeting panel or list; the camera frames the active model and all possible targets, turning to see past terrain and using as much of the screen as it can in both orientations; enemy status is hidden and only a "visible" icon stays on units in Line of Sight until a target is confirmed. Then pick by TAP (the camera reframes on the active model and that target) or FPS (eye level, zoom, pick a visible unit). Then choose among the possible actions, then confirm. Every choice can be cancelled. The same flow for all targeting; no list panel.

**Readings taken:**
- "All targeting" includes Fight and Charge (no FPS for those two).
- The icon row takes the action bar's place at the bottom in both orientations (his sentence on where it goes was cut off).
- Target first, action second, as he ordered it: Act no longer lists spells first. Its row shows everyone any spell or ability can take; the spell is chosen after the target.

## The rules
Rulebook p.20 (Ranged Attack: weapon, target, Line of Sight, range), p.15 (Line of Sight all round, to any part of the model but base, hands, feet and carried things; to a point 1 mm across). The engine already applies them: `PickAction.shoots`, `casts` and `Ask.pointWeapons` hold only legal choices, `ViewState.coverMarks` (`CoverMark.sees`) says who the active model sees. The app never works out sight itself.

## Today (3503bb7)
- State is loose in `GameScreen`: `targetMode`, `armed`, `castSpell`, `castTgt`, `spellsOpen`, `pointAim`, `pointAt`, `eyeCam`. Attacks and Charge mark targets (`targetsFor`, `HudActionBar.kt`), the bar stays; `HudTargetCard` confirms. Act opens `SpellSheetBody` > `CastFlow` (`Sidebar.kt` ~1408), a list of spells, then of targets, then costs. Point ACTIONs are "◎" buttons at the bottom left and a bar of their own.
- Camera: `CameraDirector.forAim` and `aimTurn` (16 turns, picks the largest view) frame one armed target; nothing frames all targets, and `aimTurn` ignores terrain. `TableCamera.sees(point, board)` tells whether a point is in plain view.
- Eye view: `EyeCamera`, `EyeOverlay` (`HdBoard.kt`), zoom (APP-165), picking (APP-102, APP-166).

## Parts
- **P1, the flow and the camera, in the engine (45-60 min).** Tests first.
  1. `play/Targeting.kt`, pure: `TargetKind` (ATTACKS, CHARGE, CASTS); `TargetEntry(id, options, casts)` for each model that can be taken, the active model itself for a cast with no target, and one POINT entry when a point ACTION exists; built from the prompt and the point ACTIONs, nearest first.
  2. A state `Targeting(kind, stage, entry, choice, point)` with stages TARGET > ACTION > CONFIRM (POINT adds AIM after TARGET) and pure moves `pick`, `choose`, `aim`, `back` (one stage), `cancel` (out). ACTION is skipped when there is one way; `back` then skips it too. Sin Marker costs are choices of the ACTION stage. An action is sent only by `confirm`.
  3. `CameraDirector.forTargets(attacker, targets)`: a shot whose points are the attacker and every target (centre: the middle of their box). `aimTurn` takes the board: among the turns, first those from which the most of the points pass `TableCamera.sees`, then the largest view, then the smallest turn.
  4. Tests: `TargetingTest` (entries for shots, blows, casts with and without target, friends, points; each stage's `back` and `cancel`; nothing sent before `confirm`), `CameraDirectorTest` (a target behind a 6" wall makes it turn; both orientations keep all points inside the insets).
- **P2, TAP (60-90 min).**
  1. `Targeting?` replaces the loose state above for the tactical HUD. Attacks, Charge and Act open it. While it is on, the action bar, stat panel and point buttons are hidden; the row (`HudTargetRow`, new file) shows `‹` (back), one icon per entry (figure or badge, name, distance, 🛡 in cover), 👁 (FPS) and ✕. It scrolls sideways when they do not fit.
  2. Entering frames `forTargets`; a tap on an icon or on the model on the table picks it and frames `forAim`; `back` frames all again. The insets are those of the row only (`HudLayout.momentInsets`), so the view uses the rest of the screen.
  3. Until a target is picked, both boards draw no status icons, blood counts or effect badges on enemies, and a 👁 mark over each enemy with `coverMarks[id].sees`; dimmed when seen but not a legal target (out of range), and a tap on it says why. After the pick, only the picked enemy's status is back; all of it after confirm or cancel.
  4. ACTION: the row becomes chips, one per way to take the target (weapon, Shoot or Fight, spell, cost), with `‹` and ✕. CONFIRM: the chosen action, its chances (what `HudTargetCard` shows today), ♥ Black Heart and ✦ Blessing Markers when they apply (they live in the hidden bar today), ✕ and ✔.
  5. The odds bar, the aim line and the area preview (APP-150, APP-167, APP-168) show from the moment an action is chosen.
- **P3, FPS (30-45 min).** 👁 in the row opens the Eye view at the nearest entry; − and + zoom; a 👁 mark on each legal target; a tap picks it, then ACTION and CONFIRM run in the same row over the Eye view. AIM uses it for points as today. `‹` from the Eye view goes back to the table camera with the choice kept. From 2D it switches to 3D (Android); on the web, which has no 3D table, the button is not shown.
- **P4, the rest (45-60 min).** Remove in the tactical HUD: the spell sheet's list, `HudTargetCard`, the "◎" buttons and the point bar, "Tap a target". `CastFlow` stays only for the Classic layout (APP-28 H7 deletes it). `Prompt.StrayShot` and `Prompt.AutomaticTarget`, which also ask for a target, use the same row, without ✕: the rules make them answer (Rulebook p.20, p.24); their own prompt keeps any "none" it offers. "Not simulated" abilities are named, dimmed, in the ACTION stage of the active model's own entry. Keys: Esc is `back`, Enter confirms, 1 to 9 pick (APP-119). Spanish texts.

## Tests
As above, plus app tests: `HudLayoutTest` (360 x 640, 411 x 891, 640 x 360, 800 x 360: the row overlaps nothing; the bar is hidden), `TargetPickTest` and `SpellSheetTest` moved to the new flow, one test that cancels from every stage and finds the driver was sent nothing. App compile, `:app:testDebugUnitTest`, `quicktest.py --run` after P1.
07: smoke steps 7, 8, 8b and 17 rewritten; one phone-only test (icon row and eye picking by touch, portrait and landscape).

Commits: one per part, `APP: APP-182 P<n> ...`.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 (cloud, Opus) | 2026-12-22T10:33:00-05:00 | 2026-12-22T11:04:07-05:00 | 31m | PR 180 | done |

Started Dec 22 10:33 AM · Resolved 11:04 AM · Elapsed 31m · Active 31m

## Outcome (2026-12-22)
**Intent.** One way to choose a target for every attack, charge, spell and ability: the panels go away, a row of icons and the table show who can be taken, by tap or from the model's eyes; then the action, then ✔; every step can be taken back.

**Applied solution.**
- Engine: `play/Targeting.kt` (entries, stages TARGET, AIM, ACTION, CONFIRM, and the pure moves `pick`, `aim`, `choose`, `back`, `cancel`), `InteractiveSession.pointWays` (every way to aim at one point, asked with `Ask.pointWays`), `CameraDirector.forTargets`, and `aimTurn` with the board: first the turns from which most of the points are in plain view, then the largest view, then the smallest turn.
- App: `HudTargets.kt` (`HudTargetRow`, `TargetMarks`, `sightBadge`); `GameScreen` holds one `Targeting` tied to its prompt, so a choice cannot outlive the prompt it was made for. Both boards and the Eye view take `TargetMarks`: who is seen, whose status is hidden, what to frame. `HudPanel.TARGETS` and `HudRoute.TARGETS` replace CARD and SPELLS; the spell sheet, the target card, the "◎" buttons and the point bar are gone from the tactical HUD. `StrayShot` and `AutomaticTarget` are asked in the row, without ✕.
- Tests: `TargetingTest`, `CameraDirectorTest`, `PointTargetSessionTest`; `TargetRowTest` (every step at the four phone sizes with no overlap, every step cancelled with nothing sent to the driver, the AUTOMATIC question, the hidden status), and `TargetPickTest`, `SpellSheetTest`, `HudRouteTest`, `HudLayoutTest` moved to the new flow.

**Differences from the plan.**
- P2 to P4 are one commit: the row, the Eye view and the removals share the same state in `GameScreen` and none compiles without the others.
- `AIM` is a stage of its own, and `TargetKind.ANSWER` is the two questions of the rules.
- A tap on an enemy with nothing open still targets it: the row opens with it picked (attack, else charge, else cast).
- In the Classic layout the keys S, F, C and A no longer mark targets on the board; its panel lists them.
- `PassAndPlayTest` failed at random in CI: it read the table on screen before it looked for the curtain. The order is fixed.

**Left out.** Nothing.
**Phone test.** APP-182; smoke steps 7, 8, 8b and 17 reworded.
