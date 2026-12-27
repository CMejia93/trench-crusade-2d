# APP-245: the 3D table black on the first openings after a boot (plan)

Written against b453c348 (main, 2026-12-27, the planner). No code changed or run.

**Lane, model, size:** [CODE] [Opus], on the PC's emulator, at most 1.5 h Active. Low priority: never seen on a phone.
**Order:** not beside APP-246 or APP-227 (same renderer files).
**Collisions checked (b453c348):** Every open 03 plan and 06 finding, PRs 146 and 147, and APP-249's thread. APP-246 and APP-227: ordered, above. APP-243: none. The rest: none.

## What is known
On `Medium_Phone_API_37.0` with `-gpu host` the table is black, with its rings and panels drawn, in 1 of 15 openings of main's APK (81330e4a) and 2 of 17 of APP-240's, always within the first two openings after a boot. The TC3D log is normal, first frame included.
`TableRenderer.frame()` (~280-310) counts the table as open when the first frame is drawn, and then stops drawing at rest. So if that one frame comes out black, nothing draws it again until something moves. That is a guess, to be tested first.

## Steps
1. **A script** (kept out of the repo): cold boot, install, open a match in 3D, wait 5 s, screenshot, say black or not from the mean brightness of the table's area, close, open again. Ten boots, two openings each. Under about 2 black in 20, do ten more boots.
2. **When it is black, find what brings it back:** tap a model (a redraw); turn the camera; go Home and return (a new surface); leave the match and open it again. Take a second screenshot after each.
3. **Then decide:**
   - *A redraw brings it back:* the first picture was drawn too early. Do not count the table as open, or let it rest, until a few frames have been drawn after `onSurface` and after the last texture and material came in. The frame count must be a constant with a test. Resting still means no drawing, so phone heat does not change.
   - *Only a new surface or reopening does:* look at the swap chain in `AndroidGpu.kt` (~118-129): `onNativeWindowChanged` coming twice, or `onResized` arriving with a size of 0 or 1.
   - *Nothing does, or other 3D apps on the emulator show the same after a boot:* it is the emulator. Write it in `docs/known-pitfalls.md` ("open the table a second time after a boot") and close.
4. After a fix: the script of step 1 again, 20 boots, none black.

**Stop** at 1.5 h: write what was found here and leave it.
Tests: the app compile, `:app:testAndroidHostTest` (a test of the rest rule if it changed), the web compile (the renderer is shared).
Commit: `APP: APP-245 the 3D table draws until its first picture is really there`, or the pitfall note.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
