# DOCS-6: audit of the project docs: conflicts, duplicates, stale plans and findings (plan)

Written against commit ca65988 (2026-12-14, Team account). No code changed. Scope: the Team project's docs (`claude/01`-`04`), the repo's `CLAUDE.md`, `docs/01`-`03`, `06`-`08` and `docs/plans/`.

Who does what: **T** = Team account (it owns 03/06 moves and plans since 2026-12-14), **C** = Claude Code on the PC (repo docs 01, 02, 07, 08), **U** = Christian (approval, or a project doc only he or an approved write can change).

## A. Conflicting instructions
| # | Where | Conflict | Fix | Who |
|---|---|---|---|---|
| A1 | repo `01` "Two backlogs" vs `03` layout | 01 says "Execute only items listed under **"Planned"** in 03", but the chain items sit under "Chain: ..." headings, not "Planned". Read literally, no chain step is executable. | 01: "Execute only items in 03 that name a plan (under "Planned" or a "Chain:" heading)". | C (01 wording needs U's OK) |
| A2 | Team `claude/01-conventions.md` vs the 2026-12-14 rule | Still says the repo's 01-03 are read-only for this account, "never commit project docs 01-03", and that the personal account's threads move proposed items into 03. Today's rule makes the Team account move them itself. | Rewrite: Team account commits plans, 03 and 06; the three-step planning rule. (Auto mode blocked this write on 2026-12-14; needs U's approval.) | T after U |
| A3 | Team `claude/04-starter-prompts.md` vs repo `01` / `06` | Blocks 1b step 5 ("add it to 03-backlog.md as a SIM task"), 1 ("Update ... 03-backlog.md once") and 2b step 7 ("add the bug ... to the "Bugs found" list in 03"; 03 has no such list) tell threads to write 03. Repo 01 says agents never add to 03; bugs go to 06 / `fixed-bugs.md`. | Replace with: findings to 06, fixes to `fixed-bugs.md`, finished items to 08. | U |
| A4 | Team `04` "Before you start" vs repo `01` Session setup | 04 makes the watcher and `agent.bundle` the normal path; repo 01 (since 2026-12-12) makes the PC thread the default and the watcher only a fallback. | Drop the watcher steps from 04 or mark them fallback. | U |
| A5 | `03` order of work | Three orderings overlap: "Queue order" (APP-30, APP-28, APP-13 "in that order") vs the Planned list (APP-13, APP-28, APP-30), and the chains vs "items outside any chain". It never says whether non-chain Planned items run before, between or after chains. | One "Order of execution" paragraph: chain findings-2 steps 0-1, HUD chain, findings chain, findings-2 steps 2-5, then the rest of Planned in list order, then "After the chains". Delete "Queue order". | T |
| A6 | chain file `2026-12-13-findings-batch-chain.md` vs `03` | The chain still has BUILD-11 in step 3; 03 moved it to the findings-2 chain's step 0. | Note in the chain file: "BUILD-11 moved to findings-2 step 0 (2026-12-14)". | T |
| A7 | `02` within itself | The Black Grail row says "INFECTION MARKERS not" simulated; its own Known gaps line (and SIM-13 batch 1) says they are. | Row: "INFECTION MARKERS simulated (SIM-13 batch 1)". | C |

## B. Duplicates and overlaps
| # | Items | Overlap | Fix | Who |
|---|---|---|---|---|
| B1 | SIM-20 (06) and BUILD-1 (03) | Both list the campaign-only rules (Tormentor Chains, Patrons, Battle Scar, Hallowed Anchorite, Quartermaster, Specialist Force ...) and both wait for one decision: plan a campaign mode or not. | Fold SIM-20's list into BUILD-1 and drop SIM-20 from 06. | T |
| B2 | APP-22 (03) and APP-46 | APP-46's two-finger twist to turn the 3D camera shipped in be3108f; APP-22 is the same gesture plus a 45° snap. | Cut APP-22 down to "snap the twist to 45°" (optional), or retire it. | T, U decides |
| B3 | 07 "APP-35 (part 2): Warband templates" and "BUILDER-16: template filters" | Part 2 expects "12 templates"; there are 195, and the BUILDER-16 test covers the same screen. | U: drop APP-35 part 2 (07 removes a test only on U's word). | U |
| B4 | 07 "APP-35 (part 3): Tactical HUD preview" and "APP-29" / APP-28 tests | Part 3 turns on "Tactical HUD (preview)"; since APP-47 the HUD is on by default as "Full-screen map (tactical HUD)". Step 4 ("the usual layout") still works, steps 1-3 name a gone option. | U: drop or rewrite with the new option name. | U |
| B5 | Change log at the top of repo `01` | One ~400-word paragraph repeats what the sections say, and part of it is no longer true ("03 holds only planned work **and phone checks**"; phone checks moved to 07). Every thread pays for it each session. | Keep the last line only; the history is in `git log`. | C (U's OK) |

## C. Stale plans, findings and lines
| # | What | Status | Fix | Who |
|---|---|---|---|---|
| C1 | 06: APP-45 | Done, already in 08. | Delete from 06. | T |
| C2 | 06: MOVE-4, MOVE-5, APP-46 | Have a plan (`2026-12-13-movement-and-screen-fixes.md`) and are part built (84a5e81, 243c011, be3108f); the Outcome lists what is left. Under the new rule they may not stay in 06. | Move to 03 as "Done: ... Left: ..." entries (left: MOVE-4 crate/wreck tops + scan test; MOVE-5 safe-way-up check + ladder icon; APP-46 two-thumb drag + thumb buttons). This takes most of DOCS-5's job. | T |
| C3 | 06: APP-47 | Step 1 done (be3108f); step 2 continues as APP-28 H6-H7 (03). | Delete from 06. | T |
| C4 | APP-36 S5/S6, APP-37, APP-38 | Plan `2026-12-13-app-36-unit-sprites.md`, S0-S4 done (7b9728e); the rest is in neither 03 nor 06, only named by DOCS-4. | Add APP-36 (rest) and APP-37 to 03 with that plan; APP-38 is a phone check (07). Closes DOCS-4. | T |
| C5 | Plans with no 03/08 entry: `2026-12-12-3d-move-area-lag` (APP-25), `-view-switch-replay-and-lock` (APP-18), `-cover-indicator` (APP-23/24), `-landscape-lobby` (APP-16/17), `-obstacle-placement-and-squeezing` (MOVE-3, SCENARIOS-2), `-quick-match` (APP-14/15), `2026-12-13-build-9-apk-to-google-drive` (BUILD-9) | All built (commits and `fixed-bugs.md` entries) before 08 existed; none has an Outcome. | One line at the top of each: "Done before 08 existed; see `fixed-bugs.md` / commit <id>." No 08 entries needed. | T |
| C6 | repo `01` "Committing": "Not committed yet: ... `ui-test-junit4` ... ask the user before adding them" | BUILD-7 committed them (946a821; `app/build.gradle.kts` lines 32, 57). Team `04` block 6 repeats it. | Delete both. | C, U |
| C7 | `02` Known gaps | "Trench Pilgrims: Broken on the Wheel" and "Procession: Broken on the Wheel" are simulated (SIM-2 batch 6); only the human choice screen is left (SIM-22). Mercenaries: Faithful Followers and Sworn Brethren are in the engine (SIM-3). Header "after d2de5b6" is old. | Update those lines and the header commit. Also "Now step 2 of the Audit process in 01-conventions.md" → in `docs/agent-reference.md`. | C |
| C8 | Team `04` blocks 1 and 1b | Every faction they name is audited, and the cross-faction equipment check is done (02). Block 2's examples (SKIRMISHER evade, Infection Markers) are built. | Retire 1 and 1b; a "start backlog item <ID>" block fits the planned-only backlog better. Starter prompts drive execution, so the copy that matters may be the personal project's. | U |
| C9 | `03` history paragraphs | "Moved in from 06 (2026-12-13 ...)", "(2026-12-14 ...)" and the done half of "Queue order" are history. | Delete (git log keeps it). | T |
| C10 | `08` location tags | Entries still call SIM-22, APP-57, BUILDER-17..19 "(finding)"; they are in 03 now. | Change to "(backlog)" when next written. | C |

## Outcome (2026-12-14)
- **Intent:** one set of instructions with no contradictions, and a board with nothing finished or duplicated on it.
- **Applied solution:** Christian asked the Team account to plan and run this task itself (2026-12-14), so every row was done in one docs-only commit, not via Claude Code: A1, B5, C6 (repo 01); A5, C9, B1, B2, C2, C4 (03: one "Order of execution", history paragraphs gone, SIM-20 folded into BUILD-1, APP-22 cut to the 45° snap, MOVE-4, MOVE-5, APP-46, APP-36, APP-37 added with Done / Left); C1, C2, C3 (06 emptied: APP-45 done, APP-47 into APP-28, the rest moved to 03); A6 (chain file notes); A7, C7 (02); B3, B4 (two 07 tests dropped), the APP-38 check renamed; C10 (08 tags); C5 (status line on seven old plans). DOCS-5 and DOCS-4 were closed by the same commit (08). DOCS-3 step d (the 01 ui-test note) is done here; DOCS-3 keeps its other steps. The MOVE-5 leftovers stay on its 03 line rather than becoming new findings, because the 2026-12-14 rule keeps planned work out of 06.
- **Team project docs (A2, A3, A4, C8, C6 in 04):** `claude/01-conventions.md` and `claude/04-starter-prompts.md` are rewritten by the same task in the Team project, not in the repo.
- **Left out:** none. The order for "Planned" items outside the chains (A5, point 5) is the Team account's reading of the old Queue order; Christian corrects it if wrong.
- **Phone test:** none.

## Amendment (2026-12-17, code)
**Recommended model:** [Sonnet]. Christian (2026-12-17): every plan states the model to start it with; the plan was done before model tags existed (2026-12-14); this tag is set now by the 01 rule ("Every backlog item has a model tag"), for reference.
