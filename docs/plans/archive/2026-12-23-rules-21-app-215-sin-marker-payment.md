# RULES-21, APP-215: who can pay for a Goetic Spell, and why one cannot be cast (plan)

Written against 0026d0c (main, 2026-12-23, the planner). No code changed.

**Lane, model, size:** one thread, [CODE] [Sonnet], about 60 min. RULES-21 first.

## Christian's findings (2026-12-23)
- A Pride Hunter of the Left-Hand Path moved, a Hell Knight had 2 Sin Markers, and Left-Hand Path could not be cast.
- "Sin markers are not being shared among units, goetic spells should be able to be paid with any available friendly units sin markers (refer to the rules)".

## The rules (Court of the Seven-Headed Serpent, V1.1)
- p.6, Goetic Powers: Sin Markers can be removed "from any friendly models that have the DEMONIC Keyword", anywhere, from more than one model. The app does this (`spellUnits`, `payBlood`, `GameFactions.kt` ~406-455).
- p.17, Non Pavebo: "when a model in a High Cathedra of Pride Warband casts a spell, it cannot spend SIN MARKERS next to other friendly models that have any Goetic Powers to do so."
- p.12: "A Hell Knight has the Blood Magic Goetic Spell". So in Pride a Hell Knight's markers never pay for the Hunter; in every other Court warband they do.

## What is wrong
- **RULES-21.** `spellUnits` tests `PowerClass.boughtGoetic`, which leaves out powers a model always has (INNATE). So a Pride Hell Knight with only Blood Magic can pay for others, and so can a Sorcerer with only Burning Inferno, a Hunter and a Goetic Warlock. The book says "any Goetic Powers". A Hell Knight that bought a power is refused, rightly: likely Christian's case, not confirmed (the message does not say what the Hell Knight had). If step 1 shows a plain one refused, that is a second bug: fix it here.
- **APP-215.** The app never says why. The spell is just not there.

## RULES-21
1. Failing tests (`PrideTest`, beside "a spell cannot be paid with the markers of another friend that has a Goetic Power"): in Pride a plain Hell Knight, a plain Sorcerer and a Hunter offer 0 to another caster and all of theirs to themselves; a Yoke Fiend and a Praetor with no power pay. In a Court warband without Non Pavebo, a Hunter that has moved is offered Left-Hand Path with 2 markers on a plain Hell Knight, and with 1 on each of two models; casting takes them.
2. `GameFactions.kt` ~415: `PowerClass.has(data.rules[it]?.tags, PowerClass.GOETIC)` in place of `boughtGoetic`. `boughtGoetic` stays for the Builder.
3. The AI reads the same function. Run the Pride and Court classes only.

## APP-215
4. Engine: `GameState.castBlocked(m)`: for each spell the active model has and cannot cast now, one reason: not enough Sin Markers ("needs 2, 0 can pay"), with the friends whose markers Non Pavebo locks named; already cast this Activation; Left-Hand Path before a Move or Dash, or after a Charge; no target or place in reach. It reads the same conditions as `castOptions`: a test checks that a spell is in exactly one of the two for every Court model.
5. App: `Prompt.PickAction` carries them. The Act row (`HudTargets.kt`) shows them after the castable ones, greyed, with the cost; a tap shows the reason in the row's note. The Act button shows with only blocked spells too, greyed. A model with no spells sees no change.
6. The Prompt field has a default, so saved and online matches still read. Reasons in English and Spanish.
7. Tests: `TargetRowTest` (greyed spell, its note, no ✔), `HudLayoutTest`, `NoHardcodedUiTextTest`.

07, smoke step 8b: one clause on the greyed spell. No phone test.

Commits: `RULES: RULES-21 Non Pavebo counts every Goetic Power`, `APP: APP-215 why a spell cannot be cast`.

## Execution log (RULES-21)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-23 12:43 AM | 2026-12-23 2:45 AM Lima | 2h 2m (mostly CI waits) | PR #214, squashed beade12 | done |

## Execution log (APP-215)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-23 12:43 AM | 2026-12-23 2:45 AM Lima | 2h 2m (mostly CI waits) | PR #214, squashed beade12 | done |

## Outcome (2026-12-23, PR #214)
- **RULES-21:** `spellUnits` locks the markers of any other friend with a `CLASS:GOETIC` power, innate ones included, in a Pride warband. Tests: two in `PrideTest`, and Left-Hand Path paid from one or two Hell Knights (`SinPaymentTest`), which passes: a plain Hell Knight is not refused outside Pride, so no second bug showed.
- **APP-215:** `GameState.castBlocked` gives one reason per spell that cannot be cast; `Prompt.PickAction.blockedCasts` carries them (last field, default empty), and the tactical HUD's Act row shows them greyed. The game panel's and PC layout's spell list is unchanged.
- **Christian's case** (Hunter moved, a Hell Knight with 2 Sin Markers) is most likely a Pride Hell Knight that had bought a power; not confirmed. The app now says which friends are locked.
- Stale check: small drift (the plan's line numbers). Tests ran only in CI (cloud thread, no local Gradle).
