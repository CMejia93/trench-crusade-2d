# BUILD-19: pick the quick tests for a data JSON change by the entries it changes (plan)

Written against commit 48b0027 (2026-12-18, Claude Code project, planning conversation). No code changed.

**Lane / model / size:** [CODE] [Opus], 45 min to 1h30 (BUILD-18, the coverage map this builds on, took 33 min active against a 2-3.5 h estimate). Opus: it adds a hook to `GameData`, which every test and the app use, and it must cost nothing outside the map run.

## The finding (BUILD-18 C4, 2026-12-17)
With the coverage map, `tools/quicktest.py` still runs the whole quick suite for any change to the data JSON (rule 2: resources have no line coverage), and simulator changes still run 90 to 190 of the 224 quick classes. Measured on the last 25 commits on main code: 162 min of class time against 190 for the rules before the map. The finding gave two ways on: (A) map which tests read which data entries, so a JSON change picks by entry; (B) split the game-playing quick tests so fewer of them play whole turns.

## Decision taken (planner, 2026-12-18; Christian may overrule)
**Do A; drop B.** A is contained (a recorder, the map, the picker) and turns the commits that change one weapon or one rule text from the full suite into a handful of classes; data and text edits are common in the backlog (RULES items, APP-64's card text, APP-66's book references). B would rewrite many tests that guard rules and the AI, for a suite that takes about 4 minutes of wall time on the PC; the map already shows those classes do run the changed simulator lines, so a smaller pick would test less, not the same for less. If Christian wants B later, it becomes its own finding.

## Today (48b0027)
`GameData` (`engine/src/main/kotlin/tc/engine/data/GameData.kt`) holds `models`, `weapons` and `rules` as public maps, read through `model(id)` (composite keys, cached in `variants`), `weapon(id)`, `rule(id)` and by tests iterating the maps (`GameDataTest`, `ModelProfileTest`, `NotSimulatedLabelsTest`, `CardTextEsTest`, `EngineEsSmokeTest`). Other JSON is read by `ItemInfo.kt`, `i18n/Names.kt`, `i18n/Tr.kt`, `roster/Templates.kt`, `roster/WarbandRules.kt`, `sim/MapValidator.kt`. `gradlew :engine:testMap` runs one JVM per class with the JaCoCo agent; `tc.testmap.DumpPerClass` dumps per class and `tc.testmap.MapReport` writes `engine/build/testmap/map.json` (`engine/src/testmap/java/tc/testmap/`).

## Steps
1. **Recorder (main code, off by default).** A small `tc.engine.data.DataReads` object: `enabled` read once from the system property `tc.testmap.data`; `read(file, id)` and `readAll(file)` add to a set when enabled, and do nothing otherwise. In `GameData.fromJson`, when enabled, wrap the three maps in a read-only `Map` that records `get`/`containsKey` by key and any `entries`/`keys`/`values`/`size` iteration as `readAll(file)`. Start recording after loading and validation (`fromJson`'s own checks read every entry). For the other JSON files, record only that the file was loaded (`readAll(file)` at their load points): a change there picks the classes that load it, which is still less than everything. A composite model key records its base id and each added piece.
2. **Map.** `testMap` sets `-Dtc.testmap.data=true`; `DumpPerClass` writes each class's set next to its `.exec`; `MapReport` adds a `data` section to `map.json`: per file, per entry id, the classes that read it, and per file the classes that read all of it.
3. **Picker.** In `quicktest.py` rule 2, a changed data JSON file (`engine/src/main/resources/data/`) with a map that has the `data` section: load the file at the map's commit and in the working tree (or the commit, for `--commit`), compare entry by entry (top-level id, the same parse the repo's JSON round trip uses), and pick the classes that read a changed or removed entry plus the classes that read the whole file. An added entry picks the whole-file readers only. A file the map lacks, or a JSON that does not parse, stays the full suite. Print how many entries changed and the classes picked, as for code.
4. **Measure** with `--commit` on the last 25 commits that touched data JSON (or as many as exist): classes and class time against the full suite; check misses by running the full quick suite on two of them and comparing failures with a deliberately broken entry (change one weapon's Attacks, see that the picked classes fail the same way the full suite does). Put the table in the Outcome.
5. `tools/test_quicktest.py`: tests for the entry diff (changed, removed, added, unparseable) and the pick. `docs/testing.md`: the map section gains the data part.

## Tests
`tools/test_quicktest.py` (python -m unittest). `GameDataTest` gains a test that with the property off the maps are the plain maps (no wrapper, nothing recorded). The quick suite and slow classes before delivering (the recorder is main code). `gradlew :engine:testMap` once to build the new map (about 16 min).

Commits: `BUILD: BUILD-19 data reads recorded in the test map`, `BUILD: BUILD-19 quicktest picks by changed data entries`.

BUILD-12 (named by the finding's Affects) is done (08); this item amends nothing.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-18T01:08:58-05:00 | 2026-12-18T02:06:30-05:00 | 57m | 097e9cd, 6587e57 | done |

Started 2026-12-18T01:08:58-05:00 · Resolved 2026-12-18T02:06:30-05:00 · Elapsed 57m · Active 57m

## Outcome (2026-12-18)
**Intent.** A change to a data JSON file ran the whole quick suite through `quicktest.py`; pick instead the classes that read the entries it changes.

**Applied solution.** `tc.engine.data.DataReads` (097e9cd): off unless the JVM has `-Dtc.testmap.data=true`, which only `testMap` sets; on, `GameData.fromJson` hands out recording views of the models, weapons and rules maps (after its checks), and the info texts (`item-info`, `model-info`, `rule-info`) get the same views; a lookup records its id (a miss too, so an entry added under that id later picks the lookup), any walk records the whole file, a composite model key records only its base id and pieces. `templates.json`, `faction-rules.json` and `model-info.es.json` are recorded as whole files when loaded. `DumpPerClass` writes each class's reads next to its `.exec`; `MapReport` adds `"data": {file: {id: [classes]}}` to `map.json` (1.2 MB). `quicktest.py` rule 2b (6587e57): a changed data file is compared entry by entry against the map's commit and `--base` (or a commit's parent, for `--commit`) and picks the readers of the changed ids, the whole-file readers and the two tests that open the data files themselves (`NotSimulatedLabelsTest`, `CardTextEsTest`, found by `/data/v1.1/` in their source); a file the map has no reads of, an added or deleted file, or invalid JSON stays the full suite. Tests: `GameDataTest` (the plain maps when off; what the recording view records), `tools/test_quicktest.py` `DataRule` (9 tests). `docs/testing.md` has the data part. Quick suite and the slow classes green before the push.

Differences from the plan: an added entry also picks the lookups that missed its id (the plan had whole-file readers only), and the info texts are recorded per entry rather than per file, since they are maps by id too.

**Measured** (`quicktest --commit` on the last 25 commits that changed data JSON, class times from a quick run on the PC, 224 classes, 12.3 min): the data files alone picked 110.5 min of class time against 307.2 for the full suite each time (64% less); commits that changed only info texts picked 5 to 7 classes (0.3 to 0.4 min), a template change 8 or 9 (2.2 min), a weapon or rule change 40 to 53 (4.7 to 5.5 min); a new file (`model-info.es.json`, c67c17f) still ran the full suite. With the Kotlin files of the same commits, 243.7 min against 294.9 before. The floor is the whole-file readers: 63 classes walk `models.json`, 40 `weapons.json`, 35 `rules.json` (the Builder, roster, template and text tests), which BUILD-25 (finding) is about.

**Misses checked** with a broken weapon and rule (Jezzail cost 9 and range 12, Mehterân without DASH BONUS): the full quick suite failed 7 classes, all among the 142 picked (11.5 of 12.3 min, since both entries are read by most Sultanate games). The first try missed `GameDataTest`: its own test of the recording view drained the reads the class had made; that test now skips in the test map, and the rebuilt map picks it.

**Left out.** BUILD-25 (finding): narrower whole-file readers.

**Phone test.** None.
