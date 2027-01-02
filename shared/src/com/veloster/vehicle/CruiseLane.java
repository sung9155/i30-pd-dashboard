// SPDX-License-Identifier: GPL-3.0-only
package com.veloster.vehicle;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** 스마트 크루즈 작동 · 차로 인식 (owner 12-29), read only, i30 PD only (CarModel.cruiseLane): SCC12 (hscan 0x1a) and LKAS11 (0x15),
 *  frames the head unit is sent anyway. Nothing is asked and nothing is sent. Bits: opendbc hyundai_can.dbc, checked against the owner's
 *  car. The set speed, the gap step and the car ahead are in SCC11, which the PD's head unit is not sent: never shown, never guessed.
 *
 *  No value, not 꺼짐: all bytes 0 (a car without the unit sends that), the message counter standing still, or no frame, each for
 *  Telemetry.FAST_STALE_MS. A counter that moved is the only sign of life, so the three are one rule.
 *
 *  Every raw value of interest goes to FILE in the navi storage's i30dashboard folder when it changes, one line a change and the last
 *  two files kept, so the next drive settles what is open: one side only (5, 6), the driver's override, a fault, the standstill, the
 *  warnings. No speed, no place, no time but the clock's. Owned by Telemetry, under its lock. */
final class CruiseLane {
    /** cruise(): */
    static final int NONE = -1, OFF = 0, ON = 1;
    /** lane(), NONE too: 대기 (under about 60 km/h it does not look: not "no lane") · 못 찾음 · 양쪽 인식 · 보조 중. */
    static final int WAIT = 1, LOST = 2, BOTH = 3, ASSIST = 4;

    /** What the screens may draw, as bits (marks): 크루즈 작동, 양쪽 인식, 조향 보조 중 (SHOW: any of them), and DOTTED = the lane is
     *  looked for but not seen on both sides (대기 · 못 찾음), drawn only beside a working cruise. An unsettled value has no bit. */
    static final int CRUISING = 1, BOTH_SIDES = 2, STEERING = 4, SHOW = 7, DOTTED = 8;
    /** The top bar's own, never in marks(): the steering was let go by the car (LaneOff.left). */
    static final int LEFT = 16;
    static int marks(int cruise, int lane) {
        return (cruise == ON ? CRUISING : 0) | (lane == BOTH ? BOTH_SIDES : lane == ASSIST ? STEERING : lane == WAIT || lane == LOST ? DOTTED : 0);
    }

    static final String FILE = "scc_lane.log", OLD = "scc_lane.1.log";
    static final int MAX_B = 512 << 10;
    /** Lines waiting for the writer; past it (no writer) the oldest go. */
    static final int MAX_LINES = 400;
    /** SCC12 against both the engine's and the brakes' cruise bit: apart longer than this is no value. They start 3 frames apart. */
    static final long APART_MS = 1000;
    private static final long BLINK_MS = 1200;   // the bits blink with the lamps
    private static final long NEVER = Long.MIN_VALUE / 2;

    // SCC12
    private int sccCount = -1, mode, fail, stop, take, warn, dec, aebFail, aebState, aebAct;
    private long sccAt = NEVER;   // the counter last moved
    // LKAS11
    private int laneCount = -1, sys, toi, toiFault, sysWarn, left, right, fcw, fcwWarn;
    private long laneAt = NEVER;
    // EMS12, TCS13, CLU11, CGW1
    private int optLine, ldwsSwitch, act = -1, req = -1, brake, still, over, equip, aebEquip, button, main, limiter;
    private long actAt = NEVER, reqAt = NEVER, leftAt = NEVER, rightAt = NEVER, apartAt = NEVER;
    // MDPS11, CLU11: the driver's torque, last over LaneOff.FORCE at forceAt; 60 km/h or more (the speed itself is not kept)
    private float torque; private long forceAt = NEVER, stoodAt = NEVER; private int over60;
    /** 차로 보조 해제음: judged here once a tick, its decision a line in the log. */
    final LaneOff off = new LaneOff(); private String note = "";

    private long key = -1, dirtyAt = NEVER;
    private int saidCruise = NONE, saidLane = NONE;
    private final ArrayList<Long> times = new ArrayList<Long>();
    private final ArrayList<String> lines = new ArrayList<String>();

    /** One frame of the PD's slot. The frames of one block come with one time: a block is one line. */
    void feed(int slot, byte[] b, long now) {
        if (now != dirtyAt) flush();
        int count;
        switch (slot) {
            case 0x1a:   // SCC12 0x421: AliveCounterACC 56|4
                if (b.length != 8) return;
                if (zero(b)) { sccAt = NEVER; sccCount = -1; }
                else { count = b[7] & 15; if (sccCount >= 0 && count != sccCount) sccAt = now; sccCount = count; }
                dec = bits(b, 1, 1); warn = bits(b, 4, 2); fail = bits(b, 11, 2); mode = bits(b, 13, 2); stop = bits(b, 15, 1); take = bits(b, 35, 1);
                aebFail = bits(b, 50, 2); aebState = bits(b, 52, 2); aebAct = bits(b, 54, 1);
                boolean on = mode == 1, apart = now - actAt <= Telemetry.FAST_STALE_MS && now - reqAt <= Telemetry.FAST_STALE_MS && act == req && act >= 0 && (act == 1) != on;
                if (!apart) apartAt = NEVER; else if (apartAt == NEVER) apartAt = now;
                break;
            case 0x15:   // LKAS11 0x340: CF_Lkas_MsgCount 36|4
                if (b.length != 8) return;
                if (zero(b)) { laneAt = NEVER; laneCount = -1; }
                else { count = bits(b, 36, 4); if (laneCount >= 0 && count != laneCount) laneAt = now; laneCount = count; }
                sys = bits(b, 2, 4); sysWarn = bits(b, 6, 4); left = bits(b, 10, 2); right = bits(b, 12, 2); toi = bits(b, 27, 1); toiFault = bits(b, 28, 1);
                fcw = bits(b, 40, 3); fcwWarn = bits(b, 43, 2); optLine = bits(b, 59, 3);
                break;
            case 0x09:   // EMS12: ACC_ACT, BRAKE_ACT (1 released, 2 pressed)
                if (b.length != 8) return;
                act = bits(b, 30, 1); actAt = now; brake = bits(b, 32, 2); break;
            case 0x1b:   // TCS13: ACC_REQ, DriverOverride, StandStill, ACC_EQUIP, AEB_EQUIP; all 0 on a car that leaves it empty
                if (b.length != 8) return;
                req = zero(b) ? -1 : bits(b, 54, 1); reqAt = now; over = bits(b, 45, 2); still = bits(b, 47, 1); equip = bits(b, 52, 1); aebEquip = bits(b, 63, 1); break;
            case 0x02:   // CLU11: the wheel's cruise buttons while pressed (1 RES+, 2 SET-, 3 gap, 4 cancel), MAIN, the limiter's
                if (b.length != 4) return;
                button = bits(b, 0, 3); main = bits(b, 3, 1); limiter = bits(b, 4, 1); over60 = bits(b, 8, 9) >= 120 && bits(b, 8, 9) < 511 ? 1 : 0;
                stoodAt = bits(b, 6, 11) == 0 ? now : NEVER; break;   // the speed with its two decimal bits
            case 0x01:   // CGW1: the turn signals
                if (b.length != 8) return;
                if (bits(b, 19, 1) == 1) leftAt = now; if (bits(b, 62, 1) == 1) rightAt = now; break;
            case 0x17:   // MDPS11: CR_Mdps_DrvTq
                if (b.length != 8) return;
                int raw = bits(b, 11, 12); if (raw == 0xfff) return;
                torque = raw * 0.01f - 20.48f; if (Math.abs(torque) >= LaneOff.FORCE) forceAt = now; return;
            case 0x04:   // CLU13: the lane assist's switch by name (56|1), 0 in every drive so far
                if (b.length != 8) return;
                ldwsSwitch = bits(b, 56, 1); break;
            default: return;
        }
        long k = key(now); if (k != key) { key = k; dirtyAt = now; }
    }

    /** SCC12 ACCMode 1 = working, 0 = not. 2 (the driver's override) and 3 (a fault) were never seen on the car: no value, the log has them. */
    int cruise(long now) {
        if (!alive(sccAt, now) || apartAt != NEVER && now - apartAt > APART_MS) return NONE;
        return mode == 1 ? ON : mode == 0 ? OFF : NONE;
    }

    /** LKAS11 LdwsSysState. 1 is seen under about 60 km/h only. 2 as "on, no lane found" is a GUESS from when it comes (over 60, never with
     *  assist; opendbc does not name it). 3 and 4: both sides, the steering assist by its own bit. 5 and 6 (one side, left or right by opendbc
     *  only), 0 and the rest are not settled: no value, the log has them. */
    int lane(long now) {
        if (!alive(laneAt, now)) return NONE;
        return sys == 1 ? WAIT : sys == 2 ? LOST : sys == 3 || sys == 4 ? toi == 1 ? ASSIST : BOTH : NONE;
    }

    /** The engine's tick: a line too when a value ran out with no frame to say so. */
    void tick(long now) {
        if (now == dirtyAt) return;   // mid-block
        String said = off.feed(alive(laneAt, now) ? sys : -1, toi == 1, now - Math.max(leftAt, rightAt) <= LaneOff.TURN_MS, now - forceAt <= LaneOff.FORCE_MS, now);
        off.mark(said, alive(laneAt, now) ? sys : -1, toi == 1, alive(stoodAt, now), now);
        flush();
        if (said != null) { note = " | off " + said; add(now); note = ""; }
        if (key != -1 && (cruise(now) != saidCruise || lane(now) != saidLane)) add(now);
    }

    /** A line of its own for what the main thread did about the 해제음 (VehicleDash.laneLog). */
    void say(String what, long now) { say("snd", what, now); }
    /** kind "mark": 풀림 표시 came or went on the screen (VehicleDash.laneMarkLog). */
    void say(String kind, String what, long now) { flush(); note = " | " + kind + " " + what; add(now); note = ""; }

    private static boolean alive(long at, long now) { return now - at <= Telemetry.FAST_STALE_MS; }
    private static boolean zero(byte[] b) { for (byte x : b) if (x != 0) return false; return true; }
    /** n bits from bit `from`, 0 = the first byte's lowest (the DBC's little-endian). */
    static int bits(byte[] b, int from, int n) {
        int v = 0; for (int i = 0; i < n; i++) v |= (b[from + i >> 3] >> (from + i & 7) & 1) << i; return v;
    }

    private long key(long now) {
        long k = 0;
        int[] v = {mode, 2, fail, 2, stop, 1, take, 1, warn, 2, dec, 1, aebFail, 2, aebState, 2, aebAct, 1, sys, 4, toi, 1, toiFault, 1, sysWarn, 4, left, 2, right, 2, fcw, 3,
            fcwWarn, 2, act + 1, 2, req + 1, 2, over, 2, still, 1, equip, 1, aebEquip, 1, button, 3, main, 1, limiter, 1, brake, 2, blink(leftAt, now), 1, blink(rightAt, now), 1, optLine, 3, ldwsSwitch, 1};
        for (int i = 0; i < v.length; i += 2) k = k << v[i + 1] | v[i];
        return k;
    }
    private static int blink(long at, long now) { return now - at <= BLINK_MS ? 1 : 0; }

    private void flush() { if (dirtyAt != NEVER) { long at = dirtyAt; dirtyAt = NEVER; add(at); } }
    private void add(long at) {
        saidCruise = cruise(at); saidLane = lane(at);
        if (lines.size() >= MAX_LINES) { lines.remove(0); times.remove(0); }
        times.add(at);
        lines.add("scc=" + (saidCruise == NONE ? "-" : saidCruise == ON ? "on" : "off") + " lane=" + new String[]{"-", "", "wait", "lost?", "both", "assist"}[saidLane + 1]
            + " | mode " + mode + " fail " + fail + " stop " + stop + " take " + take + " warn " + warn + " dec " + dec + " aeb " + aebFail + "/" + aebState + "/" + aebAct
            + " | sys " + sys + " toi " + toi + " flt " + toiFault + " warn " + sysWarn + " dep " + left + "/" + right + " fcw " + fcw + "/" + fcwWarn
            + " | act " + act + " req " + req + " over " + over + " still " + still + " equip " + equip + "/" + aebEquip
            + " | btn " + button + " main " + main + " lim " + limiter + " | brake " + brake + " | turn " + blink(leftAt, at) + "/" + blink(rightAt, at)
            + " | opt " + optLine + " sw " + ldwsSwitch + " tq " + String.format(Locale.US, "%.1f", torque) + " v60 " + over60 + note);
    }

    /** The lines since the last call, each with the clock's time; null = none. now, wall: the same moment on both clocks. */
    List<String> take(long now, long wall) {
        if (lines.isEmpty()) return null;
        SimpleDateFormat f = new SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US); List<String> out = new ArrayList<String>();
        for (int i = 0; i < lines.size(); i++) out.add(f.format(new Date(wall - (now - times.get(i)))) + " " + lines.get(i));
        lines.clear(); times.clear(); return out;
    }

    /** Appends to FILE in dir; past max bytes it becomes OLD and a new one starts. Not on the main thread. */
    static void write(File dir, List<String> out, int max) throws IOException { write(dir, FILE, OLD, null, out, max); }
    /** The same for another log (MediaLog); head: a new file's first line, null none. */
    static void write(File dir, String file, String oldFile, String head, List<String> out, int max) throws IOException {
        dir.mkdirs(); File f = new File(dir, file), old = new File(dir, oldFile);
        if (f.length() > max) { old.delete(); if (!f.renameTo(old)) f.delete(); }
        boolean fresh = head != null && f.length() == 0;
        OutputStreamWriter w = new OutputStreamWriter(new FileOutputStream(f, true), "UTF-8");
        try { if (fresh) w.write(head + "\n"); for (String s : out) w.write(s + "\n"); } finally { w.close(); }
    }
}
