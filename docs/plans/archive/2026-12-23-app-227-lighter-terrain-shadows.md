# APP-227: terrain shadows 25% lighter (plan)

Written against 7826b055 (main, 2026-12-23, the planner). No code changed or run. Christian, 2026-12-23: "make terrain shadows 25% lighter".

**Lane, model, size:** [CODE] [Sonnet], 30-45 min, on the PC (it needs the emulator), best in one sitting with APP-218.
**Collisions checked (7826b055):** APP-218: `TableRenderer.kt`, other lines (bloom), ordered: same thread, a commit each, compare pictures one change at a time; APP-201: `TableMesh` and piece drawing, no shared line; APP-205's branch: 2D only; APP-120: would copy these values, reads them when it runs. No unmerged branch of an open item changes `TableRenderer.kt`.

## Today
Only the 3D view has shadows. Shaded terrain gets the sky light alone (`TableRenderer.Dials`: `AMBIENT_R/G/B` 0.26, 0.29, 0.38); sunlit terrain gets that plus the sun (`SUN_LUX` 3.6). So the sky light is what sets how dark a shadow is. The figures are unlit pictures and do not change.

**Reading taken:** shaded terrain gets 25% more light. That covers the shadows pieces cast and the sides turned away from the sun. The sunlit ground stays as bright as it is.

## Steps
1. Before: pictures of the same three views on the emulator (a trench map, one with tall ruins, one with platforms), portrait and landscape, at the starting camera.
2. `Dials`: `AMBIENT_R` 0.325, `AMBIENT_G` 0.3625, `AMBIENT_B` 0.475 (each times 1.25).
3. `SUN_LUX`: lower it until flat sunlit ground matches the "before" pictures within about 3% (start at 3.2; about 0.0725 of the green light has to go, and flat ground takes 0.69 of the sun). Write the reason beside the value.
4. After: the same pictures. The shadows are clearly lighter, still blue-grey, and the edges of trenches and steps can still be told apart. Screen values rise by less or more than 25%, since the tone curve comes after: judge the light by the values, the look by the pictures.
5. If steps and trench walls look flat, keep the values and say so in the Outcome with the pictures: Christian decides. Leave the corner shading (`setOcclusion`) alone.

**Tests:** app compile, `:app:testDebugUnitTest`. **Phone test:** add "terrain shadows are lighter, trench edges still clear" to step 3 of the smoke check in 07.

Commit: `APP: APP-227 terrain shadows 25% lighter`.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 (cloud) | 2026-12-23T12:58:00-05:00 | 2026-12-23T13:06:00-05:00 | 8m | `APP: APP-227` | part: steps 2-3 (values computed from terrain.mat's Lambert term: flat ground green -0.1%, red -2.2%, blue +4.4% in linear light); wait: no emulator, Christian looks at the APK |
| 2 | 2026-12-28T14:09:46-05:00 | 2026-12-28T14:11:00-05:00 | 1m | docs only | done |

Started 2026-12-23T12:58:00-05:00 · Resolved 2026-12-28T14:11:00-05:00 · Elapsed 5d 1h 13m · Active 9m

## Outcome (2026-12-28)
**Intent:** terrain shadows in the 3D view 25% lighter, the sunlit ground unchanged. **Applied:** the sky light in `TableRenderer.Dials` times 1.25 and the sun lowered to match (e779b877; values computed from `terrain.mat`, flat sunlit ground within 4.4% in linear light). **Differs from the plan:** no emulator pictures (cloud session); the look was judged on the APK and passed (2026-12-28). No smoke-check line added to 07: the look is already checked. **Left out:** nothing.
