#!/usr/bin/env python3
"""Answer a report by its number (docs/REPORT_ANSWERS_ko.md).

  python scripts/answer.py ABCD-2345 --file 답.txt [--en answer.txt]              # check and show, nothing sent
  python scripts/answer.py ABCD-2345 --file 답.txt [--en answer.txt] --publish    # put it on the guide's site

Only an answer the owner has approved is published. It goes to main as docs/install/answers/<number>.txt (one commit through
the GitHub API, no checkout) and the Pages workflow is started; it is on the site in a minute or two. Anyone can read it."""
import argparse
import base64
import datetime
import json
import re
import subprocess
import sys
from pathlib import Path

LETTERS = "23456789ABCDEFGHJKMNPQRSTUVWXYZ"   # Report.LETTERS
NUMBER = re.compile(f"[{LETTERS}]{{4}}-[{LETTERS}]{{4}}")
MAX_BYTES, SPLIT = 20000, "--- en ---"   # Report.ANSWER_BYTES, Report.answer
REPO = "sung9155/i30-pd-dashboard"
ME = {"name": "sung9155", "email": "12976500+sung9155@users.noreply.github.com"}
PRIVATE = {
    "메일 주소": r"[\w.+-]+\s*@\s*[\w-]+(\.[\w-]+)+",
    "전화번호": r"(?<![\d.])(\+?82[-. ]?\(?0?\)?|\(?0)(1[016789]|2|[3-6][1-5]|70|50\d)\)?[-. ]?\d{3,4}[-. ]?\d{4}(?![\d.])",
    "기기 주소": r"(?<![0-9A-Fa-f])([0-9A-Fa-f]{2}[:-]){5}[0-9A-Fa-f]{2}(?![0-9A-Fa-f])|(?<![0-9A-Za-z])(?=\d*[A-Fa-f])(?=[A-Fa-f]*\d)[0-9A-Fa-f]{12}(?![0-9A-Za-z])",
    "IP 주소": r"(?<![\d.v])(\d{1,3}\.){3}\d{1,3}(?![\d.])",
    "기기 번호": r"(?<!\d)\d{15}(?!\d)|(?<![0-9A-Za-z])(?=\d*[a-f])(?=[a-f]*\d)[0-9a-f]{16}(?![0-9A-Za-z])",
    "차대 번호": r"(?<![0-9A-Za-z])(?=[A-Z]*\d)(?=\d*[A-Z])[A-HJ-NPR-Z0-9]{17}(?![0-9A-Za-z])",
    "차량 번호": r"(?<!\d)\d{2,3}\s?[가나다라마거너더러머버서어저고노도로모보소오조구누두루무부수우주바사아자배하허호]\s?\d{4}(?!\d)",
}


def text(number, ko, en="", day=None):
    """The answer's file, or SystemExit with why not."""
    if not NUMBER.fullmatch(number):
        raise SystemExit(f"신고 번호가 아님: {number!r} (예: ABCD-2345, 0 O 1 I L은 없음)")
    ko, en = (t.lstrip("\ufeff").replace("\r\n", "\n").strip() for t in (ko, en))
    if not ko:
        raise SystemExit("답이 비어 있음")
    for name, part in (("한국어", ko), ("영어", en)):
        if SPLIT in part:
            raise SystemExit(f"{name} 답에 {SPLIT!r} 줄이 있음: 영어 답은 --en 파일로")
        found = [f"{what}: {m[0]!r}" for what, how in PRIVATE.items() for m in re.finditer(how, part)]
        if found:
            raise SystemExit(f"{name} 답에 올리면 안 되는 것처럼 보이는 글이 있음\n  " + "\n  ".join(found))
    out = f"{day or datetime.date.today().isoformat()}\n{ko}\n" + (f"\n{SPLIT}\n{en}\n" if en else "")
    if len(out.encode("utf-8")) > MAX_BYTES:
        raise SystemExit(f"너무 김: {len(out.encode('utf-8'))}바이트 (최대 {MAX_BYTES})")
    return out


def gh(*args, **kw):
    return subprocess.run(["gh", *args], capture_output=True, text=True, encoding="utf-8", **kw)


def publish(number, body, replace):
    at = f"repos/{REPO}/contents/docs/install/answers/{number}.txt"
    had = gh("api", f"{at}?ref=main")
    if had.returncode and "404" not in had.stderr:
        raise SystemExit(f"GitHub 확인 실패: {had.stderr.strip()}")
    if had.returncode == 0 and not replace:
        raise SystemExit("이 번호에는 이미 답이 있음: 바꾸려면 --replace (앱에는 새 답으로 다시 나옴)")
    data = {"message": "신고 답", "branch": "main", "content": base64.b64encode(body.encode("utf-8")).decode(), "author": ME, "committer": ME}
    if had.returncode == 0:
        data["sha"] = json.loads(had.stdout)["sha"]
    put = gh("api", "-X", "PUT", at, "--input", "-", input=json.dumps(data))
    if put.returncode:
        raise SystemExit(f"올리기 실패: {put.stderr.strip()}")
    print("main에 올림:", json.loads(put.stdout)["commit"]["sha"][:8])
    run = gh("workflow", "run", "pages.yml", "-R", REPO, "--ref", "beta")
    if run.returncode:
        raise SystemExit(f"페이지 내보내기를 시작하지 못함(답은 main에 있음, Actions → Pages → Run workflow): {run.stderr.strip()}")
    print(f"1~2분 뒤: https://sung9155.github.io/i30-pd-dashboard/install/answers/{number}.txt")


def main():
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument("number")
    p.add_argument("--file", required=True, type=Path, help="the Korean answer, UTF-8")
    p.add_argument("--en", type=Path, help="the English answer, UTF-8 (optional)")
    p.add_argument("--publish", action="store_true")
    p.add_argument("--replace", action="store_true", help="with --publish: over an answer already there")
    a = p.parse_args()
    body = text(a.number, a.file.read_text(encoding="utf-8"), a.en.read_text(encoding="utf-8") if a.en else "")
    print(f"--- {a.number}.txt\n{body}---")
    if a.publish:
        publish(a.number, body, a.replace)
    else:
        print("올리지 않음: owner가 승인한 답만 --publish")


if __name__ == "__main__":
    sys.stdout.reconfigure(encoding="utf-8")
    main()
