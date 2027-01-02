# APP-262: no black table while the 3D view makes its first picture (Android)

Written against d8d4cf18. **Model:** [Opus]. **Size:** about 45 minutes, one commit, plus a phone check. **Order:** none. **Gate: Christian's choice** below.

**Collisions checked (d8d4cf18):** RULES-42 (being built on the laptop, not merged): `Sidebar.kt`, `InteractiveSession.kt`, `Protocol.kt`, `MatchRecord.kt`, `Ai.kt`, `GameAttacks.kt`, `GamePreviews.kt`, `GameRolls.kt`, `HudLayoutTest.kt`, both catalogs; no shared file. APP-270 (backlog): `GameScreen.kt`, another function. Open PRs 147 (APP-167) and 146 (APP-164): old, they rebase on the others. Both touch `GameScreen.kt`; this item's lines are its own.

## Why
On Android a match that opens in 3D shows black under its rings and panels until Filament has made the first picture: 2 to 10 s on a quiet emulator, not timed on a phone. `GameScreen.kt` ~334-347 keeps the 2D map there (`hdOpening`), but only where `ONE_THREAD` (the web), and `onOpen` comes when the first frame is handed over (`TableRenderer.frame` ~317), not when it is done.

## The choice (Christian)
What shows until the first picture is there:
- **A, recommended: the 2D map**, as on the web. The table is readable at once; on a fast phone it is a short change from 2D to 3D.
- **B: a plain cover** in the background's colour with "Setting up the table". No change of view, nothing to read until then.

## Steps
1. `Gpu3d`: a way to ask whether the first picture is done. On Android (`AndroidGpu.draw` ~284) a Filament `Fence` made after the first frame, polled without waiting on the following frames, then destroyed; the web answers as it does today. `TableRenderer` calls `gpu.opened(); onOpen()` once it is, and goes on drawing until then. After 15 s it opens anyway.
2. `GameScreen.kt`: `hdOpening` no longer asks for `ONE_THREAD`; with A the 2D map stays and takes taps, with B the cover. The 3D view must be laid out meanwhile, or Android gives it no surface: check that it is drawn under the map and not left out.
3. Going from 2D to 3D by the button in a match, and back from another app: the same path, no black.
4. Log the time from opening to the first picture once (debug build), for the phone check.

## Tests
- A `TableRenderer` test with a fake `Gpu3d`: `onOpen` comes only after the picture is done, once; it comes after the limit if it never is.
- Run: the app compile, `:app:testAndroidHostTest`, CI, and once on the emulator: no black from the match's start to the 3D table, both orientations.

**07:** a short check on Christian's phone: start a match in 3D three times; how long until the 3D table, and no black.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
