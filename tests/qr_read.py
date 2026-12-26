#!/usr/bin/env python3
"""The QR pages QrReportPageTest drew (name.png + name.txt), read on a PC by two readers not ours: each must give the same bytes.
Not in test.py: needs `pip install zxing-cpp opencv-python-headless`. Run it when Qr.java's pictures change (QrTest says so).

    java -Dshots=FOLDER -cp OUT com.veloster.vehicle.QrReportPageTest && python tests/qr_read.py FOLDER"""
import sys
from pathlib import Path

import cv2
import zxingcpp

files = sorted(f for f in Path(sys.argv[1]).glob("*.png") if f.with_suffix(".txt").exists())
bad = [] if files else ["no pictures"]
for f in files:
    want = f.with_suffix(".txt").read_bytes()
    img = cv2.copyMakeBorder(cv2.imread(str(f), cv2.IMREAD_GRAYSCALE), 40, 40, 40, 40, cv2.BORDER_CONSTANT, value=255)
    z = zxingcpp.read_barcodes(img)
    got = {"zxing": z[0].bytes if z else b"", "opencv": cv2.QRCodeDetectorAruco().detectAndDecode(img)[0].encode()}
    for reader, b in got.items():
        print(f"{f.name} {reader}: {'same' if b == want else 'DIFFERENT'} ({len(b)} bytes)")
        if b != want:
            bad.append(f"{f.name} {reader}")
sys.exit(f"FAILED: {bad}" if bad else 0)
