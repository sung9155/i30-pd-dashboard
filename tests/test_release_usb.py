"""release.py and the USB update bundle: made only when My Apps has the USB update and the update key is there, and the
previous release's bundle (downloaded with the other assets) never goes out again; the My Apps APK taken from a release
is bundled only when the platform certificate signed it (the whole digest); a stable release tags first and pushes main
and the tag in one atomic push. No network, no signing."""
import hashlib
import importlib.util
import tempfile
import unittest
import zipfile
from pathlib import Path
from types import SimpleNamespace
from unittest import mock

ROOT = Path(__file__).resolve().parents[1]
spec = importlib.util.spec_from_file_location("release", ROOT / "scripts/release.py")
release = importlib.util.module_from_spec(spec); spec.loader.exec_module(release)


def apk(path, dex):
    with zipfile.ZipFile(path, "w") as z:
        z.writestr("AndroidManifest.xml", b"\x03\x00")
        z.writestr("classes.dex", b"dex\n035\x00" + dex)
    return path


class ReleaseUsbTests(unittest.TestCase):
    def test_skips(self):
        with tempfile.TemporaryDirectory() as tmp:
            t = Path(tmp)
            new = apk(t / "new.apk", b"Lcom/veloster/carplayhub/usb/UsbBundle;\x00")
            old = apk(t / "old.apk", b"Lcom/veloster/carplayhub/HubActivity;\x00")
            self.assertTrue(release.has_usb_update(new))
            self.assertFalse(release.has_usb_update(old))
            tools = {"cert": t / "keys/platform.x509.pem", "aapt2": t / "aapt2"}   # no usb-update-key.pem next to it
            for hub in (old, new, t / "missing.apk"):
                (t / release.BUNDLE).write_bytes(b"the previous release's bundle")
                self.assertIsNone(release.usb_bundle(tools, t, t / "dash.apk", hub))
                self.assertFalse((t / release.BUNDLE).exists(), hub.name)


def certs(*digests):
    return "".join("Signer #%d certificate DN: CN=Android\nSigner #%d certificate SHA-256 digest: %s\nSigner #%d certificate SHA-1 digest: 27196e38\n"
                   % (i + 1, i + 1, d, i + 1) for i, d in enumerate(digests))


class ReleaseSignerTests(unittest.TestCase):
    def test_whole_digest(self):
        out = [""]
        with mock.patch.object(release, "sh", lambda *a, **k: out[0] if k.get("capture") else 0):
            tools = {"apksigner": "apksigner"}
            out[0] = certs(release.CERT); release.check_signer(tools, "x.apk")
            out[0] = certs(release.CERT.upper()); release.check_signer(tools, "x.apk")
            for bad in (certs(release.CERT[:8] + "0" * 56), certs("0" * 56 + release.CERT[:8]), certs(release.CERT, "0" * 64), certs(),
                        "Signer #1 certificate DN: CN=" + release.CERT + "\nSigner #1 certificate SHA-256 digest: " + "0" * 64 + "\n"):
                out[0] = bad
                with self.assertRaises(SystemExit, msg=bad):
                    release.check_signer(tools, "x.apk")

    def test_hub_checked_before_bundling(self):
        with tempfile.TemporaryDirectory() as tmp:
            t = Path(tmp); (t / "keys").mkdir(); (t / "keys/usb-update-key.pem").write_bytes(b"key")
            hub = apk(t / "hub.apk", b"Lcom/veloster/carplayhub/usb/UsbBundle;\x00")
            tools = {"cert": t / "keys/platform.x509.pem", "aapt2": t / "aapt2", "apksigner": "apksigner"}
            calls = []
            with mock.patch.object(release, "sh", lambda *a, **k: calls.append("bundle") or 0), \
                    mock.patch.object(release, "check_signer", lambda tools, apk: calls.append("check " + Path(apk).name), create=True):
                self.assertEqual(release.usb_bundle(tools, t, t / "dash.apk", hub), t / release.BUNDLE)
            self.assertEqual(calls, ["check hub.apk", "bundle"])
            del calls[:]
            with mock.patch.object(release, "sh", lambda *a, **k: calls.append("bundle") or 0), \
                    mock.patch.object(release, "check_signer", mock.Mock(side_effect=SystemExit("another signer")), create=True):
                with self.assertRaises(SystemExit):
                    release.usb_bundle(tools, t, t / "dash.apk", hub)
            self.assertEqual(calls, [])


class StablePushTests(unittest.TestCase):
    def run_stable(self, tmp, push_rc, summary="[car v1.2.4] 2026-12-09\n요약 | Summary\n", same_car=False, stored=b"old"):
        t = Path(tmp); (t / "notes.md").write_text("notes {{SIGN}}", encoding="utf-8"); (t / "out").mkdir()
        (t / "changes.txt").write_text(summary, encoding="utf-8")
        calls = []

        def sh(*a, **k):
            calls.append([str(x) for x in a])
            if a[:3] == ("gh", "release", "download"):   # the previous release's files
                for n in (release.DASH, release.HUB, release.BUNDLE):
                    (t / "out" / n).write_bytes(b"old")
            return "" if k.get("capture") else push_rc if a[:2] == ("git", "push") else 0

        def build(tools, out, name):
            calls.append(["build"])
            (out / release.DASH).write_bytes(b"apk")
            return out / release.DASH

        with mock.patch.object(release, "sh", sh), mock.patch.object(release, "preflight", lambda ref: None), \
                mock.patch.object(release, "tools", lambda: {"java": "java"}), mock.patch.object(release, "latest_tag", lambda: "v1.2.3"), \
                mock.patch.object(release, "build", build), mock.patch.object(release, "usb_bundle", lambda *a: None), mock.patch.object(release.fontpack, "build", lambda out: None), mock.patch.object(release.modelpack, "build", lambda out: None), mock.patch.object(release, "installers", lambda a: None), \
                mock.patch.object(release.tempfile, "mkdtemp", lambda prefix: str(t / "out")), \
                mock.patch.object(release, "CHANGES", t / "changes.txt"), mock.patch.object(release, "check_signer", lambda t, a: None), \
                mock.patch.object(release, "gh_json", lambda *a: {"assets": [{"name": n, "digest": "sha256:" + hashlib.sha256(stored).hexdigest()} for n in (release.DASH, release.HUB, release.BUNDLE)]}), \
                mock.patch.object(release.urllib.request, "urlopen", lambda url: SimpleNamespace(read=lambda: (t / "out" / url.rsplit("/", 1)[1]).read_bytes())):
            try:
                release.stable(SimpleNamespace(version=None, notes=str(t / "notes.md"), asset=None, title=None, publish=True, same_car=same_car))
                return calls, None
            except SystemExit as e:
                return calls, e

    def test_tag_first_one_atomic_push(self):
        with tempfile.TemporaryDirectory() as tmp:
            calls, stopped = self.run_stable(tmp, 0)
        self.assertIsNone(stopped)
        git = [c for c in calls if c[0] == "git"]
        self.assertEqual(git, [["git", "tag", "v1.2.4"], ["git", "push", "--atomic", "origin", "HEAD:refs/heads/main", "refs/tags/v1.2.4"]])
        self.assertLess(calls.index(git[1]), [c[:3] for c in calls].index(["gh", "release", "create"]))

    def test_failed_push_publishes_nothing(self):
        with tempfile.TemporaryDirectory() as tmp:
            calls, stopped = self.run_stable(tmp, 1)
        self.assertIsNotNone(stopped)
        self.assertEqual([c for c in calls if c[0] == "git"][-1], ["git", "tag", "-d", "v1.2.4"])   # the same command can run again
        self.assertNotIn(["gh", "release", "create"], [c[:3] for c in calls])

    def test_no_summary_nothing_built(self):
        """업데이트 내역: a stable release whose version has no [car ...] entry on top stops before the build."""
        with tempfile.TemporaryDirectory() as tmp:
            calls, stopped = self.run_stable(tmp, 0, "[car v1.2.3] 2026-12-08\n요약 | Summary\n")
        self.assertIn("v1.2.4", str(stopped))
        self.assertEqual(calls, [])

    def test_same_car_keeps_the_previous_files(self):
        """--same-car: no [car ...] entry asked, the tests still run, nothing of the car built; another file there stops it."""
        with tempfile.TemporaryDirectory() as tmp:
            calls, stopped = self.run_stable(tmp, 0, "[car v1.2.3] 2026-12-08\n요약 | Summary\n", same_car=True)
            self.assertEqual((Path(tmp) / "out" / release.DASH).read_bytes(), b"old")
        self.assertIsNone(stopped)
        self.assertNotIn(["build"], calls)
        self.assertTrue(any("scripts/test.py" in c for c in calls))
        with tempfile.TemporaryDirectory() as tmp:
            calls, stopped = self.run_stable(tmp, 0, same_car=True, stored=b"other")
        self.assertIn(release.DASH, str(stopped))
        self.assertNotIn(["gh", "release", "create"], [c[:3] for c in calls])


class TestSummaryTests(unittest.TestCase):
    """업데이트 내역: a test release needs a newer [car ...] entry than the APK now on `test` carries."""
    def run_check(self, tmp, mine, published, same=False):
        t = Path(tmp); (t / "changes.txt").write_text(mine, encoding="utf-8"); (t / "was").mkdir(exist_ok=True)
        with zipfile.ZipFile(t / "was" / release.DASH, "w") as z:
            z.writestr("classes.dex", b"dex")
            if published is not None:
                z.writestr("assets/changes.txt", published)
        with mock.patch.object(release, "sh", lambda *a, **k: 0), mock.patch.object(release, "CHANGES", t / "changes.txt"), \
                mock.patch.object(release.tempfile, "mkdtemp", lambda prefix: str(t / "was")):
            release.new_summary(SimpleNamespace(same_changes=same))

    def test_new_entry_wanted(self):
        old, new = "[car test-1209a] 2026-12-09\n옛것 | Old\n", "[car test-1209b] 2026-12-09\n새것 | New\n"
        with tempfile.TemporaryDirectory() as tmp:
            self.run_check(tmp, new + old, old)
            self.run_check(tmp, old, None)   # the published APK is from before 업데이트 내역
            self.run_check(tmp, old, old, same=True)   # a rebuild, said so
            with self.assertRaises(SystemExit) as stop:
                self.run_check(tmp, old, old)
            self.assertIn("test-1209a", str(stop.exception))
            with self.assertRaises(SystemExit):
                self.run_check(tmp, "[car x] 2026-12-09\n" + "한 줄 | line\n" * 6, old)   # six lines: the file itself is refused



class SourceTests(unittest.TestCase):
    """소스 커밋: the notes name the commit each file was built from, and only test and phone-test ever move."""
    A, B = "a" * 40, "b" * 40

    def test_line(self):
        first = release.source_line("머리\n- 지금 파일: test-1\n- 다음", self.A, [release.DASH, release.HUB, release.PHONE_INST])
        self.assertEqual([l[:7] for l in first.split("\n")], ["머리", "- 지금 파일", "- 소스 커밋", "- 다음"])
        self.assertEqual(first.count("/tree/" + self.A), 3)
        again = release.source_line(first, self.B, [release.DASH])   # My Apps and the phone installer keep theirs
        self.assertEqual((again.count("/tree/" + self.B), again.count("/tree/" + self.A), again.count(release.SOURCE)), (1, 2, 1))
        self.assertLess(again.index(self.B), again.index(self.A))

    def test_phone_lines(self):
        new = {"versionCode": 276, "versionName": "2.76", "sha256": "f" * 64}
        got = release.phone_source("시험판\r\n빌드 커밋: beta 452d4b8a (versionCode 275, 2.75)\r\nsha256: 12\r\n\r\n- **그대로** sha256: x\r\n", self.B, new)
        self.assertEqual(got, f"시험판\n빌드 커밋: beta {release.commit_link(self.B)} (versionCode 276, 2.76)\nsha256: {'f' * 64}\n\n- **그대로** sha256: x\n")

    def test_tags(self):
        calls = []
        with mock.patch.object(release, "sh", lambda *a, **k: calls.append(a) or (self.A + "\trefs/tags/test" if k.get("capture") else 0)):
            release.move_tag("test", self.A)
            self.assertEqual(len(calls), 1)   # already there
            release.move_tag("phone-test", self.B)
            self.assertEqual(calls[-1], ("git", "push", "-f", "origin", "refs/tags/phone-test"))
            with self.assertRaises(AssertionError):
                release.move_tag("v1.39.0", self.B)


if __name__ == "__main__":
    unittest.main()
