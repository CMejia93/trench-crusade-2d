# BUILDER-8: variant names for renamed entries (Hauptmann, Stosstruppen, Prussian Yeomen) (plan)

Written against commit 9f8298d; checked again against 71a9dd9 (2026-12-13, after the overnight run): still current. No code changed. Lane: BUILDER (engine `roster/Variants.kt`; app and the session
use the result). APP-12 is done (4de5b71: `WarbandRules.displayName(faction)`, `FactionNameTest`): put the model helper next to it so names come from one place. Checked again 2026-12-13 against 71a9dd9 (after the overnight run).

## Today
- Free State of Prussia (`Variants.kt:154`) is a New Antioch variant that reuses New Antioch entries: the book calls the Lieutenant a
  **Hauptmann**, the Shock Trooper **Stosstruppen** and the Yeoman **Prussian Yeomen** (Prussia compendium; page refs in
  `docs/prussia-audit-v1.1.md`). The Feldkaplan has its own entry, so it already shows its name.
- Names come from `ModelDef.name` everywhere: Builder rows, editor title, Setup warband cards, the game's side panel, the log, the AI caption.
  02 lists this as a known gap; there is no per-variant name mechanism.
- Other variants may rename too: check every compendium's variant pages while doing this (Éire, Alba, Abyssinia, Papal States, Sultanate and
  Court variants, Heretic, Naval and Grail variants). List any found in the plan's PR.

## Design
1. `Variant.renames: Map<String, String>` (entry id → printed name), Prussia: `lieutenant → Hauptmann`, `shock-trooper → Stosstruppen`
   (singular? the book uses the unit name; **[check]** whether a single model is "Stosstrupp" in the PDF), `yeoman → Prussian Yeoman`.
2. `Rosters.displayName(data, variant, modelId): String` = `renames[id] ?: model.name`. One function, used by the Builder (rows, editor,
   presets), Setup (`WarbandCard` lineups) and the Trench Companion export (the export probably wants the book name too: check its format).
3. **In a game:** `Warband` carries only model ids. Add `val variant: String? = null` to `Warband` (default keeps every caller working), and
   let `GameState`/`InteractiveSession` build `ModelView.name` and log names through `displayName`. The AI caption and log lines use
   `m.def.name` today; route them through one `GameState.nameOf(m)`.
4. Info sheets: show "Hauptmann (Lieutenant)" in the full unit sheet so players can find the rules under either name.

## Tests
- `VariantNamesTest`: Prussia Lieutenant → "Hauptmann"; New Antioch Lieutenant → "Lieutenant"; a Prussia game's log line names the Hauptmann;
  the export uses the variant name (if the format allows). Cite the Prussia pages.
- Quick suite; PC app compile; phone check (Builder, Setup, game log).

## Size
About half a day. `[THREAD]` (touches engine, session and app).

## Proposed backlog change
- **BUILDER-8** [THREAD] (APP-12 done): `Variant.renames` + `Rosters.displayName`, `Warband.variant` so games and logs use Hauptmann,
  Stosstruppen, Prussian Yeomen; check other variants for renamed entries:
  `docs/plans/archive/2026-12-13-builder-8-variant-display-names.md`.

## Outcome (2026-12-13)
- **BUILDER-8.** Intent: Prussian models carry their Prussian names. Applied: variant display names for the Hauptmann, Stosstruppen and Prussian Yeoman. Commits: 32ac275. Left out: nothing. Phone test: BUILDER-8.
Run in the PLAN-CHAIN thread; details in fixed-bugs.md (these items closed before the 08 rule existed).

## Amendment (2026-12-17, code)
**Recommended model:** [Sonnet]. Christian (2026-12-17): every plan states the model to start it with; the plan was done before model tags existed (2026-12-14); this tag is set now by the 01 rule ("Every backlog item has a model tag"), for reference.
