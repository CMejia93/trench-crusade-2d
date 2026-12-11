# Running the tests

| Command | What it runs | About |
|---|---|---|
| `./gradlew :engine:test` | everything except the tests tagged `slow` (670 tests: every rule, the builder, the play session) | 2.5 minutes on 2 cores |
| `./gradlew :engine:testAll` | all 687 tests, the slow ones included | 13 minutes on 2 cores, less with more cores |
| `./gradlew :engine:test --tests '*EnvyTest'` | one class | seconds |

Use `test` while working, one class while building a feature, and `testAll` before a commit or release.

## What is slow, and why
The 17 tests tagged `@Tag("slow")` play whole simulated games (hundreds of them, over every model, scenario and table) and check invariants. They find crashes and broken invariants in random play rather than a rule going wrong, so they are not needed after every edit. Tag a new test `slow` when it plays more than a handful of whole games.

## Settings worth knowing
- `-PtestForks=N` sets how many test JVMs run side by side (default: half the cores, at most 4; `-PtestForks=1` runs one at a time).
- `TestShared` (in the test sources) holds one `GameData` and one `OddsCache` for all classes in a JVM; the heavy classes use it, which saves about 10%. A test that needs its own data keeps `GameData.loadBundled()`.
