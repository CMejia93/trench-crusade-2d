# Showing when a model is in cover, and a review of the cover rules (plan)

> Status (2026-12-14, DOCS-6): done (APP-23, bbd3163 (APP-24 phone check in 07)) before `08-solved.md` existed; the write-up is in `docs/fixed-bugs.md`. Kept as history; nothing to run.

Written against commit 93d6698 (2026-12-12). No code changed. Lanes: RULES (review, no change found needed), APP + a small engine API (`play/`).

## 1. Cover rules review (Rulebook V1.1, Markdown copy in `rules/`)
| Rule | Page | Text (short) | Engine (93d6698) | Verdict |
|---|---|---|---|---|
| Cover, Comprehensive | p.19 | COVER from another model if **on or in contact** with a piece **≥ ½" high** and **≥ base width**, lying between them so that it **partially blocks Line of Sight** | `Sight.cover` (contact at `Geometry.CONTACT`, `rises` ≥ `COVER_HEIGHT` 0.5" above the target's feet, `runWidth` across the line of fire ≥ base width, needs at least one clear and one blocked sight line) + `Board.onCover` (standing on a cover obstacle) via `GameState.inCover` | Matches |
| Cover, Core summary | p.10 | Same, without "partially blocks" | — | p.10 is the short version; p.19 governs (Rulebook's own Comprehensive rules). No change. |
| Partial Line of Sight | p.15 | Line of Sight to part of the target but not all of it | 9 body sample rays (`Sight`, tabletop movement P4) | Matches |
| Cover modifier (ranged) | p.21 | -1 DICE if the target is in cover from the attacker | `targetInCover = inCover(...) ‖ coverKeyword(t)` (`GameAttacks.kt:128`) | Matches |
| Defended Obstacle (melee) | p.21 | Same test in melee | same field (rules audit D7) | Matches |
| COVER Keyword | p.25 | The model has the Cover / Defended Obstacle modifiers | `coverKeyword`: Fortify, gear tagged COVER (Heavy Ballistic Shield, Iron Wall Kalkan) | Matches; it does **not** stack with terrain cover (one -1), which is right: both are "the Cover modifier" |
| Dug In (Shovel) | p.41 | Starts the game on Open terrain → COVER until it moves away from its starting position | `GameTurns.kt:14` sets `fortified` on turn 1; cleared on Move/Dash/Charge/Retreat (`GameTurns.kt:384`) and forced moves (`GameMovement.kt:520`) | Matches |
| IGNORE COVER and grants of it | p.26, p.48 (Eyes of the Fly, Light of the World), p.56 (Hunter) | Ignore the modifier | Resolver | Matches (audited earlier) |
| Elevated position | p.21 | +1 DICE at 3" higher (separate modifier) | separate; a shot from high up often sees the whole body, so no partial LoS and no cover, by the 3D rays | Matches the book's intent |
| Smoke | — | Not a terrain piece | `Sight`: smoke hides but gives no cover | Matches |

**Finding: no rule change needed.** Two points worth knowing, not bugs: (a) cover is **per attacker** (in cover from one enemy, in the open
to another); (b) a model in a trench gets cover from the bank only when the bank rises ½" above its feet and blocks part of its body from that
attacker, so a shooter on the lip of the trench can see it whole. Both explain why a fixed "in cover" badge would be wrong.

## 2. What the screen shows today
- SCENARIOS-1 removed the green shields and cover-cell tints from the maps on purpose: cover now comes from pieces and depends on the attacker,
  so a tinted cell was misleading.
- The Cover modifier appears only inside the attack calculation (the odds bar and "How is this calculated?").
- Nothing tells the player, while moving, whether the spot they are moving to is safe.

## 3. Design: per-attacker cover markers (the XCOM pattern)
Turn-based tactics games (XCOM, Phoenix Point, Baldur's Gate 3) show cover **relative to the threat**, at the moment it matters: while choosing
a destination, and while choosing a target. Same here, three places:

**A. Planning a move (the ghost base / pending move).** On the ghost: a shield badge and a line "In cover from 2 of 3 enemies that can see
it". Each enemy that can see the destination gets a small marker over its head: 🛡 (gold) = the destination is in cover from it,
👁 (red) = it sees you in the open. Enemies that cannot see the spot get nothing. Drawn in both the 2D map and the 3D overlay.

**B. Aiming an attack (an armed attack card).** On the target: 🛡 when it is in cover from the attacker (or has the COVER Keyword), and the
odds bar gets a chip "Cover -1 DICE" (or "Cover ignored: IGNORE COVER"). The modifier is already in `Option.stats`/`explain`; this only makes it
visible without opening the calculation.

**C. A unit is active (yours or the AI's).** Every enemy of the active model that it can see gets the 🛡 / 👁 marker relative to it. During
an AI Activation that means your own models show whether they are in cover from the model that is acting. Off when no one is active.
**[decide]** C on by default, or behind Options > In a match > "Show cover from the active model" (recommended: on, with the option).

Also: the side panel's unit card (or the HUD of the contextual-info plan) shows "COVER (Fortify)", "COVER (Dug In)", "COVER (Kalkan)" when the
COVER Keyword applies, since that one is not directional.

## 4. Engine API (`play/`, no rule change)
```kotlin
data class CoverMark(val enemyId: Int, val sees: Boolean, val inCover: Boolean, val keyword: Boolean /* COVER Keyword, not terrain */)
fun InteractiveSession.coverFrom(modelId: Int, at: Pos? = null): List<CoverMark>   // enemies of modelId; `at` = a destination being planned
fun InteractiveSession.coverAgainst(attackerId: Int): Map<Int, CoverMark>             // for C: each enemy of the attacker it can see
```
- Uses `GameState.hasLos` / `sees` and `inCover(a, t, aPos, tPos)` with `tPos = at`, as the AI already does when it scores destinations; and
  `coverKeyword(t)` (a planned move clears Fortify/Dug In, so `keyword = false` when `at != null && at != pos`).
- Computed only while the game thread waits at a prompt (like `preview`), or with the snapshot. Cost: at most ~10 enemies × `Sight.coverCached`;
  A recomputes when the ghost settles on a new cell, not every drag frame.
- Put the markers in `PendingMove`/`DragSnap` for A, in `Option` for B (a `cover: Boolean` next to `stats`), and in `ViewState` for C
  (`coverMarks: Map<Int, CoverMark>`, only when someone is active).

## 5. Tests (engine)
- `CoverViewTest`: (1) a 25mm model behind a 1" wide, 1" high wall, enemy in front → `inCover = true`; enemy beside the wall's end with full
  view → `sees = true, inCover = false`; (2) a destination behind the wall while the model stands in the open → `coverFrom(at = …)` says cover,
  `coverFrom()` says not; (3) Fortify gives `keyword = true` for the current position and `false` for a planned destination; (4) the session's
  marker equals the Resolver's `targetInCover` for the same pair (no second rule: the same function). Cite p.19, p.21, p.25, p.41.
- PC app compile. Phone check.

## 6. Size
Engine API and tests: half a day. App markers A + B: half a day. C: 2 hours. `[CODE]` for the engine part, then `[CODE]` for the app part.
If the contextual-info HUD plan (`2026-12-12-contextual-unit-hud.md`) is done first, the markers draw in its layer.

## Proposed backlog items
- **SIM-11** [CODE] (also APP): `InteractiveSession.coverFrom` / `coverAgainst` + `CoverViewTest` (no rule change; cover rules reviewed
  2026-12-12, all match p.19/p.21/p.25/p.41): `docs/plans/2026-12-12-cover-indicator.md`.
- **APP-23** [CODE] (after SIM-11): cover markers while planning a move (ghost + enemy markers), on attack targets (🛡 + "Cover -1 DICE" chip),
  and relative to the active model (Options toggle); COVER Keyword source on the unit card.
- **APP-24** [PHONE]: check the cover markers in 2D and 3D.

## Amendment (2026-12-17, code)
**Recommended model:** [Sonnet]. Christian (2026-12-17): every plan states the model to start it with; the plan was done before model tags existed (2026-12-14); this tag is set now by the 01 rule ("Every backlog item has a model tag"), for reference.
