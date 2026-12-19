# RULES-13, RULES-11, RULES-12, SIM-34: the RULES-9 follow-ups (plan)

Written against commit 5bb2c2b (2026-12-18, Claude Code project, planning conversation). No code changed. Four items found by RULES-9 (`docs/plans/archive/2026-12-16-rules-9-coveted-position-and-uncaring-gluttony-limits.md`, Outcome). Each is its own 03 entry with its own Execution log below; run them in the order 03 gives. The tests for all four go in `CovetedGluttonyLimitsTest` (RULES-9's class) unless a step names another.

---

## RULES-13: Incendiary Ammunition lasts the whole game
**Lane / model / size:** [CODE] [Sonnet], 20-30 min.

**The finding.** `GameAttacks.kt` ~270 adds `incendiary-ammunition` to `usedUp` after the first Shoot ACTION with the chosen weapon, and ~869 gives the extra FIRE Blood Marker only while it is not in `usedUp`. So the ammunition sets one target alight and then stops.

**The rule (checked).** Rulebook p.24, AMMUNITION (KEYWORD): the model uses it in the next game; when deployed, say which Ranged Weapon it is for; that weapon "gains the (KEYWORD) until the end of the game". Rulebook p.40, Incendiary Ammunition: Equipment, AMMUNITION (FIRE), CONSUMABLE. CONSUMABLE (p.25) only means it is lost after the game, in a campaign.

**Steps.**
1. Failing test first: a model with Incendiary Ammunition on its weapon shoots twice (two Activations, `ScriptedRng`, hits that leave the target standing); both hits give the FIRE Blood Marker. Cite Rulebook p.24 and p.40.
2. Remove the `usedUp += "incendiary-ammunition"` line and the `!in a.usedUp` condition. Grep `incendiary-ammunition` in `engine/src/main` for any other reader of that `usedUp` entry and fix it the same way.
3. `CourtTest.kt` ~794 asserts `"incendiary-ammunition" in usedUp`: change it to assert the marker, not the flag, and say so in the Outcome.
4. `gluttonyCanPick` already refuses AMMUNITION (used from deployment): no change; the test from step 1 may also check Uncaring Gluttony cannot pick it on Turn 1.
5. Out of scope, as a 06 finding if it holds: whether other FIRE effects (FIRE against DEMONIC, NEGATE FIRE, Alchemical Fire) see the weapon as FIRE through the ammunition. Check with one grep of `"FIRE" in w.tags`; write the finding only if a reader ignores `ammoOn`.

**Tests.** The new test, `CourtTest`, `CourtSinTest`. Quick suite and slow classes. Commit: `RULES: RULES-13 Incendiary Ammunition lasts the whole game (Rulebook p.24)`.

### Execution log (RULES-13)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-19T02:40:41-05:00 | 2026-12-19T02:51:46-05:00 | 11m | e404e23 (PR 68) | done; stale check: small drift (line numbers) |

Started 2026-12-19T02:40:41-05:00 · Resolved 2026-12-19T02:51:46-05:00 · Elapsed 11m · Active 11m

### Outcome (RULES-13, 2026-12-19)
**Intent:** Incendiary Ammunition sets every target it hits alight until the end of the game (Rulebook p.24), not only with the first Shoot ACTION.

**Applied solution** (e404e23, PR 68): `GameAttacks.kt` no longer marks the ammunition as spent, nor asks whether it is. Two tests in `CovetedGluttonyLimitsTest`.

**Differences from the plan:** step 4 was wrong: `gluttonyCanPick` refuses AMMUNITION only when it is also CONSUMABLE, and `incendiary-ammunition` had no such tag in `rules.json`, though p.40 prints it. The tag was added. The Sultanate's Alchemical and Corrosive Ammunition are not CONSUMABLE in their book, so they can still be picked. `CourtTest` no longer asserts the spent flag; it still asserts the FIRE marker.

**Left out:** step 5's gap holds: RULES-16 (finding).

**Phone test:** none.

---

## RULES-11: Stolen Sentimentality counts as used from deployment
**Lane / model / size:** [CODE] [Sonnet], 15-25 min. Was `[TEAM]` (a decision); the decision is taken below.

**The finding.** Stolen Sentimentality (Court p.23: Equipment, -1 INJURY MODIFIER, CONSUMABLE; Kill Your Darlings) names no moment of use, so `gluttonyCanPick` lets Uncaring Gluttony (Court p.33: "Equipment that has the CONSUMABLE Keyword cannot be picked if it has been used in this game") chew it at any time.

**Decision (planner's recommendation; Christian may overrule).** It works from the moment the model is deployed and for the whole game, like AMMUNITION, so it **counts as used from deployment** and Uncaring Gluttony can never pick it. Reasons: CONSUMABLE (Rulebook p.25) says each such item "will specify when and how it is used"; with no moment named, the only moment it acts is the whole game, the same as AMMUNITION, which RULES-9 already treats as used at deployment. The other readings were: used once it first lowers an Injury Roll (needs a hook in the injury roll for a rare case), or never used (makes the CONSUMABLE keyword meaningless in a game). If Christian picks one of those, amend this item before it runs.

**Steps.**
1. Failing test first: an enemy model with Stolen Sentimentality; the Uncaring Gluttony cast options (`castOptions`, GameSpecials ~831) do not offer it, on Turn 1 before anything has happened. Cite Court p.23 and p.33.
2. Add `"stolen-sentimentality"` to `USED_AT_DEPLOYMENT` (`GameSpecials.kt` ~1059) and extend its KDoc: "or, with no moment named, works all game".
3. The AI's `gearWorth` (`Ai.kt` ~224) then never sees it; nothing else to change.

**Tests.** The new test, `CourtSpellAiTest`, `CourtSinTest`. Quick suite and slow classes. Commit: `RULES: RULES-11 Stolen Sentimentality counts as used from deployment (Court p.23, p.33)`.

### Execution log (RULES-11)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-19T04:33:56-05:00 | 2026-12-19T04:40:17-05:00 | 6m | 23965d1 (PR 72) | done; stale check: small drift (line numbers) |

Started 2026-12-19T04:33:56-05:00 · Resolved 2026-12-19T04:40:17-05:00 · Elapsed 6m · Active 6m

### Outcome (RULES-11, 2026-12-19)
**Intent:** Uncaring Gluttony cannot pick Stolen Sentimentality, which works all game and so counts as used from deployment (Court p.23, p.33; the planner's reading, which Christian may overrule).

**Applied solution** (23965d1, PR 72): `stolen-sentimentality` is in `USED_AT_DEPLOYMENT` (`GameSpecials.kt`), with the reading in its KDoc. Test in `CovetedGluttonyLimitsTest`.

**Differences from the plan:** the quick suite was not run locally, as `CLAUDE.md` now says (only what the change touches): the quicktest set and slow `CourtSinTest` ran.

**Left out:** nothing.

**Phone test:** none.


---

## RULES-12: chewing a deployed Altar of Torment or Anqa Guard removes the piece
**Lane / model / size:** [CODE] [Opus], 45-75 min (board, Altar state, AI value).

**The finding.** Uncaring Gluttony may pick a DEPLOYABLE within 1" of the model (Court p.33). Chewing changes the model's profile (`+~id`, GameSpecials ~936) but a deployed Altar of Torment stays and keeps working from its carrier (`altars`, its Blood and Sin Markers, Wrack with Pain within 1"), and a deployed Anqa Guard stays as Impassable cover (`anqaGuards`, `board.pieces`).

**Decision (planner's recommendation; Christian may overrule).** The rule renders the Equipment "unusable for the rest of the game". A terrain piece that still blocks and gives cover is still in use, so **a chewed deployed piece is taken off the table**: its cells become Open ground, and an Altar's Markers on it are lost. A piece not yet set up is simply gone from the model's kit, as now.

**Steps.**
1. Failing tests first (cite Court p.33): (a) a deployed Altar of Torment within 1" of its carrier is chewed: it leaves `altars`, its cells are passable, a friendly model beside it can no longer take Wrack with Pain there, and `spellBlood` no longer counts its Sin Markers; (b) a deployed Anqa Guard (Sultanate) within 1" is chewed: its cells are passable and give no cover. (c) a piece more than 1" away is still not offered (RULES-9's check).
2. In the `uncaring-gluttony` branch (GameSpecials ~936): for an `altar-of-torment*` id, remove the carrier's placed Altar from `altars` and its cells from the board; for `anqa-guard`, remove `anqaGuards[t.id]` and its cells. `Board.without` turns cells to Open ground but keeps `pieces` (the set `withPieces` adds to): give it (or a sibling `withoutPieces`) a `pieces - gone`, and test that a removed piece's cells are passable.
3. Log line in both catalogs (`log.specials...`, APP-64: `en.json` and `es.json`): "<model> devours the <piece>: it is gone from the table".
4. The 2D and 3D views read the board and `altars` from the snapshot (`InteractiveSession.kt` ~1104): check the piece disappears on the next snapshot; the 3D table mesh is rebuilt when the board changes (check `TableMesh` is keyed on the board, as Explosive Charges' removal needs the same).
5. AI: `Ai.kt` ~224 values a DEPLOYABLE at 0 ("stays on the table"). Give a deployed piece the worth of what it gives its side: an Altar its Sin Markers' value plus a flat value for Wrack with Pain, an Anqa Guard the cover it gives friends behind it (`exposureAt` with and without the cells, if cheap; else a flat value). Keep it small and say the numbers in the Outcome.

**Tests.** The new tests, `CovetedGluttonyLimitsTest`, `CourtTest`, `CourtSpellAiTest`, `SultanateTest` (or the class holding Anqa Guard tests). Quick suite and slow classes. Commit: `RULES: RULES-12 a chewed deployed Altar or Anqa Guard leaves the table (Court p.33)`.

### Execution log (RULES-12)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-19T01:22:36-05:00 | 2026-12-19T01:32:07-05:00 | 10m | e009c9a (PR 66) | done; stale check: small drift (line numbers) |

Started 2026-12-19T01:22:36-05:00 · Resolved 2026-12-19T01:32:07-05:00 · Elapsed 10m · Active 10m

### Outcome (RULES-12, 2026-12-19)
**Intent:** a piece chewed by Uncaring Gluttony must stop working, also when it is already on the table.

**Applied solution** (e009c9a, PR 66): `takeOffTable` (`GameSpecials.kt`) removes the chewed model's own Altar from `altars`, or its Anqa Guard from `anqaGuards`, and its cells from the board with the new `Board.withoutPieces`, and logs it in both languages. An Altar's Markers go with it. The 2D and 3D views follow: both are drawn again when the board object changes (read in the code, not run).

**AI numbers:** a set-up Altar is worth 2.2 for each Sin Marker on it (the score of a Wrack with Pain, for each die) plus 6.6 (three dice) while a model is Tortured there; an Anqa Guard 2.0 for each model of its side within 1" of it. A carried piece stays at 0. The usual limit holds: under 1.0 the spell is not cast for it.

**Differences from the plan:** `withoutPieces` is a sibling of `without`, because the ground under the piece must come back as it was. The Anqa Guard uses the flat value, not `exposureAt`. Sin Markers spent from a chewed Altar move to its carrier's total, so the game result still counts them.

**Left out:** nothing.

**Phone test:** none.

---

## SIM-34: the AI may cast Coveted Position on a model that cannot be forced to move
**Lane / model / size:** [CODE] [Sonnet], 15-25 min (one AI line and its test).

**The finding.** `Ai.kt` ~393 skips any target that `immovable` (Cloak of the Morningstar, Dignified Conduct), but Coveted Position (Court p.29) swaps places, a redeploy, which is not a move (Rulebook p.15); `swapFits` (GameSpecials ~1049) already offers such targets, and RULES-9 made the human able to pick them.

**Steps.**
1. Failing test first in `CourtSpellAiTest`: a Hell Knight with Coveted Position, an enemy with Cloak of the Morningstar standing on an objective the AI wants, no other worthwhile target; the AI casts Coveted Position on it. Cite Court p.29 and Rulebook p.15.
2. Drop `if (g.immovable(t!!)) continue` (keep `t!!` where it is used next). Check the swap test in `placeGain` agrees with `swapFits` (the cast options already filter with it, so the AI only sees legal targets).

**Tests.** `CourtSpellAiTest`, `CovetedGluttonyLimitsTest`. Quick suite and slow classes (`Ai.kt` is main code). Commit: `SIM: SIM-34 AI may swap places with an immovable model (Court p.29)`.

### Execution log (SIM-34)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-19T04:05:38-05:00 | 2026-12-19T04:11:28-05:00 | 6m | bad54c1 (PR 71) | done; stale check: small drift (line numbers) |

Started 2026-12-19T04:05:38-05:00 · Resolved 2026-12-19T04:11:28-05:00 · Elapsed 6m · Active 6m

### Outcome (SIM-34, 2026-12-19)
**Intent:** the AI uses Coveted Position on models that cannot be forced to move, as players can: a swap is a redeploy, not a move (Court p.29, Rulebook p.15).

**Applied solution** (bad54c1, PR 71): the `immovable` check is gone from the spell's branch in `Ai.kt`. Tests in `CourtSpellAiTest`: an enemy holding an objective (plain, with the Cloak of the Morningstar, and a Witchburner) and a friend with the Cloak.

**Differences from the plan:** a friend is tested too. The quick suite and the slow classes were not run locally, as `CLAUDE.md` now says (only what the change touches): the quicktest set ran, and no slow class tests this spell in particular.

**Left out:** nothing.

**Phone test:** none.

