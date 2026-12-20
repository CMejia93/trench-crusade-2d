# Backlog: planned work only (tag each item with its section)

This file is the work queue and nothing else: every rule about it (who adds, orders and edits items, lane and model tags, locks and waits, findings that pause an item, the Execution log, closing an item to 08) is in `docs/01-conventions.md`; the planner's rules are in 00, code threads' in 05.

**How to read it.** Executed top to bottom: a thread takes the first item that names a plan, is not done, not `[TEAM]`, not Paused or marked "⚠ see <ID>", not named by a `[BLOCKER]` or `Affects:` finding in 06, and whose ⛓ and 🔒 waits and gate are cleared (01, "Backlogs and the work queue" and "⛓ Locks and 🔒 waits"). Each entry, about 300 characters at most (Christian, 2026-12-19): `**ID** [lane] [model] (waits, locks, gates, progress): what it is in one line. Plan: <path>`. Dates, history and reasons live in the plan, not here.

Sections (the ID prefixes): RULES (rules and faction data), SIM (simulator and AI), BUILDER, APP (lobby, UI/UX, animations), MOVE (tabletop movement), SCENARIOS (scenarios and maps), BUILD (APK build and release), TEST (failing or missing tests), DOCS. The history of fixed bugs up to 2026-12-10 is in `docs/fixed-bugs.md`; read it only when a task needs it.

## Started (Christian, 2026-12-16 re-rank): in progress, or waiting on a gate or phone check; a waiting item is skipped (01)
- **BUILDER-19** [THREAD] [Opus] (gate: R6, Christian reviews the 21 weak templates in `docs/template-review-v1.1.md`; done R0-R5, 6528df0): template review. Plan: `docs/plans/2026-12-14-builder-19-template-review.md`.
- **APP-28** [THREAD] [Opus] (🔒 H7 waits for phone check APP-54, reworded by APP-104 and ready for Christian; done H1-H6; left: H7, removing the old layout and the switch): tactical HUD layout. Plan: `docs/plans/2026-12-12-contextual-unit-hud.md`, "Amendment (2026-12-18, APP-104)", "Progress".
- **APP-39** [THREAD] [Opus] (🔒 waits for phone check APP-39: L3-L5 start only after Christian sends the lag numbers; done L1-L2): actions lag behind the tap. Plan: `docs/plans/2026-12-13-action-lag-and-off-turn-actions.md`, Part 1, "Amendment (2026-12-16, APP-73)", "Progress".
- **APP-36** [THREAD] [Sonnet] (🔒 S5 waits for phone check APP-38; ⛓ waits for APP-146: APP-38 is re-run on its 128 px figures and the tuning starts from them; done S0-S4, S6; left: S5 phone check and tuning, 07 "APP-38"): unit sprites. Plan: `docs/plans/2026-12-13-app-36-unit-sprites.md`.

## Ranked plans (re-ranked 2026-12-18 at Christian's one-time request: by how critical, then the largest plan first; Team account re-ranked 2026-12-16; each new plan placed by how critical it is)
- **APP-125** [CODE] [Sonnet]: no sideways chip rows on the other menu screens; Options in two panes in landscape. Plan: `docs/plans/2026-12-18-app-122-menus-without-scrolling.md`.
- **APP-66** [THREAD] [Opus] (🔒 waits for phone check APP-56; phone check APP-67 reserved): "View in book", a book page on every info entry and a Source button. Plan: `docs/plans/2026-12-15-app-65-66-fill-the-library.md`, "Amendment (2026-12-15, APP-66)".
- **APP-107** [THREAD] [Opus]: resync, resume, verifiable dice, timeouts. Plan: `docs/plans/2026-12-18-app-105-hosted-network-match.md`, APP-107.
- **BUILD-22** [THREAD] [Opus] (after APP-116, whose spike shows what breaks): `:engine` as Kotlin Multiplatform (JVM + wasmJs). Plan: `docs/plans/2026-12-18-app-116-web-port.md`, BUILD-22.
- **APP-117** [THREAD] [Opus] (⛓ waits for BUILD-22): the engine in a Web Worker as a local host. Plan: `docs/plans/2026-12-18-app-116-web-port.md`, APP-117. ⚠ see APP-162 (finding) before starting.
- **APP-118** [THREAD] [Opus] (⛓ waits for APP-117: the web screens drive its Worker host; three sessions; run when no APP item is open in a code thread): the app as a Compose Multiplatform module. Plan: `docs/plans/2026-12-18-app-116-web-port.md`, APP-118.
- **APP-119** [THREAD] [Sonnet] (⛓ waits for APP-118: same files): mouse and keyboard and a wide PC layout. Plan: `docs/plans/2026-12-18-app-116-web-port.md`, APP-119.
- **BUILD-23** [THREAD] [Sonnet] (gate: Christian creates the Cloudflare Pages project, adds the deploy token as a GitHub secret and decides listed or unlisted; ⛓ waits for APP-119): web build and CI deploy. Plan: `docs/plans/2026-12-18-app-116-web-port.md`, BUILD-23.
- **BUILD-21** [THREAD] [Sonnet] (gate: Christian creates the Cloudflare account and names the Worker; agents never create accounts or hold keys): the relay room server. Plan: `docs/plans/2026-12-18-app-105-hosted-network-match.md`, BUILD-21.
- **APP-108** [THREAD] [Opus] (⛓ waits for APP-107 and BUILD-21: the app connects to the deployed relay): Android Play online. Plan: `docs/plans/2026-12-18-app-105-hosted-network-match.md`, APP-108, "Amendment (2026-12-18, APP-116)".
- **APP-109** [THREAD] [Opus] (⛓ waits for APP-108: the relay and protocol proven on phones; ⛓ waits for BUILD-23: the site exists): Play online in the web app. Plan: `docs/plans/2026-12-18-app-105-hosted-network-match.md`, APP-109, "Amendment (2026-12-18, APP-116)".
- **RULES-18** [CODE] [Sonnet]: Blood Magic is asked before the Injury Rolls (today cast automatically) and adds its die to every roll of a BLAST (Court p.12). Plan: `docs/plans/2026-12-20-rules-18-blood-magic-offered.md`.
- **APP-163** [CODE] [Sonnet]: a roll's explanation in table order, each roll with its own dice (Injury dice no longer copy the to-hit dice). Plan: `docs/plans/2026-12-20-app-163-roll-explanation-flow.md`.
- **APP-164** [CODE] [Sonnet]: in portrait the roll strip always sits under the top buttons, the screen's width. Plan: `docs/plans/2026-12-20-app-164-portrait-roll-strip.md`.
- **SCENARIOS-5** [THREAD] [Opus] (gate: after P1, Christian approves the zone and table sizes; ⛓ P3 waits for MOVE-6: its standing rule): deployment zones of the book's size per scenario, dug as trenches. Plan: `docs/plans/2026-12-20-scenarios-5-trench-deployment-zones.md`.
- **SCENARIOS-6** [THREAD] [Opus] (gate: after P2, Christian approves the pieces' contact sheet): ruined building walls climbed (p.30); masonry walls, ruined barracks, statues, more sandbags and debris, the objective redoubt. Plan: `docs/plans/2026-12-20-scenarios-6-terrain-pieces.md`.
- **SCENARIOS-7** [THREAD] [Opus] (gate: after P1, Christian approves the designs; ⛓ waits for SCENARIOS-5 and SCENARIOS-6: sizes, zones, pieces): six new tables with platforms and protected objectives; the 19 old tables removed. Plan: `docs/plans/2026-12-20-scenarios-7-new-maps-with-height.md`.
- **APP-167** [CODE] [Sonnet]: a ranged attack's aim line with the distance and the Long Range mark, in 2D, 3D and the Eye view. Plan: `docs/plans/2026-12-20-app-167-aim-line-with-distance.md`.
- **APP-165** [CODE] [Opus]: Eye view zoom, slower turning when zoomed, a tap centres the crosshair, 👁 for ranged spells too. Plan: `docs/plans/2026-12-20-app-165-eye-view-zoom-and-centre.md`.
- **APP-166** [CODE] [Sonnet] (after APP-165: same tap handler): while aiming at a point, a tap on an enemy targets that model. Plan: `docs/plans/2026-12-20-app-166-point-aim-targets-enemies.md`.
- **APP-168** [THREAD] [Opus] (after APP-166 and APP-167: same preview and overlay): a blast drawn as a 3D sphere that terrain cuts, with a mark on each model it would hit. Plan: `docs/plans/2026-12-20-app-168-blast-sphere.md`.
- **APP-169** [CODE] [Sonnet]: aura rings for the selected model's auras and those reaching it; all of them from Options. Plan: `docs/plans/2026-12-20-app-169-aura-rings.md`.
- **APP-170** [THREAD] [Opus] (gate: after P1, Christian approves the Court's Down poses): a drawn Down pose, kneeling or slumped, for every figure. Plan: `docs/plans/2026-12-20-app-170-downed-pose.md`.
- **APP-171** [THREAD] [Opus] (gate: after P1, Christian approves the texture contact sheet; ⛓ waits for SCENARIOS-6: its looks and the same mesh code): pixel-art terrain textures at the figures' pixel size, in 3D and 2D. Plan: `docs/plans/2026-12-20-app-171-terrain-textures.md`.
- **MOVE-17** [THREAD] [Opus] (gate: after P1, Christian approves the design note; ⛓ waits for MOVE-6: its standing rule; ⛓ P7 waits for SCENARIOS-7: its tables): catwalks, bridges and upper floors with room underneath, two levels per cell. Plan: `docs/plans/2026-12-20-move-17-two-level-cells.md`.
- **APP-146** [THREAD] [Opus] (gate: after P1, Christian approves the Court's 96/128 contact sheet and the Lion's and Bull's heights): every sprite sheet redrawn at 128 px. Plan: `docs/plans/2026-12-19-app-146-sprites-at-128.md`.
- **APP-103** [CODE] [Sonnet] (after the figures it matches): original faction emblems on the badges. Plan: `docs/plans/2026-12-18-app-103-faction-emblems.md`.

## Team decisions, optional and gated items (code threads skip these until Christian or the planner clears them)
- **BUILD-1** [TEAM] [Opus] (campaign; a decision for Christian): campaign-only rules gathered under one CAMPAIGN group, and whether to plan a campaign mode. Plan: `docs/plans/2026-12-13-build-1-campaign-costs.md`.
- **BUILD-3b** [THREAD] [Sonnet] (when a public build is wanted): signed release with Christian's keystore. Plan: `docs/plans/2026-12-13-build-release-and-test-deps.md`.
- **APP-55b** [CODE] [Sonnet] (gate: only if Christian approves downloading the PDFs, which may not be committed): Library phase 4, download on demand. Plan: `docs/plans/2026-12-13-pdf-library.md`.
