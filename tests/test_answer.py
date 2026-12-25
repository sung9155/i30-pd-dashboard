"""scripts/answer.py: what may go on the public page, and the one rule for a number in its three places. Sends nothing."""
import importlib.util
import json
import re
import subprocess
import unittest
from pathlib import Path
from unittest import mock

ROOT = Path(__file__).resolve().parents[1]
spec = importlib.util.spec_from_file_location("answer", ROOT / "scripts/answer.py")
answer = importlib.util.module_from_spec(spec)
spec.loader.exec_module(answer)


class AnswerTests(unittest.TestCase):
    def test_file(self):
        self.assertEqual("2026-12-25\n고쳤습니다.\n둘째 줄\n\n--- en ---\nFixed.\n", answer.text("ABCD-2345", "\ufeff고쳤습니다.\r\n둘째 줄\r\n", "Fixed.", "2026-12-25"))
        self.assertEqual("2026-12-25\n고쳤습니다.\n", answer.text("ABCD-2345", "고쳤습니다.", day="2026-12-25"))

    def test_number(self):
        for bad in ("", "abcd-2345", "ABCD2345", "ABCD-234O", "ABCD-2341", "../ABCD-2345", "ABCD-2345\n", "ABCD-2345/x"):
            with self.assertRaises(SystemExit, msg=bad):
                answer.text(bad, "답")

    def test_same_letters_everywhere(self):
        java = re.search(r'LETTERS="(\w+)"', (ROOT / "shared/src/com/veloster/diagnostics/Report.java").read_text(encoding="utf-8"))[1]
        self.assertEqual(answer.LETTERS, java)
        js = re.search(r"/\^(\[[^\]]+\])\{4\}-", (ROOT / "scripts/install_page/src/faq.js").read_text(encoding="utf-8"))[1]
        self.assertEqual(answer.LETTERS, "".join(c for c in map(chr, range(128)) if re.fullmatch(js, c)))

    def test_private_stops(self):
        for bad in ("a.b+c@mail.example.com 로 주세요", "010-1234-5678", "01012345678", "+82 10-1234-5678", "02-123-4567", "031 123 4567", "AA:BB:CC:DD:EE:FF", "aa-bb-cc-dd-ee-ff",
                    "AABBCCDDEE0F", "192.0.2.7", "356938035643809", "9774d56d682e549c", "KMHAA00AAAA000000", "12가3456", "123 가 4567"):
            for ko, en in ((f"답: {bad} 입니다", ""), ("답", f"see {bad} here")):
                with self.assertRaises(SystemExit, msg=bad):
                    answer.text("ABCD-2345", ko, en)
        for ok in ("v1.37.0에서 고쳤습니다 (test-1225p, 폰 2.56).", "2026-12-25, 12345 km, 4500 rpm, 커밋 daf22c78", "설정 → 진단 → [폰 연결]", "암호 0567 / 1278, 오류 P0301", "12월 25일 1000 번"):
            answer.text("ABCD-2345", ok)
        with self.assertRaises(SystemExit):
            answer.text("ABCD-2345", "가" * 7000)
        with self.assertRaises(SystemExit):
            answer.text("ABCD-2345", "답\n--- en ---\nx")

    def test_publish(self):
        """Against a stand-in gh: a new file, one already there, and only with --replace over it."""
        calls, there = [], []

        def gh(args, **kw):
            calls.append((args, kw.get("input")))
            if args[1] == "api" and "-X" not in args:
                return subprocess.CompletedProcess(args, 0, '{"sha":"old"}', "") if there else subprocess.CompletedProcess(args, 1, "", "gh: Not Found (HTTP 404)")
            return subprocess.CompletedProcess(args, 0, '{"commit":{"sha":"0123456789"}}', "")

        with mock.patch.object(answer.subprocess, "run", gh), mock.patch("builtins.print"):
            answer.publish("ABCD-2345", "x", False)
            sent = json.loads(calls[1][1])
            self.assertEqual(("main", True, False), (sent["branch"], sent["author"]["email"].endswith("noreply.github.com"), "sha" in sent))
            self.assertIn("pages.yml", calls[2][0])
            there.append(1)
            with self.assertRaises(SystemExit):
                answer.publish("ABCD-2345", "x", False)
            answer.publish("ABCD-2345", "x", True)
            self.assertEqual("old", json.loads(calls[-2][1])["sha"])


if __name__ == "__main__":
    unittest.main()
