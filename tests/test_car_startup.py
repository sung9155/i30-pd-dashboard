"""내 차 loading before its window is up, as on an API 17 cold start: the loaders' last step must not go through View.post,
which there keeps a worker's task in that worker's own queue (from upstream 2c3e2f7b). CarView's own loader code runs here
with the Android-facing objects replaced."""
from pathlib import Path
import subprocess
import tempfile
import unittest

from test_quick_entry_runtime import ROOT, java_tools

CAR = ROOT / "apps/dashboard/src/com/veloster/car3d"
HARNESS = """package com.veloster.car3d;
import java.io.*;
import java.util.concurrent.*;
import com.veloster.vehicle.ModelPack;
public class Startup {
    static final BlockingQueue<Runnable> main = new LinkedBlockingQueue<Runnable>();
    static class Looper { static Looper getMainLooper() { return new Looper(); } }
    static class Handler { Handler(Looper l) { assert l != null; } boolean post(Runnable r) { return main.offer(r); } }
    boolean post(Runnable r) { throw new AssertionError("View.post before the window is up"); }
    static class Context { final File root; Context(File f) { root = f; } Context getAssets() { return this; } Context getApplicationContext() { return this; }
        InputStream open(String p) throws IOException { return new FileInputStream(new File(root, p)); } }
    static class Bitmap { int w = 1024; int getWidth() { return w; } int getHeight() { return w / 4; }
        static Bitmap createScaledBitmap(Bitmap b, int w, int h, boolean f) { Bitmap r = new Bitmap(); r.w = w; return r; } }
    static Bitmap bitmap(Context app, String p) { return new Bitmap(); }
    volatile boolean absent;
    static class UiText { static String t(String s) { return s; } }
    static class CarRenderer { static final int CUBE = 4; static java.nio.ByteBuffer[] faces(Bitmap b, int n) { return new java.nio.ByteBuffer[6]; } }
    final Startup renderer = this, hud = this, gl = this;
    final boolean high = false; int scene; volatile boolean running, model, sky; volatile String failure; int renders, redraws;
    void invalidate() { redraws++; } void requestRender() { renders++; } void setScene(int s) { }
    CarKind kind = CarKind.I30;
    void setModel(CarKind k, CarModel m, Bitmap a, Bitmap b) { assert k == kind && m.triangles > 0; model = true; }
    void setBackdrop(Bitmap a, Bitmap b, java.nio.ByteBuffer[] f, int n) { assert f.length == 6; sky = true; }

    // LOADER

    static void go(Context app, boolean shown, CarKind k) throws Exception {
        Startup s = new Startup(); s.running = shown; s.kind = k;
        s.load(app); s.loadBackdrop(app, 0);
        for (int i = 0; i < 2; i++) { Runnable r = main.poll(10, TimeUnit.SECONDS); assert r != null : "a result was lost"; r.run(); }
        assert s.failure == null && s.model && s.sky && s.redraws == 1;
        assert s.renders == (shown ? 2 : 0) : "closed meanwhile: nothing is drawn"; assert !s.absent;
    }
    public static void main(String[] a) throws Exception { Context app = new Context(new File(a[0])); go(app, true, CarKind.I30); go(app, false, CarKind.JS);
        ModelPack.here = false; Startup s = new Startup(); s.running = true; s.kind = CarKind.JS; s.load(app); Runnable r = main.poll(10, TimeUnit.SECONDS); r.run();
        assert s.absent && !s.model && s.failure == null && s.redraws == 1 : "no download: how to get it, no error, no other car"; another(app); }

    // another car than the one shown (the phone, linked to another one): applyKind
    static class CarProbe { static String product; static String product() { return product; } }
    boolean broken; String plateShown; int tests; static Context ctx;
    void useKind() { } Context getContext() { return ctx; }
    static void another(Context app) throws Exception {
        ModelPack.here = true; ctx = app;
        for (int gl = 0; gl < 2; gl++) {
            Startup s = new Startup(); s.running = true; s.kind = CarKind.JS; s.failure = "the model before could not be read"; s.broken = gl == 1;
            CarProbe.product = ""; s.applyKind(); main.poll(10, TimeUnit.SECONDS).run();
            assert s.kind == CarKind.I30 && s.model;
            assert (s.failure == null) == (gl == 0) : gl == 0 ? "the other car is up: no message of the one before" : "a GPU failure stays";
        }
    }
    // KIND
}
"""
STUBS = {
    "Log": "package android.util; public class Log { public static void i(String t, String m) {} public static void e(String t, String m, Throwable e) {} }",
    "ModelPack": "package com.veloster.vehicle; public class ModelPack { public static boolean here = true, ready; public static boolean find() { return here; } public static java.io.InputStream open(String n) throws java.io.IOException { return new java.io.FileInputStream(System.getProperty(\"pack\") + \"/\" + n); } }",
    "ErrorLog": "package com.veloster.diagnostics; public class ErrorLog { public static void record(String t, Throwable e) { throw new AssertionError(e); } }",
}


class CarStartupTests(unittest.TestCase):
    def test_loaders_finish_before_the_window_is_up(self):
        java, javac = java_tools()
        source = (CAR / "CarView.java").read_text(encoding="utf-8")
        field = next(line for line in source.splitlines() if "Handler ui = " in line)
        loaders = source[source.index("    /** Reads the mesh and lamp atlas"):source.index("    private static Bitmap bitmap(")]
        kind = source[source.index("    private void applyKind()"):source.index("    /** 번호판: the")]
        with tempfile.TemporaryDirectory() as tmp:
            files = [ROOT / "shared/src/com/veloster/car3d/CarModel.java", CAR / "CarScene.java", CAR / "CarKind.java", CAR / "CarCamera.java"]
            for name, text in {"Startup": HARNESS.replace("// LOADER", field + "\n" + loaders).replace("// KIND", kind), **STUBS}.items():
                path = Path(tmp, name + ".java")
                path.write_text(text, encoding="utf-8")
                files.append(path)
            subprocess.run([javac, "-encoding", "UTF-8", "-d", tmp, *map(str, files)], check=True)
            subprocess.run([java, "-ea", "-Dpack=" + str(ROOT / "modelpack/veloster"), "-cp", tmp, "com.veloster.car3d.Startup", str(ROOT / "apps/dashboard/assets")], check=True, timeout=60)


class PhoneSettings(unittest.TestCase):
    def test_after_the_outlets(self):
        """The floating window alone: ENGINE_LATER runs at once, so it must come after the outlets it looks at (12-30)."""
        dash = (ROOT / "shared/src/com/veloster/vehicle/VehicleDash.java").read_text(encoding="utf-8")
        self.assertLess(dash.index("CarBtOut.set(on);"), dash.index("if(on)afterFirstFrame(ENGINE_LATER);"))


if __name__ == "__main__":
    unittest.main()
