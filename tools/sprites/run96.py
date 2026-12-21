"""Bake a unit module at 96 px.  The module sets its parts on import and exposes LIB, BASE_ROWS, WEAPONS, DEFAULT, BASE,
and optionally EVENTS, FPS, LOOPS, BODY, EXTRA, UID."""
import importlib, os, sys, time
import bake as B
import items as I

EVENTS = {"fight": {"hit": 3}, "fight2h": {"hit": 3}, "shoot_pistol": {"fire": 3}, "shoot_long": {"fire": 4}, "shoot_heavy": {"fire": 2},
          "throw": {"throw": 4}, "cast": {"cast": 7}, "death": {"gone": -1},  # APP-41: bake.build sets "gone" to the row's last frame
          "shoot_bow": {"fire": 4}, "shoot_tome": {"fire": 4}}
FPS = {"idle": 7, "move": 9, "fly": 10, "charge": 12, "fight": 12, "fight2h": 11, "shoot_pistol": 10, "shoot_long": 10, "shoot_heavy": 12,
       "throw": 11, "cast": 10, "hit": 10, "down": 10, "death": 10, "shoot_bow": 10, "shoot_tome": 10, "teleport": 12, "devour": 9, "sting": 12}
LOOPS = {"idle", "move", "fly", "charge"}


def run(mod, uid=None):
    m = importlib.import_module(mod)
    uid = uid or getattr(m, "UID")
    ev = dict(EVENTS, **getattr(m, "EVENTS", {}))
    fps = dict(FPS, **getattr(m, "FPS", {}))
    scale = dict(getattr(m, "SCALE", {}))
    if B.S < 128:                                       # the old size stays as it was
        scale.pop("zoom", None)
    if os.environ.get("TC_ZOOM"):                       # APP-146: try a frame fill without editing the module
        scale["zoom"] = float(os.environ["TC_ZOOM"])
    k = B.set_scale(m.BASE, **scale)
    weapons = [w for w in m.WEAPONS if I.ITEMS[w][1]["pose"] in B.FAMILY]
    rows = B.plan_rows(m.BASE_ROWS, weapons, m.DEFAULT, m.LIB, ev, fps, LOOPS | set(getattr(m, "LOOPS", ())), getattr(m, "EXTRA", None))
    import detail
    detail.apply(uid)
    t0 = time.time()
    sheet, atlas = B.build(uid, rows, k, getattr(m, "BODY", B.standard_body), meta={"baseMm": m.BASE, "default": m.DEFAULT,
                           "name": getattr(m, "NAME", uid), "variantOf": getattr(m, "VARIANT_OF", None)})
    print(uid, sheet.size, len(atlas["animations"]), "rows", round(time.time() - t0, 1), "s; edges:", B.edge_report(uid)[:5])


if __name__ == "__main__":
    run(sys.argv[1], sys.argv[2] if len(sys.argv) > 2 else None)
