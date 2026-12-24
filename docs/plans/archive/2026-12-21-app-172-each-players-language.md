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

## Amendment (2026-12-23, code)
- **No `Said` records (steps 1 to 3).** Converting the callers of `Tr.t` in the game (about 690) one by one was not needed. In a match of two people the game's thread words every text in all languages at once (`Tr.forAll`), and the text holds each wording between private marks where they differ. The session takes out the language of each seat (`Tr.read`, `Told.kt`) before anything leaves it.
- **`PROTOCOL` is not raised:** the joiner still receives plain texts, now in its own language, so an older app can still play with a newer one.
- **Resumed matches:** `MatchRecord` also keeps the other player's language, so a match the host opens again is told to them in it from its first line.
- **What the scan of step 4 covers:** the log, the history, captions and roll titles. Not the lines of a roll's calculation, where many labels have no Spanish even in a match against the AI: APP-230 (finding).

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 (cloud) | 2026-12-23T19:48:00-05:00 | 2026-12-23T20:54:00-05:00 | 66m | c9b93189 | done; amended; stale check: small drift |

Started: 2026-12-23T19:48:00-05:00. Resolved: 2026-12-23T20:54:00-05:00. Elapsed 66m, active 66m.

## Outcome (2026-12-23)
**Intent:** in an online match, a player who reads Spanish and one who reads English each get the whole match in their own language, not in the host's.

**Applied solution:** `Tr.forAll`, `Tr.each` and `Tr.read` (`i18n/Tr.kt`), `play/Told.kt`, and the places in `InteractiveSession` where a view, an animation, a question, a roll or an ending goes to a seat. The log, the history, the rolls with their calculation, the cards to choose from and the captions are now in each player's language. The question that asks something with the title of a roll or a rule in it is read the same way. The cached attack odds are kept per language. A match against the AI words its texts once, as before.

**Tests:** engine quick suite 2,308 tests, none failed; the engine under Node and in a Chrome Worker; the app compile on the PC. New `TwoLanguagesTest`: a whole match read in English and in Spanish is, for each player, the match played in that language alone (log, history, rolls, cards), and no message holds a second language; its slow test plays every template warband (97 pairings; all were compared in full once, before the test was made shorter) and found the one question first missed, Terrifying Hallucinations'. Eight matches of two people at one table and their summaries came out byte for byte as before.

**Differs from the plan:** see the amendment of 2026-12-23.

**Left out:** if a player changes language in the middle of a match, the rolls already sent stay in the old one. Labels with no Spanish at all: APP-230 (finding).

**Phone test:** none.
