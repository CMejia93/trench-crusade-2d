"""96 px baked sprites: the body and its weapons and gear are drawn together at 288 px and reduced once, so every
attack row is its own animation with the weapon in it.  numpy versions of the reduction, rim light and outline."""
import math, json, os, sys
sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
import numpy as np
from PIL import Image, ImageDraw
import praetor as R
import praetor32 as Q
import praetor34 as T
import praetor64 as M
import praetor_grim as G
import items as I

# APP-146: frames are 128 px (TC_SPRITE_PX=96 re-bakes a sheet at the old size, byte for byte). Every pixel constant below
# is written in 96 px pixels and multiplied by PX where it is used; painters draw in model units and follow BIG by themselves.
S = int(os.environ.get("TC_SPRITE_PX", "128"))
assert S in (96, 128), "TC_SPRITE_PX must be 96 or 128"
K, BIG = 3, S * 3
PX = S / 96
FLAT = S == 128        # flat HD-2D pixel shading (finish_flat); the 96 px sheets keep the old rounded shading
M.S, M.K, M.BIG = S, K, BIG
M.ZOOM = 1.0
Q.S, Q.K = S, K
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "out96")
os.makedirs(OUT, exist_ok=True)
HOT = (34, -4, -6)        # the rim light from below right: hellfire for the Court; a unit module may set its own
OUTL = np.array(Q.OUTL, np.uint8) if hasattr(Q, "OUTL") else np.array([8, 4, 8, 255], np.uint8)
GLOWS = {(214, 76, 24), (196, 52, 18), (246, 116, 34), (255, 196, 120), (255, 110, 20), (255, 196, 60), (255, 248, 200)}


def set_scale(base_mm, anchor_x=45.0, ground_y=86.0, power=0.6, zoom=1.0):
    """anchor_x and ground_y in 96 px pixels (scaled by PX here); zoom > 1 draws the figure bigger in its frame (APP-146)"""
    anchor_x, ground_y = anchor_x * PX, ground_y * PX
    k = (base_mm / 50.0) ** power
    M.WIN = 88.0 / k / zoom
    M.ZOOM = zoom
    M.SC = M.BIG / M.WIN
    M.X0 = R.BASE["x"] - anchor_x * M.K / M.SC
    M.Y0 = R.GROUND - ground_y * M.K / M.SC
    T.BASE_SCALE = k
    return k


# ---------- numpy reduction ----------
def reduce(img, thr):
    a = np.asarray(img, np.uint8).reshape(S, K, S, K, 4).transpose(0, 2, 1, 3, 4).reshape(S * S, K * K, 4)
    code = (a[..., 0].astype(np.uint32) << 24) | (a[..., 1].astype(np.uint32) << 16) | (a[..., 2].astype(np.uint32) << 8) | a[..., 3]
    opaque = a[..., 3] > 0
    eq = (code[:, :, None] == code[:, None, :]) & opaque[:, None, :]
    cnt = eq.sum(2)
    cnt[~opaque] = -1
    best = cnt.argmax(1)
    out = a[np.arange(S * S), best].copy()
    out[opaque.sum(1) < thr] = 0
    return Image.fromarray(out.reshape(S, S, 4), "RGBA")


def _shift(m, dy, dx):
    o = np.zeros_like(m)
    ys, xs = slice(max(dy, 0), S + min(dy, 0)), slice(max(dx, 0), S + min(dx, 0))
    yd, xd = slice(max(-dy, 0), S + min(-dy, 0)), slice(max(-dx, 0), S + min(-dx, 0))
    o[yd, xd] = m[ys, xs]
    return o


def _tidy(m, op, n=2):
    """drop the pixels of a tone that have fewer than n neighbours in it: clusters, not noise"""
    c = sum(_shift(m, dy, dx).astype(np.int8) for dy in (-1, 0, 1) for dx in (-1, 0, 1) if dy or dx)
    return m & op & (c >= n)


def finish_flat(img, ids=None):
    """APP-146 (Christian, 2026-12-21: "aim for the Square HD-2D style, do not try to make the sprites 3D"): flat pixel art. Each
    colour has three hard tones, base, one light and one shadow, placed by part and never blended; no blur, no falloff toward the
    ground, no coloured rim light. The outline is a dark tone of the colour it borders."""
    a = np.asarray(img, np.uint8).copy()
    op = a[..., 3] > 0
    nb = _shift(op, -1, 0) | _shift(op, 1, 0) | _shift(op, 0, -1) | _shift(op, 0, 1)
    a[op & ~nb] = 0
    op = a[..., 3] > 0
    glow = np.zeros(op.shape, bool)
    for c in GLOWS:
        glow |= (a[..., 0] == c[0]) & (a[..., 1] == c[1]) & (a[..., 2] == c[2])
    lit = op & ~glow & ~(a[..., :3].max(2) > 225)                      # flames, runes, eyes keep their own colour
    ids = np.where(op, ids if ids is not None else 1, 0)
    sh = lambda dy, dx: _shift(ids, dy, dx)
    behind = lambda dy, dx: (sh(dy, dx) != ids) & (sh(dy, dx) < ids)
    dark_ = np.zeros(op.shape, bool)
    for dy, dx in ((1, 0), (0, 1), (1, 1), (0, 2), (1, 2)):            # each part's right and lower side
        dark_ |= behind(dy, dx)
    for dy, dx in ((-1, 0), (-1, -1), (-2, -1)):                       # and what lies right under a part in front
        dark_ |= sh(dy, dx) > ids
    light = (behind(-1, 0) | behind(0, -1)) & ~dark_
    dark_, light = _tidy(dark_, op), _tidy(light, op)
    f = a[..., :3].astype(np.float32)
    d = lit & dark_
    f[d] = f[d] * (0.62, 0.6, 0.7) + (0, 0, 8)
    h = lit & light
    f[h] = f[h] * 1.16 + (12, 10, 6)
    a[..., :3] = np.clip(f, 0, 255).astype(np.uint8)
    edge = ~op & nb
    near_ = np.zeros(a.shape, np.float32)
    for dy, dx in ((0, 1), (1, 0), (0, -1), (-1, 0)):
        n = _shift(a, dy, dx)
        near_ = np.where((n[..., 3:] > 0), n, near_)
    o = a.copy()
    o[edge, :3] = np.clip(near_[edge, :3] * 0.26 + (6, 3, 8), 0, 64).astype(np.uint8)
    o[edge, 3] = 255
    return Image.fromarray(o, "RGBA")


def finish(img, rim=True, shade=True, ids=None):
    if FLAT and rim and shade:
        return finish_flat(img, ids)
    """drop stray pixels, light the rims (cold from above-left, hellfire from below-right) and add the outline"""
    a = np.asarray(img, np.uint8).copy()
    op = a[..., 3] > 0
    nb = _shift(op, -1, 0) | _shift(op, 1, 0) | _shift(op, 0, -1) | _shift(op, 0, 1)
    a[op & ~nb] = 0
    op = a[..., 3] > 0
    glow = np.zeros(op.shape, bool)
    for c in GLOWS:
        glow |= (a[..., 0] == c[0]) & (a[..., 1] == c[1]) & (a[..., 2] == c[2])
    bright = a[..., :3].max(2) > 225                                   # flames, runes, eyes: emissive, never shaded
    lit = op & ~glow & ~bright
    if shade and lit.any():
        f = a[..., :3].astype(np.float32)
        mul = np.ones(op.shape, np.float32)
        ids = ids if ids is not None else op.astype(np.int32)
        ids = np.where(op, ids, 0)
        sh = lambda dy, dx: _shift(ids, dy, dx)
        # each part: its upper-left edge catches the light, its lower-right turns into core shadow
        hi = np.zeros(op.shape, bool)
        for dy, dx in ((-1, 0), (0, -1), (-1, -1)):
            n = sh(dy, dx)
            hi |= (n != ids) & (n < ids)
        core1 = np.zeros(op.shape, bool)
        core2 = np.zeros(op.shape, bool)
        for dy, dx in ((1, 0), (0, 1), (1, 1)):
            n = sh(dy, dx)
            core1 |= (n != ids) & (n < ids)
        for dy, dx in ((2, 1), (1, 2), (2, 2), (2, 0), (0, 2)):
            n = sh(dy, dx)
            core2 |= (n != ids) & (n < ids)
        # cast shadow: a part in front (higher id) just above-left of a pixel throws it into shade
        cast = np.zeros(op.shape, bool)
        for dy, dx in ((-1, -1), (-2, -1), (-1, -2), (-2, -2), (-3, -2), (-2, -3)):
            cast |= sh(dy, dx) > ids
        mul[core2] = 0.8
        mul[core1] = 0.58
        mul[cast & ~core1] = np.minimum(mul[cast & ~core1], 0.56)
        mul[hi & ~core1 & ~cast] = 1.18
        # broad volume from the whole silhouette: lit from the upper left
        import cv2
        hgt = cv2.GaussianBlur(op.astype(np.float32), (0, 0), 3.0 * PX)
        gy, gx = np.gradient(hgt)
        lam = np.clip(0.5 + 2.2 * PX * (gx + gy), 0.0, 1.0)                 # gradient toward the light = facing it
        mul *= 0.82 + 0.3 * lam
        ys = np.nonzero(op.any(1))[0]
        top, bot = ys[0], ys[-1]
        tt = np.clip(((np.arange(S) - top) / max(1, bot - top) - 0.5) / 0.5, 0, 1)
        mul *= (1 - 0.22 * tt)[:, None]                                # light falls off toward the ground
        f *= mul[..., None]
        f[..., 2] += np.clip(1 - mul, 0, 1) * 16                       # shadows go cold
        a[..., :3] = np.where(lit[..., None], np.clip(f, 0, 255), a[..., :3]).astype(np.uint8)
    if rim:
        up, left = _shift(op, -1, 0), _shift(op, 0, -1)
        down, right = _shift(op, 1, 0), _shift(op, 0, 1)
        cold = op & ~glow & (~up | ~left)
        hot = op & ~glow & ~cold & (~down | ~right)
        f = a.astype(np.int16)
        f[cold, 0] += 26; f[cold, 1] += 24; f[cold, 2] += 28
        f[hot, 0] += HOT[0]; f[hot, 1] += HOT[1]; f[hot, 2] += HOT[2]
        a = np.clip(f, 0, 255).astype(np.uint8)
    edge = ~op & (_shift(op, -1, 0) | _shift(op, 1, 0) | _shift(op, 0, -1) | _shift(op, 0, 1))
    a[edge] = OUTL
    return Image.fromarray(a, "RGBA")


# ---------- APP-143: calm idles ----------
IDLE_FPS = 5           # a 1.6 s breath over 8 frames
IDLE_FRAMES = 8
SPECK = round(6 * PX)  # detached parts smaller than this are dropped (6 at 96 px, 8 at 128)
WAIST = {}             # per-sheet waist row overrides, when the 55% rule cuts a plume or a weapon badly
# figures drawn beside their base: the body (not the shadow) moved this many 96 px pixels so it stands on the anchor
# (measured with body_x on each sheet's idle frame 0; every sheet over 3 px off was moved, APP-143)
CENTRE_DX = {"grail-hound": -10, "war-wolf": -10, "lion-of-jabir": -10, "brazen-bull": -11, "pit-locust": -4, "desecrated-saint": -7,
             "yoke-fiend-1": -4, "yoke-fiend-2": -8, "yoke-fiend-3": -5, "yoke-fiend-4": -7, "yoke-fiend-5": -7,
             "goetic-warlock": -5, "sin-eater": -4, "communicant": -4, "lazarist-communicant": -3}
if S == 128:                                                                 # measured again on the 128 px art (APP-146)
    CENTRE_DX.update({"hunter-left-hand-path": -6, "wretched": -3, "desecrated-saint": 0})
_DX = [0]


def body_x(a):
    """the mean x of a frame's figure: the solid pixels of its largest part (the in-art shadow is translucent, so left out)"""
    solid = body_mask(a) & (a[..., 3] == 255)
    xs = np.nonzero(solid)[1]
    return float(xs.mean()) if len(xs) else 0.0


def shift_x(img, dx):
    """an RGBA image moved dx pixels sideways, the edge filled with nothing"""
    if not dx:
        return img
    a = np.asarray(img, np.uint8)
    o = np.zeros_like(a)
    dx = round(dx * PX * M.ZOOM)                         # dx is in 96 px pixels at zoom 1
    if not dx:
        return img
    if dx > 0:
        o[:, dx:] = a[:, :-dx]
    else:
        o[:, :dx] = a[:, -dx:]
    return Image.fromarray(o, "RGBA")


def parts(op):
    """8-connected parts of a boolean mask: (labels, sizes), label 0 is empty, sizes[i] the size of label i"""
    h, w = op.shape
    lab = np.zeros((h, w), np.int32)
    sizes = [0]
    for y0, x0 in zip(*np.nonzero(op)):
        if lab[y0, x0]:
            continue
        n = len(sizes)
        lab[y0, x0] = n
        stack, cnt = [(y0, x0)], 0
        while stack:
            y, x = stack.pop()
            cnt += 1
            for dy in (-1, 0, 1):
                for dx in (-1, 0, 1):
                    yy, xx = y + dy, x + dx
                    if 0 <= yy < h and 0 <= xx < w and op[yy, xx] and not lab[yy, xx]:
                        lab[yy, xx] = n
                        stack.append((yy, xx))
        sizes.append(cnt)
    return lab, sizes


def body_mask(a):
    """the largest opaque part of an RGBA frame (numpy array)"""
    lab, sizes = parts(a[..., 3] > 0)
    if len(sizes) == 1:
        return np.zeros(lab.shape, bool)
    return lab == int(np.argmax(sizes))


def waist_row(a, waist=None):
    """the row 55% of the way from the top of the body (largest part) to its lowest opaque row, or `waist` given"""
    if waist is not None:
        return round(waist * PX)                          # WAIST overrides are in 96 px rows
    ys = np.nonzero(body_mask(a).any(1))[0]
    if not len(ys):
        return a.shape[0] // 2
    return int(round(ys[0] + 0.55 * (ys[-1] - ys[0])))


def calm_idle(frames, breath=(3, 4, 5), waist=None, n=IDLE_FRAMES):
    """APP-143: an idle row rebuilt from its first frame: specks dropped, then `n` copies of it where the `breath` frames
    have every row above the waist line one pixel higher (the waist row drawn twice, so no gap). Rows at and below the
    waist never change, so the feet and the shadow stay on the anchor. Takes and returns 96 px RGBA frames (PIL images)."""
    a = np.asarray(frames[0].convert("RGBA"), np.uint8).copy()
    lab, sizes = parts(a[..., 3] > 0)
    if len(sizes) > 1:
        big = int(np.argmax(sizes))
        for i, s in enumerate(sizes):
            if i and i != big and s < SPECK:
                a[lab == i] = 0
    w = waist_row(a, waist)
    up = a.copy()
    up[:w - 1] = a[1:w]
    up[w - 1] = a[w]
    still, lift = Image.fromarray(a, "RGBA"), Image.fromarray(up, "RGBA")
    return [lift.copy() if i in breath else still.copy() for i in range(n)]


def whiten(img):
    a = np.asarray(img, np.uint8).copy()
    m = (a[..., 3] > 0) & ~((a[..., 0] == OUTL[0]) & (a[..., 1] == OUTL[1]) & (a[..., 2] == OUTL[2]))
    a[m] = (255, 236, 236, 255)
    return Image.fromarray(a, "RGBA")


def burn(char, fx, t, fi, colors=None):
    a = np.asarray(char, np.uint8).copy()
    f = np.asarray(fx, np.uint8).copy()
    yy, xx = np.mgrid[0:S, 0:S]
    h = (xx * 131 + yy * 7919) * 374761393 + 5 * 668265263
    h = (h ^ (h >> 13)) * 1274126177
    n = ((h & 0xFFFF) / 65536.0)
    key = n * 0.55 + (yy / S) * 0.45
    th = t * 1.05
    op = a[..., 3] > 0
    gone = op & (key < th)
    edge = op & ~gone & (key < th + 0.03)
    a[gone] = 0
    c1, c2 = colors or (R.FL1, R.FL2)
    a[edge] = c1
    ember = gone & (key > th - 0.05)
    ys, xs = np.nonzero(ember)
    for y, x in zip(ys, xs):
        ey = y - 2 - (x * 7 + y * 3 + fi) % 6
        if 0 <= ey < S:
            f[ey, x] = c1 if (x + y) % 3 else c2
    return Image.fromarray(a, "RGBA"), Image.fromarray(f, "RGBA")


# ---------- sockets in rig space ----------
def scr_angle(g, base3, dir3):
    a, b = g.s(base3), g.s(T.v3add(base3, dir3))
    return math.degrees(math.atan2(b[1] - a[1], b[0] - a[0]))


def sockets(g, p):
    """name -> dict(o3, A, under, vis, scr, ang).  Hand sockets carry a 3D origin and a sagittal angle A, so items are drawn
    in the rig's own three-quarter projection; head and back keep a flat screen frame."""
    J = g.J
    far = p.get("grip", "near") == "far"
    hand = (J["bhand"][0], J["bhand"][1], 2.0) if far else J["fhand"]
    s = {}

    def put(name, o3, A, under, vis=True):
        s[name] = dict(o3=o3, A=A, under=under, vis=vis, scr=g.s(o3), ang=scr_angle(g, o3, T.sag(A)))

    put("main", hand, p["wa"], p.get("wback", 0) >= 0.5, not p.get("hide_main"))
    if far:
        put("off", J["fel"], p["fs"] + p["fe"], False)
    else:
        put("off", J["bhand"], p["bs"] + p["be"], True)
    for key, sid, under in (("arm3", "f2", False), ("arm4", "b2", True)):
        if sid + "hand" in J:
            put(key, J[sid + "hand"], p.get(sid + "wa", 90), under)
    t = p["lean"] + p["head"]
    s["head"] = dict(o3=J["head"], A=None, under=False, vis=True, scr=g.s(J["head"]), ang=t)
    bk = g.body(-3.6 * T.BD, 15, 0)
    s["back"] = dict(o3=bk, A=None, under=True, vis=True, scr=g.s(bk), ang=p["lean"] - 90)
    return s


def dark(col, f=0.6, cool=True):
    r, gg, b = col[0] * f, col[1] * f, col[2] * f
    if cool:
        b += 8 * (1 - f)
        r += 4 * (1 - f)
    return (int(min(255, r)), int(min(255, gg)), int(min(255, b)), col[3] if len(col) > 3 else 255)


def lighten(col, f):
    return (min(255, int(col[0] * f + 10 * (f - 1))), min(255, int(col[1] * f + 10 * (f - 1))), min(255, int(col[2] * f + 12 * (f - 1))),
            col[3] if len(col) > 3 else 255)


ITEM_SCALE = 1.3          # hand-held items are drawn a little oversized so they read at sprite scale
ITEM_SCALE_BY_POSE = {"melee2": 1.08}   # long two-handers already reach the frame edge on the wind-up


class Pen3:
    """Item pen in the rig's 3D space: t along the item (sagittal angle A), s across it in the sagittal plane (+ = underside),
    n toward the camera side.  Flat shapes get a slab thickness, so blades, stocks and shields show an edge in 3/4 view."""

    def __init__(self, d, g, o3, A, k, depth=1.3):
        self.d, self.g, self.o, self.k, self.dep = d, g, o3, k, depth
        self.t3, self.s3 = T.sag(A), T.sag(A - 90)
        self.a = math.radians(scr_angle(g, o3, self.t3))

    def V(self, t, s, n=0.0):
        k = self.k
        return (self.o[0] + k * (t * self.t3[0] + s * self.s3[0]),
                self.o[1] + k * (t * self.t3[1] + s * self.s3[1]),
                self.o[2] + k * n)

    def P(self, t, s, n=None):
        return self.g.s(self.V(t, s, self.dep / 2 if n is None else n))

    def _slab(self, draw, col):
        """the far copy peeks out up and to the right: the item's top/back edge, which faces the light"""
        if FLAT:                                        # no thickness: a flat shape, lit by finish_flat like the rest
            return draw(0.0, col)
        h = self.dep / 2
        draw(-h, lighten(col, 1.32))
        draw(0.0, lighten(col, 1.12))
        draw(h, col)

    def poly(self, pts, col):
        self._slab(lambda n, c: self.d.polygon([self.P(t, s, n) for t, s in pts], fill=c), col)

    def seg(self, a, b, w, col):
        self._slab(lambda n, c: R.seg(self.d, self.P(*a, n), self.P(*b, n), w * self.k, c), col)

    def line(self, pts, col, w=1):
        self.d.line([self.P(t, s) for t, s in pts], fill=col, width=w)

    def disc(self, c, r, col):
        self._slab(lambda n, cc: R.disc(self.d, self.P(*c, n), r * self.k, cc), col)

    def dot(self, c, col):
        self.d.point(self.P(*c), fill=col)


class Pen(I.ItemPen if hasattr(I, "ItemPen") else object):
    pass


def _pen(d, at, ang, k):
    import layers
    pen = layers.ItemPen(d, ang, k)
    pen.c = at
    return pen


DEPTH = {"melee1": 2.0, "melee2": 2.6, "pistol": 2.4, "long": 3.0, "heavy": 3.8, "grenade": 3.0, "gear": 2.2, "bow": 1.8, "tome": 4.2}


def item_depth(info):
    return info.get("depth", DEPTH.get(info.get("pose"), 2.2))


def draw_item(d, item, sock, k, g=None):
    if not sock["vis"] or item not in I.ITEMS:
        return
    fn, info = I.ITEMS[item]
    if sock["A"] is not None and g is not None:
        fn(Pen3(d, g, sock["o3"], sock["A"], k * info.get("scale", ITEM_SCALE_BY_POSE.get(info.get("pose"), ITEM_SCALE)), item_depth(info)))
    else:
        fn(_pen(d, sock["scr"], sock["ang"], k))


# ---------- far-side shading ----------
class ShadeSD(M.SD):
    """SD that darkens fills while dim < 1 (far limbs, far wings), and paints a part-id buffer alongside: consecutive filled
    shapes of one colour share an id, later parts get higher ids (they are in front).  finish() shades from it."""
    dim = 1.0

    def __init__(self, d, idd=None):
        M.SD.__init__(self, d)
        self.idd, self.cur, self.last = idd, 0, None

    def _f(self, fill):
        return dark(fill, self.dim) if (fill is not None and self.dim < 1 and isinstance(fill, tuple)) else fill

    def _id(self, fill):
        if fill != self.last:
            self.cur, self.last = self.cur + 1, fill
        return self.cur

    def polygon(self, pts, fill=None, **kw):
        M.SD.polygon(self, pts, fill=self._f(fill))
        if self.idd is not None and fill is not None and len(pts) > 2:
            self.idd.polygon(self._pts(pts), fill=self._id(fill))

    def line(self, pts, fill=None, width=1, **kw):
        M.SD.line(self, pts, fill=self._f(fill), width=width)

    def point(self, xy, fill=None):
        M.SD.point(self, xy, fill=self._f(fill))

    def ellipse(self, box, fill=None, **kw):
        M.SD.ellipse(self, box, fill=self._f(fill))
        if self.idd is not None and fill is not None and box[2] - box[0] > 1.2:
            x0, y0, x1, y1 = box
            self.idd.ellipse([(x0 - M.X0) * M.SC, (y0 - M.Y0) * M.SC, (x1 - M.X0) * M.SC, (y1 - M.Y0) * M.SC], fill=self._id(fill))

    def arc(self, box, start, end, fill=None, width=1):
        M.SD.arc(self, box, start, end, fill=self._f(fill), width=width)


FAR_DIM = 0.66


def _far_wrap(fn, far_of):
    if getattr(fn, "_far_wrapped", False):
        return fn

    def w(d, g, *a, **kw):
        if not isinstance(d, ShadeSD) or not far_of(a):
            return fn(d, g, *a, **kw)
        old = d.dim
        d.dim = min(old, FAR_DIM)
        try:
            return fn(d, g, *a, **kw)
        finally:
            d.dim = old
    w._far_wrapped = True
    return w


def install_far_shading():
    """wrap the unit's limb and wing painters (as the unit module left them) so the far ones are drawn darker"""
    T.arm = _far_wrap(T.arm, lambda a: str(a[0]).startswith("b"))
    T.leg = _far_wrap(T.leg, lambda a: str(a[0]).startswith("b"))
    T.wings = _far_wrap(T.wings, lambda a: len(a) > 2 and a[2] < 0)


# ---------- one baked frame ----------
def render(p, effects, fi, flash, burn_t, place, k, body_parts):
    """place: list of (item, socket name).  body_parts(d, g, p, fi) draws the body."""
    p["_items"] = [it for it, _ in place]
    g = T.solve(p)
    socks = sockets(g, p)
    big = Image.new("RGBA", (BIG, BIG), (0, 0, 0, 0))
    idimg = Image.new("I", (BIG, BIG), 0)
    d = ShadeSD(ImageDraw.Draw(big), ImageDraw.Draw(idimg))
    for it, s in place:
        if s in socks and socks[s]["under"]:
            draw_item(d, it, socks[s], k, g)
    body_parts(d, g, p, fi)
    for it, s in place:
        if s in socks and not socks[s]["under"]:
            draw_item(d, it, socks[s], k, g)
    g.J["tip"] = T.v3add(g.J["fhand"], T.v3mul(T.sag(p["wa"]), 18 * k))
    fxb = Image.new("RGBA", (BIG, BIG), (0, 0, 0, 0))
    fd = M.SD(ImageDraw.Draw(fxb))
    T.fx_layer(fd, g, p, effects, fi)
    if p.get("muzzle"):
        for it, s in place:
            info = I.ITEMS.get(it, (None, {}))[1]
            if s == "main" and "muzzle" in info and s in socks and info.get("fx", "muzzle-flash"):
                sk = socks[s]
                pen = Pen3(fd, g, sk["o3"], sk["A"], k * info.get("scale", ITEM_SCALE_BY_POSE.get(info.get("pose"), ITEM_SCALE)), item_depth(info))
                at = pen.P(info["muzzle"][0], info["muzzle"][1])
                fxn = info.get("fx", "muzzle-flash")
                I.ITEMS[fxn][0](_pen(fd, at, sk["ang"], k))
    char = finish(reduce(big, 4), ids=np.asarray(idimg, np.int32)[1::3, 1::3])
    gy_px = int((R.GROUND - M.Y0) * M.SC / M.K + 3 * PX)
    if gy_px < S:                                     # a blade or maul striking the ground sinks into it
        a = np.asarray(char).copy()
        a[gy_px:] = 0
        char = Image.fromarray(a, "RGBA")
    if flash:
        char = whiten(char)
    fx = reduce(fxb, 3)
    if gy_px < S:
        f_ = np.asarray(fx).copy(); f_[gy_px:] = 0; fx = Image.fromarray(f_, "RGBA")
    if burn_t is not None:
        char, fx = burn(char, fx, burn_t, fi)
    if p.get("shade") is not None:                       # dissolving into shadow (teleports)
        char, fx = burn(char, fx, p["shade"], fi, ((70, 30, 96, 255), (150, 80, 200, 255)))
    char, fx = shift_x(char, _DX[0]), shift_x(fx, _DX[0])      # APP-143: a figure drawn beside its base moved onto it
    frame = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    cx = (g.ox - M.X0) * M.SC / M.K
    gy = (R.GROUND - M.Y0) * M.SC / M.K
    if p.get("sigil", 0) > 0:
        frame.alpha_composite(G.sigil(p["sigil"], cx, gy, fi))
    if p.get("shadow", 1) > 0:
        r = 24 * T.BASE_SCALE * PX * M.ZOOM
        sd = ImageDraw.Draw(frame)
        sd.ellipse([cx - r, gy - r * 0.22, cx + r - 1, gy + r * 0.12], fill=(10, 4, 10, int(120 * p.get("shadow", 1))))
        sd.ellipse([cx - r * 0.62, gy - r * 0.14, cx + r * 0.62, gy + r * 0.07], fill=(6, 2, 6, int(190 * p.get("shadow", 1))))
    frame.alpha_composite(char)
    frame.alpha_composite(fx)
    return frame


def standard_body(d, g, p, fi):
    if p.get("wback", 0) >= 0.5:
        T.arm(d, g, "f", False)
    T.wings(d, g, p, fi, -1)
    T.arm(d, g, "b", False)
    T.leg(d, g, "b", False)
    T.tail(d, g, p)
    T.wings(d, g, p, fi, 1)
    T.leg(d, g, "f", True)
    T.torso(d, g, p)
    T.loincloth(d, g, p)
    T.head(d, g, p)
    if p.get("wback", 0) < 0.5:
        T.arm(d, g, "f", True)


# ---------- sheets ----------
FAMILY = {"melee1": "fight", "melee2": "fight2h", "pistol": "shoot_pistol", "long": "shoot_long", "heavy": "shoot_heavy",
          "grenade": "throw", "bow": "shoot_bow", "tome": "shoot_tome"}


def plan_rows(base_rows, kit, default, library, events, fps, loops, extra_attacks=None):
    """base rows carry the default kit; then one attack row per weapon in the kit (row name 'family:weapon')."""
    rows = []
    main = default.get("melee") or default.get("ranged")
    gear = [(g_, I.ITEMS[g_][1]["socket"]) for g_ in default.get("gear", [])]
    for r in base_rows:
        rows.append((r, library[r], fps.get(r, 10), r in loops, events.get(r, {}), ([(main, "main")] if main else []) + gear, None))
    for w in kit:
        info = I.ITEMS[w][1]
        fam = FAMILY.get(info["pose"])
        if not fam or fam not in library:
            continue
        rows.append((f"{fam}:{w}", library[fam], fps.get(fam, 10), False, events.get(fam, {}), [(w, "main")] + gear, w))
    for name, fn, ev, place in (extra_attacks or []):
        rows.append((name, fn, fps.get(name.split(":")[0], 10), False, ev, place + gear, None))
    return rows


BARE = set()        # sheets with something floating or standing above the body (a crown, candles): their atlas says how tall the body itself is


def bare_px(rows, k, body_parts, gy):
    """figurePx of idle frame 0 without what stands above the body (p["_bare"]), measured as SheetSprites does"""
    fn = next(r[1] for r in rows if r[0] == "idle")
    it = fn()[0]
    a = np.asarray(render(dict(it[0], wing=it[0].get("wing", 0.7), _bare=1), [], 0, False, None, [], k, body_parts))   # empty-handed: a raised blade is not height
    return gy - int(np.nonzero(((a[..., 3] > 96) & body_mask(a))[:gy].any(1))[0][0])      # the largest part only, not a stray wing tip


def build(uid, rows, k, body_parts=standard_body, meta=None):
    install_far_shading()
    _DX[0] = CENTRE_DX.get(uid, 0)
    out_rows = []
    for name, fn, fps, loop, events, place, weapon in rows:
        items = fn()
        frames = []
        for fi, it in enumerate(items):
            p = dict(it[0])
            p.setdefault("wing", 0.7)
            frames.append(render(p, it[1], fi, it[2] if len(it) > 2 else False, it[3] if len(it) > 3 else None,
                                 [x for x in place if x[0]], k, body_parts))
        if name == "idle":                                # APP-143: one still frame and a one-pixel breath
            frames, fps = calm_idle(frames, waist=WAIST.get(uid)), IDLE_FPS
        out_rows.append((name, frames, fps, loop, events, weapon))
    cols = max(len(r[1]) for r in out_rows)
    sheet = Image.new("RGBA", (cols * S, len(out_rows) * S), (0, 0, 0, 0))
    gy = (R.GROUND - M.Y0) * M.SC / M.K
    atlas = {"model": uid, "image": f"{uid}.png", "frameWidth": S, "frameHeight": S, "view": "three-quarter", "facing": "right",
             "anchor": {"x": round((R.BASE["x"] - M.X0) * M.SC / M.K), "y": round(gy)}, "animations": {}, "attacks": {}}
    atlas.update(meta or {})
    if uid in BARE:
        atlas["figurePx"] = bare_px(rows, k, body_parts, round(gy))
    for r, (name, frames, fps, loop, events, weapon) in enumerate(out_rows):
        for c, fr in enumerate(frames):
            sheet.paste(fr, (c * S, r * S))
        # APP-41: "gone" is always the row's last frame (a death row may have fewer frames than the default), and no event may name a frame the row lacks
        events = {k: (len(frames) - 1 if k == "gone" else v) for k, v in events.items()}
        for k, v in events.items():
            assert 0 <= v < len(frames), f"{uid} {name}: event {k} on frame {v} of {len(frames)}"
        atlas["animations"][name] = {"row": r, "frames": len(frames), "fps": fps, "loop": loop, "events": events}
        if weapon:
            atlas["attacks"].setdefault(weapon, []).append(name)
    sheet.save(os.path.join(OUT, f"{uid}.png"))
    with open(os.path.join(OUT, f"{uid}.json"), "w") as f:
        json.dump(atlas, f, indent=1)
    return sheet, atlas


def edge_report(uid):
    a = json.load(open(os.path.join(OUT, f"{uid}.json")))
    im = np.asarray(Image.open(os.path.join(OUT, f"{uid}.png")))
    bad = []
    keep = {(8, 4, 8), (96, 90, 86), (214, 76, 24)}
    for n, v in a["animations"].items():
        for f in range(v["frames"]):
            fr = im[v["row"] * S:(v["row"] + 1) * S, f * S:(f + 1) * S]
            e = np.concatenate([fr[0], fr[-1], fr[:, 0], fr[:, -1]])
            e = [tuple(px[:3]) for px in e if px[3] > 0 and tuple(px[:3]) not in keep]
            if e:
                bad.append((n, f, len(e)))
    return bad
