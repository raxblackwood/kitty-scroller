"""Synthesizes the 20 s brag video's music bed into public/audio/brag_music.wav.

Same house instruments as make_audio.py. 120 BPM, one beat = 15 frames at 30 fps.
Beats 0-6 muffled feed groove, drop at beat 6 (the curtain arrives), hits at 14/20/28,
resolve on F at beat 34 (end card). Sound effects reuse make_audio.py's wavs.

Run from app-promo/:  python scripts/make_brag_audio.py
"""

import pathlib
import wave

import numpy as np

SR = 44100
DUR = 20.0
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
fx = np.zeros((N, 2))  # stays clear of the muffled intro
verb_send = np.zeros((N, 2))

DROP, END = 6, 34  # beats: curtain arrives, end card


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


# Bb - F - C - Dm, two beats each, phased so the drop (beat 6) lands on F.
PROG = [(58, 62, 65), (53, 57, 60), (52, 55, 60), (50, 53, 57)]
ROOTS = [34, 41, 36, 38]
HOOK = [
    (0, 77, 0.5), (0.5, 74, 0.25), (0.75, 77, 0.5), (1.5, 79, 0.5),
    (2, 81, 0.75), (2.75, 79, 0.25), (3, 77, 0.5), (3.5, 72, 0.5),
    (4, 76, 0.5), (4.5, 79, 0.25), (4.75, 76, 0.5), (5.5, 74, 0.5),
    (6, 77, 0.75), (6.75, 76, 0.25), (7, 74, 0.5), (7.5, 69, 0.5),
]  # fmt: skip

for cycle in (-4, 4, 12, 20, 28):  # hook cycles start on the Bb chord
    for beat, m, length in HOOK:
        at = cycle + beat
        if at < 0 or at >= END - 0.25:
            continue
        add(lead_bus, lead(m, b(length) * 0.9), b(at), 0.55, send=0.25)
        if at >= DROP:
            add(lead_bus, lead(m + 12, b(length) * 0.9), b(at), 0.2, pan=0.2, send=0.25)

for slot in range(0, END, 2):
    i = (slot // 2 - 2) % 4
    drop = slot >= DROP
    add(chords, supersaw(PROG[i], b(2)), b(slot), 0.38 if drop else 0.16, send=0.15)
    if drop:
        for off, d in ((0, 0.7), (0.75, 0.7), (1.5, 0.5)):  # tresillo groove
            add(bass, bass808(ROOTS[i], b(d)), b(slot + off), 0.28)
    else:
        add(bass, bass808(ROOTS[i], b(1.9)), b(slot), 0.22)

for beat in range(END):
    add(drums, kick(), b(beat), 0.6)
    if beat % 2:
        add(drums, clap(), b(beat), 0.38, pan=-0.1, send=0.2)
        add(drums, snare(), b(beat), 0.28, send=0.15)
    for s16 in range(4):
        add(drums, hat(), b(beat + s16 / 4), (0.16, 0.07, 0.12, 0.07)[s16], pan=0.25)
    if beat >= DROP:
        add(drums, hat(0.09, 0.3), b(beat + 0.5), 0.1, pan=-0.25)

# Build into the drop: riser plus an accelerating snare roll.
add(fx, riser(b(2)), b(4), 0.35)
for k, at in enumerate([4, 4.5, 5, 5.25, 5.5, 5.625, 5.75, 5.8125, 5.875]):
    add(fx, snare(180 + 18 * k), b(at), 0.2 + 0.06 * k, send=0.2)

add(fx, boom(), b(DROP), 0.7)
add(fx, boom(), b(14), 0.5)
for at in (DROP, 14, 20, 28, END):
    add(fx, crash(), b(at), 0.45)

# End card: land on F and let it ring.
add(chords, supersaw((53, 57, 60, 65), 2.4), b(END), 0.4, send=0.35)
add(bass, bass808(41, 1.6), b(END), 0.3)
add(drums, kick(), b(END), 0.65)
add(lead_bus, lead(77, 1.6), b(END), 0.55, send=0.4)
add(lead_bus, lead(81, 1.6), b(END), 0.3, send=0.4)

t = secs(DUR)

# Supersaw pumps under every kick after the drop.
duck = np.ones(N)
for beat in range(DROP, END + 1):
    k0 = b(beat)
    duck = np.minimum(duck, 1 - 0.6 * (t >= k0) * np.exp(-np.maximum(t - k0, 0) / 0.12))
chords *= duck[:, None]

music = drums + bass + chords + lead_bus + pingpong(lead_bus.mean(1)) * 0.6
music += reverb(verb_send) * 0.5

# Intro sounds stuck inside the feed (muffled), then opens up into the drop.
cut = np.full(N, 18000.0)
cut[t < 2.0] = 700
sweep = (t >= 2.0) & (t < 2.9375)
cut[sweep] = 700 * (9000 / 700) ** ((t[sweep] - 2.0) / 0.9375)
music = np.stack([svf(music[:, c], cut) for c in range(2)], 1)

mix = music + fx + reverb(fx * 0.25) * 0.4
# One 16th of silence right before the drop (5 ms ramps avoid clicks).
mix *= np.clip(np.maximum(2.9375 - t, t - 3.0) / 0.005, 0, 1)[:, None]
mix = np.tanh(1.2 * mix / np.max(np.abs(mix)) * 1.6)
mix *= np.minimum(1, (DUR - t) / 1.2)[:, None]

sig = mix / np.max(np.abs(mix)) * 0.89
with wave.open(str(OUT / "brag_music.wav"), "wb") as w:
    w.setnchannels(2)
    w.setsampwidth(2)
    w.setframerate(SR)
    w.writeframes((sig * 32767).astype("<i2").tobytes())
print("wrote", OUT / "brag_music.wav")
