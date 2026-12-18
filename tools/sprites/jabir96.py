"""The two beasts of the Sultanate at 96 px (APP-63 P2 part 2): the Lion of Jabir and the Brazen Bull. Alchemists' constructs of brass and
bronze plate, drawn on the Pit Locust's four-legged rig (kit.py's "beast" legs, pit_locust.py's gaits). Original designs; no official art is copied.

Neither carries items, so they have no weapon rows: each draws bare attack rows (`fight`, and for the Bull `shoot_heavy` with its Flame Cannon
on the back) and SpriteRows falls back to them for every weapon (teeth and claws, Trample, Titan Zulfiqar, the Flame Cannon).

Run from this folder: `python3 jabir96.py` bakes both into out96/ and writes out96/jabir-peek.png; `python3 jabir96.py lion-of-jabir` one of them.
Then copy the PNG and JSON pairs to app/src/main/assets/sprites/sultanate/."""
import math, sys
import kit as K
import praetor as R
import praetor34 as T
import antioch96 as A
import run96

BR, BR_HI, BR_SH = (176, 124, 58, 255), (226, 176, 96, 255), (104, 68, 34, 255)
CU, CU_HI, CU_SH = (150, 82, 44, 255), (206, 124, 70, 255), (88, 46, 28, 255)
IRON, IRON_HI, IRON_SH = A.IRON, A.IRON_HI, A.IRON_SH
BONE, GOLD, GOLD_HI = A.BONE, A.GOLD, A.GOLD_HI
EYE = (255, 200, 64, 255)
SEAM = (58, 36, 20, 255)

CONF = {
    "lion-of-jabir": dict(name="Lion of Jabir", base=50, bw=1.25, bd=1.5, lw=1.15, hide=(BR, BR_HI, BR_SH), mane=(CU, CU_HI, CU_SH), d0=3.6, d1=4.8,
                          limb=dict(torso=19, neck=22.5, head=6.4, upper=9, fore=9, thigh=10, shin=10.5, foot=7.5), lean=78),
    "brazen-bull": dict(name="Brazen Bull", base=60, bw=1.55, bd=1.9, lw=1.45, hide=((120, 92, 62, 255), (176, 134, 84, 255), (72, 52, 36, 255)),
                        mane=(CU, CU_HI, CU_SH), d0=4.4, d1=6.4, limb=dict(torso=18, neck=21.5, head=6.4, upper=8.5, fore=8.5, thigh=9.5, shin=9.5, foot=7), lean=80),
}
STATE = {}


def _o():
    return STATE["o"]


# ---------- body parts ----------
def torso(d, g, p):
    o = _o()
    H, H_HI, H_SH = o["hide"]
    B, bw, bd = g.body, T.BW, T.BD
    L, N = K.LIMB["torso"], K.LIMB["neck"]
    D0, D1, W0, W1 = o["d0"] * bd * 0.75, o["d1"] * bd * 0.75, 3.8 * bw, 4.6 * bw
    T.poly(d, g, [B(D0, 0, W0), B(-D0, 0, W0), B(-D1 * 0.92, L, W1), B(D1, L, W1)], H)
    T.poly(d, g, [B(D0, 0, -W0), B(D0, 0, W0), B(D1, L, W1), B(D1, L, -W1)], H_SH)
    T.poly(d, g, [B(D1, L, W1), B(-D1 * 0.92, L, W1), B(-D1 * 0.6, N, W1 * 0.8), B(D1 * 0.55, N, W1 * 0.8)], H)       # the shoulders and neck
    for u in (3.5, 7, 10.5, 14, 17.5):                                                                                # riveted plate seams
        T.line(d, g, [B(D0 + (D1 - D0) * u / L, u, W0 + 0.2), B(-D0 - (D1 * 0.92 - D0) * u / L, u, W0 + 0.2)], SEAM)
        d.point(g.s(B(-D0 * 0.7, u + 1.7, W0 + 0.3)), fill=GOLD_HI)
    T.line(d, g, [B(-D0, 0, W0), B(-D1 * 0.92, L, W1), B(-D1 * 0.6, N, W1 * 0.8)], H_HI)                              # the lit back
    if o["name"] == "Brazen Bull":
        for u in (4, 9, 14):                                                                                          # copper armour plates along the flank
            T.poly(d, g, [B(-D0 * 0.2, u, W0 + 0.4), B(-D0 * 0.9, u + 0.6, W0 + 0.4), B(-D0 * 0.95, u + 4, W0 + 0.4), B(-D0 * 0.2, u + 3.6, W0 + 0.4)], CU)
            T.line(d, g, [B(-D0 * 0.9, u + 0.6, W0 + 0.4), B(-D0 * 0.95, u + 4, W0 + 0.4)], CU_HI)
        T.poly(d, g, [B(-D1 * 0.8, 6, 3.2), B(-D1 * 0.9, 18, 3.2), B(-D1 * 0.9, 18, -3.2), B(-D1 * 0.8, 6, -3.2)], CU_SH)  # the harness the cannon sits on
        cannon(d, g, p)


def cannon(d, g, p):
    """the Flame Cannon along the Bull's back; p['flame'] throws a jet from its muzzle"""
    B = g.body
    base, tip = B(-7.4, 3, 1.4), B(-8.8, 28, 1.4)
    T.seg(d, g, base, tip, 4.6, IRON)
    T.seg(d, g, B(-9.2, 6, 1.4), B(-10.2, 26, 1.4), 1.2, IRON_HI)
    for u in (9, 15, 21):
        T.seg(d, g, B(-7.4, u, 1.4), B(-8.4, u + 0.6, 1.4), 5.4, BR_SH)
    T.seg(d, g, B(-8.6, 26.5, 1.4), B(-9.0, 30, 1.4), 5.6, IRON_SH)
    T.seg(d, g, B(-3.8, 8, 1.4), B(-4.6, 17, 1.4), 2.2, (96, 62, 34, 255))                                       # the fuel line
    f = p.get("jet", 0)
    pilot = B(-9.2, 30.6, 1.4)
    d.point(g.s(pilot), fill=(255, 226, 120, 255))
    if f > 0:
        n = int(6 + 8 * f)
        for i in range(n):
            t = i / max(1, n - 1)
            q = T.v3add(pilot, T.v3mul(g.fw if False else (g.fw[0], g.fw[1], 0), 0), (g.up[0] * 0, 0, 0))
            tipf = T.v3add(pilot, (g.up[0] * (4 + 19 * f * t), g.up[1] * (4 + 19 * f * t), 0))
            wob = math.sin(i * 1.7 + p.get("tail", 0) * 6.28) * 1.8
            c0 = tipf
            r = (1.8 + 3.0 * t) * (0.6 + 0.4 * f)
            col = [(255, 238, 150, 255), (255, 176, 60, 255), (232, 96, 32, 255), (150, 44, 20, 220)][min(3, int(t * 4))]
            R.disc(d, g.s((c0[0], c0[1] + wob, c0[2])), r, col)


def head(d, g, p):
    o = _o()
    H, H_HI, H_SH = o["hide"]
    M, M_HI, M_SH = o["mane"]
    hp = g.head_pt
    c = g.s(g.J["head"])
    jaw = p.get("jaw", 0.2)
    if o["name"] == "Lion of Jabir":
        for k in range(10):                                                                  # a mane of bronze strips behind and under the head
            a = math.pi * (0.15 + 1.35 * k / 9)
            base_ = hp(-1.0, 0, 0)
            tip = hp(-1.0 + math.cos(a) * 8.6 + math.sin(p.get("tail", 0) * 6.28 + k) * 0.5, math.sin(a) * 8.0, 0.4)
            T.seg(d, g, hp(-0.6, 0, -0.4), tip, 3.0, M if k % 2 else M_SH)
            d.point(g.s(tip), fill=M_HI)
        R.disc(d, c, 5.8, M)
        R.disc(d, g.s(hp(0.4, 0.4, 0.8)), 4.6, H)
        T.poly(d, g, [hp(2, 2.6, 2.2), hp(8.6, 0.9, 1.8), hp(8.8, -1.2, 1.8), hp(3, -2.6, 2.4)], H)                  # the muzzle
        T.line(d, g, [hp(2, 2.6, 2.2), hp(8.6, 0.9, 1.8)], H_HI)
        T.poly(d, g, [hp(3, -2.6 - jaw * 2.6, 2.0), hp(8.2, -1.4 - jaw * 3.4, 1.6), hp(8.0, -3.0 - jaw * 3.4, 1.6), hp(2.6, -3.8 - jaw * 2.6, 2.2)], H_SH)   # the jaw
        for k in range(3):
            d.point(g.s(hp(4 + k * 1.6, -1.6 - jaw * 1.4, 2.4)), fill=BONE)
        R.disc(d, g.s(hp(8.9, 0.8, 1.8)), 1.1, (40, 26, 22, 255))
        R.disc(d, g.s(hp(2.8, 2.6, 2.6)), 1.35, EYE)
        d.point(g.s(hp(3.2, 2.8, 2.8)), fill=(255, 250, 190, 255))
        for z in (-2.6, 2.8):                                                              # ears
            R.disc(d, g.s(hp(-1.8, 5.4, z)), 1.7, H)
        T.seg(d, g, hp(1.2, 3.6, 2.8), hp(5.4, 3.0, 2.6), 0.9, BR_SH)                      # a brow plate
    else:
        for z in (-1, 1):                                                                  # horns: forward-curving, bone with brass tips
            pts = [hp(-0.6, 3.2, z * 3.0), hp(-1.6, 6.6, z * 5.4), hp(1.4, 9.6, z * 5.8), hp(5.0, 11.0, z * 4.6)]
            for a, b in zip(pts, pts[1:]):
                T.seg(d, g, a, b, 2.4 if z > 0 else 1.9, BONE if z > 0 else (160, 150, 124, 255))
            R.disc(d, g.s(pts[-1]), 1.2, GOLD_HI)
        R.disc(d, c, 5.6, H)
        T.poly(d, g, [hp(1.4, 3.0, 2.8), hp(8.8, 0.2, 2.4), hp(8.6, -3.8, 2.4), hp(2.4, -4.4, 3.0)], H)                # the broad muzzle
        T.line(d, g, [hp(1.4, 3.0, 2.8), hp(8.8, 0.2, 2.4)], H_HI)
        T.poly(d, g, [hp(1.0, 4.4, -2.6), hp(1.0, 4.4, 3.0), hp(-3, 3.0, 3.4), hp(-3, -4.4, 3.4), hp(1, -4.4, 3.0)], CU)      # a copper brow-plate
        T.line(d, g, [hp(1.0, 4.4, 3.0), hp(-3, 3.0, 3.4)], CU_HI)
        R.disc(d, g.s(hp(9.0, -1.2, 2.4)), 1.4, (40, 26, 22, 255))
        ring = [hp(9.2 + math.cos(a * math.pi / 5) * 1.5, -2.4 + math.sin(a * math.pi / 5) * 1.5, 2.4) for a in range(11)]            # the nose ring
        for a, b in zip(ring, ring[1:]):
            T.seg(d, g, a, b, 0.9, GOLD_HI)
        R.disc(d, g.s(hp(3.2, 2.4, 3.0)), 1.4, (255, 120, 40, 255))
        d.point(g.s(hp(3.6, 2.6, 3.2)), fill=(255, 226, 150, 255))
        R.disc(d, g.s(hp(-1.4, 3.6, -3.4)), 1.5, H_SH)                                     # far ear


def tail(d, g, p):
    o = _o()
    H, H_HI, H_SH = o["hide"]
    B = g.body
    ph = p.get("tail", 0) * 2 * math.pi
    pt = B(-o["d0"] * T.BD * 0.7, 1, 0)
    ang = -118 + p["lean"] * 0.4
    n = 6
    for i in range(n):
        ang += 9 * math.sin(ph + i * 0.8) + (6 if o["name"] == "Brazen Bull" else 4)
        nxt = T.v3add(pt, T.v3mul(T.sag(ang), 3.6))
        T.seg(d, g, pt, nxt, 2.4 - i * 0.22, H if i % 2 else H_SH)
        pt = nxt
    if o["name"] == "Lion of Jabir":                                                       # a tuft of bronze strips
        M, M_HI, M_SH = o["mane"]
        for k in range(4):
            a = ang + 40 + k * 22
            T.seg(d, g, pt, T.v3add(pt, T.v3mul(T.sag(a), 4.4)), 2.0, M if k % 2 else M_HI)
    else:
        for k in range(3):
            T.seg(d, g, pt, T.v3add(pt, T.v3mul(T.sag(ang + 50 + k * 30), 3.4)), 1.6, CU_HI)


def foreleg(d, g, s, near):
    o = _o()
    H, H_HI, H_SH = o["hide"]
    J = g.J
    sh, el, hd = J[s + "sh"], J[s + "el"], J[s + "hand"]
    w = 4.3 * T.LW
    T.limb(d, g, sh, el, w, H if near else H_SH, H_HI if near else None)
    T.limb(d, g, el, hd, w * 0.82, H if near else H_SH, None)
    R.disc(d, g.s(el), w * 0.42, BR_SH if near else SEAM)                                 # an elbow joint
    paw = T.v3add(hd, (1.8, -0.4, 0))
    T.seg(d, g, hd, paw, w * 0.9, H if near else H_SH)
    for k in range(3):
        d.point(g.s(T.v3add(paw, (1.2, -0.2, (k - 1) * 0.9))), fill=BONE if near else (150, 140, 118, 255))


def hindleg(d, g, s, near):
    o = _o()
    H, H_HI, H_SH = o["hide"]
    J = g.J
    hp_, kn, hk, an = J[s + "hp"], J[s + "kn"], J[s + "hk"], J[s + "an"]
    w = 5.4 * T.LW
    T.limb(d, g, hp_, kn, w, H if near else H_SH, H_HI if near else None)
    T.limb(d, g, kn, hk, w * 0.6, H if near else H_SH, None)
    T.limb(d, g, hk, an, w * 0.5, H_SH, None)
    R.disc(d, g.s(kn), w * 0.34, BR_SH if near else SEAM)
    T.seg(d, g, an, T.v3add(an, (2.6, 0, 0)), w * 0.55, H if near else H_SH)
    for k in range(3):
        d.point(g.s(T.v3add(an, (3.2, 0.2, (k - 1) * 0.9))), fill=BONE if near else (150, 140, 118, 255))


# ---------- the gaits (the Pit Locust's, on four legs of a cat or a bull) ----------
def L_(**kw):
    p = R.P(**kw)
    p["w"] = "none"
    return p


def base_pose():
    o = _o()
    return dict(lean=o["lean"], head=-30 if o["name"] == "Lion of Jabir" else -48, fh=8, fk=38, bh=-6, bk=44, fs=8, fe=-4, wa=60, bs=6, be=-4)


def idle():
    out = []
    for i in range(8):
        s = math.sin(i / 8 * 2 * math.pi)
        out.append((L_(**dict(base_pose(), lean=_o()["lean"] + s * 0.8, head=base_pose()["head"] + 2 * s, jaw=0.5 if i in (3, 4) else 0.15, tail=i / 8)), []))
    return out


def walk():
    out = []
    for i in range(8):
        ph = i / 8 * 2 * math.pi
        s, c = math.sin(ph), math.cos(ph)
        out.append((L_(**dict(base_pose(), fh=8 + 22 * s, bh=-6 - 22 * s, fk=38 + 18 * max(0, c), bk=44 + 18 * max(0, -c), fs=8 - 24 * s, bs=6 + 24 * s,
                              dy=0.8 * abs(c), tail=i / 8)), []))
    return out


def charge():
    out = []
    for i in range(6):
        ph = i / 6 * 2 * math.pi
        s = math.sin(ph)
        fx = [("dust", "b", 0)] if i in (1, 4) else []
        out.append((L_(**dict(base_pose(), lean=_o()["lean"] - 6, dy=-3 if i in (1, 2, 4, 5) else 0, fh=10 + 36 * s, bh=-6 - 36 * s, fs=30 - 32 * s, bs=10 + 32 * s,
                              jaw=0.8, tail=i / 6)), fx))
    return out


def fight():
    rest = L_(**dict(base_pose(), tail=0.0))
    rear = L_(**dict(base_pose(), lean=_o()["lean"] - 16, head=base_pose()["head"] - 12, fs=-58, fe=-62, fh=-8, bh=-12, x=36, jaw=0.9, tail=0.2))
    strike = L_(**dict(base_pose(), lean=_o()["lean"] - 6, head=base_pose()["head"] + 8, fs=34, fe=-30, fh=6, x=44, jaw=1.0, tail=0.35))
    hold = dict(strike, tail=0.45)
    return [(rest, []), (L_(**dict(rear, jaw=0.5)), []), (rear, []), (strike, [("blood", 0)]), (hold, [("blood", 1)]), (R.lerp(hold, rest, 0.5), []), (rest, [])]


def shoot_heavy():
    rest = L_(**dict(base_pose(), tail=0.0))
    brace = L_(**dict(base_pose(), lean=_o()["lean"] + 2, fk=48, bk=52, dy=0.5, x=35, tail=0.1))
    fire = lambda f, k: L_(**dict(base_pose(), lean=_o()["lean"] + 2, fk=48, bk=52, x=34 - k, jet=f, tail=0.2 + 0.1 * k))
    return [(rest, []), (brace, []), (fire(0.3, 0), []), (fire(1.0, 1), []), (fire(1.0, 2), []), (fire(0.7, 2), []), (fire(0.3, 1), []), (rest, [])]


def hit():
    b = base_pose()
    rest = L_(**dict(b, tail=0.0))
    knock = L_(**dict(b, lean=_o()["lean"] - 12, head=b["head"] - 18, x=35, jaw=1.0, tail=0.3))
    return [(knock, [], True), (R.lerp(knock, rest, 0.4), []), (R.lerp(knock, rest, 0.8), []), (rest, [])]


def down():
    b = base_pose()
    rest = L_(**dict(b, tail=0.0))
    roll = [L_(**dict(b, lean=_o()["lean"] + 2 * k, head=b["head"] + 4 * k, fk=38 + 18 * k, bk=44 + 18 * k, fs=8 + 16 * k, bs=6 + 16 * k, fe=-4 + 10 * k, be=-4 + 10 * k, dy=0, tail=0.0))
            for k in range(6)]
    return [(rest, [])] + [(p, []) for p in roll] + [(roll[-1], [])]


def death():
    seq = down()
    out = [(p, fx) for p, fx in seq[:5]]
    last = seq[-1][0]
    for i, t in enumerate((0.0, 0.2, 0.4, 0.6, 0.8, 1.05)):
        out.append((dict(last, shadow=max(0, 1 - i * 0.18)), [], False, t))
    return out


class Unit:
    """what run96 reads from a unit module"""


def bake(uid):
    o = CONF[uid]
    STATE["o"] = o
    K.LEGS = "beast"
    T.BW, T.BD, T.LW = o["bw"], o["bd"], o["lw"]
    K.LIMB.update(o["limb"])
    T.wings, T.tail, T.torso, T.loincloth, T.head, T.arm, T.leg = K.NONE, tail, torso, K.NONE, head, foreleg, hindleg
    tag = lambda fn: lambda: [tuple([dict(it[0], tail=it[0].get("tail", i / 8))] + list(it[1:])) for i, it in enumerate(fn())]
    u = Unit()
    u.UID, u.NAME, u.BASE = uid, o["name"], o["base"]
    lib = dict(idle=idle, move=walk, charge=charge, fight=fight, hit=hit, down=down, death=death)
    rows = ["idle", "move", "charge", "fight"]
    if uid == "brazen-bull":
        lib["shoot_heavy"] = shoot_heavy
        rows.append("shoot_heavy")
    u.LIB = {k: tag(v) for k, v in lib.items()}
    u.BASE_ROWS = rows + ["hit", "down", "death"]
    u.WEAPONS = []
    u.DEFAULT = {"melee": None, "ranged": None}
    u.SCALE = {"anchor_x": 44.0}
    sys.modules["jabir_unit"] = u
    run96.run("jabir_unit", uid)


def peek(ids, out="jabir-peek.png"):
    A.peek(ids, out)


if __name__ == "__main__":
    ids = [a for a in sys.argv[1:] if a in CONF] or list(CONF)
    A.LOOKS.update({k: dict(name=v["name"]) for k, v in CONF.items()})
    for uid_ in ids:
        bake(uid_)
    peek(ids)
