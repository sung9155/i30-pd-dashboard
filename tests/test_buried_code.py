"""A statement run into the // comment before it never runs (owner 12-25): 플로팅 레트로 had VFD's colours and 정비 상태 no "코드 없음"
because the newline after a comment was lost."""
import re
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
STRING = re.compile(r'"(?:\\.|[^"\\])*"|\'(?:\\.|[^\'\\])+\'|/\*.*?\*/')
# x=...; or break; at the end of the comment. An English note may end in ";" too, but has no x=y in it.
CODE = re.compile(r"(?:[\w\])][-+*/|&]?=(?![=\s])[^;()]*(?:\([^;]*\)[^;()]*)*|\b(?:break|continue|return));\s*$")


def buried(line):
    """The code at the end of a line's // comment, or None."""
    at = STRING.sub(lambda m: " " * len(m.group()), line).find("//")
    return CODE.search(line, at + 2) if at >= 0 else None


class BuriedCodeTest(unittest.TestCase):
    def test_the_three_that_were(self):
        for line in ('bold=chakraBold();   // the mono font spread "98 · 91"box=0xffb4500f;greenRed=false;break;',
                     'dt.value=v;   // unknown, not "off"dt.aside=dc<0?t("조회 기록 없음"):dc+t("개");',
                     'throw bad(i);   // killed the app (12-09)char c=s.charAt(i);'):
            self.assertTrue(buried(line), line)
        for line in ('a=1;b=2;break;   // the lamp', 'String u="http://a/?x=1;";', "// low nibble: P=0, D=5, S=8 (each seen in the car;", "// the colour = the album art; then the title;"):
            self.assertFalse(buried(line), line)

    def test_the_sources(self):
        found = [f"{p.relative_to(ROOT)}:{n}: {line.strip()[-120:]}"
                 for top in ("shared", "apps", "myapps", "tests", "i30pd_port") for p in sorted((ROOT / top).rglob("*.java"))
                 for n, line in enumerate(p.read_text(encoding="utf-8").splitlines(), 1) if buried(line)]
        self.assertEqual([], found)


if __name__ == "__main__":
    unittest.main()
