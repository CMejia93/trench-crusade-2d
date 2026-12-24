# APP-230: the calculations and captions of a match in Spanish (plan)

Written against d73d02d77 (main, 2026-12-23, the planner). No code changed or run.

**Lane, model, size:** [THREAD] [Sonnet], 2-3 h. Texts only: no rule, roll or AI choice changes.

**Collisions checked (d73d02d77):** PR 222 (APP-211, APP-223) changes other parts of `InteractiveSession.kt` and adds other keys to the catalogs; `claude/sim-52` and `sim-51` change `GameMovement.kt` from ~78 on. None touches the lines below. APP-209 (waits) works on `GameAttacks.kt` ~653-960 and on `ask`. APP-175: app and build files only.

## What is still English (read in the code)
- **56 modifier labels** written as plain texts: `GameAttacks.kt` ~70-71 and ~134-223 (39), `GameMovement.kt` ~22-31 (10), `GameTurns.kt` ~123-126 (4), `GameRolls.kt` ~123-125 (3). They show in the calculation of a roll, in the previews and in the log's `rollNote` lines.
- **Captions and history,** `InteractiveSession.onMotion` (~1391-1396): "activates", "moves/charges/dashes/retreats/evades 5\"", "shoots/strikes", and the result of an attack, which goes in as its id ("NO EFFECT").
- **`OffTurn.text`** (`Actions.kt` ~34), eight reasons shown in "Reaction: ...".
- **Names as plain texts:** `Motion.Special` with "Black Heart", "Temporal Assassin", "Time Slip"; "Puppet Master" (`GameSpecials.kt` ~778); and `card.attacks.hallucinations`, which joins "Terrifying" to an English word.

## Rules to keep
- The English stays the same, letter by letter: tests and `ExplainRefs` read it.
- `ExplainRefs.find` gives a label the card of its rule by the name in it. So a label that names a rule, item or ability takes that name from `Names.rule(...)` (a placeholder `{rule}`), at the same place in the text, never written into the Spanish template.
- CAPS keywords, ACTION, DICE and BLOOD MARKERS stay as `docs/i18n-glossary-es.md` says.
- Nothing decides by reading a text. `HEGEMONS_WILL` stays a constant: `Sidebar.kt` ~1643 compares it and words it by itself.

## Steps
1. **Failing tests first.**
   - `I18nKeysUsedTest`: no modifier label written as a plain text (`add("[A-Z]...` with ` to `) in the four `Game*.kt` files above; the message lists file and line.
   - `TwoLanguagesTest`: `said` also holds the calculations (`mixed[1].rolls.flatMap(::texts)`), and the comment about APP-230 goes. `SpanishText.englishWords` gets the words of the captions: activates, moves, charges, dashes, retreats, evades, shoots, strikes, target, within, friendly, enemy. If one of them is right in a Spanish text (a kept term), leave that word out and say so in the log.
2. **Labels:** keys `mod.<short name>` in `en.json` and `es.json`, `Tr.t` in the code; a label that is only a rule's name is `Names.rule(...)` with no key. Counts and radii are placeholders. Reuse `resolver.target_in_cover`. Work file by file, one commit for the four.
3. **Captions:** a key for each deed, with the inches as `{n}`; the verbs of an attack are `log.attacks.verb_shoots` and `verb_strikes`, already there; its result goes through `RollText.word`. The mine's text stays.
4. **`OffTurn`** holds a key, and `text` is a getter that asks `Tr.t`: it must be read when the text is made, not when the class loads.
5. **Names:** `Names.rule` for the three `Motion.Special` and Puppet Master (the default of `Prompt.PuppetMove.what` too); `Names.rule("Terrifying Hallucinations")` in place of the joined key, which is deleted from both catalogs.
6. **A test of the links:** in `BookRefTest`, for every new `mod.` key that has a `{rule}`, `ExplainRefs` made in Spanish finds the same id in the Spanish label as the English one finds in English.
7. **Speed:** the AI makes these labels while it weighs attacks. Time the same 40 seeded AI games before and after, in the same session. If it is more than 3% slower, the label is made only when it is shown (a function in place of the text) for the labels of `GameAttacks.kt`. Look also that no cache of odds is kept by the label.

## Tests and docs
`python tools/quicktest.py --run`, the slow classes `TwoLanguagesTest` and `EngineEsSmokeTest` (its same-games test proves that nothing decides by a text), `:engine:wasmJsNodeTest`, app compile. Any label still English that turns up outside this list: fix it here if it is one line, a finding if not. New Spanish wording that the glossary does not cover: list it in the report for Christian, and go on. **Phone test:** none.

Commits: `APP: APP-230 the calculations of a roll in Spanish`, `APP: APP-230 captions, history and reactions in Spanish`.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
