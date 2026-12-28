# APP-264: the app's menu fills the screen in landscape and does not slide (plan)

Written against 90432aaa (main, planning conversation, 2026-12-28); replaces the version of 532bd219, which took it for the web page. No code changed or built. Christian: "main menu in landscape should occupy all screen (fullscreen size), right now it slides horizontally as if the page was larger than the screen"; "it is on the Android app".

**Lane, model, size:** [CODE] [Sonnet], about 45 min Active, one commit. No gate.
**Order:** before APP-265, same thread, a commit each (`AppRoot.kt`, `Menu.kt`, `MenuFitTest`, texts).
**Collisions checked (90432aaa):** APP-265: ordered above. PR 343 (APP-256, APP-258, TEST-25): `GameScreen.kt`, not touched here. Branches of APP-257, SCENARIOS-38, SCENARIOS-39, SIM-67 and APP-39: `en.json`, `es.json`, other keys; rebase. APP-266 (finding, the web page): `index.html`, no shared file.

## Cause (read in the code, not run)
- `MenuScreen` (`Menu.kt` ~80) has no sideways scroll at all. It has an up-and-down page scroll, on when `fitsWithoutScroll` (`Fit.kt`) finds less than 360 dp of height after `systemBarsPadding`. The status bar is on in the menus (only a match hides it, `holdForMatch`), so a phone 360 dp across has about 336 dp left in landscape, and one of 384 dp falls short too if its bar is taller than 24 dp. The page is then laid out at fixed heights (rows of 160 and 112 dp, about 344 dp with the strip and gaps) and slides by a few dp.
- So "slides horizontally" is read as: slides when the phone is held horizontally. `MenuFitTest` misses it: its smallest landscape, 640x360, has no bars.

## Steps
1. **Failing test first:** `MenuFitTest` at `w640dp-h336dp-land` and `w800dp-h312dp-land` (the bars' room taken off): the page scrolls today. On the emulator, a 360 dp wide phone in landscape with the bars on: note which way it slides. If it slides sideways, stop, write what moves in this plan and fix that instead of step 3.
2. **Full screen.** `AppPlatform` (`Platform.kt`) gets `fullScreen(): () -> Unit`, nothing by default. `AndroidPlatform` hides the bars as `holdForMatch` does, and both share one count: the bars come back only when nobody holds them, or going from the menu to a match would show them again. `AppRoot` holds it while the window is wider than high, `Settings.immersive` is on and the screen is not the match: all the menu screens, so the bars do not come and go between them. Buttons stay clear of the camera cutout (`displayCutoutPadding`); the background reaches the edges.
3. **No page scroll in the landscape menu from 300 dp of height** (bars kept on by the option, or a large display size): in `MenuScreen`, `fits` is also true when `wide`, at least 640 dp across and 300 dp high, so the rows share the height. `fitsWithoutScroll` itself stays: other screens use it. If a text is cut off at 300 dp, narrow the gaps and the strip before raising the limit.
4. **Texts (EN, ES):** `ui.options.immersive` "Full screen" / "Pantalla completa"; its note adds that it covers matches, and menus in landscape.

## Tests
- `MenuFitTest`: step 1's sizes, with a saved match, the update banner and the campaign, EN and ES: no scroll, all inside, nothing cut off.
- New: in landscape the menu hides the bars; in portrait, or with the option off, it does not; menu to match to menu never shows them in between.
- `LandscapeLockTest` stays green.

## Checks
`:app:testAndroidHostTest`, app compile, `:app:compileKotlinWasmJs`, CI. Once on the emulator at 360 dp and 411 dp, landscape: the menu, Options and back, a match and back, a turn to portrait.
**Phone test** (07, B, as APP-264): hold the phone in landscape on the main menu. Expect: no status or navigation bar, and a swipe in any direction moves nothing. Turn to portrait: the bars are back.

Commit: `APP: APP-264 the menus fill the screen in landscape`

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | Dec 28 11:45 AM | 11:56 AM Lima | 11m | 3eb7dcf7 | Done; PR in 08 |

## Outcome (2026-12-28)
**Intent:** the menus of the Android app in landscape fill the whole screen and no longer slide.
**Applied:** as planned. On the emulator at 360 dp the old menu slid up and down, not sideways, so "slides horizontally" meant held horizontally. `AppPlatform.fullScreen()` and `BarsHold` (shared with `holdForMatch`, the bars come back a moment later only when nobody holds them), held by `AppRoot` while the window is wider than high, the option is on and the screen is not a match; `Settings.immersive` is now observable; the landscape menu does not scroll from 300 dp of height. New `FullScreenTest`, three low-landscape sizes in `MenuFitTest`. Checked on the emulator at 360 and 411 dp: menu, Options and back, a match and back, portrait. Phone test: 07 "APP-264".
