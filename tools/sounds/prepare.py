#!/usr/bin/env python3
"""APP-244: makes the app's sound files from the recordings tools/sounds/sources.json lists. Needs ffmpeg with libvorbis.

  python tools/sounds/prepare.py ORIGINALS            # every sound, to app/src/main/assets/sounds
  python tools/sounds/prepare.py ORIGINALS rifle-1    # only these
  python tools/sounds/prepare.py ORIGINALS --out DIR  # elsewhere (candidates to listen to)
  python tools/sounds/prepare.py --check              # length, start and loudness of the files there now

ORIGINALS is a folder with the packs as downloaded and unpacked; it stays out of git. Each entry of sources.json:
  file      the cue and its variant, the name of the file made ("rifle-2")
  original  the recording's path in ORIGINALS, and sha256, its hash: another file under that name is refused
  page, author, title, licence, read   where it was found, whose it is, and the day its licence was read
  start, end   the part taken, in seconds (none: from the first sound to the end)
  fade      seconds of fade at the end (0.05)
  gain      decibels over or under its group's loudness (0)
  rate      played this many times as fast (1)
  with      recordings laid over it, each with the same fields but file, and "at", the seconds it comes after the start; its gain is over or under the first one's loudness
Every file comes out mono at 44.1 kHz, its attack within 10 ms, as loud as the others of its group."""
import argparse, array, hashlib, json, math, os, subprocess, sys

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(os.path.dirname(HERE))
SOURCES = os.path.join(HERE, "sources.json")
OUT = os.path.join(ROOT, "app", "src", "main", "assets", "sounds")
RATE = 44100
MAX_SECONDS, MAX_BYTES = 3.0, 1_500_000
PEAK = 10 ** (-1 / 20)          # no sample over -1 dB
LEAD = int(0.005 * RATE)        # kept before the attack

# the loudest 50 ms of each group's sounds, in dB (RMS): what is heard all the time is quieter than what is rare
GROUPS = {
    -26: "tap confirm back refuse",
    -20: "your-turn victory defeat dice-roll dice-land",
    -24: "step step-heavy wings",
    -19: "charge shoved throw bow whip stab slash cleave blunt claws miss armour wound fall ready dig command bless curse blood portal gas",
    -14: "pistol rifle sniper burst shotgun flame cannon explosion death ram",
}
LEVEL = {cue: db for db, cues in GROUPS.items() for cue in cues.split()}


def decode(path):
    raw = subprocess.run(["ffmpeg", "-v", "error", "-i", path, "-ac", "1", "-ar", str(RATE), "-f", "f32le", "-"], check=True, stdout=subprocess.PIPE).stdout
    a = array.array("f"); a.frombytes(raw[: len(raw) // 4 * 4])
    return a


def loudness(a):
    """The RMS of the loudest 50 ms, in dB."""
    w = min(len(a), RATE // 20); best = cur = sum(x * x for x in a[:w])
    for i in range(w, len(a)):
        cur += a[i] * a[i] - a[i - w] * a[i - w]
        if cur > best: best = cur
    return 10 * math.log10(max(best / max(w, 1), 1e-12))


def attack(a):
    """The first sample as loud as a tenth of the loudest."""
    top = max((abs(x) for x in a), default=0) / 10
    return next((i for i, x in enumerate(a) if abs(x) >= top > 0), 0)


def part(s, name, originals):
    """The part of one recording that is used, from its attack on, with its fade."""
    path = os.path.join(originals, s["original"])
    with open(path, "rb") as f: digest = hashlib.sha256(f.read()).hexdigest()
    if digest != s["sha256"]: sys.exit(f"{name}: {path} is not the file that was checked (sha256 {digest})")
    a = decode(path)
    a = a[int(s.get("start", 0) * RATE): int(s["end"] * RATE) if "end" in s else len(a)]
    if s.get("rate", 1) != 1:
        r = s["rate"]; n = int((len(a) - 1) / r)
        a = array.array("f", (a[int(i * r)] + (a[int(i * r) + 1] - a[int(i * r)]) * (i * r % 1) for i in range(n)))
    a = a[max(0, attack(a) - LEAD):][: int(MAX_SECONDS * RATE) - 1]
    if not a: sys.exit(f"{name}: nothing in that part of {path}")
    fade(a, s)
    return a


def fade(a, s):
    for i in range(min(LEAD, len(a))): a[i] *= i / LEAD
    n = min(len(a), max(1, int(s.get("fade", 0.05) * RATE)))
    for i in range(n): a[len(a) - 1 - i] *= i / n


def make(s, originals, out):
    a = part(s, s["file"], originals); level = loudness(a)
    for w in s.get("with", []):
        b = part(w, s["file"], originals); k = 10 ** ((level + w.get("gain", 0) - loudness(b)) / 20); at = int(w.get("at", 0) * RATE)
        b = b[: int(MAX_SECONDS * RATE) - 1 - at]
        a.extend([0.0] * (at + len(b) - len(a)))
        for i, x in enumerate(b): a[at + i] += x * k
    gain = 10 ** ((LEVEL[s["file"].rsplit("-", 1)[0]] + s.get("gain", 0) - loudness(a)) / 20)
    # a click sharper than the rest of its sound is rounded off, not the whole sound turned down
    def soft(x): return x if abs(x) <= PEAK / 2 else math.copysign(PEAK / 2 + PEAK / 2 * math.tanh((abs(x) - PEAK / 2) / (PEAK / 2)), x)
    a = array.array("f", (soft(x * gain) for x in a))
    os.makedirs(out, exist_ok=True)
    subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "f32le", "-ar", str(RATE), "-ac", "1", "-i", "-", "-map_metadata", "-1", "-fflags", "+bitexact", "-flags:a", "+bitexact",
                    "-c:a", "libvorbis", "-q:a", "3", os.path.join(out, s["file"] + ".ogg")], input=a.tobytes(), check=True)


def check(out):
    bad = 0; total = 0
    for f in sorted(x for x in os.listdir(out) if x.endswith(".ogg")):
        a = decode(os.path.join(out, f)); size = os.path.getsize(os.path.join(out, f)); total += size
        secs, start = len(a) / RATE, attack(a) / RATE * 1000
        wrong = [w for w, no in (("too long", secs > MAX_SECONDS), ("late", start > 10)) if no]; bad += bool(wrong)
        print(f"{f[:-4]:16} {secs:5.2f} s  attack {start:4.1f} ms  {loudness(a):6.1f} dB  {size / 1000:5.1f} kB  {' '.join(wrong)}")
    print(f"{total / 1000:.0f} kB in all"); bad += total > MAX_BYTES
    return bad


def main():
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument("originals", nargs="?"); p.add_argument("files", nargs="*"); p.add_argument("--out", default=OUT); p.add_argument("--sources", default=SOURCES); p.add_argument("--check", action="store_true")
    o = p.parse_args()
    if o.originals:
        with open(o.sources, encoding="utf-8") as f: sounds = json.load(f)["sounds"]
        for s in sounds:
            if not o.files or s["file"] in o.files: make(s, o.originals, o.out)
    elif not o.check: p.error("ORIGINALS, or --check")
    sys.exit(1 if check(o.out) else 0)


if __name__ == "__main__": main()
