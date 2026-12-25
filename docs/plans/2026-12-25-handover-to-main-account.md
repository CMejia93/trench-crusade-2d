# Handover: secondary account (project "TC") to the main account

Written against fa7737d3 (main, 2026-12-25 2:15 PM Lima). Christian, 1:56 PM: "Pause all threads and prepare a handover to main account"; 2:06 PM: "Also add all work that was ongoing". Every thread of the secondary account is paused and it starts nothing until Christian says so. This file is a snapshot: where 03, 06 or 07 disagree with it later, they win.

## In short
- **Backlog:** every item that could run is done and on `main`. 06 has no open finding. CI, the slow tests and the web deploy are green on the last code commit (08b90eca) or the docs commit after it.
- **Ongoing work:** only **APP-146** (figures and weapons) was half built. It is not on GitHub: see its section below and "Handoff" in its plan, `2026-12-21-app-146-generated-sprites-160.md`.
- **Everything else open waits for Christian** (tables below). No code of ours is unmerged besides APP-146.

## First steps on the PC
1. `git pull --rebase --autostash` in the repo folder. The last work was pushed straight to GitHub from the cloud, so the PC's `main` is behind.
2. Files left on the PC, git-ignored, so only in the main folder and in no worktree: `TrenchCrusade-images_to_process\handover-2026-12-25\`
   - `app-146\`: two git bundles, the current pictures, the trial paint.
   - `cloud-tools.tgz`: the test harnesses, probes and measuring scripts that finished items used ("Tools" below).

## Ongoing: APP-146
| Part | State | Waits for |
|---|---|---|
| New Antioch, 30 weapons | side, front, 3/4 and 12 strikes approved (2026-12-24 6:43 PM), in the old flat paint | the eight soldiers' yes, then all 30 redrawn in the grim paint |
| New Antioch, 8 soldiers | redrawn in the grim style, front and side, empty hands | **Christian's yes** |
| Lieutenant in Machine Armour | drawn, front and side | **Christian's yes** |
| Sniper Priest and Trench Cleric in Machine Armour | not drawn | **Christian's choice**: draw both (recommended: ELITE models may take it) or only the Lieutenant |
| The Court, 38 weapons | redrawn against its book, side and front, old paint | **Christian's yes** on the shapes, then the grim paint, then 3/4 |
| The Court's figures | not started | its weapons |
| Sultanate, Janissary | front, side and 19 weapons approved; 25 rows baked with 3/4 weapons but before the new strikes | baking again, then P1's gate; 13 more Sultanate weapons are drafts he has not seen |
| Showing the equipped weapon in the app | drawing side done; the app does not read `held` yet | nothing now: APP-120 is on `main` |

Christian's last word on it (2026-12-25 9:11 AM): go on with the backlog, "but the ones about redrawing factions". So start nothing on it until he answers the points above or says go.

## Waiting for Christian
| Item | What he has to do |
|---|---|
| BUILDER-19 | review the 21 weak lists, and the 36 remade ones (BUILDER-25/26), in `docs/template-review-v1.1.md` |
| APP-28 (H7) | phone check APP-54, step 8 only |
| APP-39 (L3-L5) | phone check APP-39: send the lag numbers, 2D and 3D |
| APP-227 | look at the lighter 3D shadows; if fine, close the item |
| BUILDER-24 | say whether part 1 may start (asked 2026-12-25, not answered); part 2 needs his real export with a Grand Cannon |
| BUILD-1, BUILD-3b, APP-55b | a campaign mode; a public build with his keystore; downloading the PDFs |
| APP-36 (S5), APP-103 | nothing: they wait for APP-146 (APP-36 also for phone check APP-38) |

## On main, not yet checked by Christian
Built, tested and merged; he has not said they look or read right.
- **RULES-34:** its house readings (end of `docs/rules-audit-v1.1.md`: Lordship of This World may move the piece less than 6", never turns it and never lands on objectives or other pieces; a Trench Companion fights on when its owner is out), and six Spanish names marked "not yet approved" in `docs/i18n-names-es.md`. The Companion is drawn as a Grail Hound until APP-146 draws it. Phone test RULES-34.
- **SCENARIOS-19:** Elimination is won by the value taken from the table. Our own reading: a warband that flees or loses every model still loses at once.
- **APP-237:** the camera is free while the route is chosen, locked while a unit is picked and while a Move or Dash plays. Smoke steps 4, 5, 6, 16.
- **APP-236:** the pick panel with ▶ Activate. Smoke steps 4 and 14.
- **APP-218:** no strip in the 3D view. Proven only on a forced strip; never tried in the Eye view or on a phone.
- **APP-120:** 3D on the web. Never tried in a phone's browser, nor with BLAST aim, fire, smoke or the followed shot. Phone test APP-120.
- **Looks:** the main menu (APP-233), squared walls, sandbags and barrels (APP-234), the new builder pieces (SCENARIOS-18), height numbers (APP-231), the whole app after the Compose 1.13 update (APP-175).
- **Online play:** two phones, and a browser against a phone (07: APP-108, APP-109).
- The other phone tests in 07 are open as written there; the last clean smoke pass is 0.2.797.

## What Christian decided here
- **No limit on drawing changes per day** (2026-12-24 11:29 PM): the "not on the same day" notes in older plans no longer hold.
- **UI items first** (2026-12-24 11:42 PM; 03 says so).
- **Thread titles** always start with the item or batch IDs, e.g. "SIM-48: balance Cinder Shelf sides".
- **"Continue the backlog"** means one thread per plan or batch, on its plan's model, never one thread for all.
- **Books:** read the text in `rules/`, not the PDFs. The PDFs are only for pictures (APP-146).
- **Smoke** comes only from New Antioch's Smokescreen, never from a map (SCENARIOS-17, RULES-22).
- **Elimination** has no points besides value taken; 1 ☼ counts as 30 ducats (SCENARIOS-19). XII keeps the book's scoring.
- **Web 3D** uses Filament, as Android does (APP-120).

## GitHub
- PRs 146 and 147 are open but stale: APP-164 and APP-167 are done (08). Close them by hand. Merged branches are still on GitHub; `git cherry` lists many as unmerged only because they were squashed or rebased.
- `main` refuses merge commits: rebase or cherry-pick.
- A cloud thread can now clone, push and open PRs when the repository is attached to it, so it no longer needs the PC's watcher. 01, `known-pitfalls.md` and `agent-reference.md` still say otherwise, and still name the Team account as the secondary. Not changed here: conventions need Christian's yes.
- Pushes close together cancel the earlier CI run. The web page deploys only after a green CI on `main`.

## Lessons the other docs may not have
**Games and AI measuring**
- Seeded games changed at d70f333d (MOVE-22), 11c4e720 (RULES-30 to 35) and 463e9046 (RULES-34, only lists with that kit). "Before" numbers older than those do not count.
- 240 games of one list swing by about 10 wins by chance, 1200 by about 23. For one AI choice, play each template against itself with the choice on for one side only: 2000 games swing by 1.1%.
- JDK 17 (CI) and 21 walk copied HashMaps in a different order: on code before 65b04a2d compare games on 17.
- Changing a table's or a piece's cells shifts seeded tests: BloodFrenzyPromptTest and SkirmisherPromptTest then want new seeds.

**Tests**
- Use `:engine:test`. `:engine:jvmTest` is disabled: it says BUILD SUCCESSFUL and runs nothing.
- Before a PR also run `:engine:compileKotlinWasmJs`: a missing `import tc.engine.platform.Math` passes on the JVM and fails in CI.
- Any change to `Rosters.validate` or `templates.json` needs the slow BuilderOptionsTest; the quick suite skips it.
- App tests that move the clock by hand: `rule.waitForIdle()` before `advanceTimeBy` too, or CI sees the change one step late. A new Robolectric class needs `@Config(sdk = [34])`.
- A new prompt or view field with a text of the game's own must be read in `Told.kt`, or both languages are sent; TwoLanguagesTest (slow) catches it.

**App and web**
- A change to `Gpu3d` needs the Android side, the web side and the tests' `FakeGpu.kt`.
- On the web, never pass pixels one by one between Kotlin and JavaScript (25 ms a MB).
- The Compose plugin and the web libraries must be the same version, or the page does not start. `app/build.gradle.kts` hooks the task `unpackSkikoRuntimeForWasmJs` by name: a Compose update that renames it stops the build there.
- An Android library module of the multiplatform plugin packs no assets unless `androidResources { enable = true }`.
- A hidden browser pane draws no frames: "Loading the match..." then never ends and timings are wrong.
- Both online players need the same `PROTOCOL` version (12 on fa7737d3).

## Tools (`cloud-tools.tgz`)
Unpack it outside the repo. Written for a Linux cloud container (paths like `/home/claude/...`); none may be committed. Worth knowing:
- `tcsim-requests/rules-34/tools/`: runs the test classes in 4 JVMs, slow ones too (use this copy: older ones skipped the slow tests silently).
- `tcsim-requests/move-22/tools/`, `sim-48/tools/`: how far a table leans to one side. `rules-30-35/tools/`: one AI choice on against off. `sim-51-52/tools/`: before and after over ten lists.
- `app-237/tools/`, `app-233/desk/`, `tcsim-requests/app-209/desk-harness/`, `quick-226/desk-harness/`: the app's screens and tests on Compose Desktop, with pictures. `app-120/p2/tools/`: the web page driven in a browser.
- `app-234/tools/`, `scenarios-18/tools/`, `app-201/`: before and after sheets of map pieces. `builder-25/`: measuring templates.
