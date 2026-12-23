# APP-202: half of the 3D table disappears (plan)

Written against 226c755 (main, 2026-12-22, the planner). No code changed.

**Lane, model, size:** [CODE] [Opus], 1-1.5 h. It needs the PC's emulator. Stop after 1 h without a cause and write what was ruled out.

## What is known
- Buried Sap, 3D: tap ⟲, then ⤢, drag the table left. Everything right of the screen's centre line vanishes and stays gone until the table is turned. 4 of 4 tries on the PC's emulator, one of them on main. Picture: `build/scenarios-15/3d-main-buried-sap-right-half-missing.png` on the PC.
- The edge is a straight vertical line at exactly half the screen's width (1,200 of 2,400 px), and what is left of it is drawn in the right place and size. The table is **one** mesh with one bounding box (`TableRenderer.setBoard`), so neither a missing piece of the mesh nor Filament's culling can cut it along the screen. It is cut while drawing: by one of the passes, the graphics driver or the emulator.
- Seen once besides: coloured blocks across the top of the 3D view on Gallows Redoubt.

## Steps
1. **Reproduce** on main with the steps above. Log the camera (eye, target, near, far), the viewport and Filament's backend (`engine.backend`) in the last good frame and the first bad one. Is it the same camera position each time? Do the figures vanish too, or only the terrain?
2. **Emulator or app?** Repeat with the emulator's other graphics modes (`-gpu host`, `-gpu swiftshader_indirect`). If a phone is connected with USB debugging, or Christian has tried it, use that too.
   - Only one mode fails and no phone does: it is the emulator's. Write it in `docs/known-pitfalls.md` with the mode to use, change no code, close the item.
3. **Find the pass.** Set that camera directly and switch off one thing at a time: ambient occlusion, depth of field, bloom, fog, vignette, FXAA, shadows, colour grading; then all post-processing (`view.isPostProcessingEnabled = false`). Then the terrain material's see-through cut (`cut` = 0) and the highlight layers.
4. **Fix at the cause:** a setting of ours that is out of range at that camera (near and far, focus distance, blur size) is clamped in `TableCamera` or `applyCamera`, with an engine test when it is in `TableCamera`. If it is Filament's own (1.75.1 today), try the newest version. A version step needs the materials built again and the 3D screens looked at, so keep it only if it cures this; otherwise leave the guilty effect off where it fails.
5. **Check:** the four tries again, then ⟲, ⤢ and a drag to each side on Buried Sap, Gallows Redoubt and Cinder Shelf, in portrait and landscape. Pictures before and after. If an effect changed, compare the frame rate.

**Tests:** app compile, `:app:testDebugUnitTest`. **Phone test:** none; if the cause was in the app, smoke step 3 names the drag. Commit: `APP: APP-202 <what>`.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-22T22:11:22-05:00 | 2026-12-22T22:31:00-05:00 | 20m | docs only | done |

Started 2026-12-22T22:11:22-05:00 · Resolved 2026-12-22T22:31:00-05:00 · Elapsed 20m · Active 20m

## Outcome (2026-12-22)
**Intent:** find why the right half of the 3D table vanished after a drag on Buried Sap, and fix it or show it is only the emulator's.

**Applied solution: not a bug; no code changed.** Nothing is missing. The straight edge in the middle of the screen is the table's own edge.
- **Why it looks cut:** the camera's target cannot leave the table (`TableCamera.panned` keeps it within 0..width and 0..height), so a long drag stops with the table's edge exactly in the middle of the screen. After ⟲ and ⤢ on Buried Sap the view looks straight along the table (turn 2), so the eye is in the plane of that edge: the edge is a vertical line and the side wall below it is seen edge-on, hence invisible. A turn shows the wall again, which is why the table "came back".
- **Logged (host mode, OpenGL backend):** after the drag, target (22, 0), eye (95.5, 66.1, 0), near 4.94, far 353.4, viewport 2400 x 1080. Target z = 0 is the edge. The next drag left moves nothing.
- **Checked:** the calculated corners put that edge at x = 1200 of 2400 for its whole length, where the picture has it. The front wall is 898 px wide before and after the drag. Dragged the other way, the table stops with its left edge in the middle. With the camera forced 10" past the edge the side wall shows. The edge stays with every effect, shadows, culling and all post-processing off.
- **Coloured blocks on Gallows Redoubt (seen once before):** not seen again in one pass over all 16 directions in host mode. Cause unknown; write a finding if it returns.
- **Software graphics (`-gpu swiftshader_indirect`):** a separate fault. The 3D view is flat white and green, then black, also with every effect off, so the two modes could not be compared. In `docs/known-pitfalls.md`.

**Not tested:** a phone (none connected). The edge comes from the camera's own arithmetic, which is the same on every device. Portrait and Cinder Shelf (step 5) were not looked at, as nothing was changed.

**Left out:** nothing. Pictures on the PC: `build/app-202/`. **Phone test:** none.
