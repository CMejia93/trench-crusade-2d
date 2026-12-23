# APP-172: in a match of two languages, each player reads their own (plan)

Written against 40e3855 (main, 2026-12-21, planning conversation). No code changed.

**Lane, model, size:** [THREAD] [Opus], 5-7 h. **⛓ waits for APP-108:** it matters only in an online match, and changes the protocol that APP-108 proves on phones.

## Today
Texts made once for both players stay in the host's language: the log and history lines (`GameState.note`), the calculation behind a roll (`RollEvent`), `ChoiceCard` and `CellCard` (`GameState.kt` ~346), and an animation's caption. Views, action lists, previews and the ending already come in each player's language.

## Steps
1. `Said(key, args)`, serializable, in `engine/.../i18n`: an argument is a number, a text, a name with its `NameKind`, or another `Said`. `Said.text(lang)` words it through `Tr` and `Names`.
2. The four records hold `Said` next to their text. Convert call by call, `Tr.t(...)` to `Said(...)`: list the callers with a script first, and count them; above about 150, convert the log and history lines last and stop there if the session is long. A line with no `Said` keeps its text, so nothing breaks half-way.
3. `HostSeat` sends `Said`; `RemoteSession` words it in the player's language. `PROTOCOL` goes up by one.
4. Tests: a Spanish and an English seat in one in-memory match get no line in the other's language (`EngineEsSmokeTest`'s scan, on the remote seat's log). A one-language match's log is unchanged, word for word.

Commit: `APP: APP-172 each player reads the match in their own language`. Tests: `python tools/quicktest.py --run`, `:engine:wasmJsNodeTest`, app compile. **Phone test:** none.

## Amendment (2026-12-23, Christian: hosted play first)
Now directly after APP-109 in 03. Best after PR 222 (APP-211), SIM-51, SIM-52 and APP-192: they change the same protocol or movement code.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
