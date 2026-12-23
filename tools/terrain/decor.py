"""SCENARIOS-15: the pictures of what lies about in the trenches (original art; numpy), two layers of the terrain atlas with clear pixels round them.

`decor-face`: each thing seen from its side (flat on a wall, or a low box's side). `decor-top`: the same thing seen from above, the wall at the
picture's upper edge; the 2D map draws these, and the 3D table the tops of the boxes. Same pixels to the inch, tones and light as surfaces.py.
RECTS is where each picture lies in its layer (x, y, w, h); bake.py writes it to terrain.json and TrenchDecor.kt repeats it (a test compares them).
"""
import numpy as np
from surfaces import rgb, light, dark, mid, line

FACE = {"ladder": (2, 2, 30, 120), "pipes": (36, 2, 88, 16), "sign": (36, 22, 40, 28), "ammo": (80, 22, 36, 18), "sacks": (80, 43, 40, 13),
        "spool": (36, 58, 77, 18), "shovel": (36, 78, 16, 50), "lantern": (56, 78, 14, 28)}
TOP = {"pipes": (2, 2, 88, 12), "ladder": (94, 2, 30, 22), "puddle": (2, 18, 56, 34), "ammo": (62, 28, 36, 22), "spool": (100, 28, 24, 24),
       "sacks": (2, 56, 40, 24), "sign": (46, 56, 40, 12), "shovel": (90, 56, 16, 24), "lantern": (110, 56, 14, 14)}


class Pic:
    """One picture: its pixels, clear until painted."""
    def __init__(self, w, h, seed):
        self.w, self.h, self.a, self.r = w, h, np.zeros((h, w, 4), np.float32), np.random.default_rng(seed)
        self.y, self.x = np.mgrid[0:h, 0:w]

    def put(self, m, c):
        self.a[m, :3], self.a[m, 3] = c, 255

    def rect(self, x, y, w, h, c):
        self.put((self.x >= x) & (self.x < x + w) & (self.y >= y) & (self.y < y + h), c)

    def slab(self, x, y, w, h, c):
        """A block: a dark outline, a lit upper and left edge, a shaded lower and right one."""
        self.rect(x, y, w, h, line(c))
        self.rect(x + 1, y + 1, w - 2, h - 2, dark(c))
        self.rect(x + 1, y + 1, w - 3, h - 3, light(c))
        self.rect(x + 2, y + 2, w - 4, h - 4, c)

    def grain(self, x, y, w, h, c, n, down=False):
        for _ in range(n):
            ln = int(self.r.integers(3, 9))
            gx, gy = x + int(self.r.integers(0, max(1, w))), y + int(self.r.integers(0, max(1, h)))
            self.rect(gx, gy, 1 if down else min(ln, x + w - gx), min(ln, y + h - gy) if down else 1, c)

    def blob(self, cx, cy, rx, ry, c, p=2.0):
        """A rounded lump, shaded as a stone is."""
        u, v = (self.x + 0.5 - cx) / rx, (self.y + 0.5 - cy) / ry
        d = np.abs(u) ** p + np.abs(v) ** p
        self.put(d <= 1, line(c))
        i = d <= 0.74
        self.put(i, c)
        self.put(i & (u + v * 1.4 < -0.7), light(c))
        self.put(i & (u * 0.6 + v * 1.4 > 0.62), dark(c))


WOOD, IRON, BAG = rgb(0x7A5C38), rgb(0x5E6058), rgb(0x93825E)


def f_ladder(p):
    for y in range(8, p.h - 4, 13):
        p.slab(4, y, p.w - 8, 5, rgb(0x8A683F))
    for x in (0, p.w - 7):
        p.slab(x, 0, 7, p.h, WOOD)
        p.grain(x + 2, 3, 3, p.h - 6, mid(WOOD), 14, True)
    for y in range(8, p.h - 4, 13):
        for x in (3, p.w - 4):
            p.rect(x, y + 2, 1, 1, line(WOOD))


def t_ladder(p):
    for y in (4, 11, 17):
        p.slab(4, y, p.w - 8, 4, rgb(0x8A683F))
    for x in (0, p.w - 7):
        p.slab(x, 0, 7, p.h, WOOD)


def _pipe(p, y, h, c, joints):
    p.rect(0, y, p.w, h, line(c))
    p.rect(0, y + 1, p.w, h - 2, c)
    p.rect(0, y + 1, p.w, 1, light(c))
    p.rect(0, y + h - 2, p.w, 1, dark(c))
    for x in joints:
        p.slab(x, y - 1 if y else 0, 6, h + (2 if y else 1), mid(c))
    p.grain(0, y + 2, p.w, h - 3, rgb(0x6E4A32), 7)


def f_pipes(p):
    _pipe(p, 1, 7, IRON, (12, 58))
    _pipe(p, 9, 6, rgb(0x6A5440), (34, 76))
    for x in (4, 46, 82):
        p.rect(x, 0, 2, p.h, line(IRON))


def t_pipes(p):
    _pipe(p, 1, 6, IRON, (12, 58))
    _pipe(p, 6, 5, rgb(0x6A5440), (34, 76))


def f_sign(p):
    p.rect(8, 0, 1, 8, line(IRON)); p.rect(31, 0, 1, 8, line(IRON))           # the wires it hangs from
    for y, c in ((6, rgb(0x8C7046)), (16, rgb(0x7E633C))):
        p.slab(0, y, p.w, 11, c)
        p.grain(3, y + 3, p.w - 8, 6, mid(c), 5)
    k = line(WOOD)
    p.rect(8, 15, 20, 3, k)                                                    # an arrow, painted
    for i in range(6):
        p.rect(27 + i, 11 + i, 1, 11 - 2 * i, k)
    for x in (3, p.w - 4):
        p.rect(x, 11, 1, 1, k); p.rect(x, 21, 1, 1, k)


def t_sign(p):
    p.slab(0, 1, p.w, 7, rgb(0x8C7046))
    p.slab(2, 6, p.w - 4, 6, rgb(0x7E633C))
    p.grain(4, 3, p.w - 10, 3, mid(WOOD), 4)


AMMO = rgb(0x5A5F42)


def f_ammo(p):
    p.slab(0, 0, p.w, p.h, AMMO)
    p.rect(1, 5, p.w - 2, 1, line(AMMO))                                       # the lid
    p.rect(1, 6, p.w - 2, 1, light(AMMO))
    for x in (6, p.w - 10):
        p.slab(x, 3, 4, 6, rgb(0x8A8468))                                      # its catches
    p.rect(13, 10, 10, 2, rgb(0xB0A67C)); p.rect(13, 13, 6, 1, rgb(0xB0A67C))   # stencilling
    p.grain(2, 8, p.w - 4, p.h - 10, mid(AMMO), 6)


def t_ammo(p):
    p.slab(0, 0, p.w, p.h, AMMO)
    for x in (7, p.w - 10):
        p.rect(x, 1, 3, p.h - 2, mid(AMMO)); p.rect(x, 1, 1, p.h - 2, light(AMMO))
    p.rect(13, 9, 10, 1, line(IRON)); p.rect(13, 12, 10, 1, line(IRON)); p.rect(13, 10, 10, 2, rgb(0x9A8458))   # the rope handle
    p.grain(2, 3, p.w - 4, p.h - 6, mid(AMMO), 8)


def f_spool(p):
    """Round the drum: a flange above and below, wire wound between them."""
    w = rgb(0x7C7870)
    p.rect(0, 0, p.w, p.h, line(w))
    for y in range(4, p.h - 4):
        for x in range(p.w):
            k = (x + y * 2) % 5
            p.rect(x, y, 1, 1, light(w) if k == 0 else dark(w) if k in (3, 4) else w)
    for y in (0, p.h - 4):
        p.rect(0, y, p.w, 4, WOOD); p.rect(0, y, p.w, 1, light(WOOD)); p.rect(0, y + 3, p.w, 1, line(WOOD))


def t_spool(p):
    c = p.w / 2
    d = np.hypot(p.x + 0.5 - c, p.y + 0.5 - c)
    p.put(d <= c, line(WOOD))
    p.put(d <= c - 1, WOOD)
    p.put((d <= c - 1) & (p.x + p.y < p.w * 0.62), light(WOOD))
    p.put((d <= c - 1) & (p.x + p.y > p.w * 1.35), dark(WOOD))
    for x in (7, 12, 17):
        p.put((d <= c - 2) & (p.x == x), line(WOOD) * 1.6)
    p.put(d <= 4, light(IRON)); p.put(d <= 2.6, line(IRON))


def f_sacks(p):
    p.blob(10, 7.5, 10.4, 6.4, BAG, 3); p.blob(30, 7, 10.4, 6.6, rgb(0x887856), 3)
    p.blob(20, 6.5, 9, 6.5, rgb(0x9C8B66), 3)


def t_sacks(p):
    p.blob(10, 9, 9.8, 8.6, rgb(0x887856), 2.8); p.blob(30, 9.5, 9.8, 9, BAG, 2.8)
    p.blob(20, 15.5, 11.5, 8.4, rgb(0x9C8B66), 2.8)
    for x, y in ((9, 5), (30, 5), (20, 13)):
        p.rect(x - 2, y, 5, 1, dark(BAG)); p.rect(x, y - 1, 1, 3, line(BAG))       # the tied necks


def t_puddle(p):
    a = np.arctan2(p.y - p.h / 2 + 0.5, (p.x - p.w / 2 + 0.5) * p.h / p.w)
    d = np.hypot((p.x + 0.5 - p.w / 2) / (p.w / 2), (p.y + 0.5 - p.h / 2) / (p.h / 2))
    e = 0.86 + 0.09 * np.sin(3 * a + 0.7) + 0.05 * np.sin(5 * a + 2)
    w = rgb(0x39434A)
    p.put(d <= e, rgb(0x2A2119))                                              # the wet lip
    p.put(d <= e - 0.13, w)
    p.put((d <= e - 0.13) & (d > e - 0.24) & (p.y < p.h / 2), line(w) * 1.3)
    for x, y, n in ((20, 13, 13), (17, 15, 7), (30, 21, 10), (34, 23, 5), (13, 20, 4)):
        p.rect(x, y, n, 1, light(light(w)))                                    # the sky in it


def f_shovel(p):
    c = p.w // 2
    p.slab(c - 5, 0, 10, 4, WOOD)                                              # the grip
    p.rect(c - 2, 3, 4, 30, line(WOOD)); p.rect(c - 1, 3, 2, 30, WOOD); p.rect(c - 1, 3, 1, 30, light(WOOD))
    s = rgb(0x74766E)
    u = np.abs(p.x + 0.5 - c); v = p.y - 30
    m = (v >= 0) & (u <= np.where(v < 11, 7.6, 7.6 - (v - 11) * 0.72))
    p.put(m, line(s))
    i = (v >= 1) & (v < 18) & (u <= np.where(v < 11, 6.4, 6.4 - (v - 11) * 0.72))
    p.put(i, s); p.put(i & (p.x < c - 3), light(s)); p.put(i & (p.x > c + 2), dark(s))
    p.put(i & (v > 12), rgb(0x5A4936))                                          # earth on the blade
    p.rect(c - 1, 31, 2, 7, dark(s))


def t_shovel(p):
    c = p.w // 2
    p.slab(c - 5, 0, 10, 4, WOOD)
    p.rect(c - 2, 3, 4, 9, line(WOOD)); p.rect(c - 1, 3, 2, 9, WOOD)
    p.blob(c, 16, 7.6, 7.6, rgb(0x74766E), 2.6)


def f_lantern(p):
    k, glow = rgb(0x55504A), rgb(0xF0B650)
    c = p.w // 2
    p.rect(c - 1, 0, 2, 3, line(k)); p.rect(c - 4, 3, 8, 1, line(k)); p.rect(c - 5, 4, 1, 5, line(k)); p.rect(c + 4, 4, 1, 5, line(k))   # hook, bail
    p.slab(2, 6, p.w - 4, 5, k)
    p.rect(2, 11, p.w - 4, 12, line(k)); p.rect(3, 11, p.w - 6, 12, glow)
    p.rect(5, 13, 4, 8, rgb(0xFFE7A0)); p.rect(c - 1, 11, 1, 12, line(k))
    p.slab(1, 22, p.w - 2, 6, k)


def t_lantern(p):
    p.rect(6, 0, 2, 4, line(IRON))
    p.blob(7, 8, 6.4, 6, rgb(0xD9A044)); p.blob(7, 8, 3, 2.8, rgb(0x55504A))


def _layer(n, rects, prefix):
    out = np.zeros((128, 128, 4), np.float32)
    for i, (name, (x, y, w, h)) in enumerate(rects.items()):
        assert x >= 0 and y >= 0 and x + w <= 128 and y + h <= 128
        p = Pic(w, h, 150100 + i)
        globals()[prefix + name](p)
        out[y:y + h, x:x + w] = p.a
    if n != 128:                                                               # another density: the same pictures, nearest
        i = np.arange(n) * 128 // n
        out = out[i][:, i]
    return out.round().clip(0, 255).astype(np.uint8)


# appended to the atlas after surfaces.SURFACES, in this order
LAYERS = [("decor-face", lambda n: _layer(n, FACE, "f_")), ("decor-top", lambda n: _layer(n, TOP, "t_"))]
