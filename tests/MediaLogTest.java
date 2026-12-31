// SPDX-License-Identifier: GPL-3.0-only
package com.veloster.vehicle;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/** 재생 위치 기록 (owner 12-31): what a row says for each source, no name in it, the size kept; and the phone's clock beside the car's
 *  with the 0.5 s line (MediaLine). */
public final class MediaLogTest {
    private static void check(boolean b, String s) { if (!b) throw new AssertionError(s); }
    private static final int USB = 0, BT = 1, CP = 3, AA = 4;
    private static MediaState m;
    /** One broadcast, as MediaReceiver takes it in. */
    private static void cast(int src, String title, long pos, long dur, int play, int key, long now) {
        MediaState.Snapshot was = m.snapshot(now);
        m.update(src, title != null, title, title != null, "Secret Band", pos >= 0, pos, dur > 0, dur, false, now);
        if (play >= 0) if (src == AA) m.playbackSure(src, play, now); else m.playback(src, play);
        MediaLog.note(src, was, m.snapshot(now), pos >= 0, pos, key, now);
    }
    private static List<String> rows(long now) { List<long[]> r = MediaLog.take(); return r == null ? new ArrayList<String>() : MediaLog.text(r, now, 1000000000000L + now); }
    private static String row(String s) { return s.substring(s.indexOf(',') + 1); }

    /** The phone's side (ArtFill): the last line's position, run on while it plays. */
    private static long pos = -1, at; private static boolean run; private static int lines;
    private static void phone(MediaLine l, long now) {
        String s = l.next(m.snapshot(now), true, now); if (s == null) return;
        lines++; at = now; run = s.contains("\"play\":1"); int i = s.indexOf("\"pos\":") + 6; pos = Long.parseLong(s.substring(i, s.indexOf(',', i)));
    }
    private static long off(long now) { return pos + (run ? now - at : 0) - m.snapshot(now).nowMs(); }

    public static void main(String[] a) throws Exception {
        // CarPlay: 0.3 s behind our clock at 3 s, paused, the next song after playing out 0.4 s short of its length
        m = new MediaState(); m.mode(0x73);
        cast(CP, "Hidden Title", 0, 10000, 1, 0x4 | 0x8, 1000);
        cast(CP, null, 1000, 0, -1, 8, 2000); cast(CP, null, 1700, 0, -1, 8, 3000);
        cast(CP, null, -1, 0, 0, 0x2000, 3100); cast(CP, null, -1, 0, -1, 0x80, 3200);   // the pause; shuffle: no row
        cast(CP, null, 8600, 0, 1, 8, 9000);
        cast(CP, "Other Title", 0, 20000, -1, 0xc, 10000);
        List<String> r = rows(10000);
        String[] want = {"1000,CarPlay,1,new,0,,,1,10000,0,0xc", "2000,CarPlay,1,pos,1000,1000,0,1,10000,0,0x8", "3000,CarPlay,1,pos,1700,2000,-300,1,10000,0,0x8",
            "9000,CarPlay,1,pos,8600,", "10000,CarPlay,1,end,,9600,,1,10000,0,", "10000,CarPlay,2,new,0,,,"};
        int k = 0; for (String w : want) { while (k < r.size() && !row(r.get(k)).startsWith(w)) k++; check(k++ < r.size(), "row " + w + " in " + r); }
        for (String s : r) check(!s.contains("Title") && !s.contains("Band") && s.split(",", -1).length == MediaLog.HEAD.split(",").length, "numbers only, every column: " + s);
        check(rows(10000).isEmpty(), "taken once");

        // the source switched: another number, no `end` made up; a player that is not on: nothing; whole seconds as they came
        m.mode(0x74); cast(AA, "Third", 5000, 90000, 1, -1, 11000); cast(BT, "Ghost", 1, 5000, -1, -1, 11500); cast(AA, null, 6000, 0, 1, -1, 12000);
        r = rows(12000); check(r.size() == 2 && row(r.get(0)).startsWith("11000,AA,3,new,5000,,,1,90000") && row(r.get(1)).startsWith("12000,AA,3,pos,6000,6000,0,"), "AA: " + r);

        // the lyric offset that was on
        LyricSync.setAll(500); m.lyrics(m.key(AA), Lrc.parse("[00:01.00]x\n[00:02.00]y\n[00:03.00]z")); cast(AA, null, 7000, 0, 1, -1, 13000);
        r = rows(13000); check(row(r.get(0)).equals("13000,AA,3,pos,7000,7000,0,1,90000,500,"), "lyric offset: " + r); LyricSync.setAll(0);

        // nobody takes them: no more than MAX_ROWS
        for (int i = 0; i < MediaLog.MAX_ROWS * 2; i++) cast(AA, null, 8000 + i, 0, 1, -1, 14000 + i);
        check(MediaLog.take().size() == MediaLog.MAX_ROWS, "bounded");

        // the files: a head line each, the old one replaced, never above twice the size and one write
        File dir = Files.createTempDirectory("medialog").toFile(); List<String> l = new ArrayList<String>(); for (int i = 0; i < 20; i++) l.add("0123456789");
        for (int i = 0; i < 20; i++) CruiseLane.write(dir, MediaLog.FILE, MediaLog.OLD, MediaLog.HEAD, l, 1000);
        File f = new File(dir, MediaLog.FILE), o = new File(dir, MediaLog.OLD);
        check(dir.list().length == 2 && f.length() < 1400 && o.length() < 1400, "two bounded files: " + f.length() + ", " + o.length());
        for (File x : new File[]{f, o}) check(Files.readAllLines(x.toPath()).get(0).equals(MediaLog.HEAD), "head line");

        // ---- the phone beside the car, Bluetooth with the stock app's sawtooth (0 to 1 s behind): at every report within 0.5 s
        m = new MediaState(); m.mode(0x36); MediaLine line = new MediaLine(); long worst = 0;
        m.update(BT, true, "Tune", true, "Band", true, 0, true, 300000, false, 0); phone(line, 0);
        for (int i = 1; i <= 200; i++) { long t = i * 1000L; m.update(BT, false, null, false, null, true, t - i * 37 % 1000, false, 0, false, t); phone(line, t); worst = Math.max(worst, Math.abs(off(t))); }
        check(worst <= 500, "never more than 0.5 s apart: " + worst); check(lines < 60, "lines in 200 s: " + lines);
        // a seek of 0.6 s, a seek back, a pause, on again, the next song: the phone has it with that report
        long t = 201000, p = m.snapshot(t).nowMs() + 600; m.update(BT, false, null, false, null, true, p, false, 0, false, t); phone(line, t); check(Math.abs(off(t)) <= 500, "a 0.6 s seek: " + off(t));
        t += 1000; m.update(BT, false, null, false, null, true, p += 6000, false, 0, false, t); phone(line, t); check(off(t) == 0 && pos == p, "a 5 s seek at once: " + off(t));
        t += 1000; m.update(BT, false, null, false, null, true, 20000, false, 0, false, t); phone(line, t); check(pos == 20000, "seek back");
        t += 1000; m.update(BT, false, null, false, null, true, 21000, false, 0, false, t); phone(line, t);
        t += 1000; m.update(BT, false, null, false, null, true, 21100, false, 0, false, t); phone(line, t); check(!run && pos == 21100 && off(t + 5000) == 0, "paused and held: " + pos);
        t += 1000; m.update(BT, false, null, false, null, true, 22100, false, 0, false, t); phone(line, t); check(run && off(t + 700) == 0, "on again");
        t += 1000; m.update(BT, true, "Next", true, "Band", true, 0, true, 200000, false, t); phone(line, t); check(pos == 0 && m.snapshot(t).title.equals("Next"), "the next song from 0");
        // Android Auto in whole seconds, the report in the middle of one and 0.2 s of jitter: a steady song still sends nothing
        m = new MediaState(); m.mode(0x74); line = new MediaLine(); m.update(AA, true, "S", true, "B", true, 0, true, 300000, false, 500); m.playbackSure(AA, 1, 500); phone(line, 500); lines = 0;
        for (int i = 1; i <= 100; i++) { long n = i * 1000L + 500 + (i % 3 - 1) * 200; m.update(AA, false, null, false, null, true, n / 1000 * 1000, false, 0, false, n); m.playbackSure(AA, 1, n); phone(line, n); }
        check(lines == 0, "AA steady: " + lines);
        System.out.println("PASS MediaLogTest: rows by source, no names, bounded files, the phone within 0.5 s after seek, pause, next song");
    }
}
