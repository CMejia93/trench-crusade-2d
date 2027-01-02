# APP-277: on the web, Back closes the open dialog

Written against d8d4cf18. **Model:** [Sonnet]. **Size:** about 45 minutes, one commit. **Order:** none.

**Collisions checked (d8d4cf18):** RULES-42 (being built on the laptop, not merged): `Sidebar.kt`, `InteractiveSession.kt`, `Protocol.kt`, `MatchRecord.kt`, `Ai.kt`, `GameAttacks.kt`, `GamePreviews.kt`, `GameRolls.kt`, `HudLayoutTest.kt`, both catalogs; none of its files but `Sidebar.kt`, only if that file opens a dialog. APP-270, APP-290, RULES-39: `GameScreen.kt`, imports only. Open PRs 147 (APP-167) and 146 (APP-164): old, they rebase on the others.

## Why
On the web `BackHandler` is `WebBack` (`Platform.web.kt` ~274, a `BackStack`: the last enabled handler added takes it), and the browser's Back calls `WebBack.back()` (`Main.kt` ~105). Android's dialogs close on Back by themselves; the web's are not on that stack. So with a dialog open that has no handler of its own, Back acts on the screen behind it, and on the menu leaves the page.

## Steps
1. New `app/src/commonMain/kotlin/tc/app/Dialogs.kt`, package `tc.app`: functions `AlertDialog`, `Dialog` and `DropdownMenu` with the parameters the app uses, which call `DialogBack(onDismissRequest)` and then Compose's own (imported under another name). A `DropdownMenu` calls it only while `expanded`.
2. `DialogBack` is `expect`/`actual`: nothing on Android (a second handler there would close two things); on the web `BackHandler { onDismiss() }`, read through `rememberUpdatedState`.
3. Remove the imports of `androidx.compose.material3.AlertDialog`, `androidx.compose.material3.DropdownMenu` and `androidx.compose.ui.window.Dialog` in `app/src/commonMain` and in `Main.kt` (web), so the calls resolve to the package's own. Files with `material3.*` need nothing: a declaration of the same package wins over a star import. Find them all by search, not from a list.
4. A dialog that has a `BackHandler` of its own for the same job loses it, or Back would need two presses on the web. A dialog that may not be dismissed (`onDismissRequest` empty) takes Back and does nothing.
5. Esc: `Main.kt`'s root `onKeyEvent` calls `WebBack.back()` for an Esc nobody used. Check that an open dialog uses Esc itself, so one press closes one thing; if both act, `DialogBack` must be idempotent for that press (close only while still composed).

## Tests
- `BackStackTest`: a dialog's handler added over a screen's takes Back first; once it is gone the screen's has it again.
- A source test beside `NoHardcodedUiTextTest`: no file of `commonMain` or `wasmJsMain` but `Dialogs.kt` imports or names in full Compose's three.
- Run: the app compile for Android and Wasm, `:app:testAndroidHostTest`, CI. On the built web page, once: the Keys sheet over the menu, a rule card in a match and a menu of the map builder, each closed with the browser's Back and with Esc, the screen behind unchanged.

**07:** nothing (web only).

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
