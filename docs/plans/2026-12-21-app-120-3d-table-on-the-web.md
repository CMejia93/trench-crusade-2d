# APP-120: the 3D table in the browser (plan)

Written against 40e3855 (main, 2026-12-21, planning conversation). No code changed.

**Lane, model, size:** [THREAD] [Opus]. P1 (spike) 3-4 h; P2 15-25 h, sized again after P1. **⛓ waits for BUILD-23: the site exists. Gate after P1: Christian decides if it is worth it.**

## Today
The web shows the 2D board. On Android `TableRenderer` and `HdBoard` drive Filament's Java API. The parts that decide what is drawn are already shared and tested: `TableMeshes`, `TableCamera`, `FxPose`, `AreaView`, the sprite sheets.

## P1: spike, on a branch, merged only as a doc
Draw one real table (Gallows Redoubt), six figures from the sprite sheets with their billboards, a shadow light, orbit and pinch, two ways:
- **A:** Filament's own JavaScript/WebGL2 build, called through Kotlin/Wasm externals: the same materials and look, a download of a few MB.
- **B:** three.js, fed with the same mesh arrays: a smaller download, the materials written again.

Measure for each: first-load size, frame rate on Christian's PC (and a phone's browser if there is one), how it sits under the Compose canvas, whether taps reach the board, and the lines of binding needed. Recommend one, or neither, with pictures of both beside the Android table. Stop at the gate.

## P2: build the chosen one
An expected `Table3d` for the web behind the 2D/3D switch the Android app has, 2D staying the default. Order: terrain and camera, figures, picking and aim marks, effects. What it cannot do in the first version is listed as findings. Rewrite this part in detail after P1.

Commits: `APP: APP-120 P1 3D web spike (doc)`, then one per part. **Phone test:** none.

## Execution log
P1:

| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| secondary account, cloud (Opus) | 2026-12-24T05:50:00-05:00 | 2026-12-24T06:22:00-05:00 | 32m | this doc commit; the trial f8241de9 is not merged | gate: build part 2 with three.js (recommended), with Filament, or not at all; stale check: small drift |

**Gate answered (Christian, 2026-12-24): part 2 is built with Filament, as on Android.** P1 results: `docs/web-3d-spike.md`; its list of what Filament's web side lacks is input for part 2's steps, which a planning conversation still has to write. The frame rate on the PC and a phone waits for Christian (the page "3D table trial").

P2:

| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
