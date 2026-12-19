# Starter prompts, one per conversation

Paste the matching block as the first message of a new conversation, filling every `<placeholder>`. **T blocks** (planning) start in the Claude Code project (primary planner since 2026-12-18), or in the Team account's planning project (secondary planner) when Christian chooses; set the project's default model to Opus first (`[TEAM]` planning is `[Opus]`, 01 "IDs and tags"). **E blocks** (code) start in the Claude Code project, or in the Team account's backup code project when Christian says the Claude Code project cannot run (01, "Who does what"); set the project's default model to the item's tag the same way. Never mix a T block and an E block in one conversation. One conversation per task; start a fresh one after the first context compaction. This file lives only in the repo: every conversation reads it from the local repo, never from a copy in a Claude project.

Since 2026-12-14 the work is split: **planning conversations plan** (`docs/00-team-conventions.md`), and **code threads execute** `docs/03-backlog.md` top to bottom, only items that name a plan (`docs/05-code-conventions.md`); both follow the shared rules in `docs/01-conventions.md`. In the Claude Code project both run as PC threads by default, with the watcher and bundles only as the cloud fallback; the Team account's projects always use the watcher. Findings go to `docs/06-findings.md`, phone checks to `07-phone-tests.md`, finished items to `08-solved.md`, bug fixes outside a plan to `docs/fixed-bugs.md`. Only planning conversations add items to 03. Every 03 item carries a model tag (`[Opus]`, `[Sonnet]` or `[Haiku]`): set the project's default model to that tag, then start the thread and paste E1 or E2. Only one planning conversation at a time, and it pushes before a code thread starts (00, "Two planners"); code threads may run side by side, each in its own worktree (01, "One planner at a time").

## T1. Plan findings (planning conversation)
Follow `docs/00-team-conventions.md` from the repo. Plan these findings from `docs/06-findings.md`: <IDs, or "all open">. Clear any `[BLOCKER]` or `Affects:` findings and review any `(code, …)` locks and waits first. For the rest, read the code and the books each one touches and write the plan under its ID, with a size estimate, a model tag (01, "IDs and tags") and an empty Execution log. Then place each new plan in 03 by how critical it is (what it blocks or unblocks, risk, value, size; rule in 00; no chains, lane and model tags on each entry) and remove them from 06, all in one commit. Ask me before a plan whose design choice is mine, and put waits and gates on the 03 entries. Deliver, then tell me where each plan went, why, and each item's model.

## T2. Question or estimate (planning conversation)
Follow `docs/00-team-conventions.md` from the repo. Question: <the question>. Answer from the code, the data and the books (page numbers). If the answer is worth keeping, write it to `docs/plans/<date>-<topic>.md`; anything wrong you notice goes to 06.

## T3. Report a bug (planning conversation)
Follow `docs/00-team-conventions.md` from the repo. This is a bug report, to be planned, not fixed here.
Bug title: <one line>
Steps to reproduce: <numbered steps: warbands, scenario, unit, what you did>
Expected: <what should happen>
Actual: <what happens>
Where: <app vs AI, 2D or 3D, scenario, always or sometimes>
Find the likely cause in the code, then plan it as T1 does (plan, 03 entry placed by how critical it is, with a failing-test-first step and a model tag, no 06 line), or add it to 06 if it needs more from me.

## E1. Execute a backlog item (Claude Code project)
Read `docs/01-conventions.md` and `docs/05-code-conventions.md` in full from the repo (`CLAUDE.md` is already loaded when the thread starts in the repo folder; anywhere else read it first); read `02` and `03` only as `CLAUDE.md` says (on demand: the item and its plan, not the whole queue). Run backlog item <ID> from `docs/03-backlog.md`, following its plan in `docs/plans/` (or, with no ID, the first item from the top of 03 that is not done, not `[TEAM]`, and whose waits and gate are cleared, then the batch of small items after it that 05 describes, "Token savers" (2)), as 01 and 05 describe: model tag check, blockers and locks check, stale-plan check, Execution log, amendments, gates, findings, tests, commits, docs close-out and CI check. An item or part marked "🔒 waits for phone check X" does not start until I report X passed: skip it and tell me. If I tell you a phone check passed, first remove that test from 07 and its 🔒 marks from 03 in one docs commit. If I asked for more than one item, start the next one while CI runs, but look at the result before your next push and before you stop: a red run comes first.

## E2. Build and release (Claude Code project)
As E1, for a BUILD item: <ID>. Never create, store or commit a signing keystore or its passwords (Christian holds the keystore; Gradle properties or environment variables he sets). JDK 17 to 24 (Java 25 breaks this project's Gradle). Say which APK was built, its version and where it went, and what you could not check on a phone.
