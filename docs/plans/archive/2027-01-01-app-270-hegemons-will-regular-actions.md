# APP-270: Hegemon's Will through the regular target row

Written against d8d4cf18. **Model:** [Opus]. **Size:** about 1 to 1.5 hours, one commit for the engine and one for the app. **Order:** after RULES-42.

**Collisions checked (d8d4cf18):** RULES-42 (being built on the laptop, not merged): `Sidebar.kt`, `InteractiveSession.kt`, `Protocol.kt`, `MatchRecord.kt`, `Ai.kt`, `GameAttacks.kt`, `GamePreviews.kt`, `GameRolls.kt`, `HudLayoutTest.kt`, both catalogs; ordered after it. RULES-39 (backlog): `GameTurns.kt`, another function (`legalActions`' charge offer; here `openActions`); ordered, either first, never side by side. APP-277, APP-290: no shared function (`GameSpecials.kt` is in both this and APP-290: other functions). Open PRs 147 (APP-167) and 146 (APP-164): old, they rebase on the others.

## Why
Dirge of the Lost Hegemon p.17: the caster removes INFECTION MARKERS from enemies and for each one a Bereaved within 18" carries out one Command: a charge move, a Fight ACTION, a Move (no Charge, no Retreat) or a Shoot ACTION; at most one Command a Turn for each Bereaved. `GameSpecials.commands` (~557) lists every target and weapon as an entry of its own, so the player's sheet is long, a shot has no point targets or modes, a Charge no dive or route over obstacles, and a Fight no Off-Hand attack. APP-269 solved this for Slavemaster (`docs/plans/archive/2026-12-29-app-269-slavemaster-regular-actions.md`, steps 1 to 8): do the same here.

## Steps, commit 1: engine
1. `enum class Command` gets `CHARGE`. In `openActions` (`GameTurns.kt`) a model under it has only its `Charge` entries (dive, rough and second target included) and `End`. `commanded` (`GameSpecials.kt` ~604) ends after the charge move: no free Fight follows, since the Command is the charge move only.
2. `commands(m)`: for a human seat (`multiStep`) one bare entry for each Command with something to do: `move`, `charge`, `fight`, `shoot` (for `shoot` read `legalActions(points = true)`), as Slavemaster's offer does (~1049). For the AI the entries stay as they are today, so its games do not change.
3. `command(...)`: **the marker comes off first**, as the book says. For a human with more than one enemy to take it from, ask with a `ChoiceCard` through `choosers[side]?.choose` (each enemy's name and its number of markers; the default is today's pick, the cheapest). With one enemy, or for the AI, as today, the AI's still sparing the Command's own target. Then a bare word runs `commanded(m, f, Command.X, "Hegemon's Will", rng)`; an entry with a target goes on as today, so old saved matches play.
4. A Command ended with no step taken still costs its marker and the Bereaved's Command of the Turn. The button's confirmation says so only if Slavemaster's does.
5. `castLabel` (~121), `castAttack` and `castArea` (`GamePreviews.kt`): the bare `charge` (the other three words are there since APP-269). New texts in `en.json` and `es.json`, in key order.
6. `PROTOCOL`: the next number, with its line in `Protocol.kt` and the old one in `MatchRecord.READS`.

## Steps, commit 2: app
1. `GameScreen.kt` (~593, where a `PickAction` with a command opens its row): CHARGE opens the target row with the charges.
2. `HudActionBar.kt` (~125-132): with CHARGE, ⓘ, Charge, the roll boosts and "Done". The line "Hegemon's Will: the Bereaved charges" goes where the other Commands' line is.

## Tests
- `BlackGrailRulesTest` (beside 110-132 and 307-312): for a human seat each Bereaved has at most four entries; the marker is off before the first step; the card lists every infected enemy and the chosen one loses the marker; a commanded Charge ends with no Fight; a commanded Fight offers the Off-Hand attack; a second Command to the same Bereaved in the Turn is not offered; the AI's list is the same as before.
- `SavedMatchTest` stays green. App: the Slavemaster bar test extended with CHARGE.
- Run: `runtests.py --quick --focus`, the app compile, `:app:testAndroidHostTest`, CI. Look once at the web page: a commanded Charge and a commanded Shoot.

**07:** add a step to the Slavemaster phone test if it is still open there; no new test otherwise.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | Jan 1 9:02 PM | 10:10 PM | 1h 8m | 79adeffb, 43718691, 5ca68a0e, 8c8a05a2 | done |

**Resolved:** Jan 1 10:10 PM Lima; **Active:** 1h 8m.

## Outcome (2027-01-01)
**Intent:** Hegemon's Will is ordered as Slavemaster is: pick the Bereaved, pick the Command, then play it as a regular ACTION; you choose whose Infection Marker comes off.

**Applied solution:** engine: `Command.CHARGE` (`openActions` gives only the charges, and no Fight follows), one entry per Command for a human seat in `commands`, and the marker question in `command` (`card.specials.command_marker`), asked before the first step when more than one enemy is infected; the suggestion is the cheapest one, as before. The AI's list and its games are unchanged. `PROTOCOL` 47. App: a commanded Charge opens the target row with its charges, with its own title line.

**Different from the plan:** the Commands have short names in the narrow row ("Hegemon's Will: charge"; the row's head names the Bereaved), since the full sentence was cut off; and an order that is the only one open now says which one it is, for Slavemaster too (`wayName` in `HudTargets.kt`). `stale check`: small drift only.

**Tests:** five in `BlackGrailRulesTest`, two in `TargetRowTest`, `SavedMatchTest` to 46.

**Checked on the built web page (2D, Spanish):** a commanded Charge and a commanded Shoot, each from the cast to the caster going on.

**Left out:** spell names still in English in the target row: APP-296 (finding). **Phone test:** RULES-36, step 3.
