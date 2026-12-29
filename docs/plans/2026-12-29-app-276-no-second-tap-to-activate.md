# APP-276: a tap on the selected unit no longer activates it (plan)

Written against ccee5056 (planning conversation). Read in the code, not run. No book needed.
Size: about 15 min active. Model: [Sonnet].
**Collisions checked (ccee5056):** APP-271 (being built, uncommitted in `.worktrees/jygg9v`): `GameScreen.kt`, its changes are in other parts of the file, whichever is second rebases, no lock. APP-274, APP-275: `GameScreen.kt`, not `tap()`; Enter (and Space, which APP-275 adds) goes through `confirm()` and still activates. TEST-26 (finding): `SelectionTest.kt`, another test. Open PR 147 (APP-167): `GameScreen.kt` ~738, near but not these lines, it rebases on this.

## The request (Christian, 2026-12-29)
Disable double tap to activate a unit.

## Today
- There is no timed double tap. While you pick a unit (`Prompt.PickModel`), any tap on the one already selected activates it, however long after the first (`GameScreen.kt:730`, APP-82).
- Your turn starts with the nearest unit already selected (APP-187, `GameScreen.kt:963`), so there **one** tap on it activates it.
- The 2D map and the 3D table, on Android and on the web page, touch and mouse, all go through this one `tap()`. A tap on a card of the bottom row only selects.
- Other ways to activate, which stay: **▶ Activate** at the end of the bottom row (`HudPickRow`, tag `pick.activate`, every layout) and Enter on a keyboard (`confirm()`). Both call `activatePreviewed()`.

## After
A tap on the selected unit never activates it. It stays selected with its small panel open; if the panel was closed, or showed another unit, the tap brings the unit's own back. Only ▶ Activate and Enter activate.

## Steps
1. **Failing test first**, in `SelectionTest.checkWhilePicking` (portrait and landscape), before the "⤢" step: `stats.close`, then `keep.tap` on the selected unit brings its panel back; one more click on it, then `settle()`: `d.sent` is empty, the same panel is open and `pick.activate` still shows. Use a selected unit that is not under the bottom row (the test's `marks` check).
2. **`GameScreen.kt`, `tap()`, `Prompt.PickModel`:** replace the two `previewId == m.id` branches (729 and 730) with one: `previewId == m.id -> { Sounds.tapped(); if (!pcNow[0]) sheetId = null; statId = m.id }`. No call to `s.chooseModel` is left in `tap()`.
3. **Comments** that name the second tap: 716, 836 and 1065 of the same file.
4. **`docs/07-phone-tests.md`, smoke step 4:** "Tap ▶ Activate (or the model again): it activates." becomes "Tap the model again: nothing is activated, it stays selected. Tap ▶ Activate: it activates."

Not touched: the second tap that closes another unit's panel (APP-197), the taps of a move or a target, the Eye view's double tap that fires (`TargetRowTest`), the catalogs (no text mentions the second tap).

**Tests:** `SelectionTest` while working, then `:app:testAndroidHostTest` and the app compile, once. No engine change.
Commit: `APP: APP-276 a tap on the selected unit no longer activates it`

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
