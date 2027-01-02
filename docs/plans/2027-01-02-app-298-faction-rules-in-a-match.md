# APP-298: the faction and variant rules, from a match

Written against ee26034e. **Model:** [Sonnet]. **Size:** about 30 minutes, one commit.

**Collisions checked (ee26034e):** APP-103 (backlog) changes `FactionBadge` in `HudActionBar.kt`, which the card only calls; TEST-29 (backlog) and TEST-28 change other test classes; APP-296 and APP-297 (quick findings) change `Sidebar.kt`, `HudTargets.kt`, `MapBuilder.kt` and both catalogs, none of them touched here. Open PRs 147 (APP-167) and 146 (APP-164): old, they rebase on the others. Branches with an open ID: none shares a file.

**Asked (Christian, 2027-01-02):** wherever a match shows a side's faction and variant, the name opens their rules, in the panel the Builder uses. Today that is one place: the line under each warband's name in the warbands panel (`ForceCard` in `HudForces.kt`, tag `force.what`), which a tap on the score opens. The score itself has only avatars or badges, and its tap stays as it is. The pause screen, the final result and the pass-the-phone screen show the warband's own name, not its faction.

## Steps
All in `app/src/commonMain/kotlin/tc/app/`.
1. **The panel is the Builder's, unchanged** (`CoreRulesDialog`, `Builder.kt` ~871): add only `testTag("rules.core")` to its column and `testTag("rules.core.close")` to its ✕. No copy of it and no new text.
2. **The name is the link** (`HudForces.kt`): `HudForces` and `ForceCard` take `onRules: (faction: String, variant: String?) -> Unit`. The card's head row (badge, warband name, faction and variant) becomes one button, at least 44 dp high: `hand()`, `clickable(role = Role.Button, onClickLabel = Tr.t("ui.builder.coreRules"))`, tag `force.rules`; the room for the panel's ✕ (`end`) stays outside it. The `force.what` line turns gold with "📜 " before it, so it reads as a link. It sends `faction` (the warband's, else `seen`) and `band.variant`. With no faction, or one with no rules (`WarbandRules.forRoster(...)` empty), the head stays as it is today and is no button.
3. **The match holds it** (`GameScreen.kt`): `var coreRules by remember { mutableStateOf<Pair<String, String?>?>(null) }` beside `rulesOpen`; `FullPanel.FORCES` passes `onRules = { f, v -> coreRules = f to v }`; beside `GuideDialog`, `coreRules?.let { (f, v) -> CoreRulesDialog(Holder.data, f, v) { coreRules = null } }`. Closing it (✕, Back, Esc, a tap outside) goes back to the warbands panel. Treat it as `rulesOpen` is treated in `onKey` (~1354), `alone` (~1387) and the targeting check (~1689).
4. **Time to read:** the game waits while it is open, as on the pause screen, and not online: the `DisposableEffect` at ~304 takes `menuOpen || coreRules != null` as its key and its value. `closePanels()` also sets `coreRules = null` (APP-253), so online, or for an action already on its way, it closes with the warbands panel.

## Tests
In `FullPanelTest`, at 360x640 and 640x360:
- With a ready-made warband that has a variant on the other side: a press on its `force.rules` shows `rules.core` with the title of its faction's set and of its variant's (`WarbandRules.forRoster`), and not your faction's; your own card shows yours.
- ✕ and Back each close it, with `hud-forces` still shown; the session's `paused` is true while it is open and false after.
- A warband without `faction` (the class's made-up ones) opens the rules of the faction its models are from.
- `force.rules` is at least 44 dp high and does not meet `full.close`. `checkSpanish` stays green (it looks for the variant's name inside the line).

**Run:** the app compile, `:app:testAndroidHostTest` and CI; nothing in the engine changes. Look once at the warbands panel and the open rules in portrait and landscape.
**07:** in "APP-255: the panels over most of the screen", step 1, add: a tap on a warband's faction opens its rules, and ✕ goes back to the warbands.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
