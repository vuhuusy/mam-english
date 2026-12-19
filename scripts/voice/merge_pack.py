"""Merges voice-pack shards into one SQLite pack per voice and writes a QA summary.

    python3 scripts/voice/merge_pack.py --voice af_heart --accent us --version 1 --in build/voice --out build/pack
"""
import argparse
import glob
import hashlib
import json
import sqlite3
import time
from pathlib import Path

SCHEMA = 1


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--voice", required=True)
    ap.add_argument("--accent", required=True, choices=["us", "uk"])
    ap.add_argument("--version", type=int, required=True)
    ap.add_argument("--in", dest="src", type=Path, required=True)
    ap.add_argument("--out", type=Path, required=True)
    args = ap.parse_args()
    args.out.mkdir(parents=True, exist_ok=True)
    pack = args.out / f"mam-voice-{args.accent}-v{args.version}.sqlite"
    pack.unlink(missing_ok=True)
    db = sqlite3.connect(pack)
    db.executescript("""
        PRAGMA page_size = 1024;  -- clips are ~3 KB: small pages waste far less space on overflow
        CREATE TABLE meta (k TEXT PRIMARY KEY, v TEXT NOT NULL);
        CREATE TABLE clip (key TEXT PRIMARY KEY, key_lc TEXT NOT NULL, audio BLOB NOT NULL, ms INTEGER NOT NULL);
    """)
    reports = []
    for shard in sorted(glob.glob(str(args.src / f"**/{args.voice}-*.sqlite"), recursive=True)):
        db.execute("ATTACH DATABASE ? AS s", (shard,))
        db.execute("INSERT OR IGNORE INTO clip SELECT key, lower(key), audio, ms FROM s.clip")
        db.commit()
        db.execute("DETACH DATABASE s")
        rep = Path(shard).with_suffix(".json")
        if rep.exists():
            reports.append(json.loads(rep.read_text()))
    db.execute("CREATE INDEX clip_lc ON clip(key_lc)")
    count, ms, size = db.execute("SELECT count(*), sum(ms), sum(length(audio)) FROM clip").fetchone()
    meta = {"schema": SCHEMA, "version": args.version, "voice": args.voice, "accent": args.accent,
            "codec": "opus/webm", "count": count, "audio_seconds": round((ms or 0) / 1000), "built_at": int(time.time())}
    db.executemany("INSERT INTO meta VALUES (?, ?)", [(k, str(v)) for k, v in meta.items()])
    db.commit()
    db.execute("VACUUM")
    db.close()
    sha = hashlib.sha256(pack.read_bytes()).hexdigest()
    summary = {
        **meta, "bytes": pack.stat().st_size, "audio_bytes": size, "sha256": sha,
        "texts": sum(r["texts"] for r in reports), "retried": sum(r["retried"] for r in reports),
        "dropped": sorted(t for r in reports for t in r["dropped"]),
        "weak": sorted((t for r in reports for t in r["weak"]), key=lambda w: w[1])[:300],
        "synth_seconds": sum(r.get("seconds", 0) for r in reports),
    }
    (args.out / f"mam-voice-{args.accent}-v{args.version}.report.json").write_text(json.dumps(summary, ensure_ascii=False, indent=1))
    print(json.dumps({k: (len(v) if isinstance(v, list) else v) for k, v in summary.items()}, indent=1))


if __name__ == "__main__":
    main()
