// SPDX-License-Identifier: GPL-3.0-only
package com.veloster.vehicle;

/** 기어 음성 (owner 2027-01-02, issue 17; gear_voice_lang, off by default): says the place the lever comes to rest in, P R N D or the
 *  manual gate, once, in Korean or English; with 수동 단수 읽기 (gear_voice_gears, off by default) the gears in the manual gate too, never D's.
 *  Fed the lever and the gear as the screens show them, sent anyway: nothing is asked for.
 *  - The first value, and the first after more than FAST_STALE_MS without one, is only noted: silent.
 *  - A place counts after SETTLE_MS of values there. P to D passes R and N in 77 to 168 ms each in the owner's recordings.
 *  - A gear counts after GEAR_MS: in the recordings no two changes in the gate were under 0.98 s apart. The gear in when the gate is entered
 *    is not said (the word for the gate is), the next change is.
 *  - 8 comes only from a car that has it: Telemetry takes none on a PD, so nothing here asks which car it is.
 *  - What is over before it could be said (another sound on) is dropped, so is a word LATE_MS old: never a queue. Of quick shifts only the
 *    last is said, and not when it is the gear last said.
 *  - A manual has no lever (selector() gives -1), and before it is told from a DCT its frozen P never changes: silent.
 *  Pure Java, main thread (CarEngine.onMain). */
final class GearVoice {
    static final long SETTLE_MS = 600, GEAR_MS = 250, LATE_MS = 1000;
    /** What can be said, by due(): the places, then the gears. */
    static final String WORDS = "PRNDM12345678";
    static final int D = 3, M = 4, GEARS = 8;
    /** 끔 · 한국어 · 영어 (SettingsLayout.GEAR_LANGS). */
    static final int OFF = 0, KO = 1, EN = 2;
    public static volatile int lang;
    public static volatile boolean gears;
    /** The saved language: none yet is 영어 where test-0102a's switch (gear_voice, 피단 · 알단) was on. */
    static int lang(int saved, boolean was) { return saved < 0 ? was ? EN : OFF : saved > EN ? OFF : saved; }

    private int at = -1, cand = -1, due = -1;
    private long seen = Long.MIN_VALUE / 2, since, until;
    private int gAt, gCand, told;   // gears, 0 none; told: the one last said, or in when the gate was entered
    private long gSeen = Long.MIN_VALUE / 2, gSince;

    /** place: 0 P, 1 R, 2 N, 3 D, 4 M, below 0 none now; came: when that value came in. */
    void feed(int place, long came, long now) {
        if (due >= 0 && now >= until) { if (due > M) told = 0; due = -1; }
        if (place < 0 || came == seen) return;
        if (place > M) place = M;
        boolean cut = Math.abs(came - seen) > Telemetry.FAST_STALE_MS; seen = came;
        if (cut) { at = cand = place; due = -1; return; }
        if (place != cand) { cand = place; since = came; due = -1; }
        if (cand != at && came - since >= SETTLE_MS) { at = cand; if (lang != OFF) { due = at; until = now + LATE_MS; } }
    }
    /** After feed(). gear: 1 to GEARS, else none now (0 between two). Not in the gate, or the lever not heard of: only noted. */
    void gear(int gear, long came) {
        if (gear < 1 || gear > GEARS || came == gSeen) return;
        boolean cut = Math.abs(came - gSeen) > Telemetry.FAST_STALE_MS; gSeen = came;
        if (at != M || cand != M || cut || gAt == 0 || came - seen > Telemetry.FAST_STALE_MS) { gAt = gCand = told = gear; if (due > M) due = -1; return; }
        if (gear != gCand) { gCand = gear; gSince = came; if (due > M) due = -1; }
        if (gCand == gAt || came - gSince < GEAR_MS) return;
        gAt = gCand;
        if (lang == OFF || !gears) told = gAt;
        else if (gAt != told) { due = M + gAt; until = gSince + LATE_MS; }
    }
    void feed(Telemetry.Sample[] s, VehicleProfile p, long now) {
        Telemetry.Sample l = s[Telemetry.GEAR_SELECTOR], g = s[8];
        feed(l.valid ? Telemetry.selector(l.value, g.valid ? g.value : Float.NaN, p) : -1, now - l.age(now), now);
        gear(g.valid ? (int) g.value : 0, now - g.age(now));
    }
    /** What to say now, its index in WORDS, or -1; said() once it sounds. */
    int due() { return due; }
    void said() { if (due > M) told = due - M; due = -1; }
}
