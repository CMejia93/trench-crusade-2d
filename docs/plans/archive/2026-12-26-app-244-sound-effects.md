# APP-244: sound effects for the interface and for unit actions (plan)

Written against db3929b (main, 2026-12-26, planning conversation). No code changed or run. Christian, 2026-12-26: "Want to add some sound effects for UI and for unit actions".

**Lane, model, size:** [THREAD] [Opus], 3-4 h Active in four parts (compare APP-241, 52 min, for one part). Gate: Christian listens to the sounds (P1). P2 to P4 do not wait for it, since a sound is changed by replacing its file; the merge of P4 does.
**Collisions checked (db3929b):** APP-240: `Platform.web.kt`, ordered; the web player here is a file of its own. RULES-37 (PR 272): `FxStyle.kt`, `InteractiveSession.kt`, only read here; its weapons fall into kinds that have sounds. APP-242 (PR 264, not merged): the two i18n catalogs, whoever lands second rebases. APP-28 H7: `GameScreen.kt`, `Options.kt`, ordered. SCENARIOS-24 to 28: a new kind of attack or `SpecialFx` needs its line in `SoundCues`; its `when` without `else` makes the compiler say so. APP-146: new figures, not the timing used here. SCENARIOS-31, APP-243 (findings): none. Other branches and work only on the PC: not seen from the cloud, the thread checks them.

**Not in this plan:** music, ambience, spoken lines, vibration.
**iOS:** there is no iOS app. iPhone and iPad play in Safari, so the web player covers them.

## Decisions
| Matter | Decision |
|---|---|
| Style | Recorded, realistic sounds, not retro 8-bit ones (Christian, 2026-12-26) |
| Licence | Only CC0 files go in: the GitHub repo is public, so each file is handed out to anyone, not only played by the app. No CC-BY-NC, no "free for use in your project" bundles (Sonniss GDC: its text covers use inside your own projects and does not clearly allow posting the files alone). No sounds from other games, films or the publisher |
| Format | Ogg Vorbis, mono, 44.1 kHz. SoundPool plays it, and so do Chrome, Edge, Firefox and Safari 18.4 on iOS 18.4 and macOS 15.4. Safari 18.4 on macOS 13 or 14 gets no Ogg: there the game stays silent, without an error |
| Size | All files together at most 1.5 MB, each at most 3 s (SoundPool cuts a sound at 1 MB decoded, about 11 s in mono) |
| On or off | On at first, Medium. Two volumes in Options: units and dice; interface. Each Off, Low, Medium, High |
| Phone on silent | iPhone: the silent switch mutes the page (Safari's default, left as it is). Android: media volume, as other games. The player's own music goes on: no audio focus is asked for |
| Whose actions | Yours, the opponent's and the AI's sound the same |
| Pace "None" | No animations, so no unit sounds; interface sounds stay |

## Sources
All are listed as CC0 on their pages (read 2026-12-26, except where noted). The thread reads each page's licence again before downloading and stops on any file whose origin looks doubtful.

| For | Source |
|---|---|
| Taps, confirm, refuse | Kenney, Interface Sounds (100 files): kenney.nl/assets/interface-sounds |
| Dice | Kenney, Casino Audio (50 files, tagged dice): kenney.nl/assets/casino-audio |
| Steps, cloth, blades | Kenney, RPG Audio (50 files): kenney.nl/assets/rpg-audio |
| Body and armour hits | Kenney, Impact Sounds: its page could not be read from here, check the licence |
| Pistols, rifles, shotguns, bursts | The Free Firearm Sound Library (194 MB): opengameart.org/content/the-free-firearm-sound-library |
| Swords, knives, arrows | Fantasy weapons and apparel SFX (126 files): opengameart.org/content/fantasy-weapons-and-apparel-sfx-library |
| Cannon, explosion, flame, gas, whip, spells, death cries | Not chosen: CC0 only, from freesound.org (its licence filter set to Creative Commons 0) or OpenGameArt |

Do not use OpenGameArt's "Gunshots" by kurt: its author found the files on a computer and does not say who recorded them.
If a site refuses a download by script or asks for an account (Freesound does for originals), give Christian the links; do not make an account.

## P1. The sounds (about 60-75 min)
1. `tools/sounds/prepare.py` (needs `ffmpeg`; if the PC lacks it, ask Christian before installing): from `tools/sounds/sources.json` it cuts, turns to mono 44.1 kHz, trims the silence at the start so the attack falls within 10 ms, evens the loudness within each group, fades the end and writes `app/src/main/assets/sounds/<cue>-<n>.ogg`. The downloaded originals stay out of git.
2. `tools/sounds/sources.json`: for each file its page, author, title, licence (`CC0-1.0`), date read, SHA-256 of the original, and the cut.
3. The list, 2 or 3 variants where a cue repeats often (marked *), about 65 files:

| Group | Cues |
|---|---|
| Interface | `tap`, `confirm`, `back`, `refuse`, `your-turn`, `victory`, `defeat` |
| Dice | `dice-roll`*, `dice-land`* |
| Movement | `step`*, `step-heavy`* (bases of 40 mm or more), `wings`, `charge`, `shoved` |
| Shots | `pistol`*, `rifle`*, `sniper`, `burst`* (one round), `shotgun`, `flame`, `throw`, `cannon`, `bow`, `whip` |
| Blows | `stab`*, `slash`*, `cleave`, `blunt`*, `claws` |
| What it does | `explosion`*, `gas`, `miss`*, `armour`* (NO EFFECT), `wound`* (MINOR HIT), `fall` (DOWN), `death`* (OUT OF ACTION) |
| ACTIONS | `bless` (BLESS, HEAL, LIGHT), `curse` (CURSE, GAZE, TORTURE), `blood` (BLOOD, DEVOUR), `portal` (PORTAL, ELEMENT), `command` (COMMAND), `dig` (DIG), `ram` (RAM), `ready` (AIM, GENERIC) |

4. **Gate:** a page with a play button for each file, and two candidates side by side for `rifle`, `cannon`, `slash`, `death`, `tap` and `dice-roll`. The thread can measure length, start and loudness but cannot hear, so whether a sound is any good is Christian's call. Send it, go on with P2, and swap what Christian turns down.

## P2. The player and the options (about 45 min)
1. `commonMain` `Sounds.kt`: `interface SoundOut { fun play(name: String, volume: Float, rate: Float); fun quiet() }` and `object Sounds` over it: picks a variant (never the same twice running) and a rate of 0.94 to 1.06, applies the group's volume, and does nothing when it is Off. At most 8 sounds at once; `death`, `explosion` and `cannon` go before the rest.
2. Android, `Sounds.android.kt`: `SoundPool` with `USAGE_GAME`, loaded from the assets on a background thread at start; a sound not loaded yet is skipped, never played late. `MainActivity`: `onStop` calls `quiet()` and `autoPause`, `onStart` `autoResume`.
3. Web, `Sounds.web.kt`: Web Audio. The `AudioContext` is made at the first pointer or key press (browsers ask for that), and only then are the files fetched and decoded. The context is suspended while the page is hidden. A failed fetch or decode leaves that sound silent, once in the console.
4. `app/build.gradle.kts`: `webSite` copies `src/main/assets/sounds` into `sounds/`; the tests declare that folder and `tools/sounds` as inputs. `tools/serve_web.mjs`: the type for `.ogg` if it lacks it.
5. `Settings`: `unitSound` and `uiSound`, 0 to 3, 2 at first, in `loadFrom`, the setters and Reset.
6. `Options.kt`: two `ChoiceRow`s in the group `pace`, renamed "Pace, animation and sound" / "Ritmo, animación y sonido". No tenth group: nine already share the 360 dp height in landscape. Picking a volume plays a sample. The About text names the authors (CC0 does not ask for it).

## P3. Interface sounds (about 40 min)
1. `tap` from one place: `TcTheme` provides a `LocalIndication` that wraps today's ripple and plays `tap` at `PressInteraction.Release`, so the roughly 170 `clickable`s need no edit, and a press that turns into a scroll stays silent. Prove first, in a test, that the sound still comes when the tap closes the screen it was on. If it does not, put the sound in `Chip`, `IconBtn`, `TacticalButton`, `Modifier.choice` and the action bar's buttons instead.
2. Material's own dialog buttons and switches bring their own ripple: check them, and give those that stay silent a `tap`.
3. In `GameScreen`: `confirm` when a move, target or placement is accepted (✔), `back` for ✕ and Esc, `refuse` where a tap is turned down with a note, `your-turn` when the prompt passes from Watching to yours, `victory` or `defeat` once at `Prompt.GameOver`. These replace the `tap` of the same press, never add to it. Taps on models and on the table are not `clickable`s: selecting a model plays `tap`; panning and zooming play nothing.
4. The number keys and shortcuts sound as their buttons do.

## P4. Unit actions (about 60 min)
1. Engine, `play/SoundCues.kt`, no state and no platform code: `data class Cue(val name: String, val atMs: Int, val volume: Float = 1f)` and `fun of(fx: Fx, view: ViewState, board: Board): List<Cue>`, `atMs` counted from the start of the animation. The action starts at `fx.waitMs` and lasts `fx.actMs`.
   - **Dice:** `dice-roll` at each step's `start` and `dice-land` at its `land` (`fx.beats`).
   - **Shots:** at each `Projectiles.plan` shot's `launchMs`; `explosion` at `landMs` when the strike's `StrikeFx.blast > 0` and it goes off (`goesOff`); `gas` when `StrikeFx.gas`. A shotgun's pellets are one sound; a burst has at most one round every 60 ms.
   - **Blows:** the weapon's sound just before `FxPose.impactAt`, the result's at `impactAt`; `fall` and `death` at `FxPose.resultAt`.
   - **`reactOnly`:** only the result, since the shot has sounded. **`burstOnly`:** only `explosion` and the result. A result `MINE`: the throw, no explosion.
   - **Moves:** a step every 1.5" walked, never closer than 160 ms, by `FxPose.travelInches`; `charge` at the start of a charge; `shoved` for `forced`; flyers `wings`. A Down model that is moved makes no steps. `Activate`: nothing.
   - **ACTIONS:** by `SpecialFx`, as the table in P1.
2. App, `SoundRun` in `Sounds.kt`, fed by `GameScreen`'s `play`: a job per `Fx.id` plays each cue at its time and remembers which have played.
   - A tap that lands the dice makes a new `FxPlay` with the same id: go on from the new time, repeat nothing.
   - `play` going to null (in 3D your own move is cut short while the figure walks on) does not stop the job. The next `Fx`, a new session or leaving the match does.
   - A cue more than 100 ms late is dropped, so nothing bursts out after a pause or a hidden tab.
3. Rolls without an animation (a failed Dash): `dice-roll` and `dice-land` from their `DiceClock`, when the dice animation is on.
4. The same cues serve 2D and 3D. Online, each device works them out from the `Fx` it already gets: the protocol does not change.

## Tests
- `SoundCuesTest` (engine): each `AttackFx` and `SpecialFx` gives a cue; a hit, miss, NO EFFECT, DOWN and OUT OF ACTION each give theirs, at the time the picture shows it; dice before the action; a BLAST on three models gives one shot, one explosion and three results; steps never closer than 160 ms at pace 0.5; every cue lies within `fx.ms`.
- `SoundFilesTest` (app): every cue name has a file and every file a cue; every file is in `sources.json` with `CC0-1.0`; the total and each file are under the limits.
- `SoundRunTest` (app, with a fake `SoundOut`): tapping the dice repeats nothing; a late cue is dropped; `play` to null lets the steps finish; Off plays nothing.
- `OptionsTest`: both settings are saved and Reset puts them back. The fit tests of the menus stay green.
- App compile (Android and web), `:app:testAndroidHostTest`, `python tools/quicktest.py --run`. In Chromium on the built site: no error before the first tap, and the context is running after it.

**Phone test** (07, new): on Android, a match of two Turns in 2D and one in 3D: shots, blows and steps fall with the picture; your own music goes on; leaving the app stops the sound. If there is an iPhone at hand, the page in Safari: sound after the first tap, none with the silent switch on.

Commits: `APP: APP-244 P1 the sounds and where they come from`, `APP: APP-244 P2 the sound player and its options`, `APP: APP-244 P3 interface sounds`, `APP: APP-244 P4 sounds of unit actions`.

## Amendment (2026-12-26, code)
- **Merge with four sounds missing** (Christian, 2026-12-26): `bow`, `blood`, `charge` and `command` are silent (`Sounds.VARIANTS` 0) until Christian picks one from the third round of candidates.
- **Sources.** kenney.nl refused the downloads, so Kenney's packs come from their OpenGameArt pages; the rest is OpenGameArt too. Its robots.txt, and Freesound's, ask AI tools to stay away: noticed only after the downloads, so no more is fetched from either by a thread. A new sound comes from the packs already used, from a site that allows it, or from a file Christian downloads.
- **Layers.** `prepare.py` can lay recordings over each other (`with` in `sources.json`), since several sounds were not to be had as one recording (the whip is a swish and a short shot).
- **Fewer files:** 68, `dice-roll` with 2 variants.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| code thread (cloud) | 2026-12-26T11:20:45-05:00 | 2026-12-26T17:44:21-05:00 | 6h 24m, much of it waiting for Christian to listen | 1b53f7de and the `APP: APP-244` commits after it, PR 278 | P1 to P4 built, CI green, sound checked on the built web page in Chromium and WebKit; two rounds of listening, 18 picks. Left: four sounds. amended |
| code thread (cloud) | 2026-12-26T17:57:17-05:00 | 2026-12-26T18:00:00-05:00 | 3m, then CI | `APP: APP-244 the last four sounds` | the third round's picks: every cue has its sound |

## Outcome (2026-12-26)
**Intent.** Christian wanted sound effects for the interface and for unit actions: recorded, realistic, free to give away in a public repo.

**Applied solution.** 72 CC0 files (about 0.8 MB), each with its page, author, licence and hash in `tools/sounds/sources.json`, made by `tools/sounds/prepare.py`. The engine turns each animation into timed cues (`play/SoundCues.kt`, no state, the protocol unchanged); the app plays them (`Sounds.kt`: `Sounds`, `SoundRun`, `TapSound`) through SoundPool on Android and Web Audio on the page. Buttons, confirm, back, refused taps, Your turn, Victory and Defeat sound too. Two volumes in Options, Medium at first. PR 278 and the last four sounds after it. Tests: `SoundCuesTest`, `SoundRunTest`, `TapSoundTest`, `SoundFilesTest`, `OptionsTest`, and a sound check of the built site in `tools/test_web_browsers.mjs` (Chromium must play; WebKit did too; in Firefox the audio did not start on the CI machine, maybe for want of a sound device). Differences from the plan: see the Amendment. Christian picked every sound in three rounds.

**Left out.** Nothing. The bow and the whip are layered from other recordings, since no CC0 one of either was found.

**Phone test:** APP-244 in 07.
