# APP-59: the model sheet's ACTIONS grouped by Activation (plan)

Written against commit 3ba7847 (2026-12-15, Team account). No code changed.

**Lane / model / size:** [CODE] [Sonnet], 20-30 min (one counter and a regroup; APP-53 took 4 min, APP-52 39 min).

## Today (3ba7847)
`HistoryEntry(turn, actor, text)` (`InteractiveSession.kt:207`) is added for every Motion except Activate (~848) and at each Activation end (~896). `HudModelSheet.actionsByTurn` groups a model's entries by Turn, so a model that Activates twice in a Turn (Fireteams, extra Activations) or reacts during another model's Activation gets one mixed block.

## Steps
1. Engine: add `val activation: Int = 0` to `HistoryEntry` (default keeps old callers and `ModelSheetTest` compiling). The session keeps `activationNo`, bumped on every `Motion.Activate` (in the same handler, before the `if (m !is Activate)` line), and stamps it on each entry. A reaction (the `reaction` flag at ~839) gets the current number too, and its text already starts "Reaction:".
2. App: `actionsByActivation(history, id)`: the model's entries grouped by `(turn, activation)`, newest first. Header "Turn 3 · Activation" for its own, "Turn 3 · reaction" when every entry of the group is a reaction. The "now" highlight is the current Activation number while the model is active, not the whole Turn.
3. Keep `actionsByTurn` only if something else uses it (`tools/grep.sh -n actionsByTurn`); otherwise replace it.

## Tests
`ModelSheetTest`: two Activations of one model in a Turn give two groups; a reaction during an enemy's Activation forms its own "reaction" group; old entries with activation 0 still group by Turn. App unit tests and compile on the PC.

Commit: `UI: APP-59 model sheet actions by Activation`.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-16T06:01:43-05:00 | 2026-12-16T06:25:40-05:00 | 24m | 535918c | done (stale check: small drift) |

Started 2026-12-16T06:01:43-05:00 · Resolved 2026-12-16T06:25:40-05:00 · Elapsed 24m · Active 24m

## Outcome (2026-12-16)

**Intent:** the model sheet's ACTIONS show one block per Activation, with reactions apart.

**Applied solution** (535918c, `UI: APP-59 model sheet actions by Activation`):
- `HistoryEntry` has `activation` (counted by the session on every `Motion.Activate`) and `reaction`; `ViewState.activationNo` is the current one.
- `actionsByActivation` replaces `actionsByTurn`; headers "Turn N · Activation" or "Turn N · reaction" (new catalog keys in en.json and es.json), "now" only on the current Activation.
- Difference from the plan: the history keeps the deed without the "Reaction:" text, so a `reaction` flag was added. It is set when the model is neither the active one nor the other half of a paired Activation, so your own models' reactions during an AI Activation count too.
- Tests: three in `ModelSheetTest`, one in `ActivationEndSessionTest`. Quick suite, app tests and slow classes green.

**Left out:** nothing. **Phone test:** none.
