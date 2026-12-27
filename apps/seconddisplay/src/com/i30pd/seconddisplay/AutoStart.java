package com.i30pd.seconddisplay;

/** 차 켜지면 자동 실행 (설정, off by default): when to bring the display up on the car's Bluetooth link (StartReceiver).
 *  Once a drive (owner 12-27), also when it is alive behind another app: the first link of the drive opens it, or finds it on
 *  show. Left by the home key, closed, killed, or the link lost and back: not again until the next drive.
 *  The head unit's CarBtOut tries the phone every 5 .. 30 s until it connects, each try an ACL link: a drive is a run of
 *  those, and of the time linked, with gaps under GAP_MS. Plain Java: host-tested (AutoStartTest). */
final class AutoStart {
    private AutoStart(){}
    /** A gap this long without the car: the next link is a new drive. */
    static final long GAP_MS=10*60000L;
    /** seen: the car's last link event (or a close while it was there); start: this drive's first; done: when the display last
     *  had its turn (opened, found on show, or closed by the user); linked: the last event was the link coming. */
    static final class State{long seen,start,done;boolean linked;
        State(long seen,long start,long done,boolean linked){this.seen=seen;this.start=start;this.done=done;this.linked=linked;}}
    /** The car's link came (up=true) or went at now: the state moves on; true when the display should open (shown: it is on the
     *  screen already). A link going never starts a drive: it was there until now, an hour linked has no event in between. */
    static boolean car(State s,long now,boolean up,boolean shown){
        if(now<s.seen||now<s.done)s.done=0;   // the clock went back: a new drive, the turn forgotten
        if(s.seen==0||now<s.seen||up&&now-s.seen>GAP_MS)s.start=now;
        s.seen=now;s.linked=up;
        if(!up||s.done>=s.start)return false;
        s.done=now;return !shown;
    }
    /** The charger (Android 7 and older): opens as before, but not over a display on show nor again in a drive that had its turn. */
    static boolean power(State s,long now,boolean shown){return !shown&&!(near(s,now)&&s.done>=s.start);}
    /** The user closed the display at now (carNear: connected, or the car's link up): in a drive (that, or a link event
     *  within GAP_MS) no more starts in it; away from the car it only marks the time, the next drive starts after it. */
    static void closed(State s,long now,boolean carNear){
        s.done=now;
        if(carNear||near(s,now)){if(s.seen==0||now-s.seen>GAP_MS)s.start=now;s.seen=now;}
    }
    private static boolean near(State s,long now){return s.seen>0&&now>=s.seen&&(s.linked||now-s.seen<=GAP_MS);}
}
