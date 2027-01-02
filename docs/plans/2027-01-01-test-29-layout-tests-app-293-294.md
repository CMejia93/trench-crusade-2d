# TEST-29: the layout tests APP-293 and APP-294 left unwritten

Written against d8d4cf18. **Model:** [Sonnet]. **Size:** about 45 minutes, one commit, tests only. **Order:** after RULES-42, which adds to the same `HudLayoutTest.kt`.

**Collisions checked (d8d4cf18):** RULES-42 (being built on the laptop, not merged): `Sidebar.kt`, `InteractiveSession.kt`, `Protocol.kt`, `MatchRecord.kt`, `Ai.kt`, `GameAttacks.kt`, `GamePreviews.kt`, `GameRolls.kt`, `HudLayoutTest.kt`, both catalogs; ordered after it. TEST-28 (quick finding): `SpellSheetTest.kt`, `UpdateCheckTest.kt`; none, and one thread can do both. Open PRs 147 (APP-167) and 146 (APP-164): old, they rebase on the others.

## Steps
Build on what is there: `startActing()`, `boxes()`, `noOverlaps`, `checkQuestion` (~492) and `checkEndNote` (~551) in `app/src/test/kotlin/tc/app/HudLayoutTest.kt`. Wait with `rule.until` (`Waits.kt`), never with a fixed time.
1. **Long questions** (`HudLayoutTest`, 360x640 and 640x360, English and Spanish): `SpendOnAttack` with 6 markers, `PaySin` and `PickForce`: the last answer can be scrolled to, is then whole on the screen, and its tap answers.
2. **A cell at the edge** (`SelectionTest`): with a question up that asks for a cell, one at the table's edge under the sheet is dragged clear of it and tapped; the answer is that cell.
3. **Notes** (`HudLayoutTest`): one for an opponent's action and one for a reaction, sent through `fxListener`: in portrait over the bottom row, in landscape in its middle; with `Prompt.Deploy` and with a question's row of targets, in the bottom row, meeting neither.
4. **The camera's band**: while a portrait note is up over the bottom row, `hudRects.now` keeps `BAR_ROW + GAP` for it, and gives it back after.
5. **A question over its open hit roll**: dice and sheet on opposite sides, nothing overlapping; the same with a unit's summary open; a number key inside the guard (`GUARD_MS`) answers nothing, after it the answer of that number.

A test that fails because the app is wrong: fix it here if it is a line or two, otherwise a finding, and leave the test out.
**Run:** `:app:testAndroidHostTest` and CI. **07:** nothing.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
