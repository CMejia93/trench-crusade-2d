# APP-158: four item cards say what the book says (plan)

Written against 40e3855 (main, 2026-12-21, planning conversation). No code changed.

**Lane, model, size:** [CODE] [Sonnet], 1-1.5 h. Files: `item-info.json`, `item-info.es.json` (text and `enHash`), `names.es.json` `card`, `docs/i18n-card-rules-es.md`; edit the JSON with a script. Card text is the app's own short wording, as the other cards; do not paste whole paragraphs of the book.

1. **`torture-instrument`** (Court p.9): add a second rule, "Torture ACTION". Instead of a Fight ACTION, a Melee Attack with it against a friendly model within 1" without DEMONIC; on a Success or a Critical the taker gets 1 SIN MARKER and the target is taken Down with no Injury Roll. The engine already plays it (`"torture"` in `GameSpecials.kt`), so no "not simulated" label.
2. **`bow-of-lethe-poison`, `bow-of-lethe-bolt`** (Court p.13): the heading "Special Ammunition" becomes "Fell Arrows" (Spanish: "Flechas aciagas").
3. **`gas-bombs`** (Heretic Legions p.16): delete the rule "Keywords (check the PDF)". Keep Choking Gas: the rebuilt book text prints it under the Gas Bombs. The 2026-12-19 book-text audit says otherwise, but its page-order note in the same file files Choking Gas as the Gas Bombs' own rule.
4. **`explosive-charges`** (Sultanate p.20): follow the page: the model is "going to use them and plant them", and the piece "can be removed from the Battlefield" (may, not must). Check that the engine's removal still fits "can"; if it always removes the piece, say so in the Outcome, no rule change here.
5. Spanish for all four, with new heading names listed in `docs/i18n-card-rules-es.md` for Christian's review.
6. Tests: `ItemInfoTextTest`, `CardTextEsTest`, `CardRuleNamesTest`, `NotSimulatedLabelsTest`, then `python tools/quicktest.py --run`.

## A question for Christian (does not block the item)
The Gas Bombs profile prints -1 INJURY DICE, BLAST 3", GAS, IGNORE ARMOUR, IGNORE COVER and IGNORE ELEVATED only. `weapons.json` also gives them RELOAD, SCATTER and IGNORE LONG RANGE, taken from the Infernal Bomb when the page was thought to be cut. Recommended: keep SCATTER, since Choking Gas speaks of the target point scattering, and drop RELOAD and IGNORE LONG RANGE, which the book does not print. Until he answers, the data stays as it is; on his yes, change `weapons.json` in this item with a test citing p.16, and the audit's line.

Commit: `APP: APP-158 four item cards follow the book`. **Phone test:** none.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
