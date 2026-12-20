# Eye view: aiming a point-targeted action from the model's eyes (plan)

Backlog ID: APP-13 (open: phases 4-6 and the last 1% crosshair disagreement; see 03). Added 2026-12-13; this plan predates fixed IDs.

Written against commit 043cf80 (2026-12-12). No code changed. Lane: APP, with an engine part (play/, sim/).

## The feature
When the active model takes an ACTION that the rules let it aim at a point on the battlefield, the player can switch to **Eye view**: a first-person
view from the model's eyes. The player looks around, aims a crosshair at a point and confirms. Confirming sends exactly the same engine action as aiming
on the map, so no rule lives in the view.

## Decisions (Christian, 2026-12-12)
- Only ACTIONs that the rules let target a point on the battlefield or a terrain piece. Not Grenades, not Charges, not ordinary shots at a model.
- Heights in the engine's Line of Sight come before the view (option b). **Already done:** see Finding 1.
- Lowest-end phone: about 5 years old (2 GB RAM, Android 9 or later).
- A point is a cell centre (1" cells) for now; free points are a later SIM item.
- Rend the World is in scope, after the BLAST shots.
- Order: tap-a-point on the map (phase 2) ships before Eye view.
- **Follow the shot** (added 2026-12-12): after Confirm, the camera follows the projectile in flight to where it lands, as in sniper games that follow
  the bullet. Phase 5.

## What the code already has (checked on 043cf80)
1. **Line of Sight is 3D, from the eyes.** Tabletop movement P4 (`Sight.kt`, Rulebook p.15 and p.19) looks from `Geometry.eyeHeight(baseMm)`
   (0.9 x `bodyHeight`, from the base size) above the surface the model stands on, over the centre of its base. Walls, terrain tops, banks and smoke
   block it. Trenches are corridors between raised banks, so heights already cover them. `GameState.seesPoint(m, p)` checks the 1mm point at a cell
   centre. **Option (b) needs no new engine work.** The camera goes at exactly that eye height, so what the player sees is what the rules use.
2. **A 3D renderer exists.** The HD-2D table (`docs/hd2d-spike.md`) uses Filament 1.75.1 (`app/.../TableRenderer.kt`, `HdBoard.kt`). Its camera and
   picking maths are in the engine (`play/TableCamera.kt`, `TableSprites.kt`, tests in `TableViewTest`). Models are upright pictures facing the camera,
   the same shape `Sight` uses for their bodies. **This settles the earlier choice between Compose Canvas and OpenGL: reuse the Filament view.**
   Nothing new to add, and it already handles heights, walls and trench banks correctly.
3. **Point shots exist in the engine but not for a human player** (backlog item "APP (9f11313, F3 follow-up)"). `pointBlast(w)` is true for a Ranged
   BLAST weapon that is not a Grenade (Rulebook p.24 BLAST, and the Grenades section: Grenades "cannot target a point on the battlefield"). The engine
   also has `canShootPoint`, `pointContext` (Aim, Elevated position, long range), `pointArea`, `areaOdds`, and `Action.Shoot(-1, weaponId, at = pos)`.
   The AI uses them (`pointShots`). `InteractiveSession` has no call for them, and there is no tap-a-point mode on the 2D map.

## Which ACTIONs target a point (books in `rules/`, searched 2026-12-12)
| ACTION | Source | Engine today | In Eye view |
|---|---|---|---|
| Shoot a Ranged BLAST weapon that is not a Grenade (Grenade Launcher, M.U.R.A.D. Bombard, and any other such weapon in the data) | Rulebook BLAST (p.24) | `canShootPoint` etc. (point = a cell centre) | Yes |
| Rend the World (Spear of Apollyon): a 12" line, 1mm wide, to a point on the battlefield, a terrain piece or a model's base in Line of Sight | Court, Wrath (p.38 per the engine comment) | Only offered at enemy models (`Action.Cast("rend-the-world", id, 0, "x,y:n")`); the engine pairs the dice | Yes, once the engine accepts any point (phase 1) |
| Scatter direction, and Court rules that move a BLAST attack "in a direction of your choice" | Rulebook BLAST; Court | Engine decides | No: not chosen from the model's eyes |
| Grenades with BLAST | Rulebook Grenades | Model targets only | No (decided) |

No other rule in the eleven books says to target a point (searched: "point on the battlefield", "any point", "target a point", and placing things
within Line of Sight). The checker lists only these in its report; Christian to approve.

## Plan

### Phase 1: engine and session API (engine; tests; about 1 conversation)
- `InteractiveSession`: `pointWeapons()` (the active model's weapons and ACTIONs that can target a point now), `previewPoint(what, at)` returning a
  `PointPreview` (legal or not, with a reason: out of range, no Line of Sight, a wall, a model there so target the model; range band; hit chance from
  `areaOdds`; the `pointArea` cells and the models it would catch), and `shootPoint(weaponId, at)`. Undo works as for any action.
- Rend the World: accept any point in Line of Sight within 12" (the Cast detail already carries `x,y:n`), not only enemy positions. Keep the AI's
  choices as they are. Test citing Court p.38: a line to an empty point that touches two models.
- A point is a **cell centre** (`Pos`), like the engine's point shots today. The crosshair snaps to the centre of the cell it hits (agreed 2026-12-12).
- Tests: preview reasons, a legal point shot through the session, and Undo.

### Phase 2: tap-a-point on the maps (APP; the F3 backlog item)
- In the Shoot flow, a point weapon gets "Aim at a point": tap a cell on the 2D map or the HD-2D table. The `pointArea` tint, the odds bar and a
  Confirm button show. This is the smaller half, uses the same API, and is the fallback when Eye view is not wanted. It closes backlog item F3.

### Phase 3: the eye camera (engine, `play/`)
- `EyeCamera(eye, yaw, pitch)`: `eye` = the model's spot (`ModelState.at`) plus `standing(cell)` + `Geometry.eyeHeight(baseMm)`, the same point
  `Sight` looks from. Free yaw; pitch limited to about -60 to +30 degrees; vertical FOV about 60 degrees; near plane about 0.05". It shares `V3`,
  `project` and `ray` with `TableCamera` (an interface, or `TableCamera` gains an eye mode).
- Picking for a first-person ray: `TableCamera.pickPoint` steps only down to the ground and runs long on level rays. Add a grid walk (DDA) bounded by
  the table that returns the first cell whose wall side or top the ray hits. Hitting a wall answers "a wall" (not a legal point).
- Starting direction: the target the player had chosen, else the nearest enemy in range, else the centre of the enemy's deployment zone.
- Tests: the camera's eye equals `Sight`'s eye for each base size and for a model on a bank or in a trench corridor. The crosshair ray from the eye to a
  cell centre hits that cell first exactly when `seesPoint` is true (sampled cells on standard maps; any mismatch names the cell). Level and upward rays
  end.

### Phase 4: the Eye view screen (APP: `HdBoard.kt`, `TableRenderer.kt`, `GameScreen.kt`, `Sidebar.kt`)
- Entry: an **Eye view** button next to "Aim at a point" (phase 2), from either the 2D map or the HD-2D table. Back returns with the aimed point kept.
- Renderer: an eye mode in `TableRenderer.applyCamera` (look from the eye along `forward`). Depth of field and the tilt-shift blur are off in eye view
  (the miniature blur makes no sense at eye height). The active model's own picture and ghost are hidden. Pictures still face the camera.
- On screen: a crosshair in the middle; drag to look; tap to aim at that spot. The aimed cell's `pointArea` is laid on the table (`setHighlights`), plus
  a range ring at the weapon's range. A label shows the `PointPreview`: hit chance and models caught, or the reason it is illegal, in the same words as
  the map. A small inset of the 2D map shows the model and its field of view. Buttons: Confirm (sends `shootPoint`) and Back.
- Rend the World: the line is drawn from the model to the crosshair, the models it touches are listed, and the number of Sin Markers to spend is chosen
  before Confirm.
- Speed: in eye view render only when the camera or the aim changes (the HD-2D view renders every frame today; see `docs/hd2d-spike.md` gaps).
- Never for AI turns. In hot-seat, only for the side whose turn it is.

### Phase 5: follow the shot (engine report, then APP)
After Confirm, the camera leaves the model's eyes and follows the projectile to where it lands, then shows the result.
- **Engine first: the landing point must be reported.** Today `doShootPoint` (and `blastResolve` for a BLAST shot at a model) decide the hit, the
  scatter point and the victims, but the scatter point only reaches the log text (`note("... scatters N\" to x,y")`). Add a structured
  `ShotFlight` for the app: the shooter's id and eye point, the aimed point, the landing point (the aimed point on a hit, the scatter point, or none
  on a plain miss), whether it scattered, and the models caught. It is reported with the attack's `RollEvent`s through the session, so Undo and the
  log are unchanged. Tests: a hit lands on the aimed cell; a SCATTER miss lands on the cell the log names (`ScriptedRng`); a non-SCATTER miss lands
  nowhere.
- **The flight path (engine, `play/`, pure maths so it is testable):** from the muzzle (the eye point, a little forward) to the landing point. A
  direct shot flies straight along the sight line (clear by definition). An arcing weapon (Grenade Launcher, Bombard) flies a parabola, raised until
  no segment of it is blocked by `Sight.blocker`. A scattered shot flies towards the aimed point and bends in its last third to the landing point,
  with the same check. Test: no path on the standard maps passes through a wall or a terrain top.
- **The camera (APP, `TableRenderer`):** a chase camera a little behind and above the projectile, looking along its flight; normal speed at first,
  slowing down over the last fifth of the flight, as in sniper games; on impact, a short turn round the blast, with
  the existing fire and blast effects, then back to the view the player came from. The dice and the results (the `pointArea` tint, who is hit) show
  after the impact, so the flight builds the suspense; the engine has already resolved everything, so nothing waits on the animation.
- **The projectile:** a small shell model or picture with a smoke trail (like the embers). Rend the World has no projectile: the camera sweeps along
  the 12" line as it opens instead.
- **Control:** a tap skips to the result. Options > In a match > "Follow the shot": Always / Only from Eye view (default) / Off. AI shots do not
  follow by default (an option can turn them on later). It renders every frame while in flight (2 to 3 seconds), then stops.
- Length: about 2 to 3 seconds in all; the skip must work at once, as the activation-end pause does.

### Phase 6: check on a phone
- Lowest-end phone (about 5 years old): eye view holds about 60 fps while dragging and does not drop below 45. If it does, turn off SSAO and soft
  shadows in eye view first.
- Standing in a trench corridor, on a bank, behind a wall: a point the view shows as visible is accepted, and one shown as hidden is refused.
- Pictures are not upside down (the open uv question in `docs/hd2d-spike.md`).
- Follow the shot: smooth on the lowest-end phone; the shell never passes through a wall or a bank; a scattered shot lands where the log says; a tap
  skips at once; Undo after the shot goes back to before it.

## Open questions
None left from the first round (answered 2026-12-12, see Decisions).

## Proposed backlog items
- SIM/APP: session API for point-targeted ACTIONs (`pointWeapons`, `previewPoint`, `shootPoint`); Rend the World at any point in Line of Sight within
  12" (Court p.38). Phase 1 of `docs/plans/2026-12-12-fps-targeting-view.md`.
- APP: tap-a-point mode on the 2D map and HD-2D table for point shots (replaces the F3 follow-up item). Phase 2.
- APP: Eye view for point-targeted ACTIONs (eye camera, first-person picking, renderer eye mode, screen). Phases 3 and 4.
- SIM/APP: follow the shot: engine `ShotFlight` report (landing point, scatter, models caught), flight path, chase camera with slow-down near
  impact, tap to skip, "Follow the shot" option. Phase 5.
- TEST: the eye camera's crosshair agrees with `seesPoint` on sampled cells of the standard maps. Phase 3.
- APP: check on the phone: eye view and follow-the-shot speed on the lowest-end phone, the view against the engine in trenches, on banks and behind
  walls, and the shell's path. Phase 6.
- SIM (later): free points (`Pt`) for point shots instead of cell centres (agreed: cell centres for now).

## Amendment (2026-12-14, APP-58)
Checked against commit 669d1a9 (Team account). APP-58 suggested APP-51 already holds the dice until the followed shot lands. **It does not.** The roll strip's dice settle on the Strike's own timeline (`StrikeFx.hitAt`, APP-51), but the follow camera runs its own fixed time from when the flight appears: `renderer.followShot(path, if (f.arcing) 2200 else 1400)` (`HdBoard.kt`, the APP-13 phase 5 block). The two are not tied, so the dice can settle before or after the shell lands.

Change to "holding the dice until impact": instead of holding the dice, **time the camera to the dice**. Give `followShot` the time left until the shell's landing on the running Strike (`Projectiles.plan(...)` for the same Motion gives the shell's `landMs`; subtract the Fx's elapsed time) instead of 1400 / 2200 ms, with a floor of about 600 ms so a very short Strike still reads. The camera, the shell and the hit dice then arrive together. Add the check to the phase 6 phone list: "the camera reaches the blast as the hit dice stop".

Also seen while checking: "follow the shot with the landing point from the engine" looks done (`HdBoard.kt` aims at `ShotFlight.landing ?: aimed`, and `ShotPath` bends through the scatter). Confirm it on the phone and drop it from the list if so.

## Amendment (2026-12-17, code)
**Recommended model:** [Opus]. Christian (2026-12-17): every plan states the model to start it with; the tag on its 03 line.

## Progress (moved from the 03 entry on 2026-12-18, verbatim)
- **APP-13** [THREAD] [Opus] (also SIM; plan 2026-12-12; phase 3 done d096947): Eye view: aim a point-targeted ACTION from the model's eyes. Done: `play/EyeCamera.kt` (eye, yaw/pitch, rays, what the crosshair lands on) and `EyeCameraTest` (agrees with `seesPoint` on over 99% of sampled lines; the rest are lines through cell corners and a few long lines). Phase 4 core (2026-12-13): a 👁 button in the 3D view while aiming at a point switches to the model’s eyes (its own picture hidden, the miniature blur off, pictures facing the eye); drag looks around, a tap aims at the cell under it (walls and sky aim at nothing), a crosshair in the middle and a gold ring on the aimed cell; the same preview line and ✔ / ✕ as the map; ⤢ goes back with the point kept. Phase 4 rest and phase 5 (2026-12-13): range ring, 👁 from the 2D map (switches to 3D); `ShotFlight` (the engine reports where a point shot or a scattered BLAST came down, `ShotFlightTest`), `ShotPath` (straight, lobbed or bent flight clear of every wall and top, `ShotPathTest`), the chase camera with a shell, slowing over the last fifth, tap to skip, Options > Follow the shot (Always / From Eye view / Off). The 2D-map inset, drawing only on change, the follow camera timed to the hit dice and the crosshair (0.2% left) done 2026-12-15 (4d8264f). Left: the phone check on a 2 GB Android 9 phone (phase 6), with the landing point. Plan: `docs/plans/2026-12-12-fps-targeting-view.md`.

## Execution log (APP-13)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-15T02:21:02-05:00 | 2026-12-15T03:46:13-05:00 | 1h 25m | 4d8264f | phases 4 and 5 done; left: phase 6 (phone) |

Started 2026-12-15T02:21:02-05:00 · Resolved 2026-12-15T03:46:13-05:00 · Elapsed 1h 25m · Active 1h 25m

## Outcome (2026-12-15): APP-13
- **Intent:** finish the Eye view and the followed shot except the phone check.
- **Applied solution (4d8264f):** the follow camera takes the time left until the shell of the running Strike lands (`Projectiles.followMs`, at least 600 ms; the old 1400 or 2200 ms when no Strike is playing); a small map in the Eye view with the model, its field of view and the aimed cell; in the Eye view a frame is drawn only when something changed; the crosshair treats corner ties and rays rising onto higher ground as Line of Sight does.
- **Result:** crosshair and `seesPoint` disagree on 64 of 30,166 sampled lines (0.2%), down from 208 (0.7%). The rest go exactly through a corner or skim a ledge by under a millimetre.
- **Tests:** one in `ProjectilesTest`, one in `EyeCameraTest`, whose limit is now 0.3%. Full run: 1601 tests, 0 failed, and TemplateSynergyTest passed. Drawing on change and the small map were not seen on a device.
- **Left out:** the last 0.2% (the engine decides what is legal; the crosshair only picks the cell). A shot that catches nobody has no Strike to time to (APP-62). **Phone test:** 07 APP-13.

## Outcome (2026-12-19): APP-13 closed
- **Intent:** aim a point-targeted ACTION from the model's eyes, and follow the shot.
- **Applied solution:** phases 1 to 5: the session API for point ACTIONs, tap-a-point on both maps, `play/EyeCamera.kt` (`EyeCameraTest`), the Eye view screen (d096947 and the 2026-12-13 sessions), `ShotFlight` and `ShotPath`, the chase camera timed to the shell's landing, the Eye view's small map and drawing only on change (4d8264f). Details in "Progress" and the 2026-12-15 Outcome above.
- **Left out:** phase 6, the phone check on the oldest phone: 07 "APP-13 (phase 6)". Christian closed the item without it (2026-12-19, plans audit, `docs/plans/2026-12-19-plans-audit.md`). A failure there is a 06 finding (phase 6: turn off SSAO and soft shadows in the Eye view first). The last 0.2% crosshair disagreement stays as the 2026-12-15 Outcome says. APP-102 (backlog) offers the Eye view for every ranged attack.
- **Phone test:** 07 "APP-13 (phase 6)".
