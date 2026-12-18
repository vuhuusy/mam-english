"""Converts Wiktionary-style General American IPA to the app's Cambridge-US phonemic notation.

Mirrors app.mamenglish.domain.phonics.IpaNormalizer (keep the rules in sync). The input is
phonetic-ish and varies between entries, so this is a best-effort phonemic normalisation:
  ɹ→r  ɾ→t  ɫ→l  ɛ→e  ɐ→ə  ɜ/ɝ→ɝː  ɒ→ɑː  ʍ→w  ʔ→t  syllabic n̩ l̩ m̩ → ən əl əm
  bare ɑ ɔ u → long ɑː ɔː uː;  bare i → iː when stressed or before a consonant, else /i/
  o before ʊ stays (oʊ), bare o → oʊ, or o + r → ɔːr;  ə + r at a syllable end → ɚ
Stress marks and syllable dots are kept.
"""
import re
import unicodedata

VOWELS = set("aeiouæɑɒɔəɚɛɝɜɪʊʌɐ")


def normalize(ipa: str) -> str:
    s = ipa.strip().strip("/[]")
    s = s.replace("͡", "").replace("̯", "").replace("(", "").replace(")", "")
    s = re.sub(r"([nlm])̩", r"ə\1", s)  # syllabic consonants
    s = "".join(ch for ch in unicodedata.normalize("NFD", s) if not unicodedata.combining(ch) or ch == "ː")
    for a, b in (("ɹ", "r"), ("ɾ", "t"), ("ɫ", "l"), ("ɛ", "e"), ("ɐ", "ə"), ("ɒ", "ɑ"), ("ʍ", "w"), ("ʔ", "t"),
                 ("ɡ", "ɡ"), ("g", "ɡ"), ("ɜr", "ɝ"), ("ɝr", "ɝ"), ("ɜ", "ɝ"), ("ɨ", "ɪ"), ("ä", "ɑ"), ("ɵ", "oʊ")):
        s = s.replace(a, b)
    out = []
    i = 0
    while i < len(s):
        ch = s[i]
        nxt = s[i + 1] if i + 1 < len(s) else ""
        if ch in "ɑɔuɝ" and nxt != "ː":
            if ch == "ɔ" and nxt == "ɪ":
                out.append("ɔɪ"); i += 2; continue
            out.append(ch + "ː"); i += 1; continue
        if ch == "o":
            if nxt == "ʊ":
                out.append("oʊ"); i += 2; continue
            if nxt == "r":
                out.append("ɔː"); i += 1; continue
            out.append("oʊ"); i += 1; continue
        if ch == "a" and nxt not in ("ɪ", "ʊ"):
            out.append("ɑː"); i += 1; continue
        if ch == "i" and nxt != "ː":
            m = re.search(r"[ˈˌ]([^.ˈˌ]*)$", "".join(out))
            stressed = m is not None and not any(c in VOWELS for c in m.group(1))
            before_cons = nxt != "" and nxt not in VOWELS and nxt not in ".ˈˌ"
            out.append("iː" if stressed or before_cons else "i"); i += 1; continue
        if ch == "ə" and nxt == "r" and (i + 2 >= len(s) or s[i + 2] in ".ˈˌ" or s[i + 2] not in VOWELS):
            out.append("ɚ"); i += 2; continue
        out.append(ch); i += 1
    return "/" + "".join(out) + "/"
