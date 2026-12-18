# APP-121: the app closes the first time auto deploy is used (plan)

Written against commit ff55066 (2026-12-18, Claude Code project, planning conversation, cloud clone of GitHub `main`). No code changed, nothing was run: the causes below come from reading the code.

**Lane / model / size:** [CODE] [Opus], 2-3 h (one engine stress test, two crash guards, the fix for whatever the test or the crash log names, one smoke-check line). Opus because the cause is not known yet and may be in the engine's deployment rules or in the 3D renderer.

## The report (Christian, 2026-12-18)
"When using auto deploy for the first time the app crashes." No steps, scenario or warbands were given.

**Reading taken by the planner:** "auto deploy" is **⚡ Deploy rest** in the deployment step (`Sidebar.kt:972`, `InteractiveSession.deployRest()`), which every match with manual deployment offers, Quick match included. The Setup switch "Deploy my models myself" turned off (`manualDeploy = false`) runs the same engine code for the human side, so it is covered too. "The first time" is read as both: the first ⚡ Deploy rest of a match (often before any model is placed by hand), and the first one after the app starts. If Christian meant something else, the code thread asks before step 4.

## Reproduction
**On the phone (Christian):** Quick match (or New match with "Deploy my models myself" on), ▶ Start, then at once ⚡ Deploy rest. Note the scenario, both factions, 2D or 3D, and whether a second try in the same app run also closes it. With a USB cable and adb, `adb logcat -b crash -d` right after the crash prints the stack trace that names the cause; paste it to the code thread.

**In code (step 1 below):** the same sequence without a phone: an `InteractiveSession` with `manualDeploy = true`, answering the first `Prompt.Deploy` with `deployRest()`, for every faction template and every Quick-match table, collecting exceptions from the game thread the way `DeployStressTest` does.

## What the code does
1. ⚡ Deploy rest sends `DeployChoice.Auto` (`InteractiveSession.kt:651`). `Deployment.run` (`Deployment.kt:258-335`) sets `autoHuman = true` and from then on places every remaining human model itself, with `aiChoose` (phase 0) or `aiInfiltrate` (Flanking, INFILTRATOR, Automaton Destrier), then sets up an Altar of Torment (`aiAltarAnchor`), Anqa Guard (`deployGuard`) and Explosive Charges with the AI's picks, and goes straight on into the game. Nothing in between asks the player, so the whole side lands on the table in one go, and the screen gets one new snapshot with every model in it.
2. The game runs on its own thread (`InteractiveSession.start()`, `InteractiveSession.kt:598-635`), which catches only `Stop` and `InterruptedException`. **Any other exception thrown during deployment or the game is uncaught, and on Android an uncaught exception on any thread closes the whole app.** The app keeps no crash log (no `setDefaultUncaughtExceptionHandler` anywhere in `app/`), so the phone shows only "the app closed".

## Root cause: hypotheses, most likely first
**H1 (engine, most likely): an exception in the automatic placement of the human side.** The sites that can throw on this path:
- `Deployment.aiChoose` (`Deployment.kt:68-85`): when `allowedCells` is empty it falls back to `zoneCells(...)`, then `run` checks `require(at in allowedCells(g, m))` (`Deployment.kt:309`): the fallback cell always fails that check, so a model with no allowed cell throws `IllegalArgumentException` ("is not a legal cell"). When the zone has no free cell either, `maxByOrNull { }!!` throws a `NullPointerException`. `allowedCells` can come back empty for a large base (`g.fits`, `g.crowded`, and `whollyIn`, Rulebook p.77) on a table with terrain in the zone or once the side's own models fill the good cells, which is what a burst of automatic placements does.
- `aiInfiltrate` for the human's own Flankers, INFILTRATORs and Destriers: `aiObjectiveValue` and the Line of Sight checks run here for the human side, which no prompt path does.
- The warband choices that become automatic after Auto: the Altar of Torment set-up (`aiAltarAnchor(al)!!`, `Deployment.kt:320`), Anqa Guard, Explosive Charges, and skipping `humanRedeploy` (Rapid Redeployment) with `autoHuman`.

Why the tests miss it: `DeployStressTest` (the one test of this path) uses three fixed warbands (Sultanate, Heretic Legions, New Antioch) on the four scenarios' default tables. Quick match now rolls any saved template on any `MapLayout` (`QuickMatch.kt`, `QuickMatchUi.kt:59`, `manualDeploy = true`), so Court of the Seven-Headed Serpent altars, Anqa Guard, Secret Paths, Cartography & Geometry, Flanking, Automaton Destriers, Rapid Redeployment and the generated tables reach this path for the first time. That fits "the first time I used it" well.

**H2 (3D view): every sprite sheet cut in one frame.** With the 3D table on, the first snapshot after Deploy rest adds every remaining model at once, and `TableRenderer` (`TableRenderer.kt:514-575`) cuts and uploads a sprite sheet for each new model/kit (`SheetSprites.cut`, full-width bitmap regions, ARGB_8888) on the UI thread in that frame. Sheets are cached in `cutTex` per renderer, so the first time is the expensive one: this fits "the first time" best. On a 2 GB phone that can run out of memory in a Filament or bitmap allocation outside the `runCatching` (`Texture.Builder`, `TextureHelper.setBitmap`), or freeze long enough for an "app not responding" close. A native crash cannot be caught in Kotlin.

**H3 (less likely): the screen reading the live game while the engine runs on.** After Auto the game thread runs without pause through the placements into the first Activation; screen code that reads `s.state` instead of the snapshot (`GameScreen.kt:241`, `:523-524`, `:681`, `:698`, `deploySnap`) could meet a list being changed. Most of these are guarded (`runCatching`, `s.prompt === dp`), so this is the outsider.

## Steps
0. **Ask for the trace.** At the start, the code thread asks Christian (one line) for the `adb logcat -b crash -d` output if he can get it, and carries on without waiting. A trace that names the site skips the guessing in step 4.
1. **Failing test first** (`engine/src/test/kotlin/tc/engine/play/DeployRestEveryWarbandTest.kt`, TEST-4 pattern: a quick sample plus a `@Tag("slow")` full set): for every faction's templates (the same list Quick match draws from) against another template, on the Quick-match tables (`QuickMatch` rolls with fixed seeds, every scenario and both edges) and on the default tables, both human sides, answer the first `Prompt.Deploy` with `deployRest()` (also after 1 and 3 hand placements, and once with `manualDeploy = false`); collect the game thread's uncaught exceptions with a default handler as `DeployStressTest` does, and fail on any, or on a session that reaches no `PickModel`/`PickAction`/`GameOver` in 20 s. Answer every other prompt with its suggested choice. Run it before any fix and record what fails (warbands, table, seed, the exception) in the Execution log. A test that guards the rule the fix touches cites it (Rulebook p.77, set up wholly within the Deployment Zone; faction book pages for the altar, Anqa Guard, Flanking or INFILTRATOR rules if one of them is the cause). Because it mixes a quick sample and a slow set, it belongs in the slow-classes list of `CLAUDE.md`; a code thread does not edit `CLAUDE.md` (01, "Who does what"), so it names the class in its report and the planner adds it.
2. **A failure in the game no longer closes the app.** In `InteractiveSession.start()` catch any other `Throwable` after `Stop` and `InterruptedException`: keep it (`failure`, with the stack trace as text) and publish a new `Prompt.Failed(message)`. The app shows it like `GameOver`: "The game stopped: <message>", with Copy details, Restart and Back to the menu (`GameScreen`, `Sidebar`, `HudPrompts`; every `when (prompt)` that must be exhaustive gets the new case). Engine test `SessionFailureTest`: a session whose game throws (a test hook or a forced bad answer) ends on `Prompt.Failed` and its thread ends, nothing uncaught. Text in `en.json` and `es.json` (APP-64 keeps both in step).
3. **A crash log on the phone.** In `MainActivity.onCreate`, a default uncaught-exception handler writes `files/last-crash.txt` (time, app version, thread, stack trace) and then calls the old handler (the app still closes, as Android expects). Options > About shows "Last crash" with Copy and Clear when the file exists. This makes H2 and H3, and any later crash, readable without a cable.
4. **Fix the cause** that step 1 or the trace names, as small as it can be:
   - **H1, `aiChoose` and `allowedCells` disagree:** make them agree: `aiChoose` picks only from `allowedCells`, and `allowedCells` itself ends its fallback chain on the zone's free cells where the base fits (the rule's "wholly within" first, then any zone cell the base fits, as `whole.ifEmpty { free }` already does), so the `require` holds; a model with truly no cell left in the zone is placed by the same fallback the manual prompt would show, never thrown. No rule changes: the book places every model, and the engine already keeps one model per cell (SIM-27), stricter than the book.
   - **H1, another site** (altar, Anqa Guard, charges, `aiInfiltrate`): fix that site so the AI's pick for the human side follows the same path as for its own side, with a test for that warband.
   - **H2:** cut sprite sheets off the UI thread (or at most one new sheet per frame, the rest drawn as placeholders until ready), catch `OutOfMemoryError` around the cut and the upload so a model falls back to its placeholder figure, and log the sheet sizes (`step(...)` already does). Check on the phone (07 line below).
   - If step 1 passes and no trace came: deliver steps 2 and 3, mark the item "Done: steps 1-3. Left: step 4", add phone-only test **APP-121** to 07 (reproduce, then send the "Last crash" text from Options > About), and put "🔒 waits for phone check APP-121 (code, <date>)" on the entry (01, "⛓ Locks and 🔒 waits"). The fix then follows the trace.
5. **Smoke check:** 07 step 3 gains "⚡ Deploy rest as the very first tap of a match, with the 3D table on, places every model and the game goes on" (replace words, do not add a line).

## Tests and checks
- New: `DeployRestEveryWarbandTest` (quick sample + slow full set), `SessionFailureTest`; `DeployStressTest`, `DeployFootprintTest`, `QuickMatchTest` and `FullGameStressTest` stay green.
- Engine changes: quick suite plus the slow classes before the commit (CLAUDE.md). App changes (steps 2, 3, H2): `:app:compileDebugKotlin`.
- `HudLayoutTest` (app) if the new prompt touches the HUD sheet.

## Files
`engine/.../play/InteractiveSession.kt` (catch, `Prompt.Failed`), `engine/.../play/Prompt*` (the new prompt), `engine/.../sim/Deployment.kt` (H1), `app/.../GameScreen.kt`, `Sidebar.kt`, `HudPrompts.kt` (the failed card), `MainActivity.kt`, `Options.kt` (crash log), `TableRenderer.kt`, `SheetSprites.kt` (H2 only), `engine/src/main/resources/i18n/en.json`, `es.json`, `docs/07-phone-tests.md`.

## Locks
None. It goes before APP-95 and APP-96 (deployment camera and the deployment row), which change the same deployment screen and will build on the fixed path; no 03 item in flight touches `Deployment.kt`.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
