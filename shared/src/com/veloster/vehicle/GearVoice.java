// SPDX-License-Identifier: GPL-3.0-only
package com.veloster.vehicle;

/** 기어 음성 (owner 2027-01-02, issue 17; gear_voice, off by default): says P, R, N or D once when the lever comes to rest there. The gears
 *  in D and the manual gate (M) are all D. Fed the lever as the screens show it (Telemetry.selector), sent anyway: nothing is asked for.
 *  - The first value, and the first after more than FAST_STALE_MS without one, is only noted: silent.
 *  - A place counts after SETTLE_MS of values there. P to D passes R and N in 77 to 168 ms each in the owner's recordings.
 *  - A place left before it could be said (another sound on) is dropped, so is one LATE_MS old: never a queue.
 *  - A manual has no lever (selector() gives -1), and before it is told from a DCT its frozen P never changes: silent.
 *  Pure Java, main thread (CarEngine.onMain). */
final class GearVoice {
    static final long SETTLE_MS = 600, LATE_MS = 1000;
    static final String PLACES = "PRND";
    public static volatile boolean on;

    private int at = -1, cand = -1, due = -1;
    private long seen = Long.MIN_VALUE / 2, since, until;

    /** place: 0 P, 1 R, 2 N, 3 D, 4 M, below 0 none now; came: when that value came in. */
    void feed(int place, long came, long now) {
        if (due >= 0 && now >= until) due = -1;
        if (place < 0 || came == seen) return;
        if (place > 3) place = 3;
        boolean cut = Math.abs(came - seen) > Telemetry.FAST_STALE_MS; seen = came;
        if (cut) { at = cand = place; due = -1; return; }
        if (place != cand) { cand = place; since = came; due = -1; }
        if (cand != at && came - since >= SETTLE_MS) { at = cand; if (on) { due = at; until = now + LATE_MS; } }
    }
    void feed(Telemetry.Sample[] s, VehicleProfile p, long now) {
        Telemetry.Sample l = s[Telemetry.GEAR_SELECTOR], g = s[8];
        feed(l.valid ? Telemetry.selector(l.value, g.valid ? g.value : Float.NaN, p) : -1, now - l.age(now), now);
    }
    /** The place to say now, its index in PLACES, or -1; said() once it sounds. */
    int due() { return due; }
    void said() { due = -1; }
}
