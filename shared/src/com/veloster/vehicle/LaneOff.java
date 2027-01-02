// SPDX-License-Identifier: GPL-3.0-only
package com.veloster.vehicle;

/** 차로 보조 해제음 (owner 12-30): rings once when the car itself let go of the lane assist, off by default, i30 PD only (CruiseLane).
 *  Judged from LKAS11's LdwsSysState with the turn signals and the driver's steering torque, all sent anyway. What the owner's drives
 *  show (i30pd_port/SIGNALS.md): 3 = assisting; the state leaves 3 first and ActToi follows about 1.6 s later, so the state is what is told.
 *  - 3 → 1: too slow. 3 → 2, 5, 6: the lane lost (not in a drive yet without a turn signal; the meaning is a guess). Both ring.
 *  - 3 → 4: the lanes are seen, the assist gone. With the driver turning the wheel hard it is theirs: silent. Nobody doing anything
 *    (no signal, no force): the car's, by exclusion. It rings, and the log says "gone", for the next drive to settle.
 *  - → 0 (seen as switched off, not settled), no value, another state, a turn signal shortly before or while waiting: silent.
 *  - ActToi alone going 0 in 3 is no release: it comes back in a second or so, again and again on a straight.
 *  Pure Java, engine thread (CruiseLane.tick, under Telemetry's lock). */
final class LaneOff {
    /** This long assisting before a release counts: a lane caught for a moment is not told when it goes again. */
    static final long ARM_MS = 3000;
    /** The release must stand this long: a blink of the lane or the switch passing through is silent, and it still rings a good second
     *  before the last steering fades out. */
    static final long CONFIRM_MS = 500;
    /** Not again within this. */
    static final long GAP_MS = 10000;
    /** A turn signal this long before the release makes it a lane change (three blinks end before the line is crossed). */
    static final long TURN_MS = 3000;
    /** The driver's torque, N·m, that is a hand turning the wheel (2.4 and more at their releases, up to 0.6 at the car's), within FORCE_MS. */
    static final float FORCE = 1.5f;
    static final long FORCE_MS = 400;
    static final long NEVER = Long.MIN_VALUE / 2;

    private long acted, last = NEVER, pendingAt = NEVER, rangAt = NEVER;
    private int was = -1;
    private String why;
    /** Releases to ring for, ever: one more = ring once. */
    int count;

    /** One tick. state: LdwsSysState, -1 no value; assist: ActToi. Returns what was decided now, for the log, or null. */
    String feed(int state, boolean assist, boolean turn, boolean force, long now) {
        long dt = Math.max(0, Math.min(500, now - last)); last = now;
        int from = was; was = state;
        if (state == 3) {
            if (pendingAt != NEVER) { pendingAt = NEVER; return "back"; }   // still armed
            if (assist) acted += dt;
            return null;
        }
        if (pendingAt == NEVER) {
            boolean armed = from == 3 && acted >= ARM_MS;
            if (!armed) { acted = 0; return null; }
            String no = quiet(state, turn); if (no == null && state == 4 && force) no = "driver";
            if (no != null) { acted = 0; return no; }
            pendingAt = now; why = state == 1 ? "slow" : state == 4 ? "gone" : "lost"; return null;
        }
        String no = quiet(state, turn);
        if (no == null && now - pendingAt < CONFIRM_MS) return null;
        pendingAt = NEVER; acted = 0;
        if (no != null) return no;
        if (now - rangAt < GAP_MS) return why + " again";
        rangAt = now; count++; return why + " ring";
    }
    private static String quiet(int state, boolean turn) {
        return state < 0 ? "novalue" : state == 0 ? "switch?" : state != 1 && state != 2 && (state < 4 || state > 6) ? "state" : turn ? "turn" : null;
    }

    // ---- 풀림 표시 (owner 2027-01-02): the two lines beside the page for LINE_MS at a release that rings, and 꺼짐 in the top bar's mark
    // from any release told (one within GAP_MS too, without the lines) until the car steers again, stands still, is not heard, or
    // state 0. Whether the sound is on has no say here, and nothing here has a say in feed's count.
    static final long LINE_IN_MS = 200, LINE_MS = 2500, LINE_OUT_MS = 800;
    /** 꺼짐 is to be seen; when the lines began; what ended 꺼짐 last, for the log. */
    boolean left; long lineAt = NEVER; String ended = "";
    /** After feed, with what it said. Steering again is ActToi in 3: in the other states the bit is the last steering fading out. */
    void mark(String said, int state, boolean assist, boolean stopped, long now) {
        String end = state < 0 ? "novalue" : state == 0 ? "switch?" : stopped ? "stopped" : state == 3 && assist ? "assist" : null;
        if (end != null) { if (left) ended = end; left = false; return; }
        boolean ring = said != null && said.endsWith(" ring");
        if (ring || said != null && said.endsWith(" again")) left = true;
        if (ring) lineAt = now;
    }
    /** How bright the lines that began at `at` are now, 0..1: 0.2 s in, 1.5 s as they are, 0.8 s out. */
    static float line(long at, long now) {
        long t = now - at; return t < 0 || t >= LINE_MS ? 0 : Math.min(1, Math.min((t + 1f) / LINE_IN_MS, (LINE_MS - t) / (float) LINE_OUT_MS));
    }

    /** The choice: 0 off, else NAMES' place + 1; the volume in percent (lane_off_vol). */
    public static volatile int sound = 0, vol = 100;
    /** 음악 유지 (lane_off_beside), a trial, off by default: mixed beside the music (ShiftBeep's own channel, as 카세트's sounds) rather
     *  than on the alarm path, which the head unit may turn the music down for. Such a channel was not always heard in the car
     *  (EngineSound's places), and a chime not heard is worse than music turned down. */
    public static volatile boolean beside = false;
    static final int VOL_DEFAULT = 100, VOL_MAX = 200, VOL_STEP = 20;
    static final String[] NAMES = {"둥근 두 음", "짧게 툭", "깊은 여운", "툭 스르르"};
    /** Their places in Chimes.SOUNDS: FIRST + k. */
    static final int FIRST = 8;
    /** Saved (lane_off_sound): 0 off, SAVED + the choice. 1..5 were the five sounds of test-1230a and b, gone: on, with the first one,
     *  whenever such a value is read, so also from an old 설정 백업. */
    static final int SAVED = 10;
    static int saved(int choice) { return choice == 0 ? 0 : SAVED + choice; }
    static int cleanSound(int v) { return v >= 1 && v <= 5 ? 1 : v > SAVED && v <= SAVED + NAMES.length ? v - SAVED : 0; }
    static int cleanVol(int v) { return Math.max(VOL_STEP, Math.min(VOL_MAX, v)); }

    // ---- main thread: a release rings within LATE_MS or not at all (a sound still playing, the screen off)
    static final long LATE_MS = 1500;
    private static int told; private static long dueUntil = NEVER;
    /** True while the release counted in the engine's state waits to be rung. */
    static boolean due(int count, long now) {
        if (count != told) { told = count; dueUntil = count > 0 && sound > 0 ? now + LATE_MS : NEVER; no = "?"; if (count > 0 && sound == 0) out = "option off"; }
        boolean due = sound > 0 && now < dueUntil;
        if (!due && dueUntil != NEVER) { dueUntil = NEVER; out = "not rung: " + no; }
        return due;
    }
    static void rang(String how) { dueUntil = NEVER; out = "rung " + how; }
    /** no: what is in the way of the due one now; out: what became of it, for scc_lane.log ("| snd "), taken once. Main thread. */
    static String no, out;
    static String out() { String s = out; out = null; return s; }
}
