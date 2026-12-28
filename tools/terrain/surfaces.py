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


# ---------- SCENARIOS-29: the ground of a place, its walls and its trench facings ----------
def _twig(t, y, x, n, c, down=False):
    """A stick n px long on the ground, with its shadow under it."""
    slope = t.r.uniform(-0.7, 0.7)
    for q in range(t.px(n)):
        a, b = (y + q, x + int(q * slope)) if down else (y + int(q * slope), x + q)
        t.dots([(a + 1, b + 1)], dark(c) * 0.6)
        t.dots([(a, b)], light(c) if q % 5 else c)


def forest(t):
    """A wood's floor: brown leaves on dark soil, roots, twigs and moss."""
    _soil(t, rgb(0x463827), 0.05)
    m = (t.noise(18) > 0.72) & (t.noise(4) > 0.4)
    t.put(m, rgb(0x4B4F2E))
    t.put(m & (t.noise(3) > 0.75), rgb(0x5C613A))
    for y, x in t.spots(7, 34):                                               # roots
        _twig(t, y, x, int(t.r.integers(18, 34)), rgb(0x5A4630), t.r.random() < 0.5)
    for y, x in t.spots(230, 5):                                              # leaves
        c = rgb([0x7A5230, 0x8A6236, 0x6A4428, 0x94703E, 0x5E4A2C][t.r.integers(5)])
        t.dots([(y, x), (y, x + 1), (y - 1, x + 1)], c)
        t.dots([(y - 1, x)], light(c))
        t.dots([(y + 1, x + 1), (y + 1, x)], dark(rgb(0x463827)))


def forest_b(t):
    """The same wood where nothing grows: black burnt soil, ash and charred sticks."""
    c = rgb(0x352D25)
    _soil(t, c)
    t.put((t.noise(12) > 0.72) & (t.noise(3) > 0.45), rgb(0x57524A))
    for y, x in t.spots(16, 22):
        _twig(t, y, x, int(t.r.integers(6, 16)), rgb(0x1F1A17), t.r.random() < 0.5)
    for y, x in t.spots(40, 11):
        c2 = rgb([0x6A4428, 0x7A5230][t.r.integers(2)])
        t.dots([(y, x), (y, x + 1)], c2)


def farmyard(t):
    """A trampled yard: olive-brown earth pressed flat, straw and hoof marks."""
    c = rgb(0x5D4E34)
    _soil(t, c, 0.04)
    for y, x in t.spots(20, 18):                                              # a hoof or boot mark
        w, h = t.px(5), t.px(3)
        for dy in range(h):
            t.dots([(y + dy, x + d) for d in range(w)], mid(c) if dy else dark(c))
        t.dots([(y + h, x + d) for d in range(w)], light(c))
    for y, x in t.spots(90, 8):                                               # straw
        _s = rgb([0xA48C50, 0x8E7844, 0xB69E60][t.r.integers(3)])
        k = t.r.uniform(-1, 1)
        t.dots([(y + int(q * k), x + q) for q in range(int(t.r.integers(3, 7)))], _s)


def farmyard_b(t):
    """Rough grass, trodden and yellowing."""
    _soil(t, rgb(0x514630))
    g = rgb(0x55522F)
    n = t.noise(22) * 0.55 + t.noise(5) * 0.45
    on = n > 0.36
    t.put(on, g)
    t.put(on & (t.noise(2, 4) > 0.72), _c(g * 0.88))
    t.put(on & (t.noise(1.5, 3) > 0.86), _c(g * 1.12))
    for y, x in t.spots(150, 5):                                               # single blades, most of them pale and dry
        c = rgb([0x6A6438, 0x7C7046, 0x4C4C2C, 0x86784E][t.r.integers(4)])
        t.dots([(y - q, x + (q > 2) * (1 if x % 2 else -1)) for q in range(int(t.r.integers(2, 6)))], c)


def wetmud(t):
    """Ground two winters under shell fire: grey-brown slick mud, smeared, with a dull shine. No open water: that is mud's."""
    c = rgb(0x574E43)
    _soil(t, c, 0.05)
    n = t.noise(22, 7) * 0.7 + t.noise(7, 3) * 0.3                            # smears lying one way
    for k in (0.3, 0.55, 0.78):
        up = (n > k) & ~(np.roll(n, t.px(1), 0) > k)
        t.put(up, light(c) * 0.97)
        t.put(np.roll(up, t.px(1), 0), _c(c * 0.7))
    t.put(t.noise(9, 3) > 0.93, rgb(0x767066))                                # the shine
    for y, x in t.spots(9, 28):
        t.pebble(y, x, t.r.integers(3, 6), t.r.integers(2, 4), rgb(0x4A433B))


def wetmud_b(t):
    """The same mud, darker and churned by boots."""
    c = rgb(0x443C33)
    _soil(t, c, 0.02)
    for y, x in t.spots(34, 13):
        w, h = int(t.r.integers(4, 7)), int(t.r.integers(6, 10))
        m = ((t.y - y + t.n // 2) % t.n - t.n // 2) / t.px(h) * 2, ((t.x - x + t.n // 2) % t.n - t.n // 2) / t.px(w) * 2
        d = m[0] ** 2 + m[1] ** 2
        t.put((d < 1.5) & (m[0] > 0.2), light(c))
        t.put(d < 1, dark(c))
        t.put((d < 0.6) & (m[0] > -0.2), mid(c))


def stonedust(t):
    """A shelled fort's yard: pale dust and stone chips."""
    c = rgb(0x8E8672)
    _soil(t, c, 0.04)
    for y, x in t.spots(46, 11):
        t.pebble(y, x, t.r.integers(3, 8), t.r.integers(2, 6), rgb([0xA39B86, 0x7E776A, 0xB0A892, 0x8A8274][t.r.integers(4)]))
    for y, x in t.spots(120, 5):
        t.dots([(y, x)], light(c))
        t.dots([(y + 1, x)], dark(c))


def stonedust_b(t):
    """Ash over the same yard: grey, with cinders."""
    c = rgb(0x5F5B54)
    _soil(t, c, 0.04)
    t.put((t.noise(14) > 0.7) & (t.noise(3) > 0.3), rgb(0x77736A))
    for y, x in t.spots(70, 8):
        t.dots([(y, x), (y, x + 1)], rgb(0x2C2927))
    for y, x in t.spots(18, 20):
        t.pebble(y, x, t.r.integers(3, 7), t.r.integers(2, 5), rgb([0x8E8672, 0x4A4642][t.r.integers(2)]))


def clay(t):
    """Red-ochre clay dried after a flood: plates parted by cracks, their edges curling up."""
    c = rgb(0x7C5B3E)
    i, inside, dy, dx = t.cells(46, 12)
    tone = t.r.uniform(0.9, 1.08, 200)[i]
    t.a[:] = _c(c * tone[..., None])
    t.put((t.noise(5) > 0.8), _c(c * 0.9))
    edge = inside < 2.6
    t.put(edge & (dy + dx < 0), light(c))
    t.put(edge & (dy + dx >= 0), mid(c))
    t.put(inside < 1.1, rgb(0x3A2A1E))


def clay_b(t):
    """The same clay pressed smooth and oily by tracks: grey-brown, with their bars across it."""
    c = rgb(0x5F4A37)
    _soil(t, c, 0.06)
    n = t.noise(20) > 0.4
    for q in range(0, t.n, t.n // 16):
        bar = (((t.y + (t.x // t.px(5)) % 2) % t.n) // t.px(2) == q // t.px(2)) & n & (t.noise(6) > 0.3)
        t.put(bar, dark(c))
        t.put(np.roll(bar, t.px(2), 0), light(c))
    t.put(t.noise(9) > 0.965, rgb(0x3E342B))                                  # oil


def chalk(t):
    """Chalk thrown up from under the fields: white lumps over grey-white dust."""
    c = rgb(0xA8A292)
    _soil(t, c, 0.0)
    for y, x in t.spots(60, 9):
        t.pebble(y, x, t.r.integers(4, 10), t.r.integers(3, 7), rgb([0xC4BFB0, 0xB5AF9E, 0xD0CBBD, 0x9A9484][t.r.integers(4)]))
    t.put((t.noise(10, 6) > 0.86), rgb(0x7C705C))


def chalk_b(t):
    """Scorched earth, black-brown, chalk dust in its hollows."""
    c = rgb(0x4A3E32)
    _soil(t, c, 0.0)
    m = (t.noise(8, 5) > 0.76)
    t.put(m, rgb(0x857D6D))
    t.put(m & ~np.roll(m, 1, 0), dark(c))
    for y, x in t.spots(20, 18):
        t.pebble(y, x, t.r.integers(3, 6), t.r.integers(2, 5), rgb([0xB5AF9E, 0x3A322A][t.r.integers(2)]))


def fieldstone(t):
    """SIDE: a country wall of stones as they came from the field, in crumbling mortar."""
    mortar = rgb(0x4A4338)
    t.fill(mortar)
    i, inside, dy, dx = t.cells(62, 11, 1.7)
    cols = np.array([rgb(c) for c in (0x7D7462, 0x6B6456, 0x8C8370, 0x746650, 0x5F5B52)])[t.r.integers(0, 5, 200)][i]
    m = inside > 1.6
    t.a[m] = cols[m]
    e = m & (inside < 3.4)
    up = e & (dy * 1.4 + dx < 0)
    t.a[up] = light(cols[up])
    t.a[e & ~up] = dark(cols[e & ~up])
    t.put(m & (t.noise(4) > 0.9), rgb(0x565F3E))                               # moss


def plaster(t):
    """SIDE: a farmhouse wall: dirty lime plaster fallen off its bricks in patches."""
    brick(t)
    n = t.noise(26) * 0.8 + t.noise(5) * 0.2
    on = n > 0.36
    c = rgb(0xA3967C)
    t.put(on, c)
    t.put(on & (t.noise(30, 50) > 0.6), _c(c * 0.93))
    t.put(on & (t.noise(3, 30) > 0.9), _c(c * (0.82, 0.8, 0.76)))
    t.put(on & ~np.roll(on, -t.px(1), 0), dark(c))                              # the broken edge and its shadow
    t.put(~on & np.roll(on, t.px(2), 0), _c(rgb(0x7C5142) * 0.5))
    for y, x in t.spots(4, 40):
        t.crack(y, x, 26, dark(c) * 0.8, 0.6)


def limestone(t):
    """SIDE: a church's or a fort's wall: large pale dressed blocks, weathered and pocked by splinters."""
    mortar = rgb(0x5A5447)
    t.fill(mortar)
    ys = _cuts(t.n, 6)
    for i in range(6):
        w = t.n // 3
        off = (i % 2) * w // 2 + int(t.r.integers(0, 5))
        for j in range(3):
            c = rgb([0x9C927C, 0x8D8470, 0xA89E88, 0x938870][t.r.integers(4)])
            t.block(ys[i], j * w + off, ys[i + 1] - ys[i], w, c, 1, mortar)
    t.put(t.noise(4, 26) > 0.93, rgb(0x6E6656))                                # rain streaks
    for y, x in t.spots(14, 20):                                               # pocks
        t.dots([(y, x), (y, x + 1), (y + 1, x)], rgb(0x4E483D))
        t.dots([(y + 1, x + 1), (y + 2, x)], rgb(0xBDB39C))


def stonerubble(t):
    """Fallen building stone, no brick in it: rubble's heap in pale stone and mortar."""
    _soil(t, rgb(0x5C5446))
    for y, x in t.spots(70, 8):
        c = rgb([0x8C8370, 0x9C927C, 0x746B5B, 0x857B67][t.r.integers(4)])
        w, h = int(t.r.integers(5, 12)), int(t.r.integers(4, 9))
        if t.r.random() < 0.45:
            t.block(y, x, t.px(h), t.px(w), c, 1)
        else:
            t.pebble(y, x, w, h, c)


def bark(t):
    """SIDE: a tree's bark, furrowed up and down, split to pale wood here and there."""
    c = rgb(0x4A3D30)
    t.fill(c)
    v = t.noise(2.4, 22) * 0.7 + t.noise(1.2, 9) * 0.3
    t.put(v < 0.36, _c(c * 0.6))
    t.put((v > 0.6), light(c))
    t.put((v > 0.6) & ~(np.roll(v, 1, 1) > 0.6), _c(c * 1.45))
    t.put((t.noise(5, 26) > 0.9), rgb(0x8A7450))
    t.put((t.noise(14) > 0.82) & (v > 0.4), rgb(0x3A3834))                      # scorched


def shingles(t):
    """A roof's shingles from above, rows overlapping, some slipped or gone."""
    t.fill(rgb(0x2C241D))
    ys = _cuts(t.n, 9)
    w = t.n // 10
    for i in range(9):
        for j in range(10):
            if t.r.random() < 0.07:
                continue
            c = rgb([0x5E5044, 0x6B5C4C, 0x54483E, 0x66543F, 0x4C4540][t.r.integers(5)])
            t.block(ys[i] + int(t.r.integers(0, 3)), j * w + (w // 2 if i % 2 else 0), ys[i + 1] - ys[i], w, c, 1)


def rooftiles(t):
    """Red clay roof tiles, sooty."""
    t.fill(rgb(0x2E1C16))
    ys = _cuts(t.n, 9)
    w = t.n // 8
    for i in range(9):
        for j in range(8):
            if t.r.random() < 0.06:
                continue
            c = rgb([0x7E4430, 0x8C4E36, 0x6E3A2A, 0x774A38][t.r.integers(4)])
            t.block(ys[i] + int(t.r.integers(0, 3)), j * w, ys[i + 1] - ys[i], w, c, 1)
            t.a[(ys[i] + 2) % t.n:(ys[i] + 8), (j * w + w // 3) % t.n] = light(c)


def corrugated(t):
    """SIDE: a trench wall of corrugated iron sheets, rust running down them, held by posts."""
    c = rgb(0x6A655C)
    h = t.n // 16
    for i in range(16):                                                       # waves run left to right, as the sheets lie
        y = i * h
        for q in range(h):
            t.a[y + q] = [light(c), c, c, mid(c), dark(c), dark(c) * 0.7, mid(c), c][q * 8 // h]
    rust = t.noise(12, 22) * 0.6 + t.noise(3, 10) * 0.4
    r = rust > 0.52
    t.a[r] = _c(t.a[r] * (1.0, 0.74, 0.56))
    r = rust > 0.76
    t.a[r] = _c(t.a[r] * (0.86, 0.76, 0.68))
    for x in (0, t.n // 2 + t.px(6)):                                         # the lap of two sheets
        t.a[:, x] = line(c)
        t.a[:, x + 1] = light(c) * 0.9
    t.a[0:t.px(2)] = _c(t.a[0:t.px(2)] * 0.6)
    for y, x in t.spots(5, 34):
        t.pebble(y, x, 3, 3, rgb(0x2A2320))


def timberpanel(t):
    """SIDE: a trench wall of framed panels: cross-braced timber over daubed earth."""
    c = rgb(0x6F6A58)
    t.fill(c)
    v = t.noise(9) * 0.6 + t.noise(3) * 0.4
    t.put(v < 0.35, _c(c * 0.82))
    t.put(v > 0.8, light(c))
    t.put(t.noise(14) > 0.8, rgb(0x54503F))
    w = t.px(9)
    def beam(mask, k):
        b = rgb([0x5A4229, 0x664C30][k % 2])
        t.put(mask, b)
        t.put(mask & (t.noise(2, 14) > 0.7), mid(b))
        t.put(mask & ~np.roll(mask, 1, 1), light(b))
        t.put(mask & ~np.roll(mask, -1, 1), line(b))
    half = t.n // 2
    for k in range(2):
        x = (t.x - k * half) % t.n
        inside = x < half
        up = (x * 1.0 / half) if k else 1 - x * 1.0 / half
        beam(inside & (np.abs(t.y - up * t.n) < w * 1.1), k)                    # the brace
    for x0 in (0, half):
        beam((t.x >= x0) & (t.x < x0 + w), 0)
    for y0 in (0, t.n - w):
        m = (t.y >= y0) & (t.y < y0 + w)
        b = rgb(0x664C30)
        t.put(m, b)
        t.put(m & (t.noise(14, 2) > 0.7), mid(b))
        t.put(t.y == y0, light(b))
        t.put(t.y == y0 + w - 1, line(b))


def wattle(t):
    """SIDE: a trench wall of woven branches between stakes."""
    t.fill(rgb(0x2C231A))
    ys = _cuts(t.n, 14)
    for i in range(14):
        c = rgb([0x7A6242, 0x6A5236, 0x877050, 0x5E4A32][t.r.integers(4)])
        ph = (t.x[0] / t.n * 4 + (i % 2)) * np.pi
        for x in range(t.n):
            y = ys[i] + int(round(np.sin(ph[x]) * t.px(1.4)))
            over = np.cos(ph[x] / 1.0) > -2
            for q, col in enumerate((light(c), c, c, mid(c), dark(c), line(c))):
                t.a[(y + q) % t.n, x] = col if over else mid(col)
    for k in range(4):
        x = k * t.n // 4 + t.px(12)
        for i in range(14):
            if (i + k) % 2:
                b = rgb(0x5A452E)
                t.a[ys[i]:ys[i + 1], x:x + t.px(6)] = b
                t.a[ys[i]:ys[i + 1], x] = light(b)
                t.a[ys[i]:ys[i + 1], x + t.px(6) - 1] = line(b)


# ---------- SCENARIOS-33: the six real places: two grounds each, their paving, their walls, a roof and trench facings ----------
def country(t):
    """A stubble field: pale earth, cut straw standing in rows, chaff between them."""
    c = rgb(0x665842)
    _soil(t, c, 0.02)
    n = t.noise(26)
    for i, y in enumerate(_cuts(t.n, 11)[:-1]):
        for x in range(0, t.n, t.px(3)):
            if n[y % t.n, x] < 0.22 or t.r.random() < 0.25:
                continue
            q = rgb([0x9C8A5C, 0x867650, 0xAE9C6C][t.r.integers(3)])
            h, j = int(t.r.integers(3, 6)), int(t.r.integers(-1, 2))
            t.dots([(y + j + 1, x + 1), (y + j + 1, x + 2)], dark(c))
            t.dots([(y + j - k, x + (k > 2)) for k in range(h)], q)
            t.dots([(y + j - h + 1, x)], light(q))
    for y, x in t.spots(70, 9):
        k = t.r.uniform(-1, 1)
        t.dots([(y + int(q * k), x + q) for q in range(int(t.r.integers(3, 7)))], rgb([0x9A8860, 0x84744E][t.r.integers(2)]))


def country_b(t):
    """The same field where carts and boots went: dried ruts and clods."""
    c = rgb(0x54432F)
    _soil(t, c, 0.0)
    n = t.noise(40, 5) * 0.7 + t.noise(8, 3) * 0.3
    for k in (0.28, 0.52, 0.76):
        up = (n > k) & ~(np.roll(n, t.px(2), 0) > k)
        t.put(up, light(c))
        t.put(np.roll(up, t.px(1), 0), dark(c))
    for y, x in t.spots(26, 14):
        t.pebble(y, x, t.r.integers(3, 7), t.r.integers(2, 5), rgb([0x66543C, 0x5A4833, 0x776A56][t.r.integers(3)]))


def garden(t):
    """A lawn nobody has cut for a year: long green grass, seed heads, clover and a few flowers."""
    g = rgb(0x47502F)
    t.fill(g)
    n = t.noise(20) * 0.6 + t.noise(5) * 0.4
    t.put(n < 0.3, _c(g * 0.84))
    t.put(n > 0.74, _c(g * 1.12 + 2))
    for y, x in sorted((tuple(p) for p in t.spots(330, 4)), key=lambda p: p[0]):
        c = rgb([0x5A653A, 0x4D5733, 0x6A7046, 0x7E7C50][t.r.integers(4)])
        s = 1 if t.r.random() < 0.5 else -1
        h = int(t.r.integers(3, 8))
        t.dots([(y + 1, x), (y + 1, x + 1)], _c(g * 0.62))
        t.dots([(y - q, x + (q > 3) * s) for q in range(h)], c)
        t.dots([(y - h + 1, x + (h > 4) * s)], light(c))
    for y, x in t.spots(9, 26):
        c = rgb([0xC8BE9C, 0xB89A4A, 0x9C5A54][t.r.integers(3)])
        t.dots([(y, x), (y, x + 1), (y + 1, x)], c)


def garden_b(t):
    """A garden's pale gravel walk, raked once, weeds coming up in it."""
    c = rgb(0x918670)
    _soil(t, c, 0.0)
    for y, x in t.spots(300, 4):
        q = rgb([0xA79C86, 0x7C7260, 0xB4AA94, 0x8A7E6A][t.r.integers(4)])
        t.dots([(y, x), (y, x + 1)], q)
        t.dots([(y + 1, x), (y + 1, x + 1)], dark(q))
    for y, x in t.spots(8, 28):
        _tuft(t, y, x, rgb(0x5C6636), 5)


def town(t):
    """What lies under a town's street: grey dust, mortar and grit trodden flat."""
    c = rgb(0x726B60)
    _soil(t, c, 0.02)
    t.put((t.noise(16) > 0.74) & (t.noise(3) > 0.35), rgb(0x857D6F))
    for y, x in t.spots(48, 11):
        t.pebble(y, x, t.r.integers(3, 7), t.r.integers(2, 5), rgb([0x8A8274, 0x5F5950, 0x7C5142, 0x948B7A][t.r.integers(4)]))
    for y, x in t.spots(90, 6):
        t.dots([(y, x)], light(c))
        t.dots([(y + 1, x)], dark(c))


def town_b(t):
    """The same street burnt over: ash and char, flecks of paper and lime."""
    c = rgb(0x4B4742)
    _soil(t, c, 0.03)
    t.put((t.noise(13) > 0.68) & (t.noise(3) > 0.35), rgb(0x69645B))
    t.put((t.noise(9) > 0.86), rgb(0x322E2B))
    for y, x in t.spots(60, 8):
        t.dots([(y, x), (y, x + 1)], rgb([0x26221F, 0x8E8778][t.r.integers(2)]))
    for y, x in t.spots(9, 28):
        _twig(t, y, x, int(t.r.integers(5, 13)), rgb(0x26201C), t.r.random() < 0.5)


def works(t):
    """A works yard: black cinders and clinker, a red one here and there."""
    c = rgb(0x3E3A37)
    _soil(t, c, 0.0)
    for y, x in t.spots(300, 4):
        q = rgb([0x55504B, 0x2C2927, 0x4A4541, 0x665F57, 0x5A4238][t.r.integers(5)])
        t.dots([(y, x), (y, x + 1), (y + 1, x)], q)
        t.dots([(y - 1, x)], light(q))
        t.dots([(y + 1, x + 1)], rgb(0x1E1B1A))


def works_b(t):
    """Soot and oil trodden into one brown-black crust, with a dull shine on it."""
    c = rgb(0x332C27)
    _soil(t, c, 0.06)
    t.put(t.noise(20, 12) > 0.7, rgb(0x272220))
    m = t.noise(15, 6)
    fine = t.noise(6, 1.5) > 0.5
    t.put((m > 0.86) & fine, rgb(0x41424A))
    t.put((m > 0.93) & (t.noise(8, 1.4) > 0.75), rgb(0x65625F))
    for y, x in t.spots(26, 15):
        t.dots([(y, x + d) for d in range(int(t.r.integers(2, 6)))], rgb(0x80705C))   # filings


def railyard(t):
    """Grey ballast: small broken stone, all of a size."""
    t.fill(rgb(0x4A4742))
    for y, x in sorted((tuple(p) for p in t.spots(520, 4.2)), key=lambda p: p[0]):
        t.pebble(y, x, t.r.integers(3, 6), t.r.integers(3, 5), rgb([0x7D7A72, 0x6E6B64, 0x8B877D, 0x625F59][t.r.integers(4)]))
    t.put((t.noise(17) > 0.8) & (t.noise(3) > 0.5), rgb(0x5E554A))


def railyard_b(t):
    """Earth beside a track, black with oil and trodden to a cinder path."""
    c = rgb(0x4C4238)
    _soil(t, c, 0.04)
    t.put((t.noise(18) > 0.7) & (t.noise(4) > 0.25), rgb(0x352F2A))
    for y, x in t.spots(110, 6):
        q = rgb([0x5E564C, 0x2C2825, 0x6E685E][t.r.integers(3)])
        t.dots([(y, x), (y, x + 1)], q)
        t.dots([(y + 1, x)], dark(q))
    for y, x in t.spots(14, 22):
        t.pebble(y, x, 4, 3, rgb(0x7D7A72))


def quayside(t):
    """Silt between a quay's stones: green-grey, weed and shell in it."""
    c = rgb(0x555747)
    _soil(t, c, 0.05)
    n = t.noise(24, 6)
    up = (n > 0.55) & ~(np.roll(n, t.px(1), 0) > 0.55)
    t.put(up, light(c))
    w = (t.noise(10, 5) > 0.74) & (t.noise(2, 3) > 0.35)
    t.put(w, rgb(0x3F4E30))
    t.put(w & ~np.roll(w, 1, 0), rgb(0x5C6C40))
    for y, x in t.spots(20, 18):
        t.dots([(y, x), (y, x + 1), (y - 1, x)], rgb(0xB2AA94))                     # shells


def quayside_b(t):
    """Old planking laid over the silt, black and slimy with wet."""
    ys = _cuts(t.n, 7)
    for i in range(7):
        c = rgb([0x4C4334, 0x574C3A, 0x443D32, 0x50483A][t.r.integers(4)])
        cut = int(t.r.integers(0, t.n))
        w = int(t.n * t.r.uniform(0.4, 0.6))
        _wood(t, ys[i], cut, ys[i + 1] - ys[i], w, c)
        _wood(t, ys[i], cut + w, ys[i + 1] - ys[i], t.n - w, _c(c * 0.93))
    t.put((t.noise(16, 8) > 0.8) & (t.noise(3) > 0.3), rgb(0x3E4A33))
    t.put((t.noise(20, 4) > 0.9) & (t.noise(7, 1.4) > 0.6), rgb(0x6C746E))


def roundsetts(t):
    """A country road's round setts, worn hollow, half of them under earth."""
    soil = rgb(0x4E3F2C)
    _soil(t, soil, 0.02)
    lost = t.noise(20) * 0.75 + t.noise(5) * 0.25
    for y, x in sorted((tuple(p) for p in t.spots(150, 9.2)), key=lambda p: p[0]):
        if lost[y, x] > 0.7:
            continue
        t.pebble(y - 4, x - 5, t.r.integers(8, 12), t.r.integers(7, 10), rgb([0x7A705E, 0x6A6152, 0x877B67, 0x746551][t.r.integers(4)]))
    t.put((lost > 0.6) & (t.noise(3) > 0.55), soil)
    for y, x in t.spots(10, 26):
        _tuft(t, y, x, rgb(0x6A683C), 4)


def fansetts(t):
    """A town street of small granite setts laid in fans, the arcs overlapping like scales."""
    seam = rgb(0x35312D)
    t.fill(seam)
    half = t.n // 2
    ring = half / 6.0
    u, v = (t.x % half) + 0.5, t.y + 0.5
    best = np.full((t.n, t.n), -1)
    r, a = np.zeros((t.n, t.n)), np.zeros((t.n, t.n))
    # a scale's middle on every row of half its radius, shifted by half a scale; the lowest one that reaches a pixel is on top
    step = t.n / 4.0
    for k in range(-2, 6):
        cx = (half / 2.0) * (k % 2)
        for m in (-1, 0, 1, 2):
            dx, dy = t.x + 0.5 - (cx + (m * half)), v - k * step
            dx = (dx + t.n / 2) % t.n - t.n / 2 if m == 0 else dx
            d = np.hypot(dx, dy)
            on = (d < half / 2.0 * 1.02) & (dy <= 0.5) | (d < half / 2.0 * 1.02) & (np.abs(dx) < half / 2.0) & (dy > 0) & (d < step)
            on &= best <= k
            best[on], r[on], a[on] = k, d[on], np.arctan2(dy, dx)[on]
    band = np.floor(r / ring * 1.9).astype(int)
    count = np.maximum(3, (band * 2 + 3) * 2)
    s = a / (2 * np.pi) * count
    cell = np.floor(s).astype(int)
    fr, fs = (r / ring * 1.9) % 1, s % 1
    key = (band * 31 + cell * 17 + best * 7) % 23
    tones = np.array([rgb([0x77736B, 0x6A665F, 0x827D73, 0x5F5C57, 0x746A5E][q % 5]) for q in range(23)])[key]
    t.a[:] = tones
    wide = np.maximum(1.0, (band + 0.5) * ring / 1.9 * 2 * np.pi / count)
    px = ring / 1.9
    e0, e1 = fr * px, fs * wide
    t.a[(px - e0 < 1.9)] = light(tones[(px - e0 < 1.9)])
    m = (e0 < 1.9) | (e1 > wide - 1.9)
    t.a[m] = dark(tones[m])
    t.put((e0 < 0.95) | (e1 < 0.95), seam)
    dirt = (t.noise(17) > 0.82) & (t.noise(3) > 0.4)
    t.put(dirt, rgb(0x5C564C))


def squareflags(t):
    """A market square's flags: square, laid in line, worn pale in the middle, one or two broken."""
    seam = rgb(0x3A3630)
    q = t.n // 4
    for i in range(4):
        for j in range(4):
            c = rgb([0x8A8375, 0x7D7669, 0x958D7E, 0x827866][t.r.integers(4)])
            t.block(i * q, j * q, q, q, c, 1, seam, 2)
            m = np.hypot((t.y - i * q - q / 2) / q, (t.x - j * q - q / 2) / q) < 0.3
            t.put(m & (t.noise(4) > 0.45), _c(c * 1.06 + 2))
            if t.r.random() < 0.3:
                t.crack(i * q + 3, j * q + int(t.r.integers(6, q - 6)), 26, seam, 0.8, light(c))
    t.put((t.noise(18) > 0.86) & (t.noise(3) > 0.4), rgb(0x5F584C))


def bluebrick(t):
    """Dark blue engineering brick set on edge in a works yard, in pairs, grease in the joints."""
    seam = rgb(0x22211F)
    t.fill(seam)
    q = t.n // 8
    for i in range(8):
        for j in range(8):
            c = rgb([0x4A4E58, 0x424650, 0x545862, 0x4C4848][t.r.integers(4)])
            for k in range(2):
                if (i + j) % 2:
                    t.block(i * q + k * q // 2, j * q, q // 2, q, _c(c * (1 - 0.05 * k)), 1, seam)
                else:
                    t.block(i * q, j * q + k * q // 2, q, q // 2, _c(c * (1 - 0.05 * k)), 1, seam)
    t.put((t.noise(16) > 0.84) & (t.noise(3) > 0.35), rgb(0x2C2927))
    t.put((t.noise(12) > 0.92) & (t.noise(2) > 0.5), rgb(0x6A4632))


def ironplate(t):
    """A works' floor of iron plates, a raised lozenge pattern worn off them where men walked."""
    c = rgb(0x55534E)
    t.fill(c)
    worn = t.noise(30) > 0.6
    d = t.n // 16
    a, b = (t.x + t.y) % d, (t.x - t.y) % d
    up = ((a < 2) & (((t.x - t.y) // d) % 2 == 0)) | ((b < 2) & (((t.x + t.y) // d) % 2 == 1))
    t.put(up & ~worn, light(c))
    t.put(np.roll(up, 1, 0) & ~up & ~worn, dark(c))
    rust = t.noise(13) * 0.7 + t.noise(3) * 0.3
    t.a[rust > 0.62] = _c(t.a[rust > 0.62] * (1.02, 0.8, 0.62))
    t.a[rust > 0.8] = _c(t.a[rust > 0.8] * (0.95, 0.78, 0.66))
    h = t.n // 2
    for k in (0, h):
        for m, p in ((t.y == k, t.y == k + 1), (t.x == k, t.x == k + 1)):
            t.put(p, light(c))
            t.put(m, line(c))
    for y in (6, h - 7, h + 6, t.n - 7):
        for x in (6, h - 7, h + 6, t.n - 7):
            t.pebble(y, x, 3, 3, rgb(0x77736A))


def platform(t):
    """A station's slabs: large pale stone, two long ones to a course, cinders in the joints."""
    seam = rgb(0x3B3833)
    ys = _cuts(t.n, 3)
    for i in range(3):
        off = (i * t.n) // 3 + 5
        for k in range(2):
            c = rgb([0x99917F, 0x8C8473, 0xA39B89][t.r.integers(3)])
            t.block(ys[i], off + k * t.n // 2, ys[i + 1] - ys[i], t.n // 2, c, 1, seam)
            for _ in range(9):
                y, x = ys[i] + int(t.r.integers(4, 34)), off + k * t.n // 2 + int(t.r.integers(4, 50))
                t.dots([(y, x + d) for d in range(int(t.r.integers(2, 7)))], mid(c))
    t.put((t.noise(20) > 0.85) & (t.noise(3) > 0.35), rgb(0x67604F))
    for y, x in t.spots(3, 45):
        t.crack(y, x, 18, seam, 0.6)


def granite(t):
    """A quay's granite: great grey slabs, speckled, held along their joints by iron cramps."""
    seam = rgb(0x2E302E)
    h = t.n // 2
    for i in range(2):
        for k in range(2):
            c = rgb([0x777A78, 0x6B6F6E, 0x82837E, 0x70706A][(i * 2 + k)])
            t.block(i * h, k * h + i * h // 2, h, h, c, 1, seam, 3)
    n = t.r.random((t.n, t.n))
    face = np.abs(t.a - seam).sum(-1) > 3
    t.a[face & (n < 0.06)] *= 0.78
    t.a[face & (n > 0.95)] = _c(t.a[face & (n > 0.95)] * 1.14 + 4)
    t.put((t.noise(22, 12) > 0.8) & face, _c(rgb(0x575C56)))
    t.put(~face & (t.noise(12) > 0.55), rgb(0x46523A))
    for y, x in ((h - 1, h // 4), (h - 1, h + h // 4), (t.n - 1, h - 6), (t.n - 1, 8)):
        t.block(y - 5, x, 11, 4, rgb(0x5E4636), 1)


def stucco(t):
    """SIDE: a villa's stucco: pale cream, ruled as if it were stone, stained under the sills and off its bricks in places."""
    brick(t)
    n = t.noise(24) * 0.8 + t.noise(5) * 0.2
    on = n > 0.17
    c = rgb(0xB9AD94)
    t.put(on, c)
    t.put(on & (t.noise(34, 40) > 0.6), _c(c * 0.95))
    half = t.n // 4
    joint = (t.y % half == 0) | ((t.x + (t.y // half % 2) * half) % (half * 2) == 0)
    t.put(on & joint, _c(c * 0.74))
    t.put(on & np.roll(joint, 1, 0) & ~joint, _c(c * 1.07))
    t.put(on & (t.noise(3, 34) > 0.9), _c(c * (0.76, 0.77, 0.7)))
    t.put(on & ~np.roll(on, -t.px(1), 0), dark(c))
    t.put(~on & np.roll(on, t.px(2), 0), _c(rgb(0x7C5142) * 0.5))


def painted(t):
    """SIDE: a townhouse's plaster, near white here: TableLook paints each house its own colour over it."""
    brick(t)
    t.a[:] = _c(t.a * 0.6 + rgb(0xA89C88) * 0.36)
    n = t.noise(22) * 0.8 + t.noise(5) * 0.2
    on = n > 0.24
    c = rgb(0xB4AC9C)
    t.put(on, c)
    t.put(on & (t.noise(30, 50) > 0.62), _c(c * 0.94))
    old = on & (t.noise(12) > 0.76) & (t.noise(2.5) > 0.4)
    t.put(old, rgb(0xC6BFB0))                                                  # the paint gone, the lime under it
    t.put(on & (t.noise(3, 30) > 0.92), _c(c * 0.78))
    t.put(on & ~np.roll(on, -t.px(1), 0), dark(c))
    t.put(~on & np.roll(on, t.px(2), 0), rgb(0x4A3A32))
    for y, x in t.spots(4, 40):
        t.crack(y, x, 24, dark(c) * 0.8, 0.6)


def shopfront(t):
    """SIDE: a shop's timber front: a panelled stall below, a boarded window over it, pilasters, a fascia. Its foot is the tile's lower edge."""
    c = rgb(0x4E5A48)
    t.fill(c)
    k = t.px
    def panel(x, y, w, h, q):
        t.block(y, x, h, w, q, 1)
    top = t.n - k(96)                                                          # the front is 96 of the 128 px high; plain boards over it
    t.block(0, 0, top, t.n, _c(c * 0.8), 1)
    t.block(top, 0, k(13), t.n, _c(c * 0.72), 1)                                # the fascia, a line of letters worn off it
    for x in range(k(22), k(106), k(9)):
        if t.r.random() < 0.75:
            t.block(top + k(4), x, k(6), k(int(t.r.integers(3, 7))), rgb(0xA8935C), 1)
    for x0 in (0, t.n // 2):
        panel(x0, top + k(13), k(8), k(83), _c(c * 1.12))                      # a pilaster
        wx, wy, ww, wh = x0 + k(9), top + k(16), t.n // 2 - k(10), k(48)
        t.a[wy:wy + wh, wx:wx + ww] = rgb(0x1E2022)
        if x0 == 0:
            for i in range(4):                                                  # boards nailed over it
                q = rgb([0x7A6242, 0x66502F, 0x86704C, 0x705838][i])
                t.block(wy + k(2) + i * k(12), wx, k(9), ww, q, 1)
                t.dots([(wy + k(6) + i * k(12), wx + 3), (wy + k(6) + i * k(12), wx + ww - 4)], line(q))
        else:
            for d in range(-wh, ww, k(17)):                                     # what glass is left, a star broken in it
                for q in range(wh):
                    if 0 <= d + q < ww and (q + d) % 5:
                        t.a[wy + wh - 1 - q, wx + d + q] = rgb(0x4A585C)
            t.a[wy + wh // 2, wx:wx + ww] = _c(c * 1.1)
            t.a[wy:wy + wh, wx + ww // 2] = _c(c * 1.1)
        panel(wx, top + k(66), ww, k(28), _c(c * 0.95))                        # the stall
        panel(wx + k(5), top + k(70), ww - k(10), k(20), _c(c * 0.84))
    t.put((t.noise(9, 14) > 0.74) & (t.noise(1.6, 4) > 0.6), rgb(0x857860))                           # paint gone to the wood
    t.a[-k(3):] = _c(t.a[-k(3):] * 0.6)


def stationbrick(t):
    """SIDE: a railway's yellow brick, sooty, two red bands to a tile."""
    seam = rgb(0x4A4236)
    t.fill(seam)
    ys = _cuts(t.n, 16)
    w = t.n // 8
    for i in range(16):
        red = i in (3, 4, 11)
        for j in range(8):
            c = rgb([0x7E4636, 0x8A4E3C, 0x72402F][t.r.integers(3)] if red else [0xA08A58, 0x927D4E, 0xAC9664, 0x887448][t.r.integers(4)])
            t.block(ys[i], j * w + (w // 2 if i % 2 else 0), ys[i + 1] - ys[i], w, c, 1, seam)
    soot = t.noise(14, 30) > 0.72
    t.a[soot] = _c(t.a[soot] * 0.8)
    for y, x in t.spots(6, 30):
        t.dots([(y, x), (y, x + 1), (y + 1, x)], line(rgb(0x927D4E)))


def slate(t):
    """A slate roof, blue-grey, slipped and patched."""
    t.fill(rgb(0x1F2022))
    ys = _cuts(t.n, 10)
    xs = _cuts(t.n, 10)
    for i in range(10):
        for j in range(10):
            if t.r.random() < 0.05:
                continue
            c = rgb([0x4E545C, 0x5A6068, 0x464A52, 0x545254, 0x626468][t.r.integers(5)])
            t.block(ys[i] + int(t.r.integers(0, 3)), xs[j] + (6 if i % 2 else 0), ys[i + 1] - ys[i], xs[j + 1] - xs[j], c, 1)


def doors(t):
    """SIDE: a trench wall of house doors set on end, no two alike."""
    w = t.n // 2
    for k, col in enumerate((0x5E6650, 0x74503A)):
        c = rgb(col)
        t.block(0, k * w, t.n, w, c, 1)
        for y, h in ((8, 34), (48, 24), (78, 42)):
            for x in (6, 34):
                t.block(t.px(y), k * w + t.px(x), t.px(h), t.px(23), _c(c * 0.86), 2)
        t.pebble(t.px(66), k * w + t.px(54 if k else 4), 5, 5, rgb(0xA08A50))
        t.a[t.n - t.px(5):, k * w:(k + 1) * w] = _c(c * 0.74)
    t.a[:, [0, w]] = line(rgb(0x74503A))
    t.put((t.noise(4, 18) > 0.78) & (t.noise(1.5, 5) > 0.62), rgb(0x86765C))
    t.put((t.noise(16) > 0.8) & (t.noise(2, 3) > 0.55), rgb(0x4A4032))


def sleepers(t):
    """SIDE: a trench wall of old railway sleepers laid one on another, tarred, bolt holes in them."""
    ys = _cuts(t.n, 6)
    for i in range(6):
        c = rgb([0x4A3D31, 0x544536, 0x40362C][i % 3])
        off = int(t.n * (0.15, 0.6, 0.35, 0.85, 0.5, 0.05)[i])
        _wood(t, ys[i], off, ys[i + 1] - ys[i], t.n, c, nails=False)
        for x in (off + t.px(20), off + t.px(27), off + t.px(92)):
            t.pebble(ys[i] + t.px(8), x, 3, 3, rgb(0x1E1814))
    t.put((t.noise(14, 5) > 0.84) & (t.noise(5, 1.3) > 0.5), rgb(0x6A5138))


def sheetpiling(t):
    """SIDE: a quay's or a trench's wall of iron sheet piles, their folds standing, wet and weedy at the foot."""
    c = rgb(0x5C564E)
    q = t.n // 4
    for k in range(4):
        for x in range(q):
            f = x / q
            t.a[:, k * q + x] = line(c) if x == 0 else light(c) if f < 0.1 else c if f < 0.42 else dark(c) if f < 0.54 else mid(c) * 0.9 if f < 0.9 else dark(c)
    rust = t.noise(9, 26) * 0.7 + t.noise(3, 8) * 0.3
    t.a[rust > 0.5] = _c(t.a[rust > 0.5] * (1.04, 0.76, 0.58))
    t.a[rust > 0.78] = _c(t.a[rust > 0.78] * (0.9, 0.78, 0.7))
    t.put((t.noise(8, 14) > 0.76) & (t.noise(2) > 0.5) & (t.y > t.n // 3), rgb(0x47523A))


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
    ("forest", forest, "SCENARIOS-29 grounds: a wood's floor"),
    ("forest-b", forest_b, "its second ground: burnt soil"),
    ("farmyard", farmyard, "a trampled yard"),
    ("farmyard-b", farmyard_b, "its second ground: rough grass"),
    ("wetmud", wetmud, "an old front line"),
    ("wetmud-b", wetmud_b, "its second ground: boot-churned"),
    ("stonedust", stonedust, "a shelled fort"),
    ("stonedust-b", stonedust_b, "its second ground: ash"),
    ("clay", clay, "a dried flood plain"),
    ("clay-b", clay_b, "its second ground: pressed by tracks"),
    ("chalk", chalk, "chalk spoil"),
    ("chalk-b", chalk_b, "its second ground: scorched earth"),
    ("fieldstone", fieldstone, "SIDE: cottages, field walls"),
    ("plaster", plaster, "SIDE: farmhouses"),
    ("limestone", limestone, "SIDE: churches and forts"),
    ("shingles", shingles, "roofs"),
    ("rooftiles", rooftiles, "roofs"),
    ("corrugated", corrugated, "SIDE: trench walls of iron"),
    ("timberpanel", timberpanel, "SIDE: trench walls of framed timber"),
    ("wattle", wattle, "SIDE: trench walls of woven branches"),
    ("stonerubble", stonerubble, "fallen stone of cottages, churches and forts"),
    ("bark", bark, "SIDE: tree trunks"),
    ("country", country, "SCENARIOS-33 grounds: a stubble field"),
    ("country-b", country_b, "its second ground: dried ruts"),
    ("garden", garden, "an overgrown lawn"),
    ("garden-b", garden_b, "its second ground: pale gravel"),
    ("town", town, "under a town's streets: dust and mortar"),
    ("town-b", town_b, "its second ground: ash"),
    ("works", works, "a works yard: cinders"),
    ("works-b", works_b, "its second ground: oily soot"),
    ("railyard", railyard, "ballast"),
    ("railyard-b", railyard_b, "its second ground: oily earth"),
    ("quayside", quayside, "silt and weed"),
    ("quayside-b", quayside_b, "its second ground: wet planks"),
    ("roundsetts", roundsetts, "PAVING: the Crossroads' road"),
    ("fansetts", fansetts, "PAVING: the Town Square's streets"),
    ("squareflags", squareflags, "PAVING: its square"),
    ("bluebrick", bluebrick, "PAVING: the Factory's yard, and SIDE: its stone"),
    ("ironplate", ironplate, "PAVING: its halls' floors"),
    ("platform", platform, "PAVING: the Train Station's yard and platforms"),
    ("granite", granite, "PAVING: the Canal Docks' quays, and SIDE"),
    ("stucco", stucco, "SIDE: villas and a town hall"),
    ("painted", painted, "SIDE: townhouses, painted by the drawing"),
    ("shopfront", shopfront, "SIDE: the lower 2\" of a shop, its foot at the tile's lower edge"),
    ("stationbrick", stationbrick, "SIDE: a railway's buildings"),
    ("slate", slate, "roofs"),
    ("doors", doors, "SIDE: trench walls of house doors"),
    ("sleepers", sleepers, "SIDE: trench walls of railway sleepers"),
    ("sheetpiling", sheetpiling, "SIDE: trench walls of iron piles"),
]


def draw(name, ppi=None):
    for i, (n, fn, _) in enumerate(SURFACES):
        if n == name:
            t = Art(tile_px(ppi), 171000 + i)
            fn(t)
            return t.done()
    raise KeyError(name)
