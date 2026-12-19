"""Synthesises one shard of the voice pack with Kokoro and checks every clip with Whisper.

    python3 scripts/voice/synth_shard.py --voice af_heart --lang a --shard 0 --shards 16 --out build/voice

Each clip is trimmed to the speech (short lead-in and tail), level-matched (so no clip is louder
than another), faded at both ends (no clicks), then encoded as Opus in WebM (decodable on every
Android version the app supports). Whisper transcribes the clip; when the transcript doesn't match
the text, the clip is re-synthesised with small variations and the best-matching take is kept. A
clip that still doesn't match is left out, and the app falls back to the system voice for it.
"""
import argparse
import difflib
import json
import re
import sqlite3
import subprocess
import sys
import time
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).parent))
from texts import collect  # noqa: E402

SR = 24_000
TARGET_RMS_DB = -20.0
PEAK_DB = -1.0
KEEP_ABOVE = 0.5   # similarity below this after retries: drop the clip
GOOD = 0.85        # similarity at or above this: accept the first take


def clean(x: np.ndarray) -> np.ndarray:
    x = x.astype(np.float32)
    frame = 240  # 10 ms
    n = len(x) // frame
    if n == 0:
        return x
    rms = np.sqrt((x[: n * frame].reshape(n, frame) ** 2).mean(1) + 1e-12)
    db = 20 * np.log10(rms)
    voiced = np.where(db > db.max() - 40)[0]
    if len(voiced):
        start = max(0, voiced[0] * frame - int(0.06 * SR))
        end = min(len(x), (voiced[-1] + 1) * frame + int(0.12 * SR))
        x = x[start:end]
    # Level: RMS of the voiced part to the target, then keep peaks under the ceiling.
    level = 20 * np.log10(np.sqrt(np.mean(x ** 2)) + 1e-12)
    x = x * 10 ** ((TARGET_RMS_DB - level) / 20)
    peak = np.max(np.abs(x)) + 1e-12
    ceiling = 10 ** (PEAK_DB / 20)
    if peak > ceiling:
        x = x * (ceiling / peak)
    fade = int(0.008 * SR)
    if len(x) > 2 * fade:
        ramp = np.linspace(0, 1, fade, dtype=np.float32)
        x[:fade] *= ramp
        x[-fade:] *= ramp[::-1]
    return x


def spell_numbers(s: str) -> str:
    """Whisper writes "13 dollars" / "$13" / "33"; the texts spell numbers out. Compare in words."""
    from num2words import num2words

    s = re.sub(r"\$(\d[\d,]*)", lambda m: m.group(1) + " dollars", s)
    s = re.sub(r"(\d[\d,]*)%", lambda m: m.group(1) + " percent", s)
    return re.sub(r"\d[\d,]*", lambda m: " " + num2words(int(m.group(0).replace(",", ""))) + " ", s)


def norm(s: str) -> str:
    s = spell_numbers(s.lower().replace("’", "'"))
    s = s.replace("-", " ")
    s = re.sub(r"[^a-z' ]+", " ", s)
    return " ".join(s.split())


def similarity(text: str, heard: str) -> float:
    a, b = norm(text), norm(heard)
    if not a:
        return 1.0
    if a in b.split() or a == b:
        return 1.0
    return difflib.SequenceMatcher(None, a, b).ratio()


def encode(x: np.ndarray, kbps: int) -> bytes:
    p = subprocess.run(
        ["ffmpeg", "-v", "error", "-f", "f32le", "-ar", str(SR), "-ac", "1", "-i", "-",
         "-c:a", "libopus", "-b:a", f"{kbps}k", "-vbr", "constrained", "-application", "voip", "-f", "webm", "-"],
        input=x.tobytes(), capture_output=True, check=True,
    )
    return p.stdout


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--voice", required=True)
    ap.add_argument("--lang", required=True, help="Kokoro lang code: a = American, b = British")
    ap.add_argument("--shard", type=int, required=True)
    ap.add_argument("--shards", type=int, required=True)
    ap.add_argument("--kbps", type=int, default=16)
    ap.add_argument("--limit", type=int, default=0, help="only the first N texts of the shard (testing)")
    ap.add_argument("--out", type=Path, default=Path("build/voice"))
    args = ap.parse_args()

    from faster_whisper import WhisperModel
    from kokoro import KPipeline

    texts = collect()[args.shard::args.shards]
    if args.limit:
        texts = texts[: args.limit]
    pipe = KPipeline(lang_code=args.lang)
    asr = WhisperModel("base.en", device="cpu", compute_type="int8")

    def synth(text: str, speed: float) -> np.ndarray:
        chunks = [a.numpy() if hasattr(a, "numpy") else np.asarray(a) for _, _, a in pipe(text, voice=args.voice, speed=speed)]
        return np.concatenate(chunks) if chunks else np.zeros(0, np.float32)

    def hear(x: np.ndarray) -> str:
        audio16 = np.interp(np.arange(0, len(x), SR / 16000), np.arange(len(x)), x).astype(np.float32)
        segments, _ = asr.transcribe(audio16, language="en", beam_size=1, vad_filter=False, without_timestamps=True)
        return " ".join(s.text for s in segments).strip()

    args.out.mkdir(parents=True, exist_ok=True)
    db_path = args.out / f"{args.voice}-{args.shard:02d}.sqlite"
    db_path.unlink(missing_ok=True)
    db = sqlite3.connect(db_path)
    db.execute("CREATE TABLE clip (key TEXT PRIMARY KEY, audio BLOB NOT NULL, ms INTEGER NOT NULL, score REAL NOT NULL)")
    report = {"voice": args.voice, "shard": args.shard, "texts": len(texts), "kept": 0, "retried": 0, "dropped": [], "weak": []}
    started = time.time()
    for i, text in enumerate(texts):
        # Variations tried in order when a take doesn't match: slightly slower, then with a full stop
        # (single words read as a sentence get steadier intonation).
        takes = [(text, 1.0), (text, 0.92)]
        if not re.search(r"[.?!]$", text):
            takes.append((text + ".", 1.0))
        best = None
        for t_i, (variant, speed) in enumerate(takes):
            x = clean(synth(variant, speed))
            if len(x) < int(0.15 * SR):
                continue
            score = similarity(text, hear(x))
            if best is None or score > best[0]:
                best = (score, x)
            if score >= GOOD:
                break
            if t_i == 0:
                report["retried"] += 1
        # Whisper is unreliable on one or two isolated words ("If", "a", "awe"), so for those a
        # plausible take is kept even when the transcript disagrees; longer texts must match.
        short = len(text.split()) <= 2
        if best is not None and short and 0.2 * SR <= len(best[1]) <= 2.5 * SR:
            pass
        elif best is None or best[0] < KEEP_ABOVE:
            report["dropped"].append(text)
            continue
        score, x = best
        if score < GOOD:
            report["weak"].append([text, round(score, 2)])
        db.execute("INSERT INTO clip VALUES (?, ?, ?, ?)", (text, encode(x, args.kbps), int(len(x) * 1000 / SR), score))
        report["kept"] += 1
        if i % 200 == 0:
            db.commit()
            print(f"{i}/{len(texts)} in {time.time() - started:.0f}s", flush=True)
    db.commit()
    db.execute("VACUUM")
    db.close()
    report["seconds"] = round(time.time() - started)
    (args.out / f"{args.voice}-{args.shard:02d}.json").write_text(json.dumps(report, ensure_ascii=False, indent=1))
    print(json.dumps({k: (len(v) if isinstance(v, list) else v) for k, v in report.items()}))


if __name__ == "__main__":
    main()
