"""Exact enumeration of Trench Crusade v1.1 test cases (rules as transcribed in the project doc).
Assumptions are explicit per row. TOUGH/GOLEM downgrades are reported separately (raw = before downgrade)."""
from fractions import Fraction as F
from itertools import product
from functools import lru_cache


@lru_cache(None)
def pool(n_dice, keep, mode):
    """Distribution {sum: Fraction} of rolling n_dice d6, keeping `keep` highest/lowest."""
    d = {}
    for roll in product(range(1, 7), repeat=n_dice):
        r = sorted(roll)
        k = r[-keep:] if mode == "hi" else r[:keep]
        s = sum(k)
        d[s] = d.get(s, 0) + 1
    t = 6 ** n_dice
    return {s: F(c, t) for s, c in d.items()}


def net_pool(net, base=2):
    n = base + abs(net)
    if net == 0:
        return pool(base, base, "hi")
    return pool(n, base, "hi" if net > 0 else "lo")


def hit_dist(net):
    d = net_pool(net)
    miss = sum(p for s, p in d.items() if s <= 6)
    hit = sum(p for s, p in d.items() if 7 <= s <= 11)
    crit = sum(p for s, p in d.items() if s >= 12)
    return miss, hit, crit


def inj_dist(inj_dice, mod, base=2, keep=None):
    """Distribution of modified injury total."""
    keep = keep or base
    n = keep + abs(inj_dice) if inj_dice else keep
    # dice count = base + |net|, keep base
    d = {}
    for roll in product(range(1, 7), repeat=base + abs(inj_dice)):
        r = sorted(roll)
        if inj_dice > 0:
            k = r[-base:]
        elif inj_dice < 0:
            k = r[:base]
        else:
            k = r
        s = sum(k) + mod
        d[s] = d.get(s, 0) + 1
    t = 6 ** (base + abs(inj_dice))
    return {s: F(c, t) for s, c in d.items()}


def outcome(dist):
    no = sum(p for s, p in dist.items() if s <= 1)
    minor = sum(p for s, p in dist.items() if 2 <= s <= 6)
    down = sum(p for s, p in dist.items() if 7 <= s <= 8)
    oa = sum(p for s, p in dist.items() if s >= 9)
    return no, minor, down, oa


def attack(hit_net, inj_dice, inj_mod, crit_bonus=1, auto_hit=False, bloodbath=False):
    """Return (P(hit), P(hit & >=Minor), P(Down+), P(OoA)) per attack."""
    if auto_hit:
        miss, hit, crit = F(0), F(1), F(0)
    else:
        miss, hit, crit = hit_dist(hit_net)
    out = [F(0)] * 3
    for p_h, extra in ((hit, 0), (crit, crit_bonus)):
        if p_h == 0:
            continue
        if bloodbath:
            d = bloodbath_dist(inj_dice + extra, inj_mod)
        else:
            d = inj_dist(inj_dice + extra, inj_mod)
        no, minor, down, oa = outcome(d)
        out[0] += p_h * (1 - no)
        out[1] += p_h * (down + oa)
        out[2] += p_h * oa
    return hit + crit, out[0], out[1], out[2]


def bloodbath_dist(inj_dice, mod):
    """3d6 sum all; with +/- injury dice keep 3 highest/lowest."""
    d = {}
    n = 3 + abs(inj_dice)
    for roll in product(range(1, 7), repeat=n):
        r = sorted(roll)
        k = r[-3:] if inj_dice > 0 else (r[:3] if inj_dice < 0 else r)
        s = sum(k) + mod
        d[s] = d.get(s, 0) + 1
    t = 6 ** n
    return {s: F(c, t) for s, c in d.items()}


def cap(mod):
    return max(mod, -3)


# (id, label, doc_hit, doc_last, kwargs)
cases = [
    (1, "Azeb Jezzail vs Azeb, short open", "7/12", "7/12", dict(hit_net=0, inj_dice=0, inj_mod=0)),
    (2, "Azeb Jezzail vs Azeb, short cover", "23/72", "23/72", dict(hit_net=-1, inj_dice=0, inj_mod=0)),
    (3, "Janissary Siege Jezzail vs Azeb, long open (+1-1)", "7/12", "7/12", dict(hit_net=0, inj_dice=1, inj_mod=0)),
    (4, "Azeb Jezzail vs Sapper, long+cover", "25/144", "25/144", dict(hit_net=-2, inj_dice=0, inj_mod=0)),
    (5, "Sapper Alaybozan vs Azeb, long open (+2 hit, -1 INJ die)", "131/144", "131/144", dict(hit_net=2, inj_dice=-1, inj_mod=0)),
    (6, "Azeb Jezzail vs Alchemist, short, cover+cloak", "25/144", "47255/279936", dict(hit_net=-2, inj_dice=0, inj_mod=-1)),
    (7, "Alchemist Jezzail+AP vs Yuzbasi (-3 -> -2)", "131/144", "6551/7776", dict(hit_net=2, inj_dice=0, inj_mod=-2)),
    (8, "Yuzbasi Halberd-Gun vs Bull (+1 wpn +1 Mubarizun -1 ArtLife)", "131/144", "1521765/1679616", dict(hit_net=2, inj_dice=1, inj_mod=-1)),
    (9, "Bull Flame Cannon vs Yuzbasi (auto-hit, ignore armour)", "1", "1", dict(hit_net=0, inj_dice=0, inj_mod=0, auto_hit=True)),
    (10, "Azeb Trench Club vs Azeb melee", "23/72", "23/72", dict(hit_net=-1, inj_dice=0, inj_mod=0)),
    (11, "Lion Claws vs Down Azeb (+1 INJ die)", "29/36", "29/36", dict(hit_net=1, inj_dice=1, inj_mod=0)),
    (12, "Janissary Trench Club (charge) vs Yuzbasi, BLOCK", "7/12", "3805/7776", dict(hit_net=0, inj_dice=0, inj_mod=-3)),
    (13, "Bull Titan Zulfiqar vs Lion (+2 mod -1 armour; -1 ArtLife)", "131/144", "131/144", dict(hit_net=2, inj_dice=-1, inj_mod=1, crit_bonus=2)),
    (14, "Janissary Great Sword vs Bull (+1 wpn -1 ArtLife)", "7/12", "26495/46656", dict(hit_net=0, inj_dice=0, inj_mod=-1, crit_bonus=2)),
    (15, "Azeb Jezzail Bloodbath vs Down Janissary (Reinf -2)", "7/12", "27095/46656", dict(hit_net=0, inj_dice=0, inj_mod=-2, bloodbath=True)),
    (16, "Azeb Flamethrower vs Azeb (auto-hit, -1 INJ die, ignore armour)", "1", "-", dict(hit_net=0, inj_dice=-1, inj_mod=0, auto_hit=True)),
    (17, "Yuzbasi Halberd-Gun (melee, +1 INJ die) vs Azeb", "131/144", "-", dict(hit_net=2, inj_dice=1, inj_mod=0)),
    ("T1", "Trample: Bull vs Down Janissary (ignore armour, +1 INJ die Down)", "131/144", "7753/15552", dict(hit_net=2, inj_dice=1, inj_mod=0)),
]

if __name__ == "__main__":
    print(f"{'#':>3} {'P(hit)':>9} {'P(>=Minor)':>11} {'P(>=Down)':>10} {'P(OoA)':>9} | doc hit / doc last")
    for cid, label, dh, dl, kw in cases:
        h, m, d, o = attack(**kw)
        print(f"{str(cid):>3} {float(h):9.4f} {float(m):11.4f} {float(d):10.4f} {float(o):9.4f} | {dh} / {dl}   {label}")
        print(f"      exact: hit={h}  >=Minor={m}  >=Down={d}  OoA={o}")
    # supplementary
    print("\nSupplementary:")
    print("Living Battering Ram <40mm  (0 dice):", hit_dist(0)[1] + hit_dist(0)[2])
    print("Living Battering Ram >=40mm (-1 dice):", hit_dist(-1)[1] + hit_dist(-1)[2])
    print("Set Mine (+2 dice):", hit_dist(2)[1] + hit_dist(2)[2])
    print("Risky roll 0 dice:", hit_dist(0)[1] + hit_dist(0)[2])
    print("Dash / Morale (+1 dice):", hit_dist(1)[1] + hit_dist(1)[2])
    # Sanity: sum of 2d6 distribution
    assert sum(net_pool(0).values()) == 1
