# APP-85, APP-88, APP-89, APP-90: compact action bar, notifications at the bottom (plan)

Written against commit 3fbf1b8 (2026-12-17, Team account). No code changed.

**Lane / model / size:** all [CODE] [Sonnet], 1.5-2.5 h together. After the APP-80 plan (APP-86 takes ☰ out of the bar and APP-84 gives the slide helper): ordered, not locked.

**Decided (Christian, 2026-12-17, Match screen review):**
- Action bar centred, more compact, with a button for the status panel. Order: **Status panel, Dash, Charge / Retreat, Spells / Abilities, Attacks, End turn.**
- The action bar cannot be opened while an animation or action plays, or while a notification shows.
- Notifications at the bottom of the screen, only for every enemy action and, for the player, events that end a unit's Activation (Out of Action, failed Dash, no actions left, …). Every other player event goes only to the log. The "activation ended" message loses its timer bar.
- Each notification has an icon for its type (shoot, fight, spell, healed, buffed, debuffed, …).

**Readings taken (tell Christian):** the Move button goes: the move cells show by default and Dash is a toggle (on: Dash cells; off: Move cells). "Charge / Retreat" is one slot: Charge when not engaged, Retreat when engaged (both if a rule allows both). "Attacks" is one button for Shoot and Fight (it opens the list of both when both exist). The Faithful Followers switch (SIM-3) stays, after Spells.

## Today (3fbf1b8)
`HudActionBar` (`HudActionBar.kt` ~49-90): 👣 Move, ⚡ Dash, one button per `ActCat`, switch, ⓘ, ☰, End; a scrolling row (a FlowRow in portrait). Messages: `EndToast` (`InfoUi.kt` ~152) in the top-centre column (APP-74), with a timer bar; the opponent's caption at the bottom centre (`Board.kt` ~1016, `HdBoard.kt` ~329). `HudPlacement.rollAnchor` keeps the roll strip off the reserved rectangles.

## Steps
1. **APP-85** Rebuild the button list in the new order; centred (`Alignment.BottomCenter`), min height 40dp, horizontal padding 6dp, icon + short label; ⓘ first opens the status panel (`onInfo`); no scroll in landscape (it fits), FlowRow kept for portrait.
2. **APP-88** The bar (and the target card) shows only when no Fx is playing (`play == null` and `diceLeft(...) == 0`) and no notification is on screen; it slides in when they end (APP-84's helper).
3. **APP-89** One notification area at the bottom centre, above the action bar's place (`hudRect("hud-note")`, reserved for the roll strip, so the strip takes the top centre). It shows: every AI Fx caption (today's opponent caption moves in) and the player's `EndNote`s. The player's other notes (tap notes, legend lines that report events) go to the log only. `EndToast` without its timer bar; it stays until the next action or a tap.
4. **APP-90** `noteIcon(kind)`: a pure function from the Fx motion or EndNote reason to an icon (🎯 shoot, ⚔ fight, ✨ spell, ✚ healed, ▲ buffed, ▼ debuffed, ☠ Out of Action, ⬇ Down, ⚡✕ failed Dash, ⌛ no actions left, ➜ move); unknown kinds get a neutral dot.

## Tests
`HudLayoutTest`: the centred bar never meets the force counter (APP-80) or the notification area. A unit test of `noteIcon` for each kind and of the filter (which events become notifications). App compile and app tests; the quick suite. 07: smoke check step for an Activation says where the bar and the messages are.

Commits: one per ID.

## Amendment (2026-12-17, APP-85)
Christian confirmed the readings (2026-12-17): the Move button goes (move cells by default, Dash a toggle). The other readings of this plan stand as written.

## Execution log (APP-85)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-17T19:51:14-05:00 | 2026-12-17T19:53:38-05:00 | 2m | 0d4d50f | done (Opus, tagged Sonnet); stale check: small drift (APP-80 plan done first, as ordered) |

Started 2026-12-17T19:51:14-05:00 · Resolved 2026-12-17T19:53:38-05:00 · Elapsed 2m · Active 2m

## Execution log (APP-88)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-17T19:53:38-05:00 | 2026-12-17T19:59:43-05:00 | 6m | 74bb0aa | done (Opus, tagged Sonnet) |

Started 2026-12-17T19:53:38-05:00 · Resolved 2026-12-17T19:59:43-05:00 · Elapsed 6m · Active 6m

## Execution log (APP-89)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-17T19:59:43-05:00 | 2026-12-17T20:21:30-05:00 | 22m | b17b329 | done (Opus, tagged Sonnet); one commit with APP-90 |

Started 2026-12-17T19:59:43-05:00 · Resolved 2026-12-17T20:21:30-05:00 · Elapsed 22m · Active 22m

## Execution log (APP-90)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-17T19:59:43-05:00 | 2026-12-17T20:21:30-05:00 | 22m | b17b329 | done (Opus, tagged Sonnet); one commit with APP-89; engine quick suite, slow classes, push and docs close-out for all four |

Started 2026-12-17T19:59:43-05:00 · Resolved 2026-12-17T20:21:30-05:00 · Elapsed 22m · Active 22m

## Outcome (2026-12-17)
**Intent.** Christian's Match screen review: a centred, compact action bar in a fixed order, kept away while anything plays, and notifications at the bottom only for what the opponent does and what ends an Activation, each with an icon.

**Applied solution** (run by Opus though tagged Sonnet; 57 app tests, the engine quick suite and the slow classes green):
- APP-85 (0d4d50f): `barButtons` (`HudActionBar.kt`, pure, testable) gives the bar's buttons in the order ⓘ status panel, ⚡ Dash, Charge / Retreat, Spells (✦ Act), Attacks, the Faithful Followers switch, ✔ End. No Move button: the move cells show by default and ⚡ is a toggle. Charge and Retreat share the slot (Retreat shows the Retreat cells, selected while they are the ones shown). Attacks counts Shoot and Fight together and opens that list, or the panel's own list with both. Buttons 40 dp high, 6 dp padding. The bar is centred in the room left of the force counter in landscape (APP-80) and across the bottom in portrait (still a FlowRow); it keeps its scroll as a fallback. New texts `ui.hud.attacks`, `ui.hud.retreat`.
- APP-88 (74bb0aa): the bar and the target card show only when no animation plays, no Success Roll's dice are rolling (a failed Dash has no animation: `diceRolling`, one wait to when its dice land) and no end-of-Activation note shows; they slide back in after. **Added:** when they come back, a roll strip already in their place moves (the bar and card rectangles now count as messages for the strip, as the calculation bars and caption did, APP-74).
- APP-89, APP-90 (b17b329, one commit: both live in `Notes.kt`): the end of an Activation (either side's, with its reason) shows at the bottom centre above the bar's place (`hud-note`, reserved for the roll strip and the model sheet), without its timer bar, until the next action plays, your next Activation starts or a tap. `Notes.caption`: only the opponent's actions while you watch and reactions during your turn get a caption; your own actions show on the map and in the log. `Notes.icon` gives 🎯 shoot, ⚔ fight, ✨ spell, ✚ healed, ▲ buffed, ▼ debuffed, ➜ move, ☠ Out of Action, ⬇ Down, ⚡✕ failed Risky roll, ⌛ no ACTIONS left, ✔ chosen, ↻ RELOAD, • anything else. The `ui.info.tap` text went with the timer bar. **Differs from the plan:** the opponent's caption is not moved into a new area: it was already drawn at the bottom centre by both boards and never shows together with an end note (an action clears the note), so both now form the bottom notification place. The player's tap notes already showed only in the game panel's footer, never on the map, so nothing moved to the log.

Tests: `HudLayoutTest.actionBarIsCentredAndInOrder` (640 × 360: order, no Move button, centred left of the counter, no overlaps, the bar waits for the dice), `hud-note` added to the overlap checks; `NotesTest` (every icon, which actions get a caption).

**Left out.** Nothing.

**Phone test.** Smoke check steps 4, 14 and 15 reworded (07).
