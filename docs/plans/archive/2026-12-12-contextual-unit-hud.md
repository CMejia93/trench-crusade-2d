# Tactical HUD: unit information only when it matters, status in one place (plan)

Written against commit 93d6698 (2026-12-12). No code changed. Lane: APP (`GameScreen.kt`, `Sidebar.kt`, `Board.kt`, `HdBoard.kt`, `Options.kt`;
no engine change). Covers two requests: a BG3/XCOM-style contextual HUD that gives the map as much of the screen as possible, and **unit status
shown only in the unit status panel**.

## Where the space goes today (landscape, `GameScreen.kt:~327-445`)
- **Left `Sidebar`**, `0.21 × width` clamped to 224-272 dp: tab bar (⚔ actions / ≡ log / ☗ units), pace, undo, ?, ✕; map tools row; the
  `ActiveBanner`; the scrolling `ActionBody` (every prompt: deploy list, pick a unit, move/dash pills, attack cards, casts, Blood Markers,
  injury spending, Altar/Sloth/Envy prompts…); the `Footer`.
- **Right `LogPanel`**, `0.16 × width` clamped to 176-224 dp: scenario pill, the inspected unit's `UnitSheet`, its action history, preview
  targets, the last 3-6 roll cards.
- On an 800 dp-wide phone that is **400-500 dp of panels: the map gets about half the width**, always, including during the AI's turn when
  most of the panels say nothing new.
- Portrait: map on top, the sidebar in the bottom half.

## Where unit status shows today (the second request)
| Place | What it shows |
|---|---|
| `ActiveBanner` (top of the left panel) | Stood up, Moved, Dashed, Shot, Fought, Can dash, Tough, blood, sin, blessing |
| `UnitCard` (the pick-a-unit list in `ActionBody`) | Down, Tough, blood, sin, blessing |
| `UnitsBody` (☗ Units tab) | Down/Out, Activated, Tough, blood, sin, blessing |
| `UnitSheet` (right panel) | ☠ / Down / ♥, 🩸 blood, sin, ✦ blessing, ✚ Tough (used), ✓ acted, Flying, plus stats |
| 2D map tokens (`Board.kt:504-540`) | blood pips (lower rim), sin pips (top), blessing pips (right), a Down arrow, greyed when Down/acted |
| 3D standees (`TableRenderer.kt:399`) | dimmed when Down or acted (no pips yet) |
Five places repeat the same markers. The request: **one unit status panel holds the status**; everything else just identifies the unit.

## What the reference games do (research summary)
- **XCOM 2:** a small **unit flag** over each model (HP pips and a cover shield beside them) and an **ability bar** at the bottom centre that
  appears for the active soldier; enemies in sight are listed as small heads at the bottom right; choosing a target opens a **shot panel**
  with the hit chance and its breakdown. Moving shows cover and flank icons at the destination.
- **Baldur's Gate 3:** the **hotbar** with the active character's portrait at the bottom; **turn order** portraits along the top; hovering an
  enemy shows its name, health, level and **conditions at the top of the screen**; a full **Examine** sheet opens on demand.
- **Mobile tactics in general:** little screen, no hover, so information goes into **contextual panels that appear when a model is touched**,
  and the permanent HUD is kept to an anchor or two.
Common pattern: the map is full screen; a compact **active-unit card + action bar** at the bottom while you act; a **target card** while you
aim; a **detail sheet** only on request; everything else hidden. That is the design below.

## Design: "Tactical HUD" layout
The map fills the screen. Over it, in layers, only what the current moment needs:

```
┌ ☰  T2/4 · VP 3–1 ────────── [odds / charge / tests bars] ──────────── 2D/3D ⟲ ⟳ ┐
│                                                                          − + ⤢ ? │
│                                                                                  │
│                               M  A  P                              ◉ roster rail │
│                                                                    ◉ (your units,│
│                                                                    ◉  tap = look)│
│ ┌ UNIT STATUS ───────────┐                               ┌ TARGET ─────────────┐ │
│ │ ◉ Sniper Priest   ✓ ▾ │                               │ ◉ Hell Knight  🛡   │ │
│ │ 6" +1 +0 🛡1  🩸1 ✚    │  [👣Move][⚡Dash][🎯Shoot▾]     │ 58% hit · 22% down  │ │
│ └────────────────────────┘  [✝Cast▾][⚔Fight][■ End]       └─────────────────────┘ │
└──────────────────────────────────────────────────────────────────────────────────┘
```
1. **Unit status panel** (bottom left, about 240 × 72 dp collapsed): the **only** place markers and states appear: name, glyph, Move /
   Ranged / Melee / Armour, and the status row (Down/Out, blood, sin, blessing, Tough/used, Flying, acted, plus this Activation's Moved / Dashed /
   Shot / Fought and COVER Keyword). It shows the unit that matters: the active one; during deployment the selected one; when you tap any model
   (yours or an enemy) that one, with a ✕ to go back. **▾ expands it** to the full sheet (today's `UnitSheet` + abilities + equipment +
   `ActionHistory`) as a bottom sheet over the lower half of the map. Hidden when nobody is active and nothing is selected.
2. **Action bar** (bottom centre, only on your `PickAction`): one 48 dp button per kind: Move, Dash (the `ModePills` toggle becomes two
   buttons), Shoot ▾ / Fight ▾ / Charge ▾ (a ▾ opens that kind's weapons and targets: today's attack cards), Cast ▾, special ACTIONs, Black
   Heart and Blessing set-aside as small toggles, **End**. Disabled buttons are shown greyed, with the reason on long-press.
3. **Target card** (bottom right): while an attack, charge or spell is armed or a target is tapped: target name, a 🛡 when it is in cover
   from the attacker (cover-indicator plan), hit / down / out chances, "How is this calculated?". The odds bar at the top stays as today.
4. **Prompt sheet**: every prompt that is a choice rather than an action (Deploy list, pick a unit to activate, Go First, Stray Shot, Pay
   Sin, Blood Markers on an attack, injury spending, charge wrap, Altar / Sloth / Envy prompts) opens in a **bottom sheet** over the lower
   third of the map, hosting today's `ActionBody` branches unchanged. The map above stays live for taps.
5. **Top bar** (one thin row): ☰ (menu drawer: undo, pace, guide, restart, quit, log, all units), turn and VP chip, the calculation bars
   (already there), the map tools on the right (2D/3D, ⟲ ⟳, − + ⤢ ?).
6. **Roster rail** (right edge, BG3's portraits): small round tokens of your models, acted ones dimmed, Down ones greyed, **no marker
   counts** (status lives in the panel). Tap = select (the panel shows it, the camera frames it); during "pick a unit" the candidates glow and a
   second tap activates. A toggle at the top flips to the enemy list.
7. **Log and dice**: the log moves into the ☰ drawer ("Log"). Each new roll shows for about 2 s as a small **roll toast** under the top bar
   (today's `RollCard`, compact), tap to pin it, and the last rolls are in the drawer.
8. **The AI's turn**: only the top bar, the caption at the bottom and the **unit status panel of the acting AI model** (so you see its
   state), plus the cover markers relative to it (cover-indicator plan). The action bar and sheets are hidden.
9. **Portrait**: the same layers; the action bar wraps to two rows; panels and sheets take the full width.

### Status only in the unit status panel (request 2)
- Remove the pills from `ActiveBanner` (the banner itself goes: the panel replaces it), from `UnitCard` and from the units list; those
  rows keep glyph, name and cost/Move only. **"Activated" and "Down" stay as dimming of the token**, not as words.
- Map tokens (decided 2026-12-12): by default no pips on 2D tokens or 3D standees, only the Down/acted dimming. Marker pips stay available
  behind Options > In a match > "Marker pips on the map", **off by default** (2D: today's pips; 3D: none until the HD-2D pips phase).
- The roster rail and target card show no marker counts either; the target card shows only what affects the attack (cover, chances).

### Settings and migration
- **The Classic panels are dropped** (decided 2026-12-12). While the phases are under way, a developer switch (`Settings.hudLayout`, not
  shown in Options) keeps the old layout reachable, so main always has a playable screen; the last phase deletes it and the switch.
- **Built from the current components, not from scratch.** Nothing is copied. Each piece is moved out of `Sidebar.kt` into its own small
  composable (in new files `HudUnitPanel.kt`, `HudActionBar.kt`, `HudPrompts.kt`, `HudDrawer.kt`), the old panels call the moved piece while both
  layouts exist, and the HUD calls the same piece. So the logic (prompt flows, `stale()` checks, Undo, Black Heart and Blessing toggles, injury
  spending) is written once, and nothing is re-implemented. Git keeps the old screen (tag the commit before the deletion, `pre-hud`).
- Nothing in the engine changes: every element reads the same `Prompt`, `ViewState` and session calls as today. The prompt flows of
  `ActionBody` are hosted, not rewritten, so no rule logic moves.

## Phases
| Phase | What | Days |
|---|---|---|
| H0 | Inventory: every element of `Sidebar`, `Footer`, `ActiveBanner`, `LogPanel` mapped to its HUD home (table in the PR) | 0.25 |
| H1 | HUD shell: full-screen map, top bar with ☰ drawer (undo, pace, guide, restart, quit, log), layout switch in Options | 1 |
| H2 | Unit status panel (collapsed + expanded sheet) from `UnitSheet`; status removed everywhere else (request 2); token pips per the decision | 1 |
| H3 | Action bar from the `PickAction` branch of `ActionBody` (ModePills, attack cards, casts, specials, Black Heart, Blessing, End) | 1.5 |
| H4 | Prompt sheet hosting the other `ActionBody` branches; target card | 1 |
| H5 | Roster rail; roll toast; AI-turn behaviour | 1 |
| H6 | Portrait arrangement; phone check on a small phone and a tablet | 0.5-1 |
| H7 | Delete the Classic panels and the switch (tag `pre-hud` first) | 0.25 |
Total about 6-7 days, `[THREAD]`. H2 alone delivers request 2 in the Classic layout too, so it can ship first.

## Checks
- PC app compile after each phase. No Compose UI tests today (BUILD-7); keep each phase small and phone-checked.
- Map share: at 800 × 360 dp the map should use the full width with panels collapsed (today about 50%).
- Every prompt type still reachable: walk through a Court game (Sin, Altars), an Envy game, a Sultanate game with Blessing/Blood Markers and
  injury spending, a charge wrap, Go First, Stray Shot.
- fps: the HUD must not recompose the board; keep panel state out of `BoardPane`/`HdBoardPane` parameters (APP-8's note on `Sidebar`
  recomposition applies).

## Proposed backlog items
- **APP-27** [CODE]: unit status only in the unit status panel: remove marker and state pills from `ActiveBanner`, the pick-a-unit cards
  and the units list; token pips per the decision (H2 of `docs/plans/2026-12-12-contextual-unit-hud.md`, works in the current layout).
- **APP-28** [THREAD] (after APP-27): Tactical HUD layout (H1, H3-H6): full-screen map, top bar + ☰ drawer, unit status panel, action bar,
  target card, prompt sheet, roster rail, roll toast; Classic panels deleted at the end (H7).
- **APP-29** [PHONE]: check APP-27 and each APP-28 phase on the phone (landscape and portrait).

## Sources (research, 2026-12-12)
- ufopaedia.org, "Indicators (LWR)": XCOM unit flag, HP pips, cover shield, enemy heads at the bottom right.
- gamedeveloper.com, "A Deep Dive Into XCOM and XCOM 2": partial and full cover.
- gamepressure.com, Baldur's Gate 3 "Interface" and "How to read character statuses": hotbar, portrait, conditions shown at the top for a
  highlighted enemy.
- kotaku.com, BG3 settings: tooltips on hover, Examine sheet.
- gamesradar.com, BG3 combat guide: turn order at the top of the screen.
- gamedev.net, "Simplicity vs complexity": on mobile, information goes into contextual menus that appear when an object is touched.

## Progress (2026-12-13)
- H3 (0ccd5e9): `HudActionBar` at the bottom of the map on your Activation: Move, Dash, one button per attack kind with its count, ☰, End; a kind opens the drawer on its list (`HudBridge.cat`). The drawer no longer opens by itself on PickAction or PickModel.
- H4 in part (a4a2eef): `HudTargetCard`, an armed attack shown over the map with target, cover, chances, Fire / ☰ / ✕. Left: the prompt sheet (mid-roll prompts still open the drawer).
- H5 (a4a2eef, 91de339): `HudRosterRail`, your models down the right edge, a tap previews, "▶ Activate" activates; the roll card (APP-47). AI turns keep the drawer shut.
- Left: H4 prompt sheet, H6 portrait, H7 delete the Classic panels and the switch (after the phone check of H3-H5).

## Amendment (2026-12-17, code)
**Recommended model:** [Opus]. Christian (2026-12-17): every plan states the model to start it with; the tag on its 03 line.

## Amendment (2026-12-18, APP-104)
Written against commit 48b0027 by the planner. APP-80 to APP-91 (2026-12-17) removed the roster rail H5 built and moved the drawer behind the Menu's "Game panel", so the APP-54 phone test that gates H7 described a layout that is gone. APP-104 (backlog, placed first among the ranked plans) rewords APP-54; H7 still waits for APP-54 to pass, now in its reworded form. When H7 runs, it also deletes whatever is left of the rail (`HudRosterRail` was removed in a44d98f; check for leftovers) and keeps the force counter, markers, Menu row and sliding panels. Nothing else changes.

## Progress (moved from the 03 entry on 2026-12-18, verbatim)
- **APP-28** [THREAD] [Opus] (🔒 H7 waits for phone check APP-54, now reworded by APP-104 and ready for Christian; nothing else is left) (H1 done af3c290, H3 done 2026-12-13): tactical HUD layout. Done: H1 shell, on by default since APP-47 (Options > "Full-screen map (tactical HUD)"): full-screen map, top bar with ☰ and turn/VP, the game panel as a drawer that opens on your choices; H2 status came with APP-27; H3 action bar (Move, Dash, one button per attack kind, ☰, End) at the bottom on your Activation, the drawer opening on the list asked for; H4 target card (an armed attack: target, cover, chances, Fire / ✕ over the map; prompts still in the drawer); H5 roster rail (your models down the right edge, tap to preview, tap again to activate, with an Activate button) and the roll card. Also done (plan "Progress", corrected by the 2026-12-14 audit): the target card (`HudTargetCard`, H4 part, a4a2eef) and H5 (`HudRosterRail`, roll card, a4a2eef / 91de339). H4 prompt sheet and H6 portrait done 2026-12-15 (869ce0e). Left: removing the old layout and the switch (H7). Plan: `docs/plans/2026-12-12-contextual-unit-hud.md`, "Amendment (2026-12-18, APP-104)" (APP-54 is reworded by APP-104 (backlog) first).

## Execution log (APP-28)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-15T02:19:11-05:00 | 2026-12-15T03:46:13-05:00 | 1h 27m | 869ce0e | H4 and H6 done; left: H7 (waits for phone check APP-54) |
| 2 | 2026-12-28T12:30:31-05:00 | 2026-12-28T12:49:45-05:00 | 19m | c6e07c42 (PR 350) | done: H7 |

Started 2026-12-15T02:19:11-05:00 · Resolved 2026-12-28T12:49:45-05:00 · Elapsed 13d 10h · Active 1h 46m

Stale check (session 2): the panels had grown since the plan (APP-182, APP-255, APP-260 gave the full-screen map its own ways); no step changed.

## Outcome (2026-12-15): APP-28
- **Intent:** choices in the middle of a roll no longer open the drawer over the map, and the HUD works in portrait.
- **Applied solution (869ce0e):** `HudPrompts.kt`, a sheet along the bottom edge with the same content as the drawer; it folds to a "Your choice" chip, and the list button opens the full drawer. Portrait: the action bar wraps, the target card takes the full width, and the rail and roll strip make room.
- **Tests:** `HudLayoutTest` covers the sheet while deploying in both orientations, and which prompts it takes. Full run: 1601 tests, 0 failed, and TemplateSynergyTest passed.
- **Choices made while Christian was away:** the sheet takes 42% of the height in landscape and 40% in portrait; in landscape its buttons sit beside the list; Game Over still opens the drawer.
- **Left out:** H7, removing the Classic layout. **Phone test:** 07 APP-54, steps 10 and 11.

## Outcome (2026-12-28): APP-28 H7
- **Intent:** one match layout, the full-screen map; the Classic panels and their switch go.
- **Gate:** H7 waited for phone check APP-54, of which only step 8 (👁 while aiming at a point) had no result. Christian chose on 2026-12-28 to remove the layout without waiting; step 8 stays open in 07 and checks only the full-screen map.
- **Applied solution (c6e07c42, PR 350):** gone are `Sidebar`, `LogPanel`, `CastFlow` and the other pieces only they drew, `Settings.hudLayout` and its Options row, the map's own button column with its compass, the "Aim at" bar, `classicCtl` and the target helpers of the old panel (`aimsShot`, `rangedCasts`, `eyeCast`, `eyeOption`, `pointToTarget`). `ActionBody` and `Footer` hold only what the prompt sheet shows. 70 texts nothing shows any more left both catalogs. A phone that had the switch off gets the full-screen map. No roster rail was left over.
- **Tests:** the app tests (590) and the engine's text tests (38) pass; the tests of the removed code went with it.
- **Different from the plan:** the terrain legend (the `?` button) went too: only the Classic layout opened it, the HUD dropped it in APP-87. So did the speed button inside a match; the speed stays in Options.
- The last commit with the Classic layout is tagged `pre-hud` (2ed633c6).
- **Phone test:** 07 APP-54, step 8.
