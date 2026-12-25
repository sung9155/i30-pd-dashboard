package com.veloster.car3d;

import java.util.Locale;

/**
 * Measuring switches for the 내 차 screen on the head unit. The 11-30 car cycle (side view, old defaults 0.8 / depth pass /
 * page behind / HUD every frame: 64 ms, 15 a second) fitted frame = about 35 ms fixed + 0.11 ms per 1000 rendered pixels;
 * the depth pass cost 7 ms (vertices twice) and the page behind with the HUD 5-14 ms, so the defaults below. Each is an `adb shell setprop debug.car3d.<name> <value>` read when the screen opens; unset = the normal screen.
 *
 *   scale   0.4..1   render size (default CarView.RENDER_SCALE 0.65; 0.8 before)
 *   behind  1        the dashboard page under the 3D view keeps drawing at its own rate (as before; default 0: it stops)
 *   hud     ms       the HUD over the 3D view redrawn at most this often; -1 with every car frame (as before); default 0:
 *                    when its status line changes, while touched, or every 0.5 s
 *   prepass 1        the depth pass (default 0: off; it made the car slower, not faster)
 *   shade   2/1/0    2: the panorama reflection (atan / asin per pixel, the default before 12-01); 1: no backdrop
 *                    reflection; 0: flat colours (the car's fragment cost floor). Default 3: the cube-map reflection
 *                    (11-30 in the car: shade1 27/s against 17-21/s for 2 at 0.65, so the lookup was the biggest cost)
 *   finish  0        no glFinish at the end of a frame (the time then is the CPU's part only; read the frame count)
 *   cap     ms       at most one 3D frame per this many ms
 *   cycle   1        steps through the CYCLE list by itself, STEP_MS each, and logs one "Car3D probe" line per step
 *   run     1        draw continuously (as when driving) with no other switch; any switch or the cycle does it too, so a
 *                    parked car is measured at the full frame rate
 *   kind    js_kr    shows that product's car (CarKind) whatever the car is: a bench without a Veloster
 *
 * The lines go to the VehicleDash tag like the 5 s status line, so the car Pi's capture keeps them.
 */
public final class CarProbe {
    public static volatile float scale = -1;   // < 0: CarView.RENDER_SCALE
    public static volatile boolean behind = false, prepass = false, finish = true;
    static final int DEFAULT_SHADE = 3;
    public static volatile int shade = DEFAULT_SHADE, hudMs, capMs;
    /** Draw every loop (30 a second at most) although nothing moves: a probe is on. */
    static volatile boolean spin;
    /** Bumped on every change: the renderer logs the step that ended. */
    static volatile int epoch;
    static volatile String name = "set";
    private static boolean cycle;
    private static int step = -1;
    private static long stepAt;
    static final long STEP_MS = 12000;
    /** name, scale, behind, hud ms, prepass, shade, finish, cap ms. The base first and last: drift between them is noise. */
    static final Object[][] CYCLE = {
        {"base", CarView.RENDER_SCALE, false, 0, false, 3, true, 0},
        {"shade2", CarView.RENDER_SCALE, false, 0, false, 2, true, 0},   // the reflection before (base of 3e941b6)
        {"shade1", CarView.RENDER_SCALE, false, 0, false, 1, true, 0},
        {"shade0", CarView.RENDER_SCALE, false, 0, false, 0, true, 0},
        {"scale0.8", .8f, false, 0, false, 3, true, 0},   // room to go sharper again with the cube map?
        {"scale0.75", .75f, false, 0, false, 3, true, 0},
        {"scale0.7", .7f, false, 0, false, 3, true, 0},
        {"scale0.8 shade2", .8f, false, 0, false, 2, true, 0},
        {"hud-1", CarView.RENDER_SCALE, false, -1, false, 3, true, 0},
        {"base", CarView.RENDER_SCALE, false, 0, false, 3, true, 0},
    };

    /** debug.car3d.kind, or the car's own product. */
    private static volatile String as = "";
    static String product() { return as.isEmpty() ? com.veloster.vehicle.CarModel.current().product : as; }
    static void loadKind() { as = prop("kind"); }

    private CarProbe() {}

    /** The props, when the screen opens. */
    static void load() {
        loadKind();
        cycle = "1".equals(prop("cycle"));
        step = -1;
        if (cycle) { spin = true; next(android.os.SystemClock.elapsedRealtime()); return; }
        float s = num(prop("scale"), -1);
        scale = s >= 0.4f && s <= 1f ? s : -1;
        behind = "1".equals(prop("behind"));
        prepass = "1".equals(prop("prepass"));
        finish = !"0".equals(prop("finish"));
        int sh = (int) num(prop("shade"), DEFAULT_SHADE);
        shade = sh >= 0 && sh <= 3 ? sh : DEFAULT_SHADE;
        hudMs = Math.max(-1, (int) num(prop("hud"), 0));
        capMs = Math.max(0, (int) num(prop("cap"), 0));
        name = describe();
        spin = !name.equals("base") || "1".equals(prop("run"));
        epoch++;
        if (!name.equals("base")) android.util.Log.i("VehicleDash", "Car3D probe set: " + name);
    }

    /** From the UI loop: the next cycle step when this one has run its time. */
    static void tick(long now) { if (cycle && now - stepAt >= STEP_MS) next(now); }

    /** Off the screen: everything back to normal (the dashboard draws again). */
    static void reset() { cycle = false; spin = false; scale = -1; behind = prepass = false; finish = true; shade = DEFAULT_SHADE; hudMs = capMs = 0; name = "set"; epoch++; }

    private static void next(long now) {
        step++;
        if (step >= CYCLE.length) { reset(); spin = true; android.util.Log.i("VehicleDash", "Car3D probe: cycle done"); return; }   // one more frame logs the last step (CarRenderer.probe stops the spin)
        Object[] c = CYCLE[step];
        scale = (Float) c[1]; behind = (Boolean) c[2]; hudMs = (Integer) c[3]; prepass = (Boolean) c[4];
        shade = (Integer) c[5]; finish = (Boolean) c[6]; capMs = (Integer) c[7];
        name = (step + 1) + "/" + CYCLE.length + " " + c[0];
        stepAt = now; epoch++;
    }

    private static String describe() {
        StringBuilder b = new StringBuilder();
        if (scale >= 0) b.append("scale").append(scale).append(' ');
        if (behind) b.append("behind1 ");
        if (hudMs != 0) b.append("hud").append(hudMs).append(' ');
        if (prepass) b.append("prepass1 ");
        if (shade != DEFAULT_SHADE) b.append("shade").append(shade).append(' ');
        if (!finish) b.append("finish0 ");
        if (capMs > 0) b.append("cap").append(capMs).append(' ');
        return b.length() == 0 ? "base" : b.toString().trim();
    }

    /** One step's result: average and worst frame (GL thread, start to end), frames, and the rate they came at. */
    static void report(String step, int n, double sumMs, double maxMs, long spanNs, int w, int h) {
        if (n < 3) return;
        android.util.Log.i("VehicleDash", String.format(Locale.US, "Car3D probe %s: avg %.1f max %.1f ms, %d frames in %.1f s = %.1f/s, %dx%d",
            step, sumMs / n, maxMs, n, spanNs / 1e9, n / (spanNs / 1e9), w, h));
    }

    private static String prop(String key) {
        try {
            return (String) Class.forName("android.os.SystemProperties").getMethod("get", String.class, String.class).invoke(null, "debug.car3d." + key, "");
        } catch (Exception e) { return ""; }
    }

    private static float num(String s, float dflt) { try { return Float.parseFloat(s); } catch (RuntimeException e) { return dflt; } }
}
