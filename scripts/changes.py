#!/usr/bin/env python3
"""업데이트 내역: docs/changes.txt, the per-build summaries both apps carry (shared/.../Changes.java reads the same file from
assets/changes.txt). build.py checks the format on every build and, for the phone app, that the manifest's versionName has
its entry on top; release.py stops a stable or test release whose dashboard has no new entry.

  python scripts/changes.py          # check the file and print the newest build of each app
  python scripts/changes.py --page   # main only (testing): write docs/install/changes.html and changes.en.html (the guide's 업데이트 내역)
"""
import html
import re
import sys
import zipfile
from pathlib import Path

FILE = Path(__file__).resolve().parents[1] / "docs/changes.txt"
ASSET = "assets/changes.txt"
APPS = ("car", "phone")
MAX_LINES, MAX_CHARS = 5, 60
HOW = ("  docs/changes.txt: add a block on top of that app's builds,\n"
       "    [{app} {id}] YYYY-MM-DD\n"
       "    한국어 짧은 명사구 | Short English phrase        (1~5 lines; what the user sees, [원작] for upstream features)")


def parse(text):
    """{app: [(id, date, [(ko, en), ...]), ...]} in file order (newest first). ValueError names the first bad line."""
    out = {a: [] for a in APPS}
    cur = None
    for n, raw in enumerate(text.splitlines(), 1):
        line = raw.strip()
        if not line or line.startswith("#"):
            continue
        if line.startswith("["):
            m = re.fullmatch(r"\[(car|phone) (\S+)\] (\d{4}-\d{2}-\d{2})", line)
            if not m:
                raise ValueError(f"line {n}: not '[car|phone <build>] YYYY-MM-DD': {line}")
            if any(e[0] == m[2] for e in out[m[1]]):
                raise ValueError(f"line {n}: [{m[1]} {m[2]}] is there twice")
            cur = (m[2], m[3], [])
            out[m[1]].append(cur)
            continue
        ko, bar, en = (p.strip() for p in line.partition(" | "))
        if cur is None or not bar or not ko or not en:
            raise ValueError(f"line {n}: not '한국어 | English' under a [build] line: {line}")
        if re.search(r"[가-힣]", en):
            raise ValueError(f"line {n}: Korean in the English half: {en}")
        for part in (ko, en):
            if len(part) > MAX_CHARS or part.endswith("."):
                raise ValueError(f"line {n}: a short phrase, at most {MAX_CHARS} characters, no full stop: {part}")
        cur[2].append((ko, en))
    for app, entries in out.items():
        for build, _, lines in entries:
            if not 1 <= len(lines) <= MAX_LINES:
                raise ValueError(f"[{app} {build}]: {len(lines)} lines, 1 to {MAX_LINES} wanted")
    return out


def load(path=FILE):
    try:
        return parse(Path(path).read_text(encoding="utf-8"))
    except (OSError, ValueError) as e:
        sys.exit(f"{path}: {e}")


def top(path, app):
    """The newest build's name of an app, or None."""
    entries = load(path)[app]
    return entries[0][0] if entries else None


def need(path, app, build):
    """Stop unless the app's newest entry is this build's."""
    have = top(path, app)
    if have != build:
        sys.exit(f"업데이트 내역: no summary for {app} {build} (the newest {app} entry is {have}).\n" + HOW.format(app=app, id=build))


def apk_top(apk, app="car"):
    """The newest entry inside a built APK; None when it carries none (a build before 업데이트 내역)."""
    with zipfile.ZipFile(apk) as z:
        if ASSET not in z.namelist():
            return None
        entries = parse(z.read(ASSET).decode("utf-8"))[app]
    return entries[0][0] if entries else None


# What goes into the APKs: each app's newest KEEP builds (12-17: beta's whole file grew past Changes.LIMIT, 64 KB, and the
# apps showed no 업데이트 내역 at all). The apps show 5 (Changes.RECENT) and, once after an update, the builds above the one
# seen; main's file (each app's stable builds, 9 and 7 on 12-17) stays whole.
KEEP = 30
LIMIT = 65536   # Changes.LIMIT


def asset(text, keep=KEEP):
    """docs/changes.txt as the APKs carry it: LF, no comments or blank lines, each app's newest `keep` builds in file order."""
    seen = {a: 0 for a in APPS}
    out, take = [], False
    for raw in text.splitlines():
        line = raw.strip()
        if not line or line.startswith("#"):
            continue
        m = re.match(r"\[(car|phone) ", line)
        if m:
            seen[m[1]] += 1
            take = seen[m[1]] <= keep
        if take:
            out.append(line)
    data = ("\n".join(out) + "\n").encode("utf-8")
    if len(data) > LIMIT:
        sys.exit(f"업데이트 내역: the APK's copy is {len(data)} B, over {LIMIT} B (Changes.LIMIT); lower changes.KEEP")
    return data


# The install guide's 업데이트 내역 page. Same words as the apps, so nothing is written twice; tests/test_install_page.py fails
# when changes.txt moved on without `--page`. Made on main; beta keeps main's copy.
REPO = "https://github.com/sung9155/i30-pd-dashboard/releases"
PAGE = {
    "ko": dict(file="changes.html", h="업데이트 내역", title="업데이트 내역 · i30 PD 계기판", desc="i30 PD 계기판과 폰 앱의 정식 버전마다 바뀐 것", skip="내역으로 건너뛰기",
               sub="정식 버전만, 새것이 위입니다. 테스트 버전에 먼저 들어간 것은 여기에 없습니다.", car="계기판 (차)", phone="폰 앱 i30 보조화면", now="최신",
               old="그 전 버전은 GitHub의 <a href=\"%s\">모든 릴리스</a>에 있습니다.", how="업데이트하는 법"),
    "en": dict(file="changes.en.html", h="What's new", title="What's new · i30 PD Dashboard", desc="What changed in each stable version of the i30 PD dashboard and the phone app", skip="Skip to the list",
               sub="Stable versions only, newest first. Things still in the test version are not listed.", car="Dashboard (car)", phone="Phone app i30 Second Display", now="latest",
               old="Older versions are under <a href=\"%s\">All releases</a> on GitHub.", how="How to update"),
}


def testing(entries):
    """beta's file: every test build is in it, so the guide's page of stable builds is not made there."""
    return any(build.startswith("test") for build, *_ in entries["car"])


def page(entries, lang):
    """The guide's 업데이트 내역 page of one language: every stable build of docs/changes.txt, in the frame of the other pages
    (scripts/install_page)."""
    import importlib.util
    spec = importlib.util.spec_from_file_location("install_page", Path(__file__).with_name("install_page") / "build.py")
    guide = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(guide)
    t, k, parts = PAGE[lang], ("ko", "en").index(lang), []
    for app in APPS:
        out = []
        for i, (build, date, lines) in enumerate(e for e in entries[app] if not e[0].startswith("test")):
            name = f'<a href="{REPO}/tag/{build}">{build}</a>' if app == "car" else build
            now = f" <b>{t['now']}</b>" if i == 0 else ""
            rows = "".join(f"<li>{html.escape(x[k], quote=False)}</li>" for x in lines)
            out.append(f'<article id="{app}-{build}"><h3>{name}{now} <time datetime="{date}">{date}</time></h3><ul>{rows}</ul></article>')
        if app == "car":
            out.append(f"<p>{t['old'] % REPO}</p>")
        parts.append(f'<section id="{app}"><h2>{t[app]}</h2><div class="say2 log">\n' + "\n".join(out) + "</div></section>")
    other = ("en", "English") if lang == "ko" else ("ko", "한국어")
    return guide.read(lang, "changes", t["title"], t["desc"], f"""<body>
<!-- scripts/changes.py --page, from docs/changes.txt: not edited by hand -->
<a class="skip" href="#car">{t['skip']}</a>
@DOCK
<main>
<header class="top"><a class="tongue" href="@there" hreflang="{other[0]}" lang="{other[0]}">{other[1]}</a><h1>{t['h']}</h1><p class="lead">{t['sub']} <a href="./index@X.html#update">{t['how']}</a></p></header>
<div class="doc">
""" + "\n".join(parts) + """
</div>
</main>
@FOOT""")


if __name__ == "__main__":
    if "--page" in sys.argv:
        if testing(load()):
            sys.exit(f"{FILE}: test builds are in it (beta); the guide's 업데이트 내역 page is made on main")
        for lang, t in PAGE.items():
            (FILE.parent / "install" / t["file"]).write_text(page(load(), lang), encoding="utf-8", newline="\n")
    for a, es in load().items():
        print(a, f"{len(es)} builds, newest", es[0][0] if es else None)
