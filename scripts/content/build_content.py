"""Builds app/src/main/assets/content/{curriculum,ipa}.json from the Python sources and validates them.

Run from the repo root:  python3 scripts/content/build_content.py
Fails (non-zero exit) on any integrity problem, so it can run in CI before the Gradle build.
"""
import json
import re
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
from course import UNITS  # noqa: E402
from ipa import MINIMAL_PAIRS, PHONEMES  # noqa: E402
from words import TOPICS  # noqa: E402

OUT = Path("app/src/main/assets/content")
errors: list[str] = []


def slug(text: str) -> str:
    return re.sub(r"[^a-z0-9]+", "-", text.lower()).strip("-")


# ---- words ----------------------------------------------------------------
words = []
for topic, entries in TOPICS.items():
    if len(entries) != 6:
        errors.append(f"topic {topic}: expected 6 words, got {len(entries)}")
    for text, ipa, pos, vi, en, ex_en, ex_vi in entries:
        words.append({
            "id": f"{topic}.{slug(text)}",
            "text": text,
            "ipa": ipa,
            "pos": pos,
            "meaning": {"vi": vi, "en": en},
            "example": {"en": ex_en, "vi": ex_vi},
            "topic": topic,
        })

ids = [w["id"] for w in words]
dupes = {i for i in ids if ids.count(i) > 1}
if dupes:
    errors.append(f"duplicate word ids: {dupes}")
texts = [w["text"].lower() for w in words]
dupe_texts = {t for t in texts if texts.count(t) > 1}
if dupe_texts:
    errors.append(f"duplicate headwords: {dupe_texts}")

for w in words:
    if not (w["ipa"].startswith("/") and w["ipa"].endswith("/")):
        errors.append(f"{w['id']}: IPA must be wrapped in slashes")
    # The example must actually use the word (or an inflected form) so context reinforces it.
    stem = w["text"].lower()[:max(3, len(w["text"]) - 2)]
    if stem not in w["example"]["en"].lower():
        errors.append(f"{w['id']}: example does not contain the word: {w['example']['en']}")

# ---- course -----------------------------------------------------------------
units = []
used_topics = []
for u in UNITS:
    lessons = []
    for lesson_id, topic, title, pattern in u["lessons"]:
        if topic not in TOPICS:
            errors.append(f"{lesson_id}: unknown topic {topic}")
            continue
        used_topics.append(topic)
        lessons.append({
            "id": lesson_id,
            "title": title,
            "wordIds": [w["id"] for w in words if w["topic"] == topic],
            "pattern": pattern,
        })
    units.append({k: u[k] for k in ("id", "title", "description", "emoji")} | {"lessons": lessons})

if sorted(used_topics) != sorted(TOPICS):
    errors.append(f"topics not used exactly once: {set(TOPICS) ^ set(used_topics)}")

lesson_ids = [l["id"] for u in units for l in u["lessons"]]
if len(set(lesson_ids)) != len(lesson_ids):
    errors.append("duplicate lesson ids")

# ---- IPA ----------------------------------------------------------------------
symbols = [p[0] for p in PHONEMES]
if len(set(symbols)) != len(symbols):
    errors.append("duplicate phoneme symbols")

# Every transcription must be fully covered by chart symbols (longest match first),
# ignoring stress marks and syllable dots. r-coloured vowels are written as vowel + r.
ordered = sorted(symbols, key=len, reverse=True)


def uncovered(ipa: str) -> str:
    s = ipa.strip("/").replace("ˈ", "").replace("ˌ", "").replace(".", "")
    rest = ""
    i = 0
    while i < len(s):
        for sym in ordered:
            if s.startswith(sym, i):
                i += len(sym)
                break
        else:
            rest += s[i]
            i += 1
    return rest


for w in words:
    if (left := uncovered(w["ipa"])):
        errors.append(f"{w['id']} {w['ipa']}: symbols not in chart: {left!r}")
for a, b, ia, ib, _ in MINIMAL_PAIRS:
    for word, ipa in ((a, ia), (b, ib)):
        if (left := uncovered(ipa)):
            errors.append(f"pair {word} {ipa}: symbols not in chart: {left!r}")

ipa_json = {
    "phonemes": [
        {"symbol": s, "category": c, "voiced": v, "examples": ex, "tip": {"vi": vi, "en": en}}
        for s, c, v, ex, vi, en in PHONEMES
    ],
    "minimalPairs": [
        {"a": a, "b": b, "ipaA": ia, "ipaB": ib, "contrast": c} for a, b, ia, ib, c in MINIMAL_PAIRS
    ],
}
for p in ipa_json["phonemes"]:
    if p["voiced"] is None:
        del p["voiced"]

if errors:
    print("Content validation failed:", *errors, sep="\n  - ")
    sys.exit(1)

OUT.mkdir(parents=True, exist_ok=True)
(OUT / "curriculum.json").write_text(
    json.dumps({"version": 1, "units": units, "words": words}, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")
(OUT / "ipa.json").write_text(json.dumps(ipa_json, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")
print(f"OK: {len(units)} units, {len(lesson_ids)} lessons, {len(words)} words, "
      f"{len(PHONEMES)} phonemes, {len(MINIMAL_PAIRS)} minimal pairs")
