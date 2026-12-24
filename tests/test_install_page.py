"""설치 안내 페이지 (scripts/install_page -> docs/install): the pages are what their sources make, every local link, anchor, picture and
script exists, addresses people already have still work, ko and en have the same parts, and facts said twice are the same."""
import html
import importlib.util
import json
import re
import sys
import unittest
from html.parser import HTMLParser
from pathlib import Path

DOCS = Path(__file__).resolve().parents[1] / "docs"
MAKE = DOCS.parent / "scripts/install_page"
KIT = DOCS / "install/kit"
SITE = "https://sung9155.github.io/i30-pd-dashboard/"
VOID = set("area base br col embed hr img input link meta source track wbr".split())
HANGUL = re.compile("[ㄱ-ㆎ가-힣]")


class Page(HTMLParser):
    def __init__(self, path):
        super().__init__()
        self.ids, self.links, self.loads, self.open = [], [], [], []
        self.heard, self.korean, self.stray = "", [], []
        self.feed(path.read_text(encoding="utf-8"))
        self.stray += [f"<{t}> not closed" for t, _ in self.open]

    def handle_starttag(self, tag, attrs):
        a = dict(attrs)
        assert len(a) == len(attrs), f"an attribute is there twice: <{tag} {attrs}>"
        if a.get("id"):
            self.ids.append(a["id"])
        mine = [a[k] for k in ("href", "src", "poster", "data-video", "data-poster") if a.get(k)] + [s.split()[0] for s in a.get("srcset", "").split(",") if s.strip()]
        self.links += mine
        if tag != "a" and not (tag == "link" and a.get("rel") == "alternate"):
            self.loads += mine
        if a.get("content", "").startswith(SITE):
            self.links.append(a["content"])
        lang = a.get("lang") or (self.open[-1][1] if self.open else "")
        if tag not in VOID:
            self.open.append((tag, lang))
        self.hear(" ".join(a.get(k) or "" for k in ("alt", "aria-label", "title", "content", "data-name", "data-line")), lang)

    def handle_startendtag(self, tag, attrs):
        self.handle_starttag(tag, attrs)
        if tag not in VOID:
            self.open.pop()

    def handle_endtag(self, tag):
        if self.open and self.open[-1][0] == tag:
            self.open.pop()
        else:
            self.stray.append(f"</{tag}> where <{self.open[-1][0] if self.open else ''}> is open")

    def handle_data(self, data):
        if self.open and self.open[-1][0] not in ("script", "style"):
            self.hear(data, self.open[-1][1])

    def hear(self, words, lang):
        self.heard += words
        if lang == "en" and HANGUL.search(words):
            self.korean.append(words.strip()[:60])


def load(name, path):
    spec = importlib.util.spec_from_file_location(name, path)
    m = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(m)
    return m


class InstallPageTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.pages = {f.resolve(): Page(f) for f in [DOCS / "index.html", *sorted((DOCS / "install").glob("*.html"))]}

    def test_links_and_pairs(self):
        bad = []
        for f, p in self.pages.items():
            bad += [f"{f.name}: id {i} twice" for i in set(p.ids) if p.ids.count(i) > 1]
            bad += [f"{f.name}: {s}" for s in p.stray]
            for link in p.links:
                local = link.startswith(SITE)
                if not local and link.split(":")[0] in ("http", "https", "mailto", "data"):
                    continue
                path, _, anchor = link.removeprefix(SITE).partition("#")
                to = ((DOCS if local else f.parent) / path).resolve() if path or local else f
                to = to / "index.html" if to.is_dir() else to
                if not to.is_file() or anchor and to in self.pages and anchor not in self.pages[to].ids:
                    bad.append(f"{f.name}: broken {link}")
            en = f.with_name(f.stem + ".en.html")
            if en in self.pages and self.pages[en].ids != p.ids:
                bad.append(f"{f.name}: ids differ from {en.name}: {set(p.ids) ^ set(self.pages[en].ids)}")
        self.assertEqual([], bad)

    def test_changes_page_is_current(self):
        changes = load("changes", DOCS.parent / "scripts/changes.py")
        builds = changes.load()
        if changes.testing(builds):
            self.skipTest("beta: main's copy, made from main's docs/changes.txt")
        for lang, t in changes.PAGE.items():
            self.assertEqual(changes.page(builds, lang), (DOCS / "install" / t["file"]).read_text(encoding="utf-8"),
                             "docs/changes.txt changed: run python scripts/changes.py --page")

    def test_pages_are_current(self):
        for name, text in load("install_page", MAKE / "build.py").pages().items():
            self.assertTrue((DOCS / "install" / name).read_text(encoding="utf-8") == text, f"{name} is made from scripts/install_page/src: edit there, then run python scripts/install_page/build.py")

    def test_addresses_people_have(self):
        """Posts, messages and the installers point at these."""
        gone, n = [], 0
        for line in (MAKE / "anchors.txt").read_text(encoding="utf-8").splitlines():
            if line and line[0] != "#":
                name, ids = line.split(":")
                n += len(ids.split())
                gone += [f"{name}{x}.html#{i}" for x in ("", ".en") for i in ids.split() if i not in self.pages[(DOCS / f"install/{name}{x}.html").resolve()].ids]
        self.assertEqual(([], 55), (gone, n))

    def test_scripts_find_their_files(self):
        """What the scripts name: modules, and what the store (sw.js) keeps for the car."""
        bad = [f"{f.name}: {m}" for f in KIT.glob("*.js") for m in re.findall(r'(?:from |import\()"\./([^"]+)"', f.read_text(encoding="utf-8")) if not (KIT / m).is_file()]
        core = json.loads(re.search(r"CORE = (\[.*?\])", (DOCS / "install/sw.js").read_text(encoding="utf-8"))[1])
        bad += [f"sw.js: {f}" for f in core for x in ("", ".en") if not (DOCS / "install" / f.replace("*", x)).is_file()]
        self.assertGreater(len(core), 30)
        self.assertEqual([], bad)

    def test_nothing_from_elsewhere(self):
        """No tracker, no CDN: whatever a page loads by itself is ours."""
        out = [f"{f.name}: {u}" for f, p in self.pages.items() for u in p.loads if re.match(r"(https?:)?//", u) and not u.startswith(SITE)]
        out += [f"{f.name}: {u}" for f in [*(DOCS / "install").glob("*.html"), *KIT.glob("*.js")] for u in re.findall(r"""(?:fetch\(|import\(|from |url\(|\.src ?= ?)["'`]?(https?:[^"'`)]+)""", f.read_text(encoding="utf-8"))]
        self.assertEqual([], out)

    def test_english_pages_are_english(self):
        """The car's and the installer's own Korean words are marked as Korean."""
        self.assertEqual([], [f"{f.name}: {w}" for f, p in self.pages.items() if f.name.endswith(".en.html") for w in p.korean])

    def test_letters(self):
        """Every letter a page can show is in our cut-down font (python scripts/install_page/tools/fonts.py)."""
        have = set((MAKE / "src/letters.txt").read_text(encoding="utf-8")) | set("\n\t\r ")
        used = "".join(p.heard for f, p in self.pages.items() if f.parent.name == "install")
        used += "".join(html.unescape(f.read_text(encoding="utf-8")) for f in KIT.glob("*.js") if f.name not in ("dash.js", "synth.js"))
        self.assertEqual("", "".join(sorted(set(used) - have)))

    def test_every_screen(self):
        """The dashboard's screens: each has its pictures, and stands once in the details page's list."""
        screens = re.findall(r"\bS\((\d+), ", (KIT / "screens.js").read_text(encoding="utf-8"))
        listed = " ".join(re.findall(r"@VIEWS\(([\d ]+)\)", (MAKE / "src/details.html").read_text(encoding="utf-8"))).split()
        self.assertEqual(sorted(screens, key=int), sorted(listed, key=int))
        self.assertEqual([], [f"{d}/{n}" for d in ("still", "big") for n in screens if not (KIT / d / f"{n}.webp").is_file()])
        for name in ("index", "details"):   # and 내 차 3D, which has no picture here
            self.assertIn(f"화면 {len(screens) + 1}가지", self.pages[(DOCS / f"install/{name}.html").resolve()].heard)

    def test_passwords_agree(self):
        """The practice (unit.js) and the words say the same number for the same year."""
        years = dict(re.findall(r'(\d{4}): "(\d{4})"', re.search(r"YEARS = \{(.*?)\}", (KIT / "unit.js").read_text(encoding="utf-8"))[1]))
        self.assertEqual({"2026": "0567", "2027": "1278"}, years)
        for name in ("index", "faq"):
            for x in ("", ".en"):
                said = re.sub(r"\s+", " ", self.pages[(DOCS / f"install/{name}{x}.html").resolve()].heard)
                for y, code in years.items():
                    self.assertRegex(said, rf"{y}[^\d]{{0,20}}{code}|{code}[^\d]{{0,20}}{y}", f"{name}{x}: {y} {code}")


if __name__ == "__main__":
    unittest.main()
