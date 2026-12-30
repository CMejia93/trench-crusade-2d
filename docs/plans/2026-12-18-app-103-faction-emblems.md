# APP-103: faction emblems for the force counter (plan)

Written against commit 48b0027 (2026-12-18, Claude Code project, planning conversation). No code changed.

**Lane / model / size:** [CODE] [Sonnet], 1-1.5 h (eight small pictures drawn by a script, then one composable; an APP-63 part, a whole faction of animated figures, takes about one session).

## The finding (APP-80 plan, 2026-12-17)
The app has no faction logos, so APP-80's force counter (`HudForceCounter`, `app/src/main/kotlin/tc/app/HudActionBar.kt` ~115) draws a disc in the faction's colour (`factionColor`) with its initials (`factionInitials`). Logo art per faction (source and licence) was left to Christian.

## Decision taken (planner, 2026-12-18; Christian may overrule)
**Original emblems drawn by our own script, not the game's official logos.** The repo is public on GitHub (`CMejia93/trench-crusade-2d`) and the official faction logos belong to the game's publisher; the books are already kept out of the repo for the same reason. The unit figures (APP-36, APP-63) are drawn by our own Python scripts, so the emblems follow the same way and the same pixel-art look. If Christian later gets permission for official art, only the PNGs change.

## Steps
1. **Script** `tools/sprites/emblems.py` (the APP-63 scripts' helpers, `kit.py` / `layers.py`): one 48 × 48 pixel-art emblem per faction on a transparent ground, light on dark so it reads on the faction disc, a simple shape that says the faction at counter size (about 24 dp). Motifs (each an original drawing, not a copy of any published logo): New Antioch, a trench cross over a barbed-wire line; Trench Pilgrims, a pilgrim's staff and a flail crossed; Sultanate, a crescent over a cog; Court of the Seven-Headed Serpent, a coiled serpent with several heads; Heretic Legions, a horned helm; Heretic Naval Raiders, an anchor with horns; Black Grail, a cracked chalice with a fly; Procession, a leper's bell. Write them to `app/src/main/assets/emblems/<faction-slug>.png` (the same slugs as `assets/sprites/`), and a contact sheet at 4× to `tools/sprites/out/emblems-sheet.png`.
2. **Send the contact sheet to Christian** in the report, and go on without waiting: the emblems are swappable art. His remarks become a finding.
3. **Badge.** `FactionBadge` draws the faction's PNG inside the coloured disc, ringed in the side's colour as today; a faction with no PNG (or none) keeps the initials. Load each PNG once (`remember` per faction, decoded with `BitmapFactory` from the assets as the sprites are) and draw it with `FilterQuality.None` so the pixels stay sharp.
4. Keep `factionInitials` for the fallback and for TalkBack (`contentDescription` = the faction's display name).

## Tests
`HudLayoutTest` (or a new `FactionEmblemTest` in the app tests): every faction in `factionColor` has an emblem asset whose file name matches its slug, and a faction with none falls back to the initials. App compile and app tests; no engine change, so no engine suite beyond what `quicktest.py` asks for. 07: smoke check step 4 already names "both factions' badges"; add "(each faction's emblem)" there; no new phone test.

Commits: `Art: APP-103 faction emblems`, `APP: APP-103 emblems on the force counter`.

## Amendment (2026-12-18, APP-134)
APP-134 (backlog, `docs/plans/2026-12-18-app-130-dice-colours-and-hud-panels.md`) replaces the force counter (`HudForceCounter`) with a scoreboard at the bottom right that keeps `FactionBadge`, one per side's row, and APP-132 moves the badge's side ring from `P.blue` / `P.crimson` to `SideColors`. Step 3 is unchanged (the emblem goes in `FactionBadge`, wherever it is shown); read "force counter" as "scoreboard" when APP-134 is done. 07: the smoke check's step 4 then names the scoreboard; add "(each faction's emblem)" to its badge.

## Amendment (2026-12-30, APP-283)
APP-283 (backlog) turns the scoreboard into a score panel with the two avatars; `FactionBadge` stays there only for a side with no avatar, and in the warbands panel (`HudForces.kt`). Step 3 is unchanged. Do this item after APP-283, and name the warbands panel, not the scoreboard, in 07.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
