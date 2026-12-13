# Plans for every open backlog item: index and suggested order (2026-12-13)

Written against commit 9f8298d (the PC was offline; re-check against the current `docs/03-backlog.md` before delivering). No code changed.

## Not planned, on purpose
- **[PHONE] checks** (APP-1, APP-2…APP-5, APP-8, APP-9, APP-10, APP-11, BUILD-8, BUILDER-1…6, BUILDER-11…15, SCENARIOS-1, SIM-1): Christian
  checks them on the phone.
- **Already planned:** APP-6, APP-12, APP-13, BUILDER-16, SIM-10 (plans of 2026-12-12).
- **Notes / decided:** BUILD-4, BUILD-5 (sandbox notes), BUILDER-10 (left as is, 2026-12-10).
- The items proposed on 2026-12-12 (APP-14…APP-34, SIM-11, MOVE-3, SCENARIOS-2) have their own plans of that date.

## Plans of 2026-12-13
| Backlog item | Plan | Tag | Size |
|---|---|---|---|
| TEST-1, RULES-2, BUILD-6, SIM-9 | `2026-12-13-small-fixes.md` | CODE | 2 h |
| TEST-2 | `2026-12-13-test-2-stress-test-timeouts.md` (likely cause: the 1 s Activation-end pause is not turned off by `pace = 0`) | CODE | 1 h (+2-3 h if not) |
| RULES-1, RULES-3 | `2026-12-13-rules-cross-armoury-pricing.md` | THREAD | 1.5 d |
| RULES-4 | `2026-12-13-rules-4-rocket-propelled-grenade.md` (decided: Equipment everywhere) | CODE | 30 min |
| RULES-5 | `2026-12-13-rules-5-bayonet-lug.md` | CODE | 45 min |
| BUILDER-7 | `2026-12-13-builder-7-greyed-kit-and-variant-repair.md` (design approved) | CODE | 1 d |
| BUILDER-8 | `2026-12-13-builder-8-variant-display-names.md` (after APP-12) | THREAD | ½ d |
| BUILDER-9 | `2026-12-13-builder-9-variant-prices-per-model.md` | CODE | ½-1 d |
| BUILD-1 | `2026-12-13-build-1-campaign-costs.md` (no campaign mode: pin data, gather a CAMPAIGN group) | TEAM | 30 min now |
| BUILD-2, BUILD-3, BUILD-7 | `2026-12-13-build-release-and-test-deps.md` | CODE / THREAD | 2-3 d in parts |
| MOVE-2 | `2026-12-13-move-2-finer-standing-spots.md` (after MOVE-3) | THREAD | 2.5 d |
| APP-7 | `2026-12-13-app-7-preview-gaps.md` | THREAD | 3.5-4 d |
| SIM-7 | `2026-12-13-sim-7-skirmisher-evade-prompt.md` (screen approved) | THREAD | 1 d |
| SIM-8 | `2026-12-13-sim-8-special-deployment.md` | THREAD | 1.5-2 d |
| SIM-2 | `2026-12-13-sim-2-trench-pilgrims.md` | THREAD | 5 d |
| SIM-3 | `2026-12-13-sim-3-mercenaries.md` (Faithful Followers included) | THREAD | 5 d |
| SIM-4 | `2026-12-13-sim-4-cavalcade.md` (after SIM-2) | THREAD | 1 d |
| SIM-5 + SIM-6 (Black Grail, INFECTION MARKERS) | `2026-12-13-sim-5a-black-grail-infection-markers.md` | THREAD | 8 d |
| SIM-5 (Procession, Saint Methodius) | `2026-12-13-sim-5b-procession-and-saint-methodius.md` (after SIM-2) | THREAD | 2-3 d |
| SIM-5 (Heretic Legions, Naval Raiders) | `2026-12-13-sim-5c-heretic-legions-and-naval-raiders.md` | THREAD | 5-6 d |
| SIM-6 (Shaken, Troop Flag, Patrons) + new SIM-12 | `2026-12-13-sim-6-general-gaps.md` | CODE / THREAD | ½ d + 5-7 d |

## Suggested order
1. **Quick wins that unblock testing:** TEST-2, small fixes (TEST-1 first: the PC suite is red without it), RULES-5.
2. **Decisions:** taken 2026-12-13 for RULES-4 (Equipment everywhere), BUILDER-7 (approved), BUILD-7 (UI test deps + smoke tests),
   SIM-7 (screen approved), SIM-3 (Faithful Followers simulated). Still open: BUILD-3c update source (GitHub Releases or `docs/latest.json`).
3. **Builder/rules:** RULES-1/3, BUILDER-9, BUILDER-8 (after APP-12), BUILDER-7.
4. **Gameplay feel (2026-12-12 plans):** APP-18 + APP-25, APP-20, APP-27, APP-14, APP-16, SIM-11 + APP-23, MOVE-3, then MOVE-2.
5. **Simulation coverage, in this order:** SIM-6 sections 1-2 → SIM-2 → SIM-4 → SIM-5b → SIM-3 → SIM-8 → SIM-5c → SIM-13 (infection)
   → SIM-12 → APP-7.
6. **Release:** BUILD-2, BUILD-3a, then 3b/3c when a public build is wanted.

## Proposed backlog changes (summary; details at the end of each plan)
New ids: SIM-12 (other factions' leftovers), SIM-13 (Black Grail + INFECTION MARKERS), SIM-14 (Procession + Saint Methodius), SIM-15
(Heretic Legions + Naval Raiders); BUILD-3 split into 3a/3b/3c; BUILD-1 renamed CAMPAIGN-1 with a CAMPAIGN group (Quartermaster Glory,
Tormentor Chains, Patrons, Battle Scars, Hallowed Anchorite, Chattel, Curse on Creation, Specialist Force, Pride/Greed items).
