"""Praetor, baked at 96 px: Sword-Axe and Pistol in the base rows, one attack row per Court weapon it can take."""
import bake as B
import praetor_unit as PU
import items as I

LIB = {"idle": PU.anim_idle, "move": PU.anim_move, "fly": PU.anim_fly, "charge": PU.anim_charge, "cast": PU.anim_cast,
       "hit": PU.anim_hit, "down": PU.anim_down, "death": PU.anim_death, "fight": PU.anim_fight1h, "fight2h": PU.anim_fight2h,
       "shoot_pistol": PU.anim_shoot_pistol, "shoot_long": PU.anim_shoot_long, "shoot_heavy": PU.anim_shoot_heavy, "throw": PU.anim_throw}
EVENTS = {"fight": {"hit": 3}, "fight2h": {"hit": 5}, "shoot_pistol": {"fire": 3}, "shoot_long": {"fire": 4},
          "shoot_heavy": {"fire": 2}, "throw": {"throw": 4}, "cast": {"cast": 7}, "death": {"gone": 12}}
FPS = {"idle": 8, "move": 9, "fly": 10, "charge": 13, "fight": 12, "fight2h": 11, "shoot_pistol": 10, "shoot_long": 10,
       "shoot_heavy": 12, "throw": 11, "cast": 10, "hit": 10, "down": 10, "death": 10}
LOOPS = {"idle", "move", "fly", "charge"}
WEAPONS = [k for k in PU.KIT if I.ITEMS[k][1]["pose"] in B.FAMILY]

if __name__ == "__main__":
    import time
    t0 = time.time()
    import detail
    detail.apply("praetor")
    k = B.set_scale(50)
    rows = B.plan_rows(["idle", "move", "fly", "charge", "cast", "hit", "down", "death"], WEAPONS,
                       {"melee": "sword-axe", "ranged": "pistol"}, LIB, EVENTS, FPS, LOOPS)
    sheet, atlas = B.build("praetor", rows, k, B.standard_body, meta={"baseMm": 50, "default": {"melee": "sword-axe", "ranged": "pistol"}})
    print(sheet.size, len(atlas["animations"]), "rows", round(time.time() - t0, 1), "s")
    print(B.edge_report("praetor")[:8])
