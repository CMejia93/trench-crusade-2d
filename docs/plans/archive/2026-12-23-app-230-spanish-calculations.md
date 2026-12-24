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
| 1 (cloud) | 2026-12-23T21:57:42-05:00 | 2026-12-23T22:36:00-05:00 | 38m | 84763da4, 334ea489 | done (Opus, tagged Sonnet); amended |

Started 2026-12-23T21:57:42-05:00 · Resolved 2026-12-23T22:36:00-05:00 · Elapsed 38m · Active 38m

**Amended while running (no design choice):**
- Rules printed on an item's card (Pain Amplifier, Fanfare, Terrifying Hallucinations and the like) take their name from `Names.heading`, not `Names.rule`: only the `card` table has their Spanish.
- Labels worded the same as one of the point shot's reuse its key (`preview.a_and_its_friends_outnumber`, `preview.a_touches_the_same_terrain`, `preview.or_more_sin_markers`) instead of a new `mod.` one.
- Also still English and fixed here, one line each: the label of the extra effects of an attack (Infernal Strike, Half-Cocked, Mercurial Blade) and the name in the question of the Sarcophagus Mine and the Bolgias Gut.
- Step 7 timed another way: whole games vary by more than 3% from run to run with the same code (the Java compiler's choices), so the share of the time spent making the labels was sampled as well.

## Outcome (2026-12-23)
**Intent:** a match in Spanish reads in Spanish all through: also the calculation of a roll, the captions, the history and the reason of a reaction.

**Applied solution:** the 56 labels are catalog texts (`mod.`) or a rule's name, the captions are `prompt.deed_` texts, the result of an attack goes through `RollText.word`, and `OffTurn.text` asks the catalog (`offturn.`) each time it is read. `Names` gives every rule, item and model named in them. The English is the same letter by letter (all 56 compared).

**Tests:** `I18nKeysUsedTest` (no label written as a plain text), `BookRefTest` (a label opens the same card in Spanish as in English), `TwoLanguagesTest` (now also the calculations) and more words in `SpanishText`; the first three fail on the old code. The 215 classes `quicktest.py` picked (1,810 tests), the slow tests of `TwoLanguagesTest` and `EngineEsSmokeTest`, and `wasmJsNodeTest` pass.

**Speed:** the same 40 seeded AI games end the same before and after, in English and in Spanish. Making the labels takes 0.09% (English) and 0.03% (Spanish) of the time of an AI game (sampled over 24 of them; one match-up, Court against Trench Pilgrims), so they stay plain texts. The odds cache was already kept per language and by the label; the number of labels has not grown.

**For Christian, wording the glossary does not cover:** "golpe de oportunidad (al ser alejado)", "evasión de SKIRMISHER", "por orden del modelo activo", "estalla una mina o un artefacto", "a 3\" o menos de un portador" (Tawdry Finery). "Snap Shut" and "Echo of his Word" stay in English, as in the texts that already had them.

**Left out:** nothing. **Phone test:** none.
