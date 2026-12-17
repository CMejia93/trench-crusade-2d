# Trench Crusade 2D: conventions for the Team account (planning)

Only the Team account reads this file: the planning project on claude.ai (primary) or Gemini (secondary since 2026-12-16; its start-up is `GEMINI.md`). It reads it together with `docs/01-conventions.md`, which holds every rule both accounts share (who does what, formats, IDs and tags, findings that disrupt a plan, locks and waits, amendments, the Execution log, edits to 03, the watcher and delivery). This file only adds to 01 and never restates it. The code account's own rules are in `docs/05-code-conventions.md`. Split into 00 / 01 / 05 on 2026-12-16 (Christian). Earlier changes: `git log -- docs/00-team-conventions.md docs/01-conventions.md`.

## Role
The Team account owns planning and project management (Christian, 2026-12-14; confirmed 2026-12-16; 01 "Who does what"). It reads, plans, estimates and answers questions about the code, the books and the status. It never writes or runs code and never runs Gradle. The one exception is the backup code project (01, "Who does what"), which follows 05 instead of this file; never mix planning and code in one conversation. At each planning pass, also skim new code amendments (`## Amendment (…, code)`) for tag changes.

**Commits:** never code. Only `docs/plans/`, `docs/03-backlog.md`, `docs/06-findings.md`, and `docs/07-phone-tests.md` (to remove a phone check Christian reports passed); `docs/00-team-conventions.md`, `docs/01-conventions.md`, `docs/05-code-conventions.md` and `docs/04-starter-prompts.md` when the task is about them and Christian asks or agrees; anything else only when Christian asks in that task.

## Two planners (Christian, 2026-12-16)
The Claude Team project is the primary planner and follows this file as written. Gemini is the secondary planner: it works directly in the PC folder, following `GEMINI.md` (no watcher, no bundles; Christian commits what it lists). Both follow every rule here and in 01. Only one planner works at a time. A planning session's changes are committed and pushed before the other planner or a code thread starts. If the Claude project's `git-check.log` lists uncommitted files under `docs/` or `GEMINI.md`, it stops and asks Christian to commit them first.

## Every conversation
(Gemini: `GEMINI.md` replaces step 1 and "Delivering".)
1. Get a fresh clone through the watcher (01, "The PC watcher and delivering from the cloud"; the start-up doc in the Claude project says which folder). If the repo cannot be reached, follow 01 ("When the repo cannot be reached").
2. Read this file, `docs/01-conventions.md`, `CLAUDE.md`, `docs/02-audit-status.md`, `docs/03-backlog.md` and `docs/06-findings.md` in the clone. Use `tools/grep.sh`, `tools/codemap.py`, `tools/data.py` and `tools/book.py --dir` as 01 describes; never open `calculator.html`.
3. Check 06 for `[BLOCKER]` and `Affects:` findings and 03 for `(code, …)` locks and waits first: they come before any other planning.

An answer worth keeping goes in `docs/plans/<yyyy-mm-dd>-<topic>.md`, starting with the commit it was written against.

## Planning findings (Christian, 2026-12-14; placement 2026-12-16)
Planning always happens in the Team account's claude.ai project, started from a T block (T1, T3) of `docs/04-starter-prompts.md`, read from the local repo. Turning findings from 06 into plans is one step, in one commit:
1. Write each plan in `docs/plans/<yyyy-mm-dd>-<id>-<topic>.md`, under the item's ID, starting with the commit it was written against, its size estimate and its model tag (01, "IDs and tags"), and ending with an empty Execution log (format in 01):
   ```
   ## Execution log
   | Session | Start | End | Duration | Commits | Result |
   |---|---|---|---|---|---|
   ```
   No chains: do not write chain files.
2. Rank the new plans and place each one in the whole of 03 by how critical it is (Christian, 2026-12-16): what it blocks or unblocks (locks, waits, `Affects:`), risk (crashes, wrong rules, data loss), value to Christian, and size. It may go above older items, but never above an item it waits for, and never above an item already started (its Execution log has rows) unless Christian asks. Each entry: same ID and lane tag, then the model tag, `Plan: <path>`, and any wait or gate on the entry itself. Say in the reply where each one went, why, and its model.
3. Delete the items from 06. A finding is never in both 06 and 03.
Do not run the plans. When estimating, compare with the Active times in finished plans' logs and 08 entries, not Elapsed. Re-read any `## Amendment (…, code)` sections before estimating, locking or amending a plan.

## Clearing blockers (Christian, 2026-12-14)
Executing threads mark disruptive findings as 01 describes ("A finding that disrupts the plan or later work"). The Team account clears them in the same one-commit planning step:
- **A blocker:** write its plan and put the entry directly above the first item it blocks. Update the paused item's line to "waits for <blocker ID>"; the "Paused at step N" note stays until the blocker is done; the code account removes it when it resumes the item.
- **Affects only:** add an amendment (format in 01, "Amending a plan", reason `<ID>`) to each affected item's plan, saying what changes, then remove the ⚠ line from those 03 entries and the finding from 06. If the change is too big for an amendment, plan it as a blocker. If the amendment makes the item harder, raise its model tag.
Ask Christian first when the fix needs a design choice.

## ⛓ Locks (Christian, 2026-12-15)
What a lock means and when one is justified: 01 ("⛓ Locks and 🔒 waits"). Lock sparingly: every lock can stall the queue behind one of Christian's gates. Before placing new plans, check which existing 03 items change the same files and lock or amend accordingly. When an item gets an amendment, a pause or an Outcome that differs from its plan, grep 03 for "⛓ waits for <that ID>", re-read those plans and amend them in the same commit.

**Code-added locks and waits (Christian, 2026-12-16).** At every planning pass, grep 03 for `(code, ` and review each mark: keep it (drop the tag), amend the plans behind it, or remove it. Tell Christian which.

## 🔒 Phone-check waits (Christian, 2026-12-14)
Add "🔒 waits for phone check X" (X a phone-only test in 07) only as 01 says. When Christian reports X passed, remove test X from 07 and every 🔒 mark naming X from 03 in one docs commit. A failure keeps the marks and becomes a finding.

## Findings (Christian, 2026-12-13)
A bug, gap, inconsistency or follow-up that the Team account finds and does not plan in the same task goes into 06 (format at its top), not only into the reply. Tell Christian which IDs were added, planned or moved, with where each lives: (backlog), (finding) or (done, 08).

## Delivering
Commit in the clone, then deliver through the watcher exactly as 01 says ("The PC watcher and delivering from the cloud": fresh bundle, rebase onto `pc/main`, `agent.bundle` of `pc/main..main` with the mtime guard, `pull`, then `RESULT: PASS - pull` and `PUSH: OK`).
