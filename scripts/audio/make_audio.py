#!/usr/bin/env python3
"""Synthesises the app's background music loops and sound effects.

Everything is generated from scratch here (no samples), so the audio is original work under the
project's GPL-3.0-or-later licence and can be regenerated or tweaked reproducibly:

    python3 scripts/audio/make_audio.py --out app/src/main/res/raw

Needs numpy, scipy, pyloudnorm and an ffmpeg with libvorbis. Music loops are rendered with their reverb tail
folded back onto the start, so `MediaPlayer.isLooping` repeats them without a seam.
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
MUSIC_LUFS = -24.0  # speaker-band loudness every music track is matched to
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

def piano(f: float, dur: float, vel: float = 0.6) -> np.ndarray:
    """Additive piano-ish tone: slightly stretched partials, higher ones decaying faster."""
    t = t_axis(dur + 1.5)
    out = np.zeros_like(t)
    for k in range(1, 9):
        fk = f * k * (1 + 0.0004 * k * k)
        if fk > SR / 2.2:
            break
        amp = vel / (k ** 1.3)
        out += amp * np.sin(2 * np.pi * fk * t) * np.exp(-t * (1.2 + 0.9 * k) * (f / 440) ** 0.3)
    out *= np.minimum(1, t / 0.004)
    release = np.clip((dur + 1.5 - t) / 0.4, 0, 1)  # damper
    return out * release * 0.35


def epiano(f: float, dur: float, vel: float = 0.5) -> np.ndarray:
    """Rhodes-like FM tone (1:1 ratio, decaying modulation index, a touch of tremolo)."""
    t = t_axis(dur + 0.8)
    index = 1.8 * vel * np.exp(-t * 3.0)
    mod = np.sin(2 * np.pi * f * t)
    tone = np.sin(2 * np.pi * f * t + index * mod)
    tone += 0.15 * np.sin(2 * np.pi * 2 * f * t) * np.exp(-t * 6)  # tine "bark"
    env = adsr(len(t), 0.005, 0.6, 0.45, 0.6) * np.exp(-t * 0.5)
    trem = 1 + 0.08 * np.sin(2 * np.pi * 4.5 * t)
    return tone * env * trem * vel * 0.4


def pad(f: float, dur: float, vel: float = 0.3) -> np.ndarray:
    """Warm pad: detuned band-limited saws through a low-pass, slow attack."""
    t = t_axis(dur)
    out = np.zeros_like(t)
    for detune in (-0.006, 0.0, 0.0065):
        fd = f * (1 + detune)
        phase = RNG.uniform(0, 2 * np.pi)
        for k in range(1, 12):
            if fd * k > 5000:
                break
            out += np.sin(2 * np.pi * fd * k * t + phase * k) / k
    b, a = signal.butter(2, 1400 / (SR / 2))
    out = signal.lfilter(b, a, out)
    return out * adsr(len(t), min(1.5, dur / 3), 0.5, 0.8, min(2.0, dur / 3)) * vel * 0.12


def bell(f: float, dur: float = 3.0, vel: float = 0.4) -> np.ndarray:
    """Soft FM bell (inharmonic 3.5 ratio)."""
    t = t_axis(dur)
    index = 2.5 * np.exp(-t * 2.5)
    tone = np.sin(2 * np.pi * f * t + index * np.sin(2 * np.pi * 3.5 * f * t))
    return tone * np.exp(-t * 1.6) * np.minimum(1, t / 0.002) * vel * 0.3


def kick(vel: float = 0.8) -> np.ndarray:
    t = t_axis(0.45)
    freq = 45 + 70 * np.exp(-t * 30)
    phase = 2 * np.pi * np.cumsum(freq) / SR
    return np.sin(phase) * np.exp(-t * 9) * vel * 0.9


def snare(vel: float = 0.5) -> np.ndarray:
    t = t_axis(0.3)
    noise = RNG.standard_normal(len(t))
    b, a = signal.butter(2, [1500 / (SR / 2), 7000 / (SR / 2)], btype="band")
    body = 0.4 * np.sin(2 * np.pi * 185 * t) * np.exp(-t * 25)
    return (signal.lfilter(b, a, noise) * np.exp(-t * 22) + body) * vel * 0.3


def hat(vel: float = 0.25) -> np.ndarray:
    t = t_axis(0.08)
    noise = RNG.standard_normal(len(t))
    b, a = signal.butter(2, 8000 / (SR / 2), btype="high")
    return signal.lfilter(b, a, noise) * np.exp(-t * 70) * vel * 0.22


# ----------------------------------------------------------------------------------------- mixing

class Track:
    """Stereo buffer with a loop length; content past the end is folded back to the start."""

    def __init__(self, seconds: float):
        self.n = int(seconds * SR)
        self.buf = np.zeros((2, self.n + 6 * SR))

    def add(self, sound: np.ndarray, at: float, pan: float = 0.0, gain: float = 1.0):
        start = int(at * SR)
        end = min(start + len(sound), self.buf.shape[1])
        seg = sound[: end - start] * gain
        left, right = np.cos((pan + 1) * np.pi / 4), np.sin((pan + 1) * np.pi / 4)
        self.buf[0, start:end] += seg * left * 1.414
        self.buf[1, start:end] += seg * right * 1.414

    def render(self, reverb: float, lowpass: float | None = None) -> np.ndarray:
        wet = np.stack([schroeder(self.buf[0], 0), schroeder(self.buf[1], 1)])
        out = self.buf + reverb * wet
        if lowpass:
            b, a = signal.butter(2, lowpass / (SR / 2))
            out = signal.lfilter(b, a, out, axis=1)
        loop = out[:, : self.n].copy()
        tail = out[:, self.n:]
        loop[:, : tail.shape[1]] += tail[:, : self.n]  # wrap the tail for a seamless loop
        return loop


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


def chord(names: str) -> list[float]:
    return [hz(n) for n in names.split()]


# ----------------------------------------------------------------------------------------- music

def lofi() -> np.ndarray:
    """'Học nhẹ nhàng': 78 BPM lo-fi — Rhodes chords, soft drums, bass, vinyl crackle."""
    bpm = 78
    beat = 60 / bpm
    bars = 16
    tr = Track(bars * 4 * beat)
    # Rootless voicings above ~200 Hz: the bass carries the roots, and small speakers keep the chords.
    prog = [chord("A3 C4 E4 G4"), chord("G3 B3 D4 E4"), chord("A3 C4 D4 F4"), chord("G3 C4 E4 B4")]
    bass = [hz("F2"), hz("E2"), hz("D2"), hz("C2")]
    melody = ["A4", "C5", "E5", "D5", "C5", "B4", "G4", "A4", "F4", "A4", "C5", "B4", "G4", "E4", "G4", "A4"]
    for bar in range(bars):
        t0 = bar * 4 * beat
        ch = prog[bar % 4]
        swing = 0.06 * beat
        for i, f in enumerate(ch):
            tr.add(epiano(f, 2.2 * beat, 0.45), t0 + i * 0.012, pan=-0.3 + 0.2 * i)
        for i, f in enumerate(ch):
            tr.add(epiano(f, 1.2 * beat, 0.3), t0 + 2.5 * beat + swing + i * 0.01, pan=-0.3 + 0.2 * i)
        tr.add(piano(bass[bar % 4], 3.5 * beat, 0.7), t0, gain=0.4)
        # Drums: kick 1 & 3+, snare 2 & 4, swung eighth hats; light from bar 2 so the loop breathes.
        if bar >= 1:
            tr.add(kick(0.4), t0)
            tr.add(kick(0.25), t0 + 2.5 * beat + swing)
            tr.add(snare(0.45), t0 + beat, pan=0.1)
            tr.add(snare(0.5), t0 + 3 * beat, pan=0.1)
            for e in range(8):
                tr.add(hat(0.22 if e % 2 == 0 else 0.14), t0 + e * beat / 2 + (swing if e % 2 else 0), pan=0.4)
        if 8 <= bar < 16:  # a gentle melody in the second half
            for i in range(2):
                note = melody[((bar - 8) * 2 + i) % len(melody)]
                tr.add(bell(hz(note), 2.5, 0.35), t0 + i * 2 * beat + (beat if i else 0), pan=0.25)
    # Vinyl crackle: sparse random clicks plus quiet hiss.
    n = tr.buf.shape[1]
    clicks = (RNG.random(n) < 0.0004) * RNG.standard_normal(n) * 0.15
    hiss = RNG.standard_normal(n) * 0.004
    b, a = signal.butter(1, 3000 / (SR / 2), btype="high")
    noise = signal.lfilter(b, a, clicks + hiss)
    tr.buf += np.stack([noise, np.roll(noise, 300)])
    return tr.render(reverb=0.35, lowpass=5000)


def calm_piano() -> np.ndarray:
    """'Piano thư giãn': 68 BPM arpeggiated piano, C – G/B – Am – F, with a simple top line."""
    bpm = 68
    beat = 60 / bpm
    bars = 16
    tr = Track(bars * 4 * beat)
    prog = [
        ("C3", "C4 E4 G4 C5"), ("B2", "B3 D4 G4 B4"), ("A2", "A3 C4 E4 A4"), ("F2", "F3 A3 C4 F4"),
        ("C3", "C4 E4 G4 C5"), ("E2", "B3 E4 G4 B4"), ("F2", "A3 C4 F4 A4"), ("G2", "B3 D4 G4 B4"),
    ]
    top = ["E5", "D5", "C5", "A4", "G4", "B4", "C5", "D5"]
    pattern = [0, 1, 2, 3, 2, 1, 2, 3]
    for bar in range(bars):
        t0 = bar * 4 * beat
        bass, upper = prog[bar % len(prog)]
        notes = chord(upper)
        tr.add(piano(hz(bass), 4 * beat, 0.55), t0, pan=-0.2)
        tr.add(piano(hz(bass) * 2, 4 * beat, 0.25), t0 + 0.01, pan=-0.2)
        for i, idx in enumerate(pattern):
            vel = 0.32 if i % 2 == 0 else 0.24
            tr.add(piano(notes[idx], beat, vel), t0 + i * beat / 2 + RNG.uniform(0, 0.012), pan=-0.1 + 0.08 * idx)
        if bar >= 8:
            tr.add(piano(hz(top[bar % len(top)]), 3 * beat, 0.42), t0 + 0.02, pan=0.15)
    return tr.render(reverb=0.55, lowpass=9000)


def ambient() -> np.ndarray:
    """'Mưa và không gian': slow pads, scattered bells and soft rain-like noise."""
    seconds = 64.0
    tr = Track(seconds)
    chords = [chord("D3 A3 E4 F#4"), chord("B2 F#3 D4 A4"), chord("G2 D3 B3 F#4"), chord("A2 E3 C#4 E4")]
    seg = seconds / len(chords)
    for i, ch in enumerate(chords):
        for j, f in enumerate(ch):
            tr.add(pad(f, seg + 3.0, 0.3), i * seg, pan=-0.5 + j * 0.33)
    scale = [hz(n) for n in ["F#5", "A5", "B5", "D6", "E6", "F#5", "A5", "E5"]]
    at = 1.0
    while at < seconds - 1:
        tr.add(bell(float(RNG.choice(scale)), 4.0, RNG.uniform(0.15, 0.3)), at, pan=RNG.uniform(-0.7, 0.7))
        at += RNG.uniform(2.0, 4.5)
    # Rain: pink-ish noise with a slow swell, plus occasional droplets.
    n = tr.buf.shape[1]
    white = RNG.standard_normal((2, n))
    b, a = signal.butter(2, [400 / (SR / 2), 6000 / (SR / 2)], btype="band")
    rain = signal.lfilter(b, a, white, axis=1) * 0.008
    drops = (RNG.random((2, n)) < 0.0006) * RNG.standard_normal((2, n)) * 0.08
    b2, a2 = signal.butter(2, [2000 / (SR / 2), 9000 / (SR / 2)], btype="band")
    tr.buf += rain + signal.lfilter(b2, a2, drops, axis=1)
    return tr.render(reverb=0.6, lowpass=8000)


# ----------------------------------------------------------------------------------------- effects

def sfx_correct() -> np.ndarray:
    out = np.zeros(int(0.9 * SR))
    for i, n in enumerate(["E6", "A6"]):
        s = bell(hz(n), 0.8, 0.9) + 0.4 * piano(hz(n), 0.25, 0.5)[: int(0.8 * SR)]
        start = int(i * 0.09 * SR)
        out[start:start + len(s)] += s[: len(out) - start]
    return out


def sfx_wrong() -> np.ndarray:
    out = np.zeros(int(0.6 * SR))
    for i, n in enumerate(["E3", "C3"]):
        t = t_axis(0.3)
        s = np.sin(2 * np.pi * hz(n) * t) * np.exp(-t * 10) * np.minimum(1, t / 0.005)
        s += 0.3 * np.sin(2 * np.pi * 2 * hz(n) * t) * np.exp(-t * 14)
        start = int(i * 0.13 * SR)
        out[start:start + len(s)] += s * 0.45
    return out


def sfx_complete() -> np.ndarray:
    out = np.zeros(int(2.4 * SR))
    for i, n in enumerate(["C5", "E5", "G5", "C6"]):
        s = piano(hz(n), 1.6 - i * 0.2, 0.7)[: int(2.0 * SR)]
        b = bell(hz(n) * 2, 1.5, 0.35)
        s[: len(b)] += b
        start = int(i * 0.11 * SR)
        end = min(len(out), start + len(s))
        out[start:end] += s[: end - start]
    return out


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


def _envelope(x: np.ndarray, attack: float, release: float) -> np.ndarray:
    """Peak-following envelope with separate attack/release times (seconds), max over channels."""
    level = np.max(np.abs(np.atleast_2d(x)), axis=0)
    ga, gr = np.exp(-1 / (attack * SR)), np.exp(-1 / (release * SR))
    env = np.empty_like(level)
    e = 0.0
    for i, v in enumerate(level):  # ~3M samples: fine in a build script
        e = ga * e + (1 - ga) * v if v > e else gr * e + (1 - gr) * v
        env[i] = e
    return env


def compress(x: np.ndarray, threshold_db: float, ratio: float) -> np.ndarray:
    """Gentle bus compressor: evens out quiet intros vs. busy sections inside a track."""
    env = _envelope(x, attack=0.03, release=0.4)
    env_db = 20 * np.log10(np.maximum(env, 1e-6))
    over = np.maximum(env_db - threshold_db, 0)
    gain = 10 ** (-over * (1 - 1 / ratio) / 20)
    return x * gain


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


def master(x: np.ndarray, target_lufs: float, music: bool) -> np.ndarray:
    """Compress (music only), match speaker-band loudness to target, then limit peaks."""
    # Loops are processed circularly (the tail is prepended as context and cut off again), so the
    # compressor and limiter are in the same state at both ends and the loop point stays seamless.
    pre = 2 * SR if music else 0

    def circular(fn, y):
        if not pre:
            return fn(y)
        return fn(np.concatenate([y[..., -pre:], y], axis=-1))[..., pre:]

    if music:
        x = x / (np.max(np.abs(x)) or 1.0)
        x = circular(lambda y: compress(y, threshold_db=-18, ratio=2.5), x)
    for _ in range(3):  # limiting lowers loudness slightly; converge in a few passes
        gain = 10 ** ((target_lufs - loudness(x)) / 20)
        x = circular(limit, x * gain)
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
    music = {"music_lofi.ogg": lofi, "music_piano.ogg": calm_piano, "music_ambient.ogg": ambient}
    for name, make in music.items():
        x = master(make(), MUSIC_LUFS, music=True)
        write_ogg(x, args.out / name, quality=3)
        print(f"  speaker {loudness(x):.1f} LUFS, full-band {loudness(x, speaker=False):.1f} LUFS")
    effects = {"sfx_correct.ogg": (sfx_correct, -20.0), "sfx_wrong.ogg": (sfx_wrong, -21.0), "sfx_complete.ogg": (sfx_complete, -20.0)}
    for name, (make, target) in effects.items():
        write_ogg(master(make(), target, music=False), args.out / name, quality=4, fade_edges=True)

if __name__ == "__main__":
    main()
