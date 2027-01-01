# Progress dashboard (tools/dashboard)

## progress.html: the local page
Open `tools/dashboard/progress.html` in Chrome or Edge, press **Connect folder**, choose the repo folder (or its `docs/`), then **Refresh** for the latest status. One file, no server, no build; it only reads, and sends nothing anywhere. The browser remembers the folder.
- **Backlog by priority:** 03 in file order, with what each item waits for, worked out from its line, 06 and 08. Opening a line shows its notes, its sessions and the full text of its plan.
- **Plan times:** start and end (Lima), time to resolve and active work in HH:MM. Solved items use their 08 line, then the plan's Execution log; open items use the log. A session with a Start and no End (also in a `.worktrees/` copy, up to 24 hours old) shows as running now.
- **History:** every finished item of 08 by day, newest first: goal, what was done, pull request and commit links, times, sessions and the plan with its Outcome.
- **Findings** (06) and **Phone tests** (07, part B).

If the format of 03, 06, 07, 08 or the Execution log changes, adjust the parser at the top of its script. The rest of this file is about the older dashboard, the private artifact.

The live dashboard is a private artifact in the project; ask for its link there.

## Files
- `build_data.py`: reads the repo's `docs/` (02, 03, 06, 07, 08) and `.git/logs/HEAD`, and writes `items.json` and `audits.json`. Usage: `python3 -I build_data.py <repo docs folder> [output folder]`. Output defaults to `/tmp/dashboard-out`.
- `index.html`: the page source, kept as a reference copy. The live page is in the artifact's store (`files/index.html`); edit the live page through the artifact's tools and keep this copy in step.
- `.gitignore`: keeps the generated JSON out of the repo.

## What it shows
- Tiles and a sentence: counts of Solved (08), In progress and Planned (03), Findings (06) and Phone tests (07).
- A stacked bar chart of every item by ID prefix and state.
- A filterable table: ID, state, lane, Start and End (Lima date and time), Duration, what it is, what is left, and its plan file. Solved items use the times written in 08-solved when there are any; otherwise the commits their line lists; other items use the commits that name their ID.
- The rules audit table from 02-audit-status.
- A Reload button that re-reads the newest uploaded snapshot.

## Refresh (after every task, or when Christian says "refresh the dashboard")
Run by a cloud session in this project with the claude-artifacts tools. The source is the repo, read from a PC's clone that is up to date with GitHub's `main`; never use `/mnt/project-files` for this.

1. Request read-only access to the repo folder of a PC that is on (msi: `C:\Users\Crist\OneDrive\Documentos\trench-crusade-sim`; LAPTOP-KFQD84KV: `C:\dev\trench-crusade-sim`). Stage with `device_stage_files`: `docs/02-audit-status.md`, `docs/03-backlog.md`, `docs/06-findings.md`, `docs/07-phone-tests.md`, `docs/08-solved.md`, `.git/logs/HEAD` and `tools/dashboard/build_data.py`. They land under `/mnt/user-data/uploads/trench-crusade-sim/`. If the PC is unreachable, say so and stop.
2. Run `python3 -I /mnt/user-data/uploads/trench-crusade-sim/tools/dashboard/build_data.py /mnt/user-data/uploads/trench-crusade-sim/docs /tmp/dashboard-out`. It prints the build time and counts.
3. `upload_asset` with the dashboard artifact's slug and the files `/tmp/dashboard-out/items.json` and `/tmp/dashboard-out/audits.json`. Note the two new `/_blob/<id>` urls.
4. `db_get` `datasets/items` and `datasets/audits` for their versions, then one `db_write` with two `update` ops (with `ifVersion`):
   - `datasets/items`: `{"source": {"url": "<new items url>"}, "updated": {"at": "<now, ISO with Z>", "by": "Claude (build_data.py)"}}`
   - `datasets/audits`: the same with the audits url.
5. Optional: `delete_asset` the two previous blobs.

If the format of 03/06/07/08 changes, adjust the parser in `build_data.py`. It expects `- **ID** [TAG] (...): text` lines in 03/06/08 and `### ID: title` headings in 07.
