# APP-157: the structured log names the markers each action gave (plan)

Written against b3a26bb (main, 2026-12-19; the Team planning project, secondary planner). No code changed.

**Lane, model, size:** [CODE] [Sonnet]. One engine field filled the way `rollIds` is, one log line, and a row of small pills in the log panel. About 45 min-1 h. Compare APP-92 (the structured log), whose Outcome left this out.

## The finding
APP-92's log (`play/LogEntry.kt`, `GameLog`) says who did what to whom, the modifiers and the result. It does not say which markers an action placed or removed: Blood Markers on a Minor Hit, Infection Markers, Sin Markers, Blessing Markers. `HistoryEntry` (`InteractiveSession.kt` ~237) does not record them.

## Design
- **Engine, `HistoryEntry`:** a new field `markers: List<MarkerDelta> = emptyList()`, with `data class MarkerDelta(val model: Int, val kind: MarkerKind, val change: Int)` and `enum class MarkerKind { BLOOD, INFECTION, SIN, BLESSING }` in `play/LogEntry.kt`. It holds the changes **since the entry before it**, the same rule `rollIds` follows (`historyRolls()`). So a Minor Hit's Blood Marker lands on the Strike entry when the injury is resolved before the Strike motion is emitted, and on the next entry otherwise. Step 1 checks which.
- **How it is filled:** the session keeps a snapshot `IntArray` of each model's four counts, taken when the last entry was recorded. When an entry is recorded (the two `historyLog.add` sites, ~1177 and ~1233), it compares the models' counts with the snapshot, keeps the non-zero changes, and takes a new snapshot. Read the counts on the thread that records the entry, as `historyRolls()` does. A model removed from the table (Out of Action) has its last counts and adds no change. An Altar's markers (`GameState.Altar` blood and sin) are left out: they are not a model's.
- **`GameLog.action`:** `LogAction` gets `markers: List<String>`: one short text per change, "+2 Blood Markers on Grail Thrall" or "−1 Blessing Marker on Hell Knight" (`log.marker.gain` / `log.marker.lose`, kinds as `log.marker.blood` and so on, English and Spanish, singular and plural as the catalogue does it). The model's name is the shown name (`name(id)`).
- **App, `HudGameLog.kt` `LogActionRow`:** the marker texts as small pills under the modifiers, coloured by kind (Blood and Infection `P.crimson`, Sin `P.amber`, Blessing `P.gold`). `GameLogFilterTest` stays green; add one row case with a marker.

## Steps
1. **Check the order** on a scripted Minor Hit (`ScriptedRng`): is the Blood Marker placed before the `Motion.Strike` is emitted? Write the answer in the Outcome. If not, the change lands on the next entry, and that is acceptable only if the next entry is in the same Activation. Otherwise take the snapshot after the Strike's effects instead (record the delta at the strike's resolution).
2. **Failing tests first** in `LogEntryTest`: a Minor Hit entry carries `MarkerDelta(target, BLOOD, +1)` and its log line names it; a Blessing Marker spent on a roll shows −1 on that entry; an entry with no change has none.
3. The field, the snapshot, `GameLog` and the texts. Then the app's pills.
4. `python tools/quicktest.py --run` (the text tests are picked by the new keys), `gradlew :app:compileDebugKotlin` and `:app:testDebugUnitTest`.

Commit: `APP: APP-157 the log names the markers each action gave`.

## Phone test
None (07's smoke check opens the log).

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
