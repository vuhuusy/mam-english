"""Fast end-to-end test of build_dict.py on tiny fixtures shaped like the real sources.
Run: python3 scripts/dictionary/test_build_dict.py [--hnd path/to/EVDatabase.db]
"""
import argparse
import bz2
import gzip
import json
import sqlite3
import sys
import tempfile
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
import build_dict  # noqa: E402

WIKT = [
    {"word": "run", "lang": "English", "lang_code": "en", "pos": "verb",
     "sounds": [{"ipa": "/ɹʌn/", "tags": ["UK", "US"]}, {"audio": "en-us-run.ogg"}],
     "senses": [
         {"glosses": ["To move swiftly on foot."], "examples": [{"text": "She runs every morning.", "type": "example"},
                                                               {"text": "Long old quote", "type": "quotation"}]},
         {"glosses": ["To manage or operate."], "tags": ["transitive"]}],
     "translations": [{"lang": "Vietnamese", "lang_code": "vi", "word": "chạy", "sense": "to move swiftly"},
                      {"lang": "French", "lang_code": "fr", "word": "courir"}]},
    {"word": "run", "lang": "English", "lang_code": "en", "pos": "noun",
     "senses": [{"glosses": ["An act of running."]}]},
    {"word": "ran", "lang": "English", "lang_code": "en", "pos": "verb",
     "senses": [{"glosses": ["simple past of run"], "tags": ["form-of", "past"], "form_of": [{"word": "run"}]}]},
    {"word": "May", "lang": "English", "lang_code": "en", "pos": "name",
     "senses": [{"glosses": ["The fifth month of the year."]}],
     "sounds": [{"ipa": "/meɪ/", "tags": ["US"]}, {"ipa": "/meɪ/", "tags": ["UK"]}]},
    {"word": "may", "lang": "English", "lang_code": "en", "pos": "verb",
     "senses": [{"glosses": ["To be permitted to."]}],
     "translations": [{"lang": "Vietnamese", "code": "vi", "word": "có thể"}]},
    {"word": "laufen", "lang": "German", "lang_code": "de", "pos": "verb", "senses": [{"glosses": ["to run"]}]},
    {"word": "environment", "lang": "English", "lang_code": "en", "pos": "noun",
     "sounds": [{"ipa": "/ɪnˈvaɪ.ɹən.mənt/", "tags": ["UK"]}, {"ipa": "/ɪnˈvaɪɹ.ən.mənt/", "tags": ["US"]}],
     "senses": [{"glosses": ["The surroundings of an organism."]}]},
    {"redirect": "Runs", "title": "runs"},
]

WORDNET = """<?xml version="1.0" encoding="UTF-8"?>
<LexicalResource>
 <Lexicon id="oewn" label="Open English WordNet" language="en" version="2025">
  <LexicalEntry id="oewn-run-v"><Lemma writtenForm="run" partOfSpeech="v"/>
   <Sense id="oewn-run__2.38.00" synset="oewn-01926311-v"/></LexicalEntry>
  <LexicalEntry id="oewn-sprint-v"><Lemma writtenForm="sprint" partOfSpeech="v"/>
   <Sense id="oewn-sprint__2.38.00" synset="oewn-01926311-v"/></LexicalEntry>
  <LexicalEntry id="oewn-increase-v"><Lemma writtenForm="increase" partOfSpeech="v"/>
   <Sense id="oewn-increase__2.30.00" synset="oewn-00156601-v"><SenseRelation relType="antonym" target="oewn-decrease__2.30.00"/></Sense></LexicalEntry>
  <LexicalEntry id="oewn-decrease-v"><Lemma writtenForm="decrease" partOfSpeech="v"/>
   <Sense id="oewn-decrease__2.30.00" synset="oewn-00151689-v"/></LexicalEntry>
  <Synset id="oewn-01926311-v" partOfSpeech="v" members="oewn-run-v oewn-sprint-v"><Definition>move fast by using one's feet</Definition><Example>Don't run--you'll be out of breath</Example></Synset>
  <Synset id="oewn-00156601-v" partOfSpeech="v" members="oewn-increase-v"><Definition>become bigger or greater in amount</Definition></Synset>
  <Synset id="oewn-00151689-v" partOfSpeech="v" members="oewn-decrease-v"><Definition>decrease in size, extent, or range</Definition></Synset>
 </Lexicon>
</LexicalResource>
"""


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--hnd", type=Path)
    a = ap.parse_args()
    with tempfile.TemporaryDirectory() as d:
        d = Path(d)
        wikt = d / "wikt.jsonl.gz"
        with gzip.open(wikt, "wt", encoding="utf-8") as f:
            for e in WIKT:
                f.write(json.dumps(e, ensure_ascii=False) + "\n")
        wn = d / "wn.xml.gz"
        with gzip.open(wn, "wt", encoding="utf-8") as f:
            f.write(WORDNET)
        ngsl = d / "ngsl.csv"
        ngsl.write_text("Lemma,SFI,U,D\nrun,70,1,1\nmay,60,1,1\n", encoding="utf-8")
        nawl = d / "nawl.csv"
        nawl.write_text("Word,SFI\nenvironment,55\n", encoding="utf-8")
        eng = d / "eng.tsv.bz2"
        vie = d / "vie.tsv.bz2"
        links = d / "links.tsv.bz2"
        eng.write_bytes(bz2.compress("1\teng\tI run every day.\n2\teng\tThe environment matters.\n".encode()))
        vie.write_bytes(bz2.compress("10\tvie\tTôi chạy mỗi ngày.\n".encode()))
        links.write_bytes(bz2.compress(b"1\t10\n10\t1\n"))
        hnd = a.hnd
        if hnd is None:
            hnd = d / "hnd.db"
            c = sqlite3.connect(hnd)
            c.execute("CREATE TABLE av(id INTEGER PRIMARY KEY, word TEXT, html TEXT, description TEXT, pronounce TEXT)")
            c.execute("INSERT INTO av(word, html) VALUES (?,?)", ("run",
                "<h1>run</h1><h3><i>/rʌn/</i></h3><h2>danh từ</h2><ul><li>sự chạy<ul style=\"list-style-type:circle\">"
                "<li>at a run:<i> đang chạy</i></li></ul></li><li>cuộc hành trình ngắn</li></ul>"
                "<h2>nội động từ</h2><ul><li>chạy</li></ul>"
                "<h2>thành ngữ</h2><ul><li>to run out of<ul><li>hết, cạn<ul><li>we ran out of milk:<i> chúng tôi hết sữa</i></li></ul></li></ul></li></ul>"))
            c.execute("INSERT INTO av(word, html) VALUES (?,?)", ("take off",
                "<h1>take off</h1><h3><i>//</i></h3>* nội động từ, bỏ(mũ), cởi(quần áo)<br/>"))
            c.commit()
            c.close()
        out = d / "dict.sqlite"
        rc = build_dict.main([
            "--wiktionary", str(wikt), "--wordnet", str(wn), "--ngsl", str(ngsl), "--nawl", str(nawl),
            "--tatoeba-eng", str(eng), "--tatoeba-vie", str(vie), "--tatoeba-links", str(links),
            "--hnd", str(hnd), "--out", str(out), "--work", str(d / "work"), "--version", "test"])
        assert rc == 0
        con = sqlite3.connect(out)
        meta = dict(con.execute("SELECT key, value FROM meta"))
        assert meta["schema_version"] == "1", meta

        row = con.execute("SELECT id, word, ipa_us, ipa_uk, level, preview_vi, preview_en, data FROM headword WHERE lc='run'").fetchone()
        assert row, "run missing"
        data = json.loads(row[7])
        assert row[2] == "/ɹʌn/" and row[4] == "ngsl", row
        assert {b["p"] for b in data["pos"]} == {"verb", "noun"}, data["pos"]
        verb = next(b for b in data["pos"] if b["p"] == "verb")
        assert verb["s"][0]["x"] == ["She runs every morning."], verb  # quotation dropped
        assert data["vi"] == [{"s": "to move swiftly", "t": ["chạy"]}], data["vi"]
        assert data["hnd"][0]["p"] == "danh từ" and data["hnd"][0]["m"][0]["x"][0] == ["at a run", "đang chạy"], data["hnd"]
        if a.hnd is None:
            ph = next(b for b in data["hnd"] if b.get("p") == "thành ngữ")["ph"][0]
            assert ph["e"] == "to run out of" and ph["m"][0]["t"] == "hết, cạn", ph
            assert ph["m"][0]["x"] == [["we ran out of milk", "chúng tôi hết sữa"]], ph
        assert data["wn"][0]["syn"] == ["sprint"], data["wn"]
        assert row[5] and row[6], row

        ran = json.loads(con.execute("SELECT data FROM headword WHERE lc='ran'").fetchone()[0])
        assert ran["pos"][0]["of"] == "run", ran

        may = con.execute("SELECT word, data FROM headword WHERE lc='may'").fetchone()
        assert may[0] == "may", may  # lowercase spelling preferred; proper noun merged in
        assert len(json.loads(may[1])["pos"]) == 2

        assert con.execute("SELECT level FROM headword WHERE lc='environment'").fetchone()[0] == "nawl"
        inc = json.loads(con.execute("SELECT data FROM headword WHERE lc='increase'").fetchone()[0])
        assert inc["wn"][0]["ant"] == ["decrease"], inc
        assert con.execute("SELECT count(*) FROM headword WHERE lc='laufen'").fetchone()[0] == 0

        take = json.loads(con.execute("SELECT data FROM headword WHERE lc='take off'").fetchone()[0])
        assert "cởi" in take["hnd"][0]["m"][0]["t"], take

        vi_hit = con.execute("SELECT h.word FROM vi_fts JOIN headword h ON h.id = vi_fts.docid WHERE vi_fts MATCH 'chạy'").fetchall()
        assert ("run",) in vi_hit, vi_hit
        sent = con.execute("SELECT s.en, s.vi FROM sentence_fts JOIN sentence s ON s.id = sentence_fts.docid WHERE sentence_fts MATCH 'running'").fetchall()
        assert sent == [("I run every day.", "Tôi chạy mỗi ngày.")], sent  # porter stemming
        n = con.execute("SELECT count(*) FROM headword").fetchone()[0]
        print(f"OK — {n} headwords, meta={ {k: v for k, v in meta.items() if k.startswith('count_')} }")


if __name__ == "__main__":
    main()
