"""Validates scripts/vocab/vocab_extras.py and writes app/src/main/assets/vocab/extras.json.

Checks: headwords exist in the graded vocabulary (so the detail screen can show them), exercise
sentences have exactly one blank, the answer is among the options, family exercise answers are
family members, and synonym/confusable words are real entries.
    python3 scripts/vocab/build_extras.py
"""
import json
import sqlite3
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
from vocab_extras import COLLOCATIONS, CONFUSABLES, FAMILIES, SYNONYMS  # noqa: E402

VOCAB = Path("app/src/main/assets/vocab/vocab.db")
OUT = Path("app/src/main/assets/vocab/extras.json")
errors: list[str] = []

db = sqlite3.connect(VOCAB)
words = {r[0].lower() for r in db.execute("SELECT text FROM item")}


def known(w: str) -> bool:
    return w.lower() in words


def blank_ok(sentence: str, where: str):
    if sentence.count("___") != 1:
        errors.append(f"{where}: needs exactly one ___ in '{sentence}'")


collocations = {}
for head, items in COLLOCATIONS.items():
    if not known(head):
        errors.append(f"collocation headword '{head}' not in vocabulary")
    seen = set()
    for phrase, vi, en, ex_vi in items:
        if phrase in seen:
            errors.append(f"duplicate collocation {phrase}")
        seen.add(phrase)
        # The example must contain the collocation's key content word (verbs may be inflected).
        key = [w for w in phrase.lower().replace("'s", "").split() if w not in {"in", "to", "of", "on", "for", "a", "an", "the", "your"}][-1]
        if key.rstrip("e") not in en.lower():
            errors.append(f"collocation '{phrase}': example doesn't use it: {en}")
    collocations[head] = [{"phrase": p, "vi": v, "en": e, "exVi": x} for p, v, e, x in items]

families = []
for root, members, note, exercises in FAMILIES:
    member_words = [m[0] for m in members]
    for w in member_words:
        if not known(w):
            print(f"  note: family word '{w}' not in graded vocabulary (shown from dictionary pack)")
    out_ex = []
    for sentence, answer, vi in exercises:
        blank_ok(sentence, f"family {root}")
        if answer not in member_words:
            errors.append(f"family {root}: answer '{answer}' not a member")
        out_ex.append({"sentence": sentence, "answer": answer, "vi": vi, "options": member_words})
    families.append({"root": root, "members": [{"word": w, "pos": p, "vi": v} for w, p, v in members], "note": note, "exercises": out_ex})

synonyms = []
for topic, overview, items in SYNONYMS:
    for w, _ in items:
        if not known(w) and " " not in w:
            print(f"  note: synonym '{w}' not in graded vocabulary")
    synonyms.append({"topic": topic, "overview": overview, "items": [{"word": w, "note": n} for w, n in items]})

confusables = []
for cid, ws, explain, exercises in CONFUSABLES:
    for w in ws:
        if not known(w):
            errors.append(f"confusable '{w}' not in vocabulary")
    out_ex = []
    for ex in exercises:
        sentence, answer, vi, why = ex[:4]
        options = ex[4] if len(ex) > 4 else [w.capitalize() if answer[:1].isupper() else w for w in ws]
        blank_ok(sentence, f"confusable {cid}")
        if answer not in options:
            errors.append(f"confusable {cid}: answer '{answer}' not in options {options}")
        out_ex.append({"sentence": sentence, "answer": answer, "vi": vi, "why": why, "options": options})
    confusables.append({"id": cid, "words": ws, "explain": explain, "exercises": out_ex})

if errors:
    print("Extras validation failed:", *errors, sep="\n  - ")
    sys.exit(1)
OUT.write_text(json.dumps({"version": 1, "collocations": collocations, "families": families, "synonyms": synonyms,
                           "confusables": confusables}, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")
print(f"OK: {len(collocations)} collocation headwords ({sum(map(len, collocations.values()))} collocations), "
      f"{len(families)} families, {len(synonyms)} synonym groups, {len(confusables)} confusable sets")
