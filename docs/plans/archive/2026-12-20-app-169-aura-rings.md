# APP-169: auras drawn as rings on the table (plan)

Written against 16edcb7 (main, 2026-12-20; the planner in the Team planning project). No code changed.

**Lane, model, size:** [CODE] [Sonnet]. 1.5-2 h: an engine list of the auras the rules already apply (every radius taken from the helper that applies it, guarded by a test), and rings drawn in 2D, 3D and the Eye view. Compare APP-134 (45 min) and APP-132 (1 h).

## The finding and the choice (Christian, 2026-12-20)
"Make auras visible (for example Onward Christian Soldiers or the bonus to Dash from a musical instrument)." Asked in this planning conversation: **rings show for the auras of the model you select or activate, plus the auras that reach it; an Options switch shows all of them.**

## Today (16edcb7)
The engine applies the auras through helpers that each hard-code the radius, and APP-43 shows on each model the auras it stands in (icons over the head, `StatusEffects.of`, `engine/.../play/StatusEffects.kt` ~121-137, ids `aura-*`). Nothing draws where an aura reaches. The helpers (radius, who it reaches):
| Aura | Source | Radius | Reaches | Helper |
|---|---|---|---|---|
| Onward Christian Soldiers! | `onward-christian-soldiers` (Trench Cleric, Feldkaplan) | 8" | friendly NEW ANTIOCH | `onwardAura`, `GameAttacks.kt` ~24 |
| Bagpipes | gear tagged BAGPIPES | 8" | friends | `bagpipesAura` ~27 |
| Musical Instrument (Dash) | gear `musical-instrument`, `bells-of-warding` | 4" | friends, on a Dash | `nearInstrument`, `GameState.kt` ~660 |
| Seething Heat (Wrath) | Saint with `seething-heat` | 8" | friends, Saint included | `wrathAura`, `GameFactions.kt` ~20 |
| Penetrating Gaze (Lust) | `penetrating-gaze` | 4" | enemies | `lustNegates` ~22 |
| Soporific Smog (Sloth) | `soporific-smog` | 8" | enemies | `slothAura` ~24 |
| Barbed Wire Banshee | `barbed-wire-banshee-aura` | 8" | enemies | `bansheeAura` ~26 |
| Sinister Whispers | gear `urn-of-bitter-ashes` | 3" | friends, bearer included | `urnWhispers` ~29 |
| Maw of Comparison (Envy) | `maw-of-comparison` | 6" | enemies | `mawAura` ~32 |
| Aura of Sin | `aura-of-sin` | 6" | enemies | `underAuraOfSin` ~143 |
| Unholy Hymns (Choristers; Mounting Madness widens it) | `unholy-hymns` | 8" or more (`hymns(c)`) | enemies | `attackContext` ~159-160 |
| Lanx Ciborum Exquisitorum | Lanx carrier | 8" | enemies not DEMONIC / BLACK GRAIL | `lanxRisky`, `GameFactions.kt` ~101-103 |
| Maddening Buzzing | `maddening-buzzing` | 8" | enemies | `buzzingRisky` ~107 |
Step 1 also greps the engine for other `within(..., N)` / `withinAt(..., N)` checks on a carrier of an ability or item and adds any aura missing here.

## Steps
1. **Engine, failing tests first.** A new `play/Auras.kt`: `data class AuraView(val sourceId: Int, val radius: Double, val ruleId: String, val name: String, val glyph: String, val buff: Boolean, val reaches: Reach)` (`Reach.FRIENDS`, `ENEMIES`), and `Auras.of(g: GameState): List<AuraView>`, one per source model on the table and alive, using the same predicates as the helpers (move each radius into one named constant the helper and the list both use, e.g. `const val ONWARD_RADIUS = 8`, so they cannot drift). Glyphs and names match `StatusEffects` (✠ Onward, ♪ Bagpipes ...). Add `auras: List<AuraView>` to `ViewState`. Tests (`AurasTest`): (a) every `aura-*` id `StatusEffects` can produce has an `AuraView` kind; (b) for each kind, a model at radius - 0.1" from the source is reached by the helper and at radius + 0.1" is not, and `AuraView.radius` equals that radius (base edge to base edge, as `within` measures); (c) a Down source still projects its aura when the rule says so, an Out one never (follow each helper's own `status`/`alive` test).
2. **Which rings show** (app, a pure function `aurasShown(view, selectedId, showAll)` tested in the app tests): with `showAll` off, the auras whose source is the selected or active model, plus every aura that reaches that model (the same test as its effect icon: the model has the matching `aura-*` effect). With it on, all of them.
3. **Drawing.** A ring on the ground round the source's base, radius + base radius (the reach is measured from the base edge), dashed, green-gold for a buff and red for a harm, with the glyph on the ring at the side nearest the camera; 2D board (`Board.kt`), 3D overlay (`drawHdOverlay`, the ground ring code APP-61 or `EyeOverlay` ~696 already use), and the Eye view's ground ring. Hidden while an action plays (as the cover marks are).
4. **Options:** "Show all auras" (off by default) in Options' display group, saved like the other switches (`Settings.kt`), strings in `en.json` and `es.json`.
5. App compile, `:app:testDebugUnitTest`, `python tools/quicktest.py --run`. Commit: `APP: APP-169 aura rings for the selected model, and all of them from Options`.

## Phone test
None new: add to 07's smoke check: "select a Trench Cleric (or a model with a Musical Instrument): its aura shows as a ring; Options > Show all auras shows every one."

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 (secondary account, cloud thread) | 2026-12-21T01:28:00-05:00 | 2026-12-21T01:52:00-05:00 | 0h 24m | b1a9045 | done (Sonnet 5.5, tagged Sonnet); stale check: small drift (the plan named `EyeOverlay` ~696 and the Eye range ring; both as found) |

## Outcome (2026-12-21)

**Intent.** Make auras visible on the table: the rings of the selected or active model's auras and of the auras that reach it, and every aura from an Options switch.

**Applied solution.** `sim/AuraRadius.kt` holds the 14 reaches; the helpers that apply the auras (`GameAttacks.kt`, `GameFactions.kt`, `GameState.nearInstrument`, and `hymnsRadius` for Unholy Hymns and Mounting Madness) read them. `play/Auras.kt` lists the auras on the table (`Auras.of`, one `AuraView` per source, with `reached`, the ids of the models inside it that the rule applies to) and `ViewState.auras` carries them. App: `AuraRings.kt` (`aurasShown`, `auraRings`, colours, glyph badge, 2D drawing), the 2D board (`Board.kt`), `drawHdOverlay` and `EyeOverlay` (`HdBoard.kt`), Options > "Show all auras" (`Settings.showAllAuras`, `ui.options.auras`, en and es). The selected model is the open sheet, else the unit being previewed, else the active model. Rings are hidden while an action plays. Tests: `AurasTest` (every kind: inside 0.1" reached and listed, outside neither, radius equals the helper's; Down projects, Out never; Mounting Madness), `AuraRingsTest` (which rings show, ring radius).

**Differs from the plan.** `AuraView` also carries `reached`, because four auras give no effect icon (Musical Instrument, Unholy Hymns, Lanx, Maddening Buzzing) so "the model has the matching `aura-*` effect" cannot say which ring reaches a model. Added Dread Harmony (Leviathal Chorus), which the engine already applies beside the Lanx and the Buzzing. `reached` follows the rule's own filters (NEW ANTIOCH for Onward, not DEMONIC or BLACK GRAIL for the Lanx).

**Left out.** Passive auras that have no helper of their own and are not in the plan: Path of Righteousness, Daemonium Meridianum, Banner of Desert Wind, Amass Wealth, Horn of Luxuria, A Wretched Chorus (APP-176, finding).

**Phone test.** 07, smoke check step 7.
