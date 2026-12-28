// SPDX-License-Identifier: GPL-3.0-only
package com.veloster.dashboard;

/**
 * ☆ · MODE → 후방 카메라 (picked in 내 앱): what one press does. No Android: host-tested (RearKeyTest). Main thread only.
 * It never says whether the camera may open: that is RearGate, here only waited for. A press lives a few seconds at most.
 */
public final class RearKey {
    /** 내 앱 → BootReceiver, ordered; code 1 = taken, anything else (an older dashboard too): 내 앱 only opens the dashboard. */
    static final String ACTION="com.veloster.dashboard.REAR_KEY";
    /** The car's signals (and our own focus) may still be on their way when the dashboard has just come: this long and no more. */
    static final long SIGNAL_MS=3000;
    /** A press is over after this, whatever it was waiting for (a cold start of the dashboard takes seconds). */
    static final long TOTAL_MS=10000;
    /** Brought back while still on its way out, Android pauses and resumes the dashboard once more: away no longer than this, it never left. */
    static final long BLINK_MS=1000;
    public static final int IGNORE=0,OPEN=1,LAUNCH=2,CLOSE=3,BACK=4;
    static final String NOT_READY="화면 준비 안 됨";
    /** The press waiting (its time), 0 none; the dashboard was asked to come for it; since when it waits in front; when the dashboard
     *  was paused, 0 while it is not. */
    private long at,front,gone;private boolean launched;
    /** The dashboard is in front because of the button; it was sent back and has not left yet. */
    private boolean came,leaving;

    /** window: ours is up and not closing. A press while another is still waiting does nothing: the camera is on its way. */
    public int press(long pressed,long now,boolean resumed,boolean window){
        if(gone!=0&&!launched)at=0;   // the one before waited on a dashboard that has left
        if(pressed<=0||pressed>now||now-pressed>TOTAL_MS||waiting(now))return IGNORE;
        boolean here=resumed&&!leaving;
        if(here&&window){boolean back=came;came=false;return back?BACK:CLOSE;}
        at=pressed;front=0;launched=!here;
        return here?OPEN:LAUNCH;
    }
    public boolean waiting(long now){return at!=0&&now-at<=TOTAL_MS;}
    /** When the waiting press was made. */
    public long pressed(){return at;}
    public void drop(){at=0;launched=false;}
    /** The dashboard was sent behind by the button: until its pause comes it does not count as in front. */
    void left(){leaving=true;}
    void resumed(long now){
        if(gone!=0&&now-gone>BLINK_MS){came=false;if(!launched)at=0;}   // a new visit: what waited in the last one is over
        gone=0;leaving=false;if(launched)came=true;launched=false;}
    void paused(long now){leaving=false;gone=now;}
    /** Its window lost the focus or the dashboard before a picture came: the press waits again, for what is left of its time. */
    void again(long pressed){if(at==0)at=pressed;}
    /** The driver closed the window or went on to something else on the dashboard: the button no longer leads back. */
    void stay(){came=false;}

    /** While waiting: "" wait on, null open now, otherwise why not (the press is over). ready: focus, nothing over the window's place,
     *  the last window gone; no: RearGate without asking the stock services. */
    public String next(long now,boolean ready,String no){
        if(launched&&waiting(now))return "";
        if(front==0)front=now;
        if(ready&&no==null&&waiting(now)){drop();return null;}
        boolean wait=!ready||no==RearGate.SILENT;
        if(wait&&waiting(now)&&now-front<SIGNAL_MS)return "";
        drop();return ready&&no!=null?no:NOT_READY;
    }
}
