# SIM-5 (Procession of the Sacred Affliction and Saint Methodius): simulate their remaining rules (plan)

Written against commit 9f8298d; checked again against 71a9dd9 (2026-12-13, after the overnight run): still current. No code changed. Lane: SIM. Sources: `docs/procession-audit-v1.1.md`,
`docs/trench-pilgrims-audit-v1.1.md` (Saint Methodius), 02 Known gaps, texts in the data. Do **after SIM-2**: most Procession rules are the
Trench Pilgrims ones by another name, implemented once by ability id.

## Shared with Trench Pilgrims (free once SIM-2 is done; just check the ability ids map)
Loudspeakers, Memento Mori, Bodyguard, Enforced Orthodoxy, Whip of God, Blessed Stigmata, the Prisoner and Shrine abilities (Detonate,
Awaited, Mad Dash, Broken on the Wheel). Test each once on a Procession model.

## Procession's own
| Rule | Summary (data text) | Pattern | Est. |
|---|---|---|---|
| Gift of the Sacrament ACTION | Lazarist Prophet: Success Roll; remove 1 BLOOD or 1 INFECTION from a friend within 6" (Prophet included); Critical: 3 | as Laying on of Hands (SIM-2) + marker kind (SIM-13 Part 1; until then BLOOD only) | 2 h |
| Wrath of God: BLOOD MARKERS | "BLOOD MARKERS are never placed next to it" (rest of the text in the data; builder part simulated) | marker filter on the model | 1 h |
| Punishing Millstones / Millstone freeing | Millstones: +1 INJURY DICE vs Down targets (+2 with Blessed Millstone) — check: 02 lists "Millstone freeing" as unsimulated, read the freeing rule | read step | ? |
| Phylactery, Ragged Vestments, Bells of Warding | **texts not in our data under these names**: read the Procession armoury (step 0) | ? | ? |
| Lazarus: Knightly Code | Leper-Knight takes an enemy Out in melee: remove 1 BLOOD from itself or a friend within 3"; vs an ELITE: 1 BLESSING MARKER instead | post-kill hook; owner's pick (AI: by value; human prompt) | 2 h |
| Lazarus: no voluntary Retreat | the Lazarus warband's models cannot take Retreat ACTIONs voluntarily | `legalActions` filter by variant | 30 min |
| Flock: Guidance | **text not found**: read the variant page (step 0) | ? | ? |

## Saint Methodius (Trench Pilgrims variant) Anchorite kit
| Rule | Summary | Pattern | Est. |
|---|---|---|---|
| Autocannon Full Auto | AUTOMATIC 3 → AUTOMATIC 5 + RISKY + RELOAD | alternative profile (P6, as Punt Gun Overcharge) | 2 h |
| Gas Censer, Trench Mortar minimum range, Grand Anchorite, Holy Diesel Engine (Advanced Design; 02: heading missing on p.17, check the PDF), Piston Legs, Wrathful Cherub Face | **texts not found under these names in our data**: read Saint Methodius pages (step 0) | likely: aura, weapon range rule, profile changes | ½-1 d |
| Hallowed Anchorite | campaign | campaign group | — |
| Patron | campaign | campaign group | — |

## Order
Step 0: read the Procession armoury (Phylactery, Ragged Vestments, Bells of Warding, Millstone freeing), the Flock and Lazarus variant pages,
and the Saint Methodius pages; record each text in the audit docs. Then: shared rules check → Procession's own → Saint Methodius.

## Tests
`ProcessionSimTest`, `SaintMethodiusTest`, rules cited by page; slow whole-game test with a Procession warband; flags removed;
`WarbandRulesTest`; quick suite + slow classes.

## Size
After SIM-2: about 2-3 days, `[THREAD]`.

## Proposed backlog change
- **SIM-5 (Procession + Saint Methodius part)** → **SIM-14** [THREAD] (after SIM-2): step 0 reading of the rules whose texts are missing,
  then Procession's own rules and the Anchorite kit: `docs/plans/2026-12-13-sim-5b-procession-and-saint-methodius.md`.
