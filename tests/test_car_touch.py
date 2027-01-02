# SPDX-License-Identifier: GPL-3.0-only
"""내 차 3D: one finger lifted after a pinch must not turn the car by the distance between the two fingers. CarView's own
touch code runs here with the Android-facing objects replaced."""
from pathlib import Path
import subprocess
import tempfile
import unittest

from test_quick_entry_runtime import ROOT, java_tools

HARNESS = """
public class Touch {
    static class SystemClock { static long now = 1000; static long elapsedRealtime() { return now += 16; } }
    static class MotionEvent {
        static final int ACTION_DOWN = 0, ACTION_UP = 1, ACTION_MOVE = 2, ACTION_CANCEL = 3, ACTION_POINTER_DOWN = 5, ACTION_POINTER_UP = 6;
        final int action, index; final float[] xy;
        MotionEvent(int a, int i, float... p) { action = a; index = i; xy = p; }
        int getActionMasked() { return action; } int getActionIndex() { return index; } int getPointerCount() { return xy.length / 2; }
        float getX() { return xy[0]; } float getY() { return xy[1]; } float getX(int i) { return xy[2 * i]; } float getY(int i) { return xy[2 * i + 1]; }
    }
    static final float STRIP_H = 52;
    boolean menuDrawn, touchDown, dragging, pinching; long downAt; int taps;
    float lastX, lastY, downX, downY, pinchStart, distStart, yaw = 30, pitch = 20, dist = 8, yawVel, pitchVel;
    void removeCallbacks(Object o) { } void post(Object o) { } void automatic(boolean on) { }
    boolean onControl(float x, float y) { return false; } void tap(float x, float y, long now) { taps++; }
    static float clampPitch(float p) { return Math.max(2f, Math.min(82f, p)); }

    // TOUCH

    void ev(int a, int i, float... p) { touch(new MotionEvent(a, i, p), 1, 1); }
    static void near(float got, float want, String what) { if (Math.abs(got - want) > 0.01f) throw new AssertionError(what + ": " + got + ", not " + want); }
    public static void main(String[] args) {
        for (int lift = 0; lift < 2; lift++) {
            Touch t = new Touch();
            t.ev(0, 0, 200, 200); t.ev(5, 1, 200, 200, 400, 200);
            t.ev(2, 0, 150, 200, 450, 200);   // spread: closer
            near(t.dist, 8 * 200 / 300f, "the pinch");
            t.ev(6, lift, 150, 200, 450, 200);
            float x = lift == 0 ? 450 : 150;
            t.ev(2, 0, x, 200); near(t.yaw, 30, "finger " + lift + " lifted, the other still"); near(t.pitch, 20, "pitch");
            t.ev(2, 0, x + 20, 200); near(t.yaw, 30 - 20 * 0.45f, "then a drag of 20 px");
            t.ev(1, 0, x + 20, 200); if (t.taps != 0) throw new AssertionError("no tap after a pinch");
        }
        Touch t = new Touch();
        t.ev(0, 0, 200, 200); t.ev(2, 0, 240, 200); near(t.yaw, 30 - 40 * 0.45f, "one finger, as before");
    }
}
"""


class CarTouch(unittest.TestCase):
    def test_a_finger_lifted_after_a_pinch(self):
        java, javac = java_tools()
        source = (ROOT / "apps/dashboard/src/com/veloster/car3d/CarView.java").read_text(encoding="utf-8")
        touch = source[source.index("    private boolean touch(MotionEvent e"):source.index("    private boolean onControl(")]
        with tempfile.TemporaryDirectory() as tmp:
            path = Path(tmp, "Touch.java")
            path.write_text(HARNESS.replace("// TOUCH", touch), encoding="utf-8")
            subprocess.run([javac, "-encoding", "UTF-8", "-d", tmp, str(path)], check=True)
            subprocess.run([java, "-cp", tmp, "Touch"], check=True, timeout=60)


if __name__ == "__main__":
    unittest.main()
