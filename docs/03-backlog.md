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
- **APP-206** [THREAD] [Opus] (max priority, Christian 2026-12-23): the phone heats up: the 3D table is drawn only when something changes, at most 60 times a second, with a battery saver. Plan: `docs/plans/2026-12-23-app-206-phone-heat.md`.
- **BUILD-23** [THREAD] [Sonnet] (gate: Christian creates the Cloudflare Pages project, adds the deploy token as a GitHub secret and decides listed or unlisted): web build and CI deploy. Plan: `docs/plans/2026-12-18-app-116-web-port.md`, BUILD-23.
- **BUILD-21** [THREAD] [Sonnet] (gate: Christian creates the Cloudflare account and names the Worker; agents never create accounts or hold keys): the relay room server. Plan: `docs/plans/2026-12-18-app-105-hosted-network-match.md`, BUILD-21.
- **APP-108** [THREAD] [Opus] (⛓ waits for BUILD-21: the app connects to the deployed relay): Android Play online. Plan: `docs/plans/2026-12-18-app-105-hosted-network-match.md`, APP-108, "Amendment (2026-12-18, APP-116)".
- **APP-109** [THREAD] [Opus] (⛓ waits for APP-108: the relay and protocol proven on phones; ⛓ waits for BUILD-23: the site exists): Play online in the web app. Plan: `docs/plans/2026-12-18-app-105-hosted-network-match.md`, APP-109, "Amendment (2026-12-18, APP-116)".
- **SIM-53** [THREAD] [Opus] (before SIM-52, SIM-51, SIM-46, SIM-44 and SIM-48, never beside them: it changes the games they measure): Line of Sight counts empty air beside the figure as the target. Plan: `docs/plans/2026-12-23-sim-53-app-203-204-sight-and-crosshair.md`.
- **APP-203** [CODE] [Sonnet] (best after SIM-53): the crosshair turns red in Line of Sight and becomes a cross out of range; eye and target icons on every view. Plan: `docs/plans/2026-12-23-sim-53-app-203-204-sight-and-crosshair.md`.
- **APP-204** [CODE] [Opus]: the Eye view does not draw the low cover the model looks over. Plan: `docs/plans/2026-12-23-sim-53-app-203-204-sight-and-crosshair.md`.
- **APP-209** [THREAD] [Opus]: the hit is shown before any question about the injury (Blood Magic and the like). Plan: `docs/plans/2026-12-23-app-209-hit-before-injury-questions.md`.
- **MOVE-21** [CODE] [Sonnet] (before SIM-52, SIM-51, SIM-46, SIM-44 and SIM-48, never beside them or SIM-53): the sides of stairs and platforms over 1" need a Climb. Plan: `docs/plans/2026-12-23-move-21-sides-need-a-climb.md`.
- **RULES-21** [CODE] [Sonnet] (one thread with APP-215): in Pride, markers beside a friend with any Goetic Power cannot pay for a spell. Plan: `docs/plans/2026-12-23-rules-21-app-215-sin-marker-payment.md`.
- **APP-215** [CODE] [Sonnet] (one thread with RULES-21, after it): the app says why a spell cannot be cast. Plan: `docs/plans/2026-12-23-rules-21-app-215-sin-marker-payment.md`.
- **APP-210** [CODE] [Sonnet]: Concede, and a pause menu that fits in landscape. Plan: `docs/plans/2026-12-23-app-210-211-pause-concede-save-load.md`.
- **APP-211** [THREAD] [Opus] (⛓ waits for APP-210: same pause screen): save and load a match, in place of Rematch. Plan: `docs/plans/2026-12-23-app-210-211-pause-concede-save-load.md`.
- **APP-214** [THREAD] [Sonnet]: choosing a unit: no orange cells, arrows beside it and Activate under it. Plan: `docs/plans/2026-12-23-app-214-216-pick-unit-and-fire.md`.
- **BUILDER-27** [CODE] [Sonnet]: a new warband starts from its format; Flex trades Glory for ducats. Plan: `docs/plans/2026-12-23-builder-27-format-selector.md`.
- **APP-216** [THREAD] [Opus] (⛓ waits for APP-203: it uses its `EyeCamera.aim`; best after APP-193 and APP-214): a Fire button for the point under the crosshair, with no enemy needed. Plan: `docs/plans/2026-12-23-app-214-216-pick-unit-and-fire.md`.
- **APP-205** [THREAD] [Sonnet]: the 2D map always shows the height of each level, dug trenches too, and the ghost says the height the model would stand at. Plan: `docs/plans/2026-12-22-app-205-level-heights-in-2d.md`.
- **APP-197** [THREAD] [Sonnet] (one thread with APP-196): a tap on any unit opens a small panel with its stats and equipment. Plan: `docs/plans/2026-12-22-app-196-198-status-panels-and-keywords.md`.
- **APP-196** [THREAD] [Sonnet] (one thread with APP-197): the main status panel, compact. Plan: `docs/plans/2026-12-22-app-196-198-status-panels-and-keywords.md`.
- **APP-198** [THREAD] [Opus] (⛓ waits for APP-196: same lines of `UnitSheet`): keywords with colours and drawn icons. Plan: `docs/plans/2026-12-22-app-196-198-status-panels-and-keywords.md`.
- **APP-200** [CODE] [Sonnet]: play on your own maps in Skirmish, share and import them. Plan: `docs/plans/2026-12-22-scenarios-16-app-199-200-map-builder.md`.
- **APP-201** [THREAD] [Opus] (best after APP-204, APP-205 and APP-199: same drawing code): vehicles, statues, beams, cart and wreck drawn whole and with a front, in 2D and 3D. Plan: `docs/plans/2026-12-22-app-201-pieces-with-a-front.md`.
- **BUILD-30** [THREAD] [Opus] (gate after the P1 replay): focused tests first for simulator changes. Plan: `docs/plans/2026-12-22-build-29-30-targeted-tests.md`.
- **SIM-52** [THREAD] [Opus] (after SIM-53; one thread with SIM-51; before SIM-46, never beside another AI item): the AI works out charges with the game's own odds: Movement bonuses, Shock Charge, Machine Armour. Plan: `docs/plans/2026-12-22-sim-51-52-ai-charge-odds-and-dashes.md`.
- **SIM-51** [THREAD] [Opus] (one thread with SIM-52, after it): the AI takes no Dash that gains nothing. Plan: `docs/plans/2026-12-22-sim-51-52-ai-charge-odds-and-dashes.md`.
- **SIM-46** [THREAD] [Opus]: the AI brings Unholy Hymns within reach of the enemy. Plan: `docs/plans/2026-12-21-sim-44-47-ai-actions.md`.
- **SIM-44** [THREAD] [Opus] (gate cleared: approved 2026-12-21; ⛓ waits for SIM-46: measured on top of it): a small value for guns that are out of range. Plan: `docs/plans/2026-12-21-sim-44-47-ai-actions.md`.
- **SIM-48** [THREAD] [Opus] (after SIM-44; not beside another AI item): why the right side wins more on Cinder Shelf. Plan: `docs/plans/2026-12-22-sim-48-50-ai-and-sight.md`.
- **BUILDER-25** [THREAD] [Opus] (one thread with BUILDER-26; best after SIM-47 and SIM-45; Christian reviews the lists with BUILDER-19 R6): template guns go to models that can shoot (38 lists). Plan: `docs/plans/2026-12-21-builder-25-26-guns-in-the-right-hands.md`.
- **BUILDER-26** [THREAD] [Opus] (one thread with BUILDER-25): rifles in the Cavalcade 700 elite list. Plan: `docs/plans/2026-12-21-builder-25-26-guns-in-the-right-hands.md`.
- **APP-146** [THREAD] [Opus] (Paused at P1's gate by Christian, until all gameplay is ready to test; done: P0, and P1's 25 Janissary rows, on branch `claude/project-thread-g0k3fv`; left: his go, P2-P7): figures drawn by code in parts, posed on skeletons, converted to 160 px pixel art. Plan: `docs/plans/2026-12-21-app-146-generated-sprites-160.md`.
- **APP-177** [THREAD] [Opus]: Warband vs warband faster on the web. Plan: `docs/plans/2026-12-21-app-177-178-web-speed-and-fonts.md`.
- **APP-181** [CODE] [Sonnet]: the odds calculator offers the weapons a model can buy. Plan: `docs/plans/2026-12-22-app-175-181-build-25-small.md`.
- **APP-175** [CODE] [Sonnet]: Compose update for the web console's "Node not found" error. Plan: `docs/plans/2026-12-22-app-175-181-build-25-small.md`.
- **APP-172** [THREAD] [Opus] (⛓ waits for APP-108: the protocol proven on phones): in a match of two languages each player reads their own. Plan: `docs/plans/2026-12-21-app-172-each-players-language.md`.
- **APP-103** [CODE] [Sonnet] (after the figures it matches): original faction emblems on the badges. Plan: `docs/plans/2026-12-18-app-103-faction-emblems.md`.

## Team decisions, optional and gated items (code threads skip these until Christian or the planner clears them)
- **BUILD-1** [TEAM] [Opus] (campaign; a decision for Christian): campaign-only rules gathered under one CAMPAIGN group, and whether to plan a campaign mode. Plan: `docs/plans/2026-12-13-build-1-campaign-costs.md`.
- **BUILD-3b** [THREAD] [Sonnet] (when a public build is wanted): signed release with Christian's keystore. Plan: `docs/plans/2026-12-13-build-release-and-test-deps.md`.
- **APP-55b** [CODE] [Sonnet] (gate: only if Christian approves downloading the PDFs, which may not be committed): Library phase 4, download on demand. Plan: `docs/plans/2026-12-13-pdf-library.md`.
- **APP-120** [THREAD] [Opus] (⛓ waits for BUILD-23: the site exists; gate after the P1 spike): the 3D table in the browser. Plan: `docs/plans/2026-12-21-app-120-3d-table-on-the-web.md`.
- **BUILDER-24** [CODE] [Sonnet] (for later, Christian 2026-12-21; P2 also needs his real export with a Grand Cannon): the export says what it leaves out, then carries the gun batteries. Plan: `docs/plans/2026-12-21-builder-24-export-gun-batteries.md`.
- **BUILD-25** [CODE] [Opus] (optional: only if data edits are still common, counted in its first step): fewer test classes for one data edit. Plan: `docs/plans/2026-12-22-app-175-181-build-25-small.md`.
