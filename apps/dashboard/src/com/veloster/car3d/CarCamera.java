package com.veloster.car3d;

/** from upstream af19dfe3. Time-based tracking shots in model space (+X left, +Z forward). Each rail has its own
 * camera position, look target and vertical FOV. Cut between rails instead of crossing the car.
 * i30 N mesh: the front wheel sits 0.1 m further forward than the Veloster's (pivot 0.767, 0.337, 1.263), its rail with it; the
 * driver's eye 0.17 m further forward, in front of the i30 N's seat back (z -0.3 .. -0.2, up to 1.24 m). */
public final class CarCamera {
    public static final int WHEEL = 1, DRIVER = 2;
    // Give the interior and the wider, high-angle shot more time than the wheel detail.
    public static final int[] CUTS = {0, 5600, 9600, 16000, 21600, 26600, 33600};
    public static final String[] LABELS = {"전면 추적", "앞바퀴", "운전석", "후면 추적", "사이드", "오버헤드"};
    static final float[][] RAILS = {
        { 2.4f,1.21f,5.75f, 0,.58f,0,36,   4.85f,.88f,3.15f, 0,.54f,.05f,36 },
        { 2.46f,.35f,2.52f, .77f,.37f,1.26f,37,   2.32f,.19f,.37f, .78f,.44f,1.34f,39 },
        { .37f,1.16f,-.08f, .42f,.94f,1.00f,63,   .39f,1.18f,-.03f, .17f,.96f,1.05f,60 },
        { -3.9f,1.1f,-4.9f, 0,.59f,-.25f,36,   .45f,1.65f,-5.65f, 0,.62f,-.4f,35 },
        { -5.1f,.80f,-2.35f, 0,.58f,-.14f,36,   -5.35f,1.50f,1.47f, 0,.6f,.06f,36 },
        { 3.20f,9.1f,-4.7f, 0,.42f,.28f,43,    5.35f,6.25f,2.6f, 0,.45f,.14f,41 }
    };
    /** The Veloster N's (upstream's own): its wheel and its driver sit further back; the wide shots are the same. */
    static final float[][] RAILS_JS = {
        RAILS[0],
        { 2.46f,.35f,2.42f, .73f,.39f,1.16f,37,   2.32f,.19f,.27f, .78f,.46f,1.24f,39 },
        { .37f,1.16f,-.25f, .42f,.94f,1.00f,63,   .39f,1.18f,-.20f, .17f,.96f,1.05f,60 },
        RAILS[3], RAILS[4], RAILS[5]
    };
    /** The shown car's rails (CarKind.rails). */
    float[][] rails = RAILS;
    public final float[] pose = new float[7];
    public int shot = -1;
    private long start, last;
    private float lean;

    public void reset() { shot = -1; lean = 0; }

    /** The hand camera's vertical fov, degrees: the car's own screen, and a phone's: there the car is a quarter larger, and
     *  turned any way it still fits an upright screen at the usual distance (Car3DTest). */
    public static final float HAND = 36, HAND_PHONE = 29;
    /** A view's vertical fov on a screen this wide for its height: on one narrower than the car's 5 : 3 (the phone upright)
     *  it keeps that view's width instead. */
    public static float fov(float f, float aspect) {
        return aspect >= 1.66f ? f : (float) Math.toDegrees(2 * Math.atan(Math.tan(Math.toRadians(f / 2)) * (5f / 3) / aspect));
    }

    /** A small deadband avoids repeated starts in slow traffic. Invalid speed stops the tour. */
    public boolean update(boolean enabled, float speed, float lateralG, long time) {
        if (!enabled || !(speed >= (shot < 0 ? 4f : 1f)) || Float.isInfinite(speed)) {
            reset(); return false;
        }
        if (shot < 0 || time < start) start = last = time;
        float dt = Math.min(0.25f, (time - last) * .001f);
        last = time;
        float target = Float.isNaN(lateralG) ? 0 : Math.min(1, Math.max(-1, lateralG));
        lean += (target - lean) * (1f - (float)Math.exp(-dt * 3));
        int elapsed = (int)((time - start) % CUTS[RAILS.length]);
        shot = 0;
        while (elapsed >= CUTS[shot + 1]) shot++;
        float t = (elapsed - CUTS[shot]) / (float)(CUTS[shot+1] - CUTS[shot]);
        t = t * t * (3f - 2f * t);
        float[] rail = rails[shot];
        for (int i = 0; i < pose.length; i++) pose[i] = rail[i] + (rail[i + 7] - rail[i]) * t;
        // Small, damped lateral drift in bends, bounded separately for the cabin and exterior.
        if (shot == DRIVER) { pose[0] += .022f * lean; pose[3] -= .065f * lean; }
        else if (shot != WHEEL) { pose[0] += .22f * lean; pose[3] -= .1f * lean; }
        return true;
    }
}
