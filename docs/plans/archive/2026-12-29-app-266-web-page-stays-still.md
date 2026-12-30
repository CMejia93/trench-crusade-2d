# APP-266: on a phone the web page stays still under a pinch, and the bases stay on the table (plan)

Written against d4e31398 (planning conversation). Read in the code and tried on the live page (0.2.1339) in Chromium as a phone (915x412 and 412x915, 2.625 pixels to the point). No code changed.

**Model, size:** [Sonnet], 1h to 1h 30m, one pull request, no gate.
**Collisions checked (d4e31398):** APP-277 (finding): the web's Back, other functions of `Main.kt`, none changed here. APP-263, APP-262 (findings): other files. Open PRs 146 (APP-164) and 147 (APP-167) and the unmerged branches: none touches `src/wasmJsMain` or `tools/test_web_browsers.mjs`. 03 plans: none.

## Asked (Christian, 2026-12-29)
"while on a phone on web version, UI elements (like the bases) move out of place when zooming in"

## Cause (seen)
1. A pinch on the table zooms the table and also the page: Compose's canvas has `touch-action: pan-y pinch-zoom`, so the browser takes the pinch too. The HUD leaves the screen, and the page stays enlarged.
2. Compose 1.13 then raises its density with the page's zoom (at 1.69x its canvas went from 2401 to 4060 pixels wide, at most 2x), but `devicePixelRatio` stays 2.625. `GpuSurface` (`Table3d.web.kt` ~51) divides by `devicePixelRatio`, so the 3D table's canvas became 1546.66 points wide on a 915 point page: 1.69x too large. The bases, rings, lit cells and markers are on Compose's canvas, at the right size, so they no longer lie on the table.

The 2D map has only the first fault: all of it is on one canvas.

## Decided
| Matter | Decision |
|---|---|
| Page zoom by pinch | Off on the whole page, as in the Android app; the table, the 2D map and the map builder keep their own pinch |
| Zoom the browser still allows (its own menu, accessibility settings) | Allowed, and the table stays under the bases |

## Steps
1. **`index.html`, the style:** `html, body { touch-action: none; overscroll-behavior: none }`. Tried on the live page: the browser applies the page's rule with the canvas's own, the page stays at 1x in 2D and 3D, both ways up, and the table's own pinch still zooms. Compose scrolls its lists itself: check one (step 5).
2. **`GpuSurface`:** divide by Compose's density (`LocalDensity.current.density`), not `window.devicePixelRatio`. This is the fix for the bases; step 1 alone would leave it wrong under any other page zoom. Check that the place is told again when only the density changes.
3. **The notch (the rest of this finding):** `viewport-fit=cover` in the viewport tag, so that Compose gets the safe area. The match, menu and `ScreenFrame` already use `systemBarsPadding().displayCutoutPadding()`; `Builder.kt` ~609 and `Guide.kt` ~101 lack the second: add it. Check with Chromium's `Emulation.setSafeAreaInsetsOverride` (landscape, 59 left and right, 21 at the bottom) that no button lies in the margins. If Compose does not pass the insets on, leave this step out and put it back in 06 as a finding.
4. **Test** (`tools/test_web_browsers.mjs`, a new check `phone`, Chromium only, failing first): a context with `isMobile`, `hasTouch`, 915x412, `deviceScaleFactor` 2.625; Quick match, START, 3D.
   - Two fingers apart with `Input.dispatchTouchEvent` (40 to 90 points from the middle, 12 steps): `visualViewport.scale` is 1 and the picture of the table changed.
   - Then the page enlarged with `Emulation.setPageScaleFactor` 1.7: the table's canvas (`body > canvas`) is as wide as the page, within 1 point. Without step 2 it is 1.7x.
   - `said` and `press` find the buttons, as in `table3d`.
5. **Look once** on the built page, as a phone, landscape and portrait: units deployed with Auto, pinch in and out in 3D and 2D, the bases under the figures; a long list (Options or the Builder) scrolls with a finger; the map builder's pinch.

Run: `:app:compileKotlinWasmJs`, `:app:testAndroidHostTest` (step 3 changes `commonMain`), the new check, CI. No engine tests.

**07 [PHONE]:** `### APP-266: zooming on the web page`: on both phones, a Quick match on the web page, deployed with Auto. Pinch in and out in 3D, then in 2D. Expect: only the table zooms, the buttons stay where they are, and each base stays under its figure. In landscape no button is under the notch.

Commit: `APP: APP-266 the web page stays still under a pinch, the bases stay on the table`

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-29T23:00:33-05:00 | 2026-12-29T23:52:00-05:00 | 51m | 985ae172 (PR 399) | done |

Started 2026-12-29T23:00:33-05:00 · Resolved 2026-12-29T23:52:00-05:00 · Elapsed 51m · Active 51m

## Outcome (2026-12-29)
**Intent:** on a phone a pinch on the web page moves only the table, and the bases stay under the figures.
**Applied solution:** steps 1 to 4 (985ae172). The page has `touch-action: none` and `viewport-fit=cover`, `GpuSurface` divides by Compose's density, Builder and Guide pad for the cutout, and `tools/test_web_browsers.mjs` has the `phone` check (before the fix: page zoomed 1.69x, table 1555 points on a 915 point page).
**Differences from the plan:** Compose web reports zero insets unless `ComposeViewport` is configured with `enableBrowserWindowInsets = true`, so `Main.kt` sets it. That also has Chrome lay the touch keyboard over the page; `Main.kt` sets `navigator.virtualKeyboard.overlaysContent` back to false.
**Checked:** web build, 632 app tests, the `3D table` and `phone` checks in the installed Chrome, and screenshots as a phone: landscape (menu, deployment, 2D and 3D pinched), portrait (rules, map builder pinch, finger scroll).
**Left out:** nothing. **Phone test:** 07 "APP-266".
