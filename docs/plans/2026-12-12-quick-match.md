# Quick match: pick a game size, everything else is rolled (plan)

> Status (2026-12-14, DOCS-6): done (APP-14, 9417c57 (APP-15 phone check in 07)) before `08-solved.md` existed; the write-up is in `docs/fixed-bugs.md`. Kept as history; nothing to run.

Written against commit 93d6698 (2026-12-12). No code changed. Lane: APP, with a small engine part (`play/`).

## The feature
A **Quick match** button on the menu. The player chooses only the **warband value** (ducats). The app then picks, at random: the scenario, a
table that suits it, the player's warband, the AI's warband, and which edge each side plays from. The player deploys as in a regular match (by hand, or ⚡ Deploy rest).
A game size can only be chosen when there are **at least 2 different legal warbands** for it, so the two sides never mirror the same list.

## Decisions (Christian, 2026-12-12)
- **Deployment:** "Deploy my models myself" is the default (`manualDeploy = true`); in the match the player can still tap **⚡ Deploy rest**
  to have the remaining models placed automatically, exactly as in a regular match today (`Sidebar.kt:923` → `s.deployRest()`). No new prompt
  and no engine change for this. The edge is a coin flip (`humanSide` 0 or 1).
- **Which lists count:** only lists **built for that size** (`r.budget == ducats`) and legal at it. Today that leaves only 700; the other
  sizes fill in with BUILDER-16's templates (Christian tests then).
- **Briefing screen:** yes, with ▶ Start and ↻ Reroll.
- The AI style comes from Options (`Settings.style`), as the full setup's default does. Not rolled, so a player who set "Defensive" keeps it.
- "Different" warbands means different contents (models + variant), not just different names: two saved copies of the same list count once.

## What the code has today (checked on 93d6698)
- `SetupScreen` (`app/.../Setup.kt`) builds the pool `RosterStore.all(ctx) + SAMPLE_WARBANDS` and checks each with `Rosters_ok` →
  `legality()` (`Builder.kt:89`) → `Rosters.validate(data, r.copy(budget = ducats))`. The engine is already the single source of legality.
- Sizes: `Rosters.BUDGETS = 700, 800, 1000` (`roster/Roster.kt:38`); BUILDER-16 adds 900.
- Scenarios: `Scenario.all = SKIRMISH, I, IX, XII` (engine) and the app's `SCENARIOS` (same four). Tables: `Maps.madeFor(id)`, the scenario's own
  `mapId`, and `scenario.misfit(layout)` (null = objectives fit), `scenario.withMap(layout)`.
- `InteractiveSession(data, mine, theirs, scenario, seed, humanSide, aiStyle, manualDeploy, blessingPrompts)` already takes everything a quick
  match needs; `Settings.applyTo(session)` adds pace and prompts.
- The six samples are all 700-ducat lists, so today **only 700 qualifies** unless the player has saved bigger lists. BUILDER-16 (templates at
  700/800/900) fills the other sizes; this plan does not depend on it but gets better with it.

## Design

### Engine: `play/QuickMatch.kt` (pure, testable, no Android)
```kotlin
data class QuickMatchSetup(val scenario: Scenario, val map: MapLayout, val mine: Roster, val theirs: Roster, val humanSide: Int, val seed: Long)

object QuickMatch {
    /** The warbands of [pool] that are legal at [ducats] and fit the size (see "Which lists count"), one per distinct contents. */
    fun eligible(data: GameData, pool: List<Roster>, ducats: Int): List<Roster>
    /** The sizes of Rosters.BUDGETS with at least 2 eligible warbands. */
    fun sizes(data: GameData, pool: List<Roster>): List<Int>
    /** Rolls a match, or null when fewer than 2 warbands are eligible. */
    fun roll(data: GameData, pool: List<Roster>, ducats: Int, rng: Random): QuickMatchSetup?
}
```
- **Scenario:** uniform over `Scenario.all`.
- **Table:** uniform over the scenario's own table plus `Maps.madeFor(scenario.id)` filtered by `misfit == null`. Not the "other tables": they are
  the ones the full setup warns about.
- **Warbands:** two different picks from `eligible`. Prefer two different factions when the pool has more than one faction (a Prussia mirror is
  allowed only when nothing else is eligible). The player's and the AI's picks are equally random; neither is favoured.
- **Edge:** `rng.nextInt(2)`. **Seed:** from the same `rng`, so a test can replay a whole quick match.
- **Which lists count (decided 2026-12-12):** legal at `ducats` (`Rosters.validate`, errors only) **and** built for that size
  (`r.budget == ducats`). Without the size check every 700 list is "legal" at 1,000 and a quick match at 1,000 could pit a full list against a
  700 one.
- Distinct contents: key on `(models, variant)`; keep the first by name.

### App
- **Menu:** a third button in the Play group, "Quick match", above "Play against the AI" (`MainActivity.PlayGroup`), routed to `screen = "quick"`.
- **`QuickMatchScreen`** (new, small, in `Setup.kt` or its own `QuickMatch.kt`): a title, one chip per size in `Rosters.BUDGETS`. A size with fewer
  than 2 eligible warbands is greyed, with one line under the chips: "1,000 ◈ needs 2 legal warbands built for 1,000: you have 1. Build one
  in the warband builder." plus a "Warband builder" button (same return path the full setup uses: `builderReturn = "quick"`). The size picked last
  time is remembered (`Holder.quickDucats`, saved with the other Options).
- **"Roll the match"** calls `QuickMatch.roll`, then shows a **briefing card** before the game: scenario name, the table thumbnail
  (`MapPreview`, already there), "You: <warband> (<faction>)" vs "AI: <warband>", the edge. Two buttons: **▶ Start** and **↻ Reroll**.
- Start: `Settings.applyTo(InteractiveSession(data, Warband("You", mine.modelIds(data)), Warband("AI", theirs.modelIds(data)),
  scenario.withMap(map) or scenario if it is its own table, seed, humanSide, Settings.style, manualDeploy = true, blessingPrompts = true))`,
  then the same `Holder.session = it` path as `SetupScreen`.
- Game Over → "Play again" should offer **another quick match at the same size** when the game came from one (store `Holder.lastWasQuick`).
- The pool code (saved + samples, de-duplicated by name) appears three times today (`Setup`, `SimScreen`, here). Move it to one
  `fun warbandPool(ctx)` in `RosterStore.kt` while touching it.

## Tests
- `QuickMatchTest` (engine): (1) `sizes` excludes a size with one eligible list and includes it with two; (2) two copies of one list under
  different names count once; (3) a 700 list is not eligible at 1,000 (built for another size); (4) `roll` never returns the same contents for both sides,
  and picks two factions when it can; (5) the table always has `misfit == null` for the scenario; (6) same seed → same setup; (7) over 2,000
  `SeededRng` rolls every scenario and both edges appear (rough uniformity, not a statistics test); (8) with the six samples, `sizes == [700]`.
- PC app compile. Phone check (new `[PHONE]` item): sizes greyed correctly, briefing, reroll, manual deployment with ⚡ Deploy rest, Play again.

## Size
About half a day: engine 1-2 h with tests, app 2-3 h. One `[CODE]` session.

## Proposed backlog items
- **APP-14** [CODE] (also SIM): Quick match per `docs/plans/2026-12-12-quick-match.md`: `play/QuickMatch.kt` + `QuickMatchTest`, menu button,
  size chips greyed below 2 eligible warbands, briefing card with Reroll, random edge, deploy-myself by default with ⚡ Deploy rest as today,
  only lists built for the chosen size, "Play again" at the same size.
- **APP-15** [PHONE]: check Quick match on the phone once APP-14 is in.

## Amendment (2026-12-17, code)
**Recommended model:** [Sonnet]. Christian (2026-12-17): every plan states the model to start it with; the plan was done before model tags existed (2026-12-14); this tag is set now by the 01 rule ("Every backlog item has a model tag"), for reference.
