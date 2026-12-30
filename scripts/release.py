#!/usr/bin/env python3
"""Release helper: the steps done by hand for every release, in one place.

  python scripts/release.py stable --notes notes.md            # build, sign, check; publishes nothing
  python scripts/release.py stable --notes notes.md --publish  # ...then push main, tag, GitHub release, verify downloads
  python scripts/release.py test                               # build beta, check; publishes nothing
  python scripts/release.py test --publish                     # ...then replace the test APK and refresh the test notes

stable: run it on a checkout whose HEAD is origin/main plus the commits to release (cherry-pick or fast-forward
first). It runs the host tests, builds and signs the dashboard APK, takes the other assets from the latest release
(or from --asset NAME=PATH), and with --publish tags the next version (or --version vX.Y.Z), pushes HEAD to main and
the tag in one atomic push, creates the release and downloads the files from /releases/latest to compare their hashes.
test: HEAD must be origin/beta. Replaces the dashboard APK and the PC installer ZIPs (built from HEAD) of the `test` release,
checks the stored digests, moves the `test` tag to HEAD, and edits the notes from the CURRENT GitHub text (other sessions edit
them too): title, the stable version in the header and the "소스 커밋" line. My Apps and the phone installer are built by hand:
--asset NAME=PATH uploads one built from HEAD and names HEAD as its source; without it their commits in the line stay.
Source (GPL-3.0 section 6, docs/RELEASE_ko.md): who gets a file finds its exact source, so the tags `test` and `phone-test`
always move with the upload. No other tag is ever moved.
USB update bundle (both): i30-usb-update.zip is made from the release's dashboard APK and its My Apps APK (stable: the
previous release's or --asset; test: the one on `test`) with usb-update-key.pem from KEY_DIR, and uploaded with them.
Skipped, with a line saying so, when My Apps has no USB update (before 1.19) or the key is missing; then a stale bundle
of an older dashboard is never left behind. A new My Apps uploaded to `test` by hand needs `release.py test --publish`
again so the bundle carries it.
업데이트 내역 (docs/changes.txt, the summaries the apps show after an update): stable stops unless the newest [car ...] entry is
the version being released; test stops when the newest [car ...] entry is still the one inside the APK now on `test`
(--same-changes for a rebuild with nothing new for the user). Checked before the build, in a dry run too.
Nothing outward-facing happens without --publish. Needs git, gh (logged in), JDK 17, Android build-tools.
Overrides: JAVA_HOME, ANDROID_SDK, KEY_DIR (platform.pk8 + platform.x509.pem), RELEASE_ROOT (the checkout to release).

  python scripts/release.py installers stable|test --out DIR   # the PC installer ZIPs, nothing published
  python scripts/release.py notes [--out DIR]                 # test notes draft from docs/changes.txt + diff vs GitHub; sends nothing
  python scripts/release.py phone DIR                          # phone-test upload, its tag and notes to HEAD (= origin/beta); stops if versionCode is not above the latest stable's
  python scripts/release.py build --out DIR                    # host tests, build, sign, certificate check; nothing published (CI: --no-tests)

installers: builds i30pd-installer-windows/mac/linux.zip (Windows and mac: "i30 PD 설치" at the top, the rest in files/)
from i30pd_port/installer with the channel written into install.ps1 / 설치.command (the installer checks that same release
for a newer installer of itself). stable and test build and upload all three themselves; this command is for looking at them.
"""
import argparse, hashlib, json, os, re, shutil, subprocess, sys, tempfile, time, urllib.request, zipfile
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import modelpack   # i30pd-veloster-3d.zip (ModelPack)
import fontpack   # i30pd-fonts.zip (BundledFonts.pack)
import changes    # 업데이트 내역: docs/changes.txt
from pathlib import Path

ROOT = Path(os.environ.get("RELEASE_ROOT") or Path(__file__).resolve().parents[1])   # RELEASE_ROOT: run it against another checkout
REPO = "sung9155/i30-pd-dashboard"
DASH = "dashboard-i30pd-platform.apk"
HUB = "myapps-i30pd-platform.apk"
PHONE_INST = "i30pd-installer-android.apk"   # signed with its own key (i30pd_port/installer/android/build.sh)
BUNDLE = "i30-usb-update.zip"   # the USB update (docs/USB_UPDATE.md), made by scripts/usb_update.py
CERT = "c8a2e9bccf597c2fb6dc66bee293fc13f2fc47ec77bc6b2b0d52c11f51192ab8"   # the public AOSP platform test certificate (SHA-256)
CERT8 = CERT[:8]   # as the notes show it
CHANGES = ROOT / "docs/changes.txt"
IS_WIN = os.name == "nt"
EXE, BAT = (".exe", ".bat") if IS_WIN else ("", "")


def sh(*a, cwd=ROOT, check=True, capture=False):
    r = subprocess.run([str(x) for x in a], cwd=cwd, text=True, encoding="utf-8",
                       stdout=subprocess.PIPE if capture else None, stderr=subprocess.STDOUT if capture else None)
    if check and r.returncode:
        sys.exit("FAILED: " + " ".join(str(x) for x in a) + ("\n" + r.stdout if capture else ""))
    return r.stdout.strip() if capture else r.returncode


def sha(p):
    return hashlib.sha256(Path(p).read_bytes()).hexdigest()


def tools():
    java_home = next((Path(h) for h in (os.environ.get("JAVA_HOME"), "C:/Program Files/Eclipse Adoptium/jdk-17.0.20.101-hotspot")
                      if h and (Path(h) / ("bin/javac" + EXE)).exists()), Path("C:/Program Files/Eclipse Adoptium/jdk-17.0.20.101-hotspot"))   # a JAVA_HOME without javac (stale or a JRE) is skipped
    sdk = Path(os.environ.get("ANDROID_SDK", "D:/Android/sdk"))
    bt = sdk / "build-tools/34.0.0"
    keys = Path(os.environ.get("KEY_DIR", "D:/Utility/veloster-n-dashboard/build/keys"))
    if not (keys / "platform.pk8").is_file():
        keys = ROOT / "build/keys"
    t = dict(java=java_home / ("bin/java" + EXE), android=sdk / "platforms/android-17/android.jar", aapt2=bt / ("aapt2" + EXE),
             d8=bt / "lib/d8.jar", zipalign=bt / ("zipalign" + EXE), apksigner=bt / ("apksigner" + BAT),
             pk8=keys / "platform.pk8", cert=keys / "platform.x509.pem")
    missing = [k for k, v in t.items() if not v.exists()]
    if missing:
        sys.exit("Missing tool or key: " + ", ".join(f"{k}={t[k]}" for k in missing) + "  (set JAVA_HOME / ANDROID_SDK / KEY_DIR)")
    return t


def preflight(branch_ref):
    if sh("git", "status", "--porcelain", capture=True):
        sys.exit("The working tree has uncommitted changes; commit or stash them first.")
    sh("git", "fetch", "-q", "-f", "origin", "--tags")   # -f: test and phone-test move with every upload
    if branch_ref == "origin/beta" and sh("git", "rev-parse", "HEAD", capture=True) != sh("git", "rev-parse", "origin/beta", capture=True):
        sys.exit("test: HEAD must be exactly origin/beta (run `git merge --ff-only origin/beta`).")
    if branch_ref == "origin/main" and sh("git", "merge-base", "--is-ancestor", "origin/main", "HEAD", check=False):
        sys.exit("stable: HEAD must contain origin/main (cherry-pick onto it, or fast-forward).")
    print("HEAD", sh("git", "log", "--oneline", "-1", capture=True))


def check_signer(t, apk):
    """Stop unless the APK verifies and its one signer is the platform certificate: the whole SHA-256, not a part of it."""
    sh(t["apksigner"], "verify", apk)
    certs = sh(t["apksigner"], "verify", "--print-certs", apk, capture=True)
    found = [d.replace(":", "") for d in re.findall(r"^signer #\d+ certificate sha-256 digest: *([0-9a-f:]+)\s*$", certs.lower(), re.M)]
    if found != [CERT]:
        sys.exit(f"{Path(apk).name} is not signed with the expected platform certificate ({CERT8}…): " + (", ".join(found) or "no signer found"))


def build(t, out, name, tests=True):
    env = dict(os.environ, JAVA_HOME=str(t["java"].parents[1]))
    os.environ.update(env)
    if tests:   # CI runs scripts/test.py in its own jobs beside this one (build --no-tests)
        print("== host tests")
        sh(sys.executable, "-X", "utf8", "scripts/test.py", "--java", t["java"])
    print("== build + sign")
    build_dir = ROOT / "build/dashboard"
    shutil.rmtree(build_dir, ignore_errors=True)
    sh(sys.executable, "-X", "utf8", "scripts/build.py", "dashboard", "--java", t["java"], "--android-jar", t["android"],
       "--aapt2", t["aapt2"], "--r8-jar", t["d8"], "--out", build_dir, "--version-name", name,
       "--platform-key", t["pk8"], "--platform-cert", t["cert"])   # 내비 패치 signs the car's own patched navigation
    aligned = build_dir / "dashboard-aligned.apk"
    sh(t["zipalign"], "-f", "-p", "4", build_dir / "dashboard-UNSIGNED.apk", aligned)
    apk = out / DASH
    sh(t["apksigner"], "sign", "--key", t["pk8"], "--cert", t["cert"], "--v1-signing-enabled", "true", "--v2-signing-enabled", "false",
       "--v3-signing-enabled", "false", "--min-sdk-version", "17", "--out", apk, aligned)
    check_signer(t, apk)
    print(f"{DASH}: {apk.stat().st_size:,} B  sha256 {sha(apk)}")
    return apk


def has_usb_update(hub):
    """My Apps with the USB update (1.19+) carries the class UsbBundle; the ones before it do not."""
    with zipfile.ZipFile(hub) as z:
        return any(b"Lcom/veloster/carplayhub/usb/UsbBundle;" in z.read(n) for n in z.namelist() if re.fullmatch(r"classes\d*\.dex", n))


def usb_bundle(t, out, dash, hub):
    """out/i30-usb-update.zip from this release's two APKs, or None (and why) when it cannot or should not be made."""
    dst = out / BUNDLE
    dst.unlink(missing_ok=True)   # the previous release's bundle (downloaded with the other assets) holds another dashboard
    key = t["cert"].parent / "usb-update-key.pem"
    if not Path(hub).is_file():
        print(f"WARNING: no {HUB}: no USB update bundle")
    elif not has_usb_update(hub):
        print(f"== USB update bundle: skipped ({HUB} has no USB update)")
    elif not key.is_file():
        print(f"WARNING: no update key ({key}): the release goes out WITHOUT {BUNDLE}")
    else:
        print("== USB update bundle")
        check_signer(t, hub)   # My Apps comes from a release (or --asset), not from this build: the same certificate as the dashboard, or no bundle
        sh(sys.executable, "-X", "utf8", "scripts/usb_update.py", "--dashboard", dash, "--hub", hub, "--key", key, "--cert", t["cert"],
           "--aapt2", t["aapt2"], "--out", dst)
        return dst
    return None


def gh_json(*a):
    return json.loads(sh("gh", *a, "-R", REPO, capture=True))


def latest_tag():
    return gh_json("release", "view", "--json", "tagName")["tagName"]


def next_version(tag):
    m = re.fullmatch(r"v(\d+)\.(\d+)\.(\d+)", tag)
    return f"v{m[1]}.{m[2]}.{int(m[3]) + 1}"


def stable(a):
    preflight("origin/main")
    t = tools()
    prev = latest_tag()
    ver = a.version or next_version(prev)
    if not a.same_car:
        changes.need(CHANGES, "car", ver)   # 업데이트 내역: this version's summary, before anything is built
    notes = Path(a.notes).read_text(encoding="utf-8")
    out = Path(tempfile.mkdtemp(prefix="release-"))
    if a.same_car:   # only the phone's apps changed: the car's files stay the previous release's, byte for byte (no update offered in the car)
        print("== host tests")
        sh(sys.executable, "-X", "utf8", "scripts/test.py", "--java", t["java"])
    else:
        apk = build(t, out, ver)
    print(f"== other assets from {prev}")
    sh("gh", "release", "download", prev, "-R", REPO, "-D", out, "--skip-existing", "--pattern", "*")
    installers(argparse.Namespace(out=out, channel="stable", label=None))   # from this commit, as its tag's source says
    for item in a.asset or []:
        name, path = item.split("=", 1)
        shutil.copy(path, out / name)
        print("replaced", name)
    if a.same_car:
        check_signer(t, out / DASH)
        stored = {x["name"]: x["digest"] for x in gh_json("release", "view", prev, "--json", "assets")["assets"]}
        for n in (DASH, HUB, BUNDLE):
            if stored[n] != "sha256:" + sha(out / n):
                sys.exit(f"--same-car: {n} is not the one in {prev}")
    else:
        (out / DASH).write_bytes(apk.read_bytes())
    fontpack.build(out)   # this checkout's pack, over the previous release's
    modelpack.build(out)   # the Veloster's 3D model, out of the apps
    if not a.same_car:
        usb_bundle(t, out, out / DASH, out / HUB)
    files = sorted(p for p in out.iterdir() if p.is_file())
    sign = [f"AOSP platform 테스트 키 V1, cert SHA-256 `{CERT8}…`."]
    for p in files:
        if p.suffix == ".apk":
            sign.append(f"`{p.name}` {p.stat().st_size:,} B, sha256 `{sha(p)[:8]}…`.")
    block = " ".join(sign)
    if "{{SIGN}}" in notes:
        notes = notes.replace("{{SIGN}}", block)
    elif CERT8 not in notes:
        sys.exit("The notes have no signing line: add {{SIGN}} where it belongs.")
    notes_path = out / "notes.md"
    notes_path.write_text(notes, encoding="utf-8")
    title = a.title or f"{ver}"
    print(f"\nready: {ver} ({len(files)} assets in {out})\n  title: {title}\n  notes: {notes_path}")
    if not a.publish:
        print("Dry run. Add --publish to push main, tag, release and verify.")
        return
    sh("git", "tag", ver)
    if sh("git", "push", "--atomic", "origin", "HEAD:refs/heads/main", "refs/tags/" + ver, check=False):   # main and the tag together, or neither
        sh("git", "tag", "-d", ver)   # so the same command can run again
        sys.exit(f"FAILED: git push of main and {ver}; nothing was published.")
    sh("gh", "release", "create", ver, "-R", REPO, "--verify-tag", "--latest", "--title", title, "--notes-file", notes_path, *files)
    print("== verify /releases/latest/download")
    bad = 0
    for p in files:
        data = urllib.request.urlopen(f"https://github.com/{REPO}/releases/latest/download/{p.name}").read()
        ok = hashlib.sha256(data).hexdigest() == sha(p)
        bad += not ok
        print(("OK   " if ok else "DIFF ") + p.name)
    if bad:
        sys.exit("Some downloads differ from the files uploaded (a CDN cache can lag: check again in a minute).")
    print("Released", ver, "\nNext: run `release.py test --publish` so the test notes follow this version.")


def new_summary(a):
    """업데이트 내역 for a test build: its newest [car ...] entry must not be the one in the APK now on `test`."""
    mine = changes.top(CHANGES, "car")
    was = Path(tempfile.mkdtemp(prefix="release-was-"))
    sh("gh", "release", "download", "test", "-R", REPO, "-D", was, "--pattern", DASH, "--clobber")
    if mine is None or mine == changes.apk_top(was / DASH):
        if not a.same_changes:
            sys.exit(f"업데이트 내역: the newest car entry is still {mine}, the one in the APK now on `test`.\n"
                     + changes.HOW.format(app="car", id="test-" + time.strftime("%m%d") + "<letter>")
                     + "\n  Nothing new for the user (a rebuild)? Pass --same-changes.")
        print(f"업데이트 내역: no new entry (--same-changes), the newest stays {mine}")
    else:
        print(f"업데이트 내역: {mine}")


def move_tag(name, head):
    """`test` / `phone-test` to the commit whose files were just uploaded; no other tag."""
    assert name in ("test", "phone-test"), name
    if (sh("git", "ls-remote", "origin", "refs/tags/" + name, capture=True).split() or [""])[0] != head:
        sh("git", "tag", "-f", name, head)
        sh("git", "push", "-f", "origin", "refs/tags/" + name)
    print(f"tag {name} = {head[:8]}")


def commit_link(head):
    return f"[`{head[:8]}`](https://github.com/{REPO}/tree/{head})"


SOURCE = "- 소스 커밋: "
SOURCE_OF = (("계기판 · USB 묶음 · 설치기 ZIP", DASH), ("내 앱", HUB), ("휴대폰 설치 앱", PHONE_INST))


def source_line(body, head, sent):
    """The test notes with their "소스 커밋" line: HEAD for the files just sent (names), the commit it already names for the rest."""
    lines = body.split("\n")
    at = next((i for i, l in enumerate(lines) if l.startswith(SOURCE)), None)
    old = lines.pop(at) if at is not None else ""
    if at is None:
        at = next((i + 1 for i, l in enumerate(lines) if l.startswith("- 지금 파일: ")), 0)
    parts = []
    for label, name in SOURCE_OF:
        was = re.search(re.escape(label) + r" \[`[0-9a-f]{8}`\]\([^)]*/tree/([0-9a-f]{40})\)", old)
        if name in sent or was:
            parts.append(f"{label} {commit_link(head if name in sent else was[1])}")
        else:
            print(f"WARNING: the notes do not name the source commit of {name}")
    lines.insert(at, SOURCE + ", ".join(parts))
    return "\n".join(lines)


def test(a):
    preflight("origin/beta")
    t = tools()
    new_summary(a)
    out = Path(tempfile.mkdtemp(prefix="release-test-"))
    apk = build(t, out, "test-" + sh("git", "log", "-1", "--format=%cd-%h", "--date=format:%m%d", capture=True))   # test-1120-abc1234
    sh("gh", "release", "download", "test", "-R", REPO, "-D", out, "--pattern", HUB, "--clobber")
    given = []
    for item in a.asset or []:
        name, path = item.split("=", 1)
        if name not in (HUB, PHONE_INST):
            sys.exit(f"--asset {name}: only {HUB} and {PHONE_INST}, the rest is built here")
        given.append(Path(shutil.copy(path, out / name)))
    if any(p.name == HUB for p in given):
        check_signer(t, out / HUB)
    bundle = usb_bundle(t, out, apk, out / HUB)
    installers(argparse.Namespace(out=out, channel="test", label=None))
    packs = [fontpack.build(out), modelpack.build(out)]   # the 8 fonts (BundledFonts.pack) and the Veloster's 3D model (ModelPack), out of the APK; uploaded only when changed
    if not a.publish:
        print("Dry run. Add --publish to replace the test APK" + (" and the USB update bundle" if bundle else "") + " and refresh the notes.")
        return
    sent = [apk] + ([bundle] if bundle else []) + [out / z for z in ZIPS] + given
    stored = {x["name"]: x for x in gh_json("release", "view", "test", "--json", "assets")["assets"]}
    sent += [p for p in packs if stored.get(p.name, {}).get("digest") != "sha256:" + sha(p)]
    sh("gh", "release", "upload", "test", "-R", REPO, *sent, "--clobber")
    stored = {x["name"]: x for x in gh_json("release", "view", "test", "--json", "assets")["assets"]}
    for p in sent:
        if stored[p.name]["digest"] != "sha256:" + sha(p):
            sys.exit(f"The stored test {p.name} digest does not match the file uploaded.")
    if not bundle and BUNDLE in stored:   # a bundle of an older dashboard would offer it as an update
        sh("gh", "release", "delete-asset", "test", BUNDLE, "-R", REPO, "-y")
        print(f"removed the old {BUNDLE} from test")
    print("test " + " and ".join(p.name for p in sent) + " replaced, digests match")
    head_commit = sh("git", "rev-parse", "HEAD", capture=True)
    move_tag("test", head_commit)
    cur = gh_json("release", "view", "test", "--json", "name,body")
    was_body = re.sub(r"\r+\n", "\n", cur["body"])
    cur["body"] = source_line(was_body, head_commit, [p.name for p in sent])
    stable_tag = latest_tag()
    m = re.match(r"테스트 — (v\d+\.\d+\.\d+)(.*)", cur["name"])
    if m and m[1] != stable_tag:
        title = f"테스트 — {stable_tag}{m[2]}"
        head, rest = cur["body"].split("\n", 8)[:8], cur["body"].split("\n", 8)[8:]
        body = "\n".join(l.replace(m[1], stable_tag) for l in head) + "\n" + "\n".join(rest)   # header lines only; the history below stays
        notes = out / "test-notes.md"
        # Bytes, not write_text: on Windows write_text turned the body's \r\n into \r\r\n, so the blank lines doubled on
        # every run until GitHub refused the notes (125,000 characters). Normalise to \n and at most one blank line.
        body = re.sub(r"\n{3,}", "\n\n", re.sub(r"\r+\n", "\n", body))
        notes.write_bytes(body.encode("utf-8"))
        sh("gh", "release", "edit", "test", "-R", REPO, "--title", title, "--notes-file", notes)
        print("test title:", title)
    else:
        print("test title already follows", stable_tag)
        if cur["body"] != was_body:
            notes = out / "test-notes.md"
            notes.write_bytes(cur["body"].encode("utf-8"))
            sh("gh", "release", "edit", "test", "-R", REPO, "--notes-file", notes)
    try:
        notes_cmd(a, out)   # the notes draft and its diff against the text now on GitHub; never written there by itself
    except SystemExit as e:
        print("notes draft skipped:", e)


# ---- 배포 노트 초안 (I2): the test notes' rule (owner 12-09) from docs/changes.txt, shown as a diff, applied by a person ----
SECTION = re.compile(r"^- \*\*")
BUILD = re.compile(r"\btest-\d{4}[a-z]\b")
WEEK_DAYS = 7


def notes_draft(body, entries, in_stable, stable_tag, today):
    """The test release's notes as the rule wants them, from the text on GitHub now (body) and the car's test entries of
    docs/changes.txt (entries: [(id, 'YYYY-MM-DD', [(ko, en), ...])], newest first). in_stable: the ids already in the
    stable release. A section (a '- **' line and what follows it) goes when every build it names is in stable, stays one
    line (its title) when it is over a week old, and stays as written otherwise; an entry newer than every build the sections
    name becomes a section on top. The header's stable version and the closing '그 밖은 …' line follow stable_tag. today: a date."""
    import datetime
    lines = re.sub(r"\r+\n", "\n", body).split("\n")
    i = next((k for k, l in enumerate(lines) if SECTION.match(l)), len(lines))
    head = [re.sub(r"v\d+\.\d+\.\d+", stable_tag, l) if "정식" in l else l for l in lines[:i]]
    secs, tail = [], []
    for l in lines[i:]:
        if SECTION.match(l):
            secs.append([l])
        elif l.startswith("그 밖은 ") or tail:
            tail.append(l)
        elif secs:
            secs[-1].append(l)
    named = set()
    kept = []
    for s in secs:
        ids = set(BUILD.findall("\n".join(s)))
        named |= ids
        if ids and ids <= in_stable:
            continue
        m = re.search(r"\((\d{4}-\d{2}-\d{2})", s[0])
        old = m and (today - datetime.date.fromisoformat(m[1])).days > WEEK_DAYS
        kept.append([s[0], ""] if old else s)
    new = []
    for bid, date, rows in entries:   # only above the newest build the notes name: one below it missing was taken out by hand
        if bid in named:
            break
        if bid in in_stable or (today - datetime.date.fromisoformat(date)).days > WEEK_DAYS:
            continue
        new.append([f"- **{rows[0][0]}** ({date}, {bid} · 실차 미확인)"] + [f"  - {ko}" for ko, _ in rows[1:]] + [""])
    url = f"https://github.com/{REPO}/releases/tag/{stable_tag}"
    out = head + [l for s in new + kept for l in s] + [f"그 밖은 [{stable_tag} 정식]({url})과 같음."]
    return re.sub(r"\n{3,}", "\n\n", "\n".join(out)).strip() + "\n"


def in_stable_ids(entries, days=30):
    """The test entries whose builds are in the stable release: every commit that changed code between the commit that
    added the entry to docs/changes.txt and the one before it has its patch on main (git cherry: stable releases
    cherry-pick from beta). Only the last `days` days are looked at; a person checks the draft anyway."""
    import datetime
    sh("git", "fetch", "-q", "origin", "main", "beta")
    added = {}
    for bid, date, _ in entries:
        if (datetime.date.today() - datetime.date.fromisoformat(date)).days > days:
            break
        log = sh("git", "log", "--format=%H", "-S", f"[car {bid}]", "origin/beta", "--", "docs/changes.txt", capture=True).split()
        if log:
            added[bid] = log[-1]
    out, ids = set(), list(added)
    for k, bid in enumerate(ids):
        prev = added[ids[k + 1]] if k + 1 < len(ids) else added[bid] + "~1"
        missing = False
        for l in sh("git", "cherry", "origin/main", added[bid], prev, capture=True).splitlines():
            sign, c = l.split()[:2]
            files = sh("git", "show", "--format=", "--name-only", c, capture=True).split()
            if sign == "+" and any(not f.startswith("docs/") for f in files):
                missing = True
                break
        if not missing:
            out.add(bid)
    return out


def notes_cmd(a, out=None):
    """release.py notes: the draft into a file and its diff against the text on GitHub now. Nothing is sent; the line to
    apply it is printed for a person to run after reading the diff (other sessions edit the notes too)."""
    import datetime, difflib
    cur = gh_json("release", "view", "test", "--json", "body")["body"]
    entries = changes.load(CHANGES)["car"]
    tests = [e for e in entries if e[0].startswith("test-")]
    draft = notes_draft(cur, tests, in_stable_ids(tests), latest_tag(), datetime.date.today())
    out = Path(getattr(a, "out", None) or out or tempfile.mkdtemp(prefix="release-notes-"))
    out.mkdir(parents=True, exist_ok=True)
    f = out / "test-notes-draft.md"
    f.write_bytes(draft.encode("utf-8"))
    was = re.sub(r"\n{3,}", "\n\n", re.sub(r"\r+\n", "\n", cur)).strip().splitlines()
    diff = list(difflib.unified_diff(was, draft.strip().splitlines(), "GitHub now", "draft", n=0, lineterm=""))
    print("\n".join(diff) if diff else "notes draft: the same as GitHub now")
    print(f"notes draft: {f}\n  after reading the diff:  gh release edit test -R {REPO} --notes-file \"{f}\"")
    return f


def phone(a):
    """phone-test: the signed seconddisplay.apk and its phone.json in DIR (docs/PHONE_RELEASE.md), built from HEAD."""
    preflight("origin/beta")
    apk, js = Path(a.dir) / "seconddisplay.apk", Path(a.dir) / "phone.json"
    new, now = json.loads(js.read_text(encoding="utf-8")), json.loads(urllib.request.urlopen(f"https://github.com/{REPO}/releases/latest/download/phone.json").read())
    if new["versionCode"] <= now["versionCode"]:   # 정식 users who switch to 테스트 would not see it as an update
        sys.exit(f"phone versionCode {new['versionCode']} is not above the latest stable's {now['versionCode']}: raise it in apps/seconddisplay/AndroidManifest.xml")
    if new["sha256"] != sha(apk):
        sys.exit("phone.json is not of this seconddisplay.apk (sha256)")
    if f'android:versionCode="{new["versionCode"]}" android:versionName="{new["versionName"]}"' not in (ROOT / "apps/seconddisplay/AndroidManifest.xml").read_text(encoding="utf-8"):
        sys.exit(f"phone.json says {new['versionName']} ({new['versionCode']}), HEAD's manifest does not: build it from HEAD")
    sh("gh", "release", "upload", "phone-test", apk, js, "-R", REPO, "--clobber")
    head = sh("git", "rev-parse", "HEAD", capture=True)
    move_tag("phone-test", head)
    notes = Path(a.dir) / "phone-notes.md"
    notes.write_bytes(phone_source(gh_json("release", "view", "phone-test", "--json", "body")["body"], head, new).encode("utf-8"))
    sh("gh", "release", "edit", "phone-test", "-R", REPO, "--notes-file", notes)


def phone_source(body, head, new):
    """The phone-test notes with their two build lines on this upload; the rest as it is."""
    body = re.sub(r"\r+\n", "\n", body)
    for start, line in (("sha256: ", new["sha256"]), ("빌드 커밋: ", f"beta {commit_link(head)} (versionCode {new['versionCode']}, {new['versionName']})")):
        body, n = re.subn("^" + start + ".*$", lambda m: start + line, body, count=1, flags=re.M)
        if not n:
            body = start + line + "\n" + body
    return body


INST = ROOT / "i30pd_port/installer"
WIN = [("i30 PD 설치.cmd", "win/i30 PD 설치.cmd", 0o777),
       # install.ps1 and 설치.cmd at the top only for installers up to 2026-11-29 updating themselves: they want both there, copy
       # only top-level files and restart the top install.ps1 (or reopen the old window, which calls it). That install.ps1 brings
       # files/ over from their unzipped update and tidies the top; the first run of a new installer deletes the two.
       ("install.ps1", "install.ps1", 0o666), ("설치.cmd", "설치.cmd", 0o777),
       ("files/설치.cmd", "설치.cmd", 0o777), ("files/삭제.cmd", "삭제.cmd", 0o777),
       ("files/진단기록.cmd", "진단기록.cmd", 0o777), ("files/install.ps1", "install.ps1", 0o666), ("files/gui.ps1", "gui.ps1", 0o666),
       ("files/알수없는장치_해결.pdf", "알수없는장치_해결.pdf", 0o666)]
MAC = [("i30 PD 설치.command", "mac/i30 PD 설치.command", 0o755), ("files/설치.command", "설치.command", 0o755),
       ("files/삭제.command", "삭제.command", 0o755), ("files/진단기록.command", "진단기록.command", 0o755), ("files/gui.js", "mac/gui.js", 0o644)]
LEGAL = [("LICENSE.txt", "../../LICENSE", 0o644), ("LICENSE-MIT.txt", "../../LICENSE-MIT.txt", 0o644), ("NOTICE.md", "../../NOTICE.md", 0o644)]   # with every copy
WIN += [("files/" + n, src, mode) for n, src, mode in LEGAL]
MAC += [("files/" + n, src, mode) for n, src, mode in LEGAL]
ZIPS = {   # asset: (name in the ZIP, file in i30pd_port/installer, mode)
    "i30pd-installer-windows.zip": WIN,   # "i30 PD 설치" at the top (and the two above), the rest in files/
    "i30pd-installer-mac.zip": MAC,   # mac installers up to 2026-11-29 cannot take a folder (they cp each top entry): new download
    "i30pd-installer-linux.zip": [("install.sh", "설치.command", 0o755), ("uninstall.sh", "linux/uninstall.sh", 0o755),
                                  ("diag.sh", "linux/diag.sh", 0o755)] + LEGAL,   # terminal users: flat as before
}


def stamp(data, src, channel, label):
    """Write the channel (and, for tests, a version) into install.ps1 / 설치.command; refuse a file with the wrong line endings."""
    if src.endswith(".ps1") and not (data.startswith(b"\xef\xbb\xbf") and b"\r\n" in data):
        sys.exit(src + " must be UTF-8 with BOM and CRLF (Windows PowerShell 5.1 reads Korean only then).")
    if src.endswith(".cmd") and b"\r\n" not in data:
        sys.exit(src + " must have CRLF line endings (cmd.exe misreads LF-only batch files).")
    if src.endswith(".command") or src.endswith(".sh"):
        if b"\r" in data:
            sys.exit(src + " has CR line endings; bash would fail on it.")
    if src not in ("install.ps1", "설치.command"):
        return data
    for key, val in (("InstallerChannel|INSTALLER_CHANNEL", channel), ("InstallerVersion|INSTALLER_VERSION", label)):
        if val:
            data, n = re.subn(rb"^(\$?(?:" + key.encode() + rb")\s*=\s*)'[^']*'", lambda m: m[1] + b"'" + val.encode() + b"'", data, count=1, flags=re.M)
            if n != 1:
                sys.exit(f"{src}: no {key} line to stamp")
    return data


def installers(a):
    out = Path(a.out)
    out.mkdir(parents=True, exist_ok=True)
    for asset, files in ZIPS.items():
        with zipfile.ZipFile(out / asset, "w", zipfile.ZIP_DEFLATED) as z:
            for name, src, mode in files:
                zi = zipfile.ZipInfo(name, time.localtime()[:6])
                zi.create_system, zi.external_attr, zi.compress_type = 3, (0o100000 | mode) << 16, zipfile.ZIP_DEFLATED   # unix mode: unzip keeps +x
                z.writestr(zi, stamp((INST / src).read_bytes(), src, a.channel, a.label))
        print(f"{asset}: {(out / asset).stat().st_size:,} B  sha256 {sha(out / asset)}  ({a.channel})")


def build_only(a):
    out = Path(a.out); out.mkdir(parents=True, exist_ok=True)
    build(tools(), out, a.name, not a.no_tests)


def main():
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    s = p.add_subparsers(dest="cmd", required=True)
    st = s.add_parser("stable")
    st.add_argument("--notes", required=True, help="release notes (markdown); {{SIGN}} becomes the signing line")
    st.add_argument("--title")
    st.add_argument("--version", help="default: the latest tag with the patch number + 1")
    st.add_argument("--asset", action="append", metavar="NAME=PATH", help="replace one of the previous release's files")
    st.add_argument("--publish", action="store_true")
    st.add_argument("--same-car", action="store_true", help="only the phone's apps changed: the dashboard, My Apps and USB bundle of the previous release, not built again")
    te = s.add_parser("test")
    te.add_argument("--publish", action="store_true")
    te.add_argument("--move-tag", action="store_true", help=argparse.SUPPRESS)   # always now; old command lines still work
    te.add_argument("--asset", action="append", metavar="NAME=PATH", help=f"{HUB} or {PHONE_INST}, built by hand from HEAD")
    te.add_argument("--same-changes", action="store_true", help="a rebuild: docs/changes.txt has no new [car ...] entry on purpose")
    ins = s.add_parser("installers")
    ins.add_argument("channel", choices=("stable", "test"))
    ins.add_argument("--out", required=True)
    ins.add_argument("--label", help=argparse.SUPPRESS)   # tests: a different installer version in the ZIP
    no = s.add_parser("notes", help="the test notes draft and its diff against GitHub now (nothing sent)")
    no.add_argument("--out", help="folder for test-notes-draft.md")
    bu = s.add_parser("build")
    bu.add_argument("--out", required=True)
    bu.add_argument("--name", default="ci", help="versionName for the APK")
    bu.add_argument("--no-tests", action="store_true", help="CI: the host tests run in their own jobs")
    ph = s.add_parser("phone", help="upload a signed phone build to phone-test; stops unless its versionCode is above the latest stable's")
    ph.add_argument("dir", help="folder with seconddisplay.apk and phone.json")
    a = p.parse_args()
    {"phone": phone, "stable": stable, "test": test, "installers": installers, "build": build_only, "notes": notes_cmd}[a.cmd](a)


if __name__ == "__main__":
    main()
