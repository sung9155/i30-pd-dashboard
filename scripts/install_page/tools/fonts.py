"""The pages' letters: Pretendard (SIL OFL 1.1, the app's own copy) cut down to what the pages use; renamed, since the name is reserved.
python fonts.py   needs fontTools and brotli (pip install fonttools brotli). Writes src/first400·700.woff2 (the first screen's few
letters, put inside the page), kit/a4·a7.woff2 (all of them) and src/letters.txt, which tests/test_install_page.py holds the pages to."""
import html
import pathlib
import re
import sys

sys.path[:0] = [p for p in sys.argv[1:]]   # a folder with fontTools, when it is not installed
from fontTools import subset
from fontTools.ttLib import TTFont

HERE = pathlib.Path(__file__).resolve().parents[1]
ROOT, SRC = HERE.parents[1], HERE / "src"
KIT = ROOT / "docs" / "install" / "kit"
BASE = "".join(chr(c) for c in range(32, 127)) + "·—–…“”‘’×÷→←↑↓✓△▲▼▶◀⌫°₩ΛⅡ＋−★☆☰▦●©"


def words(text):
    """What a reader sees of a source: no tags, no addresses."""
    return html.unescape(re.sub(r"<(?:style|script)\b.*?</(?:style|script)>|<[^>]+?>", " ", text, flags=re.S))


def seen():
    pages = [(SRC / n).read_text(encoding="utf-8") for n in ("index.html", "faq.html", "details.html", "foot.html") if (SRC / n).exists()]
    text = "".join(pages) + (HERE / "build.py").read_text(encoding="utf-8") + "".join(p.read_text(encoding="utf-8") for p in sorted(KIT.glob("*.js")) if p.stat().st_size < 90000 and p.name != "synth.js")
    return "".join(sorted(set(BASE + html.unescape(text) + (ROOT / "docs" / "changes.txt").read_text(encoding="utf-8") + (ROOT / "docs/install/changes.html").read_text(encoding="utf-8")   # the page is made on main: its words may be gone from beta's changes.txt
                         ) - {"\n", "\t", "\r"}))


def make(weight, out, text):
    f = TTFont(ROOT / "apps/dashboard/assets/fonts" / f"Pretendard-{weight}.ttf")
    o = subset.Options()
    o.flavor, o.layout_features, o.name_IDs, o.notdef_outline, o.hinting, o.desubroutinize = "woff2", ["kern", "liga", "tnum", "calt", "ccmp"], [], True, False, True
    s = subset.Subsetter(o)
    s.populate(text=text)
    s.subset(f)
    subset.save_font(f, str(out), o)
    print(out.name, len(set(text)), "letters", out.stat().st_size, "bytes")


if __name__ == "__main__":
    index = (SRC / "index.html").read_text(encoding="utf-8")
    top = words(index[:index.index('<p class="terms">')]) + "소리 끄기"
    big = "".join(re.findall(r"<(?:h1|b)\b.*?</(?:h1|b)>|<a class=\"(?:key|spot|tongue|brand).*?</a>|<span class=\"tip\".*?</span>", index[:index.index('<p class="terms">')], re.S))
    make("Regular", SRC / "first400.woff2", top)
    make("Bold", SRC / "first700.woff2", words(big) + "0123456789")
    text = seen()
    make("Regular", KIT / "a4.woff2", text)
    make("Bold", KIT / "a7.woff2", text)
    (SRC / "letters.txt").write_text(text + "\n", encoding="utf-8", newline="\n")
