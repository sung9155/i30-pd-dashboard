#!/usr/bin/env python3
"""The install guide (docs/install): python scripts/install_page/build.py

src/index.html, faq.html and details.html hold both languages side by side as {{한국어|English}}; this writes the Korean and the
English page of each, with the CSS and the first screen's few letters inside, and sw.js, which keeps an opened guide usable without
a network. changes(.en).html comes from docs/changes.txt (scripts/changes.py) in the same frame. --check: say what is out of date."""
import base64
import hashlib
import html
import importlib.util
import json
import re
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
SRC, OUT = HERE / "src", HERE.parents[1] / "docs" / "install"
SITE = "https://sung9155.github.io/i30-pd-dashboard/install/"
RELEASE = "https://github.com/sung9155/i30-pd-dashboard/releases/latest/download/"
TEST = "https://github.com/sung9155/i30-pd-dashboard/releases/download/test/"   # the LF Sonata's way: only this one installs on it
FORM = "https://docs.google.com/forms/d/e/1FAIpQLSfh_wdzi5BnJwM95fYZ31K7xyMc_dbSt_hJFApyhgoX74KfBQ/viewform"
REPO = "https://github.com/sung9155/i30-pd-dashboard"
PAGES = {  # name: (title, description)
    "index": ("{{i30 PD 계기판 설치|i30 PD Dashboard: install}}", "{{i30 PD 순정 내비를 계기판으로 바꾸는 무료 앱. 화면 39가지를 눌러 보고, 차에서 할 순서를 미리 연습합니다.|A free app that turns the i30 PD factory head unit into a dashboard. Try the 39 screens and practise the steps before you go to the car.}}"),
    "faq": ("{{자주 묻는 문의 · i30 PD 계기판|FAQ · i30 PD Dashboard}}", "{{i30 PD 계기판에 대해 자주 받는 질문과 답|Common questions about the i30 PD dashboard, answered}}"),
    "details": ("{{상세 보기 · i30 PD 계기판|Details · i30 PD Dashboard}}", "{{i30 PD 계기판의 메뉴, 설정, '내 앱', 폰 앱, 설치기 구성|Menus, settings, My Apps, the phone app and the installers of the i30 PD dashboard}}")}


def pick(text, lang):
    """{{한국어|English}} -> one of them, and in the English a [[한글/meaning]] of the car's or the installer's own words; an unpaired
    brace is a slip of the pen."""
    out = re.sub(r"\{\{(.*?)\|(.*?)\}\}", lambda m: m[1 if lang == "ko" else 2], text, flags=re.S)
    out = re.sub(r"\[\[([^\]/]+)/([^\]]+)\]\]", r'<b lang="ko">\1</b> (\2)', out)
    if "{{" in out or "}}" in out:
        at = out.find("{{") if "{{" in out else out.find("}}")
        raise SystemExit(f"unpaired {{{{…}}}} near: {out[max(0, at - 60):at + 60]!r}")
    return out


def css(*names):
    """The style sheets, a little smaller: no comments, no line ends."""
    text = "".join((SRC / n).read_text(encoding="utf-8") for n in names)
    return re.sub(r"\s*\n\s*", "", re.sub(r"/\*.*?\*/", "", text, flags=re.S))


def screens(lang):
    """The screen list of kit/screens.js in one language: {number: (name, what is on it, its looks, picture)}"""
    k, e, out = ("ko", "en").index(lang), html.escape, {}
    for n, *words, looks in re.findall(r'\bS\((\d+), "([^"]+)", "([^"]+)", "([^"]+)", "([^"]+)"(?:, (\[\[.*?\]\]))?', (OUT / "kit" / "screens.js").read_text(encoding="utf-8")):
        pic = f"{n}.en.webp" if k and (OUT / "kit" / "still" / f"{n}.en.webp").exists() else f"{n}.webp"
        out[n] = e(words[k]), e(words[2 + k]), [e(x[k]) for x in json.loads(looks or "[]")], f'<img src="./kit/still/{pic}" alt="" width="400" height="240" loading="lazy">'
    return out


def wall(lang):
    """All of them as pictures: what the first page has without scripts, and "한눈에 보기" with them."""
    return "\n".join(f'<li id="d{n}"><a href="#screens" data-n="{n}">{pic}<b>{name}</b><span>{about}</span></a></li>' for n, (name, about, _, pic) in screens(lang).items())


def views(lang, numbers):
    """Some of them with their looks, each the way to its moving self on the first page (#d<number>, way.js; without scripts, its picture in the wall)."""
    known, word, rows = screens(lang), "모습" if lang == "ko" else "Looks", []
    for n in numbers:
        name, about, looks, pic = known[n]
        more = f"<small>{word}: {', '.join(looks)}</small>" if looks else ""
        rows.append(f'<li><a href="./index@X.html#d{n}">{pic}<span><b>{name}</b> {about}{more}</span></a></li>')
    return '<ul class="views">' + "\n".join(rows) + "</ul>"


def shell(lang, name, title, desc, body, style, *, alt=None, script="", preload=""):
    """The frame every page has: language pair, link preview, letters, bar and foot. name: file name without .html"""
    t = lambda ko, en: ko if lang == "ko" else en
    x, other = t("", ".en"), t(".en", "")
    here, there = f"{name}{x}.html", f"{name}{other}.html"
    url = lambda f: SITE + ("" if f == "index.html" else f)
    first = "" if name != "index" else "".join(f"@font-face{{font-family:F;font-weight:{w};src:url(data:font/woff2;base64,{base64.b64encode((SRC / f'first{w}.woff2').read_bytes()).decode()}) format('woff2')}}" for w in (400, 700))
    e = html.escape
    return f"""<!doctype html>
<html lang="{lang}">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1,viewport-fit=cover">
<title>{e(title)}</title>
<meta name="description" content="{e(desc)}">
<link rel="alternate" hreflang="ko" href="{url(name + '.html')}">
<link rel="alternate" hreflang="en" href="{url(name + '.en.html')}">
<link rel="icon" href="./img/icon.png" sizes="96x96">
<link rel="apple-touch-icon" href="./img/icon180.png">
<meta property="og:type" content="website">
<meta property="og:site_name" content="{t('i30 PD 계기판', 'i30 PD dashboard')}">
<meta property="og:locale" content="{t('ko_KR', 'en_US')}">
<meta property="og:url" content="{url(here)}">
<meta property="og:title" content="{e(title)}">
<meta property="og:description" content="{e(desc)}">
<meta property="og:image" content="{SITE}img/og{x}.png">
<meta property="og:image:width" content="1200">
<meta property="og:image:height" content="630">
<meta property="og:image:alt" content="{e(alt or t('i30 실내 화면에 뜬 계기판', 'The dashboard on the screen of an i30'))}">
<meta name="twitter:card" content="summary_large_image">
<meta name="theme-color" content="#212428">
{preload}<style>{first}{style}</style>
<noscript><style>@font-face{{font-family:P;font-weight:400;src:url(./kit/a4.woff2) format("woff2");font-display:swap}}@font-face{{font-family:P;font-weight:700;src:url(./kit/a7.woff2) format("woff2");font-display:swap}}</style></noscript>
<script>if([].at&&window.HTMLDialogElement)document.documentElement.className="js"</script>
</head>
{pick(fill(body.replace("@DOCK", dock(lang, name)), lang), lang).replace("@there", there).strip()}
{script}</body>
</html>
"""


# what a link to a closed answer has to do (the first page's way.js does it there)
OPEN = """<script>{const open=()=>{let d;try{d=document.getElementById(decodeURIComponent(location.hash.slice(1)))}catch{}if(d?.tagName==="DETAILS"){d.open=true;d.scrollIntoView()}};addEventListener("hashchange",open);open()}</script>
"""
FONTS = """<script>addEventListener("load",()=>Promise.all([400,700].map(w=>new FontFace("P",`url(${(window.I30_KIT||{})["a"+w/100+".woff2"]||"./kit/a"+w/100+".woff2"})`,{weight:w}).load())).then(a=>a.forEach(f=>document.fonts.add(f)),()=>{}))</script>
"""


# the steps are shown one at a time by page.js and way.js: if either does not arrive or run, all of them are there to read
STEPS = """<script type="module" src="./kit/page.js" fetchpriority="low" onerror="document.documentElement.className=''"></script>
<script>addEventListener("load",function(){setTimeout(function(){window.PAGE&&PAGE.cards||(document.documentElement.className="")},9000)})</script>
"""


def dock(lang, here):
    """The key row of the pages that are only read: the pages themselves."""
    t = lambda ko, en: ko if lang == "ko" else en
    x, keys = t("", ".en"), [("index", t("설치 안내", "Install")), ("faq", t("문의", "FAQ")), ("details", t("상세", "Details")), ("changes", t("업데이트 내역", "What's new"))]
    return f'<nav class="dock pages" aria-label="{t("페이지", "Pages")}"><a class="brand" href="./index{x}.html">{t("i30 PD 계기판", "i30 PD Dashboard")}</a>' + "".join(f'<a class="key" href="./{n}{x}.html"{" aria-current=" + chr(34) + "page" + chr(34) if n == here else ""}>{w}</a>' for n, w in keys) + "</nav>"


def fill(text, lang):
    text = re.sub(r"@VIEWS\(([\d ]+)\)", lambda m: views(lang, m[1].split()), text)
    text = re.sub(r"@SET\((\w+)\|([^|)]+)\|([^)]+)\)", r'<img src="./kit/set/\1@X.webp" alt="{{설정 화면: \2|Settings: \3}}" width="800" height="480" loading="lazy">', text)
    text = re.sub(r"@PIC\(([\w/]+)\|([^|)]+)\|([^)]+)\)", lambda m: f'<noscript><img src="./kit/{m[1]}{"@X" if (OUT / "kit" / f"{m[1]}.en.webp").exists() else ""}.webp" alt="{{{{{m[2]}|{m[3]}}}}}" width="800" height="480" loading="lazy"></noscript>', text)   # what the car's screen shows with scripts
    for k, v in {"@LOOKS": "".join(f'<button class="key" type="button" aria-pressed="{"false" if i else "true"}">{n}</button>' for i, n in enumerate(screens(lang)["8"][2])), "@TURN": '<div class="turn js-only"><button class="key" type="button" disabled>{{이전|Back}}</button><span></span><button class="key" type="button">{{다음|Next}}</button></div>', "@FOOT": (SRC / "foot.html").read_text(encoding="utf-8").strip(), "@RELEASE/": RELEASE, "@TEST/": TEST, "@FORM": FORM, "@REPO": REPO, "@SCREENS": wall(lang), "@X": "" if lang == "ko" else ".en"}.items():
        text = text.replace(k, v)
    return text


def read(lang, name, title, desc, body):
    """A page that is only read. src/<name>.js, if there is one, goes in as it is."""
    own = SRC / f"{name}.js"
    return shell(lang, name, title, desc, body, css("base.css", "text.css"), script=FONTS + OPEN + (f"<script>\n{own.read_text(encoding='utf-8')}</script>\n" if own.exists() else ""))


def changes():
    """업데이트 내역, {file name: text}. Nothing on beta: main's copy is there (changes.testing)."""
    spec = importlib.util.spec_from_file_location("changes", HERE.parent / "changes.py")
    m = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(m)
    entries = m.load()
    return {} if m.testing(entries) else {t["file"]: m.page(entries, lang) for lang, t in m.PAGE.items()}


def pages():
    """{file name: text} of everything this script makes."""
    out = {}
    for name, (title, desc) in PAGES.items():
        body = (SRC / f"{name}.html").read_text(encoding="utf-8")
        for lang in ("ko", "en"):
            file = f"{name}{'' if lang == 'ko' else '.en'}.html"
            if name != "index":
                out[file] = read(lang, name, pick(title, lang), pick(desc, lang), body)
                continue
            pre = '<link rel="preload" as="image" type="image/avif" href="./kit/pic/console_s.avif" media="(max-width:899px) and (min-height:501px),(max-width:639px)" fetchpriority="high">\n<link rel="preload" as="image" type="image/avif" href="./kit/pic/console.avif" media="(min-width:900px),(min-width:640px) and (max-height:500px)" fetchpriority="high">\n'
            out[file] = shell(lang, name, pick(title, lang), pick(desc, lang), body, css("base.css", "page.css"), preload=pre, script=FONTS + STEPS)
    out["sw.js"] = worker(out)
    out |= changes()   # after sw.js: the store holds no change history, and `changes.py --page` alone keeps it right
    return out


def core():
    """What the way through the car needs without a network: * stands for .en on the English pages."""
    kit = OUT / "kit"
    pics = [p for d in ("pic", "first") for p in sorted((kit / d).iterdir()) if not (p.stem.startswith("console") and p.suffix == ".webp")] + [kit / "big" / "8.webp"]
    star = lambda p: f"{p.stem}*{p.suffix}" if p.with_name(f"{p.stem}.en{p.suffix}").exists() else p.name
    return ["index*.html", "faq*.html", "guide3d.js", *(f"kit/{n}.js" for n in "page way lang save screens tour car unit drive".split()), "kit/a4.woff2", "kit/a7.woff2",
            *(f"{p.parent.relative_to(OUT).as_posix()}/{star(p)}" for p in pics if ".en" not in p.suffixes)]


def worker(done):
    """sw.js: named after what it holds, so a new guide replaces the old one's store."""
    files = sorted(p.relative_to(OUT).as_posix() for p in (OUT / "kit").rglob("*") if p.is_file())
    h = hashlib.sha256("".join(done.values()).encode())
    for f in files + ["guide3d.js"]:
        h.update((OUT / f).read_bytes().replace(b"\r\n", b"\n"))   # the same name from a Windows and a Linux checkout
    return (SRC / "sw.js").read_text(encoding="utf-8").replace("@VERSION", h.hexdigest()[:12]).replace("@CORE", json.dumps(core()))


if __name__ == "__main__":
    made = pages()
    old = [f for f, text in made.items() if not (OUT / f).exists() or (OUT / f).read_text(encoding="utf-8") != text]
    if "--check" in sys.argv:
        sys.exit(f"out of date: {', '.join(old)} (python scripts/install_page/build.py)" if old else None)
    for f in old:
        (OUT / f).write_text(made[f], encoding="utf-8", newline="\n")
    print("written:", ", ".join(old) or "nothing new")
