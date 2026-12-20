"""Hunter of the Left-Hand Path at 96 px: the Bow of Lethe with its two ammunitions (poison arrow, shadow bolt), its Sword-Axe,
Shadow Walker teleport, other Goetic spells. No other ranged attacks (design in hunter.py)."""
import kit as K
import hunter as H
import praetor_unit as PU

UID, NAME, BASE = "hunter-left-hand-path", "Hunter of the Left-Hand Path", 32


def teleport():
    rest = PU.REST
    crouch = dict(PU.P(lean=34, head=-26, fh=10, fk=40, bh=-14, bk=42, fs=20, fe=30, wa=40, bs=40, be=20), eye=1)
    seq = [(rest, []), (crouch, [("runes",)])]
    for t in (0.25, 0.5, 0.75, 1.05):
        seq.append((dict(crouch, shade=t), [("runes",)]))
    for t in (0.75, 0.45, 0.15):
        seq.append((dict(crouch, shade=t), [("runes",)]))
    return seq + [(rest, [])]


LIB = {"idle": PU.anim_idle, "move": PU.anim_move, "charge": PU.anim_charge, "fight": PU.anim_fight1h, "cast": PU.anim_cast,
       "hit": PU.anim_hit, "down": PU.anim_down, "death": PU.anim_death, "shoot_bow": H.shoot_bow, "teleport": teleport}
BASE_ROWS = ["idle", "move", "charge", "teleport", "cast", "hit", "down", "death"]
WEAPONS = ["sword-axe", "bow-of-lethe-poison", "bow-of-lethe-bolt"]
DEFAULT = {"melee": "sword-axe", "ranged": "bow-of-lethe-poison"}
EVENTS = {"teleport": {"vanish": 5, "appear": 6}}


# ---------- the left arm is the bow ----------
import math
import praetor as R
import praetor34 as T
import praetor32 as Q
import items as I
import bake as B

CHITIN, CHITIN_HI, CHITIN_SH = (46, 34, 52, 255), (88, 70, 96, 255), (26, 18, 30, 255)
STRING = (196, 186, 166, 255)
MODES = {"poison": ((80, 200, 140, 255), (190, 255, 210, 255)), "bolt": ((140, 70, 200, 255), (220, 170, 255, 255))}
_arm = T.arm


def mode_of(p):
    return "bolt" if "bow-of-lethe-bolt" in p.get("_items", ()) else "poison"


def bow_arm(d, g, s, near, p=None):
    """far (left) arm: the forearm is a ridged chitin bow-stave that ends in the grip; two limbs grow from the wrist.  At rest
    they lie folded back along the forearm like blades; when it shoots they swing open into a recurve bow."""
    p = g.p
    J = g.J
    sh, el, hd = J["bsh"], J["bel"], J["bhand"]
    u = p.get("bow", 0.12)
    hd = (hd[0], hd[1], hd[2] + (2.0 - hd[2]) * min(1.0, u * 1.2))           # brought in front of the body to aim
    J["bowgrip"] = hd
    glow, core = MODES[mode_of(p)]
    T.limb(d, g, sh, el, 3.4, T.FL_SH, None)
    T.seg(d, g, el, hd, 3.6, CHITIN)                                         # the stave-forearm
    T.line(d, g, [el, hd], CHITIN_HI)
    for t in (0.3, 0.55, 0.8):                                               # ridges and the glowing veins between them
        q = tuple(el[i] + (hd[i] - el[i]) * t for i in range(3))
        R.disc(d, g.s(q), 1.9, CHITIN_SH)
        d.point(g.s(T.v3add(q, (0.4, 0.6, 0.6))), fill=glow)
    A = p["bs"] + p["be"]
    L = 19.0
    tips = []
    for sgn in (1, -1):                                                      # +1 upper limb, -1 lower limb
        th = A + sgn * (90 + (1 - u) * 82)
        pts = [hd]
        for k, (ln, bend) in enumerate(((7.2, 0), (6.8, -14), (5.0, -40))):
            th2 = th + sgn * bend * (0.4 + 0.6 * u)
            pts.append(T.v3add(pts[-1], T.v3mul(T.sag(th2), ln)))
        for k, (a_, b_) in enumerate(zip(pts, pts[1:])):
            T.seg(d, g, a_, b_, (2.8, 2.2, 1.6)[k], CHITIN)
        T.line(d, g, pts[:3], CHITIN_HI)
        if u > 0.5:
            T.line(d, g, pts[1:3], glow)
        T.seg(d, g, pts[-1], T.v3add(pts[-1], T.v3mul(T.sag(th + sgn * -70), 1.8)), 1.0, Q.BONE)   # bone nock
        tips.append(pts[-1])
    R.disc(d, g.s(hd), 2.0, CHITIN_SH)
    R.disc(d, g.s(hd), 1.0, glow)
    if p.get("draw"):
        nock = J["fhand"]
        T.line(d, g, [tips[0], nock, tips[1]], STRING)
        if not p.get("muzzle"):                                              # the arrow on the string
            aim = T.norm(tuple(hd[i] - nock[i] for i in range(3)))
            head = T.v3add(hd, T.v3mul(aim, 4.5))
            T.seg(d, g, nock, head, 0.9, (110, 88, 64, 255) if mode_of(p) == "poison" else (40, 30, 52, 255))
            T.seg(d, g, head, T.v3add(head, T.v3mul(aim, 2.4)), 1.6, glow)
            d.point(g.s(T.v3add(head, T.v3mul(aim, 1.4))), fill=core)
    elif u > 0.3:
        T.line(d, g, tips, STRING)
    else:                                                                    # folded: the slack string lies along the stave
        T.line(d, g, [tips[0], tuple((el[i] + hd[i]) / 2 for i in range(3)), tips[1]], STRING)


def arm(d, g, s, near):
    if s == "b":
        old = getattr(d, "dim", 1.0)
        if g.p.get("bow", 0.12) > 0.5:                                       # raised to aim: it is in front, fully lit
            d.dim = 1.0
        try:
            return bow_arm(d, g, s, near)
        finally:
            d.dim = old
    return _arm(d, g, s, near)


T.arm = arm
for _w in ("bow-of-lethe-poison", "bow-of-lethe-bolt"):                   # the bow is the arm: the items only carry the trail
    I.ITEMS[_w] = (lambda pen: None, I.ITEMS[_w][1])


def shoot_bow():
    rest = PU.REST
    raise_ = PU.P(lean=16, head=-20, fh=8, fk=20, bh=-14, bk=22, grip="far", bs=62, be=12, wa=80, fs=50, fe=60)
    draw = PU.P(lean=12, head=-16, fh=12, fk=22, bh=-16, bk=24, grip="far", bs=86, be=0, wa=88, fs=64, fe=116, eye=1)
    seq = [(rest, []), (dict(raise_, bow=0.45), []), (dict(raise_, bow=0.85), []), (dict(draw, bow=1.0, draw=1), []),
           (dict(draw, bow=1.0, draw=1, fe=124, fs=60), []),
           (dict(draw, bow=1.0, fs=40, fe=130, lean=10, muzzle=1), []), (dict(draw, bow=1.0, fs=30, fe=120), []),
           (dict(raise_, bow=0.5), []), (dict(rest, bow=0.2), [])]
    return seq


LIB["shoot_bow"] = shoot_bow
EVENTS["shoot_bow"] = {"fire": 5}
SCALE = {"zoom": 1.3}   # APP-146: drawn bigger in its 128 px frame, as far as its attack rows stay inside it (tools/sprites/README.md)
