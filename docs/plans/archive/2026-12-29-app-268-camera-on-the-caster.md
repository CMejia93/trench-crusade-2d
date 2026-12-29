# APP-268: the camera stays on the unit that casts on itself (plan)

Written against d57f4c35 (planning conversation). Read in the code, not run. No code changed.

**Model, size:** [Sonnet], 45 to 60 min, one pull request, no gate.
**Collisions checked (d57f4c35):** APP-262 (finding): `GameScreen.kt` ~345 (`hdOpening`), other lines, none. Old open PRs 146 (APP-164) and 147 (APP-167): `GameScreen.kt`, `Board.kt`, `HdBoard.kt`; they rebase on this work. No other open item or finding touches these functions.

## Christian's finding (2026-12-29)
"when casting a self targeter spell like left hand path, camera should keep focus on the active unit."

## Today
1. **Choosing it.** Act frames the active unit and every target of its spells (`targetMarks(...).frame`, `HudTargets.kt`). Picking an enemy then frames the two (`armedTarget`). Picking your own unit, the entry of every spell with no target, does neither: `frame` becomes null and `armedTarget` leaves out the active unit (`GameScreen.kt` ~510). The camera stays on the middle of all the targets.
2. **After it.** Left-Hand Path and Goetic Portal put the unit elsewhere (Left-Hand Path up to 24" away) with no walk to follow. The spell's animation is framed where the unit was, and the next choice of the same Activation moves no camera (`CameraFocus.starts`). The unit is left off screen.

The question for the landing cell and the spell's own animation already go to the caster (`CameraFocus.focusOf`, `CameraDirector.forFx`): no change.

## Decided
- It holds for every spell and ability on the caster's own entry, not only Left-Hand Path.
- The camera goes there once and is free afterwards, as in the rest of the Activation (APP-237, Christian's choice of 2026-12-25): no lock.
- Framed as `CameraDirector.forPrompt` (the unit and 5" round it), and the 3D view does not turn for it.
- With "Camera follows the action" off nothing moves.
- Only your own casts; how the opponent's are shown does not change.

## Steps
1. **`targetMarks`** (`HudTargets.kt`): when the picked entry is `view.activeId`, `frame` is `listOf(picked)`. For another model it stays null. Its KDoc says so.
2. **Both panes**, `LaunchedEffect(targets?.frame)` (`Board.kt` ~1543, `HdBoard.kt` ~491): when `ids` holds only the active unit, the shot is `forPrompt(a)`; in 3D through `frame(shot, bands = latestInsets())`, not `turnTo`. Back to the first step frames all the targets again (the key changes).
3. **After a spell move** (`GameScreen.kt`, the `LaunchedEffect(prompt, acting)` ~930): remember that a `Prompt.ChooseCell` with `card.spellMove` was asked; at the next `Prompt.PickAction`, clear it and, with `Settings.cameraFollow`, `cam.show(forPrompt(...))` on the active unit where it now stands, also when `starts` is false. A flag, not `asked[0]`: `PaySin` can come between the two. One glide when `starts` is true as well.

## Tests
- `TargetRowTest`: `targetMarks` of a CASTS choice with an enemy and the active unit: all of them before a pick, only the unit once it is picked, null once the enemy is.
- `CameraFirstTest` (2D map, `centre()`, `onScreen`), with a Hunter of the Left-Hand Path that has walked and has the Sin to pay: picking its own entry brings the camera to it; after the landing cell is chosen the camera is on the new cell; a drag then stays; with the option off neither moves it.
- The 3D pane has no such test: look at it once, landscape and portrait, before and after the cast.
- App only: `:app:compileDebugKotlin`, `:app:testAndroidHostTest`, CI. No engine suite.

**07:** smoke step 8b: add "picking your own unit brings the camera to it, and after Left-Hand Path or Goetic Portal the camera is where it lands".

Commit: `APP: APP-268 the camera stays on the unit that casts on itself`

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-29T01:46:34-05:00 | 2026-12-29T02:05:00-05:00 | 18m | 65922aa7 | done |

Started Dec 29 1:46 AM · Resolved 2:05 AM · Elapsed 18m · Active 18m

## Outcome (2026-12-29)
**Intent.** Casting on your own unit (Left-Hand Path and the like) keeps the camera on it.

**Applied.** 65922aa7, steps 1 to 3 as written, plus one change: `TargetMarks.own`, a second key of both panes' effect. When your own unit is the only entry, the first step already frames it, so picking it changed no key and the camera did not come back after a drag (seen on the emulator). Tests: `TargetRowTest.pickingYourOwnUnitFramesIt`, two in `CameraFirstTest`. 3D looked at on the emulator, portrait and landscape, before and after the cast (with a temporary auto-started match, not committed). Where the unit lands near an edge of the 2D field the camera stops at the edge.

**Left out.** Nothing.

**Phone test.** 07 smoke check, step 8b.
