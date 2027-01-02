# APP-262: no black table while the 3D view makes its first picture (Android)

Written against d8d4cf18. **Model:** [Opus]. **Size:** about 45 minutes, one commit, plus a phone check. **Order:** none.

**Collisions checked (dabc085a):** no open backlog item shares its lines. APP-290 (backlog): `FxDraw`, `CameraDirector`, no shared file. Open PRs 147 (APP-167) and 146 (APP-164) touch `GameScreen.kt`, other lines; old, they rebase on the others.

## Why
On Android a match that opens in 3D shows black under its rings and panels until Filament has made the first picture: 2 to 10 s on a quiet emulator, not timed on a phone. `GameScreen.kt` ~334-347 keeps the 2D map there (`hdOpening`), but only where `ONE_THREAD` (the web), and `onOpen` comes when the first frame is handed over (`TableRenderer.frame` ~317), not when it is done.

## What shows meanwhile (Christian, 2027-01-01)
On Android a plain cover in the background's colour with "Setting up the table", until the first 3D picture is there; no 2D map. The web keeps its 2D map, as today: it was not part of the choice.

## Steps
1. `Gpu3d`: a way to ask whether the first picture is done. On Android (`AndroidGpu.draw` ~284) a Filament `Fence` made after the first frame, polled without waiting on the following frames, then destroyed; the web answers as it does today. `TableRenderer` calls `gpu.opened(); onOpen()` once it is, and goes on drawing until then. After 15 s it opens anyway.
2. `GameScreen.kt`: where not `ONE_THREAD`, a cover (tag `hd-cover`) over the table's area while the 3D view is opening, under the HUD's panels, which stay as they are; the rings and labels drawn over the table wait under it. It takes the taps and drags on the table and does nothing with them. The text, `ui.game.settingUpTable`, goes in `en.json` ("Setting up the table") and `es.json` ("Preparando la mesa"), in key order. The 3D view must be laid out meanwhile, or Android gives it no surface: check that it is drawn under the cover and not left out. If 3D cannot open at all, the fallback to 2D works as today and the cover goes.
3. Going from 2D to 3D by the button in a match, and back from another app: the same cover, no black.
4. Log the time from opening to the first picture once (debug build), for the phone check.

## Tests
- A `TableRenderer` test with a fake `Gpu3d`: `onOpen` comes only after the picture is done, once; it comes after the limit if it never is.
- The cover is there until `onOpen` and gone after it; a tap on it reaches nothing of the table; a match in 2D never shows it.
- Run: the app compile, the text tests `quicktest.py` picks, `:app:testAndroidHostTest`, CI, and once on the emulator: no black from the match's start to the 3D table, both orientations.

**07:** a short check on Christian's phone: start a match in 3D three times; the cover with its text, then the 3D table; how long it takes, and no black.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2027-01-02T04:58:00-05:00 | 2027-01-02T05:17:06-05:00 | 19m | 894604d3 | part: steps 1-4 and the tests, PR 456; wait: the check on a screen (the laptop has no emulator image); stale check: small drift |
| 2 | 2027-01-02T05:46:02-05:00 | 2027-01-02T05:56:33-05:00 | 10m | 894604d3 | done |

Started 2027-01-02T04:58:00-05:00 · Resolved 2027-01-02T05:56:33-05:00 · Elapsed 0h 58m · Active 29m

## Outcome (2027-01-02)

**Intent.** No black table on Android while the 3D view makes its first picture.

**Applied solution.** `HdCover` (`HdBoard.kt`), drawn by `GameScreen.kt` over the 3D pane and under the HUD's panels, until `TableRenderer.onOpen`. On Android that now waits for `Gpu3d.pictured()`, a Filament `Fence` made after the first whole frame and polled without waiting, or for 15 s. Leaving the screen or a new surface puts the cover back (`onLost`). The web is as before. The time to the first picture is in the TC3D log (`first picture after N ms`). Commit 894604d3, PR 456.

**Different from the plan.** The log line is in every build, as the other TC3D lines are. `makeGpu` (`Table3d.android.kt`) lets a test put a `FakeGpu` in a match.

**Checked.** App tests and the engine's text tests (713); CI; the laptop's emulator (debug build, screenshots every half second or so): a match's start in portrait (first picture after 10.2 s, 3.4 s of them after the frame was handed over) and in landscape (5.8 s), 2D to 3D (3.5 s), and back from the home screen: the cover, then the table, no black in any picture. Back from the home screen the table was there in the first picture taken, about 0.7 s after the new surface.

**Left out.** The map builder's 3D look is still black until its first picture: APP-297 (finding).

**Phone test.** 07 "APP-262".
