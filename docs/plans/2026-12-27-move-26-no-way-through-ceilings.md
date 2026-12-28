# MOVE-26: no way up or down through a ceiling (plan)

Written against f30d53de (main, planning conversation, 2026-12-27). No code changed or run: the causes were read in the code, so step 1 proves each one first.

**Lane, model, size:** [THREAD] [Opus], 2-3 h Active. No gate.
**Order:** before APP-261 (same finding, the drawing half; best in the same thread, a PR each) and before SCENARIOS-37 (its 4,800 games are on a table with two pillboxes). Not beside SIM-65, SIM-66, SCENARIOS-27 or SCENARIOS-28 (AI games) or SCENARIOS-33 and 34 (`TableMesh.kt`).
**Collisions checked (f30d53de):** SCENARIOS-37: pillboxes, ordered. APP-261: `FxPose.kt`, left to it. SCENARIOS-33, 34: `TableMesh.kt`, ordered. SIM-65, SIM-66, SCENARIOS-27, 28: the AI's moves, ordered. RULES-38, MOVE-25 (findings): `GameMovement.kt`, other functions. APP-243 (being built, uncommitted work seen in its worktree: `Board.kt` of the app, `MapBuilder.kt`, `TerrainTiles.kt`), APP-259, APP-260: no shared file. PRs 146 and 147: leftovers. The rest: none.

## Christian's finding (2026-12-27)
"Units traverse vertical scenario elements ignoring if they can get inside (they phase through ceiling for example)."

## The rules (checked in `rules/`, Rulebook)
- p.19, Moving through Openings: a model passes an opening at least half as wide as its base, and may not stop in one narrower than its base.
- p.19, Climbing: up or down a sheer surface to a surface the model can be placed on. p.20, Falling: onto the first flat surface beneath.
- p.25, FLYING: the path is measured "through the air". Nothing lets it pass a roof or a floor.
- p.30: walls of a ruined building are climbed; doors, windows and holes are openings. MOVE-17's rulings 5 and 13 say the same for decks.

## What is wrong
A step up or down through a deck is already refused (`deckBars`, `overhead`, `GameMovement.kt` ~208). These get past it:
- **A. Flights.** `slabBetween` (~622) refuses a flight only between the two levels, and only if a deck lies over every cell of the line. A wall has no deck over it, so from inside a pillbox a FLYING model goes over the wall cell to the roof. From outside to a spot under a roof (both on the ground level) nothing is checked: it lands inside through roof or wall. Used by `flightSearch` and by the flying charge in `chargePlan0`.
- **B. Wide bases.** `overhead` looks at the one cell of the base's centre. A 60 mm base rises through a hole one cell wide between two decks.
- **C. Jumps.** `jumpsFrom` checks room over the gap at the take-off's height. With a higher far side the take-off cell and the gap are not checked at that height, so a model under a deck can jump up through it.
- **D. Doorways.** The stone over a door or window (`lintel`, `TableMesh.kt`) is drawn only. A pillbox's ladder is climbed from its back doorway, straight up through that stone.

## Steps
1. **Failing tests first** (`DeckMoveTest`, a new `CeilingTest` for the pillbox), one for each of A to D. A case that already passes: say so in the Outcome and skip its step.
2. **B: the column.** `overhead(c, h, m)` asks for the whole height risen: half the base (the p.19 opening, radius / 2 round the cell's centre, `Geometry.overlapped`) has no deck between the lower height and the body's top at the higher one. The deck climbed onto does not count, only others and decks over the low cell. Cells with one deck beside them must stay climbable by every base that climbs them now.
3. **C:** in `jumpsFrom`, when the far side is higher than the take-off, `overhead` at the landing height for the take-off and every gap cell.
4. **A: flights go round.** A cell is covered when it is on the ground level with a deck over it. Between two uncovered ends nothing changes. For a covered end the flight goes level under the deck to an uncovered cell beside it, by steps `squeezes` allows (walls stop it; doors and windows are openings), and from there straight through the air:
   - `flightWay(m, from, to): List<Pt>?` gives the corners and the length, the shortest over all exits. Same for both ends covered, or a way that never leaves the deck.
   - `flightSearch` and `chargePlan0` use its length and corners in place of `slabBetween`; `planTo`, `reachAt`, `legLine` and `travelPath` pass them on, so the line drawn, the cost and the walk agree. Rules along the way (Illusions, enemies within 1") follow the corners too.
   - Work out the exits once per search. A table with no decks takes today's path.
5. **D: no stone over a ladder's foot.** Move `opening` from `TableMesh` to `Board` (cells of the ground, worked out once). `lintel` is not drawn over an opening that touches a ladder's cell. Under any other lintel a step of more than 1" up or down onto a deck or wall is refused in `deckBars`. Every building must still pass `TerrainPieces.building`'s own checks, and every deck its ladder.
6. **Forced moves, evades, dives and falls** already ask `deckBars`: one test each for a blow against a wall under a roof and a dive from a roof (they stay outside or on their level).
7. `docs/map-audit-v1.1.md` (deck rules): the four rulings, with pages. `docs/tabletop-movement-v1.1.md`: one line for flights.

## Tests
- A: from inside a pillbox to the roof, and from outside to inside: only by a door, at the longer cost, or out of reach; over a wall between two open spots as before; the flying charge the same.
- B: a 60 mm base in a one-cell hole does not rise, a 32 mm one does. C: no jump up from under a deck. D: the ladder works for 25, 32 and 40 mm, and no lintel is drawn there.
- For each building and table with decks: every deck reached before by a 32 mm walker is still reached.
- `MovementCostOracleTest`, `MasonryWallTest`, `ClimbCostTest`, `EngagedMoveTest`, `PlacesTest`, `PlayableMapTest`, `HumanMoveStressTest` (its time before and after), then `runtests.py --quick --focus` and the slow movement and whole-game classes. Seeded games on tables with decks may shift: new seeds, with the reason.
- App compile (the mesh). One picture of the pillbox's back door.

Commit: `MOVE: MOVE-26 no climb, jump or flight through a ceiling (Rulebook p.19, p.25)`

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
