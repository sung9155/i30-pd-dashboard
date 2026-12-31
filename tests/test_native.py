"""엔진 사운드's synthesizers (shared/native): the committed libraries belong to these sources, and, where a C compiler is there
(CI, a PC with zig in $CC), a made-up drive through every engine is free of clicks, holes, clipping and dead sliders."""
import os
from pathlib import Path
import shlex
import shutil
import struct
import subprocess
import sys
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / "scripts"))
import build_native


class Native(unittest.TestCase):
    def test_libraries_are_built_from_these_sources(self):
        self.assertEqual((build_native.OUT / "SOURCES.sha256").read_text().strip(), build_native.sources(),
                         "shared/native changed: python scripts/build_native.py --ndk FOLDER, then commit apps/dashboard/jniLibs")

    def test_libraries_fit_their_cpu(self):
        for abi, machine, width in (("armeabi-v7a", 40, 1), ("arm64-v8a", 183, 2)):
            data = (build_native.OUT / abi / build_native.LIB).read_bytes()
            self.assertEqual((data[:4], data[4], struct.unpack_from("<H", data, 18)[0]), (b"\x7fELF", width, machine), abi)
            for name in (b"Java_com_veloster_vehicle_SynthRig_create", b"Java_com_veloster_vehicle_SynthRig_render"):
                self.assertIn(name, data)
            if width == 2:  # phones with 16 KB pages open nothing less
                off, n = struct.unpack_from("<Q", data, 32)[0], struct.unpack_from("<H", data, 56)[0]
                loads = [struct.unpack_from("<Q", data, off + 56 * i + 48)[0] for i in range(n) if struct.unpack_from("<I", data, off + 56 * i)[0] == 1]
                self.assertTrue(loads and min(loads) >= 16384, loads)

    def test_every_engine_on_a_drive(self):
        cc = shlex.split(os.environ.get("CC", "")) or [x for x in [shutil.which("gcc") or shutil.which("clang")] if x]
        if not cc:
            self.skipTest("no C compiler")
        with tempfile.TemporaryDirectory() as tmp:
            exe = Path(tmp) / "cli.exe"
            src = [ROOT / "tests/native/cli.c", *(build_native.SRC / n for n in ("synth_a.c", "synth_b.c", "fx.c", "lap.c"))]
            subprocess.run([*cc, "-O2", "-Wall", *map(str, src), "-lm", "-o", str(exe)], check=True)
            r = subprocess.run([str(exe), "rig"], capture_output=True, text=True)
            self.assertEqual(r.returncode, 0, r.stdout[-6000:])
            # what leaves the app sounds as the owner's pages do (12-23): an idle at 630 rpm and a pull, third octaves within 1 dB
            r = subprocess.run([str(exe), "pages", str(ROOT / "tests/native/page_levels.txt"), tmp], capture_output=True, text=True)
            self.assertEqual(r.returncode, 0, r.stdout)
            # and the phone's, its reverb at the whole rate
            r = subprocess.run([str(exe), "pages", str(ROOT / "tests/native/page_levels.txt"), tmp], capture_output=True, text=True, env={**os.environ, "I30_FULL": "1"})
            self.assertEqual(r.returncode, 0, r.stdout)
            # 시연 주행: the pages' own cars and demo drives
            r = subprocess.run([str(exe), "laps", str(ROOT / "tests/native/lap_flow.txt"), tmp], capture_output=True, text=True)
            self.assertEqual(r.returncode, 0, r.stdout)

            # 지연 보정: the rpm levels off, a gear change, nothing comes: no trend left over
            r = subprocess.run([str(exe), "ahead"], capture_output=True, text=True)
            self.assertEqual(r.returncode, 0, r.stdout)

            # 페달 반응: off is the sound without it, louder and brighter with the pedal, under the ceiling, no click when it is switched
            r = subprocess.run([str(exe), "pedal"], capture_output=True, text=True)
            self.assertEqual(r.returncode, 0, r.stdout)

            # 변속음 (12-26): the owner's pick on the listening page; none on a downshift, a gentle shift, a gear number misread
            r = subprocess.run([str(exe), "shift", str(ROOT / "tests/native/shift_levels.txt"), tmp], capture_output=True, text=True)
            self.assertEqual(r.returncode, 0, r.stdout)

    def test_no_read_outside_a_table(self):
        """12-23: the racing V10 with 회전수 맞춤 switched off read past the valve table (the rpm falls thousands within one block)."""
        cc = shlex.split(os.environ.get("CC", "")) or [x for x in [shutil.which("gcc") or shutil.which("clang")] if x]
        if not cc:
            self.skipTest("no C compiler")
        with tempfile.TemporaryDirectory() as tmp:
            exe, san = Path(tmp) / "fall.exe", ["-O1", "-g", "-fsanitize=address,undefined", "-fno-sanitize-recover=all"]
            probe = Path(tmp) / "probe.c"
            probe.write_text("int main(void){return 0;}\n")
            if subprocess.run([*cc, *san, str(probe), "-o", str(exe)], capture_output=True).returncode or subprocess.run([str(exe)], capture_output=True).returncode:
                self.skipTest("no sanitizers with this compiler")
            src = [ROOT / "tests/native/cli.c", *(build_native.SRC / n for n in ("synth_a.c", "synth_b.c", "fx.c", "lap.c"))]
            subprocess.run([*cc, *san, *map(str, src), "-lm", "-o", str(exe)], check=True)
            r = subprocess.run([str(exe), "fall"], capture_output=True, text=True)
            self.assertEqual(r.returncode, 0, r.stderr[:3000])
            r = subprocess.run([str(exe), "shift", str(ROOT / "tests/native/shift_levels.txt"), tmp], capture_output=True, text=True)
            self.assertEqual(r.returncode, 0, r.stdout + r.stderr[:3000])


if __name__ == "__main__":
    unittest.main()
