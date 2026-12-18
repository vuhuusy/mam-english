"""Builds the offline dictionary pack (SQLite) for Mầm English.

Sources (each optional except Wiktionary; a missing file is logged and skipped):
  --wiktionary  kaikki.org raw-wiktextract-data.jsonl(.gz)   CC BY-SA 4.0 / GFDL
  --wordnet     Open English WordNet WN-LMF xml(.gz)         CC BY 4.0
  --ngsl/--nawl NGSL 1.2 / NAWL 1.2 stats CSV                CC BY-SA 4.0
  --tatoeba-eng/--tatoeba-vie/--tatoeba-links  TSV(.bz2)      CC BY 2.0 FR
  --hnd         Hồ Ngọc Đức Anh-Việt (EVDatabase.db, table av) GPL-2.0 — personal use only

Output schema (schema_version 1), read by app/.../data/dictionary/pack/DictionaryPack.kt:
  meta(key, value)
  headword(id, word, lc, ipa_us, ipa_uk, level, freq, preview_vi, preview_en, data JSON)
  vi_fts   FTS4(text)   docid = headword.id   — Vietnamese -> English lookup
  sentence(id, en, vi) + sentence_fts FTS4(en) docid = sentence.id
Headwords are merged case-insensitively (one row per lowercase form).
"""
from __future__ import annotations

import argparse
import bz2
import csv
import gzip
import html
import io
import json
import re
import sqlite3
import sys
import tarfile
import time
import xml.etree.ElementTree as ET
from collections import defaultdict
from html.parser import HTMLParser
from pathlib import Path

SCHEMA_VERSION = 1
MAX_SENSES_PER_POS = 30
MAX_EXAMPLES_PER_SENSE = 2
MAX_SENTENCE_LEN = 160

try:
    import orjson

    def jloads(b):
        return orjson.loads(b)

    def jdumps(o) -> str:
        return orjson.dumps(o).decode()
except ImportError:  # pragma: no cover - local runs without orjson
    def jloads(b):
        return json.loads(b)

    def jdumps(o) -> str:
        return json.dumps(o, ensure_ascii=False, separators=(",", ":"))


def log(*a):
    print(time.strftime("%H:%M:%S"), *a, flush=True)


def open_any(path: Path, mode: str = "rb"):
    if path.suffix == ".gz":
        return gzip.open(path, mode)
    if path.suffix == ".bz2":
        return bz2.open(path, mode)
    return open(path, mode)


def norm(word: str) -> str:
    return re.sub(r"\s+", " ", word.strip().lower())


# --------------------------------------------------------------------------- Wiktionary

POS_NAMES = {
    "adj": "adjective", "adv": "adverb", "intj": "interjection", "conj": "conjunction",
    "prep": "preposition", "pron": "pronoun", "det": "determiner", "num": "numeral",
    "name": "proper noun", "abbrev": "abbreviation", "prep_phrase": "prepositional phrase",
}
US_TAGS = {"US", "General-American"}
UK_TAGS = {"UK", "Received-Pronunciation"}


def pick_ipa(sounds: list[dict]) -> tuple[str | None, str | None]:
    us = uk = generic = None
    for s in sounds or []:
        ipa = s.get("ipa")
        if not ipa:
            continue
        tags = set(s.get("tags") or [])
        if tags & US_TAGS and not us:
            us = ipa
        elif tags & UK_TAGS and not uk:
            uk = ipa
        elif not tags and not generic:
            generic = ipa
    return us or generic, uk or generic


def wikt_translations_vi(entry: dict) -> list[dict]:
    out = []
    for tr in entry.get("translations") or []:
        code = tr.get("lang_code") or tr.get("code")
        if code != "vi" and tr.get("lang") != "Vietnamese":
            continue
        word = (tr.get("word") or "").strip()
        if not word:
            continue
        out.append({"s": tr.get("sense") or "", "w": word})
    # group by sense label, keep order
    grouped: dict[str, list[str]] = {}
    for t in out:
        lst = grouped.setdefault(t["s"], [])
        if t["w"] not in lst:
            lst.append(t["w"])
    return [{"s": s, "t": ws} for s, ws in grouped.items()]


def wikt_block(entry: dict) -> dict | None:
    senses = []
    form_of = None
    for s in entry.get("senses") or []:
        glosses = s.get("glosses") or s.get("raw_glosses") or []
        if not glosses:
            continue
        gloss = glosses[-1] if len(glosses) > 1 else glosses[0]
        tags = [t for t in (s.get("tags") or []) if t not in ("form-of",)][:6]
        examples = []
        for ex in s.get("examples") or []:
            if ex.get("type") == "quotation":
                continue
            txt = (ex.get("text") or "").strip()
            if txt and len(txt) <= 200:
                examples.append(txt)
            if len(examples) >= MAX_EXAMPLES_PER_SENSE:
                break
        if s.get("form_of") and not form_of:
            form_of = (s["form_of"][0] or {}).get("word")
        sense = {"g": gloss}
        if tags:
            sense["t"] = tags
        if examples:
            sense["x"] = examples
        senses.append(sense)
        if len(senses) >= MAX_SENSES_PER_POS:
            break
    if not senses:
        return None
    pos = entry.get("pos") or ""
    block = {"p": POS_NAMES.get(pos, pos), "s": senses}
    if form_of and all("form-of" in (s.get("tags") or []) or s.get("form_of") for s in entry.get("senses") or []):
        block["of"] = form_of
    return block


def load_wiktionary(path: Path, stage: sqlite3.Connection) -> int:
    stage.execute("CREATE TABLE wikt(lc TEXT, word TEXT, payload TEXT)")
    n_lines = n_en = 0
    batch = []
    with open_any(path) as f:
        for raw in f:
            n_lines += 1
            # Cheap prefilter: every English entry contains the literal "en" (its lang_code).
            if b'"en"' not in raw:
                continue
            try:
                e = jloads(raw)
            except Exception:
                continue
            if e.get("lang_code") != "en" or "word" not in e:
                continue
            block = wikt_block(e)
            if block is None:
                continue
            us, uk = pick_ipa(e.get("sounds") or [])
            payload = {"b": block, "us": us, "uk": uk, "vi": wikt_translations_vi(e)}
            batch.append((norm(e["word"]), e["word"], jdumps(payload)))
            n_en += 1
            if len(batch) >= 20000:
                stage.executemany("INSERT INTO wikt VALUES (?,?,?)", batch)
                batch.clear()
            if n_lines % 2_000_000 == 0:
                log(f"  wiktionary: {n_lines:,} lines read, {n_en:,} English entries")
    if batch:
        stage.executemany("INSERT INTO wikt VALUES (?,?,?)", batch)
    stage.execute("CREATE INDEX wikt_lc ON wikt(lc)")
    stage.commit()
    log(f"wiktionary: {n_en:,} English POS entries from {n_lines:,} lines")
    return n_en


# --------------------------------------------------------------------------- WordNet

def load_wordnet(path: Path | None) -> dict[str, list[dict]]:
    if not path or not path.exists():
        log("wordnet: skipped (no file)")
        return {}
    entry_lemma: dict[str, str] = {}
    entry_pos: dict[str, str] = {}
    sense_entry: dict[str, str] = {}
    entry_senses: dict[str, list[tuple[str, str]]] = defaultdict(list)  # entry -> [(sense_id, synset)]
    antonyms: dict[str, list[str]] = defaultdict(list)  # sense -> [target sense]
    synsets: dict[str, dict] = {}
    current_entry = None
    current_sense = None
    with open_any(path) as f:
        for event, el in ET.iterparse(f, events=("start", "end")):
            tag = el.tag
            if event == "start":
                if tag == "LexicalEntry":
                    current_entry = el.get("id")
                elif tag == "Sense" and current_entry:
                    current_sense = el.get("id")
                    sense_entry[current_sense] = current_entry
                    entry_senses[current_entry].append((current_sense, el.get("synset")))
                continue
            if tag == "Lemma" and current_entry:
                entry_lemma[current_entry] = el.get("writtenForm")
                entry_pos[current_entry] = el.get("partOfSpeech")
            elif tag == "SenseRelation" and current_sense and el.get("relType") == "antonym":
                antonyms[current_sense].append(el.get("target"))
            elif tag == "Sense":
                current_sense = None
            elif tag == "LexicalEntry":
                current_entry = None
                el.clear()
            elif tag == "Synset":
                synsets[el.get("id")] = {
                    "d": (el.findtext("Definition") or "").strip(),
                    "x": [x.text.strip() for x in el.findall("Example") if x.text][:2],
                    "m": (el.get("members") or "").split(),
                    "p": el.get("partOfSpeech"),
                }
                el.clear()
    out: dict[str, list[dict]] = defaultdict(list)
    for entry, senses in entry_senses.items():
        lemma = entry_lemma.get(entry)
        if not lemma:
            continue
        for sense_id, syn_id in senses:
            ss = synsets.get(syn_id)
            if not ss:
                continue
            syn = [entry_lemma[m] for m in ss["m"] if m in entry_lemma and m != entry]
            ant = [entry_lemma[sense_entry[t]] for t in antonyms.get(sense_id, []) if t in sense_entry]
            item = {"p": ss["p"] or entry_pos.get(entry, ""), "d": ss["d"]}
            if syn:
                item["syn"] = sorted(set(syn), key=syn.index)[:12]
            if ant:
                item["ant"] = sorted(set(ant), key=ant.index)
            if ss["x"]:
                item["x"] = ss["x"]
            out[norm(lemma)].append(item)
    log(f"wordnet: {len(out):,} lemmas, {len(synsets):,} synsets")
    return out


# --------------------------------------------------------------------------- word lists

def load_wordlist(path: Path | None, name: str) -> set[str]:
    if not path or not path.exists():
        log(f"{name}: skipped (no file)")
        return set()
    words = set()
    text = path.read_bytes().decode("utf-8-sig", errors="replace")
    for row in csv.reader(io.StringIO(text)):
        if not row:
            continue
        w = row[0].strip()
        if not w or not re.fullmatch(r"[A-Za-z][A-Za-z'\- ]*", w):
            continue  # header row or junk
        if w.lower() in ("lemma", "word", "headword"):
            continue
        words.add(norm(w))
    log(f"{name}: {len(words):,} words")
    return words


# --------------------------------------------------------------------------- Hồ Ngọc Đức

class _Node:
    __slots__ = ("text", "ital", "children")

    def __init__(self):
        self.text = ""
        self.ital = ""
        self.children: list["_Node"] = []


class HndParser(HTMLParser):
    """Builds a tree from the EVDictionary HTML rendering of HND entries.

    Shapes found in the data:
      <h2>POS</h2><ul><li>meaning<ul><li>phrase:<i> translation</i></li></ul></li></ul>
      <h2>thành ngữ</h2><ul><li>to give up<ul><li>bỏ, từ bỏ<ul><li>to give up a habit:<i> bỏ ...</i></li></ul></li></ul></li></ul>
      plain text lines separated by <br/> (no list markup)
    """

    def __init__(self):
        super().__init__(convert_charrefs=True)
        self.sections: list[tuple[str | None, list[_Node]]] = []
        self.stack: list[_Node] = []      # open <li> nodes
        self.ul_depth = 0
        self.in_h2 = self.in_i = False
        self.h2 = ""
        self.loose = ""
        self.loose_lines: list[str] = []

    def _roots(self) -> list[_Node]:
        if not self.sections:
            self.sections.append((None, []))
        return self.sections[-1][1]

    def handle_starttag(self, tag, attrs):
        if tag == "h2":
            self.in_h2, self.h2 = True, ""
        elif tag == "ul":
            self.ul_depth += 1
        elif tag == "li":
            node = _Node()
            if self.stack:
                self.stack[-1].children.append(node)
            else:
                self._roots().append(node)
            self.stack.append(node)
        elif tag == "i":
            self.in_i = True
        elif tag == "br" and not self.stack:
            self._flush_loose()

    def handle_endtag(self, tag):
        if tag == "h2":
            self.in_h2 = False
            self.sections.append((self.h2.strip(" ,"), []))
        elif tag == "li" and self.stack:
            self.stack.pop()
        elif tag == "ul":
            self.ul_depth -= 1
        elif tag == "i":
            self.in_i = False

    def handle_data(self, data):
        if self.in_h2:
            self.h2 += data
        elif self.stack:
            node = self.stack[-1]
            if self.in_i:
                node.ital += data
            else:
                node.text += data
        else:
            self.loose += data

    def _flush_loose(self):
        line = self.loose.strip(" *\n")
        if line:
            self.loose_lines.append(line)
        self.loose = ""

    # ---- tree -> JSON -------------------------------------------------------

    @staticmethod
    def _example(n: _Node) -> list[str]:
        return [n.text.strip().rstrip(":").strip(), n.ital.strip()]

    @classmethod
    def _meaning(cls, n: _Node) -> dict:
        m = {"t": (n.text + n.ital).strip()}
        xs = [cls._example(c) for c in n.children if c.text.strip() or c.ital.strip()]
        if xs:
            m["x"] = xs
        return m

    @staticmethod
    def _is_example(n: _Node) -> bool:
        return bool(n.ital.strip()) and not n.children

    def result(self) -> list[dict]:
        self._flush_loose()
        blocks = []
        for pos, roots in self.sections:
            meanings, phrases = [], []
            for n in roots:
                # A phrase heading ("to give up") holds meaning nodes, which themselves hold examples
                # or at least are plain-text (non-italic) items.
                if n.children and not n.ital.strip() and any(not self._is_example(c) for c in n.children):
                    ms = [self._meaning(c) for c in n.children if (c.text + c.ital).strip()]
                    if ms:
                        phrases.append({"e": n.text.strip(), "m": ms})
                elif (n.text + n.ital).strip() or n.children:
                    meanings.append(self._meaning(n))
            block = {}
            if pos:
                block["p"] = pos
            if meanings:
                block["m"] = meanings
            if phrases:
                block["ph"] = phrases
            if meanings or phrases:
                blocks.append(block)
        if self.loose_lines:
            blocks.append({"m": [{"t": l} for l in self.loose_lines]})
        return blocks


def parse_hnd_html(markup: str) -> list[dict]:
    body = re.sub(r"<h1>.*?</h1>|<h3>.*?</h3>", "", markup, flags=re.S)
    p = HndParser()
    p.feed(body)
    p.close()
    return p.result()


_PLACEHOLDERS = re.compile(r"\b(somebody|someone|something|sb|sth|smb|smth|one's|oneself)\b")


def phrase_key(phrase: str) -> str:
    """'to give up something' -> 'give up'; used to index HND idioms/phrasal verbs as headwords."""
    p = phrase.lower().strip().strip("!.,;:")
    p = re.sub(r"\s*\(.*?\)\s*", " ", p)
    p = re.sub(r"^to\s+", "", p)
    p = _PLACEHOLDERS.sub(" ", p)
    return norm(p)


def load_hnd(path: Path | None) -> dict[str, list[dict]]:
    if not path or not path.exists():
        log("hnd: skipped (no file)")
        return {}
    con = sqlite3.connect(f"file:{path}?mode=ro", uri=True)
    out: dict[str, list[dict]] = {}
    phrases = 0
    for word, markup in con.execute("SELECT word, html FROM av"):
        if not word or not markup:
            continue
        blocks = parse_hnd_html(markup)
        if not blocks:
            continue
        out.setdefault(norm(word), []).extend(blocks)
        # Each idiom / phrasal verb also becomes a lookup key of its own.
        for b in blocks:
            for ph in b.get("ph", []):
                key = phrase_key(ph["e"])
                if " " in key and key != norm(word):
                    out.setdefault(key, []).append({"p": "cụm từ", "e": ph["e"], "m": ph["m"]})
                    phrases += 1
    con.close()
    log(f"hnd: {len(out):,} headwords ({phrases:,} idioms/phrasal verbs indexed)")
    return out


# --------------------------------------------------------------------------- Tatoeba

def read_sentences(path: Path) -> dict[int, str]:
    out = {}
    with open_any(path, "rt") as f:
        for line in f:
            parts = line.rstrip("\n").split("\t")
            if len(parts) >= 3:
                out[int(parts[0])] = parts[2]
    return out


def iter_links(path: Path):
    if path.name.endswith(".tar.bz2"):
        with tarfile.open(path, "r:bz2") as tar:
            for member in tar:
                if member.isfile() and member.name.endswith(".csv"):
                    fh = tar.extractfile(member)
                    for line in io.TextIOWrapper(fh, encoding="utf-8"):
                        yield line
    else:
        with open_any(path, "rt") as f:
            yield from f


def load_tatoeba(eng: Path | None, vie: Path | None, links: Path | None) -> list[tuple[str, str]]:
    if not (eng and vie and links and eng.exists() and vie.exists() and links.exists()):
        log("tatoeba: skipped (missing files)")
        return []
    en = read_sentences(eng)
    vi = read_sentences(vie)
    pairs: dict[int, str] = {}
    for line in iter_links(links):
        parts = line.split("\t")
        if len(parts) < 2:
            continue
        a, b = int(parts[0]), int(parts[1])
        if a in en and b in vi and a not in pairs and len(en[a]) <= MAX_SENTENCE_LEN:
            pairs[a] = vi[b]
    out = [(en[a], v) for a, v in pairs.items()]
    log(f"tatoeba: {len(out):,} English–Vietnamese pairs ({len(en):,} eng, {len(vi):,} vie sentences)")
    return out


# --------------------------------------------------------------------------- frequency

def freq_fn():
    try:
        from wordfreq import zipf_frequency
        return lambda w: int(round(zipf_frequency(w, "en") * 100))
    except ImportError:
        log("wordfreq not installed: frequency ranking disabled")
        return lambda w: 0


# --------------------------------------------------------------------------- assembly

FINAL_SCHEMA = """
CREATE TABLE meta(key TEXT PRIMARY KEY, value TEXT NOT NULL);
CREATE TABLE headword(
  id INTEGER PRIMARY KEY,
  word TEXT NOT NULL,
  lc TEXT NOT NULL,
  ipa_us TEXT, ipa_uk TEXT,
  level TEXT,
  freq INTEGER NOT NULL DEFAULT 0,
  preview_vi TEXT, preview_en TEXT,
  data TEXT NOT NULL
);
CREATE INDEX headword_lc ON headword(lc);
-- Contentless: only the index is stored; rows are resolved via docid = headword.id.
CREATE VIRTUAL TABLE vi_fts USING fts4(content="", text, tokenize=simple);
CREATE TABLE sentence(id INTEGER PRIMARY KEY, en TEXT NOT NULL, vi TEXT NOT NULL);
CREATE VIRTUAL TABLE sentence_fts USING fts4(content="sentence", en, tokenize=porter);
"""


def first_vi(data: dict) -> str | None:
    for b in data.get("hnd") or []:
        for m in b.get("m") or []:
            if m.get("t"):
                return m["t"][:120]
    for t in data.get("vi") or []:
        if t.get("t"):
            return ", ".join(t["t"])[:120]
    return None


def first_en(data: dict) -> str | None:
    for b in data.get("pos") or []:
        for s in b.get("s") or []:
            if not b.get("of"):
                return s["g"][:160]
    for w in data.get("wn") or []:
        return w["d"][:160]
    for b in data.get("pos") or []:
        for s in b.get("s") or []:
            return s["g"][:160]
    return None


def vi_index_text(data: dict) -> str:
    parts = []
    for b in data.get("hnd") or []:
        for m in b.get("m") or []:
            if m.get("t"):
                parts.append(m["t"])
        for ph in b.get("ph") or []:
            parts.extend(m["t"] for m in ph.get("m") or [] if m.get("t"))
    for t in data.get("vi") or []:
        parts.extend(t.get("t") or [])
    return " | ".join(parts).lower()


def assemble(stage: sqlite3.Connection, out: sqlite3.Connection, wn, hnd, ngsl, nawl, sentences, meta) -> dict:
    out.executescript(FINAL_SCHEMA)
    freq = freq_fn()
    counts = defaultdict(int)
    rows, fts_rows = [], []
    next_id = 1

    def emit(lc: str, display: str, blocks: list[dict], vi_tr: list[dict], us, uk):
        nonlocal next_id
        data = {"w": display}
        if us or uk:
            data["ipa"] = {k: v for k, v in (("us", us), ("uk", uk)) if v}
        if blocks:
            data["pos"] = blocks
        if vi_tr:
            data["vi"] = vi_tr
        if lc in hnd:
            data["hnd"] = hnd[lc]
        if lc in wn:
            data["wn"] = wn[lc]
        level = "nawl" if lc in nawl else "ngsl" if lc in ngsl else None
        hid = next_id
        next_id += 1
        rows.append((hid, display, lc, us, uk, level, freq(lc), first_vi(data), first_en(data), jdumps(data)))
        vi_text = vi_index_text(data)
        if vi_text:
            fts_rows.append((hid, vi_text))
        counts["headwords"] += 1
        counts["with_vi"] += bool(vi_text)
        counts["with_wordnet"] += "wn" in data
        if len(rows) >= 20000:
            flush()

    def flush():
        out.executemany("INSERT INTO headword VALUES (?,?,?,?,?,?,?,?,?,?)", rows)
        out.executemany("INSERT INTO vi_fts(docid, text) VALUES (?,?)", fts_rows)
        rows.clear()
        fts_rows.clear()

    seen: set[str] = set()
    cur_lc, group = None, []

    def close_group():
        if not group:
            return
        blocks, vi_tr = [], []
        us = uk = None
        display_counts: dict[str, int] = defaultdict(int)
        for word, payload in group:
            p = jloads(payload)
            blocks.append(p["b"])
            vi_tr.extend(p.get("vi") or [])
            us = us or p.get("us")
            uk = uk or p.get("uk")
            display_counts[word] += 1
        # Prefer the lowercase spelling when present ("may" over "May").
        display = cur_lc if cur_lc in display_counts else max(display_counts, key=display_counts.get)
        emit(cur_lc, display, blocks, vi_tr, us, uk)
        seen.add(cur_lc)

    for lc, word, payload in stage.execute("SELECT lc, word, payload FROM wikt ORDER BY lc"):
        if lc != cur_lc:
            close_group()
            cur_lc, group = lc, []
        group.append((word, payload))
    close_group()

    # Headwords only known to HND or WordNet (no Wiktionary entry).
    for lc in sorted((set(hnd) | set(wn)) - seen):
        emit(lc, lc, [], [], None, None)
    flush()

    out.executemany("INSERT INTO sentence(id, en, vi) VALUES (?,?,?)",
                    ((i + 1, en, vi) for i, (en, vi) in enumerate(sentences)))
    out.execute("INSERT INTO sentence_fts(docid, en) SELECT id, en FROM sentence")
    counts["sentences"] = len(sentences)

    meta = dict(meta, schema_version=str(SCHEMA_VERSION), built_at=time.strftime("%Y-%m-%dT%H:%M:%SZ", time.gmtime()))
    meta.update({f"count_{k}": str(v) for k, v in counts.items()})
    out.executemany("INSERT INTO meta VALUES (?,?)", meta.items())
    out.commit()
    return dict(counts)


def main(argv=None) -> int:
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--wiktionary", type=Path, required=True)
    ap.add_argument("--wordnet", type=Path)
    ap.add_argument("--ngsl", type=Path)
    ap.add_argument("--nawl", type=Path)
    ap.add_argument("--tatoeba-eng", type=Path)
    ap.add_argument("--tatoeba-vie", type=Path)
    ap.add_argument("--tatoeba-links", type=Path)
    ap.add_argument("--hnd", type=Path)
    ap.add_argument("--version", default="dev")
    ap.add_argument("--out", type=Path, required=True)
    ap.add_argument("--work", type=Path, default=Path("build/dict-work"))
    args = ap.parse_args(argv)

    args.work.mkdir(parents=True, exist_ok=True)
    stage_path = args.work / "stage.sqlite"
    stage_path.unlink(missing_ok=True)
    args.out.unlink(missing_ok=True)

    stage = sqlite3.connect(stage_path)
    stage.execute("PRAGMA journal_mode=OFF")
    stage.execute("PRAGMA synchronous=OFF")
    if load_wiktionary(args.wiktionary, stage) == 0:
        log("ERROR: no English entries parsed from Wiktionary data")
        return 1
    wn = load_wordnet(args.wordnet)
    ngsl = load_wordlist(args.ngsl, "ngsl")
    nawl = load_wordlist(args.nawl, "nawl")
    hnd = load_hnd(args.hnd)
    sentences = load_tatoeba(args.tatoeba_eng, args.tatoeba_vie, args.tatoeba_links)

    out = sqlite3.connect(args.out)
    out.execute("PRAGMA journal_mode=OFF")
    out.execute("PRAGMA synchronous=OFF")
    out.execute("PRAGMA page_size=4096")
    sources = {
        "source_wiktionary": "Wiktionary via kaikki.org/wiktextract — CC BY-SA 4.0 / GFDL",
        "source_wordnet": "Open English WordNet — CC BY 4.0" if wn else "",
        "source_wordlists": "NGSL 1.2 / NAWL 1.2 (Browne, Culligan) — CC BY-SA 4.0" if ngsl or nawl else "",
        "source_tatoeba": "Tatoeba — CC BY 2.0 FR" if sentences else "",
        "source_hnd": "Hồ Ngọc Đức, Free Vietnamese Dictionary Project — GPL-2.0 (personal use)" if hnd else "",
        "source_wordfreq": "wordfreq (Robyn Speer) — CC BY-SA 4.0",
        "version": args.version,
    }
    counts = assemble(stage, out, wn, hnd, ngsl, nawl, sentences, {k: v for k, v in sources.items() if v})
    out.execute("PRAGMA optimize")
    out.close()
    stage.close()
    log("vacuum…")
    con = sqlite3.connect(args.out)
    con.execute("VACUUM")
    con.close()
    log(f"done: {args.out} {args.out.stat().st_size / 1e6:.1f} MB — {counts}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
