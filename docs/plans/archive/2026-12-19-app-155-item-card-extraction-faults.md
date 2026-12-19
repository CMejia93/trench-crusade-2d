# APP-155: fix the extraction faults in the English item cards, with a guard test (plan)

Written against b3a26bb (main, 2026-12-19; the Team planning project, secondary planner). No code changed.

**Lane, model, size:** [CODE] [Sonnet]. Data text fixes checked against the books, the Spanish entries redone, and one guard test. About 1 h. Compare APP-64's card translation work (the same files and `CardTextEsTest`).

## The finding, and what a scan at b3a26bb adds
APP-64 found faults left by the PDF extraction in `engine/src/main/resources/data/v1.1/item-info.json`. A scan of every card for the same kinds of spill (`Digital Rulebook`, `| Spell (Cost`, `only, Limit`, `VM ª`, `Goetic Powers List`, the control character U+0002) finds these:

| Item | Fault | Book |
|---|---|---|
| `torture-instrument` | Agonising Injuries ends with spilled text from the Goetic Powers List ("VM ª–Goetic Powers List–= All of the Goetic Powers…") | Court p.9 |
| `bow-of-lethe-poison` | Special Ammunition holds three Hunter of the Left-Hand Path spells that are not its own | Court p.13 |
| `bow-of-lethe-bolt` | the same three spells (not in the finding) | Court p.13 |
| `marid-shovel` | Industrial Tool breaks off at "…a Marid Shovel Digital Rulebook)." The book: "…can use it as if it were a Trench Club." | Sultanate p.9 |
| `golden-khanjar` | the lore starts with "Assassins only, Limit: 2" (the header's tail). `rules` is empty: check the page for rules | Sultanate p.18 |
| `explosive-charges` | the lore starts with "Sappers only, Limit: 1" | Sultanate p.20 |
| `hyssop-weave` | "only, Limit" in its text (not in the finding) | its page |
| `iron-wall-kalkan` | "Digital Rulebook" in its text: check whether it is a true reference or a spill | Sultanate p.20 |
| `bestial-skin-cloak` | "a model that as a Bestial Skin Cloak": "has" is missing | Court |
| `rocket-propelled-grenade`, `standard-armour`, `elixir-of-al-khidr`, `sniper-scope`, `torture-instrument` | a U+0002 control character (a broken hyphen, as in "Seven\u0002Headed") | their pages |

The finding also says "some costs lack their symbol". The scan found no bare cost in the rules' texts: costs are not stored on the cards, and the few in text ("costs 60 ducats") are written out. So step 2 checks it against the books instead of guessing.

## Steps
1. **Failing test first:** `ItemInfoTextTest` (engine, quick) fails for any card in `item-info.json` whose lore, rule names or rule texts contain a control character (below U+0020), `| Spell (Cost`, `only, Limit`, `Goetic Powers List`, or `Digital Rulebook)` with its closing bracket. If the Kalkan's "Digital Rulebook" turns out to be a true reference, the pattern stays narrow enough to let it pass. Also no lore may start with a lower-case word or "only,".
2. **Fix each card from its page** (`tools/book.py --dir rules BOOK N`): cut the spills; restore the Marid Shovel's last sentence; give the Golden Khanjar its rules if the page has any; put the missing "has" back; and turn each U+0002 into the hyphen the book prints. Edit with a script (`json.dumps(indent=1, ensure_ascii=False)` plus a newline) and check `git diff --stat`. For "costs lacking their symbol": for each card, grep its page for a number followed by ☼ or 👑 inside the rule's text, and fix any card that drops the symbol. If none turn up, the likely meaning is the panel's Cost row: `ItemInfo.rows` (`ItemInfo.kt` ~46) writes a Glory price as "N ☼" but a ducat price as a bare "N". Then write ducat prices as "N ducats" through a new `info.ducats` key (Spanish "ducados"), also in the per-faction prices on the same row. That is a UI text, so no design choice. Say which it was in the Outcome. If a page is garbled, list it for Christian to check in the PDF.
3. **Redo each changed card in `item-info.es.json`:** translate the corrected English and set `enHash` to the new hash, as APP-64 did. `CardTextEsTest` fails until every `enHash` matches. Keep APP-154's names out of this: rule headings stay as they are.
4. `python tools/quicktest.py --run` (it picks the text and data tests). Regenerate the calculator pages only if `tools/build_calculator.py` reads `item-info.json` (check; CI fails when they are stale, BUILD-11).

Commit: `APP: APP-155 item card texts cleaned of extraction faults, with a guard test`.

## Phone test
None.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-19T16:51:00-05:00 | 2026-12-19T16:59:00-05:00 | 8m | fac14a8 | done; stale check: no drift |

Started 2026-12-19T16:51 · Resolved 2026-12-19T16:59 · Elapsed 8m · Active 8m

## Outcome (2026-12-19)
**Intent.** Cut the PDF-extraction faults out of the English item cards, redo their Spanish, and guard against them.

**Applied solution.** `item-info.json`: spilled Goetic Powers List text cut from the Torture Instrument; the three Hunter spells cut from both Bows of Lethe; the Marid Shovel's last sentence restored from the book ("can use it as if it were a Trench Club", Sultanate p.9); the "Assassins only, Limit: 2" and "Sappers only, Limit: 1" header tails cut from the Golden Khanjar and Explosive Charges lore (the Khanjar's page has no rules, only its keywords); the Hyssop Weave's price note cut (the card's Limit and Cost rows already carry it); "that has a" restored on the Bestial Skin Cloak; every U+0002 turned into the hyphen the book prints (Rocket-Propelled Grenade, Standard Armour, Elixir of Al-Khidr, Sniper Scope). The Iron Wall Kalkan's "Digital Rulebook" is a true reference, so the guard allows "Trench Crusade Digital Rulebook)". `item-info.es.json`: Spanish cut and redone the same way, and `enHash` set on all 12 changed texts. New `ItemInfoTextTest` (control characters, `| Spell (Cost`, `only, Limit`, `Goetic Powers List`, a cut "Digital Rulebook)", `VM ª`, lore starting in lower case or "only,"); fails on the old file, passes on the new. "Costs lacking their symbol": no card text drops a Glory symbol (the only costs written in a card are in words), so the Cost row now writes a ducat price as "N ducats" (Spanish "N ducados") through the new `info.ducats` key, in `ItemInfo.rows` for the price and the per-faction prices. The calculator pages do not read `item-info.json`: not regenerated. Quick suite 1,827 passed. Commit fac14a8.

**Left out.** See finding APP-158 (the Torture Instrument card lacks its Torture ACTION; other card text gaps). **Phone test.** None.
