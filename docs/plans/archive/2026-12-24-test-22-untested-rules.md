# TEST-22, RULES-24: the rules no test checks, and the rules the game does not know (plan)

Written against 03649cf5 (main, 2026-12-24, the planner, a cloud thread without the books). No code changed or run.

**Lane, model, size:** TEST-22 [THREAD] [Sonnet]: P1 about 1 h, P2 about 4 h (a guess: TEST-18 wrote its tests in 25 min active). RULES-24 [CODE] [Opus], on the PC (it reads `rules/`): 2-3 h. Neither waits for the other.
**Collisions checked (03649cf5):** none in 03's open plans. TEST-22 adds tests and a tool; `quicktest.py` is on no open branch. RULES-23 and DOCS-15 (findings) change card texts and the Talisman, not the files here. Uncommitted work on the PC was not visible.

**Decided (Christian, 2026-12-24):** no hand-kept index of every rule. A script lists the rules without a test from what the repo already holds, and the books are compared with the game's rule list once.

## What is known
- The data names 587 different rules (`model-info`, `faction-rules` without `"sim": false`, `rule-info`, `item-info`). In a random 40, 33 had a test of the rule and 7 had none.
- No test checks these, though the engine or the data applies them: Burning Shame, Omnia Devoranda, Potestas Negata, Temporal Assassin, Elemental Change, Beelzebub's Touch, Parasite Host, Healing Waters (Holy Water of Lalibela), Murderer (Lesser Mark of Cain), Artificial Life (Lion of Jabir).
- A test's name proves little: `CourtSinTest`, "the Weregild Threshold falls each Turn", checks Turn 1 only.

## TEST-22 P1: the list
1. `tools/rule_tests.py`, read-only. It gathers the rules from the four files above, one row per name and owner, with the id, and the page from `book-refs.json`. It leaves out what is flagged as not simulated (`"sim": false`, `UNMODELED`, a "(not simulated)" name) and campaign rules.
2. Each rule gets one state, from the test sources:
   - **tested:** its name or id is in the name of a `@Test`, or in the body of one that asserts on it (not only in a warband list or a model key);
   - **mentioned:** the name or id is in the tests, but only in a list, a key or a comment;
   - **none:** nowhere.
   Accents, apostrophes, hyphens and "ACTION" do not count when names are compared.
3. With the nightly map (`load_map` in `quicktest.py`), add **not run** when the engine names the id and a line inside that branch is run by no quick test.
4. `tools/rule-tests.json` holds only what the script cannot see: `id: "Class.test name"` for a rule tested under another name, `id: "reason"` for one that needs no test. The script fails if a test named there is gone.
5. Output: totals, then the **none**, **not run** and **mentioned** rows, grouped by book. `--all` prints every rule with its tests.
6. `quicktest.py`: one more `untested?` note when a change adds a rule id to the data and no test names it. Like the others, it fails nothing.
7. `docs/testing.md`: a short section on the script. Do not commit its output: it is made again on each run.

**Check:** the ten rules under "What is known" are listed as none, mentioned or not run. Plague Almoner, Semi-corporeal, Overcharge, Leeching Presence and Petty Noble are tested. `tools/test_rule_tests.py`: one case for each state, a renamed test in the JSON, accents.

Commit: `TEST: TEST-22 P1 the rules no test names`.

## TEST-22 P2: the missing tests
1. Go through the list book by book. First sort out the rows tested under another name (step 4 above); the rest are the gaps.
2. Order: rules that change a match (rolls, Markers, moves, ACTIONs), then modifiers that are only data, then warband limits.
3. Each test cites its page, sits in the class of its faction or feature, and checks the whole rule: when it applies, and one near case when it does not. No whole games.
4. **Prove each test:** break the rule by hand, see the test fail, undo it (as TEST-18 did). A test that still passes does not count.
5. If a new test fails on today's code, compare with the page. A wrong rule is a finding (RULES or SIM), not fixed here; leave that test out and name it in the finding.
6. Complete the Weregild test: 100, 80, 60 and 40 on Turns 1 to 4, still 40 on Turn 5.
7. One commit per book, `TEST: TEST-22 P2 <book>`, each with `python tools/quicktest.py --run`. It can stop after any book.

**Done when** the script lists no rule as none or not run, and every "mentioned" row was looked at.

## RULES-24: the books against the game's rule list, once
1. On the PC, a throwaway script lists every rule name in the 11 rule books of `rules/` (headings, and bold names in front of a rule) with book and page. It must not depend on the order of the text: 20 pages have rules under the wrong heading (`2026-12-19-book-text-audit.md`).
2. Match the names with the script of TEST-22, or with the four data files if that is not merged yet. Set aside lore, campaign rules, scenarios the game leaves out and what 02 "Known gaps" lists.
3. Read the page of each name left over. It is known under another name, or it is missing from the game: then a finding with book, page and what is missing.
4. **General rules** (Rulebook pp.6-44, and the scenario rules on pp.76-98) are not in the data. List their names and pages in `tools/general-rules.json`, names and pages only, and let `rule_tests.py` read it, so that they get a state too.
5. Never commit or paste book text; `rules/` stays git-ignored.
6. The result goes in `docs/rules-audit-v1.1.md`: a section with the totals per book and the IDs of the findings.

**Tests:** the script's own tests with the new file; no engine change.

**What neither part finds:** rules applied partly wrong, or wrong together with another rule or on some terrain. Of 31 rule fixes since 2026-12-15, about 20 were of that kind.

**Phone test:** none.

## Execution log (TEST-22)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1, Sonnet, cloud | 2026-12-24 8:59 PM Lima | 9:54 PM | 55m | a1f3f7d4..e3ff0932 | P1 and P2 done; one row stays "not run" (RULES-28) |

## Outcome (2026-12-24)
**Intent:** find the rules no test checks and write the missing tests, so a rule that stops working is noticed.
**Applied solution:** `tools/rule_tests.py` with `tools/rule-tests.json` and `tools/test_rule_tests.py`, an `untested?` note in `quicktest.py` for a new rule id, a section in `docs/testing.md`, and the missing tests, book by book. Tests only; no engine change.
**Numbers:** at the start 648 rules, 122 none, 36 not run, 61 mentioned. At the end 647, none 0, mentioned 0. The coverage map built at 65450708 still showed 11 not run; tests added after it run 10 of those (each proved by breaking the code), and the map was not rebuilt. The one left is Piston Legs' Grind to Dust, which crashes the game (RULES-28).
**Found, not fixed:** RULES-26, RULES-27, RULES-28, APP-235 (06).

## Execution log (RULES-24)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1, Opus, cloud (books from the PC) | 2026-12-24 11:44 PM Lima | 11:52 PM | 8m | 9af38e8c | done |

Started 2026-12-24 11:44 PM · Resolved 2026-12-24 11:52 PM · Elapsed 8m · Active 8m

## Outcome (2026-12-24, RULES-24)
**Intent:** find the rules in the books that the game does not know, once, and give the general rules a test state too.
**Applied solution:** a throwaway script listed the names of the 11 books, and the page of each one without a match was read. `tools/general-rules.json` lists 160 general rules by name and page; `tools/rule_tests.py` reads it, and `tools/rule-tests.json` names the test of each (`general/<name>`) or why it has none. Difference from the plan: a general rule counts as tested only when the JSON names its test, because names like Move or Cover are in every test. The totals per book are in `docs/rules-audit-v1.1.md`, last section. No engine change, no book text in the repo.
**Numbers:** the ten compendia hold no rule the game does not know. The Rulebook holds six (RULES-30 to RULES-33, RULES-35, BUILDER-31). The script now lists 808 rules, 13 with no test.
**Left out (06):** RULES-30 to RULES-35, BUILDER-31, TEST-23. RULES-27 has an amendment: no book prints Hateful.
**Phone test:** none.
