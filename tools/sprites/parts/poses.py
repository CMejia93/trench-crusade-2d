"""APP-146: the poses, drawn before any figure. A pose is a skeleton in final pixels (160 px frame): x to the right, h up from the
ground, (0, 0) between the feet. The figure faces right in 3/4 view, so its right side (n, near) is on the screen's left and its left
side (f, far) on the right. Hands and feet are given, elbows and knees follow (two-bone reach), so a standing foot cannot slide off the
ground and a two-handed weapon always lies in both hands.

A row is a list of poses (dicts over REST):
  pel (x, h)       pelvis                       lean, bend, head   degrees from upright, forward positive (bend: the chest on top of lean)
  twist            -1 near shoulder drawn back .. 1 pushed forward
  fn, ff           (x, h, angle) near and far foot: where the ankle is over the sole, and how high the foot's lowest point is; angle < 0 points the toes down
  hn, hf           (x, h) near and far hand from the base of the neck; hf "grip" holds the weapon at its second grip
  wa               the weapon's angle, 0 right, 90 up; plant=x stands its tip on the ground at x (hn follows); drop=(x, h, angle) lies on its own; el_n, el_f, kn_n, kn_f: which way a joint bends
  hand_n, hand_f   grip, open or fist; torso upright or bent; skull level, bowed or back (which drawn part is used)
  fx               ("arc", from) a blade's trail from that angle; "muzzle", then "burst" for the next shots of a gun that fires many; hide=1 the weapon has left the hand; spent=1 the shot is gone (a rocket)
  back, over       the weapon passes behind the body; over the near arm (under the hand)
"""
import math

BUILD = dict(thigh=20, shin=19, ankle=4, upper=15, fore=14, spine=26, neck=9, sh_n=-10, sh_f=9, hip=4, height=43.5)
DEPTH = 3            # the far foot stands this much higher on the screen: the ground is seen from a little above
APPENDAGES = dict(arms=2, legs=2, wings=0, tails=0, heads=1)

REST = dict(pel=(0, 43), lean=2, bend=2, head=2, twist=0.0, fn=(-8, 0, 0), ff=(9, 0, 0), hn=(-17, -21), hf=(14, -24), wa=96, plant=None, drop=None,
            hand_n="grip", hand_f="fist", torso="upright", skull="level", fx=(), hide=0, back=0, over=1)


def P(base=None, **kw):
    return dict(base or REST, **kw)


def mix(a, b, t):
    """a pose between two others"""
    out = dict(a if t < 0.5 else b)
    for k in ("pel", "lean", "bend", "head", "twist", "fn", "ff", "hn", "hf", "wa"):
        x, y = a[k], b[k]
        if isinstance(x, str) or isinstance(y, str):
            continue
        out[k] = tuple(p + (q - p) * t for p, q in zip(x, y)) if isinstance(x, tuple) else x + (y - x) * t
    out["fx"] = ()
    return out


# ---------- the skeleton ----------
def _dir(a):
    a = math.radians(a)
    return math.cos(a), math.sin(a)


def _reach(a, b, l1, l2, side):
    """the joint between a and b (an elbow or a knee) on the given side, and b pulled in when it is out of reach"""
    dx, dy = b[0] - a[0], b[1] - a[1]
    d = math.hypot(dx, dy) or 1e-6
    r = min(max(d, abs(l1 - l2) + 0.5), l1 + l2 - 0.05)
    b = (a[0] + dx / d * r, a[1] + dy / d * r)
    ux, uy = dx / d, dy / d
    t = (l1 * l1 - l2 * l2 + r * r) / (2 * r)
    o = math.sqrt(max(0.0, l1 * l1 - t * t)) * side
    return (a[0] + ux * t - uy * o, a[1] + uy * t + ux * o), b


def skeleton(p, build=None, appendages=None, weapon=None):
    """Joints by name in final pixels, and `limbs`: the bone chains the figure must draw, exactly those of its appendages."""
    b = dict(BUILD, **(build or {}))
    ap = dict(APPENDAGES, **(appendages or {}))
    if ap["legs"] != 2 or ap["heads"] != 1:
        raise NotImplementedError("a body type with its own table: %s" % ap)
    w = dict(dict(reach=40, off=-7), **(weapon or {}))
    J, limbs = {}, []
    px, ph = p["pel"]
    ph *= b["height"] / BUILD["height"]
    lean = p["lean"]
    J["pelvis"] = (px, ph)

    def up(o, a, d):
        return o[0] + math.sin(math.radians(a)) * d, o[1] + math.cos(math.radians(a)) * d

    def at(o, a, fwd, rise):                      # a point of the body: fwd across it, rise along it
        s, c = math.sin(math.radians(a)), math.cos(math.radians(a))
        return o[0] + fwd * c + rise * s, o[1] - fwd * s + rise * c
    J["waist"] = up(J["pelvis"], lean, b["spine"] * 0.42)
    la = lean + p["bend"]
    J["neck"] = up(J["waist"], la, b["spine"] * 0.58)
    J["head"] = up(J["neck"], min(88, la * 0.4 + p["head"]), b["neck"])
    J["a_torso"], J["a_chest"], J["a_head"] = lean, la, p["head"]
    tw = p["twist"]
    J["n_sh"] = at(J["neck"], la, b["sh_n"] + 6 * tw, -4.5)
    J["f_sh"] = at(J["neck"], la, b["sh_f"] - 5 * tw, -3)
    J["n_hip"], J["f_hip"] = at(J["pelvis"], lean, -b["hip"], -1), at(J["pelvis"], lean, b["hip"], 0)

    # legs
    for s, z in (("n", 0), ("f", DEPTH)):
        x, h, a = p["f" + s]
        c, sn = _dir(a)
        h -= min(0.0, 9.8 * sn, -3.6 * sn, 6.5 * c)          # a tilted foot stands on its toes, its heel or (lying) its instep
        ank = (x - sn * b["ankle"], h + z + c * b["ankle"])
        J[s + "_knee"], J[s + "_ank"] = _reach(J[s + "_hip"], ank, b["thigh"], b["shin"], p.get("kn_" + s, 1))
        J[s + "_a_foot"] = a
        limbs.append((s + "_leg", [s + "_hip", s + "_knee", s + "_ank"]))

    # the weapon and the arms
    nk = J["neck"]
    wa = p["wa"]
    d = _dir(wa)
    if p["plant"] is not None:
        hn = (p["plant"] - d[0] * w["reach"], -d[1] * w["reach"])
    else:
        hn = (nk[0] + p["hn"][0], nk[1] + p["hn"][1])
    J["n_elb"], J["n_hand"] = _reach(J["n_sh"], hn, b["upper"], b["fore"], p.get("el_n", -1))
    if p["hf"] == "grip":
        hf = (J["n_hand"][0] + d[0] * w["off"], J["n_hand"][1] + d[1] * w["off"])
    else:
        hf = (nk[0] + p["hf"][0], nk[1] + p["hf"][1])
    J["f_elb"], J["f_hand"] = _reach(J["f_sh"], hf, b["upper"], b["fore"], p.get("el_f", -1))
    limbs += [("n_arm", ["n_sh", "n_elb", "n_hand"]), ("f_arm", ["f_sh", "f_elb", "f_hand"])]
    if p["drop"]:
        J["weapon"], J["a_weapon"] = p["drop"][:2], p["drop"][2]
    else:
        J["weapon"], J["a_weapon"] = J["n_hand"], wa

    # more arms, wings and tails: as many as the appendages say, moving with the body
    for i in range(1, ap["arms"] // 2):
        for s, x0, x1 in (("n", b["sh_n"] + 1, -20), ("f", b["sh_f"] - 1, 20)):
            k = f"{s}{i + 1}"
            J[k + "_sh"] = at(nk, la, x0, -4 - 7 * i)
            J[k + "_elb"], J[k + "_hand"] = _reach(J[k + "_sh"], at(nk, la, x1, -8 - 12 * i), b["upper"], b["fore"], -1)
            limbs.append((k + "_arm", [k + "_sh", k + "_elb", k + "_hand"]))
    lift = p.get("wing", 0.6)
    for i in range(ap["wings"]):
        s, side = ("n", -1) if i % 2 == 0 else ("f", 1)
        k = f"{s}w{i // 2 + 1}"
        J[k + "_root"] = at(nk, la, side * 3 - 3, -6 - 5 * (i // 2))
        J[k + "_mid"] = at(J[k + "_root"], la, side * 18, 4 + 16 * lift)
        J[k + "_tip"] = at(J[k + "_mid"], la, side * 20, -14 + 22 * lift)
        limbs.append((k + "_wing", [k + "_root", k + "_mid", k + "_tip"]))
    for i in range(ap["tails"]):
        k = f"t{i + 1}"
        J[k + "_1"], J[k + "_2"], J[k + "_3"] = at(J["pelvis"], lean, -4, -1), at(J["pelvis"], lean, -17, -12 + 5 * i), at(J["pelvis"], lean, -31, -6 + 9 * i)
        limbs.append((k + "_tail", [k + "_1", k + "_2", k + "_3"]))
    J["limbs"] = limbs
    return J


# ---------- the biped's rows ----------
def idle():
    return [P()] * 8                              # one still frame; calm_idle adds the breath


def _step(t, stride, lift):
    """a foot over one stride: on the ground from front to back, then lifted forward"""
    t %= 1.0
    if t < 0.5:
        x, h = stride * (1 - 4 * t), 0.0
        return x, h, 0.0 if t > 0.06 else 8.0
    u = (t - 0.5) * 2
    return -stride * math.cos(math.pi * u), lift * math.sin(math.pi * u), -34 * math.sin(math.pi * min(1.0, u * 1.4)) * (1 - u) + 10 * u


def move():
    out = []
    for i in range(8):
        t = i / 8
        s = math.cos(2 * math.pi * t)             # 1 when the near foot is in front
        fn, ff = _step(t, 12, 7), _step(t + 0.5, 12, 7)
        swing = math.sin(math.radians(20 + 20 * s)), math.cos(math.radians(20 + 20 * s))      # the free arm hangs from its shoulder and swings against its leg
        out.append(P(pel=(0, 41.5 + 1.3 * abs(math.sin(2 * math.pi * t))), lean=6, bend=3, head=0, twist=-0.25 * s, fn=(fn[0] - 2, fn[1], fn[2]), ff=(ff[0] + 2, ff[1], ff[2]),
                     hn=(-16 - 2 * s, -20 + abs(s)), wa=100 + 3 * s, hf=(9 + 25 * swing[0], -4 - 25 * swing[1]), hand_f="fist"))
    return out


def charge():
    out = []
    for i in range(6):
        t = i / 6
        s = math.cos(2 * math.pi * t)
        fn, ff = _step(t, 21, 15), _step(t + 0.5, 21, 15)
        out.append(P(pel=(-4, 38.5 + 2.5 * abs(math.sin(2 * math.pi * t))), lean=20, bend=7, head=-4, twist=-0.3 * s, fn=(fn[0] - 5, fn[1], fn[2] * 1.4), ff=(ff[0] - 1, ff[1], ff[2] * 1.4),
                     hn=(-19 - s, -10 + 2 * s), wa=128 + 4 * s, hf=(15 + 9 * s, -15 + 5 * s), hand_f="fist", torso="bent"))
    return out


def hit():
    r1 = P(pel=(-2, 42), lean=-9, bend=-6, head=-14, twist=0.3, hn=(-20, -13), wa=112, hf=(20, -8), skull="back", fn=(-10, 0, 0))
    r2 = P(pel=(-5, 40), lean=-14, bend=-8, head=-16, twist=0.4, hn=(-21, -9), wa=126, hf=(21, -3), skull="back", fn=(-17, 0, 0))
    r3 = P(pel=(-4, 40.5), lean=2, bend=5, head=8, hn=(-17, -18), wa=106, hf=(15, -19), skull="bowed", fn=(-15, 0, 0))
    return [r1, r2, mix(r2, r3, 0.6), r3, P()]


KNEEL = dict(over=0, pel=(-3, 22), fn=(-23, 0, -52), ff=(12, 0, 0))


def down():
    a = P(pel=(-2, 41), lean=-8, bend=-6, head=-12, hn=(-19, -14), wa=108, hf=(18, -8), skull="back")
    b = P(pel=(-2, 34), over=0, lean=8, bend=8, head=8, hn=(-2, -21), wa=14, hf=(14, -16), skull="bowed", fn=(-14, 0, -14), ff=(11, 0, 0))
    c = P(**KNEEL, lean=16, bend=12, head=14, plant=43, wa=-46, hf=(14, -21), skull="bowed", torso="bent")
    d = P(c, pel=(-3, 21.5), lean=22, bend=18, head=24, plant=44, wa=-41, hf=(12, -23))
    e = P(d, lean=24, bend=20, head=28)
    return [a, b, c, d, e, d]


def death():
    """struck, the weapon falls, to the knees, then forward onto the face"""
    a = P(pel=(-6, 41), lean=-12, bend=-8, head=-16, twist=0.3, hn=(-21, -10), wa=120, hf=(20, -4), skull="back")
    b = P(pel=(-8, 36), lean=-4, bend=-4, head=-10, hn=(-18, -16), hf=(17, -16), skull="back", fn=(-18, 0, 0), ff=(6, 0, 0), hand_n="open", drop=(8, 24, 24))
    k = P(pel=(-12, 22), lean=6, bend=10, head=20, hn=(-12, -27), hf=(13, -26), skull="bowed", fn=(-33, 0, -58), ff=(-26, 0, -58), hand_n="open", drop=(17, 5, 0))
    t = P(k, pel=(-14, 24), lean=38, bend=14, head=26, hn=(2, -27), hf=(16, -25), torso="bent")
    f = P(t, pel=(-13, 16.5), lean=66, bend=8, head=58, hn=(6, -21), hf=(24, -17), fn=(-50, 0, -66), ff=(-46, 0, -66))
    g = P(t, pel=(-12, 10), lean=84, bend=2, head=80, hn=(-24, -3), hf=(31, -4), fn=(-52, 1, -160), ff=(-46, 0, -165), kn_f=-1, torso="upright")
    h = P(g, pel=(-12, 10), lean=85, head=84, hn=(-25, -3), hf=(31, -5))
    return [a, b, k, t, f, g, h, h]


GUARD = dict(over=0, pel=(-4, 41), fn=(-14, 0, 0), ff=(11, 0, 0))
STEP = dict(pel=(-7, 37), fn=(-26, 0, -8), ff=(13, 0, 0))


def fight():
    r = P(dict(REST, **GUARD), over=1, lean=4, hn=(-18, -20), wa=100, hf=(15, -17))
    w = P(r, pel=(-7, 41), lean=-5, bend=-2, head=2, twist=-0.7, hn=(-19, -2), wa=118, hf=(19, -9))
    pk = P(w, lean=-8, hn=(-17, 10), wa=146, hf=(20, -6))
    s = P(r, **STEP, lean=14, bend=8, head=-6, twist=0.9, hn=(20, -1), wa=16, hf=(10, -18), torso="bent", fx=(("arc", 138),))
    f = P(s, lean=18, bend=10, hn=(17, -17), wa=-34, fx=(("arc", 30),))
    h = P(f, fx=(), hn=(14, -20), wa=-42)
    return [r, w, pk, s, f, h, mix(h, r, 0.6), r]


def fight2h():
    r = P(**GUARD, lean=4, twist=0.2, hn=(9, -19), wa=56, hf="grip", hand_f="grip")
    w = P(r, pel=(-7, 41), lean=-4, bend=-2, head=2, twist=-0.5, hn=(-3, -4), wa=112)
    pk = P(w, pel=(-8, 41), lean=-8, bend=-4, twist=-0.3, hn=(-2, 13), wa=150, back=1)
    s = P(r, **STEP, lean=14, bend=8, head=-6, twist=0.6, hn=(16, -3), wa=18, torso="bent", fx=(("arc", 142),))
    f = P(s, lean=20, bend=12, hn=(15, -18), wa=-32, fx=(("arc", 34),))
    h = P(f, fx=(), hn=(13, -21), wa=-38)
    return [r, w, pk, s, f, h, mix(h, r, 0.6), r]


def shoot_pistol():
    r = P(**GUARD, lean=2, hn=(-9, -23), wa=-40, hf=(14, -23), hand_f="fist")
    u = P(r, twist=0.4, hn=(8, -12), wa=38)
    a = P(r, twist=1.0, lean=3, hn=(21, -2), wa=0, hf=(6, -21))
    f = P(a, lean=-1, hn=(18, 2), wa=15, fx=("muzzle",))
    return [r, u, a, f, mix(f, a, 0.5), a, u, r]


def shoot_long():
    r = P(**GUARD, lean=3, twist=0.3, hn=(0, -21), wa=52, hf="grip", hand_f="grip")
    u = P(r, twist=0.4, hn=(5, -13), wa=24)
    a = P(r, lean=7, bend=4, head=7, twist=0.5, hn=(8, -5), wa=1, skull="bowed")
    f = P(a, lean=2, bend=0, pel=(-6, 41), hn=(6, -4), wa=6, fx=("muzzle",), spent=1)
    return [r, u, a, f, P(mix(f, a, 0.5), spent=1), P(a, spent=1), P(u, spent=1), P(r, spent=1)]


def shoot_heavy():
    g = dict(pel=(-6, 37), fn=(-21, 0, 0), ff=(14, 0, 0))
    r = P(**GUARD, lean=4, twist=0.3, hn=(0, -23), wa=36, hf="grip", hand_f="grip")
    b = P(r, **g, lean=9, bend=5, head=-2, twist=0.4, hn=(3, -19), wa=2)
    f = P(b, pel=(-8, 37), lean=5, hn=(1, -18), wa=6, fx=("muzzle",))
    f2 = P(b, pel=(-7, 37), lean=7, hn=(2, -18.5), wa=3, fx=("burst",))
    return [r, b, f, f2, P(f, fx=("burst",)), f2, b, r]


def throw():
    r = P(**GUARD, lean=3, hn=(-12, -22), wa=80, hf=(14, -20), hand_f="fist")
    b = P(r, pel=(-7, 41), lean=-5, twist=-0.6, hn=(-22, -9), hf=(20, -8), hand_f="open")
    c = P(b, pel=(-9, 40), lean=-10, bend=-4, twist=-0.8, hn=(-22, 6), wa=120, hf=(21, -2))
    u = P(r, **STEP, lean=8, bend=4, head=-4, twist=0.6, hn=(-6, 23), wa=70, hf=(10, -18), el_n=1)
    l = P(u, lean=16, bend=8, twist=1.0, hn=(22, 6), hide=1, hand_n="open", torso="bent")
    f = P(l, lean=20, bend=10, hn=(17, -19), el_n=-1)
    return [r, b, c, u, l, f, P(mix(f, r, 0.6), hide=1, hand_n="open"), P(r, hide=1, hand_n="open")]


def cast():
    r = P()
    u = P(r, lean=-2, head=-8, hf=(20, 2), skull="back")
    h = P(u, lean=-4, bend=-2, head=-12, hf=(15, 22), el_f=1, hand_f="open")
    t = P(r, **STEP, lean=12, bend=6, head=-4, twist=-0.4, hf=(27, -2), hn=(-20, -14), wa=112, torso="bent")
    return [r, u, h, P(h, lean=-5), h, t, P(t, lean=14), mix(t, r, 0.7)]


BIPED = {f.__name__: f for f in (idle, move, charge, fight, fight2h, shoot_pistol, shoot_long, shoot_heavy, throw, cast, hit, down, death)}
# frames a second (a row lasts as long as in the 96 and 128 px sheets), and the frame each event falls on
FPS = dict(idle=5, move=9, charge=12, fight=12, fight2h=11, shoot_pistol=10, shoot_long=8, shoot_heavy=11, throw=11, cast=7, hit=10, down=7, death=6)
LOOP = {"idle", "move", "charge"}
EVENTS = dict(fight={"hit": 3}, fight2h={"hit": 3}, shoot_pistol={"fire": 3}, shoot_long={"fire": 3}, shoot_heavy={"fire": 2}, throw={"throw": 4}, cast={"cast": 5}, death={"gone": 7})
