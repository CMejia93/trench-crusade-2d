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
- **MOVE-19** [THREAD] [Opus] (one thread with MOVE-18): a jump costs the distance it covers, so no point past the Move is offered. Plan: `docs/plans/2026-12-21-move-18-19-jump-and-step-costs.md`.
- **MOVE-18** [THREAD] [Opus] (one thread with MOVE-19): the drag ruler, the preview and the walk agree on a climb across a corner. Plan: `docs/plans/2026-12-21-move-18-19-jump-and-step-costs.md`.
- **SIM-42** [THREAD] [Opus] (one thread with SIM-43): a charge sets off the mines on its way. Plan: `docs/plans/2026-12-21-sim-42-43-mines-on-a-charge.md`.
- **SIM-43** [THREAD] [Opus] (one thread with SIM-42): the automatic choice never defuses its own side's mine. Plan: `docs/plans/2026-12-21-sim-42-43-mines-on-a-charge.md`.
- **APP-66** [THREAD] [Opus] (phone check APP-67 reserved): "View in book", a book page on every info entry and a Source button. Plan: `docs/plans/2026-12-15-app-65-66-fill-the-library.md`, "Amendment (2026-12-15, APP-66)".
- **BUILD-23** [THREAD] [Sonnet] (gate: Christian creates the Cloudflare Pages project, adds the deploy token as a GitHub secret and decides listed or unlisted): web build and CI deploy. Plan: `docs/plans/2026-12-18-app-116-web-port.md`, BUILD-23.
- **BUILD-21** [THREAD] [Sonnet] (gate: Christian creates the Cloudflare account and names the Worker; agents never create accounts or hold keys): the relay room server. Plan: `docs/plans/2026-12-18-app-105-hosted-network-match.md`, BUILD-21.
- **APP-108** [THREAD] [Opus] (⛓ waits for BUILD-21: the app connects to the deployed relay): Android Play online. Plan: `docs/plans/2026-12-18-app-105-hosted-network-match.md`, APP-108, "Amendment (2026-12-18, APP-116)".
- **APP-109** [THREAD] [Opus] (⛓ waits for APP-108: the relay and protocol proven on phones; ⛓ waits for BUILD-23: the site exists): Play online in the web app. Plan: `docs/plans/2026-12-18-app-105-hosted-network-match.md`, APP-109, "Amendment (2026-12-18, APP-116)".
- **SCENARIOS-7** [THREAD] [Opus] (gate cleared: P1 designs approved 2026-12-21; done P1 to P3; left: P4, the map generator, and P5, the AI and the close): six new tables with platforms and protected objectives. Plan: `docs/plans/2026-12-20-scenarios-7-new-maps-with-height.md`, "Amendment (2026-12-21, SCENARIOS-8)".
- **SIM-47** [THREAD] [Opus] (one AI item per thread, in this order): the AI moves before it dashes. Plan: `docs/plans/2026-12-21-sim-44-47-ai-actions.md`.
- **SIM-45** [THREAD] [Opus]: the AI uses Set Mine, Fortify and the Wind Amulet. Plan: `docs/plans/2026-12-21-sim-44-47-ai-actions.md`.
- **SIM-46** [THREAD] [Opus]: the AI brings Unholy Hymns within reach of the enemy. Plan: `docs/plans/2026-12-21-sim-44-47-ai-actions.md`.
- **BUILDER-25** [THREAD] [Opus] (one thread with BUILDER-26; best after SIM-47 and SIM-45; Christian reviews the lists with BUILDER-19 R6): template guns go to models that can shoot (38 lists). Plan: `docs/plans/2026-12-21-builder-25-26-guns-in-the-right-hands.md`.
- **BUILDER-26** [THREAD] [Opus] (one thread with BUILDER-25): rifles in the Cavalcade 700 elite list. Plan: `docs/plans/2026-12-21-builder-25-26-guns-in-the-right-hands.md`.
- **APP-158** [CODE] [Sonnet]: four item cards follow the book. Plan: `docs/plans/2026-12-21-app-158-card-text-gaps.md`.
- **APP-176** [CODE] [Sonnet]: rings for the six auras that have none. Plan: `docs/plans/2026-12-21-app-176-missing-aura-rings.md`.
- **BUILDER-24** [CODE] [Sonnet] (P2 gate: a real Trench Companion export with a Grand Cannon, from Christian): the export says what it leaves out, then carries the gun batteries. Plan: `docs/plans/2026-12-21-builder-24-export-gun-batteries.md`.
- **APP-173** [CODE] [Sonnet]: Spanish names for the Glorious Deeds. Plan: `docs/plans/2026-12-21-app-173-spanish-deed-names.md`.
- **APP-168** [THREAD] [Opus] (same preview and overlay as APP-166 and APP-167, both done): a blast drawn as a 3D sphere that terrain cuts, with a mark on each model it would hit. Plan: `docs/plans/2026-12-20-app-168-blast-sphere.md`.
- **APP-171** [THREAD] [Opus] (gate: after P1, Christian approves the texture contact sheet; ⛓ waits for SCENARIOS-6: its looks and the same mesh code): pixel-art terrain textures at the figures' pixel size, in 3D and 2D. Done: P1 (branch `claude/project-thread-cwqdca`), waiting at its gate. Left: P2 to P4. Plan: `docs/plans/2026-12-20-app-171-terrain-textures.md`.
- **MOVE-17** [THREAD] [Opus] (gate cleared: design note approved 2026-12-21; ⛓ P7 waits for SCENARIOS-7: its tables; Done: P1 to P6; Left: P7): catwalks, bridges and upper floors with room underneath, two levels per cell. Plan: `docs/plans/2026-12-20-move-17-two-level-cells.md`.
- **APP-146** [THREAD] [Opus] (Paused at P1's gate by Christian, until all gameplay is ready to test; done: P0, and P1's 25 Janissary rows, on branch `claude/project-thread-g0k3fv`; left: his go, P2-P7): figures drawn by code in parts, posed on skeletons, converted to 160 px pixel art. Plan: `docs/plans/2026-12-21-app-146-generated-sprites-160.md`.
- **APP-161** [THREAD] [Opus] (phone check APP-161 reserved): Pass and play, two people on one phone, with no server. Plan: `docs/plans/2026-12-21-app-161-pass-and-play.md`.
- **APP-159** [CODE] [Sonnet] (gate: after step 1, Christian picks the layout from pictures): a portrait scoreboard with the turn in it. Plan: `docs/plans/2026-12-21-app-159-portrait-scoreboard.md`.
- **APP-178** [CODE] [Sonnet]: serif headings and a sharp picture after a zoom, on the web. Plan: `docs/plans/2026-12-21-app-177-178-web-speed-and-fonts.md`.
- **APP-177** [THREAD] [Opus]: Warband vs warband faster on the web. Plan: `docs/plans/2026-12-21-app-177-178-web-speed-and-fonts.md`.
- **BUILD-24** [THREAD] [Opus]: the calculator on the Kotlin engine, `web/engine.js` removed. Plan: `docs/plans/2026-12-21-build-24-calculator-on-one-engine.md`.
- **APP-172** [THREAD] [Opus] (⛓ waits for APP-108: the protocol proven on phones): in a match of two languages each player reads their own. Plan: `docs/plans/2026-12-21-app-172-each-players-language.md`.
- **APP-103** [CODE] [Sonnet] (after the figures it matches): original faction emblems on the badges. Plan: `docs/plans/2026-12-18-app-103-faction-emblems.md`.

## Team decisions, optional and gated items (code threads skip these until Christian or the planner clears them)
- **BUILD-1** [TEAM] [Opus] (campaign; a decision for Christian): campaign-only rules gathered under one CAMPAIGN group, and whether to plan a campaign mode. Plan: `docs/plans/2026-12-13-build-1-campaign-costs.md`.
- **BUILD-3b** [THREAD] [Sonnet] (when a public build is wanted): signed release with Christian's keystore. Plan: `docs/plans/2026-12-13-build-release-and-test-deps.md`.
- **APP-55b** [CODE] [Sonnet] (gate: only if Christian approves downloading the PDFs, which may not be committed): Library phase 4, download on demand. Plan: `docs/plans/2026-12-13-pdf-library.md`.
- **SIM-44** [THREAD] [Opus] (gate: Christian approves trying it again; after SIM-46): a small value for guns that are out of range. Plan: `docs/plans/2026-12-21-sim-44-47-ai-actions.md`.
- **APP-120** [THREAD] [Opus] (⛓ waits for BUILD-23: the site exists; gate after the P1 spike): the 3D table in the browser. Plan: `docs/plans/2026-12-21-app-120-3d-table-on-the-web.md`.
