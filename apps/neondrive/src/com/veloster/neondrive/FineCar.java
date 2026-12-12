package com.veloster.neondrive;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;

/**
 * 네온 드라이브's car drawn at the phone's own pixels (owner 12-12: CarSprite's 3 px dots, stretched 2.7 to 3.9 times on a
 * phone, read blocky). The i30 PD hatch from behind is a handful of flat shapes in metres on its surfaces (rear face, hatch
 * glass, roof, left flank, wheels), projected with a chase camera for each view angle 0, 4 .. 24 deg; the right-turn angles
 * are those frames mirrored (the car is symmetric; the plate, which is not, is drawn on top unmirrored). Baked once per
 * paint, plate text and resolution: per frame the body (ARGB), the lamp lenses as a mask (ALPHA_8, tinted at draw time:
 * tail, brake, turn) and the road reflection. Only the phone sets one (PhoneNeon); the car's dashboard keeps CarSprite.
 */
public final class FineCar {
    public static final int FRAMES = 7, STEP = 4;
    /** Metres: half width, rear axle and front axle from the rear bumper, wheel radius, tyre centre, belt line, roof. */
    static final float HW = 0.91f, AXLE = 0.80f, FRONT = 3.45f, LEN = 4.34f, WR = 0.32f, TRK = 0.80f, BELT = 0.95f, ROOF = 1.43f, RW = 0.54f;
    /** Chase camera: metres behind the rear axle and up; F makes the rear 1.79 m REAR_PX logical px wide at view 0. */
    static final float DIST = 6.4f, CAMH = 1.95f, REAR_PX = 160f, F = REAR_PX * (DIST - AXLE) / (2 * HW);
    /** Logical px a metre at the rear bumper (stroke widths). */
    static final float PXM = REAR_PX / (2 * HW);
    /** Width the renderer sizes the ground shadow and light spill by (CarSprite's cell, 243 logical px). */
    public static final float SHADOW_W = 230f;

    /** Per frame bitmaps, at res px a logical px (the reflection at half). */
    private final Bitmap[] body = new Bitmap[FRAMES], lamps = new Bitmap[FRAMES], refl = new Bitmap[FRAMES];
    /** Per frame, logical px from the anchor (the ground under the rear axle; + right, + down): see the indices below. */
    private final float[][] at = new float[FRAMES][];
    static final int BL = 0, BT = 1, BR = 2, BB = 3, LAMP_LX = 4, LAMP_LY = 5, LAMP_RX = 6, LAMP_RY = 7, PIPE_LX = 8, PIPE_LY = 9,
            PIPE_RX = 10, PIPE_RY = 11, STOP_X = 12, STOP_Y = 13, PLATE_L = 14, PLATE_T = 15, PLATE_R = 16, PLATE_B = 17, MID = 18,
            TAIL_TOP = 19, RFL_B = 20, N = 21;
    private Bitmap plate;
    private float res = -1;
    private int paintKey;
    private String plateKey;
    private int[] paint;

    /** Bakes again when the paint (CarPaint.body()), its index, the plate text or the resolution changed. res: device px a logical px. */
    public void prepare(int key, int[] body4, String plateText, float res) {
        res = Math.max(0.5f, Math.min(3f, res));   // ponytail: 3 px a logical px at most (~8 MB); a 20:9 portrait shows 3.9, filtered up
        if (Math.abs(res - this.res) < 0.01f && key == paintKey && plateText.equals(plateKey)) return;
        boolean frames = Math.abs(res - this.res) >= 0.01f || key != paintKey || this.body[0] == null;
        this.res = res; paintKey = key; plateKey = plateText; paint = body4;
        if (frames) for (int f = 0; f < FRAMES; f++) bakeFrame(f);
        bakePlate(plateText);
    }

    public boolean ready() { return body[0] != null; }

    // ---------------------------------------------------------------- drawing (each frame)
    private int cur;
    private boolean mir;
    /** Picks the frame for a view angle (deg; + = turning left, the left flank shows), like CarSprite.frameFor. */
    public void pick(float angle) {
        int i = Math.round(Math.abs(angle) / STEP);
        cur = Math.min(FRAMES - 1, i); mir = angle < 0 && cur > 0;
    }
    /** Point x of the picked frame (index LAMP_LX ...), mirrored for the right-turn angles (left and right swapped). */
    public float x(int i) {
        float[] a = at[cur];
        if (!mir) return a[i];
        int j = i == LAMP_LX ? LAMP_RX : i == LAMP_RX ? LAMP_LX : i == PIPE_LX ? PIPE_RX : i == PIPE_RX ? PIPE_LX : i;
        return -a[j];
    }
    public float y(int i) {
        float[] a = at[cur];
        if (!mir) return a[i];
        int j = i == LAMP_LY ? LAMP_RY : i == LAMP_RY ? LAMP_LY : i == PIPE_LY ? PIPE_RY : i == PIPE_RY ? PIPE_LY : i;
        return a[j];
    }
    public float top() { return at[cur][BT]; }

    private final RectF r = new RectF();
    /** The body at anchor (ax, ay). */
    public void drawBody(Canvas c, Paint p, float ax, float ay) { blit(c, p, body[cur], ax, ay, 255); }
    /** Lamp lenses lit in rgb at alpha: which 0 tail (both, not the spoiler stop lamp), 1 all (brake), 2 left, 3 right. */
    public void drawLamps(Canvas c, Paint p, float ax, float ay, int rgb, float alpha, int which) {
        if (alpha <= 0.01f) return;
        int save = c.save();
        float[] a = at[cur];
        if (which != 1) {
            float mid = ax + x(MID);
            float l = which == 3 ? mid : ax + Math.min(a[BL], -a[BR]) - 2, rr = which == 2 ? mid : ax + Math.max(a[BR], -a[BL]) + 2;
            c.clipRect(l, ay + a[TAIL_TOP], rr, ay + a[BB]);
        }
        p.setColor(0xff000000 | rgb);
        blit(c, p, lamps[cur], ax, ay, (int) (255 * Math.min(1f, alpha)));
        c.restoreToCount(save);
    }
    /** The road's mirror image under the car (the ground at gy), at alpha. */
    public void drawReflection(Canvas c, Paint p, float ax, float gy, float alpha) {
        if (alpha <= 0.01f) return;
        float[] a = at[cur];
        int save = c.save();
        if (mir) c.scale(-1, 1, ax, 0);
        r.set(ax + a[BL], gy, ax + a[BR], gy + a[RFL_B]);
        p.setAlpha((int) (255 * alpha));
        c.drawBitmap(refl[cur], null, r, p);
        c.restoreToCount(save);
    }
    /** The plate (never mirrored) on the picked frame's plate face. */
    public void drawPlate(Canvas c, Paint p, float ax, float ay) {
        float[] a = at[cur];
        float l = mir ? -a[PLATE_R] : a[PLATE_L], rr = mir ? -a[PLATE_L] : a[PLATE_R];
        r.set(ax + l, ay + a[PLATE_T], ax + rr, ay + a[PLATE_B]);
        p.setAlpha(255);
        c.drawBitmap(plate, null, r, p);
    }
    private void blit(Canvas c, Paint p, Bitmap b, float ax, float ay, int alpha) {
        float[] a = at[cur];
        int save = c.save();
        if (mir) c.scale(-1, 1, ax, 0);
        r.set(ax + a[BL], ay + a[BT], ax + a[BR], ay + a[BB]);
        p.setAlpha(alpha);
        c.drawBitmap(b, null, r, p);
        c.restoreToCount(save);
    }

    // ---------------------------------------------------------------- projection
    private float ca = 1, sa, ox, oy;
    private final float[] q = new float[2];
    /** Car metres (x right, y up, z forward from the rear bumper) to logical px from the anchor, in q. */
    private void proj(float x, float y, float z) {
        float zr = z - AXLE, X = x * ca - zr * sa, Z = x * sa + zr * ca + DIST;
        q[0] = F * X / Z; q[1] = F * (CAMH - y) / Z - F * CAMH / DIST;
    }
    private float bx(float x, float y, float z) { proj(x, y, z); return (q[0] - ox) * res; }
    private float by() { return (q[1] - oy) * res; }
    /** The rear surface: the corners wrap forward, the hatch glass leans forward above the belt, the bumper tucks under. */
    static float rz(float x, float y) {
        float w = Math.abs(x) / HW;
        return 0.30f * w * w * w * w + (y > BELT ? (y - BELT) * 0.86f : 0f) + (y < 0.30f ? (0.30f - y) * 0.35f : 0f);
    }
    /** The left flank's x at height y: the body side, the glasshouse leaning in above the belt. */
    static float sx(float y) { return y > BELT ? -(HW - 0.07f - (y - BELT) * 0.55f) : -HW; }

    private final Path path = new Path();
    private void M(float x, float y, float z) { path.moveTo(bx(x, y, z), by()); }
    private void L(float x, float y, float z) { path.lineTo(bx(x, y, z), by()); }
    private void Q(float x1, float y1, float z1, float x, float y, float z) {
        float a = bx(x1, y1, z1), b = by(); path.quadTo(a, b, bx(x, y, z), by());
    }
    // On the rear surface.
    private void rM(float x, float y) { M(x, y, rz(x, y)); }
    private void rL(float x, float y) { L(x, y, rz(x, y)); }
    private void rQ(float x1, float y1, float x, float y) { Q(x1, y1, rz(x1, y1), x, y, rz(x, y)); }
    // On the left flank: z along the car, y up.
    private void sM(float z, float y) { M(sx(y), y, z); }
    private void sL(float z, float y) { L(sx(y), y, z); }
    private void sQ(float z1, float y1, float z, float y) { Q(sx(y1), y1, z1, sx(y), y, z); }

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float m(float metres) { return metres * PXM * res; }
    private void solid(Canvas c, int argb) { fill.setShader(null); fill.setColor(argb); c.drawPath(path, fill); }
    private void stroke(Canvas c, int argb, float metres) {
        line.setStyle(Paint.Style.STROKE); line.setStrokeCap(Paint.Cap.ROUND); line.setStrokeJoin(Paint.Join.ROUND);
        line.setStrokeWidth(Math.max(1f, m(metres))); line.setColor(argb); c.drawPath(path, line);
    }
    /** A vertical gradient on the rear face between heights (metres, top first), colours at pos. */
    private void vgrad(Canvas c, float yTop, float yBottom, int[] colors, float[] pos) {
        float y0 = rbY(yTop), y1 = rbY(yBottom);
        fill.setColor(0xff000000);
        fill.setShader(new LinearGradient(0, y0, 0, y1, colors, pos, Shader.TileMode.CLAMP));
        c.drawPath(path, fill); fill.setShader(null);
    }
    private float rbY(float y) { bx(0, y, rz(0, y)); return by(); }
    private void hgrad(Canvas c, float x0, float y, float x1, int[] colors, float[] pos) {
        float a = bx(x0, y, rz(x0, y)), b = bx(x1, y, rz(x1, y));
        fill.setColor(0xff000000);
        fill.setShader(new LinearGradient(a, 0, b, 0, colors, pos, Shader.TileMode.CLAMP));
        c.drawPath(path, fill); fill.setShader(null);
    }
    static int mix(int a, int b, float t) {
        int r = 0xff000000;
        for (int s = 0; s <= 16; s += 8) r |= Math.round(((a >> s) & 255) * (1 - t) + ((b >> s) & 255) * t) << s;
        return r;
    }
    static int alpha(int rgb, float a) { return ((int) (Math.max(0, Math.min(1, a)) * 255) << 24) | (rgb & 0xffffff); }

    // ---------------------------------------------------------------- baking
    private static final float[][] BOX = {{-0.02f, -0.08f}, {-0.02f, LEN}, {ROOF + 0.08f, -0.08f}, {ROOF + 0.08f, 2.5f}, {1.0f, LEN}};
    private void bakeFrame(int f) {
        double ang = Math.toRadians(f * STEP);
        ca = (float) Math.cos(ang); sa = (float) Math.sin(ang);
        // The frame's box: every corner of the car's box, projected.
        float l = 1e9f, t = 1e9f, rr = -1e9f, b = -1e9f;
        for (int i = 0; i < 10; i++) {   // the ground at both ends, the roof (it ends at 2.5 m), the bonnet, mirrors out
            float[] yz = BOX[i >> 1];
            float w = yz[1] > 3 ? HW + 0.14f : HW + 0.02f;
            proj((i & 1) == 0 ? -w : w, yz[0], yz[1]);
            l = Math.min(l, q[0]); rr = Math.max(rr, q[0]); t = Math.min(t, q[1]); b = Math.max(b, q[1]);
        }
        l = (float) Math.floor(l - 2); t = (float) Math.floor(t - 2); rr = (float) Math.ceil(rr + 2); b = (float) Math.ceil(b + 2);
        ox = l; oy = t;
        int w = Math.max(1, Math.round((rr - l) * res)), h = Math.max(1, Math.round((b - t) * res));
        float[] a = new float[N];
        a[BL] = l; a[BT] = t; a[BR] = l + w / res; a[BB] = t + h / res;
        if (body[f] != null) { body[f].recycle(); lamps[f].recycle(); refl[f].recycle(); }
        Bitmap bm = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888), lm = Bitmap.createBitmap(w, h, Bitmap.Config.ALPHA_8);
        drawCar(new Canvas(bm), new Canvas(lm));
        proj(-0.68f, 0.885f, rz(0.68f, 0.885f)); a[LAMP_LX] = q[0]; a[LAMP_LY] = q[1];
        proj(0.68f, 0.885f, rz(0.68f, 0.885f)); a[LAMP_RX] = q[0]; a[LAMP_RY] = q[1];
        proj(-0.58f, 0.29f, rz(0.58f, 0.29f) - 0.04f); a[PIPE_LX] = q[0]; a[PIPE_LY] = q[1];
        proj(0.58f, 0.29f, rz(0.58f, 0.29f) - 0.04f); a[PIPE_RX] = q[0]; a[PIPE_RY] = q[1];
        proj(0, 1.345f, rz(0, 1.345f) - 0.05f); a[STOP_X] = q[0]; a[STOP_Y] = q[1];
        proj(-0.26f, 0.672f, rz(0.26f, 0.672f)); a[PLATE_L] = q[0]; a[PLATE_T] = q[1];
        proj(0.26f, 0.555f, rz(0.26f, 0.555f)); a[PLATE_R] = q[0]; a[PLATE_B] = q[1];
        proj(0, 0.6f, 0); a[MID] = q[0];
        proj(0, 1.27f, rz(0, 1.27f)); a[TAIL_TOP] = q[1];
        // Reflection: the lower 45 % of the frame upside down at half size, fading out.
        int rh = Math.max(1, Math.round(h * 0.45f / 2)), rw = Math.max(1, w / 2);
        Bitmap rb = Bitmap.createBitmap(rw, rh, Bitmap.Config.ARGB_8888);
        Canvas rc = new Canvas(rb);
        float ground = (0 - oy) * res;   // the anchor's ground in the frame's px
        rc.scale(0.5f, -0.5f); rc.translate(0, -2 * ground);
        rc.drawBitmap(bm, 0, 0, null);
        int[] px = new int[rw * rh];
        rb.getPixels(px, 0, rw, 0, 0, rw, rh);
        for (int y = 0; y < rh; y++) {
            float k = (1f - (float) y / rh); k *= k;
            for (int x = 0; x < rw; x++) { int v = px[y * rw + x]; px[y * rw + x] = ((int) ((v >>> 24) * k) << 24) | (v & 0xffffff); }
        }
        rb.setPixels(px, 0, rw, 0, 0, rw, rh);
        a[RFL_B] = rh * 2 / res;
        body[f] = bm; lamps[f] = lm; refl[f] = rb; at[f] = a;
    }

    private void bakePlate(String text) {
        float pw = 0.52f * PXM * res, ph = 0.125f * PXM * res;
        int w = Math.max(4, Math.round(pw * 2)), h = Math.max(2, Math.round(ph * 2));   // twice: squeezed into the turned frames
        if (plate != null) plate.recycle();
        plate = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(plate);
        RectF o = new RectF(0, 0, w, h);
        Paint pp = new Paint(Paint.ANTI_ALIAS_FLAG);
        pp.setColor(0xff8a8f99); c.drawRoundRect(o, h * 0.14f, h * 0.14f, pp);
        o.set(h * 0.05f, h * 0.05f, w - h * 0.05f, h - h * 0.05f);
        pp.setColor(0xfff1f2f4); c.drawRoundRect(o, h * 0.11f, h * 0.11f, pp);
        pp.setColor(0xff1c2532); pp.setTypeface(Typeface.DEFAULT_BOLD); pp.setTextAlign(Paint.Align.CENTER);
        pp.setTextSize(h * 0.78f);
        float tw = pp.measureText(text);
        if (tw > w * 0.9f) pp.setTextScaleX(w * 0.9f / tw);
        c.drawText(text, w / 2f, h * 0.79f, pp);
    }

    /** The whole car for the current angle: body into c, lamp lens mask into m. */
    private void drawCar(Canvas c, Canvas m) {
        int b = paint[0], hi = paint[1], dk = paint[2], sh = paint[3];
        boolean flank = DIST * sa > HW;   // the camera is outside the left flank's plane
        // Under the car: dark between the tyres.
        path.reset(); M(-0.74f, 0.25f, 0.35f); L(0.74f, 0.25f, 0.35f); L(0.70f, 0.02f, 0.6f); L(-0.70f, 0.02f, 0.6f); path.close();
        solid(c, 0xff040309);
        // Rear tyres seen from behind (under the bumper).
        for (int s = -1; s <= 1; s += 2) tyreBack(c, s);
        if (flank) flank(c, m, b, hi, dk, sh);
        roof(c, b, hi, dk);
        rear(c, m, b, hi, dk, sh);
    }

    private void tyreBack(Canvas c, int s) {
        float x0 = s * (TRK - 0.12f), x1 = s * (TRK + 0.12f), z = AXLE, top = 0.48f, rad = 0.05f;
        path.reset(); M(x0, top, z); L(x1, top, z); L(x1, rad, z); Q(x1, 0, z, x1 - s * rad, 0, z); L(x0 + s * rad, 0, z); Q(x0, 0, z, x0, rad, z); path.close();
        float a = bx(x0, 0.2f, z), e = bx(x1, 0.2f, z);
        fill.setShader(new LinearGradient(a, 0, e, 0, new int[]{0xff111116, 0xff3c3d47, 0xff2a2b33, 0xff0e0e12}, new float[]{0, 0.35f, 0.7f, 1}, Shader.TileMode.CLAMP));
        c.drawPath(path, fill); fill.setShader(null);
    }

    private void flank(Canvas c, Canvas m, int b, int hi, int dk, int sh) {
        float zr = rz(HW, 0.6f);
        // Body side below the belt, the wheel arches cut by drawing the wells over it.
        path.reset();
        sM(zr, 0.30f); sL(zr - 0.02f, 0.62f); sQ(zr, BELT - 0.02f, zr + 0.06f, BELT);
        sL(2.95f, 0.90f); sQ(3.7f, 0.84f, 4.20f, 0.76f); sQ(LEN, 0.70f, LEN, 0.50f); sL(LEN - 0.02f, 0.28f);
        sL(FRONT + 0.40f, 0.26f); sL(AXLE + 0.40f, 0.22f); sL(zr + 0.05f, 0.24f); path.close();
        bx(-HW, BELT, 1.4f); float yb = by(); bx(-HW, 0.22f, 1.4f); float y1 = by();
        fill.setShader(new LinearGradient(0, yb, 0, y1, new int[]{mix(b, hi, 0.3f), mix(b, dk, 0.5f), dk, mix(sh, 0xff000000, 0.3f)}, new float[]{0, 0.25f, 0.65f, 1}, Shader.TileMode.CLAMP));
        c.drawPath(path, fill); fill.setShader(null);
        // Shoulder crease catching the light, the sill in black.
        path.reset(); sM(zr + 0.05f, 0.86f); sQ(1.8f, 0.84f, FRONT + 0.25f, 0.80f); stroke(c, alpha(0xffffff, 0.35f), 0.012f);
        path.reset(); sM(AXLE + 0.38f, 0.30f); sL(FRONT - 0.38f, 0.32f); sL(FRONT - 0.38f, 0.22f); sL(AXLE + 0.38f, 0.22f); path.close(); solid(c, 0xff111217);
        // Door shut lines.
        path.reset(); sM(1.25f, BELT - 0.04f); sL(1.30f, 0.30f); sM(2.35f, BELT - 0.04f); sL(2.32f, 0.30f); stroke(c, alpha(sh, 0.8f), 0.008f);
        // Lamp wrap on the flank (lens in the mask too).
        path.reset(); sM(zr - 0.01f, 0.80f); sL(zr - 0.01f, 0.95f); sQ(zr + 0.12f, 0.95f, zr + 0.24f, 0.92f); sQ(zr + 0.12f, 0.86f, zr - 0.01f, 0.80f); path.close();
        solid(c, 0xff3a0710); solid(m, 0x70000000);
        // Wheels: arch, tyre, rim.
        wheel(c, AXLE); wheel(c, FRONT);
        // Glasshouse: pillars dark, the windows' glass.
        path.reset(); sM(zr + 0.10f, BELT + 0.02f); sQ(0.55f, 1.30f, 0.75f, ROOF - 0.03f); sL(2.45f, ROOF - 0.03f); sQ(2.75f, 1.25f, 3.05f, 0.92f); sL(zr + 0.10f, BELT); path.close();
        solid(c, mix(dk, 0xff000000, 0.55f));
        path.reset(); sM(0.70f, 1.00f); sQ(0.90f, 1.30f, 1.10f, 1.38f); sL(2.40f, 1.39f); sQ(2.65f, 1.20f, 2.92f, 0.98f); path.close();
        bx(-0.7f, 1.39f, 1.6f); float gt = by(); bx(-0.8f, 1.0f, 1.6f); float gb = by();
        fill.setShader(new LinearGradient(0, gt, 0, gb, new int[]{0xff2a2f4a, 0xff12152a, 0xff080a14}, new float[]{0, 0.45f, 1}, Shader.TileMode.CLAMP));
        c.drawPath(path, fill); fill.setShader(null);
        path.reset(); sM(1.22f, 1.39f); sL(1.25f, 1.00f); sM(1.95f, 1.39f); sL(1.98f, 1.00f); stroke(c, 0xff0a0a0e, 0.03f);
        // Mirror.
        path.reset(); M(-HW - 0.12f, 1.02f, 2.80f); L(-HW + 0.02f, 1.08f, 2.86f); L(-HW + 0.02f, 0.94f, 2.92f); L(-HW - 0.12f, 0.94f, 2.86f); path.close(); solid(c, mix(dk, 0xff000000, 0.3f));
    }

    private void wheel(Canvas c, float zc) {
        float x = -HW - 0.005f;
        // Wheel well (dark) a little larger than the tyre, down to the sill.
        path.reset(); M(x, 0.22f, zc - 0.40f);
        for (int i = 18; i >= 0; i--) {
            double t = Math.PI * i / 18;
            L(x, Math.max(0.22f, WR + (float) Math.sin(t) * 0.40f), zc + (float) Math.cos(t) * 0.40f);
        }
        path.close();
        solid(c, 0xff050408);
        circle(x, zc, WR); solid(c, 0xff0d0d11);
        circle(x - 0.01f, zc, 0.235f);
        bx(x, WR + 0.23f, zc); float t0 = by(); bx(x, WR - 0.23f, zc); float t1 = by();
        fill.setShader(new LinearGradient(0, t0, 0, t1, new int[]{0xff8b919c, 0xff4a4f58, 0xff23262c}, new float[]{0, 0.5f, 1}, Shader.TileMode.CLAMP));
        c.drawPath(path, fill); fill.setShader(null);
        // Five twin spokes as dark gaps between them, the hub.
        path.reset();
        for (int i = 0; i < 5; i++) {
            double t = Math.PI * 2 * i / 5 + 0.3;
            for (int k = -1; k <= 1; k += 2) {
                double u = t + k * 0.32;
                M(x - 0.01f, WR + (float) Math.sin(u) * 0.07f, zc + (float) Math.cos(u) * 0.07f);
                L(x - 0.01f, WR + (float) Math.sin(u) * 0.215f, zc + (float) Math.cos(u) * 0.215f);
            }
        }
        stroke(c, 0xff15161b, 0.035f);
        circle(x - 0.02f, zc, 0.05f); solid(c, 0xff9aa0aa);
    }
    private void circle(float x, float zc, float rad) {
        path.reset();
        for (int i = 0; i < 24; i++) {
            double t = Math.PI * 2 * i / 24;
            float z = zc + (float) Math.cos(t) * rad, y = WR + (float) Math.sin(t) * rad;
            if (i == 0) M(x, y, z); else L(x, y, z);
        }
        path.close();
    }

    private void roof(Canvas c, int b, int hi, int dk) {
        float z0 = rz(0, ROOF) - 0.02f;
        path.reset(); M(-RW, ROOF, z0 + 0.04f); Q(0, ROOF + 0.01f, z0 - 0.02f, RW, ROOF, z0 + 0.04f); L(RW - 0.06f, ROOF, 2.45f); L(-RW + 0.06f, ROOF, 2.45f); path.close();
        bx(0, ROOF, z0); float t0 = by(); bx(0, ROOF, 2.4f); float t1 = by();
        fill.setShader(new LinearGradient(0, t0, 0, t1, new int[]{hi, mix(b, dk, 0.5f)}, new float[]{0, 1}, Shader.TileMode.CLAMP));
        c.drawPath(path, fill); fill.setShader(null);
        // Shark fin antenna.
        path.reset(); M(-0.03f, ROOF, 0.80f); L(0.03f, ROOF, 0.80f); L(0.02f, ROOF + 0.07f, 0.98f); L(-0.02f, ROOF + 0.07f, 0.98f); path.close(); solid(c, mix(dk, 0xff000000, 0.4f));
    }

    private void rear(Canvas c, Canvas m, int b, int hi, int dk, int sh) {
        // The rear face's outline: bumper, shoulders, C-pillars, roof (both halves).
        path.reset();
        rM(0, 0.20f); rL(0.60f, 0.20f); rQ(0.84f, 0.22f, 0.90f, 0.44f); rL(HW, 0.62f); rQ(HW, 0.93f, 0.875f, BELT + 0.02f);
        rQ(0.74f, 1.20f, 0.61f, ROOF - 0.03f); rQ(0.59f, ROOF + 0.01f, 0.52f, ROOF + 0.01f); rL(-0.52f, ROOF + 0.01f);
        rQ(-0.59f, ROOF + 0.01f, -0.61f, ROOF - 0.03f); rQ(-0.74f, 1.20f, -0.875f, BELT + 0.02f); rQ(-HW, 0.93f, -HW, 0.62f);
        rL(-0.90f, 0.44f); rQ(-0.84f, 0.22f, -0.60f, 0.20f); path.close();
        vgrad(c, ROOF, 0.20f, new int[]{hi, b, mix(hi, b, 0.35f), b, dk, sh}, new float[]{0, 0.30f, 0.50f, 0.66f, 0.86f, 1});
        hgrad(c, -HW, 0.6f, HW, new int[]{alpha(0, 0.55f), alpha(0, 0f), alpha(0, 0f), alpha(0, 0.55f)}, new float[]{0, 0.28f, 0.72f, 1});
        // Lower bumper: black valance with a diffuser, reflectors, exhaust tips.
        path.reset();
        for (int s = 1; s >= -1; s -= 2) {
            rM(0, 0.20f); rL(s * 0.62f, 0.20f); rQ(s * 0.80f, 0.205f, s * 0.84f, 0.30f); rQ(s * 0.80f, 0.40f, s * 0.60f, 0.41f); rQ(s * 0.30f, 0.405f, 0, 0.42f); path.close();
        }
        vgrad(c, 0.42f, 0.20f, new int[]{0xff2a2b33, 0xff121318, 0xff07070a}, new float[]{0, 0.4f, 1});
        path.reset(); for (int i = -4; i <= 4; i++) { rM(i * 0.085f, 0.215f); rL(i * 0.085f, 0.33f); } stroke(c, 0xff3a3c46, 0.012f);
        path.reset(); rM(-0.50f, 0.335f); rL(0.50f, 0.335f); stroke(c, 0xff8e93a0, 0.010f);
        for (int s = -1; s <= 1; s += 2) {
            path.reset(); rM(s * 0.79f, 0.43f); rL(s * 0.82f, 0.43f); rL(s * 0.835f, 0.53f); rL(s * 0.805f, 0.53f); path.close(); solid(c, 0xff7a0c18);
            oval(s * 0.58f, 0.29f, 0.072f, 0.05f, -0.03f);
            float e0 = rbY(0.34f), e1 = rbY(0.24f);
            fill.setShader(new LinearGradient(0, e0, 0, e1, new int[]{0xffe9edf3, 0xff8a8f98, 0xff4d5058}, new float[]{0, 0.5f, 1}, Shader.TileMode.CLAMP));
            c.drawPath(path, fill); fill.setShader(null);
            oval(s * 0.58f, 0.29f, 0.055f, 0.035f, -0.03f); solid(c, 0xff050506);
        }
        // Bumper top shut line, the crease light above it.
        path.reset(); rM(-0.80f, 0.50f); rQ(0, 0.52f, 0.80f, 0.50f); stroke(c, alpha(sh, 0.9f), 0.010f);
        path.reset(); rM(-0.70f, 0.535f); rQ(0, 0.555f, 0.70f, 0.535f); stroke(c, alpha(0xffffff, 0.22f), 0.010f);
        // Plate recess (the plate itself is drawn on top unmirrored).
        path.reset(); rM(-0.30f, 0.70f); rL(0.30f, 0.70f); rL(0.30f, 0.535f); rL(-0.30f, 0.535f); path.close();
        vgrad(c, 0.70f, 0.535f, new int[]{mix(sh, 0xff000000, 0.45f), mix(sh, 0xff000000, 0.2f)}, new float[]{0, 1});
        // Tailgate shut lines up to the lamps and beside the glass.
        for (int s = -1; s <= 1; s += 2) { path.reset(); rM(s * 0.60f, 0.505f); rQ(s * 0.62f, 0.70f, s * 0.60f, 0.865f); rM(s * 0.66f, 0.955f); rQ(s * 0.70f, 1.10f, s * 0.60f, ROOF - 0.08f); stroke(c, alpha(sh, 0.75f), 0.008f); }
        // Crease linking the lamps.
        path.reset(); rM(-0.42f, 0.86f); rQ(0, 0.87f, 0.42f, 0.86f); stroke(c, alpha(0xffffff, 0.3f), 0.012f);
        // Badge.
        oval(0, 0.78f, 0.075f, 0.047f, 0); stroke(c, 0xffd8dce4, 0.012f);
        path.reset(); rM(-0.02f, 0.755f); rL(-0.035f, 0.805f); rM(0.035f, 0.755f); rL(0.02f, 0.805f); rM(-0.03f, 0.78f); rL(0.03f, 0.78f); stroke(c, 0xffd8dce4, 0.010f);
        // Tail lamps: smoked lens, chrome-ish rim, LED chevron (the mask lights the whole lens and the chevron brightest).
        for (int s = -1; s <= 1; s += 2) {
            lampPath(s);
            vgrad(c, 0.96f, 0.775f, new int[]{0xff5a0c18, 0xff2a040a, 0xff40060f}, new float[]{0, 0.6f, 1});
            solid(m, 0x6e000000);
            stroke(c, alpha(0xffffff, 0.28f), 0.006f);
            path.reset(); rM(s * 0.89f, 0.935f); rQ(s * 0.62f, 0.93f, s * 0.42f, 0.888f); rQ(s * 0.60f, 0.865f, s * 0.88f, 0.81f);
            stroke(c, 0xff7a1422, 0.016f); stroke(m, 0xff000000, 0.022f);
            path.reset(); rM(s * 0.86f, 0.895f); rQ(s * 0.72f, 0.89f, s * 0.60f, 0.885f); stroke(m, 0xc0000000, 0.012f);
        }
        // Hatch glass, black frame, a soft reflection.
        path.reset();
        rM(-0.64f, 1.02f); rL(0.64f, 1.02f); rQ(0.67f, 1.02f, 0.655f, 1.06f); rL(0.52f, 1.315f); rL(-0.52f, 1.315f); rL(-0.655f, 1.06f); rQ(-0.67f, 1.02f, -0.64f, 1.02f); path.close();
        stroke(c, 0xff07080c, 0.05f);
        vgrad(c, 1.315f, 1.02f, new int[]{0xff2b2f4d, 0xff141833, 0xff0a0c18}, new float[]{0, 0.5f, 1});
        path.reset(); rM(-0.36f, 1.30f); rL(-0.14f, 1.30f); rL(-0.34f, 1.04f); rL(-0.50f, 1.04f); path.close(); solid(c, alpha(0xffffff, 0.07f));
        path.reset(); rM(0.0f, 1.30f); rL(0.08f, 1.30f); rL(-0.12f, 1.04f); rL(-0.20f, 1.04f); path.close(); solid(c, alpha(0xffffff, 0.05f));
        // Spoiler over the glass, the stop lamp in its lip.
        path.reset(); rM(-0.60f, ROOF + 0.01f); rL(0.60f, ROOF + 0.01f); rQ(0.62f, 1.36f, 0.56f, 1.335f); rL(-0.56f, 1.335f); rQ(-0.62f, 1.36f, -0.60f, ROOF + 0.01f); path.close();
        vgrad(c, ROOF + 0.01f, 1.335f, new int[]{hi, b, sh}, new float[]{0, 0.5f, 1});
        path.reset(); rM(-0.56f, 1.337f); rL(0.56f, 1.337f); stroke(c, 0xff06060a, 0.014f);
        path.reset(); rM(-0.13f, 1.341f); rL(0.13f, 1.341f); stroke(c, 0xff3a0710, 0.016f); stroke(m, 0xff000000, 0.018f);
        // Synthwave rim: warm light along the top, cool neon from the road on the bumper's lower edge.
        path.reset(); rM(-0.86f, BELT + 0.02f); rQ(-0.72f, 1.22f, -0.61f, ROOF - 0.03f); rQ(-0.59f, ROOF + 0.01f, -0.52f, ROOF + 0.01f); rL(0.52f, ROOF + 0.01f);
        rQ(0.59f, ROOF + 0.01f, 0.61f, ROOF - 0.03f); rQ(0.72f, 1.22f, 0.86f, BELT + 0.02f); stroke(c, 0x88ff8ad8, 0.010f);
        path.reset(); rM(-0.84f, 0.30f); rQ(-0.80f, 0.205f, -0.62f, 0.20f); rL(0.62f, 0.20f); rQ(0.80f, 0.205f, 0.84f, 0.30f); stroke(c, 0x7039e6ff, 0.008f);
    }
    private void lampPath(int s) {
        path.reset();
        rM(s * HW, 0.775f); rL(s * HW, 0.95f); rQ(s * 0.70f, 0.955f, s * 0.43f, 0.905f); rQ(s * 0.37f, 0.885f, s * 0.41f, 0.87f);
        rQ(s * 0.62f, 0.845f, s * HW, 0.775f); path.close();
    }
    private void oval(float cx, float cy, float rx, float ry, float dz) {
        path.reset();
        for (int i = 0; i < 20; i++) {
            double t = Math.PI * 2 * i / 20;
            float x = cx + (float) Math.cos(t) * rx, y = cy + (float) Math.sin(t) * ry;
            if (i == 0) M(x, y, rz(x, y) + dz); else L(x, y, rz(x, y) + dz);
        }
        path.close();
    }
}
