package com.veloster.neondrive;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import com.veloster.vehicle.CarPaint;
import com.veloster.vehicle.Telemetry;

/** 네온 드라이브 on the phone: the dashboard page's own renderer and model (NeonView's frame without its view) drawn into
 *  the board's 800 x 480 picture, fed by the phone's Telemetry (PdSignals). No settings panel: HUD, clock, trip bar and
 *  track on, the time of day by the clock, the gear display by the car's gearbox, the car's colour (car_paint) and
 *  좁은 번호판 (plate_narrow). In this package for the renderer's package-private parts.
 *  ponytail: sunrise / sunset are Seoul's (the phone's location is not asked for); a location permission if it matters. */
public final class PhoneNeon {
    private final NeonRenderer renderer = new NeonRenderer();
    private final DriveModel model = new DriveModel();
    private PdSignals signals;
    private Telemetry of;
    private long last = -1, clockSecond = Long.MIN_VALUE, sunAt = Long.MIN_VALUE;
    private int paint = -1;
    private final FineCar fine = new FineCar();
    private float carPx;
    /** Phone px a logical px where the scene is shown largest (Board: the page's biggest piece): the car is baked at that. */
    public void carPx(float k) { carPx = k; }
    private double nowMin, rise = Double.NaN, set = Double.NaN;
    private DriveModel.State lastState;
    private boolean split;
    /** Portrait (Board): draw leaves the HUD out, drawHud draws only it, over the band's own background. */
    public void split(boolean on) { split = on; renderer.layers(true, !on); }
    /** The HUD of the frame draw just drew, alone (transparent elsewhere). */
    public void drawHud(Canvas c, int w, int h) {
        if (lastState == null) return;
        renderer.layers(false, true);
        try { renderer.draw(c, w, h, lastState); } finally { renderer.layers(true, !split); }
    }

    /** Lying down: the scene fills w x h of any shape (NeonRenderer.fill), its HUD l and r px clear of a notch or hole. */
    public void wide(boolean on, float l, float r) { renderer.fill(on, l, r); }
    /** One frame, w : h = 800 : 480 (any, wide). progress: the track's share played, -1 unknown. */
    public void draw(Canvas c, int w, int h, Telemetry t, long now, String title, String artist, float progress, Bitmap art) {
        if (t != of) { of = t; signals = new PdSignals(t); }
        boolean dct = signals.transmission() == 1;
        renderer.setGearMode(dct ? NeonRenderer.GEARS_DCT : NeonRenderer.GEARS_MANUAL); model.setEightSpeed(dct);
        paint = CarPaint.index();
        fine.prepare(paint, CarPaint.body(), com.veloster.vehicle.PlatePixels.shown(com.veloster.vehicle.PlatePixels.narrow), Math.max(carPx, Math.min(w / NeonRenderer.W, h / NeonRenderer.H)));
        renderer.setFineCar(fine);   // the sprite (CarSprite) stays the dashboard's
        float dt = last < 0 || now < last ? 0f : (now - last) / 1000f;
        last = now;
        DriveModel.State s = model.update(signals, now, dt);
        lastState = s;
        renderer.setUi(0f, false, paint, false, Theme.MODE_AUTO);
        renderer.setMedia(title, artist, progress, art);
        long wall = System.currentTimeMillis();
        if (wall / 1000 != clockSecond) {
            clockSecond = wall / 1000;
            nowMin = renderer.setClockAt(true, wall);
            if (sunAt == Long.MIN_VALUE || Math.abs(wall - sunAt) > 1800000) {
                sunAt = wall;
                double[] rs = SolarClock.sunriseSunset(wall, java.util.TimeZone.getDefault(), SolarClock.SEOUL_LAT, SolarClock.SEOUL_LON);
                rise = rs[0]; set = rs[1];
            }
        }
        renderer.setTheme(Theme.resolve(Theme.MODE_AUTO, nowMin, rise, set));
        renderer.draw(c, w, h, s);
    }
}
