# APP-274 and APP-275: keyboard and mouse on the web page (plan)

Written against 84ac853f (planning conversation). Read in the code; the menu, Options and Quick match also tried on the live page (version 0.2.1285) in Chromium at 1366 x 768. No match was played there and no code changed. No book needed.

| Item | Model | Active | What |
|---|---|---|---|
| APP-274 | [Sonnet] | about 45 min | Esc, the browser's Back, focus, Enter and the wheel on every screen |
| APP-275 | [Opus] | about 1 h 15 min | the table by keyboard and mouse: camera, Eye view, targets, panels |

APP-119, which built what is there, took 37 min. One pull request each. All of it in `commonMain` where possible, so an Android tablet with a mouse or keyboard gets it too; touch does not change.

**Order:** APP-274 first (a dead Esc is the worst gap, and it waits for nothing). APP-275 is locked behind APP-271, which is being built: same key map, `eyeNow` and `EyeOverlay`.
**Collisions checked (84ac853f):** APP-271 (being built; its worktree has only engine and catalog edits so far): `Input.kt`, `PcLayout.kt`, `GameScreen.kt`, `HdBoard.kt`, the catalogs; APP-275 locked, APP-274 only adds one line to `onKey` and keys to the catalogs. APP-272: `EyeOverlay`, ordered, whichever is second rebases. APP-262 (finding): `show3d`, only called here. APP-263 (finding): `askNext`, not touched; until it is fixed Z on the web leads into it. APP-266 (finding): `index.html`, not touched here. Open PRs 146 (APP-164) and 147 (APP-167): `GameScreen.kt`, `HudCamera.kt`, `HdBoard.kt`; they rebase on this. APP-146: sprites only. Other unmerged branches: leftovers of merged work.

## The request (2026-12-29)
Keyboard and mouse support for the web version.

## Today
**Works (APP-119), in 2D and 3D:** M D R S F C A I E, Tab, 1 to 9, Enter, Space, Z, Esc, PgUp and PgDn in a match; hover previews; wheel zoom; right or middle drag pans; right click cancels; cards on hover in a sheet and the Builder; a Keys sheet in ☰. The map builder has Ctrl+Z, Ctrl+Y, R, Del and Esc. The browser's own right-click menu does not open.

**Missing:**
1. `BackHandler` is empty on the web (`Platform.web.kt:262`), so Esc does nothing outside a match (tried in Options), nor in Options opened over a match. The browser's Back leaves the page.
2. Tab moves the focus, but it can hardly be seen: a faint tint in Options, nothing seen on the menu's tiles. Enter does not confirm a name or a room code.
3. Rows that scroll sideways (units to deploy, targets, Builder filters) have only `horizontalScroll` or `LazyRow`: neither a plain wheel nor a mouse drag is handled there.
4. No key moves, turns, zooms or resets the camera. With the mouse the 3D table turns only by a click on its left or right edge.
5. The Eye view has no `mouseCamera`: no wheel, no right drag.
6. The wheel in 3D zooms to the middle, not to the pointer (2D does it right). Every wheel event is a whole step, whatever its size, so a trackpad should zoom far too fast.
7. While the camera is locked on a unit (APP-237) a mouse drag does not move the table.
8. No key for 2D/3D, the tape, the rolls, both forces or the pause screen; no way back with Tab; Tab does nothing among targets or units to deploy; I opens only the active unit's sheet.
9. The pointer is always an arrow, and icon buttons do not say their name or key.

## Decided
- **Places on the table are chosen with the mouse.** A cursor moved cell by cell with the keyboard is left out: everything else can be done with keys.
- **No remapping of keys** and no gamepad.
- **W A S D move the camera and Q and E turn it**, instead of the arrows, which stay free. Four actions give up their letters: attack is F alone (S opened the same targets), Dash is M alone (it already goes Move, Dash, off), spells and abilities go from A to **G**, and End goes from E to **Del** (Backspace too, for keyboards without Del). The other letters stay.
- **Space accepts, Esc cancels.** Space does what Enter does (Enter stays). While an animation, dice or a wait runs it only skips it, as now, and it accepts nothing until 300 ms after that ended, nor while held down: a press meant to skip must not confirm a move or an attack.
- By the character typed, not the key's place, for `+ - 0`: on a Spanish keyboard they are elsewhere. With Ctrl, Alt or Cmd held every key stays the browser's.
- **Under a camera lock** W A S D and a right drag free the camera, as ⤢ does (`cam.freed`), until the next pick or action. A left drag and a finger still do not (APP-237).

### New keys in a match
| Key | Does |
|---|---|
| W A S D, held | move the table up, left, down, right; in the Eye view, look around |
| Q / E | turn the 3D table one step left / right (as a click on its edge); in the Eye view, look left / right |
| G | spells and abilities (was A) |
| Del or Backspace | end the Activation (was E) |
| Space | accept: ✔, the attack, Activate; while something plays, skip it |
| + and − | zoom, in the Eye view too |
| Home / 0 | ⟲ starting view / ⤢ whole table |
| X | 2D or 3D |
| T / H / U | tape / roll history / both forces; again closes it |
| P | pause screen; again closes it |
| K | the Keys sheet |
| Tab, Shift+Tab | next, previous: unit to activate (now), target, unit to deploy |
| I | the sheet of the unit under the mouse, else of the small panel's, else the active one |
| Esc with nothing to cancel | pause screen (a right click there does nothing, as now) |

### New with the mouse
| Mouse | Does |
|---|---|
| Middle drag, 3D | turns the table, one step each 80 dp; in 2D it moves it, as now |
| Wheel | zooms to the pointer in 3D too, by how far it turned |
| Wheel, right drag, Eye view | zoom, look around |
| Wheel over a sideways row | scrolls it |
| The browser's Back, the mouse's back button | as ← on the screen |
| Pointer | hand on what can be clicked, crosshair while aiming or measuring, closed hand while dragging |
| Rest on an icon button | its name and its key |

## APP-274, steps
1. **`BackStack`** (common, no Compose needed to test it): handlers with their `enabled`; `back()` runs the last enabled one added and says whether there was one, as Android's dispatcher does. The web's `BackHandler` adds to it (`DisposableEffect`, the newest `onBack` through `rememberUpdatedState`). Android stays as it is.
2. **Esc:** `AppRoot`'s outer box takes keys that nothing under it used (`onKeyEvent`, not preview) and calls `BackStack.back()`, web only. It needs a focus to hear them: ask for it at the start, at each change of screen and whenever nothing in the page has it. A dialog takes its own Esc (check one `AlertDialog`; if it does not close, fix it in one place). A field being typed in: the first Esc leaves the field, the next goes back.
3. **In a match:** `Cmd.CANCEL` with nothing to cancel opens the pause screen, in `onKey` only, not in `back()`, which the right click shares. Not while a question must be answered in a sheet that Esc cannot close.
4. **The browser's Back** (`Main.kt`): one `history.pushState` at the first click or key (browsers skip entries made before that); on `popstate`, `BackStack.back()`, and push again if it ran. With no handler (the main menu) go on back and leave. In a match it is Android's Back: "Leave the match?". The address does not change.
5. **Focus ring:** a gold 2 dp outline on what has the focus, only after Tab and until the next press of the pointer. Draw it in `TapSound`'s node (`Sounds.kt`), which every `clickable` already takes from the theme; Material's own buttons and switches get it where they are wrapped (`Theme.kt`, `Controls.kt`).
6. **Enter** confirms the one-line fields (Builder's two names, campaign, map, online name and room code), which also take the focus when their dialog opens on a PC (`hasKeyboard()`; not on a phone's web page, where it would open the keyboard: use `matchMedia('(pointer: fine)')` for `hasKeyboard()` on the web, true when a key was pressed).
7. **Sideways rows:** `Modifier.wheelAcross(state)` in `Input.kt`: a vertical wheel scrolls the row while it can still move that way, else it goes on to what is behind. On every `horizontalScroll` and `LazyRow` of the package.

**Tests.** `BackStackTest`: order, disabled ones skipped, removed ones gone, false when empty. `KeysTest`: Esc with nothing to cancel opens the pause screen and closes it; a right click does not. A new `FocusRingTest`: none after a click, one after Tab. `wheelAcross` on a row and at its end. In `test_web_browsers.mjs`, each browser: Options and Esc give the menu; the browser's Back does too and the page stays; Back on the menu leaves.
**By hand in the browser:** Tab and Enter from the menu to a started Quick match, the Builder's rows with the wheel, a name with Enter, 390 x 844 with touch (no keyboard opens by itself).
**07:** none.
Commit: `APP: APP-274 Esc, Back, focus and the wheel on every screen of the web page`

## APP-275, steps
Before the first step: check what APP-271 left in `Input.kt`, `PcLayout.kt` and `eyeNow` (V is its key).
1. **Keys** (`Input.kt`): the new `Cmd`s; `keyCommand` gets the event, so it can read the character and Shift. S, D, A and E lose their actions (`Cmd.DASH` goes, and `ui.keys.dash`); `barKey` shows F, G and Del. `Cmd.SKIP` skips if there is something to skip, else it is `confirm()`, with the 300 ms and no key repeat; Del ends once per press too. Update `KEY_ROWS`, `MOUSE_ROWS` and both catalogs. The Keys sheet in four groups: table, actions, panels, mouse.
2. **Camera commands** (`CameraCtl`): the same path as the buttons. `left` and `right` turn two steps today (map builder): give the match one step. In 2D they do nothing.
3. **Held W A S D:** a set of the keys down, moved each frame by the time passed (half the pane's width a second), sideways and up together; emptied when the focus or the page is lost. Through `take()` and `panned`, as a drag, in `HdBoard.kt`; the same clamp as a drag in `Board.kt`; `turned` in the Eye view, slower when zoomed.
4. **Mouse on the table** (`mouseCamera`): `onZoom` gets the factor `WHEEL_STEP` to the power of the wheel's turn, one notch as now, at most two notches an event. Measure `scrollDelta` first in Chromium, Firefox and WebKit, by notch and with small trackpad steps. Pinch on a trackpad comes as Ctrl+wheel: it zooms the table, not the page. New `onTurn` for the middle drag.
5. **Zoom to the pointer in 3D:** `TableCamera.zoomedAt(k, sx, sy, w, h)`: the ground point under the pointer stays there, kept over the table as `panned` does. Under a lock it zooms about the unit, as now.
6. **The lock:** W A S D and right drag set `cam.freed` and then move.
7. **Eye view:** `mouseCamera` on `EyeOverlay`: wheel `zoomed`, right and middle drag `dragged`; each stops `centring`. A right click still goes back.
8. **Tab among targets and units to deploy:** the row's own order (`targeting`, `HudDeployRow`), as a tap on the next one, brought into view. In the row's other stages 1 to 9 choose, as in a prompt (`Modifier.choice`).
9. **Panels:** X, T, H, U, P, K and I call what the buttons call. In `onKey`, H, U, P and K must also close what they opened, so they come before the `menuOpen || fullOpen()` line. In the wide window H does nothing (the rolls always show).
10. **Focus:** clicking a button that then goes away can leave the match deaf. When nothing has the focus and no dialog is open, `keyFocus` takes it back; the list of keys in `LaunchedEffect` (`GameScreen.kt:1132`) can then go.
11. **Pointer:** `pointerHoverIcon` on the two tables, by what `hover` already knows, and on the shared controls (`MapButton`, `IconBtn`, `Chip`, `TacticalButton`, tiles, `Modifier.choice`).
12. **Names on icon buttons:** `Tip(name, key)`, built on `HoverCard`: ☰, ↶, 🎲, the tape, ⟲, ⤢, 2D/3D, ▲ and ▼, 👁 and the scoreboard. The key only where `LocalKeyHints` is true. It must not cover its own button.

**Tests.** `KeysTest`: each new key gives what its button gives; Shift+Tab; I with another unit's panel open; H and P open and close; `+` typed with another key's place; S, D, A and E no longer attack, Dash, cast or end; F, G, Del and Backspace do (the two tests that press E and D change); nothing with Ctrl held; Space confirms a move, only skips while an animation plays, and does nothing 200 ms after it ended or when held; the keys work after a click on a button that goes away. `TableCameraTest`: `zoomedAt` keeps the point under the pointer for 200 random cameras, and at both zoom limits and the table's edge. A held W moves the same way at 30 and 60 frames a second and stops when released. Wheel: ten small steps equal one notch. A right drag under a lock frees it; a left drag does not. Every row of the Keys sheet has a text; `TwoLanguagesTest`. In `test_web_browsers.mjs`, each browser, in 3D: W, Q and the wheel change the picture.
**By hand in the browser** (once, at the end, at 1366 x 768 and 1920 x 1080): a whole Turn with keys, and the mouse only for places on the table; Eye view with the wheel; both languages.
**07:** none; touch is covered by the tests that exist.
Commits: `APP: APP-275 the camera and every panel by keyboard`, `APP: APP-275 the mouse in 3D and in the Eye view, pointer and names`

**Both:** `--quick --focus` only if `engine/` changed (`TableCamera`, catalogs), `:app:compileDebugKotlin`, `:app:compileKotlinWasmJs`, `:app:testAndroidHostTest`, CI.

## Amendment (2026-12-29, Christian's choice)
APP-275, corrected in place before its first session: the camera moves with W A S D and turns with Q and E, not with the arrows and `,` `.`; so S and D go, A becomes G and E becomes Del or Backspace. Space also accepts, as Enter does. APP-274: the focus ring shows after Tab only.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 (APP-274) | 2026-12-29T12:01:43-05:00 | 2026-12-29T13:02:00-05:00 | 1h | 516f9f98 | done |
| 1 (APP-275) | 2026-12-29T13:49:12-05:00 | 2026-12-29T14:35:53-05:00 | 46m | d46eee4a | done; stale check: small drift |

APP-274: Started Dec 29 12:01 PM · Resolved Dec 29 1:02 PM Lima · Elapsed 1h · Active 1h

APP-275: Started Dec 29 1:49 PM · Resolved Dec 29 2:35 PM Lima · Elapsed 46m · Active 46m

## Outcome APP-274 (2026-12-29)

**Intent:** Esc, the browser's Back, the focus, Enter and the wheel work on every screen of the web page.

**Applied solution:** as planned (516f9f98): `BackStack.kt` behind the web's `BackHandler`, Esc and the history entry in `Main.kt`, Esc pauses a match, `FocusRing.kt`, `Modifier.field` and `wheelAcross` in `Input.kt`. Tests: `BackStackTest`, `FocusRingTest`, `WheelAcrossTest`, `KeysTest`, and a step in `tools/test_web_browsers.mjs`; the Web workflow passed on the branch in Firefox, WebKit and Chromium. Also fixed there: the browser test still looked for Quick match on the menu, so the Web workflow had been failing on main.

**Left out:** Back with a dialog open (APP-277, 06).

**Phone test:** none.

## Outcome APP-275 (2026-12-29)

**Intent:** the whole table by keyboard and mouse on the web page: camera, Eye view, targets and every panel.

**Applied solution:** as planned (d46eee4a, one commit instead of two, since both parts touch the same files). `Input.kt`: the new `Cmd`s, `keyCommand` by the character for + - 0, `HeldKeys` (W A S D by elapsed time, emptied when the focus or the page is lost), `wheelZoom`, `Tip` on `HoverCard`. `GameScreen.kt`: `panelKey`, `cameraKey`, Tab over targets and units to deploy, Space (nothing for 300 ms after what it skips), focus taken back. `TableCamera.zoomedAt`, the middle drag in `HdBoard.kt`, the Eye view's wheel and right drag in `EyeOverlay`. The Keys sheet has four groups.

**Different from the plan:** W shows what is further up, so the drawn table moves down. Compose passes the wheel's number on without its unit (measured in Chromium: 100 a notch in pixels, 3 in lines, 1 in pages), so the page notes the unit itself (`watchWheel`) and `wheelNotches` turns it into notches; Firefox and WebKit were tried only by the Web workflow. V still needs the small panel of a unit, as APP-271 made it.

**Tests:** `KeysTest`, `CameraFollowTest`, `TableCameraTest` (new), and the 3D step of `tools/test_web_browsers.mjs` (wheel, W and Q change the picture). By hand on the built page at 1366x768 in English and 1920x1080 in Spanish.

**Left out:** nothing.

**Phone test:** none.
