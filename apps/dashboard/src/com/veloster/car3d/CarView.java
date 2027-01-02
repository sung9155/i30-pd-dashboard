package com.veloster.car3d;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.opengl.GLSurfaceView;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import com.veloster.i18n.UiText;
import com.veloster.vehicle.CarPaint;
import com.veloster.vehicle.Look;
import com.veloster.vehicle.ModelPack;
import com.veloster.neondrive.DriveSignals;
import java.io.InputStream;
import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

/**
 * 내 차: the 3D car over the whole screen, lamps / steering / wheels following the car (CarState), with a
 * HUD on top - back, view presets, the dashboard's car colour (CarPaint), live readout and test buttons that light lamps
 * by hand. The mesh is an i30 N, or the car's own where there is one (CarKind; its credit is on screen).
 * Drag to turn the car around, two fingers to zoom, tap to show / hide the test buttons.
 */
final class CarView extends FrameLayout implements Runnable {
    static final String PREFS = "car3d";
    static final long FRAME_MS = 33, IDLE_MS = 200;
    private static final float DEFAULT_YAW = 35, DEFAULT_PITCH = 5, DEFAULT_DIST = 6.0f;   // a low camera, like a car photo: the backdrop shows
    private static final float[][] VIEWS = {{35, 5, 6.0f}, {215, 6, 6.0f}, {90, 3, 6.4f}, {180, 82, 10.4f}};
    private static final String[] VIEW_NAMES = {"앞", "뒤", "옆", "위"};
    private static final int[] CHIP_TESTS = {CarState.TEST_LEFT, CarState.TEST_HAZARD, CarState.TEST_TAIL, CarState.TEST_HEAD,
        CarState.TEST_STOP, CarState.TEST_REVERSE, CarState.TEST_STEER, CarState.TEST_RIGHT};
    private static final String[] CHIP_NAMES = {"좌", "비상", "미등", "전조등", "브레이크", "후진", "핸들", "우"};
    /** Second row: open / shut each hinged part by hand (no car signal for them yet). */
    private static final int[] OPEN_TESTS = {CarState.TEST_DOOR_FL, CarState.TEST_DOOR_FR, CarState.TEST_DOORS_REAR, CarState.TEST_BONNET,
        CarState.TEST_HATCH, CarState.TEST_MIRRORS};
    private static final int[] OPEN_PART = {CarModel.DOOR_FL, CarModel.DOOR_FR, CarModel.DOOR_RR, CarModel.BONNET, CarModel.HATCH, CarModel.MIRROR_L};
    private static final String[] OPEN_NAMES = {"운전석 문", "조수석 문", "뒷문", "후드", "트렁크", "미러 접기"};

    /** What the page's owner gives: the dashboard (CarPage: its G sensor, the 넓은 번호판 dialog) or the phone app
     *  (PhoneCar: the car's G values; the plate is the car's, no 번호판 button). */
    interface Host {
        /** {longitudinal, lateral} g, NaN unknown. */
        float[] g();
        boolean plateButton();
        /** The 넓은 번호판 dialog; after runs on the UI thread once saved. */
        void plate(Runnable after);
        /** The car's day / night for the backdrop 자동 (CarScene.AUTO); asked about once a second on the UI thread. */
        boolean night();
    }
    private final Host host;
    private final DriveSignals signals;
    private final DriveSignals.Snapshot snap = new DriveSignals.Snapshot();
    private final CarState state = new CarState();
    private final CarRenderer renderer = new CarRenderer();
    /** The car shown; on the phone it can change once the car's settings arrive (cfg car_product). */
    private volatile CarKind kind;
    { CarProbe.loadKind(); kind = CarKind.of(CarProbe.product()); }
    private final GLSurfaceView gl;
    private final Hud hud;
    private final SharedPreferences prefs;
    /** For the loader and GL threads (from upstream 2c3e2f7b): until this view is attached, API 17's View.post puts the task in the
     *  calling thread's own queue, which nothing runs. The app starting on 내 차 can finish loading before that: the loading
     *  line stayed. A result after pause() only stays in the renderer (this view comes back after home): resume() draws it. */
    private final Handler ui = new Handler(Looper.getMainLooper());
    private Runnable onExit;
    private volatile boolean running;   // read on the GL thread too
    private boolean feedAvailable;
    private volatile String failure;
    /** The GPU failed (Safe): nothing is drawn in this view any more. */
    private volatile boolean broken;
    /** The car's model is a download that is not here (ModelPack): the HUD says how to get it and covers the 3D view. */
    private volatile boolean absent;
    /** The car shows once its first whole frame is on screen (from upstream 7839d225): until then the HUD covers the GL
     *  view with the loading line; a new backdrop keeps the old one on screen until it is drawn. */
    private final CarFrameGate frameGate = new CarFrameGate();
    /** 자동: the camera tours the car while it drives (CarCamera, from upstream af19dfe3); a drag, a pinch or a view
     *  button turns it off. Stored. */
    private final CarCamera tour = new CarCamera();
    private boolean auto, tracking;
    private int shownShot = -1;
    private int tests, paint = -1;
    private float gLong = Float.NaN, gLat = Float.NaN;
    private long lastFrame = Long.MIN_VALUE;
    /** Test buttons: hidden until a tap on the screen. The backdrop list is open. */
    private boolean chipsShown, sceneOpen;
    /** Inside the dashboard, its header strip (VehicleDash keeps the bitmap, PitRenderer.headerStrip) over the top: CarMenu. */
    private final CarMenu menu = new CarMenu();
    static final float STRIP_H = 52;   // of 480, as on every other screen
    private boolean menuDrawn;
    private Bitmap strip;
    private int stripVersion = -1;
    private int scene, choice;   // the backdrop shown; the stored choice (a backdrop or CarScene.AUTO)
    private long autoAt;
    // camera and its fling
    private float yaw, pitch, dist, yawVel, pitchVel;
    private float lastX, lastY, pinchStart, distStart, downX, downY;
    private long downAt;
    private boolean dragging, pinching, touchDown;
    private final float[] lastGlow = new float[CarState.GROUPS], lastOpen = new float[CarState.OPENINGS];
    private float lastWheel = Float.NaN, lastRoll = Float.NaN;

    CarView(Context context, DriveSignals signals, boolean feedAvailable, Host host) { this(context, signals, feedAvailable, host, -1, false); }
    /** samples: the phone's 안티 엘리어싱 (0, 2, 4: CarRenderer.ConfigChooser); -1: the car's own choice. high: the phone's
     *  3D 품질 높음 (2026-12-11): full render size, a sharper reflection (CarRenderer.high) and 60 frames a second while
     *  the car moves on screen. The head unit never sets it. */
    private final boolean high;
    private final long frameMs;
    CarView(Context context, DriveSignals signals, boolean feedAvailable, Host host, int samples, boolean high) {
        super(context);
        this.high = high; frameMs = high ? 16 : FRAME_MS;
        renderer.high = high;
        if (samples >= 0) renderer.hand = CarCamera.HAND_PHONE;   // the phone
        this.signals = signals; this.feedAvailable = feedAvailable; this.host = host;
        prefs = context.getSharedPreferences(PREFS, 0);
        // another type under a key (a hand-edited USB import: SettingsBackup keeps the file's type for a key never saved here) threw on every open
        try { yaw = prefs.getFloat("yaw", DEFAULT_YAW); pitch = prefs.getFloat("pitch", DEFAULT_PITCH); dist = prefs.getFloat("dist", DEFAULT_DIST); }
        catch (ClassCastException e) { yaw = DEFAULT_YAW; pitch = DEFAULT_PITCH; dist = DEFAULT_DIST; }
        try { auto = prefs.getBoolean("automatic_camera", false); } catch (ClassCastException e) { auto = false; }
        applyPaint();
        int sc; try { sc = prefs.getInt("scene", CarScene.STUDIO); } catch (ClassCastException e) { sc = CarScene.STUDIO; }
        choice = CarScene.choice(sc);
        scene = CarScene.shown(choice, choice == CarScene.AUTO && host.night());
        renderer.setScene(scene);
        loadBackdrop(context.getApplicationContext(), scene);
        renderer.setCamera(yaw, pitch, dist);
        useKind();
        applyPlate();
        gl = new GLSurfaceView(context);
        gl.setEGLContextClientVersion(2);
        gl.setEGLConfigChooser(new CarRenderer.ConfigChooser(samples));
        gl.setPreserveEGLContextOnPause(true);
        gl.setRenderer(new Safe());
        gl.setRenderMode(GLSurfaceView.RENDERMODE_WHEN_DIRTY);
        addView(gl, new LayoutParams(-1, -1));
        hud = new Hud(context);
        addView(hud, new LayoutParams(-1, -1));
        setKeepScreenOn(true);
        load(context.getApplicationContext());
    }

    /** 높음 too slow on this phone (CarRenderer.slow): r on the UI thread, once. */
    void onSlow(final Runnable r) {
        renderer.slow = r == null ? null : new Runnable() { public void run() { ui.post(new Runnable() { public void run() { if (running) r.run(); } }); } };
    }

    void setExit(Runnable exit) { onExit = exit; menu.dock(exit != null); }

    boolean menuShown(long now) { return menu.shown(now); }
    void showMenu(long now) { menu.show(now); syncMenu(now); }
    /** A finger on the strip (the dashboard has it) or a button: the 4 s start again. */
    void keepMenu() { menu.keep(SystemClock.elapsedRealtime()); }
    /** The strip's bitmap from the dashboard; the HUD redraws only when it was repainted (version) and shows. */
    void setStrip(Bitmap b, int version) {
        if (b == strip && version == stripVersion) return;
        strip = b; stripVersion = version;
        if (menuShown(SystemClock.elapsedRealtime())) hud.invalidate();
    }
    /** The HUD redraws when the strip comes or goes (the loop checks each pass). */
    private void syncMenu(long now) {
        boolean m = menuShown(now), ch = menu.chips(now);
        if (m != menuDrawn || ch != chipsShown) { menuDrawn = m; chipsShown = ch; hud.invalidate(); }
    }
    /** The top controls move down under the strip while it shows. */
    private float topShift() { return menuDrawn ? STRIP_H : 0; }

    /** The 3D view draws at 65 % of the screen in each direction (42 % of the pixels) and the display scales it up; the
     *  HUD on top stays sharp. In the car (11-30 cycle) a frame was about 35 ms fixed + 0.11 ms per 1000 pixels: 0.8 (64 %)
     *  gave 15 a second, 0.65 with the depth pass off and the page behind stopped is to give 25-28 (CarProbe). */
    static final float RENDER_SCALE = 0.65f;
    @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        appliedScale = -2; applyScale();
    }
    /** The render size: RENDER_SCALE, or CarProbe.scale (`setprop debug.car3d.scale 0.7`, or a cycle step). */
    private float appliedScale = -2;
    private void applyScale() {
        float k = CarProbe.scale >= 0 ? CarProbe.scale : high ? 1f : RENDER_SCALE;
        if (k == appliedScale || getWidth() <= 0 || getHeight() <= 0) return;
        appliedScale = k;
        gl.getHolder().setFixedSize(Math.round(getWidth() * k), Math.round(getHeight() * k));
    }

    /** The 넓은 번호판 shown on both plates (PlatePixels.wide, set here or in 설정 → 차량 색), and when it changes the plate
     *  picture is drawn again. True when it changed. */
    private String plateShown;
    private boolean applyPlate() {
        String t = com.veloster.vehicle.PlatePixels.wide;
        if (t.equals(plateShown)) return false;
        plateShown = t; renderer.setPlate(CarPlate.draw(CarPlate.clean(t).isEmpty() ? kind.plate : t));
        return true;
    }

    private void useKind() { state.tyreRadius = kind.tyreRadius; tour.rails = kind.rails; }
    /** Another car than the one shown: its mesh is read and takes over when it is ready. */
    private void applyKind() {
        CarKind k = CarKind.of(CarProbe.product());
        if (k == kind && !(absent && ModelPack.ready)) return;   // or its download arrived (the phone sent it)
        absent = false; kind = k; useKind(); plateShown = null; tests = 0;
        if (!broken) failure = null;   // the model before could not be read: not this one's message
        load(getContext().getApplicationContext());
        hud.invalidate();
    }

    /** 번호판: the 넓은 번호판 dialog (the dashboard's, Host.plate; blank = "i30 PD"). */
    private void plateDialog() {
        host.plate(new Runnable() { public void run() { if (applyPlate()) gl.requestRender(); } });
    }

    /** The dashboard's car colour; Performance Blue (0) keeps the model's own blue. True when it changed. */
    private boolean applyPaint() {
        if (paint == CarPaint.index()) return false;
        paint = CarPaint.index();
        renderer.setPaint(paint == 0 ? 0 : CarPaint.color(paint), false);
        return true;
    }

    /** Reads the mesh and lamp atlas off the UI thread. */
    private void load(final Context app) {
        final CarKind k = kind;
        Thread t = new Thread(new Runnable() { public void run() {
            try {
                if (k.pack && !ModelPack.find()) { if (k == kind) absent = true; ui.post(new Runnable() { public void run() { hud.invalidate(); } }); return; }
                InputStream in = k.pack ? ModelPack.open(k.model) : app.getAssets().open(k.model);
                CarModel m;
                try { m = CarModel.read(in); } finally { in.close(); }
                Bitmap base = bitmap(k.pack ? null : app, k.lampBase), glow = bitmap(k.pack ? null : app, k.lampGlow);
                if (k != kind) return;   // another car meanwhile: its own load follows
                renderer.setModel(k, m, base, glow);
                android.util.Log.i("Car3D", "mesh " + m.chunks.length + " chunks, " + m.triangles + " triangles");
            } catch (Throwable e) {   // an OutOfMemoryError too: the message, not a dead app
                if (k == kind) failure = UiText.t("3D 모델 불러오기 실패");
                com.veloster.diagnostics.ErrorLog.record("car3d_load", e);
                android.util.Log.e("Car3D", "model load failed", e);
            }
            ui.post(new Runnable() { public void run() { if (running) gl.requestRender(); hud.invalidate(); } });
        }}, "car3d-load");
        t.setDaemon(true);
        t.start();
    }

    /** Decodes a backdrop panorama off the UI thread, plus a 512 x 128 blurred copy (halved step by step) for reflections (1024 x 256 at 높음)
     *  and its cube map faces (the GL thread only uploads them). */
    private void loadBackdrop(final Context app, final int which) {
        Thread t = new Thread(new Runnable() { public void run() {
            try {
                Bitmap sharp = bitmap(app, CarScene.FILES[which]), small = sharp;
                while (small.getWidth() > (high ? 1024 : 512)) small = Bitmap.createScaledBitmap(small, small.getWidth() / 2, small.getHeight() / 2, true);
                int n = high ? 2 * CarRenderer.CUBE : CarRenderer.CUBE;
                java.nio.ByteBuffer[] faces = CarRenderer.faces(small, n);
                if (which == scene) { renderer.setScene(which); renderer.setBackdrop(sharp, small, faces, n); }
            } catch (Throwable e) {   // out of memory decoding the panorama: the backdrop stays as it was
                com.veloster.diagnostics.ErrorLog.record("car3d_backdrop", e);
                android.util.Log.e("Car3D", "backdrop load failed", e);
            }
            ui.post(new Runnable() { public void run() { if (running) gl.requestRender(); } });
        }}, "car3d-backdrop");
        t.setDaemon(true);
        t.start();
    }

    /** app null: out of the model's download. */
    private static Bitmap bitmap(Context app, String name) throws java.io.IOException {
        InputStream in = app == null ? ModelPack.open(name) : app.getAssets().open(name);
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inScaled = false;
            return BitmapFactory.decodeStream(in, null, o);
        } finally { in.close(); }
    }

    void resume() {
        if (running) return;
        running = true; lastFrame = Long.MIN_VALUE;
        CarProbe.load(); applyScale();
        gl.onResume(); gl.requestRender();   // a brief pause (from upstream a51301e1): the kept surface draws again at once
        removeCallbacks(this); post(this);
    }

    void pause() {
        if (!running) return;
        running = false; removeCallbacks(this);
        CarProbe.reset(); appliedScale = -2;
        gl.queueEvent(new Runnable() { public void run() {   // runs on the GL thread even when the surface has gone already
            javax.microedition.khronos.egl.EGL10 egl = (javax.microedition.khronos.egl.EGL10) javax.microedition.khronos.egl.EGLContext.getEGL();
            javax.microedition.khronos.egl.EGLContext ctx = egl.eglGetCurrentContext();
            if (ctx != null && !javax.microedition.khronos.egl.EGL10.EGL_NO_CONTEXT.equals(ctx)) renderer.releaseMesh();
        }});
        gl.onPause();
        frameGate.paused();
        prefs.edit().putFloat("yaw", yaw).putFloat("pitch", pitch).putFloat("dist", dist).apply();
    }

    @Override protected void onDetachedFromWindow() { pause(); super.onDetachedFromWindow(); }

    @Override public void run() {
        if (!running) return;
        long now = SystemClock.elapsedRealtime();
        float dt = lastFrame == Long.MIN_VALUE ? 0 : Math.min(0.25f, (now - lastFrame) / 1000f);
        lastFrame = now;
        applyKind();
        if (absent) { syncMenu(now); if (now - lastHud >= 500) { hud.invalidate(); lastHud = now; } postDelayed(this, IDLE_MS); return; }   // no car to draw: the strip's 4 s only
        signals.snapshot(now, snap);
        if (choice == CarScene.AUTO && now - autoAt >= 1000) {   // 자동: the day or the night backdrop, as the car's day / night turns
            autoAt = now;
            int s = CarScene.shown(choice, host.night());
            if (s != scene) { scene = s; loadBackdrop(getContext().getApplicationContext(), s); }
        }
        float[] g = host.g();   // the dashboard's own G sensor feed (OEM listener); the phone: the car's values
        gLong = g[0]; gLat = g[1];
        state.update(feedAvailable ? snap : null, g[0], g[1], tests, now);
        // 자동: from 4 km/h with the car's own speed; parked (parking brake), in reverse, stopped or without a speed it goes
        // back to the hand camera. Not while the test buttons are up, and not before the car shows.
        boolean wasTracking = tracking;
        tracking = tour.update(auto && frameGate.ready() && !chipsShown && feedAvailable && snap.live && !snap.parkBrake
            && snap.gear != DriveSignals.GEAR_R, snap.speedKmh, g[1], now);
        if (tour.shot != shownShot) { shownShot = tour.shot; hud.invalidate(); }
        boolean moving = tracking || wasTracking;
        if (!tracking && !touchDown && (Math.abs(yawVel) > 0.5f || Math.abs(pitchVel) > 0.5f)) {   // fling
            yaw += yawVel * dt; pitch = clampPitch(pitch + pitchVel * dt);
            float decay = (float) Math.exp(-dt * 3.5);
            yawVel *= decay; pitchVel *= decay; moving = true;
        }
        if (tracking) renderer.track(tour); else renderer.setCamera(yaw, pitch, dist);
        renderer.setState(state, Look.accent());
        CarProbe.tick(now); applyScale();
        boolean changed = applyPaint() | applyPlate() | moving || dragging || pinching || state.animating() || stateChanged() || CarProbe.spin;
        if (changed) {
            if (CarProbe.capMs <= 0 || now - lastRender >= CarProbe.capMs) { gl.requestRender(); lastRender = now; }
            else pendingRender = true;
        } else if (pendingRender) { gl.requestRender(); lastRender = now; pendingRender = false; }
        // The HUD is a view in the dashboard's window: every redraw is a window frame (the GPU plays the window back and the
        // compositor blends it over the 3D surface). Redrawn when its status line changes, while touched, or every 0.5 s
        // (anything else that changes it invalidates it itself); it was every loop, 30 a second.
        int hm = CarProbe.hudMs;
        long st = hm == 0 ? statusKey() : 0;
        if (!frameGate.ready() || touchDown) menu.keep(now);   // the visit's 4 s count from when the car shows; a finger down holds it
        syncMenu(now);
        if (hm < 0 || touchDown || (hm == 0 ? st != lastStatus || now - lastHud >= 500 : now - lastHud >= hm)) { hud.invalidate(); lastHud = now; lastStatus = st; }
        postDelayed(this, changed || touchDown ? frameMs : IDLE_MS);
    }

    private long lastRender, lastHud;
    private long lastStatus = -1;
    private boolean pendingRender;

    /** The numbers hud.status() prints, rounded as it prints them, in one value: the loop compares this each tick instead of
     *  formatting the line twice (the HUD formats it when it draws). The signs are in it for "-0.00" / "+0.00". */
    private long statusKey() {
        boolean noG = Float.isNaN(gLong) || Float.isNaN(gLat);
        long k = (state.live ? 1 : 0) | (noG ? 2 : 0) | (Float.isNaN(state.steerDeg) ? 4 : 0) | (Float.isNaN(state.speedKmh) ? 8 : 0) | (gLong < 0 ? 16 : 0) | (gLat < 0 ? 32 : 0);
        k = k << 11 | (noG ? 0 : Math.round(gLong * 100) & 2047); k = k << 11 | (noG ? 0 : Math.round(gLat * 100) & 2047);
        if (!state.live) return k;   // steering, wheels and speed are on the line only with the car's signals
        k = k << 12 | (Math.round(state.steerDeg) & 4095); k = k << 12 | (Math.round(state.wheelDeg * 10) & 4095);
        return k << 12 | (Math.round(state.speedKmh) & 4095);
    }

    private final float[] lastLane = new float[3];
    private boolean stateChanged() {
        boolean c = state.wheelDeg != lastWheel || state.rollDeg != lastRoll;
        lastWheel = state.wheelDeg; lastRoll = state.rollDeg;
        for (int g = 0; g < CarState.GROUPS; g++) if (state.glow[g] != lastGlow[g]) { c = true; lastGlow[g] = state.glow[g]; }
        for (int h = 0; h < CarState.OPENINGS; h++) if (state.open[h] != lastOpen[h]) { c = true; lastOpen[h] = state.open[h]; }
        for (int i = 0; i < 3; i++) if (state.lane[i] != lastLane[i]) { c = true; lastLane[i] = state.lane[i]; }
        return c;
    }

    private static float clampPitch(float p) { return Math.max(2f, Math.min(82f, p)); }

    /** The renderer behind a guard: a GPU or shader failure shows a message instead of taking the dashboard down. */
    private final class Safe implements GLSurfaceView.Renderer {
        @Override public void onSurfaceCreated(GL10 g, EGLConfig c) {
            frameGate.surfaceCreated(); hud.postInvalidate();
            if (!broken) try { renderer.onSurfaceCreated(g, c); } catch (Throwable e) { fail(e); }
        }
        @Override public void onSurfaceChanged(GL10 g, int w, int h) { if (!broken) try { renderer.onSurfaceChanged(g, w, h); } catch (Throwable e) { fail(e); } }
        @Override public void onDrawFrame(GL10 g) {
            if (!running) return;   // a frame still queued must not upload the mesh again after releaseMesh
            if (broken) { android.opengl.GLES20.glClearColor(0.035f, 0.04f, 0.055f, 1); android.opengl.GLES20.glClear(android.opengl.GLES20.GL_COLOR_BUFFER_BIT); return; }
            try {
                final int ticket = frameGate.drawn(renderer.drawFrame());
                if (ticket < 0) return;   // an ordinary frame (camera, lamps): no callback
                // GLSurfaceView swaps after this callback: its next loop, then the UI thread, shows the car (upstream 7839d225)
                gl.queueEvent(new Runnable() { public void run() {
                    ui.post(new Runnable() { public void run() { if (running && failure == null && frameGate.present(ticket)) hud.invalidate(); } });
                }});
            } catch (Throwable e) { fail(e); }
        }
        private void fail(Throwable e) {   // Throwable: an OutOfMemoryError on an upload is a message too
            broken = true;
            failure = UiText.t("3D 화면 그리기 불가");
            com.veloster.diagnostics.ErrorLog.record("car3d_gl", e);
            android.util.Log.e("Car3D", "GL failure", e);
            ui.post(new Runnable() { public void run() { hud.invalidate(); } });
        }
    }

    // ---- HUD -----------------------------------------------------------------------------------------------------
    private static final int WHITE = 0xffffffff, MUTED = 0xff8d97a8, SUB = 0xffc9d0db, BLUE = 0xff4aa3ff;
    /** B (Look, owner 12-19): buttons on the grey step, see-through over the car; the lit one takes the theme's accent. */
    private static int panelInk() { return 0xb0000000 | (Look.S1 & 0xffffff); }
    private static final int AMBER = 0xffffa41a, RED = 0xffff3b30, TAILC = 0xffff6a4d, HEADC = 0xffd6e8ff, REVC = 0xfff2f2f2;
    private static final float CHIP_Y = CarHud.CHIP_Y, CHIP_H = CarHud.CHIP_H, CHIP_GAP = CarHud.CHIP_GAP, CHIP_L = CarHud.CHIP_L;
    private static final float BACK_L = 12, BACK_T = 10, BACK_W = 48, BACK_H = 40;
    private static final float BG_X = 458, BG_W = 56, BGL_L = 400, BGL_R = 570;
    /** 번호판 button, under 배경. */
    private static final float PLATE_T = 56;
    private static final float PAL_T = 58, PAL_ROW = 44;
    private static final int ROWS = CarScene.COUNT + 1;   // the 배경 list: 자동, then the backdrops
    private static float paletteRow(int i) { return PAL_T + 6 + i * PAL_ROW; }
    private static final float VIEW_L = 520, VIEW_T = 10, VIEW_W = 50, VIEW_H = 40, SWATCH_X = 762, SWATCH_Y = 30, SWATCH_R = 18;

    /** The HUD's own px and where its parts sit on this screen (CarHud: 800 x 480 on the car). */
    private final CarHud lay = new CarHud();
    private float chipW() { return lay.chipW(); }
    private float chipX(int i) { return lay.chipX(i); }
    private float chipY(int i) { return lay.chipY(i); }
    private float openW() { return lay.openW(); }
    private float openX(int i) { return lay.openX(i); }
    private float openY(int i) { return lay.openY(i); }

    private final class Hud extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();
        private final Path path = new Path();
        private final android.graphics.LinearGradient top = new android.graphics.LinearGradient(0, 0, 0, 100, 0xbb000000, 0x00000000, android.graphics.Shader.TileMode.CLAMP);
        private final android.graphics.LinearGradient bottom = new android.graphics.LinearGradient(0, 380, 0, 480, 0x00000000, 0x88000000, android.graphics.Shader.TileMode.CLAMP);
        Hud(Context c) { super(c); p.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD)); }

        @Override protected void onDraw(Canvas c) {
            lay.more = kind.credit.length - 1; lay.layout(getWidth(), getHeight());
            if (absent) { guide(c); return; }
            boolean ready = frameGate.ready();
            if (!ready) c.drawColor(0xff090a0e);   // the GL clear colour: no half-loaded car or empty sky shows
            c.save(); c.scale(lay.s, lay.s);
            // scrims so the text reads over a bright sky / floor
            if (chipsShown) { c.save(); c.translate(0, lay.by); p.setShader(bottom); c.drawRect(0, 320, lay.w, 480, p); c.restore(); }
            float sh = topShift();
            c.save(); c.translate(0, sh);
            p.setShader(top); c.drawRect(0, 0, lay.w, 90, p);
            p.setShader(null);
            // back + title
            boolean back = onExit != null || host.plateButton();   // the phone app has no way back to give (its pages): the title at the edge
            if (!back) { c.save(); c.translate(-56, 0); }
            title(c, back);
            String sub = status(); String[] credit = kind.credit; float low = CarHud.LINE * lay.more;
            // a soft dark backing under the two small lines: they barely read over the sunset backdrop (12-06 car)
            p.setTextSize(13); float bw = p.measureText(sub); p.setTextSize(12); for (String s : credit) bw = Math.max(bw, p.measureText(UiText.t(s)));
            p.setColor(0x73000000); r.set(66, 40, 72 + bw + 6, 74 + low); c.drawRoundRect(r, 6, 6, p);
            text(c, sub, 72, 52, 13, state.live ? BLUE : SUB, Paint.Align.LEFT);   // SUB, not MUTED: grey on the bright softbox behind barely read
            for (int i = 0; i < credit.length; i++) text(c, UiText.t(credit[i]), 72, 69 + CarHud.LINE * i, 12, MUTED, Paint.Align.LEFT);   // the licence's credit (assets/car3d/LICENSE.txt, js/LICENSE.txt)
            if (!back) c.restore();
            // backdrop
            c.save(); c.translate(lay.rx, lay.ry);   // the top-right buttons
            panel(c, BG_X, VIEW_T, BG_W, VIEW_H, sceneOpen);
            text(c, UiText.t("배경"), BG_X + BG_W / 2, VIEW_T + 26, 15, WHITE, Paint.Align.CENTER);
            if (host.plateButton()) {
                panel(c, BG_X, PLATE_T, BG_W, VIEW_H, false);
                fit(c, UiText.t("번호판"), BG_X + BG_W / 2, PLATE_T + 26, BG_W - 8, WHITE);
            }
            // view presets
            for (int i = 0; i < VIEWS.length; i++) {
                float x = VIEW_L + i * (VIEW_W + 6);
                panel(c, x, VIEW_T, VIEW_W, VIEW_H, false);
                text(c, UiText.t(VIEW_NAMES[i]), x + VIEW_W / 2, VIEW_T + 26, 15, WHITE, Paint.Align.CENTER);
            }
            // 자동 under 앞, lit while on; the shot (or 주행 대기) under it
            panel(c, VIEW_L, PLATE_T, VIEW_W, VIEW_H, auto);
            text(c, UiText.t("자동"), VIEW_L + VIEW_W / 2, PLATE_T + 26, 15, auto ? Look.accent() : WHITE, Paint.Align.CENTER);
            if (auto) text(c, UiText.t(tour.shot >= 0 ? CarCamera.LABELS[tour.shot] : "주행 대기"), VIEW_L + VIEW_W / 2, PLATE_T + VIEW_H + 17, 13, SUB, Paint.Align.CENTER);
            // factory colour swatch
            p.setColor(panelInk()); c.drawCircle(SWATCH_X, SWATCH_Y, SWATCH_R + 4, p);
            p.setColor(CarPaint.color(paint)); c.drawCircle(SWATCH_X, SWATCH_Y, SWATCH_R, p);
            c.restore();
            c.restore();
            strip(c, sh);
            // message (loading / failure)
            String msg = failure != null ? failure : !ready ? UiText.t("불러오는 중…") : null;
            if (msg != null) text(c, msg, lay.w / 2, lay.h / 2 + 10, 18, failure != null ? RED : MUTED, Paint.Align.CENTER);
            // chips
            if (chipsShown) { c.save(); c.translate(0, lay.by); for (int i = 0; i < CHIP_TESTS.length; i++) chip(c, i); for (int i = 0; i < OPEN_TESTS.length; i++) openChip(c, i); c.restore(); }
            if (sceneOpen) { c.save(); c.translate(lay.rx, sh + lay.ry); scenes(c); c.restore(); }
            c.restore();
        }

        /** The back button and the screen's name. */
        private void title(Canvas c, boolean back) {
            if (back) {
                panel(c, BACK_L, BACK_T, BACK_W, BACK_H, false);
                p.setColor(WHITE); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(3.5f); p.setStrokeCap(Paint.Cap.ROUND);
                c.drawLine(BACK_L + 28, BACK_T + 10, BACK_L + 19, BACK_T + 20, p); c.drawLine(BACK_L + 19, BACK_T + 20, BACK_L + 28, BACK_T + 30, p);
                p.setStyle(Paint.Style.FILL);
            }
            text(c, UiText.t("내 차"), 72, 32, 22, WHITE, Paint.Align.LEFT);
        }
        private void strip(Canvas c, float sh) {
            if (sh > 0 && strip != null && !strip.isRecycled()) { r.set(0, 0, 800, STRIP_H); c.drawBitmap(strip, null, r, null); }   // recycled: the dashboard trimmed it, back on its next pass
        }
        /** No model here (absent): how to get it, over the whole view. */
        private void guide(Canvas c) {
            c.drawColor(0xff090a0e); c.save(); c.scale(lay.s, lay.s);
            float sh = topShift(), x = lay.w / 2, y = lay.h / 2;
            c.save(); c.translate(0, sh); title(c, onExit != null); c.restore();
            strip(c, sh);
            text(c, UiText.t("벨로스터 3D 모델 받기"), x, y - 46, 24, WHITE, Paint.Align.CENTER);
            text(c, UiText.t("폰: 보조화면 → 설정 → 화면 · 밤"), x, y, 18, SUB, Paint.Align.CENTER);
            text(c, UiText.t("USB: 메모리 맨 위에 i30pd-veloster-3d.zip"), x, y + 32, 18, SUB, Paint.Align.CENTER);
            text(c, UiText.t("화면 누르면 다시 찾기"), x, y + 78, 15, MUTED, Paint.Align.CENTER);
            c.restore();
        }

        /** The backdrops in a list under the 배경 button. */
        private void scenes(Canvas c) {
            r.set(BGL_L, PAL_T, BGL_R, PAL_T + 12 + ROWS * PAL_ROW);
            p.setColor(0xf0000000 | (Look.S1 & 0xffffff)); c.drawRoundRect(r, Look.R_CARD, Look.R_CARD, p);
            for (int i = 0; i < ROWS; i++) {   // row 0: 자동, then the backdrops
                float top = paletteRow(i), cy = top + PAL_ROW / 2;
                if (i == (choice == CarScene.AUTO ? 0 : choice + 1)) {
                    r.set(BGL_L + 6, top + 2, BGL_R - 6, top + PAL_ROW - 2);
                    p.setColor(Look.accentBg()); c.drawRoundRect(r, Look.R_BTN, Look.R_BTN, p);
                }
                if (i == 0) { swatch(c, CarScene.DAY_ROAD, BGL_L + 16, BGL_L + 30, cy); swatch(c, CarScene.NIGHT_ROAD, BGL_L + 30, BGL_L + 44, cy); }   // half day, half night
                else swatch(c, i - 1, BGL_L + 16, BGL_L + 44, cy);
                text(c, UiText.t(i == 0 ? "자동 (낮·밤)" : CarScene.NAMES[i - 1]), BGL_L + 56, cy + 6, 16, WHITE, Paint.Align.LEFT);
            }
        }

        /** A small sky / horizon / floor swatch of backdrop sc. */
        private void swatch(Canvas c, int sc, float l, float rt, float cy) {
            r.set(l, cy - 13, rt, cy); p.setColor(rgb(CarScene.SKY_TOP[sc])); c.drawRect(r, p);
            r.set(l, cy - 4, rt, cy + 2); p.setColor(rgb(CarScene.SKY_HORIZON[sc])); c.drawRect(r, p);
            r.set(l, cy + 2, rt, cy + 13); p.setColor(rgb(CarScene.FLOOR[sc])); c.drawRect(r, p);
        }

        private int rgb(float[] c) { return 0xff000000 | Math.round(Math.min(1f, c[0]) * 255) << 16 | Math.round(Math.min(1f, c[1]) * 255) << 8 | Math.round(Math.min(1f, c[2]) * 255); }

        private String status() {
            String g = Float.isNaN(gLong) || Float.isNaN(gLat) ? "" : String.format(java.util.Locale.US, " · G %+.2f / %+.2f", gLong, gLat);
            if (!state.live) return (feedAvailable ? UiText.t("차량 신호 없음 · 누르면 메뉴·시험 버튼") : UiText.t("미리보기 · 화면을 누르면 시험 버튼")) + g;
            StringBuilder b = new StringBuilder(UiText.t("실시간"));
            if (!Float.isNaN(state.steerDeg)) b.append(" · ").append(UiText.t("핸들")).append(' ').append(signed(state.steerDeg)).append('°');
            b.append(" · ").append(UiText.t("앞바퀴")).append(' ').append(String.format(java.util.Locale.US, "%+.1f°", -state.wheelDeg));
            if (!Float.isNaN(state.speedKmh)) b.append(" · ").append(Math.round(state.speedKmh)).append(" km/h");
            return b.append(g).toString();
        }

        private String signed(float v) { int r = Math.round(v); return r > 0 ? "+" + r : String.valueOf(r); }

        private void chip(Canvas c, int i) {
            float x = chipX(i), w = chipW();
            int test = CHIP_TESTS[i];
            boolean on; int color;
            switch (test) {
                case CarState.TEST_LEFT: on = state.left; color = AMBER; break;
                case CarState.TEST_RIGHT: on = state.right; color = AMBER; break;
                case CarState.TEST_HAZARD: on = state.hazard && (state.left || state.right); color = AMBER; break;
                case CarState.TEST_TAIL: on = state.tail; color = TAILC; break;
                case CarState.TEST_HEAD: on = state.head; color = HEADC; break;
                case CarState.TEST_STOP: on = state.stop; color = RED; break;
                case CarState.TEST_REVERSE: on = state.reverse; color = REVC; break;
                default: on = Math.abs(state.wheelDeg) > 0.5f; color = BLUE;
            }
            boolean active = test == CarState.TEST_LEFT ? state.leftActive : test == CarState.TEST_RIGHT ? state.rightActive
                : test == CarState.TEST_HAZARD ? state.hazard : on;
            float top = chipY(i);
            r.set(x, top, x + w, top + CHIP_H);
            p.setColor(on ? (color & 0x00ffffff) | 0x38000000 : panelInk()); c.drawRoundRect(r, Look.R_BTN, Look.R_BTN, p);
            if (active) { p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(2.5f); p.setColor(color); c.drawRoundRect(r, Look.R_BTN, Look.R_BTN, p); p.setStyle(Paint.Style.FILL); }
            int fg = on ? color : active ? color : MUTED;
            float cy = top + CHIP_H / 2;
            if (test == CarState.TEST_LEFT || test == CarState.TEST_RIGHT) {
                boolean left = test == CarState.TEST_LEFT;
                float ax = left ? x + 20 : x + w - 20, d = left ? -1 : 1;
                path.reset(); path.moveTo(ax + d * 9, cy); path.lineTo(ax - d * 6, cy - 10); path.lineTo(ax - d * 6, cy + 10); path.close();
                p.setColor(fg); c.drawPath(path, p);
                fit(c, UiText.t(CHIP_NAMES[i]), left ? x + w / 2 + 10 : x + w / 2 - 10, cy + 6, w - 34, fg);
            } else fit(c, UiText.t(CHIP_NAMES[i]), x + w / 2, cy + 6, w - 10, fg);
            if ((tests & test) != 0) {   // a test button held on
                p.setColor(BLUE); c.drawCircle(x + w - 9, top + 9, 4, p);
            }
        }

        /** A door / bonnet / hatch / mirror button: lit while that part is open (or folded), outlined while it moves. */
        private void openChip(Canvas c, int i) {
            float x = openX(i), w = openW();
            float o = state.open[OPEN_PART[i]];
            boolean on = o > 0.5f, held = (tests & OPEN_TESTS[i]) != 0, moving = o > 0 && o < 1;
            float top = openY(i);
            r.set(x, top, x + w, top + CHIP_H);
            p.setColor(on ? Look.accentBg() : panelInk()); c.drawRoundRect(r, Look.R_BTN, Look.R_BTN, p);
            if (held || moving) { p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(2.5f); p.setColor(Look.accent()); c.drawRoundRect(r, Look.R_BTN, Look.R_BTN, p); p.setStyle(Paint.Style.FILL); }
            fit(c, UiText.t(OPEN_TESTS[i] == CarState.TEST_DOORS_REAR ? kind.rearDoor : OPEN_NAMES[i]), x + w / 2, top + CHIP_H / 2 + 6, w - 10, on ? Look.accent() : held ? WHITE : MUTED);
        }

        private void panel(Canvas c, float x, float y, float w, float h, boolean lit) {
            r.set(x, y, x + w, y + h);
            p.setColor(lit ? Look.accentBg() : panelInk()); c.drawRoundRect(r, Look.R_BTN, Look.R_BTN, p);
            if (lit) { p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1.5f); p.setColor(Look.accent()); c.drawRoundRect(r, Look.R_BTN, Look.R_BTN, p); p.setStyle(Paint.Style.FILL); }
        }

        /** Centred chip label, shrunk to fit its width. */
        private void fit(Canvas c, String t, float x, float y, float width, int color) {
            float size = 16; p.setTextSize(size);
            while (size > 10 && p.measureText(t) > width) { size -= 0.5f; p.setTextSize(size); }
            text(c, t, x, y, size, color, Paint.Align.CENTER);
        }

        private void text(Canvas c, String t, float x, float y, float size, int color, Paint.Align align) {
            p.setTextSize(size); p.setColor(color); p.setTextAlign(align);
            p.setShadowLayer(3, 0, 1, 0xc0000000);
            c.drawText(t, x, y, p);
            p.clearShadowLayer();
        }

        @Override public boolean onTouchEvent(MotionEvent e) { lay.more = kind.credit.length - 1; lay.layout(getWidth(), getHeight()); return touch(e, lay.s, lay.s); }
    }

    // ---- touch -------------------------------------------------------------------------------------------------------
    private boolean touch(MotionEvent e, float sx, float sy) {
        long now = SystemClock.elapsedRealtime();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (menuDrawn && e.getY() / sy < STRIP_H) return false;   // the header strip: the dashboard behind takes it
                touchDown = true; dragging = false; pinching = false; yawVel = pitchVel = 0;
                lastX = downX = e.getX(); lastY = downY = e.getY(); downAt = now;
                removeCallbacks(this); post(this);
                return true;
            case MotionEvent.ACTION_POINTER_DOWN:
                if (e.getPointerCount() == 2) { automatic(false); pinching = true; pinchStart = spread(e); distStart = dist; }
                return true;
            case MotionEvent.ACTION_MOVE:
                if (pinching && e.getPointerCount() >= 2) {
                    float sp = spread(e);
                    if (pinchStart > 10) dist = Math.max(4.0f, Math.min(12f, distStart * pinchStart / sp));
                    return true;
                }
                float dx = e.getX() - lastX, dy = e.getY() - lastY;
                if (!dragging && Math.hypot(e.getX() - downX, e.getY() - downY) > 12 * sx && !onControl(downX / sx, downY / sy)) { dragging = true; automatic(false); }
                if (dragging) {
                    float dts = Math.max(0.008f, (now - downAt) / 1000f); downAt = now;
                    float dyaw = -dx / sx * 0.45f, dpitch = dy / sy * 0.3f;
                    yaw += dyaw; pitch = clampPitch(pitch + dpitch);
                    yawVel = yawVel * 0.5f + dyaw / dts * 0.5f; pitchVel = pitchVel * 0.5f + dpitch / dts * 0.5f;
                }
                lastX = e.getX(); lastY = e.getY();
                return true;
            case MotionEvent.ACTION_POINTER_UP:   // a pinch's finger lifted: a drag goes on from where the other one is
                int left = e.getActionIndex() == 0 ? 1 : 0;
                lastX = downX = e.getX(left); lastY = downY = e.getY(left);
                return true;
            case MotionEvent.ACTION_UP:
                touchDown = false;
                if (!dragging && !pinching) {
                    tap(e.getX() / sx, e.getY() / sy, now);
                    yawVel = pitchVel = 0;
                } else if (now - downAt > 80) { yawVel = pitchVel = 0; }   // released after holding still: no fling
                dragging = pinching = false;
                return true;
            case MotionEvent.ACTION_CANCEL:
                touchDown = dragging = pinching = false; yawVel = pitchVel = 0;
                return true;
        }
        return false;
    }

    private static float spread(MotionEvent e) { return (float) Math.hypot(e.getX(0) - e.getX(1), e.getY(0) - e.getY(1)); }

    private boolean onControl(float xc, float yc) {
        float yl = yc - topShift(), x = xc - lay.rx, y = yl - lay.ry;   // x, y: among the top-right buttons
        if (chipsShown && yc - lay.by >= openY(0) - 4) return true;
        if (sceneOpen && x >= BGL_L && x <= BGL_R && y >= PAL_T && y <= PAL_T + 12 + ROWS * PAL_ROW) return true;
        if ((x >= BG_X - 4 && x <= BG_X + BG_W + 4 || x >= VIEW_L - 4 && x <= VIEW_L + VIEW_W + 4) && y >= PLATE_T - 4 && y <= PLATE_T + VIEW_H + 4) return true;
        return yl <= VIEW_T + VIEW_H + 4 && xc <= BACK_L + BACK_W + 4 || (lay.ry == 0 || y >= VIEW_T - 4) && y <= VIEW_T + VIEW_H + 4 && x >= BG_X - 4;
    }

    private void tap(float xc, float yc, long now) {
        keepMenu();   // any tap on a button keeps the strip up
        syncMenu(now);   // the 4 s may have run out since the last loop pass: no tap on a button that just went
        float yl = yc - topShift();   // the top controls sit under the strip while it shows
        if (xc >= BACK_L && xc <= BACK_L + BACK_W && yl >= BACK_T && yl <= BACK_T + BACK_H && !sceneOpen) { if (onExit != null) onExit.run(); return; }
        if (absent) { absent = false; load(getContext().getApplicationContext()); menu.tapEmpty(now); syncMenu(now); return; }   // a stick put in since: look again
        float x = xc - lay.rx, y = yl - lay.ry;   // among the top-right buttons (hudLayout)
        if (sceneOpen) {   // pick a backdrop, or tap anywhere else to close the list
            sceneOpen = false;
            if (x >= BGL_L && x <= BGL_R) for (int i = 0; i < ROWS; i++) {
                float top = paletteRow(i);
                if (y >= top && y < top + PAL_ROW) {
                    choice = i == 0 ? CarScene.AUTO : i - 1; autoAt = now;
                    scene = CarScene.shown(choice, choice == CarScene.AUTO && host.night()); loadBackdrop(getContext().getApplicationContext(), scene);
                    prefs.edit().putInt("scene", choice).apply();
                    gl.requestRender();
                    return;
                }
            }
            if (x >= BG_X && x <= BG_X + BG_W && y >= VIEW_T && y <= VIEW_T + VIEW_H) return;
            if (x >= BGL_L && x <= BGL_R && y >= PAL_T && y <= PAL_T + 12 + ROWS * PAL_ROW) return;
            return;
        }
        if (x >= BG_X && x <= BG_X + BG_W && y >= VIEW_T && y <= VIEW_T + VIEW_H) { sceneOpen = true; return; }
        if (host.plateButton() && x >= BG_X && x <= BG_X + BG_W && y >= PLATE_T && y <= PLATE_T + VIEW_H) { plateDialog(); return; }
        if (x >= VIEW_L && x <= VIEW_L + VIEW_W && y >= PLATE_T && y <= PLATE_T + VIEW_H) { automatic(!auto); return; }
        for (int i = 0; i < VIEWS.length; i++) {
            float vx = VIEW_L + i * (VIEW_W + 6);
            if (x >= vx && x <= vx + VIEW_W && y >= VIEW_T && y <= VIEW_T + VIEW_H) { automatic(false); yaw = VIEWS[i][0]; pitch = VIEWS[i][1]; dist = VIEWS[i][2]; gl.requestRender(); return; }   // redraw now: with no car signal nothing else asks for a frame
        }
        if (Math.hypot(x - SWATCH_X, y - SWATCH_Y) <= SWATCH_R + 8) return;   // the colour is the dashboard's (설정 → 차 색)
        float yb = yc - lay.by;   // among the test buttons at the bottom
        if (chipsShown) {   // a tap on a row of test buttons (between two of them too) is theirs
            boolean row = false;
            for (int i = 0; i < OPEN_TESTS.length; i++) if (yb >= openY(i) && yb <= openY(i) + CHIP_H) {
                row = true;
                if (xIn(xc, openX(i), openW())) { tests ^= OPEN_TESTS[i]; return; }
            }
            if (row) return;
            for (int i = 0; i < CHIP_TESTS.length; i++) if (yb >= chipY(i) && yb <= chipY(i) + CHIP_H) {
                row = true;
                if (!xIn(xc, chipX(i), chipW())) continue;
                int t = CHIP_TESTS[i];
                tests ^= t;
                if ((tests & t) != 0) {   // one turn signal at a time, like the stalk
                    if (t == CarState.TEST_LEFT) tests &= ~CarState.TEST_RIGHT;
                    if (t == CarState.TEST_RIGHT) tests &= ~CarState.TEST_LEFT;
                }
                return;
            }
            if (row) return;
        }
        // A tap on the car / empty screen: the strip (4 s) and the test buttons, or, while the strip shows, both away.
        // Standalone (no dashboard, no strip) it shows / hides the test buttons.
        menu.tapEmpty(now);
        syncMenu(now);
    }
    private static boolean xIn(float x, float l, float w) { return x >= l && x <= l + w; }

    /** 자동 on / off (stored); off the camera goes back to the hand camera where it was. */
    private void automatic(boolean on) {
        if (auto == on) return;
        auto = on; hud.invalidate(); gl.requestRender();
        prefs.edit().putBoolean("automatic_camera", on).apply();
    }

    /** px kept clear at the bottom (CarHud.lift). */
    void lift(float px) { if (lay.lift != px) { lay.lift = px; hud.invalidate(); } }

    /** Test buttons are for this visit only. */
    void clearTests() { tests = 0; }
}
