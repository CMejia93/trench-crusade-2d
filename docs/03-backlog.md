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
- **APP-146** [THREAD] [Opus] (Paused by Christian; gate: his yes on New Antioch's eight soldiers and the Court's 38 weapons; done: P0, New Antioch's and the Court's weapons drawn; on branches kept on the PC, not on GitHub: plan, "Handoff"): figures drawn by code in parts, posed on skeletons, converted to 160 px pixel art. Plan: `docs/plans/2026-12-21-app-146-generated-sprites-160.md`.
- **SCENARIOS-22** [THREAD] [Opus] (three parts; places come from SCENARIOS-20/21): the base for every rulebook scenario, then II Hunt for Heroes and XI The High Ground. Plan: `docs/plans/2026-12-25-scenarios-22-scenario-rules-hunt-for-heroes-high-ground.md`.
- **SCENARIOS-23** [THREAD] [Opus] (⛓ waits for SCENARIOS-22 part 1: same rules record): III Relic Hunt and VII Supply Raid: reinforcements, scenario ACTIONS, markers to claim or destroy. Plan: `docs/plans/2026-12-25-scenarios-23-relic-hunt-supply-raid.md`.
- **SCENARIOS-24** [THREAD] [Opus] (⛓ waits for SCENARIOS-23 part 1: attacker and defender): IV Trench Warfare: a halved defender, trench sections, secret mines. Plan: `docs/plans/2026-12-25-scenarios-24-trench-warfare.md`.
- **SCENARIOS-25** [THREAD] [Opus] (⛓ waits for SCENARIOS-23 part 1: scenario ACTIONS; gate after part 1: Christian sees the 48" table): V Armoured Train: wagons, crates, the gun. Plan: `docs/plans/2026-12-25-scenarios-25-armoured-train.md`.
- **SCENARIOS-26** [THREAD] [Opus] (⛓ waits for SCENARIOS-24 part 1: the random last Turn): VI Dragon Hunt: a neutral model on a 120mm base. Plan: `docs/plans/2026-12-25-scenarios-26-dragon-hunt.md`.
- **SCENARIOS-27** [THREAD] [Opus] (⛓ waits for SCENARIOS-24 part 1 and SCENARIOS-25 part 2: halved Force, carried markers): VIII From Below: ichor pits and samples. Plan: `docs/plans/2026-12-25-scenarios-27-from-below.md`.
- **SCENARIOS-28** [THREAD] [Opus] (⛓ waits for SCENARIOS-24, SCENARIOS-23 part 1 and SCENARIOS-25 part 1: mines, reinforcements, 48" table): X Don't Breathe: gas mines, clouds, bunkers. Plan: `docs/plans/2026-12-25-scenarios-28-dont-breathe.md`.
- **APP-103** [CODE] [Sonnet] (after the figures it matches): original faction emblems on the badges. Plan: `docs/plans/2026-12-18-app-103-faction-emblems.md`.

## Team decisions, optional and gated items (code threads skip these until Christian or the planner clears them)
- **BUILD-1** [TEAM] [Opus] (campaign; a decision for Christian): campaign-only rules gathered under one CAMPAIGN group, and whether to plan a campaign mode. Plan: `docs/plans/2026-12-13-build-1-campaign-costs.md`.
- **BUILD-3b** [THREAD] [Sonnet] (when a public build is wanted): signed release with Christian's keystore. Plan: `docs/plans/2026-12-13-build-release-and-test-deps.md`.
- **APP-55b** [CODE] [Sonnet] (gate: only if Christian approves downloading the PDFs, which may not be committed): Library phase 4, download on demand. Plan: `docs/plans/2026-12-13-pdf-library.md`.
- **BUILDER-24** [CODE] [Sonnet] (for later, Christian 2026-12-21; P2 also needs his real export with a Grand Cannon): the export says what it leaves out, then carries the gun batteries. Plan: `docs/plans/2026-12-21-builder-24-export-gun-batteries.md`.
