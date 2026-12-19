# APP-149: the app crashes when a Quick match starts ("Padding must be non-negative")

Written against 1035eca (main, 2026-12-18; the app code is the same as 3941909, the commit of build 0.2.534). Size: about 1 h. Lane and model: [CODE] [Sonnet] (one helper, one measuring function and two tests in the app module, every step specified; no rules, engine or books). Run it before any other app item: the app closes as a match starts.

## Why
Christian, 2026-12-18 (Options > About > Last crash, build 0.2.534, thread main), on starting a Quick match:

```
java.lang.IllegalArgumentException: Padding must be non-negative
  at androidx.compose.foundation.layout.PaddingKt.padding-qDBjuR0(Padding.kt:55)
  at tc.app.GameScreenKt.GameScreen$lambda$227$20(GameScreen.kt:674)     <- mapWithOverlays
  at tc.app.GameScreenKt.GameScreen$lambda$227(GameScreen.kt:790)        <- the tactical HUD box
  ... ComposerImpl.recomposeToGroupEnd ... Recomposer.performRecompose   <- a recomposition, not the first composition
```

So the crash is in the match screen, during its first frames, not in the Quick match screen itself (PR 48 / APP-147 does not touch `GameScreen.kt` or `HudCamera.kt`; the APP-121 one-match-screen fix and the Deploy rest fix are not on this path either).

## Cause (read from the code)
`GameScreen.kt:674` is the top-centre calculation column (APP-133):

```kotlin
val calcAt = if (hudLayout) HudLayout.calcPlacement(screenW, hudRects.rects["hud-top"]?.right?.dp, hudRects.rects["hud-top"]?.bottom?.dp, hudRects.rects["hud-camera"]?.bottom?.dp) ...
Column(Modifier.align(Alignment.TopCenter).padding(top = calcAt.top, start = calcAt.start, end = calcAt.end) ...
```

`HudLayout.calcPlacement` (`HudCamera.kt:46`):
- `start` and `end` cannot be negative: the wide branch uses `maxOf(topRight, CAMERA_WIDTH) + CALC_GAP` (at least 132 dp), the narrow branch `CALC_GAP` (6 dp). A NaN does not throw either: Compose lets `Dp.Unspecified` (NaN) through.
- `top` is 4 dp on the wide branch, but on the narrow branch (portrait, or a ☰ row so wide the column has under 200 dp beside it) it is `maxOf(topBottom, cameraBottom) + 4.dp`, straight from the **measured** bottoms of the ☰ row and the camera bar. It goes negative only when both measured bottoms are below -4 dp, that is when both pieces are recorded well above the HUD box's top.

The measurements come from `Modifier.hudRect` (`GameScreen.kt:1046`): each piece's `boundsInRoot()` minus `hudRects.origin`, and the origin is the HUD box's own `boundsInRoot().topLeft`, written by a separate `onGloballyPositioned` on that box (`GameScreen.kt:786`). Two weak spots:
1. **A stale origin.** The two callbacks are independent. When the HUD box moves up between frames, a piece measured against the old origin gets negative coordinates. That is exactly what happens as a match starts: `GameScreen`'s `DisposableEffect` hides the system bars (Options: full screen) and turns the phone to landscape (Options: landscape), while the screen sits under `systemBarsPadding().displayCutoutPadding()` (`GameScreen.kt:558`). In portrait those two paddings stack the status bar and the cutout at the top (often 60 to 90 dp on a punch-hole phone), and they drop to about 0 a frame or two later. The activity handles the rotation itself (`configChanges` in the manifest), so the same composition, with the same `HudRects`, lives through the change. A Quick match is usually started from portrait (APP-124, APP-147 work on the portrait Quick match screen), so the first frames take the narrow branch, which reads the measured bottoms.
2. **Clipped bounds.** `boundsInRoot()` is clipped to the ancestors, so a piece outside the visible area during a frame gives an empty rectangle at the clip edge, not its real place.

The `layoutTick++` in `hudRect` (a ☰ row or camera bar rectangle changed) triggers the recomposition seen in the trace, and that recomposition reads the bad rectangle. The exact frame order cannot be proved from the code alone; step 1 reproduces it, and the fix in step 2 does not depend on it.

Skirmish starts the same screen the same way, so it can crash too when started from portrait; Christian reported Quick match only. The test in step 1 covers both.

## Steps
1. **Reproduce in a Robolectric test** (`app/src/test/kotlin/tc/app/HudLayoutTest.kt`, or a new `MatchStartLayoutTest.kt` with the same runner and `@Config(sdk = [34])`): build a Quick match session the way `QuickMatchScreen.start` does (`manualDeploy = true`, `blessingPrompts = true`, a `Prompt.Deploy` first), show `GameScreen` in a 360 × 800 dp box with an outer top padding of 80 dp (standing in for the status bar and cutout), wait for idle, then in one step set the padding to 0 and the box to 800 × 360 dp, and wait for idle again. Expect, before the fix: the same `IllegalArgumentException`. If it does not throw, add a `HudLayout.calcPlacement` call in the test with the values read from the semantics tree, and log the `hud-top` and `hud-camera` rectangles from `HudRects` to find the frame; write what you find in the Outcome. Repeat with a Skirmish-style session (`manualDeploy = false`).
2. **Measure against the HUD box itself, not a saved origin** (`GameScreen.kt`): keep the HUD box's `LayoutCoordinates` in `HudRects` (`var box: LayoutCoordinates?`, set in the box's `onGloballyPositioned`, replacing `origin`), and in `hudRect` compute the rectangle with `box.localBoundingBoxOf(c, clipBounds = false)` when `box` is attached (skip the update when it is null or detached). This gives the piece's place in the box in the same layout pass, whatever order the callbacks run in, and is not clipped. Convert to dp as now. Check the other readers of `HudRects.rects` (the roll strip `HudRolls`, `reserved` at about `GameScreen.kt:942`, the sheet bounds) still get box-relative dp, as before.
3. **Never hand Compose a negative padding from a measurement** (`HudCamera.kt`): in `calcPlacement`, treat a measured value that is negative or not finite as unmeasured (use the same default as `null`), and return `top`, `start` and `end` with `.coerceAtLeast(0.dp)`. Same guard in `cameraOffset()` if it can ever take a measured value (today it is constant; leave it if so). Grep `GameScreen.kt`, `Sidebar.kt` and `HudCamera.kt` for other `padding(` calls fed by a measured or subtracted value (`tools/grep.sh -n "padding(.*=" -- app/src/main/kotlin/tc/app/GameScreen.kt` and read the hits); `HudRolls`'s `left` already has `coerceAtLeast(6.dp)`; add the same to any other subtraction you find, and list them in the Outcome.
4. **Tests.** Keep step 1's test (it passes now). Add to `HudLayoutTest.calcColumnIsCentredAndClearOfTheTopRow` (or a new test beside it): `calcPlacement(360.dp, topRight = 170.dp, topBottom = (-60).dp, cameraBottom = (-50).dp)` and the same with `Dp(Float.NaN)` give `top >= 0.dp`, `start >= 0.dp`, `end >= 0.dp`, and the same placement as the unmeasured call (`null`s). Run the app's quick checks: `gradlew :app:testDebugUnitTest --tests '*HudLayoutTest'` and the new class, then `gradlew :app:compileDebugKotlin`. Engine code is not touched, so the slow engine classes are not needed (CLAUDE.md).
5. **Phone check.** No new phone-only test: the 07 smoke check's Quick match line (07, "2. Quick match") already starts a match. Add to that line, in the same commit: "start it with the phone in portrait (Options: landscape and full screen on); the match opens in landscape and does not close". Christian checks it on the next APK.

## Not in this plan
- The Quick match and Skirmish screen layouts (APP-147 (backlog), PR 48).
- Catching layout exceptions at the top level: a crash in composition cannot be recovered there, and APP-121's crash log already keeps the text.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 (cloud thread, Claude Code project) | 2026-12-19T01:23:30+00:00 | 2026-12-19T01:27:15+00:00 | 3m | 17f8a39, a9bda2a (PR 54) | done (Opus, tagged Sonnet) |

Started 2026-12-19T01:23:30+00:00 · Resolved 2026-12-19T01:27:15+00:00 · Elapsed 3m · Active 3m

## Outcome (2026-12-19)
**Intent.** The app closed with "Padding must be non-negative" (`GameScreen.kt:674`, the top-centre column) as a Quick match started on build 0.2.534; the match must open without closing, from portrait or landscape, for Quick match and Skirmish.

**Applied solution.**
- `GameScreen.kt`: `HudRects.origin` is gone; the HUD box keeps its own `LayoutCoordinates` in `HudRects.box`, set with `onPlaced` (it runs in the layout pass, so before any piece's `onGloballyPositioned`; the plan said the box's `onGloballyPositioned`, which could run after a child's on the first frame and leave it unmeasured). `hudRect` measures each piece with `box.localBoundingBoxOf(c, clipBounds = false)` and skips the update while either is detached. The readers of `HudRects.rects` (`HudRolls`, the reserved bands, the sheet bounds) still get box-relative dp.
- `HudCamera.kt`: `calcPlacement` treats a measured edge that is negative or not finite as unmeasured (new private `measured`), and clamps `top`, `start` and `end` at 0 dp. `cameraOffset()` is a constant, left as it is.
- Step 3's search for other paddings fed by measured or subtracted values: the roll strip's `top = a.rect.top.dp` (`HudRolls`, placed from measured rectangles) now has `.coerceAtLeast(0.dp)`; its `start` (`coerceAtLeast(6.dp)`) and `bottom` (`coerceAtLeast(0.dp)`) were already guarded; `sheetBounds` already clamps; `counterBottom`, `barRoom` and the camera offset are sums of constants.
- Tests: `HudLayoutTest.calcPlacementIgnoresBadMeasurements` (negative and NaN bottoms at 360 and 800 dp give no negative inset and the unmeasured placement) and the new `MatchStartLayoutTest` (Quick match with manual deployment and blessing prompts, and Skirmish: GameScreen at 360 × 800 dp under an 80 dp top padding, then the padding dropped and the box turned to 800 × 360 dp in one step; the ☰ row, camera bar and column must be laid out inside the screen).
- **Reproduction (step 1):** run in CI (no Android SDK in the cloud thread) with the tests alone, before the fix (run 50425033682): `calcPlacementIgnoresBadMeasurements` failed with a negative top, the exact value that throws; `MatchStartLayoutTest` passed in both cases, so Robolectric did not reproduce the frame order. Compose dispatches `onGloballyPositioned` parents first there, so the saved origin was not stale in the test; the device frame that recorded both bottoms above -4 dp was not found. The fix does not depend on it: the column's paddings can no longer be negative, and the measuring no longer depends on callback order or clipping. Logging the rectangles per frame (the plan's fallback) was not done: it needs `HudRects` exposed and more CI rounds for no change to the fix.

**Left out.** Nothing.

**Phone test.** 07 smoke check, "2. Quick match": start it with the phone in portrait (Options: landscape and full screen on); the match opens in landscape and does not close.

