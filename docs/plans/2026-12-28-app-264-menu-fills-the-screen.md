# APP-264: the menu fills the screen in landscape and does not slide (plan)

Written against bca0ce95 (main, planning conversation, 2026-12-28). No code changed or built. Christian: "main menu in landscape should occupy all screen (fullscreen size), right now it slides horizontally as if the page was larger than the screen".

**Lane, model, size:** [CODE] [Sonnet], about 1 h Active, two commits (web, Android). No gate.
**Order:** none needed; the texts in `en.json` and `es.json` are the only lines other branches also touch.
**Collisions checked (bca0ce95):** PR 343 (APP-256, APP-258, TEST-25): `GameScreen.kt`, not touched here. APP-262, APP-263: no shared file. Branches of APP-257, SCENARIOS-38, SCENARIOS-39, SIM-67 and APP-39: `en.json`, `es.json`, other keys; rebase. The rest: none.

## What is known
- **Read as the web page on a phone** (Christian wrote "page"; he has not said which). In the Android app the menu has no sideways scroll (`MenuScreen`, `Menu.kt` ~80), but there it also leaves the status and navigation bars on, which only a match hides (`holdForMatch`). Part 2 covers that.
- **Not reproduced.** The live page (0.2.1278) in Chromium at 932x430, loaded there and turned to portrait and back: the page and its canvas are exactly the window's size, nothing to scroll. So the menu's own layout is not too wide; what is left is what a real phone's browser does.
- **Read in `index.html` and Compose 1.13.0:**
  - The viewport tag has no `viewport-fit=cover`, which Compose asks for by name (its safe-area insets stay 0 without it). A phone with a notch then keeps the page off its sides in landscape: not full screen.
  - Nothing stops the browser moving the page: `overscroll-behavior` is `auto`, the body is not fixed, and Compose's canvas has `touch-action: pan-y pinch-zoom`, so a pinch enlarges the page and it stays enlarged. Which of these is the slide is not proven.

## Part 1: the web page
1. **Measure first.** On the page before the change, with Playwright (Chromium and WebKit, touch, 932x430 at scale 3): a sideways swipe and a pinch on the menu; read `scrollX` and `visualViewport` (`scale`, `offsetLeft`, `width`). Write in the Outcome which one moves. If neither does, still do steps 2-4; Christian's phone settles it (Phone test).
2. `app/src/wasmJsMain/resources/index.html`:
   - viewport: `width=device-width, initial-scale=1, viewport-fit=cover`;
   - `html, body`: add `position: fixed; inset: 0; overscroll-behavior: none`; `touch-action: none` on the body and on Compose's canvas (it is in a shadow root and sets its own style, so set it once the canvas is there, in `Main.kt`). The game zooms the map by itself: check that the map's pinch and the lists' scrolling still work.
3. **Insets.** With `cover` the notch lies over the page. Check that `systemBarsPadding().displayCutoutPadding()` (`Menu.kt`, `ScreenFrame.kt`) and the match screen keep the buttons clear of it, with a safe area put in by hand (the page's `--cmp-safe-left` and `--cmp-safe-right`). The background reaches the edges.
4. **Browser bars.** On a touch device in landscape, the first tap asks for full screen (`document.documentElement.requestFullscreen({ navigationUI: 'hide' })`), from a DOM listener, since the browser wants the tap itself. Only where `document.fullscreenEnabled`, not when already opened from the Home Screen, never on a PC, and once for each turn to landscape, so whoever leaves full screen is not put back at the next tap. Leaving landscape ends it. A refused request is ignored. A browser without it (probably Safari on iPhone: check) keeps its bars; there the Home Screen icon gives the full screen.

## Part 2: the Android app
1. `AppPlatform` (`Platform.kt`) gets `fullScreen(): () -> Unit`, nothing by default. `AndroidPlatform` hides the bars as `holdForMatch` does, and both share one count: the bars come back only when nobody holds them, or leaving the menu for a match would show them again.
2. `AppRoot` holds it while the window is wider than high, `Settings.immersive` is on and the screen is not the match. All the menu screens, not only the first, so the bars do not come and go between them.
3. `ui.options.immersive` (EN, ES) no longer says "in matches": "Full screen", and its note says matches, and menus in landscape.

## Tests
- `tools/test_web_browsers.mjs`: a touch page at 932x430 in Chromium and WebKit: after loading, a swipe, and a turn to portrait and back, `scrollX` is 0, the scale 1, and the canvas as large as the window.
- App: in landscape the menu hides the bars; in portrait, or with the option off, it does not; menu to match to menu never shows them in between (count held).
- `MenuFitTest`, `LandscapeLockTest` stay green.

## Checks
`:app:testAndroidHostTest`, app compile, `:app:compileKotlinWasmJs`, CI. Once on the built web page: a match in 2D and 3D (pinch, drag), a list that scrolls, a text field. Once on the emulator in landscape.
**Phone test** (07, B, as APP-264): the web page and the app in landscape: the menu fills the screen, a sideways swipe and a pinch do not move it, nothing lies under the notch; pinch still zooms the map in a match. **Note the phone and browser.**

Commits: `APP: APP-264 the web page fills the phone's screen and does not slide`, `APP: APP-264 the menus in full screen in landscape`

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
