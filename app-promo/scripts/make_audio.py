"""Synthesizes the promo's music bed and sound effects into public/audio/.

Everything is generated here, so the ad carries no third-party audio licensing.
Tempo is 120 BPM: one beat = 15 frames at 30 fps, so the scene cuts
(frames 90, 150, 240, 315 = beats 6, 10, 16, 21) land on beats.

Music map:
  beats 0-6   Feed: the hook starts on frame 0 over drums and a light pad.
  beats 6-10  Spiral: the whole track goes muffled ("drowning in the feed"),
              a riser and snare roll build, then a one-16th silence.
  beats 10-20 Curtain + Platforms: the drop on F, pumping supersaw, 808, full drums.
  beat 21     End card: C -> F resolution, crash, reverb tail.

Run from app-promo/:  python scripts/make_audio.py
"""

import pathlib
import wave

import numpy as np

SR = 44100
DUR = 12.0
BEAT = 0.5
N = int(DUR * SR)
OUT = pathlib.Path(__file__).resolve().parent.parent / "public" / "audio"
rng = np.random.default_rng(7)


def secs(d):
    return np.arange(int(d * SR)) / SR


def hz(midi):
    return 440.0 * 2 ** ((midi - 69) / 12)


def b(beat):
    return beat * BEAT


def env(t, attack, decay):
    return np.minimum(1, t / attack) * np.exp(-t / decay)


def noise(d):
    return rng.standard_normal(int(d * SR))


def lowpass(x, cutoff):
    """One-pole low-pass; `cutoff` may be a scalar or a per-sample array."""
    a = 1 - np.exp(-2 * np.pi * np.broadcast_to(cutoff, x.shape) / SR)
    y = np.empty_like(x)
    acc = 0.0
    for i in range(len(x)):
        acc += a[i] * (x[i] - acc)
        y[i] = acc
    return y


def svf(x, cutoff, q=0.707, mode="lp"):
    """Zavalishin TPT state-variable filter; `cutoff` may vary per sample."""
    n = len(x)
    g = np.tan(np.pi * np.minimum(np.broadcast_to(cutoff, (n,)), SR * 0.45) / SR)
    k = 1 / q
    a1 = 1 / (1 + g * (g + k))
    a2 = g * a1
    a3 = g * a2
    xs, A1, A2, A3 = x.tolist(), a1.tolist(), a2.tolist(), a3.tolist()
    lp, bp = [0.0] * n, [0.0] * n
    ic1 = ic2 = 0.0
    for i in range(n):
        v3 = xs[i] - ic2
        v1 = A1[i] * ic1 + A2[i] * v3
        v2 = ic2 + A2[i] * ic1 + A3[i] * v3
        ic1 = 2 * v1 - ic1
        ic2 = 2 * v2 - ic2
        lp[i] = v2
        bp[i] = v1
    lp, bp = np.array(lp), np.array(bp)
    if mode == "lp":
        return lp
    if mode == "bp":
        return bp
    return x - k * bp - lp


def saw(freq, n, phase=0.0):
    """Band-limited (polyBLEP) sawtooth, so the bright synths don't alias."""
    dt = np.broadcast_to(np.asarray(freq, float) / SR, (n,))
    ph = (phase + np.cumsum(dt)) % 1.0
    s = 2 * ph - 1
    lo = ph < dt
    t = ph[lo] / dt[lo]
    s[lo] -= 2 * t - t * t - 1
    hi = ph > 1 - dt
    t = (ph[hi] - 1) / dt[hi]
    s[hi] -= t * t + 2 * t + 1
    return s


# ---------- instruments ----------


def lead(midi, d):
    t = secs(d + 0.12)
    f = hz(midi)
    gate = np.where(t < d, 1.0, np.exp(-np.maximum(t - d, 0) / 0.04))
    amp = np.minimum(1, t / 0.004) * (0.55 + 0.45 * np.exp(-t / 0.12)) * gate
    s = saw(f * 2 ** (-8 / 1200), len(t), 0.1) + saw(f * 2 ** (8 / 1200), len(t), 0.6)
    s = svf(s, 900 + 5200 * np.exp(-t / 0.09), q=1.2)
    s += 0.35 * np.sin(2 * np.pi * 2 * f * t) * np.exp(-t / 0.15)
    return s * amp * 0.5


def supersaw(chord, d):
    n = int((d + 0.08) * SR)
    t = np.arange(n) / SR
    left, right = np.zeros(n), np.zeros(n)
    for m in chord:
        for v, cents in enumerate((-22, -14, -6, 0, 6, 14, 22)):
            s = saw(hz(m) * 2 ** (cents / 1200), n, rng.random())
            pan = (v - 3) / 3
            left += s * np.sqrt((1 - pan) / 2)
            right += s * np.sqrt((1 + pan) / 2)
    amp = np.minimum(1, t / 0.01) * np.where(t < d, 1.0, np.exp(-np.maximum(t - d, 0) / 0.04))
    return np.stack([svf(left, 4500), svf(right, 4500)], 1) * amp[:, None] / (len(chord) * 7) * 2.2


def bass808(midi, d):
    t = secs(d)
    f = hz(midi) * (1 + 0.8 * np.exp(-t / 0.02))
    s = np.sin(2 * np.pi * np.cumsum(f) / SR)
    amp = np.minimum(1, t / 0.003) * np.exp(-t / 0.45) * np.minimum(1, (d - t) / 0.02)
    # Saturation adds harmonics so the bass still reads on phone speakers.
    return np.tanh(2.2 * s) * amp


def kick():
    t = secs(0.35)
    f = 48 + 130 * np.exp(-t / 0.022)
    body = np.sin(2 * np.pi * np.cumsum(f) / SR) * np.exp(-t / 0.11)
    click = svf(noise(0.35), 3000, mode="bp") * np.exp(-t / 0.003) * 0.6
    return np.tanh(1.8 * (body + click))


def snare(tone=190):
    t = secs(0.3)
    body = np.sin(2 * np.pi * tone * t) * np.exp(-t / 0.06)
    rattle = svf(noise(0.3), 1800, mode="hp") * np.exp(-t / 0.13)
    return np.tanh(1.5 * (0.6 * body + 0.9 * rattle))


def clap():
    t = secs(0.3)
    band = svf(noise(0.3), 1400, q=0.9, mode="bp")
    bursts = sum((t >= d) * np.exp(-np.maximum(t - d, 0) / 0.006) for d in (0, 0.01, 0.02))
    tail = (t >= 0.03) * np.exp(-np.maximum(t - 0.03, 0) / 0.08)
    return band * (bursts * 0.6 + tail) * 2.2


def hat(decay=0.018, d=0.12):
    t = secs(d)
    return svf(noise(d), 8000, mode="hp") * np.exp(-t / decay)


def crash(d=2.5):
    t = secs(d)
    return svf(noise(d), 5000, mode="hp") * np.exp(-t / 0.9) * 0.6


def boom():
    t = secs(1.2)
    f = 38 + 40 * np.exp(-t / 0.06)
    return np.tanh(1.5 * np.sin(2 * np.pi * np.cumsum(f) / SR) * env(t, 0.002, 0.4))


def riser(d):
    t = secs(d)
    x = (t / d) ** 2
    wash = svf(noise(d), 200 + 9000 * x, q=1.5) * x
    tone = svf(saw(220 * 2 ** (2 * t / d), len(t)), 2500) * x * 0.3
    return wash + tone


# ---------- effects ----------


def reverb(x, decay=1.6):
    length = int(2.2 * SR)
    t = np.arange(length) / SR
    out = np.zeros_like(x)
    nfft = 1 << int(np.ceil(np.log2(len(x) + length)))
    for c in range(2):
        ir = svf(noise(2.2) * np.exp(-t * 6.9 / decay), 5500) * np.minimum(1, t / 0.012)
        ir /= np.sqrt((ir**2).sum())
        out[:, c] = np.fft.irfft(np.fft.rfft(x[:, c], nfft) * np.fft.rfft(ir, nfft), nfft)[: len(x)]
    return out


def pingpong(mono, delay=0.375, fb=0.38, taps=5):
    out = np.zeros((len(mono), 2))
    s = svf(mono, 4000)
    d = int(delay * SR)
    for k in range(1, taps + 1):
        out[k * d :, k % 2] += s[: -k * d] * fb**k
    return out


# ---------- arrangement ----------

drums = np.zeros((N, 2))
bass = np.zeros((N, 2))
chords = np.zeros((N, 2))
lead_bus = np.zeros((N, 2))
fx = np.zeros((N, 2))  # not muffled in the spiral section
verb_send = np.zeros((N, 2))


def add(bus, sig, at, gain=1.0, pan=0.0, send=0.0):
    i = int(at * SR)
    if i >= N:
        return
    sig = sig[: N - i] * gain
    if sig.ndim == 1:
        sig = np.stack([sig * np.sqrt((1 - pan) / 2), sig * np.sqrt((1 + pan) / 2)], 1)
    bus[i : i + len(sig)] += sig
    if send:
        verb_send[i : i + len(sig)] += sig * send


# Bb - F - C - Dm, two beats each, so beat 10 (the drop) lands on F.
PROG = [(58, 62, 65), (53, 57, 60), (52, 55, 60), (50, 53, 57)]
ROOTS = [34, 41, 36, 38]

# The hook: one rhythmic cell per chord, repeated every 8 beats.
HOOK = [
    (0, 77, 0.5), (0.5, 74, 0.25), (0.75, 77, 0.5), (1.5, 79, 0.5),
    (2, 81, 0.75), (2.75, 79, 0.25), (3, 77, 0.5), (3.5, 72, 0.5),
    (4, 76, 0.5), (4.5, 79, 0.25), (4.75, 76, 0.5), (5.5, 74, 0.5),
    (6, 77, 0.75), (6.75, 76, 0.25), (7, 74, 0.5), (7.5, 69, 0.5),
]  # fmt: skip

for cycle in (0, 8, 16):
    for beat, m, length in HOOK:
        at = cycle + beat
        if at >= 20.75:
            continue
        add(lead_bus, lead(m, b(length) * 0.9), b(at), 0.55, send=0.25)
        if at >= 10:
            add(lead_bus, lead(m + 12, b(length) * 0.9), b(at), 0.2, pan=0.2, send=0.25)

for slot in range(0, 21, 2):
    i = (slot // 2) % 4
    length = 1 if slot == 20 else 2
    drop = slot >= 10
    add(chords, supersaw(PROG[i], b(length)), b(slot), 0.38 if drop else 0.14, send=0.15)
    if drop:
        for off, d in ((0, 0.7), (0.75, 0.7), (1.5, 0.5)):  # tresillo groove
            if off < length:
                add(bass, bass808(ROOTS[i], b(d)), b(slot + off), 0.28)
    else:
        add(bass, bass808(ROOTS[i], b(1.9)), b(slot), 0.2)

for beat in range(21):
    add(drums, kick(), b(beat), 0.6)
    if beat % 2:
        add(drums, clap(), b(beat), 0.38, pan=-0.1, send=0.2)
        add(drums, snare(), b(beat), 0.28, send=0.15)
    for s16 in range(4):
        add(drums, hat(), b(beat + s16 / 4), (0.16, 0.07, 0.12, 0.07)[s16], pan=0.25)
    if beat >= 10:
        add(drums, hat(0.09, 0.3), b(beat + 0.5), 0.1, pan=-0.25)

# Build into the drop: riser plus an accelerating snare roll.
add(fx, riser(b(4)), b(6), 0.35)
roll = [8, 8.5, 9, 9.25, 9.5, 9.625, 9.75, 9.8125, 9.875]
for k, at in enumerate(roll):
    add(fx, snare(180 + 18 * k), b(at), 0.2 + 0.06 * k, send=0.2)

# Hits on the drop, the Platforms cut and the end card.
add(fx, boom(), b(10), 0.7)
for at in (10, 16, 21):
    add(fx, crash(), b(at), 0.5)

# End card: land on F and let it ring.
add(chords, supersaw((53, 57, 60, 65), 1.4), b(21), 0.4, send=0.3)
add(bass, bass808(41, 1.4), b(21), 0.3)
add(drums, kick(), b(21), 0.65)
add(lead_bus, lead(77, 1.2), b(21), 0.55, send=0.4)
add(lead_bus, lead(81, 1.2), b(21), 0.3, send=0.4)

t = secs(DUR)

# Supersaw pumps under every kick in the drop.
duck = np.ones(N)
for beat in range(10, 22):
    k0 = b(beat)
    duck = np.minimum(duck, 1 - 0.6 * (t >= k0) * np.exp(-np.maximum(t - k0, 0) / 0.12))
chords *= duck[:, None]

lead_mono = lead_bus.mean(1)
music = drums + bass + chords + lead_bus + pingpong(lead_mono) * 0.6
music += reverb(verb_send) * 0.5

# Spiral (3.0 s to the drop): everything sounds muffled, then opens up, then a breath of silence.
cut = np.full(N, 18000.0)
spiral = (t >= 3.0) & (t < 4.9375)
cut[spiral] = 450 * (7000 / 450) ** ((t[spiral] - 3.0) / 1.9375)
music = np.stack([svf(music[:, c], cut) for c in range(2)], 1)

mix = music + fx + reverb(fx * 0.25) * 0.4
# One 16th of total silence right before the drop (5 ms ramps avoid clicks).
mix *= np.clip(np.maximum(4.9375 - t, t - 5.0) / 0.005, 0, 1)[:, None]
mix = np.tanh(1.2 * mix / np.max(np.abs(mix)) * 1.6)
mix *= np.minimum(1, (DUR - t) / 0.6)[:, None]

# ---------- sound effects ----------


def pop():
    t = secs(0.16)
    freq = 520 + 460 * np.minimum(1, t / 0.05)
    return np.sin(2 * np.pi * np.cumsum(freq) / SR) * env(t, 0.002, 0.045)


def tick():
    t = secs(0.05)
    return (np.sin(2 * np.pi * 2300 * t) + noise(0.05) * 0.2) * env(t, 0.0005, 0.006)


def whoosh():
    t = secs(0.55)
    shape = np.sin(np.pi * np.minimum(1, t / 0.5)) ** 2
    return lowpass(noise(0.55), 400 + 5200 * shape) * shape * 1.4


def impact():
    t = secs(0.9)
    freq = 36 + 44 * np.exp(-t / 0.08)
    hit_boom = np.sin(2 * np.pi * np.cumsum(freq) / SR) * env(t, 0.002, 0.28)
    hit = lowpass(noise(0.9), 2500) * env(t, 0.001, 0.04)
    return np.tanh(1.6 * (hit_boom + hit * 0.8))


def swish():
    t = secs(0.62)
    swell = np.minimum(1, t / 0.3) * (t < 0.34) + (t >= 0.34) * np.exp(-np.maximum(t - 0.34, 0) / 0.05)
    cloth = lowpass(noise(0.62), 1600 - 1000 * np.minimum(1, t / 0.34)) * swell * 1.6
    tt = np.maximum(t - 0.3, 0)
    thump = (t >= 0.3) * np.sin(2 * np.pi * np.cumsum(50 + 50 * np.exp(-tt / 0.03)) / SR) * np.exp(-tt / 0.12)
    return cloth + thump * 0.8


def marimba(midi, d=0.45):
    t, f = secs(d), hz(midi)
    return (np.sin(2 * np.pi * f * t) + 0.25 * np.sin(2 * np.pi * 4 * f * t) * np.exp(-t / 0.03)) * env(t, 0.002, 0.16)


def peek():
    s = np.zeros(int(0.55 * SR))
    for at, m in ((0, 84), (0.07, 89)):
        note = marimba(m)
        i = int(at * SR)
        s[i : i + len(note)] += note[: len(s) - i]
    return s


def chime():
    t = secs(1.6)
    f = hz(81)
    return sum(a * np.sin(2 * np.pi * f * r * t) * np.exp(-t / dcy) for r, a, dcy in ((1, 1, 0.7), (2, 0.35, 0.4), (2.76, 0.25, 0.25), (5.4, 0.12, 0.12))) * np.minimum(1, t / 0.002)


# ---------- write ----------


def write(name, sig):
    sig = np.atleast_2d(sig.T).T
    if sig.shape[1] == 1:
        sig = np.repeat(sig, 2, axis=1)
    sig = sig / np.max(np.abs(sig)) * 0.89
    with wave.open(str(OUT / f"{name}.wav"), "wb") as w:
        w.setnchannels(2)
        w.setsampwidth(2)
        w.setframerate(SR)
        w.writeframes((sig * 32767).astype("<i2").tobytes())


OUT.mkdir(parents=True, exist_ok=True)
write("music", mix)
for name, fn in (("pop", pop), ("tick", tick), ("whoosh", whoosh), ("impact", impact), ("swish", swish), ("peek", peek), ("chime", chime)):
    write(name, fn())
print("wrote", sorted(p.name for p in OUT.glob("*.wav")))
