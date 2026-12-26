# RULES-37: the Campaign Glory Items the app does not have (plan)

Written against 75af02ec (main, 2026-12-25, the planner). No code changed or run.

**Lane, model, size:** [THREAD] [Opus], three commits, about 2 h 30 min (RULES-34 did 16 pieces in 2h 28m).
**Gate:** none; Christian said yes to campaign mode on 2026-12-25.
**Collisions checked (75af02ec):** BUILD-1 C4 and C8: `rules.json`, `GameAttacks.kt`, `GameSpecials.kt`, not side by side. No open finding in 06.

The Glory Item tables (Rulebook pp.65-66) are in the data for New Antioch, the Sultanate and the Court only. Rules of each item: pp.67-75.

1. **Shared items, tags only:** Rocket-Propelled Grenade for Pilgrims, Heretics and Black Grail (Limit 1); Sniper Scope for Heretics (Limit 2); Knighthood and Battlefield Title for Heretics and Black Grail. Check that the Limit can differ by armoury (New Antioch has 2).
2. **Pilgrims:** Armoured Sanctum, Donkey's Jawbone, Holy Grenade, Horn of Joshua, Trenchant Galero, Writ of Absolution.
3. **Heretics:** Armour of Cobar, Demonic Aura Grenade, Executioner's Axe, The Mark of Cain.
4. **Black Grail:** Armour of the Fly, Beelzebub's Embrace, Blessings of Beelzebub, Cup of Filth, Locust Spitter.

For each: the data entry with its price, Limit and stipulations; its effect in the match; its card text in English and Spanish (new names into `docs/i18n-names-es.md` as not yet approved); a test with the page. Reuse what is there: the Altar of Torment for the Sanctum's placing, Lordship of This World for removing a piece of terrain (Horn of Joshua), the Martyrdom Device for the Writ.

**In one-off games:** tag the new items `CAMPAIGN` and leave them out of the Builder there, so the 195 templates and today's lists do not change. The ones already sold in one-off games stay.

**Tests to run:** the new classes, `BuilderOptionsTest` (slow), `WarbandRulesTest`, `NotSimulatedLabelsTest`, then what the gate picks.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-26T06:16:00-05:00 | 2026-12-26T08:27:39-05:00 | 2h 11m | d5ba9b1a (PR 272) | done; stale check: small drift |

Started 2026-12-26T06:16:00-05:00 · Resolved 2026-12-26T08:27:39-05:00 · Elapsed 2h 11m · Active 2h 11m (more than half of it waiting for other threads' builds).

## Outcome (2026-12-26)
**Intent:** a campaign warband of the Pilgrims, the Heretics or the Black Grail can buy every Glory Item its own table prints (Rulebook pp.65-66), and each one works in the match.

**Applied solution:** 15 new items and the shared items' tags (Rocket-Propelled Grenade, Sniper Scope, Knighthood, Battlefield Title) in the data, sold by the Quartermaster only (`CAMPAIGN:<faction>` tags, read in `Roster.kt`); one-off games list what they did before. Most of the match rules are in `sim/GloryItems.kt`, with the state in `GameState.kt` and the hooks where each rule applies; the choices are cards with an AI default, and the AI values each item. Cards in both languages; 38 new Spanish names, not yet reviewed (`docs/i18n-names-es.md`, `docs/i18n-card-rules-es.md`). Readings: `docs/rules-audit-v1.1.md`, "Readings of the ☼ items". Tests: `GloryTablesTest`, `PilgrimGloryTest`, `HereticGloryTest`, `GrailGloryTest`.

**Differences from the plan:** one code commit instead of three, since the three groups share the same files. The app draws a Sanctum as it draws an Anqa Guard and a fallen Martyrdom Device as a mine mark; no `app/` code changed.

**Left out:** nothing. **Phone test:** none.
