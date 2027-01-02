# Known pitfalls (read when a command, prompt or branch behaves oddly)

Short list, 2026-12-19. Add a line when a thread loses time to something new; keep each to one line.

**Gradle**
- JDK 25 fails immediately: use JDK 17 to 24 (the one `check-watch.bat` uses).
- Never two Gradle builds at once. `python tools/runtests.py` queues by itself, over every worktree (BUILD-44: lock `runtests.lock` in the common git folder), so write no wait loop; before a bare `gradlew` check that none is running.
- Run tests only through `python tools/runtests.py`; the raw Gradle console is long. Log: `build\test-run.log`.
- A test that reads a file outside `engine/src` must declare it as a task input, or CI reuses a cached pass (05, "Build cache inputs").
- **`java.*` in the engine (BUILD-22, 2026-12-20):** `engine/src/main` is also built for the browser, so nothing there may use `java.*` or JVM-only Kotlin (`toSortedSet`, `String.format`, `Thread`): the Wasm compile in CI fails. Use `tc.engine.platform` (`HashMap`, `HashSet`, `formatted`, `synchronized`, ...); import its `HashMap` and `HashSet` wherever the walking order can reach a game, or a seed plays another game in the browser. Check with `python tools/runtests.py :engine:wasmJsNodeTest`.

**Permission prompts**
- Never open a PowerShell or terminal window; run in the shell the thread already has.
- Compound commands that start with `cd`, and commands outside the repo folder, can trigger a prompt: use absolute paths and one command per call. Prefer the Read, Grep and Glob tools to shell `cat` and `grep`.

**PC vs cloud**
- Gradle and Android builds run only on Christian's PCs; the cloud cannot fetch the SDK (`dl.google.com` is blocked). A cloud-only thread asks Christian to run the build.
- `rules/` (the books) is git-ignored: it exists only in the main folder of each PC, where Christian copied it, never in a fresh clone or a worktree.
- `gh` is signed in on each PC; the GitHub connector is blocked for the organization.

**Shared folder and branches**
- Several threads share each PC's folder. Never `git checkout` or `git switch` in the main working tree, and never reset, stash or discard files you did not change: another thread's uncommitted work is in it.
- Work in your own worktree: `git worktree add ../tcsim-<topic> -b claude/<topic> origin/main`. Commit by path, push the branch, open the PR, merge it when allowed, then remove the copy from the main folder: `python tools/clean_worktrees.py --apply --only <folder name>` (BUILD-39). Not `git worktree remove` alone: on Windows it stops at "Filename too long" or leaves `build/wasm/node_modules` behind. Without `--only` it lists every finished copy (`--apply` removes them) and says why the others stay.
- A new worktree has no git-ignored files (`local.properties` for the SDK path, `rules/`); copy what you need from the main folder.
- Editing files with a script: keep each file's line endings (many are CRLF) and check `git diff --stat` shows only the intended lines.

- Never keep a clone in a folder that OneDrive syncs between PCs: it can corrupt `.git`. The PCs share work only through GitHub.

**Emulator (3D table)**
- Since APP-262 a cover ("Setting up the table") lies over the table until its first picture (`first picture after N ms` in the TC3D log). Before it, or in the map builder: the 3D table black with its rings and panels drawn, mostly on the first opening after a boot, is a late first picture, not a bug: wait up to 15 s, longer while a build runs, before a screenshot. `first frame` in the TC3D log means asked for, not shown (APP-245).
- Run it with `-gpu host`: with `-gpu swiftshader_indirect` the 3D view is white, green or black, whatever effects are on (APP-202).
- A straight vertical edge in the middle of the 3D view after a drag is the table's own edge, not a missing half: the camera stops there. Turn the table to check (APP-202).
