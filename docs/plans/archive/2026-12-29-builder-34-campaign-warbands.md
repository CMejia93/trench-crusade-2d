# BUILDER-34: the campaign has its own warbands, made in the Builder's screens (plan)

Written against 81f85428 (planning conversation). Read in the code, not run. No code changed.

**Model, size:** [Sonnet], two phases, one pull request each: P1 about 1h, P2 about 1h. No gate; P1 is complete without P2.
**Collisions checked (81f85428):** APP-266 (backlog) step 3: one line of `Builder.kt` (~609, the safe area), merged by whoever lands second, no lock. APP-277 (finding, Back over web dialogs): the new list here is a screen, not a dialog, so it adds no case. BUILDER-19, BUILDER-24: templates and the export, other code. Open PRs 146 and 147, unmerged branches: those that touch these files are leftovers of finished items. Uncommitted work in other worktrees was not checked beyond `.worktrees/chv0yh` (APP-266, only `tools/test_web_browsers.mjs` so far).

## Asked (Christian, 2026-12-29)
"in campaign reuse the same warband builder UI, also the warband in campaing are separated from the ones in the builder and give the player an option to bring their valid 700 ducats warbands into their campaing approved warbands"

## Today
`NewCampaign` (`CampaignUi.kt` ~135) lists every Builder warband of a faction and the 700 templates in two drop-downs; there is no way to build one there. `Rounds.create` already copies the warband into the campaign, so a running campaign never changes with the Builder. The camp and the Quartermaster (`ModelRow`, `DeskView`) draw models and kit in their own plain rows.

## Decided
| Matter | Decision |
|---|---|
| Where they are kept | A second list, "Campaign warbands", under its own saved values `campaign-rosters`. Nothing done in one list changes the other |
| What it may hold | Only warbands legal at 700 ducats and 0 Glory (Rulebook p.42): `Format.F700.legal`. The editor there has that format fixed |
| Bringing one | A copy; the original stays in the Builder. The player picks; nothing is brought by itself, and nothing already there is overwritten |
| Not 700 or not legal | Listed greyed with the reason, never adjusted |
| Templates | Through "From a template" in the campaign list, 700 only; `NewCampaign` no longer lists them |
| Starting a campaign | Copies the approved warband, which stays in the list for another campaign |
| Existing campaigns | Unchanged; no save format changes |
| Paste import | Stays in the Builder only; from there the warband is brought over |

## P1. The campaign's warbands
1. **Store** (`RosterStore.kt`): `internal open class RosterShelf(private val prefs: String)` takes `all`, `write`, `save`, `delete`, `import`; `object RosterStore : RosterShelf("rosters")` keeps `pool`; `object CampaignRosters : RosterShelf("campaign-rosters")` adds `bring(d, r): Roster`: a copy under a free name ("Name 2", "Name 3"; names compared without case). The lobbies keep reading `RosterStore` alone.
2. **Builder screens** (`Builder.kt`, `BuilderHome.kt`), with parameters whose defaults leave the Builder as it is:
   - `BuilderScreen(..., campaign: Boolean = false)`: the shelf, the title (`ui.campaign.warbands`), no Import chip, no format chips in the faction dialog, `newFormat = F700`; in place of Import, the button "Bring from the Builder".
   - `WarbandEditor(..., fixed: Format? = null)`: the format chips, Custom and the − / + of ducats and Glory are hidden, budget and Glory are the format's. Saving already needs a legal warband.
   - `TemplatePicker(..., category: Int? = null)`: only that size, without the size box.
   - `BuilderHome`: `testTag("builder.list")` on the scrolling column; the empty text for a campaign says to build one or bring one.
   - A new name that is already in the list: the editor's save replaces it today; for the campaign list, save under a free name instead unless it is the warband being edited.
3. **Bring screen** (`BringWarbands`, new, in `BuilderHome.kt`): a `ScreenFrame` with the Builder's warbands as `WarbandCard(compact = true)`, those that can come first. A tap copies it, says so in a toast and marks the card "Already here" (an equal roster, name aside, is on the shelf). The others are greyed and say why: built for another format (`roster.built_for_not_this_format`) or the first error of `Rosters.validate`. Empty Builder: one line that says so. System Back closes it.
4. **Campaign** (`CampaignUi.kt`):
   - `CampaignList`: a second button, "Campaign warbands", beside "New campaign"; it opens `BuilderScreen(campaign = true)`.
   - `NewCampaign`: the two drop-downs become the approved warbands as `WarbandCard`s, `selected` on the one picked; Patron and length stay. One that is no longer legal (a rules change) is greyed with its reason and can be edited in the list. A button "Build or bring a warband" opens the campaign list with `returnLabel`; on return the new one is picked. Keep Patron and length over the trip. With none approved, this button is the only thing above the length.
   - Drop `Templates` and `RosterStore` from this file.
5. **Texts** in `en.json` and `es.json`. Options, "Delete my warbands": its text says it is the Builder's only.
6. **Tests:** `StoresTest`: the two shelves do not see each other; `bring` twice gives two names and leaves the original. `BuilderFormatTest`: with `fixed = F700` there are no format chips and it opens at 0 / 700. `CampaignUiTest`: a Builder warband of 700 is brought and starts a campaign; one of 800 and an illegal one stay greyed; deleting the original leaves the copy; editing the approved one leaves a running campaign as it was; the new screens in `checkFits`, both ways up.

Commit: `BUILDER: BUILDER-34 P1 the campaign's own warbands, built or brought from the Builder`

## P2. The camp and the Quartermaster in the Builder's look
The rules and acts stay the engine's (`Quartermaster.options`, `price`, `act`); only the drawing is shared. A campaign model is one person with its own name, scars and prices paid, so the editor itself is not reused: no − / + counts, no free format, each purchase is final.
1. **Take out of `Builder.kt`** (new `UnitCards.kt`), with no change on the Builder's screen: `UnitCard` (figure, name, pills, price, stat line, kit line, abilities, a slot for buttons) from `rosterPane` and `catalogPane`; `kitGroup(id)` and the kit row (name, range and notes, ⓘ, price, a slot for its control) from `UnitEditor`.
2. **`ModelRow`** draws a `UnitCard` from `m.def(...)`, with pills for XP and scars and the price of `m.value`. It is used by the camp, the Force and the desk; keep the `camp.model` tag and the `selected` and `note` parameters.
3. **`DeskView`**: Recruit uses `UnitCard` with a Recruit button; Buy, the Arsenal and a model's offers use the kit row under the Builder's headings (Ranged, Melee, Grenades, Armour, Shields, Equipment, Glory). On a wide screen, the warband on the left and the open tab on the right, as in the editor. Every act and every `desk.*` tag stays.
4. **Tests:** `CampaignUiTest` and the Builder tests pass with no change but the wide layout; one new: the Buy tab shows the headings. Look once at the camp, the Force and the desk in landscape and portrait, on Android and on the web page, with 20 models (the size of a late campaign): the list must scroll smoothly, so keep `LazyColumn` and `remember` the `def`.

Commit: `APP: BUILDER-34 P2 the camp and the Quartermaster in the Builder's look`

## Run
Each phase: `:app:compileDebugKotlin`, `:app:compileKotlinWasmJs`, `:app:testAndroidHostTest`, CI. No engine tests beyond those that check the texts (`i18n`).
**07:** no new test; BUILD-1's first steps change to "Campaign warbands, bring one of 700 from the Builder, New campaign".

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| Claude Code (PC) | 2026-12-29 23:05 | 2026-12-29 23:45 | 40m (about 20 waiting for the build slot) | 55206d10 | P1 done: compile (Android and Wasm), app tests and text tests pass; stale check: none, only docs since 81f85428; `ui.campaign.faction` removed from the texts; the Bring button is the top-bar chip that was Import |
| Claude Code (PC) | 2026-12-29 23:45 | 2026-12-30 00:15 | 30m | P2 commit, after APP-266's merge | P2 done: compile (Android and Wasm) and app tests pass; camp, Force and desk looked at in both orientations (Android as Robolectric captures, which draw no figures) and on the web page with 20 models |

## Outcome (2026-12-30)
**Intent:** the campaign reuses the Builder's screens for its own warbands, kept apart from the Builder's, with legal 700 warbands brought over by choice.
**Applied:** P1 (PR 398): `CampaignRosters` beside `RosterStore`, `BuilderScreen(campaign = true)` with the format fixed at 700, `BringWarbands`, and New campaign picking from the approved ones. P2: `UnitCards.kt` (`UnitCard`, `KitRow`, the kit headings) used by the Builder, the camp, the Force and the Quartermaster; a wide desk keeps the warband on the left.
**Differs from the plan:** "Bring from the Builder" is the top-bar chip that was Import; `ui.campaign.faction` was removed with the drop-down; on a wide desk there is no Warband tab, so `theQuartermasterTradesAndSays` changed for it; a model's pieces, takes and offers are one list under one set of headings, with its abilities under "Rules and abilities".
**Left out:** nothing. Scrolling on a phone with 20 models was not measured.
**Phone test:** 07 "BUILD-1", step 1.
