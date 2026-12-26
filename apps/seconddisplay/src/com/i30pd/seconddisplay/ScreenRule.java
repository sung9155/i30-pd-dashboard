package com.i30pd.seconddisplay;

/** When the phone's screen stays on and a replay holds (MainActivity). No Android: host-tested (PhoneScreenTest). */
public final class ScreenRule {
    private ScreenRule(){}
    /** 5 min after the car's last line (or a replay's end or pause) the screen may sleep. */
    public static final long KEEP_MS=300000;
    /** 화면 켜 두기 (its setting on): the car linked, a replay running, or quietMs since either under KEEP_MS. */
    public static boolean on(boolean linked,boolean playing,long quietMs){return linked||playing||quietMs<KEEP_MS;}
    /** A replay stands still: paused, dragged, or the app behind another or the screen off. */
    public static boolean held(boolean paused,boolean dragged,boolean front){return paused||dragged||!front;}
}
