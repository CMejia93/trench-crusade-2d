# Backlog: planned work only (tag each item with its section)

This file is the work queue and nothing else: every rule about it (who adds, orders and edits items, lane and model tags, locks and waits, findings that pause an item, the Execution log, closing an item to 08) is in `docs/01-conventions.md`; the planner's rules are in 00, code threads' in 05.

**How to read it.** Executed top to bottom: a thread takes the first item that names a plan, is not done, not `[TEAM]`, not Paused or marked "⚠ see <ID>", not named by a `[BLOCKER]` or `Affects:` finding in 06, and whose ⛓ and 🔒 waits and gate are cleared (01, "Backlogs and the work queue" and "⛓ Locks and 🔒 waits"). Each entry, about 300 characters at most (Christian, 2026-12-19): `**ID** [model] (waits, locks, gates, progress): what it is in one line. Plan: <path>`. Dates, history and reasons live in the plan, not here.

Sections (the ID prefixes): RULES (rules and faction data), SIM (simulator and AI), BUILDER, APP (lobby, UI/UX, animations), MOVE (tabletop movement), SCENARIOS (scenarios and maps), BUILD (APK build and release), TEST (failing or missing tests), DOCS. The history of fixed bugs up to 2026-12-10 is in `docs/fixed-bugs.md`; read it only when a task needs it.

## Started (Christian, 2026-12-16 re-rank): in progress, or waiting on a gate or phone check; a waiting item is skipped (01)
- **BUILDER-19** [Opus] (gate: R6, Christian reviews the 21 weak templates in `docs/template-review-v1.1.md`; done R0-R5, 6528df0): template review. Plan: `docs/plans/2026-12-14-builder-19-template-review.md`.
- **APP-36** [Sonnet] (🔒 S5 waits for phone check APP-38; ⛓ waits for APP-146: APP-38 is re-run on its 160 px figures and the tuning starts from them; done S0-S4, S6; left: S5 phone check and tuning, 07 "APP-38"): unit sprites. Plan: `docs/plans/2026-12-13-app-36-unit-sprites.md`.

## Ranked plans (re-ranked 2026-12-18 at Christian's one-time request: by how critical, then the largest plan first; Team account re-ranked 2026-12-16; each new plan placed by how critical it is; UI items first, Christian 2026-12-24)
- **APP-146** [Opus] (Paused by Christian; gate: his yes on New Antioch's eight soldiers and the Court's 38 weapons; done: P0, New Antioch's and the Court's weapons drawn; on branches kept on the PC, not on GitHub: plan, "Handoff"): figures drawn by code in parts, posed on skeletons, converted to 160 px pixel art. Plan: `docs/plans/2026-12-21-app-146-generated-sprites-160.md`.
- **BUILD-41** [Opus] (on hold until Christian says so, 2026-12-27; P1 was built and undone, nothing of it is on main; gate before P2: his Google Play account is open, P0): the app installs and updates with no security notices, through Google Play's internal test; from January 2027 unregistered APKs stop updating. Plan: `docs/plans/2026-12-27-build-41-install-without-warnings.md`.
- **APP-282** [Sonnet]: the action bar gets 👁 (look from the active unit) and loses ⓘ, the movement button shows 👣 and ⚡ and lights the one that is on, and a tap on a unit shows its summary unless it acts on it. Plan: `docs/plans/2026-12-30-app-282-284-match-screen.md`.
- **APP-283** [Opus] (⛓ waits for APP-282: same lines; one thread and pull request with APP-284): a top row (score, information, camera) and a bottom row (Turn, notifications, ☰ ↶) in the match, both orientations. Plan: `docs/plans/2026-12-30-app-282-284-match-screen.md`.
- **APP-284** [Opus] (⛓ waits for APP-283: its rows; same thread): menus at the right and information at the left in landscape, bottom and top in portrait. Plan: `docs/plans/2026-12-30-app-282-284-match-screen.md`.
- **APP-285** [Opus] (after APP-284: same files, other lines): in 3D a shot the camera follows flies at half speed until it lands, and a drag or a pinch moves the camera round it. Plan: `docs/plans/2026-12-30-app-285-slow-followed-shot.md`.
- **APP-103** [Sonnet] (after the figures it matches): original faction emblems on the badges. Plan: `docs/plans/2026-12-18-app-103-faction-emblems.md`.

## Team decisions, optional and gated items (code threads skip these until Christian or the planner clears them)
- **BUILD-3b** [Sonnet] (when a public build is wanted): signed release with Christian's keystore. Plan: `docs/plans/2026-12-13-build-release-and-test-deps.md`.
- **APP-55b** [Sonnet] (gate: only if Christian approves downloading the PDFs, which may not be committed): Library phase 4, download on demand. Waits for Christian: the official PDF links, terms checked; the download itself is built (plan, Execution log of 2026-12-28). Plan: `docs/plans/2026-12-13-pdf-library.md`.
- **BUILDER-24** [Sonnet] (for later, Christian 2026-12-21; P2 and P3 also need his real export, with a Grand Cannon and a weapon carried twice): the export says what it leaves out, then carries the gun batteries and second copies (P3, BUILDER-32). Done: P1 (2026-12-25). Plan: `docs/plans/2026-12-21-builder-24-export-gun-batteries.md`.
