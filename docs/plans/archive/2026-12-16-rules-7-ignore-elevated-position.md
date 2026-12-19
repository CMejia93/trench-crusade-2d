# RULES-7: IGNORE ELEVATED POSITION on the Infernal Bomb and the Gas Bombs (plan)

Written against commit 3de5fee (2026-12-16, Team account). No code changed.

**Lane / model / size:** [CODE] [Sonnet], 25-40 min (one effect stat, two call sites, data for two weapons, one test).

## The rule (checked)
- Infernal Bomb: Heretic Legions p.12 (`Heretic-Legions-Compendium.md` line ~429: BLAST 3", IGNORE COVER, IGNORE ELEVATED POSITION, IGNORE LONG RANGE, ...) and Naval Raiders p.34 (line ~556). Gas Bombs: Heretic Legions p.16 (the copy cuts the Keyword to "IGNORE ELEVATED"; `item-info.json` already lists "Ignore Elevated Position" for both).
- The Rulebook has no entry for this Keyword (searched the V1.1 text: only "Elevated position (+1 DICE)", Rulebook p.21: +1 DICE when the attacker is at least 3" higher than the target, measured base to base). Its meaning is its name: the attack does not get the Elevated Position modifier. Like IGNORE COVER and IGNORE LONG RANGE, it only removes a modifier.

## What the engine does (3de5fee)
- `weapons.json` `infernal-bomb` (~2652) and `gas-bombs` (~2719) have `IGNORE_COVER` and `IGNORE_LONG_RANGE` effects, nothing for elevation.
- The +1 DICE is added in two places: `GameAttacks.kt` `attackContext` (~158-161, with Marksmanship of the Iron Wall's +2) and `GamePreviews.kt` `pointContext` (~196-199). `GameTurns.kt` `gazeParts` (~125) is the Necrotic Gaze only; leave it.
- `Stat` is an enum in `data/Defs.kt` (~14).

## Steps
1. Add `IGNORE_ELEVATED` to `Stat` in `Defs.kt`.
2. `weapons.json`: add `{"stat": "IGNORE_ELEVATED"}` to both weapons' `effects`, by script in the round-trip format (01 "Data"); check `git diff --stat`.
3. In `attackContext` and `pointContext`, skip the elevated line when the weapon has the effect (`w.effects.any { it.stat == Stat.IGNORE_ELEVATED }`, or the helper the code already uses for IGNORE_COVER). Show nothing for it in the breakdown, as IGNORE COVER does when the target is not in cover; or, if the breakdown already prints "ignored" lines for IGNORE COVER, print the same kind of line here with a new `Tr.t` key (EN and ES).
4. Check that the Keyword now counts as simulated: the info panel must not get a "not simulated" label for it, and `NotSimulatedLabelsTest` / `ModelProfileTest` stay green.
5. Regenerate the calculator pages (`python tools/build_calculator.py`) in the same commit, and run `node tools/test_engine_js.cjs` (the JS port must tolerate the new stat name; if it fails on an unknown stat, make it ignore unknown stats).

## Tests
Add to `InfernalBombTest` (Heretic Legions p.12): an Artillery Witch 3" above a target gets no Elevated Position DICE with the Infernal Bomb or the Gas Bombs (the attack context's dice equal those of the same shot from level ground), while a rifle from the same spot still gets +1; the same for a point shot (`pointContext`). Quick suite and slow classes before delivering.

Commit: `RULES: RULES-7 IGNORE ELEVATED POSITION on the Infernal Bomb and Gas Bombs (Heretic Legions p.12)`.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-16T13:43:13-05:00 | 2026-12-16T13:57:15-05:00 | 14m | 425eeef | stale check: small drift; done (Opus, tagged Sonnet) |

Started 2026-12-16T13:43:13-05:00 · Resolved 2026-12-16T13:57:15-05:00 · Elapsed 14m · Active 14m (mostly test runs)

## Outcome (2026-12-16)
**Intent.** The Infernal Bomb and the Gas Bombs have IGNORE ELEVATED POSITION, so a shooter 3" or more above its target gets no DICE for it.

**Applied solution** (425eeef).
- `Stat.IGNORE_ELEVATED` on both weapons in `weapons.json`; `attackContext` and `pointContext` leave out the Elevated Position DICE (`ignoresElevated` in `GameAttacks.kt`).
- The roll's breakdown says "Elevated position ignored" in English and Spanish, as it does for Cover and Long Range (`AttackContext.elevatedIgnored`).
- Calculator pages regenerated; `web/engine.js` needed no change.
- Test: `InfernalBombTest`, the Artillery Witch with each weapon and the Sea Hag, at a model and at a point, with a Bolt-Action Rifle as the control. Quick suite, slow classes and the JS check green.

**Differs from the plan.** Run on Opus (tagged Sonnet), because it followed SIM-29 in the same thread.

**Left out.** Nothing.

**Phone test:** none.
