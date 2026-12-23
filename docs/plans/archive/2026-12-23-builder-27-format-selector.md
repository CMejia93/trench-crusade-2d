# BUILDER-27: a warband starts from its format (plan)

Written against 0026d0c (main, 2026-12-23, the planner). No code changed.

**Lane, model, size:** [CODE] [Sonnet], about 60 min. The editor's top bar and the New warband dialog; no rule changes.

## Christian's ask (2026-12-23, smoke check step 18)
A new warband has "a format selector, then set the resources (ducats and glory) available for that warband and evaluate if it is legal". For Flex, a Glory − / + "that raises or lowes the ducats by 30 for each glory available", up to 5 Glory either way.

## What there is
- `roster/Formats.kt` (APP-72): 700 (0 Glory), 800 (6 Glory), 900 Flex (8 Glory, up to 5 either way, 30 ducats for each: `900 + 30 * (8 - glory)`), with `fits`, `legal` and `of`. The range and the rate already match the ask.
- `WarbandEditor` (`Builder.kt` ~540) has free − / + for ducats (by 50) and Glory, and only a line saying which format fits.
- **The book:** Rulebook p.76 recommends 700 ducats, and 800 with 6 Glory, for one-off games. No 900 format and no trade of Glory for ducats was found in it: Flex is Christian's own (APP-72, 2026-12-16).

## Steps
1. `Format.flex(glory)`: the ducats for 3 to 13 Glory; `Format.start`: each format's ducats and Glory (700/0, 800/6, 900/8). `fits` uses both. Tests: every Flex step fits and is one trade (13 Glory: 750 ducats; 3 Glory: 1,050); 2 and 14 do not.
2. **New warband:** the dialog asks the format first (chips 700, 800, 900 Flex; the Options default picked), then the faction. The editor opens with those ducats and Glory. A template keeps its own.
3. **Editor:** the format chips take the place of the ducats and Glory − / +. Picking one sets both. With Flex, a Glory row with − / +: one Glory less gives 30 ducats more, and the other way round, greyed at 3 and 13. The row says it: "8 Glory, 900 ducats".
4. **Custom,** the last chip: today's free − / + for ducats and Glory. A saved warband that fits no format opens there unchanged, so nothing is lost; it says no match format fits.
5. **Legal or not** in one pill: "Legal for 800", or the number of problems, with the first one beside it as today. From `Rosters.validate` and `Format.legal`; no check in `Builder.kt`. A format with less to spend than the list costs is allowed to be picked and shows the problem.
6. A variant's own ducats and Glory (`budgetAdjust`, `gloryBonus`) are added on top, as today.
7. English and Spanish.

## Tests and docs
`FormatsTest` (or the class that holds APP-72's); an app test of the editor: new at 800, Flex to both ends, an old 1,000-ducat list opens as Custom and saves unchanged. App compile, `:app:testDebugUnitTest`, `NoHardcodedUiTextTest`. 07, smoke step 19.

Commit: `BUILDER: BUILDER-27 a warband starts from its format`.

## Outcome (2026-12-23)
- **Intent:** a warband starts from a format that sets its ducats and Glory, and shows whether it is legal for it.
- **Applied:** `Format.startDucats`/`startGlory`, `Format.FLEX_GLORY` (3..13), `Format.flex(glory)` in `Formats.kt`; format chips in the New warband dialog (Options default picked) and in the editor, with a Custom chip for the free − / +; Flex − / + on the Glory row; the legal pill names the format. Tests: `FormatsTest`, `BuilderFormatTest` (app). Run in a cloud thread: engine tests there, app compile and app tests by CI.
- **Differences:** none in behaviour. The "Fits ..." line now shows only under Custom (the chips say it otherwise).
- **Left out:** nothing.
- **07:** smoke step 19.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| Sonnet 5.6, cloud thread | Dec 23 12:42 AM Lima | Dec 23 1:00 AM Lima | 18m | see PR | done |
