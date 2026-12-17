# MOVE-12: moves from spells and abilities chosen on the map, in purple (plan)

Written against commit 3fbf1b8 (2026-12-17, Team account). No code changed.

**Lane / model / size:** [CODE] [Opus], 1-2 h (engine options plus one overlay kind in both views).

**Decided (Christian, 2026-12-17, Match screen review):** an ability that moves a model (for example Left-Hand Path) uses the legal-movement overlay instead of buttons, in purple / grape so it reads as not a Move or Dash.

## Today (3fbf1b8)
`GameSpecials.kt` ~833 (Left-Hand Path) and ~843 (Goetic Portal) sample at most 6 destination cells and offer each as its own `Action.Cast(spell, -1, c, "x,y")`, so the player sees up to six buttons. Cell prompts that already use the map: `Prompt.ChooseCell`, `PuppetMove`, `EvadeWhere` (`GameScreen.kt` ~441-465, `Overlay.MOVE`).

## Steps
1. List every spell or ability that offers destination cells as Cast options: `tools/grep.sh -n 'Action.Cast(spell, -1, c, "\${' -- engine/src/main/kotlin` (Left-Hand Path, Goetic Portal, and any other).
2. Engine: for a human player, offer one Cast per spell (and per carried enemy for Goetic Portal) with `CastView.cells`: every legal destination (the same filter, no sampling). Casting it asks for the cell through a `ChooseCell`-like step (`Prompt.SpellMove(caster, spell, cells)`), answered with the cell. The AI keeps its sampled options.
3. App: `Overlay.SPELL_MOVE`, drawn in grape (`P.grape`, new in `Theme.kt`) in 2D and 3D with the same region style as Move; tap a cell (or drag the ghost) to cast.

## Tests
`SpellMoveTest` (new): Left-Hand Path's cells equal the rule's filter (cite the spell's book and page), the cast lands on the chosen cell; Goetic Portal the same with a carried enemy. `CourtTest`/Heretic classes as touched, the quick suite and the slow classes. App compile and app tests. 07: no new test.

Commit: `MOVE: MOVE-12 spell moves chosen on the map`.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
