# APP-63: animated figures for the Mercenaries and the other factions (plan)

Written against commit 3ba7847 (2026-12-15, Team account). No code changed.

**Lane / model / size:** [THREAD] [Sonnet], one part per faction, each one session of 25-45 min (APP-37, ten New Antioch models, took 23 min active). Parts are independent: run them in the order below, one per session, and mark each done on the 03 line.

## State (3ba7847)
Sheets exist only for `court/` (17 sheets) and `new-antioch/` (10 models). Every other model shows the placeholder. The Scripture Guardian of New Antioch, Sultanate, Pilgrims and Procession uses the Court's sheet through `SpriteRows.kt:66`. Models per faction in `models.json`: Sultanate 25, Procession 14, Trench Pilgrims 13, Heretic Legions 11, Black Grail 10, Naval Raiders 9; New Antioch has 9 without a sheet (the six hired Mercenaries and their variants).

## Process per part (as APP-37, `tools/sprites/README.md`)
One script per faction in `tools/sprites/` (`<faction>96.py`, in the style of `antioch96.py`: one painter, one `LOOKS` entry per model, the weapons a model may carry read from the data), baked to `out96/`, a contact sheet `<faction>-peek.png` sent to Christian with the commit, then copied into `app/src/main/assets/sprites/<faction>/`. Map variant ids to one sheet in `SpriteRows.kt` where the figure is the same (as `mamluk-faris-antioch-*`). Original designs only: no official art copied. `SpriteAtlasTest` must pass; app compile on the PC.

## Parts, in order (most-played first: templates and the factions Christian plays)
- **P1 Mercenaries hired by New Antioch** (6 models + variants): Communicant Anti-Tank Hunter, Combat Biologist, Observer, Witchburner, Mendelist Ammo Monk, Mamluk Faris (polearm and pistol variants share one sheet with weapon layers). The Scripture Guardian keeps the Court sheet unless Christian asks for its own look.
- **P2 Sultanate** (25; the largest: split into two sessions, Iron Wall models first).
- **P3 Heretic Legions** (11) and **P4 Naval Raiders** (9; reuse the Legions painter with a naval palette).
- **P5 Trench Pilgrims** (13). **P6 Procession** (14). **P7 Black Grail** (10).

## Done when
Every model in `models.json` has a sheet or a mapping (`SpriteAtlasTest` gets a check: no model left on the placeholder, with an allow-list that the parts empty).
**Phone:** 07's APP-38 check covers the look; each part adds its faction to that check's list, no new test.

Commits: `Art: APP-63 P<n> <faction> figures`.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| APP-63 P1 (Sonnet) | 2026-12-17T22:00-05:00 | 2026-12-17T22:20-05:00 | ~20m | a92a7d4 | done: 6 sheets in `mercenaries/` (20 model ids map to them via SAME_FIGURE; sister-of-saint-cosmas is not part of P1), quick suite green, slow classes not run (art, a mapping and a test only). Next: P2 Sultanate (Iron Wall first). |
| APP-63 P2 part 1 (Sonnet) | 2026-12-17 | 2026-12-17 | ~25m | see git log | done: 4 sheets in `sultanate/` (Silahdar, Janissary Officer, Sipahi Automaton, Sultanate Sapper; the Sipahi's polearm and pistol loadouts map to its sheet in SAME_FIGURE), new Sultanate weapon drawings and four heads (bork, kulah, clock, wrap) in `sultanate96.py`. Next: P2 part 2, the other 19 Sultanate entries (Yuzbasi and Janissary can reuse the Silahdar and Officer painters; scripture-guardian-sultanate already uses the Court sheet). |
| APP-63 P2 part 2 (Sonnet) | 2026-12-17 | 2026-12-17 | ~50m | see git log | done: 13 new sheets in `sultanate/` (Janissary, Faris, 4 Azeb, Jabirean Alchemist, 2 Assassins with bow/dagger/khanjar rows, Dervish, Takwin Homunculus, and the Lion of Jabir and Brazen Bull on a four-legged rig in `jabir96.py`); Yuzbasi maps to the Silahdar sheet; natural attacks, Trample, Titan Zulfiqar and the Flame Cannon use bare `fight` / `shoot_heavy` rows. Quick suite and the slow classes green, app compile green. Next: P3 Heretic Legions. |
| APP-63 P3 (Sonnet) | 2026-12-17 | 2026-12-17 | ~35m | see git log | done: 9 sheets in `heretic-legions/` (Heretic Trooper, Wretched of the Legions, Anointed Heavy Infantry, Heretic Priest, Death Commando, Chorister, Barbed Wire Banshee, Artillery Witch in `heretic96.py`; the War Wolf on the Pit Locust rig in `wolf96.py`). Six new weapon drawings (silenced pistol, anti-materiel rifle, blasphemous staff, sacrificial blade, Tartarus claws, infernal bomb) plus three heads (horns, wired, witch). The Goetic Warlock and Sin Eater of the Legions already map to the Court sheets. Chainsaw Mouth and Shredding Claws use the bare `fight` row. `SpriteAtlasTest` counts 9 Legions sheets and checks every entry. Next: P4 Naval Raiders (the Legions painter with a naval palette; 9 models, 4 of them Legions look-alikes: Heretic Raider, Anointed Heretic Raider, Drowned Chorister, Abyssal Commando, Sea Hag, naval Wretched). |
| APP-63 P4 (Sonnet) | 2026-12-17 | 2026-12-17 | ~30m | see git log | done: 7 sheets in `naval-raiders/` (Heretic Raider, Wretched, Anointed Heretic Raider, Heretic Captain, Abyssal Commando, Drowned Chorister, Sea Hag in `naval96.py`, on the Legions' painter in sea colours). Five new heads (sou'wester, captain's cap, diver's helm, drowned, hag) and three weapon drawings (boarding axe, hull drill, wrecker's torch); the rest of the Raiders' armoury reuses the Legions' and New Antioch drawings. The Goetic Warlock and Sin Eater of the Raiders already map to the Court sheets. `SpriteAtlasTest` counts 7 Naval sheets and checks every entry. Next: P5 Trench Pilgrims. |
