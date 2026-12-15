# Backlog audit: 03 items against their plans and the code (2026-12-14)

Written against commit c872e59 (Team account, read in a clone of the PC bundle). No code changed. Asked by Christian after APP-58 showed that an APP-51 change had already done part of APP-42 while APP-13's matching part was not done.

## What was checked
- **Every 03 item (29 after TEST-6):** the plan file it names exists; every "after X" / "waits for X" points at an item still in 03 or done in 08; no item is also in 06 or already closed in 08; no ⚠ or "Paused" marker left without a finding.
- **The "left" lists of the partly done items** (APP-28, APP-30, APP-7, APP-13, SIM-3, SIM-13, SIM-15, MOVE-4, MOVE-5, APP-46) and the unstarted chain items (SIM-21, BUILDER-17, BUILDER-18, SIM-22, APP-57): searched the engine, app, data and tests for the work they describe.
- **Overlaps between plans** that touch the same code: APP-42 / APP-13 / APP-51 (done as APP-58), APP-28 / the HUD chain, APP-46 / APP-48, APP-7 / APP-43, SIM-13 / SIM-19.
- Only checked mechanically (plan exists, waits valid), not against the code: SIM-12, APP-39, SIM-16, BUILD-1, BUILD-3b, BUILD-3c, APP-22, APP-34, APP-36, APP-37, APP-55, APP-55b.

## Found and fixed in 03 (this commit)
1. **APP-28 listed done work as left.** The plan's Progress section says the target card (`HudTargetCard`, H4 part) and H5 (`HudRosterRail`, the roll card) were done in a4a2eef / 91de339; the 03 line still listed "target card", "roster rail and roll toast". Left is now: H4 prompt sheet, H6 portrait (APP-53's model sheet already opens as a bottom sheet in portrait), H7.
2. **APP-7 G6 understated what exists.** `GamePreviews.kt` (lines ~118, ~479, ~482) already shows Black Heart and Taedium Operandi as info lines marked "not counted in the chance shown". What is left is the chance figure per choice, as the plan's G6 describes. Wording corrected.
3. **SIM-15 did not mention the unreviewed work** found uncommitted in the main folder on 2026-12-14 and saved to branch `wip/sim-15-found` (ac0684f). The next SIM-15 thread now reviews that branch first.
4. **Stale waits:** APP-42 and APP-37 wait "after APP-41", which is done (e108a73). Marked done on both lines.

## Needs Christian's decision (gate added to the 03 entry)
5. **APP-46 step 3 goes against APP-48.** APP-46's plan (`2026-12-13-movement-and-screen-fixes.md`, APP-46 step 3) offers an Options switch that moves ⟲ ⟳ to the bottom-left and bottom-right corners of the map. APP-48 (done) moved all camera controls to the upper left at Christian's request, and the bottom of the screen now holds the roll strip (APP-49) and the action bar. **Team recommends dropping step 3** and keeping step 2 (the two-thumb drag), which needs no buttons.

## Checked and consistent
- SIM-13: its left list no longer has "removal of Infection Markers" (SIM-19 did it and updated the line). The other left rules (Self Sacrifice, Bolgias Gut, Plague Almoner, Broken Crown, Tapeworm Throng, Bombardment Horde, ...) have no engine code. "Bodyguard" and "Leeching Presence" in the engine are Trench Pilgrims / Desecrated Saint rules, not the Black Grail ones.
- SIM-15: Puppet Master and the mines have no engine code; Price of Greed, Target of Wrath and Fade appear only in `Variants.kt` (Builder data), not in the simulator.
- SIM-3: no app code for Faithful Followers yet, as the line says.
- APP-30: no fade for Out of Action models yet; APP-50's fade is for terrain and embers only.
- MOVE-4 / MOVE-5: `PlacementScanTest` and the "safe way up" check do not exist yet, as the lines say.
- Unstarted chain items: SIM-21 (Troop Flags have no HELD tag), BUILDER-17 (the Court "kit changed" warning and its `TemplatesTest` exception are still there), BUILDER-18 (no `LeaderWarningTest`), SIM-22 (`breakOnWheel` exists in the engine, no prompt), APP-57 (no `Deployment.pointOk` / `deploySnap`): none is already built elsewhere.
- APP-42 / APP-13: settled by the APP-58 amendments (c872e59).

## Worth knowing
- The HUD chain and "findings batch 2, steps 0-1" sections in 03 are empty now (all their steps done). They are left as headers because the HUD one names the APP-54 phone check.
