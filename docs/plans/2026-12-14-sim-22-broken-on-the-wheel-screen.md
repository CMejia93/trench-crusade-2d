# SIM-22: a screen for the human player's Broken on the Wheel choice

Written against commit 5ea5428 (Team account, read in a clone of the PC bundle). No code changed.

**Finding.** SIM-22 [CODE] (06): Broken on the Wheel (Anchorite Shrine, Trench Pilgrims p.12; Procession p.26) is simulated (SIM-2 batch 6), but a human side gets the AI's rule (break the cheapest Ecclesiastic Prisoner, never a Pilgrim). The hook exists: `AltarHooks.breakOnWheel(g, shrine, options)` in `sim/Deployment.kt:24`, called from `Deployment.run` (line 230) before deployment.

**Gate: cleared (Christian, 2026-12-14):** the card is approved, and D1 is yes (ask it, and the Pain Engine question, with automatic deployment too). The question was: "SIM-22 adds a pre-deployment card for the Anchorite Shrine: pick which Pilgrim, Leper-Pilgrim or Ecclesiastic Prisoner to break on the wheel, or none. OK to build it?" D1 below records the decision.

## What is there today
- `wheelVictims(shrine)` (GameFactions.kt:164) lists the legal victims; `aiWheelVictim` picks; `breakOnWheel(shrine, victim)` applies it.
- `InteractiveSession.start()` (line 485) builds an `AltarHooks` object only when `manualDeploy` is on, and does not override `breakOnWheel`, so the default (the AI's rule) runs for the human.
- The Altar of Torment's pre-deployment choices are the model to copy: `Prompt.PainEngine` (InteractiveSession.kt:344), answered by `painEngine(yes)`, drawn by `AltarPrompts` in `Sidebar.kt` (line 1270), dispatched at Sidebar.kt:676, status line at Sidebar.kt:897.

## Steps
1. **Engine prompt.** `Prompt.BreakOnWheel(val shrine: ModelState, val options: List<ModelState>, val suggested: ModelState?)` (suggested = `aiWheelVictim(options)`). Answer: `InteractiveSession.breakOnWheel(id: Int?)`, which sends the model id or -1 (an `Int`, so the step record replays it the same way `mercurialBlade(i)` does; a `ModelState` answer would be recorded as a `PickedModel` and confused with a model pick). In the hooks object: `override fun breakOnWheel(g, shrine, options) = (ask(Prompt.BreakOnWheel(shrine, options, g.aiWheelVictim(options))) { it is Int && (it == -1 || options.any { o -> o.id == it }) } as Int).let { id -> options.firstOrNull { it.id == id } }`. Not an undo point (as the Pain Engine), so Undo after the first deployment replays the choice.
2. **D1: automatic deployment.** Today the hooks object, and so every Altar and Wheel question, exists only with manual deployment. The wheel is a warband choice, not a placement, so it is asked in both modes (decided): build the hooks object always, and keep `place`, `rapidRedeploy` and `redeploy` on the AI when `manualDeploy` is off. Whether the Pain Engine question follows the same rule is part of D1 (decided: yes, it is the same kind of choice).
3. **Card** in `AltarPrompts` (Sidebar.kt): header "BROKEN ON THE WHEEL"; one paragraph from the rule: the chosen model leaves the warband for the game (not a casualty); while it is on the wheel the Shrine has Armour 0, no TOUGH or NEGATE SHRAPNEL, and treats Down as a Minor Hit; its first Out of Action becomes No Effect and gives the Shrine its Armour -3 and TOUGH back. Then one row per option (name, cost in ducats), the AI's pick marked "suggested", and a last row "Break no one". Add the prompt to the dispatcher (line 676) and a status line ("Broken on the Wheel: choose the victim") next to the Pain Engine one (line 897). The tactical HUD drawer opens on it as on the other pre-deployment cards.
4. **Tests.** `play/BrokenOnTheWheelPromptTest` (cite Trench Pilgrims p.12 and Procession p.26): a Pilgrims warband with a Shrine, a Pilgrim and a Prisoner, manual deployment: answering the Pilgrim's id breaks the Pilgrim (status OUT, `freed`, Shrine key has `on-the-wheel`); answering -1 breaks no one; an Undo after the first deployment keeps the choice; with D1, the card is also asked with automatic deployment. Six driver tests answer every prompt with a `when` and hang on an unknown one: add `is Prompt.BreakOnWheel -> s.breakOnWheel(null)` to `BloodWindowPromptTest`, `ChargeWrapPromptTest`, `ReactionFxTest`, `SessionTest`, `SessionTimingTest`, `SkirmisherPromptTest`.
5. Quick suite, slow classes, app compile; phone test in 07 (start a hot-seat or AI game with a Trench Pilgrims template that has an Anchorite Shrine; Expect the card before deployment, the chosen model missing from the deployment list, the Shrine's sheet showing Armour 0).

**Files:** `play/InteractiveSession.kt`, `app/.../Sidebar.kt`, the new test and the six driver tests. Not `GameFactions.kt` (it has uncommitted PC changes at 5ea5428; nothing here needs it).
**Size:** 2-3 h, `[CODE]`.

## Proposed backlog item
- **SIM-22** [CODE] (card approved, D1 yes, 2026-12-14): pre-deployment card for Broken on the Wheel; `Prompt.BreakOnWheel`, `breakOnWheel(id)`, `BrokenOnTheWheelPromptTest`. Plan: this file.

## Amendment (2026-12-17, code)
**Recommended model:** [Opus]. Christian (2026-12-17): every plan states the model to start it with; the tag its 08 entry records; the plan is done, so this is for reference.

## Execution log (SIM-22)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-14T23:34:28-05:00 | 2026-12-14T23:58:55-05:00 | 24m | ed9a6d7 | done |

Started 2026-12-14T23:34:28-05:00 · Resolved 2026-12-14T23:58:55-05:00 · Elapsed 24m · Active 24m

## Outcome (2026-12-14): SIM-22
- **Intent:** the player, not the AI's rule, decides who is broken on the Anchorite Shrine's wheel before deployment (Trench Pilgrims p.12, Procession p.26).
- **Applied solution (ed9a6d7):** `Prompt.BreakOnWheel` and `InteractiveSession.breakOnWheel(id)`; a card in `AltarPrompts` with the rule, a row per model with its cost, the AI's pick marked suggested, and Break no one. `Deployment.run` has a `choiceSide`, the side asked the warband choices, so the wheel and the Pain Engine are asked with automatic deployment too (D1), while placing stays with the AI there.
- **Bug found and fixed on the way:** a game stopped for good at the start of Turn 1 when a model had left the warband before deployment (broken on the wheel, or tortured by the Pain Engine), because the Shovel rule in `startTurn` looked up the ground under a model that was never on the table. Any Court list with an Altar or Pilgrims list with a Shrine and a Prisoner could hit it.
- **Tests:** `BrokenOnTheWheelPromptTest` (7, with two whole games after a model left); the seven driver tests answer the new prompt. Quick suite with app tests and slow classes: 1596, 0 failed (run together with APP-57).
- **Choices made while Christian was away:** when the AI would break no one, Break no one is the row marked suggested.
- **Left out:** nothing. **Phone test:** none (not core flow; covered by tests).
