# SPDX-License-Identifier: GPL-3.0-only
"""네온 드라이브's own settings panel in the language chosen now: the dashboard's settings open over the page and the page is
kept (VehicleDash.syncOverlay), so a language changed there must reach the renderer already made."""
from pathlib import Path
import os
import subprocess
import tempfile
import unittest

from test_quick_entry_runtime import ROOT, java_tools

HARNESS = """
import android.graphics.*;
import com.veloster.i18n.UiText;
import com.veloster.neondrive.*;
public class NeonLanguage {
    static String panel(NeonRenderer r) {
        final StringBuilder b = new StringBuilder();
        Canvas c = new Canvas(Bitmap.createBitmap(800, 480, Bitmap.Config.ARGB_8888)) {
            @Override public void drawText(String s, float x, float y, Paint p) { b.append(s).append('|'); } };
        r.setUi(1, true, 0, false, 0); r.draw(c, 800, 480, new DriveModel.State());
        return b.toString();
    }
    static void check(boolean ok, String s) { if (!ok) throw new AssertionError(s); }
    public static void main(String[] a) {
        UiText.configure("ko", "ko"); NeonRenderer r = new NeonRenderer();
        String ko = panel(r); check(ko.contains("\\ub370\\ubaa8 \\ubaa8\\ub4dc|"), "Korean: " + ko);
        UiText.configure("en", "ko"); String en = panel(r);
        check(en.contains("Demo mode|"), "English chosen, the page kept: still Korean");
        for (char ch : en.toCharArray()) check(ch < 0xac00 || ch > 0xd7a3, "Korean left in the English panel: " + en);
        UiText.configure("ko", "ko"); check(panel(r).equals(ko), "and back");
    }
}
"""


class NeonLanguage(unittest.TestCase):
    def test_the_kept_page_follows_a_language_change(self):
        java, javac = java_tools()
        preview = ROOT / "i30pd_port/app/preview"
        with tempfile.TemporaryDirectory() as tmp:
            path = Path(tmp, "NeonLanguage.java")
            path.write_text(HARNESS, encoding="utf-8")
            stubs = sorted((ROOT / "tests/neondrive-preview/android/graphics").glob("*.java")) + sorted((preview / "stubs_neon").glob("*.java"))
            subprocess.run([javac, "-encoding", "UTF-8", "-nowarn", "-proc:none", "-d", tmp, "-sourcepath",
                            os.pathsep.join(map(str, [ROOT / "apps/neondrive/src", ROOT / "shared/src"])), *map(str, stubs), str(path)], check=True)
            subprocess.run([java, "-Djava.awt.headless=true", "-cp", tmp, "NeonLanguage"], check=True, timeout=60)


if __name__ == "__main__":
    unittest.main()
