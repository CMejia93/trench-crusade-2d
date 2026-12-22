# Plans audit: every plan in docs/plans/ against 03, 06, 08, fixed-bugs, the code and the books

Written against f8a83db (main, 2026-12-19; the Team planning project, secondary planner). Asked by Christian (T2): audit every plan in `docs/plans/` (not `archive/`) and its 03 entry. Doc changes only. Christian approved the merges and the doc edits in the conversation (2026-12-19), so the fixes below were made in the same docs commit and none went to 06.

**Scope:** 38 plans, 47 entries in 03, 7 findings in 06. Names were checked against the code with `tools/codemap.py` and `tools/grep.sh`. Data was checked with `tools/data.py` and a JSON read of the info files. Book pages were checked with `tools/book.py` (Rulebook, Sultanate, Court, Naval Raiders, Heretic Legions and Black Grail texts; PDF page numbers).

## Summary
| Check | Found | Done in this commit |
|---|---|---|
| Plans with no 03 entry | 7: every item is done | Archived (11 plans in all, with the 4 below) |
| Solved or overtaken, still in 03 | APP-30, APP-13 (only a phone check left); APP-34, DOCS-8 (covered elsewhere) | APP-30 and APP-13 closed (Outcome, 08, archive); APP-34 and DOCS-8 dropped |
| ⛓ waits naming finished items | 6 entries | Removed from 03, with amendments |
| Plans wrong against later code or rules | SIM-38 (MOVE-16), APP-36 (RULES-14) | Amendments |
| Smaller plan errors | 9 | Amendments |
| Close-out and Execution log gaps | APP-133, APP-122/125, APP-138, APP-140, BUILD-16, BUILD-26 | Fixed |
| 03 entries with no plan | none | — |
| 06 findings already covered by a plan | none | — |

## 1. Plans with no 03 entry: all solved
Every item in these plans is done, so they move to `docs/plans/archive/`:
- `2026-12-12-cover-indicator.md` (APP-23, `fixed-bugs.md`), `2026-12-12-obstacle-placement-and-squeezing.md` (MOVE-3), `2026-12-12-quick-match.md` (APP-14) and `2026-12-13-build-9-apk-to-google-drive.md` (BUILD-9). Each already said "done ... nothing to run" (DOCS-6, 2026-12-14).
- `2026-12-12-3d-camera-45-degree-steps.md`: APP-20 is done (`fixed-bugs.md`, `TableCamera.STEPS = 8`), and APP-22 was dropped by APP-97's amendment.
- `2026-12-15-build-16-slow-tests-shards-nightly.md`: BUILD-16 is done (08, 2026-12-16). The plan had no Outcome, and its 08 entry named no plan. Both are added.
- `2026-12-18-rules-9-follow-ups-gluttony-ammunition-coveted.md`: RULES-11, RULES-12, RULES-13 and SIM-34 are all done (08, 2026-12-19), each with its Outcome.

## 2. Duplicates, overlaps and items already solved
- **APP-34** (optional; 3D camera turns to the nearest 45° view that sees both models when the target is hidden), plan `2026-12-12-3d-camera-direction.md` §5. Two items already cover it. APP-141's 2026-12-19 amendment adds `CameraDirector.aimTurn`, which turns the view at aim time to the eighth that lays shooter and target side by side. APP-100 opens a larger see-through cut round followed and targeted models behind terrain. The plan's main item, APP-32, is done (`fixed-bugs.md`; `play/CameraDirector.kt` exists). **Dropped**, plan archived.
- **DOCS-8** (the trimmed local slow-test rule), plan `2026-12-15-test-7-faster-tests.md`. 05's "Tests" rule (Christian, 2026-12-18) already cuts more: `quicktest.py --run` once, plus only the slow classes for the changed feature, with CI and the nightly "Slow tests" doing the rest. The plan's targets (01 "Tests" line 74, `claude/04-starter-prompts.md`) have also moved. Its ⛓ on BUILD-15 named a finished item. **Dropped**; TEST-7, TEST-8 and BUILD-15 are done, so the plan is archived.
- **APP-30** (3D animations): A0-A4 and the fade are done (4d8264f). A5 is only the frame-rate check, which is in 07 ("Frame rate", step 1). The 03 entry had no 🔒 mark, so a code thread could take it with nothing to do. **Closed** (Outcome, 08, archive); a failed check becomes a finding.
- **APP-13** (Eye view): phases 1-5 are done (4d8264f). Phase 6 is the 07 check "APP-13 (phase 6)", and the entry had no 🔒 mark. **Closed** the same way.
- **Overlaps kept, ordered rather than merged:**
  - APP-141 and APP-97: `aimTurn` uses `TableCamera.STEPS` (8). If APP-97's 22.5° edge taps make it 16, `aimTurn` follows (amendment added to APP-97).
  - APP-36 S5 and APP-146: the tuning starts from the 128 px sheets (existing ⛓).
  - APP-142 and APP-157: both read `HistoryEntry`. APP-92 already built APP-142's step 1 (existing amendment). No clash.
  - APP-126 and SIM-37: the deeds table greys rows that are not scored, and SIM-37 makes Suicidal Bravery scored through `ScenarioBrief.deeds`, with no table change (amendment added).
  - APP-105 to APP-109 and APP-116 to BUILD-23 amend each other already.
  - APP-55b and APP-65/APP-66 are different steps of the Library.

## 3. 03 entries
- **⛓ waits naming finished items** (all in 08), removed:
  - APP-132 on APP-127;
  - APP-134 on APP-128;
  - APP-125 on APP-123;
  - APP-126 on SCENARIOS-4 and on APP-114;
  - APP-78 "after SIM-33 and SIM-32" (now "after SIM-38", which SIM-38's own entry already says);
  - DOCS-8 on BUILD-15 (dropped).
- **Gate marks:** BUILDER-19 has only R6 left, Christian's review, but its entry did not say "gate:". It does now, so code threads skip it.
- **Phone-check waits:** every 🔒 names a test that is in 07: APP-54 (APP-28), APP-39, APP-38 (APP-36) and APP-56 (APP-66). APP-67 is only reserved, which is fine.
- **Plan paths:** every `Plan:` path in 03 exists, and every named amendment exists. APP-39 pointed to a section "Progress (APP-39)" that the plan calls "Progress": corrected.
- **Tags:** the lane and model tags in 03 match each plan's header or table: APP-130 to APP-142, SCENARIOS-4/APP-126, APP-105 to APP-109, APP-116 to BUILD-23, APP-122 to APP-125, and the single-item plans.
- **IDs:** the next free IDs at the top of 06 are used nowhere else. Every ID that an open plan names as a wait or an amendment reason is in 03, 08 or `fixed-bugs.md`, or is explained in its plan (SIM-35 folded into SIM-24, APP-153 cleared by an amendment).

## 4. Errors in the plans (checked against the code and the books)
- **SIM-38: its test boards may no longer climb.** MOVE-16 (ae92b82, merged after the plan's b3a26bb) makes a raised-ground side of up to 3" Open terrain (`raisedSide`, `openStep`; Rulebook p.30). So `climbs(from, to)` is false there. Step 1 uses "2" up a sheer side", "a 3" side" and "a 2" ledge": on raised ground those are now walks. Amendment: use walls, buildings or sides over 3", assert `climbs` on the board, and add a case where a forced line walks a raised side of 3" or less. Line numbers updated: `puppetLines` ~1198, `forcedPath` ~1247, `awayCells` ~1311, `pullToward` ~1350. The quoted rules match the books: Rulebook p.17 (forced moves), p.19 (Climbing Sheer Surfaces), p.36 (Dragged Forwards); Court p.27 (Yours to Take); Heretic Legions p.8 (Puppet Master); Black Grail p.8 (Terrifying Hallucinations); Rulebook p.72 and p.84 (Unstoppable Object).
- **APP-36 S5: its size constant has gone.** RULES-14 sizes each figure from the model's height (`SheetSprites.Cut.frameInches`, `MIN_FIGURE_PX`). `FRAME_INCHES` is now only the fallback, yet S5 and the APP-146 amendment still said to tune it. Amendment: the tuning is now the anchors and the idle phase, and a wrong size is a model-heights data fix.
- **APP-146: page numbers.** In the Sultanate text the Flame Cannon and its Greek Fire are on p.9 (the plan says p.8). The Titan Zulfiqar is on p.10 (plan: p.9), and the Marid Shovel is on p.9 (cost table p.7). The Lion of Jabir (p.15), the Brazen Bull (p.16) and the Kalkan (p.20) are right. The phrases "mere handguns" and "heavy artillery that even the superhuman Janissaries cannot lift" are both on p.16 (the Brazen Bull's entry). Amendment added.
- **SIM-24:** step 2 cites "Approvals in 01", but that section is in 05. Step 3's `p.caution` already exists (`Personality.caution`, `Ai.kt` ~11). Amendment added.
- **APP-61:** its header waits for APP-62, which is done; the real wait is APP-70, as 03 has it. Amendment added. `flyShots` is now at `TableRenderer.kt` ~1060, and `Projectiles.heading` is still unused in the app, so the premise holds.
- **BUILDER-22:** its header waits for BUILDER-21, which is done; the only wait is SIM-24. Amendment added.
- **APP-130 plan:**
  - APP-134 step 3 and APP-136 step 1 name the game panel drawer and the APP-91 game menu. Both are gone: APP-139 removed the drawer, and APP-140 turned the menu into the pause screen.
  - APP-136 step 4 calls APP-92 "backlog", but it is done. Its log opens each roll's `RollCard` in place (`HudGameLog.kt` `LogActionRow`).
  - Amendment added. The rest still matches the code: `FxTiming` still has `DICE_MS`, `SUCCESS_DICE_MS`, `LOOSE_ROLL_MS` and `tapTo`, and has no `skipTo`; `HudPlacement.rollAnchor`, `RollSpot`, `HudForceCounter`, `forceCounts`, `RollHistorySheet`, `ModelActions` and `ModelRolls` exist; `SideColors` does not yet. `HistoryEntry.rollIds` exists (APP-92), as the earlier amendment says.
- **APP-78:** SIM-33 and SIM-32 are done, and the forced moves it draws now come from `forcedPath` (`GameMovement.kt` ~1270) and Othismos (`GameSultanate.kt` ~153), both still `"move"`, so the premise holds. Amendment: it runs after SIM-38, and a climbing forced move gets the same kind.
- **APP-97:** no word on APP-141's `aimTurn`, which sits above it in 03. Amendment added. The twist and thumb turn it removes are still in `HdBoard.kt` ~306-332, and `FocusSet.MIN_R` and `MAX_R` exist.
- **APP-55b:** the plan says it "adds the INTERNET permission". The app already has it, from BUILD-3c's update check. Amendment added.
- **Checked and still right:**
  - **APP-70:** `detonateInfernal` still resolves victims without `reactOnly`, and `doShootPoint` still emits a "SCATTER" strike for a bomb left as a mine. Naval Raiders p.34.
  - **SIM-25:** the battery rules match Sultanate p.21 (buying on p.19). `Board.pieces`, `setUpPainEngine` and Unstoppable Object (`GameAttacks.kt` ~981) exist. Line numbers have drifted, harmlessly.
  - **SIM-37:** Rulebook p.79 and p.18 quoted correctly; `unscoredDeeds` and `Ai.chargeWrap` are as described.
  - **MOVE-6:** `Geometry.place` still stands a base at the height of the cell under its centre, and `PlacementScanTest` still excludes the 60mm spots.
  - **APP-125:** the `ChipRow(false)` rows in `MainActivity.kt` ~277-280 and Options' `ChoiceRow` are still there.
  - **APP-126:** `ScenarioPill`, `DeedRow` and `state.deeds` exist.
  - **APP-157:** `LogActionRow`, `LogAction`, `P.amber` and `P.gold` exist, and so do `LogEntryTest` and `GameLogFilterTest`.
  - **APP-66:** no info file has a `src` field yet. APP-158's pages are right: Court p.9 has the Torture ACTION and p.13 has Fell Arrows, though the p.13 table is garbled in the text.
  - **APP-28 H7:** the Classic switch is still there (`Settings.hudLayout`).
  - **APP-39:** L1 shipped as `ActionTiming` and `SessionTimingTest` (the plan says `SessionTimings`); a history note, not changed.

## 5. Execution log and close-out gaps
- **APP-133** was done in 08 (55eca69, PR 27), but its plan had an empty log and no Outcome, and 08 said "PR pending". The row (from 08's times), the Outcome and the commit in 08 are added.
- **APP-122/APP-125:** APP-122's "Started … Resolved" line stood under APP-125's empty table. It is moved under APP-122's table.
- **APP-138 and APP-140:** "see PR" in the Commits column, and "PR on branch …" in 08. The commits are 19e6aa3 (PR 32) and d304447 (PR 33).
- **BUILD-16:** no Outcome, and its 08 entry had no plan path. Both are added.
- **BUILD-26** was done by #89 (417b406, code threads side by side in worktrees, 01 line 17), but it left 06 with no `fixed-bugs.md` or 08 entry. Logged in `fixed-bugs.md`.
- **Left as history (not rewritten, per 01):**
  - APP-28 and BUILDER-19 have a "Resolved" line and an "Outcome (2026-12-15)" written for a partial session, and Result values outside 01's list ("H4 and H6 done; left: H7"). When each item closes, its final Outcome stands over those.
  - APP-65's log has no row although its Outcome and 08 entry exist.
  - The cloud sessions of 2026-12-18 are stamped in UTC (+00:00). That predates the Lima-time rule of 2026-12-19.

## 6. 06 findings against the plans
None of the seven is covered by a plan:
- **TEST-15** ([QUICK]): its fix holds. `FullGameStressTest.kt` line 55 is `else -> {}`, and `TestSessions.kt` has `answerSuggested`.
- **APP-158:** related to APP-66, which only links entries to book pages and does not fix card text. Not covered.
- **SIM-42:** `doCharge` (`GameMovement.kt` 966-1041) still never calls `checkMines`. SIM-32 and SIM-38 cover forced moves, not charges. Not covered.
- **SIM-43, BUILD-25:** not covered.
- **APP-120, BUILD-24:** left out of the web-port plan on purpose, as findings that come after BUILD-23 and BUILD-22.

## 7. Changes in this commit
- **Archived (`git mv` to `docs/plans/archive/`, 11 plans):** the 7 in §1, plus `2026-12-12-3d-camera-direction.md` (APP-34 dropped), `2026-12-15-test-7-faster-tests.md` (DOCS-8 dropped), `2026-12-12-3d-animations.md` and `2026-12-12-fps-targeting-view.md` (APP-30 and APP-13 closed). 08's plan paths for RULES-11, RULES-12, RULES-13, SIM-34, TEST-7, BUILD-15 and BUILD-16 now point to the archive.
- **03:** APP-30, APP-13, APP-34 and DOCS-8 are removed. The stale waits in §3 are gone. BUILDER-19 has its gate, and APP-39's section name is corrected.
- **08:** new entries for APP-30 and APP-13. Commits filled in for APP-133, APP-138 and APP-140, and a plan path added for BUILD-16.
- **`fixed-bugs.md`:** BUILD-26.
- **Amendments dated 2026-12-19 ("plans audit"):**
  - APP-130 plan (with the APP-133 row and Outcome);
  - SCENARIOS-4/APP-126;
  - APP-122 to APP-125;
  - SIM-33/SIM-32/APP-78;
  - SIM-38, APP-36, SIM-24, APP-61, BUILDER-22, APP-146, APP-97 and APP-55b (pdf-library);
  - archive notes in the 3D camera, 45° steps and TEST-7 plans.
- No model tag, lane tag or size changed. 06 is unchanged.
