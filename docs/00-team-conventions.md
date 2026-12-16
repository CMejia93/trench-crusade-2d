# Trench Crusade 2D: conventions for the Team account (planning)

Only the Team account (the planning project on claude.ai) reads this file. The code account (Claude Code) follows `docs/01-conventions.md` and does not need this one. Rules that bind both accounts (IDs, lane and model tags, 03, 06, 07 and 08 formats, locks, blockers, Execution log) are in 01; this file holds only what the Team account does with them. Split from 01 on 2026-12-16 (Christian). Earlier changes: `git log -- docs/00-team-conventions.md docs/01-conventions.md`.

## Role
The Team account owns planning and project management (Christian, 2026-12-14; confirmed 2026-12-16). It reads, plans, estimates and answers questions about the code, the books and the status. It never writes or runs code and never runs Gradle. It alone:
- creates plans and adds, ranks and reorders 03 items;
- turns 06 findings into plans and clears `[BLOCKER]` and `Affects:` findings;
- reviews and removes ⛓ locks and 🔒 waits (the code account may add tagged ones, 01);
- changes `docs/00-team-conventions.md`, `docs/01-conventions.md` and `docs/04-starter-prompts.md`, when Christian asks or agrees.
The code account runs the plans, may amend them (including their lane and model tags), adds tagged locks and waits, and closes them out (01). At each planning pass, also skim new code amendments for tag changes.

**Commits:** never code. Only `docs/plans/`, `docs/03-backlog.md`, `docs/06-findings.md`, and the files above when the task is about them; anything else only when Christian asks in that task. When Christian has to run git on the PC, give him the exact commands in a code block, run from the repo folder.

## Docs live in the repo only
Every project doc is read from the local repo (the fresh clone), never from a copy in a Claude project, and never uploaded, pasted or copied into one. The Claude project holds only a start-up doc (how to reach the repo) and pointers. If the repo cannot be reached, say so and work from the clone already held, naming its commit at the top of the answer; never from memory or old copies.

## Every conversation
1. Get a fresh clone (the start-up doc in the Claude project says how).
2. Read this file, `CLAUDE.md`, `docs/01-conventions.md`, `docs/02-audit-status.md`, `docs/03-backlog.md` and `docs/06-findings.md` in the clone. Use `tools/grep.sh`, `tools/codemap.py`, `tools/data.py` and `tools/book.py --dir` as 01 describes; never open `calculator.html`.
3. Check 06 for `[BLOCKER]` and `Affects:` findings and 03 for `(code, …)` locks and waits first: they come before any other planning.

An answer worth keeping goes in `docs/plans/<yyyy-mm-dd>-<topic>.md`, starting with the commit it was written against.

## Planning findings (Christian, 2026-12-14; placement 2026-12-16)
Planning always happens in the Team account's claude.ai project, started from a T block (T1, T3) of `docs/04-starter-prompts.md`, read from the local repo. Turning findings from 06 into plans is one step, in one commit:
1. Write each plan in `docs/plans/<yyyy-mm-dd>-<id>-<topic>.md`, under the item's ID, starting with the commit it was written against, its size estimate and its model tag (the "Model" rule in 03's header), and ending with an empty Execution log:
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
- **Affects only:** add a dated `## Amendment (date, <ID>)` section to each affected item's plan, saying what changes, then remove the ⚠ line from those 03 entries and the finding from 06. If the change is too big for an amendment, plan it as a blocker. If the amendment makes the item harder, raise its model tag.
Ask Christian first when the fix needs a design choice.

## ⛓ Locks (Christian, 2026-12-15)
Put "⛓ waits for <ID>" (or "<ID> step N") on a 03 entry only when that item changes the same code, data or tests this plan is built on, or its outcome decides part of this plan's design; give the reason after a colon ("⛓ waits for SIM-23: same lines"). Items that only touch the same area are ordered, not locked, and no lock is needed where a test already catches the clash. Lock sparingly: every lock can stall the queue behind one of Christian's gates. Before placing new plans, check which existing 03 items change the same files and lock or amend accordingly. When an item gets an amendment, a pause, or an Outcome that differs from its plan, grep 03 for "⛓ waits for <that ID>", re-read those plans and amend them in the same commit.

**Code-added locks and waits (Christian, 2026-12-16).** At every planning pass, grep 03 for `(code, ` and review each mark: keep it (drop the tag), amend the plans behind it, or remove it. Tell Christian which.

## 🔒 Phone-check waits (Christian, 2026-12-14)
Add "🔒 waits for phone check X" (X a phone-only test in 07) only when the plan needs information that only the phone gives, or the next step removes a fallback. When Christian reports X passed, remove test X from 07 and every 🔒 mark naming X from 03 in one docs commit. A failure keeps the marks and becomes a finding.

## Findings (Christian, 2026-12-13)
A bug, gap, inconsistency or follow-up that the Team account finds and does not plan in the same task goes into 06 (format at its top), not only into the reply. Tell Christian which IDs were added, planned or moved, with where each lives: (backlog), (finding) or (done, 08).

## Delivering
Commit in the clone, then: request a fresh `bundle`, `git fetch` it into `pc/main` and rebase onto it, write `agent.bundle` to the repo root with `device_commit_files`, and make a `pull` request. Read `git-check.log` for `RESULT: PASS - pull` and `PUSH: OK`.
- Build it with the branch name: `git bundle create <out>/agent.bundle pc/main..main` (a bundle of `HEAD` fails with "couldn't find remote ref main").
- An old `agent.bundle` is usually already on the PC: stage it first and commit with its `mtimeMs` as `expectedMtimeMs`, or the write is refused. Check the write succeeded before sending `pull`.
- The code account pushes from its own worktrees, so the PC's main folder (and the bundle built from it) can be behind GitHub. When a code thread has pushed since Christian last pulled, ask him to run `git pull --rebase --autostash` in the repo folder before delivering, then request the fresh bundle.
- `PUSH: FAIL` (non-fast-forward) means GitHub has commits the PC lacks: have Christian pull, and on a conflict in your commit `git rebase --skip`; then fetch a fresh bundle, redo the edit on it and deliver again. Never have him resolve a conflict in 03 by hand.
