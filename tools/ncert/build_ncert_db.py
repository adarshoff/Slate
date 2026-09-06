"""
Build the on-device NCERT knowledge pack (SQLite + FTS5) for Slate.

  python build_ncert_db.py --set starter        # 4 books, quick
  python build_ncert_db.py --set core --out ncert.db
  python build_ncert_db.py --set full            # everything in catalog.py

Downloads chapter PDFs (resumable, cached under ./pdfs), extracts text with
PyMuPDF, splits into passages, tags exercises, and writes:

  chapters(id, class, subject, book, code, chapter_no, title)
  passages(id, chapter_id, kind, ord, text)          kind = body | exercise | summary

  meta(key, value)

Copy the resulting .db to  app/src/main/assets/ncert.db  (starter) and/or host
per-set packs for download.
"""
import argparse
import os
import re
import sqlite3
import sys
import time

import requests

sys.path.insert(0, os.path.dirname(__file__))
from catalog import SETS  # noqa: E402

import fitz  # PyMuPDF  # noqa: E402

PDF_DIR = os.path.join(os.path.dirname(__file__), "pdfs")
UA = {"User-Agent": "Mozilla/5.0 (SlateNCERTBuilder/1.0)"}
SOURCES = [
    "https://ncert.nic.in/textbook/pdf/{code}{nn}.pdf",
    "https://archive.org/download/ncert-{code}/{code}{nn}.pdf",
]

EX_RE = re.compile(r"^\s*(EXERCISE|Exercise|QUESTIONS|EXERCISES|प्रश्नावली|अभ्यास)\b")
SUM_RE = re.compile(r"^\s*(SUMMARY|What\s+have\s+you\s+learnt|Points?\s+to\s+Remember|WHAT\s+WE\s+HAVE\s+LEARNT|Key\s+words)", re.I)
WS_RE = re.compile(r"[ \t]+")
DROP_RE = re.compile(
    r"^(Reprint|Rationalised)\s+\d{4}|^\d{1,3}$|^Chapter\s*$|^\s*Fig\.?\s|^Activity\s+\d|^\W{0,3}$",
    re.I,
)
CAPS_HEADER = re.compile(r"^[A-Z0-9 ,.'&()\-]{3,40}$")


def fetch_pdf(code: str, ch: int) -> bytes | None:
    nn = f"{ch:02d}"
    cache = os.path.join(PDF_DIR, f"{code}{nn}.pdf")
    if os.path.exists(cache) and os.path.getsize(cache) > 2000:
        return open(cache, "rb").read()
    for tmpl in SOURCES:
        url = tmpl.format(code=code, nn=nn)
        try:
            r = requests.get(url, headers=UA, timeout=40)
            if r.status_code == 200 and r.content[:4] == b"%PDF" and len(r.content) > 5000:
                os.makedirs(PDF_DIR, exist_ok=True)
                open(cache, "wb").write(r.content)
                return r.content
        except Exception as e:
            print(f"    ! {url} -> {e}")
        time.sleep(0.4)
    return None


def page_blocks(doc):
    """All paragraph-ish text blocks across the chapter, in reading order."""
    out = []
    for page in doc:
        blocks = sorted(page.get_text("blocks"), key=lambda b: (round(b[1] / 8), b[0]))
        for b in blocks:
            txt = WS_RE.sub(" ", b[4].replace("\n", " ")).strip()
            if txt:
                out.append(txt)
    return out


def title_from_fonts(doc, fallback: str) -> str:
    """Chapter title = the run of largest-font lines near the top of page 1-2."""
    lines = []  # (size, y, text)
    for page in list(doc)[:2]:
        for block in page.get_text("dict").get("blocks", []):
            for line in block.get("lines", []):
                t = "".join(s.get("text", "") for s in line.get("spans", [])).strip()
                if not t or not any(c.isalpha() for c in t):
                    continue
                sz = max((s.get("size", 0) for s in line.get("spans", [])), default=0)
                y = line.get("bbox", [0, 0, 0, 0])[1]
                lines.append((round(sz, 1), y, t))
        if lines:
            break
    if not lines:
        return fallback
    top = max(s for s, _, _ in lines)
    picked = [t for s, y, t in sorted(lines, key=lambda r: r[1]) if s >= top - 0.6]
    title = " ".join(picked).strip()
    # PDFs often render the title twice (bold overlay) -> "Give and Take Give and Take"
    words = title.split()
    if len(words) % 2 == 0 and words[: len(words) // 2] == words[len(words) // 2:]:
        title = " ".join(words[: len(words) // 2])
    title = re.sub(r"\b(\w+)\s+\1\b", r"\1", title)  # "Filling Filling" -> "Filling"
    title = re.sub(r"^\s*(chapter\s*\d*|\d+)\s*", "", title, flags=re.I)
    title = re.sub(r"\s+[A-Z]$", "", title)            # trailing drop-cap letter
    title = re.sub(r"\s*[\d.]+\s*$", "", title).strip(" -:–=")
    low = title.lower()
    for junk in ("reprint", "rationalised", "contents", "activity", "fig.", "fig ",
                 "table", "example", "in everyday life", "let us", "area of"):
        if low.startswith(junk):
            return fallback
    if len(title) < 4 or len(title) > 80 or "=" in title:
        return fallback
    if title.isupper():
        title = title.title()
    return title


def usable(block: str) -> bool:
    if len(block) < 25:
        return False
    if DROP_RE.match(block):
        return False
    letters = sum(c.isalpha() for c in block)
    return letters >= 15 and letters / len(block) > 0.55


def split_passages(blocks):
    """Group blocks into (kind, text) passages of ~60-320 words."""
    kind = "body"
    buf, wc = [], 0

    def flush():
        nonlocal buf, wc
        if buf:
            joined = " ".join(buf).strip()
            if len(joined.split()) >= 12:
                yield_val = (kind, joined)
            else:
                yield_val = None
            buf, wc = [], 0
            return yield_val
        return None

    for raw in blocks:
        block = raw.strip()
        if not usable(block):
            continue
        if EX_RE.match(block):
            r = flush();  # noqa
            if r: yield r
            kind = "exercise"
        elif SUM_RE.match(block):
            r = flush()
            if r: yield r
            kind = "summary"
        w = len(block.split())
        if wc + w > 320 and buf:
            r = flush()
            if r: yield r
        buf.append(block); wc += w
        if wc >= 90 and block.rstrip().endswith((".", "?", "!", "।", '."', ".”")):
            r = flush()
            if r: yield r
    r = flush()
    if r: yield r


def chapter_title(blocks, subject: str, fallback: str) -> str:
    subj = subject.lower()
    for b in blocks[:15]:
        b = re.sub(r"^\d+[.\s]*", "", b.strip())
        low = b.lower()
        if not (4 < len(b) < 70):
            continue
        if low in (subj, "chapter", "mathematics", "science", "contents"):
            continue
        if b.isupper() and len(b.split()) <= 2:
            continue
        if CAPS_HEADER.match(b) and len(b.split()) >= 2:
            return b.title()
        if b[0].isupper() and not b.endswith((".", ",")):
            return b
    return fallback


def build(rows, out_path: str):
    if os.path.exists(out_path):
        os.remove(out_path)
    db = sqlite3.connect(out_path)
    db.executescript(
        """
        CREATE TABLE chapters(
          id INTEGER PRIMARY KEY, class INT, subject TEXT, book TEXT,
          code TEXT, chapter_no INT, title TEXT);
        CREATE TABLE passages(
          id INTEGER PRIMARY KEY, chapter_id INT, kind TEXT, ord INT, text TEXT);
        CREATE INDEX ix_pass_ch ON passages(chapter_id);
        CREATE TABLE meta(key TEXT PRIMARY KEY, value TEXT);
        """
    )
    n_ch = n_pa = 0
    for cls, subject, book, code, maxch, lang in rows:
        print(f"\n== Class {cls} {subject}: {book} [{code}] ==")
        misses = 0
        for ch in range(1, maxch + 1):
            data = fetch_pdf(code, ch)
            if not data:
                misses += 1
                if misses >= 2 and ch > 3:
                    break
                continue
            misses = 0
            try:
                doc = fitz.open(stream=data, filetype="pdf")
                blocks = page_blocks(doc)
                title = title_from_fonts(doc, chapter_title(blocks, subject, f"Chapter {ch}"))
                doc.close()
            except Exception as e:
                print(f"    ! extract ch{ch}: {e}")
                continue
            if sum(len(b) for b in blocks) < 600:
                continue
            cur = db.execute(
                "INSERT INTO chapters(class,subject,book,code,chapter_no,title) VALUES(?,?,?,?,?,?)",
                (cls, subject, book, code, ch, title),
            )
            cid = cur.lastrowid
            n_ch += 1
            i = -1
            for i, (kind, ptext) in enumerate(split_passages(blocks)):
                if len(ptext) < 40:
                    continue
                pc = db.execute(
                    "INSERT INTO passages(chapter_id,kind,ord,text) VALUES(?,?,?,?)",
                    (cid, kind, i, ptext),
                )

                n_pa += 1
            print(f"  ch{ch:02d}  {title[:56]:56}  {i + 1} passages")
        db.commit()


    db.execute("INSERT INTO meta VALUES('built', datetime('now'))")
    db.execute("INSERT INTO meta VALUES('set', ?)", (out_path.rsplit('-', 1)[-1].replace('.db', ''),))
    db.execute("INSERT INTO meta VALUES('chapters', ?)", (str(n_ch),))
    db.execute("INSERT INTO meta VALUES('passages', ?)", (str(n_pa),))
    db.commit()
    db.execute("VACUUM")
    db.close()
    mb = os.path.getsize(out_path) / 1e6
    print(f"\n[OK] {out_path}  -  {n_ch} chapters, {n_pa} passages, {mb:.1f} MB")


if __name__ == "__main__":
    ap = argparse.ArgumentParser()
    ap.add_argument("--set", default="starter", choices=list(SETS))
    ap.add_argument("--out", default=None)
    a = ap.parse_args()
    out = a.out or os.path.join(os.path.dirname(__file__), f"ncert-{a.set}.db")
    build(SETS[a.set], out)
