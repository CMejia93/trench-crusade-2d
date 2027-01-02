# APP-290: a spell or ACTION that fails does not play as if it had worked

Written against d8d4cf18. **Model:** [Sonnet]. **Size:** about 45 minutes, one commit. **Order:** after RULES-42.

**Collisions checked (d8d4cf18):** RULES-42 (being built on the laptop, not merged): `Sidebar.kt`, `InteractiveSession.kt`, `Protocol.kt`, `MatchRecord.kt`, `Ai.kt`, `GameAttacks.kt`, `GamePreviews.kt`, `GameRolls.kt`, `HudLayoutTest.kt`, both catalogs; ordered after it (`Protocol.kt`, `InteractiveSession.kt`, `GameAttacks.kt`). APP-270 (backlog): `GameSpecials.kt`, other functions, and `Protocol.kt`; ordered, never side by side. APP-146, APP-36: `SpriteRows.kt` is only read. Open PRs 147 (APP-167) and 146 (APP-164): old, they rebase on the others.

## Why
`showCast` (`GameSpecials.kt` ~721) keeps the picture of a cast with a Success Roll in `testedMotion`, and `GameState.emit(..., success = true)` plays it (`playTested`, `GameState.kt` ~1173) whatever the roll gave. `Motion.Special` (`sim/Actions.kt` ~80) does not say which, so Necrotic Gaze and Lash of Acheron send their orb to the target and it goes off there on a failure too. A cast that is an attack is already replaced by its Strike (APP-289) and is not touched.

## Steps
1. `Motion.Special` gets `failed: Boolean = false`. The default keeps saved matches and older frames readable; follow the notes at the top of `Protocol.kt` on whether `PROTOCOL` needs the next number.
2. `emit` gets `failed: Boolean = false`, handed to `playTested`, which copies it into the motion. Set it at every roll with `success = true`: in `GameSpecials.kt` ~732, 764, 776, 813, 833, 843, 856, 881, 919, 943, 953, 967 and 1240, `ScenarioTasks.kt` ~219 and `GameAttacks.kt` ~327 (find them by search; the lines move). Take it from the roll's outcome, **never from the tone**: Devour warns when it works. At 843 (one roll for each victim) the picture counts as failed only if the first roll failed, as it plays once.
3. Where `failed`, only the caster's gesture is left:
   - `Projectiles.special` (~208): nothing flies. `FxDraw.drawSpecialFx` (~512): no beam, no mark on the target.
   - `SoundCues` (~45): the cast's sound without the hit's; if it is one sound, the one a missed attack has.
   - `CameraDirector` (~97, ~112): stays on the caster, does not go to the target.
   - `StatusEffects` (~237): nothing on the target. `SpriteRows` (~142, ~211): gesture and facing as now.
4. The words: if the deed's text (`InteractiveSession.kt` ~1727) reads as done, it gets a failed form in `en.json` and `es.json`. The dice already show the failure, so change nothing else.

## Tests
- Engine: with `ScriptedRng`, a failed and a passed Necrotic Gaze, a failed Devour and a failed Torture: one `Motion.Special` each, `failed` as rolled. An old frame without the field reads as not failed.
- App: `Projectiles` gives no projectile for a failed special and today's for a passed one; the camera's focus stays on the caster; the sound test for both.
- Run: `runtests.py --quick --focus`, the app compile, `:app:testAndroidHostTest`, CI. Look once at the web page, 2D and 3D: a failed Necrotic Gaze.

**07:** one line in the smoke test's step on spells: on a failed roll nothing flies to the target.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2027-01-01T22:37:00-05:00 | 2027-01-01T22:55:13-05:00 | 18m | 082906d1 | done |

Started 2027-01-01T22:37:00-05:00 · Resolved 2027-01-01T22:55:13-05:00 · Elapsed 18m · Active 18m

## Outcome (2027-01-01)
**Intent.** A spell or ACTION whose Success Roll fails must not play as if it had worked.

**Applied solution.** `Motion.Special.failed`, set from every roll that plays a held cast picture (`emit`, `riskySuccess` included, which the plan did not list). A failed cast throws nothing, draws only a grey ring on the caster in 2D, sounds like a miss, and the camera stays on the caster. `PROTOCOL` 48; a match saved with 47 still opens. The deed texts are names of the ACTION, so none changed. Tests: `FailedCastTest`, one in `SoundCuesTest`; quick suite, app compile and app tests green. Commit 082906d1.

**Left out.** The plan's look at the web page (2D and 3D) was not done: the 07 smoke step 8b covers it.

**Phone test.** 07 smoke step 8b.
