#!/usr/bin/env python3
"""Cut a real-car hscan recording into a small replay file for tests/DriveReplayTest (실차 기록 회귀 시험, E1).

Input: the Pi's HscanDump bin ("HSCB1\\n", u32 ms BE, u8 n, n x (u8 func, u8 size, bytes)) or an old text log of
"RAW ff 0b 8e 01 8b c7 01 00 ..." frames (hscandump raw, 2026-10-29: no times, spread evenly between PC_START and PC_END).
Output: the same HSCB1 records, gzip, from START to END seconds (times from 0), only the slots the engine reads.

  python scripts/drive_cut.py <recording> <start s> <end s> tests/drive/<name>.hscb.gz
  python scripts/drive_cut.py made tests/drive/made_pull.hscb.gz      a made-up full-throttle pull, no recording
"""
import datetime
import gzip
import math
import struct
import sys

# Telemetry.hscanPd's slots that feed the engine's judging: speed, EMS11/12, baro (boost), intake, spark, boost, the 6MT gear, ESP12,
# ambient, TCS13 braking, the lever, the gear, fuel. Doors, lamps, TPMS, the odometer are left out.
KEEP = {0x02, 0x08, 0x09, 0x0a, 0x0b, 0x0c, 0x0e, 0x10, 0x13, 0x14, 0x1b, 0x1d, 0x1f, 0x21}
HEADER = bytes([255, 11, 142, 1, 139, 199, 1, 0])


def read_bin(b):
    i, out = 6, []
    while i + 5 <= len(b):
        t, n = struct.unpack(">I", b[i:i + 4])[0], b[i + 4]
        i += 5
        recs = []
        for _ in range(n):
            if i + 2 > len(b):
                return out
            f, s = b[i], b[i + 1]
            if i + 2 + s > len(b):
                return out
            recs.append((f, b[i + 2:i + 2 + s]))
            i += 2 + s
        out.append((t, recs))
    return out


def read_raw(text):
    def stamp(key):
        for line in text.splitlines():
            if line.startswith("# " + key + "=") or (" " + key + "=") in line:
                v = line.split(key + "=")[1].split("  ")[0].strip()
                return datetime.datetime.strptime(v, "%Y-%m-%d %H:%M:%S.%f")
        return None
    frames = []
    for line in text.splitlines():
        if not line.startswith("RAW "):
            continue
        b = bytes(int(x, 16) for x in line[4:].split())
        if len(b) < 264 or b[:8] != HEADER or b[8] != 0xc7:
            continue
        n, o, recs = b[9] | b[10] << 8, 11, []
        for _ in range(n):
            f, s = b[o], b[o + 1]
            recs.append((f, b[o + 2:o + 2 + s]))
            o += 2 + s
        frames.append(recs)
    a, z = stamp("PC_START"), stamp("PC_END")
    step = (z - a).total_seconds() * 1000 / max(1, len(frames))
    return [(round(k * step), r) for k, r in enumerate(frames)]


def made():
    """Made-up: 9 s at 57 km/h in 3rd, full throttle to 130 (10 km/h a second; 4th, 5th, 6th), then coasting for 20 s."""
    out, t, i = [], 0, 0
    while t < 36000:
        s, pull = t / 1000, 9000 <= t < 16300
        v = 57 + 0.4 * math.sin(s) if t < 9000 else 57 + (s - 9) * 10 if pull else 130 - (s - 16.3) / 2
        g = 3 if t < 13200 else 4 if t < 15500 else 5 if t < 18500 else 6
        n = int(v * {3: 64, 4: 49, 5: 38, 6: 30}[g]) * 4
        press = min(1, (s - 9) / 0.5) if pull else 0
        tq, half = int(230 * press + (1 - press) * (75 + 60 * math.sin(2 * s))), int(v * 2)
        lat, lon = int(1023 + 60 * math.sin(s)), int(1023 + (280 * press if pull else -20 * (t > 9000)))
        out.append((t, [
            (0x02, bytes([int(v * 8) % 4 << 6, half & 255, half >> 8, 0x60])),
            (0x08, bytes([0, tq, n & 255, n >> 8, tq, 8, half // 2, 0])),
            (0x09, bytes([0xc0 | 35, 176 + int(s / 4), 0, 0, 1, int(230 * press + (1 - press) * (75 + 40 * math.sin(2 * s))),
                          int(254 * press + (1 - press) * (45 + 40 * math.sin(2 * s))), 16])),
            (0x0a, bytes([0xd8, 0x3e, 0, 0x8a + i % 3, 0, 0, 0, 0])),
            (0x0b, bytes([1, 0x77 + int(s / 5), 0x77 + int(s / 5), 0xd4, 9, 0x9d, 4, 0])),
            (0x0e, bytes([0, 40, (int(780 + 900 * press) & 15) << 4, int(780 + 900 * press) >> 4, 0, 0, 0x80, 0])),
            (0x13, bytes([lat & 255, lat >> 8 | (lon & 7) << 5, lon >> 3, 0, 0, 255, 15, 0])),
            (0x1d, bytes([0, 0xc5, 0x71, 255, 0, 0, 0, i % 16])),
            (0x1f, bytes([0, 0, g << 4, 0x80, 0, 0, 0, i % 16]))]))
        t, i = t + 80 + i % 3, i + 1
    return out


def main():
    if sys.argv[1] == "made":
        return write(made(), 0, 60, sys.argv[2])
    src, start, end, dst = sys.argv[1], float(sys.argv[2]), float(sys.argv[3]), sys.argv[4]
    data = open(src, "rb").read()
    frames = read_bin(data) if data[:6] == b"HSCB1\n" else read_raw(data.decode("utf-8", "replace"))
    write(frames, start, end, dst)


def write(frames, start, end, dst):
    out = bytearray(b"HSCB1\n")
    t0, n = None, 0
    for t, recs in frames:
        if t < start * 1000 or t > end * 1000:
            continue
        keep = [(f, d) for f, d in recs if f in KEEP]
        if not keep:
            continue
        t0 = t if t0 is None else t0
        out += struct.pack(">IB", t - t0, len(keep))
        for f, d in keep:
            out += bytes([f, len(d)]) + d
        n += 1
    with gzip.GzipFile(dst, "wb", mtime=0) as g:   # mtime 0: the same cut gives the same bytes
        g.write(out)
    print(f"{dst}: {n} frames, {len(out)} B, gzip {len(open(dst, 'rb').read())} B")


if __name__ == "__main__":
    main()
