#!/usr/bin/env python3
"""Simulasi fisika (port dari Player.kt) untuk memeriksa apakah sebuah level bisa diselesaikan.

Pemakaian: python3 tools/check_level.py app/src/main/assets/levels/level1.txt [langkah_per_keputusan, default 4]

Mencari urutan input (tahan / lepas, keputusan tiap 1/30 detik) yang sampai garis finis.
Hasilnya hanya perkiraan: pemain asli tidak seteliti pencarian ini.
"""
import sys

CEIL = 7.0
SPEED, GRAVITY, RELEASE_G, JUMP_V, PAD_V, MAX_FALL = 8.0, 56.0, 180.0, 15.0, 20.5, 26.0
SHIP_THRUST, SHIP_FALL, SHIP_MAX = 50.0, 42.0, 10.0
EPS, TOL = 0.001, 0.01
DT = 1 / 120
TICK = int(sys.argv[2]) if len(sys.argv) > 2 else 4

CHARS = {'#': 'BLOCK', '^': 'SPIKE', 'v': 'SPIKE_DOWN', 'P': 'PAD_UP', 'p': 'PAD_DOWN',
         'S': 'SHIP', 'C': 'CUBE', 'U': 'GUP', 'D': 'GDOWN'}


def load(path):
    text = open(path).read().split('---', 1)[1]
    grid = [r.rstrip() for r in text.splitlines() if r.strip()]
    rows = len(grid)
    obs = []
    for r, row in enumerate(grid):
        for x, ch in enumerate(row):
            if ch in CHARS:
                obs.append((CHARS[ch], x, rows - 1 - r))
    width = max(len(r) for r in grid)
    blocks = [o for o in obs if o[0] == 'BLOCK']
    spikes = [o for o in obs if o[0] in ('SPIKE', 'SPIKE_DOWN')]
    pads = [o for o in obs if o[0] in ('PAD_UP', 'PAD_DOWN')]
    portals = sorted({(t, x) for t, x, _ in obs if t in ('SHIP', 'CUBE', 'GUP', 'GDOWN')}, key=lambda p: p[1])
    return blocks, spikes, pads, portals, float(width + 6)


def step(s, held, lv):
    blocks, spikes, pads, portals, _ = lv
    x, mode, gup, on_ground, ly, lvy, nxt, used = s
    x += SPEED * DT

    while nxt < len(portals) and x >= portals[nxt][1]:
        t = portals[nxt][0]
        if t == 'SHIP':
            mode, on_ground = 'SHIP', False
        elif t == 'CUBE':
            mode, on_ground = 'CUBE', False
        elif t in ('GUP', 'GDOWN'):
            up = t == 'GUP'
            if up != gup:
                ly, lvy, gup, on_ground = CEIL - 1 - ly, -lvy, up, False
        nxt += 1

    wy = CEIL - 1 - ly if gup else ly
    for i, (t, px, py) in enumerate(pads):
        if i in used or px > x + 1 or px + 1 < x:
            continue
        if not (x + 0.9 > px + 0.1 and x + 0.1 < px + 0.9):
            continue
        up = t == 'PAD_UP'
        hit = (py - 0.2 <= wy <= py + 0.35) if up else (py + 0.65 <= wy + 1 <= py + 1.2)
        if hit:
            used = used | {i}
            lvy = PAD_V if up != gup else -PAD_V
            on_ground = False

    prev, was = ly, on_ground
    if mode == 'CUBE':
        if on_ground and held:
            lvy, on_ground = JUMP_V, False
        if not on_ground:
            g = RELEASE_G if (lvy > 0 and not held) else GRAVITY
            lvy = max(lvy - g * DT, -MAX_FALL)
            ly += lvy * DT
    else:
        a = SHIP_THRUST if held else -SHIP_FALL
        lvy = max(-SHIP_MAX, min(SHIP_MAX, lvy + a * DT))
        ly += lvy * DT

    landing, ceil_b, support = -1.0, 1e9, 0.0
    for _, bx, by in blocks:
        if bx > x + 1 or bx + 1 < x:
            continue
        if not (x + 1 - EPS > bx and x + EPS < bx + 1):
            continue
        lb, lt = (CEIL - (by + 1), CEIL - by) if gup else (float(by), by + 1.0)
        if ly < lt - EPS and ly + 1 > lb + EPS:
            if lvy <= 0 and prev >= lt - TOL:
                landing = max(landing, lt)
            elif mode == 'SHIP' and lvy > 0 and prev + 1 <= lb + TOL:
                ceil_b = min(ceil_b, lb)
            else:
                return None
        if lt <= ly + EPS:
            support = max(support, lt)

    def land():
        nonlocal lvy, on_ground
        lvy = 0.0
        if mode == 'CUBE':
            on_ground = True

    if landing >= 0:
        ly = landing
        land()
    elif ly < 0:
        ly = 0.0
        land()
    elif was and on_ground and ly > support + EPS:
        on_ground, lvy = False, 0.0
    if ceil_b < 1e9:
        ly = ceil_b - 1
        lvy = min(lvy, 0.0)
    if ly > CEIL - 1:
        ly = CEIL - 1
        lvy = min(lvy, 0.0)

    fy = CEIL - 1 - ly if gup else ly
    for t, sx, sy in spikes:
        if sx > x + 1 or sx + 1 < x:
            continue
        lo = sy if t == 'SPIKE' else sy + 0.55
        hi = sy + 0.45 if t == 'SPIKE' else sy + 1.0
        if x + 0.9 > sx + 0.3 and x + 0.1 < sx + 0.7 and fy + 0.9 > lo and fy + 0.1 < hi:
            return None
    return (x, mode, gup, on_ground, ly, lvy, nxt, used)


def main(path):
    lv = load(path)
    length = lv[4]
    start = (0.0, 'CUBE', False, True, 0.0, 0.0, 0, frozenset())
    frontier = {None: start}
    best_x = 0.0
    tick = 0
    while frontier:
        nxt = {}
        for s in frontier.values():
            for held in (False, True):
                cur = s
                for _ in range(TICK):  # TICK langkah (4 = 1/30 detik)
                    cur = step(cur, held, lv)
                    if cur is None:
                        break
                if cur is None:
                    continue
                best_x = max(best_x, cur[0])
                if cur[0] >= length:
                    print(f"LULUS: ada urutan input yang sampai finis (x={cur[0]:.1f}, panjang {length:.0f})")
                    return 0
                key = (cur[1], cur[2], cur[3], round(cur[4] * 4), round(cur[5] * 0.7), cur[6], cur[7])
                nxt.setdefault(key, cur)
        # batasi ukuran agar cepat
        if len(nxt) > 4000:
            items = list(nxt.items())[:4000]
            nxt = dict(items)
        frontier = nxt
        tick += 1
    print(f"GAGAL: tidak ada jalur; paling jauh x={best_x:.1f} dari {length:.0f}")
    return 1


if __name__ == "__main__":
    sys.exit(main(sys.argv[1]))
