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
