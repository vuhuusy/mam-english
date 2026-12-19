"""The English texts the app speaks, collected from its content assets.

Shared by the voice-pack pipeline; the app looks clips up with the same key (see VoicePack.kt):
whitespace collapsed, Unicode NFC. Lookups fall back to the lower-cased key.
"""
import json
import re
import sqlite3
import unicodedata
from pathlib import Path

ASSETS = Path("app/src/main/assets")
# Spoken text is plain English; skips Vietnamese, IPA, ids and anything with markup.
SPOKEN = re.compile(r"^[A-Za-z][A-Za-z0-9 '’\-.,?!;:]*$")
SKIP_KEYS = {"id", "topic", "type", "pos", "level", "accent", "category", "kind", "group", "emoji", "ipa", "symbol",
             "key", "domain", "mode", "voicing", "place", "manner", "skill", "answer"}
MAX_LEN = 160


def key(text: str) -> str:
    return unicodedata.normalize("NFC", " ".join(text.split()))


def _walk(o, out: set):
    if isinstance(o, str):
        s = key(o)
        if SPOKEN.match(s) and len(s) <= MAX_LEN:
            out.add(s)
    elif isinstance(o, list):
        for x in o:
            _walk(x, out)
    elif isinstance(o, dict):
        for k, v in o.items():
            if k not in SKIP_KEYS:
                _walk(v, out)


# Spoken by the app but not part of any content file (e.g. the voice preview in Settings).
EXTRA = ["Hello! It's a beautiful day to learn something new."]


def collect() -> list[str]:
    out: set[str] = {key(t) for t in EXTRA}
    for f in ["content/curriculum.json", "content/ipa.json", "placement/bank.json", "vocab/extras.json"]:
        _walk(json.loads((ASSETS / f).read_text()), out)
    db = sqlite3.connect(ASSETS / "vocab/vocab.db")
    for (t,) in db.execute("SELECT text FROM item"):
        if t and SPOKEN.match(key(t)):
            out.add(key(t))
    for (t,) in db.execute("SELECT example_en FROM item WHERE example_en <> ''"):
        if t and SPOKEN.match(key(t)) and len(key(t)) <= MAX_LEN:
            out.add(key(t))
    return sorted(out)


if __name__ == "__main__":
    t = collect()
    print(len(t), "texts,", sum(map(len, t)), "characters")
