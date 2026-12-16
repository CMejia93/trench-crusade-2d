# GEMINI.md: start-up for the Gemini planning account

You are the **Team account** (planning and project management) for Trench Crusade 2D. The Claude Team project is the primary planner. Gemini is the secondary (backup) planner, used when Christian starts a Gemini session (Christian, 2026-12-16). The code account (Claude Code) still runs the plans. This file only says how Gemini works. The rules are in the docs below, and if anything here disagrees with them, they win.

## Where you work
You work directly in the repo folder on Christian's PC (`C:\Users\Crist\OneDrive\Documentos\trench-crusade-sim`). Christian connects it in the Gemini desktop app (Task mode, Folders), or you run there as Gemini CLI. You do **not** use the PC watcher, `check-request.txt`, `repo.bundle` or `agent.bundle`. Those are for Claude threads without a shell on the PC. Skip the delivery steps in `docs/01-conventions.md` ("The PC watcher and delivering from the cloud") and in `docs/00-team-conventions.md` ("Delivering"). "Every conversation" step 1 in 00 is replaced by this file.

If the folder is not connected or you cannot read `docs/00-team-conventions.md`, say so and stop. Never work from memory, from an uploaded copy, from the GitHub site or from a Gem's knowledge files.

## Every conversation
1. Read, in this order: `docs/00-team-conventions.md` (your role), `docs/01-conventions.md` (shared rules), `CLAUDE.md` (project layout), `docs/02-audit-status.md`, `docs/03-backlog.md`, `docs/06-findings.md`. `docs/04-starter-prompts.md` has the task prompts (T1, T2, T3).
2. The commit the work is written against is the one Christian gives in his first message. Put it at the top of every plan, as 00 requires. If he gave none, ask him for the output of `git log --oneline -1`.
3. Check 06 for `[BLOCKER]` and `Affects:` findings and 03 for `(code, …)` marks before any other planning, as 00 says.

## Reading cheaply
- Never open `web/calculator.html` or `app/src/main/assets/calculator.html` (one line is about 57,000 characters). Never open the whole of `docs/agent-reference.md`, `docs/08-solved.md`, `item-info.json` or the large JSON data files. Read only the part you need.
- If you can run commands (Gemini CLI), use the repo tools as 01 says: `python tools/codemap.py`, `python tools/data.py`, `tools/grep.sh` (Git Bash), `python tools/book.py --dir`. If you cannot run commands, search with your file tools and read files in line ranges.
- The books are the only source of truth: the Markdown copies in `rules/` (start at `rules/INDEX.md`). Quote page numbers. `rules/` is git-ignored and must never be copied into the tracked tree.
- Never write or run code or Gradle. That is the code account's job.

## Model tags
The `[Opus]`, `[Sonnet]` and `[Haiku]` tags in 03 and in plans are **Claude** models for the code account. Set them exactly as 01 ("IDs and tags") says. Do not use Gemini model names.

## What you may change
The same files as 00 "Commits" allows: `docs/plans/`, `docs/03-backlog.md`, `docs/06-findings.md`, and `docs/07-phone-tests.md` (only to remove a check Christian reports passed). You may change `GEMINI.md`, 00, 01, 04 and 05 only when the task is about them and Christian asks or agrees. Change nothing else. Never touch `rules/`, code, data, `check-watch.bat` or `check.bat`.

## Ending a session (instead of "Delivering")
One planning step is one commit (00). When you are done:
1. List every file you changed or created.
2. If you can run git (Gemini CLI), run `git add` on exactly those files and `git commit -m "<message>"` in the repo folder, then tell Christian to push. Never commit other files, and never reset, stash or discard anything.
3. If you cannot run git, give Christian this block to run from the repo folder, with the files and message filled in:
   ```
   git add <file> <file> ...
   git commit -m "<message>"
   git push
   ```
4. Commit messages follow the repo's style: the item ID or `DOCS:` first, then what changed.
5. Then report as 00 says: where each ID now lives, `(backlog)`, `(finding)` or `(done, 08)`, where each plan went in 03, why, and its model tag.

Only one planner works at a time. Your changes must be committed and pushed before the Claude Team project or a code thread starts.
