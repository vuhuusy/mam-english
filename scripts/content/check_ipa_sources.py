"""Cross-checks lesson transcriptions against Wiktionary (via the offline dictionary pack).

Not part of CI (the pack is ~120 MB): run locally after editing lessons and review the report.
    python3 scripts/content/check_ipa_sources.py --pack /path/to/mam-dict-v2.sqlite
"""
import argparse
import sqlite3
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
from ipa import PHONEMES  # noqa: E402
from ipa_lessons import CONTRASTS, LESSONS  # noqa: E402
from ipa_normalize import normalize  # noqa: E402
from ipa_text import tokens  # noqa: E402

SYMBOLS = [p[0] for p in PHONEMES]


def loose(t: list[str]) -> list[str]:
    # i/iː in unstressed syllables and r-coloured schwa variants are transcription choices, not errors.
    return [{"i": "iː", "ɚ": "ər"}.get(x, x) for x in t]


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--pack", required=True)
    db = sqlite3.connect(ap.parse_args().pack)
    items = [(w.replace("[", "").replace("]", ""), ipa) for les in LESSONS.values() for w, ipa, _ in les["ex"]]
    items += [(w, i) for c in CONTRASTS for wa, ia, wb, ib in c[5] for w, i in ((wa, ia), (wb, ib))]
    seen, bad, missing = set(), 0, 0
    for word, ipa in items:
        if word in seen:
            continue
        seen.add(word)
        row = db.execute("SELECT ipa_us FROM headword WHERE lc = ? AND ipa_us IS NOT NULL LIMIT 1", (word.lower(),)).fetchone()
        if not row:
            missing += 1
            print(f"?  {word:12} {ipa:18} (no US IPA in pack)")
            continue
        ref = normalize(row[0])
        if loose(tokens(ipa, SYMBOLS)) != loose(tokens(ref, SYMBOLS)):
            bad += 1
            print(f"≠  {word:12} {ipa:18} wiktionary {row[0]:20} → {ref}")
    print(f"\n{len(seen)} words, {bad} differ, {missing} without reference")


if __name__ == "__main__":
    main()
