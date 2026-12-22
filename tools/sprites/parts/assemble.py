"""APP-146: the assembly. The parts of a figure (`paint.Pen` drawings) are placed on the joints of a pose (`poses.skeleton`) from the back to
the front, and the finished picture goes through `convert.py`.

`python assemble.py poses [folder]` draws every row of the biped as a mannequin: one GIF a row and all of them in one."""
import math, os, sys
import numpy as np
from PIL import Image, ImageDraw
import convert as C
import poses as S
from paint import Mat, Painter, Pen, bone, grounded


# ---------- effects ----------
def arc(painter, J, reach, a0):
    """a blade's trail: a crescent around the near shoulder from the angle a0 to where the tip is now, thin where the swing began"""
    o, w, a = J["n_sh"], J["weapon"], math.radians(J["a_weapon"])
    x, y = w[0] + math.cos(a) * reach - o[0], w[1] + math.sin(a) * reach - o[1]
    r, a1 = math.hypot(x, y), math.degrees(math.atan2(y, x))
    pen, n = Pen(painter, o), 22
    turn = [(math.cos(math.radians(a0 + (a1 - a0) * i / n)), math.sin(math.radians(a0 + (a1 - a0) * i / n)), i / n) for i in range(n + 1)]
    for k, col in ((10.0, (112, 118, 130)), (5.5, (176, 184, 192)), (2.0, (232, 236, 236))):
        pen.area([(r * c, r * s) for c, s, _ in turn] + [((r - k * t) * c, (r - k * t) * s) for c, s, t in reversed(turn)], col, smooth=False)


# ---------- the order of the parts ----------
def draw(figure, pose, weapon, build=None, appendages=None):
    """One frame on the big canvas. `figure` has a method for each part, called from the back to the front:
    back, far_arm, far_leg, near_leg, torso, front (what hangs over the legs), head, near_arm, hands; `weapon` is a weapons.py entry or None."""
    J = S.skeleton(pose, build, appendages, weapon)
    p = Painter()
    for fx in pose["fx"]:
        if fx[0] == "arc" and weapon:
            arc(p, J, weapon["reach"], fx[1])
    item = Pen(p, J["weapon"], J["a_weapon"])
    held = weapon and not pose["hide"]

    def arm():
        if held:
            (weapon["empty"] if pose.get("spent") and "empty" in weapon else weapon["draw"])(item)
            if "flash" in weapon and ("muzzle" in pose["fx"] or "burst" in pose["fx"] and not weapon.get("single")):
                weapon["flash"](item)
    figure.back(p, J, pose)
    if held and (pose["drop"] or pose["back"]):
        arm()
    across = pose["hf"] == "grip"      # only an arm that holds the weapon lies over the chest: a free one stays behind it in every frame
    if not across:
        figure.far_arm(p, J, pose)
    figure.far_leg(p, J, pose)
    figure.near_leg(p, J, pose)
    figure.torso(p, J, pose)
    figure.front(p, J, pose)
    if across:
        figure.far_arm(p, J, pose)
    figure.head(p, J, pose)
    front = held and not (pose["drop"] or pose["back"])
    if front and not pose["over"]:
        arm()
    if pose["hf"] == "grip":
        figure.hand(p, J, pose, "f")
    figure.near_arm(p, J, pose)
    if front and pose["over"]:
        arm()
    figure.hand(p, J, pose, "n")
    return grounded(p.px), J


# ---------- the mannequin ----------
WOOD, JOINT = Mat((190, 146, 98)), Mat((124, 86, 58))
FARW, FARJ = WOOD.far(), JOINT.far()


class Mannequin:
    """a plain wooden figure: every bone and joint of the skeleton, and nothing else"""
    build = None

    def limb(self, p, J, names, r0, r1, far):
        for a, b, w0, w1 in ((names[0], names[1], r0, r0 * 0.8), (names[1], names[2], r0 * 0.85, r1)):
            pen, n = bone(p, J, a, b)
            pen.fill([(-1, 0), (n * 0.12, w0), (n * 0.6, w0 * 0.9), (n, w1), (n + 1, 0), (n, -w1), (n * 0.6, -w0 * 0.9), (n * 0.12, -w0)], FARW if far else WOOD)
        for k, r in ((names[0], r0 * 0.75), (names[1], r0 * 0.7)):
            Pen(p, J[k]).dot((0, 0), r, FARJ if far else JOINT, line=True)

    def leg(self, p, J, s, far):
        self.limb(p, J, [s + "_hip", s + "_knee", s + "_ank"], 4.6, 2.8, far)
        Pen(p, J[s + "_ank"], J[s + "_a_foot"]).fill([(-3.4, 1), (0, 2.6), (4, 0.6), (9.5, -2.2), (9.8, -4, 1), (-3.6, -4, 1)], FARW if far else WOOD)

    def back(self, p, J, pose):
        for name, chain in J["limbs"]:
            if name.endswith(("_wing", "_tail")):
                Pen(p).stroke([J[k] for k in chain], WOOD.shade, 4)
        for name, chain in J["limbs"]:
            if name.endswith("_arm") and name not in ("n_arm", "f_arm"):
                self.limb(p, J, chain, 3.2, 2.2, name[0] == "f")

    def far_leg(self, p, J, pose): self.leg(p, J, "f", True)
    def near_leg(self, p, J, pose): self.leg(p, J, "n", False)
    def front(self, p, J, pose): pass

    def torso(self, p, J, pose):
        pen = Pen(p, J["pelvis"], -J["a_torso"])
        pen.fill([(-7.5, 5), (0, 6), (7.5, 5), (6.5, -4), (0, -6), (-6.5, -4)], WOOD)
        pen = Pen(p, J["waist"], -J["a_chest"])
        pen.dot((0, 0), 4.6, JOINT, line=True)
        pen.fill([(-10.5, 12), (-5, 15.4), (4, 15.4), (9.5, 12.5), (8, 4), (4, 0.5), (-4, 0.5), (-8, 4)], WOOD, shade=3)
        pen.stroke([(1.5, 14), (2.6, 8), (1.5, 1.5)], WOOD.shade, 1.2)

    def head(self, p, J, pose):
        x, y = J["neck"]
        Pen(p, (x, y), 0).stroke([(0, -1), (J["head"][0] - x, J["head"][1] - y)], JOINT.base, 5)
        pen = Pen(p, J["head"], -J["a_head"])
        s = pen.fill([(-6, 2), (-3, 7), (2.5, 7.4), (6, 4), (6.6, -1), (4.6, -6), (0.6, -6.6), (-4.6, -3)], WOOD)
        pen.stroke([(3.4, 5.4), (4.2, 0), (3, -5)], WOOD.shade, 1.2, on=s)          # the middle of the face: it looks right, a little to us
        pen.stroke([(-0.6, 0.8), (5.8, 0.4)], WOOD.shade, 1.2, on=s)

    def arm(self, p, J, s, far):
        self.limb(p, J, [s + "_sh", s + "_elb", s + "_hand"], 3.7, 2.4, far)

    def far_arm(self, p, J, pose):
        self.arm(p, J, "f", True)
        if pose["hf"] != "grip":
            self.hand(p, J, pose, "f")

    def near_arm(self, p, J, pose): self.arm(p, J, "n", False)

    def hand(self, p, J, pose, s):
        Pen(p, J[s + "_hand"]).dot((0, 0), 3.1, FARJ if s == "f" else JOINT, line=True)


def frame(figure, pose, weapon=None, ox=0, oy=0, **kw):
    return C.convert(draw(figure, pose, weapon, **kw)[0], ox, oy)[0]


# ---------- previews ----------
def previews(rows, folder, scale=4, cols=5, label=True):
    """rows: name -> (frames, fps, loop). One GIF a row, a one-shot row resting before it plays again, and all the rows side by side."""
    os.makedirs(folder, exist_ok=True)
    for name, (fr, fps, loop) in rows.items():
        ms = [round(1000 / fps)] * len(fr)
        if not loop:
            ms[-1] += 700
        C.gif(fr, os.path.join(folder, name.replace(":", "-") + ".gif"), ms, scale=scale)
    tick, n = 80, 60
    lines = math.ceil(len(rows) / cols)
    names = Image.new("RGBA", (cols * C.N, lines * C.N), (0, 0, 0, 0))
    d = ImageDraw.Draw(names)
    for i, name in enumerate(rows):
        d.text((i % cols * C.N + 5, i // cols * C.N + 3), name, fill=(214, 206, 190, 255))
    names = np.asarray(names).copy()
    names[..., 3] = np.where(names[..., 3] > 70, 255, 0)
    out = []
    for t in range(n):
        g = names.copy()
        for i, (fr, fps, loop) in enumerate(rows.values()):
            k = t * tick / 1000 * fps
            rest = fps * 0.7
            j = int(k % len(fr)) if loop else min(len(fr) - 1, int(k % (len(fr) + rest)))
            y, x = i // cols * C.N, i % cols * C.N
            cell = g[y:y + C.N, x:x + C.N]
            f = fr[j]
            cell[f[..., 3] > 0] = f[f[..., 3] > 0]
        out.append(g)
    C.gif(out, os.path.join(folder, "all.gif"), tick, scale=2)


if __name__ == "__main__":
    import weapons as W
    folder = sys.argv[2] if len(sys.argv) > 2 else os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "..", "build", "app-146", "poses")
    hold = {"fight": "sword-axe", "shoot_pistol": "pistol", "shoot_long": "jezzail", "shoot_heavy": "machine-gun", "throw": "frag-grenade"}
    man = Mannequin()
    rows = {}
    for r, fn in S.BIPED.items():
        w = W.WEAPONS[hold.get(r, "great-sword-axe")]
        rows[r] = ([frame(man, q, w) for q in fn()], S.FPS[r], r in S.LOOP)
    previews(rows, folder)
    print("%d rows in %s" % (len(rows), os.path.abspath(folder)))
