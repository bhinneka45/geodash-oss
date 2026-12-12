#!/usr/bin/env python3
"""Membuat musik latar chiptune orisinal (loop ~30 detik) sebagai WAV 16-bit mono.

Pemakaian:
    python3 tools/gen_music.py app/src/main/res/raw/music_loop.wav

Komposisi: A minor, 128 BPM, 16 birama, progresi Am - F - C - G.
Birama 1-8: bass + arpeggio + drum. Birama 9-16: ditambah melodi.
"""
import sys
import wave

import numpy as np

SR = 22050
BPM = 128
BEAT = 60.0 / BPM
BARS = 16
TOTAL = int(SR * BEAT * 4 * BARS)

rng = np.random.default_rng(7)
mix = np.zeros(TOTAL + SR, dtype=np.float64)


def freq(m):
    return 440.0 * 2 ** ((m - 69) / 12)


def add(start_s, sig):
    i = int(start_s * SR)
    mix[i:i + len(sig)] += sig[: len(mix) - i]


def env(n, attack=0.005, release=0.04):
    e = np.ones(n)
    a = max(1, int(attack * SR))
    r = max(1, int(release * SR))
    e[:a] = np.linspace(0, 1, a)
    e[-r:] *= np.linspace(1, 0, r)
    return e


def pulse(f, dur, duty=0.5, vol=0.2):
    n = int(dur * SR)
    t = np.arange(n) / SR
    ph = (t * f) % 1.0
    return np.where(ph < duty, 1.0, -1.0) * env(n) * vol


def tri(f, dur, vol=0.25):
    n = int(dur * SR)
    t = np.arange(n) / SR
    ph = (t * f) % 1.0
    return (4 * np.abs(ph - 0.5) - 1.0) * env(n, 0.01, 0.06) * vol


def kick(vol=0.5):
    n = int(0.18 * SR)
    t = np.arange(n) / SR
    f = 120 * np.exp(-t * 22) + 40
    ph = 2 * np.pi * np.cumsum(f) / SR
    return np.sin(ph) * np.exp(-t * 16) * vol


def snare(vol=0.28):
    n = int(0.14 * SR)
    t = np.arange(n) / SR
    return rng.uniform(-1, 1, n) * np.exp(-t * 28) * vol


def hat(vol=0.1):
    n = int(0.04 * SR)
    t = np.arange(n) / SR
    return rng.uniform(-1, 1, n) * np.exp(-t * 90) * vol


# Per birama: nada bass (MIDI), arpeggio, melodi
BASS = [45, 41, 48, 43]
ARP = [[69, 72, 76, 72], [65, 69, 72, 69], [72, 76, 79, 76], [67, 71, 74, 71]]
MELODY = [[76, 74, 72, 76], [77, 76, 72, 69], [79, 76, 74, 72], [74, 76, 79, 74]]

for bar in range(BARS):
    chord = bar % 4
    t0 = bar * 4 * BEAT

    # Bass: not seperdelapan, oktaf naik di not ke-4 dan ke-8
    for k in range(8):
        m = BASS[chord] + (12 if k in (3, 7) else 0)
        add(t0 + k * BEAT / 2, pulse(freq(m), BEAT / 2 * 0.9, duty=0.5, vol=0.17))

    # Arpeggio: not seperenambelas
    for k in range(16):
        m = ARP[chord][k % 4]
        add(t0 + k * BEAT / 4, pulse(freq(m), BEAT / 4 * 0.85, duty=0.25, vol=0.07))

    # Drum
    for b in range(4):
        add(t0 + b * BEAT, kick())
        if b in (1, 3):
            add(t0 + b * BEAT, snare())
        add(t0 + b * BEAT + BEAT / 2, hat())

    # Melodi di paruh kedua
    if bar >= 8:
        for b in range(4):
            add(t0 + b * BEAT, tri(freq(MELODY[chord][b]), BEAT * 0.95, vol=0.2))

mix = mix[:TOTAL]
peak = np.max(np.abs(mix))
mix = mix / peak * 0.85
pcm = (mix * 32767).astype("<i2")

out = sys.argv[1] if len(sys.argv) > 1 else "music_loop.wav"
with wave.open(out, "wb") as w:
    w.setnchannels(1)
    w.setsampwidth(2)
    w.setframerate(SR)
    w.writeframes(pcm.tobytes())
print(f"{out}: {len(pcm) / SR:.1f} detik, {len(pcm) * 2 / 1024:.0f} KB")
