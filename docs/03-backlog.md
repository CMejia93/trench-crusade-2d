# Backlog: planned work only (tag each item with its section)

This file is the work queue and nothing else: every rule about it (who adds, orders and edits items, lane and model tags, locks and waits, findings that pause an item, the Execution log, closing an item to 08) is in `docs/01-conventions.md`; the planner's rules are in 00, code threads' in 05.

**How to read it.** Executed top to bottom: a thread takes the first item that names a plan, is not done, not `[TEAM]`, not Paused or marked "⚠ see <ID>", not named by a `[BLOCKER]` or `Affects:` finding in 06, and whose ⛓ and 🔒 waits and gate are cleared (01, "Backlogs and the work queue" and "⛓ Locks and 🔒 waits"). Each entry, about 300 characters at most (Christian, 2026-12-19): `**ID** [lane] [model] (waits, locks, gates, progress): what it is in one line. Plan: <path>`. Dates, history and reasons live in the plan, not here.

Sections (the ID prefixes): RULES (rules and faction data), SIM (simulator and AI), BUILDER, APP (lobby, UI/UX, animations), MOVE (tabletop movement), SCENARIOS (scenarios and maps), BUILD (APK build and release), TEST (failing or missing tests), DOCS. The history of fixed bugs up to 2026-12-10 is in `docs/fixed-bugs.md`; read it only when a task needs it.

## Started (Christian, 2026-12-16 re-rank): in progress, or waiting on a gate or phone check; a waiting item is skipped (01)
- **BUILDER-19** [THREAD] [Opus] (gate: R6, Christian reviews the 21 weak templates in `docs/template-review-v1.1.md`; done R0-R5, 6528df0): template review. Plan: `docs/plans/2026-12-14-builder-19-template-review.md`.
- **APP-28** [THREAD] [Opus] (🔒 H7 waits for phone check APP-54, of which only step 8 is left; done H1-H6; left: H7, removing the old layout and the switch): tactical HUD layout. Plan: `docs/plans/2026-12-12-contextual-unit-hud.md`, "Amendment (2026-12-18, APP-104)", "Progress".
- **APP-39** [THREAD] [Opus] (🔒 waits for phone check APP-39: L3-L5 start only after Christian sends the lag numbers; done L1-L2): actions lag behind the tap. Plan: `docs/plans/2026-12-13-action-lag-and-off-turn-actions.md`, Part 1, "Amendment (2026-12-16, APP-73)", "Progress".
- **APP-36** [THREAD] [Sonnet] (🔒 S5 waits for phone check APP-38; ⛓ waits for APP-146: APP-38 is re-run on its 160 px figures and the tuning starts from them; done S0-S4, S6; left: S5 phone check and tuning, 07 "APP-38"): unit sprites. Plan: `docs/plans/2026-12-13-app-36-unit-sprites.md`.

## Ranked plans (re-ranked 2026-12-18 at Christian's one-time request: by how critical, then the largest plan first; Team account re-ranked 2026-12-16; each new plan placed by how critical it is; UI items first, Christian 2026-12-24)
- **APP-227** [CODE] [Sonnet] (on the PC's emulator; one sitting with APP-218, a commit each): terrain shadows in the 3D view 25% lighter, the sunlit ground unchanged. Plan: `docs/plans/2026-12-23-app-227-lighter-terrain-shadows.md`. Done: the light values (steps 2-3, computed). Left: Christian's look on the next APK (steps 4-5); not for a thread to redo.
- **APP-120** [THREAD] [Opus] (done: P1, P2a-P2c; left: P2d): the 3D table in the browser with Filament, one renderer shared with Android. Plan: `docs/plans/2026-12-21-app-120-3d-table-on-the-web.md`, "Amendment (2026-12-24".
- **APP-237** [THREAD] [Opus] (started): the camera stays centred on the model you pick and move, and still turns. Plan: `docs/plans/2026-12-25-app-236-237-pick-and-camera-lock.md`.
- **SCENARIOS-19** [CODE] [Sonnet] (any time; does not change play): Elimination is won by the value taken from the table, each ☼ worth 30 ducats, with no other points. Plan: `docs/plans/2026-12-25-scenarios-19-elimination-by-value.md`.
- **TEST-23** [CODE] [Sonnet] (any time; tests only): a test for the 13 general rules that have none. Plan: `docs/plans/2026-12-25-test-23-general-rules-tests.md`.
- **RULES-27** [CODE] [Sonnet] (after MOVE-22: SIM-59 has started; reads the Court book's Sin pages): Hateful is in no book, so its code and texts go; see the plan's amendment. Plan: `docs/plans/2026-12-25-rules-25-29-app-235-docs-16.md`.
- **SIM-59** [THREAD] [Opus] (not beside another AI or movement item): does the right side win more in Elimination on Cinder Shelf? 2,400 games first; closed if the lean is under 5%. Plan: `docs/plans/2026-12-25-sim-59-move-22-even-sides.md`.
- **MOVE-22** [THREAD] [Opus] (⛓ waits for SIM-59 steps 1-2: it changes the games they count; same thread): a base's spots in a cell are the same turned round, so both sides can stand in the same places. Plan: `docs/plans/2026-12-25-sim-59-move-22-even-sides.md`.
- **RULES-33, RULES-31, RULES-35, RULES-30, RULES-32** [THREAD] [Opus] (⛓ waits for MOVE-22; one thread, in this order, a commit each): no markers against forced rolls, ☼ score VP, task order, Falls when taken Down at a ledge, moving while engaged. Plan: `docs/plans/2026-12-25-rules-30-35-general-rules.md`.
- **RULES-34** [THREAD] [Opus] (⛓ waits for MOVE-22 and the RULES-30 to 35 thread; part C only with Christian's yes): the match kit labelled "not simulated" is played. Plan: `docs/plans/2026-12-25-rules-34-not-simulated-kit.md`.
- **APP-146** [THREAD] [Opus] (Paused at P1's gate by Christian, until all gameplay is ready to test; done: P0, and P1's 25 Janissary rows, on branch `claude/project-thread-g0k3fv`; left: his go, P2-P7): figures drawn by code in parts, posed on skeletons, converted to 160 px pixel art. Plan: `docs/plans/2026-12-21-app-146-generated-sprites-160.md`.
- **APP-103** [CODE] [Sonnet] (after the figures it matches): original faction emblems on the badges. Plan: `docs/plans/2026-12-18-app-103-faction-emblems.md`.

## Team decisions, optional and gated items (code threads skip these until Christian or the planner clears them)
- **BUILD-1** [TEAM] [Opus] (campaign; a decision for Christian): campaign-only rules gathered under one CAMPAIGN group, and whether to plan a campaign mode. Plan: `docs/plans/2026-12-13-build-1-campaign-costs.md`.
- **BUILD-3b** [THREAD] [Sonnet] (when a public build is wanted): signed release with Christian's keystore. Plan: `docs/plans/2026-12-13-build-release-and-test-deps.md`.
- **APP-55b** [CODE] [Sonnet] (gate: only if Christian approves downloading the PDFs, which may not be committed): Library phase 4, download on demand. Plan: `docs/plans/2026-12-13-pdf-library.md`.
- **BUILDER-24** [CODE] [Sonnet] (for later, Christian 2026-12-21; P2 also needs his real export with a Grand Cannon): the export says what it leaves out, then carries the gun batteries. Plan: `docs/plans/2026-12-21-builder-24-export-gun-batteries.md`.
