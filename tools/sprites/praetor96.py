"""Praetor, baked at 96 px: Sword-Axe and Pistol in the base rows, one attack row per Court weapon it can take."""
import bake as B
import praetor_unit as PU
import items as I

import math
import praetor as R
import praetor34 as T
import praetor64 as M

# APP-146 look brief (Court p.10): a demonic commander and magistrate of a corner of an archdevil's fiefdom; Yoke Fiends muster to
# it and Hell Knights kneel. Its office shows: a heavy gold chain with the seal of its liege on the chest, a red sash of rank.
GOLD, GOLD_HI, GOLD_SH = (186, 146, 52, 255), (240, 206, 110, 255), (110, 80, 30, 255)
SASH, SASH_HI = (140, 24, 28, 255), (190, 54, 46, 255)
_torso = T.torso


def torso(d, g, p):
    _torso(d, g, p)
    B, bw = g.body, T.BW
    T.poly(d, g, [B(M.ff(16, 0.5), 16, 3.6 * bw), B(M.ff(16, 0.5), 16, 2.0 * bw), B(M.ff(1, 0.5), 1, -3.4 * bw), B(M.ff(2, 0.5), 2.6, -3.6 * bw)], SASH)
    T.line(d, g, [B(M.ff(16, 0.6), 16, 3.6 * bw), B(M.ff(2, 0.6), 2.6, -3.6 * bw)], SASH_HI)
    for k in range(9):                                                        # the chain of office
        t = k / 8
        u = 15.5 - 5.0 * math.sin(t * math.pi)
        R.disc(d, g.s(B(M.ff(u, 0.7), u, (-3.4 + 6.8 * t) * bw)), 0.9, GOLD_HI if k % 2 else GOLD)
    c = g.s(B(M.ff(9.6, 0.8), 9.6, 0))                                        # the liege's seal: a seven-pointed star
    R.disc(d, c, 2.6, GOLD_SH)
    R.disc(d, c, 2.0, GOLD)
    pts = [(c[0] + math.cos(math.radians(k * 360 / 7 - 90)) * 1.7, c[1] + math.sin(math.radians(k * 360 / 7 - 90)) * 1.7) for k in range(7)]
    for k in range(7):
        d.line([pts[k], pts[(k + 3) % 7]], fill=GOLD_HI)


T.torso = torso

LIB = {"idle": PU.anim_idle, "move": PU.anim_move, "fly": PU.anim_fly, "charge": PU.anim_charge, "cast": PU.anim_cast,
       "hit": PU.anim_hit, "down": PU.anim_down, "death": PU.anim_death, "fight": PU.anim_fight1h, "fight2h": PU.anim_fight2h,
       "shoot_pistol": PU.anim_shoot_pistol, "shoot_long": PU.anim_shoot_long, "shoot_heavy": PU.anim_shoot_heavy, "throw": PU.anim_throw}
EVENTS = {"fight": {"hit": 3}, "fight2h": {"hit": 5}, "shoot_pistol": {"fire": 3}, "shoot_long": {"fire": 4},
          "shoot_heavy": {"fire": 2}, "throw": {"throw": 4}, "cast": {"cast": 7}, "death": {"gone": 12}}
FPS = {"idle": 8, "move": 9, "fly": 10, "charge": 13, "fight": 12, "fight2h": 11, "shoot_pistol": 10, "shoot_long": 10,
       "shoot_heavy": 12, "throw": 11, "cast": 10, "hit": 10, "down": 10, "death": 10}
LOOPS = {"idle", "move", "fly", "charge"}
WEAPONS = [k for k in PU.KIT if I.ITEMS[k][1]["pose"] in B.FAMILY]

ZOOM = 1.0                    # APP-146: how much bigger the figure is drawn in its frame

if __name__ == "__main__":
    import time
    t0 = time.time()
    k = B.set_scale(50, zoom=float(__import__("os").environ.get("TC_ZOOM", ZOOM)))
    rows = B.plan_rows(["idle", "move", "fly", "charge", "cast", "hit", "down", "death"], WEAPONS,
                       {"melee": "sword-axe", "ranged": "pistol"}, LIB, EVENTS, FPS, LOOPS)
    sheet, atlas = B.build("praetor", rows, k, meta={"baseMm": 50, "default": {"melee": "sword-axe", "ranged": "pistol"}})
    print(sheet.size, len(atlas["animations"]), "rows", round(time.time() - t0, 1), "s")
    print(B.edge_report("praetor")[:8])
