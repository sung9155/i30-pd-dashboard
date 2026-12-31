// SPDX-License-Identifier: GPL-3.0-only
package com.veloster.vehicle;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** 재생 위치 기록 (owner 12-31), test builds only: what the stock players say of the position, beside the clock the app was running, so a
 *  drive tells how old each source's value is when it comes. One row a broadcast with a position, a play change or another song, to FILE
 *  in the navi storage's i30dashboard folder, the last two files kept. No title, artist or lyrics: a song is a number.
 *  The two that tell how old a value is by itself: `end`, where our clock stood when the next song came (short of the length by that
 *  much when it played out), and the first position after a pause. note() is the main thread's: numbers only, no text, no file. */
final class MediaLog {
    static final String FILE = "media_pos.log", OLD = "media_pos.1.log";
    static final int MAX_B = 512 << 10, MAX_ROWS = 400;
    /** t: elapsedRealtime at the broadcast. diff = pos - clock, minus = the value is behind our clock. key: CarPlay's update_key. */
    static final String HEAD = "# time,t_ms,source,song,event,pos_ms,clock_ms,diff_ms,play,length_ms,lyric_ms,key";
    static final int POS = 0, NEW = 1, END = 2, STATE = 3;
    private static final String[] EVENT = {"pos", "new", "end", "state"}, SOURCE = {"USB", "BT", "iPod", "CarPlay", "AA", "MyMusic", "Radio"};
    /** Set by VehicleDash.mediaLog: a test build. */
    static volatile boolean on;
    private static ArrayList<long[]> rows = new ArrayList<long[]>();
    private static int song, songSource = -1;
    private static String title = "";
    private MediaLog() {}

    /** A widget broadcast of source: the snapshots before and after it was taken in, hasPos: it had a position (pos), key: -1 none. */
    static synchronized void note(int source, MediaState.Snapshot was, MediaState.Snapshot is, boolean hasPos, long pos, int key, long now) {
        if (source == MediaState.RADIO || MediaState.sourceOf(is.source) != source) return;   // a player that is not the one on
        boolean same = MediaState.sourceOf(was.source) == source && was.title.equals(is.title);
        if (!same && was.title.length() > 0 && MediaState.sourceOf(was.source) == songSource) add(now, songSource, END, -1, was, -1);
        if (is.title.length() == 0) return;
        boolean other = source != songSource || !title.equals(is.title);
        if (other) { song++; songSource = source; title = is.title; }
        if (other || hasPos || was.playState != is.playState)
            add(now, source, other ? NEW : hasPos ? POS : STATE, hasPos ? pos : -1, same ? was : null, is, key);
    }
    private static void add(long now, int source, int event, long pos, MediaState.Snapshot was, int key) { add(now, source, event, pos, was, was, key); }
    private static void add(long now, int source, int event, long pos, MediaState.Snapshot was, MediaState.Snapshot is, int key) {
        if (rows.size() >= MAX_ROWS) rows.remove(0);
        rows.add(new long[]{now, source, song, event, pos, was == null ? -1 : was.nowMs(), is.playState, is.durationMs, LyricSync.get(is), key});
    }

    /** The rows since the last call, null = none. */
    static synchronized List<long[]> take() {
        if (rows.isEmpty()) return null;
        List<long[]> r = rows; rows = new ArrayList<long[]>(); return r;
    }
    /** As text, not on the main thread. now, wall: one moment on both clocks. */
    static List<String> text(List<long[]> rows, long now, long wall) {
        SimpleDateFormat f = new SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US); List<String> out = new ArrayList<String>();
        for (long[] r : rows) out.add(f.format(new Date(wall - (now - r[0]))) + "," + r[0] + "," + SOURCE[(int) r[1]] + "," + r[2] + "," + EVENT[(int) r[3]] + "," + ms(r[4]) + "," + ms(r[5])
            + "," + (r[4] < 0 || r[5] < 0 ? "" : String.valueOf(r[4] - r[5])) + "," + r[6] + "," + ms(r[7]) + "," + r[8] + "," + (r[9] < 0 ? "" : "0x" + Long.toHexString(r[9])));
        return out;
    }
    private static String ms(long v) { return v < 0 ? "" : String.valueOf(v); }
}
