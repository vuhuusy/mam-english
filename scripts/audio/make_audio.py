#!/usr/bin/env python3
"""Synthesises the app's answer and completion sounds.

Everything is generated from scratch here (no samples), so the audio is original work under the
project's GPL-3.0-or-later licence and can be regenerated or tweaked reproducibly:

    python3 scripts/audio/make_audio.py --out app/src/main/res/raw

Needs numpy, scipy, pyloudnorm and an ffmpeg with libvorbis.

Design: one warm mallet timbre (marimba-like) for every sound, so they read as one family.
Correct rises by a fourth (dominant -> tonic, "resolved"); wrong is a soft, muted fall that stays
in the 300-1500 Hz band a phone speaker reproduces, so it is clear without being harsh; complete is
a quick arpeggio that settles on a shimmering major chord.
"""
from __future__ import annotations

import argparse
import shutil
import subprocess
import tempfile
import wave
from pathlib import Path

import numpy as np
from scipy import signal

SR = 44100
RNG = np.random.default_rng(20261218)  # fixed seed: identical output on every run

NOTE = {n: i for i, n in enumerate(["C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B"])}


def hz(name: str) -> float:
    """'A4' -> 440.0, 'C#5' -> 554.4."""
    pitch, octave = name[:-1], int(name[-1])
    return 440.0 * 2 ** ((NOTE[pitch] + 12 * (octave + 1) - 69) / 12)


def t_axis(seconds: float) -> np.ndarray:
    return np.arange(int(seconds * SR)) / SR


def adsr(n: int, a: float, d: float, s: float, r: float) -> np.ndarray:
    """Attack/decay/sustain-level/release envelope for n samples (times in seconds)."""
    a_n, d_n, r_n = int(a * SR), int(d * SR), int(r * SR)
    s_n = max(0, n - a_n - d_n - r_n)
    env = np.concatenate([
        np.linspace(0, 1, a_n, endpoint=False),
        np.linspace(1, s, d_n, endpoint=False),
        np.full(s_n, s),
        np.linspace(s, 0, r_n),
    ])
    return np.pad(env, (0, max(0, n - len(env))))[:n]


# ----------------------------------------------------------------------------------------- voices

def mallet(f: float, dur: float = 0.6, vel: float = 0.8, bright: float = 1.0) -> np.ndarray:
    """Marimba-like bar: strong fundamental, the bar's inharmonic 3.93x and 9.54x modes decaying
    fast, and a short felt-mallet thump. Warm rather than shrill, even at high pitches."""
    t = t_axis(dur)
    out = np.sin(2 * np.pi * f * t) * np.exp(-t * (5.0 + f / 400))
    out += 0.32 * bright * np.sin(2 * np.pi * 3.932 * f * t) * np.exp(-t * (28 + f / 60))
    out += 0.08 * bright * np.sin(2 * np.pi * 9.538 * f * t) * np.exp(-t * 70)
    noise = RNG.standard_normal(int(0.012 * SR))
    lo, hi = min(1.5 * f, SR / 2.5), min(4 * f, SR / 2.2)
    b, a = signal.butter(2, [lo / (SR / 2), hi / (SR / 2)], btype="band")
    thump = signal.lfilter(b, a, noise) * np.exp(-np.arange(len(noise)) / SR * 400) * 0.25
    out[: len(thump)] += thump
    return out * np.minimum(1, t / 0.0015) * vel


def glass(f: float, dur: float = 1.2, vel: float = 0.25) -> np.ndarray:
    """Soft sine shimmer with a slow beat between two close partials; used for sparkle."""
    t = t_axis(dur)
    tone = np.sin(2 * np.pi * f * t) + 0.6 * np.sin(2 * np.pi * f * 1.003 * t)
    return tone * np.exp(-t * 3.2) * np.minimum(1, t / 0.01) * vel


def muted(f: float, dur: float = 0.35, glide_cents: float = 0.0, vel: float = 0.8) -> np.ndarray:
    """Rounded, muted tone (odd harmonics, low-passed) with an optional downward pitch glide."""
    t = t_axis(dur)
    cents = -glide_cents * (1 - np.exp(-t * 12))
    freq = f * 2 ** (cents / 1200)
    phase = 2 * np.pi * np.cumsum(freq) / SR
    tone = np.sin(phase) + 0.30 * np.sin(3 * phase) + 0.12 * np.sin(5 * phase)
    b, a = signal.butter(2, 1800 / (SR / 2))
    tone = signal.lfilter(b, a, tone)
    return tone * np.exp(-t * 9) * np.minimum(1, t / 0.004) * vel


def mix(length: float, parts: list[tuple[float, np.ndarray]]) -> np.ndarray:
    out = np.zeros(int(length * SR))
    for at, sound in parts:
        start = int(at * SR)
        end = min(len(out), start + len(sound))
        out[start:end] += sound[: end - start]
    return out


def room(x: np.ndarray, wet: float) -> np.ndarray:
    """A little space (short Schroeder reverb), so the sounds don't feel dry and clicky."""
    return x + wet * schroeder(x, 0)


# ----------------------------------------------------------------------------------------- effects

def sfx_correct() -> np.ndarray:
    """G5 -> C6, quick and bright: a resolved, positive 'ding-ding'."""
    x = mix(0.75, [
        (0.000, mallet(hz("G5"), 0.6, 0.75)),
        (0.085, mallet(hz("C6"), 0.65, 0.95)),
        (0.085, glass(hz("C7"), 0.6, 0.08)),
    ])
    return room(x, 0.12)


def sfx_wrong() -> np.ndarray:
    """E4 -> C4 in a muted timbre, second note sagging slightly: 'not quite', never a buzzer."""
    x = mix(0.55, [
        (0.000, muted(hz("E4"), 0.30, vel=0.7)),
        (0.120, muted(hz("C4"), 0.40, glide_cents=40, vel=0.8)),
    ])
    return room(x, 0.08)


def sfx_complete() -> np.ndarray:
    """C5 E5 G5 C6 E6 rising, then a shimmering C-major chord to finish."""
    notes = ["C5", "E5", "G5", "C6", "E6"]
    parts = [(i * 0.075, mallet(hz(n), 0.8, 0.7 + 0.05 * i)) for i, n in enumerate(notes)]
    end = len(notes) * 0.075
    parts += [(end, glass(hz(n), 1.3, 0.12)) for n in ("C6", "E6", "G6")]
    parts += [(end, mallet(hz("C6"), 1.0, 0.6, bright=0.6))]
    return room(mix(1.9, parts), 0.2)


# ----------------------------------------------------------------------------------------- reverb

def _comb(x: np.ndarray, d: int, g: float) -> np.ndarray:
    """y[n] = x[n] + g*y[n-d], processed in blocks of d samples (an IIR filter with a d-tap
    denominator would cost O(n*d) in lfilter)."""
    n = len(x)
    blocks = -(-n // d)
    xb = np.pad(x, (0, blocks * d - n)).reshape(blocks, d)
    yb = np.empty_like(xb)
    prev = np.zeros(d)
    for k in range(blocks):
        prev = xb[k] + g * prev
        yb[k] = prev
    return yb.reshape(-1)[:n]


def _allpass(x: np.ndarray, d: int, g: float) -> np.ndarray:
    """y[n] = -g*x[n] + x[n-d] + g*y[n-d], block-wise like _comb."""
    n = len(x)
    blocks = -(-n // d)
    xb = np.pad(x, (0, blocks * d - n)).reshape(blocks, d)
    yb = np.empty_like(xb)
    prev_x = np.zeros(d)
    prev_y = np.zeros(d)
    for k in range(blocks):
        prev_y = -g * xb[k] + prev_x + g * prev_y
        prev_x = xb[k]
        yb[k] = prev_y
    return yb.reshape(-1)[:n]


def schroeder(x: np.ndarray, channel: int) -> np.ndarray:
    """Classic Schroeder reverb: 4 parallel combs + 2 series all-passes (stereo via offsets)."""
    spread = 23 * channel
    y = np.zeros_like(x)
    for delay_ms, g in ((29.7, 0.80), (37.1, 0.78), (41.1, 0.76), (43.7, 0.74)):
        y += _comb(x, int(delay_ms * SR / 1000) + spread, g)
    for delay_ms, g in ((5.0, 0.7), (1.7, 0.7)):
        y = _allpass(y, int(delay_ms * SR / 1000) + spread // 4, g)
    return y * 0.25


# ----------------------------------------------------------------------------------------- output

def _speaker_band(x: np.ndarray) -> np.ndarray:
    """Roughly what a phone speaker reproduces: little below ~250 Hz. Most learners listen this way,
    so tracks are levelled on this band; full-band loudness is checked too (headphones)."""
    b, a = signal.butter(4, 250 / (SR / 2), btype="high")
    return signal.lfilter(b, a, x, axis=-1)


def loudness(x: np.ndarray, speaker: bool = True) -> float:
    """Integrated loudness (ITU-R BS.1770, LUFS) of mono (n,) or stereo (2, n) audio."""
    import pyloudnorm  # imported lazily: only needed when rendering

    data = _speaker_band(x) if speaker else x
    return pyloudnorm.Meter(SR).integrated_loudness(np.atleast_2d(data).T)


def limit(x: np.ndarray, ceiling_db: float = -1.5) -> np.ndarray:
    """Look-ahead brickwall limiter so loudness matching never clips (kick drums, bells)."""
    ceiling = 10 ** (ceiling_db / 20)
    level = np.max(np.abs(np.atleast_2d(x)), axis=0)
    gain = np.minimum(1.0, ceiling / np.maximum(level, 1e-9))
    win = int(0.005 * SR)
    from scipy.ndimage import minimum_filter1d, uniform_filter1d

    gain = minimum_filter1d(gain, size=2 * win + 1)
    gain = uniform_filter1d(gain, size=win)  # smooth, still <= required gain within the window
    gain = np.minimum(gain, ceiling / np.maximum(level, 1e-9))
    return x * gain


def master(x: np.ndarray, target_lufs: float) -> np.ndarray:
    """Match speaker-band loudness to target, then limit peaks."""
    for _ in range(3):  # limiting lowers loudness slightly; converge in a few passes
        gain = 10 ** ((target_lufs - loudness(x)) / 20)
        x = limit(x * gain)
        if abs(loudness(x) - target_lufs) < 0.2:
            break
    return x


def write_ogg(x: np.ndarray, path: Path, quality: int, fade_edges: bool = False):
    """x: mono (n,) or stereo (2, n) float in [-1, 1]."""
    data = x if x.ndim == 2 else x[None, :]
    if fade_edges:  # one-shots only: avoid clicks at start/end
        fade = min(200, data.shape[1] // 4)
        data = data.copy()
        data[:, :fade] *= np.linspace(0, 1, fade)
        data[:, -fade:] *= np.linspace(1, 0, fade)
    pcm = (np.clip(data, -1, 1) * 32767).astype("<i2").T.copy()
    with tempfile.TemporaryDirectory() as tmp:
        wav = Path(tmp) / "a.wav"
        with wave.open(str(wav), "wb") as w:
            w.setnchannels(data.shape[0])
            w.setsampwidth(2)
            w.setframerate(SR)
            w.writeframes(pcm.tobytes())
        subprocess.run(
            ["ffmpeg", "-loglevel", "error", "-y", "-i", str(wav), "-c:a", "libvorbis", "-q:a", str(quality),
             "-map_metadata", "-1", str(path)],
            check=True,
        )
    print(f"{path.name}: {data.shape[1] / SR:.1f}s, {path.stat().st_size / 1024:.0f} KB")


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--out", type=Path, default=Path("app/src/main/res/raw"))
    args = ap.parse_args()
    if not shutil.which("ffmpeg"):
        raise SystemExit("ffmpeg with libvorbis is required")
    args.out.mkdir(parents=True, exist_ok=True)
    # Speaker-band loudness targets: correct and complete equal; wrong a little softer.
    effects = {"sfx_correct.ogg": (sfx_correct, -18.0), "sfx_wrong.ogg": (sfx_wrong, -20.0), "sfx_complete.ogg": (sfx_complete, -18.0)}
    for name, (make, target) in effects.items():
        x = master(make(), target)
        write_ogg(x, args.out / name, quality=5, fade_edges=True)
        print(f"  speaker {loudness(x):.1f} LUFS, full-band {loudness(x, speaker=False):.1f} LUFS, peak {20 * np.log10(np.max(np.abs(x))):.1f} dBFS")


if __name__ == "__main__":
    main()
