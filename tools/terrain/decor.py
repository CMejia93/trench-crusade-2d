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


# ---------- SCENARIOS-29: ragged borders between two grounds, and what lies flat on the ground ----------
STRIPS = 4                                                                      # strips in a fringe layer, each 32 of its 128 px deep


def _fringe(n, names):
    """Four strips one under another, each a ground whose lower edge is torn: laid over the next cell along a border, solid side to the border. Repeats left to right."""
    import surfaces as S
    out = np.zeros((n, n, 4), np.uint8)
    d = n // STRIPS
    for i, name in enumerate(names):
        t, r = S.draw(name), np.random.default_rng(290 + i * 7 + len(name))
        f = np.fft.fftfreq(n)
        def wave(px):
            v = np.fft.ifft(np.fft.fft(r.standard_normal(n)) * np.exp(-2 * np.pi ** 2 * (f * px * n / 128) ** 2)).real
            return (v - v.min()) / (v.max() - v.min())
        reach = (0.12 + 0.62 * wave(9) + 0.2 * wave(2.2)) * d
        y, x = np.mgrid[0:d, 0:n]
        m = y < reach[None, :]
        for _ in range(26):                                                    # crumbs torn off beyond the edge
            cy, cx, q = int(r.integers(d // 4, d - 3)), int(r.integers(0, n)), r.uniform(0.8, 2.6)
            m |= (y - cy) ** 2 + ((x - cx + n // 2) % n - n // 2) ** 2 < q * q
        a = t[:d].astype(np.float32).copy()
        edge = m & ~np.roll(m, -1, 0)
        a[edge] *= 0.72                                                          # its lower lip in shade
        out[i * d:(i + 1) * d, :, :3], out[i * d:(i + 1) * d, :, 3] = a.clip(0, 255), m * 255
    return out


BITS = {"grass": (0, 0, 26, 22), "leaves": (28, 0, 36, 28), "stones": (66, 0, 30, 20), "straw": (0, 24, 26, 20), "scorch": (0, 46, 48, 44), "boots": (98, 0, 18, 44),
        "papers": (66, 22, 24, 18), "helmet": (50, 30, 14, 14), "boards": (50, 46, 44, 14), "bricks": (50, 62, 38, 26), "cases": (92, 46, 24, 14), "wheelrut": (0, 92, 128, 18),
        "crack": (90, 62, 36, 28), "rags": (0, 112, 26, 14), "tin": (30, 112, 10, 10), "bone": (44, 112, 16, 12), "nails": (64, 112, 22, 14), "splinters": (90, 112, 34, 14)}


def b_grass(p):
    for q in range(16):
        x, h = int(p.r.integers(3, p.w - 3)), int(p.r.integers(5, 12))
        y = int(p.r.integers(h + 1, p.h - 1))
        c = rgb([0x68683A, 0x7E7848, 0x565632][q % 3])
        for k in range(h):
            p.rect(x + (k > h * 0.6) * (1 if q % 2 else -1), y - k, 1, 1, light(c) if k > h - 3 else dark(c) if k < 2 else c)


def b_leaves(p):
    for q in range(44):
        x, y = int(np.clip(p.r.normal(p.w / 2, p.w / 5), 1, p.w - 4)), int(np.clip(p.r.normal(p.h / 2, p.h / 5), 1, p.h - 3))
        c = rgb([0x7A5230, 0x8A6236, 0x6A4428, 0x94703E][q % 4])
        p.rect(x, y + 1, 3, 1, dark(c)); p.rect(x, y, 2, 1, light(c)); p.rect(x + 1, y, 2, 1, c)


def b_stones(p):
    for q in range(8):
        w, h = p.r.uniform(2.2, 4.8), p.r.uniform(1.8, 3.4)
        p.blob(p.r.uniform(5, p.w - 5), p.r.uniform(4, p.h - 4), w, h, rgb([0x7D776A, 0x6A655C, 0x8C8370][q % 3]))


def b_straw(p):
    for q in range(46):
        k, x, y = p.r.uniform(-1, 1), int(p.r.integers(2, p.w - 9)), int(p.r.integers(5, p.h - 5))
        c = rgb([0xA48C50, 0x8E7844, 0xB69E60, 0x6E5C34][q % 4])
        for d in range(int(p.r.integers(4, 9))):
            p.rect(x + d, int(np.clip(y + d * k, 0, p.h - 1)), 1, 1, c)


def b_scorch(p):
    u, v = (p.x + 0.5 - p.w / 2) / (p.w / 2), (p.y + 0.5 - p.h / 2) / (p.h / 2)
    a = np.arctan2(v, u)
    ray = 0.62 + 0.16 * np.sin(a * 5 + 1) + 0.12 * np.sin(a * 11) + 0.1 * p.r.random((p.h, p.w))
    d = np.hypot(u, v)
    p.put((d < ray) & (p.r.random((p.h, p.w)) < 1.25 - d), rgb(0x2C2622))
    p.put((d < ray * 0.62), rgb(0x211D1A))
    p.put((d < ray * 0.5) & (p.r.random((p.h, p.w)) < 0.12), rgb(0x55504A))


def b_boots(p):
    for q in range(4):
        x, y = 3 + (q % 2) * 8, 1 + q * 11
        p.rect(x, y, 4, 6, rgb(0x2E261E)); p.rect(x, y + 7, 4, 2, rgb(0x2E261E)); p.rect(x + 4, y + 1, 1, 8, rgb(0x6E6250))


def b_papers(p):
    for x, y, w, h in ((2, 2, 8, 6), (12, 7, 9, 7), (5, 11, 7, 5)):
        p.rect(x, y, w, h, line(rgb(0x8A8270))); p.rect(x, y, w - 1, h - 1, rgb(0xC9BFA4))
        for k in range(1, h - 2, 2):
            p.rect(x + 1, y + k, w - 4, 1, rgb(0x8E866E))


def b_helmet(p):
    p.blob(7, 7, 6.8, 6.6, rgb(0x59604C), 2.3); p.blob(6.4, 6.2, 3.4, 3.2, rgb(0x6C735C))


def b_boards(p):
    for y, x, w in ((0, 3, 36), (5, 0, 40), (10, 8, 30)):
        p.slab(x, y, w, 4, rgb([0x7A5C38, 0x66502F][y % 2])); p.grain(x + 2, y + 1, w - 5, 2, mid(WOOD), 6)


def b_bricks(p):
    for q in range(17):
        x, y = int(np.clip(p.r.normal(p.w / 2, p.w / 4.6), 0, p.w - 7)), int(np.clip(p.r.normal(p.h / 2, p.h / 4.6), 0, p.h - 6))
        w, h = (6, 4) if q % 3 else (4, 5)
        p.slab(x, y, w, h, rgb([0x7C5142, 0x6B4439, 0x85594A, 0x8A7F70][q % 4]))


def b_cases(p):
    for x, y, d in ((1, 1, 0), (12, 2, 1), (4, 8, 0), (14, 9, 0), (20, 1, 1)):
        c = rgb(0xA88A46)
        if d:
            p.rect(x, y, 3, 8, line(c)); p.rect(x, y, 2, 7, c); p.rect(x, y, 1, 6, light(c))
        else:
            p.rect(x, y, 8, 3, line(c)); p.rect(x, y, 7, 2, c); p.rect(x, y, 6, 1, light(c))


def b_wheelrut(p):
    for y in (2, 12):
        for x in range(p.w):
            j = int(round(np.sin(x / p.w * 2 * np.pi * 2)))
            if p.r.random() < 0.94:
                p.rect(x, y + j, 1, 3, rgb(0x352B20)); p.rect(x, y + j + 3, 1, 1, rgb(0x7A6A52))


def b_crack(p):
    for q in range(4):
        x, y, a = p.w / 2, p.h / 2, q * np.pi / 2 + 0.5
        for _ in range(16):
            p.rect(int(x), int(y), 1, 1, rgb(0x2A221B)); a += p.r.uniform(-0.6, 0.6); x += np.cos(a); y += np.sin(a) * 0.8


def b_rags(p):
    c = rgb(0x6A6450)
    p.blob(9, 7, 8.5, 5.6, c, 3); p.blob(18, 8, 7, 4.6, rgb(0x5A5646), 3); p.rect(5, 6, 9, 1, dark(c)); p.rect(12, 9, 8, 1, dark(c))


def b_tin(p):
    p.blob(5, 5, 4.8, 4.6, rgb(0x8C8E86)); p.blob(5, 5, 2.6, 2.4, rgb(0x4A4640))


def b_bone(p):
    c = rgb(0xB8AC8E)
    p.rect(3, 5, 10, 3, line(c)); p.rect(3, 5, 10, 2, c)
    for x, y in ((1, 3), (1, 7), (12, 3), (12, 7)):
        p.rect(x, y, 3, 3, c); p.rect(x + 2, y + 2, 1, 1, dark(c))


def b_nails(p):
    for q in range(9):
        x, y = int(p.r.integers(1, p.w - 5)), int(p.r.integers(1, p.h - 2))
        p.rect(x, y, 4, 1, rgb(0x8E8A7E)); p.rect(x + 1, y + 1, 4, 1, rgb(0x2C2622))


def b_splinters(p):
    for q in range(8):
        x, y, k = int(p.r.integers(0, p.w - 12)), int(p.r.integers(2, p.h - 3)), p.r.uniform(-0.3, 0.3)
        for d in range(int(p.r.integers(6, 12))):
            p.rect(x + d, int(np.clip(y + d * k + 1, 0, p.h - 1)), 1, 1, dark(WOOD) * 0.7); p.rect(x + d, int(np.clip(y + d * k, 0, p.h - 1)), 1, 1, light(WOOD) if d % 4 else WOOD)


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


def s_coil(p):
    """A run of barbed wire seen from the side: loops one through another, barbs on them. Repeats left to right."""
    for k in range(8):
        cx = k * 16 + 8
        c = rgb([0x7A6A58, 0x5E5248][k % 2])
        for a in np.arange(0, 2 * np.pi, 0.045):
            x, y = int(cx + np.cos(a) * 13) % p.w, int(p.h / 2 + np.sin(a) * (p.h / 2 - 1.5))
            p.rect(x, y, 1, 1, light(c) if np.sin(a) < -0.3 else c)
        for a in np.arange(0.3, 2 * np.pi, 0.8):
            x, y = int(cx + np.cos(a) * 13) % p.w, int(p.h / 2 + np.sin(a) * (p.h / 2 - 1.5))
            p.rect(max(0, x - 1), y, 3, 1, rgb(0x2C2622)); p.rect(x, max(0, y - 1), 1, 3, rgb(0x2C2622))


def s_bars(p):
    """What is left of a barred window: iron bars, some bent or gone at the foot."""
    c = rgb(0x4A443E)
    for k, x in enumerate(range(3, p.w - 2, 7)):
        h = p.h if k % 3 == 0 else int(p.h * p.r.uniform(0.35, 0.85))
        p.rect(x, 0, 2, h, c); p.rect(x + 1, 0, 1, h, dark(c))
    p.rect(0, 9, p.w, 2, c); p.rect(0, 11, p.w, 1, dark(c))


def s_board(p):
    """A painted sign board, its words worn away."""
    p.rect(0, 0, p.w, p.h, line(WOOD)); p.rect(1, 1, p.w - 2, p.h - 2, rgb(0x8E7A58))
    for x, w in ((3, 5), (9, 3), (13, 7)):
        p.rect(x, 3, w, 2, rgb(0x2C241C))
    p.rect(1, p.h - 2, p.w - 2, 1, mid(WOOD))


SIDES = {"coil": (0, 0, 128, 30), "bars": (0, 32, 44, 40), "board": (46, 32, 24, 9)}


# ---------- SCENARIOS-33: what lies about in the six real places ----------
BITS2 = {"books": (0, 0, 30, 20), "painting": (32, 0, 30, 24), "petals": (64, 0, 34, 26), "glass": (100, 0, 26, 24), "apples": (0, 26, 30, 22), "oil": (0, 50, 44, 34), "gears": (46, 28, 30, 28),
         "chain": (78, 28, 44, 18), "rope": (46, 58, 26, 26), "net": (74, 50, 52, 36), "weed": (0, 86, 40, 20), "tickets": (42, 88, 30, 18), "poster": (74, 88, 22, 30), "coal": (98, 88, 28, 20),
         "drain": (0, 108, 24, 18), "spanner": (28, 108, 40, 14), "horseshoe": (98, 110, 14, 14)}


def b2_books(p):
    for x, y, w, h, c in ((1, 2, 11, 8, 0x6A3A30), (14, 5, 12, 9, 0x3E5048), (4, 11, 10, 8, 0x7A6A42)):
        p.slab(x, y, w, h, rgb(c)); p.rect(x + 2, y + h - 2, w - 3, 1, rgb(0xC9BFA4))
    p.rect(17, 0, 10, 6, line(rgb(0x8A8270))); p.rect(17, 0, 4, 5, rgb(0xC9BFA4)); p.rect(22, 0, 4, 5, rgb(0xBDB297))   # one lying open


def b2_painting(p):
    p.slab(0, 0, p.w, p.h, rgb(0x9A7E42)); p.rect(3, 3, p.w - 6, p.h - 6, line(rgb(0x5A4A32)))
    p.rect(4, 4, p.w - 8, 8, rgb(0x7E8A86)); p.rect(4, 11, p.w - 8, 5, rgb(0x55603C)); p.rect(4, 15, p.w - 8, 5, rgb(0x6A5638))
    p.rect(8, 8, 5, 5, rgb(0x3E4A30)); p.rect(18, 7, 4, 5, rgb(0x8E8266))
    for q in range(9):
        p.rect(12 + q, 6 + q, 2, 1, rgb(0x2A2119))                              # slashed


def b2_petals(p):
    for q in range(34):
        x, y = int(np.clip(p.r.normal(p.w / 2, p.w / 5), 1, p.w - 4)), int(np.clip(p.r.normal(p.h / 2, p.h / 5), 1, p.h - 3))
        c = rgb([0x8E3E3A, 0xA8605A, 0x4E5A34, 0x74302E][q % 4])
        p.rect(x, y + 1, 2, 1, dark(c)); p.rect(x, y, 2, 1, c)


def b2_glass(p):
    for q in range(15):
        x, y, n = int(p.r.integers(1, p.w - 6)), int(p.r.integers(1, p.h - 6)), int(p.r.integers(2, 6))
        for k in range(n):
            p.rect(x, y + k, n - k, 1, rgb(0x7E9294)); p.rect(x, y + k, 1, 1, rgb(0xC6D4D2))


def b2_apples(p):
    for q in range(11):
        p.blob(p.r.uniform(3, p.w - 4), p.r.uniform(3, p.h - 4), 2.9, 2.8, rgb([0x8A4030, 0x7E7A3A, 0x9A6A34, 0x6E5A40][q % 4]))


def b2_oil(p):
    u, v = (p.x + 0.5 - p.w / 2) / (p.w / 2), (p.y + 0.5 - p.h / 2) / (p.h / 2)
    a = np.arctan2(v, u)
    e = 0.76 + 0.12 * np.sin(3 * a + 1) + 0.08 * np.sin(7 * a)
    d = np.hypot(u, v)
    p.put(d < e, rgb(0x1C1918))
    p.put((d < e - 0.18) & (v < 0) & (np.abs(d - 0.45) < 0.06), rgb(0x3C4250))
    p.put((d < e - 0.25) & (v < 0.1) & (np.abs(d - 0.3) < 0.05), rgb(0x57483E))


def _cog(p, cx, cy, r, teeth, c):
    d, a = np.hypot(p.x + 0.5 - cx, p.y + 0.5 - cy), np.arctan2(p.y + 0.5 - cy, p.x + 0.5 - cx)
    rim = r + 1.8 * (np.sin(a * teeth) > 0)
    p.put(d < rim + 0.9, line(c)); p.put(d < rim, c); p.put((d < rim) & (p.x + p.y < cx + cy - r * 0.8), light(c)); p.put((d < rim) & (p.x + p.y > cx + cy + r * 0.8), dark(c))
    p.put((d < r * 0.66) & (d > r * 0.36) & (np.abs(np.sin(a * 2)) > 0.35), line(c)); p.put(d < r * 0.16, line(c))


def b2_gears(p):
    _cog(p, 11, 12, 8.4, 10, rgb(0x5E5A52)); _cog(p, 22.5, 20.5, 5, 7, rgb(0x6E5A46))


def b2_chain(p):
    c = rgb(0x5A544C)
    for q in range(15):
        x = 1 + q * 2.8; y = p.h / 2 + np.sin(q * 0.75) * 5.5
        if q % 2:
            p.rect(int(x), int(y), 4, 2, line(c)); p.rect(int(x), int(y), 4, 1, light(c))
        else:
            p.rect(int(x), int(y) - 1, 4, 4, line(c)); p.rect(int(x), int(y) - 1, 3, 1, light(c)); p.rect(int(x) + 1, int(y) + 1, 1, 1, rgb(0x2A221B))


def b2_rope(p):
    c, d = rgb(0x9A8458), np.hypot(p.x + 0.5 - 13, p.y + 0.5 - 13)
    a = np.arctan2(p.y - 13, p.x - 13)
    p.put(d < 12.6, line(c)); k = (d + a / (2 * np.pi) * 3) % 3
    p.put((d < 12) & (d > 2.4), c); p.put((d < 12) & (d > 2.4) & (k < 1), dark(c)); p.put((d < 12) & (d > 2.4) & (k > 2) & (p.x + p.y < 27), light(c))


def b2_net(p):
    e = np.hypot((p.x + 0.5 - p.w / 2) / (p.w / 2), (p.y + 0.5 - p.h / 2) / (p.h / 2)) < 0.8 + 0.18 * np.sin(np.arctan2(p.y - p.h / 2, p.x - p.w / 2) * 5)
    wob = np.round(np.sin(p.y * 0.5) * 1.3)
    m = ((p.x + p.y + wob) % 6 == 0) | ((p.x - p.y + wob) % 6 == 0)
    p.put(e & np.roll(m, 1, 0), rgb(0x2E2A22)); p.put(e & m, rgb(0x8C7E5C))
    for x, y in ((8, 8), (26, 4), (42, 12), (14, 27), (36, 29)):
        p.blob(x, y, 2.8, 2.6, rgb(0x9A6A3C))                                    # its corks


def b2_weed(p):
    for q in range(13):
        x, y = p.r.uniform(6, p.w - 10), p.r.uniform(4, p.h - 5)
        c = rgb([0x3E5230, 0x4C6238, 0x34452A][q % 3])
        for k in range(int(p.r.integers(6, 14))):
            p.rect(int(x + k), int(np.clip(y + np.sin(k * 0.8 + q) * 1.8, 0, p.h - 2)), 1, 2, c); p.rect(int(x + k), int(np.clip(y + np.sin(k * 0.8 + q) * 1.8, 0, p.h - 2)), 1, 1, light(c))


def b2_tickets(p):
    for q in range(8):
        x, y = int(p.r.integers(0, p.w - 7)), int(p.r.integers(0, p.h - 5))
        c = rgb([0xC2B48C, 0xA8705C, 0x8E9A86][q % 3]); p.rect(x, y, 6, 4, line(c)); p.rect(x, y, 5, 3, c); p.rect(x + 1, y + 1, 3, 1, dark(c))


def _bill(p, paper, band, figure):
    p.rect(0, 0, p.w, p.h, line(paper)); p.rect(0, 0, p.w - 1, p.h - 1, paper)
    p.rect(2, 2, p.w - 5, 5, band); p.rect(4, 4, p.w - 9, 1, paper)
    figure(p)
    for y in (p.h - 7, p.h - 4):
        p.rect(3, y, p.w - 8, 1, rgb(0x4A4236))
    p.put((p.x + p.y > p.w + p.h - 9), (0, 0, 0)); p.a[(p.x + p.y > p.w + p.h - 9), 3] = 0          # a torn corner
    p.a[(p.y < 3) & (p.x < 4), 3] = 0


def b2_poster(p):
    _bill(p, rgb(0xB8AC8C), rgb(0x7A3A30), lambda q: (q.blob(11, 14, 4.5, 5, rgb(0x6A5A44)), q.rect(6, 18, 10, 4, rgb(0x55604C))))


def b2_coal(p):
    for q in range(12):
        p.blob(p.r.uniform(4, p.w - 4), p.r.uniform(3, p.h - 4), p.r.uniform(2, 4), p.r.uniform(1.8, 3.2), rgb([0x34302E, 0x3E3A38][q % 2]))


def b2_drain(p):
    c = rgb(0x4E4C46)
    p.slab(0, 0, p.w, p.h, c)
    for x in range(4, p.w - 3, 4):
        p.rect(x, 3, 2, p.h - 6, rgb(0x16130F)); p.rect(x + 2, 3, 1, p.h - 6, light(c))


def b2_spanner(p):
    c = rgb(0x6A6A62)
    p.rect(6, 5, 26, 5, line(c)); p.rect(6, 5, 26, 3, c); p.rect(6, 5, 26, 1, light(c))
    p.blob(5, 7, 5, 6, c); p.blob(34, 7, 5.4, 6.6, c); p.a[(p.x > 34) & (np.abs(p.y - 6.5) < 2.6), 3] = 0; p.rect(3, 6, 3, 3, line(c))


def b2_horseshoe(p):
    c, d = rgb(0x6E665A), np.hypot(p.x + 0.5 - 7, (p.y + 0.5 - 7) * 0.9)
    m = (d < 6.4) & (d > 3) & ((p.y < 8) | (np.abs(p.x - 6.5) > 2.6)); p.put(m, line(c)); p.put(m & (d < 5.6), c); p.put(m & (d > 4.6) & (d < 5.6) & (p.y < 6), light(c))


def s_bill_a(p):
    _bill(p, rgb(0xB8AC8C), rgb(0x7A3A30), lambda q: (q.blob(11, 13, 4.5, 5, rgb(0x6A5A44)), q.rect(6, 17, 10, 5, rgb(0x55604C))))


def s_bill_b(p):
    _bill(p, rgb(0xA6A48E), rgb(0x3A4A54), lambda q: (q.rect(5, 10, 11, 2, rgb(0x3A4A54)), q.rect(4, 14, 13, 6, rgb(0x8A6A3A)), q.rect(9, 9, 3, 12, rgb(0x5A4630))))


def _fascia(p, c, ink, word):
    p.slab(0, 0, p.w, p.h, c)
    x = 5
    for w in word:
        p.rect(x, 4, w, p.h - 8, ink)
        if w > 3:
            p.rect(x + 1, 6, w - 2, p.h - 12, c)
        x += w + 2
    p.grain(2, 2, p.w - 4, p.h - 4, mid(c), 12)


def s_shop_a(p): _fascia(p, rgb(0x3E5248), rgb(0xB89C58), (5, 4, 2, 5, 5, 3, 5, 4))


def s_shop_b(p): _fascia(p, rgb(0x6A342C), rgb(0xC2B088), (4, 5, 5, 2, 4, 5, 5))


def s_nameboard(p): _fascia(p, rgb(0xB4AA92), rgb(0x2C2A28), (5, 5, 2, 5, 4, 5, 5, 3))


def s_clock(p):
    d = np.hypot(p.x + 0.5 - 10, p.y + 0.5 - 10)
    p.put(d < 10, rgb(0x2A2724)); p.put(d < 8.4, rgb(0xC8BFA6)); p.put((d < 8.4) & (p.x + p.y > 24), rgb(0xAAA189))
    for q in range(12):
        p.rect(int(10 + np.cos(q * np.pi / 6) * 7), int(10 + np.sin(q * np.pi / 6) * 7), 1, 1, rgb(0x2A2724))
    p.rect(10, 5, 1, 6, rgb(0x2A2724)); p.rect(10, 10, 5, 1, rgb(0x2A2724)); p.rect(3, 9, 5, 1, rgb(0x2A2724)); p.rect(6, 8, 1, 3, rgb(0x2A2724))


def s_buoy(p):
    d, a = np.hypot(p.x + 0.5 - 10, p.y + 0.5 - 10), np.arctan2(p.y - 9.5, p.x - 9.5)
    m = (d < 9.8) & (d > 4.6); p.put(m, line(rgb(0xB8AE98))); i = (d < 9) & (d > 5.4)
    p.put(i, rgb(0xBCB29C)); p.put(i & (np.abs(np.sin(a * 2 + 0.8)) > 0.8), rgb(0x8A3A2C)); p.put(i & (d > 8) & (p.x + p.y > 20), rgb(0x8E8672))


def s_trellis(p):
    c = rgb(0x7E7662)
    for k in range(-p.h, p.w + p.h, 7):
        p.put(np.abs(p.x - p.y - k) < 1, dark(c)); p.put(np.abs(p.x + p.y - k) < 1, c)
    for q in range(120):
        x, y = int(np.clip(p.r.normal(p.w / 2 + np.sin(q) * 5, 4), 0, p.w - 3)), int(p.r.triangular(0, p.h * 0.45, p.h - 2))
        g = rgb([0x3E4E2C, 0x4C5C36, 0x34422A][q % 3]); p.rect(x, y, 3, 2, dark(g)); p.rect(x, y, 2, 1, light(g))
    for q in range(13):
        x, y = int(p.r.integers(1, p.w - 4)), int(p.r.integers(2, p.h - 8)); r = rgb([0x9A3E3C, 0xB4706A][q % 2]); p.rect(x, y, 3, 3, dark(r)); p.rect(x, y, 2, 2, r); p.rect(x, y, 1, 1, light(r))


def s_timeboard(p):
    """A clocking-in board: rows of slots, a brass number over each, cards left in some."""
    p.slab(0, 0, p.w, p.h, rgb(0x5A4630))
    for j in range(4):
        for i in range(3):
            x, y = 3 + i * 5, 3 + j * 6
            p.rect(x, y, 4, 5, rgb(0x241C15)); p.rect(x, y, 2, 1, rgb(0xA08A50))
            if p.r.random() < 0.6:
                p.rect(x + 1, y + 1, 2, 3, rgb(0xBDB297))


def s_hangnet(p):
    m = ((p.x + p.y) % 6 == 0) | ((p.x - p.y) % 6 == 0)
    low = p.y < p.h * (0.62 + 0.3 * np.sin(p.x / p.w * np.pi))
    p.put(m & low, rgb(0x8C7E5C)); p.put(np.roll(m, 1, 0) & low & ~m, rgb(0x3A342A)); p.rect(0, 0, p.w, 1, rgb(0x6E5E40))
    for x in (6, 17, 29, 38):
        p.blob(x, p.h * (0.6 + 0.26 * np.sin(x / p.w * np.pi)), 2.6, 2.4, rgb(0x9A6A3C))


def s_frame(p):
    p.slab(0, 0, p.w, p.h, rgb(0x9A7E42)); p.rect(3, 3, p.w - 6, p.h - 6, rgb(0x2E2820))
    p.blob(p.w / 2, 9, 3.4, 4, rgb(0x9A7E66)); p.rect(p.w // 2 - 6, 12, 12, 5, rgb(0x4A2E2A)); p.rect(p.w // 2 - 1, 12, 2, 4, rgb(0xB4AA92))


SIDES.update({"frame": (46, 44, 26, 20), "bill_a": (74, 32, 22, 30), "bill_b": (98, 32, 22, 30), "shop_a": (0, 74, 60, 14), "shop_b": (0, 90, 60, 14), "nameboard": (0, 106, 60, 14),
              "clock": (62, 74, 20, 20), "buoy": (62, 96, 20, 20), "trellis": (84, 64, 22, 40), "timeboard": (108, 64, 19, 28), "hangnet": (84, 106, 42, 22)})


def _own(name):
    return lambda n: _fringe(n, (name, name + "-b", name, name + "-b"))


# appended to the atlas after surfaces.SURFACES, in this order
LAYERS = [("decor-face", lambda n: _layer(n, FACE, "f_")), ("decor-top", lambda n: _layer(n, TOP, "t_")),
          ("bits", lambda n: _layer(n, BITS, "b_")), ("sides", lambda n: _layer(n, SIDES, "s_")), ("fringe-shared", lambda n: _fringe(n, ("churned", "rubble", "stonerubble", "scrub")))]
LAYERS += [("fringe-" + g, _own(g)) for g in ("forest", "farmyard", "wetmud", "stonedust", "clay", "chalk")]
# SCENARIOS-33: a second layer of flat pictures, and the torn edges of the six real places, two places to a layer
LAYERS += [("bits2", lambda n: _layer(n, BITS2, "b2_"))]
LAYERS += [("fringe-" + a + "-" + b, lambda n, a=a, b=b: _fringe(n, (a, a + "-b", b, b + "-b"))) for a, b in (("country", "garden"), ("town", "works"), ("railyard", "quayside"))]
