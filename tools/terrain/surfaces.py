"""APP-171: the terrain's pixel-art surfaces, drawn by code (original art; numpy and Pillow).

Each surface is one square tile that repeats with no seam and covers TILE_INCHES of table. The density is one constant, PX_PER_INCH,
taken from the figures (a 128 px frame over 2.9"). Shapes are counted per tile, so another density draws the same bricks, finer.
Shading is the figures' (tools/sprites/bake.py, finish_flat): three hard tones and a dark line of the same colour, lit from the upper left,
nothing blended. In a side tile, up in the picture is up on the table.
"""
import os
import numpy as np

TILE_INCHES = 2.9
PX_PER_INCH = int(os.environ.get("TC_TERRAIN_PPI", 44))          # 44: 128 px figures; 55: 160 px figures


def tile_px(ppi=None):
    """The tile's side in pixels: 128 at 44 an inch, 160 at 55 (kept a multiple of 32 so courses divide evenly)."""
    return int(round((ppi or PX_PER_INCH) * TILE_INCHES / 32.0)) * 32


# ---------- tones (finish_flat's) ----------
def rgb(h):
    return np.array([(h >> 16) & 255, (h >> 8) & 255, h & 255], np.float32)


def _c(v):
    return np.clip(v, 0, 255)


def light(c): return _c(c * 1.16 + (12, 10, 6))
def dark(c): return _c(c * (0.62, 0.6, 0.65) + (0, 0, 3))        # a little warmer than the figures', so they stand out
def mid(c): return _c(c * (0.83, 0.82, 0.83))
def line(c): return _c(c * 0.26 + (6, 3, 8))


# ---------- seamless building blocks ----------
class Art:
    def __init__(self, n, seed):
        self.n, self.k = n, n / 128.0
        self.r = np.random.default_rng(seed)
        self.a = np.zeros((n, n, 3), np.float32)
        self.y, self.x = np.mgrid[0:n, 0:n]

    def px(self, v):
        """A length given in pixels of the 128 px tile, in this tile's pixels (never under 1)."""
        return max(1, int(round(v * self.k)))

    def noise(self, sx, sy=None):
        """Seamless noise with blobs about sx by sy px (of the 128 px tile), as ranks 0..1, so a threshold is a share of the tile."""
        sy = sx if sy is None else sy
        f = np.fft.fftfreq(self.n)
        g = np.exp(-2 * np.pi ** 2 * ((f[None, :] * sx * self.k / 2) ** 2 + (f[:, None] * sy * self.k / 2) ** 2))
        v = np.fft.ifft2(np.fft.fft2(self.r.standard_normal((self.n, self.n))) * g).real
        rank = np.empty(self.n * self.n)
        rank[np.argsort(v, axis=None)] = np.linspace(0, 1, self.n * self.n)
        return rank.reshape(self.n, self.n)

    def fill(self, c):
        self.a[:] = c

    def put(self, mask, c):
        self.a[mask] = c

    def dots(self, pts, c):
        for y, x in pts:
            self.a[int(y) % self.n, int(x) % self.n] = c

    def spots(self, count, gap):
        """Scattered points no nearer than `gap` px (of 128) to each other, measured across the seam too."""
        free, out = np.ones((self.n, self.n), bool), []
        for y, x in self.r.integers(0, self.n, (count * 40, 2)):
            if free[y, x]:
                out.append(np.array((y, x)))
                if len(out) == count:
                    break
                dy = (self.y[:, 0] - y + self.n // 2) % self.n - self.n // 2
                dx = (self.x[0] - x + self.n // 2) % self.n - self.n // 2
                free &= dy[:, None] ** 2 + dx[None, :] ** 2 > (gap * self.k) ** 2
        return out

    def cells(self, count, gap, squash=1.0):
        """Voronoi stones: (id, how far inside its stone, offset from its middle) for every pixel, across the seam."""
        pts = np.array(self.spots(count, gap), float)
        dy = (self.y[..., None] - pts[:, 0] + self.n / 2) % self.n - self.n / 2
        dx = (self.x[..., None] - pts[:, 1] + self.n / 2) % self.n - self.n / 2
        d = np.hypot(dy * squash, dx)
        o = np.argsort(d, -1)
        i = o[..., 0]
        t = lambda m, j: np.take_along_axis(m, j[..., None], -1)[..., 0]
        return i, (t(d, o[..., 1]) - t(d, i)) / self.k, t(dy, i) / self.k, t(dx, i) / self.k

    def block(self, y0, x0, h, w, c, bevel=1, seam=None, round_=0):
        """A block with a lit upper and left edge, a shaded lower and right one, and its dark joint on the right and below."""
        n = self.n
        ys, xs = np.arange(y0, y0 + h) % n, np.arange(x0, x0 + w) % n
        j = self.px(1)
        for yi, y in enumerate(ys):
            for xi, x in enumerate(xs):
                bot, rgt = h - j - 1 - yi, w - j - 1 - xi
                corner = round_ and min(yi, bot) + min(xi, rgt) < round_
                if bot < 0 or rgt < 0 or corner:
                    self.a[y, x] = seam if seam is not None else line(c)
                elif bot < bevel or rgt < bevel:
                    self.a[y, x] = dark(c)
                elif yi < bevel or xi < bevel:
                    self.a[y, x] = light(c)
                else:
                    self.a[y, x] = c

    def pebble(self, y, x, w, h, c):
        """A small stone lying on the surface: three tones and its shadow."""
        w, h = self.px(w), self.px(h)
        for dy in range(-1, h + 1):
            for dx in range(-1, w + 1):
                u, v = (dx + 0.5) / w * 2 - 1, (dy + 0.5) / h * 2 - 1
                if u * u + v * v <= 1.05:
                    self.a[(y + dy) % self.n, (x + dx) % self.n] = light(c) if u + v < -0.45 else dark(c) if u + v > 0.55 else c
                elif 0 <= dx and dy >= h // 2 and u * u + (v - 0.5) ** 2 <= 1.1:
                    q = self.a[(y + dy) % self.n, (x + dx) % self.n]
                    self.a[(y + dy) % self.n, (x + dx) % self.n] = q * 0.6

    def crack(self, y, x, steps, c, down=0.5, lit=None):
        """A one-pixel crack wandering from (y, x)."""
        for _ in range(self.px(steps)):
            if lit is not None:
                self.a[(y + 1) % self.n, (x + 1) % self.n] = lit
            self.a[y % self.n, x % self.n] = c
            if self.r.random() < down:
                y += 1
                x += int(self.r.integers(-1, 2))
            else:
                x += 1
                y += int(self.r.integers(-1, 2))

    def done(self):
        return self.a.round().astype(np.uint8)


# ---------- the surfaces ----------
def _soil(t, c, wet=0.0):
    """Trodden ground: broad patches of three near tones, clods with a lit edge."""
    big, small = t.noise(26), t.noise(5)
    v = big * 0.6 + small * 0.4
    t.fill(c)
    t.put(v < 0.34, _c(c * 0.9))
    t.put(v < 0.12, mid(c))
    t.put(v > 0.7, _c(c * 1.07 + (3, 2, 1)))
    clod = t.noise(4, 3) > 0.9 + wet
    up = clod & ~np.roll(clod, 1, 0)
    under = np.roll(clod, 1, 0) & ~clod
    t.put(up, light(c) * 0.93)
    t.put(under, dark(c))


def earth(t):
    c = rgb(0x544735)
    _soil(t, c)
    for y, x in t.spots(13, 20):
        t.pebble(y, x, t.r.integers(3, 6), t.r.integers(2, 4), rgb([0x6A655C, 0x655845, 0x5A564F][t.r.integers(3)]))


def mud(t):
    c = rgb(0x43372A)
    _soil(t, c, 0.03)
    n = t.noise(17, 9)
    pool = n > 0.8
    t.put(n > 0.74, dark(c))                                       # the wet lip of each puddle
    w = rgb(0x39403F)
    t.put(pool, w)
    t.put(pool & ~np.roll(pool, 1, 0), line(c) * 1.2)
    t.put(pool & (t.noise(12, 2) > 0.86), light(w) * 1.15)       # the sky in it


def _tuft(t, y, x, c, tall):
    for i, (dx, h) in enumerate(((-2, 0.6), (-1, 0.9), (0, 1.0), (1, 0.75), (2, 0.5))):
        h = max(2, int(round(t.px(tall) * h)))
        for q in range(h):
            lean = int(np.sign(dx) * (q > h * 0.55))
            t.dots([(y - q, x + dx + lean)], light(c) if q >= h - 1 else dark(c) if q == 0 or i == 4 else c)
    t.dots([(y + 1, x + d) for d in range(-2, 4)], dark(rgb(0x544735)))


def scrub(t):
    _soil(t, rgb(0x4B4431))
    g = rgb(0x494C33)
    n = t.noise(20) * 0.65 + t.noise(4) * 0.35
    turf = n > 0.42
    t.put(turf, g)
    t.put(turf & (t.noise(3, 5) > 0.72), mid(g))
    t.put(turf & (t.noise(2, 4) > 0.87), light(g) * 0.95)
    t.put(turf & ~np.roll(turf, -1, 0), dark(g))
    for y, x in sorted((tuple(p) for p in t.spots(26, 13)), key=lambda p: p[0]):
        _tuft(t, y, x, rgb([0x5A5C3A, 0x6E6842, 0x50543A][t.r.integers(3)]), t.r.integers(5, 9))


def _wood(t, y0, x0, h, w, c, nails=True, joint=None):
    """One board running left to right: grain in darker strokes, a lit top edge, nails near its ends."""
    t.block(y0, x0, h, w, c, 1, joint)
    for _ in range(max(2, int(h * w / (70 * t.k * t.k)))):
        gy, gx, ln = y0 + int(t.r.integers(2, max(3, h - 2))), x0 + int(t.r.integers(2, max(3, w - 6))), int(t.r.integers(4, 15) * t.k)
        col = mid(c) if t.r.random() < 0.7 else _c(c * 1.07 + 3)
        t.dots([(gy, x) for x in range(gx, min(gx + ln, x0 + w - 3))], col)
    if h > 9 * t.k and w > 30 * t.k and t.r.random() < 0.5:                 # a knot
        ky, kx = y0 + h // 2, x0 + int(t.r.integers(w // 4, w * 3 // 4))
        t.dots([(ky - 1, kx), (ky + 1, kx), (ky, kx - 1), (ky, kx + 1), (ky, kx + 2), (ky - 1, kx + 1), (ky + 1, kx + 1)], dark(c))
        t.dots([(ky, kx), (ky, kx + 1)], line(c))
    if nails:
        m = t.px(3)
        for x in (x0 + m, x0 + w - m - 2):
            t.dots([(y0 + h // 2, x)], line(c))
            t.dots([(y0 + h // 2 - 1, x)], light(c))


def _cuts(n, k):
    return [round(n * i / k) for i in range(k + 1)]


def duckboards(t):
    """The trench floor: slats across two bearers, mud in the gaps. The slats run left to right in the tile."""
    t.fill(rgb(0x2A2119))
    t.put(t.noise(6) > 0.62, rgb(0x35291E))
    for b in (0.12, 0.38, 0.62, 0.88):
        x = int(b * t.n)
        t.a[:, x:x + t.px(5)] = rgb(0x46341F)
        t.a[:, x] = rgb(0x5A4428)
    ys = _cuts(t.n, 11)
    for col, (x0, x1) in enumerate(((0, t.n // 2), (t.n // 2, t.n))):
        for i in range(11):
            if (col, i) in ((0, 7), (1, 3)):                              # a slat gone
                continue
            c = rgb([0x6B5338, 0x614A31, 0x73593B, 0x5C4830][t.r.integers(4)])
            l, r = t.px(2) + int(t.r.integers(0, t.px(3) + 1)), t.px(2) + int(t.r.integers(0, t.px(3) + 1))
            _wood(t, ys[i] + 1, x0 + l, ys[i + 1] - ys[i] - t.px(2), x1 - x0 - l - r, c)
    m = (t.noise(22) > 0.6) & (t.noise(6, 2) > 0.72)                     # mud trodden along the boards
    t.put(m, _c(t.a[m] * 0.72))


def planks(t):
    """Sawn boards laid side by side: decks, crates, barricades, carts."""
    ys = _cuts(t.n, 10)
    for i in range(10):
        c = rgb([0x7A5C38, 0x6E5232, 0x84643E, 0x745636][(i * 3 + i // 4) % 4])
        cut = int(t.r.integers(0, t.n))
        w = int(t.n * t.r.uniform(0.42, 0.58))
        _wood(t, ys[i], cut, ys[i + 1] - ys[i], w, c)
        _wood(t, ys[i], cut + w, ys[i + 1] - ys[i], t.n - w, _c(c * t.r.uniform(0.92, 1.06)))


def revetment(t):
    """A dug trench's wall: half-inch boards held by posts, earth showing where one has slipped."""
    _soil(t, rgb(0x3E3226))
    ys = _cuts(t.n, 6)
    for i in range(6):
        c = rgb([0x5E4731, 0x54402B, 0x664D35][i % 3])
        gap = t.px(5) if i in (2, 5) else 0
        _wood(t, ys[i] + gap, 0 if i % 2 else t.n // 2, ys[i + 1] - ys[i] - gap, t.n, c, nails=False)
    for b in (0.14, 0.64):
        x, w, c = int(b * t.n), t.px(8), rgb(0x6C5238)
        t.a[:, x:x + w] = c
        t.a[:, x] = light(c)
        t.a[:, x + w - t.px(2):x + w] = dark(c)
        t.a[:, x + w] = line(c)
        t.a[:, x - 1] = line(c)
        for q in range(9):
            y = int(t.r.integers(0, t.n))
            t.dots([(y + d, x + t.px(2) + q % t.px(3)) for d in range(t.px(9))], mid(c))
        for y in ys[:-1]:
            t.dots([(y + t.px(10), x + w // 2)], line(c))


def _bag(t, y0, x0, h, w, c):
    """One filled sandbag seen from its side: rounded ends, a sagging middle, its tied neck."""
    for dy in range(h):
        for dx in range(w):
            u, v = (dx + 0.5) / w * 2 - 1, (dy + 0.5) / h * 2 - 1
            r = abs(u) ** 3.4 + abs(v) ** 2.6
            if r > 1:
                continue
            q = line(c) if r > 0.8 and v > -0.35 else light(c) if v < -0.38 and u < 0.75 and r < 0.86 else dark(c) if v > 0.42 or u > 0.84 else c
            t.a[(y0 + dy) % t.n, (x0 + dx) % t.n] = q
    for _ in range(3):                                                    # weave and creases
        y, x = y0 + int(h * t.r.uniform(0.35, 0.65)), x0 + int(w * t.r.uniform(0.2, 0.7))
        t.dots([(y, x + d) for d in range(t.px(4))], mid(c))
    x = x0 + int(w * 0.9)
    t.dots([(y0 + h // 2 + d, x) for d in (-1, 0, 1)], line(c))


BAGS = (0x93825E, 0x887856, 0x9C8B66, 0x7F7052)


def sandbags(t):
    """A sandbag wall's face: eight courses, each half a bag along from the last."""
    t.fill(line(rgb(BAGS[0])))
    h, w = t.n // 8, t.n // 4
    for i in range(8):
        for j in range(4):
            c = rgb(BAGS[t.r.integers(4)])
            _bag(t, i * h, j * w + (w // 2 if i % 2 else 0), h + 1, w + 1, c)


def sandbags_top(t):
    """The top of a sandbag wall: bags end to end, seen from above."""
    t.fill(line(rgb(BAGS[0])))
    h, w = t.n // 6 + 1, t.n // 4
    for i in range(6):
        for j in range(4):
            c = rgb(BAGS[t.r.integers(4)])
            _bag(t, _cuts(t.n, 6)[i], j * w + (w // 2 if i % 2 else 0), h + 1, w + 1, c)
            y, x = _cuts(t.n, 6)[i] + h // 2, j * w + (w // 2 if i % 2 else 0) + w // 4     # the long seam
            t.dots([(y, x + d) for d in range(0, w // 2, 2)], dark(c))


def brick(t):
    """A brick wall's face: staggered courses, some soot, a few bricks spalled to the core."""
    mortar = rgb(0x3D352F)
    t.fill(mortar)
    h, w = t.n // 16, t.n // 8
    soot = t.noise(30)
    for i in range(16):
        for j in range(8):
            y, x = i * h, j * w + (w // 2 if i % 2 else 0)
            c = rgb([0x7C5142, 0x734A3D, 0x85594A, 0x6B4439, 0x7A5A4C][t.r.integers(5)])
            c = c * (0.78 if soot[y % t.n, x % t.n] > 0.74 else 1.0)
            if t.r.random() < 0.045:
                c = rgb(0x4A3A32)
            t.block(y, x, h, w, c, 1, mortar)
            if t.r.random() < 0.25:
                t.dots([(y + h // 2, x + int(t.r.integers(2, w - 3)) + d) for d in (0, 1)], mid(c))
    for y, x in t.spots(3, 40):
        t.crack(y, x, 20, line(rgb(0x7C5142)), 0.65)


def ashlar(t):
    """Dressed stone: broad squared blocks in five courses, chipped corners."""
    seam = rgb(0x37322C)
    ys = _cuts(t.n, 5)
    for i in range(5):
        xs = [0] + sorted(int(t.n * v) for v in ((0.3, 0.62), (0.42, 0.7), (0.26, 0.66), (0.36, 0.74), (0.3, 0.58))[i]) + [t.n]
        off = int(t.r.integers(0, t.n))
        for a, b in zip(xs, xs[1:]):
            c = rgb([0x7F776B, 0x776F63, 0x878074, 0x6F685D][t.r.integers(4)])
            t.block(ys[i], a + off, ys[i + 1] - ys[i], b - a, c, t.px(1), seam, 2)
            for _ in range(4):                                             # chisel marks
                y, x = ys[i] + int(t.r.integers(4, ys[i + 1] - ys[i] - 5)), a + off + int(t.r.integers(4, b - a - 8))
                t.dots([(y, x + d) for d in range(int(t.r.integers(2, 6)))], mid(c) if t.r.random() < 0.6 else light(c))
    for y, x in t.spots(3, 45):
        t.crack(y, x, 16, seam, 0.6, light(rgb(0x776F63)))


def _stones(t, count, gap, tones, seam, squash=1.0, joint=1.5, bev=0.3):
    i, inside, dy, dx = t.cells(count, gap, squash)
    pick = t.r.integers(0, len(tones), count)
    wob = (t.noise(5) - 0.5) * 5
    v = (dy * squash + dx * 0.8) + wob
    size = gap * 0.75
    for s in range(int(i.max()) + 1):
        m = i == s
        c = rgb(tones[pick[s]])
        t.put(m, c)
        t.put(m & (v < -size * bev), light(c))
        t.put(m & (v > size * bev), mid(c))
        t.put(m & (v > size * (bev + 0.4)), dark(c))
    t.put(inside < joint, seam)


def rock(t):
    """Rough stone from above: the rock shelf and boulders."""
    _stones(t, 17, 23, (0x68635A, 0x605B53, 0x706B62, 0x5B574F), rgb(0x2E2A27), 1.0, 1.4, 0.35)
    n = t.noise(9)
    t.put((n > 0.93), rgb(0x4F5238))                                    # moss
    for y, x in t.spots(6, 30):
        t.crack(y, x, 11, rgb(0x38342F), 0.5, light(rgb(0x68635A)))


def rock_side(t):
    """A cliff's face: rough stone in broken beds."""
    _stones(t, 30, 16, (0x5F5A52, 0x575249, 0x676259, 0x4F4A43), rgb(0x292522), 1.9, 1.3, 0.3)
    for y, x in t.spots(5, 30):
        t.crack(y, x, 14, rgb(0x322E2A), 0.9)


def earth_side(t):
    """Ground cut open: the slab at the table's edge and the banks' plain sides. Beds of soil, stones, roots."""
    c = rgb(0x443626)
    t.fill(c)
    wave = (np.sin(t.x / t.n * 2 * np.pi) * 2.2 + np.sin(t.x / t.n * 6 * np.pi + 1) * 1.2) * t.k
    yy = ((t.y + wave) % t.n) / t.n
    for a, b, h in ((0.0, 0.17, 0x47392A), (0.17, 0.4, 0x3E3224), (0.4, 0.52, 0x4A3C2B), (0.52, 0.8, 0x413426), (0.8, 1.0, 0x3A2E22)):
        t.put((yy >= a) & (yy < b), rgb(h))
        edge = (yy >= b - 1.3 / t.n) & (yy < b)
        t.put(edge, dark(rgb(0x443626)))
    s = t.noise(4, 2)
    t.a[s > 0.9] = t.a[s > 0.9] * 1.18
    t.a[s < 0.12] = t.a[s < 0.12] * 0.78
    for y, x in t.spots(15, 18):
        t.pebble(y, x, t.r.integers(4, 9), t.r.integers(3, 6), rgb([0x6A655C, 0x5E564A, 0x5A564F][t.r.integers(3)]))
    for y, x in t.spots(4, 34):
        t.crack(y, x, 17, rgb(0x6B5539), 0.75)


def rubble(t):
    """Broken masonry: brick ends and stone lumps over dust; also the core seen on a broken wall's top."""
    t.fill(rgb(0x4A4138))
    t.put(t.noise(5) > 0.6, rgb(0x564B40))
    for y, x in sorted((tuple(p) for p in t.spots(150, 6.2)), key=lambda p: p[0]):
        k = t.r.random()
        if k < 0.42:
            c = rgb([0x7C5142, 0x6B4439, 0x855E4E][t.r.integers(3)])
            h, w = (t.px(6), t.px(10)) if t.r.random() < 0.6 else (t.px(9), t.px(6))
            t.block(y, x, h, w, c, 1)
        else:
            t.pebble(y, x, t.r.integers(6, 14), t.r.integers(5, 10), rgb([0x7A7268, 0x6A655C, 0x857C70, 0x5E564C][t.r.integers(4)]))


def metal(t):
    """Wrecks and the guns: olive steel plates, rivets, rust running from the seams."""
    c, rust = rgb(0x4E4F42), rgb(0x5C402C)
    h = t.n // 2
    for i in range(2):
        off = (t.n // 3) * i
        for a, b in ((0, 0.55), (0.55, 1)):
            t.block(i * h, int(a * t.n) + off, h, int(b * t.n) - int(a * t.n), c, 1)
    n = t.noise(11, 16)
    speck = t.noise(3, 4)
    t.put((n > 0.62) & (speck > 0.6), mid(rust))
    t.put((n > 0.78) & (speck > 0.3), rust)
    t.put((n > 0.9) & (speck > 0.62), rgb(0x744C30))
    t.put((t.noise(2, 14) > 0.93), dark(c))
    for i in range(2):
        off = (t.n // 3) * i
        for a, b in ((0, 0.55), (0.55, 1)):
            x0, x1 = int(a * t.n) + off, int(b * t.n) + off
            for x in range(x0 + t.px(5), x1 - t.px(4), t.px(11)):
                for y in (i * h + t.px(4), i * h + h - t.px(7)):
                    t.dots([(y, x), (y, x + 1)], light(c) * 1.12)
                    t.dots([(y + 1, x), (y + 1, x + 1)], line(c))
    t.a = np.roll(t.a, (t.n // 4, t.n // 8), (0, 1))                                      # no plate joint on the tile's own edge, where --check looks for seams


def wire(t):
    """Barbed wire over earth: three loose coils and their stakes."""
    earth(t)
    w, sh = rgb(0x8A8780), rgb(0x2B241B)
    for row, ph in ((0.2, 0.0), (0.53, 2.0), (0.86, 4.1)):
        for s in np.linspace(0, 1, t.n * 9, endpoint=False):                # a coil seen from above, seven turns
            a = s * 2 * np.pi * 7 + ph
            x, y = s * t.n + np.cos(a) * 11 * t.k, row * t.n + np.sin(a) * 9 * t.k
            t.dots([(y + 2, x + 1)], sh)
        for s in np.linspace(0, 1, t.n * 9, endpoint=False):
            a = s * 2 * np.pi * 7 + ph
            x, y = s * t.n + np.cos(a) * 11 * t.k, row * t.n + np.sin(a) * 9 * t.k
            t.dots([(y, x)], light(w) if np.sin(a) < -0.5 else w if np.sin(a) < 0.55 else dark(w))
        for b in range(21):                                                 # barbs
            a = b / 21 * 2 * np.pi * 7 + ph
            x, y = b / 21 * t.n + np.cos(a) * 11 * t.k, row * t.n + np.sin(a) * 9 * t.k
            t.dots([(y - 1, x - 1), (y + 1, x + 1), (y - 1, x + 1)], light(w))
        for x in (0.25, 0.75):
            t.block(int(row * t.n) - t.px(5), int((x + row) * t.n), t.px(11), t.px(5), rgb(0x5E4428), 1)


def _water(t, c, sx, sy, glint):
    v = t.noise(sx, sy)
    t.fill(c)
    t.put(v < 0.33, mid(c))
    t.put(v < 0.12, dark(c))
    n = t.noise(sx * 0.7, 1.6)
    t.put(n > 0.86, _c(c * 1.2 + 8))
    t.put(n > 0.955, glint)


def swamp(t):
    c = rgb(0x2B3C35)
    _water(t, c, 20, 9, rgb(0x5F7466))
    scum = t.noise(12, 7) > 0.8
    g = rgb(0x4B5632)
    t.put(scum, g)
    t.put(scum & ~np.roll(scum, -1, 0), dark(g))
    t.put(scum & (t.noise(2) > 0.8), light(g))
    for y, x in sorted((tuple(p) for p in t.spots(7, 32)), key=lambda p: p[0]):
        _tuft(t, y, x, rgb(0x68683C), 11)


def water(t):
    _water(t, rgb(0x314750), 26, 5, rgb(0x8CA3A3))


def lava(t):
    i, inside, dy, dx = t.cells(20, 21)
    f = inside + (t.noise(5) - 0.5) * 3
    crust = rgb(0x3A221C)
    t.fill(crust)
    t.put(t.noise(5) > 0.62, rgb(0x4A2C22))
    t.put(t.noise(4) > 0.93, rgb(0x5E382A))
    for lim, c in ((7.5, 0x7A2410), (5.4, 0xC83C0C), (3.6, 0xFF6A14), (1.7, 0xFFC04A)):
        t.put(f < lim, rgb(c))


def statue(t):
    """Weathered carved stone: pale, streaked by rain, a few cracks."""
    c = rgb(0x9C968A)
    t.fill(c)
    v = t.noise(6, 26) * 0.7 + t.noise(4) * 0.3
    t.put(v < 0.3, _c(c * 0.92))
    t.put(v < 0.14, mid(c))
    t.put(v > 0.76, _c(c * 1.07 + 3))
    t.put((t.noise(8) > 0.93) & (t.noise(2) > 0.4), rgb(0x7E7F68))                             # lichen
    for y, x in t.spots(5, 34):
        t.crack(y, x, 15, dark(dark(c)), 0.8, light(c))


def hedge(t):
    """Leaves: a hedge's face and top."""
    c = rgb(0x3A4A2A)
    t.fill(line(c) * 1.25)
    shade = t.noise(16)
    for k in range(3):                                                    # three layers of leaves, the last ones lit
        for y, x in t.spots(620, 2.6):
            q = rgb([0x34422A, 0x3E4E2E, 0x4C5C38][k]) * (0.9 if shade[y, x] < 0.4 else 1.0)
            s = 1 if t.r.random() < 0.5 else -1
            for d in range(t.px(4)):                                      # a leaf: a short slanted stroke, its upper side lit
                t.dots([(y + s * d // 2 + 1, x + d)], dark(q))
                t.dots([(y + s * d // 2, x + d)], light(q) if k == 2 and d < 2 else q)


def cobbles(t):
    """A street of small set stones in bowed rows, dirt in the joints."""
    seam = rgb(0x322C26)
    t.fill(seam)
    ys = _cuts(t.n, 11)
    worn = t.noise(28)
    for i in range(11):
        h = ys[i + 1] - ys[i]
        k = 11 + i % 2
        xs = _cuts(t.n, k)
        off = int(t.r.integers(0, t.n))
        for a, b in zip(xs, xs[1:]):
            c = rgb([0x6B655B, 0x615B52, 0x756E63, 0x5A554E, 0x66594B][t.r.integers(5)])
            if worn[(ys[i] + h // 2) % t.n, (a + off) % t.n] > 0.78:
                c = _c(c * 0.86)
            t.block(ys[i], a + off, h, b - a, c, 1, seam, max(2, t.px(3)))
    dirt = (t.noise(15) > 0.8) & (t.noise(3) > 0.45)
    t.put(dirt, rgb(0x4A3F31))


def road(t):
    """A dirt road, left to right: two wheel ruts either side of the middle, pressed smooth and wet, a crown between them."""
    c = rgb(0x5A4C39)
    _soil(t, c)
    wob = ((t.noise(24, 90) - 0.5) * 0.16)
    d = (t.y + 0.5) / (t.n / TILE_INCHES) - TILE_INCHES / 2 + wob
    for at in (-0.62, 0.62):
        rut = np.abs(d - at)
        t.put(rut < 0.24, dark(c) * 1.12)
        t.put((rut < 0.24) & (t.noise(16, 2) > 0.72), mid(c))
        t.put((np.abs(d - at + 0.2) < 0.035), line(c) * 1.5)                 # its upper edge in shadow
        t.put((np.abs(d - at - 0.24) < 0.035), light(c) * 0.95)              # its lower edge lit
        t.put((rut < 0.16) & (t.noise(20, 5) > 0.86), rgb(0x414745))           # water standing in it
    for y, x in t.spots(16, 17):
        t.pebble(y, x, t.r.integers(3, 6), t.r.integers(2, 4), rgb([0x736C60, 0x655845, 0x5F5A52][t.r.integers(3)]))


def rails(t):
    """A railway track, left to right: ballast, sleepers across, two rails."""
    t.fill(rgb(0x3A3631))
    for y, x in sorted((tuple(p) for p in t.spots(420, 3.6)), key=lambda p: p[0]):
        t.pebble(y, x, t.r.integers(3, 6), t.r.integers(3, 5), rgb([0x66615A, 0x5A554E, 0x706A60, 0x4F4A45][t.r.integers(4)]))
    ppi = (t.n / TILE_INCHES)
    row = lambda v: int(round((TILE_INCHES / 2 + v) * ppi))
    y0, y1 = row(-0.92), row(0.92)
    xs = _cuts(t.n, 5)
    for i in range(5):                                                      # sleepers, their grain running along them
        c = rgb([0x4E3C2A, 0x57432F, 0x463626][i % 3])
        w = t.px(13)
        x0 = xs[i] + t.px(6) + int(t.r.integers(0, t.px(2) + 1))
        a, b = y0 + int(t.r.integers(0, t.px(3) + 1)), y1 - int(t.r.integers(0, t.px(3) + 1))
        t.block(a, x0, b - a, w, c, 1)
        for _ in range(7):
            gx, gy, ln = x0 + int(t.r.integers(2, w - 3)), int(t.r.integers(a + 2, b - 12)), int(t.r.integers(5, 16) * t.k)
            t.dots([(q, gx) for q in range(gy, min(gy + ln, b - 2))], mid(c))
    steel = rgb(0x7C7A76)
    for v in (-0.56, 0.56):
        y, h = row(v) - t.px(3), t.px(6)
        t.a[y - 1] = line(steel)
        t.a[y:y + h] = rgb(0x5C4838)                                          # its rusty foot
        t.a[y + t.px(1):y + h - t.px(2)] = steel
        t.a[y + t.px(1)] = light(steel) * 1.1
        t.a[y + h] = line(steel)
        t.a[y + h + 1] = t.a[y + h + 1] * 0.6
        rust = t.noise(9, 3)[y + t.px(2)] > 0.72
        t.a[y + t.px(2), rust] = rgb(0x6A4630)
        for x in xs[:-1]:                                                    # the chairs that hold it
            t.dots([(y - 2, x + t.px(12)), (y - 2, x + t.px(13)), (y + h + 1, x + t.px(12)), (y + h + 1, x + t.px(13))], light(rgb(0x4A4A3A)))


def flagstones(t):
    """Large paving slabs, worn and cracked, moss and dirt in the joints."""
    seam = rgb(0x39332B)
    ys = _cuts(t.n, 4)
    for i in range(4):
        xs = [0] + sorted(int(t.n * v) for v in ((0.32, 0.6), (0.24, 0.58), (0.4, 0.7), (0.3, 0.66))[i]) + [t.n]
        off = int(t.r.integers(0, t.n))
        for a, b in zip(xs, xs[1:]):
            c = rgb([0x736C61, 0x6A6359, 0x7B7469, 0x645E55][t.r.integers(4)])
            t.block(ys[i], a + off, ys[i + 1] - ys[i], b - a, c, 1, seam, 2)
            for _ in range(5):                                                 # wear
                y, x = ys[i] + int(t.r.integers(4, ys[i + 1] - ys[i] - 5)), a + off + int(t.r.integers(4, b - a - 9))
                t.dots([(y, x + d) for d in range(int(t.r.integers(2, 7)))], mid(c) if t.r.random() < 0.75 else light(c))
    moss = (np.abs(t.a - seam).sum(-1) < 3) & (t.noise(12) > 0.6)
    t.put(moss, rgb(0x454A30))
    t.put((t.noise(17) > 0.87) & (t.noise(3) > 0.35), rgb(0x50483B))
    for y, x in t.spots(4, 40):
        t.crack(y, x, 20, seam, 0.55, light(rgb(0x6A6359)))


def floorboards(t):
    """A house's floor: long narrow boards, dull with dust and trodden plaster."""
    ys = _cuts(t.n, 9)
    for i in range(9):
        c = rgb([0x5E4830, 0x553F29, 0x674F35, 0x594430][(i * 3 + i // 4) % 4])
        cut = int(t.r.integers(0, t.n))
        w = int(t.n * t.r.uniform(0.38, 0.62))
        _wood(t, ys[i], cut, ys[i + 1] - ys[i], w, c)
        _wood(t, ys[i], cut + w, ys[i + 1] - ys[i], t.n - w, _c(c * t.r.uniform(0.9, 1.05)))
    dust = (t.noise(24) > 0.68) & (t.noise(3, 2) > 0.55)
    t.put(dust, _c(t.a[dust] * 0.75 + (26, 24, 21)))


def concrete(t):
    """Poured concrete: grey bays with the marks of the boards it was cast in, rain streaks, chips down to the gravel."""
    c = rgb(0x77746B)
    t.fill(c)
    v = t.noise(30) * 0.6 + t.noise(6) * 0.4
    t.put(v < 0.3, _c(c * 0.93))
    t.put(v > 0.74, _c(c * 1.05 + (2, 2, 2)))
    ys = _cuts(t.n, 4)
    for y in ys[:-1]:                                                          # the joints of the shuttering
        t.dots([(y, x) for x in range(t.n)], dark(c))
        t.dots([(y + 1, x) for x in range(t.n)], light(c) * 0.97)
    for i, y in enumerate(ys[:-1]):                                            # the ends of its boards
        x = int(t.n * (0.2, 0.7, 0.45, 0.9)[i])
        t.dots([(y + d, x) for d in range(ys[i + 1] - y)], mid(c))
    t.put((t.noise(3, 26) > 0.93), _c(c * (0.84, 0.83, 0.8)))                  # rain
    chip = t.noise(6) > 0.965
    t.put(chip, rgb(0x5A564E))
    t.put(np.roll(chip, 1, 0) & ~chip, light(c))
    for y, x in t.spots(3, 45):
        t.crack(y, x, 24, line(c) * 1.5, 0.6)


def churned(t):
    """Ground torn up by shells and dried: heaps of loose earth with a lit crest and a dark hollow behind each, clods, stones and splinters. No water in it, unlike mud."""
    c = rgb(0x5F503D)
    _soil(t, c, -0.04)
    n = t.noise(9, 7) * 0.75 + t.noise(4) * 0.25
    heap = n > 0.55
    d = t.px(2)
    t.a[heap] = _c(t.a[heap] * 1.12 + (3, 2, 1))
    t.put(heap & ~np.roll(heap, d, 0), light(c) * 1.02)                       # the crest, lit from above
    under = np.roll(heap, d, 0) & ~heap
    t.put(under, _c(c * 0.5))                                                 # the hollow under each heap
    t.put(np.roll(heap, d * 2, 0) & ~heap & ~under, _c(c * 0.7))
    for y, x in t.spots(26, 13):                                              # clods
        t.pebble(y, x, t.r.integers(4, 8), t.r.integers(3, 6), rgb([0x6B5B45, 0x5C4D3A, 0x74634B][t.r.integers(3)]))
    for y, x in t.spots(6, 30):
        t.pebble(y, x, t.r.integers(3, 6), t.r.integers(3, 5), rgb([0x77716A, 0x6A655C][t.r.integers(2)]))
    for y, x in t.spots(5, 34):                                               # splinters of wood
        t.dots([(y + k // 3, x + k) for k in range(int(t.r.integers(4, 9)))], rgb(0x8A7450))


# id, painter, where it is used. The order is the texture array's layer order: add new surfaces at the end.
SURFACES = [
    ("earth", earth, "open ground, banks and hills from above"),
    ("mud", mud, "Difficult ground"),
    ("scrub", scrub, "grass and scrub"),
    ("duckboards", duckboards, "trench floors"),
    ("revetment", revetment, "SIDE: dug trench walls, rim and parapet"),
    ("sandbags", sandbags, "SIDE: sandbag walls"),
    ("sandbags-top", sandbags_top, "TOP of sandbag walls"),
    ("brick", brick, "SIDE: masonry and ruined buildings"),
    ("ashlar", ashlar, "dressed stone: walls, plinths, pillars"),
    ("rock", rock, "rock shelf and boulders from above"),
    ("rock-side", rock_side, "SIDE: cliffs and boulders"),
    ("earth-side", earth_side, "SIDE: the table's edge, plain banks"),
    ("planks", planks, "decks, crates, barricades, carts"),
    ("rubble", rubble, "debris, and TOP of broken walls"),
    ("metal", metal, "wrecks and guns"),
    ("wire", wire, "barbed wire over earth"),
    ("swamp", swamp, "swamps and flooded holes"),
    ("water", water, "streams and rivers"),
    ("lava", lava, "lava"),
    ("statue", statue, "statues"),
    ("hedge", hedge, "hedges"),
    ("cobbles", cobbles, "streets and squares"),
    ("road", road, "dirt roads, ruts left to right about the middle"),
    ("rails", rails, "railway tracks, left to right about the middle"),
    ("flagstones", flagstones, "paved yards, quays and floors"),
    ("floorboards", floorboards, "wooden floors"),
    ("concrete", concrete, "pillboxes and casemates, floors and SIDE"),
    ("churned", churned, "shell-torn dry ground: craters, spoil"),
]


def draw(name, ppi=None):
    for i, (n, fn, _) in enumerate(SURFACES):
        if n == name:
            t = Art(tile_px(ppi), 171000 + i)
            fn(t)
            return t.done()
    raise KeyError(name)
