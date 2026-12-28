# APP-261: climbs take their time, beside the wall and not through it (plan)

Written against f30d53de (main, planning conversation, 2026-12-27). No code changed or run: the cause was read in the code.

**Lane, model, size:** [CODE] [Opus], 1.5-2 h Active. No gate.
**Order:** after MOVE-26 (it gives flights their corners; best in the same thread, a PR each). Not beside APP-39 L3-L5 (`InteractiveSession.kt`, how long actions take).
**Collisions checked (f30d53de):** MOVE-26: flight corners, ordered. APP-39: action times, ordered. APP-36 and APP-146: `TableRenderer.kt`, sprites, other functions. APP-258 (finding, `progress` in `Board.kt` and `HdBoard.kt`): the start of an action, other lines. APP-243, APP-259 and APP-260 (`Board.kt`, `MoveDraw.kt`): no shared file. PRs 146 and 147: leftovers. The rest: none.

## Christian's finding (2026-12-27)
"Climbs are instantaneous, they should use the same speed as the movement action." With MOVE-26's finding: units seem to pass through ceilings.

## What is wrong
- `travelHeight` (`FxPose.kt` ~140) does the whole height within 0.1" of the way over the ground: 3" up in about 0.03 s.
- `travelBase` (`InteractiveSession.kt` ~2531) counts only the way over the ground, so a climb adds no time.
- The height changes when the base's **centre** is at the edge. Half the figure is then under the floor it climbs onto and rises through it.
- A FLYING model's arc ignores a deck over its start or its landing.

## Decisions (Claude's; Christian can change them)
- Up, by climb, ladder or trench wall, and down a ladder: the same speed as that move over the ground (3" up takes as long as 3" walked).
- Jumping or falling down: 3 times that speed. It is a drop, and free in the rules (p.20).
- The AI's moves the same way, at their own pace. The 10" cap stays for the ground; the height is added on top.

## Steps
1. **One profile.** `FxPose.way(board, m: Motion.Travel, mm, heightMm, flying)`: stretches in order, each over the ground or upright, with length and weight (1, or 1/3 for a drop). `along` and `travelHeight` both read place and height from it at the same `t`, so in 2D the token waits at the wall while the 3D figure climbs. A step of 1" or less stays a slope with no extra time. Work it out once per animation, not per frame.
2. **Beside the edge.** The upright stretch stands where the base clears the higher surface: its radius before the edge going up, past it going down; never further back than the stretch's start, and never into the next edge.
3. **Climbing over a thin wall:** up, across the top, down, all from the same profile (the cells are on the path already). A gap jumped keeps its height as now.
4. **Time.** `travelBase` takes the profile's weighted length. `travelInches` stays the way over the ground: the history's inches and APP-183's "nothing left to walk" read it. A part that is only a climb must not count as no way (`still` in `onMotion`).
5. **What follows the clock:** `SoundCues.travel` (no footsteps while upright), the walking bob in `FxPose.pose` (none while upright), `drawTravelFx` (`FxDraw.kt`), `TableRenderer.posed`. Forced moves keep their throw (`forced`), and their drop is quick.
6. **Flights:** level while under a deck, then the arc between MOVE-26's corners.
7. `standHeight` gets the model's height too (`heightMm`), as everywhere else on a table with decks.

## Tests
Failing first, in `TravelPathTest` and `MovePaceTest`:
- 3" walked, 3" climbed, 3" walked: each a third of the time, and the whole as long as 9" walked, for a Move, a Dash and the AI. (Compare at even pace, before `travelEase`.)
- A 3" drop takes a third of a 3" climb. A 1" step adds nothing.
- While its height changes, no part of a 32 mm base reaches more than 0.15" under or over the higher surface when it had room to stand clear.
- Over a 3" wall the figure is never inside it. A flight out of a pillbox never crosses the roof.
- The place never jumps between two frames 1/60 s apart.
- `FxPoseTest`, `GhostScreenTest`, `LargeBaseLevelTest`, `DeckViewTest`, `DiceTimelineTest`, `SoundCuesTest`: numbers that pinned the instant climb change, with the reason in the Outcome.
- App compile, `:app:compileKotlinWasmJs`, `:app:testAndroidHostTest`, CI. Once on the built web page: a ladder, a climb onto a pillbox and off it, a trench wall, in 3D and 2D.
- 07, smoke check step 5: the figure climbs at walking pace beside the wall.

Commit: `APP: APP-261 climbs take as long as walking and stay beside the wall`

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
