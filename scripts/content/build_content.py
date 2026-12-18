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
from ipa import PHONEMES  # noqa: E402
from ipa_lessons import CONTRASTS, LESSONS, VOICING_PAIRS  # noqa: E402
from ipa_text import tokens  # noqa: E402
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


def uncovered(ipa: str) -> str:
    return "".join(t for t in tokens(ipa, symbols, keep_unknown=True) if t not in symbols)


for w in words:
    if (left := uncovered(w["ipa"])):
        errors.append(f"{w['id']} {w['ipa']}: symbols not in chart: {left!r}")

# ---- phoneme lessons ---------------------------------------------------------
LEVELS = {1, 2, 3}
lessons_json = {}
for sym in symbols:
    les = LESSONS.get(sym)
    if les is None:
        errors.append(f"/{sym}/: no lesson")
        continue
    if les["level"] not in LEVELS:
        errors.append(f"/{sym}/: bad level")
    art = les["art"]
    for key in ("lips", "tongue", "jaw", "voice", "air"):
        if not art.get(key):
            errors.append(f"/{sym}/: articulation '{key}' missing")
    if len(art["steps"]) < 2:
        errors.append(f"/{sym}/: needs at least 2 steps")
    if not 5 <= len(les["ex"]) <= 10:
        errors.append(f"/{sym}/: needs 5-10 examples, has {len(les['ex'])}")
    examples = []
    for spelled, ipa, vi in les["ex"]:
        m = re.fullmatch(r"([^\[\]]*)\[([^\[\]]+)\]([^\[\]]*)", spelled)
        if not m:
            errors.append(f"/{sym}/ {spelled}: mark the target letters once with [..]")
            continue
        word = m.group(1) + m.group(2) + m.group(3)
        if not (ipa.startswith("/") and ipa.endswith("/")):
            errors.append(f"/{sym}/ {word}: IPA must be wrapped in slashes")
        if (left := uncovered(ipa)):
            errors.append(f"/{sym}/ {word} {ipa}: symbols not in chart: {left!r}")
        if sym not in tokens(ipa, symbols):
            errors.append(f"/{sym}/ {word} {ipa}: target sound not in transcription")
        if not vi:
            errors.append(f"/{sym}/ {word}: Vietnamese meaning missing")
        examples.append({"word": word, "ipa": ipa, "vi": vi, "from": len(m.group(1)), "to": len(m.group(1)) + len(m.group(2))})
    err = les["err"]
    for c in err["confused"]:
        if c not in symbols:
            errors.append(f"/{sym}/: confused-with /{c}/ is not in the chart")
    lessons_json[sym] = {
        "name": les["name"],
        "cls": les["cls"],
        "level": les["level"],
        "art": art,
        "examples": examples,
        "spelling": les["spell"],
        "mistakes": err,
        **({"note": les["note"]} if les.get("note") else {}),
    }
for sym in LESSONS:
    if sym not in symbols:
        errors.append(f"lesson /{sym}/ is not in the chart")

for a, b in VOICING_PAIRS:
    if LESSONS[a]["cls"]["voiced"] or not LESSONS[b]["cls"]["voiced"]:
        errors.append(f"voicing pair /{a}/–/{b}/ must be voiceless–voiced")
    if (LESSONS[a]["cls"]["place"], LESSONS[a]["cls"]["manner"]) != (LESSONS[b]["cls"]["place"], LESSONS[b]["cls"]["manner"]):
        errors.append(f"voicing pair /{a}/–/{b}/ must share place and manner")

# ---- minimal-pair contrasts: every pair must differ by exactly that one phoneme ---------------
contrasts_json = []
for cid, a, b, diff, tip, pairs in CONTRASTS:
    if a not in symbols or b not in symbols:
        errors.append(f"contrast {cid}: unknown phoneme")
        continue
    out = []
    for wa, ia, wb, ib in pairs:
        ta, tb = tokens(ia, symbols), tokens(ib, symbols)
        for word, ipa in ((wa, ia), (wb, ib)):
            if (left := uncovered(ipa)):
                errors.append(f"contrast {cid} {word} {ipa}: symbols not in chart: {left!r}")
        diffs = [(x, y) for x, y in zip(ta, tb) if x != y]
        if len(ta) != len(tb) or diffs != [(a, b)]:
            errors.append(f"contrast {cid}: {wa} {ia} / {wb} {ib} is not a /{a}/–/{b}/ minimal pair")
        out.append({"a": wa, "b": wb, "ipaA": ia, "ipaB": ib})
    if len(out) < 4:
        errors.append(f"contrast {cid}: needs at least 4 pairs")
    contrasts_json.append({"id": cid, "a": a, "b": b, "difference": diff, "tip": tip, "pairs": out})

ipa_json = {
    "version": 2,
    "accent": "General American (Cambridge Dictionary US symbols)",
    "phonemes": [
        {"symbol": s, "category": c, "voiced": v, "examples": ex, "tip": {"vi": vi, "en": en}, "lesson": lessons_json.get(s)}
        for s, c, v, ex, vi, en in PHONEMES
    ],
    # Flat list kept for older readers of this file; derived from the contrasts.
    "minimalPairs": [
        {**p, "contrast": f"/{c['a']}/ – /{c['b']}/"} for c in contrasts_json for p in c["pairs"]
    ],
    "contrasts": contrasts_json,
    "voicingPairs": [list(p) for p in VOICING_PAIRS],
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
      f"{len(PHONEMES)} phonemes, {len(contrasts_json)} contrasts, {len(ipa_json['minimalPairs'])} minimal pairs")
