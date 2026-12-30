# APP-294: the questions move to the menus' side (plan)

Written against ea38ed32 (planning conversation, 2026-12-30). Read in the code, not run. No code changed.

**Model, size:** [Sonnet], 60 to 75 min, one pull request, no gate.
**Collisions checked (ea38ed32):** APP-293 (backlog): `GameScreen.kt` (the note's place reads `menusH`), `HudLayoutTest.kt`, 07; amended, this one first, one thread can run both. PR 427 (RULES-40, APP-287): `GameScreen.kt`, `HudLayoutTest.kt`, other lines; start from a `main` that has it if it is merged. APP-291, APP-292, APP-288 (backlog): `GameScreen.kt`, `HudCamera.kt`, other functions; ordered, this one before APP-288, whose framing then reads the new bands. APP-289, MOVE-29 (backlog): no shared file. APP-262, APP-263, TEST-26, TEST-27, TEST-28 (findings): other lines. APP-146, APP-36, APP-103: none. Open PRs 146 and 147: leftovers of finished items.

## Asked (Christian, 2026-12-30)
"move the choices (for example displaying how many blood markers to spend before injury roll ) to the interaction panel (right side panel )"

This replaces, for the questions only, APP-284's "leftside information (summary status, choices, success rolls, etc)".

## Today
Every question opens in one sheet (`HudPromptSheet`), a section of the information's side (`HudInfo`): left in landscape, under the top row in portrait. `hudRoute` (`HudPrompts.kt`) sends 47 prompts there:
- Blood Markers: on an attack, on another roll, on the injury (dice, Bloodbath). Blessing Markers: on a roll, on the injury. Black Heart, Blood Magic, paying Sin Markers, taking markers, Raining Blood, the dice of Rend the World.
- Evade and where to, Blood Frenzy, Meat Shield, Blessed Icon, Favour of the Lord, Petty Noble, Mercurial Blade, Taedium Operandi, Morphean Mind, Unsummon, Mortal Suffering, Perversion, Fool's Reward, Scourge, Tempt Fate, Pain Engine, the Wheel, Wrack with Pain.
- Who goes first, Sound the Retreat, Rapid Redeployment, the Altar's place, mines, Self Sacrifice, Faithful Followers, the puppet's move, a Charge's wrap, the general `Choose`, `ChooseCell`, `PickForce` and the developer's `PickDice`.
- Not choices of a rule, but the same sheet with buttons: Game Over and a game stopped by an error.

The other choices are on the menus' side already: the action bar, the units, the targets (`StrayShot`, `AutomaticTarget` too), deployment, and ✕ ✔ of a move or a placement. No choice of the match is anywhere else.

## Decided
- **All 47 move together:** it is one sheet, so no question is left on the other side.
- **Landscape:** the question has the right side panel, `grid.side` wide and as high as the panel, in the bar's place. The left panel keeps the dice, the odds and the summary, so the hit's dice show beside the injury question.
- **Portrait:** the question is at the bottom, over the bottom row, where the action bar goes; as high as its answers need, at most `questionMax`, then it scrolls. The dice stay at the top.
- **With APP-293:** a menu always wins the place, and a question is a menu. While one is open the notification is in the middle of the bottom row; when it closes, the notification may take the place.
- **No answer by accident:** the question now comes where ✔ was just tapped, and "Roll" of the injury question stands at the bottom, as ✔ does. For the first 370 ms of each question (`SLIDE_MS` + 150) its panel takes touches and does nothing with them. Keys are not held.
- What is asked, the words, the order of the answers, ▾, "Your choice" and the number keys: as today.
- **Screen covered:** in landscape a question with its dice goes from 28% to 46%, as two side panels show instead of one: the share a target with its odds has today. 352 dp of table stay between them at 640. Portrait stays within 45%.

## Steps
All in `app/src/commonMain/kotlin/tc/app/`.
1. **The side** (`HudCamera.kt`): `HudLayout.edgeOf`: `PROMPT` goes with the menus (right, bottom).
2. **The panel** (`GameScreen.kt` ~1780): the `PROMPT` part leaves the `HudInfo` list and becomes a `HudSlide(promptShown, edgeOf(PROMPT, wide), menusAt)` beside the row of units, tag `hud-prompt`, content from `sheetPrompt`:
   - landscape: `size(grid.side, grid.panelH)`; portrait: `width(grid.side).heightIn(max = questionMax)`; both `.hudFrame(P.gold).keepTaps()`;
   - **`LocalNarrow` true in landscape**: `HudInfo` gave it, and without it the answers stand side by side in 144 dp;
   - `LocalChoiceKeys`, title, body and footer as now. In landscape the body takes the height left, so the footer's button is at the panel's bottom.
3. **What each side has** (`GameScreen.kt` ~1415-1436):
   - `infoOn` without `promptShown`; `menusW` and `restRight`: `grid.side` with it; `menusH`: the measured height of `hud-prompt` + `GAP` (until measured, `questionMax` + `GAP`); `restBottom`: `questionMax(0.dp)` + `GAP`, so the camera does not move as the question's height changes;
   - `restInfo`: instead of `promptShown`, a question while the open roll it is about shows (`rolls.shown?.open`);
   - `hudInsets` and `overMap`: the top band in portrait no longer counts the question;
   - `hudRects.now` (~1709): `hud-prompt` leaves `under`; `menusH` and `menusW` already count it.
4. **Portrait, dice and summary** (`infoShown`, `HudInfo.kt`): while a question shows, the top has the dice or, without dice, the odds or the summary, never two. `questionMax` gets the height of what is there (`rollsH`, else the summary's).
5. **The guard** (`HudPromptSheet`): keyed on the prompt, a `pointerInput` that consumes every event in the Initial pass for the first 370 ms. A press that began in that time stays consumed to its end.
6. **KDocs and comments:** `HudRoute.SHEET`, `HudPromptSheet`, `HudInfo`, `HudPanel`, `HudLayout.edgeOf`, `ActionBody` in `Sidebar.kt` ("under the dice, in landscape"), the comment at ~1645.

## Tests
- `HudGridTest`: `informationAndMenusEachHaveTheirSide` (PROMPT with the menus); the limits: portrait, a question at the bottom with dice, and with a summary, 45%; landscape, a question with its dice, 46% (28% before, by this request); `whatTheInformationSideShows` and `sectionsShareTheHeight` without PROMPT, and the portrait rule of step 4.
- `HudLayoutTest`, new, at 360x640, 411x891, 640x360, 800x360 and 1280x800, in English and Spanish, with an injury question over its open hit roll: `hud-prompt` stands where the bar stood (right edge and full height; or over the bottom row), the dice on the other side, nothing overlaps, "Roll" is whole on the screen. The same with a summary open, with the end-of-Activation note (Sound the Retreat at a Turn's start), and folded to "Your choice" and back.
- The longest questions scroll to their last answer in both orientations: `SpendOnAttack` with 6 markers and its chances, `PaySin` with several holders, `PickForce`.
- The guard: a tap at 100 ms on "Roll" and on an answer does nothing, one at 500 ms answers; a second question right after the first is guarded again; a number key at 100 ms answers.
- A place at the right edge of the table (a cell of `ChooseCell`, `EvadeWhere`), and at the bottom edge in portrait, can be brought clear of the panel by dragging the map, and tapped.
- `SelectionTest.theAltarIsPlacedOnlyWithTheTick`: ✕ ✔ and the sheet now share one place; adapt the tapped spot. `CameraFirstTest.aQuestionAndThePauseScreenStayOpen`, `HudRouteTest`, `TargetRowTest`: stay green.
- Run: `:app:compileDebugKotlin`, `:app:testAndroidHostTest`, `:app:compileKotlinWasmJs`, CI. Look once at the web page, portrait and landscape, 2D and 3D: an injury question on your attack, Blood Markers on the opponent's, Game Over.

**07:** smoke step 9: the question opens at the right in landscape and over the bottom row in portrait, the hit's dice stay on the other side (left, top); the step at ~87 (APP-180) the same: from the right, or from the bottom. "APP-184": one step more, after ✔ on an attack that asks about the injury: a quick second tap does not answer.

Commit: `APP: APP-294 the questions are on the menus' side, at the right or at the bottom`

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-30T18:16:32-05:00 | 2026-12-30T18:39:42-05:00 | 23m | 5a52ffd3 | done |

Started 2026-12-30T18:16:32-05:00 · Resolved 2026-12-30T18:39:42-05:00 · Elapsed 23m · Active 23m (APP-294 and APP-293 together)

## Outcome (2026-12-30)

**Intent.** A question of the match (Blood Markers on an injury, Evade, who goes first...) is answered on the menus' side, where the other choices are.

**Applied solution.** The question is its own `HudSlide` in the action bar's place (at the right, `grid.side` wide and as high as the panel; in portrait over the bottom row, at most `questionMax`). The information's side keeps the dice, the odds and the summary; in portrait, beside a question, the dice or else one of the others. A new question takes no touch for `GUARD_MS` (370 ms). Commit 5a52ffd3.

**Different from the plan.** One pull request and one commit with APP-293 (the same lines of `GameScreen.kt`).

**Checked.** App tests (660) and the web build; on the web page Game Over in portrait and landscape, 2D and 3D. No injury question or Blood Markers question was reached on the web page: the layout tests cover the injury question.

**Left out.** Some tests the plan lists: TEST-29 (finding).

**Phone test.** 07 smoke step 9, "APP-180" step and "APP-184" step 3.
