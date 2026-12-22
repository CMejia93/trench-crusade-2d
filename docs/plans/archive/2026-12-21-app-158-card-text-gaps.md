# APP-158: four item cards say what the book says (plan)

Written against 40e3855 (main, 2026-12-21, planning conversation). No code changed.

**Lane, model, size:** [CODE] [Sonnet], 1-1.5 h. Files: `item-info.json`, `item-info.es.json` (text and `enHash`), `names.es.json` `card`, `docs/i18n-card-rules-es.md`; edit the JSON with a script. Card text is the app's own short wording, as the other cards; do not paste whole paragraphs of the book.

1. **`torture-instrument`** (Court p.9): add a second rule, "Torture ACTION". Instead of a Fight ACTION, a Melee Attack with it against a friendly model within 1" without DEMONIC; on a Success or a Critical the taker gets 1 SIN MARKER and the target is taken Down with no Injury Roll. The engine already plays it (`"torture"` in `GameSpecials.kt`), so no "not simulated" label.
2. **`bow-of-lethe-poison`, `bow-of-lethe-bolt`** (Court p.13): the heading "Special Ammunition" becomes "Fell Arrows" (Spanish: "Flechas aciagas").
3. **`gas-bombs`** (Heretic Legions p.16): delete the rule "Keywords (check the PDF)". Keep Choking Gas: the rebuilt book text prints it under the Gas Bombs. The 2026-12-19 book-text audit says otherwise, but its page-order note in the same file files Choking Gas as the Gas Bombs' own rule.
4. **`explosive-charges`** (Sultanate p.20): follow the page: the model is "going to use them and plant them", and the piece "can be removed from the Battlefield" (may, not must). Check that the engine's removal still fits "can"; if it always removes the piece, say so in the Outcome, no rule change here.
5. Spanish for all four, with new heading names listed in `docs/i18n-card-rules-es.md` for Christian's review.
6. Tests: `ItemInfoTextTest`, `CardTextEsTest`, `CardRuleNamesTest`, `NotSimulatedLabelsTest`, then `python tools/quicktest.py --run`.

## Christian's choice (2026-12-21): the Gas Bombs keep their Keywords
The profile on p.16 does not print RELOAD, SCATTER or IGNORE LONG RANGE; `weapons.json` has all three, from the Infernal Bomb they replace. Christian keeps them, so the data does not change. In `heretic-legions-audit-v1.1.md` (~69) say it is his reading, not a garbled page.

Commit: `APP: APP-158 four item cards follow the book`. **Phone test:** none.

## Amendment (2026-12-22, code)
- **Step 2, the Spanish name:** "Flechas funestas", not "Flechas aciagas". The two weapon names Christian approved on 2026-12-16 already say "flechas funestas", and one rule keeps one name.
- **Step 4, "can be removed":** p.20 prints it as a condition on where the charges go: the piece must be one that "can be removed from the Battlefield". When they go off, the same page says the piece "is then removed from the game". So the card's condition changes (it named scenario objectives) and the removal text stays.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 (cloud; tests on the PC) | 2026-12-22T02:16:47-05:00 | 2026-12-22T02:19:05-05:00 | 2m | `APP: APP-158 four item cards follow the book` | wait: another build on the PC |
| 2 (close-out, shared by the batch) | 2026-12-22T03:16:11-05:00 | 2026-12-22T03:16:34-05:00 | 1m | `DOCS: APP-158, APP-173, APP-176 close-out` | amended; done (Opus, tagged Sonnet) |

Started 2026-12-22T02:16:47-05:00 · Resolved 2026-12-22T03:16:34-05:00 · Elapsed 1h 0m · Active 3m

## Outcome (2026-12-22)
**Intent.** Four item cards say what the book says.

**Applied solution.** `item-info.json` and `item-info.es.json`: the Torture Instrument has its Torture ACTION (Court p.9), both Bows of Lethe say Fell Arrows (Court p.13), the Gas Bombs lose the note about the PDF (Heretic Legions p.16; their data does not change), and the Explosive Charges go on a piece that can be removed (Sultanate p.20). Spanish headings in the `card` table and `docs/i18n-card-rules-es.md`: "Flechas funestas" and "Torturar (ACTION)", for Christian's review. Tests: two new ones in `ItemInfoTextTest`.

**Differs from the plan.** The Amendment above. The engine always removes the piece when the charges go off, as p.20 says, and `minablePieces` already offers only removable pieces: nothing to change. The Heretic Legions audit already said the Gas Bombs' Keywords are Christian's choice.

**Left out.** Nothing. **Phone test.** None.
