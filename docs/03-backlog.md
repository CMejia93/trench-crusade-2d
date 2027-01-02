# Backlog: planned work only (tag each item with its section)

This file is the work queue and nothing else: every rule about it (who adds, orders and edits items, lane and model tags, locks and waits, findings that pause an item, the Execution log, closing an item to 08) is in `docs/01-conventions.md`; the planner's rules are in 00, code threads' in 05.

**How to read it.** Executed top to bottom: a thread takes the first item that names a plan, is not done, not `[TEAM]`, not Paused or marked "⚠ see <ID>", not named by a `[BLOCKER]` or `Affects:` finding in 06, and whose ⛓ and 🔒 waits and gate are cleared (01, "Backlogs and the work queue" and "⛓ Locks and 🔒 waits"). Each entry, about 300 characters at most (Christian, 2026-12-19): `**ID** [model] (waits, locks, gates, progress): what it is in one line. Plan: <path>`. Dates, history and reasons live in the plan, not here.

Sections (the ID prefixes): RULES (rules and faction data), SIM (simulator and AI), BUILDER, APP (lobby, UI/UX, animations), MOVE (tabletop movement), SCENARIOS (scenarios and maps), BUILD (APK build and release), TEST (failing or missing tests), DOCS. The history of fixed bugs up to 2026-12-10 is in `docs/fixed-bugs.md`; read it only when a task needs it.

## Started (Christian, 2026-12-16 re-rank): in progress, or waiting on a gate or phone check; a waiting item is skipped (01)
- **BUILDER-19** [Opus] (gate: R6, Christian reviews the 21 weak templates in `docs/template-review-v1.1.md`; done R0-R5, 6528df0): template review. Plan: `docs/plans/2026-12-14-builder-19-template-review.md`.
- **APP-36** [Sonnet] (🔒 S5 waits for phone check APP-38; ⛓ waits for APP-146: APP-38 is re-run on its 160 px figures and the tuning starts from them; done S0-S4, S6; left: S5 phone check and tuning, 07 "APP-38"): unit sprites. Plan: `docs/plans/2026-12-13-app-36-unit-sprites.md`.

## Ranked plans (re-ranked 2026-12-18 at Christian's one-time request: by how critical, then the largest plan first; Team account re-ranked 2026-12-16; each new plan placed by how critical it is; UI items first, Christian 2026-12-24)
- **RULES-42** [Opus] (after RULES-41; reading settled, Christian 2027-01-01): Overindulgence lets you spend no Blood Markers or all of them, a Bloodbath Roll included; today all are always spent. Plan: `docs/plans/2027-01-01-builder-35-rules-41-42-gluttony-audit.md`.
- **APP-270** [Opus] (after RULES-42): Hegemon's Will through the regular target row, as Slavemaster; you pick whose Infection Marker comes off. Plan: `docs/plans/2027-01-01-app-270-hegemons-will-regular-actions.md`.
- **APP-277** [Sonnet]: on the web, Back closes the open dialog instead of acting on the screen behind it. Plan: `docs/plans/2027-01-01-app-277-web-dialogs-take-back.md`.
- **APP-290** [Sonnet] (after RULES-42): a spell or ACTION whose Success Roll fails shows the caster's gesture only. Plan: `docs/plans/2027-01-01-app-290-failed-casts-show-it.md`.
- **RULES-39** [Opus] (after RULES-42): a Charge at a visible enemy within 12" can be declared when the way is longer, at 0%. Plan: `docs/plans/2027-01-01-rules-39-charges-that-fall-short.md`.
- **SCENARIOS-40** [Opus] (not while an AI item measures on the same PC): a trench to raid on each side of the Canal Docks, IX's table, which draws 44% of its games. Plan: `docs/plans/2027-01-01-scenarios-40-canal-docks-raids.md`.
- **SIM-67** [Opus] (after RULES-42; one thread with the next two, one at a time): in VIII the AI plans its way out of an Ichor Pit before it goes in. Plan: `docs/plans/2027-01-01-ai-items-sim-67-scenarios-39-sim-72.md`.
- **SCENARIOS-39** [Opus] (after SIM-67): in X, why the AI attacker wins only 16.5%, and at most two changes. Plan: `docs/plans/2027-01-01-ai-items-sim-67-scenarios-39-sim-72.md`.
- **SIM-72** [Opus] (after SCENARIOS-39): Tank Graveyard, whether its sides are uneven or the AI places its shooters badly. Plan: `docs/plans/2027-01-01-ai-items-sim-67-scenarios-39-sim-72.md`.
- **TEST-29** [Sonnet] (after RULES-42): the layout tests APP-293 and APP-294 left unwritten. Plan: `docs/plans/2027-01-01-test-29-layout-tests-app-293-294.md`.
- **APP-146** [Opus] (Paused by Christian; gate: his yes on New Antioch's eight soldiers and the Court's 38 weapons; done: P0, New Antioch's and the Court's weapons drawn; on branches kept on msi, not on GitHub, so it runs there: plan, "Handoff"): figures drawn by code in parts, posed on skeletons, converted to 160 px pixel art. Plan: `docs/plans/2026-12-21-app-146-generated-sprites-160.md`.
- **BUILD-41** [Opus] (on hold until Christian says so, 2026-12-27; P1 was built and undone, nothing of it is on main; gate before P2: his Google Play account is open, P0): the app installs and updates with no security notices, through Google Play's internal test; from January 2027 unregistered APKs stop updating. Plan: `docs/plans/2026-12-27-build-41-install-without-warnings.md`.
- **APP-103** [Sonnet] (after the figures it matches): original faction emblems on the badges. Plan: `docs/plans/2026-12-18-app-103-faction-emblems.md`.

## Team decisions, optional and gated items (code threads skip these until Christian or the planner clears them)
- **APP-262** [Opus] (gate: Christian chooses what shows meanwhile, the 2D map or a plain cover): on Android no black table while the 3D view makes its first picture. Plan: `docs/plans/2027-01-01-app-262-no-black-table-at-the-start.md`.
- **BUILD-3b** [Sonnet] (when a public build is wanted): signed release with Christian's keystore. Plan: `docs/plans/2026-12-13-build-release-and-test-deps.md`.
- **APP-55b** [Sonnet] (gate: only if Christian approves downloading the PDFs, which may not be committed): Library phase 4, download on demand. Waits for Christian: the official PDF links, terms checked; the download itself is built (plan, Execution log of 2026-12-28). Plan: `docs/plans/2026-12-13-pdf-library.md`.
- **BUILDER-24** [Sonnet] (for later, Christian 2026-12-21; P2 and P3 also need his real export, with a Grand Cannon and a weapon carried twice): the export says what it leaves out, then carries the gun batteries and second copies (P3, BUILDER-32). Done: P1 (2026-12-25). Plan: `docs/plans/2026-12-21-builder-24-export-gun-batteries.md`.
