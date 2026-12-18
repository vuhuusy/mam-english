"""Phoneme tokenizer shared by the content build (mirrors app.mamenglish.domain.phonics.IpaText)."""

BOUNDARIES = set("/ˈˌ. ")


def tokens(ipa: str, symbols, keep_unknown: bool = False) -> list[str]:
    """Splits a transcription into chart symbols, longest match first.

    Stress marks, slashes and syllable dots are boundaries, so /t/ + /ʃ/ across a syllable break
    (nut.shell) is never read as the affricate /tʃ/. Unknown characters are dropped unless
    keep_unknown is set (the build uses that to report them).
    """
    ordered = sorted(set(symbols), key=len, reverse=True)
    out: list[str] = []
    for chunk in _chunks(ipa):
        i = 0
        while i < len(chunk):
            for sym in ordered:
                if chunk.startswith(sym, i):
                    out.append(sym)
                    i += len(sym)
                    break
            else:
                if keep_unknown:
                    out.append(chunk[i])
                i += 1
    return out


def _chunks(ipa: str) -> list[str]:
    chunks, cur = [], ""
    for ch in ipa:
        if ch in BOUNDARIES:
            if cur:
                chunks.append(cur)
            cur = ""
        else:
            cur += ch
    if cur:
        chunks.append(cur)
    return chunks
