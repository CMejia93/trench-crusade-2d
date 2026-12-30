# APP-293: in portrait the notifications take the action bar's place (plan)

Written against 32d3d9e3 (planning conversation, 2026-12-30). Read in the code, not run. No code changed.

**Model, size:** [Sonnet], 35 to 45 min, one pull request, no gate.
**Collisions checked (32d3d9e3):** PR 427 (RULES-40, APP-287): `GameScreen.kt`, `HudLayoutTest.kt`, other lines; start from a `main` that has it if it is merged. APP-291, APP-288 (backlog): `GameScreen.kt`, other functions; ordered, this one before APP-288, whose framing then reads the band of step 3. APP-292 (backlog): `GameScreen.kt`, the ghost only; ordered. APP-289, MOVE-29 (backlog): no shared file. APP-262, APP-263, TEST-26, TEST-27 (findings): `GameScreen.kt` and `SelectionTest`, other lines. APP-146, APP-36, APP-103: none. Open PRs 146 and 147: leftovers of finished items.

## Asked (Christian, 2026-12-30)
"while on portrait view use the same space that the action bar uses for the notifications (as actions can't be chosen while notifications show up)"

## Today
Since APP-283 the notification is in the centre of the bottom row: 114 dp wide at 360, its text at 10 to 11 sp. The place over that row is empty meanwhile, except here:
| Notification | Can you choose something at the bottom while it shows? |
|---|---|
| The opponent's action, and a reaction in your turn | No: `acting` hides the bar and the row of units |
| The end of an Activation, while the opponent goes on | No: `Notes.quiet` is false |
| The same, once it is your turn to pick a unit | **Yes**: the row of units comes at once and the note stays 2 s (`NOTE_MS`) or until a tap (APP-283) |
| The same, while you place units (`Prompt.Deploy`) | **Yes**: the deployment row or the ✕ ✔ of a placement; the note stays until a tap |
| Any of them, when a question asks for a target (`TargetKind.ANSWER`) | **Yes**: its row of targets does not wait for the note |

During your own Activation's choices (`Prompt.PickAction`) none shows, so the action bar itself never meets one.

## Decided
- Portrait: a notification stands over the bottom row, in the action bar's place, at the grid's full width.
- **A menu always wins the place.** In the three "Yes" cases the note is in the bottom row's centre, as today. Nothing you can choose waits for a note.
- Only the notifications move. Why a tap did nothing, the cover, and what to deploy stay in the top row: they show while you choose. "Your choice" (a folded question) stays in the bottom row, whose centre is otherwise empty; Turn and ☰ ↶ keep their columns.
- Which notifications there are, how long they stay and what a tap on one does: as today.
- Landscape: as today.

## Steps
All in `app/src/commonMain/kotlin/tc/app/`.
1. **The place** (`GameScreen.kt` ~1676): `noteUp = !wide && menusH == 0.dp`. Up: `menusAt`, `width(grid.side)`, `heightIn(min = HudGrid.BAR_ROW)`; else the modifiers of today. One `HudSlide` and one tag `hud-note`: remember the note together with its place (`rememberLast(note?.let { it to noteUp })`), so a note that slides out as the bar comes in does not jump to the bottom row first. When the row of units comes in under a note that stays, it goes to the bottom row at once.
2. **The text** (`HudNote`, `InfoUi.kt`): up, at most 13 sp and 3 lines, at most `HudGrid.CARDS_H` high, the icon to match; in the bottom row 2 lines, as beside a menu today (the 4 lines it has today with nothing over it go).
3. **The camera** (`hudRects.now`, ~1709): an action is framed before its note comes (`begun`), so its place is kept from the start: with no menu and `Notes.of(play?.fx, prompt is Prompt.Watching, begun = true) != null`, the bottom band is `HudGrid.BAR_ROW + GAP` higher in portrait. `hudInsets` (the bands at rest) and `menusH` do not change, so the camera does not move when a note comes or goes.
4. **The Eye view** (`eyeFloor`, ~1566): the plate stays over a note that is up (its measured height plus `GAP`).
5. **KDocs:** `HudNote`, `Notes`, `HudGrid`, `HudLayout.edgeOf` (its edge stays `BOTTOM`), the comments at ~1546 and ~1675.

## Tests
- `HudLayoutTest.checkEndNote`: portrait (360x640, 360x800, 411x891): the note is as wide as the bar was, its bottom where the bar's was, over Turn and ☰, meeting nothing; landscape as today. The bar comes back when the choice is yours, and at no moment of the slide is the note in the bottom row.
- The same with an action of the opponent and with a reaction in your turn (`fxListener`): up in portrait, no bar, a tap opens the acting model's sheet.
- `SelectionTest.theNoteOfTheLastActivationShowsWithTheRow`, portrait: up while you watch, in the bottom row once the row of units is there, the row there at once and usable; its tap and its 2 s as today. New: with `Prompt.Deploy` and with a row of targets for a question, the note is in the bottom row and meets neither.
- `HudGridTest`: the coverage with a note of two lines up (`BAR_ROW` high) is within the 15% of "nothing open"; the longest message (an end of an Activation with a reason, a long unit name, English and Spanish, 360 wide) is not cut.
- The band of step 3: the insets for an opponent's action are `BAR_ROW + GAP` higher before and after its note comes, and unchanged for your own actions. In 2D, a unit that acts at the table's bottom edge is not under the note; if it is, count the same band in `overMap`.
- Run: `:app:compileDebugKotlin`, `:app:testAndroidHostTest`, CI. Look once at the web page in portrait: an opponent's turn, then the start of yours.

**07:** smoke steps 4, 14 and 15, and step 1 of the test at ~78: in portrait the notification is over the bottom row, where the action bar goes, and moves to the middle of the bottom row while units or targets show; in landscape it is in the middle of the bottom row.

Commit: `APP: APP-293 in portrait the notifications take the action bar's place`

## Amendment (2026-12-30, APP-294)
APP-294 puts the questions in the action bar's place too: at the bottom in portrait. It runs first, and one thread can run both.
- **A question is a menu, so it wins the place.** One more "Yes" case: a question is open while a note shows (Sound the Retreat at a Turn's start, after the end of an Activation). `menusH` counts the open question after APP-294, so step 1's `noteUp` needs no change.
- **A folded question:** "Your choice" waits today until no note shows, as both use the bottom row's centre. With the note up that centre is free: show it when `note == null || noteUp`.
- **Tests, more:** in portrait an open question and a note meet nowhere, the note in the bottom row; folding the question sends the note up and shows "Your choice"; opening it again brings the note down.
- If this item is run first after all, nothing changes in its steps; APP-294 then adds these tests.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-30T18:16:32-05:00 | 2026-12-30T18:39:42-05:00 | 23m | 5a52ffd3 | done |

Started 2026-12-30T18:16:32-05:00 · Resolved 2026-12-30T18:39:42-05:00 · Elapsed 23m · Active 23m (APP-294 and APP-293 together)

## Outcome (2026-12-30)

**Intent.** In portrait the notifications use the action bar's space, which is empty while they show.

**Applied solution.** With no menu at the bottom the note stands over the bottom row at the grid's width (three lines at most, 13 sp); with a menu (units, targets, a placement, a question) it keeps to the bottom row's centre. An action is framed with that band kept, the Eye view's plate stays over a note that is up, and "Your choice" shows beside a note that is up. Commit 5a52ffd3.

**Different from the plan.** One pull request and one commit with APP-294.

**Checked.** App tests (660) and the web build; on the web page in portrait, the opponent's turn.

**Left out.** Some tests the plan lists: TEST-29 (finding).

**Phone test.** 07 smoke steps 14 and 15, and step 1 of the test at "APP-236".
