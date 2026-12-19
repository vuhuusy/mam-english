"""Renders the same short script with several Kokoro voices, so a voice can be picked by ear.

    python3 scripts/voice/audition.py --out build/audition

One MP3 per voice: six single words (the hard ones for Vietnamese learners), then three
sentences of rising length, each followed by a short pause.
"""
import argparse
import subprocess
from pathlib import Path

import numpy as np
import soundfile as sf
from kokoro import KPipeline

SR = 24_000
VOICES = {
    "us_female_heart": ("a", "af_heart"),
    "us_female_bella": ("a", "af_bella"),
    "us_male_michael": ("a", "am_michael"),
    "uk_female_emma": ("b", "bf_emma"),
    "uk_female_isabella": ("b", "bf_isabella"),
    "uk_male_george": ("b", "bm_george"),
}
SCRIPT = [
    "comfortable", "vegetable", "thought", "world", "beautiful", "schedule",
    "Can I borrow your ladder?",
    "I'd rather stay in tonight.",
    "Although the new library is further from the city centre, it has become more popular than the old one.",
]


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--out", type=Path, default=Path("build/audition"))
    args = ap.parse_args()
    args.out.mkdir(parents=True, exist_ok=True)
    pipes = {code: KPipeline(lang_code=code) for code in {c for c, _ in VOICES.values()}}
    for name, (code, voice) in VOICES.items():
        parts = []
        for line in SCRIPT:
            audio = np.concatenate([a.numpy() if hasattr(a, "numpy") else a for _, _, a in pipes[code](line, voice=voice, speed=1.0)])
            parts += [audio, np.zeros(int(0.7 * SR), dtype=np.float32)]
        wav = args.out / f"{name}.wav"
        sf.write(wav, np.concatenate(parts), SR)
        subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", str(wav), "-b:a", "96k", str(wav.with_suffix(".mp3"))], check=True)
        wav.unlink()
        print("rendered", name)


if __name__ == "__main__":
    main()
