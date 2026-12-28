#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""The Veloster's 3D model, apart from the apps: i30pd-veloster-3d.zip from modelpack/veloster (owner 2026-12-28).

  python scripts/modelpack.py --out DIR      # writes DIR/i30pd-veloster-3d.zip, prints its size and sha256

The model is CC BY-NC-SA 4.0 (non-commercial), so no APK carries it: the phone app fetches this ZIP from the release and
sends it to the car, or it goes on a USB stick as it is, not unzipped. The apps take only the size and SHA-256 written in
ModelPack.java. Stored, not deflated, with fixed dates: the same files give the same bytes with any zlib.
"""
import argparse, hashlib, zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SRC = ROOT / "modelpack/veloster"
NAME = "i30pd-veloster-3d.zip"
README = """벨로스터 3D 모델 (i30 PD 계기판 · i30 보조화면)

이 ZIP은 풀지 말고 그대로 쓰기
1. 폰: i30 보조화면 → 설정 → 화면 · 밤 → 벨로스터 3D 모델
2. USB: 이 ZIP을 USB 메모리 맨 위에 복사 → 차에 꽂고 내 차 화면 열기

모델: "2022 Hyundai Veloster N" · Ddiaz Design · CC BY-NC-SA 4.0 (비영리)
원작자 · 바꾼 점 · 라이선스: LICENSE.txt. 앱 코드의 라이선스(MIT · GPL) 대상이 아님

Veloster 3D model for the i30 PD dashboard. Do not unzip: copy this ZIP to the root of a USB stick, or get it in the
phone app. CC BY-NC-SA 4.0, non-commercial; author and changes in LICENSE.txt. Not under the app's own licence.
"""


def build(out):
    dst = Path(out) / NAME
    with zipfile.ZipFile(dst, "w", zipfile.ZIP_STORED) as z:
        def put(name, data):
            zi = zipfile.ZipInfo(name, (2026, 1, 1, 0, 0, 0))
            zi.create_system, zi.external_attr = 3, 0o100644 << 16   # the same bytes on Windows and Linux
            z.writestr(zi, data)
        put("README.txt", README.encode("utf-8"))
        for name in ("LICENSE.txt", "js.bin", "lamp_base.png", "lamp_glow.png"):
            data = (SRC / name).read_bytes()
            put(name, data.replace(b"\r\n", b"\n") if name.endswith(".txt") else data)   # a CRLF checkout too
    return dst


def main():
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("--out", default=".")
    p = build(ap.parse_args().out)
    print(f"{p.name}: {p.stat().st_size:,} B  sha256 {hashlib.sha256(p.read_bytes()).hexdigest()}")


if __name__ == "__main__":
    main()
