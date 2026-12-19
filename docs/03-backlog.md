# Backlog: planned work only (tag each item with its section)

This file is the work queue and nothing else: every rule about it (who adds, orders and edits items, lane and model tags, locks and waits, findings that pause an item, the Execution log, closing an item to 08) is in `docs/01-conventions.md`; the planner's rules are in 00, code threads' in 05.

**How to read it.** Executed top to bottom: a thread takes the first item that names a plan, is not done, not `[TEAM]`, not Paused or marked "⚠ see <ID>", not named by a `[BLOCKER]` or `Affects:` finding in 06, and whose ⛓ and 🔒 waits and gate are cleared (01, "Backlogs and the work queue" and "⛓ Locks and 🔒 waits"). Each entry, about 300 characters at most (Christian, 2026-12-19): `**ID** [lane] [model] (waits, locks, gates, progress): what it is in one line. Plan: <path>`. Dates, history and reasons live in the plan, not here.

Sections (the ID prefixes): RULES (rules and faction data), SIM (simulator and AI), BUILDER, APP (lobby, UI/UX, animations), MOVE (tabletop movement), SCENARIOS (scenarios and maps), BUILD (APK build and release), TEST (failing or missing tests), DOCS. The history of fixed bugs up to 2026-12-10 is in `docs/fixed-bugs.md`; read it only when a task needs it.

## Started (Christian, 2026-12-16 re-rank): in progress, or waiting on a gate or phone check; a waiting item is skipped (01)
- **BUILDER-19** [THREAD] [Opus] (done R0-R5, 6528df0; left: R6, Christian reviews the 21 weak templates in `docs/template-review-v1.1.md`): template review. Plan: `docs/plans/2026-12-14-builder-19-template-review.md`.
- **APP-30** [THREAD] [Opus] (done A0-A4; left: fps check A5): 3D animations. Plan: `docs/plans/2026-12-12-3d-animations.md` ("Progress").
- **APP-28** [THREAD] [Opus] (🔒 H7 waits for phone check APP-54, reworded by APP-104 and ready for Christian; done H1-H6; left: H7, removing the old layout and the switch): tactical HUD layout. Plan: `docs/plans/2026-12-12-contextual-unit-hud.md`, "Amendment (2026-12-18, APP-104)", "Progress".
- **APP-13** [THREAD] [Opus] (done phases 3-5; left: phase 6, the phone check on a 2 GB Android 9 phone, with the landing point): Eye view, aiming a point-targeted ACTION from the model's eyes. Plan: `docs/plans/2026-12-12-fps-targeting-view.md` ("Progress").
- **APP-39** [THREAD] [Opus] (🔒 waits for phone check APP-39: L3-L5 start only after Christian sends the lag numbers; done L1-L2): actions lag behind the tap. Plan: `docs/plans/2026-12-13-action-lag-and-off-turn-actions.md`, Part 1, "Amendment (2026-12-16, APP-73)", "Progress (APP-39)".
- **APP-36** [THREAD] [Sonnet] (🔒 S5 waits for phone check APP-38; ⛓ waits for APP-146: APP-38 is re-run on its 128 px figures and the tuning starts from them; done S0-S4, S6; left: S5 phone check and tuning, 07 "APP-38"): unit sprites. Plan: `docs/plans/2026-12-13-app-36-unit-sprites.md`.

## Ranked plans (re-ranked 2026-12-18 at Christian's one-time request: by how critical, then the largest plan first; Team account re-ranked 2026-12-16; each new plan placed by how critical it is)
- **TEST-13** [CODE] [Sonnet] (TEST-14 folded in): the paused-game test can pause the game again for good and time out in CI; replace the listener before resuming. Plan: `docs/plans/2026-12-19-test-13-paused-game-test-race.md`.
- **RULES-16** [CODE] [Sonnet]: Incendiary Ammunition's FIRE counts for Undead Fortitude, the elemental guards, Exterminans Omnium and the odds previews (Rulebook p.24). Plan: `docs/plans/2026-12-19-rules-16-incendiary-fire-keyword.md`.
- **MOVE-16** [CODE] [Sonnet]: a side of raised ground up to 3" high is Open, no Climb and no Fall (Rulebook p.30). Plan: `docs/plans/2026-12-19-move-16-raised-ground-sides.md`.
- **SIM-40** [CODE] [Opus]: Defuse Mine is the player's choice and an attempt halts the move (Prussia p.29). Plan: `docs/plans/2026-12-19-sim-40-defuse-mine-choice.md`.
- **SIM-39** [CODE] [Sonnet]: Othismos pushes a Down model only over a ledge where it Falls (Rulebook p.11, Sultanate p.20). Plan: `docs/plans/2026-12-19-sim-39-othismos-down-target.md`.
- **RULES-17** [CODE] [Sonnet]: heights for Wrath of God (37 mm) and Leviathal Chorus (60 mm). Plan: `docs/plans/2026-12-19-rules-17-wrath-of-god-and-leviathal-chorus-heights.md`.
- **APP-155** [CODE] [Sonnet]: extraction faults cut from the English item cards, their Spanish redone, a guard test. Plan: `docs/plans/2026-12-19-app-155-item-card-extraction-faults.md`.
- **APP-154** [CODE] [Sonnet] (⛓ waits for APP-155: same Spanish card entries; gate: after N1, Christian approves the names list): Spanish names for the item card rule headings and terms. Plan: `docs/plans/2026-12-19-app-154-card-rule-names-es.md`.
- **APP-114** [CODE] [Sonnet]: Quick match opens rolled, lineups behind a tap, Keep my warband, Customise. Plan: `docs/plans/2026-12-18-app-110-menus-and-lobby.md`, APP-114 and its amendments.
- **APP-132** [CODE] [Sonnet] (⛓ waits for APP-127: it recolours the filled bases APP-127 adds): side colours from one place, the player's own picked in Options. Plan: `docs/plans/2026-12-18-app-130-dice-colours-and-hud-panels.md`, APP-132.
- **APP-134** [CODE] [Sonnet] (⛓ waits for APP-128: same counter placement and `barLayout`): a scoreboard, one row per side, and "Turn 2 / 5". Plan: `docs/plans/2026-12-18-app-130-dice-colours-and-hud-panels.md`, APP-134.
- **APP-142** [CODE] [Sonnet]: the model sheet without its title row, Actions and Rolls as one list. Plan: `docs/plans/2026-12-18-app-130-dice-colours-and-hud-panels.md`, APP-142.
- **APP-157** [CODE] [Sonnet]: the structured log names the markers each action placed or removed. Plan: `docs/plans/2026-12-19-app-157-markers-in-the-log.md`.
- **APP-125** [CODE] [Sonnet] (⛓ waits for APP-123: its `ChoiceBox`): no sideways chip rows on the other menu screens; Options in two panes in landscape. Plan: `docs/plans/2026-12-18-app-122-menus-without-scrolling.md`.
- **APP-126** [CODE] [Sonnet] (⛓ waits for SCENARIOS-4: its deed rows; ⛓ waits for APP-114: same Quick match briefing): a Glorious Deeds table opened from the briefs, the match and the end-of-game summary. Plan: `docs/plans/2026-12-18-scenarios-4-glorious-deeds-for-every-scenario.md`.
- **APP-130** [CODE] [Sonnet]: shorter dice rolls and holds; one tap lands every die. Plan: `docs/plans/2026-12-18-app-130-dice-colours-and-hud-panels.md`, APP-130.
- **APP-131** [CODE] [Sonnet] (⛓ waits for APP-132: `SideColors`): the roll strip at the top centre in the rolling side's colour; Injury dice red. Plan: `docs/plans/2026-12-18-app-130-dice-colours-and-hud-panels.md`, APP-131.
- **APP-141** [CODE] [Opus] (after APP-131, whose strip band it uses): while an action plays, the acting model and its target fill most of the free screen. Plan: `docs/plans/2026-12-18-app-130-dice-colours-and-hud-panels.md`, APP-141.
- **APP-97** [THREAD] [Opus]: a tap on the middle of the left or right edge turns the map 22.5°; no two-thumb rotation. Plan: `docs/plans/2026-12-17-app-97-camera-behaviour.md`.
- **APP-101** [THREAD] [Opus]: a tap on a model centres the camera on it, unless it is being targeted. Plan: `docs/plans/2026-12-17-app-97-camera-behaviour.md`.
- **APP-98** [THREAD] [Opus]: when the active player changes, zoom on a model that can activate or that a decision affects. Plan: `docs/plans/2026-12-17-app-97-camera-behaviour.md`.
- **APP-99** [THREAD] [Opus]: a shot over 12" zooms on the shooter, then follows the projectile. Plan: `docs/plans/2026-12-17-app-97-camera-behaviour.md`.
- **APP-100** [THREAD] [Opus]: followed and targeted models behind terrain show clearly through a larger see-through cut. Plan: `docs/plans/2026-12-17-app-97-camera-behaviour.md`.
- **APP-102** [THREAD] [Opus]: Eye view offered for every ranged attack. Plan: `docs/plans/2026-12-17-app-97-camera-behaviour.md`.
- **APP-136** [CODE] [Sonnet] (⛓ waits for APP-131: the strip's top-centre spot; ⛓ waits for APP-134: the turn leaves the 🎲 chip first): the roll history pulled down from a handle at the top centre; the 🎲 chip goes. Plan: `docs/plans/2026-12-18-app-130-dice-colours-and-hud-panels.md`, APP-136.
- **APP-95** [CODE] [Opus]: placement phase camera behind your deployment zone, facing the opponent. Plan: `docs/plans/2026-12-17-app-95-deployment-row.md`.
- **SIM-38** [CODE] [Opus] (ahead of APP-78, which draws the forced moves): a forced move may Climb (Rulebook p.19). Plan: `docs/plans/2026-12-19-sim-38-forced-moves-climb.md`.
- **SIM-37** [CODE] [Sonnet]: Scenario I's Suicidal Bravery is scored (Rulebook p.79, p.18). Plan: `docs/plans/2026-12-19-sim-37-suicidal-bravery.md`.
- **SIM-25** [THREAD] [Opus]: the Grand Cannon gun battery in four parts, AI included (Sultanate p.21). Plan: `docs/plans/2026-12-15-sim-25-grand-cannon-gun-battery.md`.
- **APP-66** [THREAD] [Opus] (🔒 waits for phone check APP-56; phone check APP-67 reserved): "View in book", a book page on every info entry and a Source button. Plan: `docs/plans/2026-12-15-app-65-66-fill-the-library.md`, "Amendment (2026-12-15, APP-66)".
- **SIM-24** [THREAD] [Opus] (gate: after step 2, Christian approves the AI change): why small elite lists lose the ducat count at the Turn limit. Plan: `docs/plans/2026-12-15-sim-24-elite-lists-at-the-turn-limit.md`, "Amendment (2026-12-18, SIM-35)".
- **BUILDER-22** [THREAD] [Opus] (⛓ waits for SIM-24): the cause of the faction-wide lows, by replays. Plan: `docs/plans/2026-12-15-builder-22-faction-wide-lows.md`.
- **APP-70** [CODE] [Opus]: Infernal Mine pictures, one explosion at the marker. Plan: `docs/plans/2026-12-16-app-70-infernal-mine-pictures.md`.
- **APP-61** [THREAD] [Opus] (⛓ waits for APP-70: the blast ring must play on its new mine burst and not on a bomb left as a mine): projectile streaks, blast ring and miss dust. Plan: `docs/plans/2026-12-15-app-61-projectile-looks.md`.
- **APP-105** [THREAD] [Opus]: two seats in `InteractiveSession`, the first network item. Plan: `docs/plans/2026-12-18-app-105-hosted-network-match.md`, APP-105.
- **APP-106** [THREAD] [Opus] (⛓ waits for APP-105: built on its seats and per-side views): the wire protocol in `:engine`. Plan: `docs/plans/2026-12-18-app-105-hosted-network-match.md`, APP-106.
- **APP-107** [THREAD] [Opus] (⛓ waits for APP-106: same files): resync, resume, verifiable dice, timeouts. Plan: `docs/plans/2026-12-18-app-105-hosted-network-match.md`, APP-107.
- **APP-116** [THREAD] [Opus]: spike: the engine on Kotlin/Wasm with a Compose for web 2D board, the first web item. Plan: `docs/plans/2026-12-18-app-116-web-port.md`, APP-116.
- **BUILD-22** [THREAD] [Opus] (after APP-116, whose spike shows what breaks): `:engine` as Kotlin Multiplatform (JVM + wasmJs). Plan: `docs/plans/2026-12-18-app-116-web-port.md`, BUILD-22.
- **APP-117** [THREAD] [Opus] (⛓ waits for APP-106: its protocol; ⛓ waits for BUILD-22): the engine in a Web Worker as a local host. Plan: `docs/plans/2026-12-18-app-116-web-port.md`, APP-117.
- **APP-118** [THREAD] [Opus] (⛓ waits for APP-117: the web screens drive its Worker host; three sessions; run when no APP item is open in a code thread): the app as a Compose Multiplatform module. Plan: `docs/plans/2026-12-18-app-116-web-port.md`, APP-118.
- **APP-119** [THREAD] [Sonnet] (⛓ waits for APP-118: same files): mouse and keyboard and a wide PC layout. Plan: `docs/plans/2026-12-18-app-116-web-port.md`, APP-119.
- **BUILD-23** [THREAD] [Sonnet] (gate: Christian creates the Cloudflare Pages project, adds the deploy token as a GitHub secret and decides listed or unlisted; ⛓ waits for APP-119): web build and CI deploy. Plan: `docs/plans/2026-12-18-app-116-web-port.md`, BUILD-23.
- **BUILD-21** [THREAD] [Sonnet] (gate: Christian creates the Cloudflare account and names the Worker; agents never create accounts or hold keys): the relay room server. Plan: `docs/plans/2026-12-18-app-105-hosted-network-match.md`, BUILD-21.
- **APP-108** [THREAD] [Opus] (⛓ waits for APP-107 and BUILD-21: the app connects to the deployed relay): Android Play online. Plan: `docs/plans/2026-12-18-app-105-hosted-network-match.md`, APP-108, "Amendment (2026-12-18, APP-116)".
- **APP-109** [THREAD] [Opus] (⛓ waits for APP-108: the relay and protocol proven on phones; ⛓ waits for BUILD-23: the site exists): Play online in the web app. Plan: `docs/plans/2026-12-18-app-105-hosted-network-match.md`, APP-109, "Amendment (2026-12-18, APP-116)".
- **MOVE-6** [THREAD] [Opus]: a 60mm base may stand where over half of it is on a level (Rulebook p.15). Plan: `docs/plans/2026-12-15-move-6-60mm-standing-height.md`.
- **APP-146** [THREAD] [Opus] (gate: after P1, Christian approves the Court's 96/128 contact sheet and the Lion's and Bull's heights): every sprite sheet redrawn at 128 px. Plan: `docs/plans/2026-12-19-app-146-sprites-at-128.md`.
- **APP-103** [CODE] [Sonnet] (after the figures it matches): original faction emblems on the badges. Plan: `docs/plans/2026-12-18-app-103-faction-emblems.md`.
- **APP-135** [CODE] [Sonnet] (⛓ waits for APP-134: the scoreboard's avatar slot): your avatar on your scoreboard row. Plan: `docs/plans/2026-12-18-app-130-dice-colours-and-hud-panels.md`, APP-135.
- **APP-78** [CODE] [Sonnet] (after SIM-33 and SIM-32, whose moves it draws): a model moved by force is drawn thrown, not walking. Plan: `docs/plans/2026-12-18-sim-33-32-app-78-forced-moves.md`, APP-78.

## Team decisions, optional and gated items (code threads skip these until Christian or the planner clears them)
- **DOCS-8** [TEAM] [Opus] (⛓ waits for BUILD-15 (two green runs)): the trimmed local rule for slow classes and CI checks. Plan: `docs/plans/2026-12-15-test-7-faster-tests.md`, DOCS-8.
- **BUILD-1** [TEAM] [Opus] (campaign; a decision for Christian): campaign-only rules gathered under one CAMPAIGN group, and whether to plan a campaign mode. Plan: `docs/plans/2026-12-13-build-1-campaign-costs.md`.
- **APP-34** [TEAM] [Opus] (optional): the 3D camera turns to the nearest 45° view that sees both models. Plan: `docs/plans/2026-12-12-3d-camera-direction.md`.
- **BUILD-3b** [THREAD] [Sonnet] (when a public build is wanted): signed release with Christian's keystore. Plan: `docs/plans/2026-12-13-build-release-and-test-deps.md`.
- **APP-55b** [CODE] [Sonnet] (gate: only if Christian approves downloading the PDFs, which may not be committed): Library phase 4, download on demand. Plan: `docs/plans/2026-12-13-pdf-library.md`.
