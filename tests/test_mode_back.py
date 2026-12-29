"""주행 모드 화면 goes back to the first screen, with no empty page on the way, on the real VehicleDash (tests/live). Skipped without API 17's android.jar."""
import os
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile
import unittest

sys.path.insert(0, str(Path(__file__).resolve().parent))
from test_rev_preview import CLOCK, LIVE, ROOT, android_jar

# PitRenderer's two methods as the test answers them: which page went into which canvas, and whether a face is made yet
SWAPS = {
    "public void draw(Canvas c,int width,int height,boolean cluster,Telemetry model,long now,int target,boolean media,MediaState.Snapshot track){": "ModeBackLive.drew(c,page);if(true)return;",
    "boolean faceReady(){": "if(true)return ModeBackLive.face(page);",
}


class ModeBack(unittest.TestCase):
    def test_mode_screens_on_the_real_view(self):
        jar, javac = android_jar(), shutil.which("javac")
        if not jar or not javac:
            self.skipTest("no android-17 or JDK")
        java, asm = str(Path(javac).parent / "java"), "java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED"
        src = (ROOT / "shared/src/com/veloster/vehicle/PitRenderer.java").read_text(encoding="utf-8")
        for head, body in SWAPS.items():
            self.assertEqual(src.count(head), 1)
            src = src.replace(head, head + body)
        with tempfile.TemporaryDirectory(prefix="vn-live-") as t:
            t = Path(t)
            page, clock = t / "src/PitRenderer.java", t / "src/SystemClock.java"
            page.parent.mkdir()
            page.write_text(src, encoding="utf-8")
            clock.write_text(CLOCK, encoding="utf-8")
            run = lambda *a: subprocess.run([str(x) for x in a], check=True, cwd=ROOT)
            run(javac, "-nowarn", "--add-exports", asm, "-d", t / "tool", LIVE / "AndroidZero.java")
            run(java, "--add-exports", asm, "-cp", t / "tool", "AndroidZero", jar, t / "zero.jar", "getWidth=800", "getHeight=480", "createBitmap=new")
            run(javac, "-encoding", "UTF-8", "-nowarn", "-proc:none", "-cp", os.pathsep.join(map(str, [jar, *sorted((ROOT / "third_party/dexlib2").glob("*.jar"))])), "-d", t / "out",
                "-sourcepath", os.pathsep.join(str(ROOT / p) for p in ("shared/src", "apps/dashboard/src", "apps/neondrive/src", "compile-stubs/src", "apps/hub/src")), clock, page, LIVE / "ModeBackLive.java")
            run(java, "-ea", "-Dfile.encoding=UTF-8", "-Dstdout.encoding=UTF-8", "-cp", os.pathsep.join((str(t / "out"), str(t / "zero.jar"))),
                "com.veloster.vehicle.ModeBackLive")


if __name__ == "__main__":
    unittest.main()
