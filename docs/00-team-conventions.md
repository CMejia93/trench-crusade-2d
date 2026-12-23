# Trench Crusade 2D: conventions for planning conversations

Only planning conversations read this file: conversations started from a T block of `docs/04-starter-prompts.md`, run by the planner (the Claude Code project, primary since 2026-12-18; the Team account's planning project on claude.ai, secondary since 2026-12-18; see "Two planners"). The file keeps its old name from when only the Team account planned. It is read together with `docs/01-conventions.md`, which holds every rule shared by planning conversations and code threads (who does what, formats, IDs and tags, findings that disrupt a plan, locks and waits, amendments, the Execution log, edits to 03, the watcher and delivery). This file only adds to 01 and never restates it. Code threads' own rules are in `docs/05-code-conventions.md`. Split into 00 / 01 / 05 on 2026-12-16 (Christian). Earlier changes: `git log -- docs/00-team-conventions.md docs/01-conventions.md`.

## Role
The planner owns planning and project management (Christian, 2026-12-14; confirmed 2026-12-16; primary moved to the Claude Code project 2026-12-18; 01 "Who does what"). In a planning conversation it reads, plans, estimates and answers questions about the code, the books and the status. A planning conversation never writes or runs code and never runs Gradle: code runs only in a code thread that follows 05. Never mix planning and code in one conversation. At each planning pass, also skim new code amendments (`## Amendment (…, code)`) for tag changes.

**Commits:** never code. Only `docs/plans/`, `docs/03-backlog.md`, `docs/06-findings.md`, and `docs/07-phone-tests.md` (to remove a phone check Christian reports passed); `docs/00-team-conventions.md`, `docs/01-conventions.md`, `docs/05-code-conventions.md`, `docs/04-starter-prompts.md` and `CLAUDE.md` when the task is about them and Christian asks or agrees; anything else only when Christian asks in that task.

## Two planners (Christian, 2026-12-18)
The planner is a role, not an account: the Claude Code project (main account) holds it, with the Team account's planning project as its auxiliary (Christian, 2026-12-18). The Claude Code project is the primary planner and the code account: it runs planning conversations (T blocks, this file) and code threads (E blocks, 05) with the same workflow as before, never both in one conversation. The Team account's planning project on claude.ai is the secondary planner: when Christian starts a planning conversation there, it does the same tasks under the same rules (this file and 01). No other AI takes part in the project (Gemini retired 2026-12-18). Only one planner works at a time. A planning conversation's changes are committed and pushed before another planning conversation or a code thread starts. If uncommitted files under `docs/` show up at the start (`git status` in a PC thread, `git-check.log` in a cloud thread), stop and ask Christian to commit them first.

## Every conversation
1. Get the repo. **PC thread** (Claude Code on the PC): work in the repo folder and check it as 05 says ("Session setup", PC thread: `git status --short`, `git log --oneline -3`, `git pull --rebase --autostash`). **Cloud thread** (every conversation in the Team planning project; a Claude Code thread with no shell on the PC): get a fresh clone through the watcher (01, "The PC watcher and delivering from the cloud"; the project's start-up steps say which folder). If the repo cannot be reached, follow 01 ("When the repo cannot be reached").
2. Read this file, the core of `docs/01-conventions.md` (down to "## On demand"; its other sections when their trigger comes up: a planning pass usually needs "IDs and tags", "⛓ Locks and 🔒 waits" and "Amending a plan"), `docs/03-backlog.md` and `docs/06-findings.md` from the repo (the PC working tree or the clone); `CLAUDE.md` too, unless the session started in the repo folder (Claude Code loads it by itself). Read `docs/02-audit-status.md` only for the factions the findings touch (`tools/grep.sh -n "<faction>" -- docs/02-audit-status.md`, plus its "Known gaps" lines), whole only for an audit question. Use `tools/grep.sh`, `tools/codemap.py`, `tools/data.py` and `tools/book.py --dir` as 01 describes.
3. Check 06 for `[BLOCKER]` and `Affects:` findings and 03 for `(code, …)` locks and waits first: they come before any other planning.
4. **One task per conversation (Christian, 2026-12-19):** a T1 pass, a T2 question or one conventions change. After delivering, a new request starts a new conversation (every message re-sends the whole conversation); follow-ups that finish the same task (Christian's approvals, numbers he gives, a delivery that failed) stay.
5. **`[QUICK]` findings:** at every planning pass, mark each `[CODE]` finding that meets 01's `[QUICK]` rule ("Backlogs and the work queue") as `[QUICK]` with its model tag, writing its fix into its 06 line if it is not there yet (file and function, change, test), instead of planning it. Say which in the reply.

An answer worth keeping goes in `docs/plans/<yyyy-mm-dd>-<topic>.md`, starting with the commit it was written against.

## Planning findings (Christian, 2026-12-14; placement 2026-12-16)
Planning always happens in a planning conversation (the Claude Code project, or the Team planning project as secondary), started from a T block (T1, T3) of `docs/04-starter-prompts.md`, read from the local repo. Turning findings from 06 into plans is one step, in one commit:
1. Write each plan in `docs/plans/<yyyy-mm-dd>-<id>-<topic>.md`, under the item's ID, starting with the commit it was written against, its size estimate and its model tag (01, "IDs and tags"), and ending with an empty Execution log (format in 01):
   ```
   ## Execution log
   | Session | Start | End | Duration | Commits | Result |
   |---|---|---|---|---|---|
   ```
   No chains: do not write chain files.
2. **Check for collisions (Christian, 2026-12-23).** Compare the files, data and tests each plan changes with: (a) the plans of the other 03 items, those being built now included; (b) every open finding in 06, `[QUICK]` ones too, not only `[BLOCKER]` and `Affects:`; (c) work not yet in `main`: every open PR (`gh pr list`, where the thread can run it) and every branch, pushed or only on the PC, whose code commits name an ID still in 03 or 06 (`git log --no-merges --format=%s origin/main..<branch>` for each of `git branch -a --no-merged origin/main`; a cloud thread fetches `refs/remotes/origin/*` from the bundle too). The other unmerged branches are leftovers of squashed PRs. A branch's files: `git diff --name-only origin/main...<branch>`. Lock, order or amend as "⛓ Locks" says; work on a branch is ordered around, never edited. Then write one line in the plan, under its size and model tag: `**Collisions checked (<commit>):** <ID or branch>: <shared file>, <what was done>` or `none`. Uncommitted work in another thread's worktree cannot be seen: say so if an item being built shares files.
3. Rank the new plans and place each one in the whole of 03 by how critical it is (Christian, 2026-12-16): what it blocks or unblocks (locks, waits, `Affects:`), risk (crashes, wrong rules, data loss), value to Christian, and size. It may go above older items, but never above an item it waits for, and never above an item already started (its Execution log has rows) unless Christian asks. Each entry: same ID and lane tag, then the model tag, any wait, lock, gate or progress note, one line of what it is, and `Plan: <path>`, about 300 characters at most (03's header); why it sits where it does goes in the reply, not in the entry. Say in the reply where each one went, why, and its model, and which small items would run together as a batch (05, "Token savers" (2)).
4. Delete the items from 06. A finding is never in both 06 and 03.
Do not run the plans. When estimating, compare with the Active times in finished plans' logs (in `docs/plans/archive/`) and 08 entries; keep plans lean (steps, files, tests, 01), not Elapsed. Re-read any `## Amendment (…, code)` sections before estimating, locking or amending a plan.

## Clearing blockers (Christian, 2026-12-14)
Code threads mark disruptive findings as 01 describes ("A finding that disrupts the plan or later work"). The planner clears them in the same one-commit planning step:
- **A blocker:** write its plan and put the entry directly above the first item it blocks. Update the paused item's line to "waits for <blocker ID>"; the "Paused at step N" note stays until the blocker is done; the code thread removes it when it resumes the item.
- **Affects only:** add an amendment (format in 01, "Amending a plan", reason `<ID>`) to each affected item's plan, saying what changes, then remove the ⚠ line from those 03 entries and the finding from 06. If the change is too big for an amendment, plan it as a blocker. If the amendment makes the item harder, raise its model tag.
Ask Christian first when the fix needs a design choice.

## ⛓ Locks (Christian, 2026-12-15)
What a lock means and when one is justified: 01 ("⛓ Locks and 🔒 waits"). Lock sparingly: every lock can stall the queue behind one of Christian's gates. Before placing new plans, do the collision check ("Planning findings", step 2) and lock or amend accordingly. When an item gets an amendment, a pause or an Outcome that differs from its plan, grep 03 for "⛓ waits for <that ID>", re-read those plans and amend them in the same commit.

**Code-added locks and waits (Christian, 2026-12-16).** At every planning pass, grep 03 for `(code, ` and review each mark: keep it (drop the tag), amend the plans behind it, or remove it. Tell Christian which.

## 🔒 Phone-check waits (Christian, 2026-12-14)
Add "🔒 waits for phone check X" (X a phone-only test in 07) only as 01 says. When Christian reports X passed, remove test X from 07 and every 🔒 mark naming X from 03 in one docs commit. A failure keeps the marks and becomes a finding.

## Findings (Christian, 2026-12-13)
A bug, gap, inconsistency or follow-up that the planner finds and does not plan in the same task goes into 06 (format at its top), not only into the reply. Tell Christian which IDs were added, planned or moved, with where each lives: (backlog), (finding) or (done, 08).

## Delivering
- **PC thread:** commit in the repo folder (`git add` by path, never `git add .`; one docs-only commit per planning step, message starting with the item's section or `DOCS:`), then `git pull --rebase --autostash` and `git push`, as 05 says ("Committing and pushing"). Docs-only pushes start no CI run. If the push fails, tell Christian to run `git push`.
- **Cloud thread:** commit in the clone, then deliver through the watcher exactly as `docs/agent-reference.md` says ("The PC watcher and delivering from the cloud": fresh bundle, rebase onto `pc/main`, `agent.bundle` of `pc/main..main` with the mtime guard, `pull`, then `RESULT: PASS - pull` and `PUSH: OK`).
