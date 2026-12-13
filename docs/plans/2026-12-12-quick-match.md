# Quick match: pick a game size, everything else is rolled (plan)

Written against commit 93d6698 (2026-12-12). No code changed. Lane: APP, with a small engine part (`play/`).

## The feature
A **Quick match** button on the menu. The player chooses only the **warband value** (ducats). The app then picks, at random: the scenario, a
table that suits it, the player's warband, the AI's warband, which edge each side plays from, and deploys both warbands automatically.
A game size can only be chosen when there are **at least 2 different legal warbands** for it, so the two sides never mirror the same list.

## Decisions (Christian, 2026-12-12)
- **Deployment:** once the match has started, the player chooses "Deploy my models myself" or "Place them automatically", the same two ways a
  regular match offers. The edge is a coin flip (`humanSide` 0 or 1).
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
- **Which lists count:** legal at `ducats` (`Rosters.validate`, errors only) **and** spends at least ~85% of it (`Rosters.cost >= 0.85 × ducats`,
  name the constant `QuickMatch.MIN_SPEND`). Without this, every 700 list is "legal" at 1,000 and quick matches at 1,000 would pit a full list
  against a 700 one. **[decide]** 85%, or "built for this size" (`r.budget == ducats`), which is stricter and today leaves 800 and 1,000 empty.
- Distinct contents: key on `(models, variant)`; keep the first by name.

### App
- **Menu:** a third button in the Play group, "Quick match", above "Play against the AI" (`MainActivity.PlayGroup`), routed to `screen = "quick"`.
- **`QuickMatchScreen`** (new, small, in `Setup.kt` or its own `QuickMatch.kt`): a title, one chip per size in `Rosters.BUDGETS`. A size with fewer
  than 2 eligible warbands is greyed, with one line under the chips: "1,000 ◈ needs 2 legal warbands that spend most of it: you have 1. Build one
  in the warband builder." plus a "Warband builder" button (same return path the full setup uses: `builderReturn = "quick"`). The size picked last
  time is remembered (`Holder.quickDucats`, saved with the other Options).
- **"Roll the match"** calls `QuickMatch.roll`, then shows a **briefing card** before the game: scenario name, the table thumbnail
  (`MapPreview`, already there), "You: <warband> (<faction>)" vs "AI: <warband>", the edge. Two buttons: **▶ Start** and **↻ Reroll**.
- Start: `Settings.applyTo(InteractiveSession(data, Warband("You", mine.modelIds(data)), Warband("AI", theirs.modelIds(data)),
  scenario.withMap(map) or scenario if it is its own table, seed, humanSide, Settings.style, manualDeploy = null, blessingPrompts = true))`,
  then the same `Holder.session = it` path as `SetupScreen`.
- **Deployment choice at the start of the match (engine, small):** `InteractiveSession.manualDeploy` becomes `Boolean?`; `null` = ask. Before
  `Deployment.run` (`InteractiveSession.kt:~390`) the game thread asks a new `Prompt.DeployMode` (answer: Boolean) and uses it for the rest of the
  game, Altar hooks included (line ~381). The answer is a recorded `Step`, so Undo and Restart replay it; `undone()` (line ~690) passes the
  original `null` through. The regular setup keeps passing true/false, so nothing changes there. The app shows the prompt as two big buttons over
  the map ("Deploy my models myself" / "Place them automatically") with the deployment zones already tinted.
- Game Over → "Play again" should offer **another quick match at the same size** when the game came from one (store `Holder.lastWasQuick`).
- The pool code (saved + samples, de-duplicated by name) appears three times today (`Setup`, `SimScreen`, here). Move it to one
  `fun warbandPool(ctx)` in `RosterStore.kt` while touching it.

## Tests
- `QuickMatchTest` (engine): (1) `sizes` excludes a size with one eligible list and includes it with two; (2) two copies of one list under
  different names count once; (3) a 700 list is not eligible at 1,000 (MIN_SPEND); (4) `roll` never returns the same contents for both sides,
  and picks two factions when it can; (5) the table always has `misfit == null` for the scenario; (6) same seed → same setup; (6b) `InteractiveSession` with `manualDeploy = null` asks `DeployMode` first, both answers lead to a legal deployment, and Undo after the first placement keeps the answer; (7) over 2,000
  `SeededRng` rolls every scenario and both edges appear (rough uniformity, not a statistics test); (8) with the six samples, `sizes == [700]`.
- PC app compile. Phone check (new `[PHONE]` item): sizes greyed correctly, briefing, reroll, the deploy choice (both answers, and Undo), Play again.

## Size
About half a day: engine 2 h with tests, app 2-3 h. One `[CODE]` session.

## Proposed backlog items
- **APP-14** [CODE] (also SIM): Quick match per `docs/plans/2026-12-12-quick-match.md`: `play/QuickMatch.kt` + `QuickMatchTest`, menu button,
  size chips greyed below 2 eligible warbands, briefing card with Reroll, random edge, `Prompt.DeployMode` (deploy myself / automatically) at
  the start of the match, "Play again" at the same size.
- **APP-15** [PHONE]: check Quick match on the phone once APP-14 is in.
