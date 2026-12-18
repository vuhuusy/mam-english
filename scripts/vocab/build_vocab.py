"""Builds the graded vocabulary course (app/src/main/assets/vocab/vocab.db).

~10k learnable items — words, phrases, phrasal verbs, idioms, proverbs and sentences — each with
CEFR level (A1–C2), topic (chủ đề), domain (lĩnh vực), IPA, Vietnamese + English meaning and an example.

Inputs
  --cefrj      CEFR-J Vocabulary Profile 1.5 CSV (A1–B2)            free incl. commercial, cite Tono Lab/TUFS
  --octanove   Octanove Vocabulary Profile C1/C2 1.0 CSV           CC BY-SA 4.0
  --pack       offline dictionary pack (scripts/dictionary/build_dict.py output) for Wiktionary glosses,
               IPA, frequency and Tatoeba sentence pairs
  --hnd        Hồ Ngọc Đức EVDatabase.db, re-parsed for Vietnamese meanings, idioms and phrasal verbs
  --wordnet    Open English WordNet WN-LMF xml(.gz) for lexfile (topic) and domain_topic (domain)

Levels: single words take their CEFR-J/Octanove level. Multi-word items get the highest level of their
words (unknown word = C1), idioms one level higher, proverbs at least B2. Sentences: highest word level.
Item ids are stable across rebuilds (derived from type + text) because SRS progress is keyed on them.
"""
from __future__ import annotations

import argparse
import csv
import gzip
import hashlib
import json
import re
import sqlite3
import sys
import xml.etree.ElementTree as ET
from collections import Counter, defaultdict
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "dictionary"))
from build_dict import load_hnd, norm, phrase_key  # noqa: E402

LEVELS = ["A1", "A2", "B1", "B2", "C1", "C2"]
LV = {l: i for i, l in enumerate(LEVELS)}

TYPES = {
    "word": ("Từ vựng", "Words", "🔤"),
    "phrase": ("Cụm từ", "Phrases", "🧱"),
    "phrasal": ("Cụm động từ", "Phrasal verbs", "🔗"),
    "idiom": ("Thành ngữ (idiom)", "Idioms", "🎭"),
    "proverb": ("Tục ngữ (proverb)", "Proverbs", "📜"),
    "sentence": ("Mẫu câu", "Sentences", "💬"),
}

TOPICS = {
    "people": ("Con người & bản thân", "People & yourself", "🙂"),
    "family": ("Gia đình & các mối quan hệ", "Family & relationships", "👨‍👩‍👧"),
    "feelings": ("Cảm xúc & tính cách", "Feelings & personality", "💛"),
    "body": ("Sức khoẻ & cơ thể", "Health & the body", "🩺"),
    "food": ("Ăn uống", "Food & drink", "🍜"),
    "home": ("Nhà cửa & đồ vật", "Home & objects", "🏠"),
    "clothes": ("Quần áo & màu sắc", "Clothes & colours", "👕"),
    "shopping": ("Mua sắm, tiền bạc & dịch vụ", "Shopping, money & services", "🛒"),
    "work": ("Công việc & nghề nghiệp", "Work & jobs", "💼"),
    "school": ("Trường học & ngôn ngữ", "School & language", "🎓"),
    "leisure": ("Giải trí & sở thích", "Free time & hobbies", "🎮"),
    "media": ("Tin tức, truyền thông & nghệ thuật", "News, media & the arts", "📰"),
    "travel": ("Du lịch, địa điểm & đi lại", "Travel, places & transport", "✈️"),
    "nature": ("Thiên nhiên, thời tiết & môi trường", "Nature, weather & environment", "🌿"),
    "time": ("Thời gian & sự kiện", "Time & events", "⏰"),
    "numbers": ("Số lượng & đo lường", "Numbers & measurement", "🔢"),
    "communication": ("Giao tiếp", "Communication", "💬"),
    "thinking": ("Tư duy & ý tưởng", "Thinking & ideas", "💡"),
    "society": ("Xã hội", "Society", "👥"),
    "science": ("Khoa học & kỹ thuật", "Science & technology", "🔬"),
    "actions": ("Hành động thường ngày", "Everyday actions", "🏃"),
    "describing": ("Miêu tả & tính chất", "Describing things", "✨"),
    "grammar": ("Từ chức năng & ngữ pháp", "Function words & grammar", "🧩"),
}

DOMAINS = {
    "everyday": ("Đời sống hằng ngày", "Everyday life", "🏠"),
    "business": ("Kinh doanh & kinh tế", "Business & economics", "💼"),
    "science": ("Khoa học", "Science", "🔬"),
    "technology": ("Công nghệ", "Technology", "💻"),
    "health": ("Y tế & sức khoẻ", "Health & medicine", "🩺"),
    "law_politics": ("Luật pháp & chính trị", "Law & politics", "⚖️"),
    "education": ("Giáo dục & ngôn ngữ", "Education & language", "🎓"),
    "environment": ("Môi trường & tự nhiên", "Environment & nature", "🌿"),
    "arts": ("Nghệ thuật & văn hoá", "Arts & culture", "🎨"),
    "sports": ("Thể thao", "Sports", "⚽"),
    "travel": ("Du lịch & giao thông", "Travel & transport", "✈️"),
    "media": ("Truyền thông", "Media", "📰"),
    "society": ("Xã hội & con người", "Society & people", "👥"),
    "academic": ("Học thuật (IELTS)", "Academic (IELTS)", "📚"),
}

# CEFR-J "CoreInventory"/"Threshold" categories -> (topic, domain)
CEFR_CATEGORY = {
    "personal identification": ("people", None), "personal information": ("people", None),
    "nationalities and countries": ("travel", "travel"),
    "free time, entertainment": ("leisure", None), "hobbies and pastimes": ("leisure", None),
    "leisure activities": ("leisure", None), "holidays": ("travel", "travel"),
    "work and jobs": ("work", "business"), "education": ("school", "education"), "language": ("school", "education"),
    "objects and rooms": ("home", None), "house and home, environment": ("home", None),
    "news, lifestyles and current affairs": ("media", "media"), "media": ("media", "media"),
    "film": ("media", "arts"), "books and literature": ("media", "arts"), "arts": ("media", "arts"), "art": ("media", "arts"),
    "things in the town, shops and shopping": ("travel", None), "shopping": ("shopping", None), "services": ("shopping", None),
    "food and drink": ("food", None),
    "travel": ("travel", "travel"), "travel and services vocab": ("travel", "travel"),
    "ways of travelling": ("travel", "travel"), "ways of traveling": ("travel", "travel"), "places": ("travel", None),
    "health and body care": ("body", "health"),
    "relations with other people": ("family", "society"), "family life": ("family", None),
    "clothes": ("clothes", None), "colours": ("clothes", None),
    "daily life": ("actions", None), "weather": ("nature", "environment"),
    "technical and legal language": ("science", "law_politics"), "scientific development": ("science", "science"),
}

LEXFILE_TOPIC = {
    "noun.food": "food", "verb.consumption": "food",
    "noun.animal": "nature", "noun.plant": "nature", "noun.object": "nature", "noun.phenomenon": "nature",
    "noun.substance": "nature", "verb.weather": "nature",
    "noun.body": "body", "verb.body": "body", "noun.state": "body",
    "noun.artifact": "home", "noun.person": "people", "noun.group": "society", "noun.location": "travel",
    "noun.communication": "communication", "verb.communication": "communication",
    "noun.cognition": "thinking", "verb.cognition": "thinking", "noun.motive": "thinking",
    "noun.feeling": "feelings", "verb.emotion": "feelings",
    "noun.time": "time", "noun.event": "time",
    "noun.quantity": "numbers", "noun.shape": "numbers", "noun.relation": "numbers",
    "noun.possession": "shopping", "verb.possession": "shopping",
    "noun.act": "actions", "verb.social": "society", "verb.competition": "leisure", "verb.creation": "actions",
    "verb.motion": "actions", "verb.contact": "actions", "verb.change": "actions", "verb.perception": "actions",
    "verb.stative": "actions", "noun.process": "science",
    "noun.attribute": "describing", "adj.all": "describing", "adj.pert": "describing", "adj.ppl": "describing",
    "adv.all": "describing",
}

LEXFILE_DOMAIN = {
    "noun.animal": "environment", "noun.plant": "environment", "noun.phenomenon": "environment",
    "verb.weather": "environment", "noun.body": "health", "verb.body": "health", "noun.possession": "business",
    "noun.substance": "science", "noun.process": "science",
}

DOMAIN_TOPIC = {}
for d, labels in {
    "law_politics": "law crime government politics tax terrorism military diplomacy",
    "arts": "music art literature poetry performing_arts dramaturgy photography architecture fine_arts dancing "
            "film cinema theater painting sculpture handicraft prosody",
    "technology": "computer_science computer electronics telecommunication printing engineering internet",
    "science": "chemistry biology physics mathematics statistics genetics astronomy geology botany zoology "
               "biochemistry geometry arithmetic optics electricity cosmology meteorology anthropology archeology",
    "health": "medicine anatomy physiology pathology psychiatry surgery dentistry psychology psychoanalysis drug",
    "business": "commerce economics commercial_enterprise stock_exchange accounting finance banking",
    "sports": "sport baseball golf football american_football basketball boxing tennis cricket soccer ice_hockey "
              "chess card_game game riding swimming",
    "travel": "air_travel seafaring navigation driving ship airplane aircraft car boat",
    "education": "linguistics grammar phonetics logic philosophy writing language",
    "environment": "ecology farming animal_husbandry mining plant animal",
    "society": "religion christianity islam judaism hinduism theology",
}.items():
    for label in labels.split():
        DOMAIN_TOPIC[label.replace("_", " ")] = d

# WordNet ancestors (hypernym chain, first member lemma) that place a word in a domain.
HYPERNYM_DOMAIN = {}
for d, names in {
    "business": "commerce|economy|finance|money|business|trade|market|company|enterprise|payment|financial gain|"
                "monetary unit|accounting|employment|occupation|businessperson|financial institution|tax|price|cost",
    "health": "disease|illness|medicine|medical care|drug|symptom|injury|health care|medical specialty|"
              "health professional|medical practitioner|treatment|disorder|hospital|body part|nutrient",
    "science": "science|scientific discipline|natural science|chemical element|chemical compound|scientist|"
               "scientific research|experiment|physical phenomenon",
    "technology": "machine|computer|electronic device|electrical device|software|telecommunication|engineering|"
                  "technology|information technology|computer network|electronic equipment",
    "law_politics": "law|crime|legal document|court|government|politics|legislature|election|police|military|"
                    "war|weapon|lawyer|politician|criminal|legal action|political system",
    "education": "education|school|educational institution|learning|teacher|student|examination|"
                 "course of study|language|linguistic unit|academic degree",
    "environment": "organism|natural object|body of water|geological formation|weather|atmospheric phenomenon|"
                   "pollution|environment|natural phenomenon|plant|animal|land|vegetation",
    "arts": "art|music|musical instrument|artist|musician|performance|show|literary composition|painting|dance|"
            "movie|artwork|writer|work of art|actress|performer|entertainer|singer|painter|musical composition",
    "sports": "sport|athletic game|athlete|team sport|sports equipment|field game|ball game",
    "travel": "vehicle|transport|journey|travel|conveyance|airport|station|traveler|accommodation|hotel|road",
    "media": "broadcasting|broadcast|press|publication|newspaper|magazine|television|journalist|mass media|"
             "advertisement|journalism",
    "society": "social group|religion|community|ethnic group|social relation|kin|society|organization|"
               "social control|social event",
    # Everyday anchors vote against specialised readings ("bread" = baked goods, not slang for money).
    "everyday": "food|foodstuff|baked goods|beverage|dish|meal|furniture|clothing|garment|home|room|"
                "household|kitchen utensil|toy|pet",
}.items():
    for n in names.split("|"):
        HYPERNYM_DOMAIN[n] = d

EXCLUDE_DOMAIN_TOPICS = {"sexual activity", "body waste"}
EXCLUDE_TAGS = {"vulgar", "offensive", "derogatory", "slur", "ethnic", "obsolete", "archaic", "dated", "rare",
                "historical", "dialectal", "nonstandard", "slang", "euphemistic", "humorous"}
HARD_EXCLUDE_TAGS = {"vulgar", "offensive", "derogatory", "slur", "ethnic"}
# Glosses that only point elsewhere; useless as a learner definition.
POINTER_GLOSS = re.compile(r"^(alternative|obsolete|archaic|dated|nonstandard|eye dialect|abbreviation|initialism|"
                           r"misspelling|synonym|plural|us|uk|british|american|canadian|australian)\b.*\b(of|spelling)\b|"
                           r"^used other than figuratively", re.I)
FUNCTION_POS = {"determiner", "preposition", "pronoun", "conjunction", "auxiliary verb", "modal verb",
                "number", "interjection", "be-verb", "do-verb", "have-verb", "infinitive-to"}

# CEFR-J pos -> Wiktionary block names / HND POS labels
POS_WIKT = {"noun": {"noun"}, "verb": {"verb"}, "adjective": {"adjective"}, "adverb": {"adverb"},
            "preposition": {"preposition"}, "pronoun": {"pronoun"}, "determiner": {"determiner", "article"},
            "conjunction": {"conjunction"}, "number": {"numeral", "num"}, "interjection": {"interjection"}}
POS_HND = {"noun": ("danh từ",), "verb": ("động từ", "ngoại động từ", "nội động từ"), "adjective": ("tính từ",),
           "adverb": ("phó từ", "trạng từ"), "preposition": ("giới từ",), "pronoun": ("đại từ",),
           "conjunction": ("liên từ",), "determiner": ("mạo từ", "từ hạn định", "tính từ"),
           "number": ("số từ", "tính từ"), "interjection": ("thán từ",)}
POS_SHORT = {"noun": "n", "verb": "v", "adjective": "adj", "adverb": "adv", "preposition": "prep",
             "pronoun": "pron", "determiner": "det", "conjunction": "conj", "number": "num", "interjection": "exclam"}
PARTICLES = set("up down out off in on over away back through along around about by for into after across "
                "together apart forward ahead".split())
# Wiktionary parts of speech that mark fixed expressions (as opposed to compositional noun compounds).
IDIOM_POS = {"phrase", "prepositional phrase", "verb", "adjective", "adverb", "interjection"}
PHRASE_POS = {"phrase", "prepositional phrase", "adverb", "conjunction", "preposition", "determiner", "pronoun"}
TOKEN = re.compile(r"[a-z]+(?:'[a-z]+)?")

QUOTAS = {"phrasal": 600, "idiom": 700, "phrase": 450, "sentence_per_level": {"A1": 140, "A2": 140, "B1": 140,
                                                                               "B2": 120, "C1": 60, "C2": 20}}


def log(*a):
    print(*a, flush=True)


def stable_id(kind: str, text: str) -> str:
    short = {"word": "w", "phrase": "p", "phrasal": "pv", "idiom": "id", "proverb": "pr", "sentence": "s"}[kind]
    slug = re.sub(r"[^a-z0-9]+", "-", text.lower()).strip("-")
    if len(slug) > 48 or kind == "sentence":
        slug = (slug[:32] + "-" + hashlib.sha1(text.encode()).hexdigest()[:8]).strip("-")
    return f"v:{short}:{slug}"


def clip(s: str, n: int) -> str:
    s = re.sub(r"\s+", " ", s or "").strip()
    return s if len(s) <= n else s[: n - 1].rsplit(" ", 1)[0] + "…"


# --------------------------------------------------------------------------- loaders

def load_cefr(cefrj: Path, octanove: Path) -> tuple[dict, dict]:
    """Returns {headword: {"pos": [...], "level": min level, "cats": [...]}} and {(headword,pos): level}."""
    words: dict[str, dict] = {}
    pos_level: dict[tuple[str, str], str] = {}
    for path in (cefrj, octanove):
        for r in csv.DictReader(open(path, encoding="utf-8")):
            level = (r.get("CEFR") or "").strip()[:2].upper()
            if level not in LV:
                continue
            cats = [r.get(k, "").strip().lower() for k in ("CoreInventory 1", "CoreInventory 2", "Threshold")]
            for hw in r["headword"].split("/"):
                hw = norm(hw)
                if not hw or not re.fullmatch(r"[a-z][a-z' .\-]*", hw):
                    continue
                w = words.setdefault(hw, {"pos": [], "level": level, "cats": []})
                pos = r["pos"].strip().lower()
                if pos not in w["pos"]:
                    w["pos"].append(pos)
                if LV[level] < LV[w["level"]]:
                    w["level"] = level
                    w["pos"].remove(pos)
                    w["pos"].insert(0, pos)  # primary pos = lowest level
                w["cats"].extend(c for c in cats if c)
                key = (hw, pos)
                if key not in pos_level or LV[level] < LV[pos_level[key]]:
                    pos_level[key] = level
    log(f"cefr: {len(words):,} headwords, levels {Counter(w['level'] for w in words.values())}")
    return words, pos_level


def load_wordnet(path: Path) -> tuple[dict, dict]:
    """lemma -> list of (pos, lexfile, [domain labels]) in sense order."""
    entry_lemma, entry_senses, syn_lex, syn_dom, sense_syn, syn_first = {}, defaultdict(list), {}, defaultdict(list), {}, {}
    hyper: dict[str, list[str]] = defaultdict(list)
    cur = None
    opener = gzip.open if str(path).endswith(".gz") else open
    with opener(path, "rb") as f:
        for ev, el in ET.iterparse(f, events=("start", "end")):
            if ev == "start":
                if el.tag == "LexicalEntry":
                    cur = el.get("id")
                continue
            t = el.tag
            if t == "Lemma":
                entry_lemma[cur] = (el.get("writtenForm"), el.get("partOfSpeech"))
            elif t == "Sense":
                sid, syn = el.get("id"), el.get("synset")
                sense_syn[sid] = syn
                entry_senses[cur].append(syn)
                for r in el.findall("SenseRelation"):
                    if r.get("relType") == "domain_topic":
                        syn_dom[syn].append(("sense", r.get("target")))
            elif t == "LexicalEntry":
                el.clear()
            elif t == "Synset":
                sid = el.get("id")
                syn_lex[sid] = el.get("lexfile")
                members = (el.get("members") or "").split()
                if members:
                    syn_first[sid] = members[0]
                for r in el.findall("SynsetRelation"):
                    rel = r.get("relType")
                    if rel == "domain_topic":
                        syn_dom[sid].append(("syn", r.get("target")))
                    elif rel in ("hypernym", "instance_hypernym"):
                        hyper[sid].append(r.get("target"))
                el.clear()

    def label(kind, target):
        s = target if kind == "syn" else sense_syn.get(target)
        e = syn_first.get(s)
        return (entry_lemma.get(e) or ("",))[0].lower()

    def ancestors(syn: str, depth: int = 10) -> list[str]:
        names, frontier, seen = [], [syn], {syn}
        for _ in range(depth):
            nxt = []
            for s_ in frontier:
                for h in hyper.get(s_, []):
                    if h not in seen:
                        seen.add(h)
                        nxt.append(h)
                        e = syn_first.get(h)
                        if e:
                            names.append(entry_lemma[e][0].lower())
            frontier = nxt
        return names

    out = defaultdict(list)
    for entry, syns in entry_senses.items():
        lemma, pos = entry_lemma.get(entry, (None, None))
        if not lemma:
            continue
        for i, syn in enumerate(syns):
            # Ancestors only for the two most frequent senses: rarer senses mislead classification.
            out[norm(lemma)].append((pos, syn_lex.get(syn), [label(k, t) for k, t in syn_dom.get(syn, [])],
                                     ancestors(syn) if i < 4 else []))
    log(f"wordnet: {len(out):,} lemmas")
    return out


# --------------------------------------------------------------------------- meaning helpers

def hnd_meanings(blocks: list[dict], pos: str | None) -> list[dict]:
    """Meanings of the HND block matching pos (falls back to the first block with meanings)."""
    wanted = POS_HND.get(pos or "", ())
    best = None
    for b in blocks:
        p = (b.get("p") or "").lower()
        ms = [m for m in b.get("m") or [] if m.get("t")]
        if not ms:
            continue
        if wanted and any(p.startswith(w) for w in wanted):
            return ms
        if best is None and p not in ("thành ngữ", "cụm từ"):
            best = ms
    if best is None:
        for b in blocks:
            ms = [m for m in b.get("m") or [] if m.get("t")]
            if ms:
                return ms
    return best or []


def vi_text(meanings: list[dict], n: int = 2) -> str:
    parts = []
    for m in meanings:
        t = re.sub(r"\(xem\)\s*\S+", "", m["t"]).strip(" ;,")
        if t and t not in parts:
            parts.append(t)
        if len(parts) >= n:
            break
    return clip("; ".join(parts), 90)


def wikt_gloss(data: dict, pos: str | None) -> tuple[str, list[str], set[str]]:
    """First usable English gloss for pos, its examples, and all tags of the entry."""
    wanted = POS_WIKT.get(pos or "", set())
    blocks = data.get("pos") or []
    tags = {t for b in blocks for s in b.get("s", []) for t in s.get("t", [])}
    ordered = [b for b in blocks if b.get("p") in wanted] + [b for b in blocks if b.get("p") not in wanted]
    for b in ordered:
        if b.get("of") or b.get("p") == "proper noun":
            continue
        for s in b.get("s", []):
            st = set(s.get("t", []))
            if st & EXCLUDE_TAGS or "form-of" in st or POINTER_GLOSS.search(s["g"]):
                continue
            return clip(s["g"], 150), s.get("x", []), tags
    return "", [], tags


def level_of_tokens(tokens: list[str], cefr: dict) -> int:
    lv = 0
    for t in tokens:
        if t in cefr:
            lv = max(lv, LV[cefr[t]["level"]])
        elif t.endswith("s") and t[:-1] in cefr:
            lv = max(lv, LV[cefr[t[:-1]]["level"]])
        elif t.endswith("ed") and (t[:-2] in cefr or t[:-1] in cefr):
            base = t[:-2] if t[:-2] in cefr else t[:-1]
            lv = max(lv, LV[cefr[base]["level"]])
        elif t.endswith("ing") and (t[:-3] in cefr or t[:-3] + "e" in cefr):
            base = t[:-3] if t[:-3] in cefr else t[:-3] + "e"
            lv = max(lv, LV[cefr[base]["level"]])
        else:
            lv = max(lv, LV["C1"])
    return lv


# --------------------------------------------------------------------------- build

class Builder:
    def __init__(self, args):
        self.cefr, self.pos_level = load_cefr(args.cefrj, args.octanove)
        self.wn = load_wordnet(args.wordnet)
        self.hnd = load_hnd(args.hnd)
        self.pack = sqlite3.connect(f"file:{args.pack}?mode=ro", uri=True)
        self.items: dict[str, dict] = {}
        self.sentence_index = self._index_sentences()
        self.used_sentences: set[str] = set()

    def entry(self, lc: str):
        row = self.pack.execute("SELECT ipa_us, ipa_uk, freq, level, data FROM headword WHERE lc = ?", (lc,)).fetchone()
        if not row:
            return None
        ipa = row[0] or row[1] or ""
        m = re.match(r"\s*(/[^/]+/)", ipa)
        return {"ipa": m.group(1) if m else "", "freq": row[2] or 0, "list": row[3], "data": json.loads(row[4])}

    def _index_sentences(self) -> dict[str, list[tuple[int, str, str]]]:
        idx = defaultdict(list)
        for en, vi in self.pack.execute("SELECT en, vi FROM sentence"):
            if not (12 <= len(en) <= 80) or not vi:
                continue
            for tok in set(TOKEN.findall(en.lower())):
                idx[tok].append((len(en), en, vi))
        for v in idx.values():
            v.sort()
        log(f"sentences indexed: {len(idx):,} tokens")
        return idx

    def example_for(self, text: str, hnd_ms: list[dict], wikt_x: list[str]) -> tuple[str, str]:
        toks = text.lower().split()
        if len(toks) == 1:
            for _, en, vi in self.sentence_index.get(toks[0], [])[:40]:
                if en not in self.used_sentences:
                    self.used_sentences.add(en)
                    return en, vi
        for m in hnd_ms:
            for x in m.get("x") or []:
                if len(x) == 2 and x[1] and 8 <= len(x[0]) <= 70:
                    return x[0][:1].upper() + x[0][1:], x[1]
        for x in wikt_x:
            if len(x) <= 110:
                return x, ""
        return "", ""

    def classify(self, lemma: str, pos: str | None, cats: list[str], tokens: list[str],
                 gloss: str = "") -> tuple[str, str, bool]:
        """(topic, domain, excluded). Domain priority: WordNet domain_topic > WordNet hypernyms of the most
        frequent sense > CEFR-J category > lexfile. Topic: CEFR-J category > lexfile > head noun of the phrase."""
        cat_topic = cat_domain = None
        for c in cats:
            if c in CEFR_CATEGORY:
                t, d = CEFR_CATEGORY[c]
                cat_topic = cat_topic or t
                cat_domain = cat_domain or d
        wn_pos = {"noun": "n", "verb": "v", "adjective": "a", "adverb": "r"}.get(pos or "")
        senses = [s_ for s_ in self.wn.get(lemma, []) if wn_pos is None or s_[0] == wn_pos or (wn_pos == "a" and s_[0] == "s")]
        # OEWN does not order senses by frequency, so senses vote: each of the first four contributes the domain
        # of its domain_topic label or of its nearest anchored hypernym ("doctor": theologian / physician / play).
        if senses and len(senses) <= 2 and any(d in EXCLUDE_DOMAIN_TOPICS for d in senses[0][2]):
            return "", "", True
        votes = []
        for _, _, doms, anc in senses[:4]:
            d = next((DOMAIN_TOPIC[x] for x in doms if x in DOMAIN_TOPIC), None)
            d = d or next((HYPERNYM_DOMAIN[a] for a in [lemma] + anc if a in HYPERNYM_DOMAIN), None)
            if d:
                votes.append(d)
        # The learner-facing gloss (Wiktionary's first sense) is the best frequency signal we have: anchor
        # words in it count double ("bank": "an institution where one can place and borrow money").
        first_clause = re.split(r"[;.(]", gloss, maxsplit=1)[0]
        gloss_words = set(TOKEN.findall(first_clause.lower()))
        for anchor, d in HYPERNYM_DOMAIN.items():
            if " " not in anchor and anchor in gloss_words:
                votes += [d, d]
        domain = None
        if votes:
            ranked = Counter(votes).most_common()
            top = [d for d, n in ranked if n == ranked[0][1]]
            domain = "everyday" if "everyday" in top else top[0]
        lexfile = senses[0][1] if senses else None
        domain = domain or cat_domain or LEXFILE_DOMAIN.get(lexfile)
        topic = cat_topic or LEXFILE_TOPIC.get(lexfile)
        if pos in FUNCTION_POS:
            topic = topic or "grammar"
        if not topic and tokens:
            nouns_first = sorted(tokens, key=lambda t: 0 if t in self.cefr and self.cefr[t]["pos"][0] == "noun" else 1)
            for t in nouns_first:
                if t in self.cefr and t != lemma:
                    tt, _, _ = self.classify(t, self.cefr[t]["pos"][0], self.cefr[t]["cats"], [])
                    if tt and tt not in ("grammar", "describing", "actions"):
                        topic = tt
                        break
        topic = topic or ("actions" if pos == "verb" else "describing" if pos in ("adjective", "adverb") else "communication")
        return topic, domain or "everyday", False

    def add(self, kind, text, level, pos, topic, domain, vi, en, ipa, ex, freq):
        iid = stable_id(kind, text)
        if iid in self.items or not vi:
            return False
        self.items[iid] = {
            "id": iid, "type": kind, "text": text, "ipa": ipa, "pos": pos or "", "level": LEVELS[level],
            "topic": topic, "domain": domain, "vi": vi, "en": en, "ex_en": ex[0], "ex_vi": ex[1], "freq": freq,
        }
        return True

    # ---- words -------------------------------------------------------------
    def build_words(self):
        skipped = Counter()
        for hw, w in self.cefr.items():
            pos = w["pos"][0]
            e = self.entry(hw)
            hnd_blocks = self.hnd.get(hw, [])
            ms = hnd_meanings(hnd_blocks, pos)
            vi = vi_text(ms)
            if not vi and e:
                tr = (e["data"].get("vi") or [])
                vi = clip(", ".join(tr[0]["t"]), 90) if tr else ""
            if not vi:
                skipped["no_vi"] += 1
                continue
            en, wx, _ = wikt_gloss(e["data"], pos) if e else ("", [], set())
            if not en:
                wn_def = next((s for s in (e["data"].get("wn") if e else []) or []), None)
                en = clip(wn_def["d"], 150) if wn_def else ""
            topic, domain, excluded = self.classify(hw, pos, w["cats"], hw.split(), en)
            if excluded:
                skipped["excluded"] += 1
                continue
            if domain == "everyday" and e and e["list"] == "nawl":
                domain = "academic"
            kind = "phrase" if " " in hw else "word"
            pos_label = ", ".join(POS_SHORT.get(p, p) for p in w["pos"][:3])
            self.add(kind, hw, LV[w["level"]], pos_label, topic, domain, vi, en,
                     e["ipa"] if e else "", self.example_for(hw, ms, wx), e["freq"] if e else 0)
        log(f"words: {sum(1 for i in self.items.values() if i['type'] in ('word', 'phrase')):,} (skipped {dict(skipped)})")

    # ---- multi-word expressions ---------------------------------------------
    def candidates(self):
        """HND phrase keys and Wiktionary multi-word entries, with their best Vietnamese meaning."""
        seen = set()
        for key, blocks in self.hnd.items():
            if " " not in key:
                continue
            seen.add(key)
            yield key, blocks
        for (lc,) in self.pack.execute("SELECT lc FROM headword WHERE lc LIKE '% %' AND preview_vi IS NOT NULL"):
            if lc not in seen:
                yield lc, []

    def build_expressions(self):
        pools = defaultdict(list)
        for key, blocks in self.candidates():
            toks = key.split()
            if len(toks) > 9 or not all(TOKEN.fullmatch(t) for t in toks):
                continue
            e = self.entry(key)
            data = e["data"] if e else {}
            ps = {b.get("p") for b in data.get("pos", [])}
            en, wx, tags = wikt_gloss(data, None)
            if tags & HARD_EXCLUDE_TAGS:
                continue
            ms = []
            for b in blocks or data.get("hnd", []):
                ms.extend(m for m in b.get("m", []) if m.get("t"))
            vi = vi_text(ms)
            if not vi:
                tr = data.get("vi") or []
                vi = clip(", ".join(tr[0]["t"]), 90) if tr else ""
            if not vi:
                continue
            freq = e["freq"] if e else 0
            if "proverb" in ps:
                kind = "proverb"
            elif len(toks) in (2, 3) and toks[-1] in PARTICLES and (toks[0] in self.cefr and "verb" in self.cefr[toks[0]]["pos"] or "verb" in ps):
                kind = "phrasal"
            elif en and ("idiomatic" in tags or (blocks and ps & IDIOM_POS)):
                kind = "idiom"
            elif en and ps & PHRASE_POS and not ps & {"noun", "proper noun"}:
                kind = "phrase"
            else:
                continue
            # Rank: attested in both Wiktionary and HND first (canonical expressions), then by frequency.
            canonical = 1 if (blocks and e and data.get("pos")) else 0
            pools[kind].append((canonical, freq, key, vi, en, wx, ms, e))
        added = Counter()
        for kind, pool in pools.items():
            pool.sort(key=lambda r: (-r[0], -r[1]))
            limit = QUOTAS.get(kind, 10_000)
            chosen = pool[:limit]
            by_freq = sorted(chosen, key=lambda r: -r[1])
            rank = {r[2]: i / max(1, len(by_freq) - 1) for i, r in enumerate(by_freq)}
            for _, freq, key, vi, en, wx, ms, e in pool:
                if added[kind] >= limit:
                    break
                toks = key.split()
                # wordfreq estimates phrase frequency from its words, so absolute values are inflated; use the
                # item's rank within its type instead, floored by the level of the words it is made of.
                q = rank[key]
                by_words = level_of_tokens([t for t in toks if t not in PARTICLES], self.cefr)
                if kind == "phrasal":
                    lv = max(level_of_tokens(toks[:1], self.cefr), 1 if q < .25 else 2 if q < .55 else 3 if q < .85 else 4)
                elif kind == "idiom":
                    lv = max(min(by_words + 1, 5), 2 if q < .3 else 3 if q < .65 else 4 if q < .9 else 5)
                elif kind == "proverb":
                    lv = max(by_words, 3 if q < .5 else 4 if q < .85 else 5)
                else:
                    lv = max(by_words, 0 if q < .2 else 1 if q < .45 else 2 if q < .7 else 3 if q < .9 else 4)
                lv = min(lv, 5)
                topic, domain, excluded = self.classify(key, "verb" if kind == "phrasal" else None, [], toks, en)
                if kind == "phrasal":
                    topic = "actions"
                if excluded:
                    continue
                if self.add(kind, key, lv, "phrasal verb" if kind == "phrasal" else kind, topic, domain, vi, en,
                            e["ipa"] if e and kind == "phrasal" else "", self.example_for(key, ms, wx), freq):
                    added[kind] += 1
        log(f"expressions: {dict(added)} (pools: { {k: len(v) for k, v in pools.items()} })")

    # ---- sentences ----------------------------------------------------------
    def build_sentences(self):
        by_level = defaultdict(list)
        for en, vi in self.pack.execute("SELECT en, vi FROM sentence"):
            if en in self.used_sentences or not (15 <= len(en) <= 70) or not vi:
                continue
            words = TOKEN.findall(en.lower())
            if len(words) < 4 or any(c.isdigit() for c in en) or re.search(r"\b[A-Z][a-z]+\b", en[1:]):
                continue  # skip numbers and names: they don't generalise
            lv = level_of_tokens(words, self.cefr)
            by_level[LEVELS[lv]].append((len(en), en, vi, words))
        added = 0
        for level, quota in QUOTAS["sentence_per_level"].items():
            for _, en, vi, words in sorted(by_level[level])[:quota]:
                content = [w for w in words if w in self.cefr and self.cefr[w]["pos"][0] in ("noun", "verb", "adjective")]
                topic, domain, excluded = self.classify(content[0], self.cefr[content[0]]["pos"][0],
                                                        self.cefr[content[0]]["cats"], []) if content else ("communication", "everyday", False)
                if excluded:
                    continue
                if self.add("sentence", en, LV[level], "sentence", topic, "everyday", vi, "", "", ("", ""), 0):
                    added += 1
        log(f"sentences: {added}")

    def write(self, out: Path):
        out.parent.mkdir(parents=True, exist_ok=True)
        out.unlink(missing_ok=True)
        db = sqlite3.connect(out)
        db.executescript("""
        CREATE TABLE meta(key TEXT PRIMARY KEY, value TEXT NOT NULL);
        CREATE TABLE category(kind TEXT NOT NULL, id TEXT NOT NULL, name_vi TEXT NOT NULL, name_en TEXT NOT NULL,
                              emoji TEXT NOT NULL, ord INTEGER NOT NULL, PRIMARY KEY(kind, id));
        CREATE TABLE item(id TEXT PRIMARY KEY, type TEXT NOT NULL, text TEXT NOT NULL, ipa TEXT NOT NULL,
                          pos TEXT NOT NULL, level TEXT NOT NULL, topic TEXT NOT NULL, domain TEXT NOT NULL,
                          meaning_vi TEXT NOT NULL, meaning_en TEXT NOT NULL, example_en TEXT NOT NULL,
                          example_vi TEXT NOT NULL, freq INTEGER NOT NULL, ord INTEGER NOT NULL);
        CREATE INDEX item_level_topic ON item(level, topic, ord);
        CREATE INDEX item_level_domain ON item(level, domain, ord);
        CREATE INDEX item_level_type ON item(level, type, ord);
        """)
        for kind, table in (("type", TYPES), ("topic", TOPICS), ("domain", DOMAINS)):
            db.executemany("INSERT INTO category VALUES (?,?,?,?,?,?)",
                           [(kind, k, v[0], v[1], v[2], i) for i, (k, v) in enumerate(table.items())])
        rows = sorted(self.items.values(), key=lambda i: (LV[i["level"]], -i["freq"], i["text"]))
        db.executemany("INSERT INTO item VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?)", [
            (i["id"], i["type"], i["text"], i["ipa"], i["pos"], i["level"], i["topic"], i["domain"], i["vi"],
             i["en"], i["ex_en"], i["ex_vi"], i["freq"], n) for n, i in enumerate(rows)])
        counts = {
            "total": len(rows),
            "by_type": dict(Counter(i["type"] for i in rows)),
            "by_level": dict(sorted(Counter(i["level"] for i in rows).items())),
            "by_topic": dict(Counter(i["topic"] for i in rows).most_common()),
            "by_domain": dict(Counter(i["domain"] for i in rows).most_common()),
            "with_example": sum(1 for i in rows if i["ex_en"]),
            "with_ipa": sum(1 for i in rows if i["ipa"]),
        }
        meta = {
            "schema_version": "1",
            "counts": json.dumps(counts, ensure_ascii=False),
            "sources": "CEFR-J Vocabulary Profile 1.5 (Tono Laboratory, TUFS); Octanove Vocabulary Profile C1/C2 1.0 "
                       "(CC BY-SA 4.0); Wiktionary (CC BY-SA 4.0); Open English WordNet (CC BY 4.0); "
                       "Tatoeba (CC BY 2.0 FR); Hồ Ngọc Đức FVDP (GPL-2.0)",
        }
        db.executemany("INSERT INTO meta VALUES (?,?)", meta.items())
        db.commit()
        db.execute("VACUUM")
        db.close()
        log(json.dumps(counts, ensure_ascii=False, indent=1))
        log(f"wrote {out} ({out.stat().st_size / 1e6:.1f} MB)")


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--cefrj", type=Path, required=True)
    ap.add_argument("--octanove", type=Path, required=True)
    ap.add_argument("--pack", type=Path, required=True)
    ap.add_argument("--hnd", type=Path, required=True)
    ap.add_argument("--wordnet", type=Path, required=True)
    ap.add_argument("--out", type=Path, default=Path("app/src/main/assets/vocab/vocab.db"))
    a = ap.parse_args(argv)
    b = Builder(a)
    b.build_words()
    b.build_expressions()
    b.build_sentences()
    b.write(a.out)


if __name__ == "__main__":
    main()
