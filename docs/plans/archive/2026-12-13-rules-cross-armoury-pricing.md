# RULES-1 and RULES-3: kit borrowed from another armoury, priced at that armoury's price (plan)

Written against commit 9f8298d; checked again against 71a9dd9 (2026-12-13, after the overnight run): still current. No code changed. Lane: RULES (engine `roster/`, `data/`; Builder follows).

## The rules that borrow
| Rule | Book | Borrows from | Today |
|---|---|---|---|
| Envious Eyes (Envy) | Court p.29 | 2 different pieces of Battlekit **that cost ducats** from New Antioch, Trench Pilgrims, Iron Sultanate or Heretic Legions; Hell Knights only | `Rosters.isBorrowed` (`Roster.kt:189`): NA, SULTANATE, TP only (no HL); requires the item's **default** price to be ducats; excludes any `VARIANT-ITEM:` item |
| Weapon Collections (House of Wisdom) | Sultanate p.23 | 1 piece from New Antioch and 1 from Trench Pilgrims, "with that armoury's stipulations" | `Roster.kt:586, 864`; priced with `itemCost(faction = "Sultanate", id)` |
| Corrupt Merchants (Avarice) | Heretic Legions | 1 New Antioch and 1 Sultanate item | same `collections` mechanism (`Roster.kt:875`) |
| Knight of the Rotten Cross | Black Grail p.11 | 1 Ranged or Melee Weapon from New Antioch or Heretic Legions | `Roster.kt:636`; priced at the item's base (Rulebook) price, a judgment call noted in 02 |

`GameData.itemCost(faction, id)` / `itemGlory` (`GameData.kt:95-105`) price an item **for the buying faction**: its `costBy[faction]` /
`gloryBy[faction]` if present, else the base `cost` / `glory`. A borrowing faction has no `costBy` entry, so it always pays the **base**
price, which is usually New Antioch's.

## What goes wrong (RULES-1, RULES-3)
1. **Price of a borrowed piece.** Martyrdom Pills: base 1 Glory (New Antioch), `costBy` Trench Pilgrims 20 / Procession 20. Taken by Weapon
   Collections *from the Trench Pilgrims armoury* it should cost 20 ducats; we charge 1 Glory. Machine Gun: Trench Pilgrims `gloryBy` 2 ☼ vs
   New Antioch 40 ducats, same issue in the other direction.
2. **Envy cannot borrow items whose base price is Glory** even when the source armoury sells them for ducats (Pills from Trench Pilgrims).
   And it cannot borrow the Flail/Scourge (`VARIANT-ITEM:sloth` + `ARMOURY:TP`): the exclusion is for Court-variant items, but this one is
   also an ordinary Trench Pilgrims item.
3. **Heretic Legions armoury** is in the Envious Eyes text but not in `isBorrowed` (the Builder's info text says so).
4. **Rotten Cross** (RULES-3): a Hellblade borrowed from the Heretic Legions armoury costs 15 ducats (base) where Heretic Legions sells it for
   1 Glory. 02 lists this as a judgment call pending a PDF check.

## Rule reading to confirm against the PDFs (before coding)
- Each borrowing text says the piece keeps "its own restrictions / stipulations". None of the Markdown copies says in so many words which
  **price** applies. The natural reading, and the one the backlog proposes: **the price of the armoury it is taken from** (the piece is
  bought "from" that armoury). Check Court p.29, Sultanate p.23, Heretic Legions (Corrupt Merchants), Black Grail p.11. Also check the Rotten
  Cross wording against p.11 (02 already flags it for the PDF).
- If any book prints a different price rule, that book wins for its rule; the design below handles both.

## Design
1. **A borrowed piece remembers its source armoury.** In the roster, a borrowed item is stored as `id@SRC` (`SRC` = the armoury tag:
   `NA`, `TP`, `SULTANATE`, `HL`, `PROCESSION`…). `bareKey`/loadout parsing strips `@SRC` the way it strips `+parts` today
   (`Roster.kt:58-61` shows the pattern). Existing saved rosters (no `@`) keep working: an unsourced borrowed item is priced as today and the
   Builder offers to pick its source (a warning, not an error).
2. **Price by source:** `GameData.itemCost(faction, id, source: String? = null)` and `itemGlory(...)`: with a source, use the source armoury's
   faction name (`TP` → "Trench Pilgrims", `HL` → "Heretic Legions", `NA` → base price…) for `costBy`/`gloryBy`. One map
   `ARMOURY_FACTION` in `GameData`. Every price call in `Rosters` passes the source when the key has one.
3. **Eligibility by source:** `isBorrowed(data, id, source)` checks the item **as sold by that source**: Envy needs a ducat price *there*;
   the `VARIANT-ITEM:` exclusion applies only when the item has no ordinary `ARMOURY:` tag of a source armoury (fixes the Flail). Add `HL` to
   Envy's sources.
4. **Builder:** a borrowable piece sold by two source armouries at different prices is offered once per source ("Martyrdom Pills, Trench
   Pilgrims, 20 🜚" / "…, New Antioch, 1 ☼"); the same piece sold at the same price by both shows once, as today. Weapon Collections already
   says "a piece both sell counts for either one": keep that, but price by the source the player picked.
5. **Rotten Cross:** follow the PDF reading. If "source price" is confirmed, it falls out of 1-3 (source `NA` or `HL`); update 02 (remove the
   judgment-call line) and `docs/black-grail-audit-v1.1.md`.
6. Remove the stale line in `docs/sultanate-audit-v1.1.md:97` ("the Trench Pilgrims armoury is not in the data"): it is now.

## RULES-3, the other two notes
- **Naval Raiders campaign Tormentor Chains** (3 Glory, Limit 2): not added because the Builder has no campaign Glory list. Leave out until a
  campaign mode exists; move the note to BUILD-1's campaign group in the backlog so it is not lost.
- **Black Grail Grail Devotee / Vile Corpus readings:** PDF checks only (p.8 lost symbol, p.16 single Vile Corpus). No code change unless
  the PDF disagrees; record the result in `docs/black-grail-audit-v1.1.md`.
- `tools/faction-rules-gen.py` no longer reproduces `faction-rules.json` (RULES-1 note): delete the script or mark it "historical, do not run"
  in its header, so nobody regenerates the JSON from it.

## Tests (cite each book page)
- `BorrowedPricingTest`: (1) House of Wisdom takes Martyrdom Pills from Trench Pilgrims → 20 ducats, 0 Glory; from New Antioch → 1 Glory;
  (2) Envy borrows Pills from Trench Pilgrims (ducats there) → allowed; from New Antioch (Glory) → refused; (3) Envy borrows the Flail/Scourge
  → allowed, priced 5; (4) Envy borrows a Heretic Legions piece → allowed; (5) a Rotten Cross Hellblade → priced per the PDF reading;
  (6) an old roster with an unsourced borrowed item still validates and prices as before, with a warning.
- `WarbandRulesTest`, the sample-warband price tests, quick suite, slow classes.

## Size
PDF checks 30 min. Engine 1 day with tests. Builder source picker half a day. `[THREAD]`.

## Proposed backlog change
- **RULES-1** [THREAD] (with RULES-3's Rotten Cross part): borrowed kit remembers its source armoury (`id@SRC`) and is priced and checked
  as that armoury sells it; Envy gains the Heretic Legions armoury and the Flail; PDF check first:
  `docs/plans/archive/2026-12-13-rules-cross-armoury-pricing.md`.
- **RULES-3** [CODE]: Grail Devotee / Vile Corpus PDF checks; Tormentor Chains moved to the campaign group (BUILD-1).

## Outcome (2026-12-13)
- **RULES-1.** Intent: borrowed kit costs what its own armoury charges. Applied: borrowed kit priced and checked as its source armoury sells it (with RULES-3). Commits: 52ac21b. Left out: nothing. Phone test: RULES-1.
- **RULES-3.** Intent: borrowed kit follows its source armoury's limits. Applied: checked with the source armoury's rules, in the same change as RULES-1. Commits: 52ac21b. Left out: nothing. Phone test: none.
Run in the PLAN-CHAIN thread; details in fixed-bugs.md (these items closed before the 08 rule existed).

## Amendment (2026-12-17, code)
**Recommended model:** [Opus]. Christian (2026-12-17): every plan states the model to start it with; the plan was done before model tags existed (2026-12-14); this tag is set now by the 01 rule ("Every backlog item has a model tag"), for reference.
