# Backlog: planned work only (tag each item with its section)

This file is the work queue and nothing else: every rule about it (who adds, orders and edits items, lane and model tags, locks and waits, findings that pause an item, the Execution log, closing an item to 08) is in `docs/01-conventions.md`; the planner's rules are in 00, code threads' in 05.

**How to read it.** Executed top to bottom: a thread takes the first item that names a plan, is not done, not `[TEAM]`, not Paused or marked "⚠ see <ID>", not named by a `[BLOCKER]` or `Affects:` finding in 06, and whose ⛓ and 🔒 waits and gate are cleared (01, "Backlogs and the work queue" and "⛓ Locks and 🔒 waits"). Each entry, about 300 characters at most (Christian, 2026-12-19): `**ID** [lane] [model] (waits, locks, gates, progress): what it is in one line. Plan: <path>`. Dates, history and reasons live in the plan, not here.

Sections (the ID prefixes): RULES (rules and faction data), SIM (simulator and AI), BUILDER, APP (lobby, UI/UX, animations), MOVE (tabletop movement), SCENARIOS (scenarios and maps), BUILD (APK build and release), TEST (failing or missing tests), DOCS. The history of fixed bugs up to 2026-12-10 is in `docs/fixed-bugs.md`; read it only when a task needs it.

## Started (Christian, 2026-12-16 re-rank): in progress, or waiting on a gate or phone check; a waiting item is skipped (01)
- **BUILDER-19** [THREAD] [Opus] (gate: R6, Christian reviews the 21 weak templates in `docs/template-review-v1.1.md`; done R0-R5, 6528df0): template review. Plan: `docs/plans/2026-12-14-builder-19-template-review.md`.
- **APP-28** [THREAD] [Opus] (🔒 H7 waits for phone check APP-54, of which only step 8 is left; done H1-H6; left: H7, removing the old layout and the switch): tactical HUD layout. Plan: `docs/plans/2026-12-12-contextual-unit-hud.md`, "Amendment (2026-12-18, APP-104)", "Progress".
- **APP-39** [THREAD] [Opus] (🔒 waits for phone check APP-39: L3-L5 start only after Christian sends the lag numbers; done L1-L2): actions lag behind the tap. Plan: `docs/plans/2026-12-13-action-lag-and-off-turn-actions.md`, Part 1, "Amendment (2026-12-16, APP-73)", "Progress".
- **APP-36** [THREAD] [Sonnet] (🔒 S5 waits for phone check APP-38; ⛓ waits for APP-146: APP-38 is re-run on its 160 px figures and the tuning starts from them; done S0-S4, S6; left: S5 phone check and tuning, 07 "APP-38"): unit sprites. Plan: `docs/plans/2026-12-13-app-36-unit-sprites.md`.

## Ranked plans (re-ranked 2026-12-18 at Christian's one-time request: by how critical, then the largest plan first; Team account re-ranked 2026-12-16; each new plan placed by how critical it is)
- **APP-172** [THREAD] [Opus] (best after PR 222, SIM-51, SIM-52, APP-192): in a match of two languages each player reads their own. Plan: `docs/plans/2026-12-21-app-172-each-players-language.md`.
- **APP-228** [THREAD] [Opus] (on the PC's emulator; not beside APP-227 or APP-218, same file): the 3D view does not draw smoke, which blocks Line of Sight on every table, so shots and charges are refused over ground that looks open. Plan: `docs/plans/2026-12-23-app-228-smoke-in-3d.md`.
- **APP-209** [THREAD] [Opus]: the hit is shown before any question about the injury (Blood Magic and the like). Plan: `docs/plans/2026-12-23-app-209-hit-before-injury-questions.md`.
- **APP-223** [THREAD] [Opus] (in APP-211's thread, on its branch, PR 222): a saved match loads within 10 s: the record keeps the AI's choices, and a load builds no prompts. Plan: `docs/plans/2026-12-23-app-223-faster-match-load.md`.
- **APP-211** [THREAD] [Opus] (⛓ waits for APP-223: Christian holds it until loading is faster; built in PR 222, not merged): save and load a match, in place of Rematch. Plan: `docs/plans/2026-12-23-app-210-211-pause-concede-save-load.md`.
- **APP-224** [THREAD] [Sonnet] (⛓ waits for APP-211: it changes how a match loads and may be the whole fix): a match resumed on the web opens within 10 s; measure again, then close or report. Plan: `docs/plans/2026-12-23-app-224-web-match-load.md`.
- **APP-214** [THREAD] [Sonnet]: choosing a unit: no orange cells, arrows beside it and Activate under it. Plan: `docs/plans/2026-12-23-app-214-216-pick-unit-and-fire.md`.
- **APP-216** [THREAD] [Opus] (uses `EyeCamera.aim`, APP-203, done; best after APP-193, APP-221 and APP-214): a Fire button for the point under the crosshair, with no enemy needed. Plan: `docs/plans/2026-12-23-app-214-216-pick-unit-and-fire.md`.
- **APP-227** [CODE] [Sonnet] (on the PC's emulator; one sitting with APP-218, a commit each): terrain shadows in the 3D view 25% lighter, the sunlit ground unchanged. Plan: `docs/plans/2026-12-23-app-227-lighter-terrain-shadows.md`.
- **APP-218** [CODE] [Opus] (on the PC's emulator; after PR 227, same lines of `TableRenderer.kt`): a black or coloured strip covers the top of the 3D view; bloom makes it. Plan: `docs/plans/2026-12-23-app-218-3d-top-strip.md`.
- **APP-205** [THREAD] [Sonnet]: the 2D map always shows the height of each level, dug trenches too, and the ghost says the height the model would stand at. Plan: `docs/plans/2026-12-22-app-205-level-heights-in-2d.md`.
- **TEST-18** [THREAD] [Sonnet] (P1 can start now; ⛓ P2 waits for SIM-51: same AI code): tests for shared rules no quick test guards: P1 turns and movement, P2 the AI. Plan: `docs/plans/2026-12-23-test-18-uncaught-breaks.md`.
- **APP-201** [THREAD] [Opus] (best after APP-204, APP-205 and APP-199: same drawing code): vehicles, statues, beams, cart and wreck drawn whole and with a front, in 2D and 3D. Plan: `docs/plans/2026-12-22-app-201-pieces-with-a-front.md`.
- **SIM-52** [THREAD] [Opus] (after SIM-53; one thread with SIM-51; before SIM-46, never beside another AI item): the AI works out charges with the game's own odds: Movement bonuses, Shock Charge, Machine Armour. Plan: `docs/plans/2026-12-22-sim-51-52-ai-charge-odds-and-dashes.md`.
- **SIM-51** [THREAD] [Opus] (one thread with SIM-52, after it): the AI takes no Dash that gains nothing. Plan: `docs/plans/2026-12-22-sim-51-52-ai-charge-odds-and-dashes.md`.
- **SIM-46** [THREAD] [Opus]: the AI brings Unholy Hymns within reach of the enemy. Plan: `docs/plans/2026-12-21-sim-44-47-ai-actions.md`.
- **SIM-44** [THREAD] [Opus] (gate cleared: approved 2026-12-21; ⛓ waits for SIM-46: measured on top of it): a small value for guns that are out of range. Plan: `docs/plans/2026-12-21-sim-44-47-ai-actions.md`.
- **SIM-48** [THREAD] [Opus] (after SIM-44; not beside another AI item): why the right side wins more on Cinder Shelf. Plan: `docs/plans/2026-12-22-sim-48-50-ai-and-sight.md`.
- **APP-146** [THREAD] [Opus] (Paused at P1's gate by Christian, until all gameplay is ready to test; done: P0, and P1's 25 Janissary rows, on branch `claude/project-thread-g0k3fv`; left: his go, P2-P7): figures drawn by code in parts, posed on skeletons, converted to 160 px pixel art. Plan: `docs/plans/2026-12-21-app-146-generated-sprites-160.md`.
- **BUILD-31** [THREAD] [Opus] (after BUILD-32, a quick finding): Kotlin 2.2.20 to 2.4.21, with Gradle, the Android plugin and Compose unchanged. Plan: `docs/plans/2026-12-23-build-31-33-kotlin-upgrade.md`.
- **APP-175** [CODE] [Opus] (Paused at step 2; ⛓ waits for BUILD-31: Compose 1.13.0 needs its Kotlin; gate at step 3; best after PR 222): Compose 1.13.0 ends the web console's "Node not found" error (APP-225 too). Plan: `docs/plans/2026-12-22-app-175-181-build-25-small.md`, "Amendment (2026-12-23".
- **BUILD-33** [CODE] [Sonnet] (⛓ waits for BUILD-31: same compiler settings): the web build uses the Wasm exceptions Firefox does not call deprecated. Plan: `docs/plans/2026-12-23-build-31-33-kotlin-upgrade.md`.
- **APP-103** [CODE] [Sonnet] (after the figures it matches): original faction emblems on the badges. Plan: `docs/plans/2026-12-18-app-103-faction-emblems.md`.

## Team decisions, optional and gated items (code threads skip these until Christian or the planner clears them)
- **BUILD-1** [TEAM] [Opus] (campaign; a decision for Christian): campaign-only rules gathered under one CAMPAIGN group, and whether to plan a campaign mode. Plan: `docs/plans/2026-12-13-build-1-campaign-costs.md`.
- **BUILD-3b** [THREAD] [Sonnet] (when a public build is wanted): signed release with Christian's keystore. Plan: `docs/plans/2026-12-13-build-release-and-test-deps.md`.
- **APP-55b** [CODE] [Sonnet] (gate: only if Christian approves downloading the PDFs, which may not be committed): Library phase 4, download on demand. Plan: `docs/plans/2026-12-13-pdf-library.md`.
- **APP-120** [THREAD] [Opus] (⛓ waits for BUILD-23: the site exists; gate after the P1 spike): the 3D table in the browser. Plan: `docs/plans/2026-12-21-app-120-3d-table-on-the-web.md`.
- **BUILDER-24** [CODE] [Sonnet] (for later, Christian 2026-12-21; P2 also needs his real export with a Grand Cannon): the export says what it leaves out, then carries the gun batteries. Plan: `docs/plans/2026-12-21-builder-24-export-gun-batteries.md`.
