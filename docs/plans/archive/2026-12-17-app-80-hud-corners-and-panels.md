# APP-80, APP-79, APP-81, APP-82, APP-83, APP-84, APP-86, APP-87, APP-91: HUD corners, markers and sliding panels (plan)

Written against commit 3fbf1b8 (2026-12-17, Team account). No code changed.

**Lane / model / size:** all [CODE] [Sonnet], well-specified layout work. 2.5-4 h together (APP-76/77 took 2m, APP-74 16m; this is nine pieces, so one or two sessions, in the order of the steps). APP-84 (sliding) goes last because it wraps the pieces the others place.

**Decided (Christian, 2026-12-17, Match screen review):**
- No lists of models to activate (yours or the enemy's). Bottom right: `[your faction logo] [active count] vs [enemy active count] [enemy faction logo]`, counting models not Out of Action.
- A ring under every model, the size of its base.
- Activating: a small marker over each unit that can still activate; tap the model to show a confirm marker over it; tapping that activates. No Activate button.
- The model status panel: about 30% of the screen width on the right; it never covers the action bar or the bottom message area, never reaches the top or bottom edge (no corners), and leaves a clear gap to the action bar.
- Top left: only **Menu** (the game menu) and **Undo** next to it. Undo keeps exactly what it does today.
- Camera buttons: only "reset to the match's starting angle", "whole field" and "2D view", in one row in the top-right corner, about 15% larger.
- Game menu: the log in a left panel, a button to the game options (the first screen's Options), a button to end or restart the match or cancel back to it.
- Every panel slides in and out instead of appearing.

**Readings taken (tell Christian):** the app has no faction logos: the counter uses a round badge in the faction's colour with its initials until art exists (a 06 finding for the art). Portrait keeps today's bottom model sheet (the 30% panel is landscape). The fps label (APP-79) shows only with Options > Show timings, at the top left under the Menu row.

## Today (3fbf1b8)
`HudRosterRail` (`HudActionBar.kt` ~91-117) at the bottom right while picking a model, with an Activate button on the previewed model's card (`GameScreen.kt` ~360-373, ~717). Undo (↶) and restart sit in the drawer's header (`Sidebar.kt` ~288-320; `GameScreen.kt` ~681 `onUndo`, `onRestart`). `HudCameraBar` and `HudLayout` in `HudCamera.kt` (top right since APP-77). The model sheet: `ModelSheet` (`HudModelSheet.kt`), placed by `sheetMod` (`GameScreen.kt` ~715). Rings in 3D: `drawHdOverlay.ring` (`HdBoard.kt` ~358); in 2D: `Board.kt` ~1118-1133. fps label: `HdBoard.kt` ~341.

## Steps
1. **APP-80** Remove `HudRosterRail` and its enemy toggle. Add `HudForceCounter` at `Alignment.BottomEnd`: two badges and counts from `view.models` (`alive && !outOfAction`, by side), "vs" between; `hudRect("hud-count")` so `HudPlacement` keeps the roll strip off it.
2. **APP-79** fps label: only with Options > Show timings, under the top-left row.
3. **APP-81** A thin ring under every model on the table, radius `Geometry.radius(baseMm)`, your colour or the enemy's, drawn before the other rings (3D `drawHdOverlay`, 2D `Board.kt`), so selection rings stay on top. Its size follows RULES-14 later through `baseMm`.
4. **APP-82** While `Prompt.PickModel`: a small marker (gold chevron) above the head of each candidate (`Geometry.eyeHeight(baseMm) + 0.7`, as the cover badge ~389), 3D and 2D. A tap on a candidate previews it (today's preview) and shows a larger "▶" confirm marker over it; a tap on that marker (or on the previewed model again) activates. Remove the card's Activate button. Hit-test the marker before the models (`tapped`, `GameScreen.kt` ~54).
5. **APP-86** Top-left row: Menu (☰) and Undo (↶, the same `onUndo` and `canUndo`); remove ☰ from the action bar and the bottom-left menu pieces; the top bar keeps the turn/VP.
6. **APP-87** `HudCameraBar` keeps three buttons: reset (frames the match's starting shot, APP-95's deployment view once it exists; today's "home" framing until then), whole field, 2D view; one row in the top-right corner (`CAMERA_TOP` at the top inset), sizes ×1.15 (`HudLayout.CAMERA_SCALE`).
7. **APP-83** Landscape `sheetMod`: width `0.30 × screen width`, right edge with a margin, top under the camera row plus a gap, bottom above the top of the action bar's and the message area's `hudRect`s plus a gap; never full height. `HudLayout.sheetBounds(...)` as a pure function.
8. **APP-91** The game menu: Menu opens a left panel (`HudGameMenu`): the log (today's history list, the drawer's log; APP-92 replaces its content), **Options** (opens the first screen's Options over the match and returns to it), **End / Restart** (a small dialog: End match → `onExit`, Restart → `onRestart`, Cancel → close).
9. **APP-84** Sliding: `AnimatedVisibility` with `slideInHorizontally`/`slideOutHorizontally` for side panels (model sheet from the right, game menu and drawer from the left) and `slideInVertically`/`slideOutVertically` for bottom and top pieces (action bar, target card, messages, roll strip, deployment row later); 200-250 ms; one helper `HudSlide(edge)` so later pieces use it too.

## Tests
`HudLayoutTest`: the counter, the top-left row and the camera row never meet; the sheet bounds keep the gaps from the action bar, the message area and both edges in landscape at 16:9 and 20:9. App compile and app tests; the quick suite before delivering. 07: smoke check steps 4 (activate a model: marker, confirm marker) and 16 (camera row) reworded; no new phone test.

Commits: one per ID (`APP: APP-80 force counter at the bottom right`, …), or shared where two change the same lines (say so in the Outcome).

## Amendment (2026-12-17, APP-83)
Christian confirmed (2026-12-17): the 30% side panel is for landscape; portrait keeps today's bottom model sheet.

## Execution log (APP-80)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-17T18:37:33-05:00 | 2026-12-17T18:42:10-05:00 | 5m | a44d98f | done (Opus, tagged Sonnet); stale check: small drift |

Started 2026-12-17T18:37:33-05:00 · Resolved 2026-12-17T18:42:10-05:00 · Elapsed 5m · Active 5m

## Execution log (APP-79)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-17T18:42:10-05:00 | 2026-12-17T18:42:40-05:00 | 1m | e315f39 | done (Opus, tagged Sonnet) |

Started 2026-12-17T18:42:10-05:00 · Resolved 2026-12-17T18:42:40-05:00 · Elapsed 1m · Active 1m

## Execution log (APP-81)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-17T18:42:40-05:00 | 2026-12-17T18:43:22-05:00 | 1m | 30e9fb2 | done (Opus, tagged Sonnet) |

Started 2026-12-17T18:42:40-05:00 · Resolved 2026-12-17T18:43:22-05:00 · Elapsed 1m · Active 1m

## Execution log (APP-82)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-17T18:43:22-05:00 | 2026-12-17T18:45:27-05:00 | 2m | 299560f | done (Opus, tagged Sonnet) |

Started 2026-12-17T18:43:22-05:00 · Resolved 2026-12-17T18:45:27-05:00 · Elapsed 2m · Active 2m

## Execution log (APP-86)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-17T18:45:27-05:00 | 2026-12-17T18:46:45-05:00 | 1m | f0b8fb6 | done (Opus, tagged Sonnet) |

Started 2026-12-17T18:45:27-05:00 · Resolved 2026-12-17T18:46:45-05:00 · Elapsed 1m · Active 1m

## Execution log (APP-87)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-17T18:46:45-05:00 | 2026-12-17T18:48:09-05:00 | 1m | f0f6674 | done (Opus, tagged Sonnet) |

Started 2026-12-17T18:46:45-05:00 · Resolved 2026-12-17T18:48:09-05:00 · Elapsed 1m · Active 1m

## Execution log (APP-83)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-17T18:48:09-05:00 | 2026-12-17T18:49:27-05:00 | 1m | 6ce922c | done (Opus, tagged Sonnet) |

Started 2026-12-17T18:48:09-05:00 · Resolved 2026-12-17T18:49:27-05:00 · Elapsed 1m · Active 1m

## Execution log (APP-91)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-17T18:49:27-05:00 | 2026-12-17T18:51:02-05:00 | 2m | 2c3dd87 | done (Opus, tagged Sonnet) |

Started 2026-12-17T18:49:27-05:00 · Resolved 2026-12-17T18:51:02-05:00 · Elapsed 2m · Active 2m

## Execution log (APP-84)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-17T18:51:02-05:00 | 2026-12-17T19:17:30-05:00 | 26m | 45e41ea | done (Opus, tagged Sonnet); engine quick suite, slow classes, push and docs close-out for all nine |

Started 2026-12-17T18:51:02-05:00 · Resolved 2026-12-17T19:17:30-05:00 · Elapsed 26m · Active 26m

## Outcome (2026-12-17)
**Intent.** Christian's Match screen review: the HUD's corners and panels rearranged so the map stays clear: no lists of models to activate, the two forces counted at the bottom right, a ring under every model, markers to pick and activate a model, Menu and Undo at the top left, three camera buttons at the top right, a narrower model panel that keeps clear of the rest, a game menu, and panels that slide.

**Applied solution** (one commit per ID, all run by Opus though tagged Sonnet; 54 app tests and the engine quick suite and slow classes green):
- APP-80 (a44d98f): `HudRosterRail` removed; `HudForceCounter` (`HudActionBar.kt`) at the bottom right: each side's badge (a disc in the faction's colour with its initials, ringed in the side's colour; no art yet, APP-103 (finding)), its count of models not Out of Action, "vs" between. `HudLayout.counterBottom` lifts it above the prompt sheet, and in portrait above the wrapped action bar or a move or aim waiting for ✔. In landscape the action bar ends left of it (`COUNTER_WIDTH`).
- APP-79 (e315f39): the fps label only with Options > Show timings, at the top left under the Menu row (3D only, as before).
- APP-81 (30e9fb2): a thin ring of radius `Geometry.radius(baseMm)` under every model in the side's colour, drawn before the selection rings (3D `drawHdOverlay`, 2D `drawTokens`); a model on the move has none until it stands.
- APP-82 (299560f): a gold chevron over each model that can activate; a tap previews it and shows a larger ▶ marker; a tap on the marker (hit-tested before the models, `ActivateMarks`) or on the model again activates it. The Activate button and its ☰ are gone, and so is the `ui.map.activate` text.
- APP-86 (f0b8fb6): Undo (↶) beside the Menu at the top left, the same `s.undone()` the game panel uses, dimmed when nothing can be undone; ☰ left the action bar.
- APP-87 (f0f6674): `HudCameraBar` is one row of three, 15% larger (`CAMERA_SCALE`): ⟲ reset (the starting angle and the starting framing; APP-95's deployment view replaces it later), ⤢ whole field, 2D/3D. In landscape it sits in the top right corner. **Differs from the plan:** in portrait it stays under the Menu row's height, because the two rows meet on a 360 dp wide screen. The calculation bars now end left of it in landscape too.
- APP-83 (6ce922c): `HudLayout.sheetBounds` places the landscape model sheet at 30% of the width (220 dp at least), 8 dp from the right edge, under the camera row, above the action bar, prompt sheet, caption and force counter, never full height; portrait keeps the bottom sheet (amendment).
- APP-91 (2c3dd87): Menu opens `HudGameMenu` at the left: Options (the first screen's `OptionsScreen` over the match, back returns), End / Restart (dialog: Restart match, Quit, Keep playing, reusing the leave texts) and the log (the drawer's `LogBody`). **Added to the plan:** a "Game panel" button, since APP-86 took ☰ off the action bar and Black Heart, Blessing set-aside and the other choices there live only in that panel.
- APP-84 (45e41ea): `HudSlide(visible, edge)` (`HudSlide.kt`, 220 ms with a fade) and `rememberLast` (a panel sliding out keeps what it last showed): the model sheet from the right (bottom in portrait), the game menu and game panel from the left, and from the bottom the action bar, target card, prompt sheet, move confirmation, the opponent's caption in both views and the roll strip (from the top when it sits there). The point-aim row and the force counter do not slide.

Tests: `HudLayoutTest` (no overlaps at 800 × 360 and 360 × 800 with the counter, the camera row placement, `counterBottom`, the counts and badge letters, the marker position, `sheetBounds` at 16:9 and 20:9, the game menu opening at the left, a panel sliding in and out); `NoHardcodedUiTextTest` and `LanguageTest` for the new and removed texts.

**Left out.** Faction logo art stays APP-103 (finding). The APP-54 phone test still describes the roster rail: APP-104 (finding).

**Phone test.** Smoke check steps 4, 13 and 16 reworded (07); no new phone test.
