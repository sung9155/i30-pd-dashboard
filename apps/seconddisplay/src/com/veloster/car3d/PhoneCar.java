package com.veloster.car3d;

import android.content.Context;
import android.os.SystemClock;
import android.view.View;
import com.veloster.neondrive.DriveSignals;
import com.veloster.neondrive.PdSignals;
import com.veloster.vehicle.Telemetry;

/** 내 차 on the phone: the dashboard page's own view (CarView: the 3D car, its buttons) under the phone's status line, fed
 *  by the phone's Telemetry. The car's colour and 넓은 번호판 are the car's (cfg: car_paint, car3d_plate), so there is no
 *  번호판 button; the body leans by the car's G values. In this package for the view's package-private parts. */
public final class PhoneCar {
    private final CarView view;
    private boolean running;

    /** OpenGL ES 2.0 (every phone since Android 2.2 in practice; an emulator without a GPU has none: the view would not start). */
    public static boolean supported(Context c) {
        try { return ((android.app.ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE)).getDeviceConfigurationInfo().reqGlEsVersion >= 0x20000; }
        catch (RuntimeException e) { return false; }
    }

    /** MSAA samples the 3D view runs with (0 none; -1 not started yet): the setting asked for, or less on a phone without it. */
    public static int samplesInUse() { return CarRenderer.ConfigChooser.chosen; }
    /** The setting changed: unknown until the next view picks its config. */
    public static void forgetSamples() { CarRenderer.ConfigChooser.chosen = -1; }

    /** samples: 안티 엘리어싱 (0 끔, 2, 4; owner 2026-12-10), fixed for the view's life (the EGL config); high: 3D 품질 높음
     *  (CarView: full render size, sharper reflection, 60 frames a second while it moves); slow: run once when 높음 draws
     *  too slowly on this phone (null: no check, the user chose the setting). */
    public PhoneCar(Context c, final Telemetry t, int samples, boolean high, Runnable slow) {
        final PdSignals pd = new PdSignals(t);
        // The view counts in elapsedRealtime, the phone's Telemetry in uptimeMillis (they part when the phone sleeps).
        DriveSignals signals = new DriveSignals() {
            @Override public boolean dctSeen() { return pd.dctSeen(); }
            @Override public int transmission() { return pd.transmission(); }
            @Override public Snapshot snapshot(long now, Snapshot s) { return pd.snapshot(SystemClock.uptimeMillis(), s); }
        };
        view = new CarView(c, signals, true, new CarView.Host() {
            public float[] g() {
                long now = SystemClock.uptimeMillis();
                Telemetry.Sample x = t.sample(11, now), y = t.sample(12, now);   // 횡가속, 종가속: as VehicleDash.gSensor
                return new float[]{y.valid && y.age(now) < 2000 ? y.value : Float.NaN, x.valid && x.age(now) < 2000 ? x.value : Float.NaN};
            }
            public boolean plateButton() { return false; }
            public void plate(Runnable after) { }
            public boolean night() { return night; }
        }, samples, high);
        view.setKeepScreenOn(false);   // the phone's 화면 켜 두기 decides (MainActivity.keepOn); the car's own page keeps it on, and here it did all night
        if (high) view.onSlow(slow);
    }
    /** The app's day / night (MainActivity.night: 설정's 낮/밤, the car's lamps, the clock), set by the board each second. */
    public volatile boolean night;
    public View view() { return view; }
    /** The 재생 바's height, px (0 when none): the test buttons move up over it. */
    public void lift(float px) { view.lift(px); }
    public void start() { if (running) return; running = true; view.resume(); }
    public void stop() { if (!running) return; running = false; view.pause(); view.clearTests(); }
}
