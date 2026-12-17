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

## Execution log (APP-88)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|

## Execution log (APP-89)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|

## Execution log (APP-90)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
