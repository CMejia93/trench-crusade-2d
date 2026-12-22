# APP-184, APP-185: panels by orientation, a half-height landscape bar, one kind of notification (plan)

Written against 3503bb7 (main, 2026-12-22, the planner). No code changed.

**Lane, model, size:** one thread, [THREAD] [Opus]. APP-184 1.5-2 h, APP-185 30-45 min. First of the 2026-12-22 HUD items: the others use its places.

## Christian's asks (2026-12-22)
- "Optimize UI layout for portrait and landscape (panels slide from below and above when in portrait and from the sides in horizontal)."
- "On landscape mode make action bar half as high as in portrait."
- "When the opponent's turn ends the notification panel covers the unit action panel and the format is different than a regular notification (different panel size with icons); standardize: all should have icons and a message."

## Today (3503bb7)
Places are computed in `HudLayout` (`HudCamera.kt`), drawn in `GameScreen.kt` with `HudSlide(edge)`. In landscape only the prompt sheet (left, APP-180) and the model sheet (right) come from the sides; the spell sheet, target card and deployment row come from the bottom. Bar buttons are 48 dp high in both (`BAR_BTN_H`).
Notifications are two components: `EndToast` (`InfoUi.kt` ~178, two lines, stripe, above the bar's room) and the opponent's caption (one line, drawn by each board at 10 dp from the bottom: `Board.kt` ~1306, `HdBoard.kt` ~448), which lies where the bar goes. And `endNote` clears only on `PickAction`, the next action or a tap, while `quiet` hides the bar as long as it shows: when the turn passes to you the note holds the bar's place.

## APP-184
1. `HudLayout.edgeOf(panel, wide)`, pure, one table for all:
   | Panel | Portrait | Landscape |
   |---|---|---|
   | Prompt sheet, spell sheet | bottom | left |
   | Model sheet | bottom | right |
   | Target card | bottom | right |
   | Deployment row | bottom | left, a scrolling column, "Deploy the rest" under it |
   | Roll history, roll strip | top | top (Christian's pull-down handle, APP-136) |
   | Action bar, move bar, notification | bottom | bottom |
2. Bounds beside `sheetBounds` and `promptSideWidth`: side panels run from under the ☰ row or camera row to above the bar or scoreboard. `ViewInsets` takes the right side too (`momentInsets` has only `left`), and the deployment camera frames the zone clear of the column.
3. Landscape bar: buttons 24 dp high (half of 48), icon and label on one line, the count after the label; under 72 dp wide the label goes and its text stays for TalkBack. The touch area stays 40 dp high (it reaches past the drawn button). `INSET_BOTTOM` follows. Portrait is unchanged.
4. A panel never opens over another from the same side: opening one closes the other, except a prompt that must be answered, which wins.

The target card and spell sheet moves are kept small: APP-182 replaces both.

## APP-185
5. `HudNote(icon, message, side, onTap)`, one composable: icon box at the left, message (at most 2 lines), a stripe in the side's colour, one width (340 dp or the screen less 24) and one minimum height. `Notes.of(fx, ...)` and `Notes.of(endNote)` give its content; every kind has an icon (the neutral dot goes: a rule's own end uses 📜). "TURN n · ACTIVATION ENDS" folds into the message.
6. Drawn once by `GameScreen`, above whatever runs along the bottom (bar, row, sheet), never over it; both boards lose their caption. One at a time, the newest wins. A tap on an action's note opens the acting model's sheet, on an end's note skips the pause, as today.
7. The note no longer hides the bar once the turn is yours: `quiet` counts `endNote` only while `Prompt.Watching`. It goes at your next tap or action.

## Tests
`HudLayoutTest` at 360 x 640, 411 x 891, 640 x 360, 800 x 360, 1280 x 800: every panel slides from its edge, no overlaps, the landscape bar's drawn buttons are half the portrait height with a 40 dp touch area; the note never meets the bar, including the moment the turn passes to you (failing test first). `NotesTest`: every motion and end reason has an icon and a message. App compile, `:app:testDebugUnitTest`; no engine suite.
07: smoke steps 3, 4, 14 and 15 reworded; a phone-only test for the landscape bar's touch size.

Commits: `APP: APP-184 panels by orientation, half-height landscape bar`, `APP: APP-185 one notification, clear of the action bar`.

## Execution log (APP-184)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|

## Execution log (APP-185)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
