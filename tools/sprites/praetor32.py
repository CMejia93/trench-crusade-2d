"""Praetor, 32x32 version: four-winged demon knight (original design, user's colour scheme).

Reuses the skeleton and animations from praetor.py, swaps parts and palette, renders each
frame at 96x96, then reduces it to 32x32 with a palette-preserving 3x3 block vote, adds the
outline and cleanup at the small size.  Run: python3 praetor32.py
"""
import math, json, os
from collections import Counter
from PIL import Image, ImageDraw
import praetor as R

S = 32
K = 3                      # reduction factor 96 -> 32
OUT_DIR = R.OUT_DIR
OUTL = (18, 10, 20, 255)

# ---------- palette: purple flesh, dark iron, bronze, glowing orange blade ----------
FLESH, FLESH_HI, FLESH_SH = (112, 78, 128, 255), (158, 124, 172, 255), (66, 42, 82, 255)
MEMB, MEMB_HI, MEMB_SH, MEMB_FAR = (96, 62, 112, 255), (136, 100, 150, 255), (60, 36, 74, 255), (52, 32, 64, 255)
WBONE, WBONE_FAR = (44, 26, 52, 255), (34, 20, 40, 255)
R.SKIN, R.SKIN_HI, R.SKIN_SH = FLESH, FLESH_HI, FLESH_SH
R.IRON, R.IRON_HI, R.IRON_SH = (60, 60, 68, 255), (132, 134, 146, 255), (32, 30, 38, 255)
R.BRASS, R.BRASS_HI = (150, 96, 52, 255), (204, 142, 82, 255)          # bronze
R.ROBE, R.ROBE_HI, R.ROBE_SH = (58, 30, 34, 255), (88, 46, 50, 255), (36, 18, 22, 255)
R.CLAW = (34, 22, 38, 255)
GLOW, GLOW_HI, GLOW_CORE, GLOW_RUNE = (238, 120, 28, 255), (255, 196, 70, 255), (255, 244, 190, 255), (150, 54, 18, 255)
EYE_R = (255, 60, 40, 255)
BONE, BONE_SH = (214, 204, 182, 255), (150, 140, 120, 255)


def lp(c, u, fw, a, b):
    return R.add(c, R.mul(u, a), R.mul(fw, b))


# ---------- four wings (behind the body) ----------
def draw_wing(d, root, a, arm, fingers, memb, bone, hi=None):
    W = R.add(root, R.mul(R.dirv(a), arm))
    tips = [R.add(W, R.mul(R.dirv(a + da), ln)) for da, ln in fingers]
    pts = [root, W]
    for i, t in enumerate(tips):
        pts.append(t)
        if i < len(tips) - 1:
            n = tips[i + 1]
            mid = ((t[0] + n[0]) / 2, (t[1] + n[1]) / 2)
            pts.append((mid[0] + (W[0] - mid[0]) * 0.28, mid[1] + (W[1] - mid[1]) * 0.28))
    pts.append(R.add(root, (1, 9)))
    d.polygon(pts, fill=memb)
    R.seg(d, root, W, 2.6, bone)
    for t in tips:
        d.line([W, t], fill=bone, width=1)
    if hi:
        d.line([root, W], fill=hi)
    R.disc(d, W, 1.6, bone)


def draw_wings(d, j, p, fi):
    a, f = j["a"], j["f"]
    root = R.add(j["sh"], R.mul(f, -4), R.mul(a, 1))
    w = p.get("wing", 0.35)
    flut = (R.rnd(fi, 9) - 0.5) * 3
    au = -122 - 55 * w + flut
    al = -88 - 30 * w + flut * 0.5
    up_f = [(38, 15), (72, 17), (104, 13)]
    lo_f = [(40, 10), (72, 11), (100, 8)]
    far = R.add(root, (-2, -1))
    draw_wing(d, far, au + 22, 15, up_f, MEMB_FAR, WBONE_FAR)
    draw_wing(d, R.add(far, (0, 4)), al + 18, 10, lo_f, MEMB_FAR, WBONE_FAR)
    draw_wing(d, R.add(root, (0, 4)), al, 11, lo_f, MEMB, WBONE, MEMB_HI)
    draw_wing(d, root, au, 16, up_f, (110, 74, 126, 255), WBONE, MEMB_HI)


# ---------- horned helm ----------
def draw_helm(d, j, p, fi):
    c, ha = j["head"], j["ha"]
    u, fw = R.upv(ha), R.fwdv(ha)
    Sx = 1.3
    L = lambda a, b: lp(c, u, fw, a * Sx, b * Sx)
    horn = [(3.4, 0.6), (6.2, -0.6), (9.0, -0.8), (11.4, 0.8), (12.8, 3.0)]
    wd = [3.8, 3.4, 3.0, 2.4]
    for k in range(4):
        R.seg(d, L(horn[k][0] - 0.4, horn[k][1] - 4), L(horn[k + 1][0] - 0.4, horn[k + 1][1] - 4), wd[k] * 0.9, R.IRON)
    jaw = [L(-1, 4.6), L(-4.8, 3.6), L(-5.2, 0), L(-3, -2)]
    d.polygon(jaw, fill=FLESH_SH)
    helm = [L(4.6, -1), L(4.2, 2.4), L(2.6, 4.6), L(-0.6, 5.0), L(-2.6, 3.8), L(-3.6, -1.6), L(-2.2, -4.4), L(1.6, -4.8), L(3.8, -3.4)]
    d.polygon(helm, fill=R.IRON)
    d.line([L(4.4, -2.6), L(4.6, -1), L(4.2, 2.4)], fill=R.IRON_HI)
    d.line([L(-3.6, -1.6), L(-2.2, -4.4)], fill=R.IRON_SH)
    R.seg(d, L(0.6, 1.4), L(0.6, 4.8), 1.4, (20, 8, 12, 255))     # visor slit
    R.seg(d, L(0.6, 3.2), L(0.6, 4.4), 1.2, EYE_R)                # glowing eye
    for k in range(4):
        R.seg(d, L(*horn[k]), L(*horn[k + 1]), wd[k], (176, 178, 190, 255) if k < 3 else R.IRON_HI)
    d.point(L(7.0, -0.2), fill=(200, 202, 214, 255))
    R.seg(d, L(1.2, -4.6), L(2.2, -1.4), 1.2, R.BRASS)            # bronze rim


# ---------- glowing sword ----------
def draw_sword(d, j, p):
    H = j["fhand"]
    dv = R.dirv(p["wa"])
    n = (-dv[1], dv[0])
    P = lambda t, s: R.add(H, R.mul(dv, t), R.mul(n, s))
    blade = [P(2, 1.9), P(9, 2.1), P(10, 1.2), P(11, 2.2), P(18, 2.2), P(19, 1.2), P(20, 2.2), P(25, 1.4), P(28, 0),
             P(25, -1.6), P(18, -1.9), P(2, -1.9)]
    d.polygon(blade, fill=GLOW)
    d.line([P(3, 1.2), P(24, 1.0)], fill=GLOW_HI)
    d.line([P(4, -0.4), P(22, -0.4)], fill=GLOW_CORE)
    for t in (6, 13, 20):
        d.point(P(t, -1.2), fill=GLOW_RUNE)
    R.seg(d, P(-4, 0), P(1, 0), 2.2, R.IRON_SH)
    R.seg(d, P(1.5, -3.6), P(1.5, 3.6), 2, R.IRON)
    R.disc(d, P(-4.6, 0), 1.4, R.IRON_HI)
    j["tip"] = P(27, 0)


def draw_robe_skulls(d, j, p):
    _orig_robe(d, j, p)
    a, f = j["a"], j["f"]
    for off, col in ((-4, BONE_SH), (4, BONE)):
        c = R.add(j["hip"], R.mul(f, off), R.mul(a, -2))
        R.disc(d, c, 2.2, col)
        d.point(R.add(c, (0.8, 0)), fill=(30, 18, 24, 255))
        d.point(R.add(c, (-0.8, 0)), fill=(30, 18, 24, 255))


_orig_robe = R.draw_robe
R.BLADE_LEN = 27.5
R.draw_cape = draw_wings
R.draw_head = draw_helm
R.draw_blade = draw_sword
R.draw_robe = draw_robe_skulls
R.draw_crown = lambda fx, j, p, fi: None


# ---------- 96 -> 32 reduction ----------
def reduce(img, thr):
    src = img.load()
    out = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    o = out.load()
    for by in range(S):
        for bx in range(S):
            cols = [src[bx * K + i, by * K + k] for k in range(K) for i in range(K)]
            op = [c for c in cols if c[3] > 0]
            if len(op) >= thr:
                o[bx, by] = Counter(op).most_common(1)[0][0]
    return out


def tidy(img):
    px = img.load()
    for y in range(S):
        for x in range(S):
            if px[x, y][3] and not any(0 <= x + dx < S and 0 <= y + dy < S and px[x + dx, y + dy][3]
                                       for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                px[x, y] = (0, 0, 0, 0)


def outline(img):
    px = img.load()
    out = img.copy()
    po = out.load()
    for y in range(S):
        for x in range(S):
            if px[x, y][3] == 0 and any(0 <= x + dx < S and 0 <= y + dy < S and px[x + dx, y + dy][3]
                                        for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                po[x, y] = OUTL
    return out


def whiten(img):
    px = img.load()
    for y in range(S):
        for x in range(S):
            r, g, b, a = px[x, y]
            if a and (r, g, b, a) != OUTL:
                px[x, y] = (255, 236, 236, 255)


def burn(char, fx, t, fi):
    px, fp = char.load(), fx.load()
    for y in range(S):
        for x in range(S):
            if not px[x, y][3]:
                continue
            key = R.rnd(x * 131 + y * 7919, 5) * 0.55 + (y / S) * 0.45
            th = t * 1.05
            if key < th:
                px[x, y] = (0, 0, 0, 0)
                if key > th - 0.07:
                    ey = y - int(1 + 3 * R.rnd(x + y * 97, fi))
                    if 0 <= ey < S:
                        fp[x, ey] = R.FL1 if R.rnd(x, y) > 0.4 else R.FL2
            elif key < th + 0.04:
                px[x, y] = R.FL1


def render32(p, effects=(), fi=0, flash=False, burn_t=None):
    j = R.solve(p)
    big = Image.new("RGBA", (96, 96), (0, 0, 0, 0))
    d = ImageDraw.Draw(big)
    R.draw_cape(d, j, p, fi)
    R.draw_arm(d, j, "b", True)
    R.draw_tail(d, j, p, fi)
    R.draw_leg(d, j, "b", True)
    R.draw_leg(d, j, "f", False)
    R.draw_robe(d, j, p)
    R.draw_torso(d, j, p)
    R.draw_head(d, j, p, fi)
    if p["wback"] >= 0.5:
        pass
    elif p["w"] == "blade":
        R.draw_arm(d, j, "f", False)
        R.draw_blade(d, j, p)
    else:
        R.draw_rifle(d, j, p)
        R.draw_arm(d, j, "f", False)
    if p["wback"] >= 0.5:  # blade raised behind the body: draw it under everything
        under = Image.new("RGBA", (96, 96), (0, 0, 0, 0))
        du = ImageDraw.Draw(under)
        R.draw_blade(du, j, p)
        R.draw_arm(du, j, "f", True)
        under.alpha_composite(big)
        big = under
    fxb = Image.new("RGBA", (96, 96), (0, 0, 0, 0))
    R.draw_fx(ImageDraw.Draw(fxb), j, p, effects, fi)

    char = reduce(big, 3)
    tidy(char)
    char = outline(char)
    if flash:
        whiten(char)
    fx = reduce(fxb, 2)
    if burn_t is not None:
        burn(char, fx, burn_t, fi)
    frame = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    if p["shadow"] > 0:
        sd = ImageDraw.Draw(frame)
        cx = round(j["hip"][0] / K) + 1
        sd.ellipse([cx - 6, 29, cx + 5, 31], fill=(12, 6, 10, int(110 * p["shadow"])))
    frame.alpha_composite(char)
    frame.alpha_composite(fx)
    return frame


# ---------- wing motion per animation ----------
def wing_for(name, i, n):
    t = i / max(1, n)
    s = math.sin(t * 2 * math.pi)
    return {
        "idle": 0.62 + 0.12 * s,
        "move": 0.55 + 0.1 * math.sin(t * 4 * math.pi),
        "charge": 0.2 + 0.15 * s,
        "shoot": 0.62 if i != 4 else 0.8,
        "fight": [0.62, 1.0, 1.05, 0.55, 0.45, 0.45, 0.55, 0.6, 0.62][min(i, 8)],
        "hit": [0.8, 0.74, 0.68, 0.64, 0.62][min(i, 4)],
        "down": max(0.0, 0.62 - i * 0.09),
        "death": max(0.0, 0.62 - i * 0.09),
    }[name]


def anim_idle4():
    out = []
    for i in range(4):
        s = math.sin(i / 4 * 2 * math.pi)
        out.append((R.P(fk=6 + 5 * (1 - s) / 2, bk=6 + 5 * (1 - s) / 2, lean=4 + s, head=-2 + s, tail=i / 4), []))
    return out


def anim_move6():
    out = []
    for i in range(6):
        ph = i / 6 * 2 * math.pi
        s, c = math.sin(ph), math.cos(ph)
        out.append((R.P(lean=7, head=-6, fh=24 * s, bh=-24 * s, fk=6 + 32 * max(0, c), bk=6 + 32 * max(0, -c),
                        bs=18 * s - 5, be=25, fs=10 - 10 * s, fe=30, wa=-40 - 6 * s, tail=i / 6), []))
    return out


ANIMS = [
    ("idle", anim_idle4, 6, True, {}),
    ("move", anim_move6, 8, True, {}),
    ("charge", R.anim_charge, 10, True, {}),
    ("shoot", R.anim_shoot, 12, False, {"fire": 4}),
    ("fight", R.anim_fight, 12, False, {"hit": 3}),
    ("hit", lambda: [tuple([dict(it[0], x=it[0]["x"] + 2)] + list(it[1:])) for it in R.anim_hit()], 12, False, {}),
    ("down", R.anim_down, 10, False, {}),
    ("death", R.anim_death, 10, False, {"gone": 12}),
]


def build():
    rows = []
    for name, fn, fps, loop, events in ANIMS:
        items = fn()
        frames = []
        for fi, item in enumerate(items):
            p = dict(item[0])
            p["wing"] = wing_for(name, fi, len(items))
            flash = item[2] if len(item) > 2 else False
            bt = item[3] if len(item) > 3 else None
            frames.append(render32(p, item[1], fi, flash, bt))
        rows.append((name, frames, fps, loop, events))
    cols = max(len(r[1]) for r in rows)
    sheet = Image.new("RGBA", (cols * S, len(rows) * S), (0, 0, 0, 0))
    atlas = {"image": "praetor32_sheet.png", "frameWidth": S, "frameHeight": S,
             "anchor": {"x": round(R.BASE["x"] / K), "y": round(R.GROUND / K)}, "facing": "right",
             "notes": "Flip horizontally for left. Anchor = ground point under the model; place it on the tile centre.",
             "animations": {}}
    for r, (name, frames, fps, loop, events) in enumerate(rows):
        for c, fr in enumerate(frames):
            sheet.paste(fr, (c * S, r * S))
        atlas["animations"][name] = {"row": r, "frames": len(frames), "fps": fps, "loop": loop, "events": events}
    sheet.save(os.path.join(OUT_DIR, "praetor32_sheet.png"))
    with open(os.path.join(OUT_DIR, "praetor32_atlas.json"), "w") as f:
        json.dump(atlas, f, indent=2)
    # 96px render of the design (for checking the parts before reduction)
    return sheet, atlas


if __name__ == "__main__":
    s, a = build()
    print(s.size, {k: v["frames"] for k, v in a["animations"].items()})
