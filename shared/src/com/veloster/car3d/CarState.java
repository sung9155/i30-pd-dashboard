package com.veloster.car3d;

import com.veloster.neondrive.DriveSignals;

/**
 * What the 3D car shows, from Neon Drive's passive signals (DriveSignals) plus the screen's test buttons: lamp
 * brightness per lamp group (the numbers scripts/car3d_model.py writes), the front wheels' steer angle and the
 * wheels' roll. No Android: host-tested.
 *
 * Signals (DriveSignals, read-only hscand records): turn lamps follow the real lamp output while it is seen blinking
 * (CGW1 lamp bits), otherwise a stalk / hazard switch blinks on a 0.75 s timer; headlamps = light switch at
 * headlamps or the low beam on (auto); tail lamps = DriveSignals.lamps; stop lamps = brake switch; reversing lamps =
 * the rear camera view up (reverse, inferred); steering = SAS11 wheel angle.
 *
 * Doors, bonnet, hatch and mirror fold (from upstream 734ea5f): test buttons only. DriveSignals carries no door, bonnet,
 * tailgate or mirror state on the PD yet; when one is decoded and seen on the car it joins update() beside the test bits.
 * The i30 has four doors (one test button swings both rear doors) and its model has no engine bay; on the Veloster that
 * button swings its one rear door.
 */
public final class CarState {
    /** Lamp groups (vertex attribute of the mesh). */
    public static final int NONE = 0, HEAD = 1, POSITION = 2, TAIL = 3, STOP = 4, TURN_L = 5, TURN_R = 6, REVERSE = 7, GROUPS = 9;
    /** Test buttons (bit mask). */
    public static final int TEST_LEFT = 1, TEST_RIGHT = 2, TEST_HAZARD = 4, TEST_TAIL = 8, TEST_HEAD = 16, TEST_STOP = 32,
        TEST_REVERSE = 64, TEST_STEER = 128,
        TEST_DOOR_FL = 256, TEST_DOOR_FR = 512, TEST_DOORS_REAR = 1024, TEST_BONNET = 2048, TEST_HATCH = 4096, TEST_MIRRORS = 8192;
    /** Hinged parts (CarModel.DOOR_FL .. MIRROR_R) and how each opens: the axis through its hinge point (right-handed, the
     *  model's axes: +X the car's left, +Y up, +Z forward) and how far, degrees. Doors swing out about a vertical axis at
     *  their front edge, the bonnet lifts at its rear edge, the hatch at the roof, the mirrors fold back against the doors. */
    public static final int OPENINGS = CarModel.HINGES;
    public static final float[][] HINGE_AXIS = {{0, -1, 0}, {0, 1, 0}, {0, -1, 0}, {0, 1, 0}, {-1, 0, 0}, {1, 0, 0}, {0, 1, 0}, {0, -1, 0}};
    public static final float[] HINGE_DEG = {62, 62, 60, 60, 52, 72, 68, 68};
    /** The part each hinged part is mounted on (-1: the body): the mirrors sit on the front doors and swing with them. */
    public static final int[] HINGE_PARENT = {-1, -1, -1, -1, -1, -1, CarModel.DOOR_FL, CarModel.DOOR_FR};
    /** Seconds a door / bonnet / hatch takes to open or close; the mirrors fold a little faster. */
    public static final float OPEN_S = 0.9f, FOLD_S = 0.6f;
    /** Steering wheel degrees per road-wheel degree: an estimate for the i30 PD (about 13:1 is typical), not measured. */
    public static final float STEER_RATIO = 13f;
    /** Front wheel lock, degrees. */
    public static final float MAX_WHEEL_DEG = 38f;
    /** The owner's i30 PD tyre, 225/40 R18: 0.2286 + 0.090 = 0.319 m (the model's i30 N tyre is drawn a little larger). */
    public static final float TYRE_RADIUS_M = 0.319f;
    /** The tyre of the car shown (CarKind.tyreRadius). */
    public float tyreRadius = TYRE_RADIUS_M;
    /** Self-timed blink when only the switch is known (about 80 per minute). */
    public static final long BLINK_PERIOD_MS = 750, BLINK_ON_MS = 400;

    /** Lamp brightness 0..1 by group (smoothed, what the renderer uses). */
    public final float[] glow = new float[GROUPS];
    private final float[] target = new float[GROUPS];
    /** Road-wheel steer angle, degrees, positive = the wheels point left (rotation about +Y). */
    public float wheelDeg;
    /** Accumulated wheel roll of the drawn wheel mesh, degrees (positive = rolling forward); capped at ROLL_CAP_DPS. */
    public float rollDeg;
    /** Metres driven (the 야간 도로 lane marks scroll by it), wrapped at 1 km. */
    public float distanceM;
    /** Motion blur over the rims, 0..1: at ~30 frames a second a fast wheel would strobe (look still or backwards). */
    public float blur;
    /** Real wheel speed (deg/s) where the blur starts and where it is full (about 9 and 25 km/h). */
    public static final float BLUR_FROM_DPS = 450f, BLUR_FULL_DPS = 1250f;
    /** The drawn mesh never turns faster than this, so the spokes under the blur still read as rolling forwards. */
    public static final float ROLL_CAP_DPS = 600f;
    /** How far each hinged part is open, 0 (shut) .. 1, moving at a steady pace (the renderer eases it). */
    public final float[] open = new float[OPENINGS];
    private final boolean[] openTarget = new boolean[OPENINGS];
    /** 크루즈 · 차로 on the road backdrops, eased 0..1: the own lane's floor, its two lines whole, their colour from white to the accent. */
    public final float[] lane = new float[3];
    private final float[] laneTo = new float[3];
    /** Shown values. */
    public boolean live, left, right, leftActive, rightActive, hazard, tail, head, stop, reverse;
    /** Steering wheel degrees (positive = right) and km/h; NaN when unknown. */
    public float steerDeg = Float.NaN, speedKmh = Float.NaN;
    private long last = Long.MIN_VALUE, testStart = Long.MIN_VALUE;
    /** Body on its springs: pitch (deg, positive = nose down) and roll (deg, positive = left side up), wheels stay put. */
    public float pitchDeg, rollBodyDeg;
    private float pitchVel, rollVel, pitchTo, rollTo;   // spring speed; where the G puts the body (the spring's targets)
    /** G driving the body this frame (longitudinal: + accelerating, - braking; lateral: + = cornering left), 0 when unknown. */
    public float longG, latG;
    /** Flip if the car's lateral G sensor turns out to read + in right-hand bends (sign unverified on the car). */
    public static final float LAT_SIGN = 1f;
    /** Flip if the longitudinal value turns out reversed. Upstream set -1 (2026-12-10) for the Veloster N, whose value comes
     *  from the OEM G-force listener (Telemetry.gforce, already negated there). The i30 PD reads ESP12 LONG_ACCEL from hscan
     *  instead, and that reads + accelerating: the 10-min drive capture of 2026-10-29 tracks the speed change at r = 0.91
     *  (speed rising +0.20 g, falling -0.18 g on average). So 1 here; the body is still unverified in the car. */
    public static final float LONG_SIGN = 1f;
    /** Body angle per g (exaggerated a little so it reads on screen) and limits; a 1.6 Hz spring, damping 0.45. */
    public static final float PITCH_PER_G = 4.5f, ROLL_PER_G = 4.0f, MAX_PITCH = 3.5f, MAX_ROLL = 3.5f, WHEELBASE_M = 2.650f;
    private static final float OMEGA = 10f, ZETA = 0.45f;

    private int lastTests;

    /** Advance to `now` (ms, monotonic) from a snapshot (null = no car data) and the test buttons; no G sensor. */
    public void update(DriveSignals.Snapshot s, int tests, long now) { update(s, Float.NaN, Float.NaN, tests, now); }

    /**
     * Advance with the car's G sensor too (the dashboard's Telemetry longitudinal value, sign fixed by LONG_SIGN, and lateral;
     * NaN = unknown): the body pitches and rolls with it.
     */
    public void update(DriveSignals.Snapshot s, float gLong, float gLat, int tests, long now) {
        float dt = last == Long.MIN_VALUE ? 0 : Math.max(0, Math.min(0.25f, (now - last) / 1000f));
        last = now;
        if ((tests & TEST_STEER) != 0 && (lastTests & TEST_STEER) == 0) testStart = now;
        lastTests = tests;
        live = s != null && s.live;
        boolean timer = (now % BLINK_PERIOD_MS) < BLINK_ON_MS;

        hazard = (tests & TEST_HAZARD) != 0 || live && s.hazardSwitch;
        leftActive = hazard || (tests & TEST_LEFT) != 0 || live && s.leftActive;
        rightActive = hazard || (tests & TEST_RIGHT) != 0 || live && s.rightActive;
        boolean testBlink = (tests & (TEST_LEFT | TEST_RIGHT | TEST_HAZARD)) != 0;
        if (live && s.lampPhaseLive && !testBlink) { left = s.leftLit; right = s.rightLit; }   // the real lamp phase
        else { left = leftActive && timer; right = rightActive && timer; }

        head = (tests & TEST_HEAD) != 0 || live && (s.lightSwitch == 2 || s.lowBeam);
        tail = head || (tests & TEST_TAIL) != 0 || live && s.lamps;
        stop = (tests & TEST_STOP) != 0 || live && s.brake == 1;
        reverse = (tests & TEST_REVERSE) != 0 || live && s.gear == DriveSignals.GEAR_R;

        float speed = live && !Float.isNaN(s.speedKmh) ? s.speedKmh : 0f;
        float steer = live ? s.steerDeg : Float.NaN;
        if ((tests & TEST_STEER) != 0) {   // a slow lock-to-lock sweep while the speed swings 5..60 km/h (shows the blur)
            double t = (now - testStart) / 1000.0;
            steer = (float) (Math.sin(t * Math.PI / 3.0) * 420.0);
            speed = Math.max(speed, (float) (32.5 - 27.5 * Math.cos(t * Math.PI / 5.0)));
        }
        if (Float.isInfinite(steer)) steer = Float.NaN;   // from upstream a324c370: no wheel thrown to the lock
        steerDeg = steer; speedKmh = live || (tests & TEST_STEER) != 0 ? speed : Float.NaN;

        target[NONE] = 0;
        target[HEAD] = head ? 1f : 0f;
        target[POSITION] = tail ? 0.85f : 0f;
        target[TAIL] = stop ? 1f : tail ? 0.45f : 0f;
        target[STOP] = stop ? 1f : 0f;
        target[TURN_L] = left ? 1f : 0f;
        target[TURN_R] = right ? 1f : 0f;
        target[REVERSE] = reverse ? 1f : 0f;
        target[8] = 0;
        for (int g = 0; g < GROUPS; g++) {
            float tau = target[g] > glow[g] ? 0.04f : 0.10f;   // quick on, a bulb's short afterglow off
            glow[g] = dt <= 0 ? target[g] : glow[g] + (target[g] - glow[g]) * Math.min(1f, dt / tau);
        }

        laneTo[0] = live && s.cruise ? 1f : 0f; laneTo[1] = live && s.laneBoth ? 1f : 0f;
        if (laneTo[1] > 0 || lane[1] == 0) laneTo[2] = laneTo[1] > 0 && s.laneAssist ? 1f : 0f;   // fading out they keep their colour
        for (int i = 0; i < 3; i++) { lane[i] += (laneTo[i] - lane[i]) * (dt <= 0 ? 1f : Math.min(1f, dt * 8f)); if (Math.abs(laneTo[i] - lane[i]) < 0.01f) lane[i] = laneTo[i]; }

        float want = Float.isNaN(steer) ? 0f : clamp(-steer / STEER_RATIO, -MAX_WHEEL_DEG, MAX_WHEEL_DEG);
        wheelDeg = dt <= 0 ? want : wheelDeg + (want - wheelDeg) * Math.min(1f, dt / 0.08f);
        float dps = (float) Math.toDegrees(speed / 3.6f / tyreRadius);
        float drawn = Math.min(dps, ROLL_CAP_DPS) * (reverse ? -1f : 1f);
        rollDeg = (float) ((rollDeg + drawn * dt) % 360.0);
        distanceM = (distanceM + speed / 3.6f * (reverse ? -1f : 1f) * dt + 1000f) % 1000f;
        float b = clamp((dps - BLUR_FROM_DPS) / (BLUR_FULL_DPS - BLUR_FROM_DPS), 0f, 1f);
        blur = b * b * (3 - 2 * b);
        suspension(gLong, gLat, dt);   // the body follows the G sensor only (test buttons never tilt it)
        int shown = tests;   // the car's own door switches open the same parts as the test buttons (from upstream 2bcdd287)
        if (live) shown |= (s.driverOpen ? TEST_DOOR_FL : 0) | (s.passengerOpen ? TEST_DOOR_FR : 0) | (s.bonnetOpen ? TEST_BONNET : 0) | (s.hatchOpen ? TEST_HATCH : 0);
        openTarget[CarModel.DOOR_FL] = (shown & TEST_DOOR_FL) != 0;
        openTarget[CarModel.DOOR_FR] = (shown & TEST_DOOR_FR) != 0;
        openTarget[CarModel.DOOR_RL] = openTarget[CarModel.DOOR_RR] = (tests & TEST_DOORS_REAR) != 0;   // one button for both rear doors
        openTarget[CarModel.BONNET] = (shown & TEST_BONNET) != 0;
        openTarget[CarModel.HATCH] = (shown & TEST_HATCH) != 0;
        openTarget[CarModel.MIRROR_L] = openTarget[CarModel.MIRROR_R] = (tests & TEST_MIRRORS) != 0;
        for (int h = 0; h < OPENINGS; h++) {
            float step = dt / (h >= CarModel.MIRROR_L ? FOLD_S : OPEN_S), to = openTarget[h] ? 1f : 0f;
            open[h] = dt <= 0 ? to : open[h] < to ? Math.min(to, open[h] + step) : Math.max(to, open[h] - step);
        }
    }

    /** The swing of hinged part h this frame, degrees about HINGE_AXIS[h]: open eased in and out (smoothstep). */
    public float hingeDeg(int h) { float o = open[h]; return HINGE_DEG[h] * o * o * (3 - 2 * o); }

    private void suspension(float gLong, float gLat, float dt) {
        longG = clamp(Float.isNaN(gLong) ? 0f : gLong * LONG_SIGN, -1.5f, 1.5f);
        latG = clamp(Float.isNaN(gLat) ? 0f : gLat * LAT_SIGN, -1.5f, 1.5f);
        float pt = pitchTo = clamp(-longG * PITCH_PER_G, -MAX_PITCH, MAX_PITCH);   // braking: nose down
        float rt = rollTo = clamp(latG * ROLL_PER_G, -MAX_ROLL, MAX_ROLL);        // turning left leans the body right: left side up
        // Damped spring in 10 ms steps (stable even at the 5 Hz idle tick).
        for (float left = dt; left > 1e-4f; left -= 0.01f) {
            float h = Math.min(0.01f, left);
            pitchVel += (OMEGA * OMEGA * (pt - pitchDeg) - 2 * ZETA * OMEGA * pitchVel) * h; pitchDeg += pitchVel * h;
            rollVel += (OMEGA * OMEGA * (rt - rollBodyDeg) - 2 * ZETA * OMEGA * rollVel) * h; rollBodyDeg += rollVel * h;
        }
        if (dt <= 0) { pitchDeg = pt; rollBodyDeg = rt; pitchVel = rollVel = 0; }
    }

    /** Anything still moving on screen (blinking, fading, rolling, steering) - the view keeps drawing frames. */
    public boolean animating() {
        if (leftActive || rightActive || Math.abs(speedKmh) > 0.1f) return true;
        for (int h = 0; h < OPENINGS; h++) if (open[h] != (openTarget[h] ? 1f : 0f)) return true;
        if (Math.abs(pitchVel) > 0.02f || Math.abs(rollVel) > 0.02f || Math.abs(pitchTo - pitchDeg) > 0.01f || Math.abs(rollTo - rollBodyDeg) > 0.01f) return true;   // the body not at rest yet (a steady G, parked on a slope, is rest)
        for (int g = 0; g < GROUPS; g++) if (Math.abs(glow[g] - target[g]) > 0.002f) return true;
        for (int i = 0; i < 3; i++) if (lane[i] != laneTo[i]) return true;
        float want = Float.isNaN(steerDeg) ? 0f : clamp(-steerDeg / STEER_RATIO, -MAX_WHEEL_DEG, MAX_WHEEL_DEG);
        return Math.abs(want - wheelDeg) > 0.01f;
    }

    static float clamp(float v, float lo, float hi) { return v < lo ? lo : v > hi ? hi : v; }
}
