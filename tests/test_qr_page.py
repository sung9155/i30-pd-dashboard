"""QR 신고's page (docs/install/qr.html): reads what the app writes, sends nothing by itself, is not linked or searched for."""
import re
import shutil
import subprocess
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
PAGE = ROOT / "docs/install/qr.html"


class QrPageTests(unittest.TestCase):
    text = PAGE.read_text(encoding="utf-8")

    @unittest.skipUnless(shutil.which("node"), "no node")
    def test_reads_the_app(self):
        subprocess.run(["node", ROOT / "tests/qr_page.js", PAGE, ROOT / "tests/qr_page_sample.txt"], check=True)

    def test_same_form_and_cars_as_the_app(self):
        java = (ROOT / "shared/src/com/veloster/diagnostics/Report.java").read_text(encoding="utf-8")
        self.assertIn(re.search(r'FORM_ID="([^"]+)"', java)[1], self.text)
        entry = re.findall(r"entry\.\d+", re.search(r"ENTRY=\{(.*?)\}", java)[1])
        self.assertEqual(entry[:3] + entry[4:], re.findall(r"entry\.\d+", self.text))   # not 설명: the user's own
        names = re.search(r"NAMES = \{(.*?)\};", (ROOT / "shared/src/com/veloster/vehicle/CarModel.java").read_text(encoding="utf-8"), re.S)[1]
        for product, name in re.findall(r'\{"(\w+)", "([^"]+)"\}', names):
            self.assertIn(f'{product}:["{name}",', self.text)

    def test_nothing_goes_out(self):
        self.assertIn('content="noindex', self.text)
        self.assertIn("default-src 'none'", self.text)
        self.assertEqual(["https://docs.google.com/forms/d/e/"], [u[:34] for u in re.findall(r"https?://[^\"'` ]+", self.text)])
        self.assertIsNone(re.search(r"innerHTML|insertAdjacent|document\.write|\beval\b|fetch\(|sendBeacon|<img|<link|src=|url\(|@import", self.text))
        for f in [*(ROOT / "docs/install").glob("*.html"), *(ROOT / "docs/install").glob("*.js"), ROOT / "docs/index.html"]:
            self.assertTrue(f == PAGE or "qr.html" not in f.read_text(encoding="utf-8"), f"{f.name} links to it")


if __name__ == "__main__":
    unittest.main()
